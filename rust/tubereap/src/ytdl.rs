//! Orchestration ported from `YoutubeDL.py`: process an info dict, merge the
//! selected format, render the `-F` table, print JSON and download the file.
//!
//! The MVP covers a single video per URL. Playlist expansion, merging
//! formats, `--exec`, postprocessors and progress rendering are out of scope.

use crate::cli::Cli;
use crate::downloader::HttpDownloader;
use crate::error::{Error, Result};
use crate::format_select::select_formats;
use crate::http::HttpClient;
use crate::model::{Format, Thumbnail, VideoInfo};
use crate::util::bytes::determine_ext;
use crate::util::template::prepare_filename;
use crate::util::url::url_basename;
use std::path::Path;

/// Default output template (`DEFAULT_OUTTMPL` in `utils.py`).
pub const DEFAULT_OUTTMPL: &str = "%(title)s-%(id)s.%(ext)s";

/// Program version shown by `--version`.
pub const VERSION: &str = env!("CARGO_PKG_VERSION");

fn protocol_for_url(url: &str) -> String {
    let scheme = url
        .split_once("://")
        .map(|(scheme, _)| scheme)
        .unwrap_or("http")
        .to_ascii_lowercase();
    let ext = determine_ext(url, "unknown_video");
    if ext == "m3u8" {
        "m3u8".to_string()
    } else if ext == "f4m" {
        "f4m".to_string()
    } else {
        scheme
    }
}

/// `YoutubeDL.format_resolution`.
pub fn format_resolution(format: &Format) -> String {
    if format.vcodec.as_deref() == Some("none") {
        return "audio only".to_string();
    }
    if let Some(resolution) = &format.resolution {
        return resolution.clone();
    }
    match (format.width, format.height) {
        (Some(width), Some(height)) => format!("{width}x{height}"),
        (None, Some(height)) => format!("{height}p"),
        (Some(width), None) => format!("{width}x?"),
        (None, None) => "unknown".to_string(),
    }
}

fn number(value: f64) -> String {
    if value.is_finite() && value.fract() == 0.0 {
        format!("{}", value as i64)
    } else {
        format!("{value}")
    }
}

fn simplified_codec(codec: Option<&str>, field: &str, format: &Format) -> Option<String> {
    let codec = codec?;
    if codec == "none" {
        return match field {
            "vcodec" if format.acodec.as_deref() == Some("none") => Some("images".to_string()),
            "acodec" if format.vcodec.as_deref() == Some("none") => None,
            "vcodec" => Some("audio only".to_string()),
            _ => Some("video only".to_string()),
        };
    }
    Some(codec.split('.').take(4).collect::<Vec<_>>().join("."))
}

/// `YoutubeDL._format_note` for the fields this MVP models.
pub fn format_note(format: &Format) -> String {
    let mut parts = Vec::new();
    if let Some(note) = &format.format_note {
        parts.push(note.clone());
    }
    if let Some(tbr) = format.tbr {
        parts.push(format!("{:>4}k", tbr as i64));
    }
    let mut res = Vec::new();
    if !parts.is_empty() {
        res.push(parts.join(" "));
    }
    if format
        .vcodec
        .as_deref()
        .map(|codec| codec != "none")
        .unwrap_or(false)
    {
        if let Some(codec) = simplified_codec(format.vcodec.as_deref(), "vcodec", format) {
            res.push(codec);
        }
    }
    if let Some(fps) = format.fps {
        res.push(format!("{}fps", number(fps)));
    }
    if let Some(codec) = simplified_codec(format.acodec.as_deref(), "acodec", format) {
        res.push(codec);
    }
    if let Some(filesize) = format.filesize {
        res.push(crate::util::bytes::format_bytes(Some(filesize)));
    }
    res.join(", ")
}

/// Port of `render_table`: every column except the last is padded to its
/// maximum width plus one.
pub fn render_table(header: &[&str], rows: &[Vec<String>]) -> String {
    let mut widths: Vec<usize> = header.iter().map(|value| value.chars().count()).collect();
    for row in rows {
        for (index, value) in row.iter().enumerate() {
            if index < widths.len() {
                widths[index] = widths[index].max(value.chars().count());
            }
        }
    }

    let render_row = |cells: &[String]| {
        let mut line = String::new();
        for (index, cell) in cells.iter().enumerate() {
            if index + 1 == cells.len() {
                line.push_str(cell);
            } else {
                let width = widths.get(index).copied().unwrap_or(0) + 1;
                line.push_str(&format!("{cell:<width$}"));
                // The Python format string joins the padded columns with a
                // space but concatenates the last column directly, so the
                // penultimate column has no separator after it.
                if index + 2 < cells.len() {
                    line.push(' ');
                }
            }
        }
        line
    };

    let header_cells: Vec<String> = header.iter().map(|value| value.to_string()).collect();
    let mut lines = vec![render_row(&header_cells)];
    for row in rows {
        lines.push(render_row(row));
    }
    lines.join("\n")
}

