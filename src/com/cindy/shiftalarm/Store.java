package com.cindy.shiftalarm;

import android.content.Context;
import android.content.SharedPreferences;

import org.json.JSONArray;
import org.json.JSONObject;

import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;

/** 本地持久化：班次类型、排班周期、临时调班、闹钟规则、值班轮期、自动考勤。 */
public final class Store {
    private static final String PREFS = "shift_alarm_state";
    private static final String KEY = "state_v1";
    private static State cached;

    private Store() {}

    public static final class Template {
        public final String id, name, desc, cycle;

        Template(String id, String name, String desc, String cycle) {
            this.id = id;
            this.name = name;
            this.desc = desc;
            this.cycle = cycle;
        }

        public static final Template CUSTOM =
                new Template("custom", "自定义循环", "自己安排每天的班次，2–14 天循环", "");

        public static List<Template> presets() {
            List<Template> list = new ArrayList<>();
            list.add(new Template("four_three", "四班三倒",
                    "8 天循环 · 早 08:00 / 中 16:00 / 夜 00:00", "早早中中夜夜休休"));
            list.add(new Template("two_4", "白晚休休",
                    "4 天循环 · 两班倒，白班 08:00–20:00，晚班 20:00–次日 08:00", "白晚休休"));
            list.add(new Template("two_6", "两班倒 · 上四休二",
                    "6 天循环 · 白白晚晚休休", "白白晚晚休休"));
            list.add(new Template("day_shift", "长白班 · 上五休二",
                    "7 天循环 · 12 小时白班，周日、周一休息", "白白白白白休休"));
            return list;
        }
    }

    /** 一次到达（in）或离开（out）公司的打卡事件。 */
    public static class AttEvent {
        public String type; // "in" 到达公司，"out" 离开公司
        public long time;
        public double lat = Double.NaN, lon = Double.NaN;

        public AttEvent(String type, long time, double lat, double lon) {
            this.type = type;
            this.time = time;
            this.lat = lat;
            this.lon = lon;
        }
    }

    /** 一条考勤记录：上/下班时间、打卡位置，以及全天的到达/离开事件时间线。 */
    public static class AttRecord {
        public long in, out, fieldEnd;
        // One home break per shift. Keep the original company exit and return intact.
        public long homeAt, backAt, pauseLimit, lunchRangAt;
        public boolean ignoreLunch, leftHome;
        public long homeChangeAt;
        public boolean waiting() { return homeAt>0 && backAt==0; }
        public boolean paused(long now) { return waiting() && now>=homeAt && now<pauseLimit; }
        public long end() { return out>0 ? Math.max(Math.max(fieldEnd,out),waiting()?homeAt:0) : 0; }
        public double inLat = Double.NaN, inLon = Double.NaN;
        public double outLat = Double.NaN, outLon = Double.NaN;
        public final List<AttEvent> events = new ArrayList<>();
    }

