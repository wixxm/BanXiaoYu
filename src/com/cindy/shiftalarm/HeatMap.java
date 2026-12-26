package com.cindy.shiftalarm;

import android.app.Activity;
import android.content.Context;
import android.graphics.*;
import android.view.Gravity;
import android.view.View;
import android.widget.*;
import java.time.*;
import java.util.function.Consumer;

/** Month cells open a day. The annual overview uses one touch target per month. */
final class HeatMap {
    static final int[] COLORS={0xFFE4ECEF,0xFFB6EADB,0xFF72D2BD,0xFF168E82,0xFF066356,0xFF073B4B};
    static final String[] BUCKETS={"无","<4","4+","8+","10+","12+"};
    static final String[] WEEK={"一","二","三","四","五","六","日"};
    private final Context c;
    private final Store.State st;
    private final long now;
    private final Dialogs.OnChanged changed;
    HeatMap(Context c,Store.State st,long now,Dialogs.OnChanged changed) {
        this.c=c;this.st=st;this.now=now;this.changed=changed;
    }
    private long hours(LocalDate date) {
        Store.AttRecord rec=st.attendanceOf(date);
        if(rec==null || DailyHours.expired(rec,now))return 0;
        return AttendanceStats.minutePrecision(AttendanceStats.workMillis(rec,date,now));
    }
    private TextView centered(String text,float size,int color,int weight) {
        TextView t=Ui.tv(c,text,size,color,weight);t.setGravity(Gravity.CENTER);return t;
    }
    private void legend(LinearLayout parent) {
        LinearLayout line=Ui.horizontal(c);
        for(int i=0;i<COLORS.length;i++) {
            LinearLayout cell=Ui.vertical(c);cell.setGravity(Gravity.CENTER);
            View square=new View(c);square.setBackground(Ui.bg(COLORS[i],4));
            LinearLayout.LayoutParams lp=Ui.lp(-1,Ui.dp(8));lp.setMargins(Ui.dp(2),0,Ui.dp(2),Ui.dp(5));
            cell.addView(square,lp);cell.addView(centered(BUCKETS[i],11,Ui.MUTED,1));line.addView(cell,Ui.lp(0,-2,1));
        }
        parent.addView(Ui.spacer(c,14));parent.addView(line);
    }
    void month(LinearLayout parent,YearMonth m) {
        LinearLayout head=Ui.horizontal(c);
        for(String label:WEEK){
            TextView title=Ui.tv(c,label,12,Ui.MUTED,1);title.setGravity(Gravity.CENTER);head.addView(title,Ui.lp(0,Ui.dp(28),1));
        }
        parent.addView(head);
        int offset=m.atDay(1).getDayOfWeek().getValue()-1;
        for(int row=0;row<(offset+m.lengthOfMonth()+6)/7;row++) {
            LinearLayout line=Ui.horizontal(c);
            for(int col=0;col<7;col++) {
                int n=1+row*7+col-offset;
                LinearLayout.LayoutParams lp=Ui.lp(0,Ui.dp(50),1);
                int pad=Ui.dp(2);lp.setMargins(pad,pad,pad,pad);
                if(n<1 || n>m.lengthOfMonth()){line.addView(new View(c),lp);continue;}
                LocalDate date=m.atDay(n);
                long work=hours(date);int level=WorkReport.heat(work);
                int color=level>=3?Ui.SURFACE:Ui.INK;
                LinearLayout cell=Ui.vertical(c);cell.setGravity(Gravity.CENTER);
                boolean today=date.equals(WorkPlan.date(now));
                cell.setBackground(Ui.rippleWith(today?Ui.strokeBg(COLORS[level],12,level>=3?0xFFFFD588:Ui.BRAND,2):Ui.bg(COLORS[level],12)));
                cell.addView(centered(String.valueOf(n),14,color,2));
                if(work>0) {
                    long min=work/60000L;
                    TextView value=centered(String.format(java.util.Locale.US,"%d:%02d",min/60,min%60),10,color,1);
                    cell.addView(value);
                }
                cell.setContentDescription(Fmt.date(date)+(work>0?" 工时 "+AttendanceStats.durationText(work):" 暂无有效工时"));
                cell.setOnClickListener(v->Dialogs.showAttendanceDetail((Activity)c,date,changed));line.addView(cell,lp);
            }
            parent.addView(line);
        }
        legend(parent);
    }
    void year(LinearLayout parent,int year,Consumer<YearMonth> open) {
        for(int row=0;row<4;row++) {
            LinearLayout line=Ui.horizontal(c);
            for(int col=0;col<3;col++) {
                YearMonth m=YearMonth.of(year,1+row*3+col);
                LinearLayout cell=Ui.vertical(c);cell.setGravity(Gravity.CENTER_HORIZONTAL);
                cell.setBackground(Ui.rippleClear());
                cell.addView(centered(m.getMonthValue()+" 月",13,Ui.INK,1));
                int[] levels=new int[42];long sum=0;
                int offset=m.atDay(1).getDayOfWeek().getValue()-1;
                java.util.Arrays.fill(levels,-1);
                for(int n=1;n<=m.lengthOfMonth();n++) {
                    long ms=hours(m.atDay(n));sum+=ms;levels[offset+n-1]=WorkReport.heat(ms);
                }
                cell.addView(new Mini(c,levels),Ui.lp(-1,Ui.dp(87)));
                cell.addView(centered(sum==0?"—":AttendanceStats.durationShort(sum),11,Ui.BRAND,1));
                cell.setContentDescription(m.getMonthValue()+"月 "+AttendanceStats.durationText(sum));
                cell.setOnClickListener(v->open.accept(m));line.addView(cell,Ui.lp(0,-2,1));
            }
            parent.addView(line);parent.addView(Ui.spacer(c,10));
        }
        legend(parent);
    }
    static final class Mini extends View {
        final int[] levels;final Paint p=new Paint(Paint.ANTI_ALIAS_FLAG);
        Mini(Context c,int[] levels) {super(c);this.levels=levels;}
        @Override protected void onDraw(Canvas canvas) {
            float step=Math.min(getWidth()/8f,getHeight()/6.5f);
            for(int i=0;i<levels.length;i++) {
                if(levels[i]<0)continue;
                p.setColor(COLORS[levels[i]]);
                float x=(getWidth()-step*7)/2+(i%7)*step,y=(getHeight()-step*6)/2+(i/7)*step;
                canvas.drawRoundRect(x,y,x+step*.82f,y+step*.82f,step*.2f,step*.2f,p);
            }
        }
    }
}
