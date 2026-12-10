//! Output template substitution from `YoutubeDL.prepare_filename`.
//!
//! MVP syntax: `%(field)s`, `%%` and `$$`. The Windows path sanitizer and
//! shell/environment variable expansion are intentionally omitted; see
//! PLAN.md. Values are sanitized with `sanitize_filename`, IDs with
//! `is_id=True`, and missing fields become the `NA` placeholder.

use crate::error::{Error, Result};
use crate::model::VideoInfo;
use crate::util::bytes::determine_ext;
use crate::util::filename::sanitize_filename;

#[derive(Debug, Clone, Copy)]
enum ValueKind {
    Text,
    Id,
    Numeric,
}

fn resolution(info: &VideoInfo) -> Option<String> {
    if let Some(res) = &info.resolution {
        return Some(res.clone());
    }
    match (info.width, info.height) {
        (Some(w), Some(h)) => Some(format!("{w}x{h}")),
        (None, Some(h)) => Some(format!("{h}p")),
        (Some(w), None) => Some(format!("{w}x?")),
        (None, None) => None,
    }
}

fn timestamp_value(timestamp: f64) -> String {
    // Python's `%s` on a float keeps the fractional part (e.g. "62.0").
    if !timestamp.is_finite() {
        return timestamp.to_string();
    }
    if timestamp.fract() == 0.0 {
        format!("{timestamp:.1}")
    } else {
        format!("{timestamp}")
    }
}

fn field_value(info: &VideoInfo, field: &str) -> Option<(String, ValueKind)> {
    let text = |v: &Option<String>| v.clone().map(|v| (v, ValueKind::Text));
    let id = |v: &Option<String>| v.clone().map(|v| (v, ValueKind::Id));
    match field {
        "id" => Some((info.id.clone(), ValueKind::Id)),
        "title" => Some((info.title.clone(), ValueKind::Text)),
        "display_id" => id(&info.display_id),
        "description" => text(&info.description),
        "uploader" => text(&info.uploader),
        "uploader_id" => id(&info.uploader_id),
        "uploader_url" => text(&info.uploader_url),
        "duration" => info.duration.map(|v| (v.to_string(), ValueKind::Numeric)),
        "timestamp" => info
            .timestamp
            .map(|v| (timestamp_value(v), ValueKind::Numeric)),
        "upload_date" => text(&info.upload_date),
        "thumbnail" => text(&info.thumbnail),
        "webpage_url" => text(&info.webpage_url),
        "webpage_url_basename" => text(&info.webpage_url_basename),
        "extractor" => text(&info.extractor),
        "extractor_key" => text(&info.extractor_key),
        "url" => text(&info.url),
        "ext" => info
            .ext
            .clone()
            .or_else(|| {
                info.url
                    .as_deref()
                    .map(|u| determine_ext(u, "unknown_video"))
            })
            .map(|v| (v, ValueKind::Text)),
        "format_id" => id(&info.format_id),
        "format" => text(&info.format),
        "width" => info.width.map(|v| (v.to_string(), ValueKind::Numeric)),
        "height" => info.height.map(|v| (v.to_string(), ValueKind::Numeric)),
        "resolution" => resolution(info).map(|v| (v, ValueKind::Text)),
        "fps" => info.fps.map(|v| (timestamp_value(v), ValueKind::Numeric)),
        "vcodec" => text(&info.vcodec),
        "acodec" => text(&info.acodec),
        "tbr" => info.tbr.map(|v| (timestamp_value(v), ValueKind::Numeric)),
        "protocol" => text(&info.protocol),
        "playlist" => text(&info.playlist),
        "playlist_id" => id(&info.playlist_id),
        "playlist_title" => text(&info.playlist_title),
        "playlist_index" => info
            .playlist_index
            .map(|v| (v.to_string(), ValueKind::Numeric)),
        "n_entries" => info.n_entries.map(|v| (v.to_string(), ValueKind::Numeric)),
        "autonumber" => Some(("1".to_string(), ValueKind::Numeric)),
        "epoch" => {
            let now = std::time::SystemTime::now()
                .duration_since(std::time::UNIX_EPOCH)
                .map(|d| d.as_secs())
                .unwrap_or(0);
            Some((now.to_string(), ValueKind::Numeric))
        }
        _ => None,
    }
}

