package com.rpeautoclicker;

import android.content.Context;
import android.content.SharedPreferences;

final class Prefs {
    private static final String NAME = "settings";

    private Prefs() {
    }

    private static SharedPreferences p(Context context) {
        return context.getSharedPreferences(NAME, Context.MODE_PRIVATE);
    }

    static int startDelayMs(Context context) {
        return clamp(p(context).getInt("start_delay_ms", 500), 0, 10000);
    }

    static int leadMs(Context context) {
        return clamp(p(context).getInt("lead_ms", 0), -500, 500);
    }

    static boolean autoStart(Context context) {
        return p(context).getBoolean("auto_start", true);
    }

    static boolean holdFollow(Context context) {
        return p(context).getBoolean("hold_follow", true);
    }

    static float startX(Context context) {
        return p(context).getFloat("start_x", -1f);
    }

    static float startY(Context context) {
        return p(context).getFloat("start_y", -1f);
    }

    static boolean hasStartPoint(Context context) {
        float x = startX(context);
        float y = startY(context);
        return x >= 0f && x <= 1f && y >= 0f && y <= 1f;
    }

    static void saveGeneral(Context context, int startDelayMs, int leadMs, boolean autoStart, boolean holdFollow) {
        p(context).edit()
                .putInt("start_delay_ms", clamp(startDelayMs, 0, 10000))
                .putInt("lead_ms", clamp(leadMs, -500, 500))
                .putBoolean("auto_start", autoStart)
                .putBoolean("hold_follow", holdFollow)
                .apply();
    }

    static void saveStartPoint(Context context, float x, float y) {
        p(context).edit()
                .putFloat("start_x", x)
                .putFloat("start_y", y)
                .apply();
    }

    static void saveChartName(Context context, String name) {
        p(context).edit().putString("chart_name", name).apply();
    }

    static String chartName(Context context) {
        return p(context).getString("chart_name", "chart.json");
    }

    private static int clamp(int value, int min, int max) {
        if (value < min) return min;
        if (value > max) return max;
        return value;
    }
}
