package com.tubereap.app;

/** Only what the Download screen needs to fetch info and start downloads. */
public interface DownloadHost extends BaseHost, StatusHost {
    String url();

    void setUrl(String value);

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

    void pasteClipboard();

    void fetchInfo();

    void download(String spec);
}
