package com.cindy.shiftalarm;

import android.animation.ValueAnimator;
import android.app.*;
import android.content.Context;
import android.graphics.*;
import android.view.*;
import android.widget.*;
import java.time.*;
import java.util.List;
import java.util.function.Consumer;
import static com.cindy.shiftalarm.Ui.*;

/** Daily detail is read from the same corrected record as the monthly report. */
final class ShiftDay {
    static final int[] colors={DayRingView.BLUE_DARK,DayRingView.BLUE_LIGHT,Lunch.COLOR,DayRingView.GRAY_TRACK};
    static final String[] categories={"在岗","外出","午休","未计时"};
    private final Activity a;
    private final LocalDate date;
    private final Consumer<LocalDate> choose;
    private final Runnable refresh;
    private final LinearLayout body;
    private final long now;
    ShiftDay(Context c,LinearLayout body,LocalDate date,long now,Consumer<LocalDate> choose,Runnable refresh){
        this.a=(Activity)c;this.body=body;this.date=date;this.now=now;this.choose=choose;this.refresh=refresh;
    }
    private LinearLayout box(){
        LinearLayout box=card(a);box.setPadding(dp(16),dp(13),dp(16),dp(13));
        body.addView(spacer(a,12));body.addView(box,lp(-1,-2));return box;
    }
    private LinearLayout row(LinearLayout parent,int height){
        LinearLayout r=horizontal(a);r.setGravity(Gravity.CENTER_VERTICAL);r.setMinimumHeight(dp(height));parent.addView(r,lp(-1,-2));return r;
    }
    private void datePicker(){
        DateSheet.open(a,date,null,null,choose);
    }
    private void dateBar(LinearLayout parent){
        LinearLayout line=row(parent,38);
        View prev=iconButton(a,R.drawable.ic_chevron_left,INK,SOFT,36);prev.setContentDescription("前一天");
        prev.setOnClickListener(v->choose.accept(date.minusDays(1)));line.addView(prev);
        TextView title=tv(a,(date.getYear()==LocalDate.now().getYear()?"":date.getYear()+"年")+Fmt.full(date),16,INK,2);
        title.setGravity(Gravity.CENTER);title.setSingleLine();title.setAutoSizeTextTypeUniformWithConfiguration(11,16,1,1);
        title.setBackground(rippleWith(bg(0,22)));
        title.setContentDescription(Fmt.full(date)+"，点按选择日期");
        title.setOnClickListener(v->datePicker());line.addView(title,lp(0,dp(44),1));
        View next=iconButton(a,R.drawable.ic_chevron_right,INK,SOFT,36);next.setContentDescription("后一天");
        next.setOnClickListener(v->choose.accept(date.plusDays(1)));line.addView(next);
        parent.addView(spacer(a,8));parent.addView(hairline(a));
    }
    private TextView tag(String text,int fg,int bg){
        TextView t=tv(a,text,12,fg,1);t.setBackground(Ui.bg(bg,10));t.setPadding(dp(9),dp(4),dp(9),dp(4));return t;
    }
    private void dot(LinearLayout line,int kind){
        View mark=new View(a);mark.setBackground(oval(colors[kind]));line.addView(mark,lp(dp(9),dp(9)));line.addView(new View(a),lp(dp(7),1));
    }
    private void event(LinearLayout box,long at,String title,int kind,String amount){
        LinearLayout line=row(box,35);dot(line,kind);
        TextView clock=tv(a,AttendanceStats.time(date,at),13,INK,2);
        clock.setSingleLine();clock.setAutoSizeTextTypeUniformWithConfiguration(9,14,1,1);
        line.addView(clock,lp(dp(WorkPlan.date(at).equals(date)?52:75),dp(32)));
        line.addView(tv(a,title,13,INK_SOFT,0),lp(0,-2,1));
        if(!amount.isEmpty())line.addView(tag(amount,kind==3?BRAND:readable(colors[kind]),(colors[kind]&0xFFFFFF)|0x21000000));
    }
    void render(boolean animate){
        Store.State st=Store.get(a);Store.AttRecord r=st.attendanceOf(date);WorkPlan p=new WorkPlan(st,date);
        boolean today=date.equals(LocalDate.now()),has=r!=null&&r.in>0,edited=st.journal.edits.containsKey(date);
        boolean expired=has && DailyHours.expired(r,now),trip=has&&SmartChecks.trip(a,st,date,r,now);
        boolean current=has && r.out==0 && !expired;
        LinearLayout panel=box();dateBar(panel);
        LinearLayout line=row(panel,50);
        String shift=p.dutyFirst?st.dutyTitle(date):p.shift.name;
        int tint=p.dutyFirst?st.dutyTint(date):p.shift.color;
        TextView name=tag(shift,readable(tint),0x28000000|(tint&0xffffff));name.setMaxWidth(dp(100));line.addView(name);
        String range=p.work?Shift.hhmm(p.start)+" – "+(p.end>=1440?"次日 ":"")+Shift.hhmm(p.end):"无工作安排";
        TextView time=tv(a,range,13,INK_SOFT,1);time.setPadding(dp(7),0,dp(3),0);line.addView(time,lp(0,-2,1));
        String state=!has?"暂无记录":expired?"待核对":r.paused(now)?"午休中":r.waiting()?"未返岗":trip?"外出中":current?"计时中":"已结束";
        line.addView(tv(a,"● "+state,12,BRAND,1));
        List<ShiftSegments.Part> spans=ShiftSegments.of(r,date,now);
        if(has&&!expired){
            DailyHours h=new DailyHours(p,r,st.isDutyDay(date),now);
            LinearLayout chart=row(panel,138);FrameLayout left=new FrameLayout(a);
            long until=Math.max(p.work?p.to:r.in,current?now:r.end());
            if(!spans.isEmpty())until=Math.max(until,spans.get(spans.size()-1).end);
            Dial dial=new Dial(a,spans,r.in,until,animate);left.addView(dial,new FrameLayout.LayoutParams(-1,-1));
            LinearLayout face=vertical(a);face.setGravity(Gravity.CENTER);
            TextView label=tv(a,today?"今日工时":"当日工时",11,MUTED,1);label.setGravity(Gravity.CENTER);face.addView(label,lp(-1,-2));
            TextView work=number(a,ShiftSegments.duration(h.work),29);work.setGravity(Gravity.CENTER);work.setAutoSizeTextTypeUniformWithConfiguration(14,29,1,1);
            face.addView(work,lp(-1,dp(36)));
            TextView hint=tv(a,"含外出 · 扣午休",10,MUTED,0);hint.setGravity(Gravity.CENTER);face.addView(hint,lp(-1,-2));
            face.setPadding(dp(16),0,dp(16),0);
            left.addView(face,new FrameLayout.LayoutParams(-1,-2,Gravity.CENTER));chart.addView(left,lp(0,dp(142),1));
            LinearLayout values=vertical(a);values.setPadding(dp(16),0,0,0);chart.addView(values,lp(0,-2,1));
            long[] totals={Math.max(0,h.work-h.away),h.away,h.rest};
            for(int i=0;i<3;i++){
                if(i!=0)values.addView(hairline(a));LinearLayout seg=row(values,42);
                seg.addView(new HoursLegend(a,i),lp(dp(15),dp(15)));seg.addView(new View(a),lp(dp(6),1));
                seg.addView(tv(a,categories[i],13,MUTED,1),lp(0,-2,1));
                TextView duration=number(a,ShiftSegments.duration(totals[i]),18);duration.setGravity(Gravity.END|Gravity.CENTER_VERTICAL);
                duration.setAutoSizeTextTypeUniformWithConfiguration(12,18,1,1);seg.addView(duration,lp(dp(57),dp(35)));
            }
            panel.addView(spacer(a,9));panel.addView(hairline(a));panel.addView(spacer(a,8));
            LinearLayout foot=row(panel,24);foot.addView(tv(a,"到岗  "+AttendanceStats.time(date,r.in),13,INK,1),lp(0,-2,1));
            String tail=trip?"外出  "+Fmt.hm(r.out):current||r.waiting()?p.work?(now>p.to?"计划下班  ":"预计下班  ")+AttendanceStats.time(date,p.to):"未记录下班":"下班  "+AttendanceStats.time(date,r.end());
            foot.addView(tv(a,tail,13,INK,1));
            if(trip)panel.addView(tv(a,"本次外出尚未结算，确认返回后计入外勤。",12,MUTED,0));
        }else{
            TextView empty=tv(a,expired?"超过 24 小时未下班，请核对考勤":date.isAfter(LocalDate.now())?"还未到这一天":p.work?"当天还没有到岗记录":"休息日 · 暂无考勤",15,MUTED,1);
            empty.setGravity(Gravity.CENTER);panel.addView(empty,lp(-1,dp(76)));
        }
        LinearLayout history=box(),header=row(history,40);
        header.addView(tv(a,"进出时间线",17,INK,2),lp(0,-2,1));
        if(!date.isAfter(LocalDate.now())){
            TextView fix=tag(edited?"管理修正  ›":has?"修正考勤  ›":"补录考勤  ›",BRAND,BRAND_SOFT);
            fix.setOnClickListener(v->DayEditor.attendance(a,date,refresh));header.addView(fix);
        }
        if(has&&!expired){
            int prev=-1;
            for(ShiftSegments.Part part:spans){
                int k=part.kind;
                String title=k==1?"外出":k==2?"开始午休":prev==-1?"到达公司":prev==2?"午休返岗":"返回公司";
                event(history,part.start,title,k,categories[k]+"  "+ShiftSegments.duration(part.end-part.start));prev=k;
            }
            if(spans.isEmpty())event(history,r.in,"到达公司",0,"");
            if(!r.waiting() && r.out>0)event(history,r.end(),trip?"外出中":r.fieldEnd>0?"外勤结束":"最后离开",trip?1:3,"");
            else if(r.waiting()&&!r.paused(now))event(history,r.homeAt,"午休未返岗",2,"");
            else event(history,now,r.paused(now)?"午休中":"现在 · 计时中",3,p.to>now?"距下班 "+ShiftSegments.duration(p.to-now):"");
            String note=st.journal.notes.get(date);if(note!=null&&!note.isEmpty())history.addView(tv(a,note,13,MUTED,0));
            TextView details=tv(a,"查看考勤详情与地点  ›",12,BRAND,1);details.setGravity(Gravity.CENTER_VERTICAL);details.setOnClickListener(v->Dialogs.showAttendanceDetail(a,date,refresh::run));history.addView(details,lp(-1,dp(37)));
        }else history.addView(tv(a,"暂无有效的进出记录",13,MUTED,0));
        history.addView(spacer(a,8));history.addView(hairline(a));
        LinearLayout income=row(history,45);income.addView(tv(a,today?"今日收入":"当日收入",14,INK,1),lp(0,-2,1));
        income.addView(tv(a,WorkReport.money(st.journal.amount(date))+"  ›",16,BRAND,2));income.setOnClickListener(v->DayEditor.income(a,date,refresh));
    }
    private static final class Dial extends View {
        private final Paint pen=new Paint(Paint.ANTI_ALIAS_FLAG);
        private final RectF bounds=new RectF();private final List<ShiftSegments.Part> parts;
        private final long start,span;private float progress=1;private ValueAnimator animator;
        Dial(Context c,List<ShiftSegments.Part> parts,long start,long end,boolean animate){
            super(c);this.parts=parts;this.start=start;span=Math.max(1,end-start);
            pen.setStyle(Paint.Style.STROKE);pen.setStrokeWidth(dp(12));
            if(animate&&motion()){animator=ValueAnimator.ofFloat(0,1);animator.setDuration(600);animator.setInterpolator(EASE);
                animator.addUpdateListener(v->{progress=(float)v.getAnimatedValue();invalidate();});animator.start();}
        }
        @Override protected void onDetachedFromWindow(){if(animator!=null)animator.cancel();super.onDetachedFromWindow();}
        @Override protected void onDraw(Canvas canvas){
            float cx=getWidth()/2f,cy=getHeight()/2f,r=Math.min(cx,cy)-dp(7);
            if(r<=0)return;bounds.set(cx-r,cy-r,cx+r,cy+r);
            pen.setColor(dark?0xFF49637F:colors[3]);canvas.drawOval(bounds,pen);
            for(ShiftSegments.Part s:parts){float a=(s.start-start)*360f/span,b=(s.end-start)*360f/span;
                pen.setColor(colors[s.kind]);canvas.drawArc(bounds,a*progress-90,(b-a)*progress,false,pen);}
        }
    }
}
