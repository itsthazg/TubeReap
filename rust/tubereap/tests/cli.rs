//! End-to-end CLI behavior: option handling, `-F`, `--dump-json`, default
//! output templates and a download with resume.

#[path = "support/mod.rs"]
mod support;

use serde_json::Value;
use std::fs;
use std::process::Command;

fn binary() -> &'static str {
    env!("CARGO_BIN_EXE_tubereap")
}

fn golden_extractors() -> Value {
    let path = format!(
        "{}/tests/fixtures/golden/extractors.json",
        env!("CARGO_MANIFEST_DIR")
    );
    let raw = fs::read_to_string(path).expect("read extractors fixture");
    serde_json::from_str(&raw).expect("parse extractors fixture")
}

#[test]
fn help_version_and_usage_errors() {
    let help = Command::new(binary()).arg("--help").output().expect("help");
    assert!(help.status.success());
    let text = String::from_utf8_lossy(&help.stdout);
    assert!(text.contains("Usage: tubereap"), "{text}");

    let version = Command::new(binary())
        .arg("--version")
        .output()
        .expect("version");
    assert!(version.status.success());
    assert_eq!(
        String::from_utf8_lossy(&version.stdout).trim(),
        env!("CARGO_PKG_VERSION")
    );

    let bogus = Command::new(binary())
        .arg("--bogus")
        .output()
        .expect("bogus");
    assert_eq!(bogus.status.code(), Some(2));
    assert!(String::from_utf8_lossy(&bogus.stderr).contains("no such option"));

    let missing = Command::new(binary()).output().expect("no args");
    assert_eq!(missing.status.code(), Some(2));
    assert!(String::from_utf8_lossy(&missing.stderr).contains("at least one URL"));
}

#[test]
fn list_formats_matches_python_table() {
    let server = support::FixtureServer::start();
    let golden = golden_extractors();
    let expected = golden["cases"]
        .as_array()
        .expect("cases")
        .iter()
        .find(|case| case["path"] == "/page/html5.html")
        .and_then(|case| case["list_formats"].as_str())
        .expect("html5 -F golden");

    let output = Command::new(binary())
        .args(["-F"])
        .arg(server.url("/page/html5.html"))
        .output()
        .expect("run -F");
    assert!(output.status.success(), "{output:?}");
    assert_eq!(
        String::from_utf8_lossy(&output.stdout).trim_end_matches('\n'),
        expected
    );
}

#[test]
fn dump_json_contains_processed_fields() {
    let server = support::FixtureServer::start();
    let output = Command::new(binary())
        .args(["--dump-json"])
        .arg(server.url("/page/html5.html"))
        .output()
        .expect("run --dump-json");
    assert!(output.status.success(), "{output:?}");

    let info: Value = serde_json::from_slice(&output.stdout).expect("valid JSON");
    assert_eq!(info["id"], "html5");
    assert_eq!(info["title"], "HTML5 sample");
    assert_eq!(info["ext"], "mp4");
    assert_eq!(info["format_id"], "720p");
    assert_eq!(info["height"], 720);
    assert_eq!(info["extractor"], "generic");
    assert_eq!(info["extractor_key"], "Generic");
    assert_eq!(info["display_id"], "html5");
    assert_eq!(info["fulltitle"], "HTML5 sample");
    assert_eq!(info["webpage_url_basename"], "html5.html");
    assert_eq!(info["playlist_index"], 1);
    assert_eq!(info["n_entries"], 1);
    assert_eq!(info["formats"][0]["url"], server.url("/media/sample.mp4"));
}

#[test]
fn dump_json_for_direct_media_has_timestamp_and_date() {
    let server = support::FixtureServer::start();
    let output = Command::new(binary())
        .args(["-j"])
        .arg(server.url("/media/sample.mp4"))
        .output()
        .expect("run -j");
    assert!(output.status.success(), "{output:?}");

    let info: Value = serde_json::from_slice(&output.stdout).expect("valid JSON");
    assert_eq!(info["id"], "sample");
    assert_eq!(info["title"], "sample");
    assert_eq!(info["direct"], true);
    assert_eq!(info["ext"], "mp4");
    assert_eq!(info["format_id"], "mp4");
    assert_eq!(info["timestamp"], 1420070400.0);
    assert_eq!(info["upload_date"], "20150101");
}

#[test]
fn errors_use_exit_code_one() {
    let plain = Command::new(binary())
        .arg("not a url")
        .output()
        .expect("invalid url");
    assert_eq!(plain.status.code(), Some(1));
    let stderr = String::from_utf8_lossy(&plain.stderr);
    assert!(stderr.contains("is not a valid URL"), "{stderr}");

    let server = support::FixtureServer::start();
    let unsupported = Command::new(binary())
        .arg(server.url("/page/plain.html"))
        .output()
        .expect("plain page");
    assert_eq!(unsupported.status.code(), Some(1));
    assert!(String::from_utf8_lossy(&unsupported.stderr).contains("Unsupported URL"));

    let format = Command::new(binary())
        .args(["-f", "nope"])
        .arg(server.url("/page/html5.html"))
        .output()
        .expect("bad format");
    assert_eq!(format.status.code(), Some(1));
    assert!(
        String::from_utf8_lossy(&format.stderr).contains("requested format not available"),
        "{:?}",
        format
    );
}

#[test]
fn downloads_with_default_template_and_resumes() {
    let server = support::FixtureServer::start();
    let dir = support::TempDir::new();
    let sample = support::sample_mp4();

    let first = Command::new(binary())
        .arg(server.url("/page/html5.html"))
        .current_dir(&dir.0)
        .output()
        .expect("download");
    assert!(first.status.success(), "{first:?}");
    let destination = dir.join("HTML5 sample-html5.mp4");
    assert_eq!(fs::read(&destination).expect("downloaded file"), sample);
    assert!(!dir.join("HTML5 sample-html5.mp4.part").exists());

    fs::remove_file(&destination).expect("remove file");
    fs::write(dir.join("HTML5 sample-html5.mp4.part"), &sample[..1_000]).expect("seed part");
    server.clear_requests();

    let second = Command::new(binary())
        .arg(server.url("/page/html5.html"))
        .current_dir(&dir.0)
        .output()
        .expect("resume download");
    assert!(second.status.success(), "{second:?}");
    assert_eq!(fs::read(&destination).expect("downloaded file"), sample);

    let media_request = server
        .requests()
        .into_iter()
        .find(|request| request.path == "/media/sample.mp4")
        .expect("media request");
    assert_eq!(media_request.range.as_deref(), Some("bytes=1000-"));
}

#[test]
fn output_template_is_used() {
    let server = support::FixtureServer::start();
    let dir = support::TempDir::new();
    let output = Command::new(binary())
        .args(["-o", "%(id)s.%(ext)s"])
        .arg(server.url("/media/sample.mp4"))
        .current_dir(&dir.0)
        .output()
        .expect("download");
    assert!(output.status.success(), "{output:?}");
    assert_eq!(
        fs::read(dir.join("sample.mp4")).expect("file"),
        support::sample_mp4()
    );
}
