//! Data model shared by extractors, format selection and the downloader.
//!
//! Field names mirror youtube-dl's info dict so `--dump-json` stays
//! compatible for the core fields. Optional fields are omitted when absent;
//! the Python build emits `null` for some of them, but every consumer of the
//! MVP only relies on the fields that are present.

use serde::{Deserialize, Serialize};

/// One downloadable format.
#[derive(Debug, Clone, Default, Serialize, Deserialize, PartialEq)]
pub struct Format {
    #[serde(skip_serializing_if = "Option::is_none")]
    pub format_id: Option<String>,
    pub url: String,
    #[serde(skip_serializing_if = "Option::is_none")]
    pub ext: Option<String>,
    #[serde(skip_serializing_if = "Option::is_none")]
    pub format: Option<String>,
    #[serde(skip_serializing_if = "Option::is_none")]
    pub format_note: Option<String>,
    #[serde(skip_serializing_if = "Option::is_none")]
    pub width: Option<u64>,
    #[serde(skip_serializing_if = "Option::is_none")]
    pub height: Option<u64>,
    #[serde(skip_serializing_if = "Option::is_none")]
    pub resolution: Option<String>,
    #[serde(skip_serializing_if = "Option::is_none")]
    pub fps: Option<f64>,
    #[serde(skip_serializing_if = "Option::is_none")]
    pub vcodec: Option<String>,
    #[serde(skip_serializing_if = "Option::is_none")]
    pub acodec: Option<String>,
    #[serde(skip_serializing_if = "Option::is_none")]
    pub tbr: Option<f64>,
    #[serde(skip_serializing_if = "Option::is_none")]
    pub abr: Option<f64>,
    #[serde(skip_serializing_if = "Option::is_none")]
    pub vbr: Option<f64>,
    #[serde(skip_serializing_if = "Option::is_none")]
    pub filesize: Option<u64>,
    #[serde(skip_serializing_if = "Option::is_none")]
    pub filesize_approx: Option<u64>,
    #[serde(skip_serializing_if = "Option::is_none")]
    pub protocol: Option<String>,
    #[serde(skip_serializing_if = "Option::is_none")]
    pub preference: Option<f64>,
    /// Any extractor-specific key we do not model explicitly.
    #[serde(flatten)]
    pub extra: serde_json::Map<String, serde_json::Value>,
}

/// A thumbnail image.
#[derive(Debug, Clone, Default, Serialize, Deserialize, PartialEq)]
pub struct Thumbnail {
    pub url: String,
    #[serde(skip_serializing_if = "Option::is_none")]
    pub id: Option<String>,
    #[serde(skip_serializing_if = "Option::is_none")]
    pub width: Option<u64>,
    #[serde(skip_serializing_if = "Option::is_none")]
    pub height: Option<u64>,
    #[serde(skip_serializing_if = "Option::is_none")]
    pub resolution: Option<String>,
    #[serde(skip_serializing_if = "Option::is_none")]
    pub preference: Option<i64>,
}

