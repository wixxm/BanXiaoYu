package com.cindy.shiftalarm;

import android.content.Context;
import android.location.Location;
import android.os.SystemClock;


/** Main-thread coordinator shared by service, passive fixes and alarm receiver. */
final class SmartChecks {
    private static SmartPolicy state=new SmartPolicy();
    private static Location firstLocation;
    private static long shift,entered,shiftEnd;
    private static double lat,lon;
    private static int radius;
    static boolean enabled(Context c){return c.getSharedPreferences("smart_attendance",0).getBoolean("enabled",true);}
    static void set(Context c,boolean on){
        c.getSharedPreferences("smart_attendance",0).edit().putBoolean("enabled",on).apply();
        reset();Trace.write(c,Trace.MOVE,"智能模式="+on);
        if(AttendanceService.isRunning())AttendanceService.planChanged();
        else if(AttendanceReceiver.enabled(c))AttendanceReceiver.rearm(c);
    }
    static void reset(){state=new SmartPolicy();firstLocation=null;entered=shift=0;}
    static boolean pending(){return state.candidate>=0;}
    static String pendingText(){return state.candidate==0?"离开待确认":state.candidate==1?"返回待确认":"";}
    static boolean monitoring(WorkPlan p,Store.AttRecord r,long now){
        return p.work && r!=null && r.in>0 && now>=r.in && now>=p.from && now<p.to && !r.waiting()
                && (r.out==0 || r.out<ShiftChecks.finishStart(p));
    }
    static boolean trip(Context c,Store.State st,java.time.LocalDate day,Store.AttRecord r,long now){
        return enabled(c) && st.attendanceOn && r!=null && r.out>0 && r.fieldEnd==0 && r==st.rawAttendance(day)
                && monitoring(new WorkPlan(st,day),r,now) && !ShiftChecks.alreadyOutside(new WorkPlan(st,day),AttendanceReceiver.outside(c));
    }
    private static void bind(Context c,Store.State st,WorkPlan p,Store.AttRecord r){
        long start=r==null?0:r.in;
        if(shift!=p.from || shiftEnd!=p.to || entered!=start || lat!=st.companyLat || lon!=st.companyLon || radius!=st.companyRadius){
            if(pending())Trace.write(c,Trace.VOTE,"班次或地点变化，清除待确认位置");
            reset();shift=p.from;shiftEnd=p.to;entered=start;lat=st.companyLat;lon=st.companyLon;radius=st.companyRadius;
        }
        expire(c);
    }
    private static void clearVote(){state.clearVote();firstLocation=null;}
    static void expire(Context c){
        if(pending() && (state.expired(SystemClock.elapsedRealtime()) || System.currentTimeMillis()>=state.deadline)){
            Trace.write(c,Trace.VOTE,pendingText()+" 超时，保留原记录");clearVote();
        }
    }
    static boolean movement(Context c,boolean fence){
        long now=System.currentTimeMillis();Store.State st=Store.get(c);
        WorkPlan p=new WorkPlan(st,WorkPlan.current(st,now));Store.AttRecord r=st.rawAttendance(p.day);
        if(!enabled(c)||!monitoring(p,r,now)||ShiftChecks.alreadyOutside(p,AttendanceReceiver.outside(c)))return false;
        bind(c,st,p,r);
        if(!state.trigger(SystemClock.elapsedRealtime(),fence))return false;
        if(r.out==0 || !state.far)state.burst(now,false);
        return true;
    }
    static boolean special(ShiftChecks.Phase phase){
        return phase==ShiftChecks.Phase.VERIFY || phase==ShiftChecks.Phase.NEAR || phase==ShiftChecks.Phase.FIELD;
    }
    static boolean valid(Context c,WorkPlan p,Store.AttRecord r,ShiftChecks.Phase phase,long now){
        if(!enabled(c)||!p.work||r==null||r.in==0)return false;
        if(phase==ShiftChecks.Phase.VERIFY)return pending() && now<=state.deadline;
        if(!monitoring(p,r,now) || now>=ShiftChecks.finishStart(p) || ShiftChecks.alreadyOutside(p,AttendanceReceiver.outside(c)))return false;
        if(phase==ShiftChecks.Phase.NEAR)return now<=state.followEnd+2000;
        return r.out>0;
    }
    static ShiftChecks next(Context c,long now){
        Store.State st=Store.get(c);long outside=AttendanceReceiver.outside(c);
        ShiftChecks original=ShiftChecks.next(st,now,outside);
        if(!enabled(c))return original;
        WorkPlan p=new WorkPlan(st,WorkPlan.current(st,now));Store.AttRecord r=st.rawAttendance(p.day);
        bind(c,st,p,r);
        if(r==null || r.in==0 || !p.work)return original;
        long at=state.confirmAt(now);
        if(at>0 && (original==null || at<=original.at))return new ShiftChecks(p,at,ShiftChecks.Phase.VERIFY);
        if(!monitoring(p,r,now) || ShiftChecks.alreadyOutside(p,outside) || now>=ShiftChecks.finishStart(p))return original;
        long burst=state.followAt(now);
        long field=SmartPolicy.awayAt(r.out,now,state.far);
        boolean near=burst>0 && (field==0 || burst<=field);
        long t=near?burst:field;
        if(t==0 || t>=ShiftChecks.finishStart(p) || (original!=null && original.at<=t))return original;
        return new ShiftChecks(p,t,near?ShiftChecks.Phase.NEAR:ShiftChecks.Phase.FIELD);
    }
    // Only validated samples can vote. Pending evidence is deliberately never persisted.
    static final class Punch {
        final long at;final Location loc;
        Punch(long at,Location loc){this.at=at;this.loc=loc;}
    }
    static Punch evaluate(Context c,WorkPlan p,Store.AttRecord r,int side,Location loc,long stamp,long elapsed,
                          long fix,float distance,String source,String quality){
        Store.State st=Store.get(c);
        if(!enabled(c) || r==null || r.in==0 || !p.work || stamp<r.in)return side<0?null:new Punch(stamp,loc);
        bind(c,st,p,r);
        long now=System.currentTimeMillis();
        int current=r.out==0?1:0;
        boolean open=monitoring(p,r,now);
        if(open && SmartPolicy.near(distance,radius) && (side>=0||"误差覆盖边界".equals(quality)) && state.burst(now,true))
            Trace.write(c,Trace.MOVE,"靠近公司边界，30秒检查至 "+Trace.time(state.followEnd));
        if(side>=0){
            boolean far=SmartPolicy.distant(distance,radius);
            if(state.far!=far)Trace.write(c,Trace.MOVE,far?"远离公司，降低外勤检查频率":"接近公司，恢复外勤检查频率");
            state.far=far;if(state.far)state.endBurst();
        }
        boolean returning=r.out>0 && now>=p.from && now<p.to;
        if(!pending() && !open && !returning && !r.waiting() && !(r.out==0 && now>=p.to && now<=p.to+6*ShiftChecks.MIN*60))
            return side<0?null:new Punch(stamp,loc);
        SmartPolicy.Decision vote=state.observe(current,side,fix,stamp,elapsed);
        String event=(current==1?"离开":"返回")+" 来源="+source+" 定位时刻="+Trace.time(stamp)+" ";
        switch(vote){
            case FIRST:
                firstLocation=new Location(loc);
                Trace.write(c,Trace.VOTE,event+"1/2 等待复核，暂不改考勤");return null;
            case EARLY:Trace.write(c,Trace.VOTE,event+"间隔不足15秒，保持1/2");return null;
            case VERIFIED:
                Punch result=new Punch(state.firstStamp,firstLocation);
                Trace.write(c,Trace.VOTE,event+"2/2 确认，采用="+Trace.time(result.at));
                clearVote();state.endBurst();return result;
            case CANCELLED:
                Trace.write(c,Trace.VOTE,event+"回到原侧，撤销候选");firstLocation=null;break;
            case UNCERTAIN:case DUPLICATE:
                if(pending())Trace.write(c,Trace.VOTE,event+quality+"，不计入有效次数");return null;
            default:break;
        }
        return new Punch(stamp,loc);
    }
}
