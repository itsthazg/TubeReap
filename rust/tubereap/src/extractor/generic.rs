//! `GenericIE`: direct media links, HTML5 media, OpenGraph video and
//! iframes to registered extractors.
//!
//! Ported from `youtube_dl/extractor/generic.py`. The vast site-specific
//! branch list is intentionally out of scope; unsupported pages end in a
//! clear `Unsupported URL` error instead of a misleading success.

use super::common::{
    download_webpage, generic_id, generic_title, page_title, parse_html5_media_entries,
    percent_decode, sort_formats, unified_timestamp, Extraction, InfoExtractor,
};
use super::registered_url;
use crate::error::{Error, Result};
use crate::http::{HttpClient, HttpResponse};
use crate::model::{Format, VideoInfo};
use crate::util::bytes::determine_ext;
use crate::util::text::unescape_html;
use crate::util::url::{url_basename, urljoin};
use regex::Regex;
use std::sync::OnceLock;

/// The always-suitable fallback extractor.
#[derive(Debug, Default, Clone, Copy)]
pub struct GenericIE;

fn is_html(bytes: &[u8]) -> bool {
    let text = String::from_utf8_lossy(bytes);
    text.trim_start().starts_with('<')
}

fn content_type_format_id(content_type: &str) -> Option<(String, bool)> {
    let mime = content_type
        .split(';')
        .next()
        .unwrap_or(content_type)
        .trim()
        .to_ascii_lowercase();
    if let Some(subtype) = mime.strip_prefix("audio/") {
        return Some((subtype.to_string(), true));
    }
    if let Some(subtype) = mime.strip_prefix("video/") {
        return Some((subtype.to_string(), false));
    }
    match mime.as_str() {
        "application/ogg" => Some(("ogg".to_string(), false)),
        "application/mpegurl" | "application/x-mpegurl" | "application/vnd.apple.mpegurl" => {
            Some(("mpegurl".to_string(), false))
        }
        _ => None,
    }
}

fn uploader_from_url(url: &str) -> Option<String> {
    static RE: OnceLock<Option<Regex>> = OnceLock::new();
    let re = RE
        .get_or_init(|| Regex::new(r"^(?:https?://)?([^/]*)/.*").ok())
        .as_ref()?;
    re.captures(url)
        .and_then(|caps| caps.get(1))
        .map(|m| m.as_str().to_string())
}

fn check_video_url(candidate: &str) -> bool {
    let path = url::Url::parse(candidate)
        .map(|parsed| parsed.path().to_string())
        .unwrap_or_else(|_| candidate.to_string());
    let ext = determine_ext(&path, "unknown_video");
    path.contains('.')
        && !matches!(
            ext.as_str(),
            "swf" | "png" | "jpg" | "srt" | "sbv" | "sub" | "vtt" | "ttml" | "js" | "xml"
        )
}

fn direct_info(
    url: &str,
    id: &str,
    title: &str,
    timestamp: Option<f64>,
    format_id: &str,
    audio: bool,
) -> VideoInfo {
    let ext = determine_ext(url, "unknown_video").to_lowercase();
    let format = Format {
        format_id: Some(format_id.to_string()),
        url: url.to_string(),
        ext: Some(ext),
        vcodec: if audio {
            Some("none".to_string())
        } else {
            None
        },
        ..Format::default()
    };
    let mut info = VideoInfo::new(id, title);
    info.timestamp = timestamp;
    info.direct = Some(true);
    info.webpage_url = Some(url.to_string());
    info.formats = vec![format];
    info
}

fn sniff_direct_info(url: &str, id: &str, title: &str, timestamp: Option<f64>) -> VideoInfo {
    let mut info = VideoInfo::new(id, title);
    info.timestamp = timestamp;
    info.direct = Some(true);
    info.url = Some(url.to_string());
    info.webpage_url = Some(url.to_string());
    info.ext = Some(determine_ext(url, "unknown_video").to_lowercase());
    info
}

