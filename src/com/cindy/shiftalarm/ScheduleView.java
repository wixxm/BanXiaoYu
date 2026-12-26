package com.cindy.shiftalarm;

import android.app.Activity;
import android.content.Context;
import android.content.Intent;
import android.graphics.Color;
import android.view.Gravity;
import android.view.View;
import android.widget.FrameLayout;
import android.widget.HorizontalScrollView;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import java.time.LocalDate;


/** 排班页：当前模板、循环预览、月历（可临时调班）与本月统计。 */
public class ScheduleView extends ScrollView {
    private final Context c;
    private final Dialogs.OnChanged onChanged;
    private final LinearLayout content;
    private final MonthCalendar calendar;

    public ScheduleView(Context context, Dialogs.OnChanged onChanged) {
        super(context);
        this.c = context;
        this.onChanged = onChanged;
        calendar = new MonthCalendar(c,onChanged,false, this::refresh);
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
        buildHeader();
        calendar.draw(content);
        buildDuty();
        buildTemplate();
    }

    private void buildDuty() {
        final Store.State st = Store.get(c);
        final LocalDate today = LocalDate.now();
        LinearLayout card = Ui.card(c);
        card.setOrientation(LinearLayout.HORIZONTAL);
        card.setGravity(Gravity.CENTER_VERTICAL);
        card.setPadding(Ui.dp(14), Ui.dp(14), Ui.dp(14), Ui.dp(14));
        Ui.tap(card);
        LinearLayout.LayoutParams clp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        clp.topMargin = Ui.dp(12);
        content.addView(card, clp);

        FrameLayout badge = new FrameLayout(c);
        int soft = st.dutyEnabled
                ? Color.argb(40, Color.red(st.dutyColor), Color.green(st.dutyColor), Color.blue(st.dutyColor))
                : Ui.SOFT;
        badge.setBackground(Ui.bg(soft, 14));
        View dot = new View(c);
        dot.setBackground(Ui.oval(st.dutyEnabled ? st.dutyColor : 0xFFB9B7C2));
        badge.addView(dot, new FrameLayout.LayoutParams(Ui.dp(10), Ui.dp(10), Gravity.CENTER));
        badge.setLayoutParams(new LinearLayout.LayoutParams(Ui.dp(40), Ui.dp(40)));
        card.addView(badge);

        LinearLayout col = new LinearLayout(c);
        col.setOrientation(LinearLayout.VERTICAL);
        LinearLayout.LayoutParams mlp = new LinearLayout.LayoutParams(
                0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f);
        mlp.leftMargin = Ui.dp(12);
        card.addView(col, mlp);
        col.addView(Ui.tv(c, st.dutyEnabled ? st.dutyName : "值班轮期", 15.5f, Ui.INK, 1));
        TextView sub = Ui.tv(c, dutySubtitle(st, today), 12, Ui.MUTED, 0);
        sub.setLineSpacing(Ui.dp(2), 1f);
        LinearLayout.LayoutParams slp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        slp.topMargin = Ui.dp(2);
        col.addView(sub, slp);

        TextView set = Ui.tv(c, "设置", 13, Ui.BRAND, 1);
        set.setPadding(Ui.dp(16), Ui.dp(9), Ui.dp(16), Ui.dp(9));
        set.setBackground(Ui.rippleWith(Ui.bg(Ui.BRAND_SOFT, 100)));
        set.setClickable(true);
        set.setFocusable(true);
        set.setOnClickListener(v -> Dialogs.showDutyEditor((Activity) c, onChanged));
        card.addView(set);
    }

    private String dutySubtitle(Store.State st, LocalDate today) {
        if (!st.dutyEnabled) return "开启后按周期在日历里标出值班日";
        LocalDate next = st.nextDuty(today);
        if (next == null) return "按固定间隔循环";
        long days = java.time.temporal.ChronoUnit.DAYS.between(today, next);
        String when = days == 0 ? "今天" : (days == 1 ? "明天" : days + " 天后");
        return "每 " + st.dutyInterval + " 天一次  ·  " + Fmt.date(next) + "（" + when + "）"
                + (st.dutyHasTime ? "\n" + st.dutyRangeText() : "");
    }

    private void buildHeader() {
        LinearLayout row=Ui.horizontal(c);row.setGravity(Gravity.CENTER_VERTICAL);
        row.addView(Ui.tv(c,"排班",26,Ui.INK,2),Ui.lp(0,-2,1));
        content.addView(row);
    }

    private void buildTemplate() {
        Store.State st = Store.get(c);
        LinearLayout card = Ui.card(c);
        card.setPadding(Ui.dp(18), Ui.dp(18), Ui.dp(18), Ui.dp(16));
        LinearLayout.LayoutParams clp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        clp.topMargin = Ui.dp(16);
        content.addView(card, clp);

        LinearLayout top = new LinearLayout(c);
        top.setOrientation(LinearLayout.HORIZONTAL);
        top.setGravity(Gravity.TOP);

        LinearLayout col = new LinearLayout(c);
        col.setOrientation(LinearLayout.VERTICAL);
        top.addView(col, new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));

