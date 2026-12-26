package com.cindy.shiftalarm;

import java.time.LocalDate;

/** A read-only view of one recorded shift, shared by the calendar, filters and totals. */
final class DailyHours {
    enum Filter {
        ALL("全部"), DUTY("值班"), AWAY("外出"), EXTRA("超计划"), REVIEW("待核对");
        final String label;
        Filter(String label) { this.label=label; }
    }
    final LocalDate date;
    final Store.AttRecord record;
    final WorkPlan plan;
    final boolean duty, incomplete, paused, missingReturn;
    final long work, away, rest, extra, planned;
    final String review;

    DailyHours(WorkPlan plan,Store.AttRecord r,boolean duty,long now) {
        this.plan=plan;
        date=plan.day;
        record=r;
        this.duty=duty;
        incomplete=expired(r,now);
        paused=r.paused(now);
        missingReturn=r.waiting() && !paused;
        planned=plan.planned*60000L;
        work=incomplete?0:AttendanceStats.minutePrecision(AttendanceStats.workMillis(r,date,now));
        away=incomplete?0:AttendanceStats.minutePrecision(AttendanceStats.awayMillis(r,date,now));
        rest=AttendanceStats.minutePrecision(AttendanceStats.lunchMillis(r,now));
        extra=r.out>0 && !paused?Math.max(0,work-planned):0;
        if(incomplete) review="超过 24 小时未记下班";
        else if(missingReturn) review="午休后未记录返岗";
        else if(!plan.work && !duty) review="休息日有记录";
        else review=null;
    }
    static boolean expired(Store.AttRecord r,long now) {
        return r!=null && r.in>0 && r.out==0 && now-r.in>86400000L;
    }
    boolean matches(Filter filter) {
        switch(filter) {
            case DUTY: return duty;
            case AWAY: return away>0;
            case EXTRA: return extra>0;
            case REVIEW: return review!=null;
            default: return true;
        }
    }
    String range() {
        String end=incomplete?"缺下班记录":paused?"午休中":missingReturn?"未返岗":record.out>0
                ?AttendanceStats.time(date,record.end()):"计时中";
        return AttendanceStats.time(date,record.in)+" – "+end;
    }
    String breakdown() {
        if(incomplete) return "待核对，未计入汇总";
        String result="在岗 "+AttendanceStats.durationShort(Math.max(0,work-away));
        if(away>0) result+="   外出 "+AttendanceStats.durationShort(away);
        if(rest>0) result+="   午休 "+AttendanceStats.durationShort(rest);
        return result;
    }
}
