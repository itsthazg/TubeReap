package com.tubereap.app;

/** Only what the Settings screen needs beyond the shared shell. */
public interface SettingsHost extends BaseHost {
    void setFormat(String value);

    void chooseDefaultFormat();
}
