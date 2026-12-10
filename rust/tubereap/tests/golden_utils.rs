//! Parity tests against fixtures generated from the pinned youtube-dl source.
//!
//! Regenerate with:
//!   PYTHONPATH=../youtube-dl-src python3 tools/gen_golden.py utils \
//!     > rust/tubereap/tests/fixtures/golden/utils.json

use tubereap::model::VideoInfo;
use tubereap::util::{bytes, filename, template, text, url};
use serde_json::Value;

fn golden(name: &str) -> Value {
    let path = format!(
        "{}/tests/fixtures/golden/{name}.json",
        env!("CARGO_MANIFEST_DIR")
    );
    let raw = std::fs::read_to_string(&path).expect("read golden fixture");
    serde_json::from_str(&raw).expect("parse golden fixture")
}

fn assert_string_cases(value: &Value, key: &str, run: impl Fn(&str) -> String) {
    let cases = value[key].as_array().expect("case array");
    assert!(!cases.is_empty(), "{key} has no cases");
    for case in cases {
        let input = case["input"].as_str().expect("input");
        let expected = case["output"].as_str().expect("output");
        assert_eq!(run(input), expected, "{key}: input {input:?}");
    }
}

#[test]
fn text_helpers_match_python() {
    let value = golden("utils");
    assert_string_cases(&value, "unescape_html", text::unescape_html);
    assert_string_cases(&value, "clean_html", text::clean_html);
}

#[test]
fn filename_sanitizer_matches_python() {
    let value = golden("utils");
    let cases = value["sanitize_filename"].as_array().expect("cases");
    for case in cases {
        let input = case["input"].as_str().expect("input");
        let is_id = case["is_id"].as_bool().expect("is_id");
        let expected = case["output"].as_str().expect("output");
        assert_eq!(
            filename::sanitize_filename(input, is_id),
            expected,
            "sanitize_filename({input:?}, is_id={is_id})"
        );
    }
}

#[test]
fn byte_and_time_formatting_matches_python() {
    let value = golden("utils");
    for case in value["format_bytes"].as_array().expect("bytes") {
        let input = case["input"].as_u64();
        let expected = case["output"].as_str().expect("output");
        assert_eq!(bytes::format_bytes(input), expected);
    }
    for case in value["format_seconds"].as_array().expect("seconds") {
        let input = case["input"].as_i64().expect("input");
        let expected = case["output"].as_str().expect("output");
        assert_eq!(bytes::format_seconds(input), expected);
    }
}

#[test]
fn extension_and_url_helpers_match_python() {
    let value = golden("utils");
    assert_string_cases(&value, "determine_ext", |input| {
        bytes::determine_ext(input, "unknown_video")
    });
    assert_string_cases(&value, "sanitize_url", url::sanitize_url);
    assert_string_cases(&value, "url_basename", url::url_basename);

    for case in value["urljoin"].as_array().expect("urljoin") {
        let base = case["base"].as_str().expect("base");
        let path = case["path"].as_str().expect("path");
        let expected = case["output"].as_str();
        assert_eq!(url::urljoin(Some(base), Some(path)).as_deref(), expected);
    }
}

fn fixture_info() -> VideoInfo {
    let mut info = VideoInfo::new("abc123", "A & B: test/title");
    info.ext = Some("mp4".into());
    info.width = Some(1280);
    info.height = Some(720);
    info.uploader = Some("Some One".into());
    info.uploader_id = Some("some_one".into());
    info.duration = Some(62);
    info.timestamp = Some(1420070400.0);
    info.format_id = Some("http-720p".into());
    info.webpage_url = Some("https://example.test/v/abc123".into());
    info.n_entries = Some(1);
    info.playlist_index = Some(1);
    info
}

#[test]
fn output_template_matches_python() {
    let value = golden("utils");
    let info = fixture_info();
    for case in value["prepare_filename"].as_array().expect("templates") {
        let tmpl = case["template"].as_str().expect("template");
        if let Some(expected) = case.get("filename").and_then(Value::as_str) {
            let actual = template::prepare_filename(&info, tmpl, "NA")
                .unwrap_or_else(|err| panic!("template {tmpl:?}: {err}"));
            assert_eq!(actual, expected, "template {tmpl:?}");
        } else {
            assert!(
                template::prepare_filename(&info, tmpl, "NA").is_err(),
                "template {tmpl:?} should fail"
            );
        }
    }
}
