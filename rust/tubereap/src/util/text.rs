//! Text helpers ported from `youtube_dl/utils.py`.

use crate::error::{Error, Result};
use regex::Regex;
use std::sync::OnceLock;

// The generated table intentionally maps some entities to zero-width and
// control characters, which clippy flags as invisible characters.
#[allow(clippy::invisible_characters)]
mod entities;

/// Transform one `&...;` entity exactly like `_htmlentity_transform`.
fn htmlentity_transform(entity_with_semicolon: &str) -> String {
    let entity = &entity_with_semicolon[..entity_with_semicolon.len().saturating_sub(1)];

    if let Some(ch) = entities::name2codepoint(entity) {
        return ch.to_string();
    }
    if let Some(value) = entities::html5(entity_with_semicolon) {
        return value.to_string();
    }

    // Numeric entity: #x... or #...
    if let Some(rest) = entity.strip_prefix('#') {
        let (digits, base) = match rest.strip_prefix('x') {
            Some(hex) => (hex, 16),
            None => (rest, 10),
        };
        if !digits.is_empty()
            && digits
                .chars()
                .all(|c| c.is_ascii_hexdigit() && (base == 16 || c.is_ascii_digit()))
        {
            if let Ok(value) = u32::from_str_radix(digits, base) {
                if let Some(ch) = char::from_u32(value) {
                    return ch.to_string();
                }
            }
        }
    }

    format!("&{entity};")
}

/// Port of `unescapeHTML`: decode `&...;` entities, leaving unknown ones
/// untouched (including their leading ampersand and semicolon).
pub fn unescape_html(value: &str) -> String {
    let bytes = value.as_bytes();
    let mut out = String::with_capacity(value.len());
    let mut i = 0;
    while i < bytes.len() {
        if bytes[i] == b'&' {
            let mut j = i + 1;
            while j < bytes.len() && bytes[j] != b'&' && bytes[j] != b';' {
                j += 1;
            }
            if j > i + 1 && j < bytes.len() && bytes[j] == b';' {
                let entity = &value[i + 1..=j];
                out.push_str(&htmlentity_transform(entity));
                i = j + 1;
                continue;
            }
        }
        match value[i..].chars().next() {
            Some(ch) => {
                out.push(ch);
                i += ch.len_utf8();
            }
            None => break,
        }
    }
    out
}

