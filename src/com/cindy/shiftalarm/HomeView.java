package com.cindy.shiftalarm;

import android.app.Activity;
import android.content.Context;
import android.graphics.Color;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import java.time.LocalDate;
import java.util.List;

/** 首页：今日班次、下次闹钟、未来 7 天、睡眠建议。 */
public class HomeView extends ScrollView {
    public interface Listener {
        void openAlarms();
        void openSettings();
        void openSchedule();
        void onDataChanged();
    }

    private final Context c;
    private final Listener listener;
    private final LinearLayout content;

    private boolean sleepExpanded;
    private Coast art;
    private View progress;
    private DayRingView todayRing;
    private android.animation.ValueAnimator reveal;
    public void reveal() {
        if(reveal!=null)reveal.cancel();
        if(!Ui.motion())return;
        if(todayRing!=null)todayRing.reveal();
        reveal=android.animation.ValueAnimator.ofFloat(0,1);
        reveal.setDuration(620);reveal.setInterpolator(Ui.EASE);
        reveal.addUpdateListener(a->{
            float p=(float)a.getAnimatedValue();
            if(art!=null)art.setRise(p);
            if(progress!=null)progress.setScaleX(p);
        });
        reveal.start();
    }
    public HomeView(Context context, Listener l) {
        super(context);
        c=context; listener=l;
        setVerticalScrollBarEnabled(false);
        content=Ui.vertical(c);
        content.setPadding(Ui.dp(16),Ui.dp(8),Ui.dp(16),Ui.dp(22));
        addView(content,new LayoutParams(-1,-2));
        refresh();
    }
    public void tick() { refresh(); }
    private LinearLayout card(int pad) {
        LinearLayout box=Ui.card(c);
        LinearLayout.LayoutParams lp=Ui.lp(-1,-2);
        lp.topMargin=Ui.dp(12);
        box.setPadding(Ui.dp(18),Ui.dp(pad),Ui.dp(18),Ui.dp(pad));
        content.addView(box,lp);
        return box;
    }
    private LinearLayout row(LinearLayout parent) {
        LinearLayout box=Ui.horizontal(c);
        box.setGravity(Gravity.CENTER_VERTICAL);
        parent.addView(box,Ui.lp(-1,-2));
        return box;
    }
    private void pair(LinearLayout parent,String a,String b,int color,int size) {
        LinearLayout r=row(parent);
        r.addView(Ui.tv(c,a,size,color,1),Ui.lp(0,-2,1));
        r.addView(Ui.tv(c,b,size-1,color,1));
    }
    public void refresh() {
        if(reveal!=null) reveal.cancel();
        progress=null;todayRing=null;
        content.removeAllViews();
        Store.State st=Store.get(c);
        long now=System.currentTimeMillis();
        LocalDate today=WorkPlan.date(now), day=WorkPlan.current(st,now);
        WorkPlan plan=new WorkPlan(st,day);
        LinearLayout header=row(content);
        header.addView(Ui.tv(c,"今天",28,Ui.INK,2),Ui.lp(0,-2,1));
        TextView stamp=Ui.tv(c,Fmt.full(today),13,Ui.INK_SOFT,1);
        stamp.setPadding(Ui.dp(14),Ui.dp(8),Ui.dp(14),Ui.dp(8));
        stamp.setBackground(Ui.rippleWith(Ui.glass(20,false)));
        stamp.setOnClickListener(v->listener.openSchedule());header.addView(stamp);
        buildSummary(st,plan,now);
        buildAttendance(st,day,now);
        buildNext(st,now);
        buildWeek(st,today);
        if (!plan.timed) buildDuty(st,today);
        TextView expand=Ui.tv(c,sleepExpanded?"收起睡眠建议  −":"睡眠建议  ＋",13,Ui.MUTED,1);
        expand.setGravity(Gravity.CENTER);
        expand.setOnClickListener(v->{sleepExpanded=!sleepExpanded;refresh();});
        content.addView(expand,Ui.lp(-1,Ui.dp(44)));
        if (sleepExpanded) buildSleep(plan.shift);
    }
    private void buildSummary(Store.State st,WorkPlan p,long now) {
        LinearLayout hero=card(18);
        art=new Coast(Coast.Kind.SHIFT);
        hero.setBackground(art);hero.setClipToOutline(true);Ui.press(hero);
        hero.setOnClickListener(v->listener.openSchedule());
        hero.setMinimumHeight(Ui.dp(176));
        LocalDate day=p.day;
        boolean duty=p.timed && now<WorkPlan.at(day,st.dutyEnd(day)) &&
                (now>=WorkPlan.at(day,st.dutyStart(day)) || p.dutyFirst || now>=WorkPlan.at(day,p.shift.endMin));
        if (p.timed && now>=p.to) duty=st.dutyEnd(day)>=p.shift.endMin;
        int a=duty?st.dutyStart(day):p.shift.startMin, b=duty?st.dutyEnd(day):p.shift.endMin;
        long from=WorkPlan.at(day,a),to=WorkPlan.at(day,b);
        boolean before=now<from, active=now>=from && now<to;
        String name=duty?st.dutyTitle(day):p.shift.name;
        String period=duty?st.dutyPeriod(day):p.shift.rangeText();
        LinearLayout top=row(hero);
        TextView badge=Ui.tv(c,(day.equals(LocalDate.now())?"":"昨日 · ")+name,14,Color.WHITE,1);
        badge.setBackground(Ui.strokeBg(0x24FFFFFF,20,0x55FFFFFF,.7f));
        badge.setPadding(Ui.dp(12),Ui.dp(5),Ui.dp(12),Ui.dp(5));
        badge.setMaxWidth(Ui.dp(150));top.addView(badge);
        TextView hours=Ui.tv(c,period,13,0xFFE5FFF8,1);hours.setGravity(Gravity.END);
        top.addView(hours,Ui.lp(0,-2,1));
        hero.addView(Ui.spacer(c,6));
        String headline,caption,sub;
        if (p.work) {
            headline=Shift.hhmm(before?a:b);
            caption=before?(duty?"开始值班":"计划上班"):active?(duty?"预计结束值班":"预计下班"):"计划已结束";
            sub=before?"还有 "+Fmt.countdown(from-now):active?"还剩 "+Fmt.countdown(to-now):"实际工时以考勤记录为准";
        } else {
            headline="休息日"; caption=""; sub="今天没有排班";
            for(int i=1;i<=70;i++) {
                WorkPlan n=new WorkPlan(st,day.plusDays(i));
                if(n.work){sub="下次上班   "+Fmt.dayShort(n.day)+"  "+Shift.hhmm(n.start)+"  ·  "+(n.dutyFirst?st.dutyTitle(n.day):n.shift.name);break;}
            }
        }
        LinearLayout face=row(hero);
        TextView time=Ui.tv(c,headline,p.work?46:36,Color.WHITE,2);
        time.setIncludeFontPadding(false);time.setLetterSpacing(-.03f);
        face.addView(time);
        hero.addView(Ui.spacer(c,4));
        TextView detail=Ui.tv(c,caption.isEmpty()?sub:caption+"  ·  "+sub,13.5f,0xFFE1FFF7,1);
        detail.setShadowLayer(Ui.dp(3),0,1,0x66002D3B);
        detail.setMaxWidth(Ui.dp(230));hero.addView(detail,Ui.lp(-2,-2));
        if (active) {
            hero.addView(Ui.spacer(c,18));
            FrameLayout track=new FrameLayout(c);
            track.setBackground(Ui.bg(0x44FFFFFF,6));
            View fill=new View(c);progress=fill;fill.setPivotX(0); fill.setBackground(Ui.bg(0xFF92F8D4,6));
            track.addView(fill,new FrameLayout.LayoutParams(0,-1));
            track.post(()->{fill.getLayoutParams().width=Math.round(track.getWidth()*((now-from)/(float)(to-from)));fill.requestLayout();});
            hero.addView(track,Ui.lp(-1,Ui.dp(5)));
        }
        if (!p.timed) {
            hero.addView(Ui.spacer(c,12));
            TextView open=Ui.tv(c,"查看安排   ›",13,0xFFE4FFFA,1);
            hero.addView(open);
        }
        if(p.timed) {
            hero.addView(Ui.spacer(c,14));
            pair(hero,duty?p.shift.name+"   "+p.shift.rangeText():st.dutyTitle(day)+"   "+st.dutyPeriod(day),"查看安排  ›",Color.WHITE,13);
        }
    }
    private void buildAttendance(Store.State st,LocalDate d,long now) {
        Store.AttRecord rec=st.attendanceOf(d);
        LinearLayout box=card(14);
        String label=d.equals(LocalDate.now())?"今日考勤":Fmt.date(d)+" 考勤";
        if(rec==null || rec.in==0) {
            pair(box,label,st.attendanceOn?AttendanceService.status():"设置自动考勤  ›",Ui.BRAND,15);
            box.addView(Ui.spacer(c,5));
            box.addView(Ui.tv(c,st.attendanceOn?"暂无到岗记录 · 到达公司范围后自动记录":"设置公司位置后，自动记录上下班和中途外出",13,Ui.MUTED,0));
            box.setOnClickListener(v->listener.openSettings());
            return;
        }
        long total=AttendanceStats.workMillis(rec,d,now);
        String status;
        if (rec.paused(now)) {
            if (rec.lunchRangAt>0 && st.lunchReady() && st.lunchAlarm) {
                String interval=Lunch.returnSlowed(rec,now)?"10":"2";
                status=(rec.leftHome?"已离家":"等待返岗")+" · 每 "+interval+" 分钟检查";
            } else if (rec.leftHome) status="已离家 · 尚未返岗";
            else status="午休中 · 工时已暂停";
        } else if (rec.waiting()) status="午休后未返岗";
        else if (rec.out>0) {
            Lunch lunch=new Lunch(st,new WorkPlan(st,d));
            status=st.lunchReady() && lunch.canPause(rec,now)?"公司外 · 未确认到家":"已离开公司";
        } else status=st.inside==1 && st.attendanceOn && AttendanceService.isRunning()?"在公司":"未下班";
        LinearLayout section=row(box);
        section.addView(Ui.tv(c,label,17,Ui.INK,2),Ui.lp(0,-2,1));
        TextView state=Ui.tv(c,status,12,Ui.BRAND,1);
        state.setPadding(Ui.dp(11),Ui.dp(5),Ui.dp(11),Ui.dp(5));state.setBackground(Ui.bg(Ui.BRAND_SOFT,20));
        section.addView(state);
        LinearLayout body=row(box);
        FrameLayout ringBox=new FrameLayout(c);
        DayRingView ring=new DayRingView(c,true);todayRing=ring;
        ring.setLunch(AttendanceStats.lunchMinutes(rec,d,now));
        ring.setIntervals(AttendanceStats.presenceMinutes(rec,d,now),AttendanceStats.awayMinutes(rec,d,now));
        ringBox.addView(ring,new FrameLayout.LayoutParams(-1,-1));
        LinearLayout center=Ui.vertical(c);center.setGravity(Gravity.CENTER);
        long mins=Math.round(total/60000.0);
        TextView duration=Ui.tv(c,String.format(java.util.Locale.US,"%d:%02d",mins/60,mins%60),25,Ui.INK,2);
        duration.setGravity(Gravity.CENTER);center.addView(duration);
        center.addView(Ui.tv(c,"累计工时",11,Ui.MUTED,1));
        ringBox.addView(center,new FrameLayout.LayoutParams(-2,-2,Gravity.CENTER));
        body.addView(ringBox,new LinearLayout.LayoutParams(0,Ui.dp(174),1.2f));
        LinearLayout info=Ui.vertical(c);
        body.addView(info,Ui.lp(0,-2,1));
        info.setPadding(Ui.dp(8),0,0,0);
        info.addView(Ui.tv(c,AttendanceStats.time(d,rec.in)+"  到岗",16,Ui.INK,2));
        if(rec.out>0 && !rec.waiting()) info.addView(Ui.tv(c,AttendanceStats.time(d,rec.end())+(rec.fieldEnd>0?" 外勤结束":" 最后离开"),13,Ui.MUTED,1));
        info.addView(Ui.spacer(c,9));info.addView(Ui.hairline(c));info.addView(Ui.spacer(c,9));
        info.addView(Ui.tv(c,"● 在岗   "+AttendanceStats.durationShort(Math.max(0,AttendanceStats.minutePrecision(total)-AttendanceStats.minutePrecision(AttendanceStats.awayMillis(rec,d,now)))),13,DayRingView.BLUE_DARK,1));
        info.addView(Ui.spacer(c,4));
        info.addView(Ui.tv(c,"● 外出   "+AttendanceStats.durationShort(AttendanceStats.awayMillis(rec,d,now)),13,0xFF397BB0,1));
        if(rec.homeAt>0) {
            String rest=rec.waiting()?Fmt.hm(rec.homeAt)+" 到家":AttendanceStats.durationShort(AttendanceStats.lunchMillis(rec,now));
            info.addView(Ui.spacer(c,4));
            info.addView(Ui.tv(c,"● 午休   "+rest,13,0xFF995600,1));
        }
        info.addView(Ui.spacer(c,13));
        info.addView(Ui.tv(c,"查看进出记录   ›",14,Ui.BRAND,1));
        if(rec.paused(now)) {
            TextView resume=Ui.tv(c,"我已返岗，恢复计时",14,Ui.BRAND,1);
            resume.setGravity(Gravity.CENTER);resume.setBackground(Ui.rippleWith(Ui.bg(Ui.BRAND_SOFT,14)));
            resume.setOnClickListener(v->LunchEditor.confirmReturn((Activity)c,d,rec,listener::onDataChanged));
            box.addView(resume,Ui.lp(-1,Ui.dp(44)));
        }
        Ui.press(box);
        box.setOnClickListener(v->Dialogs.showAttendanceDetail((Activity)c,d,listener::onDataChanged));
    }
    private void buildNext(Store.State st,long now) {
        List<Scheduler.AlarmItem> alarms=Scheduler.upcoming(c,1,now);
        Scheduler.AlarmItem next=alarms.isEmpty()?null:alarms.get(0);
        LinearLayout box=card(15); box.setOrientation(LinearLayout.HORIZONTAL); box.setGravity(Gravity.CENTER_VERTICAL);
        box.addView(Ui.iconBox(c,R.drawable.ic_bell,DayRingView.BLUE_DARK,0xFFEBF0FF,42,21));
        LinearLayout col=Ui.vertical(c);col.setPadding(Ui.dp(12),0,Ui.dp(6),0);
        col.addView(Ui.tv(c,next==null?"暂无闹钟":Fmt.dayShort(next.triggerDate)+" "+Fmt.hm(next.triggerAt),18,Ui.INK,2));
        col.addView(Ui.tv(c,next==null?"设置叫醒规则  ›":"下次闹钟 · "+next.label,12,Ui.MUTED,0));
        Ui.press(box);box.addView(col,Ui.lp(0,-2,1));box.setOnClickListener(v->listener.openAlarms());
        boolean undo=st.skippedWake>now;
        if(undo || next!=null) {
            TextView btn=Ui.tv(c,undo?"撤销跳过":"跳过一次",13,Ui.BRAND,1);
            btn.setGravity(Gravity.CENTER);btn.setBackground(Ui.rippleWith(Ui.bg(Ui.BRAND_SOFT,14)));
            btn.setOnClickListener(v->{
                if(undo){st.skippedWake=0;st.save();listener.onDataChanged();return;}
                new android.app.AlertDialog.Builder(c).setTitle("跳过这一次闹钟？")
                    .setMessage(Fmt.full(next.triggerDate)+"  "+Fmt.hm(next.triggerAt)+" 不响铃，后续闹钟照常。")
                    .setNegativeButton("取消",null).setPositiveButton("跳过",(dialog,which)->{
                        st.skippedWake=next.triggerAt;st.save();listener.onDataChanged();}).show();
            });
            box.addView(btn,Ui.lp(Ui.dp(80),Ui.dp(42)));
        }
    }

