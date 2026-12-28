package com.cindy.shiftalarm;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.RectF;
import android.view.View;
import android.widget.Checkable;

/** 自绘开关：粗一点的胶囊轨道 + 白色滑块，开启时品牌色。 */
public class ToggleView extends View implements Checkable {
    public interface OnChange {
        void onChanged(boolean checked);
    }

    private final android.animation.ArgbEvaluator blend=new android.animation.ArgbEvaluator();
    private boolean checked;
    private float value;
    private android.animation.ValueAnimator slide;
    private OnChange listener;
    private final Paint track = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint thumb = new Paint(Paint.ANTI_ALIAS_FLAG);

    public ToggleView(Context c, boolean checked) {
        super(c);
        this.checked = checked;
        value=checked?1:0;
        setClickable(true);
        setFocusable(true);
        setBackground(Ui.rippleClear());
        setContentDescription(checked ? "已开启" : "已关闭");
        setOnClickListener(v -> toggle());
        setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_YES);
        track.setColor(Ui.BRAND);
        thumb.setColor(0xFFFFFFFF);
    }

    public void setOnChangeListener(OnChange l) {
        this.listener = l;
    }

    @Override
    public boolean isChecked() {
        return checked;
    }

    @Override public void setChecked(boolean v) {
        if(checked==v)return;
        checked=v;
        if(isLaidOut()) glide(value); else value=v?1:0;
        invalidate();
    }
    private void glide(float start) {
        if(slide!=null)slide.cancel();
        float end=checked?1:0;
        if(!Ui.motion()) {value=end;invalidate();return;}
        value=start;
        slide=android.animation.ValueAnimator.ofFloat(start,end);
        slide.setInterpolator(Ui.EASE);slide.setDuration(210);
        slide.addUpdateListener(a->{value=(Float)a.getAnimatedValue();invalidate();});
        slide.start();
    }
    @Override public void toggle() {
        float start=value;
        View root=getRootView();CharSequence key=getContentDescription();
        setChecked(!checked);
        if(listener!=null) listener.onChanged(checked);
        // Some settings rebuild their card as soon as the preference is committed.
        if(!isAttachedToWindow() && key!=null && root.isAttachedToWindow()) {
            java.util.ArrayList<View> matches=new java.util.ArrayList<>();
            root.findViewsWithText(matches,key,View.FIND_VIEWS_WITH_CONTENT_DESCRIPTION);
            for(View item:matches) if(item instanceof ToggleView && key.equals(item.getContentDescription())
                    && ((ToggleView)item).checked==checked) { ((ToggleView)item).glide(start); break; }
        }
    }
    @Override public void onInitializeAccessibilityNodeInfo(android.view.accessibility.AccessibilityNodeInfo info) {
        super.onInitializeAccessibilityNodeInfo(info);
        info.setClassName("android.widget.Switch");info.setCheckable(true);info.setChecked(checked);
    }
    @Override protected void onDetachedFromWindow() {
        if (slide!=null)slide.cancel();
        value=checked?1:0;super.onDetachedFromWindow();
    }

    @Override
    protected void onMeasure(int widthMeasureSpec, int heightMeasureSpec) {
        setMeasuredDimension(resolveSize(Ui.dp(45), widthMeasureSpec),
                resolveSize(Ui.dp(27), heightMeasureSpec));
    }

    @Override
    protected void onDraw(Canvas canvas) {
        float w = getWidth(), h = getHeight();
        float r = h / 2f;
        track.setColor((Integer)blend.evaluate(value,Ui.dark?0xFF526987:0xFFB8C9DB,0xFFF47B4E));
        canvas.drawRoundRect(new RectF(0, 0, w, h), r, r, track);
        float thumbR = h / 2f - Ui.dp(3);
        float cx = r+(w-2*r)*value;
        canvas.drawCircle(cx, h / 2f, thumbR, thumb);
    }
}
