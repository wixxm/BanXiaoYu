package com.cindy.shiftalarm;

import android.content.Context;
import android.content.res.ColorStateList;
import android.content.res.Resources;
import android.graphics.Typeface;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.RippleDrawable;
import android.view.Gravity;
import android.view.View;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.Switch;
import android.widget.TextView;

/** 一些小的界面工具：颜色、圆角、文字、图标按钮。 */
public final class Ui {
    static boolean dark;
    public static int BG,SURFACE,INK,INK_SOFT,MUTED,HAIR,BRAND,BRAND_SOFT,SOFT,GREEN_DARK,ACCENT;
    public static final int AMBER=0xFFFF9F43;
    static { palette(false); }
    static void load(Context c){palette(c.getSharedPreferences("appearance",0).getBoolean("night",false));}
    static void palette(boolean night){
        dark=night;
        BG=night?0xFF11243B:0xFFE1EFF9; SURFACE=night?0xFF20344D:0xFFFFFFFF;
        INK=night?0xFFF2F7FF:0xFF122C47; INK_SOFT=night?0xFFDEEBFC:0xFF284562;
        MUTED=night?0xFFBCD1E4:0xFF4F647D; HAIR=night?0x30D1E8FF:0x1D305279;
        BRAND=night?0xFF88E7D6:0xFF006E66; BRAND_SOFT=night?0x45247678:0xAEAEE7DF;
        SOFT=night?0x25BDD7FF:0xAEECF5FD; GREEN_DARK=night?0xFF83D8BC:0xFF157760;
        ACCENT=night?0xFFFFAF80:0xFFBB471E;
    }
    static View theme(Context c){
        FrameLayout b=iconButton(c,dark?R.drawable.ic_sun:R.drawable.ic_moon,INK,SOFT,40);
        b.setBackground(rippleWith(glass(21,false)));b.setContentDescription(dark?"切换浅色外观":"切换深色外观");
        b.setOnClickListener(v->((MainActivity)c).toggleNight());return b;
    }
    static TextView number(Context c,String text,float size){
        TextView t=tv(c,text,size,INK,2);t.setIncludeFontPadding(false);t.setLetterSpacing(-.04f);
        t.setTypeface(android.graphics.Typeface.create("sans-serif-medium",0));t.setSingleLine();return t;
    }
    private static final Typeface REG = Typeface.create("sans-serif", Typeface.NORMAL);
    private static final Typeface MED = Typeface.create("sans-serif-medium", Typeface.NORMAL);
    private static final Typeface BOLD = Typeface.create("sans-serif", Typeface.BOLD);

    private Ui() {}
    static final android.view.animation.Interpolator EASE=new android.view.animation.PathInterpolator(.21f,.82f,.24f,1f);
    static boolean motion() {return android.animation.ValueAnimator.areAnimatorsEnabled();}
    /** RenderNode 背景模糊在部分小米/HyperOS 机型上不稳定，这些机型只用渐变磨砂。 */
    static boolean glassBlurSupported() {
        if (android.os.Build.VERSION.SDK_INT < 31) return false;
        String id = (android.os.Build.MANUFACTURER + " " + android.os.Build.BRAND + " "
                + android.os.Build.MODEL + " " + android.os.Build.HARDWARE + " "
                + android.os.Build.DISPLAY + " " + android.os.Build.FINGERPRINT)
                .toLowerCase(java.util.Locale.ROOT);
        return !(id.contains("xiaomi") || id.contains("redmi") || id.contains("poco")
                || id.contains("miui") || id.contains("hyperos") || id.contains("blackshark"));
    }
    /** 安全设置状态栏/导航栏图标深浅：先确保 DecorView 已创建，避开 Android 17 上未建 DecorView 时取 InsetsController 的空指针。 */
    public static void applySystemBars(android.app.Activity activity, boolean light) {
        if (activity == null) return;
        if(dark) light=false;
        try {
            android.view.Window window = activity.getWindow();
            if (window == null) return;
            android.view.View decor = window.getDecorView();
            if (decor == null) return;
            if (android.os.Build.VERSION.SDK_INT >= 30) {
                int mask = android.view.WindowInsetsController.APPEARANCE_LIGHT_STATUS_BARS
                        | android.view.WindowInsetsController.APPEARANCE_LIGHT_NAVIGATION_BARS;
                android.view.WindowInsetsController ctl = null;
                try {
                    ctl = decor.getWindowInsetsController();
                } catch (Throwable ignored) {
                }
                if (ctl == null) {
                    try {
                        ctl = window.getInsetsController();
                    } catch (Throwable ignored) {
                    }
                }
                if (ctl != null) ctl.setSystemBarsAppearance(light ? mask : 0, mask);
            } else {
                int flags = light ? (android.view.View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR
                        | android.view.View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR) : 0;
                decor.setSystemUiVisibility(flags);
            }
        } catch (Throwable ignored) {
        }
    }

