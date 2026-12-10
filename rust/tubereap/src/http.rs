//! Minimal synchronous HTTP transport built on ureq + rustls.
//!
//! This module is the single place that knows about the TLS stack. It is
//! used by extractors for pages/config JSON and by the downloader for media
//! bytes (the downloader uses its own streaming request).

use crate::error::{Error, Result};
use std::io::Read;
use std::time::Duration;

/// Stable User-Agent for the port. The Python build ships a random Chrome
/// UA; tests ignore header values.
pub const USER_AGENT: &str =
    "Mozilla/5.0 (Linux; Android 10; Termux) AppleWebKit/537.36 tubereap/0.1";

/// A complete or header-only HTTP response.
#[derive(Debug, Clone)]
pub struct HttpResponse {
    pub status: u16,
    pub final_url: String,
    pub headers: Vec<(String, String)>,
    pub body: Vec<u8>,
}

impl HttpResponse {
    /// Case-insensitive header lookup.
    pub fn header(&self, name: &str) -> Option<&str> {
        self.headers
            .iter()
            .find(|(key, _)| key.eq_ignore_ascii_case(name))
            .map(|(_, value)| value.as_str())
    }

    /// Lossy UTF-8 body text.
    pub fn text(&self) -> String {
        String::from_utf8_lossy(&self.body).into_owned()
    }

    /// Content length reported by the server, if any.
    pub fn content_length(&self) -> Option<u64> {
        self.header("Content-Length")
            .and_then(|value| value.trim().parse::<u64>().ok())
    }
}

/// Thin wrapper around a ureq agent.
#[derive(Debug, Clone)]
pub struct HttpClient {
    agent: ureq::Agent,
}

impl Default for HttpClient {
    fn default() -> Self {
        Self::new()
    }
}

impl HttpClient {
    /// Build a client with bounded connect/read timeouts and redirects.
    pub fn new() -> Self {
        let agent = ureq::AgentBuilder::new()
            .timeout_connect(Duration::from_secs(20))
            .timeout_read(Duration::from_secs(45))
            .redirects(10)
            .build();
        HttpClient { agent }
    }

    fn collect(
        result: std::result::Result<ureq::Response, ureq::Error>,
        read_body: bool,
    ) -> Result<HttpResponse> {
        let response = match result {
            Ok(response) => response,
            Err(ureq::Error::Status(_, response)) => response,
            Err(ureq::Error::Transport(err)) => {
                return Err(Error::Http(format!("network error: {err}")));
            }
        };
        let status = response.status();
        let final_url = response.get_url().to_string();
        let headers = response
            .headers_names()
            .into_iter()
            .filter_map(|name| {
                let value = response.header(&name)?.to_string();
                Some((name, value))
            })
            .collect();
        let mut body = Vec::new();
        if read_body {
            response
                .into_reader()
                .read_to_end(&mut body)
                .map_err(|err| Error::Http(format!("failed reading response: {err}")))?;
        }
        Ok(HttpResponse {
            status,
            final_url,
            headers,
            body,
        })
    }

    /// GET a URL and read the whole body.
    pub fn get(&self, url: &str, headers: &[(&str, &str)]) -> Result<HttpResponse> {
        let mut request = self.agent.get(url).set("User-Agent", USER_AGENT);
        for (name, value) in headers {
            request = request.set(name, value);
        }
        Self::collect(request.call(), true)
    }

    /// HEAD a URL.
    pub fn head(&self, url: &str, headers: &[(&str, &str)]) -> Result<HttpResponse> {
        let mut request = self.agent.head(url).set("User-Agent", USER_AGENT);
        for (name, value) in headers {
            request = request.set(name, value);
        }
        Self::collect(request.call(), false)
    }

    /// Access the agent for streaming requests (the downloader needs the
    /// response reader instead of a buffered body).
    pub(crate) fn agent(&self) -> &ureq::Agent {
        &self.agent
    }
}

#[cfg(test)]
mod tests {
    use super::*;

    #[test]
    fn header_lookup_is_case_insensitive() {
        let response = HttpResponse {
            status: 200,
            final_url: "https://example.test/".into(),
            headers: vec![("Content-Type".into(), "video/mp4".into())],
            body: Vec::new(),
        };
        assert_eq!(response.header("content-type"), Some("video/mp4"));
        assert_eq!(response.header("missing"), None);
        assert_eq!(response.status, 200);
    }

    #[test]
    fn content_length_parses() {
        let response = HttpResponse {
            status: 200,
            final_url: String::new(),
            headers: vec![("Content-Length".into(), "42".into())],
            body: Vec::new(),
        };
        assert_eq!(response.content_length(), Some(42));
    }
}
