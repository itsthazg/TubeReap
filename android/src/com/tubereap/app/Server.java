package com.tubereap.app;

import android.net.Uri;

import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;

/**
 * Client for the TubeReap Rust server.
 *
 * <p>The APK is a native front end, not a WebView. It talks to the same
 * JSON API the web app uses: localhost when the Termux server runs on this
 * phone, otherwise the public tunnel. Extraction and remuxing still happen
 * on the server because YouTube needs yt-dlp/ffmpeg.</p>
 */
public final class Server {
    public static final String LOCAL = "http://127.0.0.1:8080";
    public static final String PUBLIC = "https://tubereap.serveousercontent.com";
    private static final String USER_AGENT = "TubeReap-Android/0.0.1A (ALPHA)";

    public static final class ApiException extends Exception {
        public ApiException(String message) {
            super(message);
        }
    }

    public static final class Health {
        public final String version;
        public final long uptime;

        Health(String version, long uptime) {
            this.version = version;
            this.uptime = uptime;
        }
    }

    private volatile String base = PUBLIC;

    public String base() {
        return base;
    }

    public boolean online() {
        return healthAt(base) != null;
    }

    /**
     * Chooses localhost when the Termux server is reachable, otherwise the
     * public Serveo origin. Safe to call off the UI thread.
     */
    public boolean selectBase() {
        if (healthAt(LOCAL) != null) {
            base = LOCAL;
            return true;
        }
        base = PUBLIC;
        return healthAt(PUBLIC) != null;
    }

    /**
     * Re-checks the current server and falls back to the other origin if it
     * went away (or came back). Returns true when either server is healthy.
     */
    public boolean refresh() {
        if (healthAt(base) != null) {
            return true;
        }
        String other = LOCAL.equals(base) ? PUBLIC : LOCAL;
        if (healthAt(other) != null) {
            base = other;
            return true;
        }
        return false;
    }

    public Health health() throws ApiException {
        Health health = healthAt(base);
        if (health == null) {
            throw new ApiException("Server offline");
        }
        return health;
    }

    public MediaInfo info(String mediaUrl) throws ApiException {
        HttpURLConnection connection = null;
        try {
            connection = open(base + "/api/info", "POST", 15000, 240000);
            connection.setRequestProperty("Content-Type", "application/json; charset=utf-8");
            connection.setRequestProperty("Accept", "application/json");
            connection.setDoOutput(true);
            byte[] body = new JSONObject().put("url", mediaUrl).toString()
                    .getBytes(StandardCharsets.UTF_8);
            connection.setFixedLengthStreamingMode(body.length);
            try (OutputStream output = connection.getOutputStream()) {
                output.write(body);
            }
            int code = connection.getResponseCode();
            if (code < 200 || code >= 300) {
                throw new ApiException(error(connection, code));
            }
            String text = read(connection.getInputStream());
            try {
                return MediaInfo.parse(new JSONObject(text));
            } catch (Exception error) {
                throw new ApiException("Phản hồi không hợp lệ từ server.");
            }
        } catch (ApiException error) {
            throw error;
        } catch (Exception error) {
            throw new ApiException(message(error));
        } finally {
            if (connection != null) {
                connection.disconnect();
            }
        }
    }

    /**
     * Opens the selected format with probe=1. The server resolves the media
     * and replies with JSON on failure, so a broken link never becomes an
     * empty or error file in Downloads.
     */
    public void probeDownload(String mediaUrl, String format) throws ApiException {
        HttpURLConnection connection = null;
        try {
            connection = open(downloadUrl(mediaUrl, format) + "&probe=1",
                    "GET", 15000, 180000);
            connection.setRequestProperty("Accept", "application/json");
            int code = connection.getResponseCode();
            if (code < 200 || code >= 300) {
                throw new ApiException(error(connection, code));
            }
        } catch (ApiException error) {
            throw error;
        } catch (Exception error) {
            throw new ApiException(message(error));
        } finally {
            if (connection != null) {
                connection.disconnect();
            }
        }
    }

    public String downloadUrl(String mediaUrl, String format) {
        return base + "/api/download?url=" + Uri.encode(mediaUrl)
                + "&format=" + Uri.encode(format == null ? "best" : format);
    }

    public String apkUrl() {
        return base + "/apk?v=5";
    }

    private Health healthAt(String origin) {
        HttpURLConnection connection = null;
        try {
            int timeout = LOCAL.equals(origin) ? 1500 : 4000;
            connection = open(origin + "/api/health", "GET", timeout, timeout);
            connection.setRequestProperty("Accept", "application/json");
            if (connection.getResponseCode() != 200) {
                return null;
            }
            JSONObject json = new JSONObject(read(connection.getInputStream()));
            return new Health(json.optString("version", ""),
                    json.optLong("uptime_secs", 0));
        } catch (Exception ignored) {
            return null;
        } finally {
            if (connection != null) {
                connection.disconnect();
            }
        }
    }

    private static HttpURLConnection open(String url, String method,
                                          int connectTimeout, int readTimeout)
            throws Exception {
        HttpURLConnection connection = (HttpURLConnection) new URL(url).openConnection();
        connection.setRequestMethod(method);
        connection.setConnectTimeout(connectTimeout);
        connection.setReadTimeout(readTimeout);
        connection.setInstanceFollowRedirects(true);
        connection.setUseCaches(false);
        connection.setRequestProperty("User-Agent", USER_AGENT);
        return connection;
    }

    private static String error(HttpURLConnection connection, int code) {
        String body = "";
        try {
            InputStream stream = connection.getErrorStream();
            if (stream != null) {
                body = read(stream).trim();
            }
        } catch (Exception ignored) {
            // Fall through to the generic message.
        }
        if (body.length() > 0) {
            try {
                String detail = new JSONObject(body).optString("error", "");
                if (detail.length() > 0) {
                    return detail;
                }
            } catch (Exception ignored) {
                // The response was not JSON.
            }
            if (body.length() > 300) {
                body = body.substring(0, 300);
            }
            return body;
        }
        return "HTTP " + code;
    }

    private static String read(InputStream input) throws Exception {
        try (InputStream stream = input) {
            ByteArrayOutputStream output = new ByteArrayOutputStream();
            byte[] buffer = new byte[8192];
            int count;
            while ((count = stream.read(buffer)) != -1) {
                output.write(buffer, 0, count);
            }
            return output.toString(StandardCharsets.UTF_8.name());
        }
    }

    private static String message(Exception error) {
        String value = error.getMessage();
        return value == null || value.length() == 0
                ? error.getClass().getSimpleName()
                : value;
    }
}
