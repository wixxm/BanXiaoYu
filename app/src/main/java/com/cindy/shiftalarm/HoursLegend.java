package com.cindy.shiftalarm;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.view.Gravity;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.TextView;
import static com.cindy.shiftalarm.Ui.*;

/** Full circular keys identify categories without implying any duration. */
final class HoursLegend extends View {
    private final int kind;
    private final Paint pen=new Paint(Paint.ANTI_ALIAS_FLAG);

    HoursLegend(Context c,int kind){
        super(c);this.kind=kind;
        pen.setStyle(Paint.Style.STROKE);pen.setStrokeCap(Paint.Cap.ROUND);
        setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO);
    }
    @Override protected void onDraw(Canvas canvas){
        float x=getWidth()/2f,y=getHeight()/2f,r=Math.min(x,y);
        int color=kind==3?(dark?0xFF71859D:0xFFB8C9D7):ShiftDay.colors[kind];
        pen.setStyle(Paint.Style.FILL);pen.setColor(color);pen.setAlpha(dark?53:36);
        canvas.drawCircle(x,y,r,pen);
        pen.setStyle(Paint.Style.STROKE);pen.setStrokeWidth(r*.37f);pen.setColor(color);
        canvas.drawCircle(x,y,r*.59f,pen);
    }
    static LinearLayout strip(Context c){
        LinearLayout bar=horizontal(c);
        bar.setGravity(Gravity.CENTER_VERTICAL);
        bar.setBackground(bg(dark?0x19C0E0FD:0x96FFFFFF,15));
        bar.setPadding(dp(3),dp(7),dp(3),dp(7));
        for(int i=0;i<4;i++){
            LinearLayout item=horizontal(c);item.setGravity(Gravity.CENTER);
            item.addView(new HoursLegend(c,i),lp(dp(18),dp(18)));
            TextView label=tv(c,ShiftDay.categories[i],12,INK_SOFT,1);
            label.setPadding(dp(4),0,0,0);label.setSingleLine();
            label.setAutoSizeTextTypeUniformWithConfiguration(9,12,1,android.util.TypedValue.COMPLEX_UNIT_SP);
            item.addView(label,lp(-2,dp(24)));
            bar.addView(item,lp(0,-2,i==3?11:10));
        }
        return bar;
    }
    static void marker(LinearLayout parent,String text,int color){
        Context c=parent.getContext();
        View dot=new View(c);dot.setBackground(oval(color));parent.addView(dot,lp(dp(6),dp(6)));
        TextView label=tv(c,text,11,MUTED,1);label.setPadding(dp(5),0,dp(13),0);parent.addView(label);
    }
}
