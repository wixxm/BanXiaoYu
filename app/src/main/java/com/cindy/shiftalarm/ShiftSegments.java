package com.cindy.shiftalarm;

import java.time.LocalDate;
import java.util.*;

/** One chronological representation for the daily ring, legend and time line. */
final class ShiftSegments {
    static final int OFFICE=0, FIELD=1, REST=2;
    static final class Part {
        final long start,end;
        final int kind;
        Part(long a,long b,int k){start=a;end=b;kind=k;}
    }
    static List<Part> of(Store.AttRecord r,LocalDate date,long now){
        List<Part> parts=new ArrayList<>();
        if(r==null || r.in<=0 || DailyHours.expired(r,now))return parts;
        for(long[] pair:AttendanceStats.presenceIntervalsMs(r,date,now))parts.add(new Part(pair[0],pair[1],OFFICE));
        for(long[] pair:AttendanceStats.awayIntervalsMs(r,date,now))parts.add(new Part(pair[0],pair[1],FIELD));
        long rest=AttendanceStats.lunchMillis(r,now);
        if(rest>0)parts.add(new Part(r.homeAt,r.homeAt+rest,REST));
        parts.sort(Comparator.comparingLong(p->p.start));return parts;
    }
    static String duration(long millis){
        long mins=Math.max(0,Math.round(millis/60000d));
        return String.format(Locale.ROOT,"%02d:%02d",mins/60,mins%60);
    }
    static int weekIndex(LocalDate first,LocalDate date){
        return (int)((date.toEpochDay()-first.toEpochDay()+first.getDayOfWeek().getValue()-1)/7);
    }
    /** Mark real clock minutes, clipping the preceding overnight shift at midnight. */
    static void paintDay(byte[] minutes,int from,int to,boolean night){
        for(int i=Math.max(0,from);i<Math.min(1440,to);i++)if(minutes[i]==0)minutes[i]=(byte)(night?2:1);
    }
}
