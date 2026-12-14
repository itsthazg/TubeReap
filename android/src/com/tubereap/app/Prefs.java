package com.tubereap.app;

import android.content.Context;
import android.content.SharedPreferences;

/** Persisted UI settings and counters. */
public final class Prefs {
    private static final String FILE = "tubereap";
    private static final String KEY_THEME = "theme";
    private static final String KEY_LANGUAGE = "language";
    private static final String KEY_BOOT = "boot_screen";
    private static final String KEY_FORMAT = "default_format";
    private static final String KEY_AUTOSCROLL = "log_autoscroll";
    private static final String KEY_CLEAR_LOG = "clear_log_before_download";
    private static final String KEY_COOKIE = "cookie_consent";
    private static final String KEY_SENT = "sent_count";
    private static final String KEY_ERRORS = "error_count";

    public static final String THEME_SYSTEM = "system";
    public static final String THEME_LIGHT = "light";
    public static final String THEME_DARK = "dark";
    public static final String LANG_EN = "en";
    public static final String LANG_VI = "vi";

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

    public String language() {
        String value = prefs.getString(KEY_LANGUAGE, LANG_EN);
        return LANG_VI.equals(value) ? LANG_VI : LANG_EN;
    }

    public void setLanguage(String value) {
        prefs.edit().putString(KEY_LANGUAGE, LANG_VI.equals(value) ? LANG_VI : LANG_EN).apply();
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

    public boolean cookieConsent() {
        return prefs.getBoolean(KEY_COOKIE, false);
    }

    public void setCookieConsent(boolean value) {
        prefs.edit().putBoolean(KEY_COOKIE, value).apply();
    }

    public int sentCount() {
        return prefs.getInt(KEY_SENT, 0);
    }

    public int errorCount() {
        return prefs.getInt(KEY_ERRORS, 0);
    }

    public void bumpSent() {
        prefs.edit().putInt(KEY_SENT, sentCount() + 1).apply();
    }

    public void bumpErrors() {
        prefs.edit().putInt(KEY_ERRORS, errorCount() + 1).apply();
    }

    /** Restores the defaults but keeps counters, consent and the session log. */
    public void resetSettings() {
        prefs.edit()
                .remove(KEY_THEME)
                .remove(KEY_LANGUAGE)
                .remove(KEY_BOOT)
                .remove(KEY_FORMAT)
                .remove(KEY_AUTOSCROLL)
                .remove(KEY_CLEAR_LOG)
                .apply();
    }

    public void reset() {
        prefs.edit().clear().apply();
    }
}