/// `YoutubeDL.list_formats` without the progress messages around it.
pub fn render_list_formats(info: &VideoInfo) -> String {
    let formats: Vec<Format> = if info.formats.is_empty() {
        vec![Format {
            format_id: info.format_id.clone(),
            url: info.url.clone().unwrap_or_default(),
            ext: info.ext.clone(),
            width: info.width,
            height: info.height,
            resolution: info.resolution.clone(),
            fps: info.fps,
            vcodec: info.vcodec.clone(),
            acodec: info.acodec.clone(),
            tbr: info.tbr,
            ..Format::default()
        }]
    } else {
        info.formats.clone()
    };

    let mut table: Vec<Vec<String>> = formats
        .iter()
        .filter(|format| {
            format
                .preference
                .map(|value| value >= -1000.0)
                .unwrap_or(true)
        })
        .map(|format| {
            vec![
                format
                    .format_id
                    .clone()
                    .unwrap_or_else(|| "default".to_string()),
                format
                    .ext
                    .clone()
                    .or_else(|| info.ext.clone())
                    .unwrap_or_else(|| "unknown".to_string()),
                format_resolution(format),
                format_note(format),
            ]
        })
        .collect();

    if formats.len() > 1 {
        if let Some(last) = table.last_mut() {
            if let Some(note) = last.last_mut() {
                if !note.is_empty() {
                    note.push(' ');
                }
                note.push_str("(best)");
            }
        }
    }

    let header = ["format code", "extension", "resolution", "note"];
    format!(
        "[info] Available formats for {}:\n{}",
        info.id,
        render_table(&header, &table)
    )
}

/// Extract and follow redirects until a video info dict comes back.
pub fn extract_video(http: &HttpClient, url: &str) -> Result<VideoInfo> {
    let mut current = url.to_string();
    for _ in 0..=5 {
        let is_vimeo = crate::extractor::vimeo::suitable(&current);
        match crate::extractor::extract(http, &current)? {
            crate::extractor::Extraction::Video(info) => {
                let mut info = *info;
                info.extractor = Some(if is_vimeo { "vimeo" } else { "generic" }.to_string());
                info.extractor_key = Some(if is_vimeo { "Vimeo" } else { "Generic" }.to_string());
                return Ok(info);
            }
            crate::extractor::Extraction::Redirect(next) => {
                current = next;
            }
        }
    }
    Err(Error::msg("too many redirects"))
}

/// Port of the relevant part of `process_video_result`: synthesize a format
/// from a top-level URL, fill defaults, sort, select, and merge.
pub fn process_info(info: &mut VideoInfo, format_spec: &str) -> Result<usize> {
    if info.formats.is_empty() {
        if let Some(url) = info.url.clone() {
            let ext = info
                .ext
                .clone()
                .or_else(|| Some(determine_ext(&url, "unknown_video").to_lowercase()));
            info.formats.push(Format {
                format_id: Some("0".to_string()),
                url,
                ext,
                width: info.width,
                height: info.height,
                resolution: info.resolution.clone(),
                fps: info.fps,
                vcodec: info.vcodec.clone(),
                acodec: info.acodec.clone(),
                tbr: info.tbr,
                ..Format::default()
            });
        }
    }
    if info.formats.is_empty() {
        return Err(Error::msg("No video formats found"));
    }

    for format in &mut info.formats {
        if format.ext.is_none() {
            format.ext = Some(determine_ext(&format.url, "unknown_video").to_lowercase());
        }
        if format.protocol.is_none() {
            format.protocol = Some(protocol_for_url(&format.url));
        }
        if format.format.is_none() {
            format.format = Some(format!(
                "{} - {}",
                format.format_id.clone().unwrap_or_else(|| "0".to_string()),
                format_resolution(format)
            ));
        }
    }
    crate::extractor::common::sort_formats(&mut info.formats);

    let selected = select_formats(&info.formats, format_spec)?;
    let chosen = *selected
        .last()
        .ok_or_else(|| Error::msg("No video formats found"))?;
    let format = info.formats[chosen].clone();
    info.apply_format(&format);

    if info.display_id.is_none() {
        info.display_id = Some(info.id.clone());
    }
    if info.fulltitle.is_none() {
        info.fulltitle = Some(info.title.clone());
    }
    if info.upload_date.is_none() {
        if let Some(timestamp) = info.timestamp {
            info.upload_date = Some(crate::extractor::common::upload_date(timestamp));
        }
    }
    if info.webpage_url_basename.is_none() {
        if let Some(webpage_url) = &info.webpage_url {
            info.webpage_url_basename = Some(url_basename(webpage_url));
        }
    }
    if info.thumbnails.is_empty() {
        if let Some(thumbnail) = &info.thumbnail {
            info.thumbnails.push(Thumbnail {
                url: thumbnail.clone(),
                id: Some("0".to_string()),
                ..Thumbnail::default()
            });
        }
    }
    Ok(selected.len())
}

