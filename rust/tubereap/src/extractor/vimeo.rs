//! `VimeoIE`: page config -> player config JSON -> progressive formats.
//!
//! Ported from `youtube_dl/extractor/vimeo.py` for the MVP subset. HLS/DASH
//! manifests, API fallbacks, passwords, logins and playlists are out of
//! scope; unsupported Vimeo pages fail with a clear error.

use super::common::{
    download_webpage, sort_formats_by_preference, unified_timestamp, Extraction, InfoExtractor,
};
use crate::error::{Error, Result};
use crate::http::HttpClient;
use crate::model::{Format, Thumbnail, VideoInfo};
use crate::util::text::clean_html;
use regex::Regex;
use serde_json::Value;
use std::sync::OnceLock;

/// Vimeo extractor.
#[derive(Debug, Default, Clone, Copy)]
pub struct VimeoIE;

fn vimeo_id(url: &str) -> Option<String> {
    static RE: OnceLock<Option<Regex>> = OnceLock::new();
    let re = RE
        .get_or_init(|| {
            Regex::new(
                r"(?i)^https?://(?:www\.|player\.)?vimeo(?:pro)?\.com/(?:.*/)?(?:videos?/)?([0-9]+)",
            )
            .ok()
        })
        .as_ref()?;
    re.captures(url)
        .and_then(|caps| caps.get(1))
        .map(|m| m.as_str().to_string())
}

fn int_or_none(value: Option<&Value>) -> Option<u64> {
    match value {
        Some(Value::Number(number)) => number.as_u64().or_else(|| {
            number
                .as_f64()
                .filter(|v| *v >= 0.0 && v.fract() == 0.0)
                .map(|v| v as u64)
        }),
        Some(Value::String(text)) => text.trim().parse().ok(),
        _ => None,
    }
}

fn float_or_none(value: Option<&Value>) -> Option<f64> {
    match value {
        Some(Value::Number(number)) => number.as_f64(),
        Some(Value::String(text)) => text.trim().parse().ok(),
        _ => None,
    }
}

fn str_or_none(value: Option<&Value>) -> Option<String> {
    match value {
        Some(Value::String(text)) if !text.is_empty() => Some(text.clone()),
        Some(Value::Number(number)) => Some(number.to_string()),
        _ => None,
    }
}

/// Find `marker = {...};` and return the balanced JSON object text.
fn assignment_json<'a>(html: &'a str, marker: &str) -> Option<&'a str> {
    let start = html.find(marker)?;
    let after = &html[start + marker.len()..];
    let open = after.find('{')?;
    let bytes = after.as_bytes();
    let mut depth = 0usize;
    let mut in_string = false;
    let mut quote = 0u8;
    let mut escaped = false;
    for (index, &byte) in bytes.iter().enumerate().skip(open) {
        if in_string {
            if escaped {
                escaped = false;
            } else if byte == b'\\' {
                escaped = true;
            } else if byte == quote {
                in_string = false;
            }
            continue;
        }
        match byte {
            b'"' | b'\'' => {
                in_string = true;
                quote = byte;
            }
            b'{' => depth += 1,
            b'}' => {
                depth = depth.saturating_sub(1);
                if depth == 0 {
                    return Some(&after[open..=index]);
                }
            }
            _ => {}
        }
    }
    None
}

