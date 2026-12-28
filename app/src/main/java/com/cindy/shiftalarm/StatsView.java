package com.cindy.shiftalarm;

import android.app.Activity;
import android.content.Context;
import android.view.Gravity;
import android.widget.*;
import java.time.*;

/** Actuals are attributed once, to the day the shift belongs to. */
final class StatsView extends ScrollView {
    private final Context c;
    private final Dialogs.OnChanged changed;
    private final LinearLayout body;
    private LocalDate focus=LocalDate.now();
    private int period=1;
    private boolean daily=true, heat, annual, incomeExpanded;
    private DailyHours.Filter filter=DailyHours.Filter.ALL;
    private int picked=-1;
    private boolean animateChange;
    private LocalDate selectedDate;
    void restoreView(StatsView old){
        if(old==null)return;
        daily=old.daily;heat=old.heat;annual=old.annual;focus=old.focus;
        selectedDate=old.selectedDate;period=old.period;filter=old.filter;picked=old.picked;
        incomeExpanded=old.incomeExpanded;refresh();
    }
    void today(){selectedDate=null;focus=LocalDate.now();daily=true;heat=false;picked=-1;animateChange=true;scrollTo(0,0);}
    private void showDay(LocalDate d){
        selectedDate=d;focus=d;daily=true;heat=false;animateChange=true;picked=-1;
        refresh();scrollTo(0,0);
    }
    StatsView(Context context,Dialogs.OnChanged changed) {
        super(context); c=context; this.changed=changed;
        body=Ui.vertical(c);
        body.setPadding(Ui.dp(16),Ui.dp(8),Ui.dp(16),Ui.dp(24));
        addView(body,new LayoutParams(-1,-2));
        setVerticalScrollBarEnabled(false);
        setDescendantFocusability(FOCUS_BEFORE_DESCENDANTS);setFocusableInTouchMode(true);
    }
    private LinearLayout card() {
        LinearLayout box=Ui.card(c);
        box.setPadding(Ui.dp(18),Ui.dp(16),Ui.dp(18),Ui.dp(16));
        LinearLayout.LayoutParams lp=Ui.lp(-1,-2); lp.topMargin=Ui.dp(12);body.addView(box,lp);
        return box;
    }
    private void move(int dir) {
        if(period==3) {
            int day=Store.get(c).journal.cycleDay;
            focus=WorkReport.boundary(YearMonth.from(WorkReport.cycle(focus,day)).plusMonths(dir),day);
        } else focus=period==0?focus.plusWeeks(dir):period==1?focus.plusMonths(dir):focus.plusYears(dir);
        picked=-1;animateChange=true;refresh(); scrollTo(0,0);
    }
    private void metric(LinearLayout row,String label,String amount) {
        LinearLayout item=Ui.vertical(c);item.setGravity(Gravity.CENTER);
        TextView value=Ui.tv(c,amount,16,Ui.INK,2);
        value.setGravity(Gravity.CENTER);value.setSingleLine();
        value.setAutoSizeTextTypeUniformWithConfiguration(10,16,1,android.util.TypedValue.COMPLEX_UNIT_SP);
        item.addView(value,Ui.lp(-1,Ui.dp(23)));item.addView(Ui.spacer(c,4));
        item.addView(Ui.tv(c,label,12,Ui.MUTED,0));row.addView(item,Ui.lp(0,-2,1));
    }
    void refresh() {
        body.removeAllViews();
        boolean enter=animateChange;animateChange=false;
        Store.State st=Store.get(c);
        long now=System.currentTimeMillis();
        LinearLayout header=Ui.horizontal(c); header.setGravity(Gravity.CENTER_VERTICAL);
        TextView pageTitle=Ui.tv(c,"工时统计",25,Ui.INK,2);
        pageTitle.setSingleLine();pageTitle.setGravity(Gravity.CENTER_VERTICAL);
        pageTitle.setAutoSizeTextTypeUniformWithConfiguration(17,25,1,android.util.TypedValue.COMPLEX_UNIT_SP);
        header.addView(pageTitle,Ui.lp(0,Ui.dp(42),1));
        if(daily){
            LocalDate current=LocalDate.now();
            LocalDate shown=selectedDate==null?WorkPlan.current(st,now):selectedDate;
            TextView back=DayEditor.button((Activity)c,shown.equals(current)?"今天":"回到今天",false,()->showDay(LocalDate.now()));
            header.addView(back,Ui.lp(Ui.dp(84),Ui.dp(38)));header.addView(new android.view.View(c),Ui.lp(Ui.dp(9),1));
        }
        header.addView(Ui.theme(c));body.addView(header);body.addView(Ui.spacer(c,12));
        header=Ui.horizontal(c);header.setBackground(Ui.glass(18,false));header.setPadding(Ui.dp(4),Ui.dp(4),Ui.dp(4),Ui.dp(4));
        String[] names={"每日","汇总","热力"};
        boolean narrow=c.getResources().getConfiguration().screenWidthDp<370;
        for(int i=0;i<3;i++) {
            int k=i;
            boolean selected=k==(daily?0:heat?2:1);
            TextView tab=Ui.tv(c,names[k],narrow?12:14,selected?(Ui.dark?0xFF103846:0xFFFFFFFF):Ui.MUTED,1);
            tab.setSelected(selected);tab.setGravity(Gravity.CENTER);
            tab.setBackground(Ui.rippleWith(Ui.bg(selected?(Ui.dark?0xFF92F3D4:0xFF123843):0,24)));
            tab.setOnClickListener(v->{
                if(selected)return;
                if(daily && selectedDate!=null)focus=selectedDate;
                daily=k==0;heat=k==2;
                if(daily)selectedDate=null;
                picked=-1;incomeExpanded=false;animateChange=true;refresh();scrollTo(0,0);
            });
            LinearLayout.LayoutParams tabLp=Ui.lp(0,Ui.dp(40),1);
            if(i>0)tabLp.leftMargin=Ui.dp(4);
            header.addView(tab,tabLp);
        }
        body.addView(header);
        if(heat){drawHeat(st,now);return;}
        if(daily) {
            LocalDate day=selectedDate==null?WorkPlan.current(st,now):selectedDate;
            new ShiftDay(c,body,day,now,this::showDay,changed::run).render(enter);
            return;
        }
        int anchor=st.journal.cycleDay;
        LocalDate start=period==3?WorkReport.cycle(focus,anchor):period==0?focus.with(DayOfWeek.MONDAY):period==1?focus.withDayOfMonth(1):focus.withDayOfYear(1);
        LocalDate end=period==3?WorkReport.boundary(YearMonth.from(start).plusMonths(1),anchor):period==0?start.plusWeeks(1):period==1?start.plusMonths(1):start.plusYears(1);
        LinearLayout periods=Ui.horizontal(c);
        periods.setGravity(Gravity.CENTER);
        periods.setBackground(Ui.bg(0x557CA9B1,18));
        int pad=Ui.dp(4);periods.setPadding(pad,pad,pad,pad);
        String[] labels={"周","月","年","结算期"};
        for(int i=0;i<labels.length;i++) {
            int k=i;
            TextView v=Ui.tv(c,labels[k],14,period==k?Ui.BRAND:Ui.MUTED,1);
            v.setGravity(Gravity.CENTER);v.setBackground(Ui.bg(period==k?Ui.SURFACE:0x00000000,14));
            v.setOnClickListener(b->{if(period!=k){period=k;focus=LocalDate.now();picked=-1;animateChange=true;refresh();}});
            periods.addView(v,Ui.lp(0,Ui.dp(36),1));
        }
        body.addView(Ui.spacer(c,12));body.addView(periods);
        LinearLayout range=Ui.horizontal(c);range.setGravity(Gravity.CENTER_VERTICAL);
        FrameLayout prev=Ui.iconButton(c,R.drawable.ic_chevron_left,Ui.INK,Ui.SURFACE,38);
        prev.setContentDescription("上一周期");prev.setOnClickListener(v->move(-1));range.addView(prev);
        String text=period==3?WorkReport.span(start,end):start.getYear()+"年"+(period==2?"":period==1?start.getMonthValue()+"月":Fmt.date(start)+" – "+Fmt.date(end.minusDays(1)));
        TextView title=Ui.tv(c,text,period==3?14:16,Ui.INK,1);title.setGravity(Gravity.CENTER);
        title.setOnClickListener(v->{focus=LocalDate.now();picked=-1;animateChange=true;refresh();});range.addView(title,Ui.lp(0,-2,1));
        FrameLayout next=Ui.iconButton(c,R.drawable.ic_chevron_right,Ui.INK,Ui.SURFACE,38);
        next.setContentDescription("下一周期");next.setOnClickListener(v->move(1));range.addView(next);
        body.addView(Ui.spacer(c,14));body.addView(range);
        if(period==3) {
            TextView edit=DayEditor.button((Activity)c,"每月 "+anchor+" 日起算    ·    修改结算周期   ›",false,this::showCycleEditor);
            body.addView(Ui.spacer(c,8));body.addView(edit,Ui.lp(-1,-2));
        }
        WorkReport report=new WorkReport();
        long total=0,away=0,extra=0,planned=0,lunch=0;
        int days=0,duties=0,nights=0,incomplete=0;
        int count=period==1?ShiftSegments.weekIndex(start,end.minusDays(1))+1:period==2?12:(int)java.time.temporal.ChronoUnit.DAYS.between(start,end);
        long[] target=new long[count],logged=new long[count],outside=new long[count];
        boolean[] recorded=new boolean[count];
        for(LocalDate d=start;d.isBefore(end);d=d.plusDays(1)) {
            WorkPlan p=new WorkPlan(st,d);
            int index=period==1?ShiftSegments.weekIndex(start,d):period==2?d.getMonthValue()-1:(int)java.time.temporal.ChronoUnit.DAYS.between(start,d);
            target[index]+=p.planned*60000L;
            planned+=p.planned*60000L;
            Store.AttRecord rec=st.attendanceOf(d);
            if(rec==null || rec.in<=0) continue;
            DailyHours day=new DailyHours(p,rec,st.isDutyDay(d),now);
            if(day.incomplete){incomplete++;continue;}
            days++;
            logged[index]+=day.work;outside[index]+=day.away;recorded[index]=true;
            total+=day.work;away+=day.away;lunch+=day.rest;extra+=day.extra;
            if(day.duty)duties++;
            boolean night=p.shift.isNightShift() || (p.timed && (st.dutyStart(d)<300 || st.dutyStart(d)>=1080));
            if(night)nights++;
            report.add(day,night);
        }
        LinearLayout summary=card();summary.setBackground(Ui.gradient(0xFF0B293A,0xFF135859));
        if(enter)Ui.enter(summary,0);
        summary.addView(Ui.tv(c,(period==1?"月度汇总":"实际工时")+"  ·  含外出，扣午休",13,0xFFDCFCF6,1));
        summary.addView(Ui.spacer(c,5));
        TextView amount=Ui.tv(c,AttendanceStats.durationText(total),30,0xFFFFFFFF,2);
        amount.setSingleLine();
        amount.setAutoSizeTextTypeUniformWithConfiguration(16,30,1,android.util.TypedValue.COMPLEX_UNIT_SP);
        LinearLayout amountLine=Ui.horizontal(c);
        amountLine.addView(amount,Ui.lp(0,Ui.dp(46),10));

        summary.addView(amountLine);
        String pct=planned==0?"—":Math.round(100d*total/planned)+"%";
        summary.addView(Ui.tv(c,"计划 "+AttendanceStats.durationShort(planned)+"   ·   完成 "+pct+"   ·   出勤 "+days+" 天",12,0xFFE0F4F5,1));
        summary.addView(Ui.spacer(c,14));summary.addView(Ui.hairline(c));summary.addView(Ui.spacer(c,10));
        LinearLayout parts=Ui.horizontal(c);long[] totals={Math.max(0,total-away),away,lunch};
        for(int j=0;j<3;j++){
            LinearLayout one=Ui.vertical(c),name=Ui.horizontal(c);name.setGravity(Gravity.CENTER_VERTICAL);
            android.view.View dot=new android.view.View(c);dot.setBackground(Ui.oval(j==0?0xFF689EFF:ShiftDay.colors[j]));
            name.addView(dot,Ui.lp(Ui.dp(8),Ui.dp(8)));name.addView(Ui.tv(c,"  "+ShiftDay.categories[j],12,0xFFC3E5E6,1));one.addView(name);
            TextView value=Ui.number(c,ShiftSegments.duration(totals[j]),20);value.setTextColor(0xFFFFFFFF);
            value.setAutoSizeTextTypeUniformWithConfiguration(11,20,1,1);one.addView(value,Ui.lp(-1,Ui.dp(31)));parts.addView(one,Ui.lp(0,-2,1));
        }
        summary.addView(parts);
        LinearLayout graph=card();
        LinearLayout heading=Ui.horizontal(c);heading.setGravity(Gravity.CENTER_VERTICAL);
        heading.addView(Ui.tv(c,period==2?"每月工时":period==1?"每周工时":"每日工时",16,Ui.INK,2),Ui.lp(0,-2,1));
        heading.addView(Ui.tv(c,"● 计划   ",12,Ui.MUTED,1));
        heading.addView(Ui.tv(c,"● 在岗  ",12,Ui.dark?0xFF80A9FF:DayRingView.BLUE_DARK,1));heading.addView(Ui.tv(c,"● 外出",12,Ui.dark?0xFF9BD8FF:0xFF3185BD,1));graph.addView(heading);
        TextView detail=Ui.tv(c,"",12,Ui.INK_SOFT,1);
        detail.setMinHeight(Ui.dp(42));detail.setGravity(Gravity.CENTER);detail.setPadding(0,Ui.dp(8),0,Ui.dp(8));
        HoursChart bars=new HoursChart(c,start,period,target,logged,outside,recorded,detail,picked,i->picked=i);
        detail.setBackground(Ui.rippleWith(Ui.bg(Ui.SOFT,12)));
        detail.setOnClickListener(v->{
            if(picked<0 || picked>=count) return;
            if(period==2) {
                focus=start.plusMonths(picked);period=1;picked=-1;animateChange=true;refresh();scrollTo(0,0);
            } else if(period==1){
                LocalDate a=start.with(java.time.DayOfWeek.MONDAY).plusWeeks(picked);
                java.util.List<LocalDate> dates=new java.util.ArrayList<>();
                for(int i=0;i<7;i++){LocalDate d=a.plusDays(i);if(!d.isBefore(start)&&d.isBefore(end))dates.add(d);}
                String[] options=new String[dates.size()];for(int i=0;i<options.length;i++){
                    LocalDate d=dates.get(i);Store.AttRecord rec=st.attendanceOf(d);
                    options[i]=Fmt.full(d)+"   "+st.shiftFor(d).name+"   "+(rec==null?"—":DailyHours.expired(rec,now)?"待核对":ShiftSegments.duration(AttendanceStats.workMillis(rec,d,now)));
                }
                new android.app.AlertDialog.Builder(c).setTitle("选择日期").setItems(options,(dialog,i)->showDay(dates.get(i))).show();
            } else showDay(start.plusDays(picked));
        });
        graph.addView(Ui.spacer(c,9));graph.addView(bars,Ui.lp(-1,Ui.dp(130)));
        graph.addView(Ui.spacer(c,10));graph.addView(detail,Ui.lp(-1,-2));
        if(enter)Ui.enter(graph,0);
        if(period==1){
            LinearLayout month=card();month.addView(Ui.tv(c,"出勤日历",17,Ui.INK,2));
            month.addView(Ui.tv(c,"按开班日归档，点日期查看当日明细",12,Ui.MUTED,0));
            new HeatMap(c,st,now,this::showDay).month(month,YearMonth.from(start));
        }
        incomeCard(st,start,end);intensity(report);
        LinearLayout metrics=card(), first=Ui.horizontal(c);
        metric(first,"计入天数",days+" 天");metric(first,"值班日",duties+" 天");metric(first,"夜班日",nights+" 天");
        metrics.addView(first);metrics.addView(Ui.spacer(c,9));metrics.addView(Ui.tv(c,"超出计划  "+AttendanceStats.durationShort(extra),13,Ui.MUTED,1));
        if(period==3 || period==1)addDaily(st,now,start,end);
        LinearLayout note=card();
        note.addView(Ui.tv(c,"统计说明",15,Ui.INK,1));
        note.addView(Ui.spacer(c,6));
        note.addView(Ui.tv(c,"按开班日汇总，跨夜只计一次。超出计划按每天已结束的工时分别计算。",13,Ui.MUTED,0));
        if(incomplete>0) note.addView(Ui.tv(c,incomplete+" 条超过 24 小时未结束的记录未计入",13,Ui.ACCENT,1));
    }
    private void addDaily(Store.State st,long now,LocalDate start,LocalDate end) {
        LinearLayout list=card();
        java.util.List<DailyHours> entries=new java.util.ArrayList<>();
        int reviewCount=0;
        for(LocalDate date=end.minusDays(1);!date.isBefore(start);date=date.minusDays(1)) {
            Store.AttRecord r=st.attendanceOf(date);
            if(r==null || r.in<=0) continue;
            DailyHours day=new DailyHours(new WorkPlan(st,date),r,st.isDutyDay(date),now);
            entries.add(day);
            if(day.review!=null) reviewCount++;
        }
        LinearLayout heading=Ui.horizontal(c);heading.setGravity(Gravity.CENTER_VERTICAL);
        heading.addView(Ui.tv(c,"每日明细",17,Ui.INK,2),Ui.lp(0,-2,1));
        TextView count=Ui.tv(c,"",12,Ui.MUTED,1);
        heading.addView(count);list.addView(heading);
        list.addView(Ui.spacer(c,10));
        if(entries.isEmpty()) {
            list.addView(Ui.tv(c,"这段时间还没有考勤记录。",13,Ui.MUTED,0));
            return;
        }
        LinearLayout filters=Ui.horizontal(c);
        TextView[] tabs=new TextView[DailyHours.Filter.values().length];
        for(DailyHours.Filter f:DailyHours.Filter.values()) {
            TextView tab=Ui.tv(c,f.label,13,Ui.MUTED,1);
            tabs[f.ordinal()]=tab;
            tab.setGravity(Gravity.CENTER);
            tab.setSingleLine();
            tab.setAutoSizeTextTypeUniformWithConfiguration(10,13,1,android.util.TypedValue.COMPLEX_UNIT_SP);
            if(f==DailyHours.Filter.REVIEW && reviewCount>0) tab.setText(f.label+" "+reviewCount);
            tab.setContentDescription("筛选"+tab.getText());
            filters.addView(tab,Ui.lp(0,Ui.dp(36),f==DailyHours.Filter.REVIEW?5:4));
        }
        filters.setPadding(Ui.dp(3),Ui.dp(3),Ui.dp(3),Ui.dp(3));
        filters.setBackground(Ui.bg(Ui.SOFT,16));
        list.addView(filters,Ui.lp(-1,-2));
        LinearLayout rows=Ui.vertical(c);list.addView(rows,Ui.lp(-1,-2));
        Runnable show=()->{
            rows.removeAllViews();
            for(DailyHours.Filter f:DailyHours.Filter.values()) {
                boolean selected=filter==f;
                TextView tab=tabs[f.ordinal()];
                tab.setSelected(selected);
                tab.setTextColor(selected?Ui.SURFACE:Ui.MUTED);
                tab.setBackground(Ui.rippleWith(Ui.bg(selected?Ui.BRAND:0,13)));
            }
            int matches=0;
            for(DailyHours day:entries) {
                if(!day.matches(filter))continue;
                if(matches++>0) rows.addView(Ui.hairline(c));
                addRecord(rows,day,st,now);
            }
            count.setText(matches+" / "+entries.size()+" 天");
            if(matches==0) {
                rows.addView(Ui.spacer(c,16));
                rows.addView(Ui.tv(c,"这段时间没有符合「"+filter.label+"」的记录",13,Ui.MUTED,0));
            }
        };
        for(DailyHours.Filter f:DailyHours.Filter.values()) {
            tabs[f.ordinal()].setOnClickListener(v->{
                if(filter==f)return;
                filter=f;show.run();Ui.enter(rows,0);
            });
        }
        show.run();
    }
    private void addRecord(LinearLayout rows,DailyHours day,Store.State st,long now) {
        LocalDate date=day.date;
        LinearLayout item=Ui.vertical(c);
        item.setPadding(0,Ui.dp(14),0,Ui.dp(13));
        item.setBackground(Ui.rippleWith(Ui.bg(0,14)));
        item.setOnClickListener(v->showDay(date));
        LinearLayout top=Ui.horizontal(c);top.setGravity(Gravity.CENTER_VERTICAL);
        String name=day.plan.shift.name+(day.duty?" · "+st.dutyTitle(date):"");
        String duration=day.incomplete?"待核对":AttendanceStats.durationShort(day.work);
        top.addView(Ui.tv(c,Fmt.full(date),14,Ui.INK,2),Ui.lp(0,-2,1));
        top.addView(Ui.tv(c,duration+"   ›",16,day.incomplete?Ui.ACCENT:Ui.BRAND,2));
        item.addView(top,Ui.lp(-1,-2));
        LinearLayout sub=Ui.horizontal(c);sub.setGravity(Gravity.CENTER_VERTICAL);
        if(st.journal.edits.containsKey(date))name+=" · 已修正";
        sub.addView(Ui.tv(c,name,12,Ui.INK_SOFT,1),Ui.lp(0,-2,1));
        sub.addView(Ui.tv(c,day.range(),12,Ui.MUTED,1));
        item.addView(Ui.spacer(c,3));item.addView(sub,Ui.lp(-1,-2));
        if(!day.incomplete) {
            item.addView(Ui.spacer(c,10));
            item.addView(new DayTimeline(c,day,now),Ui.lp(-1,Ui.dp(29)));
            item.addView(Ui.tv(c,day.breakdown(),12,Ui.MUTED,0));
        }
        if(st.journal.income.containsKey(date)) {
            item.addView(Ui.spacer(c,4));item.addView(Ui.tv(c,"当日收入  "+WorkReport.money(st.journal.amount(date)),13,Ui.BRAND,1));
        }
        String reason=day.review;
        if (day.extra>0) {
            String extra=day.planned>0?"比计划多 "+AttendanceStats.durationShort(day.extra):"计划工时为 0";
            reason=reason==null ? extra : reason+" · "+extra;
        }
        if (reason!=null) {
            item.addView(Ui.spacer(c,5));
            item.addView(Ui.tv(c,reason+(day.incomplete?"，未计入汇总":""),12,Ui.ACCENT,1));
        }
        item.setContentDescription(Fmt.full(date)+" "+name+" "+day.range()+" 工时 "+duration+" "+day.breakdown()
                +(reason==null?"":" "+reason)+"，查看详情");
        rows.addView(item,Ui.lp(-1,-2));
    }
    private void showCycleEditor() {
        Store.State st=Store.get(c);
        Activity a=(Activity)c;
        LinearLayout root=Dialogs.sheetRoot(a,"考勤结算周期","选择每月起算日，统计至下次起算日前一天。短月没有该日时取月末。");
        NumberPicker picker=new NumberPicker(c);
        picker.setMinValue(1);picker.setMaxValue(31);
        String[] datesOfMonth=new String[31];
        for(int i=0;i<31;i++)datesOfMonth[i]="每月 "+(i+1)+" 日";
        picker.setDisplayedValues(datesOfMonth);
        picker.setWrapSelectorWheel(true);picker.setValue(st.journal.cycleDay);
        picker.setDescendantFocusability(NumberPicker.FOCUS_BLOCK_DESCENDANTS);
        root.addView(picker,Ui.lp(-1,Ui.dp(164)));
        TextView dates=Ui.tv(c,"",14,Ui.BRAND,1);dates.setGravity(Gravity.CENTER);
        dates.setBackground(Ui.bg(Ui.BRAND_SOFT,14));root.addView(dates,Ui.lp(-1,Ui.dp(48)));
        Runnable preview=()->{
            int day=picker.getValue();LocalDate first=WorkReport.cycle(LocalDate.now(),day);
            dates.setText(WorkReport.span(first,WorkReport.boundary(YearMonth.from(first).plusMonths(1),day)));
        };
        picker.setOnValueChangedListener((v,old,n)->preview.run());preview.run();
        root.addView(Ui.spacer(c,14));
        android.app.Dialog[] dialog=new android.app.Dialog[1];
        DayEditor.pair(a,root,"取消",()->dialog[0].dismiss(),"保存周期",()->{
            st.journal.cycleDay=picker.getValue();st.save();dialog[0].dismiss();
            period=3;focus=LocalDate.now();picked=-1;refresh();scrollTo(0,0);
        });
        dialog[0]=Dialogs.showSheet(a,root);
    }
    private void incomeCard(Store.State st,LocalDate start,LocalDate end) {
        Journal book=st.journal;
        LinearLayout box=card(),row=Ui.horizontal(c);row.setGravity(Gravity.CENTER_VERTICAL);
        LinearLayout text=Ui.vertical(c);
        long total=book.total(start,end);
        int count=0;
        for(LocalDate date:book.income.keySet())if(!date.isBefore(start)&&date.isBefore(end))count++;
        text.addView(Ui.tv(c,(period==1?"本月收入":period==3?"本期收入":"已记收入")+"   ·   "+count+" 天",12,Ui.MUTED,1));
        text.addView(Ui.tv(c,WorkReport.money(total),22,Ui.BRAND,2));
        row.addView(text,Ui.lp(0,-2,1));
        TextView add=DayEditor.button((Activity)c,"＋ 记收入",false,()->{
            LocalDate today=LocalDate.now();
            LocalDate base=today.isBefore(start)?start:today.isBefore(end)?today:end.minusDays(1);
            DateSheet.open((Activity)c,base,start,end,date->DayEditor.income((Activity)c,date,this::refresh));
        });
        row.addView(add,Ui.lp(Ui.dp(99),-2));box.addView(row);
        if(count==0)return;
        TextView open=Ui.tv(c,incomeExpanded?"收起收入明细  −":"查看收入明细  ＋",13,Ui.BRAND,1);
        open.setGravity(Gravity.CENTER);open.setOnClickListener(v->{incomeExpanded=!incomeExpanded;refresh();});
        box.addView(open,Ui.lp(-1,Ui.dp(38)));
        if(!incomeExpanded)return;
        for(LocalDate d:book.income.keySet()) {
            if(d.isBefore(start)||!d.isBefore(end))continue;
            LinearLayout entry=Ui.horizontal(c);entry.setGravity(Gravity.CENTER_VERTICAL);
            entry.addView(Ui.tv(c,Fmt.date(d)+"   ·   "+book.income.get(d).size()+" 笔",13,Ui.INK,1),Ui.lp(0,-2,1));
            entry.addView(Ui.tv(c,WorkReport.money(book.amount(d))+"   ›",14,Ui.BRAND,1));
            entry.setOnClickListener(v->DayEditor.income((Activity)c,d,this::refresh));
            box.addView(Ui.hairline(c));box.addView(entry,Ui.lp(-1,Ui.dp(44)));
        }
    }
    private void intensity(WorkReport report) {
        LinearLayout panel=card();
        panel.addView(Ui.tv(c,"工作强度",17,Ui.INK,2));
        panel.addView(Ui.spacer(c,10));
        if(report.days==0) {
            panel.addView(Ui.tv(c,"这段时间还没有有效工时。",13,Ui.MUTED,0));return;
        }
        LinearLayout top=Ui.horizontal(c),lower=Ui.horizontal(c);
        metric(top,"最长连续上班",report.streak+" 天");
        metric(top,"连续夜班最多",report.nightStreak+" 天");
        metric(top,"工时 ≥10 小时",report.longDays+" 天");
        metric(lower,"日均工时",AttendanceStats.durationShort(report.total/report.days));
        metric(lower,"单日最长",AttendanceStats.durationShort(report.longest));
        metric(lower,"最短班间休息",report.shortestGap==Long.MAX_VALUE?"—":AttendanceStats.durationShort(report.shortestGap));
        panel.addView(top);panel.addView(Ui.spacer(c,16));panel.addView(lower);panel.addView(Ui.spacer(c,12));
        panel.addView(Ui.hairline(c));
        TextView longest=Ui.tv(c,"最长工作日   "+Fmt.full(report.longestDate)+"    ›",14,Ui.BRAND,1);
        longest.setGravity(Gravity.CENTER_VERTICAL);longest.setOnClickListener(v->Dialogs.showAttendanceDetail((Activity)c,report.longestDate,changed));
        panel.addView(longest,Ui.lp(-1,Ui.dp(40)));
        if(report.gapDate!=null) {
            TextView shortest=Ui.tv(c,"最短休息后的班次   "+Fmt.full(report.gapDate)+"    ›",14,Ui.BRAND,1);
            shortest.setGravity(Gravity.CENTER_VERTICAL);shortest.setOnClickListener(v->Dialogs.showAttendanceDetail((Activity)c,report.gapDate,changed));
            panel.addView(shortest,Ui.lp(-1,Ui.dp(38)));
        }
        if(report.nightStreak>=2)panel.addView(Ui.tv(c,"截至 "+Fmt.date(report.nightEnd)+"，连续 "+report.nightStreak+" 天夜班，注意安排休息。",13,Ui.ACCENT,1));
        if(report.overlaps>0)panel.addView(Ui.tv(c,report.overlaps+" 处记录重叠，已从班间休息计算中排除。",12,Ui.ACCENT,1));
        panel.addView(Ui.tv(c,"仅统计所选时段有工时的开班日。夜班按排班识别，班间休息按相邻两次下班到上班的间隔估算。",12,Ui.MUTED,0));
    }
    private void drawHeat(Store.State st,long now) {
        LinearLayout toolbar=Ui.horizontal(c);toolbar.setGravity(Gravity.CENTER_VERTICAL);
        FrameLayout left=Ui.iconButton(c,R.drawable.ic_chevron_left,Ui.INK,Ui.SURFACE,36);
        left.setContentDescription("上一时段");left.setOnClickListener(v->moveHeat(-1));toolbar.addView(left);
        TextView title=Ui.tv(c,focus.getYear()+"年"+(annual?"":focus.getMonthValue()+"月"),16,Ui.INK,1);
        title.setGravity(Gravity.CENTER);title.setOnClickListener(v->{focus=LocalDate.now();refresh();});toolbar.addView(title,Ui.lp(0,-2,1));
        FrameLayout right=Ui.iconButton(c,R.drawable.ic_chevron_right,Ui.INK,Ui.SURFACE,36);
        right.setContentDescription("下一时段");right.setOnClickListener(v->moveHeat(1));toolbar.addView(right);
        TextView toggle=DayEditor.button((Activity)c,annual?"按月看":"看全年",false,()->{annual=!annual;refresh();});
        LinearLayout.LayoutParams lp=Ui.lp(Ui.dp(80),-2);lp.leftMargin=Ui.dp(10);toolbar.addView(toggle,lp);
        body.addView(Ui.spacer(c,12));body.addView(toolbar);
        if(!annual){
            LinearLayout rhythm=card();rhythm.addView(Ui.tv(c,"轮班节律  ·  7 × 24 小时",17,Ui.INK,2));
            rhythm.addView(Ui.tv(c,"按本月排班叠加，颜色越深排班越多。跨夜部分计入次日。",12,Ui.MUTED,0));
            new Rhythm(c,YearMonth.from(focus),st).attach(rhythm);return;
        }
        LinearLayout map=card();map.addView(Ui.tv(c,"实际工时 · 小时",16,Ui.INK,2));
        map.addView(Ui.spacer(c,4));map.addView(Ui.tv(c,annual?"颜色越深，工时越长。点月份查看每天的记录。":"点日期看详情。颜色越深，工时越长。灰色表示无有效工时。",12,Ui.MUTED,0));
        map.addView(Ui.spacer(c,12));
        HeatMap graph=new HeatMap(c,st,now,this::showDay);
        graph.year(map,focus.getYear(),m->{focus=m.atDay(1);annual=false;heat=false;period=1;picked=-1;refresh();scrollTo(0,0);});
    }
    private void moveHeat(int by) {
        focus=annual?focus.plusYears(by):focus.plusMonths(by);refresh();scrollTo(0,0);
    }
}
