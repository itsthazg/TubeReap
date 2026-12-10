//! Downloader parity against request logs recorded from the Python build.
//!
//! The golden file records the GET sequence and final size for fresh,
//! resumed, ignored-Range, already-complete, mismatched-416 and retried
//! downloads. Fixture bytes are deterministic, so the test also checks the
//! final file contents.
//!
//! Regenerate with:
//!   PYTHONPATH=../youtube-dl-src python3 tools/gen_golden.py downloads \
//!     > rust/tubereap/tests/fixtures/golden/downloads.json

#[path = "support/mod.rs"]
mod support;

use tubereap::downloader::{DownloadOptions, HttpDownloader};
use tubereap::http::HttpClient;
use serde_json::Value;
use std::fs;
use std::path::PathBuf;
use std::sync::atomic::{AtomicU64, Ordering};

static COUNTER: AtomicU64 = AtomicU64::new(0);

struct TempDir(PathBuf);

impl TempDir {
    fn new() -> TempDir {
        let path = std::env::temp_dir().join(format!(
            "tubereap-golden-download-{}-{}",
            std::process::id(),
            COUNTER.fetch_add(1, Ordering::SeqCst)
        ));
        fs::create_dir_all(&path).expect("create temp dir");
        TempDir(path)
    }
}

impl Drop for TempDir {
    fn drop(&mut self) {
        let _ = fs::remove_dir_all(&self.0);
    }
}

fn golden() -> Value {
    let path = format!(
        "{}/tests/fixtures/golden/downloads.json",
        env!("CARGO_MANIFEST_DIR")
    );
    let raw = std::fs::read_to_string(path).expect("read downloads fixture");
    serde_json::from_str(&raw).expect("parse downloads fixture")
}

fn seed_part(part: &std::path::Path, spec: Option<&str>, sample: &[u8]) {
    match spec {
        Some("full") => fs::write(part, sample).expect("seed full part"),
        Some("first:1000") => fs::write(part, &sample[..1_000]).expect("seed part"),
        Some(zeros) if zeros.starts_with("zeros:") => {
            let length: usize = zeros["zeros:".len()..].parse().expect("zeros length");
            fs::write(part, vec![0u8; length]).expect("seed zeros");
        }
        None => {}
        Some(other) => panic!("unknown part spec {other}"),
    }
}

#[test]
fn downloader_matches_python_request_sequences() {
    let value = golden();
    let sample = support::sample_mp4();
    let server = support::FixtureServer::start();
    let http = HttpClient::new();

    for case in value["cases"].as_array().expect("cases") {
        let name = case["name"].as_str().expect("name");
        let path = case["path"].as_str().expect("path");
        let destination = TempDir::new();
        let output = destination.0.join("out.mp4");
        let part = PathBuf::from(format!("{}.part", output.display()));
        seed_part(&part, case["part"].as_str(), &sample);
        server.clear_requests();

        let downloader = HttpDownloader::with_options(&http, DownloadOptions { retries: 2 });
        let result = downloader.download(&server.url(path), &output);
        let expected_success = case["success"].as_bool().expect("success");
        assert_eq!(result.is_ok(), expected_success, "{name}: {result:?}");

        if let Ok(outcome) = result {
            assert_eq!(
                Some(outcome.bytes),
                case["bytes"].as_u64(),
                "{name}: byte count"
            );
            assert_eq!(
                fs::read(&output).expect("output"),
                sample,
                "{name}: contents"
            );
        }
        assert_eq!(
            case["part_left"].as_bool().expect("part_left"),
            part.exists(),
            "{name}: part file"
        );

        let recorded: Vec<Option<String>> = server
            .requests()
            .into_iter()
            .filter(|request| request.method == "GET")
            .map(|request| request.range)
            .collect();
        let expected: Vec<Option<String>> = case["ranges"]
            .as_array()
            .expect("ranges")
            .iter()
            .map(|range| range.as_str().map(str::to_string))
            .collect();
        assert_eq!(recorded, expected, "{name}: GET ranges");
    }
}
