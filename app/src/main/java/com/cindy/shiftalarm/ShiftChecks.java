package com.cindy.shiftalarm;

import java.time.LocalDate;

/** Wall-clock plan for one-shot location requests. There is no polling between slots. */
final class ShiftChecks {
    static final long MIN = 60_000L;
    enum Phase {
        VERIFY("进出复核"), NEAR("移动补查"), FIELD("外勤检查"),
        START("到岗检查"), RETRY("到岗补查"), MIDDLE("班中检查"), LUNCH("午休检查"), TRAVEL("到家检查"), AWAY("外出检查"),
        REST("午休低频检查"), RETURN("返岗检查"), RETURN_SLOW("返岗低频检查"),
        FINISH("下班检查"), EXTRA("加班检查");
        final String label;
        Phase(String label) { this.label = label; }
    }
    final long at;
    final Phase phase;
    final LocalDate day;
    ShiftChecks(WorkPlan plan, long at, Phase phase) {
        this.day = plan.day;
        this.at = at;
        this.phase = phase;
    }

    // Allow dispatch jitter at the final 5:00 slot without creating another retry.
    static boolean expiredRetry(WorkPlan p,long now){return now>p.from+5*MIN+2000;}
    static long finishStart(WorkPlan p) {
        return Math.max(p.from, p.to - 30 * MIN);
    }

    static long slot(long first, long step, long after) {
        return after < first ? first : first + ((after - first) / step + 1) * step;
    }

    /** Return the next slot strictly after the cutoff. Missed slots never create synthetic punches. */
    static ShiftChecks next(WorkPlan p, Store.AttRecord rec, long after) {
        if (!p.work || p.to <= p.from) return null;
        boolean arrived = rec != null && rec.in > 0;
        boolean open = arrived && rec.out == 0;
        long finish = finishStart(p);
        if (arrived && rec.out >= finish) return null;
        if (!arrived) {
            // Anchor to the shift, never to each timeout or process restart.
            if (after>=p.from && after<p.from+5*MIN) {
                long retry=slot(p.from,30_000L,after);
                if(retry<finish) return new ShiftChecks(p,retry,Phase.RETRY);
            }
            long start = slot(p.from, 10 * MIN, after);
            if (start <= p.from + 30 * MIN && start < finish)
                return new ShiftChecks(p, start, Phase.START);
        }
        // The persisted first arrival is the anchor, even after lunch or a process restart.
        // Without a punch, keep looking at half-hour intervals after the initial retries.
        long anchor = arrived ? rec.in : p.from;
        long middle = slot(anchor + 30 * MIN, 30 * MIN, after);
        if (middle < finish) return new ShiftChecks(p,middle,Phase.MIDDLE);
        long t = slot(finish, 2 * MIN, after);
        if (t <= p.to + 30 * MIN) return new ShiftChecks(p,t,Phase.FINISH);
        if (open) {
            long extra = slot(p.to + 40 * MIN,10 * MIN,after);
            if (extra <= Math.min(p.to + 6 * 60 * MIN, rec.in + 24 * 60 * MIN))
                return new ShiftChecks(p,extra,Phase.EXTRA);
        }
        return null;
    }

    static boolean alreadyOutside(WorkPlan plan, long confirmedOutsideAt) {
        return confirmedOutsideAt >= finishStart(plan) && confirmedOutsideAt <= plan.to + 6*60*MIN;
    }

    static ShiftChecks next(Store.State st, long after, long confirmedOutsideAt) {
        LocalDate today = WorkPlan.date(after);
        ShiftChecks best = null;
        boolean lunch=st.lunchReady();
        for (int offset=-1;offset<=70;offset++) {
            LocalDate d=today.plusDays(offset);
            if (best != null && WorkPlan.at(d,0) > best.at) break;
            WorkPlan plan=new WorkPlan(st,d);
            if (!plan.work) continue;
            Store.AttRecord rec=st.rawAttendance(d);
            if (alreadyOutside(plan,confirmedOutsideAt)) continue;
            ShiftChecks check=next(plan,rec,after);
            if (lunch && rec!=null) {
                Lunch window=new Lunch(st,plan);
                check=window.nextCheck(plan,rec,after,st.lunchAlarm,check);
            }
            if (check!=null && (best==null || check.at < best.at)) best=check;
        }
        return best;
    }

    static String preview(WorkPlan p, Store.AttRecord record, String endSource, boolean lunch) {
        if (!p.work) return "休息日不主动定位";
        boolean arrived = record != null && record.in > 0;
        StringBuilder text = new StringBuilder(arrived ? "实际到岗  " : "计划到岗  ")
                .append(AttendanceStats.time(p.day,arrived ? record.in : p.from));
        if (!arrived && finishStart(p)>p.from) text.append("\n未到岗  开班后 5 分钟内每 30 秒补查，之后每 10 分钟至开班后半小时");
        if (finishStart(p) > (arrived ? record.in : p.from) + 30 * MIN)
            text.append("\n班中  从首次到岗起，每 30 分钟检查");
        if (lunch) {
            text.append("\n午休  在岗每 5 分钟，到家后每 30 分钟")
                    .append("\n离岗和返岗闹钟响起后，分别加密检查 20 分钟")
                    .append("\n前 20 分钟每 2 分钟一次，之后每 10 分钟一次");
        }
        text.append("\n计划下班  ").append(AttendanceStats.time(p.day,p.to))
                .append("（").append(endSource).append("）");
        text.append("\n下班检查  ").append(AttendanceStats.time(p.day,finishStart(p))).append(" 起每 2 分钟一次");
        return text.toString();
    }
}
