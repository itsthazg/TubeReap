package com.tubereap.app;

import android.widget.TextView;

/**
 * Shared shell services every screen may use (Interface Segregation):
 * UI toolkit, preferences, language, session log, navigation, status
 * footer registration and legal dialogs. Screen-specific operations
 * live on the narrower sub-interfaces instead of one fat Host.
 */
public interface BaseHost {
    int OVERVIEW = 0;
    int DOWNLOAD = 1;
    int LOG = 2;
    int SETTINGS = 3;

    Ui ui();

    Prefs prefs();

    Lang lang();

    LogStore log();

    void goTo(int screen);

    /** Persisted settings changed; the shell rebuilds itself. */
    void settingsChanged();

    /** Appends a line to the session log (safe from any thread). */
    void note(int kind, String text);

    String serverVersion();

    /** Footers register their version label so health polls can update it. */
    void registerServerText(TextView view);

    void openLegal(String kind);
}
