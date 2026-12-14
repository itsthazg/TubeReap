package com.tubereap.app;

/**
 * Aggregate contract implemented by {@link MainActivity}. Each screen
 * depends only on its own slice (OverviewHost / DownloadHost / LogHost /
 * SettingsHost) instead of this whole interface — Interface Segregation.
 */
public interface Host extends OverviewHost, DownloadHost, LogHost, SettingsHost {
}