    static GradientDrawable glass(int radius,boolean bar) {
        int[] tones=dark?(bar?new int[]{0xFA30455D,0xF01B304C,0xF4263453}:new int[]{0xD8385375,0xC11B3655,0xC0283756})
                :(bar?new int[]{0xFAFFFFFF,0xE4F1FAFF,0xF1F3F4FF}:new int[]{0xF6FFFFFF,0xBCEFF8FF,0xC0FFF7F3});
        GradientDrawable glass=new GradientDrawable(GradientDrawable.Orientation.TL_BR,tones);
        glass.setStroke(dp(.85f),dark?0x50E2F1FF:0xEFFFFFFF);
        glass.setCornerRadius(dp(radius));
        return glass;
    }
    static void press(View view) {
        if(!motion()) return;
        try {
            android.animation.StateListAnimator changes=new android.animation.StateListAnimator();
            int[][] states={{android.R.attr.state_pressed,android.R.attr.state_enabled},{}};
            for(int i=0;i<states.length;i++) {
                float target=i==0?.974f:1;
                android.animation.ObjectAnimator a=android.animation.ObjectAnimator.ofPropertyValuesHolder(view,
                        android.animation.PropertyValuesHolder.ofFloat(View.SCALE_X,target),
                        android.animation.PropertyValuesHolder.ofFloat(View.SCALE_Y,target));
                a.setDuration(i==0?90:185);a.setInterpolator(EASE);
                changes.addState(states[i],a);
            }
            view.setStateListAnimator(changes);
        } catch (Throwable ignored) {
        }
    }
    static void enter(View v,int direction) {
        v.animate().cancel();
        if(!motion()){v.setAlpha(1);v.setTranslationX(0);v.setTranslationY(0);return;}
        v.setTranslationX(dp(15)*direction);v.setTranslationY(direction==0?dp(10):0);v.setAlpha(.35f);
        v.animate().translationX(0).translationY(0).alpha(1).setDuration(320).setInterpolator(EASE).start();
    }
    static void shadow(View v) {
        v.setElevation(dp(3));
        if(android.os.Build.VERSION.SDK_INT>=28) {
            v.setOutlineAmbientShadowColor(0xFF266676);v.setOutlineSpotShadowColor(0xFF7DA6B1);
        }
    }

    public static int dp(float v) {
        return Math.round(v * Resources.getSystem().getDisplayMetrics().density);
    }

    public static GradientDrawable bg(int color, float radiusDp) {
        GradientDrawable d = new GradientDrawable();
        d.setColor(color);
        d.setCornerRadius(dp(radiusDp));
        return d;
    }

    public static GradientDrawable strokeBg(int fill, float radiusDp, int strokeColor, float strokeDp) {
        GradientDrawable d = new GradientDrawable();
        d.setColor(fill);
        d.setCornerRadius(dp(radiusDp));
        d.setStroke(dp(strokeDp), strokeColor);
        return d;
    }

    public static GradientDrawable oval(int color) {
        GradientDrawable d = new GradientDrawable();
        d.setShape(GradientDrawable.OVAL);
        d.setColor(color);
        return d;
    }

    public static GradientDrawable gradient(int start, int end) {
        GradientDrawable d = new GradientDrawable(GradientDrawable.Orientation.TL_BR, new int[]{start, end});
        d.setCornerRadius(dp(28));
        return d;
    }

    public static Drawable rippleWith(Drawable content) {
        return new RippleDrawable(ColorStateList.valueOf(0x1F000000), content, null);
    }

    public static Drawable rippleClear() {
        return new RippleDrawable(ColorStateList.valueOf(0x1F000000), null, null);
    }

    /** 给现有背景加一层点击水波纹。 */
    public static void tap(View v) {
        v.setBackground(rippleWith(v.getBackground()));
        press(v);
    }

    /** Keep the user's swatch for fills and deepen only pale text on light cards. */
    static int readable(int color) {
        if(dark){
            while(android.graphics.Color.luminance(color)<.45) color=android.graphics.Color.rgb((android.graphics.Color.red(color)+255)/2,(android.graphics.Color.green(color)+255)/2,(android.graphics.Color.blue(color)+255)/2);
            return color;
        }
        while (android.graphics.Color.luminance(color)>.18) {
            color=android.graphics.Color.rgb((int)(android.graphics.Color.red(color)*.89),
                    (int)(android.graphics.Color.green(color)*.89),(int)(android.graphics.Color.blue(color)*.89));
        }
        return color;
    }
    public static Typeface tf(int style) {
        if (style == 1) return MED;
        if (style == 2) return BOLD;
        return REG;
    }

