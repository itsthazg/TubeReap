package com.tubereap.app;

import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;
import java.util.Locale;

/**
 * In-memory session log. The UI reads it; the download code only appends.
 */
public final class LogStore {
    public static final int INFO = 0;
    public static final int OK = 1;
    public static final int WARN = 2;

    private static final int MAX_ENTRIES = 500;

    public static final class Entry {
        public final String time;
        public final int kind;
        public final String text;

        Entry(String time, int kind, String text) {
            this.time = time;
            this.kind = kind;
            this.text = text;
        }
    }

    public interface Listener {
        void onLogChanged();
    }

    private final List<Entry> entries = new ArrayList<Entry>();
    private final List<Listener> listeners = new ArrayList<Listener>();
    private final SimpleDateFormat clock =
            new SimpleDateFormat("HH:mm:ss", Locale.getDefault());

    private String lastUrl;
    private int sent;
    private int failed;

    public List<Entry> entries() {
        return entries;
    }

    public void markSent() {
        sent++;
    }

    public void markFailed() {
        failed++;
    }

    public int sentCount() {
        return sent;
    }

    public int failedCount() {
        return failed;
    }

    public int size() {
        return entries.size();
    }

    public int okCount() {
        return count(OK);
    }

    public int warnCount() {
        return count(WARN);
    }

    public int count(int kind) {
        int total = 0;
        for (int i = 0; i < entries.size(); i++) {
            if (entries.get(i).kind == kind) {
                total++;
            }
        }
        return total;
    }

    public void add(int kind, String text) {
        if (text == null) {
            return;
        }
        entries.add(new Entry(clock.format(new Date()), kind, text));
        while (entries.size() > MAX_ENTRIES) {
            entries.remove(0);
        }
        notifyChanged();
    }

    public void add(String text) {
        add(INFO, text);
    }

    public void clear() {
        entries.clear();
        lastUrl = null;
        notifyChanged();
    }

    public String lastUrl() {
        return lastUrl;
    }

    public void rememberUrl(String url) {
        lastUrl = url;
    }

    public void addListener(Listener listener) {
        if (listener != null && !listeners.contains(listener)) {
            listeners.add(listener);
        }
    }

    public void removeListener(Listener listener) {
        listeners.remove(listener);
    }

    private void notifyChanged() {
        for (int i = listeners.size() - 1; i >= 0; i--) {
            listeners.get(i).onLogChanged();
        }
    }
}
