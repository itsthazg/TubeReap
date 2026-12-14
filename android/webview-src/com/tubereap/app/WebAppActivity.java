package com.tubereap.app;

import android.app.Activity;
import android.app.DownloadManager;
import android.content.Context;
import android.content.Intent;
import android.graphics.Bitmap;
import android.graphics.Color;
import android.graphics.Insets;
import android.graphics.drawable.ColorDrawable;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.Environment;
import android.os.Message;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.Window;
import android.view.WindowInsets;
import android.view.WindowInsetsController;
import android.webkit.DownloadListener;
import android.webkit.URLUtil;
import android.webkit.WebChromeClient;
import android.webkit.WebResourceError;
import android.webkit.WebResourceRequest;
import android.webkit.WebResourceResponse;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import android.widget.FrameLayout;
import android.widget.ProgressBar;
import android.widget.Toast;

import java.net.HttpURLConnection;
import java.net.URL;

/**
 * TubeReap for Android is now the TubeReap web app itself: a WebView shell
 * that loads the newest UI from the local server (or the public Serveo URL
 * when the phone is not the one running the server).
 *
 * Downloads are handed to Android's DownloadManager, so files land in the
 * public Downloads folder and keep working while the app is in the
 * background.
 */
public class WebAppActivity extends Activity {
    private static final String LOCAL_URL = "http://127.0.0.1:8080/";
    private static final String PUBLIC_URL = "https://tubereap.serveousercontent.com/";
    private static final String LOCAL_HEALTH_URL = LOCAL_URL + "api/health";
    private static final String CHROME = "#141416";

