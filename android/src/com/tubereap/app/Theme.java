package com.tubereap.app;

import android.content.Context;
import android.content.res.Configuration;

/**
 * Light and dark color tokens — the same values as the web app's
 * {@code styles.css}, so the APK and localhost:8080 look identical.
 *
 * <p>Every color used by the UI comes from here; views never hardcode one.
 * Radii and control sizes live in {@link Ui}.</p>
 */
public final class Theme {
    public static final int LIGHT = 0;
    public static final int DARK = 1;

    public final boolean dark;

    public final int canvas;
    public final int surface;
    public final int ink;
    public final int muted;
    public final int line;
    public final int field;
    public final int fieldBorder;
    public final int pressed;

    public final int accent;
    public final int accentHover;
    public final int accentText;
    public final int accentSoft;
    public final int accentBorder;
    public final int onAccent;
    public final int tabActive;

    public final int heroBg;
    public final int heroGrid;
    public final int heroOutline;
    public final int logInset;

    public final int successText;
    public final int successBg;
    public final int successBorder;
    public final int warningText;
    public final int warningBg;
    public final int warningBorder;
    public final int workingText;
    public final int workingBg;
    public final int workingBorder;

    /** Y2Mate-style green download buttons. */
    public final int green;
    public final int greenHover;
    public final int onGreen;
    /** Dim layer behind legal dialogs. */
    public final int overlay;

    private Theme(boolean dark,
                  int canvas, int surface, int ink, int muted, int line,
                  int field, int fieldBorder, int pressed,
                  int accent, int accentHover, int accentText, int accentSoft,
                  int accentBorder, int onAccent, int tabActive,
                  int heroBg, int heroGrid, int heroOutline, int logInset,
                  int successText, int successBg, int successBorder,
                  int warningText, int warningBg, int warningBorder,
                  int workingText, int workingBg, int workingBorder,
                  int green, int greenHover, int onGreen, int overlay) {
        this.dark = dark;
        this.canvas = canvas;
        this.surface = surface;
        this.ink = ink;
        this.muted = muted;
        this.line = line;
        this.field = field;
        this.fieldBorder = fieldBorder;
        this.pressed = pressed;
        this.accent = accent;
        this.accentHover = accentHover;
        this.accentText = accentText;
        this.accentSoft = accentSoft;
        this.accentBorder = accentBorder;
        this.onAccent = onAccent;
        this.tabActive = tabActive;
        this.heroBg = heroBg;
        this.heroGrid = heroGrid;
        this.heroOutline = heroOutline;
        this.logInset = logInset;
        this.successText = successText;
        this.successBg = successBg;
        this.successBorder = successBorder;
        this.warningText = warningText;
        this.warningBg = warningBg;
        this.warningBorder = warningBorder;
        this.workingText = workingText;
        this.workingBg = workingBg;
        this.workingBorder = workingBorder;
        this.green = green;
        this.greenHover = greenHover;
        this.onGreen = onGreen;
        this.overlay = overlay;
    }

    private static final Theme LIGHT_THEME = new Theme(
            false,
            0xFFF2F2F4, 0xFFFFFFFF, 0xFF262124, 0xFF686067, 0xFFEAE3E6,
            0xFFFBF9FB, 0xFFDED3D9, 0xFFF4EEF1,
            0xFFEE7272, 0xFFE96668, 0xFF9D363D, 0xFFFCECED,
            0xFFF1C7CB, 0xFF30181C, 0xFFC2185B,
            0xFFFFF1F2, 0x47A63748, 0x54B64A55, 0xFFF8F5F7,
            0xFF28634C, 0xFFE9F4EE, 0xFFCFE8DB,
            0xFF924926, 0xFFFFF1E6, 0xFFF2DFD0,
            0xFF375B87, 0xFFEBF2FD, 0xFFD9E6F5,
            0xFF5CB85C, 0xFF4CAE4C, 0xFFFFFFFF, 0x8C000000);

    private static final Theme DARK_THEME = new Theme(
            true,
            0xFF1D1D1D, 0xFF121212, 0xFFF5F0F1, 0xFFC4BCBE, 0xFF333333,
            0xFF454245, 0xFF5A565A, 0xFF262626,
            0xFFE35F5F, 0xFFF07A7A, 0xFFFF9B9B, 0xFF2F2323,
            0xFF6E3F3F, 0xFF30181C, 0xFFFF9B9B,
            0xFF201416, 0x26FF9B9B, 0x42FF9B9B, 0xFF0E0E0E,
            0xFFA6DFC1, 0xFF14261E, 0xFF2C4A3A,
            0xFFFFB68F, 0xFF241209, 0xFF4A2E1E,
            0xFFA9CDFA, 0xFF101A2A, 0xFF2A3A52,
            0xFF5CB85C, 0xFF4CAE4C, 0xFFFFFFFF, 0xB0000000);

    public static Theme of(boolean dark) {
        return dark ? DARK_THEME : LIGHT_THEME;
    }

    /** True when the device is in night mode. */
    public static boolean isSystemDark(Context context) {
        int mode = context.getResources().getConfiguration().uiMode
                & Configuration.UI_MODE_NIGHT_MASK;
        return mode == Configuration.UI_MODE_NIGHT_YES;
    }

    /** Resolves the saved theme mode ("system", "light", "dark"). */
    public static Theme resolve(Context context, String mode) {
        if ("dark".equals(mode)) {
            return DARK_THEME;
        }
        if ("light".equals(mode)) {
            return LIGHT_THEME;
        }
        return isSystemDark(context) ? DARK_THEME : LIGHT_THEME;
    }
}
