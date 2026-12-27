package com.cindy.shiftalarm;

import android.content.Context;
import android.content.res.AssetFileDescriptor;
import android.media.AudioAttributes;
import android.media.AudioFocusRequest;
import android.media.AudioManager;
import android.media.MediaPlayer;
import android.media.RingtoneManager;
import android.media.ToneGenerator;
import android.net.Uri;
import android.os.Handler;
import android.os.Looper;
import android.os.PowerManager;
import android.os.SystemClock;
import android.util.Log;

/**
 * 闹钟发声器：优先播放系统闹钟铃声；失败时自动切到应用内置提示音；
 * 仍然失败则用 ToneGenerator 蜂鸣，避免某些系统铃声 URI 不可用时完全没声音。
 */
final class AlarmTone {
    private static final String TAG = "ShiftAlarm";
    private final Context app;
    private final Handler handler = new Handler(Looper.getMainLooper());
    private MediaPlayer player;
    private ToneGenerator tone;
    private PowerManager.WakeLock wakeLock;
    private AudioManager audioManager;
    private AudioFocusRequest focusRequest;
    private boolean strong;
    private boolean gentle;
    private float volume = 0.1f;
    private float startVolume = 0.1f;
    private long rampStart;
    private long rampDuration = 20000L;
    private boolean running;
    private boolean toneMode;

    AlarmTone(Context c) {
        app = c.getApplicationContext();
    }

    /** 闹钟音量过低时提高到至少约 60%，避免系统静音导致听不见。 */
    static void ensureAlarmVolume(Context c) {
        try {
            AudioManager am = (AudioManager) c.getSystemService(Context.AUDIO_SERVICE);
            if (am == null) return;
            int max = am.getStreamMaxVolume(AudioManager.STREAM_ALARM);
            int current = am.getStreamVolume(AudioManager.STREAM_ALARM);
            int floor = Math.max(1, Math.round(max * 0.6f));
            if (current < floor) am.setStreamVolume(AudioManager.STREAM_ALARM, floor, 0);
        } catch (Throwable ignored) {
        }
    }

    private static AudioAttributes alarmAttributes() {
        return new AudioAttributes.Builder()
                .setUsage(AudioAttributes.USAGE_ALARM)
                .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                .build();
    }

    private final Runnable ramp = new Runnable() {
        @Override
        public void run() {
            if (!running) return;
            if (toneMode) {
                playToneBurst();
                handler.postDelayed(this, 1800);
                return;
            }
            float elapsed = Math.max(0L, SystemClock.elapsedRealtime() - rampStart);
            float p = Math.min(1f, elapsed / (float) rampDuration);
            if (player != null) {
                // 由小到大平滑渐强：开始很轻，随后逐渐加快上升，到设定时长满音量。
                float curve = (float) Math.pow(p, 1.25);
                volume = Math.max(0.02f, Math.min(1f, startVolume + (1f - startVolume) * curve));
                try {
                    player.setVolume(volume, volume);
                } catch (Throwable ignored) {
                }
            }
            handler.postDelayed(this, p < 1f ? 300 : 1000);
        }
    };