    private WebView webView;
    private ProgressBar spinner;
    private boolean triedLocal;
    private boolean triedPublic;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);

        FrameLayout root = new FrameLayout(this);
        root.setBackgroundColor(Color.parseColor(CHROME));

        webView = new WebView(this);
        webView.setBackgroundColor(Color.parseColor(CHROME));
        configure(webView);
        root.addView(webView, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT));

        spinner = new ProgressBar(this);
        root.addView(spinner, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT,
                ViewGroup.LayoutParams.WRAP_CONTENT,
                Gravity.CENTER));

        setContentView(root);
        applyEdgeToEdge(root);
        chooseServer();
    }

    private void configure(WebView view) {
        WebSettings settings = view.getSettings();
        settings.setJavaScriptEnabled(true);
        settings.setDomStorageEnabled(true);
        settings.setDatabaseEnabled(true);
        settings.setLoadWithOverviewMode(true);
        settings.setUseWideViewPort(true);
        settings.setBuiltInZoomControls(false);
        settings.setDisplayZoomControls(false);
        settings.setSupportZoom(false);
        settings.setMediaPlaybackRequiresUserGesture(false);
        settings.setCacheMode(WebSettings.LOAD_DEFAULT);
        settings.setMixedContentMode(WebSettings.MIXED_CONTENT_COMPATIBILITY_MODE);
        settings.setAllowFileAccess(false);
        settings.setAllowContentAccess(false);
        settings.setGeolocationEnabled(false);
        settings.setJavaScriptCanOpenWindowsAutomatically(false);
        settings.setSupportMultipleWindows(true);

        view.setOverScrollMode(View.OVER_SCROLL_NEVER);
        view.setWebViewClient(new AppClient());
        view.setWebChromeClient(new AppChromeClient());
        view.setDownloadListener(new DownloadListener() {
            @Override
            public void onDownloadStart(String url, String userAgent,
                                        String contentDisposition, String mimeType,
                                        long contentLength) {
                startDownload(url, userAgent, contentDisposition, mimeType);
            }
        });
    }

    /**
     * Android 15+ always draws the app edge to edge. Keep the WebView below
     * the status bar and above the navigation bar or the keyboard.
     */
    private void applyEdgeToEdge(View root) {
        Window window = getWindow();
        window.setBackgroundDrawable(new ColorDrawable(Color.parseColor(CHROME)));

        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.VANILLA_ICE_CREAM) {
            return;
        }

        window.setDecorFitsSystemWindows(false);
        window.setStatusBarColor(Color.TRANSPARENT);
        window.setNavigationBarColor(Color.TRANSPARENT);
        WindowInsetsController controller = window.getInsetsController();
        if (controller != null) {
            int light = WindowInsetsController.APPEARANCE_LIGHT_STATUS_BARS
                    | WindowInsetsController.APPEARANCE_LIGHT_NAVIGATION_BARS;
            // The strip behind the system bars uses the dark brand colour.
            controller.setSystemBarsAppearance(0, light);
        }

        root.setOnApplyWindowInsetsListener(new View.OnApplyWindowInsetsListener() {
            @Override
            public WindowInsets onApplyWindowInsets(View view, WindowInsets insets) {
                Insets bars = insets.getInsets(WindowInsets.Type.systemBars()
                        | WindowInsets.Type.displayCutout());
                int ime = insets.getInsets(WindowInsets.Type.ime()).bottom;
                view.setPadding(0, bars.top, 0, Math.max(bars.bottom, ime));
                return insets;
            }
        });
        root.requestApplyInsets();
    }

    /** Prefer the local Termux server; fall back to the public tunnel. */
    private void chooseServer() {
        new Thread(new Runnable() {
            @Override
            public void run() {
                final boolean local = localServerIsUp();
                runOnUiThread(new Runnable() {
                    @Override
                    public void run() {
                        if (isFinishing() || isDestroyed()) {
                            return;
                        }
                        loadPage(local ? LOCAL_URL : PUBLIC_URL);
                    }
                });
            }
        }, "tubereap-server-probe").start();
    }

    private boolean localServerIsUp() {
        HttpURLConnection connection = null;
        try {
            connection = (HttpURLConnection) new URL(LOCAL_HEALTH_URL).openConnection();
            connection.setConnectTimeout(1500);
            connection.setReadTimeout(1500);
            connection.setUseCaches(false);
            connection.setRequestMethod("GET");
            return connection.getResponseCode() == 200;
        } catch (Exception ignored) {
            return false;
        } finally {
            if (connection != null) {
                connection.disconnect();
            }
        }
    }

    private void loadPage(String url) {
        if (LOCAL_URL.equals(url)) {
            triedLocal = true;
        } else {
            triedPublic = true;
        }
        spinner.setVisibility(View.VISIBLE);
        webView.loadUrl(url);
    }

    private void maybeFallback(String url) {
        if (url != null && url.startsWith(LOCAL_URL) && !triedPublic) {
            loadPage(PUBLIC_URL);
        } else if (url != null && url.startsWith(PUBLIC_URL) && !triedLocal) {
            loadPage(LOCAL_URL);
        } else {
            spinner.setVisibility(View.GONE);
        }
    }

    private boolean isInternal(Uri uri) {
        if (uri == null) {
            return true;
        }
        String scheme = uri.getScheme();
        if (scheme == null) {
            return false;
        }
        if ("about".equals(scheme) || "data".equals(scheme) || "blob".equals(scheme)) {
            return true;
        }
        if (!"http".equals(scheme) && !"https".equals(scheme)) {
            return false;
        }
        String host = uri.getHost();
        if (host == null) {
            return false;
        }
        if ("127.0.0.1".equals(host) || "localhost".equals(host) || "[::1]".equals(host)) {
            return true;
        }
        if ("tubereap.serveousercontent.com".equals(host)) {
            return true;
        }
        return host.endsWith(".trycloudflare.com");
    }

    private void openExternal(Uri uri) {
        if (uri == null) {
            return;
        }
        String scheme = uri.getScheme();
        if (scheme == null) {
            return;
        }
        if (!"http".equals(scheme) && !"https".equals(scheme)
                && !"mailto".equals(scheme) && !"tel".equals(scheme)) {
            return;
        }
        try {
            startActivity(new Intent(Intent.ACTION_VIEW, uri));
        } catch (Exception ignored) {
            // No installed app can handle this link.
        }
    }

    private void startDownload(String url, String userAgent,
                               String contentDisposition, String mimeType) {
        try {
            String fileName = URLUtil.guessFileName(url, contentDisposition, mimeType);
            fileName = fileName.replace('/', '_').replace('\\', '_').replace('\0', '_');
            if (fileName.trim().isEmpty()) {
                fileName = "tubereap-download";
            }

            DownloadManager.Request request = new DownloadManager.Request(Uri.parse(url));
            request.setMimeType(mimeType);
            if (userAgent != null && !userAgent.isEmpty()) {
                request.addRequestHeader("User-Agent", userAgent);
            }
            request.setTitle(fileName);
            request.setDescription("TubeReap");
            request.setNotificationVisibility(
                    DownloadManager.Request.VISIBILITY_VISIBLE_NOTIFY_COMPLETED);
            request.setDestinationInExternalPublicDir(Environment.DIRECTORY_DOWNLOADS, fileName);
            request.setAllowedOverMetered(true);
            request.setAllowedOverRoaming(true);

            DownloadManager manager =
                    (DownloadManager) getSystemService(Context.DOWNLOAD_SERVICE);
            if (manager == null) {
                throw new IllegalStateException("DownloadManager unavailable");
            }
            manager.enqueue(request);
        } catch (Exception first) {
            // Fall back to the system browser if DownloadManager refuses.
            try {
                startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse(url)));
            } catch (Exception second) {
                Toast.makeText(this, "Could not start the download.", Toast.LENGTH_LONG).show();
            }
        }
    }

    private final class AppClient extends WebViewClient {
        @Override
        public boolean shouldOverrideUrlLoading(WebView view, WebResourceRequest request) {
            Uri uri = request.getUrl();
            if (isInternal(uri)) {
                return false;
            }
            openExternal(uri);
            return true;
        }

        @Override
        public void onPageFinished(WebView view, String url) {
            spinner.setVisibility(View.GONE);
        }

        @Override
        public void onReceivedError(WebView view, WebResourceRequest request,
                                    WebResourceError error) {
            if (request.isForMainFrame()) {
                maybeFallback(request.getUrl().toString());
            }
        }

        @Override
        public void onReceivedHttpError(WebView view, WebResourceRequest request,
                                        WebResourceResponse response) {
            if (request.isForMainFrame() && response.getStatusCode() >= 500) {
                maybeFallback(request.getUrl().toString());
            }
        }
    }

    private final class AppChromeClient extends WebChromeClient {
        @Override
        public boolean onCreateWindow(WebView view, boolean isDialog,
                                      boolean isUserGesture, Message resultMsg) {
            // target="_blank" links (for example the original media URL)
            // are not app pages, so open them in the system browser.
            final WebView popup = new WebView(WebAppActivity.this);
            popup.setWebViewClient(new WebViewClient() {
                @Override
                public boolean shouldOverrideUrlLoading(WebView v, WebResourceRequest request) {
                    openExternal(request.getUrl());
                    v.destroy();
                    return true;
                }

                @Override
                public void onPageStarted(WebView v, String url, Bitmap favicon) {
                    if (url != null && (url.startsWith("http://") || url.startsWith("https:")
                            || url.startsWith("mailto:") || url.startsWith("tel:"))) {
                        openExternal(Uri.parse(url));
                        v.stopLoading();
                        v.destroy();
                    }
                }
            });
            WebView.WebViewTransport transport = (WebView.WebViewTransport) resultMsg.obj;
            transport.setWebView(popup);
            resultMsg.sendToTarget();
            return true;
        }
    }

    @Override
    public void onBackPressed() {
        if (webView != null && webView.canGoBack()) {
            webView.goBack();
        } else {
            super.onBackPressed();
        }
    }

    @Override
    protected void onDestroy() {
        if (webView != null) {
            webView.stopLoading();
            webView.destroy();
            webView = null;
        }
        super.onDestroy();
    }
}
