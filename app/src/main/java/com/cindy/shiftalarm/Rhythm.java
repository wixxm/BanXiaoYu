package com.cindy.shiftalarm;

import android.app.*;
import android.content.Context;
import android.graphics.*;
import android.view.*;
import android.widget.*;
import java.time.*;
import java.util.*;

/** Calendar-day heat map. Overlaps count once, including overnight duties. */
final class Rhythm extends View {
    private final int[][] day=new int[7][24],night=new int[7][24];
    private final int[] sum=new int[7];
    private final YearMonth month;
    private final Store.State st;
    private final Paint p=new Paint(Paint.ANTI_ALIAS_FLAG);
    private final String[] labels={"周一","周二","周三","周四","周五","周六","周日"};
    private int busiest,peak=1,selected=-1;
    private TextView caption;
    private final int amber=0xFFF4AC37,purple=0xFF8E77EF;
    Rhythm(Context c,YearMonth month,Store.State st){
        super(c);this.st=st;this.month=month;
        byte[] minutes=new byte[1440];
        for(int i=1;i<=month.lengthOfMonth();i++){
            Arrays.fill(minutes,(byte)0);LocalDate date=month.atDay(i);int w=date.getDayOfWeek().getValue()-1;
            for(int offset=-1;offset<=0;offset++){
                LocalDate d=date.plusDays(offset);Shift s=st.shiftFor(d);int base=offset*1440;
                if(s.work)ShiftSegments.paintDay(minutes,base+s.startMin,base+s.endMin,s.isNightShift());
                int from=st.dutyStart(d);if(from>=0)ShiftSegments.paintDay(minutes,base+from,base+st.dutyEnd(d),from<300||from>=1080);
            }
            for(int j=0;j<1440;j++)if(minutes[j]!=0){
                (minutes[j]==1?day:night)[w][j/60]++;sum[w]++;peak=Math.max(peak,day[w][j/60]+night[w][j/60]);
            }
        }
        for(int i=1;i<7;i++)if(sum[i]>sum[busiest])busiest=i;
        setClickable(true);setFocusable(true);setContentDescription("轮班节律，点星期查看本月对应日期");
    }
    void attach(LinearLayout box){
        Context c=getContext();box.addView(Ui.spacer(c,12));box.addView(this,Ui.lp(-1,Ui.dp(196)));
        LinearLayout key=Ui.horizontal(c);key.setGravity(Gravity.CENTER_VERTICAL);
        for(int i=0;i<2;i++){
            View v=new View(c);v.setBackground(Ui.bg(i==0?amber:purple,3));key.addView(v,Ui.lp(Ui.dp(10),Ui.dp(10)));
            key.addView(Ui.tv(c,i==0?"  日间班次    ":"  夜班",12,Ui.MUTED,1));
        }
        TextView hour=Ui.tv(c,"每格 1 小时",11,Ui.MUTED,0);hour.setGravity(Gravity.END);key.addView(hour,Ui.lp(0,-2,1));box.addView(key);
        caption=DayEditor.button((Activity)c,"",false,this::open);box.addView(Ui.spacer(c,16));box.addView(caption,Ui.lp(-1,-2));select(busiest);
    }
    private void select(int i){selected=i;caption.setText(labels[i]+" 本月累计排班  "+AttendanceStats.durationShort(sum[i]*60000L)+"    ›");invalidate();}
    private void open(){
        Activity a=(Activity)getContext();ArrayList<LocalDate> dates=new ArrayList<>();ArrayList<String> rows=new ArrayList<>();
        for(int i=1;i<=month.lengthOfMonth();i++){
            LocalDate d=month.atDay(i);if(d.getDayOfWeek().getValue()!=selected+1)continue;
            Shift s=st.shiftFor(d);WorkPlan last=new WorkPlan(st,d.minusDays(1));
            dates.add(d);rows.add(Fmt.date(d)+"  "+s.name+"  "+s.rangeText()+(st.isDutyDay(d)?"  ·  "+st.dutyTitle(d):"")+(last.end>1440?"\n含前日跨夜至 "+Shift.hhmm(last.end):""));
        }
        new AlertDialog.Builder(a).setTitle(labels[selected]+"的排班").setItems(rows.toArray(new String[0]),(d,n)->Dialogs.showDaySchedule(a,dates.get(n),((MainActivity)a)::onDataChanged)).show();
    }
    @Override public boolean onTouchEvent(MotionEvent e){if(e.getAction()==MotionEvent.ACTION_UP){select(Math.min(6,Math.max(0,(int)(e.getY()/Ui.dp(24)))));performClick();}return true;}
    @Override public boolean performClick(){super.performClick();open();return true;}
    @Override protected void onDraw(Canvas canvas){
        float left=Ui.dp(30),step=(getWidth()-left)/24f,h=Ui.dp(24),gap=Ui.dp(1);
        p.setTextSize(Ui.dp(10));p.setTypeface(Ui.tf(1));p.setTextAlign(Paint.Align.LEFT);
        for(int i=0;i<7;i++){
            p.setColor(i==selected?Ui.BRAND:Ui.MUTED);canvas.drawText(labels[i],0,h*(i+.64f),p);
            for(int j=0;j<24;j++){
                int n=day[i][j]+night[i][j];float x=left+j*step;
                p.setColor(n==0?Ui.HAIR:night[i][j]>day[i][j]?purple:amber);
                if(n!=0)p.setAlpha(76+179*n/peak);
                canvas.drawRoundRect(x+gap,h*i+Ui.dp(3),x+step-gap,h*(i+1)-Ui.dp(3),Ui.dp(3),Ui.dp(3),p);
            }
        }
        p.setColor(Ui.MUTED);for(int j=0;j<=24;j+=6){p.setTextAlign(j==24?Paint.Align.RIGHT:j==0?Paint.Align.LEFT:Paint.Align.CENTER);canvas.drawText((j<10?"0":"")+j,left+j*step,h*7+Ui.dp(16),p);}
    }
}
