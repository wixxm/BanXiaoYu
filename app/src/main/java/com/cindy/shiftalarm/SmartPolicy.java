package com.cindy.shiftalarm;

/** All event times are milliseconds. Slots use wall time, evidence and motion use elapsed time. */
final class SmartPolicy {
    static final long MIN=60_000, GAP=15_000, TTL=2*MIN, STEP=30_000;
    enum Decision { STEADY, FIRST, EARLY, VERIFIED, CANCELLED, UNCERTAIN, DUPLICATE }
    int candidate=-1;
    long first, firstStamp, lastFix=-1, deadline, followStart, followEnd, nextBurst;
    boolean far;
    private long lastMotion=-1,lastFence=-1;
    void clearVote(){candidate=-1;first=firstStamp=deadline=0;}
    void endBurst(){followStart=followEnd=0;}
    boolean expired(long elapsed){return candidate>=0 && elapsed-first>TTL;}
    Decision observe(int current,int side,long fix,long stamp,long elapsed){
        if(expired(elapsed))clearVote();
        if(side<0)return Decision.UNCERTAIN;
        if(fix<=lastFix)return Decision.DUPLICATE;
        lastFix=fix;
        if(side==current){
            boolean had=candidate>=0;clearVote();return had?Decision.CANCELLED:Decision.STEADY;
        }
        if(side!=candidate){
            candidate=side;first=fix;firstStamp=stamp;deadline=stamp+TTL;
            return Decision.FIRST;
        }
        if(fix-first<GAP)return Decision.EARLY;
        return Decision.VERIFIED;
    }
    boolean trigger(long elapsed,boolean fence){
        if(fence){if(lastFence>=0 && elapsed-lastFence<STEP)return false;lastFence=elapsed;}
        else{if(lastMotion>=0 && elapsed-lastMotion<5*MIN)return false;lastMotion=elapsed;}
        return true;
    }
    boolean burst(long now,boolean edge){
        // Reaching the boundary may extend an existing motion window, never reset its anchor.
        if(edge && now<followEnd && followEnd<followStart+5*MIN){followEnd=followStart+5*MIN;return true;}
        if(now<nextBurst || now<followEnd)return false;
        followStart=now;followEnd=now+(edge?5:2)*MIN;nextBurst=now+10*MIN;return true;
    }
    long confirmAt(long after){
        if(candidate<0 || after>=deadline)return 0;
        long at=ShiftChecks.slot(firstStamp+STEP,STEP,after);
        return at<=deadline?at:0;
    }
    long followAt(long after){
        if(after>=followEnd)return 0;
        long at=ShiftChecks.slot(followStart+STEP,STEP,after);
        return at<=followEnd?at:0;
    }
    static long awayAt(long exit,long after,boolean far){
        if(exit<=0 || after<exit)return 0;
        if(far)return ShiftChecks.slot(exit+12*MIN,12*MIN,after);
        if(after<exit+20*MIN)return ShiftChecks.slot(exit+2*MIN,2*MIN,after);
        return ShiftChecks.slot(exit+25*MIN,5*MIN,after);
    }
    static boolean near(float distance,float radius){
        return Float.isFinite(distance) && Math.abs(distance-radius)<=Math.max(25,Math.min(100,radius*.4f));
    }
    static boolean distant(float distance,float radius){return distance>=radius+1000;}

    /** Accelerometer fallback: require repeated impulses separated by quiet periods. */
    static final class Steps {
        private long first=-1,previous=-1;
        private int count;
        private boolean high;
        boolean sample(long ms,float norm){
            boolean impulse=Math.abs(norm-9.81f)>1.65f;
            boolean rising=impulse&&!high;high=impulse;
            if(!rising || previous>=0 && ms-previous<250)return false;
            if(previous<0 || ms-previous>2200 || ms-first>11000){first=ms;count=0;}
            previous=ms;count++;
            if(count<6 || ms-first<3000)return false;
            previous=-1;return true;
        }
    }
}
