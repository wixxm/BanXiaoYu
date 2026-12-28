package com.cindy.shiftalarm;

import android.app.Activity;
import android.app.AlarmManager;
import android.app.NotificationManager;
import android.content.ComponentName;
import android.content.Intent;
import android.graphics.Color;
import android.graphics.Insets;
import android.graphics.drawable.Drawable;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.PowerManager;
import android.provider.Settings;
import android.view.Gravity;
import android.view.View;
import android.view.WindowInsets;
import android.view.WindowInsetsController;
import android.widget.FrameLayout;
import android.widget.HorizontalScrollView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import java.util.ArrayList;
import java.util.List;

/** 真机省电引导：检查关键开关 + 各品牌后台保活步骤与快捷入口。 */
public class BatteryGuideActivity extends Activity {
    private static final String[] BRANDS = {
            "小米 / Redmi", "OPPO / 一加", "vivo / iQOO", "三星", "原生 Android"
    };

    private static final String[][] STEPS = {
            {
                    "打开「应用信息」→ 省电策略 → 选择「无限制」。",
                    "打开「自启动」，允许%s自启动。",
                    "在「其他权限」里允许「后台弹出界面」「锁屏显示」「显示悬浮窗」（部分机型名称不同）。",
                    "在「应用信息 → 通知」里允许通知，并开启「全屏通知」或「锁屏通知」。",
                    "打开最近任务，下拉%s卡片并点锁头，锁定后台。"
            },
            {
                    "应用信息 → 耗电管理 → 打开「允许完全后台行为」。",
                    "打开「自启动」，允许%s自启动。",
                    "应用信息 → 权限 → 位置信息 → 选择「始终允许」。",
                    "最近任务下拉锁定卡片（部分 ColorOS 版本需要）。"
            },
            {
                    "应用信息 → 电池 → 后台耗电管理 → 允许后台高耗电。",
                    "打开「自启动」，允许%s自启动。",
                    "权限 → 位置信息 → 选择「始终允许」。",
                    "最近任务里下拉并锁定%s卡片。"
            },
            {
                    "电池 → 后台使用限制 → 把%s加入「从不自动休眠的应用」。",
                    "应用信息 → 电池 → 选择「不受限制」。",
                    "关闭省电模式对闹钟的限制，或把%s设为除外。"
            },
            {
                    "电池优化 → 找到%s → 选择「不优化」。",
                    "应用信息 → 通知 → 允许通知，确保响铃与考勤提醒可见。",
                    "如果开启了「自适应电池」，关闭它，或在电池设置中把%s加入不受限。",
                    "最近任务锁定%s（如果系统支持）。"
            }
    };

    // 每个品牌依次尝试的自启动/后台管理页面
    private static final String[][][] AUTO_START = {
            {
                    {"com.miui.securitycenter", "com.miui.permcenter.autostart.AutoStartManagementActivity"},
                    {"com.miui.securitycenter", "com.miui.powerkeeper.ui.HiddenAppsConfigActivity"}
            },
            {
                    {"com.coloros.safecenter", "com.coloros.safecenter.permission.startup.StartupAppListActivity"},
                    {"com.oplus.safecenter", "com.oplus.safecenter.permission.startup.StartupAppListActivity"},
                    {"com.oppo.safe", "com.oppo.safe.permission.startup.StartupAppListActivity"}
            },
            {
                    {"com.iqoo.secure", "com.iqoo.secure.ui.phoneoptimize.AddWhiteListActivity"},
                    {"com.vivo.permissionmanager", "com.vivo.permissionmanager.activity.BgStartUpManagerActivity"},
                    {"com.iqoo.secure", "com.iqoo.secure.ui.phoneoptimize.BgStartUpManager"}
            },
            {
                    {"com.samsung.android.lool", "com.samsung.android.sm.battery.ui.BatteryActivity"},
                    {"com.samsung.android.lool", "com.samsung.android.sm.ui.battery.BatteryActivity"}
            },
            {}
    };

    private ScrollView scroll;
    private LinearLayout content;
    private LinearLayout chipRow;
    private LinearLayout stepsBox;
    private final List<TextView> chips = new ArrayList<>();
    private int selectedBrand;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        getWindow().setStatusBarColor(Color.TRANSPARENT);
        getWindow().setNavigationBarColor(Color.TRANSPARENT);
        Ui.applySystemBars(this, true);
        selectedBrand = detectBrand();