    private void buildWeek(final Store.State st, final LocalDate today) {
        LinearLayout card = Ui.card(c);
        card.setPadding(Ui.dp(14), Ui.dp(14), Ui.dp(10), Ui.dp(10));

        LinearLayout head = new LinearLayout(c);
        head.setOrientation(LinearLayout.HORIZONTAL);
        head.setGravity(Gravity.CENTER_VERTICAL);
        head.addView(Ui.tv(c, "未来 7 天", 16, Ui.INK, 2),
                new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));

        LinearLayout more = new LinearLayout(c);
        more.setOrientation(LinearLayout.HORIZONTAL);
        more.setGravity(Gravity.CENTER_VERTICAL);
        more.setPadding(Ui.dp(8), Ui.dp(4), Ui.dp(4), Ui.dp(4));
        more.setBackground(Ui.rippleClear());
        more.setClickable(true);
        more.setOnClickListener(v -> listener.openSchedule());
        more.addView(Ui.tv(c, "月历", 12.5f, Ui.MUTED, 1));
        ImageView chev = new ImageView(c);
        chev.setImageResource(R.drawable.ic_chevron_right);
        chev.setColorFilter(Ui.MUTED);
        more.addView(chev, new LinearLayout.LayoutParams(Ui.dp(16), Ui.dp(16)));
        head.addView(more);
        card.addView(head);

