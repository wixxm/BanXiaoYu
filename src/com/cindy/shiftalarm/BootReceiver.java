package com.cindy.shiftalarm;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.util.Log;

/** Restore user-enabled alarms and attendance after unlock, updates and clock changes. */
public class BootReceiver extends BroadcastReceiver {
    @Override public void onReceive(Context context, Intent intent) {
        String action = intent == null ? null : intent.getAction();
        if (!Intent.ACTION_BOOT_COMPLETED.equals(action) && !Intent.ACTION_MY_PACKAGE_REPLACED.equals(action)
                && !Intent.ACTION_TIME_CHANGED.equals(action) && !Intent.ACTION_TIMEZONE_CHANGED.equals(action)) return;
        Context app = context.getApplicationContext();
        try { Scheduler.scheduleAll(app); }
        catch (RuntimeException e) { Log.w("ShiftAlarm", "Alarm restore failed",e); }
        AttendanceReceiver.recover(app,action);
    }
}
