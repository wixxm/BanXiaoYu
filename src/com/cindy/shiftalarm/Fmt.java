package com.cindy.shiftalarm;

import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.time.temporal.ChronoUnit;
import java.util.Locale;

public final class Fmt {
    private static final String[] WEEK = {"周一", "周二", "周三", "周四", "周五", "周六", "周日"};
    private static final DateTimeFormatter HM = DateTimeFormatter.ofPattern("HH:mm", Locale.US);

    public static String week(LocalDate d) {
        return WEEK[d.getDayOfWeek().getValue() - 1];
    }

    public static String date(LocalDate d) {
        return d.getMonthValue() + "月" + d.getDayOfMonth() + "日";
    }

    public static String full(LocalDate d) {
        return date(d) + " " + week(d);
    }

    public static String dayShort(LocalDate d) {
        LocalDate t = LocalDate.now();
        long diff = ChronoUnit.DAYS.between(t, d);
        if (diff == 0) return "今天";
        if (diff == 1) return "明天";
        if (diff == 2) return "后天";
        if (diff > 2 && diff < 7) return week(d);
        return date(d);
    }

    public static String hm(long epochMs) {
        return LocalDateTime.ofInstant(Instant.ofEpochMilli(epochMs), ZoneId.systemDefault()).format(HM);
    }

    public static String nowHm() {
        return LocalTime.now().format(HM);
    }

    public static String countdown(long ms) {
        if (ms <= 0) return "即将响铃";
        long m = ms / 60000;
        if (m < 1) return "不到 1 分钟";
        if (m < 60) return m + " 分钟";
        long h = m / 60, rm = m % 60;
        if (h < 24) return rm > 0 ? (h + " 小时 " + rm + " 分") : (h + " 小时");
        long d = h / 24, rh = h % 24;
        return rh > 0 ? (d + " 天 " + rh + " 小时") : (d + " 天");
    }

    public static String countdownShort(long ms) {
        if (ms <= 0) return "即将";
        long m = ms / 60000;
        if (m < 1) return "<1分";
        if (m < 60) return m + "分";
        long h = m / 60, rm = m % 60;
        if (h < 24) return rm > 0 ? (h + "时" + rm + "分") : (h + "时");
        long d = h / 24;
        return d + "天" + (h % 24) + "时";
    }

    public static String greeting() {
        int h = LocalTime.now().getHour();
        if (h < 5) return "夜深了";
        if (h < 9) return "早上好";
        if (h < 12) return "上午好";
        if (h < 14) return "中午好";
        if (h < 18) return "下午好";
        return "晚上好";
    }
}
