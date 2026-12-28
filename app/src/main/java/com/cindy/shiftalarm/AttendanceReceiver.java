package com.cindy.shiftalarm;

import android.app.*;
import android.content.*;
import android.os.Build;
import android.util.Log;

/** Explicit system alarm. No in-process receiver or running service is needed for delivery. */
public final class AttendanceReceiver extends BroadcastReceiver {
    private static final String TAG="BanXiaoYu";
    private static final int REQUEST=7201, RESUME_NOTICE=4312;
    private static final String CHECK="com.cindy.shiftalarm.CHECK_ATTENDANCE";
    private static final String DUE="due", OUTSIDE="confirmedOutside";

    private static SharedPreferences prefs(Context c) {
        return c.getSharedPreferences("attendance_schedule",Context.MODE_PRIVATE);
    }
    static boolean enabled(Context c) {
        Store.State st=Store.get(c);
        return st.attendanceOn && st.hasCompany() && LocationHelper.hasPermission(c);
    }
    static long outside(Context c) {
        return Store.get(c).inside==0 ? prefs(c).getLong(OUTSIDE,0) : 0;
    }
    static void rememberOutside(Context c,int side,long at) {
        SharedPreferences p=prefs(c);
        if (side==1) {
            if (p.contains(OUTSIDE)) p.edit().remove(OUTSIDE).apply();
            return;
        }
        // Persist just the closing confirmation, never the coordinates or a history of samples.
        Store.State st=Store.get(c);
        WorkPlan plan=new WorkPlan(st,WorkPlan.current(st,at));
        if (plan.work && ShiftChecks.alreadyOutside(plan,at) && !ShiftChecks.alreadyOutside(plan,outside(c)))
            p.edit().putLong(OUTSIDE,at).apply();
    }
    private static PendingIntent alarm(Context c,long due,ShiftChecks job) {
        Intent i=new Intent(c,AttendanceReceiver.class).setAction(CHECK).putExtra(DUE,due);
        if(job!=null)i.putExtra("phase",job.phase.name()).putExtra("day",job.day.toEpochDay());
        return PendingIntent.getBroadcast(c,REQUEST,i,PendingIntent.FLAG_IMMUTABLE | PendingIntent.FLAG_UPDATE_CURRENT);
    }
    static void arm(Context c,ShiftChecks job) {
        AlarmManager am=c.getSystemService(AlarmManager.class);
        if (am==null) return;
        long at=job==null?0:job.at;
        try {
            if (job==null) am.cancel(alarm(c,0,null));
            else {
                PendingIntent check=alarm(c,at,job);
                boolean precise=Build.VERSION.SDK_INT<31 || am.canScheduleExactAlarms();
                if (precise) {
                    try { am.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP,at,check); }
                    catch (SecurityException denied) { precise=false; }
                }
                if (!precise) am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP,at,check);
            }
            prefs(c).edit().putLong(DUE,at).apply();
            Trace.write(c,Trace.LOC,job==null?"暂无检查计划":"排程 "+job.phase.label+" 时间="+Trace.time(at)+" 班次日期="+job.day);
            if (job!=null) Log.i(TAG,"attendance system alarm " + job.phase + " " + job.day + " " + Fmt.hm(at));
        } catch (RuntimeException e) { Trace.write(c,Trace.SYS,"考勤排程失败 "+e.getClass().getSimpleName());Log.w(TAG,"Attendance scheduling failed",e); }
    }
    static void cancel(Context c) {
        ArrivalFix.reset();
        arm(c,null);
        prefs(c).edit().remove(OUTSIDE).apply();
        clearNotice(c);
    }
    static void rearm(Context c) {
        if (!enabled(c)) { cancel(c); return; }
        arm(c,SmartChecks.next(c,System.currentTimeMillis()));
    }
    static boolean missed(Context c,long now) {
        long at=prefs(c).getLong(DUE,0);
        return at>0 && at<=now && now-at<30*ShiftChecks.MIN;
    }
    static void clearNotice(Context c) {
        NotificationManager nm=c.getSystemService(NotificationManager.class);
        if (nm!=null) nm.cancel(RESUME_NOTICE);
    }
    static void remind(Context c) {
        if (!enabled(c)) return;
        try {
            Scheduler.ensureChannel(c);
            PendingIntent open=PendingIntent.getActivity(c,RESUME_NOTICE,new Intent(c,MainActivity.class),
                    PendingIntent.FLAG_IMMUTABLE|PendingIntent.FLAG_UPDATE_CURRENT);
            Notification n=new Notification.Builder(c,Scheduler.ATTENDANCE_CHANNEL_ID)
                    .setSmallIcon(R.drawable.ic_stat_whale).setContentTitle("点按恢复自动考勤")
                    .setContentText("打开应用继续记录，可在「我的」中检查后台定位权限。")
                    .setAutoCancel(true).setOnlyAlertOnce(true).setContentIntent(open).build();
            c.getSystemService(NotificationManager.class).notify(RESUME_NOTICE,n);
        } catch (RuntimeException e) { Log.w(TAG,"Cannot show recovery notification",e); }
    }
    static void recover(Context c, String reason) {
        if (!enabled(c)) { cancel(c); return; }
        Trace.write(c,Trace.SYS,"恢复排程 "+reason);
        Log.i(TAG,"attendance recovery " + reason + " background="+LocationHelper.hasBackgroundPermission(c));
        rearm(c);
        if (AttendanceService.isRunning()) { AttendanceService.planChanged(); return; }
        if (LocationHelper.hasBackgroundPermission(c)) AttendanceService.start(c);
        else remind(c);
    }
    @Override public void onReceive(Context context,Intent intent) {
        if(intent==null)return;
        if(MotionWatch.FENCE.equals(intent.getAction())){
            if(enabled(context) && SmartChecks.enabled(context) && intent.hasExtra(android.location.LocationManager.KEY_PROXIMITY_ENTERING)){
                boolean entering=intent.getBooleanExtra(android.location.LocationManager.KEY_PROXIMITY_ENTERING,false);
                if(AttendanceService.isRunning()) AttendanceService.fence(entering);
                else if(LocationHelper.hasBackgroundPermission(context)){
                    Trace.write(context,Trace.MOVE,"围栏回调，尝试恢复考勤");
                    rearm(context);AttendanceService.start(context,true);
                }
            }
            return;
        }
        if(!CHECK.equals(intent.getAction()))return;
        Context app=context.getApplicationContext();
        if (!enabled(app)) { cancel(app); return; }
        long due=intent.getLongExtra(DUE,0), now=System.currentTimeMillis();
        if (due<=0 || due!=prefs(app).getLong(DUE,0)) return;
        if (AttendanceService.deliver()) return;
        // Schedule the successor first. Android may deny starting a new foreground service
        // from a scheduled wakeup, even with background location access.
        ShiftChecks expected=ShiftChecks.next(Store.get(app),due-1,outside(app));
        String phase=intent.getStringExtra("phase");
        if(phase!=null && SmartChecks.enabled(app)){
            ShiftChecks.Phase saved=ShiftChecks.Phase.valueOf(phase);
            if(SmartChecks.special(saved)){
                java.time.LocalDate day=java.time.LocalDate.ofEpochDay(intent.getLongExtra("day",0));
                Store.State st=Store.get(app);WorkPlan p=new WorkPlan(st,day);Store.AttRecord r=st.rawAttendance(day);
                // A cold start has no earlier location to trust. Take a fresh sample only.
                if(p.work && r!=null && r.in>0 && now>=p.from && now<=p.to+30*ShiftChecks.MIN
                        && now-due<=SmartPolicy.TTL && !ShiftChecks.alreadyOutside(p,outside(app)))
                    expected=new ShiftChecks(p,due,saved);
            }
        }
        rearm(app);
        if (now<due || expected==null || expected.at!=due || now-due>30*ShiftChecks.MIN) return;
        if(expected.phase==ShiftChecks.Phase.RETRY && ShiftChecks.expiredRetry(new WorkPlan(Store.get(app),expected.day),now))return;
        if (!LocationHelper.hasBackgroundPermission(app)) { Trace.write(app,Trace.SYS,"无后台定位权限");remind(app); return; }
        Trace.write(app,Trace.LOC,"后台执行 "+expected.phase.label+" 延迟="+(now-due)+"ms");
        Log.i(TAG,"attendance cold check " + expected.phase);
        PendingResult pending=goAsync();
        try {
            LocationHelper.getCurrentLocation(app, loc -> {
                try {
                    if (!enabled(app) || !LocationHelper.hasBackgroundPermission(app)) return;
                    boolean accepted=ArrivalFix.accept(app,loc,"后台唤起")!=null;
                    if(accepted || SmartChecks.enabled(app))rearm(app);
                    if (!accepted && !AttendanceService.isRunning()) remind(app);
                    if (!AttendanceService.isRunning() && (Build.VERSION.SDK_INT<31 ||
                            app.getSystemService(android.os.PowerManager.class).isIgnoringBatteryOptimizations(app.getPackageName())))
                        AttendanceService.start(app);
                } finally { pending.finish(); }
            });
        } catch (RuntimeException e) { pending.finish(); Log.w(TAG,"Cold check failed",e); }
    }
}
