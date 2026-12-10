//! Byte/time formatting and extension detection from `youtube_dl/utils.py`.

/// Port of `format_bytes`: `'%.2f%s'` with 1024-based units.
pub fn format_bytes(bytes: Option<u64>) -> String {
    let Some(bytes) = bytes else {
        return "N/A".to_string();
    };
    const SUFFIX: [&str; 9] = ["B", "KiB", "MiB", "GiB", "TiB", "PiB", "EiB", "ZiB", "YiB"];
    let mut exponent = if bytes == 0 {
        0
    } else {
        let exp = (bytes as f64).log(1024.0) as i32;
        exp.clamp(0, (SUFFIX.len() - 1) as i32) as usize
    };
    if exponent >= SUFFIX.len() {
        exponent = SUFFIX.len() - 1;
    }
    let divisor = 1024u64.pow(exponent as u32) as f64;
    let converted = bytes as f64 / divisor;
    format!("{converted:.2}{}", SUFFIX[exponent])
}

/// Port of `formatSeconds`.
pub fn format_seconds(secs: i64) -> String {
    if secs > 3600 {
        format!("{}:{:02}:{:02}", secs / 3600, (secs % 3600) / 60, secs % 60)
    } else if secs > 60 {
        format!("{}:{:02}", secs / 60, secs % 60)
    } else {
        format!("{secs}")
    }
}

/// Known media extensions from `utils.MEDIA_EXTENSIONS` (video, audio and
/// manifests only).
const KNOWN_EXTENSIONS: &[&str] = &[
    "avi", "flv", "mkv", "mov", "mp4", "webm", "3g2", "3gp", "f4v", "mk3d", "divx", "mpg", "ogv",
    "m4v", "wmv", "aiff", "alac", "flac", "m4a", "mka", "mp3", "ogg", "opus", "wav", "aac", "ape",
    "asf", "f4a", "f4b", "m4b", "m4p", "m4r", "oga", "ogx", "spx", "vorbis", "wma", "weba", "f4f",
    "f4m", "m3u8", "smil", "mpd",
];

/// Port of `determine_ext`.
pub fn determine_ext(url: &str, default_ext: &str) -> String {
    if url.is_empty() || !url.contains('.') {
        return default_ext.to_string();
    }
    let before_query = match url.split_once('?') {
        Some((head, _)) => head,
        None => url,
    };
    let guess = match before_query.rsplit_once('.') {
        Some((_, tail)) => tail,
        None => before_query,
    };
    if !guess.is_empty() && guess.chars().all(|c| c.is_ascii_alphanumeric()) {
        return guess.to_string();
    }
    let trimmed = guess.trim_end_matches('/');
    if KNOWN_EXTENSIONS.contains(&trimmed) {
        return trimmed.to_string();
    }
    default_ext.to_string()
}

/// Port of `mimetype2ext` (the subset needed by the HTML5 media parser).
pub fn mimetype2ext(mimetype: &str) -> String {
    match mimetype {
        "audio/mp4" => return "m4a".to_string(),
        "audio/mpeg" => return "mp3".to_string(),
        _ => {}
    }
    let subtype = mimetype.rsplit('/').next().unwrap_or(mimetype);
    let subtype = subtype
        .split(';')
        .next()
        .unwrap_or(subtype)
        .trim()
        .to_lowercase();
    let mapped = match subtype.as_str() {
        "3gpp" => "3gp",
        "smptett+xml" => "tt",
        "ttaf+xml" => "dfxp",
        "ttml+xml" => "ttml",
        "x-flv" => "flv",
        "x-mp4-fragmented" => "mp4",
        "x-ms-sami" => "sami",
        "x-ms-wmv" => "wmv",
        "mpegurl" | "x-mpegurl" | "vnd.apple.mpegurl" => "m3u8",
        "dash+xml" => "mpd",
        "f4m+xml" | "hds+xml" => "f4m",
        "vnd.ms-sstr+xml" => "ism",
        "quicktime" => "mov",
        "mp2t" => "ts",
        "x-wav" => "wav",
        other => other,
    };
    mapped.to_string()
}

/// Port of `determine_protocol` for the fields the MVP models.
pub fn determine_protocol(url: &str) -> String {
    if url.starts_with("rtmp") {
        return "rtmp".to_string();
    }
    if url.starts_with("mms") {
        return "mms".to_string();
    }
    if url.starts_with("rtsp") {
        return "rtsp".to_string();
    }
    let ext = determine_ext(url, "unknown_video");
    if ext == "m3u8" {
        return "m3u8".to_string();
    }
    if ext == "f4m" {
        return "f4m".to_string();
    }
    match url::Url::parse(url) {
        Ok(parsed) => parsed.scheme().to_string(),
        Err(_) => String::new(),
    }
}

#[cfg(test)]
mod tests {
    use super::*;

    #[test]
    fn formats_bytes_like_python() {
        assert_eq!(format_bytes(None), "N/A");
        assert_eq!(format_bytes(Some(0)), "0.00B");
        assert_eq!(format_bytes(Some(1024)), "1.00KiB");
        assert_eq!(format_bytes(Some(102400)), "100.00KiB");
        assert_eq!(format_bytes(Some(1500000)), "1.43MiB");
    }

    #[test]
    fn formats_seconds_like_python() {
        assert_eq!(format_seconds(0), "0");
        assert_eq!(format_seconds(60), "60");
        assert_eq!(format_seconds(61), "1:01");
        assert_eq!(format_seconds(3600), "60:00");
        assert_eq!(format_seconds(3601), "1:00:01");
    }

    #[test]
    fn detects_extensions() {
        assert_eq!(determine_ext("http://x/a.mp4", "unknown_video"), "mp4");
        assert_eq!(determine_ext("http://x/a.mp4?x=1", "unknown_video"), "mp4");
        assert_eq!(determine_ext("http://x/a.mp4/", "unknown_video"), "mp4");
        assert_eq!(
            determine_ext("http://x/a", "unknown_video"),
            "unknown_video"
        );
        assert_eq!(
            determine_ext("http://x/a.", "unknown_video"),
            "unknown_video"
        );
    }
}
