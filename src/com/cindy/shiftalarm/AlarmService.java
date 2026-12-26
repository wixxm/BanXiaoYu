package com.cindy.shiftalarm;

import android.app.Notification;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.app.Service;
import android.content.Context;
import android.content.Intent;
import android.media.AudioAttributes;
import android.media.MediaPlayer;
import android.media.RingtoneManager;
import android.net.Uri;
import android.os.Build;
import android.os.Handler;
import android.os.IBinder;
import android.os.Looper;
import android.os.VibrationEffect;
import android.os.Vibrator;
import android.util.Log;

/**
 * 响铃前台服务：在 App 处于后台/锁屏时负责播放渐强铃声、震动和全屏通知，
 * 直到用户在响铃页醒来或选择稍后提醒。
 */
public class AlarmService extends Service {
    private static final String TAG = "ShiftAlarm";
    public static final String ACTION_START = "com.cindy.shiftalarm.action.START_RING";
    public static final String ACTION_STOP = "com.cindy.shiftalarm.action.STOP_RING";
    public static final String ACTION_SNOOZE = "com.cindy.shiftalarm.action.SNOOZE_RING";

    private static volatile boolean running = false;

    private MediaPlayer player;
    private Vibrator vibrator;
    private Handler handler;
    private float volume = 0.04f;
    private boolean strong;
    private String shiftCode;
    private String label;
    private boolean test;
    private boolean snooze;

    public static boolean isRunning() {
        return running;
    }

    public static void sendStop(Context c) {
        try {
            Intent i = new Intent(c, AlarmService.class).setAction(ACTION_STOP);
            c.startService(i);
        } catch (Exception ignored) {
        }
    }

    public static void sendSnooze(Context c, String shiftCode, String label) {
        try {
            Intent i = new Intent(c, AlarmService.class).setAction(ACTION_SNOOZE)
                    .putExtra(Scheduler.EXTRA_SHIFT, shiftCode)
                    .putExtra(Scheduler.EXTRA_LABEL, label);
            c.startService(i);
        } catch (Exception ignored) {
        }
    }

    private final Runnable ramp = new Runnable() {
        @Override
        public void run() {
            if (!running) return;
            if (player != null) {
                float step = strong ? 0.06f : ("gentle".equals(Store.get(AlarmService.this).mode) ? 0.028f : 0.04f);
                volume = Math.min(1f, volume + step);
                try {
                    player.setVolume(volume, volume);
                } catch (Exception ignored) {
                }
            }
            if (handler != null) handler.postDelayed(this, 500);
        }
    };

    @Override
    public IBinder onBind(Intent intent) {
        return null;
    }

    @Override
    public int onStartCommand(Intent intent, int flags, int startId) {
        if (intent == null) {
            stopRing();
            return START_NOT_STICKY;
        }
        String action = intent.getAction();
        if (ACTION_STOP.equals(action)) {
            stopRing();
            return START_NOT_STICKY;
        }
        if (ACTION_SNOOZE.equals(action)) {
            Scheduler.scheduleSnooze(this, 5 * 60_000L,
                    intent.getStringExtra(Scheduler.EXTRA_SHIFT),
                    intent.getStringExtra(Scheduler.EXTRA_LABEL));
            stopRing();
            return START_NOT_STICKY;
        }
        if (intent != null) {
            shiftCode = intent.getStringExtra(Scheduler.EXTRA_SHIFT);
            label = intent.getStringExtra(Scheduler.EXTRA_LABEL);
            test = intent.getBooleanExtra(Scheduler.EXTRA_TEST, false);
            snooze = intent.getBooleanExtra(Scheduler.EXTRA_SNOOZE, false);
        }
        if (running) {
            return START_NOT_STICKY;
        }
        running = true;
        handler = new Handler(Looper.getMainLooper());
        strong = "strong".equals(Store.get(this).mode);
        try {
            startForeground(Scheduler.NOTIF_ID, buildNotification());
            Log.i(TAG, "ring service foreground");
        } catch (Exception e) {
            Log.w(TAG, "startForeground failed", e);
        }
        startRinging();
        return START_NOT_STICKY;
    }

