package com.cindy.shiftalarm;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.Intent;
import android.media.AudioAttributes;
import android.media.AudioManager;
import android.media.MediaPlayer;
import android.net.Uri;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.text.TextUtils;
import android.view.Gravity;
import android.view.View;
import android.widget.*;
import static com.cindy.shiftalarm.Ui.dp;
import static com.cindy.shiftalarm.Ui.lp;

public final class RingtoneActivity extends Activity {
    private static final int PICK=42;
    private final Handler main=new Handler(Looper.getMainLooper());
    private LinearLayout content;
    private MediaPlayer preview;
    private FrameLayout playing;
    private Thread importing;

    @Override protected void onCreate(Bundle saved) {
        super.onCreate(saved);
        Ui.applySystemBars(this,true);
        setVolumeControlStream(AudioManager.STREAM_MUSIC);
        ScrollView scroll=new ScrollView(this);
        scroll.setBackground(new Coast(Coast.Kind.SKY));
        scroll.setVerticalScrollBarEnabled(false);
        content=Ui.vertical(this);
        scroll.addView(content,new FrameLayout.LayoutParams(-1,-2));
        scroll.setOnApplyWindowInsetsListener((v,insets)->{
            v.setPadding(insets.getSystemWindowInsetLeft(),insets.getSystemWindowInsetTop(),
                insets.getSystemWindowInsetRight(),insets.getSystemWindowInsetBottom());
            return insets;
        });
        content.setPadding(dp(16),dp(10),dp(16),dp(24));
        setContentView(scroll);
        render();
    }

    private void render() {
        content.removeAllViews();
        LinearLayout header=Ui.horizontal(this);
        header.setGravity(Gravity.CENTER_VERTICAL);
        View back=Ui.iconButton(this,R.drawable.ic_chevron_left,Ui.INK,Ui.SURFACE,44);
        back.setContentDescription("返回");
        back.setOnClickListener(v->finish());
        header.addView(back);
        TextView title=Ui.tv(this,"闹钟铃声",23,Ui.INK,2);
        title.setPadding(dp(12),0,0,0);
        header.addView(title);
        content.addView(header);
        hint("点播放键试听，点名称选用。试听使用媒体音量。");
        LinearLayout builtins=card();
        String selected=Ringtones.selected(this).id;
        for (Ringtones.Sound sound:Ringtones.BUILTINS) addRow(builtins,sound,selected);
        content.addView(Ui.spacer(this,18));
        content.addView(Ui.tv(this,"我的音乐",17,Ui.INK,2));
        content.addView(Ui.spacer(this,9));
        LinearLayout custom=card();
        Ringtones.Sound local=Ringtones.custom(this);
        if (local!=null) addRow(custom,local,selected);
        LinearLayout buttons=Ui.horizontal(this);
        buttons.setPadding(dp(4),dp(4),dp(4),dp(4));
        TextView pick=button(importing!=null?"正在导入…":local==null?"＋  从手机选择音乐":"更换音乐",Ui.BRAND);
        pick.setBackground(Ui.rippleWith(Ui.bg(Ui.BRAND_SOFT,14)));
        pick.setOnClickListener(v->choose());
        buttons.addView(pick,lp(0,dp(48),1));
        if (local!=null) {
            TextView remove=button("移除",Ui.MUTED);
            remove.setOnClickListener(v->confirmRemoval());
            buttons.addView(remove,lp(dp(72),dp(48)));
        }
        custom.addView(buttons);
        hint("导入后自动选用，保留一首离线副本。支持手机可播放的 MP3、M4A、WAV 等音频，最大 32 MB。");
    }

