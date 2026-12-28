package com.cindy.shiftalarm;

import java.time.LocalDate;
import java.util.*;
import org.json.*;

/** Each key is the first day not covered by that version of the cycle. */
final class PlanHistory {
    private final TreeMap<LocalDate, JSONObject> plans = new TreeMap<>();
    final Map<String, Shift> pinned = new HashMap<>();
    static JSONObject pack(Shift t) throws JSONException {
        return new JSONObject().put("code",t.code).put("name",t.name).put("short",t.shortLabel)
                .put("start",t.startMin).put("end",t.endMin).put("color",t.color).put("work",t.work);
    }
    private static Shift unpack(JSONObject o) {
        int color = o.optInt("color");
        int[] g = Shift.gradientFor(color);
        return new Shift(o.optString("code"),o.optString("name"),o.optString("short"),o.optInt("start"),
                o.optInt("end"),color,Shift.softFor(color),g[0],g[1],o.optBoolean("work"));
    }
    JSONObject prior(LocalDate d) {
        Map.Entry<LocalDate,JSONObject> e = plans.higherEntry(d);
        return e == null ? null : e.getValue();
    }
    Shift cycle(LocalDate d) {
        JSONObject p = prior(d);
        if (p == null) return null;
        JSONArray slots = p.optJSONArray("slots");
        int i = (int)Math.floorMod(d.toEpochDay()-p.optLong("anchor"),(long)slots.length());
        return unpack(slots.optJSONObject(i));
    }
    void remember(Store.State st, LocalDate today) {
        try {
            for (Map.Entry<String,String> e : st.overrides.entrySet()) {
                if (e.getKey().compareTo(today.toString()) < 0 && !pinned.containsKey(e.getKey()))
                    pinned.put(e.getKey(),unpack(pack(st.shiftById(e.getValue()))));
            }
            if (plans.containsKey(today)) return;
            JSONArray slots = new JSONArray();
            for (int i=0; i<st.cycle.length(); i++) slots.put(pack(st.shiftById(st.cycle.substring(i,i+1))));
            JSONObject plan = new JSONObject().put("slots",slots).put("anchor",st.anchor.toEpochDay())
                    .put("interval",st.dutyEnabled ? st.dutyInterval : 0).put("duty",st.dutyAnchor.toEpochDay())
                    .put("title",st.dutyName).put("tint",st.dutyColor).put("from",st.dutyHasTime ? st.dutyStartMin : -1)
                    .put("to",st.dutyEndMin);
            plans.put(today,plan);
        } catch (JSONException e) { throw new IllegalStateException(e); }
    }
    void save(JSONObject o) throws JSONException {
        JSONObject versions = new JSONObject(), overrides = new JSONObject();
        for (Map.Entry<LocalDate,JSONObject> e : plans.entrySet()) versions.put(e.getKey().toString(),e.getValue());
        for (Map.Entry<String,Shift> e : pinned.entrySet()) overrides.put(e.getKey(),pack(e.getValue()));
        o.put("history", versions).put("pastOverrides", overrides);
    }
    void load(JSONObject o) {
        JSONObject versions = o.optJSONObject("history"), overrides = o.optJSONObject("pastOverrides");
        if (versions != null) for (Iterator<String> it=versions.keys();it.hasNext();) {
            String k=it.next(); JSONObject p=versions.optJSONObject(k);
            if (p != null && p.optJSONArray("slots") != null && p.optJSONArray("slots").length()>0)
                plans.put(LocalDate.parse(k),p);
        }
        if (overrides != null) for (Iterator<String> it=overrides.keys();it.hasNext();) {
            String k=it.next(); pinned.put(k,unpack(overrides.optJSONObject(k)));
        }
    }
}