    static JSONObject packRecord(AttRecord r) throws org.json.JSONException {
        JSONObject rec = new JSONObject();
        rec.put("in", r.in);
        rec.put("out", r.out);
        if(r.homeAt>0) rec.put("homeAt",r.homeAt).put("backAt",r.backAt).put("pauseLimit",r.pauseLimit).put("lunchRangAt",r.lunchRangAt);
        if(r.homeChangeAt>0) rec.put("homeChangeAt",r.homeChangeAt).put("leftHome",r.leftHome);
        if(r.ignoreLunch) rec.put("ignoreLunch",true);
        if(r.fieldEnd>0) rec.put("fieldEnd",r.fieldEnd);
        if (!Double.isNaN(r.inLat)) {
            rec.put("inLat", r.inLat);
            rec.put("inLon", r.inLon);
        }
        if (!Double.isNaN(r.outLat)) {
            rec.put("outLat", r.outLat);
            rec.put("outLon", r.outLon);
        }
        JSONArray evs = new JSONArray();
        for (AttEvent ev : r.events) {
            JSONObject eo = new JSONObject();
            eo.put("t", ev.type);
            eo.put("at", ev.time);
            if (!Double.isNaN(ev.lat)) {
                eo.put("lat", ev.lat);
                eo.put("lon", ev.lon);
            }
            evs.put(eo);
        }
        rec.put("events", evs);
        return rec;
    }
    static AttRecord unpackRecord(JSONObject rec) {
        AttRecord r = new AttRecord();
        r.in = rec.optLong("in", 0L);
        r.out = rec.optLong("out", 0L);
        r.fieldEnd = rec.optLong("fieldEnd",0);
        r.homeAt=rec.optLong("homeAt",0);
        r.backAt=rec.optLong("backAt",0);
        r.pauseLimit=rec.optLong("pauseLimit",0);
        r.lunchRangAt=rec.optLong("lunchRangAt",0);
        r.homeChangeAt=rec.optLong("homeChangeAt",0);
        r.leftHome=rec.optBoolean("leftHome",false);
        r.ignoreLunch=rec.optBoolean("ignoreLunch",false);
        r.inLat = rec.optDouble("inLat", Double.NaN);
        r.inLon = rec.optDouble("inLon", Double.NaN);
        r.outLat = rec.optDouble("outLat", Double.NaN);
        r.outLon = rec.optDouble("outLon", Double.NaN);
        JSONArray evs = rec.optJSONArray("events");
        if (evs != null) {
            for (int ei = 0; ei < evs.length(); ei++) {
                JSONObject eo = evs.optJSONObject(ei);
                if (eo == null) continue;
                String tp = eo.optString("t", "in");
                r.events.add(new AttEvent(tp, eo.optLong("at", 0L),
                        eo.optDouble("lat", Double.NaN), eo.optDouble("lon", Double.NaN)));
            }
        }
        return r;
    }

    public static class State {
        private final Context app;
        public String templateId;
        public String cycle;
        public LocalDate anchor;
        public final Map<String, String> overrides = new HashMap<>();
        public boolean workWake;
        public long skippedWake;
        final Map<String,Integer> leads = new HashMap<>();
        int leadFor(String key) { return leads.getOrDefault(key,lead); }
        final PlanHistory history = new PlanHistory();
        public String dutyTitle(LocalDate d) { JSONObject p=history.prior(d); return p==null ? dutyName : p.optString("title"); }
        public int dutyTint(LocalDate d) { JSONObject p=history.prior(d); return p==null ? dutyColor : p.optInt("tint"); }
        public int dutyStart(LocalDate d) {
            if (!isDutyDay(d)) return -1;
            JSONObject p=history.prior(d);
            return p==null ? (dutyHasTime ? dutyStartMin : -1) : p.optInt("from",-1);
        }
        public int dutyEnd(LocalDate d) { JSONObject p=history.prior(d); return p==null ? dutyEndMin : p.optInt("to"); }
        public String dutyPeriod(LocalDate d) {
            if (dutyStart(d)<0) return "";
            return Shift.hhmm(dutyStart(d)) + " – " + (dutyEnd(d)>=1440 ? "次日 " : "") + Shift.hhmm(dutyEnd(d));
        }
        public int lead;
        public boolean restWake;
        public int restTime;
        public String mode;
        public boolean vibrate;
        public boolean snooze;

        /** 班次类型（含名称、简称、时间、颜色）。 */
        public final List<Shift> types = new ArrayList<>();

        // 值班轮期
        public boolean dutyEnabled;
        public String dutyName = "上车值班";
        public int dutyInterval = 6;
        public LocalDate dutyAnchor = LocalDate.now();
        public int dutyColor = 0xFFE5484D;
        public boolean dutyHasTime;      // 是否为值班单独设置上下班时间
        public int dutyStartMin = 8 * 60;
        public int dutyEndMin = 17 * 60; // 可超过 1440 表示次日

