package com.cindy.shiftalarm;

import android.app.Notification;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.app.Service;
import android.content.Context;
import android.content.Intent;
import android.content.pm.ServiceInfo;
import android.location.Location;
import android.location.LocationListener;
import android.location.LocationManager;
import android.os.Build;
import android.os.Bundle;
import android.os.IBinder;
import android.os.Looper;
import android.util.Log;

/** 自动考勤前台服务：按班次单次定位，触发上下班记录。 */
public class AttendanceService extends Service {
    private static final String TAG = "BanXiaoYu";
    public static final String ACTION_START = "com.cindy.shiftalarm.action.START_ATTENDANCE";
    public static final String ACTION_STOP = "com.cindy.shiftalarm.action.STOP_ATTENDANCE";

    private static volatile boolean running = false;
    private LocationManager lm;
    private MotionWatch watch;
    static String motionStatus(){return live==null||live.watch==null?"等待考勤启动":live.watch.status();}
    static void fence(boolean entering){if(running&&live!=null&&live.watch!=null)live.watch.fence(entering);}
    static void motion(String source){
        if(live==null||!running)return;
        live.scheduleNext();live.requestFix(source);
    }


    public static boolean isRunning() {
        return running;
    }

    public static void start(Context c) {start(c,false);}
    static void start(Context c,boolean fenceWake) {
        try {
            Intent i = new Intent(c, AttendanceService.class).setAction(ACTION_START);
            i.putExtra("fenceWake",fenceWake);
            if (Build.VERSION.SDK_INT >= 26) {
                c.startForegroundService(i);
            } else {
                c.startService(i);
            }
        } catch (Exception e) {
            Log.w(TAG, "attendance service start failed", e);
            AttendanceReceiver.rearm(c);
            AttendanceReceiver.remind(c);
        }
    }

    public static void stop(Context c) {
        running = false;
        AttendanceReceiver.cancel(c);
        try {
            c.stopService(new Intent(c, AttendanceService.class));
        } catch (Exception ignored) {
        }
    }

    @Override
    public IBinder onBind(Intent intent) {
        return null;
    }

    @Override
    public int onStartCommand(Intent intent, int flags, int startId) {
        if (intent != null && ACTION_STOP.equals(intent.getAction())) {
            AttendanceReceiver.cancel(this);
            stopSelf();
            return START_NOT_STICKY;
        }
        Store.State st = Store.get(this);
        if (!st.attendanceOn || !st.hasCompany() || !LocationHelper.hasPermission(this)) {
            AttendanceReceiver.cancel(this);
            Log.i(TAG, "attendance service not started: preconditions missing");
            stopSelf();
            return START_NOT_STICKY;
        }
        if (running) {
            startTracking();
            wakeForFence(intent);
            return START_STICKY;
        }
        try {
            Scheduler.ensureChannel(this);
            Notification n = buildNotification();
            if (Build.VERSION.SDK_INT >= 29) {
                startForeground(Scheduler.ATTENDANCE_NOTIF_ID, n,
                        ServiceInfo.FOREGROUND_SERVICE_TYPE_LOCATION);
            } else {
                startForeground(Scheduler.ATTENDANCE_NOTIF_ID, n);
            }
        } catch (Exception e) {
            Trace.write(this,Trace.SYS,"前台服务启动失败 "+e.getClass().getSimpleName());
            Log.w(TAG, "attendance startForeground failed", e);
            AttendanceReceiver.rearm(this);
            AttendanceReceiver.remind(this);
            stopSelf();
            return START_NOT_STICKY;
        }
        Trace.write(this,Trace.SYS,"考勤前台服务已启动");
        running = true;
        AttendanceReceiver.clearNotice(this);
        Log.i(TAG, "attendance service started");
        startTracking();
        wakeForFence(intent);
        return START_STICKY;
    }

    private void wakeForFence(Intent intent){
        if(intent!=null && intent.getBooleanExtra("fenceWake",false) && SmartChecks.movement(this,true))motion("围栏唤起");
    }
    private Notification buildNotification() {
        Intent open = new Intent(this, MainActivity.class)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TOP);
        PendingIntent pi = PendingIntent.getActivity(this, 7100, open,
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
        String text = "按班次定时检查 · 外勤计时，午休暂停计时";
        Notification.Builder b = new Notification.Builder(this, Scheduler.ATTENDANCE_CHANNEL_ID)
                .setSmallIcon(R.drawable.ic_stat_whale)
                .setContentTitle("自动考勤运行中")
                .setContentText(text)
                .setOngoing(true)
                .setContentIntent(pi)
                .setShowWhen(false);
        return b.build();
    }

