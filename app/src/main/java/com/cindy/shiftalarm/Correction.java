package com.cindy.shiftalarm;

import java.time.*;
import java.util.*;

/** Edits operate on a copy. Manual timestamps never acquire coordinates from a different fix. */
final class Correction {
    final List<Store.AttEvent> events=new ArrayList<>();
    long home,back,field;
    Correction(Store.AttRecord source) {
        for(Store.AttEvent e:AttendanceStats.eventsOf(source)) events.add(new Store.AttEvent(e.type,e.time,e.lat,e.lon));
        if(source!=null) {
            home=source.homeAt;back=source.backAt;field=source.fieldEnd;
        }
    }
    void append(String type,long time) { events.add(new Store.AttEvent(type,time,Double.NaN,Double.NaN)); }
    void change(int i,long at) {
        Store.AttEvent event=events.get(i);
        if(event.time==at)return;
        if(i>0 && event.time==back && "in".equals(event.type))back=at;
        if(event.time==home && "out".equals(event.type))home=at;
        event.time=at;event.lat=event.lon=Double.NaN;
    }
    void removeGap(int index) {
        if(index<1 || index%2==0 || index+1>=events.size())return;
        if(home>0 && back==events.get(index+1).time)home=back=0;
        events.remove(index+1);events.remove(index);
    }
    Store.AttRecord finish(long now,Store.AttRecord previous,Store.AttRecord next) {
        if(events.size()<2 || events.size()%2!=0)throw new IllegalArgumentException("请补齐上下班时间");
        long start=events.get(0).time,exit=events.get(events.size()-1).time;
        if(field!=0 && field<exit)throw new IllegalArgumentException("外勤结束时间早于离开公司，请调整或移除外勤结束时间");
        long end=Math.max(exit,field);
        if(end>now)throw new IllegalArgumentException("只能记录已经发生的时间");
        if(end-start>24*WorkReport.H)throw new IllegalArgumentException("单次班次不能超过 24 小时");
        if((previous!=null && previous.end()>start) || (next!=null && next.in>0 && next.in<end))
            throw new IllegalArgumentException("与相邻班次的考勤时间重叠");
        boolean validLunch=home==0 && back==0;
        Store.AttRecord r=new Store.AttRecord();
        long last=0;
        for(int i=0;i<events.size();i++) {
            Store.AttEvent e=events.get(i);
            if(e.time<=last || !(i%2==0?"in":"out").equals(e.type))
                throw new IllegalArgumentException("请按时间先后排列进出记录，跨夜时选择次日");
            if(i>0 && i%2==0 && home>=last && back==e.time && back>home)validLunch=true;
            last=e.time;r.events.add(new Store.AttEvent(e.type,e.time,e.lat,e.lon));
        }
        if(!validLunch)throw new IllegalArgumentException("午休未结束，请补记返岗或移除午休");
        r.in=start;r.out=exit;r.fieldEnd=field;r.homeAt=home;r.backAt=back;r.pauseLimit=end;
        r.inLat=events.get(0).lat;r.inLon=events.get(0).lon;
        r.outLat=events.get(events.size()-1).lat;r.outLon=events.get(events.size()-1).lon;
        return r;
    }
}