fn page_info(url: &str, id: &str, title: &str) -> VideoInfo {
    let mut info = VideoInfo::new(id, title);
    info.webpage_url = Some(url.to_string());
    info
}

impl GenericIE {
    fn extract_inner(&self, http: &HttpClient, url: &str) -> Result<Extraction> {
        if let Some(rest) = url.strip_prefix("//") {
            return Ok(Extraction::Redirect(format!("http://{rest}")));
        }
        if !url.contains("://") {
            return Err(Error::Usage(format!(
                "{url:?} is not a valid URL. Set --default-search \"ytsearch\" \
                 (or run tubereap \"ytsearch:{url}\") to search YouTube"
            )));
        }

        let video_id = generic_id(url);
        let url_title = generic_title(url);

        let head = http.head(url, &[]);
        // Python's `_request_webpage(... fatal=False)` falls back to a GET
        // when HEAD fails or returns an error status.
        let head = match head {
            Ok(response) if response.status < 400 => Some(response),
            _ => None,
        };

        if let Some(head) = &head {
            if head.final_url != url {
                return Ok(Extraction::Redirect(head.final_url.clone()));
            }
        }

        let timestamp = head
            .as_ref()
            .and_then(|response| response.header("Last-Modified"))
            .and_then(unified_timestamp);

        if let Some(head) = &head {
            let content_type = head
                .header("Content-Type")
                .unwrap_or("")
                .to_ascii_lowercase();
            if let Some((format_id, audio)) = content_type_format_id(&content_type) {
                if format_id.ends_with("mpegurl") {
                    return Err(Error::msg("HLS (mpegurl) is outside this MVP's scope"));
                }
                if format_id == "f4m" {
                    return Err(Error::msg("F4M is outside this MVP's scope"));
                }
                let mut info =
                    direct_info(url, &video_id, &url_title, timestamp, &format_id, audio);
                sort_formats(&mut info.formats);
                return Ok(Extraction::Video(Box::new(info)));
            }
        }

        let full = if head.is_some() {
            download_webpage(http, url, None)?
        } else {
            fetch_without_head(http, url)?
        };

        let first_bytes = &full.body[..full.body.len().min(512)];
        if first_bytes.starts_with(b"#EXTM3U") {
            return Err(Error::msg("HLS (m3u8) is outside this MVP's scope"));
        }
        if !is_html(first_bytes) {
            let info = sniff_direct_info(url, &video_id, &url_title, timestamp);
            return Ok(Extraction::Video(Box::new(info)));
        }

        let webpage = full.text();
        let title = page_title(&webpage, "video");

        let entries = parse_html5_media_entries(url, &webpage, &video_id);
        if !entries.is_empty() {
            if entries.len() > 1 {
                return Err(Error::Unsupported(format!(
                    "{url} (multiple HTML5 media entries are not supported by this MVP)"
                )));
            }
            let mut entry = entries.into_iter().next().unwrap_or_default();
            sort_formats(&mut entry.formats);
            let mut info = page_info(url, &video_id, &title);
            info.formats = entry.formats;
            info.thumbnail = entry.thumbnail;
            info.playlist = Some(title.clone());
            info.playlist_id = Some(video_id.clone());
            info.playlist_title = Some(title);
            info.playlist_index = Some(1);
            info.n_entries = Some(1);
            return Ok(Extraction::Video(Box::new(info)));
        }

        // OpenGraph video/audio. The Python code checks og:video:type but
        // its `is not None` guard is always true, so the findall below runs
        // regardless; we keep the same effective behavior.
        let found = og_media_urls(&webpage);
        if !found.is_empty() {
            let cleaned: Vec<String> = found
                .into_iter()
                .filter(|candidate| check_video_url(candidate))
                .collect();
            if cleaned.len() > 1 {
                return Err(Error::Unsupported(format!(
                    "{url} (multiple OpenGraph media entries are not supported by this MVP)"
                )));
            }
            if let Some(candidate) = cleaned.first() {
                let mut video_url = unescape_html(candidate).replace("\\/", "/");
                if let Some(joined) = urljoin(Some(url), Some(&video_url)) {
                    video_url = joined;
                }
                let basename_full = url_basename(&video_url);
                let basename = percent_decode(
                    basename_full
                        .rsplit_once('.')
                        .map(|(stem, _)| stem)
                        .unwrap_or(basename_full.as_str()),
                );
                let mut info = VideoInfo::new(basename, title.clone());
                info.uploader = uploader_from_url(url);
                info.age_limit = Some(0);
                info.url = Some(video_url.clone());
                info.ext = Some(determine_ext(&video_url, "unknown_video").to_lowercase());
                info.webpage_url = Some(url.to_string());
                return Ok(Extraction::Video(Box::new(info)));
            }
        }

        // iframe pointing at an extractor we registered (currently Vimeo).
        if let Some(iframe) = first_iframe_url(&webpage) {
            if let Some(resolved) = urljoin(Some(url), Some(&iframe)) {
                if registered_url(&resolved) {
                    return Ok(Extraction::Redirect(resolved));
                }
            }
        }

        Err(Error::Unsupported(url.to_string()))
    }
}

