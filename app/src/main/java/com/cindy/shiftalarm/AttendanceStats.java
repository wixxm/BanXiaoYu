package com.cindy.shiftalarm;

import java.time.LocalDate;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Locale;

/**
 * 考勤统计：
 * - 在岗 = 身处公司范围内的时段（深蓝）
 * - 外出 = 首次上班与最后下班之间、离开公司的空档（浅蓝，默认仍算上班中）
 * - 下班后 = 首次上班前、最后一次下班后的空档（灰色，不计入）
 * 当天工作时长 = 首次上班 → 最后一次下班（含中途外出，扣除午休）。
 */
public final class AttendanceStats {
    private AttendanceStats() {}
    static String time(LocalDate d,long at) {
        LocalDate actual=WorkPlan.date(at);
        return (actual.equals(d)?"":actual.isAfter(d)?"次日 ":"前日 ")+Fmt.hm(at);
    }

    /** 返回按时间排序的事件列表；旧记录没有事件数组时，用上下班时间生成。 */
    public static List<Store.AttEvent> eventsOf(Store.AttRecord rec) {
        List<Store.AttEvent> list = new ArrayList<>();
        if (rec == null) return list;
        if (!rec.events.isEmpty()) {
            list.addAll(rec.events);
        } else {
            if (rec.in > 0) list.add(new Store.AttEvent("in", rec.in, rec.inLat, rec.inLon));
            if (rec.out > 0) list.add(new Store.AttEvent("out", rec.out, rec.outLat, rec.outLon));
        }
        Collections.sort(list, (a, b) -> Long.compare(a.time, b.time));
        return list;
    }

    /** 按开班日统计完整班次，只有绘制圆环时才分割零点。 */
    public static List<long[]> presenceIntervalsMs(Store.AttRecord rec, LocalDate date, long now) {
        List<long[]> out = new ArrayList<>();
        if (rec == null || rec.in == 0) return out;
        long dayStart = rec.in;
        long dayEnd = rec.out > 0 ? rec.out : Math.min(now, rec.in + 86400000L);
        List<Store.AttEvent> events = eventsOf(rec);
        long open = 0;
        for (Store.AttEvent ev : events) {
            if ("in".equals(ev.type)) {
                if (open == 0) open = ev.time;
            } else if ("out".equals(ev.type)) {
                if (open > 0) {
                    long s = Math.max(open, dayStart);
                    long e = Math.min(ev.time, dayEnd);
                    if (e > s) out.add(new long[]{s, e});
                    open = 0;
                }
            }
        }
        if (open > 0) {
            long end = Math.min(Math.max(now, open), dayEnd);
            long s = Math.max(open, dayStart);
            if (end > s) out.add(new long[]{s, end});
        }
        return out;
    }

    /** 首次上班到最后一班之间离开公司的空档（外出，默认仍算上班中）。 */
    public static List<long[]> awayIntervalsMs(Store.AttRecord rec, LocalDate date, long now) {
        List<long[]> out = new ArrayList<>();
        List<Store.AttEvent> events=eventsOf(rec);
        for (int i=1;i<events.size();i++) {
            Store.AttEvent left=events.get(i-1), returned=events.get(i);
            if (!"out".equals(left.type) || !"in".equals(returned.type)) continue;
            long start=left.time, end=returned.time;
            if(rec.homeAt>=start && rec.backAt>rec.homeAt && rec.backAt<=end) {
                if(rec.homeAt>start) out.add(new long[]{start,rec.homeAt});
                start=rec.backAt;
            }
            if(end>start) out.add(new long[]{start,end});
        }
        if (rec!=null && rec.out>0 && rec.end()>rec.out) out.add(new long[]{rec.out,rec.end()});
        return out;
    }

    /** 当天累计在岗（身处公司）毫秒数。 */
    public static long presentMillis(Store.AttRecord rec, LocalDate date, long now) {
        long total = 0;
        for (long[] seg : presenceIntervalsMs(rec, date, now)) {
            total += Math.max(0, seg[1] - seg[0]);
        }
        return total;
    }

