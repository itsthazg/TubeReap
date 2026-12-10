package com.tubereap.app;

import android.content.Context;
import android.content.res.Configuration;

/**
 * Light and dark color tokens from DESIGN.md section 2.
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

    private Theme(boolean dark,
                  int canvas, int surface, int ink, int muted, int line,
                  int field, int fieldBorder, int pressed,
                  int accent, int accentHover, int accentText, int accentSoft,
                  int accentBorder, int onAccent,
                  int heroBg, int heroGrid, int heroOutline, int logInset,
                  int successText, int successBg, int successBorder,
                  int warningText, int warningBg, int warningBorder,
                  int workingText, int workingBg, int workingBorder) {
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
    }

    private static final Theme LIGHT_THEME = new Theme(
            false,
            0xFFFDFDFF, 0xFFFFFFFF, 0xFF262124, 0xFF686067, 0xFFEAE3E6,
            0xFFFBF9FB, 0xFFDED3D9, 0xFFF4EEF1,
            0xFFEE7272, 0xFFE96668, 0xFF9D363D, 0xFFFCECED,
            0xFFF1C7CB, 0xFF30181C,
            0xFFFFF1F2, 0x1CA63748, 0x30B64A55, 0xFFF8F5F7,
            0xFF28634C, 0xFFE9F4EE, 0xFFCFE8DB,
            0xFF924926, 0xFFFFF1E6, 0xFFF2DFD0,
            0xFF375B87, 0xFFEBF2FD, 0xFFD9E6F5);

    private static final Theme DARK_THEME = new Theme(
            true,
            0xFF404040, 0xFF4A4749, 0xFFF8F1F2, 0xFFD4CACD, 0xFF615A5E,
            0xFF403D3F, 0xFF766B72, 0xFF58525A,
            0xFFFF7272, 0xFFFF8C8C, 0xFFFF9B9B, 0xFF59393F,
            0xFF85575E, 0xFF30181C,
            0xFF53393E, 0x26FF9B9B, 0x42FF9B9B, 0xFF383537,
            0xFFA6DFC1, 0xFF2F4639, 0xFF456253,
            0xFFFFB68F, 0xFF51392E, 0xFF6E4E3E,
            0xFFA9CDFA, 0xFF33425A, 0xFF465971);

    public static Theme of(boolean dark) {
        return dark ? DARK_THEME : LIGHT_THEME;
    }

    /** True when the device is in night mode. */
    public static boolean isSystemDark(Context context) {
        int mode = context.getResources().getConfiguration().uiMode
                & Configuration.UI_MODE_NIGHT_MASK;
        return mode == Configuration.UI_MODE_NIGHT_YES;
    }

    /**
     * Resolves the saved theme mode ("system", "light", "dark").
     */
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
