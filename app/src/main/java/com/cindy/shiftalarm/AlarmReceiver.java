package com.cindy.shiftalarm;

import android.app.ActivityManager;
import android.app.Notification;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.os.Build;
import android.util.Log;

import java.util.List;

public class AlarmReceiver extends BroadcastReceiver {
    private static final String TAG = "BanXiaoYu";

    @Override
    public void onReceive(Context context, Intent intent) {
        if (intent == null || !Scheduler.ACTION_FIRE.equals(intent.getAction())) return;
        Context app = context.getApplicationContext();

        boolean test = intent.getBooleanExtra(Scheduler.EXTRA_TEST, false);
        boolean snooze = intent.getBooleanExtra(Scheduler.EXTRA_SNOOZE, false);
        String shift = intent.getStringExtra(Scheduler.EXTRA_SHIFT);
        String label = intent.getStringExtra(Scheduler.EXTRA_LABEL);
        if (intent.getIntExtra("req",0)==Scheduler.REQ_LUNCH) {
            long now=System.currentTimeMillis();
            Store.State state=Store.get(app);
            long at=Lunch.alarmAt(state,now);
            if (!Lunch.ALARM_CODE.equals(shift) || at==0 || now<at || now-at>5*ShiftChecks.MIN) return;
            // Only a delivered alarm starts the return cadence. Preserve that fact across restarts.
            state.attendance.get(state.activeAttendanceDate).lunchRangAt=now;
            state.save();
            if (AttendanceService.isRunning()) AttendanceService.planChanged();
            else AttendanceReceiver.rearm(app);
            app.sendBroadcast(new Intent(AttendanceEngine.ACTION_CHANGED).setPackage(app.getPackageName()));
        }
        Trace.write(app,Trace.ALARM,"触发 "+(test?"测试":snooze?"小睡":Lunch.ALARM_CODE.equals(shift)?"午休":"叫醒"));
        Log.i(TAG, "alarm fired test=" + test + " snooze=" + snooze);

        // 先把后续闹钟补齐，再去响铃；排程失败不能影响本次响铃
        try {
            Scheduler.scheduleAll(app);
        } catch (Throwable e) {
            Log.w(TAG, "reschedule before ringing failed", e);
        }
        try {
            Scheduler.ensureChannel(app);
        } catch (Throwable e) {
            Log.w(TAG, "ensure channel failed", e);
        }

        Intent ring = new Intent(app, RingActivity.class)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TOP
                        | Intent.FLAG_ACTIVITY_SINGLE_TOP)
                .putExtra(Scheduler.EXTRA_SHIFT, shift)
                .putExtra(Scheduler.EXTRA_LABEL, label)
                .putExtra(Scheduler.EXTRA_TEST, test)
                .putExtra(Scheduler.EXTRA_SNOOZE, snooze);

        // 无论前台后台都先启动响铃前台服务：即使 RingActivity 被系统拦截，也由服务负责发声。
        boolean serviceStarted = false;
        try {
            Intent svc = new Intent(app, AlarmService.class)
                    .setAction(AlarmService.ACTION_START)
                    .putExtra(Scheduler.EXTRA_SHIFT, shift)
                    .putExtra(Scheduler.EXTRA_LABEL, label)
                    .putExtra(Scheduler.EXTRA_TEST, test)
                    .putExtra(Scheduler.EXTRA_SNOOZE, snooze);
            AlarmService.markStarting();
            if (Build.VERSION.SDK_INT >= 26) {
                app.startForegroundService(svc);
            } else {
                app.startService(svc);
            }
            serviceStarted = true;
            Log.i(TAG, "ring service start requested");
        } catch (Throwable e) {
            Trace.write(app,Trace.ALARM,"响铃服务失败，尝试通知 "+e.getClass().getSimpleName());
            AlarmService.clearStarting();
            Log.w(TAG, "ring service start failed", e);
        }
        if (!serviceStarted) {
            postFallbackNotification(app, ring, test, snooze, label);
        }

        try {
            app.startActivity(ring);
            Log.i(TAG, "startActivity RingActivity requested");
        } catch (Exception e) {
            Log.w(TAG, "startActivity failed", e);
        }
    }

    private void postFallbackNotification(Context app, Intent ring, boolean test, boolean snooze, String label) {
        try {
            PendingIntent full = PendingIntent.getActivity(app, 7001, ring,
                    PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
            String title = Lunch.ALARM_CODE.equals(ring.getStringExtra(Scheduler.EXTRA_SHIFT)) ? "午休结束，该返岗了" : test ? "测试闹钟" : (snooze ? "稍后提醒" : "该起床了");
            String text;
            if (snooze) {
                text = "再提醒你一次" + (label == null ? "" : " · " + label);
            } else {
                text = label == null ? app.getString(R.string.app_name) : label;
            }
            Notification.Builder b = new Notification.Builder(app, Scheduler.ALARM_SOUND_CHANNEL_ID);
            b.setSmallIcon(R.drawable.ic_stat_whale)
                    .setContentTitle(title)
                    .setContentText(text)
                    .setCategory(Notification.CATEGORY_ALARM)
                    .setVisibility(Notification.VISIBILITY_PUBLIC)
                    .setOngoing(true)
                    .setAutoCancel(false)
                    .setFullScreenIntent(full, true)
                    .setContentIntent(full);
            NotificationManager nm = (NotificationManager) app.getSystemService(Context.NOTIFICATION_SERVICE);
            if (nm != null) nm.notify(Scheduler.NOTIF_ID, b.build());
        } catch (Exception e) {
            Log.w(TAG, "fallback notification failed", e);
        }
    }

    private static boolean isAppForeground(Context c) {
        try {
            ActivityManager am = (ActivityManager) c.getSystemService(Context.ACTIVITY_SERVICE);
            if (am == null) return false;
            List<ActivityManager.RunningAppProcessInfo> list = am.getRunningAppProcesses();
            if (list == null) return false;
            String pkg = c.getPackageName();
            for (ActivityManager.RunningAppProcessInfo p : list) {
                if (p.processName.equals(pkg) || p.processName.startsWith(pkg + ":")) {
                    return p.importance == ActivityManager.RunningAppProcessInfo.IMPORTANCE_FOREGROUND
                            || p.importance == ActivityManager.RunningAppProcessInfo.IMPORTANCE_VISIBLE;
                }
            }
        } catch (Exception ignored) {
        }
        return false;
    }
}
