package com.tubereap.app;

import android.content.Context;
import android.content.res.ColorStateList;
import android.graphics.PorterDuff;
import android.graphics.Typeface;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.LayerDrawable;
import android.graphics.drawable.RippleDrawable;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewGroup;
import android.widget.EditText;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
import android.widget.ScrollView;
import android.widget.TextView;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Small toolkit that builds the DESIGN.md components in code. Widgets only
 * receive colors from {@link Theme}; no view hardcodes a token.
 *
 * <p>Scale model mirrors the web app (styles.css): there is no global
 * width-based scale factor. CSS px map 1:1 to dp, text is sized in DIP so
 * it does not drift with the system font scale, and layout changes come
 * from the same max-width breakpoints the web uses (900/640/510/400).</p>
 */
public final class Ui {
    public static final int TONE_SUCCESS = 0;
    public static final int TONE_WORKING = 1;
    public static final int TONE_WARNING = 2;

    /* Radii from DESIGN.md section 2. */
    public static final float R_PANEL = 16f;
    public static final float R_CONTROL = 8f;
    public static final float R_SMALL = 6f;
    public static final float R_SEGMENT = 9f;
    public static final float R_DOCK = 18f;
    public static final float R_DOCK_ITEM = 13f;
    public static final float R_BRAND = 10f;

    private static final String FONT_DIR = "fonts/";

    /* Web breakpoints from styles.css (@media max-width), in CSS px == dp. */
    public static final float BP_TABLET = 900f;
    public static final float BP_PHONE = 640f;
    public static final float BP_SMALL = 510f;
    public static final float BP_COMPACT = 400f;

    public final Context context;
    public final Theme t;
    private final float density;
    private final float viewportWidthDp;
    private final Map<String, Typeface> typefaces = new HashMap<String, Typeface>();

    public Ui(Context context, Theme theme) {
        this.context = context;
        this.t = theme;
        this.density = context.getResources().getDisplayMetrics().density;
        this.viewportWidthDp = context.getResources().getDisplayMetrics().widthPixels
                / density;
    }

    /** CSS px to physical px, 1:1 like the web — never scaled by width. */
    public int dp(float cssPx) {
        return Math.round(cssPx * density);
    }

    /** Viewport width in CSS px (dp), the value the web breakpoints test. */
    public float viewportWidthDp() {
        return viewportWidthDp;
    }

    /** True at or below the 640px web breakpoint. */
    public boolean isPhone() {
        return viewportWidthDp <= BP_PHONE;
    }

    /** True at or below the 510px web breakpoint (stacked meta/hero). */
    public boolean isSmall() {
        return viewportWidthDp <= BP_SMALL;
    }

    /** True at or below the 400px web breakpoint (compact format table). */
    public boolean isCompact() {
        return viewportWidthDp <= BP_COMPACT;
    }

    /** Page side padding: clamp(16px, 4vw, 32px), exactly like .page. */
    public float pagePaddingDp() {
        return Math.max(16f, Math.min(32f, viewportWidthDp * 0.04f));
    }

    public float density() {
        return density;
    }

    /* ---------------------------------------------------------------- fonts */

    public Typeface sans(int weight) {
        String file;
        if (weight >= 700) {
            file = "BeVietnamPro-Bold.ttf";
        } else if (weight >= 600) {
            file = "BeVietnamPro-SemiBold.ttf";
        } else if (weight >= 500) {
            file = "BeVietnamPro-Medium.ttf";
        } else {
            file = "BeVietnamPro-Regular.ttf";
        }
        return typeface(file, Typeface.SANS_SERIF);
    }

    public Typeface mono(int weight) {
        String file = weight >= 600
                ? "IBMPlexMono-SemiBold.ttf"
                : "IBMPlexMono-Regular.ttf";
        return typeface(file, Typeface.MONOSPACE);
    }

    private Typeface typeface(String file, Typeface fallback) {
        Typeface cached = typefaces.get(file);
        if (cached != null) {
            return cached;
        }
        Typeface loaded;
        try {
            loaded = Typeface.createFromAsset(context.getAssets(), FONT_DIR + file);
        } catch (Exception ignored) {
            loaded = fallback;
        }
        typefaces.put(file, loaded);
        return loaded;
    }

    /* ---------------------------------------------------------------- text */

