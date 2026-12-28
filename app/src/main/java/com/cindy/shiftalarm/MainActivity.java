package com.cindy.shiftalarm;

import android.Manifest;
import android.app.Activity;
import android.content.BroadcastReceiver;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.pm.PackageManager;
import android.graphics.Color;
import android.graphics.Insets;
import android.graphics.Typeface;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.view.Gravity;
import android.view.View;
import android.view.WindowInsets;
import android.view.WindowInsetsController;
import android.widget.Button;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

/** 主界面：底部五个页签（今日 / 排班 / 闹钟 / 统计 / 我的）。 */
public class MainActivity extends Activity implements HomeView.Listener {
    private FrameLayout pageHost;
    private FrameLayout navWrap;
    private GlassNav navBar;
    private FrameLayout root;
    private Shore shore;
    void toggleNight(){
        int active=tab;
        View oldPage=pages[active];
        int offset=oldPage.getScrollY();
        getSharedPreferences("appearance",0).edit().putBoolean("night",!Ui.dark).apply();
        Ui.palette(!Ui.dark);
        navBar.removeCallbacks(renewGlass);
        java.util.Arrays.fill(pages,null);initialized=false;
        buildRoot();selectTab(active);
        if(active==3)((StatsView)pages[3]).restoreView((StatsView)oldPage);
        if(active==1)((ScheduleView)pages[1]).restoreView((ScheduleView)oldPage);
        View page=pages[active];page.post(()->{
            page.scrollTo(0,offset);shore.scroll(offset);
            if(page==pages[active]&&Ui.motion()&&root.isAttachedToWindow()&&root.getWidth()>0){
                android.animation.Animator a=android.view.ViewAnimationUtils.createCircularReveal(root,root.getWidth()-Ui.dp(42),Ui.dp(60),0,(float)Math.hypot(root.getWidth(),root.getHeight()));
                a.setDuration(480);a.setInterpolator(Ui.EASE);a.start();
            }
        });
    }
    private boolean firstResume=true;
    private boolean initialized;
    private final View[] pages = new View[5];
    private static final int PAGE_COUNT = 5;
    private int tab = 0;
    private boolean appStarted;
    private boolean runningMarked;
    private Runnable pendingPermissionAction;

    private final Handler handler = new Handler(Looper.getMainLooper());

    private final BroadcastReceiver attendanceReceiver = new BroadcastReceiver() {
        @Override
        public void onReceive(Context context, Intent intent) {
            if (intent != null && AttendanceEngine.ACTION_CHANGED.equals(intent.getAction())) {
                refreshDataPages();
            }
        }
    };

