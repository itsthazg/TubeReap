package com.tubereap.app;

import android.widget.TextView;

/** Contract between MainActivity and the individual screens. */
public interface Host {
    int OVERVIEW = 0;
    int DOWNLOAD = 1;
    int LOG = 2;
    int SETTINGS = 3;

    Ui ui();

    Theme theme();

    Prefs prefs();

    Lang lang();

    LogStore log();

    String url();

    void setUrl(String value);

    String format();

    void setFormat(String value);

    MediaInfo info();

    String fmtTab();

    void setFmtTab(String tab);

    String urlError();

    void clearUrlError();

    boolean busy();

    boolean busyInfo();

    boolean busyDownload();

    String downloadingFormat();

    boolean justDone();

    String progressText();

    String statusText();

    int statusTone();

    int sentCount();

    int errorCount();

    String serverVersion();

    String serverBase();

    boolean serverOnline();

    /** Footers register their version label so health polls can update it. */
    void registerServerText(TextView view);

    boolean cookieConsent();

    void acceptCookies();

    void pasteClipboard();

    void fetchInfo();

    void download(String spec);

    void goTo(int screen);

    void downloadApk();

    void openLegal(String kind);

    void openOriginal(String url);

    boolean copyOutputPath();

    void settingsChanged();

    void chooseDefaultFormat();

    /** Appends a line to the session log on the UI thread. */
    void note(int kind, String text);
}
