package com.cindy.shiftalarm;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Matrix;
import android.graphics.Paint;
import android.graphics.RectF;
import android.graphics.SweepGradient;
import android.graphics.Typeface;
import android.view.View;

import java.util.ArrayList;
import java.util.List;

/**
 * 24 小时工时圆环（苹果健康风格）：
 * - 深蓝渐变：在公司范围内（在岗）
 * - 浅蓝：外出但仍在上班时间内（默认计入工作时长）
 * - 灰色底轨：下班后的空档 / 未计入时段
 * 12 点方向为 00:00，顺时针一圈 24 小时。
 */
public class DayRingView extends View {
    private final boolean big;
    private float amount=1;
    private android.animation.ValueAnimator sweepIn;
    void reveal() {
        if(!big || !Ui.motion())return;
        if(sweepIn!=null)sweepIn.cancel();
        sweepIn=android.animation.ValueAnimator.ofFloat(0,1);
        sweepIn.setDuration(580);sweepIn.setInterpolator(Ui.EASE);
        sweepIn.addUpdateListener(a->{amount=(float)a.getAnimatedValue();invalidate();});
        sweepIn.start();
    }
    @Override protected void onDetachedFromWindow() {
        if(sweepIn!=null)sweepIn.cancel();
        amount=1;super.onDetachedFromWindow();
    }
    private final List<float[]> presence = new ArrayList<>();
    private final List<float[]> away = new ArrayList<>();
    private final List<float[]> lunch=new ArrayList<>();
    private final Paint track = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint arc = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint awayPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint tick = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint label = new Paint(Paint.ANTI_ALIAS_FLAG);
    private SweepGradient shader;
    private float shaderW, shaderH;

    public static final int BLUE_DARK = 0xFF2F6BF0;
    public static final int BLUE_LIGHT = 0xFF92CFFF;
    public static final int GRAY_TRACK = 0xFFDDE9EF;

    public DayRingView(Context c, boolean big) {
        super(c);
        this.big = big;
        track.setStyle(Paint.Style.STROKE);
        arc.setStyle(Paint.Style.STROKE);
        awayPaint.setStyle(Paint.Style.STROKE);
        tick.setStyle(Paint.Style.STROKE);
        tick.setStrokeCap(Paint.Cap.BUTT);
        label.setTextAlign(Paint.Align.CENTER);
        label.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
        if (big) {
            float sw = Ui.dp(9);
            track.setStrokeWidth(sw);
            track.setColor(Ui.dark?0xFF3F5F7C:0xFFC9DFE8);
            track.setStrokeCap(Paint.Cap.BUTT);
            arc.setStrokeWidth(sw);
            arc.setStrokeCap(Paint.Cap.BUTT);
            awayPaint.setStrokeWidth(sw);
            awayPaint.setStrokeCap(Paint.Cap.BUTT);
            awayPaint.setColor(BLUE_LIGHT);
            tick.setStrokeWidth(Ui.dp(1.5f));
            tick.setColor(0xFF9DB4BF);
            label.setTextSize(Ui.dp(10));
            label.setColor(Ui.MUTED);
        } else {
            float sw = Ui.dp(2.5f);
            track.setStrokeWidth(sw);
            track.setColor(Ui.dark?0xFF436083:0xFFE1E5EC);
            arc.setStrokeWidth(sw);
            arc.setStrokeCap(Paint.Cap.BUTT);
            awayPaint.setStrokeWidth(sw);
            awayPaint.setStrokeCap(Paint.Cap.BUTT);
            awayPaint.setColor(BLUE_LIGHT);
        }
    }

    public void setLunch(List<float[]> periods) {
        lunch.clear();
        lunch.addAll(periods);
        invalidate();
    }

