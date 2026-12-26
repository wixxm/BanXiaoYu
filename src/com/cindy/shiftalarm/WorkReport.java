package com.cindy.shiftalarm;

import java.math.BigDecimal;
import java.time.*;
import java.util.Locale;

final class WorkReport {
    static final long H=3600000L;
    static String money(long cents) { return String.format(Locale.CHINA,"¥%,.2f",BigDecimal.valueOf(cents,2)); }
    static long parseMoney(String text) {
        String amount=text.trim();
        if(!amount.matches("[0-9]{1,9}([.][0-9]{1,2})?")) throw new IllegalArgumentException("请输入非负金额，最多 9 位整数和 2 位小数");
        return new BigDecimal(amount).movePointRight(2).longValueExact();
    }
    static LocalDate boundary(YearMonth month,int day) {return month.atDay(Math.min(month.lengthOfMonth(),day));}
    static LocalDate cycle(LocalDate focus,int day) {
        YearMonth month=YearMonth.from(focus);
        LocalDate candidate=boundary(month,day);
        return focus.isBefore(candidate)?boundary(month.minusMonths(1),day):candidate;
    }
    static String span(LocalDate start,LocalDate end) {
        LocalDate last=end.minusDays(1);
        return start.getYear()+"年"+Fmt.date(start)+" – "+(last.getYear()==start.getYear()?"":last.getYear()+"年")+Fmt.date(last);
    }
    static int heat(long work) {
        if(work<=0)return 0;
        if(work<4*H)return 1;
        if(work<8*H)return 2;
        if(work<10*H)return 3;
        if(work<12*H)return 4;
        return 5;
    }
    int streak,nightStreak,days,nights,longDays,overlaps;
    long longest,shortestGap=Long.MAX_VALUE,total;
    LocalDate longestDate,gapDate,streakEnd,nightEnd;
    private int current,currentNight;
    private LocalDate last;
    private long lastEnd;
    void add(DailyHours day,boolean night) {
        if(day.incomplete || day.work<=0)return;
        boolean consecutive=last!=null && day.date.equals(last.plusDays(1));
        current=consecutive?current+1:1;
        currentNight=night?(consecutive?currentNight+1:1):0;
        if(current>streak){streak=current;streakEnd=day.date;}
        if(currentNight>nightStreak){nightStreak=currentNight;nightEnd=day.date;}
        if(day.work>longest){longest=day.work;longestDate=day.date;}
        if(day.work>=10*H)longDays++;
        if(lastEnd>0) {
            long gap=day.record.in-lastEnd;
            if(gap<0)overlaps++;
            else if(gap<shortestGap){shortestGap=gap;gapDate=day.date;}
        }
        days++;total+=day.work;if(night)nights++;
        last=day.date;
        lastEnd=day.record.out>0 && !day.record.waiting()?day.record.end():0;
    }
}
