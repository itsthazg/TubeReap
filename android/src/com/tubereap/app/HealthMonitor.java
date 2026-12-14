package com.tubereap.app;

import android.os.Handler;

/**
 * Polls the TubeReap server health every 30s through the {@link Api}
 * abstraction and reports back via {@link Listener}. Extracted from
 * MainActivity, which now only reacts to health changes (Single
 * Responsibility + Dependency Inversion).
 */
public final class HealthMonitor {
    public interface Listener {
        void onHealth(boolean online, String version);
    }

    private static final long INTERVAL_MS = 30000;

    private final Handler handler;
    private final Api api;
    private final Listener listener;
    private boolean stopped;
    private boolean inFlight;

    private final Runnable loop = new Runnable() {
        @Override
        public void run() {
            refresh();
            if (!stopped) {
                handler.postDelayed(this, INTERVAL_MS);
            }
        }
    };

    public HealthMonitor(Handler handler, Api api, Listener listener) {
        this.handler = handler;
        this.api = api;
        this.listener = listener;
    }

    public void start() {
        handler.post(loop);
    }

    public void shutdown() {
        stopped = true;
        handler.removeCallbacks(loop);
    }

    private void refresh() {
        if (stopped || inFlight) {
            return;
        }
        inFlight = true;
        new Thread(new Runnable() {
            @Override
            public void run() {
                boolean online = api.selectBase();
                String version = null;
                if (online) {
                    try {
                        version = api.health().version;
                    } catch (Exception ignored) {
                        online = false;
                    }
                }
                final boolean up = online;
                final String value = version;
                handler.post(new Runnable() {
                    @Override
                    public void run() {
                        inFlight = false;
                        if (!stopped) {
                            listener.onHealth(up, value);
                        }
                    }
                });
            }
        }, "tubereap-health").start();
    }
}
