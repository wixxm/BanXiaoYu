package com.cindy.shiftalarm;

/** Filter by monotonic fix time. A marginal inside fix never starts a shift on its own. */
final class TrackingPolicy {
    private long latest=-1, pending=-1;
    private String reason="";
    String reason(){return reason;}
    private int reject(String why){reason=why;return -1;}
    int sample(long elapsed,long fix,float distance,float radius,float accuracy,int previous){
        if(fix<=latest)return reject("重复或乱序");
        if(fix>elapsed+1000 || elapsed-fix>45_000L)return reject("时间无效或超过45秒");
        if(!Float.isFinite(distance)||!Float.isFinite(accuracy)||accuracy<=0)return reject("无有效精度");
        latest=fix;
        float edge=distance-radius;
        if(Math.abs(edge)<=Math.max(10,accuracy))return reject("误差覆盖边界");
        if(accuracy>Math.min(100,radius*.7f)&&(edge<0||(previous==1&&edge<1000)))return reject("精度不足");
        reason=edge<0?"范围内":"范围外";
        return edge<0?1:0;
    }
    // Only for arrival. A later, independently timed strict fix must corroborate the first.
    long confirmedTime(long fix,int side,float distance,float radius,float accuracy,boolean arrival){
        if(!arrival || (pending>=0 && fix-pending>300_000L)) pending=-1;
        if(!arrival || fix!=latest || (side<0 && !"误差覆盖边界".equals(reason)))return fix;
        if(side==0 || distance>=radius){pending=-1;return fix;}
        if(side==1){
            long time=pending>=0 && fix-pending>=10_000L ? pending : fix;
            pending=-1;return time;
        }
        if(pending<0 && "误差覆盖边界".equals(reason) && distance<=radius*.80f
                && accuracy<=Math.min(70,radius*.50f) && radius-distance>=accuracy*.65f){
            pending=fix;reason="范围内待复核";
        }
        return fix;
    }
    void reset(){pending=latest=-1;}
}
