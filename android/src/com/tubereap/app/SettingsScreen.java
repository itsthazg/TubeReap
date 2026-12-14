package com.tubereap.app;

import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

/** Settings screen: interface, Android app, downloads and log. */
public final class SettingsScreen {
    private final Host host;
    private final Ui ui;
    private final Lang lang;
    private final ScrollView root;
    private final TextView formatValue;

    public SettingsScreen(Host host) {
        this.host = host;
        this.ui = host.ui();
        this.lang = host.lang();
        final Theme t = ui.t;
        final Prefs prefs = host.prefs();

        LinearLayout page = ui.page();
        page.addView(Components.intro(ui, lang.s("setTitle"), lang.s("setDesc"), null));

        page.addView(buildAppearance(prefs), gap());
        page.addView(buildApk(), gap());

        LinearLayout downloadPanel = ui.panel();
        downloadPanel.addView(ui.panelHeading(R.drawable.ic_download,
                lang.s("navDownload"), lang.s("dlPanelSub")));
        downloadPanel.addView(ui.divider());
        formatValue = ui.text("", 13, 600, t.ink);
        formatValue.setGravity(Gravity.CENTER);
        formatValue.setMinimumHeight(ui.dp(44));
        formatValue.setPadding(ui.dp(12), 0, ui.dp(12), 0);
        formatValue.setBackground(ui.ripple(ui.rounded(t.surface, t.fieldBorder, 1,
                Ui.R_CONTROL), t.pressed, Ui.R_CONTROL));
        formatValue.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View view) {
                host.chooseDefaultFormat();
            }
        });
        downloadPanel.addView(Components.settingRow(ui, true,
                lang.s("defFmtLabel"), lang.s("defFmtDesc"), formatValue, true));
        page.addView(downloadPanel, gap());

        page.addView(buildLog(prefs), gap());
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

    public void refresh() {
        if (formatValue != null) {
            formatValue.setText(formatLabel(host.prefs().defaultFormat()));
        }
    }

    private LinearLayout.LayoutParams gap() {
        LinearLayout.LayoutParams params = ui.match();
        params.topMargin = ui.dp(18);
        return params;
    }

    private LinearLayout buildAppearance(final Prefs prefs) {
        final Theme t = ui.t;
        LinearLayout panel = ui.panel();
        panel.addView(ui.panelHeading(t.dark ? R.drawable.ic_moon : R.drawable.ic_sun,
                lang.s("ifaceTitle"), lang.s("ifaceSub")));
        panel.addView(ui.divider());

        int themeIndex = 0;
        if (Prefs.THEME_LIGHT.equals(prefs.theme())) {
            themeIndex = 1;
        } else if (Prefs.THEME_DARK.equals(prefs.theme())) {
            themeIndex = 2;
        }
        Ui.Segmented themes = ui.segmented(new String[]{
                lang.s("themeSystem"), lang.s("themeLight"), lang.s("themeDark")},
                themeIndex, new Ui.OnSegmentSelected() {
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
        panel.addView(Components.settingRow(ui, true,
                lang.s("themeLabel"), lang.s("themeDesc"), themes.view, true));

        panel.addView(ui.divider());
        Ui.Segmented languages = ui.segmented(
                new String[]{"English", "Tiếng Việt"},
                "vi".equals(prefs.language()) ? 1 : 0,
                new Ui.OnSegmentSelected() {
                    @Override
                    public void onSelected(int index) {
                        prefs.setLanguage(index == 1 ? Prefs.LANG_VI : Prefs.LANG_EN);
                        host.settingsChanged();
                    }
                });
        panel.addView(Components.settingRow(ui, false,
                lang.s("langLabel"), lang.s("langDesc"), languages.view, true));

        panel.addView(ui.divider());
        SwitchView boot = ui.toggle(prefs.bootScreen(), new SwitchView.OnCheckedChange() {
            @Override
            public void onCheckedChanged(boolean checked) {
                prefs.setBootScreen(checked);
            }
        });
        panel.addView(Components.settingRow(ui, false,
                lang.s("bootLabel"), lang.s("bootDesc"), boot, false));
        return panel;
    }

    private LinearLayout buildApk() {
        LinearLayout panel = ui.panel();
        panel.addView(ui.panelHeading(R.drawable.ic_android,
                lang.s("apkPanelTitle"), lang.s("apkPanelSub")));
        panel.addView(ui.divider());

        final Ui.Action apk = ui.primaryButton(lang.s("apkBtn"), R.drawable.ic_android);
        apk.view.setMinimumWidth(0);
        apk.view.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View view) {
                host.downloadApk();
            }
        });
        panel.addView(Components.settingRow(ui, true,
                lang.s("apkVersion"), lang.s("apkDesc"), apk.view, true));
        return panel;
    }

    private LinearLayout buildLog(final Prefs prefs) {
        LinearLayout panel = ui.panel();
        panel.addView(ui.panelHeading(R.drawable.ic_terminal,
                lang.s("navLog"), lang.s("logPanelSub2")));
        panel.addView(ui.divider());

        SwitchView autoScroll = ui.toggle(prefs.autoScroll(), new SwitchView.OnCheckedChange() {
            @Override
            public void onCheckedChanged(boolean checked) {
                prefs.setAutoScroll(checked);
            }
        });
        panel.addView(Components.settingRow(ui, true,
                lang.s("autoScrollLabel"), lang.s("autoScrollDesc"), autoScroll, false));

        panel.addView(ui.divider());
        SwitchView clearBefore = ui.toggle(prefs.clearLogBeforeDownload(),
                new SwitchView.OnCheckedChange() {
                    @Override
                    public void onCheckedChanged(boolean checked) {
                        prefs.setClearLogBeforeDownload(checked);
                    }
                });
        panel.addView(Components.settingRow(ui, false,
                lang.s("clearBeforeLabel"), lang.s("clearBeforeDesc"),
                clearBefore, false));

        panel.addView(ui.divider());
        LinearLayout foot = ui.row();
        foot.setPadding(ui.dp(16), ui.dp(14), ui.dp(16), ui.dp(14));
        TextView saved = ui.subtle(lang.s("savedNote"), 12);
        saved.setMaxWidth(ui.dp(190));
        foot.addView(saved, new LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        final Ui.Action restore = ui.secondaryButton(lang.s("restoreBtn"), 0);
        restore.view.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View view) {
                host.note(LogStore.INFO, host.lang().s("msgResetDone"));
                host.prefs().resetSettings();
                host.setFormat(host.prefs().defaultFormat());
                host.settingsChanged();
            }
        });
        LinearLayout.LayoutParams restoreParams = ui.wrap();
        restoreParams.leftMargin = ui.dp(8);
        foot.addView(restore.view, restoreParams);
        panel.addView(foot);
        return panel;
    }

    private String formatLabel(String code) {
        if ("mp4".equals(code)) {
            return "mp4: Video MP4";
        }
        if ("webm".equals(code)) {
            return "webm: Video WebM";
        }
        if ("mp3".equals(code)) {
            return "mp3: " + lang.s("defFmtMp3");
        }
        return "best: " + lang.s("defFmtBest");
    }
}