        FrameLayout root = new FrameLayout(this);
        root.setBackground(new Coast(Coast.Kind.SKY));
        scroll = new ScrollView(this);
        scroll.setFillViewport(true);
        scroll.setVerticalScrollBarEnabled(false);
        scroll.setOverScrollMode(View.OVER_SCROLL_NEVER);

        root.addView(scroll, new FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT));
        content = new LinearLayout(this);
        content.setOrientation(LinearLayout.VERTICAL);
        final int baseLeft = Ui.dp(20), baseTop = Ui.dp(8), baseRight = Ui.dp(20), baseBottom = Ui.dp(28);
        content.setPadding(baseLeft, baseTop, baseRight, baseBottom);
        scroll.addView(content, new FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.WRAP_CONTENT));
        setContentView(root);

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
            content.setPadding(baseLeft, baseTop + top, baseRight, baseBottom + bottom);
            return insets;
        });

        rebuild();
    }

    @Override
    protected void onResume() {
        super.onResume();
        rebuild();
    }

    private static int detectBrand() {
        String m = (Build.MANUFACTURER + " " + Build.BRAND).toLowerCase();
        if (m.contains("xiaomi") || m.contains("redmi") || m.contains("poco")) return 0;
        if (m.contains("oppo") || m.contains("oneplus") || m.contains("realme") || m.contains("oplus")) return 1;
        if (m.contains("vivo") || m.contains("iqoo")) return 2;
        if (m.contains("samsung")) return 3;
        return 4;
    }

    private void rebuild() {
        int saved = scroll.getScrollY();
        content.removeAllViews();
        chips.clear();
        buildHeader();
        buildDeviceCard();
        buildStatusCard();
        buildBrandCard();
        buildFooter();
        if (saved > 0) {
            scroll.post(() -> scroll.scrollTo(0, saved));
        }
    }

    private void buildHeader() {
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        FrameLayout back = Ui.iconButton(this, R.drawable.ic_chevron_left, Ui.INK, Ui.SURFACE, 42);
        back.setContentDescription("返回");
        back.setOnClickListener(v -> finish());
        row.addView(back);
        TextView title = Ui.tv(this, "开机自启动与后台保活", 21, Ui.INK, 2);
        LinearLayout.LayoutParams tlp = new LinearLayout.LayoutParams(
                0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f);
        tlp.leftMargin = Ui.dp(12);
        row.addView(title, tlp);
        content.addView(row);

        TextView sub = Ui.tv(this, "开启自动考勤后，手机重启并首次解锁时会尝试恢复。手动强行停止后，需重新打开应用。", 13, Ui.MUTED, 0);
        LinearLayout.LayoutParams slp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        slp.topMargin = Ui.dp(8);
        slp.bottomMargin = Ui.dp(14);
        content.addView(sub, slp);
    }

    private void buildDeviceCard() {
        LinearLayout card = Ui.card(this);
        card.setOrientation(LinearLayout.HORIZONTAL);
        card.setGravity(Gravity.CENTER_VERTICAL);
        card.setPadding(Ui.dp(14), Ui.dp(12), Ui.dp(14), Ui.dp(12));
        card.addView(Ui.iconBox(this, R.drawable.ic_battery, 0xFFE58A1F, 0xFFFFF1DE, 42, 14));
        LinearLayout col = new LinearLayout(this);
        col.setOrientation(LinearLayout.VERTICAL);
        LinearLayout.LayoutParams clp = new LinearLayout.LayoutParams(
                0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f);
        clp.leftMargin = Ui.dp(12);
        card.addView(col, clp);
        col.addView(Ui.tv(this, "当前设备", 11.5f, Ui.MUTED, 1));
        TextView dev = Ui.tv(this, Build.MANUFACTURER + " " + Build.MODEL, 15, Ui.INK, 1);
        LinearLayout.LayoutParams dlp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        dlp.topMargin = Ui.dp(2);
        col.addView(dev, dlp);
        content.addView(card);
    }

    private void buildStatusCard() {
        LinearLayout card = Ui.card(this);
        card.setPadding(Ui.dp(16), Ui.dp(16), Ui.dp(16), Ui.dp(16));
        LinearLayout.LayoutParams clp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        clp.topMargin = Ui.dp(12);
        content.addView(card, clp);

        card.addView(Ui.tv(this, "当前状态", 16, Ui.INK, 1));
        TextView hint = Ui.tv(this, "回到本页会自动刷新，绿色代表已就绪", 12, Ui.MUTED, 0);
        LinearLayout.LayoutParams hlp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        hlp.topMargin = Ui.dp(2);
        hlp.bottomMargin = Ui.dp(4);
        card.addView(hint, hlp);

        NotificationManager nm = (NotificationManager) getSystemService(NOTIFICATION_SERVICE);
        boolean notifOk = nm != null && nm.areNotificationsEnabled();
        card.addView(statusRow("通知权限", notifOk, "已开启", "未开启"));

        boolean fullScreenOk = true;
        if (Build.VERSION.SDK_INT >= 34 && nm != null) {
            try {
                fullScreenOk = nm.canUseFullScreenIntent();
            } catch (Throwable ignored) {
            }
            card.addView(statusRow("锁屏全屏唤醒", fullScreenOk, "已允许", "需允许"));
        }
        boolean overlayOk = Build.VERSION.SDK_INT < 23 || Settings.canDrawOverlays(this);
        card.addView(statusRow("显示在其他应用上层", overlayOk, "已允许", "需允许"));

        AlarmManager am = (AlarmManager) getSystemService(ALARM_SERVICE);
        boolean exactOk = Build.VERSION.SDK_INT < 31 || am == null || am.canScheduleExactAlarms();
        card.addView(statusRow("精确闹钟", exactOk, "已允许", "需允许"));

        PowerManager pm = (PowerManager) getSystemService(POWER_SERVICE);
        boolean batteryOk = pm != null && pm.isIgnoringBatteryOptimizations(getPackageName());
        card.addView(statusRow("电池优化白名单", batteryOk, "已加入", "未加入"));

        boolean locOk = LocationHelper.hasPermission(this);
        card.addView(statusRow("定位权限（自动考勤）", locOk, "已授权", "未授权"));

        boolean background=LocationHelper.hasBackgroundPermission(this);
        boolean enabled=Store.get(this).attendanceOn;
        card.addView(statusRow("后台定位",background,"始终允许","待授权"));
        card.addView(statusRow("考勤前台服务",AttendanceService.isRunning(),"运行中",enabled?"待恢复":"未开启"));
        card.addView(statusRow("开机恢复考勤",enabled && background,"已配置",enabled?"需后台定位":"跟随考勤开关"));
        if (Build.VERSION.SDK_INT >= 28) {
            boolean restricted=getSystemService(android.app.ActivityManager.class).isBackgroundRestricted();
            card.addView(statusRow("系统后台活动",!restricted,"未限制","受限制"));
        }
        TextView help=Ui.tv(this,"进程被回收后，系统会尝试按原计划检查。部分手机还需允许厂商自启动，休眠时检查可能延迟。",12,Ui.MUTED,0);
        help.setLineSpacing(Ui.dp(3),1f);
        card.addView(help);
        if (!background) {
            TextView grant=actionButton("设置后台定位",Ui.BRAND_SOFT,Ui.BRAND,14,44);
            grant.setOnClickListener(v->explainBackground());
            card.addView(Ui.spacer(this,10));
            card.addView(grant,Ui.lp(-1,Ui.dp(44)));
        }
        if (Build.VERSION.SDK_INT >= 34 && !fullScreenOk) {
            TextView fs = actionButton("设置锁屏全屏唤醒", Ui.BRAND_SOFT, Ui.BRAND, 14, 44);
            fs.setOnClickListener(v -> openFullScreenIntentSettings());
            LinearLayout.LayoutParams fslp = new LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT, Ui.dp(44));
            fslp.topMargin = Ui.dp(10);
            card.addView(fs, fslp);
        }
        if (!overlayOk) {
            TextView ov = actionButton("设置显示在其他应用上层", Ui.BRAND_SOFT, Ui.BRAND, 14, 44);
            ov.setOnClickListener(v -> openOverlaySettings());
            LinearLayout.LayoutParams ovlp = new LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT, Ui.dp(44));
            ovlp.topMargin = Ui.dp(10);
            card.addView(ov, ovlp);
        }
        if (detectBrand() == 0) {
            TextView mi = actionButton("小米权限设置（后台弹出界面 / 锁屏显示）", Ui.BRAND_SOFT, Ui.BRAND, 14, 44);
            mi.setOnClickListener(v -> openMiuiPermissions());
            LinearLayout.LayoutParams milp = new LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT, Ui.dp(44));
            milp.topMargin = Ui.dp(10);
            card.addView(mi, milp);
        }

        TextView batteryBtn = actionButton("打开电池优化设置", Ui.BRAND, Ui.SURFACE, 15, 48);
        batteryBtn.setOnClickListener(v -> openBatterySettings());
        LinearLayout.LayoutParams blp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, Ui.dp(48));
        blp.topMargin = Ui.dp(12);
        card.addView(batteryBtn, blp);

        LinearLayout btnRow = new LinearLayout(this);
        btnRow.setOrientation(LinearLayout.HORIZONTAL);
        LinearLayout.LayoutParams brlp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        brlp.topMargin = Ui.dp(10);
        TextView details = actionButton("应用详情", Ui.SOFT, Ui.INK, 14, 44);
        details.setOnClickListener(v -> openAppDetails());
        btnRow.addView(details, new LinearLayout.LayoutParams(0, Ui.dp(44), 1f));
        TextView notif = actionButton("通知设置", Ui.SOFT, Ui.INK, 14, 44);
        notif.setOnClickListener(v -> openNotificationSettings());
        LinearLayout.LayoutParams nlp = new LinearLayout.LayoutParams(0, Ui.dp(44), 1f);
        nlp.leftMargin = Ui.dp(10);
        btnRow.addView(notif, nlp);
        card.addView(btnRow, brlp);
    }

    private LinearLayout statusRow(String label, boolean ok, String okText, String badText) {
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(0, Ui.dp(8), 0, Ui.dp(8));
        FrameLayout dotWrap = new FrameLayout(this);
        View dot = new View(this);
        dot.setBackground(Ui.oval(ok ? 0xFF1FA97A : 0xFFF59E0B));
        dotWrap.addView(dot, new FrameLayout.LayoutParams(Ui.dp(9), Ui.dp(9), Gravity.CENTER));
        row.addView(dotWrap, new LinearLayout.LayoutParams(Ui.dp(22), Ui.dp(22)));
        row.addView(Ui.tv(this, label, 14, Ui.INK_SOFT, 0),
                new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
        row.addView(Ui.tv(this, ok ? okText : badText, 12.5f,
                ok ? 0xFF12855E : 0xFFC4770A, 1));
        return row;
    }

    private void buildBrandCard() {
        LinearLayout card = Ui.card(this);
        card.setPadding(Ui.dp(16), Ui.dp(16), Ui.dp(16), Ui.dp(16));
        LinearLayout.LayoutParams clp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        clp.topMargin = Ui.dp(12);
        content.addView(card, clp);

        card.addView(Ui.tv(this, "各品牌设置步骤", 16, Ui.INK, 1));
        TextView hint = Ui.tv(this, "点品牌切换步骤，已自动选中当前设备的品牌", 12, Ui.MUTED, 0);
        LinearLayout.LayoutParams hlp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        hlp.topMargin = Ui.dp(2);
        hlp.bottomMargin = Ui.dp(10);
        card.addView(hint, hlp);

        HorizontalScrollView hs = new HorizontalScrollView(this);
        hs.setHorizontalScrollBarEnabled(false);
        hs.setOverScrollMode(View.OVER_SCROLL_NEVER);
        chipRow = new LinearLayout(this);
        chipRow.setOrientation(LinearLayout.HORIZONTAL);
        hs.addView(chipRow);
        for (int i = 0; i < BRANDS.length; i++) {
            final int idx = i;
            TextView chip = Ui.tv(this, BRANDS[i], 13,
                    idx == selectedBrand ? Ui.SURFACE : Ui.INK_SOFT, 1);
            chip.setPadding(Ui.dp(14), Ui.dp(8), Ui.dp(14), Ui.dp(8));
            chip.setBackground(Ui.rippleWith(Ui.bg(idx == selectedBrand ? Ui.BRAND : Ui.SOFT, 100)));
            chip.setClickable(true);
            chip.setOnClickListener(v -> selectBrand(idx));
            LinearLayout.LayoutParams clp2 = new LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT);
            clp2.rightMargin = Ui.dp(8);
            chipRow.addView(chip, clp2);
            chips.add(chip);
        }
        card.addView(hs);

        stepsBox = new LinearLayout(this);
        stepsBox.setOrientation(LinearLayout.VERTICAL);
        LinearLayout.LayoutParams slp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        slp.topMargin = Ui.dp(6);
        card.addView(stepsBox, slp);
        renderSteps();
    }

    private void selectBrand(int idx) {
        if (idx == selectedBrand) return;
        selectedBrand = idx;
        for (int i = 0; i < chips.size(); i++) {
            TextView chip = chips.get(i);
            boolean sel = i == idx;
            chip.setTextColor(sel ? Ui.SURFACE : Ui.INK_SOFT);
            chip.setBackground(Ui.rippleWith(Ui.bg(sel ? Ui.BRAND : Ui.SOFT, 100)));
        }
        renderSteps();
    }

    private void renderSteps() {
        stepsBox.removeAllViews();
        String[] steps = STEPS[selectedBrand];
        for (int i = 0; i < steps.length; i++) {
            LinearLayout row = new LinearLayout(this);
            row.setOrientation(LinearLayout.HORIZONTAL);
            LinearLayout.LayoutParams rlp = new LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
            rlp.topMargin = Ui.dp(10);
            row.setLayoutParams(rlp);

            TextView num = Ui.tv(this, String.valueOf(i + 1), 11.5f, Ui.BRAND, 1);
            num.setGravity(Gravity.CENTER);
            num.setBackground(Ui.oval(Ui.BRAND_SOFT));
            row.addView(num, new LinearLayout.LayoutParams(Ui.dp(22), Ui.dp(22)));

            TextView text = Ui.tv(this, String.format(java.util.Locale.CHINA,steps[i],getString(R.string.app_name)),  13.5f, Ui.INK_SOFT, 0);
            text.setLineSpacing(Ui.dp(2), 1f);
            LinearLayout.LayoutParams tlp = new LinearLayout.LayoutParams(
                    0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f);
            tlp.leftMargin = Ui.dp(10);
            row.addView(text, tlp);
            stepsBox.addView(row);
        }

        TextView auto = actionButton("打开自启动 / 后台管理", Ui.SOFT, Ui.INK, 14, 46);
        auto.setOnClickListener(v -> openAutoStart(selectedBrand));
        LinearLayout.LayoutParams alp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, Ui.dp(46));
        alp.topMargin = Ui.dp(14);
        stepsBox.addView(auto, alp);

        TextView tip = Ui.tv(this, "如果没跳到对应页面，会打开应用详情，请按上面的步骤手动找到「自启动 / 后台管理」。",
                11, Ui.MUTED, 0);
        tip.setLineSpacing(Ui.dp(2), 1f);
        LinearLayout.LayoutParams tlp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        tlp.topMargin = Ui.dp(8);
        stepsBox.addView(tip, tlp);
    }

    private void buildFooter() {
        TextView footer = Ui.tv(this, "不同系统版本的菜单名称可能略有差异；设置完请回到本页检查状态。", 11, Ui.MUTED, 0);
        footer.setGravity(Gravity.CENTER);
        LinearLayout.LayoutParams flp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        flp.topMargin = Ui.dp(14);
        content.addView(footer, flp);
    }

    private TextView actionButton(String text, int bgColor, int textColor, float sizeSp, int heightDp) {
        TextView b = Ui.tv(this, text, sizeSp, textColor, 1);
        b.setGravity(Gravity.CENTER);
        b.setBackground(Ui.rippleWith(Ui.bg(bgColor, 16)));
        b.setClickable(true);
        b.setFocusable(true);
        return b;
    }

    private boolean tryStart(Intent intent) {
        try {
            startActivity(intent);
            return true;
        } catch (Exception e) {
            return false;
        }
    }

    private void explainBackground() {
        String guide=Build.VERSION.SDK_INT>=30 ? "请在应用详情中打开「权限 → 位置信息」，选择「始终允许」，并启用精确位置。" : "请先授权定位，再单独允许后台定位。";
        new android.app.AlertDialog.Builder(this).setTitle("允许后台定位以恢复考勤")
                .setMessage("开启自动考勤后，即使应用未打开，也会按班次获取位置，用于判断进出公司并在本机保存考勤记录。关闭自动考勤即可停止。" + guide)
                .setNegativeButton("暂不设置",null).setPositiveButton("继续",(dialog,which)->{
                    if (Build.VERSION.SDK_INT==29 && LocationHelper.hasPermission(this))
                        requestPermissions(new String[]{android.Manifest.permission.ACCESS_BACKGROUND_LOCATION},202);
                    else openAppDetails();
                }).show();
    }

    private void openAppDetails() {
        Intent i = new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                Uri.parse("package:" + getPackageName()));
        i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
        if (!tryStart(i)) {
            Toast.makeText(this, "无法打开应用详情，请到系统设置里手动查找", Toast.LENGTH_SHORT).show();
        }
    }

    private void openBatterySettings() {
        if (Build.VERSION.SDK_INT >= 23) {
            PowerManager pm = (PowerManager) getSystemService(POWER_SERVICE);
            boolean ignoring = pm != null && pm.isIgnoringBatteryOptimizations(getPackageName());
            if (!ignoring) {
                Intent req = new Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS,
                        Uri.parse("package:" + getPackageName()));
                req.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
                if (tryStart(req)) return;
            }
            Intent list = new Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS);
            list.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            if (tryStart(list)) return;
        }
        openAppDetails();
    }

    private void openNotificationSettings() {
        Intent i = new Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS);
        i.putExtra(Settings.EXTRA_APP_PACKAGE, getPackageName());
        i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
        if (!tryStart(i)) openAppDetails();
    }

    private void openFullScreenIntentSettings() {
        if (Build.VERSION.SDK_INT >= 34) {
            try {
                Intent i = new Intent(Settings.ACTION_MANAGE_APP_USE_FULL_SCREEN_INTENT,
                        Uri.parse("package:" + getPackageName()));
                i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
                if (tryStart(i)) return;
            } catch (Throwable ignored) {
            }
        }
        openNotificationSettings();
    }

    private void openOverlaySettings() {
        if (Build.VERSION.SDK_INT >= 23) {
            try {
                Intent i = new Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                        Uri.parse("package:" + getPackageName()));
                i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
                if (tryStart(i)) return;
            } catch (Throwable ignored) {
            }
        }
        openAppDetails();
    }

    private void openMiuiPermissions() {
        String[][] targets = {
                {"com.miui.securitycenter", "com.miui.permcenter.permissions.PermissionsEditorActivity"},
                {"com.miui.securitycenter", "com.miui.permcenter.permissions.AppPermissionsEditorActivity"},
                {"com.lbe.security.miui", "com.lbe.security.miui.PermissionManagerActivity"}
        };
        for (String[] t : targets) {
            try {
                Intent i = new Intent("miui.intent.action.APP_PERM_EDITOR");
                i.setClassName(t[0], t[1]);
                i.putExtra("extra_pkgname", getPackageName());
                i.putExtra("packageName", getPackageName());
                i.putExtra("extra_package_name", getPackageName());
                i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
                if (tryStart(i)) return;
            } catch (Throwable ignored) {
            }
        }
        try {
            Intent i = new Intent("miui.intent.action.APP_PERM_EDITOR");
            i.putExtra("extra_pkgname", getPackageName());
            i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            if (tryStart(i)) return;
        } catch (Throwable ignored) {
        }
        Toast.makeText(this, "没有找到小米权限设置页，已打开应用信息，请手动允许后台弹出界面与锁屏显示",
                Toast.LENGTH_LONG).show();
        openAppDetails();
    }

    private void openAutoStart(int brand) {
        for (String[] comp : AUTO_START[brand]) {
            try {
                Intent i = new Intent();
                i.setComponent(new ComponentName(comp[0], comp[1]));
                i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
                if (tryStart(i)) return;
            } catch (Exception ignored) {
            }
        }
        Toast.makeText(this, "没有找到独立的自启动页，已打开应用详情，可按步骤手动设置",
                Toast.LENGTH_LONG).show();
        openAppDetails();
    }
}
