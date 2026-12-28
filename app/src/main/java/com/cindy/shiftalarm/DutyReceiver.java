package com.cindy.shiftalarm;

import android.app.Notification;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;

/** 值班下班提醒：到值班下班时间发一条安静通知（不响铃、不全屏）。 */
public class DutyReceiver extends BroadcastReceiver {
    private static final int DUTY_NOTIF_ID = 4320;

    @Override
    public void onReceive(Context context, Intent intent) {
        if (intent == null || !Scheduler.ACTION_DUTY_END.equals(intent.getAction())) return;
        Context app = context.getApplicationContext();
        String name = intent.getStringExtra("name");
        String end = intent.getStringExtra("end");
        if (name == null || name.isEmpty()) name = "值班";
        Scheduler.ensureChannel(app);
        try {
            Intent open = new Intent(app, MainActivity.class)
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TOP);
            PendingIntent pi = PendingIntent.getActivity(app, 7200, open,
                    PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
            Notification.Builder b = new Notification.Builder(app, Scheduler.ATTENDANCE_CHANNEL_ID)
                    .setSmallIcon(R.drawable.ic_stat_whale)
                    .setContentTitle("值班下班时间到了")
                    .setContentText(name + (end == null ? "" : " · " + end + " 结束"))
                    .setContentIntent(pi)
                    .setAutoCancel(true)
                    .setOngoing(false);
            NotificationManager nm = (NotificationManager) app.getSystemService(Context.NOTIFICATION_SERVICE);
            if (nm != null) nm.notify(DUTY_NOTIF_ID, b.build());
        } catch (Exception ignored) {
        }
        // 继续排后续几次值班提醒
        Scheduler.scheduleDutyReminders(app);
    }
}
