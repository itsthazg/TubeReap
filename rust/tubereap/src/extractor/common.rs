//! Shared extractor helpers from `youtube_dl/extractor/common.py`.
//!
//! The regexes keep the Python patterns where the Rust `regex` crate can
//! express them. Lookarounds and backreferences are rewritten into explicit
//! parsing steps; each deviation is noted next to the helper.

use crate::error::{Error, Result};
use crate::http::{HttpClient, HttpResponse};
use crate::model::{Format, Thumbnail, VideoInfo};
use crate::util::bytes::{determine_ext, mimetype2ext};
use crate::util::text::{
    clean_html, extract_attribute, search_regex, search_regex_opt, unescape_html,
};
use crate::util::url::{url_basename, urljoin};
use regex::Regex;
use std::sync::OnceLock;

/// Result of running an extractor: either a video or a URL to re-dispatch.
#[derive(Debug, Clone)]
pub enum Extraction {
    Video(Box<VideoInfo>),
    Redirect(String),
}

/// Common behavior every extractor implements.
pub trait InfoExtractor {
    /// Key used in `--dump-json` (`extractor_key`).
    fn key(&self) -> &'static str;
    /// URL recognition, equivalent to `suitable()`.
    fn suitable(&self, url: &str) -> bool;
    /// Extract metadata.
    fn extract(&self, http: &HttpClient, url: &str) -> Result<Extraction>;
}