    /**
     * Text at a CSS px size. DIP (not SP) keeps it fixed like web px,
     * independent of the system font-scale setting.
     */
    public TextView text(CharSequence value, float sizePx, int weight, int color) {
        TextView view = new TextView(context);
        view.setText(value);
        view.setTextSize(TypedValue.COMPLEX_UNIT_DIP, sizePx);
        view.setTextColor(color);
        view.setTypeface(sans(weight));
        view.setIncludeFontPadding(false);
        return view;
    }

    public TextView monoText(CharSequence value, float sizePx, int weight, int color) {
        TextView view = text(value, sizePx, weight, color);
        view.setTypeface(mono(weight));
        return view;
    }

    /** Screen title (h1): 700 weight, tight tracking. */
    public TextView title(CharSequence value, float sizeSp, int color) {
        TextView view = text(value, sizeSp, 700, color);
        view.setLetterSpacing(-0.055f);
        return view;
    }

    /** Panel heading title (h2): 700 weight, tighter than body. */
    public TextView panelTitle(CharSequence value) {
        TextView view = text(value, 16, 700, t.ink);
        view.setLetterSpacing(-0.025f);
        return view;
    }

    public TextView label(CharSequence value) {
        return text(value, 13, 600, t.ink);
    }

    public TextView subtle(CharSequence value, float sizeSp) {
        return text(value, sizeSp, 400, t.muted);
    }

    /* ---------------------------------------------------------------- icons */

    public ImageView icon(int resId, float sizeDp, int color) {
        ImageView view = new ImageView(context);
        view.setImageResource(resId);
        view.setColorFilter(color);
        view.setScaleType(ImageView.ScaleType.FIT_CENTER);
        view.setLayoutParams(new LinearLayout.LayoutParams(dp(sizeDp), dp(sizeDp)));
        return view;
    }

    public LinearLayout tile(float sizeDp, int iconRes, int bg, int iconColor, float radius) {
        LinearLayout tile = new LinearLayout(context);
        tile.setOrientation(LinearLayout.VERTICAL);
        tile.setGravity(Gravity.CENTER);
        tile.setBackground(rounded(bg, 0, 0, radius));
        tile.addView(icon(iconRes, sizeDp * 0.62f, iconColor));
        LinearLayout.LayoutParams params =
                new LinearLayout.LayoutParams(dp(sizeDp), dp(sizeDp));
        tile.setLayoutParams(params);
        return tile;
    }

    /* -------------------------------------------------------------- shapes */

    public GradientDrawable rounded(int fill, int stroke, float strokeDp, float radiusDp) {
        GradientDrawable drawable = new GradientDrawable();
        drawable.setShape(GradientDrawable.RECTANGLE);
        drawable.setColor(fill);
        drawable.setCornerRadius(dp(radiusDp));
        if (strokeDp > 0) {
            drawable.setStroke(Math.max(1, dp(strokeDp)), stroke);
        }
        return drawable;
    }

    public RippleDrawable ripple(Drawable content, int rippleColor, float radiusDp) {
        GradientDrawable mask = rounded(0xFFFFFFFF, 0, 0, radiusDp);
        return new RippleDrawable(ColorStateList.valueOf(rippleColor), content, mask);
    }

    public Drawable fieldBackground(boolean focused, boolean invalid) {
        if (!focused && !invalid) {
            return rounded(t.field, t.fieldBorder, 1, R_CONTROL);
        }
        int border = t.accentText;
        GradientDrawable inner = rounded(t.field, border, 1, R_CONTROL);
        if (!focused) {
            return inner;
        }
        GradientDrawable outer = rounded(t.accentSoft, 0, 0, R_CONTROL + 2);
        LayerDrawable layers = new LayerDrawable(new Drawable[]{outer, inner});
        layers.setLayerInset(1, dp(2), dp(2), dp(2), dp(2));
        return layers;
    }

    /* --------------------------------------------------------------- layout */

    public LinearLayout column() {
        LinearLayout layout = new LinearLayout(context);
        layout.setOrientation(LinearLayout.VERTICAL);
        return layout;
    }

    public LinearLayout row() {
        LinearLayout layout = new LinearLayout(context);
        layout.setOrientation(LinearLayout.HORIZONTAL);
        layout.setGravity(Gravity.CENTER_VERTICAL);
        return layout;
    }