    // All scheduling and location callbacks run on the main looper.
    private static final int LIMIT_MS = 20_000;
    private static AttendanceService live;
    private final android.os.Handler handler = new android.os.Handler(Looper.getMainLooper());
    private String lastSource="";
    private ShiftChecks queued;
    private LocationListener active;
    private long lastGood;
    private boolean unavailable;
    private final Runnable due = this::onDue;
    private final Runnable timeout = () -> {
        if (active != null) {
            Trace.write(this,Trace.LOC,"单次请求到期 20秒，停止主动定位");
            if(SmartChecks.pending())Trace.write(this,Trace.VOTE,SmartChecks.pendingText()+" 本次请求结束，未收齐两次有效位置");
            finishFix();
        }
    };
    static boolean deliver() {
        if (!running || live==null) return false;
        live.onDue();
        return true;
    }

    static void planChanged() {
        if(live!=null && running)live.scheduleNext();
    }
    static String status() {
        if (!running || live == null) return "等待启动";
        if (live.unavailable) return "系统定位不可用";
        if(SmartChecks.pending())return SmartChecks.pendingText();
        return live.active != null ? "正在检查位置" : SmartChecks.enabled(live)?"智能模式 · 定位待机":"按班次省电 · 定位待机";
    }
    static String nextTime(){
        ShiftChecks job=live==null?null:live.queued;
        return job==null?"—":(WorkPlan.date(job.at).equals(java.time.LocalDate.now())?"":Fmt.dayShort(WorkPlan.date(job.at))+" ")+((job.phase==ShiftChecks.Phase.RETRY || SmartChecks.special(job.phase))?Trace.time(job.at):Fmt.hm(job.at));
    }
    static String phase(){return live==null || live.queued==null?status():live.queued.phase.label;}
    static String lastTime(){
        if(live==null||live.lastGood==0)return "—";
        java.time.LocalDate day=WorkPlan.date(live.lastGood);
        return (day.equals(java.time.LocalDate.now())?"":Fmt.dayShort(day)+" ")+Fmt.hm(live.lastGood);
    }
    static String lastSource(){return live==null?"":live.lastSource;}
    static String details() {
        AttendanceService s=live;
        if (!running || s==null) return "等待服务启动";
        ShiftChecks job=s.queued;
        String next = job==null ? "暂无待检查的班次" : "下次" + job.phase.label + "  "
                + Fmt.dayShort(WorkPlan.date(job.at)) + " " + Fmt.hm(job.at);
        return next + (s.lastGood==0 ? "" : "   ·   最近有效位置 " + Fmt.hm(s.lastGood));
    }

    private void scheduleNext() {
        if (!running || live!=this) return;
        long now=System.currentTimeMillis();
        Store.State st=Store.get(this);
        // A midday exit may be the last of the day. Once we also observe the phone outside
        // during the departure window, leave the original exit intact and stop polling.
        if(watch!=null)watch.sync();
        ShiftChecks next=SmartChecks.next(this,now);
        if (queued!=null && next!=null && queued.at==next.at && queued.phase==next.phase) return;
        handler.removeCallbacks(due);
        queued=next;
        AttendanceReceiver.arm(this,next);
        if (next==null) return;
        handler.postDelayed(due, Math.max(1,next.at-now));
        Log.i(TAG,"shift check next=" + next.phase + " " + next.day + " " + Fmt.hm(next.at));
    }
    private void onDue() {
        if (!running || queued==null) return;
        long now=System.currentTimeMillis();
        if (now<queued.at) {
            handler.removeCallbacks(due);
            handler.postDelayed(due,queued.at-now);
            return;
        }
        ShiftChecks job=queued;
        boolean hadCandidate=SmartChecks.pending();
        SmartChecks.expire(this);
        if(hadCandidate && !SmartChecks.pending())sendBroadcast(new Intent(AttendanceEngine.ACTION_CHANGED).setPackage(getPackageName()));
        Trace.write(this,Trace.LOC,"执行 "+job.phase.label+" 计划="+Trace.time(job.at)+" 延迟="+(now-job.at)+"ms");
        queued=null;
        scheduleNext();
        // No catch-up loop after deep sleep. Never backdate a punch to the scheduled time.
        Store.State st=Store.get(this);
        WorkPlan p=new WorkPlan(st,job.day);
        Store.AttRecord r=st.rawAttendance(job.day);
        boolean open=r!=null && r.in>0 && r.out==0;
        if (!p.work || now<p.from || now>p.to+(open ? 360 : 30)*ShiftChecks.MIN) {
            Trace.write(this,Trace.LOC,"超出当前班次检查时段");return;
        }
        boolean arrival=job.phase==ShiftChecks.Phase.START || job.phase==ShiftChecks.Phase.RETRY;
        if(job.phase==ShiftChecks.Phase.RETRY && (ShiftChecks.expiredRetry(p,now) || r!=null && r.in>0)){
            Trace.write(this,Trace.LOC,"已到岗或补查时段已结束");return;
        }
        boolean smart=SmartChecks.special(job.phase);
        if(smart && !SmartChecks.valid(this,p,r,job.phase,now))return;
        if(queued!=null && queued.at-now<(arrival||smart||SmartChecks.special(queued.phase)?4500:30000)){
            Trace.write(this,Trace.LOC,"与下次计划过近，合并检查");return;
        }
        if(!arrival && !smart && !SmartChecks.pending() && lastGood>0 && now>=lastGood && now-lastGood<30000){
            Trace.write(this,Trace.LOC,"30秒内已有有效位置，跳过主动请求");return;
        }
        requestFix(job.phase.label);
    }

