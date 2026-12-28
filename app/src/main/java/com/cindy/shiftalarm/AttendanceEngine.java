package com.cindy.shiftalarm;

import android.app.Notification;
import android.app.NotificationManager;
import android.content.Context;
import android.content.Intent;
import android.location.Location;
import android.util.Log;

import java.time.LocalDate;
import java.time.ZoneId;

/**
 * 自动考勤规则引擎（最后离开制，不依赖任何时长阈值）：
 *
 * 1. 进入公司范围 → 记录上班时间与位置（仅排班工作日）。
 * 2. 离开公司范围 → 直接把当前时间记为“下班”（当天最后一次离开的暂存值）。
 * 3. 当天再次回到公司范围 → 自动取消刚才的下班时间，继续上班；
 *    之后再离开 → 用新的离开时间覆盖下班时间。
 * 4. 因此每天最终保留的就是“当天最后一次离开公司”的时间；不用等确认、不用设时长。
 */
public final class AttendanceEngine {
    private static final String TAG = "BanXiaoYu";
    public static final String ACTION_CHANGED = "com.cindy.shiftalarm.ATTENDANCE_CHANGED";

    private AttendanceEngine() {}

    static void handleLocation(Context app, Location loc, int side, long now) {
        Store.State st = Store.get(app);
        if (!st.attendanceOn || !st.hasCompany()) return;
        if (side==0) {
            boolean changed=st.inside!=0;
            st.inside=0;
            Store.AttRecord record=st.attendance.get(st.activeAttendanceDate);
            Lunch lunch=null;
            if (st.lunchEnabled && record!=null && loc.hasAccuracy()) {
                WorkPlan plan=new WorkPlan(st,LocalDate.parse(st.activeAttendanceDate));
                Lunch window=new Lunch(st,plan);
                if (window.checksHome(record,now) && st.lunchReady()) lunch=window;
            }
            boolean atHome=false;
            float homeDistance=Float.NaN;
            if(lunch!=null) {
                float[] dist=new float[1];
                Location.distanceBetween(loc.getLatitude(),loc.getLongitude(),st.homeLat,st.homeLon,dist);
                homeDistance=dist[0];
                atHome=loc.hasAccuracy() && Lunch.inside(dist[0],loc.getAccuracy(),st.homeRadius);
            }
            if(changed) handleExit(app,st,now,loc,atHome);
            // A company exit and a subsequent home arrival are both outside the company.
            // Check every trusted outside fix, including when there is no company transition.
            boolean pause=false, homeChanged=false;
            if(lunch!=null) {
                if (atHome) pause=lunch.arrive(record,now);
                if (!pause) homeChanged=Lunch.updateHome(record,now,homeDistance,loc.getAccuracy(),st.homeRadius);
            }
            if(changed || pause || homeChanged) st.save();
            if(homeChanged) broadcastChanged(app);
            if(pause) {
                Trace.write(app,Trace.ATT,"午休开始 "+Trace.time(now));
                Scheduler.scheduleLunch(app);
                long wake=Lunch.alarmAt(st,now);
                notifyRecord(app,"已到家 · 午休开始",wake>now ? Fmt.hm(wake)+" 提醒返岗" : "回公司后恢复工时");
                broadcastChanged(app);
            }
            return;
        }
        if (side == st.inside) {
            LocalDate target = WorkPlan.arrival(st,now);
            if (target == null || target.toString().equals(st.activeAttendanceDate)) return;
            Store.AttRecord previous = st.attendance.get(st.activeAttendanceDate);
            if (previous!=null && previous.out==0 && now-previous.in<86400000L) return;
            if (now<new WorkPlan(st,target).from) return;
        }
        st.inside=1;
        handleArrival(app, st, now, loc);
        st.save();
        Scheduler.scheduleLunch(app);
    }

    /** 旧记录没有事件数组时，用已有的上下班信息补上。 */
    private static void ensureEvents(Store.AttRecord rec) {
        if (!rec.events.isEmpty()) return;
        if (rec.in > 0) rec.events.add(new Store.AttEvent("in", rec.in, rec.inLat, rec.inLon));
        if (rec.out > 0) rec.events.add(new Store.AttEvent("out", rec.out, rec.outLat, rec.outLon));
    }