    public static TextView tv(Context c, CharSequence text, float sizeSp, int color, int style) {
        TextView t = new TextView(c);
        t.setText(text);
        t.setTextSize(sizeSp);
        t.setTextColor(color);
        t.setTypeface(tf(style));
        if (sizeSp>=24) t.setLetterSpacing(-.016f);
        if (sizeSp>=14) t.setFontFeatureSettings("tnum");
        return t;
    }

    public static TextView tv(Context c, CharSequence text, float sizeSp, int color, boolean medium) {
        return tv(c, text, sizeSp, color, medium ? 1 : 0);
    }

    /** 白色圆角卡片容器（竖向）。 */
    public static LinearLayout card(Context c) {
        LinearLayout v = new LinearLayout(c);
        v.setOrientation(LinearLayout.VERTICAL);
        v.setBackground(glass(25,false));
        shadow(v);
        return v;
    }

    /** 圆角方块里放一个着色图标。 */
    public static FrameLayout iconBox(Context c, int iconRes, int tint, int bgColor, int sizeDp, int radiusDp) {
        FrameLayout box = new FrameLayout(c);
        box.setBackground(bg(bgColor, radiusDp));
        ImageView iv = new ImageView(c);
        iv.setImageResource(iconRes);
        iv.setColorFilter(tint);
        int s = dp(sizeDp * 0.5f);
        box.addView(iv, new FrameLayout.LayoutParams(s, s, Gravity.CENTER));
        box.setLayoutParams(new LinearLayout.LayoutParams(dp(sizeDp), dp(sizeDp)));
        return box;
    }

    /** 圆形图标按钮。 */
    public static FrameLayout iconButton(Context c, int iconRes, int tint, int bgColor, int sizeDp) {
        FrameLayout box = new FrameLayout(c);
        box.setBackground(rippleWith(oval(bgColor)));
        ImageView iv = new ImageView(c);
        iv.setImageResource(iconRes);
        iv.setColorFilter(tint);
        int s = dp(sizeDp * 0.46f);
        box.addView(iv, new FrameLayout.LayoutParams(s, s, Gravity.CENTER));
        box.setLayoutParams(new LinearLayout.LayoutParams(dp(sizeDp), dp(sizeDp)));
        press(box);
        box.setClickable(true);
        box.setFocusable(true);
        return box;
    }

    /** 圆形小按钮，用于步进器（− / +）。 */
    public static TextView circleBtn(Context c, String symbol) {
        TextView t = new TextView(c);
        t.setText(symbol);
        press(t);
        t.setTextSize(20);
        t.setTextColor(INK);
        t.setTypeface(MED);
        t.setGravity(Gravity.CENTER);
        t.setBackground(rippleWith(bg(SOFT, 100)));
        t.setLayoutParams(new LinearLayout.LayoutParams(dp(38), dp(38)));
        t.setClickable(true);
        t.setFocusable(true);
        return t;
    }

    public static Switch toggle(Context c, boolean checked) {
        Switch s = new Switch(c);
        s.setChecked(checked);
        int[][] states = new int[][]{{android.R.attr.state_checked}, new int[]{}};
        s.setThumbTintList(new ColorStateList(states, new int[]{0xFFFFFFFF, 0xFFFFFFFF}));
        s.setTrackTintList(new ColorStateList(states, new int[]{BRAND, 0xFFD8D6CF}));
        return s;
    }

    public static View spacer(Context c, float hDp) {
        View v = new View(c);
        v.setLayoutParams(new LinearLayout.LayoutParams(1, dp(hDp)));
        return v;
    }

    public static View hairline(Context c) {
        View v = new View(c);
        v.setBackgroundColor(HAIR);
        v.setLayoutParams(new LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, dp(1)));
        return v;
    }

    public static LinearLayout.LayoutParams lp(int w, int h) {
        return new LinearLayout.LayoutParams(w, h);
    }

    public static LinearLayout.LayoutParams lp(int w, int h, int weight) {
        return new LinearLayout.LayoutParams(w, h, weight);
    }

    public static LinearLayout vertical(Context c) {
        LinearLayout l = new LinearLayout(c);
        l.setOrientation(LinearLayout.VERTICAL);
        return l;
    }

    public static LinearLayout horizontal(Context c) {
        LinearLayout l = new LinearLayout(c);
        l.setOrientation(LinearLayout.HORIZONTAL);
        return l;
    }
}
