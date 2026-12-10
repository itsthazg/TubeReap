//! URL helpers from `youtube_dl/utils.py`.

use regex::Regex;
use std::sync::OnceLock;
use url::Url;

fn scheme_like(path: &str) -> bool {
    // ^(?:[a-zA-Z][a-zA-Z0-9+-.]*:)?//
    if let Some(rest) = path.strip_prefix("//") {
        return !rest.is_empty() || path == "//";
    }
    let Some(colon) = path.find(':') else {
        return false;
    };
    let scheme = &path[..colon];
    let mut chars = scheme.chars();
    match chars.next() {
        Some(first) if first.is_ascii_alphabetic() => {}
        _ => return false,
    }
    if !chars.all(|c| c.is_ascii_alphanumeric() || matches!(c, '+' | '-' | '.')) {
        return false;
    }
    path[colon + 1..].starts_with("//")
}

fn has_netloc_base(base: &str) -> bool {
    base.starts_with("http://") || base.starts_with("https://") || base.starts_with("//")
}

/// Port of `urljoin`. Returns `None` where the Python function returns None
/// (missing path or base, or a base without a network location).
pub fn urljoin(base: Option<&str>, path: Option<&str>) -> Option<String> {
    let path = path?;
    if path.is_empty() {
        return None;
    }
    if scheme_like(path) {
        return Some(path.to_string());
    }
    let base = base?;
    if base.is_empty() || !has_netloc_base(base) {
        return None;
    }
    let normalized = if let Some(rest) = base.strip_prefix("//") {
        format!("http://{rest}")
    } else {
        base.to_string()
    };
    match Url::parse(&normalized) {
        Ok(parsed) => match parsed.join(path) {
            Ok(joined) => Some(joined.to_string()),
            Err(_) => None,
        },
        Err(_) => None,
    }
}

/// Port of `url_basename`.
pub fn url_basename(url: &str) -> String {
    let path = match Url::parse(url) {
        Ok(parsed) => parsed.path().to_string(),
        Err(_) => {
            let without_scheme = url.split_once("://").map(|(_, rest)| rest).unwrap_or(url);
            match without_scheme.split_once('/') {
                Some((_, rest)) => format!("/{rest}"),
                None => String::new(),
            }
        }
    };
    let trimmed = path.trim_matches('/');
    trimmed.rsplit('/').next().unwrap_or("").to_string()
}

fn typo_regex(cell: &'static OnceLock<Option<Regex>>, pattern: &str) -> Option<&'static Regex> {
    cell.get_or_init(|| Regex::new(pattern).ok()).as_ref()
}

/// Port of `sanitize_url`.
pub fn sanitize_url(url: &str) -> String {
    static HTTPSS: OnceLock<Option<Regex>> = OnceLock::new();
    static RMTP: OnceLock<Option<Regex>> = OnceLock::new();

    if let Some(rest) = url.strip_prefix("//") {
        return format!("http://{rest}");
    }
    if let Some(re) = typo_regex(&HTTPSS, r"^httpss://") {
        if re.is_match(url) {
            return re.replace(url, "https://").into_owned();
        }
    }
    if let Some(re) = typo_regex(&RMTP, r"^rmtp([es]?)://") {
        if re.is_match(url) {
            return re.replace(url, "rtmp$1://").into_owned();
        }
    }
    url.to_string()
}

#[cfg(test)]
mod tests {
    use super::*;

    #[test]
    fn joins_like_python() {
        assert_eq!(
            urljoin(Some("https://example.test/a/b"), Some("c.mp4")).as_deref(),
            Some("https://example.test/a/c.mp4")
        );
        assert_eq!(
            urljoin(Some("https://example.test/a/"), Some("/c.mp4")).as_deref(),
            Some("https://example.test/c.mp4")
        );
        assert_eq!(
            urljoin(Some("https://example.test/a"), Some("//cdn.test/c.mp4")).as_deref(),
            Some("//cdn.test/c.mp4")
        );
        assert_eq!(
            urljoin(Some("https://example.test/a"), Some("ftp://x/y")).as_deref(),
            Some("ftp://x/y")
        );
        assert_eq!(urljoin(Some("https://example.test"), Some("")), None);
        assert_eq!(urljoin(None, Some("a")), None);
        assert_eq!(urljoin(Some("mailto:x"), Some("a")), None);
    }

    #[test]
    fn basenames_paths() {
        assert_eq!(url_basename("https://example.test/a/b.mp4?x=1"), "b.mp4");
        assert_eq!(url_basename("https://example.test/a/"), "a");
        assert_eq!(url_basename("https://example.test"), "");
    }

    #[test]
    fn fixes_common_url_typos() {
        assert_eq!(sanitize_url("//cdn.test/a"), "http://cdn.test/a");
        assert_eq!(sanitize_url("httpss://x/a"), "https://x/a");
        assert_eq!(sanitize_url("rmtp://x/a"), "rtmp://x/a");
        assert_eq!(sanitize_url("https://x/a"), "https://x/a");
    }
}