    private Notification buildNotification() {
        Intent ring = new Intent(this, RingActivity.class)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TOP
                        | Intent.FLAG_ACTIVITY_SINGLE_TOP)
                .putExtra(Scheduler.EXTRA_SHIFT, shiftCode)
                .putExtra(Scheduler.EXTRA_LABEL, label)
                .putExtra(Scheduler.EXTRA_TEST, test)
                .putExtra(Scheduler.EXTRA_SNOOZE, snooze);
        PendingIntent full = PendingIntent.getActivity(this, 7001, ring,
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
        String title = Lunch.ALARM_CODE.equals(shiftCode) ? "午休结束，该返岗了" : test ? "测试闹钟" : (snooze ? "稍后提醒" : "该起床了");
        String text;
        if (snooze) {
            text = "再提醒你一次" + (label == null ? "" : " · " + label);
        } else {
            text = label == null ? "倒班闹钟" : label;
        }
        Notification.Builder b = new Notification.Builder(this, Scheduler.CHANNEL_ID)
                .setSmallIcon(R.drawable.ic_stat_alarm)
                .setContentTitle(title)
                .setContentText(text)
                .setCategory(Notification.CATEGORY_ALARM)
                .setVisibility(Notification.VISIBILITY_PUBLIC)
                .setOngoing(true)
                .setAutoCancel(false)
                .setFullScreenIntent(full, true)
                .setContentIntent(full);
        if (Build.VERSION.SDK_INT >= 31) {
            b.setForegroundServiceBehavior(Notification.FOREGROUND_SERVICE_IMMEDIATE);
        }
        return b.build();
    }

    private void startRinging() {
        try {
            Uri uri = RingtoneManager.getDefaultUri(RingtoneManager.TYPE_ALARM);
            if (uri == null) uri = RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION);
            player = new MediaPlayer();
            player.setAudioAttributes(new AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_ALARM)
                    .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                    .build());
            player.setDataSource(this, uri);
            player.setLooping(true);
            player.prepare();
            volume = 0.04f;
            player.setVolume(volume, volume);
            player.start();
            handler.postDelayed(ramp, 400);
        } catch (Exception e) {
            releasePlayer();
        }
        if (Store.get(this).vibrate) {
            try {
                vibrator = (Vibrator) getSystemService(Context.VIBRATOR_SERVICE);
                if (vibrator != null && vibrator.hasVibrator()) {
                    long[] pattern = strong ? new long[]{0, 900, 300, 900, 300}
                            : new long[]{0, 600, 500, 600, 900};
                    vibrator.vibrate(VibrationEffect.createWaveform(pattern, 0));
                }
            } catch (Exception ignored) {
            }
        }
    }

    private void releasePlayer() {
        if (player != null) {
            try {
                player.stop();
            } catch (Exception ignored) {
            }
            try {
                player.release();
            } catch (Exception ignored) {
            }
            player = null;
        }
    }

    private void stopRing() {
        running = false;
        if (handler != null) handler.removeCallbacksAndMessages(null);
        releasePlayer();
        try {
            if (vibrator != null) vibrator.cancel();
        } catch (Exception ignored) {
        }
        try {
            stopForeground(STOP_FOREGROUND_REMOVE);
        } catch (Exception ignored) {
        }
        NotificationManager nm = (NotificationManager) getSystemService(Context.NOTIFICATION_SERVICE);
        if (nm != null) nm.cancel(Scheduler.NOTIF_ID);
        stopSelf();
    }

    @Override
    public void onDestroy() {
        running = false;
        if (handler != null) handler.removeCallbacksAndMessages(null);
        releasePlayer();
        try {
            if (vibrator != null) vibrator.cancel();
        } catch (Exception ignored) {
        }
        super.onDestroy();
    }
}
