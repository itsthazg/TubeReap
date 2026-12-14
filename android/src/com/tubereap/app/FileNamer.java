package com.tubereap.app;

import android.content.Context;
import android.os.Environment;

import java.io.File;
import java.util.Locale;

/**
 * Builds safe, unique file names for downloads (Single Responsibility:
 * naming rules live here, not in the Activity). Pure string/file logic
 * over a {@link MediaInfo}, independently testable.
 */
public final class FileNamer {
    private final Context context;

    public FileNamer(Context context) {
        this.context = context;
    }

    public File downloadsDirectory() {
        File dir = Environment.getExternalStoragePublicDirectory(
                Environment.DIRECTORY_DOWNLOADS);
        return dir == null ? context.getExternalFilesDir(null) : dir;
    }

    public String mediaFileName(MediaInfo info, String spec) {
        String title = info == null ? "TubeReap" : info.titleOr("TubeReap");
        String quality = qualityLabel(info, spec);
        String ext = extFor(info, spec);
        String base = sanitize(title);
        if (quality.length() > 0) {
            base = base + " - " + sanitize(quality);
        }
        if (base.length() == 0) {
            base = "TubeReap";
        }
        if (base.length() > 96) {
            base = base.substring(0, 96).trim();
        }
        return uniqueFile(base + "." + ext);
    }

    public String extFor(MediaInfo info, String spec) {
        if (spec != null && spec.startsWith("mp3:")) {
            return "mp3";
        }
        return info == null ? "mp4" : info.extForSpec(spec);
    }

    public static String mimeFor(String ext) {
        if ("mp3".equalsIgnoreCase(ext)) {
            return "audio/mpeg";
        }
        if ("m4a".equalsIgnoreCase(ext)) {
            return "audio/mp4";
        }
        if ("webm".equalsIgnoreCase(ext)) {
            return "video/webm";
        }
        if ("opus".equalsIgnoreCase(ext)) {
            return "audio/opus";
        }
        return "video/mp4";
    }

    public String uniqueFile(String fileName) {
        File dir = downloadsDirectory();
        File candidate = new File(dir, fileName);
        if (!candidate.exists()) {
            return fileName;
        }
        int dot = fileName.lastIndexOf('.');
        String base = dot > 0 ? fileName.substring(0, dot) : fileName;
        String ext = dot > 0 ? fileName.substring(dot) : "";
        for (int i = 2; i < 1000; i++) {
            String next = base + " (" + i + ")" + ext;
            if (!new File(dir, next).exists()) {
                return next;
            }
        }
        return base + " (" + System.currentTimeMillis() + ")" + ext;
    }

    private static String qualityLabel(MediaInfo info, String spec) {
        if (spec != null && spec.startsWith("mp3:")) {
            String[] parts = spec.split(":");
            if (parts.length >= 3) {
                return "MP3 " + parts[2] + "kbps";
            }
            return "MP3";
        }
        if (info == null || spec == null) {
            return "";
        }
        for (MediaInfo.Format format : info.formats) {
            if (!format.formatId.equals(spec)) {
                continue;
            }
            if (format.audioOnly) {
                String ext = format.ext == null ? "" : format.ext.toUpperCase(Locale.US);
                return format.tbr == null ? ext
                        : ext + " " + Math.round(format.tbr) + "kbps";
            }
            if (format.height != null) {
                return format.height + "p";
            }
            if (format.resolution != null && format.resolution.length() > 0
                    && !"unknown".equalsIgnoreCase(format.resolution)) {
                return format.resolution;
            }
            return format.formatId;
        }
        return "";
    }

    private static String sanitize(String value) {
        if (value == null) {
            return "";
        }
        String clean = value.replaceAll("[\\\\/:*?\"<>|\\r\\n\\t]", " ")
                .replaceAll("\\s+", " ").trim();
        while (clean.endsWith(".")) {
            clean = clean.substring(0, clean.length() - 1).trim();
        }
        return clean;
    }
}