    public void setIntervals(List<float[]> presenceIntervals, List<float[]> awayIntervals) {
        presence.clear();
        away.clear();
        if (presenceIntervals != null) {
            for (float[] s : presenceIntervals) {
                if (s != null && s.length >= 2 && s[1] > s[0]) presence.add(new float[]{s[0], s[1]});
            }
        }
        if (awayIntervals != null) {
            for (float[] s : awayIntervals) {
                if (s != null && s.length >= 2 && s[1] > s[0]) away.add(new float[]{s[0], s[1]});
            }
        }
        invalidate();
    }

    @Override
    protected void onDraw(Canvas canvas) {
        float w = getWidth(), h = getHeight();
        if (w == 0 || h == 0) return;
        float cx = w / 2f, cy = h / 2f;
        float R;
        if (big) {
            R = Math.min(w, h) / 2f - Ui.dp(22);
        } else {
            R = Math.min(w, h) / 2f - arc.getStrokeWidth() / 2f - Ui.dp(0.5f);
        }
        if (R <= 0) return;

        // 灰色底轨 = 下班后的空档
        canvas.drawCircle(cx, cy, R, track);

        if (big) {
            float swHalf = arc.getStrokeWidth() / 2f;
            for (int hr = 0; hr < 24; hr++) {
                double a = Math.toRadians(hr * 15.0 - 90.0);
                float r1 = R + swHalf + Ui.dp(3);
                float r2 = r1 + (hr % 6 == 0 ? Ui.dp(4.5f) : Ui.dp(2f));
                float cos = (float) Math.cos(a), sin = (float) Math.sin(a);
                canvas.drawLine(cx + cos * r1, cy + sin * r1, cx + cos * r2, cy + sin * r2, tick);
            }
            String[] names = {"00", "06", "12", "18"};
            float labelR = R + swHalf + Ui.dp(12);
            float baseline = -(label.ascent() + label.descent()) / 2f;
            for (int i = 0; i < 4; i++) {
                double a = Math.toRadians(i * 90.0 - 90.0);
                float x = cx + (float) Math.cos(a) * labelR;
                float y = cy + (float) Math.sin(a) * labelR + baseline;
                canvas.drawText(names[i], x, y, label);
            }
        }

        RectF oval = new RectF(cx - R, cy - R, cx + R, cy + R);

        // 浅蓝：中途外出但计入上班
        for (float[] s : away) {
            float startMin = Math.max(0f, Math.min(1440f, s[0]));
            float endMin = Math.max(0f, Math.min(1440f, s[1]));
            if (endMin <= startMin) continue;
            float startAngle = -90f + startMin / 1440f * 360f;
            float sweep = (endMin - startMin) / 1440f * 360f;
            canvas.drawArc(oval, startAngle, sweep*amount, false, awayPaint);
        }

        awayPaint.setColor(Lunch.COLOR);
        for(float[] interval:lunch) {
            canvas.drawArc(oval,-90+interval[0]/4,(interval[1]-interval[0])*amount/4,false,awayPaint);
        }
        awayPaint.setColor(BLUE_LIGHT);

        // 深蓝渐变：在公司范围内（在岗）
        if (!presence.isEmpty()) {
            if (big) {
                if (shader == null || shaderW != w || shaderH != h) {
                    shaderW = w;
                    shaderH = h;
                    shader = new SweepGradient(cx, cy,
                            new int[]{0xFF488DFF, BLUE_DARK, 0xFF528EFA, 0xFF488DFF},
                            new float[]{0f, 0.35f, 0.7f, 1f});
                    Matrix m = new Matrix();
                    m.setRotate(-90, cx, cy);
                    shader.setLocalMatrix(m);
                }
                arc.setShader(shader);
            } else {
                arc.setShader(null);
                arc.setColor(BLUE_DARK);
            }
            for (float[] s : presence) {
                float startMin = Math.max(0f, Math.min(1440f, s[0]));
                float endMin = Math.max(0f, Math.min(1440f, s[1]));
                if (endMin <= startMin) continue;
                float startAngle = -90f + startMin / 1440f * 360f;
                float sweep = (endMin - startMin) / 1440f * 360f;
                canvas.drawArc(oval, startAngle, sweep*amount, false, arc);
            }
        }
    }
}
