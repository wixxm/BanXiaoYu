package com.cindy.shiftalarm;

import android.content.Context;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.nio.charset.StandardCharsets;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;

/** 启动阶段标记：如果进程在界面完成前异常死掉（包括底层崩溃），下次打开能知道停在哪个阶段。 */
public final class StageMarker {
    private static final String FILE = "last_stage.txt";

    private StageMarker() {}

    static void mark(Context c, String stage) {
        try {
            if (c == null) return;
            Context app = c.getApplicationContext();
            File f = new File(app.getFilesDir(), FILE);
            File parent = f.getParentFile();
            if (parent != null && !parent.exists()) parent.mkdirs();
            FileOutputStream out = new FileOutputStream(f, false);
            try {
                String text = System.currentTimeMillis() + "\n" + stage;
                out.write(text.getBytes(StandardCharsets.UTF_8));
                out.flush();
            } finally {
                try {
                    out.close();
                } catch (Exception ignored) {
                }
            }
        } catch (Throwable ignored) {
        }
    }

    static void reset(Context c) {
        try {
            if (c == null) return;
            File f = new File(c.getApplicationContext().getFilesDir(), FILE);
            if (f.exists()) f.delete();
        } catch (Throwable ignored) {
        }
    }

    static void reportIfAbnormal(Context c) {
        try {
            if (c == null) return;
            Context app = c.getApplicationContext();
            String raw = readFile(app);
            if (raw == null) return;
            String[] lines = raw.split("\n", 2);
            if (lines.length < 2) return;
            String stage = lines[1].trim();
            // app_onCreate 也可能来自后台广播（如升级后的 MY_PACKAGE_REPLACED），不算启动中断。
            if (stage.isEmpty() || "running".equals(stage) || "background".equals(stage)
                    || "app_onCreate".equals(stage)) return;
            long at;
            try {
                at = Long.parseLong(lines[0].trim());
            } catch (Exception e) {
                at = System.currentTimeMillis();
            }
            if (System.currentTimeMillis() - at > 7L * 24 * 3600 * 1000) return;
            if (CrashLog.read(app) != null) return;
            // An update or explicit stop can interrupt the first draw without a crash.
            if(android.os.Build.VERSION.SDK_INT>=30 && requestedExit(app,at))return;
            CrashLog.saveInterrupted(app, stage, at);
        } catch (Throwable ignored) {
        }
    }

    @android.annotation.TargetApi(30)
    private static boolean requestedExit(Context app,long marked){
        try{
            android.app.ActivityManager am=app.getSystemService(android.app.ActivityManager.class);
            for(android.app.ApplicationExitInfo exit:am.getHistoricalProcessExitReasons(app.getPackageName(),0,5)){
                if(exit.getTimestamp()<marked || !app.getPackageName().equals(exit.getProcessName()))continue;
                int reason=exit.getReason();
                boolean planned=reason==android.app.ApplicationExitInfo.REASON_USER_REQUESTED
                        || reason==android.app.ApplicationExitInfo.REASON_PACKAGE_UPDATED
                        || reason==android.app.ApplicationExitInfo.REASON_PACKAGE_STATE_CHANGE;
                if(planned)Trace.write(app,Trace.SYS,"上次启动期间进程被停止 reason="+reason);
                return planned;
            }
        }catch(RuntimeException ignored){}
        return false;
    }

    static String describeCurrent(Context c) {
        try {
            Context app = c.getApplicationContext();
            String raw = readFile(app);
            if (raw == null) return "";
            String[] lines = raw.split("\n", 2);
            if (lines.length < 2) return "";
            long at;
            try {
                at = Long.parseLong(lines[0].trim());
            } catch (Exception e) {
                at = 0;
            }
            String when = at > 0
                    ? new SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.CHINA).format(new Date(at))
                    : "未知时间";
            return "最后阶段: " + lines[1].trim() + " (" + when + ")";
        } catch (Throwable ignored) {
            return "";
        }
    }

    private static String readFile(Context app) throws Exception {
        File f = new File(app.getFilesDir(), FILE);
        if (!f.exists()) return null;
        FileInputStream in = new FileInputStream(f);
        try {
            ByteArrayOutputStream buffer = new ByteArrayOutputStream();
            byte[] chunk = new byte[1024];
            int n;
            while ((n = in.read(chunk)) > 0) {
                buffer.write(chunk, 0, n);
                if (buffer.size() > 4096) break;
            }
            return new String(buffer.toByteArray(), StandardCharsets.UTF_8);
        } finally {
            try {
                in.close();
            } catch (Exception ignored) {
            }
        }
    }
}