        // 自动考勤
        public boolean attendanceOn;
        public boolean lunchEnabled, lunchAlarm=true;
        public double homeLat=Double.NaN, homeLon=Double.NaN;
        public int homeRadius=100, lunchFrom=690, lunchReturn=810, lunchLead=20;
        public boolean hasHome() { return Double.isFinite(homeLat) && Double.isFinite(homeLon); }
        public boolean overlaps(double lat,double lon,int radius) {
            if (!hasCompany()) return false;
            float[] distance=new float[1];
            android.location.Location.distanceBetween(lat,lon,companyLat,companyLon,distance);
            return distance[0]<=companyRadius+radius;
        }
        public boolean lunchReady() {
            return attendanceOn && lunchEnabled && hasCompany() && hasHome() && !overlaps(homeLat,homeLon,homeRadius);
        }
        public double companyLat = Double.NaN;
        public double companyLon = Double.NaN;
        public int companyRadius = 150;
        public int inside = -1; // -1 未知，0 范围外，1 范围内
        public String activeAttendanceDate; // 当前在手考勤归属日（yyyy-MM-dd），离开时更新这天的下班
        public final Map<String, AttRecord> attendance = new HashMap<>();

        State(Context app) {
            this.app = app.getApplicationContext();
        }

        // ------------------------------------------------------------ 班次类型

        public boolean hasType(String id) {
            if (id == null) return false;
            for (Shift s : types) {
                if (s.code.equals(id)) return true;
            }
            return false;
        }

        public Shift shiftById(String id) {
            if (id != null) {
                for (Shift s : types) {
                    if (s.code.equals(id)) return s;
                }
            }
            return restType();
        }

        public Shift restType() {
            for (Shift s : types) {
                if (!s.work) return s;
            }
            return types.isEmpty() ? Shift.fallback() : types.get(0);
        }

        public String cycleIdFor(LocalDate d) {
            String restId = restType().code;
            if (cycle == null || cycle.isEmpty()) return restId;
            long idx = ChronoUnit.DAYS.between(anchor, d);
            int i = (int) (((idx % cycle.length()) + cycle.length()) % cycle.length());
            String id = String.valueOf(cycle.charAt(i));
            return hasType(id) ? id : restId;
        }

        public Shift cycleShift(LocalDate d) {
            // 始终按当前周期（含当前起算日）计算，过去的日期也会随新排班自动重排。
            return shiftById(cycleIdFor(d));
        }

        public String overrideCode(LocalDate d) {
            Shift past = history.pinned.get(d.toString());
            return past != null ? past.code : overrides.get(d.toString());
        }

        public Shift shiftFor(LocalDate d) {
            Shift past = history.pinned.get(d.toString());
            if (past != null) return past;
            String ov = overrides.get(d.toString());
            if (ov != null && hasType(ov)) return shiftById(ov);
            return cycleShift(d);
        }

        public boolean isOverridden(LocalDate d) {
            return overrideCode(d) != null;
        }

        private String nextTypeId() {
            for (char ch : "ABCDEFGHIJKLMNOPQRSTUVWXYZabcdefghijklmnopqrstuvwxyz".toCharArray()) {
                String id = String.valueOf(ch);
                if (!hasType(id)) return id;
            }
            return null;
        }

        private static int[] normalizePeriod(boolean work, int rawStart, int rawEnd) {
            if (!work) return new int[]{0, 0};
            int start = ((rawStart % 1440) + 1440) % 1440;
            int endRaw = ((rawEnd % 1440) + 1440) % 1440;
            int end = endRaw <= start ? endRaw + 1440 : endRaw;
            return new int[]{start, end};
        }

        public Shift addType(String name, String shortLabel, int rawStart, int rawEnd, int color, boolean work) {
            String id = nextTypeId();
            if (id == null) return null;
            String n = name == null ? "" : name.trim();
            if (n.isEmpty()) n = "自定义班次";
            String sh = shortLabel == null ? "" : shortLabel.trim();
            if (sh.isEmpty()) sh = n.substring(0, 1);
            int[] p = normalizePeriod(work, rawStart, rawEnd);
            int[] g = Shift.gradientFor(color);
            Shift s = new Shift(id, n, sh, p[0], p[1], color, Shift.softFor(color), g[0], g[1], work);
            types.add(s);
            Shift.setRegistry(types);
            save();
            return s;
        }

