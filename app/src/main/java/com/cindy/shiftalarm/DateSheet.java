package com.cindy.shiftalarm;

import android.app.Activity;
import android.app.Dialog;
import android.graphics.Color;
import android.graphics.drawable.GradientDrawable;
import android.view.Gravity;
import android.view.View;
import android.widget.*;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.function.Consumer;
import static com.cindy.shiftalarm.Ui.*;

/** Single-tap date chooser shared by attendance, income and the duty cycle editor. */
final class DateSheet {
    private final Activity a;
    private final LocalDate selected,today=LocalDate.now();
    private final Consumer<LocalDate> choose;
    private final DateWindow range;
    private final LinearLayout root,grid;
    private final TextView monthTitle,tip;
    private final View prev,next;
    private final Dialog dialog;
    private YearMonth month;
    private boolean months;

    static void open(Activity a,LocalDate selected,LocalDate start,LocalDate end,Consumer<LocalDate> choose){
        if(!a.isFinishing()&&!a.isDestroyed())new DateSheet(a,selected,new DateWindow(start,end),choose);
    }
    private DateSheet(Activity a,LocalDate selected,DateWindow range,Consumer<LocalDate> choose){
        this.a=a;this.selected=selected;this.range=range;this.choose=choose;
        month=YearMonth.from(selected);
        root=vertical(a);root.setPadding(dp(15),dp(10),dp(15),dp(16));
        int[] tones=dark?new int[]{0xFC203E53,0xFC182D42,0xFF162A40}:new int[]{0xFFDEF2F2,0xFDF9FCFD,0xFFF6F9FB};
        GradientDrawable surface=new GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM,tones);
        surface.setCornerRadius(dp(28));surface.setStroke(dp(1),dark?0x507CB6C1:Color.WHITE);root.setBackground(surface);
        View grip=new View(a);grip.setBackground(bg(dark?0x7199B6C8:0x5190ABAE,3));
        LinearLayout.LayoutParams gripLp=lp(dp(36),dp(4));gripLp.gravity=Gravity.CENTER_HORIZONTAL;root.addView(grip,gripLp);
        root.addView(spacer(a,12));
        LinearLayout header=horizontal(a);header.setGravity(Gravity.CENTER_VERTICAL);root.addView(header,lp(-1,-2));
        monthTitle=tv(a,"",20,INK,2);monthTitle.setSingleLine();monthTitle.setGravity(Gravity.CENTER_VERTICAL);
        monthTitle.setPadding(dp(4),0,0,0);monthTitle.setBackground(rippleWith(bg(0,16)));
        monthTitle.setAutoSizeTextTypeUniformWithConfiguration(13,20,1,android.util.TypedValue.COMPLEX_UNIT_SP);
        header.addView(monthTitle,lp(0,dp(44),1));
        monthTitle.setOnClickListener(v->{months=!months;render(0);});
        if(range.allows(today)){
            TextView now=tv(a,"今天",13,BRAND,1);now.setGravity(Gravity.CENTER);
            now.setBackground(rippleWith(bg(BRAND_SOFT,20)));now.setOnClickListener(v->pick(today));
            header.addView(now,lp(dp(57),dp(36)));header.addView(new View(a),lp(dp(9),1));
        }
        prev=arrow(header,-1);header.addView(new View(a),lp(dp(6),1));next=arrow(header,1);
        grid=vertical(a);root.addView(spacer(a,9));root.addView(grid,lp(-1,-2));
        root.addView(spacer(a,13));root.addView(hairline(a));root.addView(spacer(a,9));
        LinearLayout footer=horizontal(a);footer.setGravity(Gravity.CENTER_VERTICAL);
        tip=tv(a,"",12,MUTED,0);tip.setPadding(dp(4),0,dp(4),0);footer.addView(tip,lp(0,-2,1));
        TextView cancel=tv(a,"取消",14,BRAND,1);cancel.setGravity(Gravity.CENTER);cancel.setBackground(rippleWith(bg(SOFT,18)));
        footer.addView(cancel,lp(dp(63),dp(38)));root.addView(footer,lp(-1,-2));
        render(0);dialog=Dialogs.showSheet(a,root);cancel.setOnClickListener(v->dialog.dismiss());
    }
    private void pick(LocalDate date){
        if(!range.allows(date)||!dialog.isShowing())return;
        dialog.dismiss();choose.accept(date);
    }
    private View arrow(LinearLayout header,int direction){
        View view=iconButton(a,direction<0?R.drawable.ic_chevron_left:R.drawable.ic_chevron_right,INK,dark?0x32B6DDEB:0xC0FFFFFF,40);
        view.setOnClickListener(v->{month=months?month.plusYears(direction):month.plusMonths(direction);render(direction);});
        header.addView(view);return view;
    }
    private void updateArrow(View b,int delta){
        boolean can=months?range.allows(month.getYear()+delta):range.allows(month.plusMonths(delta));
        b.setEnabled(can);b.setAlpha(can?1f:.25f);
        b.setContentDescription(months?(delta<0?"上一年":"下一年"):(delta<0?"上个月":"下个月"));
    }
    private void render(int direction){
        grid.removeAllViews();updateArrow(prev,-1);updateArrow(next,1);
        monthTitle.setText(month.getYear()+"年"+(months?"":month.getMonthValue()+"月"));
        monthTitle.setContentDescription(monthTitle.getText()+(months?"，返回日历":"，切换年月"));
        if(months){renderMonths();tip.setText("选择月份后再选日期");}
        else{renderDays();tip.setText("点日期选取 · 点年月快速切换");}
        if(direction!=0)enter(grid,direction);
        if(grid.isAttachedToWindow())grid.announceForAccessibility(monthTitle.getText());
    }
    private int fill(){return dark?0xFF94F1D7:0xFF123C47;}
    private int foreground(){return dark?0xFF113543:Color.WHITE;}
    private void renderMonths(){
        for(int r=0;r<4;r++){
            LinearLayout row=horizontal(a);grid.addView(row,lp(-1,dp(66)));
            for(int i=1;i<=3;i++){
                YearMonth target=month.withMonth(r*3+i);
                boolean chosen=target.equals(month);
                TextView item=tv(a,target.getMonthValue()+" 月",16,chosen?foreground():INK,1);
                item.setGravity(Gravity.CENTER);item.setBackground(rippleWith(bg(chosen?fill():SOFT,16)));
                item.setOnClickListener(v->{month=target;months=false;render(0);});
                if(!range.allows(target)){item.setEnabled(false);item.setAlpha(.27f);}
                LinearLayout.LayoutParams p=lp(0,-1,1);p.setMargins(dp(4),dp(5),dp(4),dp(5));row.addView(item,p);
            }
        }
    }
    private void renderDays(){
        Store.State st=Store.get(a);long now=System.currentTimeMillis();
        LinearLayout week=horizontal(a);week.setBackground(bg(dark?0x1922ABAE:0x75FFFFFF,14));grid.addView(week,lp(-1,dp(32)));
        for(int i=0;i<7;i++){
            TextView name=tv(a,"一二三四五六日".substring(i,i+1),12,i>=5?BRAND:MUTED,1);
            name.setGravity(Gravity.CENTER);week.addView(name,lp(0,-1,1));
        }
        grid.addView(spacer(a,6));int lead=DateWindow.leading(month);
        for(int i=0;i<DateWindow.weeks(month);i++){
            LinearLayout row=horizontal(a);grid.addView(row,lp(-1,dp(56)));
            for(int j=0;j<7;j++){
                int n=i*7+j-lead+1;
                LinearLayout.LayoutParams p=lp(0,-1,1);p.setMargins(dp(1),dp(1),dp(1),dp(1));
                if(n<1||n>month.lengthOfMonth()){row.addView(new View(a),p);continue;}
                LocalDate date=month.atDay(n);Shift shift=st.shiftFor(date);
                boolean chosen=selected.equals(date),isToday=today.equals(date),enabled=range.allows(date);
                LinearLayout cell=vertical(a);cell.setGravity(Gravity.CENTER);
                cell.setBackground(rippleWith(chosen?bg(fill(),15):isToday&&enabled?strokeBg(BRAND_SOFT,15,BRAND,1):bg(0,14)));
                TextView number=tv(a,""+n,15,chosen?foreground():isToday?BRAND:INK,chosen||isToday?2:1);
                number.setGravity(Gravity.CENTER);number.setSingleLine();number.setIncludeFontPadding(false);
                cell.addView(number,lp(-1,dp(23)));
                Store.AttRecord rec=st.attendanceOf(date);
                boolean has=rec!=null && rec.in>0;
                String detail=has?DailyHours.expired(rec,now)?"待核对":ShiftSegments.duration(AttendanceStats.workMillis(rec,date,now)):shift.badge();
                TextView caption=tv(a,detail,10.5f,chosen?foreground():has?BRAND:readable(shift.color),1);
                caption.setSingleLine();caption.setGravity(Gravity.CENTER);caption.setIncludeFontPadding(false);
                caption.setAutoSizeTextTypeUniformWithConfiguration(8,11,1,android.util.TypedValue.COMPLEX_UNIT_SP);
                if(!has && !chosen)caption.setBackground(bg(dark?0x34000000|(shift.color&0xFFFFFF):shift.softColor,7));
                cell.addView(caption,lp(has?-1:dp(27),dp(17)));
                cell.setSelected(chosen);cell.setContentDescription(Fmt.full(date)+(isToday?" 今天":"")+" "+shift.name+(has?" 工时 "+detail:"")+(chosen?" 已选择":""));
                cell.setOnClickListener(v->pick(date));cell.setEnabled(enabled);cell.setFocusable(enabled);if(!enabled)cell.setAlpha(.25f);
                row.addView(cell,p);
            }
        }
    }
}
