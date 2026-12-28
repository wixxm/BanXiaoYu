package com.cindy.shiftalarm;

import android.content.Context;
import android.graphics.*;
import android.view.MotionEvent;
import android.view.View;
import android.widget.TextView;
import java.time.LocalDate;
import java.util.function.IntConsumer;

/** One bar per day, aggregated by month on the annual view. Missing punches stay blank. */
final class HoursChart extends View {
    private final long[] planned,actual,outside;
    private final boolean[] hasRecord;
    private final Paint paint=new Paint(Paint.ANTI_ALIAS_FLAG);
    private final LocalDate start;
    private final int period;
    private final TextView detail;
    private final IntConsumer onPick;
    private float peak,downX,downY;
    private int selected;
    private boolean dragging,byTouch;
    HoursChart(Context c,LocalDate start,int period,long[] planned,long[] actual,long[] outside,boolean[] recorded,
               TextView detail,int previous,IntConsumer onPick) {
        super(c);this.start=start;this.period=period;this.planned=planned;this.actual=actual;this.outside=outside;
        hasRecord=recorded;this.detail=detail;this.onPick=onPick;
        int last=-1;
        for(int i=0;i<planned.length;i++) {
            peak=Math.max(peak,Math.max(planned[i],actual[i]));
            if(recorded[i])last=i;
        }
        int unit=period==2?40:4;
        peak=(float)(Math.max(1,Math.ceil(peak/(3600000.0*unit)))*3600000*unit);
        setFocusable(true);setClickable(true);
        select(previous>=0 && previous<planned.length?previous:Math.max(0,last));
    }
    private void select(int i) {
        selected=i;
        String date=period==1?"第 "+(i+1)+" 周":period==2?(i+1)+"月":Fmt.date(start.plusDays(i));
        String label=date+"    计划 "+AttendanceStats.durationShort(planned[i])+"    实际 "
                +(hasRecord[i]?AttendanceStats.durationShort(actual[i]):"暂无记录");
        detail.setText(label+"   ›");setContentDescription(label+"，点按查看其他日期");
        onPick.accept(i);invalidate();
    }
    private int at(float x) {
        int pad=Ui.dp(31);
        return Math.max(0,Math.min(planned.length-1,(int)((x-pad)*planned.length/(getWidth()-pad))));
    }
    @Override public boolean onTouchEvent(MotionEvent e) {
        switch(e.getActionMasked()) {
            case MotionEvent.ACTION_DOWN:downX=e.getX();downY=e.getY();dragging=false;break;
            case MotionEvent.ACTION_MOVE:
                if(!dragging && Math.abs(e.getX()-downX)>Ui.dp(8) && Math.abs(e.getX()-downX)>Math.abs(e.getY()-downY)) {
                    dragging=true;getParent().requestDisallowInterceptTouchEvent(true);
                }
                if(dragging)select(at(e.getX()));break;
            case MotionEvent.ACTION_UP:
                select(at(e.getX()));byTouch=true;performClick();byTouch=false;break;
            case MotionEvent.ACTION_CANCEL:dragging=false;break;
        }
        return true;
    }
    @Override public boolean performClick(){if(!byTouch)select((selected+1)%planned.length);super.performClick();return true;}
    @Override protected void onDraw(Canvas canvas) {
        float left=Ui.dp(31),bottom=getHeight()-Ui.dp(22),h=bottom-Ui.dp(10);
        int n=planned.length;
        float step=(getWidth()-left)/n;
        float width=Math.min(Ui.dp(30),step*.56f);
        paint.setTypeface(Ui.tf(1));paint.setTextSize(Ui.dp(10));paint.setTextAlign(Paint.Align.LEFT);
        for(int i=0;i<3;i++) {
            float y=bottom-i*h/2;
            paint.setColor(Ui.MUTED);
            canvas.drawText(Math.round(peak*i/7200000f)+"h",0,y+Ui.dp(3),paint);
            paint.setColor(0x247695A2);paint.setStrokeWidth(1);canvas.drawLine(left,y,getWidth(),y,paint);
        }
        paint.setTextAlign(Paint.Align.CENTER);
        for(int i=0;i<n;i++) {
            float x=left+(i+.5f)*step;
            if(i==selected) {
                paint.setColor(0x2031AB99);
                canvas.drawRoundRect(x-step*.49f,bottom-h-Ui.dp(5),x+step*.49f,bottom+Ui.dp(2),width,width,paint);
            }
            paint.setColor(0xFFCAE0E7);bar(canvas,x,bottom,width,planned[i]*h/peak);
            if(hasRecord[i]) {
                paint.setColor(DayRingView.BLUE_LIGHT);
                bar(canvas,x,bottom,width,actual[i]*h/peak);paint.setColor(DayRingView.BLUE_DARK);bar(canvas,x,bottom,width,(actual[i]-outside[i])*h/peak);
            }
            if(i==selected){paint.setColor(Ui.BRAND);canvas.drawCircle(x,bottom-h,Ui.dp(2),paint);}
            if(period==3 && i!=0 && (i+1)%5!=0)continue;
            String label=period==1?"第"+(i+1)+"周":period==0?Fmt.week(start.plusDays(i)):Integer.toString(period==3?start.plusDays(i).getDayOfMonth():i+1);
            paint.setColor(i==selected?Ui.BRAND:Ui.MUTED);canvas.drawText(label,x,bottom+Ui.dp(16),paint);
        }
    }
    private void bar(Canvas c,float x,float bottom,float w,float h) {
        if(h>0)c.drawRoundRect(x-w/2,bottom-Math.max(Ui.dp(2),h),x+w/2,bottom,w*.28f,w*.28f,paint);
    }
}
