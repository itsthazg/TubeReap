//! Filename sanitization from `youtube_dl/utils.py`.
//!
//! Only the non-restricted branch is ported: the MVP has no
//! `--restrict-filenames`. `sanitize_path` is an identity on Android/Linux,
//! matching the Python build where `sys.platform != 'win32'`.

use regex::Regex;
use std::sync::OnceLock;

fn timestamp_regex() -> Option<&'static Regex> {
    static RE: OnceLock<Option<Regex>> = OnceLock::new();
    RE.get_or_init(|| Regex::new(r"[0-9]+(?::[0-9]+)+").ok())
        .as_ref()
}

/// Port of `sanitize_filename(s, restricted=False, is_id=...)`.
pub fn sanitize_filename(value: &str, is_id: bool) -> String {
    let replaced = match timestamp_regex() {
        Some(re) => re.replace_all(value, |caps: &regex::Captures<'_>| {
            caps.get(0)
                .map(|m| m.as_str().replace(':', "_"))
                .unwrap_or_default()
        }),
        None => std::borrow::Cow::Borrowed(value),
    };

    let mut result = String::with_capacity(replaced.len());
    for ch in replaced.chars() {
        let cp = ch as u32;
        match ch {
            '?' => {}
            '"' => result.push('\''),
            ':' => result.push_str(" -"),
            '\\' | '/' | '|' | '*' | '<' | '>' => result.push('_'),
            _ if cp < 32 || cp == 127 => {}
            _ => result.push(ch),
        }
    }

    if is_id {
        return result;
    }

    while result.contains("__") {
        result = result.replace("__", "_");
    }
    result = result.trim_matches('_').to_string();
    if let Some(rest) = result.strip_prefix('-') {
        result = format!("_{rest}");
    }
    result = result.trim_start_matches('.').to_string();
    if result.is_empty() {
        result.push('_');
    }
    result
}

/// Port of `sanitize_path`: identity on non-Windows platforms.
pub fn sanitize_path(value: &str) -> String {
    value.to_string()
}

#[cfg(test)]
mod tests {
    use super::*;

    #[test]
    fn removes_or_replaces_unsafe_characters() {
        assert_eq!(
            sanitize_filename(r#"a?b"c:d/e\f|g*h<i>j"#, false),
            "ab'c -d_e_f_g_h_i_j"
        );
        assert_eq!(sanitize_filename("a\tb\u{7f}c", false), "abc");
        assert_eq!(sanitize_filename("  keep  ", false), "  keep  ");
    }

    #[test]
    fn collapses_underscores_and_handles_edges() {
        assert_eq!(sanitize_filename("a__b___c", false), "a_b_c");
        assert_eq!(sanitize_filename("__a__", false), "a");
        assert_eq!(sanitize_filename("---", false), "_--");
        assert_eq!(sanitize_filename("...", false), "_");
        assert_eq!(sanitize_filename("", false), "_");
    }

    #[test]
    fn rewrites_timestamps() {
        assert_eq!(
            sanitize_filename("clip 00:12:34 end", false),
            "clip 00_12_34 end"
        );
    }

    #[test]
    fn id_mode_keeps_underscores() {
        assert_eq!(sanitize_filename("__a__", true), "__a__");
        assert_eq!(sanitize_filename("a:b", true), "a -b");
    }
}
