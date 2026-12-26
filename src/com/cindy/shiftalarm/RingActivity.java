package com.cindy.shiftalarm;

import android.app.Activity;
import android.app.NotificationManager;
import android.content.Context;
import android.content.Intent;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Insets;
import android.graphics.Paint;
import android.graphics.drawable.GradientDrawable;
import android.media.AudioAttributes;
import android.media.MediaPlayer;
import android.media.RingtoneManager;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.os.VibrationEffect;
import android.os.Vibrator;
import android.view.Gravity;
import android.view.View;
import android.view.WindowInsets;
import android.view.WindowInsetsController;
import android.view.WindowManager;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Random;

/** 响铃页：渐强铃声 + 震动 + 分级防睡过头挑战。 */
public class RingActivity extends Activity {
    private MediaPlayer player;
    private Vibrator vibrator;
    private final Handler handler = new Handler(Looper.getMainLooper());
    private final Random random = new Random();

    private float volume = 0.04f;
    private boolean strong = false;
    private int correctNeeded = 1;
    private int correctCount = 0;
    private int answer = 0;
    private boolean stopped = false;
    private boolean usingService = false;

    private String shiftCode;
    private String label;
    private boolean test;
    private boolean snooze;

    private TextView timeTv, question, progress, feedback;
    private final TextView[] optViews = new TextView[4];

    private final Runnable ramp = new Runnable() {
        @Override
        public void run() {
            if (stopped) return;
            if (player != null) {
                float step = strong ? 0.06f : ("gentle".equals(Store.get(RingActivity.this).mode) ? 0.028f : 0.04f);
                volume = Math.min(1f, volume + step);
                try {
                    player.setVolume(volume, volume);
                } catch (Exception ignored) {
                }
            }
            handler.postDelayed(this, 500);
        }
    };

