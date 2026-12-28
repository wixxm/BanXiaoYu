package com.cindy.shiftalarm;

import android.content.Context;
import android.view.Gravity;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import java.util.ArrayList;
import java.util.List;

/** 闹钟页：班前叫醒规则、休息日叫醒、响铃方式、接下来的闹钟与预览。 */
public class AlarmsView extends ScrollView {
    private interface BoolSetter {
        void set(boolean v);
    }

    private static class Row {
        long at;
        TextView tv;
    }

    private long nextAt;
    private android.graphics.Bitmap cropped;
    private boolean expanded;
    private final Context c;
    private final Runnable onChanged;
    private final LinearLayout content;
    private final List<Row> rows = new ArrayList<>();

    public AlarmsView(Context context, Runnable onChanged) {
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
        rows.clear();
        final Store.State st = Store.get(c);

        // 标题
        LinearLayout header=Ui.horizontal(c);header.setGravity(Gravity.CENTER_VERTICAL);
        header.addView(Ui.tv(c,"闹钟",26,Ui.INK,2),Ui.lp(0,-2,1));header.addView(Ui.theme(c));content.addView(header);
        java.util.List<Scheduler.AlarmItem> next=Scheduler.upcoming(c,1,System.currentTimeMillis());
        LinearLayout hero=Ui.vertical(c);hero.setPadding(Ui.dp(18),Ui.dp(16),Ui.dp(18),Ui.dp(16));
        hero.setBackground(Ui.bg(Ui.SURFACE,23));hero.setClipToOutline(true);
        android.graphics.drawable.BitmapDrawable banner=(android.graphics.drawable.BitmapDrawable)c.getDrawable(Ui.dark?R.drawable.shore_dusk:R.drawable.shore_dawn);
        android.graphics.Bitmap bitmap=banner.getBitmap();
        int scale=bitmap.getHeight();
        if(cropped==null)cropped=android.graphics.Bitmap.createBitmap(bitmap,0,scale*9/46,bitmap.getWidth(),scale*20/46);
        android.graphics.drawable.BitmapDrawable scene=new android.graphics.drawable.BitmapDrawable(c.getResources(),cropped);
        scene.setGravity(Gravity.FILL);hero.setBackground(scene);nextAt=next.isEmpty()?0:next.get(0).triggerAt;
        hero.setOutlineProvider(new android.view.ViewOutlineProvider(){public void getOutline(View v,android.graphics.Outline out){out.setRoundRect(0,0,v.getWidth(),v.getHeight(),Ui.dp(24));}});
        hero.setMinimumHeight(Ui.dp(168));
        hero.addView(Ui.tv(c,next.isEmpty()?"暂无闹钟":Fmt.dayShort(next.get(0).triggerDate)+" · 下次叫醒",14,Ui.INK,1));
        hero.addView(Ui.number(c,next.isEmpty()?"--:--":Fmt.hm(next.get(0).triggerAt),44));
        TextView music=Ui.tv(c,"♫  "+Ringtones.selected(c).title+"  ›",13,Ui.INK,1);music.setSingleLine();music.setMaxWidth(Ui.dp(160));
        music.setBackground(Ui.rippleWith(Ui.glass(18,false)));music.setPadding(Ui.dp(12),Ui.dp(8),Ui.dp(12),Ui.dp(8));
        music.setOnClickListener(v->c.startActivity(new android.content.Intent(c,RingtoneActivity.class)));hero.addView(Ui.spacer(c,10));hero.addView(music,Ui.lp(-2,-2));
        content.addView(Ui.spacer(c,12));content.addView(hero,Ui.lp(-1,Ui.dp(176)));

        buildWorkCard(st);
        LunchEditor.addCard((android.app.Activity)c,content,onChanged::run);
        buildRestCard(st);
        buildModeCard(st);
        buildUpcomingCard();
        buildWakeWarning();

        // 预览按钮
        TextView preview = Ui.tv(c, "预览响铃 · 15 秒后", 16, 0xFFFFFFFF, 1);
        preview.setGravity(Gravity.CENTER);
        preview.setBackground(Ui.rippleWith(Ui.bg(0xFF126F69, 18)));
        preview.setClickable(true);
        preview.setFocusable(true);
        preview.setOnClickListener(v -> {
            Scheduler.scheduleTest(c, 15000);
            Toast.makeText(c, "15 秒后响铃，可以锁屏或切到后台试试", Toast.LENGTH_SHORT).show();
        });
        LinearLayout.LayoutParams plp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, Ui.dp(54));
        plp.topMargin = Ui.dp(16);
        content.addView(preview, plp);

