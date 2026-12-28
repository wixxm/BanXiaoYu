package com.cindy.shiftalarm;

import android.content.*;
import android.os.*;
import android.net.Uri;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.time.*;
import java.time.format.DateTimeFormatter;
import java.util.*;
import java.util.concurrent.*;
import java.util.function.Consumer;

/** Opt-in, app-private event stream. Never pass coordinates, user labels or exception messages. */
final class Trace {
    static final String LOC="定位", ATT="考勤", ALARM="闹钟", SYS="系统", MOVE="运动触发", VOTE="连续确认";
    static final String[] GROUPS={LOC,ATT,MOVE,VOTE,ALARM,SYS};
    private static final ExecutorService IO=Executors.newSingleThreadExecutor();
    private static final Handler UI=new Handler(Looper.getMainLooper());
    private static final DateTimeFormatter STAMP=DateTimeFormatter.ofPattern("uuuu-MM-dd HH:mm:ss.SSS xxx",Locale.ROOT);
    private static final DateTimeFormatter HMS=DateTimeFormatter.ofPattern("HH:mm:ss",Locale.ROOT);
    private static final long MAX=512*1024;
    private static volatile boolean failed;
    private static SharedPreferences prefs(Context c){return c.getSharedPreferences("diagnostics",0);}
    static boolean enabled(Context c){return prefs(c).getBoolean("enabled",false);}
    static boolean group(Context c,String group){return prefs(c).getBoolean(group,true);}
    static void toggle(Context c,String key,boolean on){
        prefs(c).edit().putBoolean(key,on).apply();
        if(on) snapshot(c);
    }
    static String time(long ms){return HMS.format(Instant.ofEpochMilli(ms).atZone(ZoneId.systemDefault()));}
    static String version(Context c){
        try{return c.getPackageManager().getPackageInfo(c.getPackageName(),0).versionName;}
        catch(Exception ignored){return "—";}
    }
    static void snapshot(Context c){
        if(!enabled(c))return;
        try{snapshotState(c);}catch(RuntimeException e){write(c,SYS,"部分系统状态不可用");}
    }
    private static void snapshotState(Context c){
        PowerManager pm=c.getSystemService(PowerManager.class);
        android.app.NotificationManager nm=c.getSystemService(android.app.NotificationManager.class);
        write(c,SYS,"版本="+version(c)+" Android="+Build.VERSION.SDK_INT+" 时区="+ZoneId.systemDefault()+
                " 自动考勤="+Store.get(c).attendanceOn+" 后台定位="+LocationHelper.hasBackgroundPermission(c)+
                " 通知="+(nm!=null && nm.areNotificationsEnabled())+" 电池豁免="+(pm!=null && pm.isIgnoringBatteryOptimizations(c.getPackageName())));
        write(c,MOVE,"智能模式="+SmartChecks.enabled(c)+" "+AttendanceService.motionStatus());
        write(c,VOTE,"连续确认="+SmartChecks.enabled(c)+" 两次有效位置 间隔≥15秒 有效期120秒");
        write(c,LOC,"当前计划 "+AttendanceService.phase()+" "+AttendanceService.nextTime());
        if(group(c,ALARM)){
            android.media.AudioManager audio=c.getSystemService(android.media.AudioManager.class);
            write(c,ALARM,"闹钟音量="+(audio==null?"未知":audio.getStreamVolume(android.media.AudioManager.STREAM_ALARM))+
                    " 勿扰过滤="+(nm==null?0:nm.getCurrentInterruptionFilter()));
        }
    }
    private static File dir(Context c)throws IOException{
        File d=new File(c.getNoBackupFilesDir(),"events");
        if(!d.isDirectory()&&!d.mkdirs())throw new IOException();return d;
    }
    private static File[] files(Context c)throws IOException{
        File[] list=dir(c).listFiles();if(list==null)throw new IOException();
        Arrays.sort(list);return list;
    }
    private static String today="";
    private static void prune(Context c)throws IOException{
        LocalDate now=LocalDate.now();String limit=now.minusDays(6).toString();
        for(File file:files(c)){
            String name=file.getName();
            if(name.compareTo(limit)<0 || name.compareTo(now+".txt")>0)if(!file.delete())throw new IOException();
        }
        today=now.toString();
    }
    static void maintain(Context c){IO.execute(()->{try{prune(c);}catch(IOException e){failed=true;}});}
    static void write(Context c,String category,String message){
        if(!enabled(c)||!group(c,category))return;
        Context app=c.getApplicationContext();ZonedDateTime now=ZonedDateTime.now();
        IO.execute(()->{
            try{
                String date=now.toLocalDate().toString();if(!today.equals(date))prune(app);
                File f=new File(dir(app),date+".txt");
                if(f.length()>MAX){failed=true;return;}
                String line=STAMP.format(now)+"  ["+category+"]  "+message+"\n";
                try(FileOutputStream out=new FileOutputStream(f,true)){out.write(line.getBytes(StandardCharsets.UTF_8));}
            }catch(Exception ex){failed=true;}
        });
    }
    static void read(Context c,String filter,Consumer<String> done){
        IO.execute(()->{
            StringBuilder result=new StringBuilder();
            try{
                prune(c);ArrayDeque<String> lines=new ArrayDeque<>();
                for(File f:files(c))try(BufferedReader r=new BufferedReader(new InputStreamReader(new FileInputStream(f),StandardCharsets.UTF_8))){
                    String line;while((line=r.readLine())!=null){
                        if(!filter.isEmpty()&&!line.contains("["+filter+"]"))continue;
                        if(lines.size()==100)lines.removeFirst();lines.addLast(line);
                    }
                }
                if(failed)result.append("部分事件未保存，请检查剩余空间或当日容量。\n");
                while(!lines.isEmpty())result.append(lines.removeLast()).append("\n\n");
                if(result.length()==0)result.append("暂无记录。开启后只记录新发生的事件。");
            }catch(Exception e){result.append("日志读取失败");}
            UI.post(()->done.accept(result.toString().trim()));
        });
    }
    static void export(Context c,Uri uri,Consumer<String> done){
        IO.execute(()->{
            try{
                prune(c);
                try(OutputStream out=c.getContentResolver().openOutputStream(uri,"wt")){
                    if(out==null)throw new IOException();
                    out.write((c.getString(R.string.app_name)+" · 诊断日志  v"+version(c)+"  最近 7 天  本地时间含时区\n").getBytes(StandardCharsets.UTF_8));
                    byte[] buf=new byte[8192];
                    for(File f:files(c))try(InputStream in=new FileInputStream(f)){
                        for(int n;(n=in.read(buf))!=-1;)out.write(buf,0,n);
                    }
                }
                UI.post(()->done.accept("已导出日志"));
            }catch(Exception e){UI.post(()->done.accept("导出失败，请重新选择保存位置"));}
        });
    }
    static void clear(Context c,Consumer<String> done){
        IO.execute(()->{
            try{for(File f:files(c))if(!f.delete())throw new IOException();failed=false;
                UI.post(()->done.accept("已清空诊断日志"));}
            catch(Exception e){UI.post(()->done.accept("清理未完成"));}
        });
    }
}
