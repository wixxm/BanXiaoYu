package com.cindy.shiftalarm;

import android.app.AlarmManager;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.content.Context;
import android.content.Intent;
import android.media.AudioAttributes;
import android.media.RingtoneManager;
import android.net.Uri;
import android.os.Build;

import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/** 根据排班计算闹钟，并通过系统 AlarmManager 精确排程。 */
public final class Scheduler {
    public static final String ACTION_FIRE = "com.cindy.shiftalarm.FIRE";
    public static final String EXTRA_SHIFT = "shift";
    public static final String EXTRA_LABEL = "label";
    public static final String EXTRA_TEST = "test";
    public static final String EXTRA_SNOOZE = "snooze";
    public static final String CHANNEL_ID = "shift_alarm_ring";
    /** 服务启动失败时的备用响铃通知频道，带系统闹钟声音。 */
    public static final String ALARM_SOUND_CHANNEL_ID = "shift_alarm_ring_sound";
    public static final String ATTENDANCE_CHANNEL_ID = "shift_alarm_attendance";
    public static final int NOTIF_ID = 4201;
    public static final int ATTENDANCE_NOTIF_ID = 4310;
    public static final int ATTENDANCE_EVENT_ID = 4302;

    private static final int BASE_REQ = 2000;
    private static final int MAX_SCHED = 24;
    public static final int REQ_SNOOZE = 9001;
    public static final int REQ_TEST = 9002;
    static final int REQ_LUNCH=9003;
    public static final String ACTION_DUTY_END = "com.cindy.shiftalarm.DUTY_END";
    private static final int DUTY_BASE_REQ = 3000;
    private static final int DUTY_MAX = 8;
    private static final String META = "shift_alarm_meta";

    private Scheduler() {}

    public static final class AlarmItem {
        public long triggerAt;
        public LocalDate triggerDate;
        public String shiftCode;
        public String label;
        public boolean isRest;
    }

    public static List<AlarmItem> upcoming(Context c, int max, long now) {
        Store.State st = Store.get(c);
        ZoneId zone = ZoneId.systemDefault();
        LocalDate today = LocalDate.now(zone);
        List<AlarmItem> list = new ArrayList<>();
        for (int i = -1; i <= 70; i++) {
            LocalDate d = today.plusDays(i);
            WorkPlan plan = new WorkPlan(st,d);
            Shift s = plan.shift;
            long wakeAt;
            String label;
            boolean rest = false;
            if (plan.work) {
                if (!st.workWake) continue;
                long regular = s.work ? WorkPlan.at(d,s.startMin)-st.leadFor(s.code)*60000L : Long.MAX_VALUE;
                long duty = plan.timed ? WorkPlan.at(d,st.dutyStart(d))-st.leadFor("duty")*60000L : Long.MAX_VALUE;
                boolean useDuty=duty<=regular;
                wakeAt = Math.min(regular,duty);
                label = (useDuty ? st.dutyTitle(d) : s.name) + " · 提前 " + st.leadFor(useDuty?"duty":s.code) + " 分钟";
            } else {
                if (!st.restWake) continue;
                wakeAt = d.atStartOfDay(zone).toInstant().toEpochMilli() + st.restTime * 60000L;
                label = "休息日 · 定时叫醒";
                rest = true;
            }
            if (wakeAt > now + 800 && wakeAt != st.skippedWake) {
                AlarmItem it = new AlarmItem();
                it.triggerAt = wakeAt;
                it.triggerDate = Instant.ofEpochMilli(wakeAt).atZone(zone).toLocalDate();
                it.shiftCode = s.code;
                it.label = label;
                it.isRest = rest;
                list.add(it);
                if (list.size() >= max + 8) break;
            }
        }
        AlarmItem lunch=lunchItem(st,now);
        if(lunch!=null) list.add(lunch);
        Collections.sort(list, (a, b) -> Long.compare(a.triggerAt, b.triggerAt));
        if (list.size() > max) return new ArrayList<>(list.subList(0, max));
        return list;
    }