        public boolean updateType(String id, String name, String shortLabel, int rawStart, int rawEnd,
                                  int color, boolean work) {
            Shift s = null;
            for (Shift t : types) {
                if (t.code.equals(id)) {
                    s = t;
                    break;
                }
            }
            if (s == null) return false;
            String n = name == null ? "" : name.trim();
            if (n.isEmpty()) n = "自定义班次";
            String sh = shortLabel == null ? "" : shortLabel.trim();
            if (sh.isEmpty()) sh = n.substring(0, 1);
            int[] p = normalizePeriod(work, rawStart, rawEnd);
            history.remember(this, LocalDate.now());
            s.name = n;
            s.shortLabel = sh;
            s.startMin = p[0];
            s.endMin = p[1];
            s.color = color;
            s.softColor = Shift.softFor(color);
            int[] g = Shift.gradientFor(color);
            s.gradStart = g[0];
            s.gradEnd = g[1];
            s.work = work;
            Shift.setRegistry(types);
            save();
            return true;
        }

        /**
         * 删除班次类型：至少保留一个工作班次和一个休息类型；
         * 周期和临时调班里引用到它的地方会替换成另一个可用类型。
         */
        public boolean deleteType(String id) {
            Shift target = null;
            for (Shift s : types) {
                if (s.code.equals(id)) {
                    target = s;
                    break;
                }
            }
            if (target == null || types.size() <= 1) return false;
            int workLeft = 0, restLeft = 0;
            for (Shift s : types) {
                if (s.code.equals(id)) continue;
                if (s.work) workLeft++;
                else restLeft++;
            }
            if (target.work && workLeft == 0) return false;
            if (!target.work && restLeft == 0) return false;

            String fallback = null;
            if (target.work) {
                for (Shift s : types) {
                    if (!s.code.equals(id) && !s.work) {
                        fallback = s.code;
                        break;
                    }
                }
            }
            if (fallback == null) {
                for (Shift s : types) {
                    if (!s.code.equals(id)) {
                        fallback = s.code;
                        break;
                    }
                }
            }
            if (fallback == null) return false;

            history.remember(this, LocalDate.now());
            if (cycle != null && target.code.length() > 0) {
                char oldC = target.code.charAt(0), newC = fallback.charAt(0);
                StringBuilder sb = new StringBuilder();
                for (int i = 0; i < cycle.length(); i++) {
                    char c = cycle.charAt(i);
                    sb.append(c == oldC ? newC : c);
                }
                cycle = sb.toString();
            }
            List<String> remove = new ArrayList<>();
            for (Map.Entry<String, String> e : overrides.entrySet()) {
                if (id.equals(e.getValue())) {
                    remove.add(e.getKey());
                }
            }
            for (String k : remove) overrides.remove(k);

            leads.remove(id);
            types.remove(target);
            // 清理模板引用：如果当前来自内置模板，周期里旧 id 已被替换
            Shift.setRegistry(types);
            save();
            return true;
        }

        public String templateName() {
            if (Template.CUSTOM.id.equals(templateId)) return Template.CUSTOM.name;
            for (Template t : Template.presets()) {
                if (t.id.equals(templateId)) return t.name;
            }
            return "自定义循环";
        }

        public void setOverride(LocalDate d, String code) {
            String key = d.toString();
            history.pinned.remove(key);
            if (code == null || !hasType(code) || code.equals(cycleIdFor(d))) {
                overrides.remove(key);
            } else {
                overrides.put(key, code);
            }
            save();
        }

        public void applyTemplate(Template t, String customCycle) {
            history.remember(this, LocalDate.now());
            templateId = t.id;
            String raw = (customCycle == null || customCycle.isEmpty()) ? t.cycle : customCycle;
            if (Template.CUSTOM.id.equals(t.id)) {
                cycle = raw;
            } else {
                String restId = restType().code;
                StringBuilder sb = new StringBuilder();
                for (int i = 0; i < raw.length(); i++) {
                    String id = String.valueOf(raw.charAt(i));
                    sb.append(hasType(id) ? id : restId);
                }
                cycle = sb.length() == 0 ? restId : sb.toString();
            }
            if (cycle == null || cycle.isEmpty()) cycle = restType().code;
            anchor = LocalDate.now();

            save();
        }

