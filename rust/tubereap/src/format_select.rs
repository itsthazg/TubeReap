//! Format selection from `YoutubeDL.build_format_selector`.
//!
//! MVP subset: `best`, `worst`, `bestvideo`, `worstvideo`, `bestaudio`,
//! `worstaudio`, `all`, a known extension, or an exact format id. Merge
//! expressions, filters and `/` choices are rejected with a clear error.

use crate::error::{Error, Result};
use crate::model::{Format, VideoInfo};

/// Known extension order used by youtube-dl's single-selector branch.
const EXTENSIONS: &[&str] = &[
    "mp4", "flv", "webm", "3gp", "m4a", "mp3", "ogg", "aac", "wav",
];

fn vcodec_is_none(format: &Format) -> bool {
    format.vcodec.as_deref() == Some("none")
}

fn acodec_is_none(format: &Format) -> bool {
    format.acodec.as_deref() == Some("none")
}

fn has_audio_and_video(format: &Format) -> bool {
    !vcodec_is_none(format) && !acodec_is_none(format)
}

fn incomplete_formats(formats: &[Format]) -> bool {
    let all_video_only = !formats.is_empty()
        && formats
            .iter()
            .all(|f| !vcodec_is_none(f) && acodec_is_none(f));
    let all_audio_only = !formats.is_empty()
        && formats
            .iter()
            .all(|f| vcodec_is_none(f) && !acodec_is_none(f));
    all_video_only || all_audio_only
}

fn not_available() -> Error {
    Error::msg("requested format not available")
}

/// Validate the MVP subset and return indexes of the selected formats.
pub fn select_formats(formats: &[Format], spec: &str) -> Result<Vec<usize>> {
    if spec.is_empty() {
        return Err(Error::Usage("Invalid format specification: empty".into()));
    }
    if spec
        .chars()
        .any(|c| matches!(c, '+' | '[' | ']' | '/' | ',' | '(' | ')'))
    {
        return Err(Error::Usage(format!(
            "Invalid format specification: unsupported syntax in {spec:?}"
        )));
    }

    if spec == "all" {
        return Ok((0..formats.len()).collect());
    }
    if formats.is_empty() {
        return Err(not_available());
    }

    let matching: Vec<usize> = match spec {
        "best" | "worst" => {
            let audiovideo: Vec<usize> = formats
                .iter()
                .enumerate()
                .filter(|(_, f)| has_audio_and_video(f))
                .map(|(i, _)| i)
                .collect();
            if !audiovideo.is_empty() {
                audiovideo
            } else if incomplete_formats(formats) {
                (0..formats.len()).collect()
            } else {
                return Err(not_available());
            }
        }
        "bestaudio" | "worstaudio" => formats
            .iter()
            .enumerate()
            .filter(|(_, f)| vcodec_is_none(f))
            .map(|(i, _)| i)
            .collect(),
        "bestvideo" | "worstvideo" => formats
            .iter()
            .enumerate()
            .filter(|(_, f)| acodec_is_none(f))
            .map(|(i, _)| i)
            .collect(),
        extension if EXTENSIONS.contains(&extension) => formats
            .iter()
            .enumerate()
            .filter(|(_, f)| f.ext.as_deref() == Some(extension))
            .map(|(i, _)| i)
            .collect(),
        format_id => formats
            .iter()
            .enumerate()
            .filter(|(_, f)| f.format_id.as_deref() == Some(format_id))
            .map(|(i, _)| i)
            .collect(),
    };

    if matching.is_empty() {
        return Err(not_available());
    }
    let chosen = match spec {
        "best" | "bestaudio" | "bestvideo" => *matching.last().ok_or_else(not_available)?,
        "worst" | "worstaudio" | "worstvideo" => matching[0],
        _ => *matching.last().ok_or_else(not_available)?,
    };
    Ok(vec![chosen])
}

/// Select from a whole info dict.
pub fn select(info: &VideoInfo, spec: &str) -> Result<Vec<Format>> {
    select_formats(&info.formats, spec).map(|indexes| {
        indexes
            .into_iter()
            .filter_map(|i| info.formats.get(i).cloned())
            .collect()
    })
}

#[cfg(test)]
mod tests {
    use super::*;

    fn format(id: &str, ext: &str, vcodec: Option<&str>, acodec: Option<&str>) -> Format {
        Format {
            format_id: Some(id.into()),
            url: format!("https://x/{id}.{ext}"),
            ext: Some(ext.into()),
            vcodec: vcodec.map(str::to_string),
            acodec: acodec.map(str::to_string),
            ..Format::default()
        }
    }

    fn mixed() -> Vec<Format> {
        vec![
            format("a", "webm", Some("none"), Some("opus")),
            format("b", "mp4", Some("avc1"), Some("none")),
            format("c", "mp4", Some("avc1"), Some("aac")),
            format("d", "webm", Some("vp9"), Some("none")),
            format("e", "m4a", Some("none"), Some("aac")),
        ]
    }

    #[test]
    fn selects_by_quality() {
        assert_eq!(select_formats(&mixed(), "best").expect("best"), vec![2]);
        assert_eq!(select_formats(&mixed(), "worst").expect("worst"), vec![2]);
        assert_eq!(
            select_formats(&mixed(), "bestvideo").expect("bestvideo"),
            vec![3]
        );
        assert_eq!(
            select_formats(&mixed(), "worstvideo").expect("worstvideo"),
            vec![1]
        );
        assert_eq!(
            select_formats(&mixed(), "bestaudio").expect("bestaudio"),
            vec![4]
        );
        assert_eq!(
            select_formats(&mixed(), "worstaudio").expect("worstaudio"),
            vec![0]
        );
    }

    #[test]
    fn selects_by_extension_and_id() {
        assert_eq!(select_formats(&mixed(), "mp4").expect("mp4"), vec![2]);
        assert_eq!(select_formats(&mixed(), "webm").expect("webm"), vec![3]);
        assert_eq!(select_formats(&mixed(), "a").expect("id"), vec![0]);
        assert_eq!(select_formats(&mixed(), "all").expect("all").len(), 5);
    }

    #[test]
    fn rejects_unsupported_syntax_and_missing_formats() {
        assert!(select_formats(&mixed(), "best+worst").is_err());
        assert!(select_formats(&mixed(), "best[height>500]").is_err());
        assert!(select_formats(&mixed(), "missing").is_err());
        assert!(select_formats(&mixed(), "").is_err());
    }

    #[test]
    fn falls_back_for_incomplete_format_sets() {
        let audio_only = vec![
            format("a", "webm", Some("none"), Some("opus")),
            format("e", "m4a", Some("none"), Some("aac")),
        ];
        assert_eq!(select_formats(&audio_only, "best").expect("best"), vec![1]);
        assert_eq!(
            select_formats(&audio_only, "worst").expect("worst"),
            vec![0]
        );
    }
}
