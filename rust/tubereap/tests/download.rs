//! Downloader behavior against the fixture server: resume, ignored Range,
//! 416 handling and retries.

#[path = "support/mod.rs"]
mod support;

use tubereap::downloader::{DownloadOptions, HttpDownloader};
use tubereap::http::HttpClient;
use std::fs;
use std::path::{Path, PathBuf};
use std::sync::atomic::{AtomicU64, Ordering};

static COUNTER: AtomicU64 = AtomicU64::new(0);

struct TempDir(PathBuf);

impl TempDir {
    fn new() -> TempDir {
        let path = std::env::temp_dir().join(format!(
            "tubereap-download-{}-{}",
            std::process::id(),
            COUNTER.fetch_add(1, Ordering::SeqCst)
        ));
        fs::create_dir_all(&path).expect("create temp dir");
        TempDir(path)
    }

    fn join(&self, name: &str) -> PathBuf {
        self.0.join(name)
    }
}

impl Drop for TempDir {
    fn drop(&mut self) {
        let _ = fs::remove_dir_all(&self.0);
    }
}

fn part_of(destination: &Path) -> PathBuf {
    PathBuf::from(format!("{}.part", destination.display()))
}

#[test]
fn downloads_a_new_file() {
    let server = support::FixtureServer::start();
    let dir = TempDir::new();
    let destination = dir.join("sample.mp4");
    let http = HttpClient::new();

    let outcome = HttpDownloader::new(&http)
        .download(&server.url("/media/sample.mp4"), &destination)
        .expect("download");

    assert_eq!(outcome.bytes, 102_400);
    assert_eq!(outcome.resumed_from, 0);
    assert!(!outcome.already_complete);
    assert_eq!(fs::read(&destination).expect("file"), support::sample_mp4());
    assert!(!part_of(&destination).exists());

    let requests = server.requests();
    assert_eq!(requests.len(), 1);
    assert_eq!(requests[0].method, "GET");
    assert_eq!(requests[0].range, None);
}

#[test]
fn resumes_from_part_file() {
    let server = support::FixtureServer::start();
    let dir = TempDir::new();
    let destination = dir.join("sample.mp4");
    let part = part_of(&destination);
    let full = support::sample_mp4();
    fs::write(&part, &full[..1_000]).expect("seed part");
    let http = HttpClient::new();

    let outcome = HttpDownloader::new(&http)
        .download(&server.url("/media/sample.mp4"), &destination)
        .expect("download");

    assert_eq!(outcome.bytes, 102_400);
    assert_eq!(outcome.resumed_from, 1_000);
    assert_eq!(fs::read(&destination).expect("file"), full);
    assert!(!part.exists());

    let requests = server.requests();
    assert_eq!(requests.len(), 1);
    assert_eq!(requests[0].range.as_deref(), Some("bytes=1000-"));
}

#[test]
fn restarts_when_server_ignores_range() {
    let server = support::FixtureServer::start();
    let dir = TempDir::new();
    let destination = dir.join("sample.mp4");
    let part = part_of(&destination);
    let full = support::sample_mp4();
    fs::write(&part, &full[..1_000]).expect("seed part");
    let http = HttpClient::new();

    let outcome = HttpDownloader::new(&http)
        .download(&server.url("/norange/sample.mp4"), &destination)
        .expect("download");

    assert_eq!(outcome.bytes, 102_400);
    assert_eq!(outcome.resumed_from, 0);
    assert_eq!(fs::read(&destination).expect("file"), full);

    let requests = server.requests();
    assert_eq!(requests.len(), 1);
    assert_eq!(requests[0].range.as_deref(), Some("bytes=1000-"));
}

#[test]
fn treats_416_as_already_complete() {
    let server = support::FixtureServer::start();
    let dir = TempDir::new();
    let destination = dir.join("sample.mp4");
    let part = part_of(&destination);
    let full = support::sample_mp4();
    fs::write(&part, &full).expect("seed part");
    let http = HttpClient::new();

    let outcome = HttpDownloader::new(&http)
        .download(&server.url("/media/sample.mp4"), &destination)
        .expect("download");

    assert!(outcome.already_complete);
    assert_eq!(outcome.bytes, 102_400);
    assert_eq!(fs::read(&destination).expect("file"), full);
    assert!(!part.exists());

    let requests = server.requests();
    assert_eq!(requests.len(), 2);
    assert_eq!(requests[0].range.as_deref(), Some("bytes=102400-"));
    assert_eq!(requests[1].range, None);
}

#[test]
fn wrong_length_after_416_redownloads() {
    let server = support::FixtureServer::start();
    let dir = TempDir::new();
    let destination = dir.join("sample.mp4");
    let part = part_of(&destination);
    let full = support::sample_mp4();
    fs::write(&part, vec![0u8; 200_000]).expect("seed part");
    let http = HttpClient::new();

    let outcome = HttpDownloader::new(&http)
        .download(&server.url("/media/sample.mp4"), &destination)
        .expect("download");

    assert!(!outcome.already_complete);
    assert_eq!(outcome.bytes, 102_400);
    assert_eq!(fs::read(&destination).expect("file"), full);

    let requests = server.requests();
    assert_eq!(requests.len(), 2);
    assert_eq!(requests[0].range.as_deref(), Some("bytes=200000-"));
    assert_eq!(requests[1].range, None);
}

#[test]
fn retries_server_errors() {
    let server = support::FixtureServer::start();
    let dir = TempDir::new();
    let destination = dir.join("sample.mp4");
    let http = HttpClient::new();
    let downloader = HttpDownloader::with_options(&http, DownloadOptions { retries: 1 });

    let outcome = downloader
        .download(&server.url("/retry/sample.mp4"), &destination)
        .expect("download");

    assert_eq!(outcome.bytes, 102_400);
    assert_eq!(fs::read(&destination).expect("file"), support::sample_mp4());
    assert_eq!(server.requests().len(), 2);
}

#[test]
fn reports_missing_urls_without_retrying() {
    let server = support::FixtureServer::start();
    let dir = TempDir::new();
    let destination = dir.join("missing.mp4");
    let http = HttpClient::new();
    let downloader = HttpDownloader::with_options(&http, DownloadOptions { retries: 3 });

    let error = downloader
        .download(&server.url("/missing"), &destination)
        .expect_err("404 must fail");
    assert!(error.to_string().contains("404"), "{error}");
    assert!(!destination.exists());
    assert_eq!(server.requests().len(), 1);
}
