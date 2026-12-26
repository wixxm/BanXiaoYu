package com.cindy.shiftalarm;

import android.app.Activity;
import android.content.Context;
import android.view.Gravity;
import android.view.View;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.TextView;
import java.time.LocalDate;
import java.time.YearMonth;

/** Shared date layout. The schedule keeps its shift badges and duty markers. */
final class MonthCalendar {
    private final Context c;
    private final Dialogs.OnChanged onChanged;
    private final boolean daily;
    private final Runnable refresh;
    private int direction;
    private YearMonth month=YearMonth.now();
    MonthCalendar(Context context, Dialogs.OnChanged listener, boolean daily, Runnable refresh) {
        c=context;
        onChanged=listener;
        this.daily=daily;
        this.refresh=refresh;
    }
    YearMonth month() {return month;}
    void showMonth(LocalDate date) {month=YearMonth.from(date);}

    void draw(LinearLayout content) {
        final Store.State st = Store.get(c);
        final LocalDate today = LocalDate.now();
        final long nowMs = System.currentTimeMillis();
        final YearMonth nowMonth = YearMonth.now();
        LinearLayout card = Ui.card(c);
        card.setPadding(Ui.dp(14), Ui.dp(16), Ui.dp(14), Ui.dp(14));
        LinearLayout.LayoutParams clp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        clp.topMargin = Ui.dp(12);
        content.addView(card, clp);

        if(direction!=0) {Ui.enter(card,direction);direction=0;}
        LinearLayout head = new LinearLayout(c);
        head.setOrientation(LinearLayout.HORIZONTAL);
        head.setGravity(Gravity.CENTER_VERTICAL);
        final TextView monthTv = Ui.tv(c, month.getYear() + "年" + month.getMonthValue() + "月", 18, Ui.INK, 1);
        head.addView(monthTv, new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));

