package com.tubereap.app;

import org.json.JSONArray;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;

/** Parsed /api/info response plus the Y2Mate-style Audio/Video/Other split. */
public final class MediaInfo {
    public static final class Format {
        public final String formatId;
        public final String ext;
        public final String resolution;
        public final String note;
        public final Long height;
        public final Double tbr;
        public final Long filesize;
        public final boolean audioOnly;
        public final String protocol;

        Format(JSONObject json) {
            formatId = json.optString("format_id", "");
            ext = json.optString("ext", "unknown");
            resolution = json.optString("resolution", "");
            note = json.optString("note", "");
            height = longOrNull(json, "height");
            tbr = doubleOrNull(json, "tbr");
            filesize = longOrNull(json, "filesize");
            audioOnly = json.optBoolean("audio_only", false);
            protocol = json.isNull("protocol") ? null : json.optString("protocol", null);
        }
    }

    /** One row in the download table. */
    public static final class Row {
        public final String key;
        public final String label;
        public final String spec;

        Row(String key, String label, String spec) {
            this.key = key;
            this.label = label;
            this.spec = spec;
        }
    }

    public final String id;
    public final String title;
    public final String uploader;
    public final Long duration;
    public final String thumbnail;
    public final String webpageUrl;
    public final String extractor;
    public final String best;
    public final List<Format> formats;

    private MediaInfo(JSONObject json) {
        id = json.optString("id", "");
        title = json.optString("title", "");
        uploader = nullIfBlank(json.optString("uploader", ""));
        duration = longOrNull(json, "duration");
        thumbnail = nullIfBlank(json.optString("thumbnail", ""));
        webpageUrl = nullIfBlank(json.optString("webpage_url", ""));
        extractor = nullIfBlank(json.optString("extractor", ""));
        String bestValue = json.optString("best", "");
        best = bestValue.length() == 0 ? "best" : bestValue;
        List<Format> parsed = new ArrayList<Format>();
        JSONArray array = json.optJSONArray("formats");
        if (array != null) {
            for (int i = 0; i < array.length(); i++) {
                JSONObject item = array.optJSONObject(i);
                if (item != null) {
                    parsed.add(new Format(item));
                }
            }
        }
        formats = Collections.unmodifiableList(parsed);
    }

    public static MediaInfo parse(JSONObject json) {
        return new MediaInfo(json);
    }

    public List<Row> videoRows() {
        List<Format> rows = new ArrayList<Format>();
        for (Format format : formats) {
            if (!format.audioOnly && "mp4".equalsIgnoreCase(format.ext)) {
                rows.add(format);
            }
        }
        Collections.sort(rows, new Comparator<Format>() {
            @Override
            public int compare(Format a, Format b) {
                int byHeight = Long.compare(value(b.height), value(a.height));
                if (byHeight != 0) {
                    return byHeight;
                }
                return Long.compare(value(b.filesize), value(a.filesize));
            }
        });
        List<Row> result = new ArrayList<Row>();
        for (Format format : rows) {
            result.add(new Row(format.formatId, label(format), format.formatId));
        }
        return result;
    }

    public List<Row> audioRows() {
        Format source = null;
        double score = Double.NEGATIVE_INFINITY;
        for (Format format : formats) {
            if (!format.audioOnly) {
                continue;
            }
            double extScore = "mp3".equalsIgnoreCase(format.ext) ? 3
                    : "m4a".equalsIgnoreCase(format.ext) ? 2 : 1;
            double candidate = extScore * 1e12
                    + (format.tbr == null ? 0 : format.tbr) * 1e6
                    + (format.filesize == null ? 0 : format.filesize);
            if (candidate > score) {
                score = candidate;
                source = format;
            }
        }
        List<Row> result = new ArrayList<Row>();
        if (source == null) {
            return result;
        }
        if ("mp3".equalsIgnoreCase(source.ext)) {
            String label = source.tbr == null
                    ? "MP3"
                    : "MP3 - " + Math.round(source.tbr) + "kbps";
            result.add(new Row(source.formatId, label, source.formatId));
            return result;
        }
        int[] bitrates = {320, 256, 192, 128, 64};
        for (int bitrate : bitrates) {
            result.add(new Row("mp3-" + bitrate,
                    "MP3 - " + bitrate + "kbps",
                    "mp3:" + source.formatId + ":" + bitrate));
        }
        return result;
    }

    public List<Row> otherRows() {
        List<Row> result = new ArrayList<Row>();
        for (Format format : formats) {
            boolean include = format.audioOnly
                    ? !"mp3".equalsIgnoreCase(format.ext)
                    : !"mp4".equalsIgnoreCase(format.ext);
            if (include) {
                result.add(new Row(format.formatId, label(format), format.formatId));
            }
        }
        return result;
    }

    public String extForSpec(String spec) {
        if (spec == null || spec.length() == 0) {
            return bestExt();
        }
        if (spec.startsWith("mp3:")) {
            return "mp3";
        }
        for (Format format : formats) {
            if (format.formatId.equals(spec)) {
                return format.ext == null || format.ext.length() == 0 ? "mp4" : format.ext;
            }
        }
        return bestExt();
    }

    public String bestExt() {
        for (Format format : formats) {
            if (format.formatId.equals(best)) {
                return format.ext == null || format.ext.length() == 0 ? "mp4" : format.ext;
            }
        }
        for (Format format : formats) {
            if (!format.audioOnly && "mp4".equalsIgnoreCase(format.ext)) {
                return "mp4";
            }
        }
        return "mp4";
    }

    public String titleOr(String fallback) {
        return title == null || title.length() == 0 ? fallback : title;
    }

    public String durationLabel() {
        if (duration == null || duration < 0) {
            return "";
        }
        long total = duration;
        long hours = total / 3600;
        long minutes = (total % 3600) / 60;
        long seconds = total % 60;
        if (hours > 0) {
            return String.format(Locale.US, "%d:%02d:%02d", hours, minutes, seconds);
        }
        return String.format(Locale.US, "%d:%02d", minutes, seconds);
    }

    public static String label(Format format) {
        String ext = format.ext == null ? "unknown" : format.ext;
        if (format.audioOnly) {
            if (format.tbr != null) {
                return ext.toUpperCase(Locale.US) + " - " + Math.round(format.tbr) + "kbps";
            }
            if (format.note != null && format.note.length() > 0) {
                return format.note;
            }
            return ext.toUpperCase(Locale.US);
        }
        if (format.height != null) {
            return format.height + "p (." + ext + ")";
        }
        if (format.resolution != null && format.resolution.length() > 0
                && !"unknown".equalsIgnoreCase(format.resolution)) {
            return format.resolution + " (." + ext + ")";
        }
        if (format.note != null && format.note.length() > 0) {
            return format.note + " (." + ext + ")";
        }
        return ext.toUpperCase(Locale.US) + " (." + ext + ")";
    }

    private static long value(Long value) {
        return value == null ? 0 : value;
    }

    private static Long longOrNull(JSONObject json, String key) {
        if (!json.has(key) || json.isNull(key)) {
            return null;
        }
        return json.optLong(key);
    }

    private static Double doubleOrNull(JSONObject json, String key) {
        if (!json.has(key) || json.isNull(key)) {
            return null;
        }
        return json.optDouble(key);
    }

    private static String nullIfBlank(String value) {
        return value == null || value.length() == 0 ? null : value;
    }
}