/// Parse a Vimeo player config into an info dict.
///
/// Public so offline parity tests can feed the committed config fixture.
pub fn parse_config(config: &Value, video_id: &str) -> VideoInfo {
    let video = config.get("video").cloned().unwrap_or(Value::Null);
    let request = config.get("request").cloned().unwrap_or(Value::Null);

    let title = str_or_none(video.get("title")).unwrap_or_else(|| video_id.to_string());
    let id = str_or_none(video.get("id")).unwrap_or_else(|| video_id.to_string());

    let mut formats: Vec<Format> = Vec::new();
    let files = video
        .get("files")
        .filter(|value| !value.is_null())
        .or_else(|| request.get("files"));
    if let Some(progressive) = files
        .and_then(|files| files.get("progressive"))
        .and_then(Value::as_array)
    {
        for file in progressive {
            let Some(url) = str_or_none(file.get("url")) else {
                continue;
            };
            let quality = str_or_none(file.get("quality")).unwrap_or_default();
            formats.push(Format {
                format_id: Some(format!("http-{quality}")),
                ext: Some(crate::util::bytes::determine_ext(&url, "unknown_video")),
                url,
                width: int_or_none(file.get("width")),
                height: int_or_none(file.get("height")),
                fps: float_or_none(file.get("fps")),
                tbr: float_or_none(file.get("bitrate")),
                ..Format::default()
            });
        }
    }

    sort_formats_by_preference(
        &mut formats,
        &["preference", "height", "width", "fps", "tbr", "format_id"],
    );

    let owner = video.get("owner").cloned().unwrap_or(Value::Null);
    let uploader_url = str_or_none(owner.get("url"));
    let uploader_id = uploader_url
        .as_deref()
        .and_then(|url| url.rsplit('/').next())
        .filter(|segment| !segment.is_empty())
        .map(str::to_string);

    let mut thumbnails = Vec::new();
    if let Some(thumbs) = video.get("thumbs").and_then(Value::as_object) {
        for (key, value) in thumbs {
            if let Some(url) = str_or_none(Some(value)) {
                thumbnails.push(Thumbnail {
                    url,
                    id: Some(key.clone()),
                    width: key.parse().ok(),
                    ..Thumbnail::default()
                });
            }
        }
    }
    if let Some(url) = str_or_none(video.get("thumbnail")) {
        thumbnails.push(Thumbnail {
            url,
            ..Thumbnail::default()
        });
    }

    let mut info = VideoInfo::new(id, title);
    info.uploader = str_or_none(owner.get("name"));
    info.uploader_id = uploader_id;
    info.uploader_url = uploader_url;
    info.thumbnails = thumbnails;
    info.duration = int_or_none(video.get("duration")).map(|v| v as i64);
    info.formats = formats;
    info.is_live = Some(false);
    info
}

impl VimeoIE {
    fn extract_inner(&self, http: &HttpClient, url: &str) -> Result<Extraction> {
        let Some(video_id) = vimeo_id(url) else {
            return Err(Error::Unsupported(url.to_string()));
        };

        let response = download_webpage(http, url, Some(url))?;
        let webpage = response.text();

        // Player page: `playerConfig = {...}` or `config = {...}`.
        if url.contains("//player.vimeo.com/video/") {
            let config_text = assignment_json(&webpage, "playerConfig")
                .or_else(|| assignment_json(&webpage, "config"));
            let Some(config_text) = config_text else {
                return Err(Error::msg(format!(
                    "Vimeo player page {url} has no player config"
                )));
            };
            if webpage.contains("pw_form")
                || serde_json::from_str::<Value>(config_text)
                    .ok()
                    .and_then(|config| config.get("view").and_then(Value::as_i64))
                    == Some(4)
            {
                return Err(Error::msg(
                    "Vimeo password-protected videos are outside this MVP's scope",
                ));
            }
            let config: Value = serde_json::from_str(config_text)
                .map_err(|err| Error::msg(format!("invalid Vimeo player config: {err}")))?;
            let mut info = parse_config(&config, &video_id);
            info.webpage_url = Some(url.to_string());
            return Ok(Extraction::Video(Box::new(info)));
        }

        let Some(page_config_text) = assignment_json(&webpage, "vimeo.clip_page_config")
            .or_else(|| assignment_json(&webpage, "vimeo.vod_title_page_config"))
        else {
            return Err(Error::msg(format!(
                "Vimeo page {url} has no page config (API fallback is out of scope)"
            )));
        };
        let page_config: Value = serde_json::from_str(page_config_text)
            .map_err(|err| Error::msg(format!("invalid Vimeo page config: {err}")))?;
        let config_url = page_config
            .get("player")
            .and_then(|player| player.get("config_url"))
            .and_then(Value::as_str)
            .ok_or_else(|| Error::msg(format!("Vimeo page {url} has no config_url")))?;

        let config_response = download_webpage(http, config_url, Some(url))?;
        let config: Value = serde_json::from_slice(&config_response.body)
            .map_err(|err| Error::msg(format!("invalid Vimeo config JSON: {err}")))?;

        let mut info = parse_config(&config, &video_id);
        info.webpage_url = Some(url.to_string());

        if let Some(clip) = page_config.get("clip") {
            if let Some(uploaded) = clip.get("uploaded_on").and_then(Value::as_str) {
                info.timestamp = unified_timestamp(uploaded);
                info.upload_date = info.timestamp.map(crate::extractor::common::upload_date);
            }
            let description = clip
                .get("description")
                .and_then(Value::as_str)
                .map(clean_html)
                .filter(|text| !text.is_empty());
            if description.is_some() {
                info.description = description;
            }
        }
        if info.description.is_none() {
            info.description = page_config
                .get("description_html_escaped")
                .and_then(Value::as_str)
                .map(clean_html)
                .filter(|text| !text.is_empty());
        }
        Ok(Extraction::Video(Box::new(info)))
    }
}

