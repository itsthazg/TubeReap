package com.tubereap.app;

import android.view.View;
import android.view.ViewGroup;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import java.util.ArrayList;
import java.util.List;

/** "Cài đặt" screen (DESIGN.md section 5.4). */
public final class SettingsScreen {
    private final Host host;
    private final Ui ui;
    private final ScrollView root;
    private final List<LinearLayout> formatChips = new ArrayList<LinearLayout>();
    private final List<String> formatCodes = new ArrayList<String>();

    public SettingsScreen(Host host) {
        this.host = host;
        this.ui = host.ui();
        final Theme t = ui.t;
        final Prefs prefs = host.prefs();

        LinearLayout page = ui.page();

        LinearLayout intro = ui.column();
        intro.setPadding(0, ui.dp(26), 0, 0);
        intro.addView(ui.title("Cài đặt", 32, t.ink), ui.match());
        TextView description = ui.subtle(
                "Tuỳ chỉnh giao diện, định dạng mặc định và cách nhật ký hoạt động.", 13);
        LinearLayout.LayoutParams descriptionParams = ui.match();
        descriptionParams.topMargin = ui.dp(6);
        intro.addView(description, descriptionParams);
        page.addView(intro, ui.match());

        page.addView(buildAppearance(prefs), gap());
        page.addView(buildDownload(prefs), gap());
        page.addView(buildLog(prefs), gap());
        page.addView(ui.footer());

        root = ui.scrollPage();
        root.addView(page, new ScrollView.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT));
    }

    public View view() {
        return root;
    }

    public void scrollToTop() {
        root.scrollTo(0, 0);
    }

    public void refresh() {
    }

    private LinearLayout.LayoutParams gap() {
        LinearLayout.LayoutParams params = ui.match();
        params.topMargin = ui.dp(18);
        return params;
    }

    private LinearLayout buildAppearance(final Prefs prefs) {
        final Theme t = ui.t;
        LinearLayout panel = ui.panel();
        panel.addView(ui.panelHeading(
                t.dark ? R.drawable.ic_moon : R.drawable.ic_sun,
                "Giao diện", "Chọn chủ đề và hiệu ứng khi mở ứng dụng."));
        panel.addView(ui.divider());

        int selected = 0;
        if (Prefs.THEME_LIGHT.equals(prefs.theme())) {
            selected = 1;
        } else if (Prefs.THEME_DARK.equals(prefs.theme())) {
            selected = 2;
        }
        final Ui.Segmented segmented = ui.segmented(
                new String[]{"Hệ thống", "Sáng", "Tối"}, selected,
                new Ui.OnSegmentSelected() {
                    @Override
                    public void onSelected(int index) {
                        String mode = Prefs.THEME_SYSTEM;
                        if (index == 1) {
                            mode = Prefs.THEME_LIGHT;
                        } else if (index == 2) {
                            mode = Prefs.THEME_DARK;
                        }
                        prefs.setTheme(mode);
                        host.settingsChanged();
                    }
                });
        panel.addView(segmentedRow("Chủ đề",
                "Chế độ hệ thống sẽ tự đổi theo thiết bị của bạn.", segmented.view));

        panel.addView(ui.divider());
        panel.addView(switchRow("Màn hình khởi động",
                "Hiện logo TubeReap trong khoảng một giây khi mở ứng dụng.",
                prefs.bootScreen(), new SwitchView.OnCheckedChange() {
                    @Override
                    public void onCheckedChanged(boolean checked) {
                        prefs.setBootScreen(checked);
                    }
                }));
        return panel;
    }

    private LinearLayout buildDownload(final Prefs prefs) {
        final Theme t = ui.t;
        LinearLayout panel = ui.panel();
        panel.addView(ui.panelHeading(R.drawable.ic_download,
                "Tải xuống", "Giá trị mặc định cho mỗi lượt tải mới."));
        panel.addView(ui.divider());

        LinearLayout block = ui.column();
        block.setPadding(ui.dp(16), ui.dp(16), ui.dp(16), ui.dp(17));
        panel.addView(block, ui.match());
        block.addView(ui.text("Định dạng mặc định", 14, 600, t.ink));
        TextView description = ui.subtle(
                "Áp dụng ngay cho ô định dạng ở trang Tải xuống.", 12);
        LinearLayout.LayoutParams descriptionParams = ui.match();
        descriptionParams.topMargin = ui.dp(3);
        block.addView(description, descriptionParams);

        String[] codes = {"best", "mp4", "webm", "mp3"};
        String[] labels = {"Tệp gốc (mặc định)", "Video MP4", "Video WebM", "Âm thanh MP3"};
        String current = prefs.defaultFormat();
        LinearLayout row = null;
        for (int i = 0; i < codes.length; i++) {
            if (i % 2 == 0) {
                row = ui.row();
                LinearLayout.LayoutParams rowParams = ui.match();
                rowParams.topMargin = ui.dp(12);
                block.addView(row, rowParams);
            }
            final String code = codes[i];
            LinearLayout chip = ui.chip(code, labels[i], code.equals(current),
                    new View.OnClickListener() {
                        @Override
                        public void onClick(View view) {
                            prefs.setDefaultFormat(code);
                            host.setFormat(code);
                            syncChips(code);
                            host.settingsChanged();
                        }
                    });
            LinearLayout.LayoutParams chipParams =
                    new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
            if (i % 2 == 1) {
                chipParams.leftMargin = ui.dp(8);
            }
            row.addView(chip, chipParams);
            formatChips.add(chip);
            formatCodes.add(code);
        }
        return panel;
    }

    private void syncChips(String current) {
        for (int i = 0; i < formatChips.size(); i++) {
            ui.styleChip(formatChips.get(i), formatCodes.get(i).equals(current));
        }
    }

    private LinearLayout buildLog(final Prefs prefs) {
        LinearLayout panel = ui.panel();
        panel.addView(ui.panelHeading(R.drawable.ic_terminal,
                "Nhật ký", "Điều chỉnh cách ghi và hiển thị hoạt động."));
        panel.addView(ui.divider());

        panel.addView(switchRow("Tự cuộn tới mục mới nhất",
                "Giữ khung nhật ký ở cuối khi có thông báo mới.",
                prefs.autoScroll(), new SwitchView.OnCheckedChange() {
                    @Override
                    public void onCheckedChanged(boolean checked) {
                        prefs.setAutoScroll(checked);
                    }
                }));
        panel.addView(ui.divider());
        panel.addView(switchRow("Xoá nhật ký trước mỗi lượt tải",
                "Chỉ giữ lại kết quả của lượt tải gần nhất.",
                prefs.clearLogBeforeDownload(), new SwitchView.OnCheckedChange() {
                    @Override
                    public void onCheckedChanged(boolean checked) {
                        prefs.setClearLogBeforeDownload(checked);
                    }
                }));

        panel.addView(ui.divider());
        LinearLayout footer = ui.column();
        footer.setPadding(ui.dp(16), ui.dp(16), ui.dp(16), ui.dp(16));
        panel.addView(footer, ui.match());
        footer.addView(ui.subtle("Cài đặt được lưu trên thiết bị này.", 12));

        final Ui.Action reset = ui.secondaryButton("Khôi phục mặc định", 0);
        reset.view.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View view) {
                host.prefs().reset();
                host.setFormat(host.prefs().defaultFormat());
                host.settingsChanged();
            }
        });
        LinearLayout.LayoutParams resetParams = ui.wrap();
        resetParams.topMargin = ui.dp(12);
        footer.addView(reset.view, resetParams);
        return panel;
    }

    private LinearLayout segmentedRow(String title, String description, View control) {
        Theme t = ui.t;
        LinearLayout block = ui.column();
        block.setPadding(ui.dp(16), ui.dp(17), ui.dp(16), ui.dp(17));
        block.addView(ui.text(title, 14, 600, t.ink));
        TextView desc = ui.subtle(description, 12);
        LinearLayout.LayoutParams descParams = ui.match();
        descParams.topMargin = ui.dp(3);
        block.addView(desc, descParams);

        LinearLayout.LayoutParams controlParams = ui.match();
        controlParams.topMargin = ui.dp(12);
        block.addView(control, controlParams);
        return block;
    }

    private LinearLayout switchRow(String title, String description, boolean checked,
                                   final SwitchView.OnCheckedChange listener) {
        Theme t = ui.t;
        LinearLayout row = ui.row();
        row.setPadding(ui.dp(16), ui.dp(17), ui.dp(16), ui.dp(17));

        LinearLayout texts = ui.column();
        LinearLayout.LayoutParams textParams =
                new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        row.addView(texts, textParams);
        texts.addView(ui.text(title, 14, 600, t.ink));
        TextView desc = ui.subtle(description, 12);
        LinearLayout.LayoutParams descParams = ui.match();
        descParams.topMargin = ui.dp(3);
        texts.addView(desc, descParams);

        final SwitchView[] holder = new SwitchView[1];
        SwitchView toggle = ui.toggle(checked, listener);
        holder[0] = toggle;
        LinearLayout.LayoutParams toggleParams = ui.wrap();
        toggleParams.leftMargin = ui.dp(12);
        row.addView(toggle, toggleParams);
        return row;
    }
}
