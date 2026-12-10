//! HTTP downloader with `.part` files, resume and retries.
//!
//! Ported from `youtube_dl/downloader/http.py` for the MVP: one URL at a
//! time, no chunked requests, no rate limiting, no progress hook. Behavior
//! kept from the source:
//!
//! - the temporary file is `<destination>.part`;
//! - an existing `.part` is resumed with `Range: bytes=<len>-`;
//! - `Content-Range` must say the server started where we asked;
//! - a server that ignores `Range` (status 200) is handled by rewriting the
//!   `.part` from the start;
//! - `416` triggers a full-length check, then either a rename (already
//!   complete) or a fresh download;
//! - short reads/5xx responses are retried (default 10 attempts).

use crate::error::{Error, Result};
use crate::http::{HttpClient, USER_AGENT};
use std::fs::OpenOptions;
use std::io::{Read, Write};
use std::path::{Path, PathBuf};

/// Downloader tuning. `retries` counts retries after the first attempt.
#[derive(Debug, Clone, Copy)]
pub struct DownloadOptions {
    pub retries: u32,
}

impl Default for DownloadOptions {
    fn default() -> Self {
        DownloadOptions { retries: 10 }
    }
}

/// Result of a successful download.
#[derive(Debug, Clone, PartialEq, Eq)]
pub struct DownloadOutcome {
    pub bytes: u64,
    pub resumed_from: u64,
    pub already_complete: bool,
}

/// Streaming HTTP downloader.
pub struct HttpDownloader<'a> {
    http: &'a HttpClient,
    options: DownloadOptions,
}

enum AttemptError {
    Retry(Error),
    Fatal(Error),
}

impl From<std::io::Error> for AttemptError {
    fn from(err: std::io::Error) -> Self {
        AttemptError::Fatal(Error::Io(err))
    }
}

fn part_path(destination: &Path) -> PathBuf {
    let mut name = destination.as_os_str().to_os_string();
    name.push(".part");
    PathBuf::from(name)
}

fn file_len(path: &Path) -> u64 {
    std::fs::metadata(path).map(|meta| meta.len()).unwrap_or(0)
}

fn truncate(path: &Path) -> Result<()> {
    OpenOptions::new()
        .write(true)
        .truncate(true)
        .open(path)
        .map(|_| ())
        .map_err(Error::Io)
}

/// Parse `bytes START-END/TOTAL` or `bytes START-END/*`.
fn response_len(response: &ureq::Response) -> Option<u64> {
    response
        .header("Content-Length")
        .and_then(|value| value.trim().parse().ok())
}

fn parse_content_range(value: &str) -> Option<(u64, Option<u64>)> {
    let rest = value.trim().strip_prefix("bytes")?.trim_start();
    let (range, total) = rest.split_once('/')?;
    let start = range.split('-').next()?.trim().parse().ok()?;
    let total = if total.trim() == "*" {
        None
    } else {
        Some(total.trim().parse().ok()?)
    };
    Some((start, total))
}

impl<'a> HttpDownloader<'a> {
    pub fn new(http: &'a HttpClient) -> Self {
        HttpDownloader {
            http,
            options: DownloadOptions::default(),
        }
    }

    pub fn with_options(http: &'a HttpClient, options: DownloadOptions) -> Self {
        HttpDownloader { http, options }
    }

    /// Download `url` to `destination`, resuming from `destination.part`.
    pub fn download(&self, url: &str, destination: &Path) -> Result<DownloadOutcome> {
        let part = part_path(destination);
        if let Some(parent) = destination.parent() {
            if !parent.as_os_str().is_empty() {
                std::fs::create_dir_all(parent)?;
            }
        }

        let mut last_error: Option<Error> = None;
        for attempt in 0..=self.options.retries {
            match self.attempt(url, destination, &part) {
                Ok(outcome) => return Ok(outcome),
                Err(AttemptError::Fatal(err)) => return Err(err),
                Err(AttemptError::Retry(err)) => {
                    last_error = Some(err);
                    if attempt == self.options.retries {
                        break;
                    }
                }
            }
        }
        Err(last_error.unwrap_or_else(|| {
            Error::Http(format!("giving up after {} retries", self.options.retries))
        }))
    }

