package com.cindy.shiftalarm;

import android.app.Activity;
import android.app.Dialog;
import android.graphics.Color;
import android.graphics.drawable.ColorDrawable;
import android.graphics.drawable.Drawable;
import android.text.Editable;
import android.text.InputFilter;
import android.text.TextWatcher;
import android.view.Gravity;
import android.view.View;
import android.view.Window;
import android.view.WindowManager;
import android.view.inputmethod.EditorInfo;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;

/** 底部弹层：临时调班、切换排班模板、自定义循环。 */
public final class Dialogs {
    public interface OnChanged {
        void run();
    }

    public interface IntCallback {
        void onValue(int value);
    }

    private Dialogs() {}

    static Dialog showSheet(Activity act, View content) {
        Dialog d = new Dialog(act);
        d.requestWindowFeature(Window.FEATURE_NO_TITLE);
        FrameLayout wrap = new FrameLayout(act);
        int pad = Ui.dp(10);
        wrap.setPadding(pad, 0, pad, pad);
        ScrollView sv = new ScrollView(act);
        sv.setVerticalScrollBarEnabled(false);
        sv.setOverScrollMode(View.OVER_SCROLL_NEVER);
        sv.setFillViewport(false);
        sv.addView(content, new FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.WRAP_CONTENT));
        wrap.addView(sv, new FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.WRAP_CONTENT));
        d.setContentView(wrap);
        Window w = d.getWindow();
        if (w != null) {
            w.setBackgroundDrawable(new ColorDrawable(Color.TRANSPARENT));
            w.addFlags(WindowManager.LayoutParams.FLAG_DIM_BEHIND);
            WindowManager.LayoutParams lp = w.getAttributes();
            lp.dimAmount = 0.32f;
            if (android.os.Build.VERSION.SDK_INT>=31 && act.getWindowManager().isCrossWindowBlurEnabled()) {
                w.addFlags(WindowManager.LayoutParams.FLAG_BLUR_BEHIND);
                lp.flags |= WindowManager.LayoutParams.FLAG_BLUR_BEHIND;
                lp.setBlurBehindRadius(Ui.dp(14));
            }
            if(Ui.motion()) lp.windowAnimations=R.style.SheetMotion;
            w.setAttributes(lp);
        }
        if (w != null) {
            w.setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE);
        }
        d.show();
        if (w != null) {
            w.setLayout(WindowManager.LayoutParams.MATCH_PARENT, WindowManager.LayoutParams.WRAP_CONTENT);
            w.setGravity(Gravity.BOTTOM);
        }
        return d;
    }

    static LinearLayout sheetRoot(Activity act, String title, String sub) {
        LinearLayout root = new LinearLayout(act);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackground(Ui.strokeBg(Ui.dark?0xFF182C44:0xFCF7FCFD,28,Ui.dark?0x556F95AF:0xFFFFFFFF,1));
        root.setPadding(Ui.dp(20), Ui.dp(10), Ui.dp(20), Ui.dp(18));
        View handle = new View(act);
        handle.setBackground(Ui.bg(0xFFCBDBDE, 100));
        LinearLayout.LayoutParams hlp = new LinearLayout.LayoutParams(Ui.dp(36), Ui.dp(4));
        hlp.gravity = Gravity.CENTER_HORIZONTAL;
        hlp.bottomMargin = Ui.dp(14);
        root.addView(handle, hlp);
        root.addView(Ui.tv(act, title, 20, Ui.INK, 1));
        if (sub != null) {
            TextView s = Ui.tv(act, sub, 12.5f, Ui.MUTED, 0);
            LinearLayout.LayoutParams slp = new LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
            slp.topMargin = Ui.dp(4);
            slp.bottomMargin = Ui.dp(12);
            root.addView(s, slp);
        }
        return root;
    }

    private static LinearLayout optionRow(Activity act, String title, String sub, int dotColor,
                                          boolean hasDot, boolean selected, Runnable onClick) {
        LinearLayout row = new LinearLayout(act);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(Ui.dp(10), Ui.dp(9), Ui.dp(12), Ui.dp(9));
        row.setBackground(Ui.rippleWith(selected ? Ui.bg(Ui.BRAND_SOFT, 16) : null));
        row.setClickable(true);
        row.setFocusable(true);
        if (hasDot) {
            FrameLayout dotWrap = new FrameLayout(act);
            View dot = new View(act);
            dot.setBackground(Ui.oval(dotColor));
            dotWrap.addView(dot, new FrameLayout.LayoutParams(Ui.dp(12), Ui.dp(12), Gravity.CENTER));
            row.addView(dotWrap, new LinearLayout.LayoutParams(Ui.dp(26), Ui.dp(26)));
        }
        LinearLayout col = new LinearLayout(act);
        col.setOrientation(LinearLayout.VERTICAL);
        LinearLayout.LayoutParams clp = new LinearLayout.LayoutParams(0,
                LinearLayout.LayoutParams.WRAP_CONTENT, 1f);
        if (hasDot) clp.leftMargin = Ui.dp(8);
        row.addView(col, clp);
        col.addView(Ui.tv(act, title, 15.5f, Ui.INK, 1));
        if (sub != null) {
            TextView s = Ui.tv(act, sub, 11.5f, Ui.MUTED, 0);
            LinearLayout.LayoutParams slp = new LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT);
            slp.topMargin = Ui.dp(1);
            col.addView(s, slp);
        }
        if (selected) {
            ImageView check = new ImageView(act);
            check.setImageResource(R.drawable.ic_check);
            check.setColorFilter(Ui.BRAND);
            LinearLayout.LayoutParams ilp = new LinearLayout.LayoutParams(Ui.dp(20), Ui.dp(20));
            ilp.leftMargin = Ui.dp(8);
            row.addView(check, ilp);
        }
        row.setOnClickListener(v -> onClick.run());
        return row;
    }

    private static void gap(LinearLayout parent, int hDp) {
        View v = new View(parent.getContext());
        parent.addView(v, new LinearLayout.LayoutParams(1, Ui.dp(hDp)));
    }

    /** 手动输入提前叫醒分钟数：底部弹层 + 大数字输入 + 常用时间快捷键。 */
    public static void showLeadInput(final Activity act, final String title, final int current,
                                     final int min, final int max, final Runnable onFollowDefault,
                                     final IntCallback onSave) {
        LinearLayout root = sheetRoot(act, title, "输入 " + min + "–" + max + " 分钟，或点下方常用时间");
        final Dialog[] holder = new Dialog[1];

        LinearLayout inputWrap = new LinearLayout(act);
        inputWrap.setOrientation(LinearLayout.HORIZONTAL);
        inputWrap.setGravity(Gravity.CENTER_VERTICAL);
        inputWrap.setBackground(Ui.strokeBg(Ui.SURFACE, 20, 0xFFDCEBED, 1));
        inputWrap.setPadding(Ui.dp(16), 0, Ui.dp(18), 0);
        final EditText input = new EditText(act);
        input.setText(String.valueOf(current));
        input.setInputType(android.text.InputType.TYPE_CLASS_NUMBER);
        input.setFilters(new InputFilter[]{new InputFilter.LengthFilter(3)});
        input.setTextSize(34);
        input.setTextColor(Ui.INK);
        input.setTypeface(Ui.tf(2));
        input.setGravity(Gravity.CENTER);
        input.setBackground(null);
        input.setIncludeFontPadding(false);
        input.setSelectAllOnFocus(true);
        inputWrap.addView(input, new LinearLayout.LayoutParams(0,
                LinearLayout.LayoutParams.MATCH_PARENT, 1f));
        TextView unit = Ui.tv(act, "分钟", 14, Ui.MUTED, 1);
        inputWrap.addView(unit, new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT));
        LinearLayout.LayoutParams ilp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, Ui.dp(82));
        ilp.topMargin = Ui.dp(2);
        root.addView(inputWrap, ilp);

        final TextView errorTv = Ui.tv(act, "", 12.5f, 0xFFB5472D, 1);
        errorTv.setGravity(Gravity.CENTER);
        errorTv.setVisibility(View.GONE);
        LinearLayout.LayoutParams elp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        elp.topMargin = Ui.dp(6);
        root.addView(errorTv, elp);

        TextView presetTitle = Ui.tv(act, "常用时间", 12, Ui.MUTED, 1);
        LinearLayout.LayoutParams ptlp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        ptlp.topMargin = Ui.dp(16);
        root.addView(presetTitle, ptlp);

        int[] presets = {1, 5, 15, 30, 45, 60, 90, 120, 180, 240};
        LinearLayout grid = new LinearLayout(act);
        grid.setOrientation(LinearLayout.VERTICAL);
        LinearLayout.LayoutParams glp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        glp.topMargin = Ui.dp(8);
        root.addView(grid, glp);
        for (int rowIndex = 0; rowIndex < 2; rowIndex++) {
            LinearLayout row = new LinearLayout(act);
            row.setOrientation(LinearLayout.HORIZONTAL);
            LinearLayout.LayoutParams rlp = new LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
            if (rowIndex > 0) rlp.topMargin = Ui.dp(8);
            grid.addView(row, rlp);
            for (int col = 0; col < 5; col++) {
                final int value = presets[rowIndex * 5 + col];
                TextView chip = Ui.tv(act, String.valueOf(value), 13.5f, Ui.INK_SOFT, 1);
                chip.setGravity(Gravity.CENTER);
                chip.setPadding(0, Ui.dp(10), 0, Ui.dp(10));
                chip.setBackground(Ui.rippleWith(Ui.bg(Ui.SOFT, 14)));
                chip.setClickable(true);
                chip.setFocusable(true);
                chip.setContentDescription("提前 " + value + " 分钟");
                chip.setOnClickListener(v -> {
                    input.setText(String.valueOf(value));
                    input.setSelection(input.getText().length());
                    errorTv.setVisibility(View.GONE);
                });
                LinearLayout.LayoutParams clp = new LinearLayout.LayoutParams(0,
                        LinearLayout.LayoutParams.WRAP_CONTENT, 1f);
                if (col > 0) clp.leftMargin = Ui.dp(7);
                row.addView(chip, clp);
            }
        }

        final TextView confirm = Ui.tv(act, "确定", 16, 0xFFFFFFFF, 1);
        confirm.setGravity(Gravity.CENTER);
        confirm.setBackground(Ui.rippleWith(Ui.bg(0xFF056B64, 18)));
        confirm.setClickable(true);
        confirm.setFocusable(true);
        final Runnable syncLabel = () -> {
            String s = input.getText().toString().trim();
            confirm.setText(s.isEmpty() ? "确定" : "确定 · " + s + " 分钟");
        };
        input.addTextChangedListener(new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s, int start, int count, int after) {}
            @Override public void onTextChanged(CharSequence s, int start, int before, int count) {}
            @Override public void afterTextChanged(Editable s) {
                errorTv.setVisibility(View.GONE);
                syncLabel.run();
            }
        });
        syncLabel.run();

        LinearLayout.LayoutParams clp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, Ui.dp(52));
        clp.topMargin = Ui.dp(18);
        root.addView(confirm, clp);

        if (onFollowDefault != null) {
            LinearLayout secondary = new LinearLayout(act);
            secondary.setOrientation(LinearLayout.HORIZONTAL);
            LinearLayout.LayoutParams slp = new LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
            slp.topMargin = Ui.dp(10);
            root.addView(secondary, slp);

            TextView follow = Ui.tv(act, "跟随默认", 14.5f, Ui.INK_SOFT, 1);
            follow.setGravity(Gravity.CENTER);
            follow.setBackground(Ui.rippleWith(Ui.bg(Ui.SOFT, 16)));
            follow.setClickable(true);
            follow.setFocusable(true);
            follow.setOnClickListener(v -> {
                if (holder[0] != null) holder[0].dismiss();
                onFollowDefault.run();
            });
            secondary.addView(follow, new LinearLayout.LayoutParams(0, Ui.dp(46), 1f));

            TextView cancel = Ui.tv(act, "取消", 14.5f, Ui.INK_SOFT, 1);
            cancel.setGravity(Gravity.CENTER);
            cancel.setBackground(Ui.rippleWith(Ui.bg(Ui.SOFT, 16)));
            cancel.setClickable(true);
            cancel.setFocusable(true);
            cancel.setOnClickListener(v -> { if (holder[0] != null) holder[0].dismiss(); });
            LinearLayout.LayoutParams clp2 = new LinearLayout.LayoutParams(0, Ui.dp(46), 1f);
            clp2.leftMargin = Ui.dp(10);
            secondary.addView(cancel, clp2);
        } else {
            TextView cancel = Ui.tv(act, "取消", 14.5f, Ui.INK_SOFT, 1);
            cancel.setGravity(Gravity.CENTER);
            cancel.setBackground(Ui.rippleWith(Ui.bg(Ui.SOFT, 16)));
            cancel.setClickable(true);
            cancel.setFocusable(true);
            cancel.setOnClickListener(v -> { if (holder[0] != null) holder[0].dismiss(); });
            LinearLayout.LayoutParams clp2 = new LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT, Ui.dp(46));
            clp2.topMargin = Ui.dp(10);
            root.addView(cancel, clp2);
        }

        confirm.setOnClickListener(v -> {
            String text = input.getText().toString().trim();
            int value;
            try {
                value = Integer.parseInt(text);
            } catch (Exception e) {
                errorTv.setText("请输入 1 个数字");
                errorTv.setVisibility(View.VISIBLE);
                return;
            }
            if (value < min || value > max) {
                errorTv.setText("请输入 " + min + "–" + max + " 之间的分钟数");
                errorTv.setVisibility(View.VISIBLE);
                return;
            }
            if (holder[0] != null) holder[0].dismiss();
            onSave.onValue(value);
        });

        holder[0] = showSheet(act, root);
        input.postDelayed(() -> {
            try {
                input.requestFocus();
                input.setSelection(input.getText().length());
                android.view.inputmethod.InputMethodManager imm =
                        (android.view.inputmethod.InputMethodManager) act.getSystemService(Activity.INPUT_METHOD_SERVICE);
                if (imm != null) imm.showSoftInput(input, android.view.inputmethod.InputMethodManager.SHOW_IMPLICIT);
            } catch (Throwable ignored) {
            }
        }, 200);
    }

    // ---------------------------------------------------------------- 当日排班详情

    private static String hmDuration(int mins) {
        if (mins <= 0) return "0 分钟";
        int h = mins / 60, m = mins % 60;
        return (h > 0 ? h + " 小时" : "") + (m > 0 ? (h > 0 ? " " : "") + m + " 分钟" : "");
    }

    private static void addPill(Activity act, LinearLayout row, String text, int bg, int fg) {
        TextView pill = Ui.tv(act, text, 10.5f, fg, 1);
        pill.setBackground(Ui.bg(bg, 100));
        pill.setPadding(Ui.dp(8), Ui.dp(2), Ui.dp(8), Ui.dp(2));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        lp.rightMargin = Ui.dp(6);
        row.addView(pill, lp);
    }

    private static void scheduleRow(Activity act, LinearLayout parent, String label, String value) {
        LinearLayout row = new LinearLayout(act);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.TOP);
        row.setPadding(0, Ui.dp(8), 0, Ui.dp(8));
        row.addView(Ui.tv(act, label, 12.5f, Ui.MUTED, 0),
                new LinearLayout.LayoutParams(Ui.dp(76), LinearLayout.LayoutParams.WRAP_CONTENT));
        TextView v = Ui.tv(act, value, 13.5f, Ui.INK_SOFT, 0);
        v.setLineSpacing(Ui.dp(2), 1f);
        row.addView(v, new LinearLayout.LayoutParams(0,
                LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
        parent.addView(row, new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT));
    }

    public static void showDaySchedule(final Activity act, final LocalDate date, final OnChanged onChanged) {
        final Store.State st = Store.get(act);
        final Dialog[] holder = new Dialog[1];
        final Shift shift = st.shiftFor(date);
        final Shift cycle = st.cycleShift(date);
        final WorkPlan plan = new WorkPlan(st, date);
        final boolean overridden = st.isOverridden(date);
        final boolean dutyDay = st.isDutyDay(date);
        final LocalDate today = LocalDate.now();
        String relative = date.equals(today) ? "今天" : date.isBefore(today) ? "已过去" : "未来";
        LinearLayout root = sheetRoot(act, Fmt.date(date) + " " + Fmt.week(date) + " · 排班",
                relative + " · 点其他日期查看当天安排，长按日期可直接调班");

        LinearLayout hero = new LinearLayout(act);
        hero.setOrientation(LinearLayout.HORIZONTAL);
        hero.setGravity(Gravity.CENTER_VERTICAL);
        hero.setPadding(Ui.dp(14), Ui.dp(14), Ui.dp(14), Ui.dp(14));
        hero.setBackground(Ui.bg(Ui.dark?Ui.SOFT:shift.softColor, 18));
        FrameLayout badge = new FrameLayout(act);
        badge.setBackground(Ui.oval(shift.color));
        TextView badgeTv = Ui.tv(act, shift.badge(), shift.badge().length() > 1 ? 14 : 19, 0xFFFFFFFF, 1);
        badgeTv.setGravity(Gravity.CENTER);
        badge.addView(badgeTv, new FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT, Gravity.CENTER));
        hero.addView(badge, new LinearLayout.LayoutParams(Ui.dp(54), Ui.dp(54)));

        LinearLayout heroCol = new LinearLayout(act);
        heroCol.setOrientation(LinearLayout.VERTICAL);
        LinearLayout.LayoutParams hclp = new LinearLayout.LayoutParams(0,
                LinearLayout.LayoutParams.WRAP_CONTENT, 1f);
        hclp.leftMargin = Ui.dp(14);
        hero.addView(heroCol, hclp);
        heroCol.addView(Ui.tv(act, shift.name, 21, Ui.INK, 1));
        String heroSub = shift.work
                ? shift.rangeText() + " · " + hmDuration(shift.durationMin()) : "全天休息";
        TextView hs = Ui.tv(act, heroSub, 12.5f, Ui.INK_SOFT, 0);
        LinearLayout.LayoutParams hslp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        hslp.topMargin = Ui.dp(3);
        heroCol.addView(hs, hslp);
        LinearLayout tags = new LinearLayout(act);
        tags.setOrientation(LinearLayout.HORIZONTAL);
        LinearLayout.LayoutParams tagsLp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        tagsLp.topMargin = Ui.dp(7);
        if (date.equals(today)) addPill(act, tags, "今天", Ui.BRAND_SOFT, Ui.BRAND);
        if (overridden) addPill(act, tags, "临时调班", 0xFFFFE9B8, 0xFF8A5200);
        if (dutyDay) addPill(act, tags, "值班", 0xFFE4EEFF, 0xFF2F5FB8);
        if (tags.getChildCount() > 0) heroCol.addView(tags, tagsLp);

        LinearLayout.LayoutParams heroLp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        heroLp.topMargin = Ui.dp(2);
        heroLp.bottomMargin = Ui.dp(12);
        root.addView(hero, heroLp);

        LinearLayout info = new LinearLayout(act);
        info.setOrientation(LinearLayout.VERTICAL);
        info.setBackground(Ui.bg(Ui.SOFT, 16));
        info.setPadding(Ui.dp(14), Ui.dp(4), Ui.dp(14), Ui.dp(4));
        scheduleRow(act, info, "排班来源",
                overridden ? "手动调班（原周期：" + cycle.name + "）" : "跟随当前周期");
        scheduleRow(act, info, "班次类型", shift.name);
        scheduleRow(act, info, "班次时间", shift.work
                ? shift.startText() + " 上班 · " + (shift.endMin >= 1440 ? "次日 " : "")
                        + shift.endText() + " 下班"
                : "全天休息，不设闹钟");
        if (dutyDay) {
            String dp = st.dutyPeriod(date);
            scheduleRow(act, info, "值班安排", st.dutyTitle(date)
                    + (dp.isEmpty() ? " · 仅标记值班日" : " · " + dp));
        }
        if (plan.work) {
            String range = Shift.hhmm(plan.start) + (plan.end >= 1440 ? " – 次日 " : " – ")
                    + Shift.hhmm(plan.end);
            scheduleRow(act, info, "全天上班", range + " · 计划 " + hmDuration(plan.planned));
        } else {
            scheduleRow(act, info, "全天上班", "休息，无上班时间");
        }
        Store.AttRecord rec = st.attendanceOf(date);
        if (rec != null && rec.in > 0) {
            long now = System.currentTimeMillis();
            String summary;
            if (rec.waiting()) {
                summary = "上班 " + AttendanceStats.time(date, rec.in) + " · 午休中";
            } else if (rec.out > 0) {
                summary = "上班 " + AttendanceStats.time(date, rec.in)
                        + " · 下班 " + AttendanceStats.time(date, rec.end());
            } else {
                summary = "上班 " + AttendanceStats.time(date, rec.in) + " · 尚未下班";
            }
            if (DailyHours.expired(rec, now)) summary += " · 待核对";
            else summary += " · 工时 " + AttendanceStats.durationText(
                    AttendanceStats.workMillis(rec, date, now));
            scheduleRow(act, info, "当天考勤", summary);
        } else if (st.journal.edits.containsKey(date)) {
            scheduleRow(act, info, "当天考勤", "已手动修正 / 排除");
        }
        if (st.journal.income.containsKey(date)) {
            scheduleRow(act, info, "当天收入", WorkReport.money(st.journal.amount(date)));
        }
        root.addView(info, new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT));

        final boolean canAttendance = !date.isAfter(today) || rec != null
                || st.journal.edits.containsKey(date) || st.journal.income.containsKey(date);

        TextView edit = Ui.tv(act, "修改这一天排班", 15, 0xFFFFFFFF, 1);
        edit.setGravity(Gravity.CENTER);
        edit.setBackground(Ui.rippleWith(Ui.bg(0xFF056B64, 16)));
        edit.setClickable(true);
        edit.setFocusable(true);
        edit.setOnClickListener(v -> {
            holder[0].dismiss();
            showDayEditor(act, date, onChanged);
        });
        LinearLayout.LayoutParams elp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, Ui.dp(50));
        elp.topMargin = Ui.dp(14);
        root.addView(edit, elp);

        LinearLayout btns = new LinearLayout(act);
        btns.setOrientation(LinearLayout.HORIZONTAL);
        LinearLayout.LayoutParams blp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        blp.topMargin = Ui.dp(10);
        if (canAttendance) {
            TextView att = Ui.tv(act, "考勤 / 收入", 14, Ui.INK, 1);
            att.setGravity(Gravity.CENTER);
            att.setBackground(Ui.rippleWith(Ui.bg(Ui.SOFT, 16)));
            att.setClickable(true);
            att.setFocusable(true);
            att.setOnClickListener(v -> {
                holder[0].dismiss();
                showAttendanceDetail(act, date, onChanged);
            });
            btns.addView(att, new LinearLayout.LayoutParams(0, Ui.dp(48), 1f));
        }
        TextView close = Ui.tv(act, "关闭", 14, Ui.INK, 1);
        close.setGravity(Gravity.CENTER);
        close.setBackground(Ui.rippleWith(Ui.bg(Ui.SOFT, 16)));
        close.setClickable(true);
        close.setFocusable(true);
        close.setOnClickListener(v -> holder[0].dismiss());
        LinearLayout.LayoutParams clp = new LinearLayout.LayoutParams(0, Ui.dp(48), 1f);
        if (btns.getChildCount() > 0) clp.leftMargin = Ui.dp(10);
        btns.addView(close, clp);
        root.addView(btns, blp);

        holder[0] = showSheet(act, root);
    }

    // ---------------------------------------------------------------- 临时调班

    public static void showDayEditor(final Activity act, final LocalDate date, final OnChanged onChanged) {
        final Store.State st = Store.get(act);
        final Dialog[] holder = new Dialog[1];
        LinearLayout root = sheetRoot(act, "调整 " + Fmt.date(date) + " · " + Fmt.week(date),
                "只改这一天，不影响之后的循环");

        final Shift cyc = st.cycleShift(date);
        final String ov = st.overrideCode(date);
        String cycSub = "按周期是 " + cyc.name + (cyc.work ? " · " + cyc.rangeText() : " · 全天休息");
        root.addView(optionRow(act, "跟随排班", cycSub, cyc.color, true, ov == null, () -> {
            st.setOverride(date, null);
            holder[0].dismiss();
            Toast.makeText(act, "已恢复按周期排班", Toast.LENGTH_SHORT).show();
            onChanged.run();
        }));

        View div = new View(act);
        div.setBackgroundColor(Ui.HAIR);
        LinearLayout.LayoutParams dlp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, Ui.dp(1));
        dlp.topMargin = Ui.dp(4);
        dlp.bottomMargin = Ui.dp(4);
        root.addView(div, dlp);

        for (final Shift s : Shift.all()) {
            boolean sel = ov != null && s.code.equals(ov);
            root.addView(optionRow(act, s.name, s.work ? s.rangeText() : "不设闹钟", s.color, true, sel, () -> {
                st.setOverride(date, s.code);
                holder[0].dismiss();
                Toast.makeText(act, "已把 " + Fmt.date(date) + " 调整为" + s.name, Toast.LENGTH_SHORT).show();
                onChanged.run();
            }));
        }
        holder[0] = showSheet(act, root);
    }

    // ---------------------------------------------------------------- 切换模板

    public static void showTemplatePicker(final Activity act, final OnChanged onChanged) {
        final Store.State st = Store.get(act);
        final Dialog[] holder = new Dialog[1];
        LinearLayout root = sheetRoot(act, "选择排班模板", "保存后所有日期按新周期自动重排（手动调班的日期除外）");

        for (final Store.Template t : Store.Template.presets()) {
            final boolean sel = t.id.equals(st.templateId);
            LinearLayout row = new LinearLayout(act);
            row.setOrientation(LinearLayout.HORIZONTAL);
            row.setGravity(Gravity.CENTER_VERTICAL);
            row.setPadding(Ui.dp(12), Ui.dp(10), Ui.dp(12), Ui.dp(10));
            row.setBackground(Ui.rippleWith(sel ? Ui.bg(Ui.BRAND_SOFT, 16) : null));
            row.setClickable(true);

            LinearLayout col = new LinearLayout(act);
            col.setOrientation(LinearLayout.VERTICAL);
            LinearLayout.LayoutParams clp = new LinearLayout.LayoutParams(0,
                    LinearLayout.LayoutParams.WRAP_CONTENT, 1f);
            row.addView(col, clp);

            LinearLayout nameRow = new LinearLayout(act);
            nameRow.setOrientation(LinearLayout.HORIZONTAL);
            nameRow.setGravity(Gravity.CENTER_VERTICAL);
            nameRow.addView(Ui.tv(act, t.name, 16, Ui.INK, 1));
            if (sel) {
                TextView pill = Ui.tv(act, "当前", 10.5f, Ui.BRAND, 1);
                pill.setBackground(Ui.bg(0xFFE1DEF8, 100));
                pill.setPadding(Ui.dp(8), Ui.dp(2), Ui.dp(8), Ui.dp(2));
                LinearLayout.LayoutParams plp = new LinearLayout.LayoutParams(
                        LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT);
                plp.leftMargin = Ui.dp(8);
                nameRow.addView(pill, plp);
            }
            col.addView(nameRow);

            TextView desc = Ui.tv(act, t.desc, 11.5f, Ui.MUTED, 0);
            LinearLayout.LayoutParams dlp = new LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT);
            dlp.topMargin = Ui.dp(2);
            col.addView(desc, dlp);

            LinearLayout dots = new LinearLayout(act);
            dots.setOrientation(LinearLayout.HORIZONTAL);
            LinearLayout.LayoutParams dotsLp = new LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT);
            dotsLp.topMargin = Ui.dp(7);
            for (int i = 0; i < t.cycle.length(); i++) {
                Shift s = Shift.byCode(String.valueOf(t.cycle.charAt(i)));
                View dot = new View(act);
                dot.setBackground(Ui.oval(s.color));
                LinearLayout.LayoutParams vlp = new LinearLayout.LayoutParams(Ui.dp(10), Ui.dp(10));
                vlp.rightMargin = Ui.dp(4);
                dots.addView(dot, vlp);
            }
            col.addView(dots, dotsLp);

            if (sel) {
                ImageView check = new ImageView(act);
                check.setImageResource(R.drawable.ic_check);
                check.setColorFilter(Ui.BRAND);
                LinearLayout.LayoutParams ilp = new LinearLayout.LayoutParams(Ui.dp(20), Ui.dp(20));
                ilp.leftMargin = Ui.dp(8);
                row.addView(check, ilp);
            }

            row.setOnClickListener(v -> {
                st.applyTemplate(t, t.cycle);
                holder[0].dismiss();
                Toast.makeText(act, "已切换为「" + t.name + "」，排班已自动更新", Toast.LENGTH_SHORT).show();
                onChanged.run();
            });
            LinearLayout.LayoutParams rlp = new LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
            rlp.topMargin = Ui.dp(4);
            root.addView(row, rlp);
        }

        // 自定义循环入口
        LinearLayout custom = new LinearLayout(act);
        custom.setOrientation(LinearLayout.HORIZONTAL);
        custom.setGravity(Gravity.CENTER_VERTICAL);
        custom.setPadding(Ui.dp(12), Ui.dp(11), Ui.dp(12), Ui.dp(11));
        custom.setBackground(Ui.rippleWith(null));
        custom.setClickable(true);
        LinearLayout ccol = new LinearLayout(act);
        ccol.setOrientation(LinearLayout.VERTICAL);
        ccol.addView(Ui.tv(act, Store.Template.CUSTOM.name, 16, Ui.INK, 1));
        TextView cdesc = Ui.tv(act, Store.Template.CUSTOM.desc, 11.5f, Ui.MUTED, 0);
        LinearLayout.LayoutParams cdlp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        cdlp.topMargin = Ui.dp(2);
        ccol.addView(cdesc, cdlp);
        custom.addView(ccol, new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
        ImageView chev = new ImageView(act);
        chev.setImageResource(R.drawable.ic_chevron_right);
        chev.setColorFilter(Ui.MUTED);
        custom.addView(chev, new LinearLayout.LayoutParams(Ui.dp(20), Ui.dp(20)));
        custom.setOnClickListener(v -> {
            holder[0].dismiss();
            showCustomEditor(act, onChanged);
        });
        LinearLayout.LayoutParams cLp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        cLp.topMargin = Ui.dp(6);
        root.addView(custom, cLp);

        holder[0] = showSheet(act, root);
    }

    // ---------------------------------------------------------------- 自定义循环

    public static void showCustomEditor(final Activity act, final OnChanged onChanged) {
        final Store.State st = Store.get(act);
        final Dialog[] holder = new Dialog[1];
        final List<Character> chars = new ArrayList<>();
        String base = st.cycle;
        if (base == null || base.length() < 2) base = "早早中中夜夜休休";
        for (int i = 0; i < base.length(); i++) chars.add(base.charAt(i));

        final LinearLayout root = sheetRoot(act, "自定义循环", "点圆圈切换班次，保存后所有日期自动按新循环重排");

        LinearLayout daysRow = new LinearLayout(act);
        daysRow.setOrientation(LinearLayout.HORIZONTAL);
        daysRow.setGravity(Gravity.CENTER_VERTICAL);
        daysRow.addView(Ui.tv(act, "循环天数", 14, Ui.MUTED, 1),
                new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
        final TextView countTv = Ui.tv(act, chars.size() + " 天", 18, Ui.INK, 1);
        countTv.setGravity(Gravity.CENTER);
        countTv.setMinWidth(Ui.dp(84));

        final LinearLayout gridWrap = Ui.vertical(act);
        final Runnable[] rebuild = new Runnable[1];
        rebuild[0] = () -> {
            gridWrap.removeAllViews();
            final int n = chars.size();
            final int cols = 4;
            final int rows = (n + cols - 1) / cols;
            for (int r = 0; r < rows; r++) {
                LinearLayout row = new LinearLayout(act);
                row.setOrientation(LinearLayout.HORIZONTAL);
                LinearLayout.LayoutParams rlp = new LinearLayout.LayoutParams(
                        LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
                if (r > 0) rlp.topMargin = Ui.dp(8);
                gridWrap.addView(row, rlp);
                for (int col = 0; col < cols; col++) {
                    final int idx = r * cols + col;
                    if (idx >= n) {
                        row.addView(new View(act), new LinearLayout.LayoutParams(0, Ui.dp(50), 1f));
                        continue;
                    }
                    final LinearLayout cell = new LinearLayout(act);
                    cell.setOrientation(LinearLayout.VERTICAL);
                    cell.setGravity(Gravity.CENTER_HORIZONTAL);
                    cell.setBackground(Ui.rippleClear());
                    cell.setClickable(true);
                    final TextView circle = new TextView(act);
                    Shift cur = st.shiftById(String.valueOf(chars.get(idx)));
                    circle.setText(cur.badge());
                    circle.setGravity(Gravity.CENTER);
                    circle.setTextSize(cur.badge().length() > 1 ? 12 : 15);
                    circle.setTypeface(Ui.tf(1));
                    circle.setTextColor(0xFFFFFFFF);
                    circle.setBackground(Ui.oval(cur.color));
                    cell.addView(circle, new LinearLayout.LayoutParams(Ui.dp(42), Ui.dp(42)));
                    TextView num = Ui.tv(act, "D" + (idx + 1), 9.5f, Ui.MUTED, 0);
                    LinearLayout.LayoutParams nlp = new LinearLayout.LayoutParams(
                            LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT);
                    nlp.topMargin = Ui.dp(3);
                    cell.addView(num, nlp);
                    cell.setOnClickListener(v -> {
                        if (st.types.isEmpty()) return;
                        String code = String.valueOf(chars.get(idx));
                        int pos = -1;
                        for (int i = 0; i < st.types.size(); i++) {
                            if (st.types.get(i).code.equals(code)) {
                                pos = i;
                                break;
                            }
                        }
                        Shift next = st.types.get((pos + 1) % st.types.size());
                        chars.set(idx, next.code.charAt(0));
                        circle.setText(next.badge());
                        circle.setTextSize(next.badge().length() > 1 ? 12 : 15);
                        circle.setBackground(Ui.oval(next.color));
                    });
                    row.addView(cell, new LinearLayout.LayoutParams(0,
                            LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
                }
            }
        };

        final Runnable updateCount = () -> {
            countTv.setText(chars.size() + " 天");
            rebuild[0].run();
        };

        TextView minus = Ui.circleBtn(act, "−");
        TextView plus = Ui.circleBtn(act, "+");
        minus.setContentDescription("减少循环天数");
        plus.setContentDescription("增加循环天数");
        minus.setOnClickListener(v -> {
            if (chars.size() > 2) {
                chars.remove(chars.size() - 1);
                updateCount.run();
            }
        });
        plus.setOnClickListener(v -> {
            if (chars.size() < 14) {
                chars.add(st.restType().code.charAt(0));
                updateCount.run();
            }
        });
        daysRow.addView(minus);
        LinearLayout.LayoutParams ctlp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        ctlp.leftMargin = Ui.dp(10);
        ctlp.rightMargin = Ui.dp(10);
        daysRow.addView(countTv, ctlp);
        daysRow.addView(plus);
        root.addView(daysRow);

        LinearLayout.LayoutParams glp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        glp.topMargin = Ui.dp(16);
        root.addView(gridWrap, glp);
        rebuild[0].run();

        // 图例
        TextView legend = Ui.tv(act, "点圆圈切换班次类型；名称、时间、颜色可在排班页「班次类型」里自定义", 11, Ui.MUTED, 0);
        legend.setLineSpacing(Ui.dp(2), 1f);
        LinearLayout.LayoutParams llp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        llp.topMargin = Ui.dp(12);
        root.addView(legend, llp);

        // 底部按钮
        LinearLayout btns = new LinearLayout(act);
        btns.setOrientation(LinearLayout.HORIZONTAL);
        LinearLayout.LayoutParams blp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        blp.topMargin = Ui.dp(16);
        root.addView(btns, blp);

        TextView cancel = Ui.tv(act, "取消", 15, Ui.INK, 1);
        cancel.setGravity(Gravity.CENTER);
        cancel.setBackground(Ui.rippleWith(Ui.bg(Ui.SOFT, 16)));
        cancel.setClickable(true);
        cancel.setOnClickListener(v -> holder[0].dismiss());
        btns.addView(cancel, new LinearLayout.LayoutParams(0, Ui.dp(50), 1f));

        TextView save = Ui.tv(act, "使用此循环", 15, 0xFFFFFFFF, 1);
        save.setGravity(Gravity.CENTER);
        save.setBackground(Ui.rippleWith(Ui.bg(0xFF056B64, 16)));
        save.setClickable(true);
        save.setOnClickListener(v -> {
            StringBuilder sb = new StringBuilder();
            for (char ch : chars) sb.append(ch);
            st.applyTemplate(Store.Template.CUSTOM, sb.toString());
            holder[0].dismiss();
            Toast.makeText(act, "已应用自定义循环", Toast.LENGTH_SHORT).show();
            onChanged.run();
        });
        LinearLayout.LayoutParams slp = new LinearLayout.LayoutParams(0, Ui.dp(50), 1f);
        slp.leftMargin = Ui.dp(10);
        btns.addView(save, slp);

        holder[0] = showSheet(act, root);
    }

    // ---------------------------------------------------------------- 值班轮期

    private static final int[] DUTY_COLORS = {
            0xFFE5484D, 0xFFF08C2E, 0xFFD9A21B, 0xFF14B8A6,
            0xFF3B82F6, 0xFF8B5CF6, 0xFFEC4899, 0xFF6B7280
    };

    public static void showDutyEditor(final Activity act, final OnChanged onChanged) {
        final Store.State st = Store.get(act);
        final Dialog[] holder = new Dialog[1];
        final LinearLayout root = sheetRoot(act, "自定义值班轮期", "独立于普通轮班，可只标记日期，也可单独设置时段。");
        final LocalDate today = LocalDate.now();

        final boolean[] enabled = {st.dutyEnabled};
        final int[] interval = {Math.max(1, st.dutyInterval)};
        final int[] color = {st.dutyColor};
        final LocalDate[] anchor = {st.dutyAnchor == null ? today : st.dutyAnchor};
        final boolean[] hasTime = {st.dutyHasTime};
        final int[] startRaw = {((st.dutyStartMin % 1440) + 1440) % 1440};
        final int[] endRaw = {((st.dutyEndMin % 1440) + 1440) % 1440};
        final Runnable[] updatePreview = new Runnable[1];

        LinearLayout enableRow = new LinearLayout(act);
        enableRow.setOrientation(LinearLayout.HORIZONTAL);
        enableRow.setGravity(Gravity.CENTER_VERTICAL);
        enableRow.addView(Ui.tv(act, "在日历中标记值班日", 14.5f, Ui.INK, 1),
                new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
        ToggleView enableSw = new ToggleView(act, enabled[0]);
        enableSw.setContentDescription("启用值班轮期");
        enableSw.setOnChangeListener(v -> {
            enabled[0] = v;
            if (updatePreview[0] != null) updatePreview[0].run();
        });
        enableRow.addView(enableSw);
        root.addView(enableRow);

        // 名称
        TextView nameLabel = Ui.tv(act, "值班名称", 12, Ui.MUTED, 1);
        LinearLayout.LayoutParams nlplp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        nlplp.topMargin = Ui.dp(14);
        nlplp.bottomMargin = Ui.dp(6);
        root.addView(nameLabel, nlplp);

        final EditText nameEt = new EditText(act);
        nameEt.setText(st.dutyName);
        nameEt.setHint("例如：上车值班");
        nameEt.setSingleLine(true);
        nameEt.setInputType(android.text.InputType.TYPE_CLASS_TEXT);
        nameEt.setImeOptions(EditorInfo.IME_ACTION_DONE);
        nameEt.setTextSize(15);
        nameEt.setTextColor(Ui.INK);
        nameEt.setHintTextColor(0xFFB0AEBB);
        nameEt.setBackground(Ui.bg(Ui.SOFT, 14));
        nameEt.setPadding(Ui.dp(14), Ui.dp(12), Ui.dp(14), Ui.dp(12));
        nameEt.setFilters(new InputFilter[]{new InputFilter.LengthFilter(12)});
        nameEt.setSelection(nameEt.getText().length());
        root.addView(nameEt, new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT));

        // 间隔天数
        final TextView intervalTv = Ui.tv(act, interval[0] + " 天", 18, Ui.INK, 1);
        intervalTv.setGravity(Gravity.CENTER);
        intervalTv.setMinWidth(Ui.dp(84));
        LinearLayout intervalRow = new LinearLayout(act);
        intervalRow.setOrientation(LinearLayout.HORIZONTAL);
        intervalRow.setGravity(Gravity.CENTER_VERTICAL);
        intervalRow.addView(Ui.tv(act, "间隔天数", 13.5f, Ui.MUTED, 1),
                new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
        TextView iMinus = Ui.circleBtn(act, "−");
        iMinus.setContentDescription("减少间隔天数");
        TextView iPlus = Ui.circleBtn(act, "+");
        iPlus.setContentDescription("增加间隔天数");
        iMinus.setOnClickListener(v -> {
            if (interval[0] > 1) {
                interval[0]--;
                intervalTv.setText(interval[0] + " 天");
                if (updatePreview[0] != null) updatePreview[0].run();
            }
        });
        iPlus.setOnClickListener(v -> {
            if (interval[0] < 60) {
                interval[0]++;
                intervalTv.setText(interval[0] + " 天");
                if (updatePreview[0] != null) updatePreview[0].run();
            }
        });
        intervalRow.addView(iMinus);
        LinearLayout.LayoutParams ivlp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        ivlp.leftMargin = Ui.dp(8);
        ivlp.rightMargin = Ui.dp(8);
        intervalRow.addView(intervalTv, ivlp);
        intervalRow.addView(iPlus);
        LinearLayout.LayoutParams irlp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        irlp.topMargin = Ui.dp(14);
        root.addView(intervalRow, irlp);

        // 下次值班日期
        final TextView dateTv = Ui.tv(act, Fmt.full(anchor[0]), 16.5f, Ui.INK, 1);
        dateTv.setGravity(Gravity.CENTER);
        dateTv.setMinWidth(Ui.dp(140));dateTv.setMinHeight(Ui.dp(42));
        dateTv.setBackground(Ui.rippleWith(Ui.bg(Ui.SOFT,14)));
        dateTv.setOnClickListener(v->DateSheet.open(act,anchor[0],null,null,chosen->{
            anchor[0]=chosen;dateTv.setText(Fmt.full(chosen));
            if(updatePreview[0]!=null)updatePreview[0].run();
        }));
        LinearLayout dateRow = new LinearLayout(act);
        dateRow.setOrientation(LinearLayout.HORIZONTAL);
        dateRow.setGravity(Gravity.CENTER_VERTICAL);
        dateRow.addView(Ui.tv(act, "值班起算日", 13.5f, Ui.MUTED, 1),
                new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
        TextView dMinus = Ui.circleBtn(act, "−");
        dMinus.setContentDescription("值班日期提前一天");
        TextView dPlus = Ui.circleBtn(act, "+");
        dPlus.setContentDescription("值班日期推后一天");
        dMinus.setOnClickListener(v -> {
            anchor[0] = anchor[0].minusDays(1);
            dateTv.setText(Fmt.full(anchor[0]));
            if (updatePreview[0] != null) updatePreview[0].run();
        });
        dPlus.setOnClickListener(v -> {
            anchor[0] = anchor[0].plusDays(1);
            dateTv.setText(Fmt.full(anchor[0]));
            if (updatePreview[0] != null) updatePreview[0].run();
        });
        dateRow.addView(dMinus);
        LinearLayout.LayoutParams dvlp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        dvlp.leftMargin = Ui.dp(8);
        dvlp.rightMargin = Ui.dp(8);
        dateRow.addView(dateTv, dvlp);
        dateRow.addView(dPlus);
        LinearLayout.LayoutParams drlp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        drlp.topMargin = Ui.dp(12);
        root.addView(dateRow, drlp);

        // 值班上下班时间（可选）
        LinearLayout timeToggleRow = new LinearLayout(act);
        timeToggleRow.setOrientation(LinearLayout.HORIZONTAL);
        timeToggleRow.setGravity(Gravity.CENTER_VERTICAL);
        LinearLayout.LayoutParams ttrlp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        ttrlp.topMargin = Ui.dp(12);
        timeToggleRow.setLayoutParams(ttrlp);
        timeToggleRow.addView(Ui.tv(act, "单独设置值班上下班时间", 14, Ui.INK_SOFT, 1),
                new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
        ToggleView timeSw = new ToggleView(act, hasTime[0]);
        timeSw.setContentDescription("启用值班上下班时间");
        timeSw.setOnChangeListener(v -> {
            hasTime[0] = v;
            if (updatePreview[0] != null) updatePreview[0].run();
        });
        timeToggleRow.addView(timeSw);
        root.addView(timeToggleRow);

        final LinearLayout timeBox = new LinearLayout(act);
        timeBox.setOrientation(LinearLayout.VERTICAL);
        final TextView startTv = Ui.tv(act, "", 18, Ui.INK, 1);
        startTv.setGravity(Gravity.CENTER);
        startTv.setMinWidth(Ui.dp(84));
        final TextView endTv = Ui.tv(act, "", 18, Ui.INK, 1);
        endTv.setGravity(Gravity.CENTER);
        endTv.setMinWidth(Ui.dp(84));

        LinearLayout dStartRow = new LinearLayout(act);
        dStartRow.setOrientation(LinearLayout.HORIZONTAL);
        dStartRow.setGravity(Gravity.CENTER_VERTICAL);
        dStartRow.addView(Ui.tv(act, "值班上班时间", 13.5f, Ui.MUTED, 1),
                new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
        TextView dsMinus = Ui.circleBtn(act, "−");
        dsMinus.setContentDescription("值班上班时间提前 15 分钟");
        TextView dsPlus = Ui.circleBtn(act, "+");
        dsPlus.setContentDescription("值班上班时间推后 15 分钟");
        dsMinus.setOnClickListener(v -> {
            startRaw[0] = normTime(startRaw[0] - 15);
            updatePreview[0].run();
        });
        dsPlus.setOnClickListener(v -> {
            startRaw[0] = normTime(startRaw[0] + 15);
            updatePreview[0].run();
        });
        dStartRow.addView(dsMinus);
        LinearLayout.LayoutParams dstlp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        dstlp.leftMargin = Ui.dp(8);
        dstlp.rightMargin = Ui.dp(8);
        dStartRow.addView(startTv, dstlp);
        dStartRow.addView(dsPlus);
        LinearLayout.LayoutParams dsrlp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        dsrlp.topMargin = Ui.dp(10);
        timeBox.addView(dStartRow, dsrlp);

        LinearLayout dEndRow = new LinearLayout(act);
        dEndRow.setOrientation(LinearLayout.HORIZONTAL);
        dEndRow.setGravity(Gravity.CENTER_VERTICAL);
        dEndRow.addView(Ui.tv(act, "值班下班时间", 13.5f, Ui.MUTED, 1),
                new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
        TextView deMinus = Ui.circleBtn(act, "−");
        deMinus.setContentDescription("值班下班时间提前 15 分钟");
        TextView dePlus = Ui.circleBtn(act, "+");
        dePlus.setContentDescription("值班下班时间推后 15 分钟");
        deMinus.setOnClickListener(v -> {
            endRaw[0] = normTime(endRaw[0] - 15);
            updatePreview[0].run();
        });
        dePlus.setOnClickListener(v -> {
            endRaw[0] = normTime(endRaw[0] + 15);
            updatePreview[0].run();
        });
        dEndRow.addView(deMinus);
        LinearLayout.LayoutParams detlp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        detlp.leftMargin = Ui.dp(8);
        detlp.rightMargin = Ui.dp(8);
        dEndRow.addView(endTv, detlp);
        dEndRow.addView(dePlus);
        LinearLayout.LayoutParams derlp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        derlp.topMargin = Ui.dp(8);
        timeBox.addView(dEndRow, derlp);

        final TextView timeHint = Ui.tv(act, "", 11.5f, Ui.MUTED, 0);
        timeHint.setLineSpacing(Ui.dp(2), 1f);
        LinearLayout.LayoutParams thlp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        thlp.topMargin = Ui.dp(6);
        timeBox.addView(timeHint, thlp);
        root.addView(timeBox);

        // 颜色
        TextView colorLabel = Ui.tv(act, "标记颜色", 12, Ui.MUTED, 1);
        LinearLayout.LayoutParams clplp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        clplp.topMargin = Ui.dp(14);
        clplp.bottomMargin = Ui.dp(4);
        root.addView(colorLabel, clplp);
        final LinearLayout swatchRow = new LinearLayout(act);
        swatchRow.setOrientation(LinearLayout.HORIZONTAL);
        final int[] sel = {color[0]};
        final Runnable[] renderSwatches = new Runnable[1];
        renderSwatches[0] = () -> {
            swatchRow.removeAllViews();
            for (int i = 0; i < DUTY_COLORS.length; i++) {
                final int col = DUTY_COLORS[i];
                FrameLayout sw = new FrameLayout(act);
                sw.setBackground(Ui.rippleClear());
                sw.setClickable(true);
                sw.setContentDescription("颜色 " + (i + 1));
                TextView circle = new TextView(act);
                circle.setBackground(Ui.oval(col));
                sw.addView(circle, new FrameLayout.LayoutParams(Ui.dp(30), Ui.dp(30), Gravity.CENTER));
                if (sel[0] == col) {
                    ImageView check = new ImageView(act);
                    check.setImageResource(R.drawable.ic_check);
                    check.setColorFilter(0xFFFFFFFF);
                    sw.addView(check, new FrameLayout.LayoutParams(Ui.dp(16), Ui.dp(16), Gravity.CENTER));
                }
                sw.setOnClickListener(v -> {
                    sel[0] = col;
                    renderSwatches[0].run();
                });
                swatchRow.addView(sw, new LinearLayout.LayoutParams(0, Ui.dp(38), 1f));
            }
        };
        renderSwatches[0].run();
        root.addView(swatchRow, new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT));

        final TextView preview = Ui.tv(act, "", 12, Ui.MUTED, 0);
        updatePreview[0] = () -> {
            timeBox.setVisibility(hasTime[0] ? View.VISIBLE : View.GONE);
            boolean nextDay = endRaw[0] <= startRaw[0];
            String timeTxt = "";
            if (hasTime[0]) {
                startTv.setText(Shift.hhmm(startRaw[0]));
                endTv.setText(Shift.hhmm(endRaw[0]));
                int endAbs = nextDay ? endRaw[0] + 1440 : endRaw[0];
                int dur = endAbs - startRaw[0];
                String durTxt = (dur / 60) + " 小时" + (dur % 60 > 0 ? " " + (dur % 60) + " 分钟" : "");
                timeHint.setText((nextDay ? "下班时间按次日计算 · 时长 " + durTxt : "值班时段 "
                        + Shift.hhmm(startRaw[0]) + " – " + Shift.hhmm(endRaw[0]) + " · 时长 " + durTxt)
                        + "；到点会发一条下班提醒（不响铃）");
                timeTxt = Shift.hhmm(startRaw[0]) + "–" + (nextDay ? "次日 " : "") + Shift.hhmm(endRaw[0]);
            }
            if (!enabled[0]) {
                preview.setText("未启用：不会在日历中标记值班日");
                preview.setTextColor(Ui.MUTED);
                return;
            }
            long delta=java.time.temporal.ChronoUnit.DAYS.between(today,anchor[0]);
            LocalDate next=today.plusDays(Math.floorMod(delta,(long)interval[0]));
            preview.setText("接下来三次  ·  每 "+interval[0]+" 天\n"+Fmt.date(next)+"    "+Fmt.date(next.plusDays(interval[0]))+"    "+Fmt.date(next.plusDays(interval[0]*2L))
                    +(hasTime[0]?"\n"+timeTxt.trim()+" · 重叠时段只算一次":"\n仅标记日期，沿用普通班次的时间。"));
            preview.setLineSpacing(Ui.dp(4),1);preview.setBackground(Ui.bg(Ui.SOFT,14));
            preview.setPadding(Ui.dp(12),Ui.dp(9),Ui.dp(12),Ui.dp(9));preview.setTextColor(Ui.BRAND);
        };
        updatePreview[0].run();
        LinearLayout.LayoutParams plp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        plp.topMargin = Ui.dp(12);
        root.addView(preview, plp);

        // 底部按钮
        LinearLayout btns = new LinearLayout(act);
        btns.setOrientation(LinearLayout.HORIZONTAL);
        LinearLayout.LayoutParams blp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        blp.topMargin = Ui.dp(16);
        root.addView(btns, blp);

        TextView cancel = Ui.tv(act, "取消", 15, Ui.INK, 1);
        cancel.setGravity(Gravity.CENTER);
        cancel.setBackground(Ui.rippleWith(Ui.bg(Ui.SOFT, 16)));
        cancel.setClickable(true);
        cancel.setOnClickListener(v -> holder[0].dismiss());
        btns.addView(cancel, new LinearLayout.LayoutParams(0, Ui.dp(50), 1f));

        TextView save = Ui.tv(act, "保存", 15, 0xFFFFFFFF, 1);
        save.setGravity(Gravity.CENTER);
        save.setBackground(Ui.rippleWith(Ui.bg(0xFF056B64, 16)));
        save.setClickable(true);
        save.setOnClickListener(v -> {
            st.setDuty(enabled[0], nameEt.getText().toString(), interval[0], anchor[0], sel[0],
                    hasTime[0], startRaw[0], endRaw[0]);
            holder[0].dismiss();
            Toast.makeText(act, "值班轮期已保存", Toast.LENGTH_SHORT).show();
            onChanged.run();
        });
        LinearLayout.LayoutParams slp = new LinearLayout.LayoutParams(0, Ui.dp(50), 1f);
        slp.leftMargin = Ui.dp(10);
        btns.addView(save, slp);

        holder[0] = showSheet(act, root);
    }

    // ---------------------------------------------------------------- 班次类型

    private static int normTime(int v) {
        int m = ((v % 1440) + 1440) % 1440;
        return (m / 15) * 15;
    }

    public static void showShiftTypeEditor(final Activity act, final String typeId, final OnChanged onChanged) {
        final Store.State st = Store.get(act);
        final Shift editing = typeId == null ? null : st.shiftById(typeId);
        final boolean isNew = editing == null;
        final Dialog[] holder = new Dialog[1];
        final LinearLayout root = sheetRoot(act, isNew ? "新增班次类型" : "编辑班次类型",
                "名称、简称、上下班时间和颜色都会同步到排班与日历");

        final boolean[] work = {isNew || editing.work};
        final int[] startRaw = {isNew ? 8 * 60 : (editing.work ? editing.startMin % 1440 : 8 * 60)};
        final int[] endRaw = {isNew ? 16 * 60 : (editing.work ? editing.endMin % 1440 : 16 * 60)};
        final int[] selColor = {isNew ? Shift.PALETTE[5] : editing.color};
        final Runnable[] renderAll = new Runnable[1];

        final List<Integer> colors = new ArrayList<>();
        boolean found = false;
        for (int c : Shift.PALETTE) {
            colors.add(c);
            if (c == selColor[0]) found = true;
        }
        if (!found) colors.add(0, selColor[0]);

        final TextView previewBadge = new TextView(act);
        previewBadge.setGravity(Gravity.CENTER);
        previewBadge.setTypeface(Ui.tf(1));
        previewBadge.setTextColor(0xFFFFFFFF);
        previewBadge.setLayoutParams(new LinearLayout.LayoutParams(Ui.dp(44), Ui.dp(44)));
        LinearLayout previewRow = new LinearLayout(act);
        previewRow.setOrientation(LinearLayout.HORIZONTAL);
        previewRow.setGravity(Gravity.CENTER_VERTICAL);
        previewRow.addView(previewBadge);
        TextView previewTxt = Ui.tv(act, "预览：在周期条和日历里显示的简称与颜色", 11.5f, Ui.MUTED, 0);
        LinearLayout.LayoutParams ptlp = new LinearLayout.LayoutParams(
                0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f);
        ptlp.leftMargin = Ui.dp(12);
        previewRow.addView(previewTxt, ptlp);
        root.addView(previewRow);

        // 名称 + 简称
        LinearLayout nameRow = new LinearLayout(act);
        nameRow.setOrientation(LinearLayout.HORIZONTAL);
        nameRow.setGravity(Gravity.TOP);
        LinearLayout.LayoutParams nrlp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        nrlp.topMargin = Ui.dp(14);
        root.addView(nameRow, nrlp);

        LinearLayout nameCol = new LinearLayout(act);
        nameCol.setOrientation(LinearLayout.VERTICAL);
        nameRow.addView(nameCol, new LinearLayout.LayoutParams(0,
                LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
        nameCol.addView(Ui.tv(act, "名称", 12, Ui.MUTED, 1));
        final EditText nameEt = new EditText(act);
        nameEt.setHint("例如：大件班");
        nameEt.setSingleLine(true);
        nameEt.setInputType(android.text.InputType.TYPE_CLASS_TEXT);
        nameEt.setImeOptions(EditorInfo.IME_ACTION_NEXT);
        nameEt.setTextSize(15);
        nameEt.setTextColor(Ui.INK);
        nameEt.setHintTextColor(0xFFB0AEBB);
        nameEt.setBackground(Ui.bg(Ui.SOFT, 14));
        nameEt.setPadding(Ui.dp(12), Ui.dp(10), Ui.dp(12), Ui.dp(10));
        nameEt.setFilters(new InputFilter[]{new InputFilter.LengthFilter(8)});
        if (editing != null) nameEt.setText(editing.name);
        LinearLayout.LayoutParams netlp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        netlp.topMargin = Ui.dp(5);
        nameCol.addView(nameEt, netlp);

        LinearLayout shortCol = new LinearLayout(act);
        shortCol.setOrientation(LinearLayout.VERTICAL);
        LinearLayout.LayoutParams sclp = new LinearLayout.LayoutParams(Ui.dp(92),
                LinearLayout.LayoutParams.WRAP_CONTENT);
        sclp.leftMargin = Ui.dp(10);
        nameRow.addView(shortCol, sclp);
        shortCol.addView(Ui.tv(act, "简称（1–2字）", 12, Ui.MUTED, 1));
        final EditText shortEt = new EditText(act);
        shortEt.setHint("如：大件");
        shortEt.setSingleLine(true);
        shortEt.setInputType(android.text.InputType.TYPE_CLASS_TEXT);
        shortEt.setImeOptions(EditorInfo.IME_ACTION_DONE);
        shortEt.setTextSize(15);
        shortEt.setTextColor(Ui.INK);
        shortEt.setHintTextColor(0xFFB0AEBB);
        shortEt.setBackground(Ui.bg(Ui.SOFT, 14));
        shortEt.setGravity(Gravity.CENTER);
        shortEt.setPadding(Ui.dp(8), Ui.dp(10), Ui.dp(8), Ui.dp(10));
        shortEt.setFilters(new InputFilter[]{new InputFilter.LengthFilter(2)});
        if (editing != null) shortEt.setText(editing.badge());
        LinearLayout.LayoutParams setlp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        setlp.topMargin = Ui.dp(5);
        shortCol.addView(shortEt, setlp);

        // 工作班 / 休息日
        final String[] segLabels = {"工作班", "休息日"};
        final TextView[] segItems = new TextView[2];
        LinearLayout seg = new LinearLayout(act);
        seg.setOrientation(LinearLayout.HORIZONTAL);
        seg.setBackground(Ui.bg(Ui.SOFT, 16));
        seg.setPadding(Ui.dp(4), Ui.dp(4), Ui.dp(4), Ui.dp(4));
        LinearLayout.LayoutParams segLp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        segLp.topMargin = Ui.dp(14);
        root.addView(seg, segLp);
        for (int i = 0; i < 2; i++) {
            final int idx = i;
            TextView item = Ui.tv(act, segLabels[i], 13.5f, Ui.MUTED, 0);
            item.setGravity(Gravity.CENTER);
            item.setPadding(0, Ui.dp(9), 0, Ui.dp(9));
            item.setClickable(true);
            item.setOnClickListener(v -> {
                boolean w = idx == 0;
                if (work[0] != w) {
                    work[0] = w;
                    renderAll[0].run();
                }
            });
            segItems[i] = item;
            seg.addView(item, new LinearLayout.LayoutParams(0,
                    LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
        }

        // 上下班时间
        final LinearLayout timeBox = new LinearLayout(act);
        timeBox.setOrientation(LinearLayout.VERTICAL);
        final TextView startTv = Ui.tv(act, "", 18, Ui.INK, 1);
        startTv.setGravity(Gravity.CENTER);
        startTv.setMinWidth(Ui.dp(84));
        final TextView endTv = Ui.tv(act, "", 18, Ui.INK, 1);
        endTv.setGravity(Gravity.CENTER);
        endTv.setMinWidth(Ui.dp(84));

        LinearLayout startRow = new LinearLayout(act);
        startRow.setOrientation(LinearLayout.HORIZONTAL);
        startRow.setGravity(Gravity.CENTER_VERTICAL);
        startRow.addView(Ui.tv(act, "上班时间", 13.5f, Ui.MUTED, 1),
                new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
        TextView sMinus = Ui.circleBtn(act, "−");
        sMinus.setContentDescription("上班时间提前 15 分钟");
        TextView sPlus = Ui.circleBtn(act, "+");
        sPlus.setContentDescription("上班时间推后 15 分钟");
        sMinus.setOnClickListener(v -> {
            startRaw[0] = normTime(startRaw[0] - 15);
            renderAll[0].run();
        });
        sPlus.setOnClickListener(v -> {
            startRaw[0] = normTime(startRaw[0] + 15);
            renderAll[0].run();
        });
        startRow.addView(sMinus);
        LinearLayout.LayoutParams stlp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        stlp.leftMargin = Ui.dp(8);
        stlp.rightMargin = Ui.dp(8);
        startRow.addView(startTv, stlp);
        startRow.addView(sPlus);
        LinearLayout.LayoutParams srlp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        srlp.topMargin = Ui.dp(12);
        timeBox.addView(startRow, srlp);

        LinearLayout endRow = new LinearLayout(act);
        endRow.setOrientation(LinearLayout.HORIZONTAL);
        endRow.setGravity(Gravity.CENTER_VERTICAL);
        endRow.addView(Ui.tv(act, "下班时间", 13.5f, Ui.MUTED, 1),
                new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
        TextView eMinus = Ui.circleBtn(act, "−");
        eMinus.setContentDescription("下班时间提前 15 分钟");
        TextView ePlus = Ui.circleBtn(act, "+");
        ePlus.setContentDescription("下班时间推后 15 分钟");
        eMinus.setOnClickListener(v -> {
            endRaw[0] = normTime(endRaw[0] - 15);
            renderAll[0].run();
        });
        ePlus.setOnClickListener(v -> {
            endRaw[0] = normTime(endRaw[0] + 15);
            renderAll[0].run();
        });
        endRow.addView(eMinus);
        LinearLayout.LayoutParams etlp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        etlp.leftMargin = Ui.dp(8);
        etlp.rightMargin = Ui.dp(8);
        endRow.addView(endTv, etlp);
        endRow.addView(ePlus);
        LinearLayout.LayoutParams erlp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        erlp.topMargin = Ui.dp(8);
        timeBox.addView(endRow, erlp);

        final TextView timeHint = Ui.tv(act, "", 11.5f, Ui.MUTED, 0);
        LinearLayout.LayoutParams thlp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        thlp.topMargin = Ui.dp(6);
        timeBox.addView(timeHint, thlp);
        root.addView(timeBox);

        // 颜色
        TextView colorLabel = Ui.tv(act, "标记颜色", 12, Ui.MUTED, 1);
        LinearLayout.LayoutParams clplp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        clplp.topMargin = Ui.dp(12);
        clplp.bottomMargin = Ui.dp(4);
        root.addView(colorLabel, clplp);
        final LinearLayout swatchRow = new LinearLayout(act);
        swatchRow.setOrientation(LinearLayout.HORIZONTAL);
        root.addView(swatchRow, new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT));

        // 删除
        if (!isNew) {
            final TextView del = Ui.tv(act, "删除这个班次", 13.5f, 0xFFC83A3F, 1);
            del.setGravity(Gravity.CENTER);
            del.setPadding(0, Ui.dp(9), 0, Ui.dp(9));
            del.setBackground(Ui.rippleClear());
            del.setClickable(true);
            del.setOnClickListener(v -> {
                boolean ok = st.deleteType(typeId);
                if (ok) {
                    holder[0].dismiss();
                    Toast.makeText(act, "已删除「" + editing.name + "」，关联排班已自动替换", Toast.LENGTH_SHORT).show();
                    onChanged.run();
                } else {
                    Toast.makeText(act, "至少保留一个工作班次和一个休息类型", Toast.LENGTH_SHORT).show();
                }
            });
            LinearLayout.LayoutParams dlp = new LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
            dlp.topMargin = Ui.dp(8);
            root.addView(del, dlp);
        }

        // 底部按钮
        LinearLayout btns = new LinearLayout(act);
        btns.setOrientation(LinearLayout.HORIZONTAL);
        LinearLayout.LayoutParams blp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        blp.topMargin = Ui.dp(12);
        root.addView(btns, blp);

        TextView cancel = Ui.tv(act, "取消", 15, Ui.INK, 1);
        cancel.setGravity(Gravity.CENTER);
        cancel.setBackground(Ui.rippleWith(Ui.bg(Ui.SOFT, 16)));
        cancel.setClickable(true);
        cancel.setOnClickListener(v -> holder[0].dismiss());
        btns.addView(cancel, new LinearLayout.LayoutParams(0, Ui.dp(50), 1f));

        TextView save = Ui.tv(act, "保存", 15, 0xFFFFFFFF, 1);
        save.setGravity(Gravity.CENTER);
        save.setBackground(Ui.rippleWith(Ui.bg(0xFF056B64, 16)));
        save.setClickable(true);
        save.setOnClickListener(v -> {
            String nm = nameEt.getText().toString();
            String sh = shortEt.getText().toString();
            boolean ok;
            if (isNew) {
                ok = st.addType(nm, sh, startRaw[0], endRaw[0], selColor[0], work[0]) != null;
            } else {
                ok = st.updateType(typeId, nm, sh, startRaw[0], endRaw[0], selColor[0], work[0]);
            }
            if (ok) {
                holder[0].dismiss();
                Toast.makeText(act, "班次类型已保存", Toast.LENGTH_SHORT).show();
                onChanged.run();
            } else {
                Toast.makeText(act, "班次类型数量已达上限", Toast.LENGTH_SHORT).show();
            }
        });
        LinearLayout.LayoutParams slp2 = new LinearLayout.LayoutParams(0, Ui.dp(50), 1f);
        slp2.leftMargin = Ui.dp(10);
        btns.addView(save, slp2);

        renderAll[0] = () -> {
            String nm = nameEt.getText().toString().trim();
            String sh = shortEt.getText().toString().trim();
            String badge;
            if (!sh.isEmpty()) badge = sh;
            else if (!nm.isEmpty()) badge = nm.substring(0, 1);
            else badge = "班";
            previewBadge.setText(badge);
            previewBadge.setTextSize(badge.length() > 1 ? 12 : 16);
            previewBadge.setBackground(Ui.oval(selColor[0]));
            for (int i = 0; i < 2; i++) {
                boolean sel = (i == 0) == work[0];
                segItems[i].setTextColor(sel ? Ui.INK : Ui.MUTED);
                segItems[i].setTypeface(Ui.tf(sel ? 1 : 0));
                segItems[i].setBackground(sel ? Ui.rippleWith(Ui.bg(Ui.SURFACE, 12)) : Ui.rippleClear());
            }
            timeBox.setVisibility(work[0] ? View.VISIBLE : View.GONE);
            startTv.setText(Shift.hhmm(startRaw[0]));
            endTv.setText(Shift.hhmm(endRaw[0]));
            boolean nextDay = endRaw[0] <= startRaw[0];
            int endAbs = nextDay ? endRaw[0] + 1440 : endRaw[0];
            int dur = endAbs - startRaw[0];
            String durTxt = (dur / 60) + " 小时" + (dur % 60 > 0 ? " " + (dur % 60) + " 分钟" : "");
            if (nextDay) {
                timeHint.setText("下班时间早于上班时间，按次日计算 · 时长 " + durTxt);
            } else {
                timeHint.setText("班次时段 " + Shift.hhmm(startRaw[0]) + " – " + Shift.hhmm(endRaw[0])
                        + " · 时长 " + durTxt);
            }
            swatchRow.removeAllViews();
            int csize = colors.size() > 10 ? 26 : 30;
            for (int i = 0; i < colors.size(); i++) {
                final int col = colors.get(i);
                FrameLayout sw = new FrameLayout(act);
                sw.setBackground(Ui.rippleClear());
                sw.setClickable(true);
                sw.setContentDescription("颜色 " + (i + 1));
                TextView circle = new TextView(act);
                circle.setBackground(Ui.oval(col));
                sw.addView(circle, new FrameLayout.LayoutParams(Ui.dp(csize), Ui.dp(csize), Gravity.CENTER));
                if (selColor[0] == col) {
                    ImageView check = new ImageView(act);
                    check.setImageResource(R.drawable.ic_check);
                    check.setColorFilter(0xFFFFFFFF);
                    sw.addView(check, new FrameLayout.LayoutParams(Ui.dp(14), Ui.dp(14), Gravity.CENTER));
                }
                sw.setOnClickListener(v -> {
                    selColor[0] = col;
                    renderAll[0].run();
                });
                swatchRow.addView(sw, new LinearLayout.LayoutParams(0, Ui.dp(36), 1f));
            }
        };
        TextWatcher watcher = new TextWatcher() {
            @Override
            public void beforeTextChanged(CharSequence s, int start, int count, int after) {}

            @Override
            public void onTextChanged(CharSequence s, int start, int before, int count) {}

            @Override
            public void afterTextChanged(Editable s) {
                if (renderAll[0] != null) renderAll[0].run();
            }
        };
        nameEt.addTextChangedListener(watcher);
        shortEt.addTextChangedListener(watcher);
        renderAll[0].run();

        holder[0] = showSheet(act, root);
    }

    // ---------------------------------------------------------------- 考勤详情

    public static void showAttendanceDetail(final Activity act, final LocalDate date, final OnChanged onChanged) {
        final Store.State st = Store.get(act);
        final Store.AttRecord rec = st.attendanceOf(date);
        final Dialog[] holder = new Dialog[1];
        final Shift shift = st.shiftFor(date);
        String sub = shift.name + " · " + shift.rangeText()
                + (st.isOverridden(date) ? " · 临时调整" : "")
                + (st.isDutyDay(date) ? " · " + st.dutyTitle(date) + " " + st.dutyPeriod(date) : "");
        LinearLayout root = sheetRoot(act, "考勤详情 · " + Fmt.date(date) + " " + Fmt.week(date), sub);

        boolean edited=st.journal.edits.containsKey(date);
        Runnable reopen=()->{onChanged.run();showAttendanceDetail(act,date,onChanged);};
        if(!date.isAfter(LocalDate.now()) || rec!=null || edited) {
            DayEditor.pair(act,root,edited?"管理修正":rec==null?"补录考勤":"修正考勤",()->{
                holder[0].dismiss();DayEditor.attendance(act,date,reopen);
            },st.journal.income.containsKey(date)?"收入 "+WorkReport.money(st.journal.amount(date)):"＋ 记收入",()->{
                holder[0].dismiss();DayEditor.income(act,date,reopen);
            });
            root.addView(Ui.spacer(act,10));
        }
        if(edited) {
            String memo=st.journal.notes.getOrDefault(date,"");
            String label=rec==null?"已排除当天误记，可在管理修正中恢复":"手动修正"+(memo.isEmpty()?"":" · "+memo);
            root.addView(Ui.tv(act,label,13,Ui.BRAND,1));root.addView(Ui.spacer(act,8));
        }
        if (rec == null || rec.in == 0) {
            TextView none = Ui.tv(act, edited?"原始记录已保留，收入不受影响。":date.isAfter(LocalDate.now())?"这一天还未到。":"暂无考勤，可补录上下班时间，也可单独记录收入。", 13, Ui.MUTED, 0);
            none.setLineSpacing(Ui.dp(3), 1f);
            root.addView(none);
        } else {
            final long now = System.currentTimeMillis();
            final List<Store.AttEvent> events = AttendanceStats.eventsOf(rec);
            DailyHours day=new DailyHours(new WorkPlan(st,date),rec,st.isDutyDay(date),now);
            if(day.review!=null) {
                String reason=day.review+(day.incomplete?"，未计入汇总":"，请核对当天安排");
                TextView reminder=Ui.tv(act,"待核对  ·  "+reason,13,0xFF894B00,1);
                reminder.setBackground(Ui.bg(0xFFFFF3DC,14));
                reminder.setPadding(Ui.dp(12),Ui.dp(10),Ui.dp(12),Ui.dp(10));
                root.addView(reminder,Ui.lp(-1,-2));
            }
            if (!day.incomplete) {
                final long workMs = AttendanceStats.workMillis(rec, date, now);
                final long awayMs = AttendanceStats.awayMillis(rec, date, now);
                final long presentMs = Math.max(0,AttendanceStats.minutePrecision(workMs)-AttendanceStats.minutePrecision(awayMs));
                final List<float[]> presSegs = AttendanceStats.presenceMinutes(rec, date, now);
                final List<float[]> awaySegs = AttendanceStats.awayMinutes(rec, date, now);

                // 24 小时工时圆环：深蓝=在公司，浅蓝=外出但计入上班，灰色=下班后
                FrameLayout ringBox = new FrameLayout(act);
                DayRingView ring = new DayRingView(act, true);
                ring.setIntervals(presSegs, awaySegs);
                ring.post(ring::reveal);
                ring.setLunch(AttendanceStats.lunchMinutes(rec,date,now));
                ring.setContentDescription("24 小时工时圆环：" + AttendanceStats.durationText(workMs));
                ringBox.addView(ring, new FrameLayout.LayoutParams(
                        FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT));
                LinearLayout center = new LinearLayout(act);
                center.setOrientation(LinearLayout.VERTICAL);
                center.setGravity(Gravity.CENTER_HORIZONTAL);
                TextView bigDur = Ui.tv(act, AttendanceStats.durationText(workMs),
                        workMs >= 3600_000L ? 20 : 17, Ui.INK, 1);
                LinearLayout.LayoutParams durlp = new LinearLayout.LayoutParams(
                        LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT);
                durlp.gravity = Gravity.CENTER_HORIZONTAL;
                center.addView(bigDur, durlp);
                TextView cap = Ui.tv(act, rec.paused(now) ? "午休中 · 已暂停" : rec.out > 0 ? "当天工作时长" : "当天工作时长 · 至今", 11.5f, Ui.MUTED, 1);
                LinearLayout.LayoutParams caplp = new LinearLayout.LayoutParams(
                        LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT);
                caplp.topMargin = Ui.dp(2);
                caplp.gravity = Gravity.CENTER_HORIZONTAL;
                center.addView(cap, caplp);
                ringBox.addView(center, new FrameLayout.LayoutParams(
                        FrameLayout.LayoutParams.WRAP_CONTENT, FrameLayout.LayoutParams.WRAP_CONTENT, Gravity.CENTER));
                LinearLayout.LayoutParams rblp = new LinearLayout.LayoutParams(
                        LinearLayout.LayoutParams.MATCH_PARENT, Ui.dp(222));
                rblp.topMargin = Ui.dp(2);
                root.addView(ringBox, rblp);

                // 当天的上下班摘要
                String range;
                if (rec.waiting()) {
                    range="上班 "+AttendanceStats.time(date,rec.in)+"  ·  到家 "+AttendanceStats.time(date,rec.homeAt)+(rec.paused(now)?"  午休中":"  未返岗");
                } else if (rec.out > 0) {
                    range = "上班 " + AttendanceStats.time(date,rec.in) + "  ·  下班 " + AttendanceStats.time(date,rec.end());
                } else {
                    range = "上班 " + AttendanceStats.time(date,rec.in) + "  ·  目前仍在公司";
                }
                TextView rt = Ui.tv(act, range, 14, Ui.INK_SOFT, 1);
                rt.setGravity(Gravity.CENTER);
                LinearLayout.LayoutParams rtlp = new LinearLayout.LayoutParams(
                        LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
                rtlp.topMargin = Ui.dp(2);
                root.addView(rt, rtlp);

                // 颜色图例
                LinearLayout legend = new LinearLayout(act);
                legend.setOrientation(LinearLayout.HORIZONTAL);
                legend.setGravity(Gravity.CENTER);
                legend.addView(legendItem(act, DayRingView.BLUE_DARK, "在岗"));
                LinearLayout.LayoutParams legLp = new LinearLayout.LayoutParams(
                        LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT);
                legLp.leftMargin = Ui.dp(14);
                legend.addView(legendItem(act, DayRingView.BLUE_LIGHT, "外出·计入上班"), legLp);
                LinearLayout.LayoutParams legLp2 = new LinearLayout.LayoutParams(
                        LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT);
                legLp2.leftMargin = Ui.dp(14);
                if(rec.homeAt>0) legend.addView(legendItem(act,Lunch.COLOR,"午休"),legLp2);
                else legend.addView(legendItem(act, DayRingView.GRAY_TRACK, "非工作"), legLp2);
                LinearLayout.LayoutParams legendLp = new LinearLayout.LayoutParams(
                        LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
                legendLp.topMargin = Ui.dp(8);
                root.addView(legend, legendLp);

                if (awayMs > 0) {
                    TextView split = Ui.tv(act, "在岗 " + AttendanceStats.durationText(presentMs)
                            + " · 外出 " + AttendanceStats.durationText(awayMs) + "（已计入工作时长）", 11.5f, Ui.MUTED, 0);
                    split.setGravity(Gravity.CENTER);
                    LinearLayout.LayoutParams slp2 = new LinearLayout.LayoutParams(
                            LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
                    slp2.topMargin = Ui.dp(6);
                    root.addView(split, slp2);
                }

                if(rec.homeAt>0) {
                    long first=Math.max(0,rec.homeAt-rec.in);
                    long rest=AttendanceStats.lunchMillis(rec,now);
                    String summary="第一段  "+AttendanceStats.durationShort(first);
                    if(rest>0) summary+="   ·   午休  "+AttendanceStats.durationShort(rest);
                    if(rec.backAt>0) summary+="   ·   第二段  "+AttendanceStats.durationShort(Math.max(0,workMs-first));
                    TextView parts=Ui.tv(act,summary,13,0xFF8B5100,1);
                    parts.setGravity(Gravity.CENTER);parts.setBackground(Ui.bg(0xFFFFF5E5,14));
                    parts.setPadding(Ui.dp(8),Ui.dp(11),Ui.dp(8),Ui.dp(11));
                    root.addView(Ui.spacer(act,10));root.addView(parts,Ui.lp(-1,-2));
                }
            }
            // 打卡明细（几点上班、几点下班、几次离开/返回公司）
            TextView sec = Ui.tv(act, "打卡明细", 12, Ui.MUTED, 1);
            LinearLayout.LayoutParams secLp = new LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT);
            secLp.topMargin = Ui.dp(14);
            secLp.bottomMargin = Ui.dp(2);
            root.addView(sec, secLp);

            int inCount = 0;
            for (int i = 0; i < events.size(); i++) {
                Store.AttEvent ev = events.get(i);
                boolean isIn = "in".equals(ev.type);
                String label;
                int dotColor;
                if (isIn) {
                    inCount++;
                    label = inCount == 1 ? "上班打卡" : ev.time==rec.backAt?(Double.isNaN(ev.lat)?"手动返岗 · 恢复计时":"午休返岗 · 恢复计时"):"返回公司";
                    dotColor = 0xFF1FA97A;
                } else {
                    boolean isLast = i == events.size() - 1;
                    if(rec.homeAt>0 && ev.time<=rec.homeAt && (isLast || events.get(i+1).time>=rec.homeAt)) {
                        label="离开公司 · 回家途中";
                        dotColor=DayRingView.BLUE_LIGHT;
                    } else if (isLast && rec.out > 0 && rec.fieldEnd==0) {
                        label = "下班打卡（当天最后一次离开）";
                        dotColor = 0xFF1FA97A;
                    } else {
                        label = "离开公司（外出中，仍算上班）";
                        dotColor = 0xFFF59E0B;
                    }
                }
                if(edited && Double.isNaN(ev.lat))label=isIn?(inCount==1?"手动上班":"手动返回公司"):i==events.size()-1?"手动下班":"手动离开公司";
                if (!WorkPlan.date(ev.time).equals(date)) label = (WorkPlan.date(ev.time).isAfter(date)?"次日 · ":"前日 · ") + label;
                if(ev.time!=rec.homeAt || isIn) root.addView(punchBlock(act, label, ev.time, ev.lat, ev.lon, dotColor, st));
                if(!isIn && rec.homeAt>0 && ev.time<=rec.homeAt && (i+1==events.size() || events.get(i+1).time>=rec.homeAt)) {
                    LinearLayout home=Ui.horizontal(act);
                    home.setPadding(Ui.dp(6),Ui.dp(12),0,Ui.dp(12));home.setGravity(Gravity.CENTER_VERTICAL);
                    home.addView(Ui.tv(act,"●   到家午休 · 暂停计时",14,0xFF995600,1),Ui.lp(0,-2,1));
                    home.addView(Ui.tv(act,AttendanceStats.time(date,rec.homeAt),19,Ui.INK,1));
                    root.addView(home);
                    if(rec.homeChangeAt>rec.homeAt) {
                        String crossing=rec.leftHome ? "离开家 · 工时仍暂停" : "再次到家 · 工时仍暂停";
                        root.addView(Ui.tv(act,crossing+"   "+AttendanceStats.time(date,rec.homeChangeAt),13,Ui.MUTED,1));
                        root.addView(Ui.spacer(act,8));
                    }
                }
            }

            if (!edited && rec.homeAt>0) {
                LunchEditor.addCorrection(act,root,date,rec,()->{
                    holder[0].dismiss();onChanged.run();showAttendanceDetail(act,date,onChanged);
                });
            }
            if(rec.fieldEnd>0) root.addView(punchBlock(act,"外勤结束 · 手动补记",rec.end(),Double.NaN,Double.NaN,Ui.BRAND,st));
            if (!edited && rec.out>0 && !rec.waiting()) {
                TextView field=Ui.tv(act,rec.fieldEnd>0?"修改外勤结束时间":"离开后还在工作？补记外勤结束时间",13,Ui.BRAND,1);
                field.setGravity(Gravity.CENTER);field.setBackground(Ui.rippleWith(Ui.bg(Ui.BRAND_SOFT,14)));
                long lastExit=rec.out;
                field.setOnClickListener(v->{
                    java.time.ZonedDateTime initial=java.time.Instant.ofEpochMilli(rec.end()).atZone(java.time.ZoneId.systemDefault());
                    android.app.TimePickerDialog picker=new android.app.TimePickerDialog(act,(view,h,m)->{
                        if(rec.out!=lastExit) {Toast.makeText(act,"考勤已更新，请重新查看",Toast.LENGTH_SHORT).show();return;}
                        LocalDate exitDate=WorkPlan.date(lastExit);
                        long at=WorkPlan.at(exitDate,h*60+m);
                        if(at/60000 < lastExit/60000) at=WorkPlan.at(exitDate.plusDays(1),h*60+m);
                        if(at>System.currentTimeMillis() || at-rec.in>86400000L) {
                            Toast.makeText(act,"请选择离开后、当前时间前的时间，班次不超过 24 小时",Toast.LENGTH_LONG).show();return;
                        }
                        Store.AttRecord next=st.attendanceOf(date.plusDays(1));
                        if(next!=null && next.in>0 && at>next.in) {Toast.makeText(act,"与下一班记录重叠",Toast.LENGTH_LONG).show();return;}
                        rec.fieldEnd=at>lastExit?at:0;st.save();holder[0].dismiss();onChanged.run();showAttendanceDetail(act,date,onChanged);
                    },initial.getHour(),initial.getMinute(),true);
                    picker.setTitle("外勤结束 · 早于离开时间按次日");
                    if(rec.fieldEnd>0) picker.setButton(Dialog.BUTTON_NEUTRAL,"撤销补记",(dialog,which)->{
                        rec.fieldEnd=0;st.save();holder[0].dismiss();onChanged.run();showAttendanceDetail(act,date,onChanged);
                    });
                    picker.show();
                });
                root.addView(Ui.spacer(act,8));
                root.addView(field,Ui.lp(-1,Ui.dp(42)));
            }
            if (rec.out == 0 && !day.incomplete) {
                TextView why = Ui.tv(act,
                        "目前还在公司范围内；离开时会记为下班，回到公司会自动取消，最终以当天最后一次离开为准。",
                        11.5f, Ui.MUTED, 0);
                why.setLineSpacing(Ui.dp(2), 1f);
                root.addView(why);
            }

            TextView note = Ui.tv(act,
                    "跨夜按开班日汇总。点击进出记录可查看或收起位置坐标。", 11, Ui.MUTED, 0);
            note.setLineSpacing(Ui.dp(2), 1f);
            LinearLayout.LayoutParams nlp = new LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
            nlp.topMargin = Ui.dp(12);
            root.addView(note, nlp);
        }

        LinearLayout btns = new LinearLayout(act);
        btns.setOrientation(LinearLayout.HORIZONTAL);
        LinearLayout.LayoutParams blp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        blp.topMargin = Ui.dp(14);
        root.addView(btns, blp);

        TextView adjust = Ui.tv(act, "调整这一天班次", 14.5f, Ui.INK, 1);
        adjust.setGravity(Gravity.CENTER);
        adjust.setBackground(Ui.rippleWith(Ui.bg(Ui.SOFT, 16)));
        adjust.setClickable(true);
        adjust.setOnClickListener(v -> {
            holder[0].dismiss();
            showDayEditor(act, date, onChanged);
        });
        btns.addView(adjust, new LinearLayout.LayoutParams(0, Ui.dp(50), 1.2f));

        TextView close = Ui.tv(act, "关闭", 15, 0xFFFFFFFF, 1);
        close.setGravity(Gravity.CENTER);
        close.setBackground(Ui.rippleWith(Ui.bg(0xFF056B64, 16)));
        close.setClickable(true);
        close.setOnClickListener(v -> holder[0].dismiss());
        LinearLayout.LayoutParams clp = new LinearLayout.LayoutParams(0, Ui.dp(50), 1f);
        clp.leftMargin = Ui.dp(10);
        btns.addView(close, clp);

        holder[0] = showSheet(act, root);
    }

    private static LinearLayout legendItem(Activity act, int color, String text) {
        LinearLayout item = new LinearLayout(act);
        item.setOrientation(LinearLayout.HORIZONTAL);
        item.setGravity(Gravity.CENTER_VERTICAL);
        View dot = new View(act);
        dot.setBackground(Ui.oval(color));
        item.addView(dot, new LinearLayout.LayoutParams(Ui.dp(8), Ui.dp(8)));
        TextView tv = Ui.tv(act, text, 11, Ui.MUTED, 0);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        lp.leftMargin = Ui.dp(5);
        item.addView(tv, lp);
        return item;
    }

    private static LinearLayout punchBlock(Activity act, String label, long timeMs, double lat, double lon,
                                           int dotColor, Store.State st) {
        LinearLayout row = new LinearLayout(act);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.TOP);
        row.setPadding(0, Ui.dp(10), 0, Ui.dp(8));

        FrameLayout dotWrap = new FrameLayout(act);
        View dot = new View(act);
        dot.setBackground(Ui.oval(dotColor));
        dotWrap.addView(dot, new FrameLayout.LayoutParams(Ui.dp(9), Ui.dp(9), Gravity.CENTER));
        row.addView(dotWrap, new LinearLayout.LayoutParams(Ui.dp(22), Ui.dp(24)));

        LinearLayout col = new LinearLayout(act);
        col.setOrientation(LinearLayout.VERTICAL);
        LinearLayout.LayoutParams clp = new LinearLayout.LayoutParams(0,
                LinearLayout.LayoutParams.WRAP_CONTENT, 1f);
        clp.leftMargin = Ui.dp(4);
        row.addView(col, clp);

        LinearLayout top = new LinearLayout(act);
        top.setOrientation(LinearLayout.HORIZONTAL);
        top.setGravity(Gravity.CENTER_VERTICAL);
        top.addView(Ui.tv(act, label, 12.5f, Ui.MUTED, 1),
                new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
        top.addView(Ui.tv(act, Fmt.hm(timeMs), 19, Ui.INK, 1));
        col.addView(top);

        if (!Double.isNaN(lat) && !Double.isNaN(lon)) {
            TextView loc = Ui.tv(act, describeLocation(st, lat, lon), 13, Ui.INK_SOFT, 0);
            LinearLayout.LayoutParams llp = new LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT);
            llp.topMargin = Ui.dp(4);
            col.addView(loc, llp);
            TextView coords = Ui.tv(act, String.format(java.util.Locale.US, "%.5f, %.5f", lat, lon),
                    11.5f, Ui.MUTED, 0);
            LinearLayout.LayoutParams clp2 = new LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT);
            clp2.topMargin = Ui.dp(2);
            coords.setVisibility(View.GONE);
            loc.setText(loc.getText()+"   ›");
            row.setOnClickListener(v->coords.setVisibility(coords.getVisibility()==View.GONE?View.VISIBLE:View.GONE));
            col.addView(coords, clp2);
        } else {
            TextView loc = Ui.tv(act, "位置未记录", 12.5f, Ui.MUTED, 0);
            LinearLayout.LayoutParams llp = new LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT);
            llp.topMargin = Ui.dp(4);
            col.addView(loc, llp);
        }
        return row;
    }

    private static String describeLocation(Store.State st, double lat, double lon) {
        if (Double.isNaN(lat) || Double.isNaN(lon)) return "位置未记录";
        if (st.hasCompany()) {
            float[] res = new float[1];
            android.location.Location.distanceBetween(lat, lon, st.companyLat, st.companyLon, res);
            float d = res[0];
            if (d <= st.companyRadius) {
                return "公司范围内 · 距公司 " + Math.round(d) + " 米";
            }
            if (d < 1000) {
                return "公司外 · 距公司 " + Math.round(d) + " 米";
            }
            return "公司外 · 距公司 " + String.format(java.util.Locale.US, "%.2f", d / 1000f) + " 公里";
        }
        return "已记录打卡位置";
    }
}