        public void setWorkWake(boolean v) {
            workWake = v;
            save();
        }

        public void setLead(int v) {
            lead = Math.max(15, Math.min(240, v));
            save();
        }

        public void setRestWake(boolean v) {
            restWake = v;
            save();
        }

        public void setRestTime(int v) {
            restTime = Math.max(300, Math.min(720, v));
            save();
        }

        public void setMode(String v) {
            mode = v;
            save();
        }

        public void setVibrate(boolean v) {
            vibrate = v;
            save();
        }

        public void setSnooze(boolean v) {
            snooze = v;
            save();
        }

        public boolean hasCompany() {
            return !Double.isNaN(companyLat) && !Double.isNaN(companyLon);
        }

        public boolean isDutyDay(LocalDate d) {
            JSONObject p = history.prior(d);
            if (p != null) {
                int n = p.optInt("interval");
                return n > 0 && Math.floorMod(d.toEpochDay()-p.optLong("duty"),(long)n)==0;
            }
            if (!dutyEnabled || dutyInterval <= 0) return false;
            long diff = ChronoUnit.DAYS.between(dutyAnchor, d);
            return Math.floorMod(diff, (long) dutyInterval) == 0;
        }

        public LocalDate nextDuty(LocalDate from) {
            if (!dutyEnabled || dutyInterval <= 0) return null;
            long diff = ChronoUnit.DAYS.between(dutyAnchor, from);
            long r = Math.floorMod(diff, (long) dutyInterval);
            long add = (dutyInterval - r) % dutyInterval;
            return from.plusDays(add);
        }

        final Journal journal=new Journal();
        public AttRecord attendanceOf(LocalDate d) {
            AttRecord edit=journal.edits.get(d);
            return edit==null ? rawAttendance(d) : edit.in>0 ? edit : null;
        }
        public AttRecord rawAttendance(LocalDate d) {
            return attendance.get(d.toString());
        }

        public AttRecord attendanceEnsure(LocalDate d) {
            String key = d.toString();
            AttRecord rec = attendance.get(key);
            if (rec == null) {
                rec = new AttRecord();
                attendance.put(key, rec);
            }
            return rec;
        }

        public List<LocalDate> attendanceDates() {
            List<LocalDate> list = new ArrayList<>();
            for (String k : attendance.keySet()) {
                try {
                    list.add(LocalDate.parse(k));
                } catch (Exception ignored) {
                }
            }
            for(LocalDate d:journal.edits.keySet()) if(!attendance.containsKey(d.toString())) list.add(d);
            list.removeIf(d->attendanceOf(d)==null);
            list.sort((a, b) -> b.compareTo(a));
            return list;
        }

        public String dutyRangeText() {
            if (!dutyHasTime) return "";
            if (dutyEndMin >= 1440) {
                return Shift.hhmm(dutyStartMin % 1440) + " – 次日 " + Shift.hhmm(dutyEndMin % 1440);
            }
            return Shift.hhmm(dutyStartMin % 1440) + " – " + Shift.hhmm(dutyEndMin % 1440);
        }

        /** 首页/排班摘要后缀：" · 08:00 – 17:00" 或不显示。 */
        public String dutyTimeSuffix() {
            String r = dutyRangeText();
            return r.isEmpty() ? "" : " · " + r;
        }

        public void setDuty(boolean enabled, String name, int interval, LocalDate anchor, int color) {
            setDuty(enabled, name, interval, anchor, color, dutyHasTime, dutyStartMin, dutyEndMin);
        }

        public void setDuty(boolean enabled, String name, int interval, LocalDate anchor, int color,
                            boolean hasTime, int rawStart, int rawEnd) {
            history.remember(this, LocalDate.now());
            dutyEnabled = enabled;
            String n = name == null ? "" : name.trim();
            dutyName = n.isEmpty() ? "值班" : n;
            dutyInterval = Math.max(1, Math.min(60, interval));
            dutyAnchor = anchor == null ? LocalDate.now() : anchor;
            dutyColor = color == 0 ? 0xFFE5484D : color;
            dutyHasTime = hasTime;
            int start = ((rawStart % 1440) + 1440) % 1440;
            int endRaw = ((rawEnd % 1440) + 1440) % 1440;
            dutyStartMin = start;
            dutyEndMin = endRaw <= start ? endRaw + 1440 : endRaw;
            save();
        }

