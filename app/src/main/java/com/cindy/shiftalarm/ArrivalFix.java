package com.cindy.shiftalarm;

import android.content.Context;
import android.location.Location;
import android.os.SystemClock;
import java.time.LocalDate;

/** Shared by the foreground service and the cold-start receiver on the main thread. */
final class ArrivalFix {
    private static final TrackingPolicy policy=new TrackingPolicy();
    private static Location candidate;
    private static long shiftStart;
    private static double lat,lon;
    private static int radius;
    static void reset(){policy.reset();candidate=null;SmartChecks.reset();}
    static final class Result {
        final long stamp;
        final boolean waitForGps;
        Result(long time,boolean wait){stamp=time;waitForGps=wait;}
    }
    static Result accept(Context c,Location loc,String source){
        if(loc==null || !loc.hasAccuracy()){
            Trace.write(c,Trace.LOC,source+" 无有效位置或缺少精度");return null;
        }
        Store.State st=Store.get(c);
        long now=System.currentTimeMillis(),elapsed=SystemClock.elapsedRealtime();
        long fix=loc.getElapsedRealtimeNanos()/1000000L;
        long stamp=now-Math.max(0,elapsed-fix);
        LocalDate day=WorkPlan.current(st,now);
        WorkPlan plan=new WorkPlan(st,day);
        Store.AttRecord rec=st.rawAttendance(day);
        if(shiftStart!=plan.from || lat!=st.companyLat || lon!=st.companyLon || radius!=st.companyRadius){
            reset();shiftStart=plan.from;lat=st.companyLat;lon=st.companyLon;radius=st.companyRadius;
        }
        float[] result=new float[1];
        Location.distanceBetween(loc.getLatitude(),loc.getLongitude(),lat,lon,result);
        float distance=result[0], accuracy=loc.getAccuracy();
        int side=policy.sample(elapsed,fix,distance,radius,accuracy,st.inside);
        boolean arriving=plan.work && (rec==null || rec.in==0) && stamp>=plan.from && now<=plan.from+5*ShiftChecks.MIN;
        long first=policy.confirmedTime(fix,side,distance,radius,accuracy,arriving);
        if(!arriving || side==0 || distance>=radius || (candidate!=null && elapsed-candidate.getElapsedRealtimeNanos()/1000000L>300000))candidate=null;
        if("范围内待复核".equals(policy.reason())) candidate=new Location(loc);
        String provider="gps".equals(loc.getProvider())?"GPS":"network".equals(loc.getProvider())?"网络":"其他";
        Trace.write(c,Trace.LOC,source+"/"+provider+" 距公司="+Math.round(distance)+"m 半径="+radius+"m 精度="+Math.round(accuracy)+"m 样本年龄="+(elapsed-fix)+"ms 判定="+policy.reason());
        SmartChecks.Punch vote=SmartChecks.evaluate(c,plan,rec,side,loc,stamp,elapsed,fix,distance,source,policy.reason());
        if(vote==null)return null;
        Location chosen=vote.loc;
        long punch=vote.at;
        if(side==1 && first<fix && candidate!=null && candidate.getElapsedRealtimeNanos()/1000000L==first
                && now-(elapsed-first)>=plan.from){
            chosen=candidate;punch=now-(elapsed-first);
            Trace.write(c,Trace.ATT,"二次确认通过 首次可信位置="+Trace.time(punch));
        }
        candidate=null;
        AttendanceEngine.handleLocation(c,chosen,side,punch);
        // A confirming outside fix can also be the first fix at home during lunch.
        if(side==0 && punch!=stamp && st.lunchReady())AttendanceEngine.handleLocation(c,loc,side,stamp);
        AttendanceReceiver.rememberOutside(c,side,stamp);
        return new Result(stamp,arriving && side==0 && !"GPS".equals(provider));
    }
}
