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
    private static final String TAG = "ShiftAlarm";
    public static final String ACTION_START = "com.cindy.shiftalarm.action.START_ATTENDANCE";
    public static final String ACTION_STOP = "com.cindy.shiftalarm.action.STOP_ATTENDANCE";

    private static volatile boolean running = false;
    private LocationManager lm;


    public static boolean isRunning() {
        return running;
    }

    public static void start(Context c) {
        try {
            Intent i = new Intent(c, AttendanceService.class).setAction(ACTION_START);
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
            Log.w(TAG, "attendance startForeground failed", e);
            AttendanceReceiver.rearm(this);
            AttendanceReceiver.remind(this);
            stopSelf();
            return START_NOT_STICKY;
        }
        running = true;
        AttendanceReceiver.clearNotice(this);
        Log.i(TAG, "attendance service started");
        startTracking();
        return START_STICKY;
    }

    private Notification buildNotification() {
        Intent open = new Intent(this, MainActivity.class)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TOP);
        PendingIntent pi = PendingIntent.getActivity(this, 7100, open,
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
        String text = "按班次定时检查 · 外勤计时，午休暂停计时";
        Notification.Builder b = new Notification.Builder(this, Scheduler.ATTENDANCE_CHANNEL_ID)
                .setSmallIcon(R.drawable.ic_stat_location)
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
    private final TrackingPolicy filter = new TrackingPolicy();
    private ShiftChecks queued;
    private LocationListener active;
    private long lastGood;
    private boolean unavailable;
    private final Runnable due = this::onDue;
    private final Runnable timeout = () -> {
        if (active != null) {
            Log.i(TAG,"shift check timed out, releasing providers");
            finishFix();
        }
    };
    static boolean deliver() {
        if (!running || live==null) return false;
        live.onDue();
        return true;
    }

    static void planChanged() {
        if (live != null && running) live.scheduleNext();
    }
    static String status() {
        if (!running || live == null) return "等待启动";
        if (live.unavailable) return "系统定位不可用";
        return live.active != null ? "正在检查位置" : "按班次省电 · 定位待机";
    }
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
        ShiftChecks next=ShiftChecks.next(st,now,AttendanceReceiver.outside(this));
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
        queued=null;
        scheduleNext();
        // No catch-up loop after deep sleep. Never backdate a punch to the scheduled time.
        Store.State st=Store.get(this);
        WorkPlan p=new WorkPlan(st,job.day);
        Store.AttRecord r=st.rawAttendance(job.day);
        boolean open=r!=null && r.in>0 && r.out==0;
        if (!p.work || now<p.from || now>p.to+(open ? 360 : 30)*ShiftChecks.MIN) return;
        if (queued!=null && queued.at-now<30000) return;
        if (lastGood>0 && now>=lastGood && now-lastGood<30000) return;
        requestFix();
    }

    private abstract static class Listener implements LocationListener {
        @Override public void onStatusChanged(String name,int status,Bundle extras) {}
        @Override public void onProviderEnabled(String name) {}
        @Override public void onProviderDisabled(String name) {}
    }
    private final LocationListener passive=new Listener() {
        @Override public void onLocationChanged(Location loc) { accept(loc); }
    };
    private void accept(Location loc) {
        if (!running || live!=this || !loc.hasAccuracy()) return;
        Store.State st=Store.get(this);
        if (!st.attendanceOn || !st.hasCompany()) return;
        long now=android.os.SystemClock.elapsedRealtime();
        long fix=loc.getElapsedRealtimeNanos()/1000000L;
        float[] distance=new float[1];
        Location.distanceBetween(loc.getLatitude(),loc.getLongitude(),st.companyLat,st.companyLon,distance);
        int side=filter.sample(now,fix,distance[0],st.companyRadius,loc.getAccuracy(),st.inside);
        if (side<0) return;
        lastGood=System.currentTimeMillis()-Math.max(0,now-fix);
        unavailable=false;
        finishFix();
        AttendanceEngine.handleLocation(this,loc,side,lastGood);
        AttendanceReceiver.rememberOutside(this,side,lastGood);
        scheduleNext();
    }
    private void requestFix() {
        if (!running || active!=null || !LocationHelper.hasPermission(this)) return;
        active=new Listener() {
            @Override public void onLocationChanged(Location loc) {
                if (active==this) accept(loc);
            }
        };
        handler.postDelayed(timeout,LIMIT_MS);
        boolean network=once(LocationManager.NETWORK_PROVIDER);
        boolean gps=once(LocationManager.GPS_PROVIDER);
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
        boolean missed=AttendanceReceiver.missed(this,System.currentTimeMillis());
        // Passive fixes are produced by other apps. Movement does not trigger a GPS request.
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
        handler.removeCallbacksAndMessages(null);
        // A service teardown must not remove the OS-owned alarm. Explicit user stop cancels it.
        queued=null;
        finishFix();
        if (lm!=null) try {lm.removeUpdates(passive);} catch (RuntimeException ignored) {}
        if (live==this) live=null;
    }
    @Override public void onDestroy() {
        running=false;
        stopTracking();
        super.onDestroy();
    }
}