        LinearLayout wk = new LinearLayout(c);
        wk.setOrientation(LinearLayout.HORIZONTAL);
        LinearLayout.LayoutParams wklp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        wklp.topMargin = Ui.dp(6);
        card.addView(wk, wklp);

        for (int i = 0; i < 7; i++) {
            final LocalDate d = today.plusDays(i);
            final Shift s = st.shiftFor(d);
            LinearLayout cell = new LinearLayout(c);
            cell.setOrientation(LinearLayout.VERTICAL);
            cell.setGravity(Gravity.CENTER_HORIZONTAL);
            cell.setPadding(0, Ui.dp(4), 0, Ui.dp(4));
            cell.setBackground(Ui.rippleClear());
            cell.setClickable(true);
            boolean dutyDay = st.isDutyDay(d);
            cell.setContentDescription(Fmt.date(d) + " " + s.name + (dutyDay ? " " + st.dutyName : ""));
            cell.setOnClickListener(v -> Dialogs.showDayEditor((Activity) c, d, listener::onDataChanged));

            String lab = i == 0 ? "今天" : (i == 1 ? "明天" : Fmt.week(d));
            cell.addView(Ui.tv(c, lab, 11, i == 0 ? Ui.INK : Ui.MUTED, i == 0 ? 1 : 0));

            TextView circle = Ui.tv(c, s.badge(), s.badge().length() > 1 ? 11.5f : 14,
                    i == 0 ? 0xFFFFFFFF : (s.work ? Ui.readable(s.color) : Ui.GREEN_DARK), 1);
            circle.setGravity(Gravity.CENTER);
            circle.setBackground(Ui.bg(i == 0 ? Ui.BRAND : s.softColor,13));
            LinearLayout.LayoutParams clp = new LinearLayout.LayoutParams(Ui.dp(38), Ui.dp(38));
            clp.topMargin = Ui.dp(7);
            cell.addView(circle, clp);

            TextView dn = Ui.tv(c, String.valueOf(d.getDayOfMonth()), 11,
                    i == 0 ? Ui.INK : Ui.MUTED, i == 0 ? 1 : 0);
            LinearLayout.LayoutParams dlp = new LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT);
            dlp.topMargin = Ui.dp(5);
            cell.addView(dn, dlp);