        TextView cap = Ui.tv(c, "当前排班", 11.5f, Ui.MUTED, 1);
        cap.setLetterSpacing(0.04f);
        col.addView(cap);

        TextView name = Ui.tv(c, st.templateName(), 22, Ui.INK, 1);
        LinearLayout.LayoutParams nlp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        nlp.topMargin = Ui.dp(3);
        col.addView(name, nlp);

        TextView desc = Ui.tv(c, st.cycle.length() + " 天循环 · " + Fmt.date(st.anchor) + " 起循环",
                12, Ui.MUTED, 0);
        LinearLayout.LayoutParams dlp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        dlp.topMargin = Ui.dp(3);
        col.addView(desc, dlp);

        TextView change = Ui.tv(c, "更换", 13, Ui.BRAND, 1);
        change.setBackground(Ui.rippleWith(Ui.bg(Ui.BRAND_SOFT, 100)));
        change.setPadding(Ui.dp(16), Ui.dp(9), Ui.dp(16), Ui.dp(9));
        change.setClickable(true);
        change.setFocusable(true);
        change.setOnClickListener(v -> Dialogs.showTemplatePicker((Activity) c, onChanged));
        //noinspection ConstantConditions
        top.addView(change);
        card.addView(top);

        // 周期条
        LinearLayout strip = new LinearLayout(c);
        strip.setOrientation(LinearLayout.HORIZONTAL);
        LinearLayout.LayoutParams stripLp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        stripLp.topMargin = Ui.dp(16);
        int n = st.cycle.length();
        if (n <= 8) {
            for (int i = 0; i < n; i++) {
                strip.addView(cycleItem(st.cycle.charAt(i), i, 34), new LinearLayout.LayoutParams(
                        0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
            }
            card.addView(strip, stripLp);
        } else {
            HorizontalScrollView scroll = new HorizontalScrollView(c);
            scroll.setHorizontalScrollBarEnabled(false);
            scroll.setOverScrollMode(OVER_SCROLL_NEVER);
            scroll.addView(strip);
            for (int i = 0; i < n; i++) {
                LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                        Ui.dp(42), LinearLayout.LayoutParams.WRAP_CONTENT);
                strip.addView(cycleItem(st.cycle.charAt(i), i, 32), lp);
            }
            card.addView(scroll, stripLp);
        }

        // 班次类型管理入口
        View div = new View(c);
        div.setBackgroundColor(Ui.HAIR);
        LinearLayout.LayoutParams divLp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, Ui.dp(1));
        divLp.topMargin = Ui.dp(14);
        card.addView(div, divLp);

        LinearLayout typeRow = new LinearLayout(c);
        typeRow.setOrientation(LinearLayout.HORIZONTAL);
        typeRow.setGravity(Gravity.CENTER_VERTICAL);
        typeRow.setPadding(0, Ui.dp(10), 0, 0);
        typeRow.setBackground(Ui.rippleClear());
        typeRow.setClickable(true);
        typeRow.setFocusable(true);
        typeRow.setContentDescription("班次类型管理");
        typeRow.setOnClickListener(v -> c.startActivity(new Intent(c, ShiftTypesActivity.class)));
        typeRow.addView(Ui.tv(c, "班次类型", 13.5f, Ui.INK_SOFT, 1),
                new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
        typeRow.addView(Ui.tv(c, "自定义名称 / 时间 / 颜色", 11.5f, Ui.MUTED, 0));
        ImageView chev = new ImageView(c);
        chev.setImageResource(R.drawable.ic_chevron_right);
        chev.setColorFilter(Ui.MUTED);
        LinearLayout.LayoutParams clp2 = new LinearLayout.LayoutParams(Ui.dp(16), Ui.dp(16));
        clp2.leftMargin = Ui.dp(2);
        typeRow.addView(chev, clp2);
        card.addView(typeRow);
    }

    private LinearLayout cycleItem(char code, int index, int sizeDp) {
        LinearLayout item = new LinearLayout(c);
        item.setOrientation(LinearLayout.VERTICAL);
        item.setGravity(Gravity.CENTER_HORIZONTAL);
        Shift s = Shift.byCode(String.valueOf(code));
        String badge = s.badge();
        float fs = badge.length() > 1 ? (sizeDp >= 34 ? 11.5f : 10.5f) : (sizeDp >= 34 ? 13.5f : 12.5f);
        TextView circle = Ui.tv(c, badge, fs, 0xFFFFFFFF, 1);
        circle.setGravity(Gravity.CENTER);
        circle.setBackground(Ui.oval(s.color));
        item.addView(circle, new LinearLayout.LayoutParams(Ui.dp(sizeDp), Ui.dp(sizeDp)));
        TextView d = Ui.tv(c, "D" + (index + 1), 9.5f, Ui.MUTED, 0);
        LinearLayout.LayoutParams dlp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        dlp.topMargin = Ui.dp(4);
        item.addView(d, dlp);
        return item;
    }

}