fn static_regex(cell: &'static OnceLock<Option<Regex>>, pattern: &str) -> Option<&'static Regex> {
    cell.get_or_init(|| Regex::new(pattern).ok()).as_ref()
}

/// Fetch a page with the extractor headers.
pub fn download_webpage(
    http: &HttpClient,
    url: &str,
    referer: Option<&str>,
) -> Result<HttpResponse> {
    let mut headers: Vec<(&str, &str)> = vec![("Accept-Encoding", "identity")];
    if let Some(referer) = referer {
        headers.push(("Referer", referer));
    }
    let response = http.get(url, &headers)?;
    if response.status >= 400 {
        return Err(Error::Http(format!(
            "HTTP Error {}: {}",
            response.status, url
        )));
    }
    Ok(response)
}

fn og_regexes(prop: &str) -> Vec<String> {
    let escaped = regex::escape(prop);
    let content = r#"content=(?:"([^"]+?)"|'([^']+?)'|(\s*[^\s"'=<>`]+?))"#;
    let property = format!(
        r#"(?:name|property)=(?:'og[:|-]{escaped}'|"og[:|-]{escaped}"|\s*og[:|-]{escaped}\b)"#
    );
    vec![
        format!(r"(?s)<meta[^>]+?{property}[^>]+?{content}"),
        format!(r"(?s)<meta[^>]+?{content}[^>]+?{property}"),
    ]
}

/// Port of `_og_search_property`.
pub fn og_search_property(html: &str, props: &[&str]) -> Option<String> {
    for prop in props {
        for pattern in og_regexes(prop) {
            if let Some(value) = search_regex_opt(&pattern, html) {
                return Some(unescape_html(&value));
            }
        }
    }
    None
}

pub fn og_search_title(html: &str) -> Option<String> {
    og_search_property(html, &["title"])
}

pub fn og_search_description(html: &str) -> Option<String> {
    og_search_property(html, &["description"])
}

pub fn og_search_thumbnail(html: &str) -> Option<String> {
    og_search_property(html, &["image"])
}

/// Port of `_html_search_meta` (single property, cleaned).
pub fn html_search_meta(html: &str, name: &str) -> Option<String> {
    let escaped = regex::escape(name);
    let pattern = format!(
        r#"(?is)<meta[^>]+?(?:itemprop|name|property|id|http-equiv)=["']?{escaped}["']?[^>]+?content=(?:"([^"]*)"|'([^']*)')"#
    );
    let re = Regex::new(&pattern).ok()?;
    let caps = re.captures(html)?;
    let value = caps.get(1).or_else(|| caps.get(2))?.as_str();
    Some(clean_html(value))
}

/// Title fallback used by GenericIE: OpenGraph title, then `<title>`.
pub fn page_title(html: &str, default: &str) -> String {
    if let Some(title) = og_search_title(html) {
        return title;
    }
    if let Some(title) = search_regex_opt(r"(?s)<title>(.*?)</title>", html) {
        let cleaned = clean_html(&title);
        if !cleaned.is_empty() {
            return cleaned;
        }
    }
    default.to_string()
}

/// One `<video>`/`<audio>` element found by the HTML5 parser.
#[derive(Debug, Clone, Default)]
pub struct Html5Entry {
    pub formats: Vec<Format>,
    pub thumbnail: Option<String>,
}

fn absolute_url(base: &str, item: &str) -> Option<String> {
    if item.trim().is_empty() {
        return None;
    }
    urljoin(Some(base), Some(item.trim()))
}

fn content_type_ext(content_type: &str) -> Option<String> {
    let mime = content_type.split(';').next()?.trim();
    if mime.is_empty() {
        return None;
    }
    Some(mimetype2ext(mime))
}

fn parse_resolution(label: &str) -> (Option<u64>, Option<u64>) {
    static RE_X: OnceLock<Option<Regex>> = OnceLock::new();
    static RE_P: OnceLock<Option<Regex>> = OnceLock::new();
    if let Some(re) = static_regex(&RE_X, r"(?i)(\d+)\s*[xх]\s*(\d+)") {
        if let Some(caps) = re.captures(label) {
            let width = caps.get(1).and_then(|m| m.as_str().parse().ok());
            let height = caps.get(2).and_then(|m| m.as_str().parse().ok());
            return (width, height);
        }
    }
    if let Some(re) = static_regex(&RE_P, r"(?i)(\d+)\s*p\b") {
        if let Some(caps) = re.captures(label) {
            return (None, caps.get(1).and_then(|m| m.as_str().parse().ok()));
        }
    }
    (None, None)
}

fn parse_bitrate(label: &str) -> Option<f64> {
    static RE: OnceLock<Option<Regex>> = OnceLock::new();
    let re = static_regex(&RE, r"(?i)(\d+(?:\.\d+)?)\s*k")?;
    let caps = re.captures(label)?;
    caps.get(1)?.as_str().parse().ok()
}

fn media_formats(
    base_url: &str,
    src: &str,
    media_type: &str,
    type_info: Option<&str>,
) -> Vec<Format> {
    let Some(full_url) = absolute_url(base_url, src) else {
        return Vec::new();
    };
    let ext = type_info
        .and_then(content_type_ext)
        .unwrap_or_else(|| determine_ext(&full_url, "unknown_video"));
    vec![Format {
        url: full_url,
        ext: Some(ext),
        vcodec: if media_type == "audio" {
            Some("none".to_string())
        } else {
            None
        },
        ..Format::default()
    }]
}

/// Port of `_parse_html5_media_entries` for `<video>` and `<audio>`.
/// Tracks/subtitles, HLS and DASH manifests are out of scope; manifest URLs
/// are kept as plain formats and will be rejected by the downloader with a
/// clear error.
pub fn parse_html5_media_entries(base_url: &str, html: &str, _video_id: &str) -> Vec<Html5Entry> {
    static SELF: OnceLock<Option<Regex>> = OnceLock::new();
    static VIDEO: OnceLock<Option<Regex>> = OnceLock::new();
    static AUDIO: OnceLock<Option<Regex>> = OnceLock::new();
    static SOURCE: OnceLock<Option<Regex>> = OnceLock::new();

    let mut blocks: Vec<(String, String, String)> = Vec::new();

    if let Some(re) = static_regex(&SELF, r"(?s)(<(?:video|audio)(?:\s+[^>]*)?/>)") {
        for caps in re.captures_iter(html) {
            if let Some(tag) = caps.get(1) {
                let media_type = if tag.as_str().to_ascii_lowercase().contains("audio") {
                    "audio"
                } else {
                    "video"
                };
                blocks.push((
                    tag.as_str().to_string(),
                    media_type.to_string(),
                    String::new(),
                ));
            }
        }
    }
    for (cell, tag_name, media_type) in [(&VIDEO, "video", "video"), (&AUDIO, "audio", "audio")] {
        let pattern = format!(r"(?s)(<{tag_name}(?:\s+[^>]*)?>)(.*?)</{tag_name}>");
        if let Some(re) = static_regex(cell, &pattern) {
            for caps in re.captures_iter(html) {
                let tag = caps.get(1).map(|m| m.as_str()).unwrap_or("");
                let content = caps.get(2).map(|m| m.as_str()).unwrap_or("");
                blocks.push((tag.to_string(), media_type.to_string(), content.to_string()));
            }
        }
    }

    let mut entries = Vec::new();
    for (tag, media_type, content) in blocks {
        let mut entry = Html5Entry::default();
        if let Some(src) = extract_attribute(&tag, "src") {
            let type_info = extract_attribute(&tag, "type");
            entry.formats.extend(media_formats(
                base_url,
                &src,
                &media_type,
                type_info.as_deref(),
            ));
        }
        entry.thumbnail =
            extract_attribute(&tag, "poster").and_then(|poster| absolute_url(base_url, &poster));

        if !content.is_empty() {
            if let Some(re) = static_regex(&SOURCE, r"(?s)<source[^>]+>") {
                for source in re.find_iter(&content) {
                    let source_tag = source.as_str();
                    let src = extract_attribute(source_tag, "src")
                        .or_else(|| extract_attribute(source_tag, "data-video-src"))
                        .or_else(|| extract_attribute(source_tag, "data-src"));
                    let Some(src) = src else { continue };
                    let type_info = extract_attribute(source_tag, "type");
                    let mut formats =
                        media_formats(base_url, &src, &media_type, type_info.as_deref());
                    if let Some(format) = formats.first_mut() {
                        let labels: Vec<String> = ["label", "title"]
                            .iter()
                            .filter_map(|label| extract_attribute(source_tag, label))
                            .collect();
                        let mut width = extract_attribute(source_tag, "width")
                            .and_then(|v| v.parse::<u64>().ok());
                        let mut height = extract_attribute(source_tag, "height")
                            .and_then(|v| v.parse::<u64>().ok())
                            .or_else(|| {
                                extract_attribute(source_tag, "res")
                                    .and_then(|v| v.parse::<u64>().ok())
                            });
                        if width.is_none() || height.is_none() {
                            for label in &labels {
                                let (w, h) = parse_resolution(label);
                                width = width.or(w);
                                height = height.or(h);
                            }
                        }
                        let tbr = labels.iter().find_map(|label| parse_bitrate(label));
                        format.width = width;
                        format.height = height;
                        format.tbr = tbr;
                        format.format_id = extract_attribute(source_tag, "label")
                            .or_else(|| extract_attribute(source_tag, "title"));
                    }
                    entry.formats.extend(formats);
                }
            }
        }
        entries.push(entry);
    }
    entries
}

/// Compare an optional numeric field the way Python's `_sort_formats` does:
/// missing values sort as -1.
fn preference_cmp(a: Option<f64>, b: Option<f64>) -> std::cmp::Ordering {
    a.unwrap_or(-1.0)
        .partial_cmp(&b.unwrap_or(-1.0))
        .unwrap_or(std::cmp::Ordering::Equal)
}

/// Sort formats using an explicit field preference, like
/// `_sort_formats(formats, field_preference=...)`.
pub fn sort_formats_by_preference(formats: &mut [Format], preference: &[&str]) {
    formats.sort_by(|a, b| {
        for field in preference {
            let ordering = match *field {
                "preference" => preference_cmp(a.preference, b.preference),
                "height" => preference_cmp(a.height.map(|v| v as f64), b.height.map(|v| v as f64)),
                "width" => preference_cmp(a.width.map(|v| v as f64), b.width.map(|v| v as f64)),
                "fps" => preference_cmp(a.fps, b.fps),
                "tbr" => preference_cmp(a.tbr, b.tbr),
                "format_id" => {
                    let left = a.format_id.clone().unwrap_or_default();
                    let right = b.format_id.clone().unwrap_or_default();
                    left.cmp(&right)
                }
                _ => std::cmp::Ordering::Equal,
            };
            if ordering != std::cmp::Ordering::Equal {
                return ordering;
            }
        }
        std::cmp::Ordering::Equal
    });
}

/// Default sort used by the MVP extractors (preference, tbr, height, width,
/// fps, format_id). Video/audio preference bonuses from the Python key are
/// not modelled; extractors that need ordered formats call the explicit
/// preference variant.
pub fn sort_formats(formats: &mut [Format]) {
    sort_formats_by_preference(
        formats,
        &["preference", "tbr", "height", "width", "fps", "format_id"],
    );
}

/// Port of `_generic_id`.
pub fn generic_id(url: &str) -> String {
    let trimmed = url.trim_end_matches('/');
    let last = trimmed.rsplit('/').next().unwrap_or("");
    let stem = match last.rfind('.') {
        Some(index) => &last[..index],
        None => last,
    };
    percent_decode(stem)
}

/// Port of `_generic_title`.
pub fn generic_title(url: &str) -> String {
    let basename = url_basename(url);
    let stem = match basename.rfind('.') {
        Some(index) => &basename[..index],
        None => &basename,
    };
    percent_decode(stem)
}

/// Percent-decode a UTF-8 string, like `urllib.parse.unquote`.
pub fn percent_decode(value: &str) -> String {
    let bytes = value.as_bytes();
    let mut out = Vec::with_capacity(bytes.len());
    let mut i = 0;
    while i < bytes.len() {
        if bytes[i] == b'%'
            && i + 2 < bytes.len()
            && bytes[i + 1].is_ascii_hexdigit()
            && bytes[i + 2].is_ascii_hexdigit()
        {
            let hex = &value[i + 1..i + 3];
            if let Ok(byte) = u8::from_str_radix(hex, 16) {
                out.push(byte);
                i += 3;
                continue;
            }
        }
        out.push(bytes[i]);
        i += 1;
    }
    String::from_utf8_lossy(&out).into_owned()
}

fn days_from_civil(year: i64, month: u32, day: u32) -> i64 {
    let year = year - if month <= 2 { 1 } else { 0 };
    let era = if year >= 0 { year } else { year - 399 } / 400;
    let year_of_era = year - era * 400;
    let month_prime = (month as i64 + 9) % 12;
    let day_of_year = (153 * month_prime + 2) / 5 + day as i64 - 1;
    let day_of_era = year_of_era * 365 + year_of_era / 4 - year_of_era / 100 + day_of_year;
    era * 146097 + day_of_era - 719468
}

fn month_number(name: &str) -> Option<u32> {
    const MONTHS: [&str; 12] = [
        "jan", "feb", "mar", "apr", "may", "jun", "jul", "aug", "sep", "oct", "nov", "dec",
    ];
    let lower = name.to_ascii_lowercase();
    MONTHS
        .iter()
        .position(|month| lower.starts_with(month))
        .map(|index| index as u32 + 1)
}

fn utc_timestamp(year: i64, month: u32, day: u32, hour: u32, minute: u32, second: u32) -> f64 {
    let days = days_from_civil(year, month, day);
    (days * 86400 + hour as i64 * 3600 + minute as i64 * 60 + second as i64) as f64
}

/// Port of `unified_timestamp` for the formats the MVP extractors see:
/// RFC 1123 headers, ISO-like timestamps, and compact `YYYYMMDD` dates.
pub fn unified_timestamp(value: &str) -> Option<f64> {
    let value = value.trim();
    if value.is_empty() {
        return None;
    }

    // RFC 1123: "Thu, 01 Jan 2015 00:00:00 GMT"
    static RFC: OnceLock<Option<Regex>> = OnceLock::new();
    if let Some(re) = static_regex(
        &RFC,
        r"(?i)^(?:[A-Za-z]+,?\s+)?(\d{1,2})\s+([A-Za-z]{3,})\s+(\d{4})\s+(\d{1,2}):(\d{2})(?::(\d{2}))?",
    ) {
        if let Some(caps) = re.captures(value) {
            let day = caps.get(1)?.as_str().parse().ok()?;
            let month = month_number(caps.get(2)?.as_str())?;
            let year = caps.get(3)?.as_str().parse().ok()?;
            let hour = caps.get(4)?.as_str().parse().ok()?;
            let minute = caps.get(5)?.as_str().parse().ok()?;
            let second = caps
                .get(6)
                .and_then(|m| m.as_str().parse().ok())
                .unwrap_or(0);
            return Some(utc_timestamp(year, month, day, hour, minute, second));
        }
    }

    // ISO-like: 2015-01-02 03:04:05 / 2015-01-02T03:04:05
    static ISO: OnceLock<Option<Regex>> = OnceLock::new();
    if let Some(re) = static_regex(
        &ISO,
        r"^(\d{4})-(\d{1,2})-(\d{1,2})[T ](\d{1,2}):(\d{1,2})(?::(\d{1,2}))?",
    ) {
        if let Some(caps) = re.captures(value) {
            let year = caps.get(1)?.as_str().parse().ok()?;
            let month = caps.get(2)?.as_str().parse().ok()?;
            let day = caps.get(3)?.as_str().parse().ok()?;
            let hour = caps.get(4)?.as_str().parse().ok()?;
            let minute = caps.get(5)?.as_str().parse().ok()?;
            let second = caps
                .get(6)
                .and_then(|m| m.as_str().parse().ok())
                .unwrap_or(0);
            return Some(utc_timestamp(year, month, day, hour, minute, second));
        }
    }

    // Compact date: YYYYMMDD
    static COMPACT: OnceLock<Option<Regex>> = OnceLock::new();
    if let Some(re) = static_regex(&COMPACT, r"^(\d{4})(\d{2})(\d{2})$") {
        if let Some(caps) = re.captures(value) {
            let year = caps.get(1)?.as_str().parse().ok()?;
            let month = caps.get(2)?.as_str().parse().ok()?;
            let day = caps.get(3)?.as_str().parse().ok()?;
            return Some(utc_timestamp(year, month, day, 0, 0, 0));
        }
    }

    // Date only: YYYY-MM-DD
    static DATE: OnceLock<Option<Regex>> = OnceLock::new();
    if let Some(re) = static_regex(&DATE, r"^(\d{4})-(\d{1,2})-(\d{1,2})$") {
        if let Some(caps) = re.captures(value) {
            let year = caps.get(1)?.as_str().parse().ok()?;
            let month = caps.get(2)?.as_str().parse().ok()?;
            let day = caps.get(3)?.as_str().parse().ok()?;
            return Some(utc_timestamp(year, month, day, 0, 0, 0));
        }
    }

    None
}

/// Convert a Unix timestamp to the `YYYYMMDD` upload date.
pub fn upload_date(timestamp: f64) -> String {
    // Inverse of days_from_civil.
    let days = (timestamp / 86400.0).floor() as i64;
    let z = days + 719468;
    let era = if z >= 0 { z } else { z - 146096 } / 146097;
    let day_of_era = z - era * 146097;
    let year_of_era =
        (day_of_era - day_of_era / 1460 + day_of_era / 36524 - day_of_era / 146096) / 365;
    let year = year_of_era + era * 400;
    let day_of_year = day_of_era - (365 * year_of_era + year_of_era / 4 - year_of_era / 100);
    let month_prime = (5 * day_of_year + 2) / 153;
    let day = day_of_year - (153 * month_prime + 2) / 5 + 1;
    let month = if month_prime < 10 {
        month_prime + 3
    } else {
        month_prime - 9
    };
    let year = year + if month <= 2 { 1 } else { 0 };
    format!("{year:04}{month:02}{day:02}")
}

/// Build one thumbnail entry.
pub fn thumbnail(url: impl Into<String>) -> Thumbnail {
    Thumbnail {
        url: url.into(),
        ..Thumbnail::default()
    }
}

/// Small helper shared by extractors: first regex match or an error.
pub fn must_search(pattern: &str, text: &str, name: &str) -> Result<String> {
    search_regex(pattern, text, name)
}

#[cfg(test)]
mod tests {
    use super::*;

    #[test]
    fn parses_open_graph() {
        let html = r#"<meta property="og:title" content="OG &amp; title">
<meta content="desc" property="og:description">"#;
        assert_eq!(og_search_title(html).as_deref(), Some("OG & title"));
        assert_eq!(og_search_description(html).as_deref(), Some("desc"));
        assert_eq!(og_search_thumbnail(html), None);
    }

    #[test]
    fn parses_meta_and_title() {
        let html = r#"<meta name="twitter:title" content="T"><title>Page &amp; name</title>"#;
        assert_eq!(
            html_search_meta(html, "twitter:title").as_deref(),
            Some("T")
        );
        assert_eq!(page_title(html, "default"), "Page & name");
    }

    #[test]
    fn parses_html5_media() {
        let html = r#"<video controls poster="/poster.jpg">
  <source src="/a.mp4" type="video/mp4" label="720p" res="720">
  <source src="/a.webm" type="video/webm" label="1080p" width="1920" height="1080">
</video>"#;
        let entries = parse_html5_media_entries("https://example.test/page", html, "id");
        assert_eq!(entries.len(), 1);
        assert_eq!(
            entries[0].thumbnail.as_deref(),
            Some("https://example.test/poster.jpg")
        );
        assert_eq!(entries[0].formats.len(), 2);
        assert_eq!(entries[0].formats[0].url, "https://example.test/a.mp4");
        assert_eq!(entries[0].formats[0].height, Some(720));
        assert_eq!(entries[0].formats[1].width, Some(1920));
    }

    #[test]
    fn parses_audio_src() {
        let html = r#"<audio src="/a.m4a" type="audio/mp4"></audio>"#;
        let entries = parse_html5_media_entries("https://example.test/", html, "id");
        assert_eq!(entries.len(), 1);
        assert_eq!(entries[0].formats[0].ext.as_deref(), Some("m4a"));
        assert_eq!(entries[0].formats[0].vcodec.as_deref(), Some("none"));
    }

    #[test]
    fn parses_timestamps() {
        assert_eq!(
            unified_timestamp("Thu, 01 Jan 2015 00:00:00 GMT"),
            Some(1420070400.0)
        );
        assert_eq!(unified_timestamp("2015-01-02 03:04:05"), Some(1420167845.0));
        assert_eq!(unified_timestamp("20150102"), Some(1420156800.0));
        assert_eq!(unified_timestamp("not a date"), None);
    }

    #[test]
    fn formats_upload_dates() {
        assert_eq!(upload_date(1420070400.0), "20150101");
        assert_eq!(upload_date(1420167845.0), "20150102");
    }

    #[test]
    fn generic_ids_and_titles() {
        assert_eq!(generic_id("http://x/media/sample.mp4"), "sample");
        assert_eq!(generic_title("http://x/media/sample.mp4"), "sample");
        assert_eq!(generic_id("http://x/a%20b.mp4"), "a b");
        assert_eq!(generic_title("http://x/a/"), "a");
    }

    #[test]
    fn sorts_by_preference() {
        let mut formats = vec![
            Format {
                format_id: Some("a".into()),
                url: "https://x/a".into(),
                height: Some(720),
                ..Format::default()
            },
            Format {
                format_id: Some("b".into()),
                url: "https://x/b".into(),
                height: Some(360),
                ..Format::default()
            },
        ];
        sort_formats_by_preference(&mut formats, &["preference", "height", "format_id"]);
        assert_eq!(formats[0].format_id.as_deref(), Some("b"));
    }
}
