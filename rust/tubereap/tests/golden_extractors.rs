//! Extractor parity against `--dump-json` output from the pinned source.
//!
//! Golden URLs use a `{base}` placeholder; the test substitutes the port of
//! its own in-process fixture server. Pipeline-only fields (the selected
//! format merged to the top level and `upload_date`) are compared by the
//! ytdl tests, not here.
//!
//! Regenerate with:
//!   PYTHONPATH=../youtube-dl-src python3 tools/gen_golden.py extractors \
//!     > rust/tubereap/tests/fixtures/golden/extractors.json

#[path = "support/mod.rs"]
mod support;

use tubereap::extractor::{self, Extraction};
use tubereap::http::HttpClient;
use serde_json::Value;

fn golden() -> Value {
    let path = format!(
        "{}/tests/fixtures/golden/extractors.json",
        env!("CARGO_MANIFEST_DIR")
    );
    let raw = std::fs::read_to_string(path).expect("read extractors fixture");
    serde_json::from_str(&raw).expect("parse extractors fixture")
}

fn substitute(value: &Value, base: &str) -> Value {
    let host = base.split_once("://").map(|(_, host)| host).unwrap_or(base);
    match value {
        Value::String(text) => Value::String(text.replace("{base}", base).replace("{host}", host)),
        Value::Array(items) => {
            Value::Array(items.iter().map(|item| substitute(item, base)).collect())
        }
        Value::Object(map) => Value::Object(
            map.iter()
                .map(|(key, item)| (key.clone(), substitute(item, base)))
                .collect(),
        ),
        other => other.clone(),
    }
}

/// Assert that every non-null field in `expected` is present in `actual`.
fn assert_contains(expected: &Value, actual: &Value, path: &str) {
    match expected {
        Value::Object(map) => {
            let actual_map = actual
                .as_object()
                .unwrap_or_else(|| panic!("{path}: expected an object, got {actual}"));
            for (key, value) in map {
                if value.is_null() {
                    continue;
                }
                let child = format!("{path}.{key}");
                let actual_value = actual_map
                    .get(key)
                    .unwrap_or_else(|| panic!("{child}: missing in {actual}"));
                assert_contains(value, actual_value, &child);
            }
        }
        Value::Array(items) => {
            let actual_items = actual
                .as_array()
                .unwrap_or_else(|| panic!("{path}: expected an array, got {actual}"));
            assert_eq!(items.len(), actual_items.len(), "{path}: array length");
            for (index, item) in items.iter().enumerate() {
                assert_contains(item, &actual_items[index], &format!("{path}[{index}]"));
            }
        }
        scalar => {
            if let (Some(left), Some(right)) = (expected.as_f64(), actual.as_f64()) {
                assert_eq!(left, right, "{path}");
            } else {
                assert_eq!(scalar, actual, "{path}");
            }
        }
    }
}

const PIPELINE_FIELDS: &[&str] = &[
    "ext",
    "format_id",
    "width",
    "height",
    "upload_date",
    "thumbnails",
];

#[test]
fn generic_extraction_matches_python() {
    let value = golden();
    let server = support::FixtureServer::start();
    let base = server.base_url();
    let http = HttpClient::new();

    for case in value["cases"].as_array().expect("cases") {
        let path = case["path"].as_str().expect("path");
        let url = server.url(path);
        let outcome = extractor::extract(&http, &url);

        if let Some(error) = case.get("error").and_then(Value::as_str) {
            let error = error.replace("{base}", &base);
            match outcome {
                Ok(_) => panic!("{path}: expected an error ({error}), got success"),
                Err(actual) => assert_eq!(format!("ERROR: {actual}"), error, "{path}"),
            }
            continue;
        }

        let expected = substitute(&case["info"], &base);
        let info = match outcome.unwrap_or_else(|err| panic!("{path}: {err}")) {
            Extraction::Video(info) => info,
            Extraction::Redirect(target) => panic!("{path}: unexpected redirect to {target}"),
        };
        let actual = serde_json::to_value(&info).expect("serialize info");
        let mut filtered = expected.as_object().expect("info object").clone();
        for field in PIPELINE_FIELDS {
            filtered.remove(*field);
        }
        assert_contains(&Value::Object(filtered), &actual, path);

        if let Some(expected_table) = case.get("list_formats").and_then(Value::as_str) {
            let mut processed = info;
            tubereap::ytdl::process_info(&mut processed, "best")
                .unwrap_or_else(|err| panic!("{path}: process: {err}"));
            assert_eq!(
                tubereap::ytdl::render_list_formats(&processed),
                expected_table,
                "{path}: -F table"
            );
        }
    }
}

#[test]
fn vimeo_config_matches_python() {
    let value = golden();
    let config = &value["vimeo_config"];
    let info = extractor::vimeo::parse_config(config, "76979871");
    let actual = serde_json::to_value(&info).expect("serialize info");
    assert_contains(&value["vimeo_info"], &actual, "vimeo_info");
    assert_eq!(
        tubereap::ytdl::render_list_formats(&info),
        value["vimeo_list_formats"]
            .as_str()
            .expect("vimeo list formats"),
        "vimeo -F table"
    );
}
