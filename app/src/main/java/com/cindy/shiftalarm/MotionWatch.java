package com.cindy.shiftalarm;

import android.app.PendingIntent;
import android.content.*;
import android.content.pm.PackageManager;
import android.hardware.*;
import android.location.LocationManager;
import android.os.*;

/** A sensor or system proximity alert can request a fresh fix, never enter a punch. */
final class MotionWatch implements SensorEventListener {
    static final String FENCE="com.cindy.shiftalarm.COMPANY_FENCE";
    private final Context app;
    private final SensorManager sensors;
    private final Handler main=new Handler(Looper.getMainLooper());
    private final LocationManager locations;
    private boolean started,armed,accelerometer,proximity,mainPending;
    private double lat,lon;
    private int radius;
    private long until,lastSuppression;
    private boolean permission;
    private SmartPolicy.Steps steps;
    private final Runnable rearm=this::arm;
    private final Runnable endShift=this::stop;
    private final TriggerEventListener movement=new TriggerEventListener(){
        @Override public void onTrigger(TriggerEvent event){
            main.post(()->{
                if(!started)return;
                armed=false;trigger("显著运动",false);
                if(started){mainPending=true;main.postDelayed(rearm,5*SmartPolicy.MIN);}
            });
        }
    };
    MotionWatch(Context c){
        app=c.getApplicationContext();sensors=app.getSystemService(SensorManager.class);
        locations=app.getSystemService(LocationManager.class);
    }
    private PendingIntent intent(){
        Intent target=new Intent(app,AttendanceReceiver.class).setAction(FENCE);
        int flags=PendingIntent.FLAG_UPDATE_CURRENT;
        if(Build.VERSION.SDK_INT>=31)flags|=PendingIntent.FLAG_MUTABLE;
        return PendingIntent.getBroadcast(app,7202,target,flags);
    }
    void sync(){
        Store.State st=Store.get(app);long now=System.currentTimeMillis();
        WorkPlan p=new WorkPlan(st,WorkPlan.current(st,now));
        if(!SmartChecks.enabled(app) || !AttendanceReceiver.enabled(app) || !SmartChecks.monitoring(p,st.rawAttendance(p.day),now)
                || ShiftChecks.alreadyOutside(p,AttendanceReceiver.outside(app))){stop();return;}
        boolean allowed=LocationHelper.hasBackgroundPermission(app) && app.checkSelfPermission(android.Manifest.permission.ACCESS_FINE_LOCATION)==PackageManager.PERMISSION_GRANTED;
        if(started && lat==st.companyLat && lon==st.companyLon && radius==st.companyRadius && until==p.to && permission==allowed)return;
        stop();lat=st.companyLat;lon=st.companyLon;radius=st.companyRadius;until=p.to;permission=allowed;
        started=true;steps=new SmartPolicy.Steps();arm();
        main.postDelayed(endShift,Math.max(1,until-now));
        if(allowed && locations!=null){
            try{
                locations.addProximityAlert(lat,lon,radius,Math.max(1,until-now),intent());proximity=true;
            }catch(RuntimeException e){Trace.write(app,Trace.MOVE,"系统围栏不可用 "+e.getClass().getSimpleName());}
        }
        Trace.write(app,Trace.MOVE,"开始班中感知 "+status());
    }
    String status(){
        if(!started)return "到岗后按班次启用";
        String type=accelerometer?"持续移动感知":armed?"显著运动感知":mainPending?"运动冷却中":"无可用运动传感器";
        return type+(proximity?" · 已请求系统围栏":" · 定位判界");
    }
    private void arm(){
        mainPending=false;
        if(!started || sensors==null || armed || accelerometer)return;
        if(System.currentTimeMillis()>=until){stop();return;}
        try{
            Sensor significant=sensors.getDefaultSensor(Sensor.TYPE_SIGNIFICANT_MOTION);
            if(significant!=null)armed=sensors.requestTriggerSensor(movement,significant);
        }catch(RuntimeException ignored){}
        if(!armed)try{
            Sensor accel=sensors.getDefaultSensor(Sensor.TYPE_ACCELEROMETER);
            if(accel!=null)accelerometer=sensors.registerListener(this,accel,200_000,2_000_000,main);
        }catch(RuntimeException ignored){}
    }
    @Override public void onAccuracyChanged(Sensor sensor,int accuracy){}
    @Override public void onSensorChanged(SensorEvent e){
        if(!started || !accelerometer)return;
        long stamp=e.timestamp/1_000_000L;
        if(SystemClock.elapsedRealtime()-stamp>15000)return;
        float x=e.values[0],y=e.values[1],z=e.values[2];
        if(steps.sample(stamp,(float)Math.sqrt(x*x+y*y+z*z)))trigger("持续移动",false);
    }
    void fence(boolean entering){
        if(!started || !proximity)return;
        int side=Store.get(app).inside;
        if((entering?1:0)==side && !SmartChecks.pending()){
            Trace.write(app,Trace.MOVE,"围栏状态与考勤一致，不重复检查");return;
        }
        trigger(entering?"围栏进入":"围栏离开",true);
    }
    private void trigger(String reason,boolean fence){
        if(!started)return;
        if(!AttendanceReceiver.enabled(app)||System.currentTimeMillis()>=until){stop();return;}
        if(!SmartChecks.movement(app,fence)){
            long now=SystemClock.elapsedRealtime();
            if(lastSuppression==0 || now-lastSuppression>=60_000){
                Trace.write(app,Trace.MOVE,reason+" 已合并（冷却或时段限制）");lastSuppression=now;
            }
            return;
        }
        Trace.write(app,Trace.MOVE,reason+" 触发位置检查");AttendanceService.motion(reason);
    }
    void stop(){
        if(!started)return;
        started=false;main.removeCallbacks(endShift);main.removeCallbacks(rearm);mainPending=false;
        if(armed)try{sensors.cancelTriggerSensor(movement,null);}catch(RuntimeException ignored){}
        if(accelerometer)try{sensors.unregisterListener(this);}catch(RuntimeException ignored){}
        if(proximity)try{locations.removeProximityAlert(intent());}catch(RuntimeException ignored){}
        armed=accelerometer=proximity=false;
        Trace.write(app,Trace.MOVE,"停止班中感知");
    }
}