    fn attempt(
        &self,
        url: &str,
        destination: &Path,
        part: &Path,
    ) -> std::result::Result<DownloadOutcome, AttemptError> {
        let mut resume = file_len(part);
        // At most one restart: a 416 restart or an invalid 206.
        for _ in 0..2 {
            let mut request = self
                .http
                .agent()
                .get(url)
                .set("User-Agent", USER_AGENT)
                .set("Accept-Encoding", "identity");
            if resume > 0 {
                request = request.set("Range", &format!("bytes={resume}-"));
            }

            let response = match request.call() {
                Ok(response) => response,
                Err(ureq::Error::Status(416, _)) => {
                    let full = self.full_get(url)?;
                    if is_already_complete(resume, response_len(&full)) {
                        std::fs::rename(part, destination)
                            .map_err(|err| AttemptError::Fatal(Error::Io(err)))?;
                        return Ok(DownloadOutcome {
                            bytes: resume,
                            resumed_from: resume,
                            already_complete: true,
                        });
                    }
                    // The full response is reused as the restarted download,
                    // exactly like the Python downloader.
                    truncate(part).map_err(AttemptError::Fatal)?;
                    resume = 0;
                    full
                }
                Err(ureq::Error::Status(code, _)) if (500..600).contains(&code) => {
                    return Err(AttemptError::Retry(Error::Http(format!(
                        "HTTP Error {code}: {url}"
                    ))));
                }
                Err(ureq::Error::Status(code, _)) => {
                    return Err(AttemptError::Fatal(Error::Http(format!(
                        "HTTP Error {code}: {url}"
                    ))));
                }
                Err(ureq::Error::Transport(err)) => {
                    return Err(AttemptError::Retry(Error::Http(format!(
                        "network error: {err}"
                    ))));
                }
            };

            let status = response.status();
            if status != 200 && status != 206 {
                return Err(AttemptError::Fatal(Error::Http(format!(
                    "unexpected HTTP status {status}: {url}"
                ))));
            }

            let mut append = false;
            let mut resume_base = resume;
            let expected_total: Option<u64>;

            if status == 206 {
                if resume > 0 {
                    let valid = response
                        .header("Content-Range")
                        .and_then(parse_content_range)
                        .filter(|(start, _)| *start == resume);
                    match valid {
                        Some((_, total)) => {
                            append = true;
                            expected_total = total;
                        }
                        None => {
                            // A partial response that does not say where it
                            // starts cannot be appended safely.
                            truncate(part).map_err(AttemptError::Fatal)?;
                            resume = 0;
                            continue;
                        }
                    }
                } else {
                    expected_total = response
                        .header("Content-Range")
                        .and_then(parse_content_range)
                        .and_then(|(_, total)| total);
                }
            } else {
                // Server ignored Range (or this was a fresh request): rewrite
                // from the start.
                resume_base = 0;
                expected_total = response_len(&response);
            }

            let mut file = if append {
                OpenOptions::new().append(true).create(true).open(part)
            } else {
                OpenOptions::new()
                    .write(true)
                    .create(true)
                    .truncate(true)
                    .open(part)
            }
            .map_err(AttemptError::from)?;

            let mut reader = response.into_reader();
            let mut buffer = vec![0u8; 64 * 1024];
            let mut total = resume_base;
            loop {
                match reader.read(&mut buffer) {
                    Ok(0) => break,
                    Ok(read) => {
                        file.write_all(&buffer[..read])
                            .map_err(AttemptError::from)?;
                        total += read as u64;
                    }
                    Err(err) => {
                        // Flush what we have; the next attempt resumes from
                        // the `.part` size.
                        let _ = file.flush();
                        return Err(AttemptError::Retry(Error::Io(err)));
                    }
                }
            }
            file.flush().map_err(AttemptError::from)?;
            drop(file);

            if let Some(expected) = expected_total {
                if total != expected {
                    return Err(AttemptError::Retry(Error::ContentTooShort {
                        downloaded: total,
                        expected,
                    }));
                }
            }

            std::fs::rename(part, destination)
                .map_err(|err| AttemptError::Fatal(Error::Io(err)))?;
            return Ok(DownloadOutcome {
                bytes: total,
                resumed_from: resume_base,
                already_complete: false,
            });
        }

        Err(AttemptError::Fatal(Error::Http(format!(
            "unable to restart download for {url}"
        ))))
    }

    fn full_get(&self, url: &str) -> std::result::Result<ureq::Response, AttemptError> {
        match self
            .http
            .agent()
            .get(url)
            .set("User-Agent", USER_AGENT)
            .set("Accept-Encoding", "identity")
            .call()
        {
            Ok(response) => Ok(response),
            Err(ureq::Error::Status(code, _)) if (500..600).contains(&code) => Err(
                AttemptError::Retry(Error::Http(format!("HTTP Error {code}: {url}"))),
            ),
            Err(ureq::Error::Status(code, _)) => Err(AttemptError::Fatal(Error::Http(format!(
                "HTTP Error {code}: {url}"
            )))),
            Err(ureq::Error::Transport(err)) => Err(AttemptError::Retry(Error::Http(format!(
                "network error: {err}"
            )))),
        }
    }
}

fn is_already_complete(resume: u64, content_length: Option<u64>) -> bool {
    // youtube-dl allows ±100 bytes because some servers change the size
    // slightly between requests (see issue #175).
    content_length
        .map(|length| resume.saturating_sub(100) < length && length < resume + 100)
        .unwrap_or(false)
}

#[cfg(test)]
mod tests {
    use super::*;

    #[test]
    fn parses_content_range() {
        assert_eq!(parse_content_range("bytes 0-99/200"), Some((0, Some(200))));
        assert_eq!(parse_content_range("bytes 100-199/*"), Some((100, None)));
        assert_eq!(parse_content_range("items 0-1/2"), None);
        assert_eq!(parse_content_range("bytes x-y/z"), None);
    }

    #[test]
    fn part_name_appends_suffix() {
        assert_eq!(
            part_path(Path::new("/tmp/video.mp4")),
            PathBuf::from("/tmp/video.mp4.part")
        );
    }
}
