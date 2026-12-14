package com.tubereap.app;

/** Only what the Overview screen needs: status plus the two counters. */
public interface OverviewHost extends BaseHost, StatusHost {
    int sentCount();

    int errorCount();
}