impl InfoExtractor for VimeoIE {
    fn key(&self) -> &'static str {
        "Vimeo"
    }

    fn suitable(&self, url: &str) -> bool {
        vimeo_id(url).is_some()
    }

    fn extract(&self, http: &HttpClient, url: &str) -> Result<Extraction> {
        self.extract_inner(http, url)
    }
}

/// Vimeo config URL recognition used by `GenericIE` iframes.
pub fn suitable(url: &str) -> bool {
    vimeo_id(url).is_some()
}

#[cfg(test)]
mod tests {
    use super::*;

    #[test]
    fn recognizes_vimeo_urls() {
        assert_eq!(
            vimeo_id("https://vimeo.com/76979871").as_deref(),
            Some("76979871")
        );
        assert_eq!(
            vimeo_id("https://player.vimeo.com/video/76979871").as_deref(),
            Some("76979871")
        );
        assert_eq!(
            vimeo_id("https://vimeopro.com/user/name/video/1234").as_deref(),
            Some("1234")
        );
        assert_eq!(vimeo_id("https://example.com/76979871"), None);
    }

    #[test]
    fn extracts_balanced_page_config() {
        let html = r#"<script>window.vimeo.clip_page_config = {"clip":{"description":"a } b"},"player":{"config_url":"https://x"}};</script>"#;
        let text = assignment_json(html, "vimeo.clip_page_config").expect("config");
        assert_eq!(
            text,
            r#"{"clip":{"description":"a } b"},"player":{"config_url":"https://x"}}"#
        );
    }

    #[test]
    fn parses_progressive_config() {
        let config: Value = serde_json::from_str(
            r#"{
                "video": {
                    "id": 42,
                    "title": "Title",
                    "duration": 62,
                    "thumbnail": "https://i/640x360.jpg",
                    "owner": {"name": "Owner", "url": "https://vimeo.com/staff"},
                    "thumbs": {"640": "https://i/640.jpg"},
                    "files": {"progressive": [
                        {"url": "https://p/540.mp4", "quality": "540p", "width": 960, "height": 540, "fps": 25, "bitrate": 800},
                        {"url": "https://p/720.mp4", "quality": "720p", "width": 1280, "height": 720, "fps": 25, "bitrate": 1600},
                        {"url": "https://p/360.mp4", "quality": "360p", "width": 640, "height": 360, "fps": 25, "bitrate": 400}
                    ]}
                }
            }"#,
        )
        .expect("config");
        let info = parse_config(&config, "42");
        assert_eq!(info.id, "42");
        assert_eq!(info.title, "Title");
        assert_eq!(info.uploader_id.as_deref(), Some("staff"));
        assert_eq!(info.duration, Some(62));
        assert_eq!(info.formats.len(), 3);
        assert_eq!(info.formats[0].format_id.as_deref(), Some("http-360p"));
        assert_eq!(info.formats[2].format_id.as_deref(), Some("http-720p"));
        assert_eq!(info.thumbnails.len(), 2);
        assert_eq!(info.thumbnails[0].width, Some(640));
    }
}
