package com.cindy.shiftalarm;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;
import android.view.View;
import java.util.List;

/** Clock positions match the 24-hour calendar ring, including overnight segments. */
final class DayTimeline extends View {
    private final Paint pen=new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Path clip=new Path();
    private final List<float[]> presence,away,lunch;
    private static final String[] LABELS={"00","06","12","18","24"};
    DayTimeline(Context context,DailyHours day,long now) {
        super(context);
        presence=AttendanceStats.presenceMinutes(day.record,day.date,now);
        away=AttendanceStats.awayMinutes(day.record,day.date,now);
        lunch=AttendanceStats.lunchMinutes(day.record,day.date,now);
        setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO);
        pen.setTypeface(Ui.tf(1));pen.setTextSize(Ui.dp(10));
    }
    private void segments(Canvas canvas,List<float[]> segments,int color,float h) {
        pen.setColor(color);
        for(float[] span:segments) {
            float left=getWidth()*span[0]/1440f;
            float right=getWidth()*span[1]/1440f;
            canvas.drawRect(left,0,Math.max(left+1,right),h,pen);
        }
    }
    @Override protected void onDraw(Canvas canvas) {
        float width=getWidth(), h=Ui.dp(9);
        int save=canvas.save();
        clip.reset();clip.addRoundRect(0,0,width,h,h/2,h/2,Path.Direction.CW);
        canvas.clipPath(clip);
        canvas.drawColor(DayRingView.GRAY_TRACK);
        segments(canvas,presence,DayRingView.BLUE_DARK,h);
        segments(canvas,away,DayRingView.BLUE_LIGHT,h);
        segments(canvas,lunch,Lunch.COLOR,h);
        pen.setColor(0xA0FFFFFF);pen.setStrokeWidth(Ui.dp(1));
        for(int i=1;i<4;i++)canvas.drawLine(width*i/4,0,width*i/4,h,pen);
        canvas.restoreToCount(save);
        pen.setColor(Ui.MUTED);
        for(int i=0;i<5;i++) {
            pen.setTextAlign(i==0?Paint.Align.LEFT:i==4?Paint.Align.RIGHT:Paint.Align.CENTER);
            canvas.drawText(LABELS[i],width*i/4,h+Ui.dp(14),pen);
        }
    }
}