        public void setAttendanceOn(boolean v) {
            attendanceOn = v;
            if (!v) inside = -1;
            save();
        }

        public void setCompany(double lat, double lon) {
            companyLat = lat;
            companyLon = lon;
            inside = -1;
            save();
        }

        public void setCompanyRadius(int r) {
            companyRadius = Math.max(50, Math.min(1000, r));
            save();
        }


        public void setInside(int v) {
            inside = v;
            save();
        }

        public void save() {
            try {
                JSONObject o = new JSONObject();
                o.put("templateId", templateId);
                o.put("cycle", cycle);
                o.put("anchor", anchor.toString());
                JSONObject ov = new JSONObject();
                for (Map.Entry<String, String> e : overrides.entrySet()) {
                    ov.put(e.getKey(), e.getValue());
                }
                o.put("overrides", ov);
                history.save(o);
                o.put("skippedWake", skippedWake);
                o.put("leads", new JSONObject(leads));
                o.put("workWake", workWake);
                o.put("lead", lead);
                o.put("restWake", restWake);
                o.put("restTime", restTime);
                o.put("mode", mode);
                o.put("vibrate", vibrate);
                o.put("snooze", snooze);
                JSONArray ta = new JSONArray();
                for (Shift t : types) {
                    ta.put(PlanHistory.pack(t));
                }
                o.put("types", ta);
                o.put("dutyEnabled", dutyEnabled);
                o.put("dutyName", dutyName);
                o.put("dutyInterval", dutyInterval);
                o.put("dutyAnchor", dutyAnchor.toString());
                o.put("dutyColor", dutyColor);
                o.put("dutyHasTime", dutyHasTime);
                o.put("dutyStartMin", dutyStartMin);
                o.put("dutyEndMin", dutyEndMin);
                o.put("attendanceOn", attendanceOn);
                o.put("lunchEnabled",lunchEnabled).put("lunchAlarm",lunchAlarm).put("homeRadius",homeRadius)
                        .put("lunchFrom",lunchFrom).put("lunchReturn",lunchReturn).put("lunchLead",lunchLead);
                if (hasHome()) o.put("homeLat",homeLat).put("homeLon",homeLon);
                if (!Double.isNaN(companyLat) && !Double.isNaN(companyLon)) {
                    o.put("companyLat", companyLat);
                    o.put("companyLon", companyLon);
                }
                o.put("companyRadius", companyRadius);
                o.put("inside", inside);
                if (activeAttendanceDate != null) o.put("activeAttendanceDate", activeAttendanceDate);
                JSONObject att = new JSONObject();
                for (Map.Entry<String, AttRecord> e : attendance.entrySet()) {
                    AttRecord r = e.getValue();
                    att.put(e.getKey(), packRecord(r));
                }
                o.put("attendance", att);
                o.put("journal",journal.encode());
                app.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
                        .edit().putString(KEY, o.toString()).apply();
            } catch (Exception error) {
                android.util.Log.e("ShiftAlarm","Cannot save local state",error);
            }
        }
    }

    private static String freeLetterId(List<Shift> list) {
        for (char ch : "ABCDEFGHIJKLMNOPQRSTUVWXYZabcdefghijklmnopqrstuvwxyz".toCharArray()) {
            String id = String.valueOf(ch);
            boolean used = false;
            for (Shift s : list) {
                if (s.code.equals(id)) {
                    used = true;
                    break;
                }
            }
            if (!used) return id;
        }
        return null;
    }

