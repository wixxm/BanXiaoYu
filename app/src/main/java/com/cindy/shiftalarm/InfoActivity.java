package com.cindy.shiftalarm;

import android.app.*;
import android.content.*;
import android.net.Uri;
import android.os.*;
import android.view.*;
import android.widget.*;
import java.time.LocalDate;
import static com.cindy.shiftalarm.Ui.*;

/** Independent diagnostics and app information. A document is written only through the system picker. */
public final class InfoActivity extends Activity {
    private static final int EXPORT=703;
    private LinearLayout body;
    private TextView entries;
    private boolean logs;
    private TextView checkButton,updateStatus;
    private boolean checking;
    private static final java.util.concurrent.ExecutorService UPDATES=java.util.concurrent.Executors.newSingleThreadExecutor();
    private String filter="";
    private int query;
    static void open(Context c,boolean log){c.startActivity(new Intent(c,InfoActivity.class).putExtra("logs",log));}
    @Override protected void onCreate(Bundle state){
        super.onCreate(state);
        logs=getIntent().getBooleanExtra("logs",false);
        ScrollView page=new ScrollView(this);
        page.setBackground(new Coast(Coast.Kind.SKY));page.setVerticalScrollBarEnabled(false);
        body=vertical(this);body.setPadding(dp(16),dp(10),dp(16),dp(38));
        page.addView(body,new FrameLayout.LayoutParams(-1,-2));
        page.setOnApplyWindowInsetsListener((v,w)->{v.setPadding(0,w.getSystemWindowInsetTop(),0,w.getSystemWindowInsetBottom());return w;});
        setContentView(page);applySystemBars(this,!dark);
        LinearLayout header=horizontal(this);header.setGravity(Gravity.CENTER_VERTICAL);
        View back=iconButton(this,R.drawable.ic_chevron_left,INK,SURFACE,42);back.setContentDescription("返回");
        back.setOnClickListener(v->finish());header.addView(back);
        TextView title=tv(this,logs?"诊断日志":getString(R.string.about_app,getString(R.string.app_name)),22,INK,2);title.setPadding(dp(12),0,0,0);
        header.addView(title);body.addView(header);
        if(logs)diagnostics();else about();enter(body,1);
    }
    @Override protected void onResume(){super.onResume();if(logs)read();}
    private LinearLayout box(){
        LinearLayout b=card(this);b.setPadding(dp(16),dp(14),dp(16),dp(14));
        body.addView(spacer(this,14));body.addView(b,lp(-1,-2));return b;
    }
    private TextView desc(LinearLayout b,String text){
        TextView tv=tv(this,text,13,MUTED,0);tv.setLineSpacing(dp(4),1);
        tv.setPadding(0,dp(6),0,dp(6));b.addView(tv,lp(-1,-2));return tv;
    }
    private TextView button(String title,Runnable run){
        TextView v=tv(this,title,14,BRAND,1);v.setGravity(Gravity.CENTER);v.setBackground(rippleWith(bg(BRAND_SOFT,16)));
        v.setOnClickListener(x->run.run());v.setMinHeight(dp(46));press(v);return v;
    }
    private void release(LinearLayout list,String version,String title,String[] notes,boolean current){
        if(!current)list.addView(hairline(this));
        LinearLayout line=horizontal(this);line.setGravity(Gravity.CENTER_VERTICAL);line.setMinimumHeight(dp(65));
        LinearLayout copy=vertical(this);copy.addView(tv(this,version+(current?"    ·    当前版本":""),15,current?BRAND:INK,2));
        copy.addView(tv(this,title,13,MUTED,0));line.addView(copy,lp(0,-2,1));
        ImageView arrow=new ImageView(this);arrow.setImageResource(R.drawable.ic_chevron_right);arrow.setColorFilter(MUTED);
        line.addView(arrow,lp(dp(19),dp(19)));list.addView(line);
        LinearLayout detail=vertical(this);for(String note:notes)desc(detail,"•  "+note);detail.addView(spacer(this,8));
        list.addView(detail);detail.setVisibility(current?View.VISIBLE:View.GONE);arrow.setRotation(current?90:0);
        line.setBackground(rippleClear());line.setOnClickListener(v->{
            boolean show=detail.getVisibility()!=View.VISIBLE;detail.setVisibility(show?View.VISIBLE:View.GONE);
            arrow.animate().rotation(show?90:0).setDuration(motion()?180:0).start();if(show)enter(detail,0);
        });
    }
    private void openUrl(String url){
        try{startActivity(new Intent(Intent.ACTION_VIEW,Uri.parse(url)));}
        catch(ActivityNotFoundException | SecurityException e){message("未找到可打开链接的浏览器");}
    }
    private void checkUpdate(){
        if(checking)return;
        checking=true;checkButton.setEnabled(false);checkButton.setText("正在检查…");
        updateStatus.setText("正在查询 GitHub 正式版本");
        String installed=Trace.version(this);
        UPDATES.execute(()->{
            try{
                String tag=ReleaseCheck.latest();int cmp=ReleaseCheck.compare(tag,installed);
                runOnUiThread(()->{
                    if(isFinishing()||isDestroyed())return;
                    finishCheck(cmp>0?"发现新版本  "+tag:cmp==0?"已是最新正式版  ·  "+tag:"本机版本高于最新正式版  "+tag);
                    if(cmp>0){
                        new AlertDialog.Builder(this).setTitle("班小屿 "+tag+" 可以更新了")
                            .setMessage("当前版本 v"+installed+"。将通过浏览器打开 GitHub 下载，安装由你确认。")
                            .setNegativeButton("稍后",null).setNeutralButton("更新说明",(d,w)->openUrl(ReleaseCheck.page(tag)))
                            .setPositiveButton("下载 APK",(d,w)->openUrl(ReleaseCheck.apk(tag))).show();
                    }
                });
            }catch(Exception e){
                runOnUiThread(()->{if(!isFinishing()&&!isDestroyed())finishCheck("暂时无法获取版本。请重试，或打开下方发布页。");});
            }
        });
    }
    private void finishCheck(String text){
        checking=false;checkButton.setEnabled(true);checkButton.setText("再次检查");updateStatus.setText(text);
    }
    private void about(){
        LinearLayout b=box();
        LinearLayout identity=horizontal(this);identity.setGravity(Gravity.CENTER_VERTICAL);
        ImageView logo=new ImageView(this);logo.setImageResource(R.mipmap.ic_launcher);
        identity.addView(logo,lp(dp(74),dp(74)));LinearLayout text=vertical(this);text.setPadding(dp(12),0,0,0);
        identity.addView(text,lp(0,-2,1));text.addView(tv(this,getString(R.string.app_name),23,INK,2));
        text.addView(tv(this,"v"+Trace.version(this)+"  ·  正式版",13,BRAND,1));
        text.addView(tv(this,"按班次叫醒，记录每日工时。",12,MUTED,0));b.addView(identity);
        b.addView(spacer(this,14));b.addView(hairline(this));b.addView(spacer(this,10));
        LinearLayout row=horizontal(this);row.setGravity(Gravity.CENTER_VERTICAL);
        updateStatus=tv(this,"仅在点按时联网查询 GitHub",12,MUTED,0);updateStatus.setPadding(0,0,dp(9),0);
        row.addView(updateStatus,lp(0,-2,1));checkButton=button("检查更新",this::checkUpdate);
        row.addView(checkButton,lp(dp(103),-2));b.addView(row);
        body.addView(spacer(this,19));body.addView(tv(this,"更新记录",17,INK,2));
        b=box();b.setPadding(dp(16),0,dp(16),0);
        release(b,Trace.version(this),"仓库更名与下载链接更新",new String[]{
            "项目地址更新为 github.com/wixxm/BanXiaoYu。",
            "「检查更新」与下载链接同步指向新仓库，其余功能不变。"},true);
        release(b,"2.0.0","班小屿 · 首个正式版",new String[]{
            "使用小鲸鱼图标，统一桌面、启动页、提醒和应用内名称。",
            "新增手动检查更新。可以先查看新版说明，再决定是否下载。",
            "保留排班、闹钟、考勤、智能模式和本地日志设置。"},false);
        release(b,"2.0.0 Beta 6","小鲸鱼与班次日历",new String[]{
            "日历上的朝阳和小鲸鱼取自海岸主题，适配圆形与单色桌面图标。"},false);
        release(b,"2.0.0 Beta 5","海岸主题图标试用版",new String[]{
            "统一应用名称显示，适配安卓主题图标。"},false);
        release(b,"2.0.0 Beta 4","工时图例与日期选择",new String[]{
            "在岗、外出、午休和未计时用圆环色标展示。",
            "点每日统计的日期打开日历，点年月可快速选月。收入日期和值班起算日使用相同样式。"},false);
        release(b,"2.0.0 Beta 3","海岸潮汐 · 每日工时与家庭地点",new String[]{
            "在「我的」独立设置家庭地点和范围，与午休共用，保存后不会自动开启午休。",
            "统计默认显示当日工时、分类圆环、进出时间线和收入。月度汇总支持按周对比，热力图新增轮班节律。",
            "排班保留自定义值班轮期、彩色工时环和点按看详情、长按调班。"},false);
        release(b,"2.0.0 Beta 2","智能外出识别",new String[]{"运动与围栏触发检查。连续两次有效位置确认进出，保留首次可信时间。","增加运动触发和连续确认日志。"},false);
        release(b,"2.0.0 Beta 1","海岸界面与到岗补查",new String[]{"开班后 5 分钟内每 30 秒补查未确认的到岗位置。","新增昼夜主题、玻璃导航与可导出的本地诊断日志。"},false);
        release(b,"1.9.8","自定义闹钟铃声",new String[]{"新增五首铃声、试听和本地音乐导入。"},false);
        release(b,"1.9.7","锁屏提醒",new String[]{"增加锁屏唤醒检查、小米权限设置入口和渐强响铃支持。"},false);
        b=box();b.addView(tv(this,"数据与隐私",17,INK,2));
        desc(b,"工时根据定位估算，家庭地点仅用于午休识别。排班、地点和打卡记录保存在本机。诊断日志默认关闭，不含经纬度。检查更新会连接 GitHub，不发送排班、位置、收入或日志。");
        b.addView(button("打开正式发布页",()->openUrl(ReleaseCheck.LATEST)),lp(-1,-2));
        b.addView(spacer(this,8));b.addView(button("访问 GitHub 项目",()->openUrl(ReleaseCheck.PROJECT)),lp(-1,-2));
    }
    private void setting(LinearLayout b,String key,String title,boolean checked){
        LinearLayout r=horizontal(this);r.setGravity(Gravity.CENTER_VERTICAL);r.setMinimumHeight(dp(46));
        r.addView(tv(this,title,key.equals("enabled")?16:14,INK,1),lp(0,-2,1));
        ToggleView t=new ToggleView(this,checked);t.setContentDescription(title);
        t.setOnChangeListener(on->{Trace.toggle(this,key,on);read();});r.addView(t);r.setOnClickListener(v->t.toggle());b.addView(r);
    }
    private void diagnostics(){
        LinearLayout b=box();setting(b,"enabled","记录诊断日志",Trace.enabled(this));
        desc(b,"仅记录开启后的事件。仅存本机，保留近 7 天，每天约 512 KB。关闭后暂停记录，已有日志可单独清空。");
        b.addView(hairline(this));
        String[] names={"定位 · 来源、距离、精度与判定","考勤 · 到岗、离岗与返岗","运动触发 · 传感器、围栏与冷却","连续确认 · 候选、撤销与采用时间","闹钟 · 排程、响铃与小睡","系统 · 权限、服务与恢复"};
        int i=0;for(String key:Trace.GROUPS)setting(b,key,names[i++],Trace.group(this,key));
        b=box();b.addView(tv(this,"本地记录",17,INK,2));
        desc(b,"导出包含全部已记录类别，含作息与距公司的距离，不含经纬度、收入、备注和设备标识。请只交给可信的人分析。");
        LinearLayout actions=horizontal(this);actions.addView(button("导出全部日志",this::export),lp(0,-2,1));
        actions.addView(new View(this),lp(dp(8),1));actions.addView(button("清空日志",this::clear),lp(0,-2,1));b.addView(actions);
        b=box();LinearLayout r=horizontal(this);r.setGravity(Gravity.CENTER_VERTICAL);
        TextView select=button("全部类别 ▾",()->{});
        select.setOnClickListener(v->{String[] groups={"全部类别",Trace.LOC,Trace.ATT,Trace.MOVE,Trace.VOTE,Trace.ALARM,Trace.SYS};
            new AlertDialog.Builder(this).setTitle("筛选显示").setItems(groups,(d,n)->{filter=n==0?"":groups[n];select.setText(groups[n]+" ▾");read();}).show();});
        r.addView(select,lp(0,-2,1));r.addView(new View(this),lp(dp(8),1));r.addView(button("刷新",this::read),lp(dp(84),-2));b.addView(r);
        desc(b,"最近 100 条 · 新记录在前");entries=tv(this,"正在读取…",12,INK_SOFT,0);entries.setLineSpacing(dp(3),1);entries.setTextIsSelectable(true);b.addView(entries,lp(-1,-2));
    }
    private void read(){int token=++query;Trace.read(getApplicationContext(),filter,text->{if(token==query&&!isDestroyed())entries.setText(text);});}
    private void message(String s){Toast.makeText(this,s,Toast.LENGTH_SHORT).show();}
    private void clear(){new AlertDialog.Builder(this).setTitle("清空本机全部诊断日志？").setMessage("不会删除考勤记录、排班或已导出的文件。")
        .setNegativeButton("取消",null).setPositiveButton("清空",(d,w)->Trace.clear(getApplicationContext(),s->{if(!isDestroyed()){message(s);read();}})).show();}
    private void export(){try{startActivityForResult(new Intent(Intent.ACTION_CREATE_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE)
        .setType("text/plain").putExtra(Intent.EXTRA_TITLE,getString(R.string.app_name)+"-诊断日志-"+LocalDate.now()+".txt"),EXPORT);}catch(Exception e){message("无法打开文件保存界面");}}
    @Override protected void onActivityResult(int code,int result,Intent data){super.onActivityResult(code,result,data);
        if(code==EXPORT && result==RESULT_OK && data!=null && data.getData()!=null && "content".equals(data.getData().getScheme()))
            Trace.export(getApplicationContext(),data.getData(),this::message);
    }
}
