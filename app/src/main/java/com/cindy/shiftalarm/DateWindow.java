package com.cindy.shiftalarm;

import java.time.LocalDate;
import java.time.YearMonth;

/** Calendar range, inclusive at the start and exclusive at the end like WorkReport. */
final class DateWindow {
    final LocalDate start,end;
    DateWindow(LocalDate start,LocalDate end){this.start=start;this.end=end;}
    boolean allows(LocalDate date){
        return (start==null || !date.isBefore(start)) && (end==null || date.isBefore(end));
    }
    boolean allows(YearMonth month){
        return (start==null || !month.atEndOfMonth().isBefore(start)) && (end==null || month.atDay(1).isBefore(end));
    }
    boolean allows(int year){
        return (start==null || year>=start.getYear()) && (end==null || year<=end.minusDays(1).getYear());
    }
    static int leading(YearMonth month){return month.atDay(1).getDayOfWeek().getValue()-1;}
    static int weeks(YearMonth month){return (leading(month)+month.lengthOfMonth()+6)/7;}
}