fn static_regex(cell: &'static OnceLock<Option<Regex>>, pattern: &str) -> Option<&'static Regex> {
    cell.get_or_init(|| Regex::new(pattern).ok()).as_ref()
}

/// Port of `clean_html` for the non-None case.
pub fn clean_html(html: &str) -> String {
    static BR: OnceLock<Option<Regex>> = OnceLock::new();
    static PARA: OnceLock<Option<Regex>> = OnceLock::new();
    static TAGS: OnceLock<Option<Regex>> = OnceLock::new();

    let html = html.replace('\n', " ");
    // (?u)\s*<\s*br\s*/?\s*>
    let html = match static_regex(&BR, r"\s*<\s*br\s*/?\s*>\s*") {
        Some(re) => re.replace_all(&html, "\n").into_owned(),
        None => html,
    };
    let html = match static_regex(&PARA, r"<\s*/\s*p\s*>\s*<\s*p[^>]*>") {
        Some(re) => re.replace_all(&html, "\n").into_owned(),
        None => html,
    };
    let html = match static_regex(&TAGS, r"<.*?>") {
        Some(re) => re.replace_all(&html, "").into_owned(),
        None => html,
    };
    unescape_html(&html).trim().to_string()
}

/// Port of `str_or_none`.
pub fn str_or_none<T: ToString>(value: Option<T>) -> Option<String> {
    value.map(|v| v.to_string())
}

/// Port of `int_or_none`: parse an integer, ignoring surrounding whitespace.
/// Accepts the same shapes extractors encounter (sign + digits).
pub fn int_or_none(value: &str) -> Option<i64> {
    let trimmed = value.trim();
    if trimmed.is_empty() {
        return None;
    }
    trimmed.parse::<i64>().ok()
}

/// Port of `float_or_none`.
pub fn float_or_none(value: &str) -> Option<f64> {
    let trimmed = value.trim();
    if trimmed.is_empty() {
        return None;
    }
    trimmed.parse::<f64>().ok()
}

/// Port of `_search_regex` for a string pattern returning the first
/// non-None capture group (or the whole match when the pattern has no
/// groups).
pub fn search_regex(pattern: &str, text: &str, name: &str) -> Result<String> {
    search_regex_opt(pattern, text).ok_or_else(|| Error::msg(format!("Unable to extract {name}")))
}

/// Non-failing variant used where the Python caller passes `default=None`.
pub fn search_regex_opt(pattern: &str, text: &str) -> Option<String> {
    let re = Regex::new(pattern).ok()?;
    let caps = re.captures(text)?;
    if caps.len() > 1 {
        for i in 1..caps.len() {
            if let Some(value) = caps.get(i) {
                return Some(value.as_str().to_string());
            }
        }
        return None;
    }
    caps.get(0).map(|m| m.as_str().to_string())
}

/// HTML attribute value extraction used by the generic extractor.
/// Mirrors the simple `name="value"` / `name='value'` form.
pub fn extract_attribute(tag: &str, name: &str) -> Option<String> {
    let pattern = format!(
        r#"(?i)(?:^|\s){}\s*=\s*(?:"([^"]*)"|'([^']*)')"#,
        regex::escape(name)
    );
    let re = Regex::new(&pattern).ok()?;
    let caps = re.captures(tag)?;
    caps.get(1)
        .or_else(|| caps.get(2))
        .map(|m| unescape_html(m.as_str()))
}

#[cfg(test)]
mod tests {
    use super::*;

    #[test]
    fn unescapes_named_numeric_and_unknown_entities() {
        assert_eq!(unescape_html("a &amp; b"), "a & b");
        assert_eq!(unescape_html("&quot;x&quot;"), "\"x\"");
        assert_eq!(unescape_html("&#39;"), "'");
        assert_eq!(unescape_html("&#x41;"), "A");
        assert_eq!(unescape_html("&notanentity;"), "&notanentity;");
        assert_eq!(unescape_html("A & B"), "A & B");
        assert_eq!(unescape_html("&;"), "&;");
    }

    #[test]
    fn cleans_html_like_python() {
        assert_eq!(clean_html("a<br>b"), "a\nb");
        assert_eq!(clean_html("<p>a</p><p>b</p>"), "a\nb");
        assert_eq!(clean_html("<b>A &amp; B</b>"), "A & B");
        assert_eq!(clean_html("  x  "), "x");
    }

    #[test]
    fn regex_search_returns_first_group() {
        assert_eq!(
            search_regex(r"id=(\d+)", "x id=42 y", "id").expect("match"),
            "42"
        );
        assert!(search_regex(r"id=(\d+)", "nothing", "id").is_err());
        assert_eq!(search_regex_opt(r"a(\d+)?b", "ab"), None);
    }

    #[test]
    fn parses_numbers() {
        assert_eq!(int_or_none(" 42 "), Some(42));
        assert_eq!(int_or_none("x"), None);
        assert_eq!(float_or_none("1.5"), Some(1.5));
    }

    #[test]
    fn extracts_attributes() {
        let tag = r#"<source src="/a.mp4" type='video/mp4' label="720p">"#;
        assert_eq!(extract_attribute(tag, "src").as_deref(), Some("/a.mp4"));
        assert_eq!(extract_attribute(tag, "type").as_deref(), Some("video/mp4"));
        assert_eq!(extract_attribute(tag, "label").as_deref(), Some("720p"));
        assert_eq!(extract_attribute(tag, "missing"), None);
    }
}
