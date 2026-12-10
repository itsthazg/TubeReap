package com.tubereap.app;

import android.content.Intent;
import android.net.Uri;
import android.text.TextUtils;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import java.util.List;

/** "Nhật ký" screen (DESIGN.md section 5.3). */
public final class LogScreen {
    private final Host host;
    private final Ui ui;
    private final ScrollView root;
    private final LinearLayout body;
    private final LinearLayout logList;
    private final ScrollView logScroll;
    private final Ui.Badge badge;
    private final View chevron;
    private final TextView clearLabel;
    private final LinearLayout clearButton;
    private final TextView feedback;
    private final LinearLayout originalLink;

    private int rendered = -1;
    private boolean expanded = true;

    public LogScreen(Host host) {
        this.host = host;
        this.ui = host.ui();
        final Theme t = ui.t;

        LinearLayout page = ui.page();

        LinearLayout intro = ui.column();
        intro.setPadding(0, ui.dp(26), 0, 0);
        intro.addView(ui.title("Nhật ký", 32, t.ink), ui.match());
        TextView description =
                ui.subtle("Xem kết quả và thông báo từ các lượt tải trong phiên.", 13);
        LinearLayout.LayoutParams descriptionParams = ui.match();
        descriptionParams.topMargin = ui.dp(6);
        intro.addView(description, descriptionParams);
        page.addView(intro, ui.match());

        LinearLayout panel = ui.panel();
        LinearLayout.LayoutParams panelParams = ui.match();
        panelParams.topMargin = ui.dp(14);
        page.addView(panel, panelParams);

        LinearLayout heading = ui.row();
        heading.setPadding(ui.dp(16), ui.dp(14), ui.dp(10), ui.dp(14));
        panel.addView(heading, ui.match());
        heading.addView(ui.tile(40, R.drawable.ic_terminal,
                t.accentSoft, t.accentText, Ui.R_CONTROL));

        LinearLayout headingText = ui.column();
        LinearLayout.LayoutParams headingTextParams =
                new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        headingTextParams.leftMargin = ui.dp(12);
        heading.addView(headingText, headingTextParams);
        headingText.addView(ui.panelTitle("Nhật ký hoạt động"));
        TextView subtitle = ui.subtle("Trạng thái và kết quả tải.", 12);
        LinearLayout.LayoutParams subtitleParams = ui.wrap();
        subtitleParams.topMargin = ui.dp(3);
        headingText.addView(subtitle, subtitleParams);

        badge = ui.badge();
        LinearLayout.LayoutParams badgeParams = ui.wrap();
        badgeParams.leftMargin = ui.dp(6);
        heading.addView(badge.view, badgeParams);

        LinearLayout chevronButton = ui.row();
        chevronButton.setGravity(Gravity.CENTER);
        chevronButton.setBackground(ui.ripple(ui.rounded(0, 0, 0, Ui.R_CONTROL),
                t.pressed, Ui.R_CONTROL));
        chevron = ui.icon(R.drawable.ic_chevron, 18, t.muted);
        chevronButton.addView(chevron);
        LinearLayout.LayoutParams chevronParams = new LinearLayout.LayoutParams(
                ui.dp(44), ui.dp(44));
        chevronParams.leftMargin = ui.dp(4);
        heading.addView(chevronButton, chevronParams);
        chevronButton.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View view) {
                setExpanded(!expanded);
            }
        });

        panel.addView(ui.divider());

        body = ui.column();
        panel.addView(body, ui.match());

        LinearLayout toolbar = ui.row();
        toolbar.setPadding(ui.dp(16), ui.dp(14), ui.dp(12), ui.dp(8));
        body.addView(toolbar, ui.match());

        TextView session = ui.monoText("PHIÊN HIỆN TẠI", 10, 500, t.muted);
        session.setLetterSpacing(0.09f);
        toolbar.addView(session,
                new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        clearButton = ui.row();
        clearButton.setPadding(ui.dp(8), ui.dp(6), ui.dp(8), ui.dp(6));
        clearButton.setBackground(ui.ripple(ui.rounded(0, 0, 0, Ui.R_SMALL),
                t.pressed, Ui.R_SMALL));
        clearButton.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View view) {
                host.log().clear();
            }
        });
        clearButton.addView(ui.icon(R.drawable.ic_trash, 13, t.muted));
        clearLabel = ui.text("Xóa nhật ký", 11, 600, t.muted);
        LinearLayout.LayoutParams clearLabelParams = ui.wrap();
        clearLabelParams.leftMargin = ui.dp(4);
        clearButton.addView(clearLabel, clearLabelParams);
        toolbar.addView(clearButton, ui.wrap());

        logScroll = ui.scrollPage();
        logScroll.setBackground(ui.rounded(t.logInset, t.line, 1, Ui.R_CONTROL));
        logScroll.setVerticalScrollBarEnabled(true);
        int height = ui.dp(240);
        LinearLayout.LayoutParams logParams = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, height);
        logParams.leftMargin = ui.dp(16);
        logParams.rightMargin = ui.dp(16);
        body.addView(logScroll, logParams);

        logList = ui.column();
        logList.setPadding(ui.dp(11), ui.dp(9), ui.dp(11), ui.dp(11));
        logScroll.addView(logList, new ScrollView.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT));

        originalLink = ui.row();
        originalLink.setPadding(ui.dp(16), ui.dp(2), ui.dp(16), ui.dp(4));
        originalLink.setVisibility(View.GONE);
        TextView open = ui.text("Mở liên kết gốc", 12, 600, t.accentText);
        open.setPaintFlags(open.getPaintFlags() | android.graphics.Paint.UNDERLINE_TEXT_FLAG);
        originalLink.addView(open);
        originalLink.addView(ui.icon(R.drawable.ic_external, 13, t.accentText));
        originalLink.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View view) {
                String url = host.log().lastUrl();
                if (url == null) {
                    return;
                }
                try {
                    Intent intent = new Intent(Intent.ACTION_VIEW, Uri.parse(url));
                    host.ui().context.startActivity(intent);
                } catch (Exception ignored) {
                    // No browser installed; nothing else to do.
                }
            }
        });
        body.addView(originalLink, ui.match());

        body.addView(ui.spacer(8));

        panel.addView(ui.divider());
        LinearLayout pathFooter = ui.row();
        pathFooter.setPadding(ui.dp(16), ui.dp(14), ui.dp(12), ui.dp(14));
        pathFooter.setBackgroundColor(t.field);
        panel.addView(pathFooter, ui.match());
        pathFooter.addView(ui.icon(R.drawable.ic_folder, 18, t.muted));

        LinearLayout pathText = ui.column();
        LinearLayout.LayoutParams pathTextParams =
                new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        pathTextParams.leftMargin = ui.dp(10);
        pathFooter.addView(pathText, pathTextParams);

        LinearLayout pathTitle = ui.row();
        pathTitle.addView(ui.text("Thư mục đầu ra", 12, 600, t.ink));
        TextView androidTag = ui.text(" · Android", 12, 400, t.muted);
        pathTitle.addView(androidTag);
        pathText.addView(pathTitle);

        TextView path = ui.monoText(host.outputPath(), 11, 400, t.muted);
        path.setMaxLines(2);
        path.setEllipsize(TextUtils.TruncateAt.MIDDLE);
        LinearLayout.LayoutParams pathParams = ui.match();
        pathParams.topMargin = ui.dp(3);
        pathText.addView(path, pathParams);

        feedback = ui.text("", 11, 400, t.successText);
        feedback.setVisibility(View.GONE);
        pathText.addView(feedback);

        LinearLayout copyButton = ui.row();
        copyButton.setGravity(Gravity.CENTER);
        copyButton.setBackground(ui.ripple(ui.rounded(t.surface, t.line, 1, Ui.R_SMALL),
                t.pressed, Ui.R_SMALL));
        final android.widget.ImageView copyIcon =
                ui.icon(R.drawable.ic_copy, 15, t.muted);
        copyButton.addView(copyIcon);
        final LinearLayout copyHolder = copyButton;
        copyButton.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View view) {
                final boolean ok = host.copyPathToClipboard();
                feedback.setText(ok ? "Đã sao chép đường dẫn."
                        : "Không thể sao chép tự động.");
                feedback.setTextColor(ok ? t.successText : t.warningText);
                feedback.setVisibility(View.VISIBLE);
                copyIcon.setImageResource(ok ? R.drawable.ic_check : R.drawable.ic_copy);
                copyIcon.setColorFilter(ok ? t.successText : t.warningText);
                copyHolder.postDelayed(new Runnable() {
                    @Override
                    public void run() {
                        copyIcon.setImageResource(R.drawable.ic_copy);
                        copyIcon.setColorFilter(t.muted);
                    }
                }, 1600);
            }
        });
        LinearLayout.LayoutParams copyParams = new LinearLayout.LayoutParams(
                ui.dp(32), ui.dp(32));
        copyParams.leftMargin = ui.dp(8);
        pathFooter.addView(copyButton, copyParams);

        page.addView(ui.footer());

        root = ui.scrollPage();
        root.addView(page, new ScrollView.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT));

        setExpanded(true);
        refresh();
    }

    public View view() {
        return root;
    }

    public void scrollToTop() {
        root.scrollTo(0, 0);
    }

    private void setExpanded(boolean value) {
        expanded = value;
        body.setVisibility(value ? View.VISIBLE : View.GONE);
        chevron.animate().rotation(value ? 0f : 180f).setDuration(240).start();
    }

    public void refresh() {
        badge.show(host.statusTone(), host.statusText());

        LogStore log = host.log();
        boolean empty = log.size() == 0;
        clearButton.setEnabled(!empty);
        clearButton.setAlpha(empty ? 0.55f : 1f);

        if (rendered == log.size()) {
            updateOriginalLink(log);
            return;
        }
        rendered = log.size();
        logList.removeAllViews();

        if (empty) {
            TextView emptyText = ui.text("Chưa có mục nào trong nhật ký.",
                    12, 400, ui.t.muted);
            emptyText.setPadding(0, ui.dp(4), 0, 0);
            logList.addView(emptyText, ui.match());
        } else {
            List<LogStore.Entry> entries = log.entries();
            for (int i = 0; i < entries.size(); i++) {
                logList.addView(logRow(entries.get(i)));
            }
        }
        updateOriginalLink(log);

        if (host.prefs().autoScroll()) {
            logScroll.post(new Runnable() {
                @Override
                public void run() {
                    logScroll.fullScroll(View.FOCUS_DOWN);
                }
            });
        }
    }

    private void updateOriginalLink(LogStore log) {
        List<LogStore.Entry> entries = log.entries();
        boolean failed = !entries.isEmpty()
                && entries.get(entries.size() - 1).kind == LogStore.WARN
                && log.lastUrl() != null;
        originalLink.setVisibility(failed ? View.VISIBLE : View.GONE);
    }

    private View logRow(LogStore.Entry entry) {
        final Theme t = ui.t;
        LinearLayout row = ui.row();
        row.setPadding(0, ui.dp(2), 0, ui.dp(2));

        row.addView(ui.monoText(entry.time, 11, 400, t.muted));

        String kindText = "INFO";
        int color = t.muted;
        if (entry.kind == LogStore.OK) {
            kindText = "OK";
            color = t.successText;
        } else if (entry.kind == LogStore.WARN) {
            kindText = "WARN";
            color = t.warningText;
        }
        TextView kind = ui.monoText(kindText, 10, 600, color);
        kind.setMinWidth(ui.dp(34));
        LinearLayout.LayoutParams kindParams = ui.wrap();
        kindParams.leftMargin = ui.dp(8);
        row.addView(kind, kindParams);

        TextView text = ui.monoText(entry.text, 11, 400, t.ink);
        text.setLineSpacing(ui.dp(2), 1.2f);
        LinearLayout.LayoutParams textParams =
                new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        textParams.leftMargin = ui.dp(7);
        row.addView(text, textParams);
        return row;
    }
}