    /** 中途外出累计毫秒数。 */
    public static long awayMillis(Store.AttRecord rec, LocalDate date, long now) {
        long total = 0;
        for (long[] seg : awayIntervalsMs(rec, date, now)) {
            total += Math.max(0, seg[1] - seg[0]);
        }
        return total;
    }

    /** The trip home counts as field work. Only arrival at home pauses the clock. */
    public static long workMillis(Store.AttRecord rec, LocalDate date, long now) {
        if (rec==null || rec.in<=0) return 0;
        long end=rec.out>0 ? rec.end() : Math.min(now,rec.in+86400000L);
        long excluded=rec.homeAt>0 && rec.backAt>=rec.homeAt ? rec.backAt-rec.homeAt : 0;
        return Math.max(0,end-rec.in-excluded);
    }
    static long lunchMillis(Store.AttRecord r,long now) {
        if (r==null || r.homeAt==0) return 0;
        if (r.backAt>0) return Math.max(0,r.backAt-r.homeAt);
        return r.paused(now)?now-r.homeAt:0;
    }
    static List<float[]> lunchMinutes(Store.AttRecord r,LocalDate date,long now) {
        List<long[]> periods=new ArrayList<>();
        long ms=lunchMillis(r,now);
        if(ms>0) periods.add(new long[]{r.homeAt,r.homeAt+ms});
        return toMinutes(periods,date);
    }

    /** 在岗时间段 → 圆环分钟数（0..1440）。 */
    public static List<float[]> presenceMinutes(Store.AttRecord rec, LocalDate date, long now) {
        return toMinutes(presenceIntervalsMs(rec, date, now), date);
    }

    /** 外出时间段 → 圆环分钟数（0..1440）。 */
    public static List<float[]> awayMinutes(Store.AttRecord rec, LocalDate date, long now) {
        return toMinutes(awayIntervalsMs(rec, date, now), date);
    }

    private static List<float[]> toMinutes(List<long[]> segs, LocalDate date) {
        List<float[]> out = new ArrayList<>();
        ZoneId zone = ZoneId.systemDefault();
        for (long[] seg : segs) {
            long start = seg[0];
            while (start < seg[1]) {
                java.time.ZonedDateTime local = java.time.Instant.ofEpochMilli(start).atZone(zone);
                long boundary = local.toLocalDate().plusDays(1).atStartOfDay(zone).toInstant().toEpochMilli();
                long end = Math.min(boundary,seg[1]);
                float a = local.toLocalTime().toNanoOfDay()/60000000000f;
                float b = end == boundary ? 1440 : java.time.Instant.ofEpochMilli(end).atZone(zone).toLocalTime().toNanoOfDay()/60000000000f;
                if (b>a) out.add(new float[]{a,b});
                start = end;
            }
        }
        return out;
    }

    static long minutePrecision(long ms) { return Math.round(ms/60000.0)*60000L; }

    /** 详细时长文案：6 小时 25 分钟 / 4 分钟 / 不到 1 分钟。 */
    public static String durationText(long ms) {
        if (ms <= 0) return "0 分钟";
        long mins = Math.round(ms / 60000.0);
        if (mins < 1) return "不到 1 分钟";
        long h = mins / 60, m = mins % 60;
        if (h == 0) return m + " 分钟";
        return h + " 小时" + (m > 0 ? " " + m + " 分钟" : "");
    }

    /** 日历格子里的短文案：6时24分 / 25分 / <1分。 */
    public static String durationShort(long ms) {
        long mins = Math.round(ms / 60000.0);
        if (ms==0) return "0分";
        if (mins < 1) return "<1分";
        if (mins < 60) return mins + "分";
        return (mins/60) + "时" + (mins%60==0 ? "" : (mins%60)+"分");
    }
}
