package com.cindy.shiftalarm;

import android.app.Activity;
import android.graphics.Color;
import android.graphics.Insets;
import android.os.Build;
import android.os.Bundle;
import android.view.Gravity;
import android.view.View;
import android.view.WindowInsets;
import android.view.WindowInsetsController;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

/** 班次类型管理：自定义名称、简称、上下班时间和颜色。 */
public class ShiftTypesActivity extends Activity {
    private ScrollView scroll;
    private LinearLayout content;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        getWindow().setStatusBarColor(Color.TRANSPARENT);
        getWindow().setNavigationBarColor(Color.TRANSPARENT);
        Ui.applySystemBars(this, true);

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

    private void rebuild() {
        AttendanceService.planChanged();
        int saved = scroll.getScrollY();
        content.removeAllViews();
        buildHeader();
        final Store.State st = Store.get(this);

        LinearLayout card = Ui.card(this);
        card.setPadding(Ui.dp(16), Ui.dp(6), Ui.dp(12), Ui.dp(6));
        LinearLayout.LayoutParams clp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        clp.topMargin = Ui.dp(14);
        content.addView(card, clp);

        for (int i = 0; i < st.types.size(); i++) {
            final Shift s = st.types.get(i);
            if (i > 0) {
                View line = new View(this);
                line.setBackgroundColor(Ui.HAIR);
                card.addView(line, new LinearLayout.LayoutParams(
                        LinearLayout.LayoutParams.MATCH_PARENT, Ui.dp(1)));
            }
            LinearLayout row = new LinearLayout(this);
            row.setOrientation(LinearLayout.HORIZONTAL);
            row.setGravity(Gravity.CENTER_VERTICAL);
            row.setPadding(Ui.dp(2), Ui.dp(11), Ui.dp(4), Ui.dp(11));
            row.setBackground(Ui.rippleClear());
            row.setClickable(true);
            row.setFocusable(true);
            row.setContentDescription(s.name + " 编辑");
            row.setOnClickListener(v -> Dialogs.showShiftTypeEditor(this, s.code, this::rebuild));

            String badge = s.badge();
            TextView badgeTv = Ui.tv(this, badge, badge.length() > 1 ? 12 : 15,
                    s.work ? s.color : Ui.GREEN_DARK, 1);
            badgeTv.setGravity(Gravity.CENTER);
            badgeTv.setBackground(Ui.oval(Ui.dark?Ui.SOFT:s.softColor));
            row.addView(badgeTv, new LinearLayout.LayoutParams(Ui.dp(40), Ui.dp(40)));

            LinearLayout col = new LinearLayout(this);
            col.setOrientation(LinearLayout.VERTICAL);
            LinearLayout.LayoutParams mlp = new LinearLayout.LayoutParams(
                    0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f);
            mlp.leftMargin = Ui.dp(12);
            row.addView(col, mlp);

            LinearLayout nameRow = new LinearLayout(this);
            nameRow.setOrientation(LinearLayout.HORIZONTAL);
            nameRow.setGravity(Gravity.CENTER_VERTICAL);
            nameRow.addView(Ui.tv(this, s.name, 15.5f, Ui.INK, 1));
            if (!s.work) {
                TextView tag = Ui.tv(this, "休息", 10, Ui.MUTED, 1);
                tag.setBackground(Ui.bg(Ui.SOFT, 100));
                tag.setPadding(Ui.dp(7), Ui.dp(2), Ui.dp(7), Ui.dp(2));
                LinearLayout.LayoutParams tlp = new LinearLayout.LayoutParams(
                        LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT);
                tlp.leftMargin = Ui.dp(6);
                nameRow.addView(tag, tlp);
            }
            col.addView(nameRow);

            String sub = s.work
                    ? s.rangeText() + " · 时长 " + durationText(s.durationMin())
                    : "不设闹钟 · 全天休息";
            TextView subTv = Ui.tv(this, sub, 12, Ui.MUTED, 0);
            LinearLayout.LayoutParams slp = new LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT);
            slp.topMargin = Ui.dp(2);
            col.addView(subTv, slp);

            ImageView chev = new ImageView(this);
            chev.setImageResource(R.drawable.ic_chevron_right);
            chev.setColorFilter(0xFFB4B2BC);
            LinearLayout.LayoutParams chlp = new LinearLayout.LayoutParams(Ui.dp(18), Ui.dp(18));
            chlp.leftMargin = Ui.dp(4);
            row.addView(chev, chlp);

            card.addView(row, new LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT));
        }

        TextView add = Ui.tv(this, "＋ 新增班次类型", 15, 0xFFFFFFFF, 1);
        add.setGravity(Gravity.CENTER);
        add.setBackground(Ui.rippleWith(Ui.bg(0xFF056B64, 16)));
        add.setClickable(true);
        add.setFocusable(true);
        add.setOnClickListener(v -> Dialogs.showShiftTypeEditor(this, null, this::rebuild));
        LinearLayout.LayoutParams addLp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, Ui.dp(50));
        addLp.topMargin = Ui.dp(14);
        content.addView(add, addLp);

        TextView note = Ui.tv(this,
                "说明：修改名称、简称、时间或颜色后，周期、日历、闹钟和首页会同步更新。"
                        + "新增类型会自动出现在自定义循环和「调整班次」列表里；"
                        + "删除正在使用的班次时，关联排班会自动换成休息类型。",
                11.5f, Ui.MUTED, 0);
        note.setLineSpacing(Ui.dp(3), 1f);
        LinearLayout.LayoutParams nlp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        nlp.topMargin = Ui.dp(12);
        content.addView(note, nlp);

        if (saved > 0) {
            scroll.post(() -> scroll.scrollTo(0, saved));
        }
    }

    private void buildHeader() {
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        FrameLayout back = Ui.iconButton(this, R.drawable.ic_chevron_left, Ui.INK, 0xFFFFFFFF, 42);
        back.setContentDescription("返回");
        back.setOnClickListener(v -> finish());
        row.addView(back);
        TextView title = Ui.tv(this, "班次类型", 24, Ui.INK, 2);
        LinearLayout.LayoutParams tlp = new LinearLayout.LayoutParams(
                0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f);
        tlp.leftMargin = Ui.dp(12);
        row.addView(title, tlp);
        content.addView(row);

        TextView sub = Ui.tv(this, "不一定是早中晚班；大件班、小件班这类特殊班次也能自己加", 13, Ui.MUTED, 0);
        LinearLayout.LayoutParams slp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        slp.topMargin = Ui.dp(8);
        content.addView(sub, slp);
    }

    private String durationText(int mins) {
        if (mins <= 0) return "0 小时";
        int h = mins / 60, m = mins % 60;
        return (h > 0 ? h + " 小时" : "") + (m > 0 ? (h > 0 ? " " : "") + m + " 分钟" : "");
    }
}
