package com.tubereap.app;

import android.content.Context;
import android.content.SharedPreferences;

/** Persisted UI settings (DESIGN.md section 5.4). */
public final class Prefs {
    private static final String FILE = "tubereap";
    private static final String KEY_THEME = "theme";
    private static final String KEY_BOOT = "boot_screen";
    private static final String KEY_FORMAT = "default_format";
    private static final String KEY_AUTOSCROLL = "log_autoscroll";
    private static final String KEY_CLEAR_LOG = "clear_log_before_download";

    public static final String THEME_SYSTEM = "system";
    public static final String THEME_LIGHT = "light";
    public static final String THEME_DARK = "dark";

    private final SharedPreferences prefs;

    public Prefs(Context context) {
        prefs = context.getSharedPreferences(FILE, Context.MODE_PRIVATE);
    }

    public String theme() {
        return prefs.getString(KEY_THEME, THEME_SYSTEM);
    }

    public void setTheme(String value) {
        prefs.edit().putString(KEY_THEME, value).apply();
    }

    public boolean bootScreen() {
        return prefs.getBoolean(KEY_BOOT, true);
    }

    public void setBootScreen(boolean value) {
        prefs.edit().putBoolean(KEY_BOOT, value).apply();
    }

    public String defaultFormat() {
        String value = prefs.getString(KEY_FORMAT, "best");
        return value == null || value.length() == 0 ? "best" : value;
    }

    public void setDefaultFormat(String value) {
        prefs.edit().putString(KEY_FORMAT, value).apply();
    }

    public boolean autoScroll() {
        return prefs.getBoolean(KEY_AUTOSCROLL, true);
    }

    public void setAutoScroll(boolean value) {
        prefs.edit().putBoolean(KEY_AUTOSCROLL, value).apply();
    }

    public boolean clearLogBeforeDownload() {
        return prefs.getBoolean(KEY_CLEAR_LOG, false);
    }

    public void setClearLogBeforeDownload(boolean value) {
        prefs.edit().putBoolean(KEY_CLEAR_LOG, value).apply();
    }

    public void reset() {
        prefs.edit().clear().apply();
    }
}
