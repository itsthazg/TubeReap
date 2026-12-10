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

/** "Tổng quan" screen (DESIGN.md section 5.1). */
public final class OverviewScreen {
    private final Host host;
    private final Ui ui;
    private final ScrollView root;
    private final LinearLayout activityList;
    private final TextView sentValue;
    private final TextView failedValue;
    private final TextView logValue;
    private final Ui.Badge badge;
    private final NumberFormat numbers =
            NumberFormat.getIntegerInstance(new Locale("vi", "VN"));

    public OverviewScreen(Host host) {
        this.host = host;
        this.ui = host.ui();
        final Theme t = ui.t;

        LinearLayout page = ui.page();

        LinearLayout intro = ui.column();
        intro.setPadding(0, ui.dp(26), 0, 0);

        LinearLayout titleRow = ui.row();
        titleRow.addView(ui.title("Tổng quan", 32, t.ink),
                new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        badge = ui.badge();
        titleRow.addView(badge.view, ui.wrap());
        intro.addView(titleRow, ui.match());

        TextView description =
                ui.subtle("Theo dõi các lượt tải và hoạt động trong phiên này.", 13);
        LinearLayout.LayoutParams descriptionParams = ui.match();
        descriptionParams.topMargin = ui.dp(6);
        intro.addView(description, descriptionParams);
        page.addView(intro, ui.match());

        page.addView(buildHero());

        LinearLayout metrics = ui.row();
        LinearLayout.LayoutParams metricsParams = ui.match();
        metricsParams.topMargin = ui.dp(12);
        metricsParams.bottomMargin = ui.dp(16);
        page.addView(metrics, metricsParams);

        View[] cards = new View[3];
        sentValue = metric(metrics, 0, R.drawable.ic_check, "Tệp đã tải", cards);
        failedValue = metric(metrics, 1, R.drawable.ic_alert, "Lượt tải lỗi", cards);
        logValue = metric(metrics, 2, R.drawable.ic_terminal, "Mục nhật ký", cards);

        LinearLayout activity = ui.panel();
        LinearLayout heading = ui.row();
        heading.setPadding(ui.dp(16), ui.dp(17), ui.dp(12), ui.dp(14));
        LinearLayout headingText = ui.column();
        headingText.addView(ui.panelTitle("Hoạt động gần đây"));
        TextView subtitle = ui.subtle("Những cập nhật mới nhất trong phiên.", 12);
        LinearLayout.LayoutParams subtitleParams = ui.wrap();
        subtitleParams.topMargin = ui.dp(3);
        headingText.addView(subtitle, subtitleParams);
        heading.addView(headingText,
                new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        LinearLayout link = ui.row();
        link.setPadding(ui.dp(6), ui.dp(6), ui.dp(6), ui.dp(6));
        link.setBackground(ui.ripple(ui.rounded(0, 0, 0, Ui.R_SMALL),
                t.pressed, Ui.R_SMALL));
        link.addView(ui.text("Xem nhật ký", 12, 600, t.accentText));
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

        page.addView(ui.footer());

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
        hero.setMinimumHeight(ui.dp(190));
        hero.setPadding(ui.dp(16), ui.dp(16), ui.dp(12), ui.dp(16));
        hero.setBackground(ui.rounded(t.heroBg, t.accentBorder, 1, Ui.R_PANEL));

        LinearLayout left = ui.column();
        TextView title = ui.text("Tải xuống media", 24, 700, t.ink);
        title.setLetterSpacing(-0.055f);
        left.addView(title);

        TextView text = ui.subtle("Lưu video và âm thanh từ liên kết trực tiếp.", 12);
        text.setMaxWidth(ui.dp(190));
        LinearLayout.LayoutParams textParams = ui.wrap();
        textParams.topMargin = ui.dp(6);
        left.addView(text, textParams);

        final Ui.Action action = ui.primaryButton("Tạo lượt tải", R.drawable.ic_download);
        action.view.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View view) {
                host.goTo(Host.DOWNLOAD);
            }
        });
        LinearLayout.LayoutParams actionParams = ui.wrap();
        actionParams.topMargin = ui.dp(15);
        left.addView(action.view, actionParams);

        hero.addView(left,
                new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        HeroTile tile = new HeroTile(ui.context, ui);
        LinearLayout.LayoutParams tileParams = new LinearLayout.LayoutParams(ui.dp(96), ui.dp(140));
        tileParams.leftMargin = ui.dp(10);
        hero.addView(tile, tileParams);
        return hero;
    }

    private TextView metric(LinearLayout row, int index, int iconRes,
                            String label, View[] out) {
        final Theme t = ui.t;
        LinearLayout card = ui.panel();
        card.setOrientation(LinearLayout.VERTICAL);
        card.setPadding(ui.dp(8), ui.dp(8), ui.dp(8), ui.dp(8));

        LinearLayout.LayoutParams cardParams =
                new LinearLayout.LayoutParams(0, ui.dp(106), 1f);
        if (index > 0) {
            cardParams.leftMargin = ui.dp(6);
        }
        row.addView(card, cardParams);
        out[index] = card;

        card.addView(ui.tile(23, iconRes, t.accentSoft, t.accentText, Ui.R_SMALL));

        View flexible = new View(ui.context);
        card.addView(flexible,
                new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));

        TextView value = ui.monoText("0", 26, 600, t.ink);
        value.setLetterSpacing(-0.05f);
        card.addView(value);

        TextView caption = ui.text(label, 11, 600, t.ink);
        LinearLayout.LayoutParams captionParams = ui.wrap();
        captionParams.topMargin = ui.dp(2);
        card.addView(caption, captionParams);
        return value;
    }

    public void scrollToTopIfNeeded() {
        scrollToTop();
    }

    public void refresh() {
        badge.show(host.statusTone(), host.statusText());
        LogStore log = host.log();
        sentValue.setText(numbers.format(log.sentCount()));
        failedValue.setText(numbers.format(log.failedCount()));
        logValue.setText(numbers.format(log.size()));

        activityList.removeAllViews();
        List<LogStore.Entry> entries = log.entries();
        if (entries.isEmpty()) {
            TextView empty = ui.text("Chưa có mục nào trong nhật ký.", 12, 400, ui.t.muted);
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
