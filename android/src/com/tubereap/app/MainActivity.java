package com.tubereap.app;

import android.Manifest;
import android.app.Activity;
import android.app.AlertDialog;
import android.app.DownloadManager;
import android.content.BroadcastReceiver;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.pm.PackageManager;
import android.database.Cursor;
import android.graphics.Insets;
import android.graphics.drawable.ColorDrawable;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.Environment;
import android.os.Handler;
import android.os.Looper;
import android.provider.Settings;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.ContextThemeWrapper;
import android.view.Window;
import android.view.WindowInsets;
import android.view.WindowInsetsController;
import android.view.WindowManager;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import java.io.File;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * TubeReap for Android — a native front end for the TubeReap Rust server.
 *
 * <p>There is no WebView. Every screen is built from the same theme tokens and
 * bilingual copy as the web app. The server still performs the yt-dlp/ffmpeg
 * work; the APK calls the JSON API, then hands the selected format to
 * Android's DownloadManager so files land in the public Downloads folder.</p>
 */
public class MainActivity extends Activity implements Host, LogStore.Listener {
    private static final Pattern URL_PATTERN = Pattern.compile("https?://\\S+",
            Pattern.CASE_INSENSITIVE);
    private static final Pattern VALID_URL = Pattern.compile("^https?://[^\\s]+$",
            Pattern.CASE_INSENSITIVE);
    private static final int REQUEST_STORAGE = 41;

    private static final int[] NAV_ICONS = {
            R.drawable.ic_grid, R.drawable.ic_download,
            R.drawable.ic_terminal, R.drawable.ic_sliders};

    private final Handler handler = new Handler(Looper.getMainLooper());
    private final LogStore logStore = new LogStore();
    private final Api server = new Server();
    private final FileNamer fileNamer = new FileNamer(this);
    private final Map<Long, String> downloads = new ConcurrentHashMap<Long, String>();

    private Prefs prefs;
    private Theme theme;
    private Ui ui;
    private Lang lang;

    private FrameLayout rootFrame;
    private FrameLayout contentHost;
    private LinearLayout shell;
    private LinearLayout dock;
    private FrameLayout.LayoutParams dockParams;
    private FrameLayout cookieBanner;
    private FrameLayout.LayoutParams cookieParams;
    private FrameLayout legalOverlay;
    private final View[] screenViews = new View[4];
    private OverviewScreen overviewScreen;
    private DownloadScreen downloadScreen;
    private LogScreen logScreen;
    private SettingsScreen settingsScreen;
    private final List<TextView> serverTexts = new ArrayList<TextView>();

    private int screen = Host.OVERVIEW;
    private String draftUrl = "";
    private String draftFormat = "best";
    private String fmtTab = "video";
    private String urlError;
    private MediaInfo info;
    private boolean busyInfo;
    private boolean busyDownload;
    private String downloadingFormat;
    private boolean justDone;
    private String progressText = "";
    private int statusTone = Ui.TONE_SUCCESS;
    private String statusText = "";
    private boolean serverOnline;
    private String serverVersionRaw;
    private HealthMonitor healthMonitor;
    private boolean alive = true;
    private boolean receiverRegistered;
    private Runnable pendingAction;

    private final BroadcastReceiver downloadReceiver = new BroadcastReceiver() {
        @Override
        public void onReceive(Context context, Intent intent) {
            if (!DownloadManager.ACTION_DOWNLOAD_COMPLETE.equals(intent.getAction())) {
                return;
            }
            long id = intent.getLongExtra(DownloadManager.EXTRA_DOWNLOAD_ID, -1);
            if (id < 0) {
                return;
            }
            DownloadManager manager =
                    (DownloadManager) getSystemService(Context.DOWNLOAD_SERVICE);
            if (manager == null) {
                return;
            }
            Cursor cursor = null;
            try {
                cursor = manager.query(new DownloadManager.Query().setFilterById(id));
                if (cursor == null || !cursor.moveToFirst()) {
                    return;
                }
                int status = cursor.getInt(cursor.getColumnIndexOrThrow(
                        DownloadManager.COLUMN_STATUS));
                String title = downloads.remove(id);
                if (title == null) {
                    title = cursor.getString(cursor.getColumnIndexOrThrow(
                            DownloadManager.COLUMN_TITLE));
                }
                if (status == DownloadManager.STATUS_SUCCESSFUL) {
                    logStore.add(LogStore.OK, lang.s("msgFinished")
                            + (title == null ? "" : " " + title));
                } else if (status == DownloadManager.STATUS_FAILED) {
                    prefs.bumpErrors();
                    logStore.add(LogStore.WARN, lang.s("msgDownloadFailed")
                            + (title == null ? "" : " " + title));
                    if (screen == Host.OVERVIEW) {
                        overviewScreen.refresh();
                    }
                }
            } catch (Exception ignored) {
                // The download row disappeared; nothing useful to report.
            } finally {
                if (cursor != null) {
                    cursor.close();
                }
            }
        }
    };

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        prefs = new Prefs(this);
        draftFormat = prefs.defaultFormat();
        theme = Theme.resolve(this, prefs.theme());
        lang = new Lang(this, prefs.language());
        statusText = lang.s("statusReady");

