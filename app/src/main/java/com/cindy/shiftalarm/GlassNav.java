package com.cindy.shiftalarm;

import android.animation.ValueAnimator;
import android.annotation.TargetApi;
import android.content.Context;
import android.graphics.*;
import android.graphics.drawable.GradientDrawable;
import android.os.Build;
import android.view.View;
import android.widget.LinearLayout;

/** Blur just the strip behind the floating navigation. The page is a sibling, never a parent. */
final class GlassNav extends LinearLayout {
    private final View page;
    private final GradientDrawable frost=Ui.glass(34,true);
    private final GradientDrawable selected=Ui.gradient(Ui.dark?0xFF215961:0xFF214954,Ui.dark?0xFF0A3E43:0xFF0A2936);
    private final Path clip=new Path();
    private final int[] local=new int[2],other=new int[2];
    private float position=0;
    private ValueAnimator motion;
    private Blur blur;
    private boolean dirty=true;
    private boolean blurFailed=false;
    private static final boolean BLUR_SUPPORTED=Ui.glassBlurSupported();
    GlassNav(Context context,View page) {
        super(context);this.page=page;
        setOrientation(HORIZONTAL);
        setBackground(Ui.bg(Ui.dark?0x20102141:0x40FFFFFF,34));
        setElevation(Ui.dp(9));
        if(Build.VERSION.SDK_INT>=28) {
            setOutlineAmbientShadowColor(0xFF144855);
            setOutlineSpotShadowColor(0xFF235D66);
        }
        setClipToOutline(true);
        setWillNotDraw(false);
    }
    void refreshGlass() { dirty=true;invalidate(); }
    void select(int index,boolean animated) {
        if (motion!=null) motion.cancel();
        if (!animated || !Ui.motion()) { position=index; invalidate(); return; }
        motion=ValueAnimator.ofFloat(position,index);
        motion.setInterpolator(Ui.EASE);
        motion.setDuration(400);
        motion.addUpdateListener(a->{position=(Float)a.getAnimatedValue();invalidate();});
        motion.start();
    }
    @Override protected void onSizeChanged(int w,int h,int oldW,int oldH) {
        super.onSizeChanged(w,h,oldW,oldH);
        frost.setBounds(0,0,w,h);clip.reset();
        clip.addRoundRect(0,0,w,h,h/2f,h/2f,Path.Direction.CW);
        dirty=true;
    }
    @Override protected void onDraw(Canvas canvas) {
        super.onDraw(canvas);
        if (BLUR_SUPPORTED && !blurFailed && canvas.isHardwareAccelerated()) {
            int save=canvas.save();
            try {
                if(blur==null) blur=new Blur();
                canvas.clipPath(clip);
                if(dirty || !blur.ready()) {
                    getLocationInWindow(local);page.getLocationInWindow(other);
                    blur.record(page,getWidth(),getHeight(),local[0]-other[0],local[1]-other[1]);
                    dirty=false;
                }
                blur.render(canvas);
            } catch (Throwable t) {
                blurFailed=true;blur=null;
                CrashLog.note(getContext(),t,"导航背景模糊");
            } finally {
                canvas.restoreToCount(save);
            }
        }
        frost.draw(canvas);
        if(getChildCount()>0) {
            float step=(getWidth()-getPaddingLeft()-getPaddingRight())/(float)getChildCount();
            float left=getPaddingLeft()+step*position;
            float wave=(float)Math.abs(Math.sin(position*Math.PI));
            selected.setBounds(Math.round(left-wave*step*.07f),getPaddingTop()+Math.round(wave*Ui.dp(2)),Math.round(left+step+wave*step*.07f),getHeight()-getPaddingBottom()-Math.round(wave*Ui.dp(2)));
            selected.draw(canvas);
        }
    }
    @Override protected void onDetachedFromWindow() {
        if(motion!=null) motion.cancel();
        blur=null;
        super.onDetachedFromWindow();
    }
    @TargetApi(31) private static final class Blur {
        private final RenderNode layer=new RenderNode("Navigation frost");
        private final int bleed=Ui.dp(10);
        Blur() {
            layer.setRenderEffect(RenderEffect.createBlurEffect(Ui.dp(10),Ui.dp(10),Shader.TileMode.CLAMP));
        }
        boolean ready(){return layer.hasDisplayList();}
        void record(View page,int width,int height,int x,int y) {
            layer.setPosition(-bleed,-bleed,width+bleed,height+bleed);
            RecordingCanvas canvas=layer.beginRecording();
            try {
                canvas.translate(bleed-x,bleed-y);
                page.draw(canvas);
            } finally {layer.endRecording();}
        }
        void render(Canvas canvas){canvas.drawRenderNode(layer);}
    }
}
