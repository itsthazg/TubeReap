package com.tubereap.app;

/**
 * Abstraction over the TubeReap server API (Dependency Inversion).
 * {@link MainActivity} and {@link HealthMonitor} depend on this interface,
 * never on the concrete {@link Server} HTTP client, so the transport can
 * be swapped (or faked in tests) without touching the UI logic.
 */
public interface Api {
    final class ApiException extends Exception {
        public ApiException(String message) {
            super(message);
        }
    }

    final class Health {
        public final String version;
        public final long uptime;

        public Health(String version, long uptime) {
            this.version = version;
            this.uptime = uptime;
        }
    }

    String base();

    /** Picks localhost if reachable, else the public origin. Off-UI thread. */
    boolean selectBase();

    /** Re-checks the current origin, falling back to the other one. */
    boolean refresh();

    Health health() throws ApiException;

    MediaInfo info(String mediaUrl) throws ApiException;

    void probeDownload(String mediaUrl, String format) throws ApiException;

    String downloadUrl(String mediaUrl, String format);
}
