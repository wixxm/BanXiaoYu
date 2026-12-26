package com.cindy.shiftalarm;

import android.app.Activity;
import android.content.Context;
import android.content.Intent;
import android.graphics.drawable.Drawable;
import android.location.Location;
import android.os.Build;
import android.os.PowerManager;
import android.view.Gravity;
import android.view.View;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import java.time.LocalDate;
import java.util.List;
import java.util.Locale;

/** “我的”页：公司地点自动考勤、考勤记录、真机省电引导入口。 */
public class MyView extends ScrollView {
    private interface IntSetter {
        void apply(int delta);
    }

    private final Context c;
    private TextView statusLabel, trackingDetail, planLabel;
    private String preview() {
        Store.State st=Store.get(c);
        java.time.LocalDate d=WorkPlan.current(st,System.currentTimeMillis());
        WorkPlan p=new WorkPlan(st,d);
        boolean lunch=st.lunchReady() && st.lunchAlarm && new Lunch(st,p).eligible;
        String source=p.timed && (!p.shift.work || p.end>p.shift.endMin) ? st.dutyTitle(d) : p.shift.name;
        return (d.equals(LocalDate.now()) ? "今日" : "昨日跨夜") + "定位计划\n"
                + ShiftChecks.preview(p,st.attendanceOf(d),source,lunch);
    }
    public void updateStatus() {
        if (statusLabel!=null && Store.get(c).attendanceOn) statusLabel.setText(AttendanceService.status());
        if(trackingDetail!=null) trackingDetail.setText(AttendanceService.details());
        if(planLabel!=null) planLabel.setText(preview());
    }
    private final Dialogs.OnChanged onChanged;
    private final LinearLayout content;