    private void hint(String text) {
        TextView hint=Ui.tv(this,text,12.5f,Ui.MUTED,0);
        hint.setPadding(dp(4),dp(10),dp(4),dp(12));
        hint.setLineSpacing(dp(3),1);
        content.addView(hint);
    }
    private LinearLayout card() {
        LinearLayout card=Ui.card(this);
        card.setPadding(dp(8),dp(8),dp(8),dp(8));
        content.addView(card,lp(-1,-2));
        return card;
    }
    private TextView button(String label,int color) {
        TextView button=Ui.tv(this,label,14,color,1);
        button.setGravity(Gravity.CENTER);
        return button;
    }
    private void addRow(LinearLayout card,Ringtones.Sound sound,String selected) {
        boolean active=sound.id.equals(selected);
        LinearLayout row=Ui.horizontal(this);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(dp(8),dp(8),dp(8),dp(8));
        row.setBackground(Ui.rippleWith(Ui.bg(active?Ui.BRAND_SOFT:0,16)));
        FrameLayout play=Ui.iconButton(this,R.drawable.tone_play,Ui.readable(sound.tint),0x18FFFFFF & sound.tint,48);
        play.setContentDescription("试听"+sound.title);
        play.setTag(sound.title);
        play.setOnClickListener(v->listen(sound,play));
        row.addView(play);
        LinearLayout labels=Ui.vertical(this);
        labels.setPadding(dp(12),0,dp(6),0);
        TextView name=Ui.tv(this,sound.title,15,Ui.INK,2);
        name.setSingleLine();
        name.setEllipsize(TextUtils.TruncateAt.MIDDLE);
        labels.addView(name);
        labels.addView(Ui.tv(this,sound.detail,12,Ui.MUTED,0));
        row.addView(labels,lp(0,-2,1));
        if (active) {
            View check=Ui.iconBox(this,R.drawable.ic_check,Ui.SURFACE,Ui.BRAND,28,14);
            check.setContentDescription("已选用");
            row.addView(check);
        }
        row.setOnClickListener(v->{
            if (importing!=null) return;
            stopPreview();
            Ringtones.select(this,sound);
            render();
        });
        card.addView(row,lp(-1,-2));
    }

    private void choose() {
        if (importing!=null) return;
        stopPreview();
        Intent picker=new Intent(Intent.ACTION_OPEN_DOCUMENT).setType("audio/*")
                .addCategory(Intent.CATEGORY_OPENABLE);
        try { startActivityForResult(picker,PICK); }
        catch (RuntimeException ex) { message("无法打开文件选择器"); }
    }
    @Override protected void onActivityResult(int request,int result,Intent data) {
        super.onActivityResult(request,result,data);
        if (request!=PICK || result!=RESULT_OK || data==null || data.getData()==null) return;
        Uri uri=data.getData();
        importing=new Thread(()->{
            String error;
            try { error=Ringtones.importAudio(getApplicationContext(),uri); }
            catch (Exception ex) { error="无法读取或播放这段音乐，原铃声未变"; }
            String outcome=error;
            main.post(()->{
                importing=null;
                if (isDestroyed() || isFinishing()) return;
                render();
                message(outcome==null?"已导入并设为闹钟铃声":outcome);
            });
        },"ImportRingtone");
        render();
        importing.start();
    }
    private void confirmRemoval() {
        if (importing!=null) return;
        stopPreview();
        new AlertDialog.Builder(this).setTitle("移除这首音乐？")
                .setMessage("只删除应用中的副本，手机原文件会保留。若正在使用这首音乐，将改用「晨光」。")
                .setNegativeButton("取消",null).setPositiveButton("移除",(d,w)->{
                    if (!Ringtones.remove(this)) message("移除失败，请重试");
                    render();
                }).show();
    }
    private void message(String text) { Toast.makeText(this,text,Toast.LENGTH_SHORT).show(); }

    private final Runnable timeout=this::stopPreview;
    private void listen(Ringtones.Sound sound,FrameLayout button) {
        boolean same=playing==button;
        stopPreview();
        if (same || importing!=null || AlarmService.isActive()) return;
        try {
            preview=new MediaPlayer();
            playing=button;
            ((ImageView)button.getChildAt(0)).setImageResource(R.drawable.tone_stop);
            button.setContentDescription("停止试听"+sound.title);
            preview.setAudioAttributes(new AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_MEDIA)
                    .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC).build());
            preview.setOnCompletionListener(mp->{ if (preview==mp) stopPreview(); });
            preview.setOnErrorListener((mp,what,extra)->{ if (preview==mp) failed(); return true; });
            preview.setOnPreparedListener(mp->{
                if (mp!=preview) return;
                try { mp.setVolume(.65f,.65f); mp.start(); }
                catch (RuntimeException e) { failed(); }
            });
            Ringtones.setSource(this,preview,sound);
            preview.prepareAsync();
            main.postDelayed(timeout,15000);
        } catch (Exception ex) { failed(); }
    }
    private void failed() { stopPreview(); message("试听失败，请换一首"); }
    private void stopPreview() {
        main.removeCallbacks(timeout);
        if (playing!=null) {
            ((ImageView)playing.getChildAt(0)).setImageResource(R.drawable.tone_play);
            playing.setContentDescription("试听"+playing.getTag());
            playing=null;
        }
        if (preview!=null) { preview.release(); preview=null; }
    }
    @Override protected void onPause() { stopPreview(); super.onPause(); }
    @Override protected void onDestroy() {
        if (importing!=null) importing.interrupt();
        super.onDestroy();
    }
}