        if (!month.equals(nowMonth)) {
            TextView back = Ui.tv(c, "回今天", 12, Ui.BRAND, 1);
            back.setBackground(Ui.rippleWith(Ui.bg(Ui.BRAND_SOFT, 100)));
            back.setPadding(Ui.dp(10), Ui.dp(6), Ui.dp(10), Ui.dp(6));
            back.setClickable(true);
            LinearLayout.LayoutParams blp = new LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT);
            blp.rightMargin = Ui.dp(8);
            head.addView(back, blp);
            back.setOnClickListener(v -> {
                month = YearMonth.now();
                refresh.run();
            });
        }

        FrameLayout prev = Ui.iconButton(c, R.drawable.ic_chevron_left, Ui.INK, Ui.SOFT, 34);
        prev.setContentDescription("上个月");
        prev.setOnClickListener(v -> {
            direction=-1;month = month.minusMonths(1);
            refresh.run();
        });
        head.addView(prev);

        FrameLayout next = Ui.iconButton(c, R.drawable.ic_chevron_right, Ui.INK, Ui.SOFT, 34);
        next.setContentDescription("下个月");
        next.setOnClickListener(v -> {
            direction=1;month = month.plusMonths(1);
            refresh.run();
        });
        LinearLayout.LayoutParams nlp = new LinearLayout.LayoutParams(Ui.dp(34), Ui.dp(34));
        nlp.leftMargin = Ui.dp(6);
        head.addView(next, nlp);
        card.addView(head);

        if(daily) {
            LinearLayout legend=Ui.horizontal(c);legend.setGravity(Gravity.CENTER_VERTICAL);
            String[] names={"在岗","外出","午休"};
            int[] colors={DayRingView.BLUE_DARK,DayRingView.BLUE_LIGHT,Lunch.COLOR};
            for(int i=0;i<names.length;i++) {
                View dot=new View(c);dot.setBackground(Ui.oval(colors[i]));
                legend.addView(dot,Ui.lp(Ui.dp(8),Ui.dp(8)));
                TextView name=Ui.tv(c,names[i],12,Ui.MUTED,1);
                name.setPadding(Ui.dp(5),0,Ui.dp(14),0);legend.addView(name);
            }
            View marker=new View(c);marker.setBackground(Ui.oval(0xFFBF551E));
            legend.addView(marker,Ui.lp(Ui.dp(7),Ui.dp(7)));
            TextView review=Ui.tv(c,"待核对",12,Ui.MUTED,1);
            review.setPadding(Ui.dp(5),0,0,0);legend.addView(review);
            TextView hint=Ui.tv(c,"点日期看详情",11,Ui.MUTED,0);
            if(c.getResources().getConfiguration().screenWidthDp<380 || c.getResources().getConfiguration().fontScale>1.1f)
                hint.setVisibility(View.GONE);hint.setGravity(Gravity.END);
            legend.addView(hint,Ui.lp(0,-2,1));
            card.addView(Ui.spacer(c,8));card.addView(legend,Ui.lp(-1,-2));
        } else {
            String hintText = "点日期看班次与上下班时间 · 长按调班 · 左上角值班，右上角已调班";
            TextView hint = Ui.tv(c, hintText, 11.5f, Ui.MUTED, 0);
            hint.setLineSpacing(Ui.dp(2), 1f);
            LinearLayout.LayoutParams hlp = new LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT);
            hlp.topMargin = Ui.dp(4);
            card.addView(hint, hlp);
        }

        // 星期标题
        LinearLayout weekHead = new LinearLayout(c);
        weekHead.setOrientation(LinearLayout.HORIZONTAL);
        LinearLayout.LayoutParams whlp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        whlp.topMargin = Ui.dp(10);
        String[] wd = {"一", "二", "三", "四", "五", "六", "日"};
        for (String s : wd) {
            TextView t = Ui.tv(c, s, 12, Ui.MUTED, 1);
            t.setGravity(Gravity.CENTER);
            weekHead.addView(t, new LinearLayout.LayoutParams(0,
                    LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
        }
        card.addView(weekHead, whlp);

        LocalDate first = month.atDay(1);
        int lead = first.getDayOfWeek().getValue() - 1; // 周一为一周开头
        int len = month.lengthOfMonth();
        int rows = (lead + len + 6) / 7;

        for (int r = 0; r < rows; r++) {
            LinearLayout row = new LinearLayout(c);
            row.setOrientation(LinearLayout.HORIZONTAL);
            boolean hasHours=false;
            for(int col=0;col<7;col++) {
                int idx=r*7+col-lead;
                if(idx<0 || idx>=len) continue;
                Store.AttRecord rec=st.attendanceOf(first.plusDays(idx));
                if(rec!=null && rec.in>0) hasHours=true;
            }
            LinearLayout.LayoutParams rlp=new LinearLayout.LayoutParams(-1,Ui.dp(daily?(hasHours?64:48):(hasHours?80:64)));
            if (r == 0) rlp.topMargin = Ui.dp(4);
            for (int col = 0; col < 7; col++) {
                int idx = r * 7 + col - lead;
                if (idx < 0 || idx >= len) {
                    row.addView(new View(c), new LinearLayout.LayoutParams(0,
                            LinearLayout.LayoutParams.MATCH_PARENT, 1f));
                    continue;
                }
                final LocalDate date = first.plusDays(idx);
                final Shift s = st.shiftFor(date);
                final boolean isToday = date.equals(today);
                final boolean overridden = st.isOverridden(date);

                FrameLayout cell = new FrameLayout(c);
                cell.setBackground(Ui.rippleClear());
                cell.setClickable(true);
                cell.setFocusable(true);
                boolean dutyDay = st.isDutyDay(date);
                Store.AttRecord rec = st.attendanceOf(date);
                final boolean hasAtt = rec != null && rec.in > 0;
                long workMs = hasAtt ? AttendanceStats.workMillis(rec, date, nowMs) : 0;
                String cd = Fmt.date(date) + " " + s.name + (dutyDay ? " " + st.dutyTitle(date) : "");
                if (hasAtt) {
                    cd += DailyHours.expired(rec,nowMs)?" 待核对":" 工时 " + AttendanceStats.durationText(workMs)
                            + (rec.paused(nowMs)?" 午休中":rec.waiting()?" 未返岗":rec.out==0?" 未下班":"");
                }
                cell.setContentDescription(cd);
                cell.setOnClickListener(v -> {
                    if (daily) Dialogs.showAttendanceDetail((Activity) c, date, onChanged);
                    else Dialogs.showDaySchedule((Activity) c, date, onChanged);
                });

                if(!daily) cell.setOnLongClickListener(v->{Dialogs.showDayEditor((Activity)c,date,onChanged);return true;});
                FrameLayout circleWrap = new FrameLayout(c);
                if (hasAtt && !DailyHours.expired(rec,nowMs)) {
                    DayRingView miniRing = new DayRingView(c, false);
                    miniRing.setLunch(AttendanceStats.lunchMinutes(rec,date,nowMs));
                    miniRing.setIntervals(AttendanceStats.presenceMinutes(rec, date, nowMs),
                            AttendanceStats.awayMinutes(rec, date, nowMs));
                    circleWrap.addView(miniRing, new FrameLayout.LayoutParams(
                            Ui.dp(38), Ui.dp(38), Gravity.CENTER));
                }
                TextView circle = Ui.tv(c, String.valueOf(date.getDayOfMonth()), 12.5f,
                        isToday ? 0xFFFFFFFF : (daily ? Ui.INK : (s.work ? Ui.readable(s.color) : Ui.GREEN_DARK)), 1);
                circle.setGravity(Gravity.CENTER);
                circle.setBackground(Ui.oval(isToday ? Ui.INK : daily ? Ui.SURFACE : s.softColor));
                circleWrap.addView(circle, new FrameLayout.LayoutParams(Ui.dp(30), Ui.dp(30), Gravity.CENTER));
                if(daily && hasAtt && new DailyHours(new WorkPlan(st,date),rec,dutyDay,nowMs).review!=null) {
                    View mark=new View(c);mark.setBackground(Ui.oval(0xFFBF551E));
                    circleWrap.addView(mark,new FrameLayout.LayoutParams(Ui.dp(7),Ui.dp(7),Gravity.TOP|Gravity.END));
                    cell.setContentDescription(cd+" 待核对");
                }
                if (overridden && !daily) {
                    View dot = new View(c);
                    dot.setBackground(Ui.oval(Ui.AMBER));
                    FrameLayout.LayoutParams dlp = new FrameLayout.LayoutParams(Ui.dp(8), Ui.dp(8),
                            Gravity.TOP | Gravity.END);
                    dlp.rightMargin = Ui.dp(1);
                    circleWrap.addView(dot, dlp);
                }
                if (dutyDay && !daily) {
                    View dutyDot = new View(c);
                    dutyDot.setBackground(Ui.oval(st.dutyTint(date)));
                    FrameLayout.LayoutParams dlp = new FrameLayout.LayoutParams(Ui.dp(9), Ui.dp(9),
                            Gravity.TOP | Gravity.START);
                    dlp.leftMargin = Ui.dp(1);
                    circleWrap.addView(dutyDot, dlp);
                }
                FrameLayout.LayoutParams cwlp = new FrameLayout.LayoutParams(
                        Ui.dp(38), Ui.dp(38), Gravity.TOP | Gravity.CENTER_HORIZONTAL);
                cwlp.topMargin = Ui.dp(2);
                cell.addView(circleWrap, cwlp);

                String shortB = s.badge();
                TextView code = Ui.tv(c, shortB, shortB.length() > 1 ? 11f : 12f,
                        isToday ? Ui.INK : (s.work ? Ui.readable(s.color) : Ui.GREEN_DARK), 1);
                code.setGravity(Gravity.CENTER);
                FrameLayout.LayoutParams colp = new FrameLayout.LayoutParams(
                        FrameLayout.LayoutParams.WRAP_CONTENT, FrameLayout.LayoutParams.WRAP_CONTENT,
                        Gravity.BOTTOM | Gravity.CENTER_HORIZONTAL);
                colp.bottomMargin = Ui.dp(hasHours ? 21 : 4);
                if (!daily) cell.addView(code, colp);

                if (hasAtt) {
                    String durText;
                    int durColor;
                    boolean incomplete=DailyHours.expired(rec,nowMs);
                    durText=incomplete?"待核对":rec.paused(nowMs)?"午休中":AttendanceStats.durationShort(workMs);
                    durColor=rec.out==0 || rec.paused(nowMs) ? 0xFF995600 : Ui.BRAND;
                    TextView dur = Ui.tv(c, durText, 11f, durColor, 1);
                    dur.setGravity(Gravity.CENTER);
                    dur.setSingleLine();
                    dur.setAutoSizeTextTypeUniformWithConfiguration(8,11,1,android.util.TypedValue.COMPLEX_UNIT_SP);
                    FrameLayout.LayoutParams dlp = new FrameLayout.LayoutParams(-1,Ui.dp(17),Gravity.BOTTOM | Gravity.CENTER_HORIZONTAL);
                    dlp.bottomMargin = Ui.dp(4);
                    cell.addView(dur, dlp);
                }

                row.addView(cell, new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.MATCH_PARENT, 1f));
            }
            card.addView(row, rlp);
        }

        // 本月统计
        int days=0, duties=0, nights=0, records=0;
        long planned=0, actual=0, away=0;
        for (int i=1;i<=len;i++) {
            LocalDate d=month.atDay(i);
            WorkPlan p=new WorkPlan(st,d);
            if(p.work) days++;
            if(st.isDutyDay(d)) duties++;
            if(p.shift.isNightShift() || (p.timed && (st.dutyStart(d)<300 || st.dutyStart(d)>=1080))) nights++;
            planned+=p.planned*60000L;
            Store.AttRecord rec=st.attendanceOf(d);
            if(!daily || rec==null || rec.in<=0) continue;
            DailyHours day=new DailyHours(p,rec,st.isDutyDay(d),nowMs);
            if(day.incomplete)continue;
            records++;
            actual+=day.work;
            away+=day.away;
        }
        String[] values = daily?new String[]{records+" 天",AttendanceStats.durationShort(actual),AttendanceStats.durationShort(away)}
                :new String[]{days+" 天",duties+" 次",nights+" 次",AttendanceStats.durationShort(planned)};
        String[] labels = daily?new String[]{"计入天数","实际工时","其中外出"}:new String[]{"排班","值班","夜班","计划工时"};

        LinearLayout stats = new LinearLayout(c);
        stats.setOrientation(LinearLayout.HORIZONTAL);
        LinearLayout.LayoutParams slp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        slp.topMargin = Ui.dp(10);
        for (int i = 0; i < values.length; i++) {
            LinearLayout tile = new LinearLayout(c);
            tile.setOrientation(LinearLayout.VERTICAL);
            tile.setGravity(Gravity.CENTER);
            tile.setBackground(Ui.bg(Ui.SOFT, 14));
            tile.setPadding(0, Ui.dp(9), 0, Ui.dp(9));
            TextView value=Ui.tv(c,values[i],14,Ui.INK,2);
            value.setGravity(Gravity.CENTER);value.setSingleLine();
            value.setAutoSizeTextTypeUniformWithConfiguration(9,14,1,android.util.TypedValue.COMPLEX_UNIT_SP);
            tile.addView(value,Ui.lp(-1,Ui.dp(22)));
            TextView lab = Ui.tv(c, labels[i], 11, Ui.MUTED, 0);
            LinearLayout.LayoutParams llp = new LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT);
            llp.topMargin = Ui.dp(2);
            tile.addView(lab, llp);
            LinearLayout.LayoutParams tlp = new LinearLayout.LayoutParams(0,
                    LinearLayout.LayoutParams.WRAP_CONTENT, 1f);
            if (i > 0) tlp.leftMargin = Ui.dp(7);
            stats.addView(tile, tlp);
        }
        card.addView(stats, slp);
    }
}