    private final Runnable ticker = new Runnable() {
        @Override
        public void run() {
            if(!appStarted || root==null || navBar==null) return;
            if(tab==0)navBar.refreshGlass();
            if (tab == 0 && pages[0] instanceof HomeView) {
                ((HomeView) pages[0]).tick();
            } else if (tab == 2 && pages[2] instanceof AlarmsView) {
                ((AlarmsView) pages[2]).tick();
            } else if (tab==1 || tab==3) refreshPage(tab);
            else if (tab==4) ((MyView)pages[4]).updateStatus();
            handler.postDelayed(this, 30000);
        }
    };

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        try {
            setTheme(R.style.AppTheme);
        } catch (Throwable ignored) {
        }
        super.onCreate(savedInstanceState);
        StageMarker.mark(this, "activity_onCreate");
        if (savedInstanceState == null) {
            String previous = CrashLog.read(this);
            if (previous != null) {
                showCrashReport(previous);
                return;
            }
        }
        startApp(savedInstanceState);
    }

    private void startApp(Bundle savedInstanceState) {
        StageMarker.mark(this, "before_system_bars");
        try {
            getWindow().setStatusBarColor(Color.TRANSPARENT);
            getWindow().setNavigationBarColor(Color.TRANSPARENT);
            Ui.applySystemBars(this, true);
        } catch (Throwable t) {
            CrashLog.note(this, t, "系统栏");
        }

        StageMarker.mark(this, "before_channel");
        try {
            Scheduler.ensureChannel(this);
        } catch (Throwable t) {
            CrashLog.note(this, t, "通知渠道");
        }

        StageMarker.mark(this, "before_buildRoot");
        try {
            buildRoot();
            StageMarker.mark(this, "after_buildRoot");
            selectTab(savedInstanceState == null ? 0 : savedInstanceState.getInt("selectedTab", 0));
            StageMarker.mark(this, "after_selectTab");
        } catch (Throwable t) {
            CrashLog.save(this, t, "启动主页");
            showCrashReport(CrashLog.read(this));
            return;
        }

        StageMarker.mark(this, "before_schedule");
        try {
            Scheduler.scheduleAll(this);
        } catch (Throwable t) {
            CrashLog.note(this, t, "闹钟排程");
        }
        StageMarker.mark(this, "after_schedule");

        try {
            restoreAttendance();
        } catch (Throwable t) {
            CrashLog.note(this, t, "恢复考勤");
        }

        Trace.snapshot(this);
        final Runnable after = () -> {
            try {
                requestNotificationPermission();
            } catch (Throwable t) {
                CrashLog.note(this, t, "通知权限");
            }
        };
        try {
            root.post(() -> {
                if (tab == 0 && pages[0] instanceof HomeView) {
                    try {
                        ((HomeView) pages[0]).reveal();
                    } catch (Throwable t) {
                        CrashLog.note(this, t, "首页动画");
                    }
                }
                after.run();
            });
        } catch (Throwable t) {
            CrashLog.note(this, t, "首次布局");
            after.run();
        }
        StageMarker.mark(this, "started");
        appStarted = true;
        markRunningAfterFirstDraw();
    }

    private void restoreAttendance() {
        Store.State st = Store.get(this);
        if (st.attendanceOn) {
            if (st.hasCompany() && LocationHelper.hasPermission(this)) {
                if (!AttendanceService.isRunning()) AttendanceService.start(this);
            } else if (!LocationHelper.hasPermission(this)) {
                st.setAttendanceOn(false);
            }
        }
    }

    /** 第一帧真正画完后标记 running；若在首帧期间底层崩溃，下次能看到停留阶段。 */
    private void markRunningAfterFirstDraw() {
        try {
            final android.view.ViewTreeObserver vto = root.getViewTreeObserver();
            vto.addOnDrawListener(new android.view.ViewTreeObserver.OnDrawListener() {
                @Override public void onDraw() {
                    if (runningMarked) return;
                    runningMarked = true;
                    final android.view.ViewTreeObserver.OnDrawListener self = this;
                    root.post(() -> {
                        StageMarker.mark(MainActivity.this, "running");
                        try {
                            root.getViewTreeObserver().removeOnDrawListener(self);
                        } catch (Throwable ignored) {
                        }
                    });
                }
            });
        } catch (Throwable t) {
            CrashLog.note(this, t, "首帧标记");
        }
    }

    private void showCrashReport(String report) {
        appStarted = false;
        try {
            final String text = report == null || report.trim().isEmpty()
                    ? "未能读取错误信息" : report;
            final float density = getResources().getDisplayMetrics().density;
            int pad = Math.max(16, Math.round(18 * density));
            LinearLayout box = new LinearLayout(this);
            box.setOrientation(LinearLayout.VERTICAL);
            box.setPadding(pad, pad, pad, pad);
            box.setBackgroundColor(0xFFF4F7F8);

            TextView title = new TextView(this);
            title.setText(getString(R.string.startup_error,getString(R.string.app_name)));
            title.setTextSize(21);
            title.setTextColor(0xFF102E3E);
            title.setTypeface(Typeface.DEFAULT_BOLD);
            box.addView(title);

            TextView hint = new TextView(this);
            hint.setText("请把下面的错误信息复制或截图发给我，点「继续进入」可清除记录并重新打开应用。");
            hint.setTextSize(13);
            hint.setTextColor(0xFF526D7B);
            hint.setPadding(0, Math.round(6 * density), 0, Math.round(8 * density));
            box.addView(hint);

            ScrollView scroll = new ScrollView(this);
            TextView detail = new TextView(this);
            detail.setText(text);
            detail.setTextSize(11);
            detail.setTextIsSelectable(true);
            detail.setTypeface(Typeface.MONOSPACE);
            detail.setTextColor(0xFF1E3340);
            detail.setPadding(Math.round(10 * density), Math.round(10 * density),
                    Math.round(10 * density), Math.round(10 * density));
            detail.setBackgroundColor(0xFFFFFFFF);
            scroll.addView(detail);
            box.addView(scroll, new LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f));

            Button copy = new Button(this);
            copy.setText("复制错误信息");
            copy.setAllCaps(false);
            copy.setOnClickListener(v -> {
                try {
                    ClipboardManager cm = (ClipboardManager) getSystemService(CLIPBOARD_SERVICE);
                    if (cm != null) {
                        cm.setPrimaryClip(ClipData.newPlainText(getString(R.string.error_label,getString(R.string.app_name)), text));
                        Toast.makeText(this, "已复制", Toast.LENGTH_SHORT).show();
                    }
                } catch (Throwable t) {
                    Toast.makeText(this, "复制失败：" + t, Toast.LENGTH_SHORT).show();
                }
            });
            box.addView(copy, new LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT));

            Button share = new Button(this);
            share.setText("分享错误信息");
            share.setAllCaps(false);
            share.setOnClickListener(v -> {
                try {
                    Intent send = new Intent(Intent.ACTION_SEND);
                    send.setType("text/plain");
                    send.putExtra(Intent.EXTRA_TEXT, text);
                    startActivity(Intent.createChooser(send, "分享错误信息"));
                } catch (Throwable t) {
                    Toast.makeText(this, "无法打开分享：" + t, Toast.LENGTH_SHORT).show();
                }
            });
            box.addView(share, new LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT));

            Button cont = new Button(this);
            cont.setText("继续进入");
            cont.setAllCaps(false);
            cont.setOnClickListener(v -> {
                try {
                    CrashLog.clear(this);
                    recreate();
                } catch (Throwable t) {
                    Toast.makeText(this,
                            "无法重新打开，请从最近任务划掉后再启动",
                            Toast.LENGTH_LONG).show();
                }
            });
            box.addView(cont, new LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT));

            setContentView(box);
        } catch (Throwable fatal) {
            try {
                TextView fallback = new TextView(this);
                fallback.setText("启动出错\n\n" + (report == null ? "" : report));
                fallback.setTextIsSelectable(true);
                fallback.setTextSize(12);
                setContentView(fallback);
            } catch (Throwable ignored) {
            }
        }
    }

    private void buildRoot() {
        root = new FrameLayout(this);
        root.setBackground(new Coast(Coast.Kind.SKY));
        if (Build.VERSION.SDK_INT>=30) {
            try {
                getWindow().setDecorFitsSystemWindows(false);
            } catch (Throwable t) {
                CrashLog.note(this, t, "全面屏边缘设置");
            }
        }
        shore=new Shore(this);root.addView(shore,new FrameLayout.LayoutParams(-1,-1));
        pageHost = new FrameLayout(this);
        root.addView(pageHost, new FrameLayout.LayoutParams(-1,-1));

        navWrap = new FrameLayout(this);
        navWrap.setBackground(new android.graphics.drawable.GradientDrawable(
                android.graphics.drawable.GradientDrawable.Orientation.TOP_BOTTOM,
                new int[]{Ui.BG&0xFFFFFF,Ui.BG&0x55FFFFFF,Ui.BG}));
        navWrap.setClipChildren(false);
        navWrap.setClipToPadding(false);
        final int baseLeft = Ui.dp(16), baseTop = Ui.dp(2), baseRight = Ui.dp(16), baseBottom = Ui.dp(8);
        navWrap.setPadding(baseLeft, baseTop, baseRight, baseBottom);

        navBar = new GlassNav(this,pageHost);
        navBar.setOrientation(LinearLayout.HORIZONTAL);

        navBar.setClipToPadding(false);
        navBar.setPadding(Ui.dp(5), Ui.dp(5), Ui.dp(5), Ui.dp(5));
        navWrap.addView(navBar, new FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT, Ui.dp(66)));
        root.addView(navWrap,new FrameLayout.LayoutParams(-1,-2,Gravity.BOTTOM));

        String[] labels = {"今日", "排班", "闹钟", "统计", "我的"};
        int[] icons = {R.drawable.ic_home, R.drawable.ic_calendar, R.drawable.ic_bell, R.drawable.ic_stats, R.drawable.ic_person};
        for (int i = 0; i < PAGE_COUNT; i++) {
            final int index = i;
            LinearLayout item = new LinearLayout(this);
            item.setOrientation(LinearLayout.VERTICAL);
            item.setGravity(Gravity.CENTER);
            item.setBackground(Ui.rippleWith(Ui.bg(Color.TRANSPARENT,26)));
            item.setClickable(true);
            item.setFocusable(true);
            item.setContentDescription(labels[i]);
            ImageView icon = new ImageView(this);
            icon.setImageResource(icons[i]);
            item.addView(icon, new LinearLayout.LayoutParams(Ui.dp(22), Ui.dp(22)));
            TextView lab = Ui.tv(this, labels[i], 10.5f, Ui.MUTED, 1);
            LinearLayout.LayoutParams tlp = new LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT);
            tlp.topMargin = Ui.dp(2);
            item.addView(lab, tlp);
            item.setTag(new Object[]{icon, lab});
            item.setOnClickListener(v -> selectTab(index));
            navBar.addView(item, new LinearLayout.LayoutParams(
                    0, LinearLayout.LayoutParams.MATCH_PARENT, 1f));
        }

        setContentView(root);
        Ui.applySystemBars(this, true);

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
            pageHost.setPadding(0,top,0,0);
            inset=Ui.dp(86)+bottom;
            for(View page:pages) if(page!=null) page.setPadding(0,0,0,inset);
            navBar.refreshGlass();
            navWrap.setPadding(baseLeft, baseTop, baseRight, baseBottom + bottom);
            return insets;
        });
    }

    private final Runnable renewGlass=()->navBar.refreshGlass();
    private int inset=Ui.dp(86);
    private void attach(int index) {
        switch(index) {
            case 0: pages[index]=new HomeView(this,this);break;
            case 1: pages[index]=new ScheduleView(this,this::onDataChanged);break;
            case 2: pages[index]=new AlarmsView(this,this::onDataChanged);break;
            case 3: pages[index]=new StatsView(this,this::onDataChanged);break;
            case 4: pages[index]=new MyView(this,this::onDataChanged);break;
        }
        android.widget.ScrollView page=(android.widget.ScrollView)pages[index];
        page.setClipToPadding(false);page.setPadding(0,0,0,inset);
        page.setOnScrollChangeListener((v,x,y,oldX,oldY)->{if(index==tab){shore.scroll(y);navBar.refreshGlass();}});
        pageHost.addView(page,new FrameLayout.LayoutParams(-1,-1));
    }
    @Override protected void onSaveInstanceState(Bundle out) {
        out.putInt("selectedTab",tab);super.onSaveInstanceState(out);
    }
    private void refreshPage(int index) {
        navBar.refreshGlass();
        if (index == 0 && pages[0] instanceof HomeView) {
            ((HomeView) pages[0]).refresh();
        } else if (index == 1 && pages[1] instanceof ScheduleView) {
            ((ScheduleView) pages[1]).refresh();
        } else if (index == 2 && pages[2] instanceof AlarmsView) {
            ((AlarmsView) pages[2]).refresh();
        } else if (index == 3 && pages[3] instanceof StatsView) {
            ((StatsView) pages[3]).refresh();
        } else if (index == 4 && pages[4] instanceof MyView) {
            ((MyView) pages[4]).refresh();
        }
    }

    private void refreshDataPages() { refreshPage(tab); }

    @Override public void openSettings() { selectTab(4); }

    private void selectTab(int index) {
        if (index < 0 || index >= PAGE_COUNT) return;
        if(initialized && tab==index) {
            ((android.widget.ScrollView)pages[index]).smoothScrollTo(0,0);
            return;
        }
        int previous=tab;
        tab = index;
        boolean fresh=pages[index]==null;
        if(fresh) attach(index);
        for (int i = 0; i < PAGE_COUNT; i++) {
            if (pages[i] == null) continue;
            pages[i].setVisibility(i == index ? View.VISIBLE : View.GONE);
        }
        if(index==3 && previous!=3) ((StatsView)pages[3]).today();
        if(!fresh || index==3) refreshPage(index);
        navBar.refreshGlass();
        shore.page(index);shore.scroll(pages[index].getScrollY());
        navBar.select(index,initialized);
        navBar.removeCallbacks(renewGlass);navBar.postDelayed(renewGlass,290);
        if(initialized) {
            Ui.enter(pages[index],index>previous?1:-1);
            if(index==0) ((HomeView)pages[0]).reveal();
        }
        initialized=true;
        for (int i = 0; i < PAGE_COUNT; i++) {
            LinearLayout item = (LinearLayout) navBar.getChildAt(i);
            boolean sel = i == index;
            Object[] tag = (Object[]) item.getTag();
            ImageView icon = (ImageView) tag[0];
            TextView lab = (TextView) tag[1];
            int tint = sel ? 0xFF95F8D9 : Ui.MUTED;
            icon.setColorFilter(tint);
            lab.setTextColor(tint);
            item.setSelected(sel);
            if(sel && Ui.motion() && item.isLaidOut()) {
                icon.animate().cancel();icon.setScaleX(.78f);icon.setScaleY(.78f);
                icon.animate().scaleX(1).scaleY(1).setDuration(285).setInterpolator(new android.view.animation.OvershootInterpolator(1.6f)).start();
            }
        }
    }

    @Override
    public void openAlarms() {
        selectTab(2);
    }

    @Override
    public void openSchedule() {
        selectTab(1);
    }

    @Override
    public void onDataChanged() {
        AttendanceService.planChanged();
        Scheduler.scheduleAll(this);
        refreshPage(tab);
    }

    /** 如果还没有定位权限就请求，授权后执行 onGranted（主线程回调）。 */
    public void requestLocationPermission(final Runnable onGranted) {
        if (LocationHelper.hasPermission(this)) {
            onGranted.run();
            return;
        }
        pendingPermissionAction = onGranted;
        requestPermissions(new String[]{
                Manifest.permission.ACCESS_FINE_LOCATION,
                Manifest.permission.ACCESS_COARSE_LOCATION
        }, 102);
    }

    private void requestNotificationPermission() {
        if (Build.VERSION.SDK_INT >= 33
                && checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS)
                != PackageManager.PERMISSION_GRANTED) {
            requestPermissions(new String[]{Manifest.permission.POST_NOTIFICATIONS}, 101);
        }
    }

    @Override
    public void onRequestPermissionsResult(int requestCode, String[] permissions, int[] grantResults) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults);
        if (requestCode == 102) {
            Runnable action = pendingPermissionAction;
            pendingPermissionAction = null;
            boolean granted = LocationHelper.hasPermission(this);
            if (granted && action != null) {
                action.run();
            } else {
                Toast.makeText(this, "需要定位权限才能设置公司地点和自动考勤", Toast.LENGTH_SHORT).show();
                refreshPage(tab);
            }
        }
    }

    @Override
    protected void onResume() {
        super.onResume();
        if (!appStarted) return;
        if (runningMarked) StageMarker.mark(this, "running");
        try {
            // 如果闹钟正在响但响铃页没有成功弹出（例如小米拦截后台启动），回到应用时补弹响铃页。
            if (AlarmService.isActive()
                    && android.os.SystemClock.elapsedRealtime() - RingActivity.lastDismissedAt > 3000) {
                startActivity(new Intent(this, RingActivity.class)
                        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TOP
                                | Intent.FLAG_ACTIVITY_SINGLE_TOP));
            }
        } catch (Throwable ignored) {
        }
        try {
            AttendanceService.planChanged();
        } catch (Throwable t) {
            CrashLog.note(this, t, "恢复考勤刷新");
        }
        try {
            if (!firstResume && pages[tab] != null) refreshPage(tab);
        } catch (Throwable t) {
            CrashLog.note(this, t, "页面刷新");
        }
        firstResume=false;
        // 权限被收回时关闭自动考勤
        try {
            Store.State st = Store.get(this);
            if (st.attendanceOn) {
                if (!LocationHelper.hasPermission(this)) {
                    st.setAttendanceOn(false);
                    AttendanceService.stop(this);
                } else if (st.hasCompany() && !AttendanceService.isRunning()) {
                    AttendanceService.start(this);
                }
            }
        } catch (Throwable t) {
            CrashLog.note(this, t, "恢复自动考勤");
        }
        try {
            IntentFilter f = new IntentFilter(AttendanceEngine.ACTION_CHANGED);
            if (Build.VERSION.SDK_INT >= 33) {
                registerReceiver(attendanceReceiver, f, Context.RECEIVER_NOT_EXPORTED);
            } else {
                registerReceiver(attendanceReceiver, f);
            }
        } catch (Throwable ignored) {
        }
        handler.removeCallbacks(ticker);
        handler.postDelayed(ticker, 30000);
    }

    @Override
    protected void onStop() {
        super.onStop();
        if (appStarted) {
            StageMarker.mark(this, "background");
        }
    }

    @Override
    protected void onPause() {
        super.onPause();
        handler.removeCallbacks(ticker);
        try {
            unregisterReceiver(attendanceReceiver);
        } catch (Exception ignored) {
        }
    }

    @Override
    protected void onDestroy() {
        super.onDestroy();
        handler.removeCallbacksAndMessages(null);
    }
}