fn download(info: &VideoInfo, outtmpl: &str, http: &HttpClient) -> Result<()> {
    let Some(url) = &info.url else {
        return Err(Error::msg("No URL to download"));
    };
    if info.protocol.as_deref() == Some("m3u8") || info.protocol.as_deref() == Some("f4m") {
        return Err(Error::msg(format!(
            "{} streams are outside this MVP's scope",
            info.protocol.clone().unwrap_or_default()
        )));
    }
    let filename = prepare_filename(info, outtmpl, "NA")?;
    let destination = Path::new(&filename);
    println!("[download] Destination: {filename}");
    let outcome = HttpDownloader::new(http).download(url, destination)?;
    println!(
        "[download] 100% of {} ({} bytes)",
        crate::util::bytes::format_bytes(Some(outcome.bytes)),
        outcome.bytes
    );
    Ok(())
}

/// Process every URL, printing errors like the Python CLI. Returns the
/// process exit status (1 if any URL failed).
pub fn run_cli(cli: &Cli) -> i32 {
    let http = HttpClient::new();
    let outtmpl = cli.output.as_deref().unwrap_or(DEFAULT_OUTTMPL);
    let format_spec = cli.format.as_deref().unwrap_or("best");
    let mut failed = false;

    for url in &cli.urls {
        let result = extract_video(&http, url).and_then(|mut info| {
            let selected = process_info(&mut info, format_spec)?;
            if selected > 1 && !cli.list_formats && !cli.dump_json {
                return Err(Error::msg(
                    "Downloading multiple formats is outside this MVP's scope",
                ));
            }
            if cli.list_formats {
                println!("{}", render_list_formats(&info));
            }
            if cli.dump_json {
                println!("{}", serde_json::to_string(&info)?);
            } else if !cli.list_formats {
                download(&info, outtmpl, &http)?;
            }
            Ok(())
        });
        if let Err(err) = result {
            eprintln!("ERROR: {err}");
            failed = true;
        }
    }

    if failed {
        1
    } else {
        0
    }
}

#[cfg(test)]
mod tests {
    use super::*;

    fn sample_info() -> VideoInfo {
        let mut info = VideoInfo::new("html5", "HTML5 sample");
        info.formats.push(Format {
            format_id: Some("720p".into()),
            url: "https://example.test/a.mp4".into(),
            ext: Some("mp4".into()),
            height: Some(720),
            ..Format::default()
        });
        info
    }

    #[test]
    fn lists_single_format_without_best_marker() {
        let info = sample_info();
        assert_eq!(
            render_list_formats(&info),
            "[info] Available formats for html5:\n\
             format code  extension  resolution note\n\
             720p         mp4        720p       "
        );
    }

    #[test]
    fn marks_last_of_multiple_formats() {
        let mut info = sample_info();
        info.formats.push(Format {
            format_id: Some("360p".into()),
            url: "https://example.test/b.mp4".into(),
            ext: Some("mp4".into()),
            height: Some(360),
            ..Format::default()
        });
        let table = render_list_formats(&info);
        assert!(table.ends_with("360p         mp4        360p       (best)"));
    }

    #[test]
    fn formats_notes_and_resolutions() {
        let format = Format {
            format_id: Some("http-720p".into()),
            url: "https://x/a.mp4".into(),
            ext: Some("mp4".into()),
            width: Some(1280),
            height: Some(720),
            fps: Some(25.0),
            tbr: Some(1600.0),
            ..Format::default()
        };
        assert_eq!(format_resolution(&format), "1280x720");
        assert_eq!(format_note(&format), "1600k, 25fps");

        let audio = Format {
            vcodec: Some("none".into()),
            height: Some(720),
            ..Format::default()
        };
        assert_eq!(format_resolution(&audio), "audio only");
    }

    #[test]
    fn process_synthesizes_default_format_and_fields() {
        let mut info = VideoInfo::new("sample", "Sample title");
        info.url = Some("https://example.test/a.mp4".into());
        info.timestamp = Some(1420070400.0);
        let selected = process_info(&mut info, "best").expect("process");
        assert_eq!(selected, 1);
        assert_eq!(info.format_id.as_deref(), Some("0"));
        assert_eq!(info.ext.as_deref(), Some("mp4"));
        assert_eq!(info.upload_date.as_deref(), Some("20150101"));
        assert_eq!(info.display_id.as_deref(), Some("sample"));
        assert_eq!(info.fulltitle.as_deref(), Some("Sample title"));
    }
}
