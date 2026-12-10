//! Format-selection parity against `YoutubeDL.build_format_selector`.
//!
//! Regenerate with:
//!   PYTHONPATH=../youtube-dl-src python3 tools/gen_golden.py formats \
//!     > rust/tubereap/tests/fixtures/golden/formats.json

use tubereap::format_select;
use tubereap::model::Format;
use serde_json::Value;

fn golden() -> Value {
    let path = format!(
        "{}/tests/fixtures/golden/formats.json",
        env!("CARGO_MANIFEST_DIR")
    );
    let raw = std::fs::read_to_string(path).expect("read formats fixture");
    serde_json::from_str(&raw).expect("parse formats fixture")
}

fn parse_formats(value: &Value, key: &str) -> Vec<Format> {
    value[key]
        .as_array()
        .expect("format list")
        .iter()
        .map(|item| serde_json::from_value(item.clone()).expect("format"))
        .collect()
}

#[test]
fn selection_matches_python() {
    let value = golden();
    let mixed = parse_formats(&value, "formats");
    let audio_only = parse_formats(&value, "audio_only");
    let video_only = parse_formats(&value, "video_only");

    for case in value["cases"].as_array().expect("cases") {
        let spec = case["spec"].as_str().expect("spec");
        let label = case["formats"].as_str().expect("formats label");
        let formats = match label {
            "mixed" => &mixed,
            "audio_only" => &audio_only,
            "video_only" => &video_only,
            other => panic!("unknown fixture label {other}"),
        };
        let result = &case["result"];
        let expected_ids = result["format_ids"].as_array().expect("format_ids");
        match format_select::select_formats(formats, spec) {
            Ok(indexes) => {
                let actual: Vec<String> = indexes
                    .iter()
                    .map(|i| {
                        formats[*i]
                            .format_id
                            .clone()
                            .expect("selected format has an id")
                    })
                    .collect();
                let expected: Vec<String> = expected_ids
                    .iter()
                    .map(|v| v.as_str().expect("format id").to_string())
                    .collect();
                assert_eq!(actual, expected, "{label} / {spec}");
            }
            Err(err) => {
                assert!(
                    expected_ids.is_empty(),
                    "{label} / {spec}: Rust rejected but Python returned {expected_ids:?}: {err}"
                );
            }
        }
    }
}