    public MyView(Context context, Dialogs.OnChanged onChanged) {
        super(context);
        this.c = context;
        this.onChanged = onChanged;
        setFillViewport(true);
        setVerticalScrollBarEnabled(false);
        setOverScrollMode(OVER_SCROLL_NEVER);

        content = new LinearLayout(c);
        content.setOrientation(LinearLayout.VERTICAL);
        content.setPadding(Ui.dp(16), Ui.dp(10), Ui.dp(16), Ui.dp(20));
        addView(content, new LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT));
        refresh();
    }

    public void refresh() {
        content.removeAllViews();
        final Store.State st = Store.get(c);
        content.addView(Ui.tv(c, "我的", 28, Ui.INK, 2));
        TextView sub = Ui.tv(c, "考勤记录与设备设置", 13, Ui.MUTED, 0);
        LinearLayout.LayoutParams slp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        slp.topMargin = Ui.dp(4);
        content.addView(sub, slp);

        buildAttendanceCard(st);
        buildGuideCard();
        buildRecordsCard(st);
        buildFooter();
    }

    private void buildAttendanceCard(final Store.State st) {
        LinearLayout card = Ui.card(c);
        card.setPadding(Ui.dp(16), Ui.dp(16), Ui.dp(14), Ui.dp(16));
        LinearLayout.LayoutParams clp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        clp.topMargin = Ui.dp(16);
        content.addView(card, clp);

        LinearLayout row = new LinearLayout(c);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.addView(Ui.iconBox(c, R.drawable.ic_location, 0xFF3B6FE0, 0xFFE4EEFF, 44, 14));

        LinearLayout col = new LinearLayout(c);
        col.setOrientation(LinearLayout.VERTICAL);
        LinearLayout.LayoutParams mlp = new LinearLayout.LayoutParams(
                0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f);
        mlp.leftMargin = Ui.dp(12);
        row.addView(col, mlp);
        col.addView(Ui.tv(c, "公司地点自动考勤", 16, Ui.INK, 1));
        TextView s = Ui.tv(c, st.attendanceOn ? AttendanceService.status() : "到公司记上班，离开记下班",
                12, Ui.MUTED, 0);
        LinearLayout.LayoutParams stlp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        stlp.topMargin = Ui.dp(2);
        statusLabel=s;
        col.addView(s, stlp);

        ToggleView sw = new ToggleView(c, st.attendanceOn);
        sw.setContentDescription("自动考勤开关");
        sw.setOnChangeListener(this::onToggleAttendance);
        row.addView(sw);
        card.addView(row);

        trackingDetail=null;
        planLabel=null;
        if(st.attendanceOn) {
            trackingDetail=Ui.tv(c,AttendanceService.details(),12,Ui.BRAND,1);
            card.addView(Ui.spacer(c,12));card.addView(trackingDetail);
            if(c.checkSelfPermission(android.Manifest.permission.ACCESS_FINE_LOCATION)!=android.content.pm.PackageManager.PERMISSION_GRANTED)
                card.addView(Ui.tv(c,"仅有大致位置权限，建议在系统设置中开启精确位置。",13,0xFFAC5800,1));
        }
        // 公司地点
        LinearLayout locRow = new LinearLayout(c);
        locRow.setOrientation(LinearLayout.HORIZONTAL);
        locRow.setGravity(Gravity.CENTER_VERTICAL);
        LinearLayout.LayoutParams lrlp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        lrlp.topMargin = Ui.dp(16);
        locRow.setLayoutParams(lrlp);

        LinearLayout locCol = new LinearLayout(c);
        locCol.setOrientation(LinearLayout.VERTICAL);
        locRow.addView(locCol, new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
        locCol.addView(Ui.tv(c, "公司地点", 11.5f, Ui.MUTED, 1));
        String locText = st.hasCompany()
                ? String.format(Locale.US, "%.5f, %.5f", st.companyLat, st.companyLon)
                : "还没设置";
        TextView locVal = Ui.tv(c, locText, 14, st.hasCompany() ? Ui.INK : Ui.MUTED, 1);
        LinearLayout.LayoutParams lvlp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        lvlp.topMargin = Ui.dp(2);
        if(st.hasCompany()) {
            locVal.setText("已设置 · 点击查看坐标");
            locVal.setOnClickListener(v->locVal.setText(locVal.getText().equals(locText)?"已设置 · 点击查看坐标":locText));
        }
        locCol.addView(locVal, lvlp);

        TextView setHere = Ui.tv(c, "设为当前位置", 12.5f, Ui.BRAND, 1);
        setHere.setPadding(Ui.dp(12), Ui.dp(8), Ui.dp(12), Ui.dp(8));
        setHere.setBackground(Ui.rippleWith(Ui.bg(Ui.BRAND_SOFT, 100)));
        setHere.setClickable(true);
        setHere.setOnClickListener(v -> setCompanyHere());
        locRow.addView(setHere);
        card.addView(locRow);

        // 范围半径
        card.addView(stepperRow("范围半径", st.companyRadius + " 米", v -> {
            int nr = st.companyRadius + v * 50;
            if (nr >= 50 && nr <= 1000) {
                st.setCompanyRadius(nr);
                if (st.attendanceOn) AttendanceService.start(c);
                onChanged.run();
            }
        }));

        if(st.attendanceOn) {
            planLabel=Ui.tv(c,preview(),12.5f,Ui.INK_SOFT,1);
            planLabel.setLineSpacing(Ui.dp(5),1f);
            planLabel.setBackground(Ui.bg(Ui.BRAND_SOFT,14));
            planLabel.setPadding(Ui.dp(12),Ui.dp(10),Ui.dp(12),Ui.dp(10));
            card.addView(Ui.spacer(c,14));card.addView(planLabel,Ui.lp(-1,-2));
        }
        TextView note = Ui.tv(c,
                "下班只看是否离开公司，无需回家。当天折返后，以最后一次离开为准。家庭位置仅用于午休识别。\n\n未到岗时前半小时每 10 分钟重试，之后每 30 分钟检查。加班半小时后每 10 分钟检查。系统休眠可能延迟检查。",
                11.5f, Ui.MUTED, 0);
        note.setLineSpacing(Ui.dp(3), 1f);
        LinearLayout.LayoutParams nlp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        nlp.topMargin = Ui.dp(12);
        card.addView(note, nlp);
    }

    private LinearLayout stepperRow(String label, String value, final IntSetter setter) {
        LinearLayout row = new LinearLayout(c);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        LinearLayout.LayoutParams rlp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        rlp.topMargin = Ui.dp(12);
        row.setLayoutParams(rlp);

        row.addView(Ui.tv(c, label, 13.5f, Ui.MUTED, 1),
                new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));

        TextView minus = Ui.circleBtn(c, "−");
        minus.setContentDescription(label + "减少");
        TextView valueTv = Ui.tv(c, value, 18, Ui.INK, 1);
        valueTv.setGravity(Gravity.CENTER);
        valueTv.setMinWidth(Ui.dp(88));
        TextView plus = Ui.circleBtn(c, "+");
        plus.setContentDescription(label + "增加");
        minus.setOnClickListener(v -> setter.apply(-1));
        plus.setOnClickListener(v -> setter.apply(1));
        row.addView(minus);
        LinearLayout.LayoutParams vlp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        vlp.leftMargin = Ui.dp(8);
        vlp.rightMargin = Ui.dp(8);
        row.addView(valueTv, vlp);
        row.addView(plus);
        return row;
    }

    private void onToggleAttendance(boolean on) {
        final Store.State st = Store.get(c);
        if (!on) {
            st.setAttendanceOn(false);
            AttendanceService.stop(c);
            onChanged.run();
            return;
        }
        if (!st.hasCompany()) {
            Toast.makeText(c, "先用「设为当前位置」设置公司地点", Toast.LENGTH_SHORT).show();
            onChanged.run();
            return;
        }
        if (c instanceof MainActivity) {
            ((MainActivity) c).requestLocationPermission(() -> {
                Store.State s2 = Store.get(c);
                s2.setAttendanceOn(true);
                s2.setInside(-1);
                s2.save();
                AttendanceService.start(c);
                Toast.makeText(c, "自动考勤已开启", Toast.LENGTH_SHORT).show();
                onChanged.run();
            });
        }
        // 若权限未授予，先把开关恢复为关闭状态；授予后回调会再刷新为开启
        if (!LocationHelper.hasPermission(c)) {
            onChanged.run();
        }
    }

    private void setCompanyHere() {
        if (!(c instanceof MainActivity)) return;
        ((MainActivity) c).requestLocationPermission(() -> LocationHelper.getCurrentLocation(c, loc -> {
            if (loc == null || !loc.hasAccuracy() || loc.getAccuracy()>100 || android.os.SystemClock.elapsedRealtime()-loc.getElapsedRealtimeNanos()/1000000L > 60000L) {
                Toast.makeText(c, "暂时拿不到定位，请确认系统定位已开启", Toast.LENGTH_SHORT).show();
                return;
            }
            Store.State st = Store.get(c);
            st.setCompany(loc.getLatitude(), loc.getLongitude());
            if (st.attendanceOn) {
                st.setInside(-1);
                st.save();
                AttendanceService.start(c);
            }
            Toast.makeText(c, "已把当前位置设为公司地点", Toast.LENGTH_SHORT).show();
            onChanged.run();
        }));
    }

    private void buildRecordsCard(final Store.State st) {
        LinearLayout card = Ui.card(c);
        card.setPadding(Ui.dp(16), Ui.dp(16), Ui.dp(16), Ui.dp(10));
        LinearLayout.LayoutParams clp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        clp.topMargin = Ui.dp(12);
        content.addView(card, clp);

        LinearLayout head = new LinearLayout(c);
        head.setOrientation(LinearLayout.HORIZONTAL);
        head.setGravity(Gravity.CENTER_VERTICAL);
        head.addView(Ui.tv(c, "考勤记录", 15.5f, Ui.INK, 1),
                new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
        head.addView(Ui.tv(c, "自动记录 · 最近 8 条", 11.5f, Ui.MUTED, 0));
        card.addView(head);

        List<LocalDate> dates = st.attendanceDates();
        if (dates.isEmpty()) {
            TextView empty = Ui.tv(c, "还没有考勤记录。设置公司地点并开启自动考勤，到达公司后会自动记下上班时间。",
                    12.5f, Ui.MUTED, 0);
            empty.setLineSpacing(Ui.dp(3), 1f);
            LinearLayout.LayoutParams elp = new LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
            elp.topMargin = Ui.dp(10);
            elp.bottomMargin = Ui.dp(6);
            card.addView(empty, elp);
            return;
        }

        int count = Math.min(8, dates.size());
        for (int i = 0; i < count; i++) {
            if (i > 0) {
                View line = new View(c);
                line.setBackgroundColor(Ui.HAIR);
                card.addView(line, new LinearLayout.LayoutParams(
                        LinearLayout.LayoutParams.MATCH_PARENT, Ui.dp(1)));
            }
            final LocalDate d = dates.get(i);
            Store.AttRecord rec = st.attendanceOf(d);
            if (rec == null) rec = new Store.AttRecord();
            Shift s = st.shiftFor(d);

            LinearLayout row = new LinearLayout(c);
            row.setOrientation(LinearLayout.HORIZONTAL);
            row.setGravity(Gravity.CENTER_VERTICAL);
            row.setPadding(Ui.dp(4), Ui.dp(10), Ui.dp(4), Ui.dp(10));
            row.setBackground(Ui.rippleClear());
            row.setClickable(true);
            row.setFocusable(true);
            if (c instanceof Activity) {
                row.setOnClickListener(v -> Dialogs.showAttendanceDetail((Activity) c, d, onChanged));
            }

            TextView badge = Ui.tv(c, s.badge(), s.badge().length() > 1 ? 11.5f : 13.5f,
                    s.work ? Ui.readable(s.color) : Ui.GREEN_DARK, 1);
            badge.setGravity(Gravity.CENTER);
            badge.setBackground(Ui.oval(s.softColor));
            row.addView(badge, new LinearLayout.LayoutParams(Ui.dp(34), Ui.dp(34)));

            LinearLayout col = new LinearLayout(c);
            col.setOrientation(LinearLayout.VERTICAL);
            LinearLayout.LayoutParams mlp = new LinearLayout.LayoutParams(
                    0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f);
            mlp.leftMargin = Ui.dp(10);
            row.addView(col, mlp);
            col.addView(Ui.tv(c, Fmt.date(d) + " " + Fmt.week(d) + " · " + s.name, 13.5f, Ui.INK, 1));

            String inText = rec.in > 0 ? AttendanceStats.time(d,rec.in) : "--:--";
            String outText = rec.paused(System.currentTimeMillis())?"午休中":rec.waiting()?"未返岗":rec.out > 0 ? AttendanceStats.time(d,rec.end()) : "未记录";
            TextView times = Ui.tv(c, "上班 " + inText + "   ·   下班 " + outText, 12, Ui.MUTED, 0);
            LinearLayout.LayoutParams tlp = new LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT);
            tlp.topMargin = Ui.dp(2);
            col.addView(times, tlp);

            long workMs = AttendanceStats.workMillis(rec, d, System.currentTimeMillis());
            if (rec.in > 0 && rec.out > 0 && workMs > 0) {
                String dur = AttendanceStats.durationText(workMs);
                TextView dv = Ui.tv(c, dur, 11.5f, Ui.MUTED, 1);
                LinearLayout.LayoutParams dlp = new LinearLayout.LayoutParams(
                        LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT);
                dlp.leftMargin = Ui.dp(6);
                row.addView(dv, dlp);
            }
            card.addView(row, new LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT));
        }
    }

    private void buildGuideCard() {
        LinearLayout card = Ui.card(c);
        card.setOrientation(LinearLayout.HORIZONTAL);
        card.setGravity(Gravity.CENTER_VERTICAL);
        card.setPadding(Ui.dp(14), Ui.dp(14), Ui.dp(14), Ui.dp(14));
        Ui.tap(card);
        card.setClickable(true);
        card.setFocusable(true);
        card.setOnClickListener(v -> c.startActivity(new Intent(c, BatteryGuideActivity.class)));

        card.addView(Ui.iconBox(c, R.drawable.ic_battery, 0xFFE58A1F, 0xFFFFF1DE, 42, 14));
        LinearLayout col = new LinearLayout(c);
        col.setOrientation(LinearLayout.VERTICAL);
        LinearLayout.LayoutParams mlp = new LinearLayout.LayoutParams(
                0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f);
        mlp.leftMargin = Ui.dp(12);
        card.addView(col, mlp);
        col.addView(Ui.tv(c, "开机自启动与后台保活", 15.5f, Ui.INK, 1));
        PowerManager pm = (PowerManager) c.getSystemService(Context.POWER_SERVICE);
        boolean ignoring = Build.VERSION.SDK_INT >= 23 && pm != null
                && pm.isIgnoringBatteryOptimizations(c.getPackageName());
        boolean background=LocationHelper.hasBackgroundPermission(c);
        String summary = !Store.get(c).attendanceOn ? "开启自动考勤后随系统恢复" : !background ? "需允许后台定位，才能在重启后自动记录"
                : ignoring ? "已允许后台定位 · 查看厂商自启动设置" : "已允许后台定位 · 检查电池优化设置";
        TextView s = Ui.tv(c,summary,12,background ? Ui.MUTED : 0xFF995600,0);
        LinearLayout.LayoutParams stlp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        stlp.topMargin = Ui.dp(2);
        col.addView(s, stlp);

        ImageView chev = new ImageView(c);
        chev.setImageResource(R.drawable.ic_chevron_right);
        chev.setColorFilter(Ui.MUTED);
        card.addView(chev, new LinearLayout.LayoutParams(Ui.dp(20), Ui.dp(20)));

        LinearLayout.LayoutParams clp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        clp.topMargin = Ui.dp(12);
        content.addView(card, clp);
    }

    private void buildFooter() {
        TextView footer = Ui.tv(c, "考勤时间基于定位范围自动估算，仅供个人记录参考。", 11, Ui.MUTED, 0);
        footer.setGravity(Gravity.CENTER);
        LinearLayout.LayoutParams flp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        flp.topMargin = Ui.dp(14);
        content.addView(footer, flp);
    }
}
