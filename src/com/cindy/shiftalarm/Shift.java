package com.cindy.shiftalarm;

import android.graphics.Color;

import java.util.ArrayList;
import java.util.List;

/**
 * 班次类型（可自定义）：名称、简称、工作时段、颜色。
 * code 是单字符内部标识（内置：早/中/夜/白/晚/休；自定义：A-Z a-z）。
 * 通过静态注册表让既有界面代码可以直接按 code 取到当前用户的班次类型。
 */
public final class Shift {
    public String code;
    public String name;
    public String shortLabel;
    public int startMin;
    public int endMin; // 可超过 1440 表示跨到次日
    public int color;
    public int softColor;
    public int gradStart;
    public int gradEnd;
    public boolean work;

    public Shift(String code, String name, String shortLabel, int startMin, int endMin,
                 int color, int softColor, int gradStart, int gradEnd, boolean work) {
        this.code = code;
        this.name = name;
        this.shortLabel = shortLabel;
        this.startMin = startMin;
        this.endMin = endMin;
        this.color = color;
        this.softColor = softColor;
        this.gradStart = gradStart;
        this.gradEnd = gradEnd;
        this.work = work;
    }

    /** 可选的标记颜色（也是新班次类型的调色板）。 */
    public static final int[] PALETTE = {
            0xFFE5484D, 0xFFF08C2E, 0xFFE0A100, 0xFF1FA97A, 0xFF14B8A6,
            0xFF3B82F6, 0xFF5B5BD6, 0xFF8B5CF6, 0xFFEC4899, 0xFF6B7280
    };

    public static List<Shift> defaultTypes() {
        List<Shift> list = new ArrayList<>();
        list.add(new Shift("早", "早班", "早", 8 * 60, 16 * 60,
                0xFFF59E0B, 0xFFFEF1DC, 0xFFFFB547, 0xFFFF7A3D, true));
        list.add(new Shift("中", "中班", "中", 16 * 60, 24 * 60,
                0xFF3B82F6, 0xFFE4EEFF, 0xFF4F8BFF, 0xFF3A5CE8, true));
        list.add(new Shift("夜", "夜班", "夜", 0, 8 * 60,
                0xFF6D5BD0, 0xFFECE9FB, 0xFF4B3FA0, 0xFF1C1840, true));
        list.add(new Shift("白", "白班", "白", 8 * 60, 20 * 60,
                0xFFF97316, 0xFFFFEBDD, 0xFFFFA53D, 0xFFF0761E, true));
        list.add(new Shift("晚", "晚班", "晚", 20 * 60, 32 * 60,
                0xFF7C4DE8, 0xFFEFE7FD, 0xFF6A48E0, 0xFF2B1B73, true));
        list.add(new Shift("休", "休息", "休", 0, 0,
                0xFF1FA97A, 0xFFDDF5EC, 0xFF34C792, 0xFF0E8A62, false));
        return list;
    }

    private static List<Shift> registry = new ArrayList<>(defaultTypes());

    public static synchronized void setRegistry(List<Shift> list) {
        registry = new ArrayList<>(list);
    }

    public static synchronized Shift byCode(String code) {
        if (code != null) {
            for (Shift s : registry) {
                if (s.code.equals(code)) return s;
            }
        }
        return fallback();
    }

    public static synchronized boolean exists(String code) {
        if (code == null) return false;
        for (Shift s : registry) {
            if (s.code.equals(code)) return true;
        }
        return false;
    }

    public static synchronized List<Shift> all() {
        return new ArrayList<>(registry);
    }

    public static synchronized Shift fallback() {
        for (Shift s : registry) {
            if (!s.work) return s;
        }
        if (!registry.isEmpty()) return registry.get(0);
        return defaultTypes().get(5);
    }

    /** 由颜色计算柔和的浅色底（用于日历淡色圆底、图标底）。 */
    public static int softFor(int color) {
        return blend(color, 0xFFFFFFFF, 0.86f);
    }

    /** 由颜色得到主视觉渐变的起止色。 */
    public static int[] gradientFor(int color) {
        switch (color) {
            case 0xFFF59E0B: return new int[]{0xFFFFB547, 0xFFFF7A3D};
            case 0xFF6D5BD0: return new int[]{0xFF4B3FA0, 0xFF1C1840};
            case 0xFFF97316: return new int[]{0xFFFFA53D, 0xFFF0761E};
            case 0xFF7C4DE8: return new int[]{0xFF6A48E0, 0xFF2B1B73};
            case 0xFFE5484D: return new int[]{0xFFF26B6B, 0xFFC83A3F};
            case 0xFFF08C2E: return new int[]{0xFFFFA94D, 0xFFE07A1F};
            case 0xFFE0A100: return new int[]{0xFFFFC14D, 0xFFD18F00};
            case 0xFF1FA97A: return new int[]{0xFF34C792, 0xFF0E8A62};
            case 0xFF14B8A6: return new int[]{0xFF2DD4BF, 0xFF0D9488};
            case 0xFF3B82F6: return new int[]{0xFF60A5FA, 0xFF2563EB};
            case 0xFF5B5BD6: return new int[]{0xFF7C7CF0, 0xFF4343C4};
            case 0xFF8B5CF6: return new int[]{0xFFA78BFA, 0xFF7C3AED};
            case 0xFFEC4899: return new int[]{0xFFF472B6, 0xFFDB2777};
            case 0xFF6B7280: return new int[]{0xFF9CA3AF, 0xFF4B5563};
            default:
                return new int[]{blend(color, 0xFFFFFFFF, 0.22f), blend(color, 0xFF000000, 0.24f)};
        }
    }

    public static int blend(int c1, int c2, float t) {
        int r = Math.round(Color.red(c1) * (1 - t) + Color.red(c2) * t);
        int g = Math.round(Color.green(c1) * (1 - t) + Color.green(c2) * t);
        int b = Math.round(Color.blue(c1) * (1 - t) + Color.blue(c2) * t);
        return Color.rgb(Math.max(0, Math.min(255, r)), Math.max(0, Math.min(255, g)),
                Math.max(0, Math.min(255, b)));
    }

    public String badge() {
        if (shortLabel != null && !shortLabel.isEmpty()) return shortLabel;
        if (name != null && !name.isEmpty()) return name.substring(0, 1);
        return "?";
    }

    public String startText() {
        return hhmm(startMin);
    }

    public String endText() {
        return hhmm(endMin % 1440);
    }

    public String rangeText() {
        if (!work) return "全天休息";
        if (endMin >= 1440) return startText() + " – 次日 " + endText();
        return startText() + " – " + endText();
    }

    public int durationMin() {
        return work ? Math.max(0, endMin - startMin) : 0;
    }

    /** 是否属于夜间时段（用于月历统计里的“夜班”次数）。 */
    public boolean isNightShift() {
        int h = startMin / 60;
        return work && (h < 5 || h >= 18);
    }

    public static String hhmm(int min) {
        min = ((min % 1440) + 1440) % 1440;
        return String.format(java.util.Locale.US, "%02d:%02d", min / 60, min % 60);
    }
}