/// Port of `prepare_filename` for the MVP template subset.
pub fn prepare_filename(info: &VideoInfo, outtmpl: &str, na_placeholder: &str) -> Result<String> {
    let mut out = String::with_capacity(outtmpl.len());
    let mut i = 0;
    let bytes = outtmpl.as_bytes();

    while i < bytes.len() {
        match bytes[i] {
            b'%' if bytes.get(i + 1) == Some(&b'%') => {
                out.push('%');
                i += 2;
            }
            b'$' if bytes.get(i + 1) == Some(&b'$') => {
                out.push('$');
                i += 2;
            }
            b'%' => {
                let after = &outtmpl[i + 1..];
                let Some(tail) = after.strip_prefix('(') else {
                    return Err(Error::Usage(format!(
                        "Invalid output template: unexpected '%' in {outtmpl:?}"
                    )));
                };
                let Some(close) = tail.find(')') else {
                    return Err(Error::Usage(format!(
                        "Invalid output template: unterminated field in {outtmpl:?}"
                    )));
                };
                let field = &tail[..close];
                let after_field = &tail[close + 1..];
                let mut chars = after_field.chars();
                let conversion = chars.next().ok_or_else(|| {
                    Error::Usage(format!(
                        "Invalid output template: missing conversion for %({field}) in {outtmpl:?}"
                    ))
                })?;
                if !matches!(conversion, 's' | 'd' | 'i' | 'u') {
                    return Err(Error::Usage(format!(
                        "Unsupported output template conversion %({field}){conversion}"
                    )));
                }
                match field_value(info, field) {
                    Some((value, kind)) => {
                        let rendered = match kind {
                            ValueKind::Text => sanitize_filename(&value, false),
                            ValueKind::Id => sanitize_filename(&value, true),
                            ValueKind::Numeric => value,
                        };
                        out.push_str(&rendered);
                    }
                    None => out.push_str(na_placeholder),
                }
                let consumed = outtmpl[i + 1..].len() - chars.as_str().len();
                i += 1 + consumed;
            }
            _ => {
                let ch = outtmpl[i..].chars().next().unwrap_or('%');
                out.push(ch);
                i += ch.len_utf8();
            }
        }
    }

    Ok(out)
}

#[cfg(test)]
mod tests {
    use super::*;

    fn info() -> VideoInfo {
        let mut info = VideoInfo::new("abc123", "A & B: test/title");
        info.ext = Some("mp4".into());
        info.width = Some(1280);
        info.height = Some(720);
        info.uploader = Some("Some One".into());
        info
    }

    #[test]
    fn substitutes_and_sanitizes() {
        let name = prepare_filename(&info(), "%(title)s-%(id)s.%(ext)s", "NA").expect("template");
        assert_eq!(name, "A & B - test_title-abc123.mp4");
    }

    #[test]
    fn missing_fields_use_placeholder() {
        let name =
            prepare_filename(&info(), "%(uploader_id)s-%(duration)s", "NA").expect("template");
        assert_eq!(name, "NA-NA");
    }

    #[test]
    fn handles_percent_and_dollar_escapes() {
        let name = prepare_filename(&info(), "100%%-%(id)s$$.mp4", "NA").expect("template");
        assert_eq!(name, "100%-abc123$.mp4");
    }

    #[test]
    fn rejects_unsupported_syntax() {
        assert!(prepare_filename(&info(), "%(title)05d", "NA").is_err());
        assert!(prepare_filename(&info(), "%(title", "NA").is_err());
        assert!(prepare_filename(&info(), "abc %", "NA").is_err());
    }
}