        TextView footer = Ui.tv(c, "闹钟会跟随排班自动重排；重启手机或改时间后也会恢复。", 11, Ui.MUTED, 0);
        footer.setGravity(Gravity.CENTER);
        LinearLayout.LayoutParams flp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        flp.topMargin = Ui.dp(12);
        content.addView(footer, flp);

        TextView wakeHelp = Ui.tv(c, "锁屏不能唤醒？查看后台与锁屏设置  ›", 12, Ui.BRAND, 1);
        wakeHelp.setGravity(Gravity.CENTER);
        wakeHelp.setPadding(0, Ui.dp(8), 0, Ui.dp(4));
        wakeHelp.setOnClickListener(v -> {
            try {
                c.startActivity(new android.content.Intent(c, BatteryGuideActivity.class)
                        .addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK));
            } catch (Throwable ignored) {
            }
        });
        content.addView(wakeHelp, Ui.lp(-1, Ui.dp(42)));
    }

    private void buildWakeWarning() {
        boolean fullOk = true;
        if (android.os.Build.VERSION.SDK_INT >= 34) {
            try {
                android.app.NotificationManager nm = (android.app.NotificationManager)
                        c.getSystemService(Context.NOTIFICATION_SERVICE);
                fullOk = nm == null || nm.canUseFullScreenIntent();
            } catch (Throwable ignored) {
            }
        }
        boolean overlayOk = true;
        try {
            if (android.os.Build.VERSION.SDK_INT >= 23) {
                overlayOk = android.provider.Settings.canDrawOverlays(c);
            }
        } catch (Throwable ignored) {
        }
        if (fullOk && overlayOk) return;
        LinearLayout warn = new LinearLayout(c);
        warn.setOrientation(LinearLayout.VERTICAL);
        warn.setPadding(Ui.dp(14), Ui.dp(12), Ui.dp(14), Ui.dp(12));
        warn.setBackground(Ui.rippleWith(Ui.strokeBg(0xFFFFF6E8, 16, 0x33C4770A, 1)));
        warn.setClickable(true);
        warn.setFocusable(true);
        warn.setContentDescription("锁屏唤醒未开启，点按去设置全屏通知");
        warn.addView(Ui.tv(c, "锁屏唤醒权限未开启", 14, 0xFF8A5200, 1));
        TextView desc = Ui.tv(c, "需要开启「全屏通知」和「显示在其他应用上层」；小米还需允许后台弹出界面和锁屏显示。点此检查并设置  ›", 11.5f, 0xFF9A6418, 0);
        desc.setLineSpacing(Ui.dp(2), 1f);
        LinearLayout.LayoutParams dlp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        dlp.topMargin = Ui.dp(3);
        warn.addView(desc, dlp);
        warn.setOnClickListener(v -> {
            try {
                c.startActivity(new android.content.Intent(c, BatteryGuideActivity.class)
                        .addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK));
            } catch (Throwable ignored) {
            }
        });
        LinearLayout.LayoutParams wlp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        wlp.topMargin = Ui.dp(12);
        content.addView(warn, wlp);
    }

    private void buildWorkCard(final Store.State st) {
        LinearLayout card = Ui.card(c);
        card.setPadding(Ui.dp(16), Ui.dp(16), Ui.dp(12), Ui.dp(16));
        LinearLayout.LayoutParams clp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        clp.topMargin = Ui.dp(16);
        content.addView(card, clp);

        LinearLayout row = new LinearLayout(c);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.addView(Ui.iconBox(c, R.drawable.ic_bell, 0xFFE58A1F, 0xFFFFF1DE, 44, 14));

        LinearLayout col = new LinearLayout(c);
        col.setOrientation(LinearLayout.VERTICAL);
        LinearLayout.LayoutParams mlp = new LinearLayout.LayoutParams(
                0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f);
        mlp.leftMargin = Ui.dp(12);
        row.addView(col, mlp);
        col.addView(Ui.tv(c, "上班前叫醒", 16, Ui.INK, 1));
        TextView s = Ui.tv(c, "每个工作日自动响铃", 12, Ui.MUTED, 0);
        LinearLayout.LayoutParams stlp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        stlp.topMargin = Ui.dp(2);
        col.addView(s, stlp);

        ToggleView sw = new ToggleView(c, st.workWake);
        sw.setContentDescription("上班前叫醒开关");
        sw.setOnChangeListener(isChecked -> {
            st.setWorkWake(isChecked);
            onChanged.run();
        });
        row.addView(sw);
        card.addView(row);

        card.addView(leadRow("提前叫醒", st.lead + " 分钟", st.workWake, v -> {
            int nl = Math.max(1, Math.min(240, st.lead + v * 15));
            if (nl != st.lead) {
                st.setLead(nl);
                onChanged.run();
            }
        }, () -> Dialogs.showLeadInput((android.app.Activity) c, "提前叫醒", st.lead, 1, 240,
                null, value -> {
                    st.setLead(value);
                    onChanged.run();
                })));
        TextView leadTip = Ui.tv(c, "点数字可直接输入 1–240 分钟，−/+ 每次 15 分钟", 11.5f, Ui.MUTED, 0);
        LinearLayout.LayoutParams leadTipLp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        leadTipLp.topMargin = Ui.dp(4);
        card.addView(leadTip, leadTipLp);
        TextView custom=Ui.tv(c,"按班次设置提前时间"+(expanded?"  −":"  ＋"),14,Ui.BRAND,1);
        custom.setGravity(Gravity.CENTER_VERTICAL);
        custom.setOnClickListener(v->{expanded=!expanded;refresh();});
        card.addView(custom,Ui.lp(-1,Ui.dp(46)));
        if(expanded) {
            card.addView(Ui.tv(c,"未单独设置时跟随默认。值班与班次重叠时只响较早的闹钟。",12,Ui.MUTED,0));
            for(Shift shift:st.types) if(shift.work) addLead(card,st,shift.code,shift.name);
            if(st.dutyEnabled && st.dutyHasTime) addLead(card,st,"duty",st.dutyName);
            TextView reset=Ui.tv(c,"全部恢复默认",13,Ui.BRAND,1);
            reset.setGravity(Gravity.CENTER);
            reset.setOnClickListener(v->{st.leads.clear(); st.save();onChanged.run();});
            card.addView(reset,Ui.lp(-1,Ui.dp(42)));
        }
    }
    private void addLead(LinearLayout card,Store.State st,String key,String label) {
        card.addView(leadRow(label,(st.leads.containsKey(key)?"":"默认 ")+st.leadFor(key)+"分",st.workWake,dir->{
            int n=Math.max(1,Math.min(240,st.leadFor(key)+dir*15));
            if(n!=st.leadFor(key)) { st.leads.put(key,n);st.save();onChanged.run(); }
        }, () -> Dialogs.showLeadInput((android.app.Activity) c, label + " · 提前叫醒",
                st.leadFor(key), 1, 240, () -> {
                    st.leads.remove(key);
                    st.save();
                    onChanged.run();
                }, value -> {
                    st.leads.put(key, value);
                    st.save();
                    onChanged.run();
                })));
    }

    private void buildRestCard(final Store.State st) {
        LinearLayout card = Ui.card(c);
        card.setPadding(Ui.dp(16), Ui.dp(14), Ui.dp(12), Ui.dp(14));
        LinearLayout.LayoutParams clp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        clp.topMargin = Ui.dp(12);
        content.addView(card, clp);

        LinearLayout row = new LinearLayout(c);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.addView(Ui.iconBox(c, R.drawable.ic_moon, 0xFF1FA97A, 0xFFDFF5EC, 40, 13));

        LinearLayout col = new LinearLayout(c);
        col.setOrientation(LinearLayout.VERTICAL);
        LinearLayout.LayoutParams mlp = new LinearLayout.LayoutParams(
                0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f);
        mlp.leftMargin = Ui.dp(12);
        row.addView(col, mlp);
        col.addView(Ui.tv(c, "休息日叫醒", 15.5f, Ui.INK, 1));
        TextView s = Ui.tv(c, "休息日也按时起床，保持节奏", 12, Ui.MUTED, 0);
        LinearLayout.LayoutParams stlp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        stlp.topMargin = Ui.dp(2);
        col.addView(s, stlp);

        ToggleView sw = new ToggleView(c, st.restWake);
        sw.setContentDescription("休息日叫醒开关");
        sw.setOnChangeListener(isChecked -> {
            st.setRestWake(isChecked);
            onChanged.run();
        });
        row.addView(sw);
        card.addView(row);

        if (st.restWake) {
            card.addView(leadRow("起床时间", Shift.hhmm(st.restTime), true, v -> {
                int nt = st.restTime + v * 15;
                if (nt >= 300 && nt <= 660) {
                    st.setRestTime(nt);
                    onChanged.run();
                }
            }, null));
        }
    }

    /** 带 − / + 的一行设置。delta 为 -1 / +1；edit 不为 null 时点数值可手动输入。 */
    private LinearLayout leadRow(String label, String value, boolean enabled, final IntSetter setter,
                                 final Runnable edit) {
        LinearLayout row = new LinearLayout(c);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        LinearLayout.LayoutParams rlp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        rlp.topMargin = Ui.dp(14);
        row.setLayoutParams(rlp);

        TextView lab = Ui.tv(c, label, 13.5f, Ui.MUTED, 1);
        row.addView(lab, new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));

        TextView minus = Ui.circleBtn(c, "−");
        minus.setContentDescription(label + "减少");
        TextView valueTv = Ui.tv(c, value, 18, Ui.INK, 1);
        valueTv.setGravity(Gravity.CENTER);
        valueTv.setMinWidth(Ui.dp(88));
        TextView plus = Ui.circleBtn(c, "+");
        plus.setContentDescription(label + "增加");

        minus.setOnClickListener(v -> {
            if (enabled) setter.apply(-1);
        });
        plus.setOnClickListener(v -> {
            if (enabled) setter.apply(1);
        });
        if (!enabled) {
            row.setAlpha(0.38f);
            minus.setEnabled(false);
            plus.setEnabled(false);
            if (edit != null) valueTv.setEnabled(false);
        }
        if (edit != null) {
            valueTv.setBackground(Ui.rippleWith(Ui.bg(Ui.SOFT, 12)));
            valueTv.setPadding(Ui.dp(10), Ui.dp(7), Ui.dp(10), Ui.dp(7));
            valueTv.setClickable(true);
            valueTv.setFocusable(true);
            valueTv.setContentDescription(label + " 当前 " + value + "，点按手动输入");
            valueTv.setOnClickListener(v -> {
                if (enabled) edit.run();
            });
        }
        row.addView(minus);
        LinearLayout.LayoutParams vlp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        vlp.leftMargin = Ui.dp(8);
        vlp.rightMargin = Ui.dp(8);
        row.addView(valueTv, vlp);
        row.addView(plus);
        return row;
    }

    private interface IntSetter {
        void apply(int delta);
    }

    private void buildModeCard(final Store.State st) {
        LinearLayout card = Ui.card(c);
        card.setPadding(Ui.dp(16), Ui.dp(16), Ui.dp(16), Ui.dp(10));
        LinearLayout.LayoutParams clp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        clp.topMargin = Ui.dp(12);
        content.addView(card, clp);

        card.addView(Ui.tv(c, "响铃方式", 16, Ui.INK, 2));
        LinearLayout sounds = Ui.horizontal(c);
        sounds.setGravity(Gravity.CENTER_VERTICAL);
        sounds.setBackground(Ui.rippleWith(Ui.bg(Ui.BRAND_SOFT, 14)));
        sounds.setPadding(Ui.dp(12), Ui.dp(12), Ui.dp(10), Ui.dp(12));
        sounds.addView(Ui.tv(c, "闹钟铃声", 14, Ui.INK, 1));
        TextView current = Ui.tv(c, Ringtones.selected(c).title, 14, Ui.BRAND, 1);
        current.setSingleLine();
        current.setEllipsize(android.text.TextUtils.TruncateAt.MIDDLE);
        current.setGravity(Gravity.END);
        current.setPadding(Ui.dp(8),0,Ui.dp(6),0);
        sounds.addView(current,Ui.lp(0,-2,1));
        sounds.addView(Ui.iconBox(c,R.drawable.ic_chevron_right,Ui.BRAND,0,30,15));
        sounds.setOnClickListener(v -> c.startActivity(new android.content.Intent(c,RingtoneActivity.class)));
        card.addView(Ui.spacer(c,10));
        card.addView(sounds,Ui.lp(-1,-2));
        TextView s = Ui.tv(c, "选择渐强速度和关闭方式", 12, Ui.MUTED, 0);
        LinearLayout.LayoutParams stlp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        stlp.topMargin = Ui.dp(12);
        card.addView(s, stlp);

        final String[] modes = {"gentle", "standard", "strong"};
        final String[] labels = {"温和", "标准", "强力"};
        LinearLayout seg = new LinearLayout(c);
        seg.setOrientation(LinearLayout.HORIZONTAL);
        seg.setBackground(Ui.bg(Ui.SOFT, 16));
        seg.setPadding(Ui.dp(4), Ui.dp(4), Ui.dp(4), Ui.dp(4));
        for (int i = 0; i < modes.length; i++) {
            final String mode = modes[i];
            final boolean selected = mode.equals(st.mode);
            TextView item = Ui.tv(c, labels[i], 13.5f, selected ? Ui.SURFACE : Ui.MUTED, selected ? 1 : 0);
            item.setGravity(Gravity.CENTER);
            item.setPadding(0, Ui.dp(9), 0, Ui.dp(9));
            item.setBackground(selected ? Ui.rippleWith(Ui.bg(Ui.BRAND, 12)) : Ui.rippleClear());
            item.setClickable(true);
            item.setContentDescription(labels[i] + "模式");
            item.setOnClickListener(v -> {
                if (!mode.equals(st.mode)) {
                    st.setMode(mode);
                    onChanged.run();
                }
            });
            seg.addView(item, new LinearLayout.LayoutParams(0,
                    LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
        }
        LinearLayout.LayoutParams segLp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        segLp.topMargin = Ui.dp(12);
        card.addView(seg, segLp);

        TextView desc = Ui.tv(c, Store.modeDesc(st.mode), 12.5f, Ui.MUTED, 0);
        desc.setLineSpacing(Ui.dp(3), 1f);
        LinearLayout.LayoutParams dlp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        dlp.topMargin = Ui.dp(10);
        card.addView(desc, dlp);

        card.addView(toggleRow("响铃时震动", st.vibrate, v -> st.setVibrate(v)));
        card.addView(toggleRow("允许小睡 5 分钟", st.snooze, v -> st.setSnooze(v)));
    }

    private LinearLayout toggleRow(String title, boolean checked, final BoolSetter setter) {
        LinearLayout row = new LinearLayout(c);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(0, Ui.dp(6), 0, Ui.dp(6));
        row.addView(Ui.tv(c, title, 14, Ui.INK_SOFT, 0),
                new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
        ToggleView sw = new ToggleView(c, checked);
        sw.setContentDescription(title);
        sw.setOnChangeListener(setter::set);
        row.addView(sw);
        return row;
    }

    private void buildUpcomingCard() {
        LinearLayout card = Ui.card(c);
        card.setPadding(Ui.dp(16), Ui.dp(16), Ui.dp(16), Ui.dp(12));
        LinearLayout.LayoutParams clp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        clp.topMargin = Ui.dp(12);
        content.addView(card, clp);

        card.addView(Ui.tv(c, "接下来会响", 15.5f, Ui.INK, 1));

        long now = System.currentTimeMillis();
        List<Scheduler.AlarmItem> items = Scheduler.upcoming(c, 4, now);
        if (items.isEmpty()) {
            TextView empty = Ui.tv(c, "暂时没有排程的闹钟，开启上面的叫醒开关试试", 12.5f, Ui.MUTED, 0);
            LinearLayout.LayoutParams elp = new LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT);
            elp.topMargin = Ui.dp(10);
            card.addView(empty, elp);
            return;
        }

        boolean first = true;
        for (final Scheduler.AlarmItem it : items) {
            if (!first) {
                View line = new View(c);
                line.setBackgroundColor(Ui.HAIR);
                card.addView(line, new LinearLayout.LayoutParams(
                        LinearLayout.LayoutParams.MATCH_PARENT, Ui.dp(1)));
            }
            first = false;

            LinearLayout row = new LinearLayout(c);
            row.setOrientation(LinearLayout.HORIZONTAL);
            row.setGravity(Gravity.CENTER_VERTICAL);
            row.setPadding(0, Ui.dp(10), 0, Ui.dp(10));

            Shift s = Store.get(c).shiftById(it.shiftCode);
            TextView badge = Ui.tv(c, Lunch.ALARM_CODE.equals(it.shiftCode)?"午":s.badge(), s.badge().length() > 1 ? 11.5f : 14,
                    s.work ? Ui.readable(s.color) : Ui.GREEN_DARK, 1);
            badge.setGravity(Gravity.CENTER);
            badge.setBackground(Ui.oval(Ui.dark?Ui.SOFT:s.softColor));
            row.addView(badge, new LinearLayout.LayoutParams(Ui.dp(36), Ui.dp(36)));

            LinearLayout col = new LinearLayout(c);
            col.setOrientation(LinearLayout.VERTICAL);
            LinearLayout.LayoutParams mlp = new LinearLayout.LayoutParams(
                    0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f);
            mlp.leftMargin = Ui.dp(10);
            row.addView(col, mlp);

            col.addView(Ui.tv(c, Fmt.dayShort(it.triggerDate) + " " + Fmt.hm(it.triggerAt), 15.5f, Ui.INK, 1));
            TextView lab = Ui.tv(c, it.label, 11.5f, Ui.MUTED, 0);
            LinearLayout.LayoutParams llp = new LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT);
            llp.topMargin = Ui.dp(1);
            col.addView(lab, llp);

            TextView cd = Ui.tv(c, Fmt.countdownShort(it.triggerAt - now) + "后", 11.5f, Ui.MUTED, 1);
            LinearLayout.LayoutParams rlp = new LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT);
            rlp.leftMargin = Ui.dp(6);
            row.addView(cd, rlp);
            Row r = new Row();
            r.at = it.triggerAt;
            r.tv = cd;
            rows.add(r);

            card.addView(row, new LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT));
        }
    }

    /** 更新时间列表里的相对倒计时。 */
    public void tick() {
        long now = System.currentTimeMillis();
        if(nextAt>0 && now>=nextAt){refresh();return;}
        for (Row r : rows) {
            if (r.tv != null) r.tv.setText(Fmt.countdownShort(r.at - now) + "后");
        }
    }
}
