package com.tubereap.app;

/** Contract between MainActivity and the individual screens. */
public interface Host {
    int OVERVIEW = 0;
    int DOWNLOAD = 1;
    int LOG = 2;
    int SETTINGS = 3;

    Ui ui();

    Theme theme();

    Prefs prefs();

    LogStore log();

    String outputPath();

    String url();

    void setUrl(String value);

    String format();

    void setFormat(String value);

    boolean busy();

    String statusText();

    int statusTone();

    void pasteClipboard();

    void listFormats();

    void download();

    void goTo(int screen);

    boolean copyPathToClipboard();

    /** Persisted settings changed; the shell rebuilds itself. */
    void settingsChanged();
}
