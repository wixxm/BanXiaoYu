package com.cindy.shiftalarm;

import java.time.LocalDate;
import java.util.*;
import org.json.*;

/** Optional data. Location updates always write to Store.attendance, never to this overlay. */
final class Journal {
    static final class Entry {
        final String name;
        final long cents;
        Entry(String name,long cents) {this.name=name;this.cents=cents;}
    }
    int cycleDay=1;
    final Map<LocalDate,Store.AttRecord> edits=new HashMap<>();
    final Map<LocalDate,String> notes=new HashMap<>();
    final Map<LocalDate,List<Entry>> income=new TreeMap<>();
    long amount(LocalDate date) {
        long sum=0;
        for(Entry item:income.getOrDefault(date,Collections.emptyList()))sum+=item.cents;
        return sum;
    }
    long total(LocalDate start,LocalDate end) {
        long sum=0;
        for(LocalDate date:income.keySet()) if(!date.isBefore(start) && date.isBefore(end))sum+=amount(date);
        return sum;
    }
    void restore(LocalDate date) {edits.remove(date);notes.remove(date);}
    JSONObject encode() throws JSONException {
        JSONObject root=new JSONObject(), changes=new JSONObject(), payments=new JSONObject();
        for(Map.Entry<LocalDate,Store.AttRecord> e:edits.entrySet()) {
            JSONObject rec=Store.packRecord(e.getValue());
            rec.put("note",notes.getOrDefault(e.getKey(),""));
            changes.put(e.getKey().toString(),rec);
        }
        for(Map.Entry<LocalDate,List<Entry>> e:income.entrySet()) {
            JSONArray items=new JSONArray();
            for(Entry item:e.getValue())items.put(new JSONObject().put("name",item.name).put("cents",item.cents));
            payments.put(e.getKey().toString(),items);
        }
        return root.put("cycle",cycleDay).put("edits",changes).put("income",payments);
    }
    void load(JSONObject root) {
        if(root==null)return;
        cycleDay=Math.min(31,Math.max(1,root.optInt("cycle",1)));
        JSONObject changes=root.optJSONObject("edits"),payments=root.optJSONObject("income");
        if(changes!=null)for(Iterator<String> it=changes.keys();it.hasNext();) {
            String key=it.next();
            try {
                LocalDate d=LocalDate.parse(key);
                JSONObject rec=changes.optJSONObject(key);
                if(rec==null || !rec.has("in"))continue;
                edits.put(d,Store.unpackRecord(rec));notes.put(d,rec.optString("note",""));
            }catch(RuntimeException ignored) { /* Ignore only the invalid day. */ }
        }
        if(payments!=null)for(Iterator<String> it=payments.keys();it.hasNext();) {
            String key=it.next();
            try {
                LocalDate d=LocalDate.parse(key);JSONArray list=payments.optJSONArray(key);
                if(list==null)continue;
                List<Entry> items=new ArrayList<>();
                for(int i=0;i<list.length();i++) {
                    JSONObject item=list.optJSONObject(i);
                    if(item!=null && item.optLong("cents",-1)>=0)items.add(new Entry(item.optString("name","收入"),item.optLong("cents")));
                }
                if(!items.isEmpty())income.put(d,items);
            }catch(RuntimeException ignored) { /* Keep the remaining days. */ }
        }
    }
}
