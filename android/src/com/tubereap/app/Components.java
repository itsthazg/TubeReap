package com.tubereap.app;

import android.graphics.Paint;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.LinearLayout;
import android.widget.TextView;

/** Reusable native versions of the web app's panels, links and footer. */
public final class Components {
    private Components() {
    }

    public static TextView link(Ui ui, CharSequence text, final Runnable action) {
        TextView view = ui.text(text, 12, 600, ui.t.accentText);
        view.setPaintFlags(view.getPaintFlags() | Paint.UNDERLINE_TEXT_FLAG);
        view.setPadding(ui.dp(2), ui.dp(6), ui.dp(2), ui.dp(6));
        view.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                action.run();
            }
        });
        return view;
    }

    public static LinearLayout footer(final Host host) {
        final Ui ui = host.ui();
        final Lang lang = host.lang();
        final Theme t = ui.t;
        LinearLayout footer = ui.column();
        footer.setPadding(0, ui.dp(26), 0, ui.dp(104));
        footer.addView(ui.divider());

        LinearLayout brandRow = ui.row();
        brandRow.setPadding(ui.dp(4), ui.dp(18), ui.dp(4), 0);
        brandRow.addView(ui.text("TubeReap", 12, 700, t.ink));
        TextView version = ui.text("  ·  0.0.1A (ALPHA)", 12, 400, t.muted);
        brandRow.addView(version);
        footer.addView(brandRow);

        LinearLayout rustRow = ui.row();
        rustRow.setPadding(ui.dp(4), ui.dp(4), ui.dp(4), 0);
        rustRow.addView(ui.icon(R.drawable.ic_code, 14, t.muted));
        TextView rust = ui.text("  " + lang.s("footerRust"), 12, 400, t.muted);
        rustRow.addView(rust);
        TextView apk = link(ui, lang.s("footerApk"), new Runnable() {
            @Override
            public void run() {
                host.downloadApk();
            }
        });
        LinearLayout.LayoutParams apkParams = ui.wrap();
        apkParams.leftMargin = ui.dp(10);
        rustRow.addView(apk, apkParams);
        footer.addView(rustRow);

        LinearLayout legal = ui.row();
        legal.setPadding(ui.dp(2), 0, ui.dp(2), 0);
        legal.addView(link(ui, lang.s("termsLink"), new Runnable() {
            @Override
            public void run() {
                host.openLegal("terms");
            }
        }));
        legal.addView(space(ui, 10));
        legal.addView(link(ui, lang.s("footerPrivacy"), new Runnable() {
            @Override
            public void run() {
                host.openLegal("privacy");
            }
        }));
        legal.addView(space(ui, 10));
        legal.addView(link(ui, lang.s("footerCookies"), new Runnable() {
            @Override
            public void run() {
                host.openLegal("cookies");
            }
        }));
        footer.addView(legal);

        TextView server = ui.text(host.serverVersion(), 11, 400, t.muted);
        server.setPadding(ui.dp(4), ui.dp(4), ui.dp(4), 0);
        footer.addView(server);
        host.registerServerText(server);
        return footer;
    }

    public static LinearLayout intro(Ui ui, String title, String description, Ui.Badge badge) {
        LinearLayout intro = ui.row();
        intro.setGravity(Gravity.TOP);
        intro.setPadding(0, ui.dp(26), 0, ui.dp(18));

        LinearLayout texts = ui.column();
        texts.addView(ui.title(title, ui.context.getResources().getDisplayMetrics().widthPixels
                / ui.density() < 640 ? 28 : 32, ui.t.ink));
        TextView desc = ui.subtle(description, 13);
        LinearLayout.LayoutParams descParams = ui.match();
        descParams.topMargin = ui.dp(4);
        texts.addView(desc, descParams);
        intro.addView(texts, new LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        if (badge != null) {
            LinearLayout.LayoutParams badgeParams = ui.wrap();
            badgeParams.leftMargin = ui.dp(12);
            intro.addView(badge.view, badgeParams);
        }
        return intro;
    }

    public static LinearLayout sectionTitle(Ui ui, String text) {
        LinearLayout section = ui.column();
        TextView title = ui.text(text, 22, 700, ui.t.ink);
        title.setLetterSpacing(-0.03f);
        section.addView(title);
        LinearLayout.LayoutParams params = ui.match();
        params.topMargin = ui.dp(8);
        section.setLayoutParams(params);
        return section;
    }

    /** Row with divider on top (except the first) and an optional control. */
    public static LinearLayout settingRow(Ui ui, boolean first, String title,
                                          String description, View control,
                                          boolean controlOnItsOwnLine) {
        LinearLayout row = controlOnItsOwnLine ? ui.column() : ui.row();
        row.setGravity(controlOnItsOwnLine ? Gravity.NO_GRAVITY : Gravity.CENTER_VERTICAL);
        row.setPadding(ui.dp(16), ui.dp(16), ui.dp(16), ui.dp(16));
        if (!first) {
            row.setBackground(ui.rounded(0, 0, 0, 0));
        }
        LinearLayout texts = ui.column();
        texts.addView(ui.text(title, 14, 600, ui.t.ink));
        TextView sub = ui.subtle(description, 12);
        sub.setMaxWidth(ui.dp(330));
        LinearLayout.LayoutParams subParams = ui.match();
        subParams.topMargin = ui.dp(3);
        texts.addView(sub, subParams);

        if (controlOnItsOwnLine) {
            row.addView(texts, ui.match());
            LinearLayout.LayoutParams controlParams = ui.match();
            controlParams.topMargin = ui.dp(12);
            row.addView(control, controlParams);
        } else {
            row.addView(texts, new LinearLayout.LayoutParams(
                    0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
            LinearLayout.LayoutParams controlParams = ui.wrap();
            controlParams.leftMargin = ui.dp(12);
            row.addView(control, controlParams);
        }
        return row;
    }

    public static View rowDivider(Ui ui) {
        return ui.divider();
    }

    public static View space(Ui ui, float dp) {
        View view = new View(ui.context);
        view.setLayoutParams(new LinearLayout.LayoutParams(ui.dp(dp), 1));
        return view;
    }

    public static TextView muted(Ui ui, String text, float size) {
        return ui.subtle(text, size);
    }

    /** A square icon button used for close/collapse. */
    public static LinearLayout iconButton(Ui ui, int icon, final Runnable action) {
        LinearLayout button = ui.row();
        button.setGravity(Gravity.CENTER);
        button.setLayoutParams(new LinearLayout.LayoutParams(ui.dp(44), ui.dp(44)));
        button.setBackground(ui.ripple(ui.rounded(0, 0, 0, Ui.R_CONTROL),
                ui.t.pressed, Ui.R_CONTROL));
        button.addView(ui.icon(icon, 20, ui.t.muted));
        button.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                action.run();
            }
        });
        return button;
    }
}