/// Metadata for one video, matching youtube-dl's info dict for MVP fields.
#[derive(Debug, Clone, Default, Serialize, Deserialize)]
pub struct VideoInfo {
    pub id: String,
    pub title: String,
    #[serde(skip_serializing_if = "Option::is_none")]
    pub fulltitle: Option<String>,
    #[serde(skip_serializing_if = "Option::is_none")]
    pub display_id: Option<String>,
    #[serde(skip_serializing_if = "Option::is_none")]
    pub description: Option<String>,
    #[serde(skip_serializing_if = "Option::is_none")]
    pub uploader: Option<String>,
    #[serde(skip_serializing_if = "Option::is_none")]
    pub uploader_id: Option<String>,
    #[serde(skip_serializing_if = "Option::is_none")]
    pub uploader_url: Option<String>,
    #[serde(skip_serializing_if = "Option::is_none")]
    pub duration: Option<i64>,
    #[serde(skip_serializing_if = "Option::is_none")]
    pub timestamp: Option<f64>,
    #[serde(skip_serializing_if = "Option::is_none")]
    pub upload_date: Option<String>,
    #[serde(skip_serializing_if = "Option::is_none")]
    pub thumbnail: Option<String>,
    #[serde(default, skip_serializing_if = "Vec::is_empty")]
    pub thumbnails: Vec<Thumbnail>,
    #[serde(skip_serializing_if = "Option::is_none")]
    pub webpage_url: Option<String>,
    #[serde(skip_serializing_if = "Option::is_none")]
    pub webpage_url_basename: Option<String>,
    #[serde(skip_serializing_if = "Option::is_none")]
    pub extractor: Option<String>,
    #[serde(skip_serializing_if = "Option::is_none")]
    pub extractor_key: Option<String>,
    #[serde(default)]
    pub formats: Vec<Format>,
    // Fields merged from the selected format.
    #[serde(skip_serializing_if = "Option::is_none")]
    pub url: Option<String>,
    #[serde(skip_serializing_if = "Option::is_none")]
    pub ext: Option<String>,
    #[serde(skip_serializing_if = "Option::is_none")]
    pub format_id: Option<String>,
    #[serde(skip_serializing_if = "Option::is_none")]
    pub format: Option<String>,
    #[serde(skip_serializing_if = "Option::is_none")]
    pub width: Option<u64>,
    #[serde(skip_serializing_if = "Option::is_none")]
    pub height: Option<u64>,
    #[serde(skip_serializing_if = "Option::is_none")]
    pub resolution: Option<String>,
    #[serde(skip_serializing_if = "Option::is_none")]
    pub fps: Option<f64>,
    #[serde(skip_serializing_if = "Option::is_none")]
    pub vcodec: Option<String>,
    #[serde(skip_serializing_if = "Option::is_none")]
    pub acodec: Option<String>,
    #[serde(skip_serializing_if = "Option::is_none")]
    pub tbr: Option<f64>,
    #[serde(skip_serializing_if = "Option::is_none")]
    pub protocol: Option<String>,
    #[serde(skip_serializing_if = "Option::is_none")]
    pub direct: Option<bool>,
    #[serde(skip_serializing_if = "Option::is_none")]
    pub is_live: Option<bool>,
    #[serde(skip_serializing_if = "Option::is_none")]
    pub age_limit: Option<i64>,
    #[serde(skip_serializing_if = "Option::is_none")]
    pub playlist: Option<String>,
    #[serde(skip_serializing_if = "Option::is_none")]
    pub playlist_id: Option<String>,
    #[serde(skip_serializing_if = "Option::is_none")]
    pub playlist_title: Option<String>,
    #[serde(skip_serializing_if = "Option::is_none")]
    pub playlist_index: Option<u64>,
    #[serde(skip_serializing_if = "Option::is_none")]
    pub n_entries: Option<u64>,
}

impl VideoInfo {
    /// Create the minimum info dict (id + title), as extractors do.
    pub fn new(id: impl Into<String>, title: impl Into<String>) -> Self {
        VideoInfo {
            id: id.into(),
            title: title.into(),
            ..VideoInfo::default()
        }
    }

    /// Merge the chosen format's fields into the top-level info dict, like
    /// `process_video_result` does for backwards compatibility.
    pub fn apply_format(&mut self, format: &Format) {
        self.url = Some(format.url.clone());
        self.ext = format.ext.clone();
        self.format_id = format.format_id.clone();
        self.format = format.format.clone();
        self.width = format.width;
        self.height = format.height;
        self.resolution = format.resolution.clone();
        self.fps = format.fps;
        self.vcodec = format.vcodec.clone();
        self.acodec = format.acodec.clone();
        self.tbr = format.tbr;
        self.protocol = format.protocol.clone();
    }
}

#[cfg(test)]
mod tests {
    use super::*;

    #[test]
    fn serializes_core_fields_and_omits_unknown_options() {
        let mut info = VideoInfo::new("abc", "Title");
        info.ext = Some("mp4".into());
        info.formats.push(Format {
            format_id: Some("0".into()),
            url: "https://example.test/a.mp4".into(),
            ext: Some("mp4".into()),
            ..Format::default()
        });
        let value = serde_json::to_value(&info).expect("serialize");
        assert_eq!(value["id"], "abc");
        assert_eq!(value["title"], "Title");
        assert_eq!(value["formats"][0]["format_id"], "0");
        assert!(value.get("description").is_none());
    }

    #[test]
    fn apply_format_copies_selected_fields() {
        let mut info = VideoInfo::new("abc", "Title");
        let format = Format {
            format_id: Some("720p".into()),
            url: "https://example.test/a.mp4".into(),
            ext: Some("mp4".into()),
            width: Some(1280),
            height: Some(720),
            ..Format::default()
        };
        info.apply_format(&format);
        assert_eq!(info.format_id.as_deref(), Some("720p"));
        assert_eq!(info.height, Some(720));
        assert_eq!(info.url.as_deref(), Some("https://example.test/a.mp4"));
    }
}
