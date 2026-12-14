package com.tubereap.app;

import android.text.TextUtils;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import java.text.NumberFormat;
import java.util.List;
import java.util.Locale;

/** Overview screen: hero, counters and the latest activity. */
public final class OverviewScreen {
    private final Host host;
    private final Ui ui;
    private final Lang lang;
    private final ScrollView root;
    private final LinearLayout activityList;
    private final TextView sentValue;
    private final TextView failedValue;
    private final TextView logValue;
    private final Ui.Badge badge;
    private final NumberFormat numbers;

    public OverviewScreen(Host host) {
        this.host = host;
        this.ui = host.ui();
        this.lang = host.lang();
        final Theme t = ui.t;
        this.numbers = NumberFormat.getIntegerInstance(
                lang.code.equals("vi") ? new Locale("vi", "VN") : Locale.US);

        LinearLayout page = ui.page();

        badge = ui.badge();
        page.addView(Components.intro(ui, lang.s("ovTitle"), lang.s("ovDesc"), badge));

        page.addView(buildHero());

        LinearLayout metrics = ui.row();
        LinearLayout.LayoutParams metricsParams = ui.match();
        metricsParams.topMargin = ui.dp(12);
        metricsParams.bottomMargin = ui.dp(16);
        page.addView(metrics, metricsParams);

        sentValue = metric(metrics, 0, R.drawable.ic_check, lang.s("mSent"),
                lang.s("mSentNote"), true);
        failedValue = metric(metrics, 1, R.drawable.ic_alert, lang.s("mErrors"),
                lang.s("mErrorsNote"), false);
        logValue = metric(metrics, 2, R.drawable.ic_terminal, lang.s("mLogs"),
                lang.s("mLogsNote"), false);

        LinearLayout activity = ui.panel();
        LinearLayout heading = ui.row();
        heading.setGravity(Gravity.TOP);
        heading.setPadding(ui.dp(16), ui.dp(17), ui.dp(12), ui.dp(14));

        LinearLayout headingText = ui.column();
        headingText.addView(ui.panelTitle(lang.s("actTitle")));
        TextView subtitle = ui.subtle(lang.s("actSub"), 12);
        LinearLayout.LayoutParams subtitleParams = ui.wrap();
        subtitleParams.topMargin = ui.dp(3);
        headingText.addView(subtitle, subtitleParams);
        heading.addView(headingText,
                new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        LinearLayout link = ui.row();
        link.setPadding(ui.dp(4), ui.dp(4), ui.dp(4), ui.dp(4));
        link.setBackground(ui.ripple(ui.rounded(0, 0, 0, Ui.R_SMALL),
                t.pressed, Ui.R_SMALL));
        link.addView(ui.text(lang.s("viewLog"), 12, 600, t.accentText));
        link.addView(ui.icon(R.drawable.ic_arrow, 14, t.accentText));
        link.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View view) {
                host.goTo(Host.LOG);
            }
        });
        heading.addView(link, ui.wrap());
        activity.addView(heading);
        activity.addView(ui.divider());

        activityList = ui.column();
        activity.addView(activityList);
        page.addView(activity, ui.match());

        page.addView(Components.footer(host));

        root = ui.scrollPage();
        root.addView(page, new ScrollView.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT));
        refresh();
    }

    public View view() {
        return root;
    }

    public void scrollToTop() {
        root.scrollTo(0, 0);
    }

    private View buildHero() {
        final Theme t = ui.t;
        LinearLayout hero = ui.row();
        hero.setGravity(Gravity.TOP);
        hero.setPadding(ui.dp(18), ui.dp(18), ui.dp(14), ui.dp(18));
        hero.setBackground(ui.rounded(t.heroBg, t.accentBorder, 1, Ui.R_PANEL));

        LinearLayout left = ui.column();
        TextView title = ui.text(lang.s("heroTitle"), 24, 700, t.ink);
        title.setLetterSpacing(-0.04f);
        left.addView(title);

        TextView text = ui.subtle(lang.s("heroText"), 12);
        text.setMaxWidth(ui.dp(330));
        LinearLayout.LayoutParams textParams = ui.wrap();
        textParams.topMargin = ui.dp(6);
        left.addView(text, textParams);

        LinearLayout actions = ui.row();
        actions.setGravity(Gravity.CENTER_VERTICAL);
        LinearLayout.LayoutParams actionsParams = ui.wrap();
        actionsParams.topMargin = ui.dp(15);
        left.addView(actions, actionsParams);

        final Ui.Action start = ui.primaryButton(lang.s("heroBtn"), R.drawable.ic_download);
        start.view.setMinimumWidth(0);
        start.view.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View view) {
                host.goTo(Host.DOWNLOAD);
            }
        });
        final Ui.Action apk = ui.secondaryButton(lang.s("apkBtn"), R.drawable.ic_android);
        apk.view.setMinimumWidth(0);
        apk.view.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View view) {
                host.downloadApk();
            }
        });

        float widthDp = ui.viewportWidthDp();
        if (widthDp < 380) {
            actions.setOrientation(LinearLayout.VERTICAL);
            actions.addView(start.view, new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
            LinearLayout.LayoutParams apkParams = ui.match();
            apkParams.topMargin = ui.dp(8);
            actions.addView(apk.view, apkParams);
        } else {
            actions.addView(start.view, new LinearLayout.LayoutParams(
                    0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
            LinearLayout.LayoutParams apkParams = new LinearLayout.LayoutParams(
                    0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
            apkParams.leftMargin = ui.dp(8);
            actions.addView(apk.view, apkParams);
        }

        hero.addView(left, new LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        /* Web hides the hero tile at the 510px breakpoint. */
        if (!ui.isSmall()) {
            HeroTile tile = new HeroTile(ui.context, ui);
            LinearLayout.LayoutParams tileParams =
                    new LinearLayout.LayoutParams(ui.dp(110), ui.dp(154));
            tileParams.leftMargin = ui.dp(12);
            hero.addView(tile, tileParams);
        }
        return hero;
    }

    private TextView metric(LinearLayout row, int index, int iconRes,
                            String label, String note, boolean success) {
        final Theme t = ui.t;
        LinearLayout card = ui.panel();
        card.setOrientation(LinearLayout.VERTICAL);
        card.setPadding(ui.dp(8), ui.dp(8), ui.dp(8), ui.dp(8));

        LinearLayout.LayoutParams cardParams =
                new LinearLayout.LayoutParams(0, ui.dp(106), 1f);
        if (index > 0) {
            /* Web metrics gap: 12px desktop, 6px at the 640px breakpoint. */
            cardParams.leftMargin = ui.dp(ui.isPhone() ? 6 : 12);
        }
        row.addView(card, cardParams);

        int bg = t.field;
        int fg = t.muted;
        if (success) {
            bg = t.successBg;
            fg = t.successText;
        } else if (index == 1) {
            bg = t.warningBg;
            fg = t.warningText;
        }
        card.addView(ui.tile(23, iconRes, bg, fg, Ui.R_SMALL));

        card.addView(new View(ui.context),
                new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));

        TextView value = ui.monoText("0", 26, 600, t.ink);
        value.setLetterSpacing(-0.05f);
        card.addView(value);

        TextView caption = ui.text(label, 11, 600, t.ink);
        LinearLayout.LayoutParams captionParams = ui.wrap();
        captionParams.topMargin = ui.dp(2);
        card.addView(caption, captionParams);

        /* Web hides the metric note at the 640px breakpoint. */
        if (!ui.isPhone()) {
            TextView noteView = ui.subtle(note, 11);
            card.addView(noteView);
        }
        return value;
    }

    public void refresh() {
        if (badge != null) {
            badge.show(host.statusTone(), host.statusText());
        }
        if (sentValue != null) {
            sentValue.setText(numbers.format(host.sentCount()));
            failedValue.setText(numbers.format(host.errorCount()));
            logValue.setText(numbers.format(host.log().size()));
        }

        if (activityList == null) {
            return;
        }
        activityList.removeAllViews();
        List<LogStore.Entry> entries = host.log().entries();
        if (entries.isEmpty()) {
            TextView empty = ui.text(lang.s("logEmpty"), 12, 400, ui.t.muted);
            empty.setPadding(ui.dp(16), ui.dp(14), ui.dp(16), ui.dp(16));
            activityList.addView(empty, ui.match());
            return;
        }
        int shown = 0;
        for (int i = entries.size() - 1; i >= 0 && shown < 3; i--, shown++) {
            if (shown > 0) {
                activityList.addView(ui.divider());
            }
            activityList.addView(activityRow(entries.get(i)));
        }
    }

    private View activityRow(LogStore.Entry entry) {
        final Theme t = ui.t;
        LinearLayout row = ui.row();
        row.setPadding(ui.dp(16), ui.dp(10), ui.dp(16), ui.dp(10));

        int icon = R.drawable.ic_info;
        int bg = t.field;
        int fg = t.muted;
        if (entry.kind == LogStore.OK) {
            icon = R.drawable.ic_check;
            bg = t.successBg;
            fg = t.successText;
        } else if (entry.kind == LogStore.WARN) {
            icon = R.drawable.ic_alert;
            bg = t.warningBg;
            fg = t.warningText;
        }
        row.addView(ui.tile(26, icon, bg, fg, Ui.R_SMALL));

        TextView text = ui.text(entry.text.replace('\n', ' '), 12, 400, t.ink);
        text.setMaxLines(3);
        text.setEllipsize(TextUtils.TruncateAt.END);
        LinearLayout.LayoutParams textParams =
                new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        textParams.leftMargin = ui.dp(10);
        textParams.rightMargin = ui.dp(8);
        row.addView(text, textParams);

        row.addView(ui.monoText(entry.time, 11, 400, t.muted));
        return row;
    }
}