    private static AlarmItem lunchItem(Store.State st,long now) {
        long at=Lunch.alarmAt(st,now);
        if(at<=now) return null;
        AlarmItem item=new AlarmItem();
        item.triggerAt=at;
        item.triggerDate=WorkPlan.date(at);
        item.shiftCode=Lunch.ALARM_CODE;
        item.label="午休结束 · "+Shift.hhmm(st.lunchReturn)+" 返岗";
        return item;
    }

    static void scheduleLunch(Context c) {
        AlarmManager am=c.getSystemService(AlarmManager.class);
        if(am==null) return;
        AlarmItem item=lunchItem(Store.get(c),System.currentTimeMillis());
        if(item==null) {
            am.cancel(firePi(c,REQ_LUNCH,null,null,false,false));
        } else {
            scheduleAt(c,REQ_LUNCH,item.triggerAt,item.shiftCode,item.label,false,false);
        }
    }

    public static void scheduleAll(Context c) {
        Context app = c.getApplicationContext();
        AlarmManager am = (AlarmManager) app.getSystemService(Context.ALARM_SERVICE);
        if (am == null) return;
        for (int i = 0; i < MAX_SCHED; i++) {
            try {
                am.cancel(firePi(app, BASE_REQ + i, null, null, false, false));
            } catch (Exception ignored) {
            }
        }
        scheduleLunch(app);
        List<AlarmItem> items = upcoming(app, MAX_SCHED+1, System.currentTimeMillis());
        int n = 0;
        for (AlarmItem it : items) {
            if (Lunch.ALARM_CODE.equals(it.shiftCode)) continue;
            if (n>=MAX_SCHED) break;
            scheduleAt(app, BASE_REQ + n, it.triggerAt, it.shiftCode, it.label, false, false);
            n++;
        }
        app.getSharedPreferences(META, Context.MODE_PRIVATE).edit().putInt("scheduled", n).apply();
        Trace.write(app,Trace.ALARM,"排程数量="+n+(items.isEmpty()?"":" 下次="+items.get(0).triggerDate+" "+Trace.time(items.get(0).triggerAt)));
        scheduleDutyReminders(app);
    }

