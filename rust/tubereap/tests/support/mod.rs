//! Shared test HTTP server for extractor and downloader integration tests.
//!
//! Serves the deterministic fixtures under `tests/fixtures/http` and supports
//! `Range` requests on `/media/*` (but not `/norange/*`) so resume logic can
//! be exercised without external network access.

#![allow(dead_code)]

use std::io::{BufRead, BufReader, Write};
use std::net::{TcpListener, TcpStream};
use std::path::PathBuf;
use std::sync::atomic::{AtomicBool, Ordering};
use std::sync::{Arc, Mutex};
use std::thread::{self, JoinHandle};

#[derive(Debug, Clone)]
pub struct RequestRecord {
    pub method: String,
    pub path: String,
    pub range: Option<String>,
}

struct State {
    requests: Mutex<Vec<RequestRecord>>,
    fail_once: AtomicBool,
}

impl State {
    fn record(&self, request: &Request) {
        if let Ok(mut requests) = self.requests.lock() {
            requests.push(RequestRecord {
                method: request.method.clone(),
                path: request.path.clone(),
                range: request.header("Range").map(str::to_string),
            });
        }
    }
}

pub struct FixtureServer {
    port: u16,
    shutdown: Arc<AtomicBool>,
    state: Arc<State>,
    handle: Option<JoinHandle<()>>,
}

impl FixtureServer {
    pub fn start() -> FixtureServer {
        let listener = TcpListener::bind(("127.0.0.1", 0)).expect("bind fixture server");
        let port = listener.local_addr().expect("fixture addr").port();
        let shutdown = Arc::new(AtomicBool::new(false));
        let state = Arc::new(State {
            requests: Mutex::new(Vec::new()),
            fail_once: AtomicBool::new(true),
        });
        let flag = Arc::clone(&shutdown);
        let shared = Arc::clone(&state);
        let handle = thread::spawn(move || {
            for stream in listener.incoming() {
                if flag.load(Ordering::SeqCst) {
                    break;
                }
                if let Ok(stream) = stream {
                    let state = Arc::clone(&shared);
                    thread::spawn(move || {
                        let _ = handle_connection(stream, &state);
                    });
                }
            }
        });
        FixtureServer {
            port,
            shutdown,
            state,
            handle: Some(handle),
        }
    }

    pub fn base_url(&self) -> String {
        format!("http://127.0.0.1:{}", self.port)
    }

    pub fn url(&self, path: &str) -> String {
        format!("{}{}", self.base_url(), path)
    }

    /// Requests the server has seen so far, in order.
    pub fn requests(&self) -> Vec<RequestRecord> {
        self.state
            .requests
            .lock()
            .map(|requests| requests.clone())
            .unwrap_or_default()
    }

    pub fn clear_requests(&self) {
        if let Ok(mut requests) = self.state.requests.lock() {
            requests.clear();
        }
    }
}

impl Drop for FixtureServer {
    fn drop(&mut self) {
        self.shutdown.store(true, Ordering::SeqCst);
        let _ = TcpStream::connect(("127.0.0.1", self.port));
        if let Some(handle) = self.handle.take() {
            let _ = handle.join();
        }
    }
}

struct Request {
    method: String,
    path: String,
    headers: Vec<(String, String)>,
}

impl Request {
    fn header(&self, name: &str) -> Option<&str> {
        self.headers
            .iter()
            .find(|(key, _)| key.eq_ignore_ascii_case(name))
            .map(|(_, value)| value.as_str())
    }
}

fn read_request(stream: &mut TcpStream) -> std::io::Result<Option<Request>> {
    let mut reader = BufReader::new(stream.try_clone()?);
    let mut line = String::new();
    if reader.read_line(&mut line)? == 0 {
        return Ok(None);
    }
    let mut parts = line.split_whitespace();
    let method = parts.next().unwrap_or("").to_string();
    let path = parts.next().unwrap_or("/").to_string();

    let mut headers = Vec::new();
    loop {
        let mut header = String::new();
        if reader.read_line(&mut header)? == 0 {
            break;
        }
        let trimmed = header.trim_end_matches(['\r', '\n']);
        if trimmed.is_empty() {
            break;
        }
        if let Some((name, value)) = trimmed.split_once(':') {
            headers.push((name.trim().to_string(), value.trim().to_string()));
        }
    }
    Ok(Some(Request {
        method,
        path,
        headers,
    }))
}

fn fixture(relative: &str) -> Option<Vec<u8>> {
    let root = PathBuf::from(env!("CARGO_MANIFEST_DIR")).join("tests/fixtures/http");
    std::fs::read(root.join(relative)).ok()
}

fn page_content(path: &str) -> Option<(String, Vec<u8>)> {
    let name = path.rsplit('/').next()?;
    if name.is_empty() {
        return None;
    }
    let body = fixture(&format!("page/{name}"))?;
    Some(("text/html; charset=utf-8".to_string(), body))
}

pub fn sample_mp4() -> Vec<u8> {
    (0u8..=255).cycle().take(102_400).collect()
}

