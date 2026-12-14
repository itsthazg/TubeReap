package com.tubereap.app;

/** Only what the Log screen needs beyond the shared shell. */
public interface LogHost extends BaseHost, StatusHost {
    boolean copyOutputPath();

    void openOriginal(String url);
}
