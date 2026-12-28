package com.cindy.shiftalarm;

import android.app.Application;

import java.io.File;
import java.io.FileOutputStream;
import java.nio.charset.StandardCharsets;

/** 只负责安装未捕获异常记录器，不参与界面初始化。 */
public class AlarmApp extends Application {
    @Override
    public void onCreate() {
        super.onCreate();
        Ui.load(this);
        Trace.maintain(this);
        try {
            int version = getPackageManager().getPackageInfo(getPackageName(), 0).versionCode;
            android.content.SharedPreferences meta = getSharedPreferences("shift_alarm_crash_meta", MODE_PRIVATE);
            if (meta.getInt("version", 0) != version) {
                CrashLog.clearAll(this);
                StageMarker.reset(this);
                meta.edit().putInt("version", version).commit();
            }
        } catch (Throwable ignored) {
        }
        try {
            StageMarker.reportIfAbnormal(this);
        } catch (Throwable ignored) {
        }
        StageMarker.mark(this, "app_onCreate");
        final Thread.UncaughtExceptionHandler previous =
                Thread.getDefaultUncaughtExceptionHandler();
        Thread.setDefaultUncaughtExceptionHandler((thread, error) -> {
            try {
                StageMarker.mark(this, "uncaught");
                CrashLog.save(this, error, "运行中未捕获异常");
            } catch (Throwable ignored) {
            }
            if (previous != null) {
                previous.uncaughtException(thread, error);
            } else {
                try {
                    android.os.Process.killProcess(android.os.Process.myPid());
                } catch (Throwable ignored) {
                }
                System.exit(10);
            }
        });
    }
}
