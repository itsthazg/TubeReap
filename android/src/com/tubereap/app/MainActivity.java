package com.tubereap.app;

import android.app.Activity;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.content.Intent;
import android.graphics.Color;
import android.graphics.Insets;
import android.graphics.drawable.ColorDrawable;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.provider.Settings;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.Window;
import android.view.WindowInsets;
import android.view.WindowInsetsController;
import android.view.WindowManager;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import java.io.BufferedReader;
import java.io.File;
import java.io.InputStreamReader;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * TubeReap for Android.
 *
 * <p>The Rust binary ships as a native library, so it is extracted by the
 * installer into the read-only native library directory and executed from
 * there as a child process. That is the only place Android 10+ still
 * allows apps to exec() a file, which lets the app target SDK 37.</p>
 *
 * <p>The UI is built in code from the tokens in {@link Theme}; the download
 * code below is unchanged apart from the Vietnamese status strings.</p>
 */
public class MainActivity extends Activity implements Host, LogStore.Listener {
    private static final String NATIVE_LIBRARY = "libtubereap.so";
    private static final String OUTPUT_TEMPLATE = "%(title)s-%(id)s.%(ext)s";
    private static final Pattern URL_PATTERN = Pattern.compile("https?://\\S+");

    private static final String[] NAV_LABELS =
            {"Tổng quan", "Tải xuống", "Nhật ký", "Cài đặt"};
    private static final int[] NAV_ICONS = {
            R.drawable.ic_grid, R.drawable.ic_download,
            R.drawable.ic_terminal, R.drawable.ic_sliders};

    private final Handler handler = new Handler(Looper.getMainLooper());
    private final LogStore logStore = new LogStore();

    private Prefs prefs;
    private Theme theme;
    private Ui ui;

    private FrameLayout rootFrame;
    private FrameLayout contentHost;
    private LinearLayout shell;
    private LinearLayout dock;
    private FrameLayout.LayoutParams dockParams;
    private final View[] screenViews = new View[4];
    private OverviewScreen overviewScreen;
    private DownloadScreen downloadScreen;
    private LogScreen logScreen;
    private SettingsScreen settingsScreen;

    private int screen = Host.OVERVIEW;
    private String draftUrl = "";
    private String draftFormat = "best";
    private boolean busy;
    private boolean downloadRunning;
    private int statusTone = Ui.TONE_WORKING;
    private String statusText = "Đang tải";

    private File binary;
    private File outputDir;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        prefs = new Prefs(this);
        draftFormat = prefs.defaultFormat();
        theme = Theme.resolve(this, prefs.theme());

        outputDir = getExternalFilesDir(null);
        if (outputDir == null) {
            outputDir = getFilesDir();
        }

        logStore.addListener(this);
        render();
        applySharedUrl(getIntent());
        maybeShowBoot();

