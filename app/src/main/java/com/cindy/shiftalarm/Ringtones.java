package com.cindy.shiftalarm;

import android.content.Context;
import android.content.SharedPreferences;
import android.content.res.AssetFileDescriptor;
import android.database.Cursor;
import android.media.MediaPlayer;
import android.net.Uri;
import android.provider.OpenableColumns;
import java.io.*;

/** A single choice shared by the alarm service, lock screen and preview. */
final class Ringtones {
    static final class Sound {
        final String id, title, detail;
        final int raw, tint;
        Sound(String id, String title, String detail, int raw, int tint) {
            this.id=id; this.title=title; this.detail=detail; this.raw=raw; this.tint=tint;
        }
    }
    static final Sound CLASSIC = new Sound("classic","经典提示音","原版 · 短促清晰",R.raw.alarm_fallback,0xFF49677A);
    static final Sound[] BUILTINS = {
        new Sound("dawn","晨光","柔和钢琴 · 舒缓",R.raw.tone_dawn,0xFF98632B),
        new Sound("grove","林间跳跃","木琴 · 清脆轻快",R.raw.tone_grove,0xFF27775B),
        new Sound("coast","海岸漫步","拨弦与沙锤 · 律动",R.raw.tone_coast,0xFF256E94),
        new Sound("stars","星河","风铃与和弦 · 空灵",R.raw.tone_stars,0xFF71569C),
        new Sound("drive","出发","电子鼓点 · 强节奏",R.raw.tone_drive,0xFFB14E46),
        CLASSIC
    };
    private static SharedPreferences prefs(Context c) {
        return c.getSharedPreferences("alarm_sound",Context.MODE_PRIVATE);
    }
    private static File local(Context c) { return new File(c.getNoBackupFilesDir(),"alarm.audio"); }
    static Sound custom(Context c) {
        if (!local(c).isFile()) return null;
        return new Sound("custom",prefs(c).getString("name","本地音乐"),"已导入 · 可离线播放",0,Ui.BRAND);
    }
    static Sound selected(Context c) {
        String id=prefs(c).getString("selected",BUILTINS[0].id);
        for (Sound sound: BUILTINS) if (sound.id.equals(id)) return sound;
        Sound user=custom(c);
        return user!=null && user.id.equals(id) ? user : BUILTINS[0];
    }
    static void select(Context c,Sound sound) {
        prefs(c).edit().putString("selected",sound.id).apply();
    }
    static boolean remove(Context c) {
        if (!local(c).delete()) return false;
        SharedPreferences.Editor editor=prefs(c).edit().remove("name");
        if ("custom".equals(prefs(c).getString("selected",""))) editor.remove("selected");
        editor.apply();
        return true;
    }
    static void setSource(Context c,MediaPlayer player,Sound sound) throws IOException {
        if (sound.raw==0) {
            try (FileInputStream in=new FileInputStream(local(c))) { player.setDataSource(in.getFD()); }
        } else {
            try (AssetFileDescriptor fd=c.getResources().openRawResourceFd(sound.raw)) {
                if (fd==null) throw new IOException("Missing ringtone");
                player.setDataSource(fd.getFileDescriptor(),fd.getStartOffset(),fd.getLength());
            }
        }
    }
    private static String displayName(Context c,Uri uri) {
        try (Cursor cursor=c.getContentResolver().query(uri,new String[]{OpenableColumns.DISPLAY_NAME},null,null,null)) {
            if (cursor!=null && cursor.moveToFirst()) {
                String name=cursor.getString(0);
                if (name!=null && !name.trim().isEmpty()) return name.substring(0,Math.min(name.length(),180));
            }
        } catch (RuntimeException ignored) {}
        return "本地音乐";
    }
    // Stage a private copy, so an interrupted import cannot damage the active alarm.
    static String importAudio(Context c,Uri uri) throws IOException {
        if (!"content".equals(uri.getScheme())) throw new IOException("Invalid document");
        String name=displayName(c,uri);
        File staged=File.createTempFile("tone-",".part",c.getNoBackupFilesDir());
        try {
            try (InputStream in=c.getContentResolver().openInputStream(uri);
                 FileOutputStream out=new FileOutputStream(staged)) {
                if (in==null) throw new IOException("Cannot read document");
                byte[] buffer=new byte[32768];
                int total=0;
                for (int n; (n=in.read(buffer))!=-1;) {
                    if (Thread.currentThread().isInterrupted()) throw new InterruptedIOException();
                    total+=n;
                    if (total>32*1024*1024) return "音乐超过 32 MB，请选一段短一些的音频";
                    out.write(buffer,0,n);
                }
                out.getFD().sync();
            }
            MediaPlayer check=new MediaPlayer();
            try {
                check.setDataSource(staged.getAbsolutePath());
                check.prepare();
                boolean audio=false;
                for (MediaPlayer.TrackInfo track:check.getTrackInfo()) {
                    if (track.getTrackType()==MediaPlayer.TrackInfo.MEDIA_TRACK_TYPE_AUDIO) audio=true;
                    if (track.getTrackType()==MediaPlayer.TrackInfo.MEDIA_TRACK_TYPE_VIDEO) return "请选择纯音频文件";
                }
                if (!audio || check.getDuration()<=0) return "无法播放这段音频，请换一首";
            } finally { check.release(); }
            if (Thread.currentThread().isInterrupted()) throw new InterruptedIOException();
            if (!staged.renameTo(local(c))) throw new IOException("Cannot save audio");
            prefs(c).edit().putString("name",name).putString("selected","custom").apply();
            return null;
        } finally { staged.delete(); }
    }
}