    private static void ensureBasicTypes(State s) {
        boolean hasWork = false, hasRest = false;
        for (Shift t : s.types) {
            if (t.work) hasWork = true;
            else hasRest = true;
        }
        if (!hasWork) {
            String id = freeLetterId(s.types);
            if (id != null) {
                int[] g = Shift.gradientFor(0xFF3B82F6);
                s.types.add(new Shift(id, "工作班", "工", 8 * 60, 16 * 60,
                        0xFF3B82F6, Shift.softFor(0xFF3B82F6), g[0], g[1], true));
            }
        }
        if (!hasRest) {
            String id = freeLetterId(s.types);
            if (id != null) {
                int[] g = Shift.gradientFor(0xFF1FA97A);
                s.types.add(new Shift(id, "休息", "休", 0, 0,
                        0xFF1FA97A, Shift.softFor(0xFF1FA97A), g[0], g[1], false));
            }
        }
    }

    public static synchronized State get(Context c) {
        if (cached != null) return cached;
        Context app = c.getApplicationContext();
        State s = new State(app);
        SharedPreferences sp = app.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
        String json = sp.getString(KEY, null);
        boolean ok = false;
        if (json != null) {
            try {
                JSONObject o = new JSONObject(json);
                s.templateId = o.optString("templateId", "four_three");
                s.cycle = o.optString("cycle", "早早中中夜夜休休");
                s.anchor = LocalDate.parse(o.optString("anchor", LocalDate.now().toString()));

                // 班次类型
                JSONArray ta = o.optJSONArray("types");
                if (ta != null) {
                    for (int i = 0; i < ta.length(); i++) {
                        JSONObject to = ta.optJSONObject(i);
                        if (to == null) continue;
                        String code = to.optString("code", "");
                        if (code.isEmpty() || s.hasType(code)) continue;
                        String nm = to.optString("name", "班次");
                        String sh = to.optString("short", "");
                        if (sh.isEmpty()) sh = nm.substring(0, 1);
                        boolean work = to.optBoolean("work", true);
                        int start = to.optInt("start", 480);
                        int end = to.optInt("end", 960);
                        if (work) {
                            int startN = ((start % 1440) + 1440) % 1440;
                            int endRaw = ((end % 1440) + 1440) % 1440;
                            start = startN;
                            end = endRaw <= start ? endRaw + 1440 : endRaw;
                        } else {
                            start = 0;
                            end = 0;
                        }
                        int color = to.optInt("color", 0xFF3B82F6);
                        int[] g = Shift.gradientFor(color);
                        s.types.add(new Shift(code, nm, sh, start, end, color,
                                Shift.softFor(color), g[0], g[1], work));
                    }
                }
                if (s.types.isEmpty()) s.types.addAll(Shift.defaultTypes());
                ensureBasicTypes(s);
                Shift.setRegistry(s.types);

                // 清理周期里已不存在的班次
                if (s.cycle == null || s.cycle.isEmpty()) s.cycle = "早早中中夜夜休休";
                String restId = s.restType().code;
                StringBuilder sb = new StringBuilder();
                for (int i = 0; i < s.cycle.length(); i++) {
                    String id = String.valueOf(s.cycle.charAt(i));
                    sb.append(s.hasType(id) ? s.cycle.charAt(i) : restId.charAt(0));
                }
                s.cycle = sb.toString();

                JSONObject ov = o.optJSONObject("overrides");
                if (ov != null) {
                    Iterator<String> it = ov.keys();
                    while (it.hasNext()) {
                        String k = it.next();
                        String v = ov.optString(k);
                        if (s.hasType(v)) s.overrides.put(k, v);
                    }
                }
                s.history.load(o);
                s.skippedWake = o.optLong("skippedWake",0);
                JSONObject leads=o.optJSONObject("leads");
                if(leads!=null) for(Iterator<String> it=leads.keys();it.hasNext();) {
                    String key=it.next(); int n=leads.optInt(key);
                    if(n>=15 && n<=240) s.leads.put(key,n);
                }
                s.workWake = o.optBoolean("workWake", true);
                s.lead = o.optInt("lead", 90);
                s.restWake = o.optBoolean("restWake", true);
                s.restTime = o.optInt("restTime", 510);
                s.mode = o.optString("mode", "standard");
                s.vibrate = o.optBoolean("vibrate", true);
                s.snooze = o.optBoolean("snooze", true);
                s.dutyEnabled = o.optBoolean("dutyEnabled", false);
                s.dutyName = o.optString("dutyName", "上车值班");
                s.dutyInterval = o.optInt("dutyInterval", 6);
                String da = o.optString("dutyAnchor", null);
                try {
                    s.dutyAnchor = da == null ? LocalDate.now() : LocalDate.parse(da);
                } catch (Exception e) {
                    s.dutyAnchor = LocalDate.now();
                }
                s.dutyColor = o.optInt("dutyColor", 0xFFE5484D);
                s.dutyHasTime = o.optBoolean("dutyHasTime", false);
                int dsm = ((o.optInt("dutyStartMin", 8 * 60) % 1440) + 1440) % 1440;
                int dem = ((o.optInt("dutyEndMin", 17 * 60) % 1440) + 1440) % 1440;
                s.dutyStartMin = dsm;
                s.dutyEndMin = dem <= dsm ? dem + 1440 : dem;
                s.attendanceOn = o.optBoolean("attendanceOn", false);
                s.lunchEnabled=o.optBoolean("lunchEnabled",false);
                s.lunchAlarm=o.optBoolean("lunchAlarm",true);
                s.homeLat=o.optDouble("homeLat",Double.NaN);
                s.homeLon=o.optDouble("homeLon",Double.NaN);
                s.homeRadius=o.optInt("homeRadius",100);
                s.lunchFrom=o.optInt("lunchFrom",690);
                s.lunchReturn=o.optInt("lunchReturn",810);
                s.lunchLead=o.optInt("lunchLead",20);
                s.companyLat = o.optDouble("companyLat", Double.NaN);
                s.companyLon = o.optDouble("companyLon", Double.NaN);
                s.companyRadius = o.optInt("companyRadius", 150);
                s.inside = o.optInt("inside", -1);
                s.activeAttendanceDate = o.optString("activeAttendanceDate", null);
                s.journal.load(o.optJSONObject("journal"));
                JSONObject att = o.optJSONObject("attendance");
                if (att != null) {
                    Iterator<String> ait = att.keys();
                    while (ait.hasNext()) {
                        String k = ait.next();
                        JSONObject rec = att.optJSONObject(k);
                        if (rec != null) {
                            s.attendance.put(k, unpackRecord(rec));
                        }
                    }
                }
                if (s.anchor == null) s.anchor = LocalDate.now();
                ok = true;
            } catch (Exception ignored) {
            }
        }
        if (!ok) {
            s.templateId = "four_three";
            s.cycle = "早早中中夜夜休休";
            s.anchor = LocalDate.now();
            s.types.clear();
            s.types.addAll(Shift.defaultTypes());
            Shift.setRegistry(s.types);
            s.workWake = true;
            s.lead = 90;
            s.restWake = true;
            s.restTime = 510;
            s.mode = "standard";
            s.vibrate = true;
            s.snooze = true;
            s.dutyEnabled = false;
            s.dutyName = "上车值班";
            s.dutyInterval = 6;
            s.dutyAnchor = LocalDate.now();
            s.dutyColor = 0xFFE5484D;
            s.dutyHasTime = false;
            s.dutyStartMin = 8 * 60;
            s.dutyEndMin = 17 * 60;
            s.attendanceOn = false;
            s.companyLat = Double.NaN;
            s.companyLon = Double.NaN;
            s.companyRadius = 150;
            s.inside = -1;
            s.activeAttendanceDate = null;
            s.save();
        }
        Shift.setRegistry(s.types);
        cached = s;
        return s;
    }

    public static String modeLabel(String mode) {
        if ("gentle".equals(mode)) return "温和";
        if ("strong".equals(mode)) return "强力";
        return "标准";
    }

    public static String modeDesc(String mode) {
        if ("gentle".equals(mode)) return "铃声慢慢变响，轻点「我醒了」即可关闭，适合浅眠的人。";
        if ("strong".equals(mode)) return "铃声更快变响并持续震动，需要连续答对 3 道算术题才能关闭。";
        return "铃声渐强，答对 1 道算术题即可关闭，兼顾效果与体验。";
    }
}