fn media_content(path: &str) -> Option<(String, Vec<u8>)> {
    match path {
        "/media/sample.mp4" | "/norange/sample.mp4" | "/retry/sample.mp4" => {
            Some(("video/mp4".to_string(), sample_mp4()))
        }
        "/media/sample.webm" => Some((
            "video/webm".to_string(),
            (0u8..=255).rev().cycle().take(51_200).collect(),
        )),
        "/media/audio.m4a" => Some((
            "audio/mp4".to_string(),
            (0u8..=255).cycle().take(4_096).collect(),
        )),
        "/media/poster.jpg" => Some((
            "image/jpeg".to_string(),
            b"\xff\xd8\xff\xe0fakejpeg".to_vec(),
        )),
        _ => None,
    }
}

fn write_headers(
    stream: &mut TcpStream,
    status: u16,
    reason: &str,
    headers: &[(&str, String)],
) -> std::io::Result<()> {
    write!(stream, "HTTP/1.1 {status} {reason}\r\n")?;
    for (name, value) in headers {
        write!(stream, "{name}: {value}\r\n")?;
    }
    write!(stream, "Connection: close\r\n\r\n")
}

fn handle_connection(mut stream: TcpStream, state: &State) -> std::io::Result<()> {
    let Some(request) = read_request(&mut stream)? else {
        return Ok(());
    };
    state.record(&request);
    let path = request.path.split('?').next().unwrap_or("/");

    if path == "/retry/sample.mp4" && state.fail_once.swap(false, Ordering::SeqCst) {
        write_headers(
            &mut stream,
            503,
            "Service Unavailable",
            &[
                ("Content-Type", "text/plain".to_string()),
                ("Content-Length", "0".to_string()),
            ],
        )?;
        return Ok(());
    }

    let resource = if path.starts_with("/page/") {
        page_content(path).map(|(ctype, body)| (ctype, body, false))
    } else if path == "/vimeo/config.json" {
        fixture("vimeo/config.json").map(|body| ("application/json".to_string(), body, false))
    } else {
        media_content(path).map(|(ctype, body)| (ctype, body, true))
    };

    let Some((content_type, body, supports_range)) = resource else {
        write_headers(
            &mut stream,
            404,
            "Not Found",
            &[
                ("Content-Type", "text/plain".to_string()),
                ("Content-Length", "0".to_string()),
            ],
        )?;
        return Ok(());
    };

    let range_header = request.header("Range");
    let no_range = path.starts_with("/norange/");
    if let (Some(range), true) = (range_header, supports_range && !no_range) {
        let range = range.trim();
        if let Some(rest) = range.strip_prefix("bytes=") {
            let mut parts = rest.split('-');
            let start = parts
                .next()
                .and_then(|v| v.parse::<usize>().ok())
                .unwrap_or(0);
            let end = parts
                .next()
                .and_then(|v| {
                    if v.is_empty() {
                        None
                    } else {
                        v.parse::<usize>().ok()
                    }
                })
                .unwrap_or_else(|| body.len().saturating_sub(1));
            if start >= body.len() {
                write_headers(
                    &mut stream,
                    416,
                    "Range Not Satisfiable",
                    &[
                        ("Content-Range", format!("bytes */{}", body.len())),
                        ("Content-Length", "0".to_string()),
                    ],
                )?;
                return Ok(());
            }
            let end = end.min(body.len() - 1);
            let chunk = &body[start..=end];
            let content_range = format!("bytes {start}-{end}/{}", body.len());
            write_headers(
                &mut stream,
                206,
                "Partial Content",
                &[
                    ("Content-Type", content_type.clone()),
                    ("Content-Length", chunk.len().to_string()),
                    ("Content-Range", content_range),
                    ("Accept-Ranges", "bytes".to_string()),
                ],
            )?;
            if request.method != "HEAD" {
                stream.write_all(chunk)?;
            }
            return Ok(());
        }
    }

    write_headers(
        &mut stream,
        200,
        "OK",
        &[
            ("Content-Type", content_type),
            ("Content-Length", body.len().to_string()),
            ("Accept-Ranges", "bytes".to_string()),
            ("Last-Modified", "Thu, 01 Jan 2015 00:00:00 GMT".to_string()),
        ],
    )?;
    if request.method != "HEAD" {
        stream.write_all(&body)?;
    }
    Ok(())
}

/// Read a whole file, used by tests that need the raw fixture bytes.
pub fn read_fixture(relative: &str) -> Vec<u8> {
    fixture(relative).expect("fixture exists")
}

/// Temporary directory removed on drop.
pub struct TempDir(pub PathBuf);

impl TempDir {
    pub fn new() -> TempDir {
        use std::sync::atomic::{AtomicU64, Ordering};
        static COUNTER: AtomicU64 = AtomicU64::new(0);
        let path = std::env::temp_dir().join(format!(
            "tubereap-test-{}-{}",
            std::process::id(),
            COUNTER.fetch_add(1, Ordering::SeqCst)
        ));
        std::fs::create_dir_all(&path).expect("create temp dir");
        TempDir(path)
    }

    pub fn join(&self, name: &str) -> PathBuf {
        self.0.join(name)
    }
}

impl Drop for TempDir {
    fn drop(&mut self) {
        let _ = std::fs::remove_dir_all(&self.0);
    }
}
