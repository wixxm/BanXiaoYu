package com.cindy.shiftalarm;

import java.time.*;

/** One day may include both a regular shift and a timed duty. */
final class WorkPlan {
    final LocalDate day;
    final Shift shift;
    final int start, end, planned;
    final boolean timed, work, dutyFirst;
    final long from, to;
    WorkPlan(Store.State st, LocalDate date) {
        this(date,st.shiftFor(date),st.dutyStart(date),st.dutyEnd(date));
    }
    WorkPlan(LocalDate date,Shift regular,int a,int b) {
        day=date; shift=regular;
        timed = a >= 0;
        work = timed || shift.work;
        dutyFirst = timed && (!shift.work || a <= shift.startMin);
        start = dutyFirst ? a : shift.startMin;
        end = timed ? Math.max(b,shift.endMin) : shift.endMin;
        int overlap = Math.max(0,Math.min(b,shift.endMin) - Math.max(a,shift.startMin));
        planned = shift.durationMin() + (timed ? b-a-overlap : 0);
        from = at(day,start);
        to = at(day,end);
    }
    static long at(LocalDate d, int min) {
        return d.atStartOfDay().plusMinutes(min).atZone(ZoneId.systemDefault()).toInstant().toEpochMilli();
    }
    static LocalDate date(long time) { return Instant.ofEpochMilli(time).atZone(ZoneId.systemDefault()).toLocalDate(); }
    static LocalDate current(Store.State st,long time) {
        LocalDate today = date(time);
        WorkPlan prev = new WorkPlan(st,today.minusDays(1));
        Store.AttRecord r = st.rawAttendance(prev.day);
        if (prev.end > 1440 && (time < prev.to || (r != null && r.out == 0 && time < prev.to + 7200000L))) return prev.day;
        return today;
    }
    static LocalDate arrival(Store.State st,long time) {
        LocalDate d = current(st,time);
        WorkPlan plan = new WorkPlan(st,d);
        if (time < plan.to && plan.work) return d;
        WorkPlan next = new WorkPlan(st,d.plusDays(1));
        if (next.work && next.start < 240 && next.from >= time && next.from-time <= 4*3600000L) return next.day;
        return plan.work ? d : null;
    }
}
