package com.cindy.shiftalarm;

import android.content.Context;
import android.os.Build;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.PrintWriter;
import java.io.StringWriter;
import java.nio.charset.StandardCharsets;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;

/** 记录启动/运行错误，下次打开时显示，方便定位真机问题。 */
public final class CrashLog {
    private static final String CRASH_FILE = "last_crash.txt";
    private static final String ISSUES_FILE = "issues.txt";
    private static final int MAX_ISSUES = 6000;

    private CrashLog() {}

    public static void save(Context c, Throwable error, String where) {
        try {
            if (c == null) return;
            Context app = c.getApplicationContext();
            StringWriter sw = new StringWriter();
            PrintWriter pw = new PrintWriter(sw);
            printHeader(pw, app, where);
            pw.println("-----");
            if (error != null) error.printStackTrace(pw);
            else pw.println("(无异常对象)");
            printTail(pw, app);
            pw.flush();
            writeFile(app, CRASH_FILE, sw.toString());
        } catch (Throwable ignored) {
        }
    }

    /** 进程没有抛 Java 异常就消失时（例如底层渲染崩溃），记录上次停留的启动阶段。 */
    public static void saveInterrupted(Context c, String stage, long at) {
        try {
            if (c == null) return;
            Context app = c.getApplicationContext();
            StringWriter sw = new StringWriter();
            PrintWriter pw = new PrintWriter(sw);
            printHeader(pw, app, "界面完成前进程中断");
            pw.println("最后停留阶段: " + stage);
            pw.println("阶段时间: " + new SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.CHINA)
                    .format(new Date(at)));
            pw.println("-----");
            pw.println("应用没有捕获到 Java 异常，可能是系统回收、闪退或底层渲染异常。");
            printTail(pw, app);
            pw.flush();
            writeFile(app, CRASH_FILE, sw.toString());
        } catch (Throwable ignored) {
        }
    }

    private static void printHeader(PrintWriter pw, Context app, String where) {
        pw.println("时间: " + new SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.CHINA).format(new Date()));
        pw.println("阶段: " + (where == null ? "未知" : where));
        pw.println("设备: " + Build.MANUFACTURER + " " + Build.MODEL
                + " (brand=" + Build.BRAND + ", device=" + Build.DEVICE + ")");
        pw.println("系统: Android " + Build.VERSION.RELEASE + " (API " + Build.VERSION.SDK_INT
                + ") / " + Build.DISPLAY);
        pw.println("应用: " + versionName(app));
    }

    private static void printTail(PrintWriter pw, Context app) {
        try {
            String stage = StageMarker.describeCurrent(app);
            if (stage != null && !stage.isEmpty()) pw.println(stage);
        } catch (Throwable ignored) {
        }
        try {
            String issues = readFile(app, ISSUES_FILE);
            if (issues != null && !issues.isEmpty()) {
                pw.println("----- 启动过程中记录的提示 -----");
                pw.println(issues);
            }
        } catch (Throwable ignored) {
        }
    }

    /** 记录不阻断启动的异常，不弹出错误页，仅在下次崩溃报告里附带。 */
    public static void note(Context c, Throwable error, String where) {
        try {
            if (c == null || error == null) return;
            Context app = c.getApplicationContext();
            StringWriter sw = new StringWriter();
            PrintWriter pw = new PrintWriter(sw);
            pw.println(new SimpleDateFormat("MM-dd HH:mm:ss", Locale.CHINA).format(new Date())
                    + " [" + where + "] " + error);
            StackTraceElement[] st = error.getStackTrace();
            if (st != null) {
                for (int i = 0; i < Math.min(4, st.length); i++) {
                    pw.println("    at " + st[i]);
                }
            }
            pw.flush();
            String old = readFile(app, ISSUES_FILE);
            if (old == null) old = "";
            String merged = old + sw;
            if (merged.length() > MAX_ISSUES) {
                merged = merged.substring(merged.length() - MAX_ISSUES);
            }
            writeFile(app, ISSUES_FILE, merged);
        } catch (Throwable ignored) {
        }
    }

    public static String read(Context c) {
        try {
            if (c == null) return null;
            String s = readFile(c.getApplicationContext(), CRASH_FILE);
            return s == null || s.trim().isEmpty() ? null : s;
        } catch (Throwable ignored) {
            return null;
        }
    }

    public static void clear(Context c) {
        try {
            if (c == null) return;
            File f = new File(c.getApplicationContext().getFilesDir(), CRASH_FILE);
            if (f.exists()) f.delete();
        } catch (Throwable ignored) {
        }
    }

    /** 升级到新版本时清掉旧版本的崩溃记录，让修复版可以直接进入。 */
    public static void clearAll(Context c) {
        try {
            if (c == null) return;
            File dir = c.getApplicationContext().getFilesDir();
            File crash = new File(dir, CRASH_FILE);
            if (crash.exists()) crash.delete();
            File issues = new File(dir, ISSUES_FILE);
            if (issues.exists()) issues.delete();
        } catch (Throwable ignored) {
        }
    }

    private static String versionName(Context c) {
        try {
            return c.getPackageManager().getPackageInfo(c.getPackageName(), 0).versionName;
        } catch (Throwable ignored) {
            return "未知";
        }
    }

    private static void writeFile(Context app, String name, String text) throws Exception {
        File f = new File(app.getFilesDir(), name);
        File parent = f.getParentFile();
        if (parent != null && !parent.exists()) parent.mkdirs();
        FileOutputStream out = new FileOutputStream(f, false);
        try {
            out.write(text.getBytes(StandardCharsets.UTF_8));
            out.flush();
        } finally {
            try {
                out.close();
            } catch (Exception ignored) {
            }
        }
    }

    private static String readFile(Context app, String name) throws Exception {
        File f = new File(app.getFilesDir(), name);
        if (!f.exists()) return null;
        FileInputStream in = new FileInputStream(f);
        try {
            ByteArrayOutputStream buffer = new ByteArrayOutputStream();
            byte[] chunk = new byte[4096];
            int n;
            while ((n = in.read(chunk)) > 0) {
                buffer.write(chunk, 0, n);
                if (buffer.size() > 40000) break;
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
