package com.tubereap.app;

/** Live status line shown by Overview, Download and Log (not Settings). */
public interface StatusHost {
    String statusText();

    int statusTone();
}