    /** 按值班轮期预先安排未来几次“值班下班时间”提醒（安静通知，不响铃、不全屏）。 */
    public static void scheduleDutyReminders(Context c) {
        Context app = c.getApplicationContext();
        AlarmManager am = (AlarmManager) app.getSystemService(Context.ALARM_SERVICE);
        if (am == null) return;
        for (int i = 0; i < DUTY_MAX; i++) {
            try {
                Intent old = new Intent(app, DutyReceiver.class).setAction(ACTION_DUTY_END);
                am.cancel(PendingIntent.getBroadcast(app, DUTY_BASE_REQ + i, old,
                        PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE));
            } catch (Exception ignored) {
            }
        }
        Store.State st = Store.get(app);
        
        ZoneId zone = ZoneId.systemDefault();
        LocalDate today = LocalDate.now(zone);
        long now = System.currentTimeMillis();
        int n = 0;
        for (int i = -1; i <= 400 && n < DUTY_MAX; i++) {
            LocalDate d = today.plusDays(i);
            if (st.dutyStart(d)<0) continue;
            long endAt = WorkPlan.at(d,st.dutyEnd(d));
            if (endAt <= now) continue;
            Intent intent = new Intent(app, DutyReceiver.class)
                    .setAction(ACTION_DUTY_END)
                    .putExtra("name", st.dutyTitle(d))
                    .putExtra("end", Shift.hhmm(st.dutyEnd(d) % 1440));
            PendingIntent pi = PendingIntent.getBroadcast(app, DUTY_BASE_REQ + n, intent,
                    PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
            try {
                boolean exact = Build.VERSION.SDK_INT < 31 || am.canScheduleExactAlarms();
                if (exact) {
                    am.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, endAt, pi);
                } else {
                    am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, endAt, pi);
                }
            } catch (Exception e) {
                try {
                    am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, endAt, pi);
                } catch (Exception ignored) {
                }
            }
            n++;
        }
    }

    public static void scheduleAt(Context c, int req, long at, String shiftCode, String label,
                                  boolean test, boolean snooze) {
        Context app = c.getApplicationContext();
        AlarmManager am = (AlarmManager) app.getSystemService(Context.ALARM_SERVICE);
        if (am == null) return;
        PendingIntent pi = firePi(app, req, shiftCode, label, test, snooze);
        boolean exact = false;
        try {
            exact = Build.VERSION.SDK_INT < 31 || am.canScheduleExactAlarms();
        } catch (Throwable ignored) {
        }
        if (exact) {
            try {
                Intent show = new Intent(app, MainActivity.class)
                        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TOP);
                PendingIntent showPi = PendingIntent.getActivity(app, 60000 + req, show,
                        PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
                am.setAlarmClock(new AlarmManager.AlarmClockInfo(at, showPi), pi);
                return;
            } catch (Throwable ignored) {
                Trace.write(app,Trace.ALARM,"系统闹钟排程失败，切换备用方式");
            }
        }
        try {
            if (exact) am.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, pi);
            else am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, pi);
        } catch (Throwable ignored) {
            try {
                am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, pi);
            } catch (Throwable ignored2) {
            }
        }
    }

    public static void scheduleTest(Context c, long delayMs) {
        scheduleAt(c, REQ_TEST, System.currentTimeMillis() + delayMs, null, "测试闹钟", true, false);
    }

    public static void scheduleSnooze(Context c, long delayMs, String shiftCode, String label) {
        scheduleAt(c, REQ_SNOOZE, System.currentTimeMillis() + delayMs, shiftCode,
                label == null ? "稍后提醒" : label, false, true);
    }

    private static PendingIntent firePi(Context app, int req, String shift, String label,
                                        boolean test, boolean snooze) {
        Intent i = new Intent(app, AlarmReceiver.class).setAction(ACTION_FIRE);
        i.putExtra("req", req);
        if (shift != null) i.putExtra(EXTRA_SHIFT, shift);
        if (label != null) i.putExtra(EXTRA_LABEL, label);
        if (test) i.putExtra(EXTRA_TEST, true);
        if (snooze) i.putExtra(EXTRA_SNOOZE, true);
        return PendingIntent.getBroadcast(app, req, i,
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
    }

    public static void ensureChannel(Context c) {
        if (Build.VERSION.SDK_INT < 26) return;
        NotificationManager nm = (NotificationManager) c.getSystemService(Context.NOTIFICATION_SERVICE);
        if (nm == null) return;
        if (nm.getNotificationChannel(CHANNEL_ID) == null) {
            NotificationChannel ch = new NotificationChannel(CHANNEL_ID, "响铃提醒",
                    NotificationManager.IMPORTANCE_HIGH);
            ch.setDescription("到点响铃、全屏提醒与稍后提醒");
            ch.setSound(null, null);
            ch.enableVibration(false);
            ch.setLockscreenVisibility(android.app.Notification.VISIBILITY_PUBLIC);
            nm.createNotificationChannel(ch);
        }
        if (nm.getNotificationChannel(ALARM_SOUND_CHANNEL_ID) == null) {
            NotificationChannel ch = new NotificationChannel(ALARM_SOUND_CHANNEL_ID, "闹钟响铃（备用）",
                    NotificationManager.IMPORTANCE_HIGH);
            ch.setDescription("后台无法播放闹钟时的响铃通知");
            AudioAttributes attrs = new AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_ALARM)
                    .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                    .build();
            Uri sound = RingtoneManager.getDefaultUri(RingtoneManager.TYPE_ALARM);
            if (sound != null) ch.setSound(sound, attrs);
            ch.enableVibration(true);
            ch.setVibrationPattern(new long[]{0, 600, 500, 600});
            ch.setLockscreenVisibility(android.app.Notification.VISIBILITY_PUBLIC);
            nm.createNotificationChannel(ch);
        }
        if (nm.getNotificationChannel(ATTENDANCE_CHANNEL_ID) == null) {
            NotificationChannel ch = new NotificationChannel(ATTENDANCE_CHANNEL_ID, "自动考勤",
                    NotificationManager.IMPORTANCE_LOW);
            ch.setDescription("自动考勤运行状态与上下班记录提醒");
            ch.setSound(null, null);
            ch.enableVibration(false);
            ch.setShowBadge(false);
            nm.createNotificationChannel(ch);
        }
    }
}
