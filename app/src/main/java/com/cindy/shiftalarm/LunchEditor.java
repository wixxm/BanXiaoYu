package com.cindy.shiftalarm;

import android.app.Activity;
import android.app.Dialog;
import android.app.TimePickerDialog;
import android.os.SystemClock;
import android.view.Gravity;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

/** Edit a draft only. The home point is saved locally on explicit confirmation. */
final class LunchEditor {
    private final MainActivity act;
    private final Store.State st;
    private final Dialogs.OnChanged changed;
    private final LinearLayout root;
    private Dialog dialog;
    private final boolean homeOnly;
    private float fixAccuracy;
    static void home(MainActivity act,Dialogs.OnChanged changed){new LunchEditor(act,changed,true);}
    private int start, end, lead, radius;
    private double lat,lon;
    private final ToggleView enabled, alarm;
    private TextView location, from, to, minutes, distance, preview, clear;

    static void addCard(Activity act,LinearLayout parent,Dialogs.OnChanged changed) {
        Store.State st=Store.get(act);
        LinearLayout card=Ui.card(act);
        card.setGravity(Gravity.CENTER_VERTICAL);
        card.setOrientation(LinearLayout.HORIZONTAL);
        card.setPadding(Ui.dp(15),Ui.dp(14),Ui.dp(15),Ui.dp(14));
        card.addView(Ui.iconBox(act,R.drawable.ic_moon,0xFFB76905,0xFFFFF1DC,42,14));
        LinearLayout copy=Ui.vertical(act);
        copy.setPadding(Ui.dp(12),0,Ui.dp(8),0);
        copy.addView(Ui.tv(act,"午休与返岗",15.5f,Ui.INK,1));
        String sub=!st.lunchEnabled ? "到家暂停计时，回公司自动恢复" : !st.attendanceOn ? "请先开启自动考勤"
                : !st.lunchReady() ? "请检查家庭与公司范围是否重叠"
                : Shift.hhmm(st.lunchFrom)+" 起  ·  "+(st.lunchAlarm ? Shift.hhmm(st.lunchReturn-st.lunchLead)+" 叫醒  ·  " : "")
                +Shift.hhmm(st.lunchReturn)+" 返岗";
        copy.addView(Ui.spacer(act,3));
        copy.addView(Ui.tv(act,sub,12,Ui.MUTED,0));
        card.addView(copy,Ui.lp(0,-2,1));
        TextView button=Ui.tv(act,st.lunchEnabled?"编辑":"设置",13,Ui.BRAND,1);
        button.setBackground(Ui.bg(Ui.BRAND_SOFT,18));button.setGravity(Gravity.CENTER);
        card.addView(button,Ui.lp(Ui.dp(54),Ui.dp(36)));
        Ui.tap(card);
        card.setOnClickListener(v->new LunchEditor((MainActivity)act,changed,false));
        LinearLayout.LayoutParams lp=Ui.lp(-1,-2);lp.topMargin=Ui.dp(12);parent.addView(card,lp);
    }
    private LunchEditor(MainActivity act, Dialogs.OnChanged changed,boolean homeOnly) {
        this.homeOnly=homeOnly;
        this.act=act;this.changed=changed;st=Store.get(act);
        lat=st.homeLat;lon=st.homeLon;radius=st.homeRadius;
        start=st.lunchFrom;end=st.lunchReturn;lead=st.lunchLead;
        root=homeOnly?Dialogs.sheetRoot(act,"家庭地点","请在家中选取当前位置。家庭范围仅用于午休识别，保存地点不会自动开启考勤或闹钟。"):Dialogs.sheetRoot(act,"午休与返岗","每个班次最多一次。确认到家后暂停工时，实际回公司后继续。外出办事照常计时。");
        enabled=new ToggleView(act,st.lunchEnabled);
        alarm=new ToggleView(act,st.lunchAlarm);
        if(!homeOnly) row("自动识别午休",enabled);
        location=button("使用当前位置");
        location.setOnClickListener(v->locate());
        row("家庭位置",location);
        clear=Ui.tv(act,"移除家庭位置",12,Ui.BRAND,1);
        clear.setPadding(0,Ui.dp(6),0,Ui.dp(6));
        clear.setOnClickListener(v->new android.app.AlertDialog.Builder(act).setTitle("移除家庭地点？")
                .setMessage("保存后将停止自动识别午休。已记录的考勤不变。")
                .setNegativeButton("取消",null).setPositiveButton("移除",(d,w)->{
                    lat=lon=Double.NaN;fixAccuracy=0;enabled.setChecked(false);refresh();
                }).show());
        root.addView(clear);
        distance=stepper("家庭半径",false);
        if(!homeOnly){
        root.addView(Ui.spacer(act,8));root.addView(Ui.hairline(act));root.addView(Ui.spacer(act,8));
        from=button("");to=button("");
        from.setOnClickListener(v->pick(true));to.setOnClickListener(v->pick(false));
        row("开始识别午休",from);row("计划返岗",to);
        row("返岗闹钟",alarm);
        minutes=stepper("提前叫醒",true);
        enabled.setOnChangeListener(v->refresh());alarm.setOnChangeListener(v->refresh());
        }
        preview=Ui.tv(act,"",13,Ui.INK_SOFT,0);
        preview.setBackground(Ui.bg(Ui.dark?Ui.SOFT:0xFFFFF5E5,16));preview.setPadding(Ui.dp(14),Ui.dp(12),Ui.dp(14),Ui.dp(12));
        preview.setLineSpacing(Ui.dp(3),1);
        root.addView(Ui.spacer(act,12));root.addView(preview,Ui.lp(-1,-2));
        root.addView(Ui.spacer(act,15));
        LinearLayout buttons=Ui.horizontal(act);
        TextView cancel=button("取消");cancel.setOnClickListener(v->dialog.dismiss());
        buttons.addView(cancel,Ui.lp(0,Ui.dp(48),1));
        TextView save=button("保存设置");save.setTextColor(Ui.SURFACE);save.setBackground(Ui.rippleWith(Ui.bg(Ui.BRAND,16)));
        save.setOnClickListener(v->save());
        LinearLayout.LayoutParams lp=Ui.lp(0,Ui.dp(48),2);lp.leftMargin=Ui.dp(10);buttons.addView(save,lp);
        root.addView(buttons);refresh();dialog=Dialogs.showSheet(act,root);
    }
    private void row(String label,View control) {
        LinearLayout row=Ui.horizontal(act);row.setGravity(Gravity.CENTER_VERTICAL);
        row.addView(Ui.tv(act,label,14,Ui.INK,1),Ui.lp(0,-2,1));
        control.setContentDescription(label);row.addView(control);
        row.setMinimumHeight(Ui.dp(50));root.addView(row,Ui.lp(-1,-2));
    }
    private TextView button(String text) {
        TextView b=Ui.tv(act,text,14,Ui.BRAND,1);b.setGravity(Gravity.CENTER);
        b.setBackground(Ui.rippleWith(Ui.bg(Ui.BRAND_SOFT,14)));
        b.setMinWidth(Ui.dp(88));b.setPadding(Ui.dp(14),Ui.dp(9),Ui.dp(14),Ui.dp(9));return b;
    }
    private TextView stepper(String label,boolean time) {
        LinearLayout box=Ui.horizontal(act);box.setGravity(Gravity.CENTER_VERTICAL);
        TextView val=Ui.tv(act,"",15,Ui.INK,1);val.setGravity(Gravity.CENTER);
        for(int direction:new int[]{-1,1}) {
            TextView b=Ui.circleBtn(act,direction<0?"−":"+");
            b.setContentDescription((direction<0?"减少":"增加")+label);
            b.setOnClickListener(v->{
                if(time) lead=Math.max(5,Math.min(120,lead+5*direction));
                else radius=Math.max(50,Math.min(500,radius+50*direction));
                refresh();
            });
            box.addView(b);
            if(direction<0) box.addView(val,Ui.lp(Ui.dp(86),-2));
        }
        row(label,box);return val;
    }
    private void pick(boolean first) {
        int value=first?start:end;
        new TimePickerDialog(act,(p,h,m)->{if(first) start=h*60+m;else end=h*60+m;refresh();},value/60,value%60,true).show();
    }
    private void locate() {
        act.requestLocationPermission(()->{
            if(!dialog.isShowing()||act.isFinishing()||act.isDestroyed())return;
            location.setText("正在定位…");location.setEnabled(false);
            LocationHelper.getCurrentLocation(act,fix->{
                if(!dialog.isShowing()) return;
                location.setEnabled(true);
                if(fix==null || !fix.hasAccuracy() || fix.getAccuracy()>Math.min(100,radius*0.7f)
                        || SystemClock.elapsedRealtime()-fix.getElapsedRealtimeNanos()/1000000L>45000) {
                    message("定位不够准确，请在家中开启精确定位后重试");
                } else if(st.overlaps(fix.getLatitude(),fix.getLongitude(),radius)) {
                    message("与公司范围重叠，请缩小半径或回家后再设置");
                } else {
                    lat=fix.getLatitude();lon=fix.getLongitude();fixAccuracy=fix.getAccuracy();if(!homeOnly)enabled.setChecked(true);
                    message("已选取当前位置，保存后生效");
                }
                refresh();
            });
        });
    }
    private String error() {
        if(Double.isFinite(lat) && st.overlaps(lat,lon,radius))return "家庭与公司范围重叠，请缩小半径或重新定位";
        if(fixAccuracy>Math.min(100,radius*.7f))return "当前定位精度不足，请增大半径或重新定位";
        if(homeOnly || !enabled.isChecked())return null;
        if(!st.hasCompany() || !st.attendanceOn) return "请在「我的」设置公司位置并开启自动考勤";
        if(!Double.isFinite(lat)) return "请在家中点击「使用当前位置」设置家庭位置";

        int span=Math.floorMod(end-start,1440);
        if(span<15 || span>360) return "识别时段需在 15 分钟到 6 小时内";
        if(alarm.isChecked() && lead>=span) return "叫醒时间应晚于开始识别时间，请缩短提前量";
        return null;
    }
    private void refresh() {
        boolean set=Double.isFinite(lat);
        location.setText(set?"已设置 · 重新定位":"使用当前位置");
        clear.setVisibility(set?View.VISIBLE:View.GONE);
        distance.setText(radius+" 米");clear.setEnabled(location.isEnabled());
        if(homeOnly){
            String problem=error();
            String tip=problem!=null?problem:!set?st.hasHome()?"保存后将移除家庭地点，并关闭自动识别午休。":"尚未设置家庭地点，定位后点保存。":
                (fixAccuracy>0?"已选取当前位置 · 精度约 "+Math.round(fixAccuracy)+" 米。":"已保存家庭地点。")+
                (enabled.isChecked()?"午休识别已开启。":"需要自动暂停工时，请在「闹钟 → 午休与返岗」开启识别。");
            preview.setText(tip);return;
        }
        minutes.setText(lead+" 分钟");
        from.setText(Shift.hhmm(start));to.setText((end<start?"次日 ":"")+Shift.hhmm(end));
        ((View)minutes.getParent().getParent()).setVisibility(alarm.isChecked()?View.VISIBLE:View.GONE);
        String problem=error();
        String text=problem!=null?problem:!enabled.isChecked()?"在家时选取当前位置，保存后用于本机考勤。":
                alarm.isChecked()?Shift.hhmm(end-lead)+" 叫醒 · 仅在已到家且尚未返岗时响铃。":"只分段计时，不响铃。";
        if(alarm.isChecked()) text+="\n午休时段在岗每 5 分钟检查，到家后每 30 分钟。\n离岗后查到家，响铃后查返岗。两段各自前 20 分钟每 2 分钟检查，之后每 10 分钟检查。";
        else text+="\n沿用常规定位频率，计划返岗时再检查一次。";
        text+="\n家庭位置仅用于午休。计划返岗与下班需间隔至少 30 分钟。";
        preview.setText(text);
    }
    static void confirmReturn(Activity act,java.time.LocalDate date,Store.AttRecord rec,Runnable refresh) {
        new android.app.AlertDialog.Builder(act).setTitle("现在恢复工时？")
                .setMessage("将当前时间记为手动返岗，取消这次午休闹钟。")
                .setNegativeButton("取消",null).setPositiveButton("已返岗",(dialog,which)->{
                    Store.State state=Store.get(act);
                    if(date.toString().equals(state.activeAttendanceDate) && Lunch.resumeNow(rec,System.currentTimeMillis())) {
                        state.inside=1;
                        state.save();
                        Scheduler.scheduleLunch(act);
                        AttendanceService.planChanged();
                    }
                    refresh.run();
                }).show();
    }
    static void addCorrection(Activity act,LinearLayout root,java.time.LocalDate date,Store.AttRecord rec,Runnable refresh) {
        TextView edit=Ui.tv(act,"调整午休记录",14,Ui.BRAND,1);
        edit.setGravity(Gravity.CENTER);edit.setBackground(Ui.rippleWith(Ui.bg(Ui.BRAND_SOFT,14)));
        if(rec.paused(System.currentTimeMillis())) {
            TextView back=Ui.tv(act,"我已返岗，恢复计时",14,Ui.SURFACE,1);
            back.setGravity(Gravity.CENTER);back.setBackground(Ui.rippleWith(Ui.bg(Ui.BRAND,14)));
            back.setOnClickListener(v->confirmReturn(act,date,rec,refresh));
            root.addView(back,Ui.lp(-1,Ui.dp(44)));root.addView(Ui.spacer(act,8));
        }
        root.addView(edit,Ui.lp(-1,Ui.dp(44)));
        edit.setOnClickListener(v->{
            long original=rec.homeAt, returned=rec.backAt;
            android.app.AlertDialog.Builder options=new android.app.AlertDialog.Builder(act).setTitle("调整这次午休")
                    .setMessage("如定位有延迟，可修改到家时间。取消午休会恢复原始进出记录，当天不会再自动扣除午休。")
                    .setNegativeButton("返回",null)
                    .setNeutralButton("取消这次午休",(dialog,which)->{
                        if(original!=rec.homeAt || returned!=rec.backAt) {refresh.run();return;}
                        rec.homeAt=rec.backAt=rec.pauseLimit=rec.lunchRangAt=rec.homeChangeAt=0;
                        rec.leftHome=false;rec.ignoreLunch=true;
                        Store.get(act).save();refresh.run();
                    });
            options.setPositiveButton("修改到家时间",(dialog,which)->{
                java.time.LocalDateTime local=java.time.Instant.ofEpochMilli(original).atZone(java.time.ZoneId.systemDefault()).toLocalDateTime();
                new TimePickerDialog(act,(picker,h,m)->{
                    if(original!=rec.homeAt || returned!=rec.backAt) { refresh.run();return; }
                    long at=WorkPlan.at(local.toLocalDate(),60*h+m);
                    long exit=rec.in;
                    for(Store.AttEvent ev:AttendanceStats.eventsOf(rec)) if("out".equals(ev.type) && ev.time<=original) exit=ev.time;
                    long upper=returned==0?Math.min(System.currentTimeMillis(),rec.pauseLimit):returned;
                    if(at/60000<exit/60000 || at>=upper) {
                        Toast.makeText(act,"到家时间需在离开公司后、返岗或当前时间前",Toast.LENGTH_LONG).show();return;
                    }
                    rec.homeAt=Math.max(at,exit);
                    if(rec.homeChangeAt<=rec.homeAt) {rec.homeChangeAt=0;rec.leftHome=false;}
                    Store.get(act).save();refresh.run();
                },local.getHour(),local.getMinute(),true).show();
            });
            options.show();
        });
    }
    private void message(String text) {Toast.makeText(act,text,Toast.LENGTH_LONG).show();}
    private void save() {
        String problem=error();if(problem!=null){message(problem);return;}
        if(!location.isEnabled()){message("请等待定位完成");return;}
        st.homeLat=lat;st.homeLon=lon;st.homeRadius=radius;st.lunchEnabled=enabled.isChecked();
        if(homeOnly){st.save();dialog.dismiss();changed.run();message(st.hasHome()?"家庭地点已保存":"未设置家庭地点");return;}
        st.lunchFrom=start;st.lunchReturn=end;st.lunchAlarm=alarm.isChecked();st.lunchLead=lead;
        st.save();dialog.dismiss();changed.run();message("午休设置已保存");
    }
}
