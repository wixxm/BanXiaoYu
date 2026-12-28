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
    private TextView statusLabel, trackingDetail, planLabel, phase, smartStatus;
    private String preview() {
        Store.State st=Store.get(c);
        java.time.LocalDate d=WorkPlan.current(st,System.currentTimeMillis());
        WorkPlan p=new WorkPlan(st,d);
        boolean lunch=st.lunchReady() && st.lunchAlarm && new Lunch(st,p).eligible;
        String source=p.timed && (!p.shift.work || p.end>p.shift.endMin) ? st.dutyTitle(d) : p.shift.name;
        return (d.equals(LocalDate.now()) ? "今日" : "昨日跨夜") + "定位计划\n"
                + ShiftChecks.preview(p,st.attendanceOf(d),source,lunch);
    }
    private String smartText(){
        if(!SmartChecks.enabled(c))return "仅使用原有班次计划与系统位置更新";
        if(!Store.get(c).attendanceOn)return "开启自动考勤后生效";
        if(SmartChecks.pending())return SmartChecks.pendingText()+" · 等待第二次有效位置";
        return AttendanceService.motionStatus();
    }
    public void updateStatus() {
        if(smartStatus!=null)smartStatus.setText(smartText());
        if (statusLabel!=null && Store.get(c).attendanceOn) statusLabel.setText(AttendanceService.status());
        if(trackingDetail!=null)trackingDetail.setText(AttendanceService.nextTime());
        if(planLabel!=null)planLabel.setText(AttendanceService.lastTime());
        if(phase!=null){
            String origin=AttendanceService.lastSource();
            phase.setText(AttendanceService.phase()+(origin.isEmpty()?"":"  ·  上次"+origin)+"  ·  查看计划  ›");
        }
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
        LinearLayout header=row();header.addView(Ui.tv(c,"我的",26,Ui.INK,2),Ui.lp(0,-2,1));
        header.addView(Ui.theme(c));content.addView(header);
        buildAttendanceCard(st);
        LinearLayout options=Ui.card(c);options.setPadding(Ui.dp(16),0,Ui.dp(16),0);
        content.addView(Ui.spacer(c,12));content.addView(options);
        option(options,"诊断日志",Trace.enabled(c)?"记录中":"已关闭",true);
        options.addView(Ui.hairline(c));option(options,c.getString(R.string.about_app,c.getString(R.string.app_name)),"v"+Trace.version(c),false);
        buildGuideCard();buildRecordsCard(st);buildFooter();
    }

    private LinearLayout row(){LinearLayout r=Ui.horizontal(c);r.setGravity(Gravity.CENTER_VERTICAL);return r;}
    private void option(LinearLayout box,String label,String value,boolean logs){
        LinearLayout r=row();r.setMinimumHeight(Ui.dp(56));
        if(logs)r.addView(Ui.iconBox(c,R.drawable.ic_stats,Ui.BRAND,Ui.BRAND_SOFT,34,12));
        else {ImageView mark=new ImageView(c);mark.setImageResource(R.mipmap.ic_launcher);r.addView(mark,Ui.lp(Ui.dp(36),Ui.dp(36)));}
        TextView t=Ui.tv(c,label,15,Ui.INK,1);t.setPadding(Ui.dp(10),0,0,0);if(!logs){LinearLayout col=Ui.vertical(c);col.addView(t);TextView hint=Ui.tv(c,"版本信息与更新记录",11,Ui.MUTED,0);hint.setPadding(Ui.dp(10),0,0,0);col.addView(hint);r.addView(col,Ui.lp(0,-2,1));r.setMinimumHeight(Ui.dp(66));}
        else r.addView(t,Ui.lp(0,-2,1));
        r.addView(Ui.tv(c,value+"  ›",12,Ui.MUTED,1));r.setOnClickListener(v->InfoActivity.open(c,logs));Ui.press(r);box.addView(r);
    }
    private TextView slot(LinearLayout root,String label){
        LinearLayout column=Ui.vertical(c);root.addView(column,Ui.lp(0,-2,1));column.addView(Ui.tv(c,label,12,Ui.MUTED,1));
        TextView value=Ui.number(c,"—",29);value.setAutoSizeTextTypeUniformWithConfiguration(14,29,1,android.util.TypedValue.COMPLEX_UNIT_SP);
        column.addView(value,Ui.lp(-1,Ui.dp(42)));return value;
    }
    private void showSmart(){
        Activity a=(Activity)c;
        LinearLayout sheet=Dialogs.sheetRoot(a,"智能模式",smartText());
        String[][] rows={{"在公司","按半小时检查。持续移动或围栏变化会提前检查，移动触发后冷却 5 分钟。"},
            {"靠近边界","每 30 秒补查，移动后最多 2 分钟，靠近边界最多 5 分钟。"},
            {"确认进出","两次同方向有效位置需相隔至少 15 秒。2 分钟内确认，采用第一次有效位置的时间。反向证据会撤销候选。"},
            {"外出途中","前 20 分钟每 2 分钟，之后每 5 分钟。离公司范围超过 1 公里时改为每 12 分钟。午休和下班沿用专门计划。"},
            {"设备兼容","优先用显著运动传感器，缺少时尝试低频加速度感知。系统围栏需要精确与后台定位。系统休眠可能延迟检查。"}};
        for(String[] item:rows){sheet.addView(Ui.tv(c,item[0],15,Ui.INK,1));
            TextView detail=Ui.tv(c,item[1],13,Ui.MUTED,0);detail.setLineSpacing(Ui.dp(3),1);
            detail.setPadding(0,Ui.dp(4),0,Ui.dp(12));sheet.addView(detail);}
        option(sheet,"诊断日志",Trace.enabled(c)?"记录中":"已关闭",true);Dialogs.showSheet(a,sheet);
    }
    private void showPlan(){
        Activity a=(Activity)c;
        LinearLayout sheet=Dialogs.sheetRoot(a,"定位计划",AttendanceService.details());
        TextView plan=Ui.tv(c,preview(),14,Ui.INK,1);plan.setLineSpacing(Ui.dp(7),1f);sheet.addView(plan);
        TextView tip=Ui.tv(c,"最近有效位置包括主动和被动更新。实际检查可能因系统休眠而延迟。下班只检查是否离开公司，家庭地点仅用于午休识别。",13,Ui.MUTED,0);
        String source=AttendanceService.lastSource();if(!source.isEmpty())tip.setText("上次来源为"+source+"定位。"+tip.getText());
        tip.setPadding(0,Ui.dp(14),0,Ui.dp(12));sheet.addView(tip);
        option(sheet,"诊断日志",Trace.enabled(c)?"记录中":"已关闭",true);Dialogs.showSheet(a,sheet);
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
        col.addView(Ui.tv(c, "自动考勤", 16, Ui.INK, 1));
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

        LinearLayout smart=row();smart.setPadding(0,Ui.dp(14),0,Ui.dp(4));
        LinearLayout copy=Ui.vertical(c);smart.addView(copy,Ui.lp(0,-2,1));
        copy.addView(Ui.tv(c,"智能模式   ›",15,Ui.INK,1));
        smartStatus=Ui.tv(c,smartText(),12,Ui.MUTED,0);copy.addView(smartStatus);
        copy.setOnClickListener(v->showSmart());
        ToggleView mode=new ToggleView(c,SmartChecks.enabled(c));mode.setContentDescription("智能模式开关");
        mode.setOnChangeListener(on->{SmartChecks.set(c,on);updateStatus();
            Toast.makeText(c,on?"已开启智能模式":"已恢复按班次检查",Toast.LENGTH_SHORT).show();});
        smart.addView(mode);card.addView(smart);
        trackingDetail=null;phase=null;
        planLabel=null;
        if(st.attendanceOn) {
            LinearLayout panel=Ui.vertical(c);panel.setPadding(Ui.dp(15),Ui.dp(13),Ui.dp(12),Ui.dp(12));
            panel.setBackground(Ui.rippleWith(Ui.bg(Ui.BRAND_SOFT,19)));
            LinearLayout line=row();trackingDetail=slot(line,"下次计划检查");planLabel=slot(line,"最近有效位置");
            panel.addView(line);panel.addView(Ui.hairline(c));panel.addView(Ui.spacer(c,8));
            phase=Ui.tv(c,"",13,Ui.BRAND,1);panel.addView(phase);panel.setOnClickListener(v->showPlan());
            card.addView(Ui.spacer(c,12));card.addView(panel,Ui.lp(-1,-2));updateStatus();
            if(c.checkSelfPermission(android.Manifest.permission.ACCESS_FINE_LOCATION)!=android.content.pm.PackageManager.PERMISSION_GRANTED)
                card.addView(Ui.tv(c,"仅有大致位置权限，建议在系统设置中开启精确位置。",13,Ui.ACCENT,1));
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
        card.addView(stepperRow("公司半径", st.companyRadius + " 米", v -> {
            int nr = st.companyRadius + v * 50;
            if (nr >= 50 && nr <= 1000) {
                if(st.hasHome() && overlapsHome(st,st.companyLat,st.companyLon,nr))return;
                st.setCompanyRadius(nr);
                if (st.attendanceOn) AttendanceService.start(c);
                onChanged.run();
            }
        }));
        card.addView(Ui.spacer(c,6));card.addView(Ui.hairline(c));
        LinearLayout home=row();home.setMinimumHeight(Ui.dp(58));
        home.addView(Ui.iconBox(c,R.drawable.ic_home,Ui.BRAND,Ui.BRAND_SOFT,34,12));
        LinearLayout title=Ui.vertical(c);title.setPadding(Ui.dp(10),0,Ui.dp(6),0);
        title.addView(Ui.tv(c,"家庭地点",15,Ui.INK,1));
        String detail=!st.hasHome()?"仅用于午休识别":st.overlaps(st.homeLat,st.homeLon,st.homeRadius)?"范围重叠，请检查":"已设置 · 半径 "+st.homeRadius+" 米";
        title.addView(Ui.tv(c,detail,12,Ui.MUTED,0));home.addView(title,Ui.lp(0,-2,1));
        home.addView(Ui.tv(c,st.hasHome()?"编辑  ›":"设置  ›",14,Ui.BRAND,1));
        home.setOnClickListener(v->LunchEditor.home((MainActivity)c,onChanged));Ui.press(home);card.addView(home);


    }

    private boolean overlapsHome(Store.State st,double lat,double lon,int radius){
        if(!st.hasHome()||!Double.isFinite(lat)||!Double.isFinite(lon))return false;
        float[] result=new float[1];
        Location.distanceBetween(st.homeLat,st.homeLon,lat,lon,result);
        if(result[0]>radius+st.homeRadius)return false;
        Toast.makeText(c,"公司与家庭范围重叠，请调整地点或半径",Toast.LENGTH_LONG).show();return true;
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
            if(overlapsHome(st,loc.getLatitude(),loc.getLongitude(),st.companyRadius))return;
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
            badge.setBackground(Ui.oval(Ui.dark?Ui.SOFT:s.softColor));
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
            boolean trip=SmartChecks.trip(c,st,d,rec,System.currentTimeMillis());
            TextView times = Ui.tv(c, "上班 " + inText + (trip?"   ·   外出中 ":"   ·   下班 ") + outText, 12, Ui.MUTED, 0);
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
        TextView s = Ui.tv(c,summary,12,background ? Ui.MUTED : Ui.ACCENT,0);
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