            if (dutyDay) {
                View mark = new View(c);
                mark.setBackground(Ui.bg(st.dutyColor, 100));
                LinearLayout.LayoutParams mlp = new LinearLayout.LayoutParams(Ui.dp(14), Ui.dp(3));
                mlp.topMargin = Ui.dp(4);
                cell.addView(mark, mlp);
            }

            wk.addView(cell, new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
        }

        LinearLayout.LayoutParams nlp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        nlp.topMargin = Ui.dp(12);
        content.addView(card, nlp);
    }

    private void buildDuty(final Store.State st, final LocalDate today) {
        if (!st.dutyEnabled) return;
        final LocalDate next = st.nextDuty(today);
        if (next == null) return;
        long days = java.time.temporal.ChronoUnit.DAYS.between(today, next);
        int r = Color.red(st.dutyColor), g = Color.green(st.dutyColor), b = Color.blue(st.dutyColor);

        LinearLayout card = Ui.card(c);
        card.setOrientation(LinearLayout.HORIZONTAL);
        card.setGravity(Gravity.CENTER_VERTICAL);
        card.setPadding(Ui.dp(14), Ui.dp(12), Ui.dp(14), Ui.dp(12));
        Ui.tap(card);
        card.setClickable(true);
        card.setFocusable(true);
        card.setOnClickListener(v -> listener.openSchedule());

        FrameLayout badge = new FrameLayout(c);
        badge.setBackground(Ui.bg(Color.argb(40, r, g, b), 14));
        View dot = new View(c);
        dot.setBackground(Ui.oval(st.dutyColor));
        badge.addView(dot, new FrameLayout.LayoutParams(Ui.dp(10), Ui.dp(10), Gravity.CENTER));
        badge.setLayoutParams(new LinearLayout.LayoutParams(Ui.dp(38), Ui.dp(38)));
        card.addView(badge);

        LinearLayout col = new LinearLayout(c);
        col.setOrientation(LinearLayout.VERTICAL);
        LinearLayout.LayoutParams mlp = new LinearLayout.LayoutParams(
                0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f);
        mlp.leftMargin = Ui.dp(12);
        card.addView(col, mlp);
        col.addView(Ui.tv(c, st.dutyName, 14.5f, Ui.INK, 1));
        String whenSub = days == 0 ? "今天" : (days == 1 ? "明天" : days + " 天后");
        TextView sub = Ui.tv(c, "下次 " + Fmt.full(next) + " · " + whenSub + st.dutyTimeSuffix(), 12, Ui.MUTED, 0);
        LinearLayout.LayoutParams slp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        slp.topMargin = Ui.dp(2);
        col.addView(sub, slp);

        String tag = days == 0 ? "今天" : (days == 1 ? "明天" : "还有 " + days + " 天");
        TextView pill = Ui.tv(c, tag, 12, st.dutyColor, 1);
        pill.setBackground(Ui.bg(Color.argb(30, r, g, b), 100));
        pill.setPadding(Ui.dp(10), Ui.dp(5), Ui.dp(10), Ui.dp(5));
        card.addView(pill);

        LinearLayout.LayoutParams nlp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        nlp.topMargin = Ui.dp(12);
        content.addView(card, nlp);
    }

    private void buildSleep(final Shift shift) {
        String[] plan = sleepPlan(shift);
        LinearLayout card = Ui.card(c);
        card.setOrientation(LinearLayout.HORIZONTAL);
        card.setPadding(Ui.dp(14), Ui.dp(14), Ui.dp(14), Ui.dp(14));

        card.addView(Ui.iconBox(c, R.drawable.ic_moon, 0xFF5A50C8, 0xFFEEECFB, 40, 14));

        LinearLayout col = new LinearLayout(c);
        col.setOrientation(LinearLayout.VERTICAL);
        LinearLayout.LayoutParams mlp = new LinearLayout.LayoutParams(
                0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f);
        mlp.leftMargin = Ui.dp(12);
        card.addView(col, mlp);

        LinearLayout top = new LinearLayout(c);
        top.setOrientation(LinearLayout.HORIZONTAL);
        top.setGravity(Gravity.CENTER_VERTICAL);
        top.addView(Ui.tv(c, "睡眠建议", 11.5f, Ui.MUTED, 1),
                new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
        TextView hours = Ui.tv(c, plan[1], 11, Ui.BRAND, 1);
        hours.setBackground(Ui.bg(Ui.BRAND_SOFT, 100));
        hours.setPadding(Ui.dp(9), Ui.dp(3), Ui.dp(9), Ui.dp(3));
        top.addView(hours);
        col.addView(top);

        TextView big = Ui.tv(c, plan[0], 21, Ui.INK, 1);
        LinearLayout.LayoutParams blp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        blp.topMargin = Ui.dp(4);
        col.addView(big, blp);

        TextView tip = Ui.tv(c, plan[2], 12.5f, Ui.MUTED, 0);
        tip.setLineSpacing(Ui.dp(3), 1f);
        LinearLayout.LayoutParams tlp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        tlp.topMargin = Ui.dp(3);
        col.addView(tip, tlp);

        LinearLayout.LayoutParams nlp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        nlp.topMargin = Ui.dp(12);
        content.addView(card, nlp);
    }

    private String[] sleepPlan(Shift shift) {
        if (!shift.work) {
            return new String[]{"23:00 – 07:30", "8.5 小时",
                    "休息日也保持节奏，别让作息颠倒"};
        }
        switch (shift.code) {
            case "早":
                return new String[]{"22:30 – 06:30", "8 小时",
                        "早班 08:00 开始，建议 22:30 前入睡"};
            case "中":
                return new String[]{"23:00 – 07:30", "8.5 小时",
                        "今晚正常睡，14:20 再小睡 30 分钟"};
            case "夜":
                return new String[]{"09:00 – 15:30", "6.5 小时",
                        "下班后遮光补觉，22:20 小睡 1 小时"};
            case "白":
                return new String[]{"22:00 – 06:30", "8.5 小时",
                        "12 小时白班，今晚尽量 22:00 前入睡"};
            case "晚":
                return new String[]{"09:30 – 16:00", "6.5 小时",
                        "下班后先补觉，18:20 再小睡 1 小时"};
            default:
                break;
        }
        // 自定义班次：按上班时间给通用建议
        int h = shift.startMin / 60;
        String start = shift.startText();
        if (h < 5 || h >= 20) {
            return new String[]{"09:00 – 15:30", "6.5 小时",
                    "下班后遮光补觉，" + shift.name + "前再小睡 1 小时"};
        } else if (h < 10) {
            return new String[]{"22:30 – 06:30", "8 小时",
                    shift.name + " " + start + " 开始，建议 22:30 前入睡"};
        } else if (h < 15) {
            return new String[]{"23:00 – 07:30", "8.5 小时",
                    "今晚正常睡；" + shift.name + "前可小睡 30 分钟"};
        }
        return new String[]{"23:00 – 08:00", "9 小时",
                "上午好好补觉，" + shift.name + " " + start + " 开始"};
    }


}
