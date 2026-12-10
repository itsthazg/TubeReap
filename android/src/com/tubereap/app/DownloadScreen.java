package com.tubereap.app;

import android.text.Editable;
import android.text.SpannableString;
import android.text.Spanned;
import android.text.TextWatcher;
import android.text.style.ForegroundColorSpan;
import android.text.style.TypefaceSpan;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import java.util.ArrayList;
import java.util.List;

/** "Tải xuống" screen (DESIGN.md section 5.2). */
public final class DownloadScreen {
    private final Host host;
    private final Ui ui;
    private final ScrollView root;

    private final Ui.Field urlField;
    private final Ui.Field formatField;
    private final TextView urlError;
    private final LinearLayout pasteAction;
    private final Ui.Action formatToggle;
    private final Ui.Action listAction;
    private final Ui.Action downloadAction;
    private final LinearLayout chipsBlock;
    private final List<LinearLayout> chips = new ArrayList<LinearLayout>();
    private final List<String> chipCodes = new ArrayList<String>();
    private Ui.Badge badge;

    public DownloadScreen(Host host) {
        this.host = host;
        this.ui = host.ui();
        final Theme t = ui.t;

        LinearLayout page = ui.page();

        LinearLayout intro = ui.column();
        intro.setPadding(0, ui.dp(26), 0, 0);
        intro.addView(ui.title("Tải xuống", 32, t.ink), ui.match());
        TextView description =
                ui.subtle("Dán đường dẫn tệp, chọn định dạng rồi bắt đầu tải.", 13);
        LinearLayout.LayoutParams descriptionParams = ui.match();
        descriptionParams.topMargin = ui.dp(6);
        intro.addView(description, descriptionParams);
        page.addView(intro, ui.match());

        LinearLayout settings = ui.panel();
        LinearLayout.LayoutParams panelParams = ui.match();
        panelParams.topMargin = ui.dp(14);
        page.addView(settings, panelParams);

        settings.addView(ui.panelHeading(R.drawable.ic_sliders,
                "Thiết lập tải xuống", "Chọn nguồn và định dạng tệp."));
        settings.addView(ui.divider());

        LinearLayout body = ui.column();
        body.setPadding(ui.dp(16), ui.dp(19), ui.dp(16), ui.dp(19));
        settings.addView(body, ui.match());

        body.addView(ui.label("Liên kết media"));

        urlField = ui.field(R.drawable.ic_link, "https://example.com/video.mp4", true);
        LinearLayout.LayoutParams fieldParams = ui.match();
        fieldParams.topMargin = ui.dp(8);
        body.addView(urlField.row, fieldParams);

        pasteAction = ui.inlineButton(R.drawable.ic_clipboard, "Dán");
        pasteAction.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View view) {
                host.pasteClipboard();
            }
        });
        urlField.row.addView(pasteAction, ui.wrap());

        urlError = ui.text("", 12, 400, t.accentText);
        urlError.setVisibility(View.GONE);
        LinearLayout.LayoutParams errorParams = ui.match();
        errorParams.topMargin = ui.dp(6);
        body.addView(urlError, errorParams);

        TextView formatLabel = ui.label("Định dạng");
        LinearLayout.LayoutParams formatLabelParams = ui.match();
        formatLabelParams.topMargin = ui.dp(19);
        body.addView(formatLabel, formatLabelParams);

        formatField = ui.field(R.drawable.ic_hash, "best", true);
        LinearLayout.LayoutParams formatParams = ui.match();
        formatParams.topMargin = ui.dp(8);
        body.addView(formatField.row, formatParams);

        body.addView(buildHint());

        chipsBlock = buildChips();
        chipsBlock.setVisibility(View.GONE);
        LinearLayout.LayoutParams chipsParams = ui.match();
        chipsParams.topMargin = ui.dp(12);
        body.addView(chipsBlock, chipsParams);

        settings.addView(ui.divider());
        LinearLayout actions = ui.column();
        actions.setPadding(ui.dp(16), ui.dp(17), ui.dp(16), ui.dp(17));
        settings.addView(actions, ui.match());

        LinearLayout secondaryRow = ui.row();
        actions.addView(secondaryRow, ui.match());

        formatToggle = ui.secondaryButton("Định dạng", R.drawable.ic_list);
        formatToggle.view.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View view) {
                boolean show = chipsBlock.getVisibility() != View.VISIBLE;
                chipsBlock.setVisibility(show ? View.VISIBLE : View.GONE);
                formatToggle.setActive(show);
            }
        });
        LinearLayout.LayoutParams toggleParams =
                new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        secondaryRow.addView(formatToggle.view, toggleParams);

        listAction = ui.secondaryButton("Xem định dạng", R.drawable.ic_list);
        LinearLayout.LayoutParams listParams =
                new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        listParams.leftMargin = ui.dp(8);
        listAction.view.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View view) {
                hideError();
                host.listFormats();
            }
        });
        secondaryRow.addView(listAction.view, listParams);

        downloadAction = ui.primaryButton("Tải xuống", R.drawable.ic_download);
        downloadAction.view.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View view) {
                submit();
            }
        });
        LinearLayout.LayoutParams downloadParams =
                new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,
                        ViewGroup.LayoutParams.WRAP_CONTENT);
        downloadParams.topMargin = ui.dp(8);
        actions.addView(downloadAction.view, downloadParams);

        page.addView(buildNotes(), panelGap());

        page.addView(ui.footer());

        root = ui.scrollPage();
        root.addView(page, new ScrollView.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT));

        TextWatcher watcher = new TextWatcher() {
            @Override
            public void beforeTextChanged(CharSequence s, int start, int count, int after) {
            }

            @Override
            public void onTextChanged(CharSequence s, int start, int before, int count) {
            }

            @Override
            public void afterTextChanged(Editable editable) {
                host.setUrl(urlField.edit.getText().toString());
                hideError();
            }
        };
        urlField.edit.addTextChangedListener(watcher);

        formatField.edit.addTextChangedListener(new TextWatcher() {
            @Override
            public void beforeTextChanged(CharSequence s, int start, int count, int after) {
            }

            @Override
            public void onTextChanged(CharSequence s, int start, int before, int count) {
            }

            @Override
            public void afterTextChanged(Editable editable) {
                host.setFormat(formatField.edit.getText().toString());
                syncChips();
            }
        });

        urlField.edit.setText(host.url());
        formatField.edit.setText(host.format());
        syncChips();
        refresh();
    }

    public View view() {
        return root;
    }

    public void scrollToTop() {
        root.scrollTo(0, 0);
    }

    private LinearLayout.LayoutParams panelGap() {
        LinearLayout.LayoutParams params = ui.match();
        params.topMargin = ui.dp(14);
        return params;
    }

    private TextView buildHint() {
        final Theme t = ui.t;
        String value = "Dùng best để giữ tệp gốc, hoặc nhập phần mở rộng như mp4.";
        SpannableString text = new SpannableString(value);
        int best = value.indexOf("best");
        int mp4 = value.indexOf("mp4");
        TypefaceSpan mono = new TypefaceSpan("monospace");
        if (best >= 0) {
            text.setSpan(mono, best, best + 4, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
            text.setSpan(new ForegroundColorSpan(t.accentText), best, best + 4,
                    Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
        }
        if (mp4 >= 0) {
            text.setSpan(mono, mp4, mp4 + 3, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
            text.setSpan(new ForegroundColorSpan(t.accentText), mp4, mp4 + 3,
                    Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
        }
        TextView hint = ui.text(text, 12, 400, t.muted);
        hint.setLineSpacing(ui.dp(2), 1f);
        LinearLayout.LayoutParams params = ui.match();
        params.topMargin = ui.dp(9);
        hint.setLayoutParams(params);
        return hint;
    }

    private LinearLayout buildChips() {
        final Theme t = ui.t;
        LinearLayout block = ui.column();
        block.setPadding(ui.dp(13), ui.dp(13), ui.dp(13), ui.dp(13));
        block.setBackground(ui.rounded(t.field, t.line, 1, Ui.R_CONTROL));

        TextView hint = ui.subtle("Chọn định dạng khớp với tệp nguồn.", 12);
        block.addView(hint);

        String[] codes = {"best", "mp4", "webm", "mp3"};
        String[] labels = {"Tệp gốc (mặc định)", "Video MP4", "Video WebM", "Âm thanh MP3"};
        LinearLayout row = null;
        for (int i = 0; i < codes.length; i++) {
            if (i % 2 == 0) {
                row = ui.row();
                LinearLayout.LayoutParams rowParams = ui.match();
                rowParams.topMargin = ui.dp(9);
                block.addView(row, rowParams);
            }
            final String code = codes[i];
            LinearLayout chip = ui.chip(code, labels[i], false,
                    new View.OnClickListener() {
                        @Override
                        public void onClick(View view) {
                            formatField.edit.setText(code);
                            formatField.edit.setSelection(code.length());
                            hideError();
                        }
                    });
            LinearLayout.LayoutParams chipParams =
                    new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
            if (i % 2 == 1) {
                chipParams.leftMargin = ui.dp(8);
            }
            row.addView(chip, chipParams);
            chips.add(chip);
            chipCodes.add(code);
        }
        return block;
    }

    private void syncChips() {
        String value = formatField.edit.getText().toString().trim();
        for (int i = 0; i < chips.size(); i++) {
            ui.styleChip(chips.get(i), chipCodes.get(i).equals(value));
        }
    }

    private LinearLayout buildNotes() {
        final Theme t = ui.t;
        LinearLayout notes = ui.panel();
        notes.addView(ui.panelHeading(R.drawable.ic_info, "Lưu ý khi tải", null));
        notes.addView(ui.divider());

        LinearLayout body = ui.column();
        body.setPadding(ui.dp(16), ui.dp(15), ui.dp(16), ui.dp(16));
        notes.addView(body, ui.match());

        body.addView(ui.text("Liên kết trực tiếp", 13, 600, t.ink));
        TextView direct = ui.subtle(
                "Dùng URL trỏ tới tệp video hoặc âm thanh, không phải trang phát.", 12);
        LinearLayout.LayoutParams directParams = ui.match();
        directParams.topMargin = ui.dp(4);
        body.addView(direct, directParams);

        TextView secondTitle = ui.text("Định dạng và vị trí lưu", 13, 600, t.ink);
        LinearLayout.LayoutParams secondParams = ui.match();
        secondParams.topMargin = ui.dp(12);
        body.addView(secondTitle, secondParams);
        TextView second = ui.subtle(
                "TubeReap tải tệp trực tiếp bằng nhân Rust, không chuyển mã. "
                        + "Tệp được lưu vào thư mục đầu ra hiển thị ở trang Nhật ký.", 12);
        LinearLayout.LayoutParams secondTextParams = ui.match();
        secondTextParams.topMargin = ui.dp(4);
        body.addView(second, secondTextParams);

        notes.addView(ui.divider());
        LinearLayout footer = ui.row();
        footer.setPadding(ui.dp(16), ui.dp(12), ui.dp(16), ui.dp(12));
        notes.addView(footer, ui.match());

        badge = ui.badge();
        footer.addView(badge.view, ui.wrap());

        View flexible = new View(ui.context);
        footer.addView(flexible,
                new LinearLayout.LayoutParams(0, 1, 1f));

        LinearLayout link = ui.row();
        link.setPadding(ui.dp(6), ui.dp(6), ui.dp(6), ui.dp(6));
        link.addView(ui.text("Xem nhật ký", 12, 600, t.accentText));
        link.addView(ui.icon(R.drawable.ic_arrow, 14, t.accentText));
        link.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View view) {
                host.goTo(Host.LOG);
            }
        });
        footer.addView(link, ui.wrap());
        return notes;
    }

    private void submit() {
        String url = urlField.edit.getText().toString().trim();
        if (url.length() == 0) {
            showError("Hãy nhập liên kết media trước khi tải.");
            urlField.edit.requestFocus();
            return;
        }
        if (!url.startsWith("https://") && !url.startsWith("http://")) {
            showError("Hãy nhập một URL hợp lệ bắt đầu bằng https:// hoặc http://.");
            urlField.edit.requestFocus();
            return;
        }
        hideError();
        host.download();
    }

    private void showError(String message) {
        urlError.setText(message);
        urlError.setVisibility(View.VISIBLE);
        urlField.setInvalid(true);
    }

    private void hideError() {
        if (urlError.getVisibility() == View.VISIBLE) {
            urlError.setVisibility(View.GONE);
            urlField.setInvalid(false);
        }
    }

    public void setBusy(boolean busy, boolean downloading) {
        pasteAction.setEnabled(!busy);
        pasteAction.setAlpha(busy ? 0.75f : 1f);
        formatToggle.setEnabled(!busy);
        listAction.setEnabled(!busy);
        urlField.setEnabled(!busy);
        formatField.setEnabled(!busy);
        if (downloading) {
            downloadAction.setBusy(busy);
        } else {
            downloadAction.setEnabled(!busy);
        }
    }

    public void setUrl(String value) {
        if (!urlField.edit.getText().toString().equals(value)) {
            urlField.edit.setText(value);
            urlField.edit.setSelection(urlField.edit.getText().length());
        }
    }

    public void focusUrl() {
        urlField.edit.requestFocus();
        urlField.edit.setSelection(urlField.edit.getText().length());
    }

    public void refresh() {
        badge.show(host.statusTone(), host.statusText());
    }
}