    public View spacer(float heightDp) {
        View view = new View(context);
        view.setLayoutParams(new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, dp(heightDp)));
        return view;
    }

    public View divider() {
        View view = new View(context);
        view.setBackgroundColor(t.line);
        view.setLayoutParams(new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, Math.max(1, dp(1))));
        return view;
    }

    public View horizontalSpace(float widthDp) {
        View view = new View(context);
        view.setLayoutParams(new LinearLayout.LayoutParams(dp(widthDp), 1));
        return view;
    }

    public LinearLayout.LayoutParams params(int width, int height) {
        return new LinearLayout.LayoutParams(width, height);
    }

    public LinearLayout.LayoutParams wrap() {
        return new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT,
                ViewGroup.LayoutParams.WRAP_CONTENT);
    }

    public LinearLayout.LayoutParams match() {
        return new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT);
    }

    public LinearLayout.LayoutParams fill() {
        return new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f);
    }

    public static LinearLayout.LayoutParams margins(LinearLayout.LayoutParams params,
                                                    float left, float top,
                                                    float right, float bottom) {
        // Callers convert dp before calling.
        params.leftMargin = Math.round(left);
        params.topMargin = Math.round(top);
        params.rightMargin = Math.round(right);
        params.bottomMargin = Math.round(bottom);
        return params;
    }

    /* --------------------------------------------------------------- panels */

    public LinearLayout panel() {
        LinearLayout panel = column();
        panel.setBackground(rounded(t.surface, t.line, 1, R_PANEL));
        return panel;
    }

    /** Heading row: 40dp icon tile, title and optional subtitle. */
    public LinearLayout panelHeading(int iconRes, CharSequence title, CharSequence subtitle) {
        LinearLayout row = row();
        /* Web: 22px/24px on desktop, 17px/16px at the 640px breakpoint. */
        float padX = isPhone() ? 16f : 24f;
        float padY = isPhone() ? 17f : 22f;
        row.setPadding(dp(padX), dp(padY), dp(padX), dp(padY));
        row.addView(tile(40, iconRes, t.accentSoft, t.accentText, R_CONTROL));

        LinearLayout texts = column();
        android.widget.LinearLayout.LayoutParams textParams = wrap();
        textParams.leftMargin = dp(12);
        row.addView(texts, textParams);
        texts.addView(panelTitle(title));
        if (subtitle != null) {
            TextView sub = subtle(subtitle, 12);
            LinearLayout.LayoutParams subParams = wrap();
            subParams.topMargin = dp(3);
            texts.addView(sub, subParams);
        }
        return row;
    }

    /* ---------------------------------------------------------------- input */

    public static final class Field {
        public final LinearLayout row;
        public final EditText edit;
        private final Ui ui;

        private Field(Ui ui, LinearLayout row, EditText edit) {
            this.ui = ui;
            this.row = row;
            this.edit = edit;
        }

        public void setInvalid(boolean invalid) {
            row.setBackground(ui.fieldBackground(edit.hasFocus(), invalid));
        }

        public void setEnabled(boolean enabled) {
            edit.setEnabled(enabled);
            row.setAlpha(enabled ? 1f : 0.75f);
        }
    }

    public Field field(int iconRes, String hint, boolean monoType) {
        final LinearLayout row = row();
        row.setMinimumHeight(dp(48));
        row.setPadding(dp(12), 0, dp(8), 0);
        row.setBackground(fieldBackground(false, false));
        if (iconRes != 0) {
            row.addView(icon(iconRes, 18, t.muted));
        }

        final EditText edit = new EditText(context);
        edit.setHint(hint);
        edit.setSingleLine(true);
        edit.setBackground(null);
        edit.setPadding(dp(10), 0, dp(6), 0);
        edit.setTextColor(t.ink);
        edit.setHintTextColor(t.muted);
        edit.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 16);
        edit.setTypeface(monoType ? mono(500) : sans(400));
        edit.setIncludeFontPadding(false);
        edit.setMinHeight(dp(46));
        LinearLayout.LayoutParams editParams =
                new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        row.addView(edit, editParams);

        final Field field = new Field(this, row, edit);
        edit.setOnFocusChangeListener(new View.OnFocusChangeListener() {
            @Override
            public void onFocusChange(View view, boolean focused) {
                row.setBackground(fieldBackground(focused, false));
            }
        });
        return field;
    }

    /** Text button used inside a URL field ("Dán"). */
    public LinearLayout inlineButton(int iconRes, CharSequence label) {
        LinearLayout button = row();
        button.setMinimumHeight(dp(34));
        button.setPadding(dp(9), 0, dp(9), 0);
        button.setBackground(ripple(rounded(t.surface, t.line, 1, R_SMALL), t.pressed, R_SMALL));
        if (iconRes != 0) {
            button.addView(icon(iconRes, 15, t.ink));
            LinearLayout.LayoutParams gap = new LinearLayout.LayoutParams(dp(5), 1);
            button.addView(new View(context), gap);
        }
        button.addView(text(label, 12, 600, t.ink));
        return button;
    }

    /* --------------------------------------------------------------- buttons */

    public static final class Action {
        public final LinearLayout view;
        public final TextView label;
        public final ImageView icon;
        public final ProgressBar progress;
        private final Ui ui;
        private final boolean primary;
        private final String idleText;
        private final int idleIcon;
        private boolean busy;

        private Action(Ui ui, LinearLayout view, TextView label, ImageView icon,
                       ProgressBar progress, boolean primary, String text, int iconRes) {
            this.ui = ui;
            this.view = view;
            this.label = label;
            this.icon = icon;
            this.progress = progress;
            this.primary = primary;
            this.idleText = text;
            this.idleIcon = iconRes;
        }

        public void setEnabled(boolean enabled) {
            view.setEnabled(enabled);
            view.setAlpha(busy || !enabled ? 0.75f : 1f);
        }

        public void setBusy(boolean value) {
            setBusy(value, "…");
        }

        public void setBusy(boolean value, String busyLabel) {
            busy = value;
            view.setEnabled(!value);
            view.setAlpha(value ? 0.75f : 1f);
            if (value) {
                label.setText(busyLabel == null ? "…" : busyLabel);
                if (icon != null) {
                    icon.setVisibility(View.GONE);
                }
                progress.setVisibility(View.VISIBLE);
            } else {
                label.setText(idleText);
                if (icon != null) {
                    icon.setImageResource(idleIcon);
                    icon.setVisibility(View.VISIBLE);
                }
                progress.setVisibility(View.GONE);
            }
        }

        public void setActive(boolean active) {
            if (primary) {
                return;
            }
            int fill = active ? ui.t.accentSoft : ui.t.surface;
            int border = active ? ui.t.accentBorder : ui.t.fieldBorder;
            int content = active ? ui.t.accentText : ui.t.ink;
            view.setBackground(ui.ripple(
                    ui.rounded(fill, border, 1, R_CONTROL), ui.t.pressed, R_CONTROL));
            label.setTextColor(content);
            icon.setColorFilter(content);
        }
    }

    public Action primaryButton(String text, int iconRes) {
        return action(text, iconRes, true, t.accent, t.accentHover, t.onAccent,
                0, 44, R_CONTROL);
    }

    public Action secondaryButton(String text, int iconRes) {
        return action(text, iconRes, false, t.surface, t.pressed, t.ink,
                t.fieldBorder, 44, R_CONTROL);
    }

    /** Y2Mate-style green download button. */
    public Action downloadButton(String text, int iconRes) {
        return action(text, iconRes, false, t.green, t.greenHover, t.onGreen,
                0, 54, R_CONTROL);
    }

    /** Large green Start button used by the download form. */
    public Action startButton(String text, int iconRes) {
        return action(text, iconRes, false, t.green, t.greenHover, t.onGreen,
                0, 52, 10);
    }

    private Action action(String text, int iconRes, final boolean primary) {
        return action(text, iconRes, primary, primary ? t.accent : t.surface,
                primary ? t.accentHover : t.pressed,
                primary ? t.onAccent : t.ink,
                primary ? 0 : t.fieldBorder, 44, R_CONTROL);
    }

    private Action action(String text, int iconRes, final boolean primary,
                          int fill, int rippleColor, int content,
                          int border, int minHeightDp, float radiusDp) {
        final LinearLayout button = row();
        button.setGravity(Gravity.CENTER);
        button.setMinimumHeight(dp(minHeightDp));
        button.setMinimumWidth(dp(primary ? 148 : 0));
        button.setPadding(dp(10), 0, dp(10), 0);
        button.setBackground(ripple(rounded(fill, border, border == 0 ? 0 : 1, radiusDp),
                rippleColor, radiusDp));

        LinearLayout contentRow = row();
        contentRow.setGravity(Gravity.CENTER);
        button.addView(contentRow, wrap());

        ImageView icon = null;
        if (iconRes != 0) {
            icon = icon(iconRes, 18, content);
            contentRow.addView(icon);
            View gap = new View(context);
            contentRow.addView(gap, new LinearLayout.LayoutParams(dp(8), 1));
        }

        final ProgressBar progress = new ProgressBar(context);
        progress.setIndeterminate(true);
        progress.setVisibility(View.GONE);
        progress.getIndeterminateDrawable().setColorFilter(content, PorterDuff.Mode.SRC_IN);
        contentRow.addView(progress, new LinearLayout.LayoutParams(dp(16), dp(16)));

        TextView label = text(text, 13, 600, content);
        label.setSingleLine(true);
        contentRow.addView(label);

        button.setOnTouchListener(new View.OnTouchListener() {
            @Override
            public boolean onTouch(View view, MotionEvent event) {
                if (event.getActionMasked() == MotionEvent.ACTION_DOWN) {
                    view.animate().scaleX(0.98f).scaleY(0.98f).setDuration(90).start();
                } else if (event.getActionMasked() == MotionEvent.ACTION_UP
                        || event.getActionMasked() == MotionEvent.ACTION_CANCEL) {
                    view.animate().scaleX(1f).scaleY(1f).setDuration(90).start();
                }
                return false;
            }
        });

        return new Action(this, button, label, icon, progress, primary, text, iconRes);
    }

    /* ---------------------------------------------------------------- badge */

    public static final class Badge {
        public final LinearLayout view;
        private final TextView label;
        private final View dot;
        private final Ui ui;

        private Badge(Ui ui, LinearLayout view, View dot, TextView label) {
            this.ui = ui;
            this.view = view;
            this.dot = dot;
            this.label = label;
        }

        public void show(int tone, String text) {
            int bg = ui.toneBg(tone);
            int border = ui.toneBorder(tone);
            int fg = ui.toneText(tone);
            view.setBackground(ui.rounded(bg, border, 1, R_SMALL));
            dot.setBackground(ui.rounded(fg, 0, 0, 3));
            label.setTextColor(fg);
            label.setText(text);
        }
    }

    public Badge badge() {
        LinearLayout view = row();
        view.setPadding(dp(8), dp(4), dp(8), dp(4));

        View dot = new View(context);
        view.addView(dot, new LinearLayout.LayoutParams(dp(6), dp(6)));

        TextView label = text("", 11, 600, t.muted);
        LinearLayout.LayoutParams params = wrap();
        params.leftMargin = dp(6);
        view.addView(label, params);

        Badge badge = new Badge(this, view, dot, label);
        badge.show(TONE_WORKING, "Đang tải");
        return badge;
    }

    public int toneText(int tone) {
        if (tone == TONE_SUCCESS) {
            return t.successText;
        }
        if (tone == TONE_WARNING) {
            return t.warningText;
        }
        return t.workingText;
    }

    public int toneBg(int tone) {
        if (tone == TONE_SUCCESS) {
            return t.successBg;
        }
        if (tone == TONE_WARNING) {
            return t.warningBg;
        }
        return t.workingBg;
    }

    public int toneBorder(int tone) {
        if (tone == TONE_SUCCESS) {
            return t.successBorder;
        }
        if (tone == TONE_WARNING) {
            return t.warningBorder;
        }
        return t.workingBorder;
    }

    /* ------------------------------------------------------------ segmented */

    public interface OnSegmentSelected {
        void onSelected(int index);
    }

    public final class Segmented {
        public final LinearLayout view;
        private final List<LinearLayout> cells = new ArrayList<LinearLayout>();
        private final List<TextView> labels = new ArrayList<TextView>();
        private int selected;

        private Segmented(int count) {
            view = row();
            view.setPadding(dp(3), dp(3), dp(3), dp(3));
            view.setBackground(rounded(t.field, t.line, 1, R_SEGMENT));
        }

        public void setSelected(int index) {
            selected = index;
            for (int i = 0; i < cells.size(); i++) {
                boolean on = i == index;
                LinearLayout cell = cells.get(i);
                cell.setBackground(on
                        ? rounded(t.accentSoft, t.accentBorder, 1, R_SMALL)
                        : rounded(0, 0, 0, R_SMALL));
                labels.get(i).setTextColor(on ? t.accentText : t.muted);
            }
        }

        public int selected() {
            return selected;
        }
    }

    public Segmented segmented(String[] items, int selected, final OnSegmentSelected listener) {
        final Segmented segmented = new Segmented(items.length);
        for (int i = 0; i < items.length; i++) {
            final int index = i;
            LinearLayout cell = row();
            cell.setGravity(Gravity.CENTER);
            cell.setMinimumHeight(dp(36));
            cell.setPadding(dp(12), 0, dp(12), 0);
            TextView label = text(items[i], 12, 600, t.muted);
            cell.addView(label);
            cell.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View view) {
                    segmented.setSelected(index);
                    if (listener != null) {
                        listener.onSelected(index);
                    }
                }
            });
            LinearLayout.LayoutParams params =
                    new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
            segmented.view.addView(cell, params);
            segmented.cells.add(cell);
            segmented.labels.add(label);
        }
        segmented.setSelected(selected);
        return segmented;
    }

    /* ---------------------------------------------------------------- chips */

    public LinearLayout chip(String code, String label, boolean selected,
                             View.OnClickListener listener) {
        LinearLayout chip = row();
        chip.setMinimumHeight(dp(40));
        chip.setPadding(dp(10), 0, dp(10), 0);
        if (code != null) {
            TextView codeView = monoText(code, 12, 600, t.accentText);
            codeView.setMinWidth(dp(34));
            chip.addView(codeView);
            View gap = new View(context);
            chip.addView(gap, new LinearLayout.LayoutParams(dp(7), 1));
        }
        chip.addView(text(label, 12, 400, t.ink));
        chip.setOnClickListener(listener);
        styleChip(chip, selected);
        return chip;
    }

    public void styleChip(LinearLayout chip, boolean selected) {
        chip.setBackground(selected
                ? rounded(t.accentSoft, t.accentBorder, 1, R_SMALL)
                : rounded(t.surface, t.line, 1, R_SMALL));
    }

    /* --------------------------------------------------------------- switch */

    public SwitchView toggle(boolean checked, SwitchView.OnCheckedChange listener) {
        SwitchView view = new SwitchView(context, this);
        view.setChecked(checked);
        view.setOnCheckedChange(listener);
        return view;
    }

    /* ------------------------------------------------------------ page + footer */

    /** Scrollable page used by every screen. */
    public ScrollView scrollPage() {
        ScrollView scroll = new ScrollView(context);
        scroll.setFillViewport(false);
        scroll.setVerticalScrollBarEnabled(false);
        return scroll;
    }

    /** Column with the web page margin: clamp(16px, 4vw, 32px) per side. */
    public LinearLayout page() {
        LinearLayout content = column();
        int side = dp(pagePaddingDp());
        content.setPadding(side, 0, side, 0);
        return content;
    }

    /** Footer above the dock, with room for the floating navigation. */
    public LinearLayout footer() {
        LinearLayout footer = column();
        footer.setPadding(0, dp(16), 0, dp(104));

        footer.addView(divider());
        View gap = spacer(12);
        footer.addView(gap);

        LinearLayout first = row();
        first.addView(text("TubeReap", 12, 700, t.ink));
        first.addView(text("  |  ", 12, 400, t.muted));
        first.addView(text(releaseLabel(), 12, 400, t.muted));
        footer.addView(first);

        LinearLayout second = row();
        LinearLayout.LayoutParams params = wrap();
        params.topMargin = dp(6);
        footer.addView(second, params);
        second.addView(icon(R.drawable.ic_code, 14, t.muted));
        TextView line = text("  Dự án Rust từ youtube-dl", 12, 400, t.muted);
        second.addView(line);
        return footer;
    }

    private String releaseLabel() {
        try {
            String name = context.getPackageManager()
                    .getPackageInfo(context.getPackageName(), 0).versionName;
            if (name != null && name.length() > 0) {
                return "Bản alpha " + name;
            }
        } catch (Exception ignored) {
            // Fall back to the generic label below.
        }
        return "Bản thử nghiệm";
    }

    /* ----------------------------------------------------------------- misc */

    /** 1px ring used for focus outlines and hero outlines. */
    public Drawable ring(int color, float radiusDp) {
        return rounded(0, color, 1, radiusDp);
    }
}