fn fetch_without_head(http: &HttpClient, url: &str) -> Result<HttpResponse> {
    let response = http.get(url, &[("Accept-Encoding", "*")])?;
    if response.status >= 400 {
        return Err(Error::Http(format!(
            "HTTP Error {}: {url}",
            response.status
        )));
    }
    Ok(response)
}

fn og_media_urls(webpage: &str) -> Vec<String> {
    static RE: OnceLock<Option<Regex>> = OnceLock::new();
    let Some(re) = RE
        .get_or_init(|| {
            Regex::new(r#"<meta.*?property="og:(?:video|audio)".*?content="(.*?)""#).ok()
        })
        .as_ref()
    else {
        return Vec::new();
    };
    re.captures_iter(webpage)
        .filter_map(|caps| caps.get(1).map(|m| m.as_str().to_string()))
        .collect()
}

fn first_iframe_url(webpage: &str) -> Option<String> {
    static RE: OnceLock<Option<Regex>> = OnceLock::new();
    let re = RE
        .get_or_init(|| Regex::new(r#"(?is)<iframe[^>]+?src=["']([^"']+)["']"#).ok())
        .as_ref()?;
    re.captures(webpage)
        .and_then(|caps| caps.get(1))
        .map(|m| m.as_str().to_string())
}

impl InfoExtractor for GenericIE {
    fn key(&self) -> &'static str {
        "Generic"
    }

    fn suitable(&self, _url: &str) -> bool {
        true
    }

    fn extract(&self, http: &HttpClient, url: &str) -> Result<Extraction> {
        self.extract_inner(http, url)
    }
}

#[cfg(test)]
mod tests {
    use super::*;

    #[test]
    fn detects_direct_content_types() {
        assert_eq!(
            content_type_format_id("video/mp4; charset=x"),
            Some(("mp4".to_string(), false))
        );
        assert_eq!(
            content_type_format_id("audio/mp4"),
            Some(("mp4".to_string(), true))
        );
        assert_eq!(
            content_type_format_id("application/vnd.apple.mpegurl"),
            Some(("mpegurl".to_string(), false))
        );
        assert_eq!(content_type_format_id("text/html"), None);
    }

    #[test]
    fn html_detection_matches_python() {
        assert!(is_html(b"  <!doctype html>"));
        assert!(!is_html(b"\x00\x01binary"));
        assert!(!is_html(b"plain text"));
    }

    #[test]
    fn filters_og_candidates() {
        assert!(check_video_url("https://x/a.mp4"));
        assert!(!check_video_url("https://x/a.swf"));
        assert!(!check_video_url("https://x/a"));
        assert!(!check_video_url("video/mp4"));
    }

    #[test]
    fn extracts_og_media_urls_in_order() {
        let html = r#"<meta property="og:video:type" content="video/mp4">
<meta property="og:video" content="/media/sample.mp4">"#;
        assert_eq!(og_media_urls(html), vec!["/media/sample.mp4"]);
    }
}
