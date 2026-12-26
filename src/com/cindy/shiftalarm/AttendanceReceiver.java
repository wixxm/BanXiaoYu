package com.cindy.shiftalarm;

import android.app.*;
import android.content.*;
import android.location.Location;
import android.os.Build;
import android.os.SystemClock;
import android.util.Log;

/** Explicit system alarm. No in-process receiver or running service is needed for delivery. */
public final class AttendanceReceiver extends BroadcastReceiver {
    private static final String TAG="ShiftAlarm";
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
    private static PendingIntent alarm(Context c,long due) {
        Intent i=new Intent(c,AttendanceReceiver.class).setAction(CHECK).putExtra(DUE,due);
        return PendingIntent.getBroadcast(c,REQUEST,i,PendingIntent.FLAG_IMMUTABLE | PendingIntent.FLAG_UPDATE_CURRENT);
    }
    static void arm(Context c,ShiftChecks job) {
        AlarmManager am=c.getSystemService(AlarmManager.class);
        if (am==null) return;
        long at=job==null?0:job.at;
        try {
            if (job==null) am.cancel(alarm(c,0));
            else {
                PendingIntent check=alarm(c,at);
                boolean precise=Build.VERSION.SDK_INT<31 || am.canScheduleExactAlarms();
                if (precise) {
                    try { am.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP,at,check); }
                    catch (SecurityException denied) { precise=false; }
                }
                if (!precise) am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP,at,check);
            }
            prefs(c).edit().putLong(DUE,at).apply();
            if (job!=null) Log.i(TAG,"attendance system alarm " + job.phase + " " + job.day + " " + Fmt.hm(at));
        } catch (RuntimeException e) { Log.w(TAG,"Attendance scheduling failed",e); }
    }
    static void cancel(Context c) {
        arm(c,null);
        prefs(c).edit().remove(OUTSIDE).apply();
        clearNotice(c);
    }
    static void rearm(Context c) {
        if (!enabled(c)) { cancel(c); return; }
        arm(c,ShiftChecks.next(Store.get(c),System.currentTimeMillis(),outside(c)));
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
                    .setSmallIcon(R.drawable.ic_stat_location).setContentTitle("点按恢复自动考勤")
                    .setContentText("打开应用继续记录，可在「我的」中检查后台定位权限。")
                    .setAutoCancel(true).setOnlyAlertOnce(true).setContentIntent(open).build();
            c.getSystemService(NotificationManager.class).notify(RESUME_NOTICE,n);
        } catch (RuntimeException e) { Log.w(TAG,"Cannot show recovery notification",e); }
    }
    static void recover(Context c, String reason) {
        if (!enabled(c)) { cancel(c); return; }
        Log.i(TAG,"attendance recovery " + reason + " background="+LocationHelper.hasBackgroundPermission(c));
        rearm(c);
        if (AttendanceService.isRunning()) { AttendanceService.planChanged(); return; }
        if (LocationHelper.hasBackgroundPermission(c)) AttendanceService.start(c);
        else remind(c);
    }
    @Override public void onReceive(Context context,Intent intent) {
        if (intent==null || !CHECK.equals(intent.getAction())) return;
        Context app=context.getApplicationContext();
        if (!enabled(app)) { cancel(app); return; }
        long due=intent.getLongExtra(DUE,0), now=System.currentTimeMillis();
        if (due<=0 || due!=prefs(app).getLong(DUE,0)) return;
        if (AttendanceService.deliver()) return;
        // Schedule the successor first. Android may deny starting a new foreground service
        // from a scheduled wakeup, even with background location access.
        ShiftChecks expected=ShiftChecks.next(Store.get(app),due-1,outside(app));
        rearm(app);
        if (now<due || expected==null || expected.at!=due || now-due>30*ShiftChecks.MIN) return;
        if (!LocationHelper.hasBackgroundPermission(app)) { remind(app); return; }
        Log.i(TAG,"attendance cold check " + expected.phase);
        PendingResult pending=goAsync();
        try {
            LocationHelper.getCurrentLocation(app, loc -> {
                try {
                    if (!enabled(app) || !LocationHelper.hasBackgroundPermission(app)) return;
                    boolean accepted=false;
                    if (loc!=null && loc.hasAccuracy()) {
                        Store.State st=Store.get(app);
                        float[] distance=new float[1];
                        Location.distanceBetween(loc.getLatitude(),loc.getLongitude(),st.companyLat,st.companyLon,distance);
                        long elapsed=SystemClock.elapsedRealtime(), fix=loc.getElapsedRealtimeNanos()/1000000L;
                        int side=new TrackingPolicy().sample(elapsed,fix,distance[0],st.companyRadius,loc.getAccuracy(),st.inside);
                        if (side>=0) {
                            accepted=true;
                            long stamp=System.currentTimeMillis()-Math.max(0,elapsed-fix);
                            AttendanceEngine.handleLocation(app,loc,side,stamp);
                            rememberOutside(app,side,stamp);
                            rearm(app);
                            Log.i(TAG,"attendance cold fix accepted");
                        }
                    }
                    if (!accepted && !AttendanceService.isRunning()) remind(app);
                    if (!AttendanceService.isRunning() && (Build.VERSION.SDK_INT<31 ||
                            app.getSystemService(android.os.PowerManager.class).isIgnoringBatteryOptimizations(app.getPackageName())))
                        AttendanceService.start(app);
                } finally { pending.finish(); }
            });
        } catch (RuntimeException e) { pending.finish(); Log.w(TAG,"Cold check failed",e); }
    }
}
