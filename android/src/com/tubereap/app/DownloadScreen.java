package com.tubereap.app;

import android.content.res.ColorStateList;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Color;
import android.net.Uri;
import android.text.Editable;
import android.text.SpannableStringBuilder;
import android.text.Spanned;
import android.text.TextUtils;
import android.text.TextWatcher;
import android.text.method.LinkMovementMethod;
import android.text.style.ClickableSpan;
import android.text.style.ForegroundColorSpan;
import android.text.style.UnderlineSpan;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.inputmethod.EditorInfo;
import android.widget.EditText;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
import android.widget.ScrollView;
import android.widget.TextView;

import java.net.HttpURLConnection;
import java.net.URL;
import java.util.ArrayList;
import java.util.List;

/** Native version of the Y2Mate-style download screen. */
public final class DownloadScreen {
    private final DownloadHost host;
    private final Ui ui;
    private final Lang lang;
    private final Theme t;
    private final ScrollView root;
    private final EditText urlEdit;
    private final LinearLayout pasteButton;
    private final TextView errorView;
    private final Ui.Action startButton;
    private final LinearLayout metaHost;
    private final ImageView metaThumb;
    private final TextView metaTitle;
    private final TextView metaLine;
    private final TextView metaExtra;
    private final LinearLayout formatBlock;
    private final LinearLayout tabList;
    private final List<LinearLayout> tabCells = new ArrayList<LinearLayout>();
    private final List<TextView> tabLabels = new ArrayList<TextView>();
    private final List<ImageView> tabIcons = new ArrayList<ImageView>();
    private final List<String> tabValues = new ArrayList<String>();
    private final LinearLayout tableHost;
    private final LinearLayout progressWrap;
    private final ProgressBar progressBar;
    private final TextView progressText;
    private Ui.Badge notesBadge;
    private final List<TextView> faqAnswers = new ArrayList<TextView>();
    private final List<ImageView> faqChevrons = new ArrayList<ImageView>();

    private MediaInfo shownInfo;
    private String shownTab;
    private int openFaq = -1;
    private String loadedThumb;
    private boolean syncingText;