    private static void handleArrival(Context app, Store.State st, long now, Location loc) {
        LocalDate target = WorkPlan.arrival(st,now);
        st.activeAttendanceDate = null;
        if (target == null) {
            Trace.write(app,Trace.ATT,"未找到相符工作班次");
            Log.i(TAG, "attendance arrival ignored: no work shift nearby");
            return;
        }
        Shift s = st.shiftFor(target);
        Store.AttRecord rec = st.attendanceEnsure(target);
        if (rec.out > now || rec.in > now) return;
        st.activeAttendanceDate = target.toString();
        if (rec.in == 0) {
            rec.in = now;
            rec.inLat = loc.getLatitude();
            rec.inLon = loc.getLongitude();
            rec.out = 0;
            rec.outLat = Double.NaN;
            rec.outLon = Double.NaN;
            rec.events.clear();
            rec.events.add(new Store.AttEvent("in", now, loc.getLatitude(), loc.getLongitude()));
            Trace.write(app,Trace.ATT,"到岗 "+Trace.time(now)+" 归属="+target);
            Log.i(TAG, "attendance clock-in " + Fmt.hm(now) + " for " + target + " " + s.name);
            notifyRecord(app, "已记录上班时间 " + Fmt.hm(now),
                    Fmt.date(target) + " " + (st.dutyStart(target)>=0 ? st.dutyTitle(target) : s.name));
            broadcastChanged(app);
            return;
        }
        if (rec.out != 0) {
            // 当天又回到公司：取消刚才的“下班”，继续上班
            ensureEvents(rec);
            if (Lunch.returned(rec,now)) notifyRecord(app,"已返岗 · 恢复计时",Fmt.hm(now)+" 开始下一段工作");
            rec.fieldEnd = 0;
            rec.out = 0;
            rec.outLat = Double.NaN;
            rec.outLon = Double.NaN;
            rec.events.add(new Store.AttEvent("in", now, loc.getLatitude(), loc.getLongitude()));
            Trace.write(app,Trace.ATT,"返岗 "+Trace.time(now));
            Log.i(TAG, "attendance back in company: cleared clock-out for " + target);
            broadcastChanged(app);
        } else {
            Log.i(TAG, "attendance arrival ignored: already working for " + target);
        }
    }

    private static void handleExit(Context app, Store.State st, long now, Location loc, boolean atHome) {
        LocalDate date = null;
        if (st.activeAttendanceDate != null) {
            try {
                LocalDate d = LocalDate.parse(st.activeAttendanceDate);
                Store.AttRecord r = st.rawAttendance(d);
                if (r != null && r.in != 0) date = d;
            } catch (Exception ignored) {
            }
        }
        if (date == null) return;
        Store.AttRecord rec = st.rawAttendance(date);
        if (rec.out > 0 || now < rec.in || now-rec.in > 36*3600000L) return;
        ensureEvents(rec);
        rec.out = now;
        rec.outLat = atHome ? Double.NaN : loc.getLatitude();
        rec.outLon = atHome ? Double.NaN : loc.getLongitude();
        rec.events.add(new Store.AttEvent("out", now, rec.outLat, rec.outLon));
        Trace.write(app,Trace.ATT,"离岗 "+Trace.time(now));
        Log.i(TAG, "attendance exit recorded " + Fmt.hm(now) + " as clock-out (latest exit) for "
                + date + " " + st.shiftFor(date).name);
        broadcastChanged(app);
    }

    private static void notifyRecord(Context c, String title, String text) {
        try {
            Scheduler.ensureChannel(c);
            Notification.Builder b = new Notification.Builder(c, Scheduler.ATTENDANCE_CHANNEL_ID)
                    .setSmallIcon(R.drawable.ic_stat_whale)
                    .setContentTitle(title)
                    .setContentText(text)
                    .setAutoCancel(true)
                    .setOngoing(false);
            NotificationManager nm = (NotificationManager) c.getSystemService(Context.NOTIFICATION_SERVICE);
            if (nm != null) nm.notify(Scheduler.ATTENDANCE_EVENT_ID, b.build());
        } catch (Exception ignored) {
        }
    }

    private static void broadcastChanged(Context c) {
        try {
            Intent i = new Intent(ACTION_CHANGED).setPackage(c.getPackageName());
            c.sendBroadcast(i);
        } catch (Exception ignored) {
        }
    }
}