    private final Runnable clockTick = new Runnable() {
        @Override
        public void run() {
            if (stopped) return;
            if (timeTv != null) timeTv.setText(Fmt.nowHm());
            handler.postDelayed(this, 15000);
        }
    };

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        if (Build.VERSION.SDK_INT >= 27) {
            setShowWhenLocked(true);
            setTurnScreenOn(true);
        }
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON
                | WindowManager.LayoutParams.FLAG_TURN_SCREEN_ON
                | WindowManager.LayoutParams.FLAG_SHOW_WHEN_LOCKED);
        getWindow().setStatusBarColor(Color.TRANSPARENT);
        getWindow().setNavigationBarColor(Color.TRANSPARENT);
        Ui.applySystemBars(this, false);

        readIntent(getIntent());
        usingService = AlarmService.isRunning();
        buildUi();
        if (!usingService) {
            // 前台响铃由页面自己播放；后台响铃由 AlarmService 播放
            startAlarm();
            NotificationManager nm = (NotificationManager) getSystemService(Context.NOTIFICATION_SERVICE);
            if (nm != null) nm.cancel(Scheduler.NOTIF_ID);
        }
        handler.post(clockTick);
    }

    @Override
    protected void onNewIntent(Intent intent) {
        super.onNewIntent(intent);
        setIntent(intent);
    }

    private void readIntent(Intent intent) {
        if (intent == null) return;
        shiftCode = intent.getStringExtra(Scheduler.EXTRA_SHIFT);
        label = intent.getStringExtra(Scheduler.EXTRA_LABEL);
        test = intent.getBooleanExtra(Scheduler.EXTRA_TEST, false);
        snooze = intent.getBooleanExtra(Scheduler.EXTRA_SNOOZE, false);
    }

    private void buildUi() {
        final Store.State st = Store.get(this);
        strong = "strong".equals(st.mode);
        correctNeeded = "gentle".equals(st.mode) ? 0 : (strong ? 3 : 1);

        final boolean lunch=Lunch.ALARM_CODE.equals(shiftCode);
        final Shift shift = lunch || shiftCode == null ? null : st.shiftById(shiftCode);


        FrameLayout root = new FrameLayout(this);
        root.setBackground(new Coast(Coast.Kind.RING));

        final LinearLayout col = new LinearLayout(this);
        col.setOrientation(LinearLayout.VERTICAL);
        col.setPadding(Ui.dp(26), Ui.dp(22), Ui.dp(26), Ui.dp(22));
        root.addView(col, new FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT));

        root.setOnApplyWindowInsetsListener((v, insets) -> {
            int top, bottom;
            if (Build.VERSION.SDK_INT >= 30) {
                Insets bars = insets.getInsets(WindowInsets.Type.systemBars());
                top = bars.top;
                bottom = bars.bottom;
            } else {
                top = insets.getSystemWindowInsetTop();
                bottom = insets.getSystemWindowInsetBottom();
            }
            col.setPadding(Ui.dp(26), Ui.dp(22) + top, Ui.dp(26), Ui.dp(22) + bottom);
            return insets;
        });

        // 顶部标签
        LinearLayout top = new LinearLayout(this);
        top.setOrientation(LinearLayout.HORIZONTAL);
        top.setGravity(Gravity.CENTER_VERTICAL);
        String chipText;
        if (lunch) {
            chipText=label;
        } else if (test) {
            chipText = "测试闹钟";
        } else if (snooze) {
            chipText = "稍后提醒" + (shift != null && shift.work ? " · " + shift.name : "");
        } else if (shift != null) {
            chipText = shift.work ? shift.name + " · " + shift.startText() + " 开始" : shift.name + "叫醒";
        } else {
            chipText = "倒班闹钟";
        }
        TextView chip = Ui.tv(this, chipText, 13, 0xFFFFFFFF, 1);
        chip.setBackground(Ui.strokeBg(0x26FFFFFF, 100,0x44FFFFFF,1));
        chip.setPadding(Ui.dp(14), Ui.dp(8), Ui.dp(14), Ui.dp(8));
        top.addView(chip);
        top.addView(new View(this), new LinearLayout.LayoutParams(0, 1, 1f));
        ImageView bell = new ImageView(this);
        bell.setImageResource(R.drawable.ic_bell);
        bell.setColorFilter(0xCCFFFFFF);
        top.addView(bell, new LinearLayout.LayoutParams(Ui.dp(20), Ui.dp(20)));
        col.addView(top);

        col.addView(Ui.spacer(this, 26));

        timeTv = Ui.tv(this, Fmt.nowHm(), 84, 0xFFFFFFFF, 1);
        timeTv.setLetterSpacing(-0.02f);
        timeTv.setIncludeFontPadding(false);
        col.addView(timeTv);

        String subLine = Fmt.full(LocalDate.now())
                + (lunch ? " · 午休结束，准备返岗" : test ? " · 测试一下响铃效果" : snooze ? " · 再给你 5 分钟" : " · 该起床啦");
        TextView dateTv = Ui.tv(this, subLine, 15, 0xCCFFFFFF, 0);
        LinearLayout.LayoutParams dlp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        dlp.topMargin = Ui.dp(6);
        col.addView(dateTv, dlp);

        col.addView(new View(this), new LinearLayout.LayoutParams(1, 0, 1f));

        if (correctNeeded == 0) {
            TextView msg = Ui.tv(this, "新的一天，慢慢醒来", 16, 0xE6FFFFFF, 0);
            msg.setGravity(Gravity.CENTER);
            col.addView(msg);
            TextView wake = Ui.tv(this, "我醒了", 20, Ui.BRAND, 1);
            wake.setGravity(Gravity.CENTER);
            wake.setBackground(Ui.rippleWith(Ui.bg(0xFFFFFFFF, 100)));
            wake.setClickable(true);
            wake.setFocusable(true);
            wake.setOnClickListener(v -> stopAndFinish());
            LinearLayout.LayoutParams wlp = new LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT, Ui.dp(64));
            wlp.topMargin = Ui.dp(24);
            col.addView(wake, wlp);
        } else {
            TextView hint = Ui.tv(this, correctNeeded == 1 ? "答对题目，闹钟就会停" : "连续答对 3 题，闹钟才会停",
                    13.5f, 0xCCFFFFFF, 0);
            hint.setGravity(Gravity.CENTER);
            col.addView(hint);

            progress = Ui.tv(this, "", 12, 0x99FFFFFF, 1);
            progress.setGravity(Gravity.CENTER);
            LinearLayout.LayoutParams plp = new LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
            plp.topMargin = Ui.dp(6);
            col.addView(progress, plp);
            progress.setVisibility(correctNeeded > 1 ? View.VISIBLE : View.GONE);

            question = Ui.tv(this, "", 42, 0xFFFFFFFF, 1);
            question.setGravity(Gravity.CENTER);
            LinearLayout.LayoutParams qlp = new LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
            qlp.topMargin = Ui.dp(10);
            col.addView(question, qlp);

            LinearLayout grid = new LinearLayout(this);
            grid.setOrientation(LinearLayout.VERTICAL);
            LinearLayout.LayoutParams glp = new LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
            glp.topMargin = Ui.dp(14);
            col.addView(grid, glp);

            for (int r = 0; r < 2; r++) {
                LinearLayout orow = new LinearLayout(this);
                orow.setOrientation(LinearLayout.HORIZONTAL);
                for (int c2 = 0; c2 < 2; c2++) {
                    final int idx = r * 2 + c2;
                    final TextView opt = Ui.tv(this, "", 24, 0xFFFFFFFF, 1);
                    opt.setGravity(Gravity.CENTER);
                    opt.setBackground(Ui.rippleWith(Ui.strokeBg(0x22FFFFFF, 20,0x44FFFFFF,1)));
                    opt.setClickable(true);
                    opt.setFocusable(true);
                    opt.setPadding(0, Ui.dp(15), 0, Ui.dp(15));
                    opt.setOnClickListener(v -> checkAnswer(opt));
                    optViews[idx] = opt;
                    LinearLayout.LayoutParams olp = new LinearLayout.LayoutParams(0,
                            LinearLayout.LayoutParams.WRAP_CONTENT, 1f);
                    olp.setMargins(Ui.dp(5), Ui.dp(5), Ui.dp(5), Ui.dp(5));
                    orow.addView(opt, olp);
                }
                grid.addView(orow, new LinearLayout.LayoutParams(
                        LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT));
            }

            feedback = Ui.tv(this, "", 14, 0xFFFFD27A, 1);
            feedback.setGravity(Gravity.CENTER);
            feedback.setMinHeight(Ui.dp(24));
            LinearLayout.LayoutParams flp = new LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
            flp.topMargin = Ui.dp(12);
            col.addView(feedback, flp);

            newQuestion();
        }

        if (st.snooze && !test && !lunch) {
            TextView snz = Ui.tv(this, "稍后提醒 5 分钟", 15, 0xE6FFFFFF, 0);
            snz.setGravity(Gravity.CENTER);
            snz.setBackground(Ui.rippleWith(Ui.bg(0x1FFFFFFF, 100)));
            snz.setClickable(true);
            snz.setFocusable(true);
            snz.setOnClickListener(v -> {
                finishAfterSnooze();
                Toast.makeText(this, "5 分钟后再叫你", Toast.LENGTH_SHORT).show();
            });
            LinearLayout.LayoutParams slp = new LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT, Ui.dp(48));
            slp.topMargin = Ui.dp(14);
            col.addView(snz, slp);
        }

        setContentView(root);
        if(Ui.motion()) {
            android.animation.ObjectAnimator wobble=android.animation.ObjectAnimator.ofFloat(bell,View.ROTATION,0,-19,15,-12,9,-6,0);
            wobble.setDuration(640);wobble.start();
            Ui.enter(timeTv,0);
        }
    }

    private void newQuestion() {
        int a = 11 + random.nextInt(9);
        int b = 3 + random.nextInt(7);
        answer = a * b;
        if (question != null) question.setText(a + " × " + b + " = ?");
        LinkedHashSet<Integer> set = new LinkedHashSet<>();
        set.add(answer);
        int guard = 0;
        while (set.size() < 4 && guard++ < 200) {
            int delta = random.nextInt(19) - 9;
            if (delta == 0) continue;
            int v = answer + delta;
            if (v > 0) set.add(v);
        }
        List<Integer> list = new ArrayList<>(set);
        Collections.shuffle(list, random);
        for (int i = 0; i < 4 && i < optViews.length; i++) {
            if (optViews[i] == null) continue;
            optViews[i].setText(String.valueOf(list.get(i)));
            optViews[i].setTag(list.get(i));
        }
        if (progress != null) {
            progress.setText("第 " + (correctCount + 1) + " / " + correctNeeded + " 题");
        }
    }

    private void checkAnswer(TextView opt) {
        if (stopped) return;
        Object tag = opt.getTag();
        if (!(tag instanceof Integer)) return;
        int val = (Integer) tag;
        if (val == answer) {
            correctCount++;
            if (correctCount >= correctNeeded) {
                if (feedback != null) feedback.setText("答对了，闹钟已关闭");
                stopAndFinish();
            } else {
                newQuestion();
                if (feedback != null) feedback.setText("答对了，继续下一题");
            }
        } else {
            if (correctNeeded > 1) {
                correctCount = 0;
                newQuestion();
            }
            if (feedback != null) feedback.setText("答错了，再试一次");
            try {
                if (vibrator != null) {
                    vibrator.vibrate(VibrationEffect.createOneShot(60, VibrationEffect.DEFAULT_AMPLITUDE));
                }
            } catch (Exception ignored) {
            }
        }
    }

    private void startAlarm() {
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

    private void stopAndFinish() {
        if (stopped) return;
        stopped = true;
        if (usingService) {
            AlarmService.sendStop(this);
        } else {
            NotificationManager nm = (NotificationManager) getSystemService(Context.NOTIFICATION_SERVICE);
            if (nm != null) nm.cancel(Scheduler.NOTIF_ID);
        }
        finishLocal();
    }

    private void finishAfterSnooze() {
        if (stopped) return;
        stopped = true;
        if (usingService) {
            AlarmService.sendSnooze(this, shiftCode, label);
        } else {
            Scheduler.scheduleSnooze(this, 5 * 60_000L, shiftCode, label);
        }
        finishLocal();
    }

    private void finishLocal() {
        handler.removeCallbacksAndMessages(null);
        releasePlayer();
        try {
            if (vibrator != null) vibrator.cancel();
        } catch (Exception ignored) {
        }
        finish();
    }

    @Override
    public void onBackPressed() {
        Toast.makeText(this, correctNeeded == 0 ? "点「我醒了」关闭闹钟" : "答对题目才能关闭闹钟",
                Toast.LENGTH_SHORT).show();
    }

    @Override
    protected void onDestroy() {
        stopped = true;
        handler.removeCallbacksAndMessages(null);
        releasePlayer();
        try {
            if (vibrator != null) vibrator.cancel();
        } catch (Exception ignored) {
        }
        super.onDestroy();
    }
}