    void start() {
        if (running) return;
        running = true;
        Store.State st = Store.get(app);
        strong = "strong".equals(st.mode);
        gentle = "gentle".equals(st.mode);
        ensureAlarmVolume(app);
        acquireWakeLock();
        acquireFocus();
        startVolume = strong ? 0.16f : (gentle ? 0.06f : 0.1f);
        rampDuration = strong ? 10000L : (gentle ? 35000L : 20000L);
        resetRamp();
        // 先用应用内置提示音，保证系统铃声 URI 不可用或被设为静音时仍能响。
        boolean ok = playBuiltIn();
        if (!ok) ok = playUri(RingtoneManager.getDefaultUri(RingtoneManager.TYPE_ALARM));
        if (!ok) ok = playUri(RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION));
        if (!ok) startToneFallback();
        handler.postDelayed(ramp, toneMode ? 1800 : 250);
    }

    private void resetRamp() {
        volume = startVolume;
        rampStart = SystemClock.elapsedRealtime();
    }

    private MediaPlayer newPlayer() {
        MediaPlayer mp = new MediaPlayer();
        mp.setAudioAttributes(alarmAttributes());
        mp.setOnErrorListener((m, what, extra) -> {
            Log.w(TAG, "ringtone error " + what + "/" + extra);
            handler.post(() -> {
                if (running && player == m) switchToBuiltIn();
            });
            return true;
        });
        return mp;
    }

    private boolean playUri(Uri uri) {
        if (uri == null) return false;
        MediaPlayer mp = null;
        try {
            mp = newPlayer();
            mp.setDataSource(app, uri);
            mp.setLooping(true);
            mp.prepare();
            mp.setVolume(volume, volume);
            mp.start();
            if (!mp.isPlaying()) {
                try {
                    mp.release();
                } catch (Throwable ignored) {
                }
                return false;
            }
            player = mp;
            toneMode = false;
            Log.i(TAG, "system ringtone started");
            return true;
        } catch (Throwable t) {
            Log.w(TAG, "system ringtone unavailable", t);
            if (mp != null) {
                try {
                    mp.release();
                } catch (Throwable ignored) {
                }
            }
            return false;
        }
    }

    private boolean playBuiltIn() {
        AssetFileDescriptor afd = null;
        MediaPlayer mp = null;
        try {
            afd = app.getResources().openRawResourceFd(R.raw.alarm_fallback);
            if (afd == null) return false;
            mp = newPlayer();
            mp.setDataSource(afd.getFileDescriptor(), afd.getStartOffset(), afd.getLength());
            mp.setLooping(true);
            mp.prepare();
            mp.setVolume(volume, volume);
            mp.start();
            if (!mp.isPlaying()) {
                try {
                    mp.release();
                } catch (Throwable ignored) {
                }
                return false;
            }
            player = mp;
            toneMode = false;
            Log.i(TAG, "built-in ringtone started");
            return true;
        } catch (Throwable t) {
            Log.w(TAG, "built-in ringtone failed", t);
            if (mp != null) {
                try {
                    mp.release();
                } catch (Throwable ignored) {
                }
            }
            return false;
        } finally {
            if (afd != null) {
                try {
                    afd.close();
                } catch (Throwable ignored) {
                }
            }
        }
    }

    private void switchToBuiltIn() {
        releasePlayer();
        resetRamp();
        if (!playBuiltIn()) startToneFallback();
    }

    private void startToneFallback() {
        try {
            tone = new ToneGenerator(AudioManager.STREAM_ALARM, 100);
            toneMode = true;
            playToneBurst();
        } catch (Throwable t) {
            Log.w(TAG, "tone fallback failed", t);
            tone = null;
            toneMode = false;
        }
    }

    private void playToneBurst() {
        if (tone == null) return;
        try {
            tone.startTone(ToneGenerator.TONE_CDMA_ALERT_CALL_GUARD, 1200);
        } catch (Throwable ignored) {
        }
    }

    private void acquireWakeLock() {
        try {
            PowerManager pm = (PowerManager) app.getSystemService(Context.POWER_SERVICE);
            if (pm == null) return;
            wakeLock = pm.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "ShiftAlarm:tone");
            wakeLock.setReferenceCounted(false);
            wakeLock.acquire();
        } catch (Throwable ignored) {
            wakeLock = null;
        }
    }

    private void acquireFocus() {
        try {
            audioManager = (AudioManager) app.getSystemService(Context.AUDIO_SERVICE);
            if (audioManager == null) return;
            focusRequest = new AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN_TRANSIENT)
                    .setAudioAttributes(alarmAttributes())
                    .setAcceptsDelayedFocusGain(false)
                    .build();
            audioManager.requestAudioFocus(focusRequest);
        } catch (Throwable ignored) {
        }
    }

    private void releasePlayer() {
        if (player != null) {
            try {
                player.stop();
            } catch (Throwable ignored) {
            }
            try {
                player.release();
            } catch (Throwable ignored) {
            }
            player = null;
        }
    }

    void stop() {
        running = false;
        handler.removeCallbacks(ramp);
        releasePlayer();
        if (tone != null) {
            try {
                tone.stopTone();
            } catch (Throwable ignored) {
            }
            try {
                tone.release();
            } catch (Throwable ignored) {
            }
            tone = null;
        }
        toneMode = false;
        if (wakeLock != null) {
            try {
                if (wakeLock.isHeld()) wakeLock.release();
            } catch (Throwable ignored) {
            }
            wakeLock = null;
        }
        try {
            if (audioManager != null && focusRequest != null) {
                audioManager.abandonAudioFocusRequest(focusRequest);
            }
        } catch (Throwable ignored) {
        }
        focusRequest = null;
        audioManager = null;
    }
}