        new Thread(new Runnable() {
            @Override
            public void run() {
                setStatus("Đang tải", Ui.TONE_WORKING);
                try {
                    binary = ensureBinary();
                    setStatus("Sẵn sàng", Ui.TONE_SUCCESS);
                    append(LogStore.OK, "TubeReap đã sẵn sàng.");
                    append(LogStore.INFO, "Đang chờ liên kết media.");
                } catch (Exception error) {
                    setStatus("Cần kiểm tra", Ui.TONE_WARNING);
                    append(LogStore.WARN,
                            "LỖI: không chuẩn bị được TubeReap: " + error);
                }
            }
        }).start();
    }

    @Override
    protected void onNewIntent(Intent intent) {
        super.onNewIntent(intent);
        setIntent(intent);
        applySharedUrl(intent);
    }

    @Override
    protected void onResume() {
        super.onResume();
        if (prefs != null) {
            Theme resolved = Theme.resolve(this, prefs.theme());
            if (resolved.dark != theme.dark) {
                theme = resolved;
                render();
            }
        }
    }

    @Override
    protected void onDestroy() {
        logStore.removeListener(this);
        super.onDestroy();
    }

    /* --------------------------------------------------------------- shell */

    private void render() {
        ui = new Ui(this, theme);

        rootFrame = new FrameLayout(this);
        rootFrame.setBackgroundColor(theme.canvas);

        shell = new LinearLayout(this);
        shell.setOrientation(LinearLayout.VERTICAL);
        rootFrame.addView(shell, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT));

        shell.addView(buildTopBar());
        contentHost = new FrameLayout(this);
        shell.addView(contentHost, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));

        int visible = screen;
        screen = -1;

        overviewScreen = new OverviewScreen(this);
        downloadScreen = new DownloadScreen(this);
        logScreen = new LogScreen(this);
        settingsScreen = new SettingsScreen(this);

        screenViews[Host.OVERVIEW] = overviewScreen.view();
        screenViews[Host.DOWNLOAD] = downloadScreen.view();
        screenViews[Host.LOG] = logScreen.view();
        screenViews[Host.SETTINGS] = settingsScreen.view();
        for (int i = 0; i < screenViews.length; i++) {
            contentHost.addView(screenViews[i], new FrameLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.MATCH_PARENT));
            screenViews[i].setVisibility(View.GONE);
        }

        dock = buildDock();
        dockParams = new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT,
                Gravity.BOTTOM);
        dockParams.leftMargin = ui.dp(12);
        dockParams.rightMargin = ui.dp(12);
        dockParams.bottomMargin = ui.dp(14);
        rootFrame.addView(dock, dockParams);

        setContentView(rootFrame);
        applyWindowColors();
        applyInsets();
        selectScreen(visible < 0 ? Host.OVERVIEW : visible, false);
        if (busy) {
            downloadScreen.setBusy(true, downloadRunning);
        }
    }

    private View buildTopBar() {
        LinearLayout wrap = new LinearLayout(this);
        wrap.setOrientation(LinearLayout.VERTICAL);
        wrap.setBackgroundColor(theme.surface);

        LinearLayout bar = new LinearLayout(this);
        bar.setOrientation(LinearLayout.HORIZONTAL);
        bar.setGravity(Gravity.CENTER_VERTICAL);
        bar.setMinimumHeight(ui.dp(62));
        bar.setPadding(ui.dp(16), ui.dp(8), ui.dp(12), ui.dp(8));
        wrap.addView(bar, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        LinearLayout brand = new LinearLayout(this);
        brand.setOrientation(LinearLayout.VERTICAL);
        brand.setGravity(Gravity.CENTER);
        brand.setBackground(ui.rounded(theme.accentSoft, theme.accentBorder, 1, Ui.R_BRAND));
        ImageView logo = new ImageView(this);
        logo.setImageResource(R.drawable.brand_mark);
        logo.setScaleType(ImageView.ScaleType.FIT_CENTER);
        brand.addView(logo, new LinearLayout.LayoutParams(ui.dp(20), ui.dp(27)));
        bar.addView(brand, new LinearLayout.LayoutParams(ui.dp(34), ui.dp(34)));

        LinearLayout titleBox = new LinearLayout(this);
        titleBox.setOrientation(LinearLayout.VERTICAL);
        LinearLayout.LayoutParams titleBoxParams = new LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        titleBoxParams.leftMargin = ui.dp(10);
        bar.addView(titleBox, titleBoxParams);

        TextView wordmark = ui.text("TubeReap", 19, 700, theme.ink);
        wordmark.setLetterSpacing(-0.055f);
        titleBox.addView(wordmark);
        TextView tagline = ui.text("Media downloader", 10, 500, theme.muted);
        LinearLayout.LayoutParams taglineParams = ui.wrap();
        taglineParams.topMargin = ui.dp(1);
        titleBox.addView(tagline, taglineParams);

        LinearLayout themePill = new LinearLayout(this);
        themePill.setOrientation(LinearLayout.HORIZONTAL);
        themePill.setGravity(Gravity.CENTER_VERTICAL);
        themePill.setPadding(ui.dp(3), ui.dp(3), ui.dp(3), ui.dp(3));
        themePill.setBackground(ui.rounded(theme.field, theme.line, 1, Ui.R_SEGMENT));
        bar.addView(themePill, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        themePill.addView(themeButton(R.drawable.ic_sun, !theme.dark,
                Prefs.THEME_LIGHT));
        themePill.addView(themeButton(R.drawable.ic_moon, theme.dark,
                Prefs.THEME_DARK));

        wrap.addView(ui.divider());
        return wrap;
    }

    private View themeButton(int iconRes, boolean active, final String mode) {
        LinearLayout button = new LinearLayout(this);
        button.setGravity(Gravity.CENTER);
        if (active) {
            button.setBackground(ui.rounded(theme.accentSoft, theme.accentBorder, 1, Ui.R_SMALL));
        }
        button.addView(ui.icon(iconRes, 16, active ? theme.accentText : theme.muted));
        button.setLayoutParams(new LinearLayout.LayoutParams(ui.dp(36), ui.dp(32)));
        button.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View view) {
                prefs.setTheme(mode);
                theme = Theme.resolve(MainActivity.this, mode);
                render();
            }
        });
        return button;
    }

    private LinearLayout buildDock() {
        LinearLayout bar = new LinearLayout(this);
        bar.setOrientation(LinearLayout.HORIZONTAL);
        bar.setPadding(ui.dp(6), ui.dp(6), ui.dp(6), ui.dp(6));
        int surface = (theme.surface & 0x00FFFFFF) | 0xF0000000;
        bar.setBackground(ui.rounded(surface, theme.line, 1, Ui.R_DOCK));
        bar.setElevation(ui.dp(8));

        for (int i = 0; i < NAV_LABELS.length; i++) {
            final int index = i;
            LinearLayout item = new LinearLayout(this);
            item.setOrientation(LinearLayout.VERTICAL);
            item.setGravity(Gravity.CENTER);
            item.setMinimumHeight(ui.dp(54));
            item.setPadding(0, ui.dp(7), 0, ui.dp(7));

            ImageView icon = ui.icon(NAV_ICONS[i], 19, theme.muted);
            item.addView(icon);
            TextView label = ui.text(NAV_LABELS[i], 11, 600, theme.muted);
            LinearLayout.LayoutParams labelParams = ui.wrap();
            labelParams.topMargin = ui.dp(4);
            item.addView(label, labelParams);

            item.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View view) {
                    selectScreen(index, true);
                }
            });

            LinearLayout.LayoutParams itemParams = new LinearLayout.LayoutParams(
                    0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
            if (i > 0) {
                itemParams.leftMargin = ui.dp(4);
            }
            bar.addView(item, itemParams);
        }
        return bar;
    }

    private void updateDock() {
        if (dock == null) {
            return;
        }
        for (int i = 0; i < dock.getChildCount(); i++) {
            LinearLayout item = (LinearLayout) dock.getChildAt(i);
            boolean active = i == screen;
            item.setBackground(active
                    ? ui.rounded(theme.accentSoft, theme.accentBorder, 1, Ui.R_DOCK_ITEM)
                    : null);
            int color = active ? theme.accentText : theme.muted;
            ImageView icon = (ImageView) item.getChildAt(0);
            icon.setColorFilter(color);
            ((TextView) item.getChildAt(1)).setTextColor(color);
        }
    }

    private void selectScreen(int index, boolean animate) {
        if (index < 0 || index >= screenViews.length || screenViews[index] == null) {
            return;
        }
        screen = index;
        for (int i = 0; i < screenViews.length; i++) {
            View view = screenViews[i];
            if (view != null) {
                view.setVisibility(i == index ? View.VISIBLE : View.GONE);
            }
        }
        updateDock();

        if (index == Host.OVERVIEW) {
            overviewScreen.refresh();
        } else if (index == Host.DOWNLOAD) {
            downloadScreen.refresh();
        } else if (index == Host.LOG) {
            logScreen.refresh();
        } else if (index == Host.SETTINGS) {
            settingsScreen.refresh();
        }
        scrollToTop(index);

        View view = screenViews[index];
        if (animate) {
            view.setAlpha(0f);
            view.setTranslationY(ui.dp(6));
            view.animate().alpha(1f).translationY(0f).setDuration(210).start();
        } else {
            view.setAlpha(1f);
            view.setTranslationY(0f);
        }
    }

    private void scrollToTop(int index) {
        if (index == Host.OVERVIEW) {
            overviewScreen.scrollToTop();
        } else if (index == Host.DOWNLOAD) {
            downloadScreen.scrollToTop();
        } else if (index == Host.LOG) {
            logScreen.scrollToTop();
        } else if (index == Host.SETTINGS) {
            settingsScreen.scrollToTop();
        }
    }

    private void applyWindowColors() {
        Window window = getWindow();
        window.setStatusBarColor(theme.canvas);
        window.setNavigationBarColor(theme.canvas);
        window.setBackgroundDrawable(new ColorDrawable(theme.canvas));

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            WindowInsetsController controller = window.getInsetsController();
            if (controller != null) {
                int light = WindowInsetsController.APPEARANCE_LIGHT_STATUS_BARS
                        | WindowInsetsController.APPEARANCE_LIGHT_NAVIGATION_BARS;
                controller.setSystemBarsAppearance(theme.dark ? 0 : light, light);
            }
            return;
        }

        int visibility = window.getDecorView().getSystemUiVisibility();
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
            if (theme.dark) {
                visibility &= ~View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR;
            } else {
                visibility |= View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR;
            }
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            if (theme.dark) {
                visibility &= ~View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR;
            } else {
                visibility |= View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR;
            }
        }
        window.getDecorView().setSystemUiVisibility(visibility);
    }

    /**
     * Android 15+ draws the app edge to edge. Keep the top bar below the
     * status bar, lift the dock above the navigation bar or keyboard, and
     * leave scrollable pages room to move above the keyboard.
     */
    private void applyInsets() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.VANILLA_ICE_CREAM) {
            return;
        }
        getWindow().setDecorFitsSystemWindows(false);
        final int dockBase = ui.dp(14);

        rootFrame.setOnApplyWindowInsetsListener(new View.OnApplyWindowInsetsListener() {
            @Override
            public WindowInsets onApplyWindowInsets(View view, WindowInsets insets) {
                Insets bars = insets.getInsets(WindowInsets.Type.systemBars()
                        | WindowInsets.Type.displayCutout());
                int ime = insets.getInsets(WindowInsets.Type.ime()).bottom;
                int lift = Math.max(bars.bottom, ime);

                shell.setPadding(0, bars.top, 0, 0);
                contentHost.setPadding(0, 0, 0, Math.max(0, ime - bars.bottom));
                dockParams.bottomMargin = dockBase + lift;
                dock.setLayoutParams(dockParams);
                return insets;
            }
        });
        rootFrame.requestApplyInsets();
    }

    /* ---------------------------------------------------------- boot screen */

    private void maybeShowBoot() {
        if (!prefs.bootScreen() || rootFrame == null) {
            return;
        }
        try {
            float duration = Settings.Global.getFloat(getContentResolver(),
                    Settings.Global.ANIMATOR_DURATION_SCALE, 1f);
            if (duration == 0f) {
                return;
            }
        } catch (Exception ignored) {
            // Treat an unreadable setting as "animations enabled".
        }

        final FrameLayout overlay = new FrameLayout(this);
        overlay.setBackgroundColor(theme.canvas);
        overlay.setClickable(true);
        overlay.setFocusable(true);

        LinearLayout column = new LinearLayout(this);
        column.setOrientation(LinearLayout.VERTICAL);
        column.setGravity(Gravity.CENTER_HORIZONTAL);

        int screenHeight = getResources().getDisplayMetrics().heightPixels;
        int iconSide = Math.min(ui.dp(144), Math.round(screenHeight * 0.26f));
        ImageView mark = new ImageView(this);
        mark.setImageResource(R.drawable.brand_mark);
        mark.setScaleType(ImageView.ScaleType.FIT_CENTER);
        column.addView(mark, new LinearLayout.LayoutParams(iconSide, iconSide));

        ImageView wordmark = new ImageView(this);
        wordmark.setImageResource(R.drawable.wordmark);
        wordmark.setAdjustViewBounds(true);
        wordmark.setScaleType(ImageView.ScaleType.FIT_CENTER);
        int wordmarkWidth = Math.min(ui.dp(184),
                Math.round(getResources().getDisplayMetrics().widthPixels * 0.56f));
        LinearLayout.LayoutParams wordmarkParams = new LinearLayout.LayoutParams(
                wordmarkWidth, ViewGroup.LayoutParams.WRAP_CONTENT);
        wordmarkParams.topMargin = ui.dp(18);
        column.addView(wordmark, wordmarkParams);

        BootProgress progress = new BootProgress(this, ui);
        LinearLayout.LayoutParams progressParams = new LinearLayout.LayoutParams(
                ui.dp(92), Math.max(ui.dp(3), 2));
        progressParams.topMargin = ui.dp(28);
        column.addView(progress, progressParams);

        TextView caption = ui.text("Đang mở TubeReap…", 12, 400, theme.muted);
        LinearLayout.LayoutParams captionParams = ui.wrap();
        captionParams.topMargin = ui.dp(16);
        column.addView(caption, captionParams);

        overlay.addView(column, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT,
                ViewGroup.LayoutParams.WRAP_CONTENT,
                Gravity.CENTER));
        rootFrame.addView(overlay, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT));

        overlay.postDelayed(new Runnable() {
            @Override
            public void run() {
                overlay.animate().alpha(0f).setDuration(220).withEndAction(new Runnable() {
                    @Override
                    public void run() {
                        if (rootFrame != null) {
                            rootFrame.removeView(overlay);
                        }
                    }
                }).start();
            }
        }, 1000);
    }

    /* ---------------------------------------------------------------- host */

    @Override
    public Ui ui() {
        return ui;
    }

    @Override
    public Theme theme() {
        return theme;
    }

    @Override
    public Prefs prefs() {
        return prefs;
    }

    @Override
    public LogStore log() {
        return logStore;
    }

    @Override
    public String outputPath() {
        return outputDir == null ? "" : outputDir.getAbsolutePath();
    }

    @Override
    public String url() {
        return draftUrl;
    }

    @Override
    public void setUrl(String value) {
        draftUrl = value == null ? "" : value;
    }

    @Override
    public String format() {
        return draftFormat;
    }

    @Override
    public void setFormat(String value) {
        draftFormat = value == null || value.length() == 0 ? "best" : value;
    }

    @Override
    public boolean busy() {
        return busy;
    }

    @Override
    public String statusText() {
        return statusText;
    }

    @Override
    public int statusTone() {
        return statusTone;
    }

    @Override
    public void pasteClipboard() {
        try {
            ClipboardManager clipboard =
                    (ClipboardManager) getSystemService(Context.CLIPBOARD_SERVICE);
            if (clipboard == null || !clipboard.hasPrimaryClip()
                    || clipboard.getPrimaryClip() == null
                    || clipboard.getPrimaryClip().getItemCount() == 0) {
                append(LogStore.INFO, "Bộ nhớ tạm không có văn bản.");
                toast("Bộ nhớ tạm không có văn bản.");
                return;
            }
            ClipData clip = clipboard.getPrimaryClip();
            CharSequence text = clip.getItemAt(0).coerceToText(this);
            String value = text == null ? "" : text.toString();
            String url = firstUrl(value);
            String result = url != null ? url : value;
            setUrl(result);
            if (downloadScreen != null) {
                downloadScreen.setUrl(result);
            }
            if (result.trim().length() == 0) {
                toast("Bộ nhớ tạm không có văn bản.");
            }
        } catch (Exception error) {
            append(LogStore.INFO,
                    "Không thể đọc bộ nhớ tạm. Hãy dán trực tiếp vào ô liên kết.");
            toast("Không thể đọc bộ nhớ tạm. Hãy dán trực tiếp vào ô liên kết.");
        }
    }

    @Override
    public void listFormats() {
        runCli(true);
    }

    @Override
    public void download() {
        runCli(false);
    }

    @Override
    public void goTo(int target) {
        selectScreen(target, true);
    }

    @Override
    public boolean copyPathToClipboard() {
        try {
            ClipboardManager clipboard =
                    (ClipboardManager) getSystemService(Context.CLIPBOARD_SERVICE);
            if (clipboard == null) {
                return false;
            }
            clipboard.setPrimaryClip(ClipData.newPlainText("TubeReap", outputPath()));
            return true;
        } catch (Exception error) {
            return false;
        }
    }

    @Override
    public void settingsChanged() {
        theme = Theme.resolve(this, prefs.theme());
        render();
    }

    private void toast(String text) {
        Toast.makeText(this, text, Toast.LENGTH_SHORT).show();
    }

    /* -------------------------------------------------------- log wiring */

    @Override
    public void onLogChanged() {
        if (screen == Host.OVERVIEW && overviewScreen != null) {
            overviewScreen.refresh();
        } else if (screen == Host.LOG && logScreen != null) {
            logScreen.refresh();
        }
    }

    private void append(final int kind, final String text) {
        handler.post(new Runnable() {
            @Override
            public void run() {
                if (text == null) {
                    return;
                }
                String[] lines = text.split("\n", -1);
                for (String line : lines) {
                    if (line.length() > 0) {
                        logStore.add(kind, line);
                    }
                }
            }
        });
    }

    private void append(String text) {
        append(classify(text), text);
    }

    private static int classify(String line) {
        if (line == null) {
            return LogStore.INFO;
        }
        String lower = line.toLowerCase(Locale.US);
        if (lower.contains("error") || lower.contains("failed")
                || lower.contains("lỗi") || lower.startsWith("warn")) {
            return LogStore.WARN;
        }
        return LogStore.INFO;
    }

    /* -------------------------------------------------------------- intent */

    private void applySharedUrl(Intent intent) {
        String url = urlFromIntent(intent);
        if (url != null) {
            setUrl(url);
            if (downloadScreen != null) {
                downloadScreen.setUrl(url);
            }
            selectScreen(Host.DOWNLOAD, false);
        }
    }

    private static String urlFromIntent(Intent intent) {
        if (intent == null) {
            return null;
        }
        if (Intent.ACTION_SEND.equals(intent.getAction())) {
            String text = intent.getStringExtra(Intent.EXTRA_TEXT);
            return firstUrl(text);
        }
        if (Intent.ACTION_VIEW.equals(intent.getAction()) && intent.getData() != null) {
            return intent.getData().toString();
        }
        return null;
    }

    private static String firstUrl(String text) {
        if (text == null) {
            return null;
        }
        Matcher matcher = URL_PATTERN.matcher(text);
        if (matcher.find()) {
            return matcher.group();
        }
        return null;
    }

    /* -------------------------------------------------------- download code */

    private void runCli(final boolean listFormats) {
        String url = draftUrl.trim();
        if (url.length() == 0) {
            append(LogStore.WARN, "Hãy nhập liên kết media trước khi tải.");
            selectScreen(Host.DOWNLOAD, true);
            return;
        }
        if (binary == null) {
            append(LogStore.WARN,
                    "TubeReap đang được chuẩn bị, thử lại sau giây lát.");
            return;
        }

        String format = draftFormat.trim();
        if (format.length() == 0) {
            format = "best";
        }

        final List<String> command = new ArrayList<String>();
        command.add(binary.getAbsolutePath());
        if (listFormats) {
            command.add("-F");
            command.add(url);
        } else {
            command.add("-f");
            command.add(format);
            command.add("-o");
            command.add(new File(outputDir, OUTPUT_TEMPLATE).getAbsolutePath());
            command.add(url);
        }

        if (!listFormats) {
            if (prefs.clearLogBeforeDownload()) {
                logStore.clear();
            }
            logStore.rememberUrl(url);
        }
        append(LogStore.INFO, "$ " + join(command));
        setBusy(true, !listFormats);
        setStatus("Đang tải", Ui.TONE_WORKING);

        new Thread(new Runnable() {
            @Override
            public void run() {
                int exitCode = -1;
                try {
                    ProcessBuilder builder = new ProcessBuilder(command);
                    builder.redirectErrorStream(true);
                    builder.directory(outputDir);
                    Process process = builder.start();

                    BufferedReader reader = new BufferedReader(
                            new InputStreamReader(process.getInputStream()));
                    String line;
                    while ((line = reader.readLine()) != null) {
                        append(line);
                    }
                    reader.close();
                    exitCode = process.waitFor();
                } catch (Exception error) {
                    append(LogStore.WARN, "LỖI: " + error);
                }
                append(exitCode == 0 ? LogStore.OK : LogStore.WARN,
                        "Mã thoát: " + exitCode);
                if (listFormats) {
                    // A format listing is not a download attempt.
                } else if (exitCode == 0) {
                    logStore.markSent();
                } else {
                    logStore.markFailed();
                }
                append(LogStore.INFO, "Tệp được lưu tại: " + outputDir.getAbsolutePath());
                setStatus(exitCode == 0 ? "Đã xong" : "Cần kiểm tra",
                        exitCode == 0 ? Ui.TONE_SUCCESS : Ui.TONE_WARNING);
                setBusy(false, false);
            }
        }).start();
    }

    private File ensureBinary() throws Exception {
        File target = new File(getApplicationInfo().nativeLibraryDir, NATIVE_LIBRARY);
        if (!target.isFile() || target.length() == 0) {
            throw new Exception("the packaged binary is missing");
        }
        // The installer already extracted it with the executable bit set.
        target.setExecutable(true, false);
        return target;
    }

    private void setBusy(final boolean value, final boolean downloading) {
        busy = value;
        downloadRunning = value && downloading;
        handler.post(new Runnable() {
            @Override
            public void run() {
                if (value) {
                    getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
                } else {
                    getWindow().clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
                }
                if (downloadScreen != null) {
                    downloadScreen.setBusy(value, downloading);
                }
            }
        });
    }

    private void setStatus(final String text, final int tone) {
        handler.post(new Runnable() {
            @Override
            public void run() {
                statusText = text;
                statusTone = tone;
                if (screen == Host.OVERVIEW && overviewScreen != null) {
                    overviewScreen.refresh();
                } else if (screen == Host.DOWNLOAD && downloadScreen != null) {
                    downloadScreen.refresh();
                } else if (screen == Host.LOG && logScreen != null) {
                    logScreen.refresh();
                }
            }
        });
    }

    private static String join(List<String> values) {
        StringBuilder builder = new StringBuilder();
        for (String value : values) {
            if (builder.length() > 0) {
                builder.append(' ');
            }
            builder.append(value);
        }
        return builder.toString();
    }
}