    private abstract static class Listener implements LocationListener {
        @Override public void onStatusChanged(String name,int status,Bundle extras) {}
        @Override public void onProviderEnabled(String name) {}
        @Override public void onProviderDisabled(String name) {}
    }
    private final LocationListener passive=new Listener() {
        @Override public void onLocationChanged(Location loc) { accept(loc,"被动"); }
    };
    private void accept(Location loc,String source) {
        if (!running || live!=this || !AttendanceReceiver.enabled(this)) return;
        boolean pending=SmartChecks.pending();
        ArrivalFix.Result result=ArrivalFix.accept(this,loc,source);
        if(pending!=SmartChecks.pending())sendBroadcast(new Intent(AttendanceEngine.ACTION_CHANGED).setPackage(getPackageName()));
        if(result==null){
            if(SmartChecks.enabled(this))scheduleNext();
            return;
        }
        lastGood=result.stamp;lastSource=source;
        unavailable=false;
        // Do not cancel GPS when the network provider reports outside during an arrival retry.
        if(!result.waitForGps)finishFix();
        scheduleNext();
    }
    private void requestFix(){requestFix("恢复");}
    private void requestFix(String source) {
        if(!running || !LocationHelper.hasPermission(this)){
            Trace.write(this,Trace.SYS,"定位未执行，服务或授权不可用");return;
        }
        if(active!=null){Trace.write(this,Trace.LOC,"已有请求在等待位置");return;}
        active=new Listener() {
            @Override public void onLocationChanged(Location loc) {
                if (active==this) accept(loc,"主动·"+source);
            }
        };
        handler.postDelayed(timeout,LIMIT_MS);
        boolean network=once(LocationManager.NETWORK_PROVIDER);
        boolean gps=once(LocationManager.GPS_PROVIDER);
        Trace.write(this,Trace.LOC,source+" 主动请求 GPS="+gps+" 网络="+network);
        unavailable=!network && !gps;
        if (unavailable) finishFix();
        Log.i(TAG,"shift single check gps="+gps+" network="+network);
    }
    @SuppressWarnings("deprecation")
    private boolean once(String provider) {
        try {
            if (!lm.isProviderEnabled(provider)) return false;
            if (Build.VERSION.SDK_INT>=31) {
                android.location.LocationRequest request = new android.location.LocationRequest.Builder(0)
                        .setDurationMillis(LIMIT_MS).setMaxUpdates(1).build();
                lm.requestLocationUpdates(provider,request,getMainExecutor(),active);
            } else lm.requestSingleUpdate(provider,active,Looper.getMainLooper());
            return true;
        } catch (RuntimeException e) { return false; }
    }
    private void finishFix() {
        if (active==null) return;
        handler.removeCallbacks(timeout);
        try { lm.removeUpdates(active); } catch (RuntimeException ignored) {}
        active=null;
        Log.i(TAG,"shift check idle, active subscriptions removed");
    }
    private void startTracking() {
        stopTracking();
        lm=getSystemService(LocationManager.class);
        if (lm==null) { stopSelf(); return; }
        live=this;
        if(watch==null)watch=new MotionWatch(this);
        boolean missed=AttendanceReceiver.missed(this,System.currentTimeMillis());
        // Keep the existing passive feed independent of motion events.
        try { lm.requestLocationUpdates(LocationManager.PASSIVE_PROVIDER,60000L,30f,passive,Looper.getMainLooper()); }
        catch (RuntimeException e) { Log.w(TAG,"Passive delivery unavailable",e); }
        scheduleNext();
        Store.State st=Store.get(this);
        long now=System.currentTimeMillis();
        WorkPlan p=new WorkPlan(st,WorkPlan.current(st,now));
        Store.AttRecord rec=st.rawAttendance(p.day);
        // Enabling mid-shift or recovering after process death should not miss arrival.
        if (p.work && now>=p.from && now<p.to && (missed || rec==null || rec.in==0 || st.inside<0)) requestFix();
        else if (missed && rec!=null && rec.in>0 && rec.out==0 && now>=p.to && now<=p.to+360*ShiftChecks.MIN) requestFix();
    }
    private void stopTracking() {
        if(watch!=null)watch.stop();
        handler.removeCallbacksAndMessages(null);
        // A service teardown must not remove the OS-owned alarm. Explicit user stop cancels it.
        queued=null;
        finishFix();
        if (lm!=null) try {lm.removeUpdates(passive);} catch (RuntimeException ignored) {}
        if (live==this) live=null;
    }
    @Override public void onDestroy() {
        running=false;
        Trace.write(this,Trace.SYS,"考勤服务已停止");
        stopTracking();
        super.onDestroy();
    }
}