        logStore.add(LogStore.OK, lang.s("logReady"));
        logStore.add(LogStore.INFO, lang.s("logWaiting"));
        logStore.addListener(this);

        render();
        applySharedUrl(getIntent());
        maybeShowBoot();
        healthMonitor = new HealthMonitor(handler, server,
                new HealthMonitor.Listener() {
                    @Override
                    public void onHealth(boolean online, String version) {
                        if (!alive) {
                            return;
                        }
                        serverOnline = online;
                        serverVersionRaw = version;
                        updateServerTexts();
                    }
                });
        healthMonitor.start();
    }

    @Override
    protected void onNewIntent(Intent intent) {
        super.onNewIntent(intent);
        setIntent(intent);
        applySharedUrl(intent);
    }

    @Override
    protected void onStart() {
        super.onStart();
        if (!receiverRegistered) {
            IntentFilter filter = new IntentFilter(DownloadManager.ACTION_DOWNLOAD_COMPLETE);
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                registerReceiver(downloadReceiver, filter, Context.RECEIVER_EXPORTED);
            } else {
                registerReceiver(downloadReceiver, filter);
            }
            receiverRegistered = true;
        }
    }

    @Override
    protected void onStop() {
        if (receiverRegistered) {
            unregisterReceiver(downloadReceiver);
            receiverRegistered = false;
        }
        super.onStop();
    }

    @Override
    protected void onResume() {
        super.onResume();
        if (prefs != null) {
            Theme resolved = Theme.resolve(this, prefs.theme());
            if (ui != null && resolved.dark != theme.dark) {
                theme = resolved;
                render();
            }
        }
    }

    @Override
    protected void onDestroy() {
        alive = false;
        if (healthMonitor != null) {
            healthMonitor.shutdown();
        }
        logStore.removeListener(this);
        handler.removeCallbacksAndMessages(null);
        super.onDestroy();
    }

    /* --------------------------------------------------------------- shell */

    private void render() {
        ui = new Ui(this, theme);
        lang = new Lang(this, prefs.language());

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
        serverTexts.clear();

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
        /* Web dock: max-width 720px, centered, 12px side margins. */
        float dockSide = Math.max(12f, (ui.viewportWidthDp() - 720f) / 2f);
        dockParams.leftMargin = ui.dp(dockSide);
        dockParams.rightMargin = ui.dp(dockSide);
        dockParams.bottomMargin = ui.dp(14);
        rootFrame.addView(dock, dockParams);

        setContentView(rootFrame);
        applyWindowColors();
        applyInsets();
        selectScreen(visible < 0 ? Host.OVERVIEW : visible, false);

        if (!prefs.cookieConsent()) {
            showCookieBanner();
        }
        updateServerTexts();
    }

    private View buildTopBar() {
        LinearLayout wrap = new LinearLayout(this);
        wrap.setOrientation(LinearLayout.VERTICAL);
        wrap.setBackgroundColor(theme.surface);

        LinearLayout bar = new LinearLayout(this);
        bar.setOrientation(LinearLayout.HORIZONTAL);
        bar.setGravity(Gravity.CENTER_VERTICAL);
        /* Web topbar: 68px desktop, 62px at the 640px breakpoint. */
        bar.setMinimumHeight(ui.dp(ui.isPhone() ? 62 : 68));
        int barSide = ui.dp(ui.pagePaddingDp());
        bar.setPadding(barSide, ui.dp(8), barSide, ui.dp(8));
        wrap.addView(bar, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        LinearLayout brand = new LinearLayout(this);
        brand.setOrientation(LinearLayout.HORIZONTAL);
        brand.setGravity(Gravity.CENTER_VERTICAL);
        brand.setMinimumHeight(ui.dp(44));
        brand.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View view) {
                selectScreen(Host.OVERVIEW, true);
            }
        });
        bar.addView(brand, new LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        LinearLayout mark = new LinearLayout(this);
        mark.setGravity(Gravity.CENTER);
        mark.setBackground(ui.rounded(theme.accentSoft, theme.accentBorder, 1, Ui.R_BRAND));
        ImageView logo = new ImageView(this);
        logo.setImageResource(R.drawable.brand_mark);
        logo.setScaleType(ImageView.ScaleType.FIT_CENTER);
        mark.addView(logo, new LinearLayout.LayoutParams(ui.dp(28), ui.dp(28)));
        brand.addView(mark, new LinearLayout.LayoutParams(ui.dp(34), ui.dp(34)));

        LinearLayout titleBox = new LinearLayout(this);
        titleBox.setOrientation(LinearLayout.VERTICAL);
        LinearLayout.LayoutParams titleBoxParams = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        titleBoxParams.leftMargin = ui.dp(10);
        brand.addView(titleBox, titleBoxParams);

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

        themePill.addView(themeButton(R.drawable.ic_sun, !theme.dark, Prefs.THEME_LIGHT));
        themePill.addView(themeButton(R.drawable.ic_moon, theme.dark, Prefs.THEME_DARK));

        wrap.addView(ui.divider());
        return wrap;
    }

    private View themeButton(int iconRes, boolean active, final String mode) {
        LinearLayout button = new LinearLayout(this);
        button.setGravity(Gravity.CENTER);
        if (active) {
            button.setBackground(ui.rounded(theme.accentSoft, theme.accentBorder, 1,
                    Ui.R_SMALL));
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

        String[] labels = {
                lang.s("navOverview"), lang.s("navDownload"),
                lang.s("navLog"), lang.s("navSettings")};

        for (int i = 0; i < labels.length; i++) {
            final int index = i;
            LinearLayout item = new LinearLayout(this);
            item.setOrientation(LinearLayout.VERTICAL);
            item.setGravity(Gravity.CENTER);
            item.setMinimumHeight(ui.dp(54));
            item.setPadding(0, ui.dp(7), 0, ui.dp(7));

            ImageView icon = ui.icon(NAV_ICONS[i], 19, theme.muted);
            item.addView(icon);
            TextView label = ui.text(labels[i], 11, 600, theme.muted);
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
                if (cookieBanner != null && cookieParams != null) {
                    cookieParams.bottomMargin = ui.dp(92) + lift;
                    cookieBanner.setLayoutParams(cookieParams);
                }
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

        /* Web boot icon: width min(144px, 26vmin). */
        int screenHeight = getResources().getDisplayMetrics().heightPixels;
        int screenWidth = getResources().getDisplayMetrics().widthPixels;
        int iconSide = Math.min(ui.dp(144),
                Math.round(Math.min(screenWidth, screenHeight) * 0.26f));
        ImageView mark = new ImageView(this);
        mark.setImageResource(R.drawable.brand_mark);
        mark.setScaleType(ImageView.ScaleType.FIT_CENTER);
        mark.setClipToOutline(true);
        mark.setBackground(ui.rounded(theme.accentSoft, 0, 0, 24));
        column.addView(mark, new LinearLayout.LayoutParams(iconSide, iconSide));

        BootProgress progress = new BootProgress(this, ui);
        LinearLayout.LayoutParams progressParams = new LinearLayout.LayoutParams(
                ui.dp(92), Math.max(ui.dp(3), 2));
        progressParams.topMargin = ui.dp(24);
        column.addView(progress, progressParams);

        TextView caption = ui.text(lang.s("bootCaption"), 12, 400, theme.muted);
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

        final Runnable dismiss = new Runnable() {
            @Override
            public void run() {
                if (overlay.getParent() == null) {
                    return;
                }
                overlay.animate().alpha(0f).setDuration(220).withEndAction(new Runnable() {
                    @Override
                    public void run() {
                        if (rootFrame != null) {
                            rootFrame.removeView(overlay);
                        }
                    }
                }).start();
            }
        };
        overlay.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View view) {
                dismiss.run();
            }
        });
        overlay.postDelayed(dismiss, 1000);
    }

    /* --------------------------------------------------------------- host */

    @Override
    public Ui ui() {
        return ui;
    }

    @Override
    public Prefs prefs() {
        return prefs;
    }

    @Override
    public Lang lang() {
        return lang;
    }

    @Override
    public LogStore log() {
        return logStore;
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
    public void setFormat(String value) {
        draftFormat = value == null || value.length() == 0 ? "best" : value;
    }

    @Override
    public MediaInfo info() {
        return info;
    }

    @Override
    public String fmtTab() {
        return fmtTab;
    }

    @Override
    public void setFmtTab(String tab) {
        fmtTab = tab == null ? "video" : tab;
        if (downloadScreen != null) {
            downloadScreen.refresh();
        }
    }

    @Override
    public String urlError() {
        return urlError;
    }

    @Override
    public void clearUrlError() {
        urlError = null;
    }

    @Override
    public boolean busy() {
        return busyInfo || busyDownload;
    }

    @Override
    public boolean busyInfo() {
        return busyInfo;
    }

    @Override
    public boolean busyDownload() {
        return busyDownload;
    }

    @Override
    public String downloadingFormat() {
        return downloadingFormat;
    }

    @Override
    public boolean justDone() {
        return justDone;
    }

    @Override
    public String progressText() {
        return progressText;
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
    public int sentCount() {
        return prefs.sentCount();
    }

    @Override
    public int errorCount() {
        return prefs.errorCount();
    }

    @Override
    public String serverVersion() {
        if (!serverOnline) {
            return lang.s("serverOffline");
        }
        if (serverVersionRaw == null || serverVersionRaw.length() == 0) {
            return "Server";
        }
        return "Server v" + serverVersionRaw;
    }

    @Override
    public void registerServerText(TextView view) {
        if (view == null) {
            return;
        }
        serverTexts.add(view);
        view.setText(serverVersion());
    }

    private void acceptCookies() {
        prefs.setCookieConsent(true);
        if (cookieBanner != null) {
            rootFrame.removeView(cookieBanner);
            cookieBanner = null;
            cookieParams = null;
        }
    }

    @Override
    public void pasteClipboard() {
        try {
            ClipboardManager clipboard =
                    (ClipboardManager) getSystemService(Context.CLIPBOARD_SERVICE);
            if (clipboard == null || !clipboard.hasPrimaryClip()
                    || clipboard.getPrimaryClip() == null
                    || clipboard.getPrimaryClip().getItemCount() == 0) {
                note(LogStore.WARN, lang.s("msgClipboardEmpty"));
                toast(lang.s("msgClipboardEmpty"));
                return;
            }
            ClipData clip = clipboard.getPrimaryClip();
            CharSequence text = clip.getItemAt(0).coerceToText(this);
            String value = text == null ? "" : text.toString().trim();
            if (value.length() == 0) {
                note(LogStore.WARN, lang.s("msgClipboardEmpty"));
                toast(lang.s("msgClipboardEmpty"));
                return;
            }
            String first = firstUrl(value);
            String result = first == null ? value : first;
            setUrl(result);
            urlError = null;
            if (downloadScreen != null) {
                downloadScreen.setUrl(result);
                downloadScreen.refresh();
            }
            note(LogStore.INFO, lang.s("msgPasted"));
        } catch (Exception error) {
            note(LogStore.WARN, lang.s("msgClipboardFail"));
            toast(lang.s("msgClipboardFail"));
        }
    }

    @Override
    public void fetchInfo() {
        if (busy()) {
            return;
        }
        final String trimmed = draftUrl.trim();
        String error = validate(trimmed);
        urlError = error;
        if (error != null) {
            note(LogStore.WARN, error);
            if (downloadScreen != null) {
                downloadScreen.refresh();
            }
            return;
        }

        justDone = false;
        busyInfo = true;
        progressText = lang.s("converting");
        setStatus(lang.s("statusWorking"), Ui.TONE_WORKING);
        note(LogStore.INFO, lang.s("msgConnectingPre") + hostOf(trimmed) + ".");
        if (downloadScreen != null) {
            downloadScreen.refresh();
        }

        new Thread(new Runnable() {
            @Override
            public void run() {
                try {
                    if (!server.refresh()) {
                        throw new Api.ApiException(lang.s("serverOffline"));
                    }
                    final MediaInfo data = server.info(trimmed);
                    handler.post(new Runnable() {
                        @Override
                        public void run() {
                            if (!alive) {
                                return;
                            }
                            info = data;
                            setFormat(data.best);
                            if (!data.videoRows().isEmpty()) {
                                fmtTab = "video";
                            } else if (!data.audioRows().isEmpty()) {
                                fmtTab = "audio";
                            } else {
                                fmtTab = "other";
                            }
                            urlError = null;
                            busyInfo = false;
                            setStatus(lang.s("statusReady"), Ui.TONE_SUCCESS);
                            note(LogStore.OK, lang.s("msgFoundPre") + data.formats.size()
                                    + lang.s("msgFoundMid") + "\""
                                    + data.titleOr(data.id) + "\".");
                            refreshScreens();
                        }
                    });
                } catch (final Exception error) {
                    handler.post(new Runnable() {
                        @Override
                        public void run() {
                            if (!alive) {
                                return;
                            }
                            busyInfo = false;
                            logStore.rememberUrl(trimmed);
                            setStatus(lang.s("statusWarn"), Ui.TONE_WARNING);
                            note(LogStore.WARN, lang.s("msgInfoFailPrefix") + message(error));
                            refreshScreens();
                        }
                    });
                }
            }
        }, "tubereap-info").start();
    }

    @Override
    public void download(final String spec) {
        if (busy()) {
            return;
        }
        final String trimmed = draftUrl.trim();
        String error = validate(trimmed);
        urlError = error;
        if (error != null) {
            note(LogStore.WARN, error);
            if (downloadScreen != null) {
                downloadScreen.refresh();
            }
            return;
        }
        final String fmt = spec == null || spec.trim().length() == 0
                ? (draftFormat.trim().length() == 0 ? "best" : draftFormat.trim())
                : spec.trim();
        withStoragePermission(new Runnable() {
            @Override
            public void run() {
                startDownload(trimmed, fmt, spec);
            }
        });
    }

    private void startDownload(final String mediaUrl, final String fmt, final String spec) {
        if (prefs.clearLogBeforeDownload()) {
            logStore.clear();
        }
        logStore.rememberUrl(mediaUrl);
        if (spec != null) {
            setFormat(spec);
        }
        justDone = false;
        busyDownload = true;
        downloadingFormat = spec;
        progressText = lang.s("downloadingProcess");
        setStatus(lang.s("statusWorking"), Ui.TONE_WORKING);
        note(LogStore.INFO, lang.s("msgConnectingPre") + hostOf(mediaUrl) + ".");
        if (downloadScreen != null) {
            downloadScreen.refresh();
        }

        new Thread(new Runnable() {
            @Override
            public void run() {
                try {
                    if (!server.refresh()) {
                        throw new Api.ApiException(lang.s("serverOffline"));
                    }
                    server.probeDownload(mediaUrl, fmt);
                    final String fileName = fileNamer.mediaFileName(info, fmt);
                    final long id = enqueue(server.downloadUrl(mediaUrl, fmt), fileName,
                            FileNamer.mimeFor(fileNamer.extFor(info, fmt)), "TubeReap");
                    downloads.put(id, fileName);
                    handler.post(new Runnable() {
                        @Override
                        public void run() {
                            if (!alive) {
                                return;
                            }
                            busyDownload = false;
                            downloadingFormat = null;
                            prefs.bumpSent();
                            justDone = true;
                            progressText = lang.s("downloadDone");
                            setStatus(lang.s("downloadDone"), Ui.TONE_SUCCESS);
                            note(LogStore.OK, lang.s("msgSentOk"));
                            refreshScreens();
                            handler.postDelayed(new Runnable() {
                                @Override
                                public void run() {
                                    if (!alive) {
                                        return;
                                    }
                                    justDone = false;
                                    refreshScreens();
                                }
                            }, 6000);
                        }
                    });
                } catch (final Exception error) {
                    handler.post(new Runnable() {
                        @Override
                        public void run() {
                            if (!alive) {
                                return;
                            }
                            busyDownload = false;
                            downloadingFormat = null;
                            prefs.bumpErrors();
                            logStore.rememberUrl(mediaUrl);
                            setStatus(lang.s("statusWarn"), Ui.TONE_WARNING);
                            note(LogStore.WARN, lang.s("msgDlFail"));
                            note(LogStore.WARN, message(error));
                            refreshScreens();
                        }
                    });
                }
            }
        }, "tubereap-download").start();
    }

    @Override
    public void openLegal(String kind) {
        if (rootFrame == null) {
            return;
        }
        if (legalOverlay != null) {
            rootFrame.removeView(legalOverlay);
            legalOverlay = null;
        }
        legalOverlay = LegalDialogs.show(this, rootFrame, ui, theme, lang, kind);
    }

    @Override
    public void openOriginal(String url) {
        if (url == null) {
            return;
        }
        try {
            startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse(url)));
        } catch (Exception error) {
            toast(message(error));
        }
    }

    @Override
    public boolean copyOutputPath() {
        try {
            ClipboardManager clipboard =
                    (ClipboardManager) getSystemService(Context.CLIPBOARD_SERVICE);
            if (clipboard == null) {
                return false;
            }
            clipboard.setPrimaryClip(ClipData.newPlainText("TubeReap",
                    fileNamer.downloadsDirectory().getAbsolutePath()));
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

    @Override
    public void chooseDefaultFormat() {
        final String[] codes = {"best", "mp4", "webm", "mp3"};
        String[] labels = {
                "best: " + lang.s("defFmtBest"),
                "mp4: Video MP4",
                "webm: Video WebM",
                "mp3: " + lang.s("defFmtMp3")};
        Context dialogContext = new ContextThemeWrapper(this, theme.dark
                ? android.R.style.Theme_Material_Dialog_Alert
                : android.R.style.Theme_Material_Light_Dialog_Alert);
        new AlertDialog.Builder(dialogContext)
                .setTitle(lang.s("defFmtLabel"))
                .setItems(labels, new android.content.DialogInterface.OnClickListener() {
                    @Override
                    public void onClick(android.content.DialogInterface dialog, int which) {
                        String code = codes[which];
                        prefs.setDefaultFormat(code);
                        setFormat(code);
                        note(LogStore.INFO, lang.s("msgDefFmtChangedPre") + code + ".");
                        settingsChanged();
                    }
                })
                .show();
    }

    @Override
    public void note(int kind, String text) {
        if (text == null) {
            return;
        }
        if (Looper.myLooper() == Looper.getMainLooper()) {
            logStore.add(kind, text);
        } else {
            final int tone = kind;
            final String value = text;
            handler.post(new Runnable() {
                @Override
                public void run() {
                    logStore.add(tone, value);
                }
            });
        }
    }

    @Override
    public void goTo(int target) {
        selectScreen(target, true);
    }

    /* ------------------------------------------------------- cookie banner */

    private void showCookieBanner() {
        if (rootFrame == null || prefs.cookieConsent()) {
            return;
        }
        cookieBanner = CookieBanner.build(this, ui, theme, lang,
                new Runnable() {
                    @Override
                    public void run() {
                        acceptCookies();
                    }
                },
                new Runnable() {
                    @Override
                    public void run() {
                        openLegal("cookies");
                    }
                });
        cookieParams = new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT,
                Gravity.BOTTOM);
        /* Web cookie banner: max-width 640px, centered. */
        float cookieSide = Math.max(12f, (ui.viewportWidthDp() - 640f) / 2f);
        cookieParams.leftMargin = ui.dp(cookieSide);
        cookieParams.rightMargin = ui.dp(cookieSide);
        cookieParams.bottomMargin = ui.dp(92);
        rootFrame.addView(cookieBanner, cookieParams);
    }

    /* ---------------------------------------------------------- health poll */

    private void updateServerTexts() {
        String text = serverVersion();
        for (int i = 0; i < serverTexts.size(); i++) {
            TextView view = serverTexts.get(i);
            if (view != null) {
                view.setText(text);
            }
        }
    }

    public void clearServerTexts() {
        serverTexts.clear();
    }

    /* ------------------------------------------------------------- helpers */

    private String validate(String value) {
        if (value == null || value.trim().length() == 0) {
            return lang.s("urlRequired");
        }
        if (!VALID_URL.matcher(value.trim()).matches()) {
            return lang.s("urlInvalid");
        }
        return null;
    }

    private static String hostOf(String url) {
        try {
            String host = Uri.parse(url).getHost();
            return host == null || host.length() == 0 ? url : host;
        } catch (Exception error) {
            return url;
        }
    }

    private static String firstUrl(String text) {
        if (text == null) {
            return null;
        }
        Matcher matcher = URL_PATTERN.matcher(text);
        return matcher.find() ? matcher.group() : null;
    }

    private static String message(Exception error) {
        String value = error.getMessage();
        return value == null || value.length() == 0
                ? error.getClass().getSimpleName()
                : value;
    }

    private void toast(String text) {
        Toast.makeText(this, text, Toast.LENGTH_SHORT).show();
    }

    private void setStatus(String text, int tone) {
        statusText = text;
        statusTone = tone;
        refreshScreens();
    }

    private void refreshScreens() {
        if (overviewScreen != null) {
            overviewScreen.refresh();
        }
        if (downloadScreen != null) {
            downloadScreen.refresh();
        }
        if (logScreen != null) {
            logScreen.refresh();
        }
    }

    private void applySharedUrl(Intent intent) {
        String url = urlFromIntent(intent);
        if (url == null) {
            return;
        }
        setUrl(url);
        if (downloadScreen != null) {
            downloadScreen.setUrl(url);
        }
        selectScreen(Host.DOWNLOAD, false);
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

    private void withStoragePermission(final Runnable action) {
        if (Build.VERSION.SDK_INT <= Build.VERSION_CODES.P
                && checkSelfPermission(Manifest.permission.WRITE_EXTERNAL_STORAGE)
                != PackageManager.PERMISSION_GRANTED) {
            pendingAction = action;
            requestPermissions(new String[]{Manifest.permission.WRITE_EXTERNAL_STORAGE},
                    REQUEST_STORAGE);
            return;
        }
        action.run();
    }

    @Override
    public void onRequestPermissionsResult(int requestCode, String[] permissions,
                                           int[] grantResults) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults);
        if (requestCode != REQUEST_STORAGE) {
            return;
        }
        Runnable action = pendingAction;
        pendingAction = null;
        if (grantResults.length > 0
                && grantResults[0] == PackageManager.PERMISSION_GRANTED) {
            if (action != null) {
                action.run();
            }
        } else {
            note(LogStore.WARN, lang.s("storageDenied"));
            toast(lang.s("storageDenied"));
        }
    }

    private long enqueue(String url, String fileName, String mime, String title)
            throws Exception {
        DownloadManager manager =
                (DownloadManager) getSystemService(Context.DOWNLOAD_SERVICE);
        if (manager == null) {
            throw new Exception("DownloadManager is unavailable");
        }
        DownloadManager.Request request = new DownloadManager.Request(Uri.parse(url));
        request.setTitle(title);
        request.setDescription("TubeReap");
        request.setMimeType(mime);
        request.setNotificationVisibility(
                DownloadManager.Request.VISIBILITY_VISIBLE_NOTIFY_COMPLETED);
        request.setDestinationInExternalPublicDir(
                Environment.DIRECTORY_DOWNLOADS, fileName);
        request.setAllowedOverMetered(true);
        request.setAllowedOverRoaming(true);
        return manager.enqueue(request);
    }

    /* ---------------------------------------------------------- log wiring */

    @Override
    public void onLogChanged() {
        if (screen == Host.OVERVIEW && overviewScreen != null) {
            overviewScreen.refresh();
        } else if (screen == Host.LOG && logScreen != null) {
            logScreen.refresh();
        }
    }
}