    public DownloadScreen(DownloadHost host) {
        this.host = host;
        this.ui = host.ui();
        this.lang = host.lang();
        this.t = ui.t;

        LinearLayout page = ui.page();
        page.addView(Components.intro(ui, lang.s("dlTitle"), lang.s("dlDesc"), null));

        LinearLayout stack = ui.column();
        page.addView(stack, ui.match());

        /* ---------------------------------------------------- setup panel */
        LinearLayout setup = ui.panel();
        setup.addView(ui.panelHeading(R.drawable.ic_sliders,
                lang.s("setupTitle"), lang.s("setupSub")));
        setup.addView(ui.divider());

        LinearLayout fields = ui.column();
        fields.setPadding(ui.dp(16), ui.dp(20), ui.dp(16), ui.dp(20));
        setup.addView(fields);

        TextView urlLabel = ui.label(lang.s("urlLabel"));
        fields.addView(urlLabel);

        Ui.Field field = ui.field(R.drawable.ic_link, lang.s("urlPlaceholder"), true);
        LinearLayout inputGroup = field.row;
        inputGroup.setMinimumHeight(ui.dp(56));
        inputGroup.setBackground(ui.rounded(t.field, t.fieldBorder, 1, 10));
        urlEdit = field.edit;
        /* 16px like the web input (already set by Ui.field); >=16 stops IME zoom. */
        urlEdit.setInputType(android.text.InputType.TYPE_CLASS_TEXT
                | android.text.InputType.TYPE_TEXT_VARIATION_URI);
        urlEdit.setImeOptions(EditorInfo.IME_ACTION_GO);
        urlEdit.setSingleLine(true);

        pasteButton = ui.inlineButton(R.drawable.ic_clipboard, lang.s("paste"));
        pasteButton.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View view) {
                host.pasteClipboard();
            }
        });
        LinearLayout.LayoutParams pasteParams = ui.wrap();
        pasteParams.rightMargin = ui.dp(2);
        inputGroup.addView(pasteButton, pasteParams);
        LinearLayout.LayoutParams inputParams = ui.match();
        inputParams.topMargin = ui.dp(8);
        fields.addView(inputGroup, inputParams);

        errorView = ui.text("", 12, 400, t.accentText);
        errorView.setVisibility(View.GONE);
        LinearLayout.LayoutParams errorParams = ui.match();
        errorParams.topMargin = ui.dp(6);
        fields.addView(errorView, errorParams);

        startButton = ui.startButton(lang.s("startBtn"), R.drawable.ic_arrow);
        startButton.view.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View view) {
                host.fetchInfo();
            }
        });
        LinearLayout.LayoutParams startParams = ui.match();
        startParams.topMargin = ui.dp(19);
        fields.addView(startButton.view, startParams);

        TextView terms = termsLine();
        LinearLayout.LayoutParams termsParams = ui.match();
        termsParams.topMargin = ui.dp(10);
        fields.addView(terms, termsParams);

        /* ------------------------------------------------------ meta card */
        metaHost = ui.column();
        metaHost.setVisibility(View.GONE);
        LinearLayout metaCard = new LinearLayout(ui.context);
        metaCard.setBackground(ui.rounded(t.field, t.line, 1, Ui.R_CONTROL));
        metaCard.setPadding(ui.dp(12), ui.dp(12), ui.dp(12), ui.dp(12));

        metaThumb = new ImageView(ui.context);
        metaThumb.setScaleType(ImageView.ScaleType.CENTER_CROP);
        metaThumb.setBackground(ui.rounded(t.logInset, 0, 0, Ui.R_SMALL));
        metaThumb.setClipToOutline(true);

        /* Web meta card: row with a 128px (96px <=640px) 16:9 thumb,
           stacking to a full-width thumb at the 510px breakpoint. */
        LinearLayout metaTexts = ui.column();
        if (ui.isSmall()) {
            metaCard.setOrientation(LinearLayout.VERTICAL);
            metaTexts.setLayoutParams(ui.match());
            metaCard.addView(metaThumb, new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ui.dp(158)));
        } else {
            metaCard.setOrientation(LinearLayout.HORIZONTAL);
            metaCard.setGravity(Gravity.TOP);
            int thumbW = ui.isPhone() ? 96 : 128;
            metaCard.addView(metaThumb, new LinearLayout.LayoutParams(
                    ui.dp(thumbW), ui.dp(thumbW * 9f / 16f)));
            LinearLayout.LayoutParams textsParams = new LinearLayout.LayoutParams(
                    0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
            textsParams.leftMargin = ui.dp(14);
            metaTexts.setLayoutParams(textsParams);
        }

        metaTitle = ui.text("", 14, 600, t.ink);
        metaTitle.setMaxLines(2);
        metaTitle.setEllipsize(TextUtils.TruncateAt.END);
        LinearLayout.LayoutParams metaTitleParams = ui.match();
        metaTitleParams.topMargin = ui.isSmall() ? ui.dp(10) : 0;
        metaTexts.addView(metaTitle, metaTitleParams);

        metaLine = ui.subtle("", 12);
        metaLine.setMaxLines(2);
        LinearLayout.LayoutParams metaLineParams = ui.match();
        metaLineParams.topMargin = ui.dp(2);
        metaTexts.addView(metaLine, metaLineParams);

        metaExtra = ui.monoText("", 11, 400, t.muted);
        LinearLayout.LayoutParams metaExtraParams = ui.match();
        metaExtraParams.topMargin = ui.dp(2);
        metaTexts.addView(metaExtra, metaExtraParams);

        metaCard.addView(metaTexts);

        metaHost.addView(metaCard, ui.match());
        LinearLayout.LayoutParams metaParams = ui.match();
        metaParams.topMargin = ui.dp(19);
        fields.addView(metaHost, metaParams);

        /* --------------------------------------------------- format block */
        formatBlock = ui.column();
        formatBlock.setVisibility(View.GONE);
        LinearLayout.LayoutParams formatParams = ui.match();
        formatParams.topMargin = ui.dp(19);
        fields.addView(formatBlock, formatParams);

        TextView formatText = ui.subtle(lang.s("fmtBlockText"), 12);
        LinearLayout.LayoutParams formatTextParams = ui.match();
        formatTextParams.bottomMargin = ui.dp(10);
        formatBlock.addView(formatText, formatTextParams);

        LinearLayout formatCard = ui.column();
        formatCard.setBackground(ui.rounded(t.surface, t.line, 1, Ui.R_SMALL));
        formatBlock.addView(formatCard, ui.match());

        tabList = ui.row();
        tabList.setGravity(Gravity.CENTER_VERTICAL);
        formatCard.addView(tabList, ui.match());
        /* Open/Closed: tabs are data — adding a tab means adding one
           entry here, without touching the render/styling code below. */
        Object[][] tabs = {
                {R.drawable.ic_audio, "Audio", "audio"},
                {R.drawable.ic_video, "Video", "video"},
                {R.drawable.ic_plus, "Other", "other"}};
        for (int i = 0; i < tabs.length; i++) {
            addTab(i, (Integer) tabs[i][0], (String) tabs[i][1], (String) tabs[i][2]);
        }
        formatCard.addView(ui.divider());

        tableHost = ui.column();
        formatCard.addView(tableHost, ui.match());

        /* ------------------------------------------------------ progress */
        progressWrap = ui.column();
        progressWrap.setVisibility(View.GONE);
        LinearLayout.LayoutParams progressParams = ui.match();
        progressParams.topMargin = ui.dp(19);
        fields.addView(progressWrap, progressParams);

        progressBar = new ProgressBar(ui.context, null,
                android.R.attr.progressBarStyleHorizontal);
        progressBar.setMax(100);
        progressBar.setProgressTintList(ColorStateList.valueOf(t.accent));
        progressBar.setProgressBackgroundTintList(ColorStateList.valueOf(t.accentSoft));
        progressBar.setMinimumHeight(ui.dp(6));
        LinearLayout.LayoutParams barParams = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ui.dp(6));
        progressWrap.addView(progressBar, barParams);

        progressText = ui.subtle("", 12);
        LinearLayout.LayoutParams progressTextParams = ui.match();
        progressTextParams.topMargin = ui.dp(6);
        progressWrap.addView(progressText, progressTextParams);

        stack.addView(setup, ui.match());

        /* --------------------------------------------------------- notes */
        stack.addView(notesPanel(), ui.match());
        stack.addView(howSection(), ui.match());
        stack.addView(advantagesSection(), ui.match());
        stack.addView(faqSection(), ui.match());
        page.addView(Components.footer(host));

        root = ui.scrollPage();
        root.addView(page, new ScrollView.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT));

        urlEdit.addTextChangedListener(new TextWatcher() {
            @Override
            public void beforeTextChanged(CharSequence s, int start, int count, int after) {
            }

            @Override
            public void onTextChanged(CharSequence s, int start, int before, int count) {
            }

            @Override
            public void afterTextChanged(Editable editable) {
                if (syncingText) {
                    return;
                }
                host.setUrl(editable.toString());
                if (host.urlError() != null) {
                    host.clearUrlError();
                    showError();
                }
            }
        });
        urlEdit.setOnEditorActionListener(new TextView.OnEditorActionListener() {
            @Override
            public boolean onEditorAction(TextView view, int actionId, android.view.KeyEvent event) {
                if (actionId == EditorInfo.IME_ACTION_GO
                        || actionId == EditorInfo.IME_ACTION_NEXT
                        || actionId == EditorInfo.IME_ACTION_DONE) {
                    host.fetchInfo();
                    return true;
                }
                return false;
            }
        });
        setUrl(host.url());
        refresh();
    }

    public View view() {
        return root;
    }

    public void scrollToTop() {
        root.scrollTo(0, 0);
    }

    public void setUrl(String value) {
        String text = value == null ? "" : value;
        if (text.equals(urlEdit.getText().toString())) {
            return;
        }
        syncingText = true;
        urlEdit.setText(text);
        urlEdit.setSelection(text.length());
        syncingText = false;
    }

    public void refresh() {
        setUrl(host.url());

        String error = host.urlError();
        if (error == null || error.length() == 0) {
            errorView.setVisibility(View.GONE);
        } else {
            errorView.setText(error);
            errorView.setVisibility(View.VISIBLE);
        }

        if (host.busyInfo()) {
            startButton.setBusy(true, lang.s("converting"));
        } else {
            startButton.setBusy(false);
            startButton.view.setEnabled(!host.busy());
            startButton.view.setAlpha(host.busy() ? 0.75f : 1f);
        }
        pasteButton.setEnabled(!host.busy());
        pasteButton.setAlpha(host.busy() ? 0.55f : 1f);

        MediaInfo info = host.info();
        if (info == null) {
            metaHost.setVisibility(View.GONE);
            formatBlock.setVisibility(View.GONE);
        } else {
            if (info != shownInfo) {
                shownInfo = info;
                fillMeta(info);
            }
            metaHost.setVisibility(View.VISIBLE);
            formatBlock.setVisibility(View.VISIBLE);
            String tab = host.fmtTab();
            if (!tab.equals(shownTab)) {
                shownTab = tab;
            }
            styleTabs(tab);
            rebuildTable(info, tab);
        }

        boolean showProgress = host.busy() || host.justDone();
        progressWrap.setVisibility(showProgress ? View.VISIBLE : View.GONE);
        if (showProgress) {
            if (host.justDone()) {
                progressBar.setIndeterminate(false);
                progressBar.setProgress(100);
                progressBar.setProgressTintList(ColorStateList.valueOf(t.successText));
                progressText.setTextColor(t.successText);
                progressText.setText(lang.s("downloadDone"));
            } else {
                progressBar.setIndeterminate(true);
                progressBar.setProgressTintList(ColorStateList.valueOf(t.accent));
                progressText.setTextColor(t.muted);
                progressText.setText(host.progressText());
            }
        }

        notesBadge.show(host.statusTone(), host.statusText());
    }

    private TextView termsLine() {
        SpannableStringBuilder builder = new SpannableStringBuilder();
        builder.append(lang.s("termsPre"));
        String linkText = lang.s("termsLink");
        int start = builder.length();
        builder.append(linkText);
        int end = builder.length();
        builder.setSpan(new ClickableSpan() {
            @Override
            public void onClick(View widget) {
                host.openLegal("terms");
            }

            @Override
            public void updateDrawState(android.text.TextPaint ds) {
                ds.setColor(t.accentText);
                ds.setUnderlineText(true);
            }
        }, start, end, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
        builder.setSpan(new ForegroundColorSpan(t.accentText), start, end,
                Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
        builder.setSpan(new UnderlineSpan(), start, end, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
        builder.append(lang.s("termsPost"));

        TextView view = ui.text(builder, 12, 400, t.muted);
        view.setMovementMethod(LinkMovementMethod.getInstance());
        view.setHighlightColor(Color.TRANSPARENT);
        return view;
    }

    private void addTab(int index, int icon, String label, final String value) {
        LinearLayout cell = ui.row();
        cell.setGravity(Gravity.CENTER);
        cell.setMinimumHeight(ui.dp(52));
        cell.setPadding(ui.dp(4), 0, ui.dp(4), 0);

        ImageView iconView = ui.icon(icon, ui.isPhone() ? 16 : 20, t.muted);
        cell.addView(iconView);
        /* Web fmt tabs: 20px desktop, 15px at the 640px breakpoint. */
        TextView text = ui.text(label, ui.isPhone() ? 15 : 20, 600, t.muted);
        LinearLayout.LayoutParams textParams = ui.wrap();
        textParams.leftMargin = ui.dp(ui.isPhone() ? 4 : 8);
        cell.addView(text, textParams);

        cell.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View view) {
                host.setFmtTab(value);
            }
        });
        tabList.addView(cell, new LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        tabCells.add(cell);
        tabLabels.add(text);
        tabIcons.add(iconView);
        tabValues.add(value);
        if (index > 0) {
            View gap = new View(ui.context);
            tabList.addView(gap, new LinearLayout.LayoutParams(ui.dp(2), 1));
        }
    }

    private void styleTabs(String tab) {
        for (int i = 0; i < tabCells.size(); i++) {
            boolean selected = tabValues.get(i).equals(tab);
            tabCells.get(i).setBackground(selected
                    ? ui.rounded(t.pressed, t.line, 1, Ui.R_SMALL)
                    : ui.rounded(0, 0, 0, Ui.R_SMALL));
            int color = selected ? t.tabActive : t.muted;
            tabLabels.get(i).setTextColor(color);
            tabIcons.get(i).setColorFilter(color);
        }
    }

    private void fillMeta(MediaInfo info) {
        metaTitle.setText(info.titleOr(lang.s("noTitle")));
        List<String> parts = new ArrayList<String>();
        if (info.uploader != null) {
            parts.add(info.uploader);
        }
        String duration = info.durationLabel();
        if (duration.length() > 0) {
            parts.add(duration);
        }
        if (info.extractor != null) {
            parts.add(info.extractor);
        }
        metaLine.setText(join(parts, "  ·  "));
        String hostName = "";
        if (info.webpageUrl != null) {
            try {
                hostName = Uri.parse(info.webpageUrl).getHost();
            } catch (Exception ignored) {
                hostName = info.webpageUrl;
            }
        }
        metaExtra.setText(hostName == null ? "" : hostName);

        if (info.thumbnail != null && !info.thumbnail.equals(loadedThumb)) {
            loadedThumb = info.thumbnail;
            metaThumb.setTag(info.thumbnail);
            metaThumb.setImageDrawable(null);
            loadThumbnail(info.thumbnail);
        }
    }

    private void loadThumbnail(final String url) {
        new Thread(new Runnable() {
            @Override
            public void run() {
                HttpURLConnection connection = null;
                try {
                    connection = (HttpURLConnection) new URL(url).openConnection();
                    connection.setConnectTimeout(8000);
                    connection.setReadTimeout(12000);
                    connection.setInstanceFollowRedirects(true);
                    connection.setRequestProperty("User-Agent", "TubeReap/0.0.1A");
                    final Bitmap bitmap = BitmapFactory.decodeStream(connection.getInputStream());
                    if (bitmap == null) {
                        return;
                    }
                    metaThumb.post(new Runnable() {
                        @Override
                        public void run() {
                            if (url.equals(metaThumb.getTag())) {
                                metaThumb.setImageBitmap(bitmap);
                            }
                        }
                    });
                } catch (Exception ignored) {
                    // The thumbnail is optional decoration.
                } finally {
                    if (connection != null) {
                        connection.disconnect();
                    }
                }
            }
        }, "tubereap-thumbnail").start();
    }

    private void rebuildTable(MediaInfo info, String tab) {
        List<MediaInfo.Row> rows;
        String empty;
        if ("audio".equals(tab)) {
            rows = info.audioRows();
            empty = lang.s("fmtEmptyAudio");
        } else if ("other".equals(tab)) {
            rows = info.otherRows();
            empty = lang.s("fmtEmptyOther");
        } else {
            rows = info.videoRows();
            empty = lang.s("fmtEmptyVideo");
        }

        tableHost.removeAllViews();
        tableHost.addView(headerRow());
        tableHost.addView(ui.divider());

        if (rows.isEmpty()) {
            TextView emptyView = ui.text(empty, 13, 400, t.muted);
            emptyView.setPadding(ui.dp(14), ui.dp(18), ui.dp(14), ui.dp(18));
            tableHost.addView(emptyView, ui.match());
            return;
        }
        for (MediaInfo.Row row : rows) {
            tableHost.addView(tableRow(row));
            tableHost.addView(ui.divider());
        }
    }

    /* Web .fmt-table column widths: 44/18/38 desktop, 38/19/43 <=640px,
       36/20/44 <=400px. */
    private int[] columnWeights() {
        if (ui.isCompact()) {
            return new int[]{36, 20, 44};
        }
        if (ui.isPhone()) {
            return new int[]{38, 19, 43};
        }
        return new int[]{44, 18, 38};
    }

    private View headerRow() {
        LinearLayout row = ui.row();
        int[] w = columnWeights();
        row.addView(headerCell(lang.s("thFileType")), weight(w[0]));
        row.addView(headerCell(lang.s("thFormat")), weight(w[1]));
        row.addView(headerCell(lang.s("thAction")), weight(w[2]));
        return row;
    }

    private TextView headerCell(String text) {
        boolean phone = ui.isPhone();
        /* Web th: 16px/14px 16px padding desktop, 12px/9px 6px <=640px. */
        TextView view = ui.text(text, phone ? 12 : 16, 400, t.ink);
        view.setPadding(ui.dp(phone ? 6 : 16), ui.dp(phone ? 9 : 14),
                ui.dp(phone ? 6 : 16), ui.dp(phone ? 9 : 14));
        return view;
    }

    private View tableRow(MediaInfo.Row row) {
        boolean phone = ui.isPhone();
        int[] w = columnWeights();
        LinearLayout line = ui.row();
        line.setGravity(Gravity.CENTER_VERTICAL);
        /* Web td padding: 18px 16px desktop, 11px 8px <=640px. */
        line.setPadding(0, ui.dp(phone ? 11 : 18), 0, ui.dp(phone ? 11 : 18));
        int cellPad = ui.dp(phone ? 8 : 16);

        /* Web td font: 20px desktop, 14px <=640px. */
        TextView type = ui.text(row.label, phone ? 14 : 20, 400, t.ink);
        type.setMaxLines(2);
        type.setEllipsize(TextUtils.TruncateAt.END);
        type.setPadding(cellPad, 0, cellPad, 0);
        line.addView(type, weight(w[0]));

        TextView auto = ui.text("Auto", phone ? 14 : 20, 400, t.ink);
        auto.setPadding(cellPad, 0, cellPad, 0);
        line.addView(auto, weight(w[1]));

        /* Web .btn-download: min-height 54px desktop, 42px <=640px. */
        int btnHeight = phone ? 42 : 54;
        final Ui.Action button = ui.downloadButton(lang.s("downloadBtn"),
                R.drawable.ic_download);
        button.view.setMinimumHeight(ui.dp(btnHeight));
        button.view.setMinimumWidth(0);
        button.view.setPadding(ui.dp(6), 0, ui.dp(6), 0);
        boolean thisBusy = host.busyDownload()
                && row.spec.equals(host.downloadingFormat());
        if (thisBusy) {
            button.setBusy(true, lang.s("downloading"));
        } else {
            button.view.setEnabled(!host.busy());
            button.view.setAlpha(host.busy() ? 0.6f : 1f);
        }
        button.view.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View view) {
                host.download(row.spec);
            }
        });
        LinearLayout actionCell = ui.row();
        actionCell.setGravity(Gravity.CENTER_VERTICAL);
        actionCell.setPadding(cellPad, 0, cellPad, 0);
        actionCell.addView(button.view, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ui.dp(btnHeight)));
        line.addView(actionCell, weight(w[2]));
        return line;
    }

    private LinearLayout.LayoutParams weight(int value) {
        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.WRAP_CONTENT, value);
        return params;
    }

    private View notesPanel() {
        LinearLayout panel = ui.panel();
        panel.addView(ui.panelHeading(R.drawable.ic_info,
                lang.s("notesTitle"), lang.s("notesSub")));
        panel.addView(ui.divider());

        LinearLayout notes = ui.column();
        notes.setPadding(ui.dp(16), ui.dp(20), ui.dp(16), ui.dp(20));
        for (String[] pair : new String[][]{
                {lang.s("note1Title"), lang.s("note1Text")},
                {lang.s("note2Title"), lang.s("note2Text")}}) {
            notes.addView(ui.text(pair[0], 13, 600, t.ink));
            TextView body = ui.subtle(pair[1], 12);
            LinearLayout.LayoutParams params = ui.match();
            params.topMargin = ui.dp(3);
            notes.addView(body, params);
            notes.addView(ui.spacer(12));
        }
        panel.addView(notes);

        panel.addView(ui.divider());
        LinearLayout foot = ui.row();
        foot.setPadding(ui.dp(16), ui.dp(12), ui.dp(16), ui.dp(12));
        notesBadge = ui.badge();
        foot.addView(notesBadge.view, ui.wrap());
        TextView viewLog = ui.text(lang.s("viewLog"), 12, 600, t.accentText);
        viewLog.setPadding(ui.dp(8), ui.dp(10), ui.dp(4), ui.dp(10));
        viewLog.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View view) {
                host.goTo(Host.LOG);
            }
        });
        foot.addView(new View(ui.context),
                new LinearLayout.LayoutParams(0, 1, 1f));
        foot.addView(viewLog, ui.wrap());
        panel.addView(foot);
        return panel;
    }

    private View howSection() {
        LinearLayout section = ui.column();
        section.setPadding(0, ui.dp(26), 0, 0);
        section.addView(Components.sectionTitle(ui, lang.s("howTitle")));

        LinearLayout steps = ui.column();
        LinearLayout.LayoutParams stepsParams = ui.match();
        stepsParams.topMargin = ui.dp(14);
        section.addView(steps, stepsParams);
        List<String[]> items = lang.pairs("steps");
        /* Web .y2-steps: 3 columns >900px, one column at/below. */
        int cols = ui.viewportWidthDp() > Ui.BP_TABLET ? 3 : 1;
        LinearLayout stepRow = null;
        for (int i = 0; i < items.size(); i++) {
            if (i % cols == 0) {
                stepRow = ui.row();
                stepRow.setGravity(Gravity.TOP);
                LinearLayout.LayoutParams stepRowParams = ui.match();
                if (i > 0) {
                    stepRowParams.topMargin = ui.dp(12);
                }
                steps.addView(stepRow, stepRowParams);
            }
            LinearLayout card = ui.panel();
            card.setPadding(ui.dp(18), ui.dp(18), ui.dp(18), ui.dp(18));
            TextView number = ui.text(String.valueOf(i + 1), 14, 700, t.onAccent);
            number.setGravity(Gravity.CENTER);
            number.setBackground(ui.rounded(t.accent, 0, 0, 15));
            card.addView(number, new LinearLayout.LayoutParams(ui.dp(30), ui.dp(30)));
            TextView title = ui.text(items.get(i)[0], 15, 600, t.ink);
            LinearLayout.LayoutParams titleParams = ui.match();
            titleParams.topMargin = ui.dp(10);
            card.addView(title, titleParams);
            TextView body = ui.subtle(items.get(i)[1], 13);
            LinearLayout.LayoutParams bodyParams = ui.match();
            bodyParams.topMargin = ui.dp(6);
            card.addView(body, bodyParams);
            LinearLayout.LayoutParams cardParams = new LinearLayout.LayoutParams(
                    0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
            if (i % cols > 0) {
                cardParams.leftMargin = ui.dp(12);
            }
            stepRow.addView(card, cardParams);
        }
        return section;
    }

    private View advantagesSection() {
        LinearLayout section = ui.column();
        section.setPadding(0, ui.dp(26), 0, 0);
        section.addView(Components.sectionTitle(ui, lang.s("advTitle")));

        LinearLayout grid = ui.column();
        LinearLayout.LayoutParams gridParams = ui.match();
        gridParams.topMargin = ui.dp(14);
        section.addView(grid, gridParams);
        int[] icons = {R.drawable.ic_check, R.drawable.ic_bolt, R.drawable.ic_user,
                R.drawable.ic_layers, R.drawable.ic_download, R.drawable.ic_monitor};
        List<String[]> items = lang.pairs("adv");
        /* Web .y2-adv-grid: 3 columns >900px, 2 columns <=900px, 1 <=640px. */
        int cols = ui.viewportWidthDp() > Ui.BP_TABLET ? 3 : (ui.isPhone() ? 1 : 2);
        LinearLayout advRow = null;
        for (int i = 0; i < items.size(); i++) {
            if (i % cols == 0) {
                advRow = ui.row();
                advRow.setGravity(Gravity.TOP);
                LinearLayout.LayoutParams advRowParams = ui.match();
                if (i > 0) {
                    advRowParams.topMargin = ui.dp(12);
                }
                grid.addView(advRow, advRowParams);
            }
            LinearLayout card = ui.panel();
            card.setPadding(ui.dp(16), ui.dp(16), ui.dp(16), ui.dp(16));
            card.addView(ui.tile(40, icons[i % icons.length],
                    t.accentSoft, t.accentText, Ui.R_CONTROL));
            TextView title = ui.text(items.get(i)[0], 14, 600, t.ink);
            LinearLayout.LayoutParams titleParams = ui.match();
            titleParams.topMargin = ui.dp(10);
            card.addView(title, titleParams);
            TextView body = ui.subtle(items.get(i)[1], 12);
            LinearLayout.LayoutParams bodyParams = ui.match();
            bodyParams.topMargin = ui.dp(5);
            card.addView(body, bodyParams);
            LinearLayout.LayoutParams cardParams = new LinearLayout.LayoutParams(
                    0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
            if (i % cols > 0) {
                cardParams.leftMargin = ui.dp(12);
            }
            advRow.addView(card, cardParams);
        }
        return section;
    }

    private View faqSection() {
        LinearLayout section = ui.column();
        section.setPadding(0, ui.dp(26), 0, 0);
        section.addView(Components.sectionTitle(ui, lang.s("faqTitle")));

        LinearLayout list = ui.column();
        list.setBackground(ui.rounded(t.surface, t.line, 1, Ui.R_PANEL));
        LinearLayout.LayoutParams listParams = ui.match();
        listParams.topMargin = ui.dp(14);
        section.addView(list, listParams);

        List<String[]> items = lang.pairs("faqs");
        for (int i = 0; i < items.size(); i++) {
            final int index = i;
            final TextView answer = ui.subtle(items.get(i)[1], 13);
            answer.setPadding(ui.dp(18), 0, ui.dp(18), ui.dp(16));
            answer.setVisibility(View.GONE);

            LinearLayout question = ui.row();
            question.setGravity(Gravity.CENTER_VERTICAL);
            question.setPadding(ui.dp(18), ui.dp(16), ui.dp(18), ui.dp(16));
            question.setBackground(ui.ripple(ui.rounded(0, 0, 0, 0),
                    t.pressed, 0));
            TextView text = ui.text(items.get(i)[0], 15, 600, t.ink);
            question.addView(text, new LinearLayout.LayoutParams(
                    0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
            final ImageView chevron = ui.icon(R.drawable.ic_chevron, 18, t.muted);
            question.addView(chevron);
            question.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View view) {
                    toggleFaq(index);
                }
            });

            list.addView(question);
            list.addView(answer);
            if (i < items.size() - 1) {
                list.addView(ui.divider());
            }
            faqAnswers.add(answer);
            faqChevrons.add(chevron);
        }
        return section;
    }

    private void toggleFaq(int index) {
        boolean open = openFaq == index;
        openFaq = open ? -1 : index;
        for (int i = 0; i < faqAnswers.size(); i++) {
            boolean visible = i == openFaq;
            faqAnswers.get(i).setVisibility(visible ? View.VISIBLE : View.GONE);
            faqChevrons.get(i).animate().rotation(visible ? 180f : 0f)
                    .setDuration(180).start();
        }
    }

    private void showError() {
        String error = host.urlError();
        if (error == null || error.length() == 0) {
            errorView.setVisibility(View.GONE);
        } else {
            errorView.setText(error);
            errorView.setVisibility(View.VISIBLE);
        }
    }

    private static String join(List<String> values, String separator) {
        StringBuilder builder = new StringBuilder();
        for (String value : values) {
            if (builder.length() > 0) {
                builder.append(separator);
            }
            builder.append(value);
        }
        return builder.toString();
    }
}
