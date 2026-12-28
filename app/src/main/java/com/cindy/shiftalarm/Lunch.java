package com.cindy.shiftalarm;

import java.time.LocalDate;

/** Local clock times describe a single return-to-work window inside one shift. */
final class Lunch {
    static final String ALARM_CODE = "@lunch";
    static final int COLOR = 0xFFEB982B;
    final long from, expected, wake, limit;
    final boolean eligible;
    private static final long MIN=ShiftChecks.MIN;
    private static final long FAST_WINDOW=20*MIN;
    private static final long FAST_STEP=2*MIN, SLOW_STEP=10*MIN;

    static boolean returnSlowed(Store.AttRecord r,long at) {
        return r.lunchRangAt>0 && at>=r.lunchRangAt+FAST_WINDOW;
    }

    Lunch(WorkPlan plan, int start, int resume, int lead) {
        int length=Math.floorMod(resume-start,1440);
        int offset=start;
        if (offset+length<=plan.start) offset+=1440;
        long begin=WorkPlan.at(plan.day,offset);
        from=Math.max(plan.from,begin);
        expected=WorkPlan.at(plan.day,offset+length);
        wake=expected-lead*MIN;
        limit=plan.to;
        eligible=plan.work && length>0 && length<=360 && from<expected
                && expected<=ShiftChecks.finishStart(plan);
    }
    Lunch(Store.State st,WorkPlan p) { this(p,st.lunchFrom,st.lunchReturn,st.lunchLead); }
    // Evaluate the home fence only during lunch. The return trip and clock-out
    // need only the company fence, even if a lunch record remains open.
    boolean checksHome(Store.AttRecord r,long stamp) {
        return eligible && stamp>=from && stamp<expected && r!=null && r.in>0 && r.in<stamp
                && r.fieldEnd==0 && !r.ignoreLunch && r.backAt==0;
    }
    boolean canPause(Store.AttRecord r,long stamp) {
        return checksHome(r,stamp) && r.out>=r.in && r.out<=stamp && r.homeAt==0;
    }
    boolean arrive(Store.AttRecord r,long stamp) {
        if(!canPause(r,stamp)) return false;
        r.homeAt=stamp;
        r.pauseLimit=limit;
        return true;
    }
    // Store only the last home boundary crossing, never a third address or travel route.
    static boolean updateHome(Store.AttRecord r,long stamp,float distance,float accuracy,int radius) {
        if (r==null || !r.paused(stamp) || stamp<=Math.max(r.homeAt,r.homeChangeAt)
                || !Float.isFinite(distance) || !Float.isFinite(accuracy) || accuracy<=0) return false;
        boolean inside=inside(distance,accuracy,radius);
        boolean outside=accuracy<=Math.min(100,radius*0.7f) && distance-Math.max(10,accuracy)>radius;
        if ((!inside && !outside) || r.leftHome==outside) return false;
        r.leftHome=outside;
        r.homeChangeAt=stamp;
        return true;
    }
    static boolean returned(Store.AttRecord r,long stamp) {
        if(!r.waiting() || stamp<r.homeAt) return false;
        r.backAt=stamp;
        return true;
    }
    boolean shouldRing(Store.AttRecord r,long now) {
        return eligible && r!=null && r.paused(now) && r.lunchRangAt==0 && r.homeAt>=from && r.homeAt<wake && now<expected;
    }
    static long alarmAt(Store.State st,long now) {
        if (!st.lunchAlarm || !st.lunchReady() || st.activeAttendanceDate==null) return 0;
        if(st.journal.edits.containsKey(LocalDate.parse(st.activeAttendanceDate))) return 0;
        Store.AttRecord r=st.attendance.get(st.activeAttendanceDate);
        if(r==null || !r.paused(now)) return 0;
        WorkPlan p=new WorkPlan(st,LocalDate.parse(st.activeAttendanceDate));
        Lunch lunch=new Lunch(st,p);
        return lunch.shouldRing(r,now) && lunch.wake!=st.skippedWake ? lunch.wake : 0;
    }
    // Override regular slots only inside the active phase. Anchor each cadence to a
    // recorded event, so incidental location updates cannot keep postponing a check.
    ShiftChecks nextCheck(WorkPlan plan, Store.AttRecord r, long after, boolean alarm,
                          ShiftChecks normal) {
        if (!eligible || r==null || r.in<=0 || r.ignoreLunch || r.backAt>0) return normal;
        if (r.waiting() && after>=limit) return null;
        if (!alarm) {
            if (r.waiting() && expected>after && normal!=null && expected<normal.at)
                return new ShiftChecks(plan,expected,ShiftChecks.Phase.LUNCH);
            return normal;
        }
        if (r.waiting()) {
            long closing=ShiftChecks.finishStart(plan);
            long stop=Math.min(closing,r.pauseLimit);
            if (after>=stop) return normal;
            if (r.lunchRangAt>0) {
                // Measure from the persisted alarm delivery, never the last GPS fix or service start.
                boolean slow=returnSlowed(r,after);
                long step=slow ? SLOW_STEP : FAST_STEP;
                long first=r.lunchRangAt+(slow ? FAST_WINDOW : 0)+step;
                long next=ShiftChecks.slot(first,step,after);
                if (next>=closing) return normal;
                return new ShiftChecks(plan,Math.min(next,stop),slow ? ShiftChecks.Phase.RETURN_SLOW : ShiftChecks.Phase.RETURN);
            }
            long next=ShiftChecks.slot(r.homeAt+30*MIN,30*MIN,after);
            // A skipped or missed alarm doesn't enable rapid checks. Keep a single
            // scheduled return check in that case, and stop at the shift boundary.
            if (expected>after) next=Math.min(next,expected);
            if (next>=closing) return normal;
            return new ShiftChecks(plan,Math.min(next,stop),ShiftChecks.Phase.REST);
        }
        if (after>=expected || normal==null) return normal;
        boolean away=r.out>0;
        long check;
        ShiftChecks.Phase phase;
        if (away) {
            // Derive the deadline from the saved exit. Timeouts and restarts cannot renew it.
            long until=r.out+FAST_WINDOW;
            long first=Math.max(from,r.out+FAST_STEP);
            check=ShiftChecks.slot(first,FAST_STEP,after);
            phase=ShiftChecks.Phase.TRAVEL;
            if (check>until) {
                check=ShiftChecks.slot(Math.max(from,until+SLOW_STEP),SLOW_STEP,after);
                phase=ShiftChecks.Phase.AWAY;
            }
        } else {
            check=ShiftChecks.slot(from,5*MIN,after);
            phase=ShiftChecks.Phase.LUNCH;
        }
        if (check>=expected || (after<from && normal.at<from)) return normal;
        return new ShiftChecks(plan,check,phase);
    }

    static boolean resumeNow(Store.AttRecord r,long now) {
        if (!r.paused(now) || r.out==0 || now<=r.homeAt) return false;
        if(r.events.isEmpty()) r.events.addAll(AttendanceStats.eventsOf(r));
        returned(r,now);
        r.out=r.fieldEnd=0;
        r.outLat=r.outLon=Double.NaN;
        r.events.add(new Store.AttEvent("in",now,Double.NaN,Double.NaN));
        return true;
    }
    static boolean inside(float distance,float accuracy,int radius) {
        return Float.isFinite(distance) && Float.isFinite(accuracy) && accuracy>0
                && accuracy<=Math.min(100,radius*0.7f) && distance+Math.max(10,accuracy)<radius;
    }
}
