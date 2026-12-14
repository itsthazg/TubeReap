//! TubeReap web app: a small Axum server that exposes the `tubereap`
//! Rust core to the browser.
//!
//! Endpoints:
//! - `GET  /api/health`            server uptime/version
//! - `POST /api/info`             `{ "url": "..." }` -> metadata + formats
//! - `GET  /api/download?url=&format=` streams the chosen media
//! - everything else serves the React frontend built into
//!   `frontend/dist` (see `frontend/`; build it before `cargo build`)
//!
//! All extraction and downloading runs in blocking tasks because the
//! `tubereap` core uses ureq (synchronous). Media bytes are piped straight
//! from the source to the browser, so nothing is buffered on disk.

use axum::{
    body::{Body, Bytes},
    extract::{OriginalUri, Path, Query, Request, State},
    http::{header, HeaderMap, StatusCode},
    middleware::{self, Next},
    response::{IntoResponse, Redirect, Response},
    routing::{get, post},
    Json, Router,
};
use rust_embed::RustEmbed;
use serde::{Deserialize, Serialize};
use std::{
    fs::File,
    io::Read,
    net::SocketAddr,
    process::{Child, ChildStdout, Command, Stdio},
    sync::Arc,
    time::{Duration, Instant, SystemTime, UNIX_EPOCH},
};
use tokio::sync::{mpsc, oneshot, Semaphore};
use tokio_stream::wrappers::ReceiverStream;
use tubereap::{http::HttpClient, model::VideoInfo, ytdl};

/// React frontend build output, embedded into the binary at compile time.
/// Run `npm run build` in `frontend/` before building this crate.
#[derive(RustEmbed)]
#[folder = "frontend/dist"]
struct FrontendAssets;

const VERSION: &str = env!("CARGO_PKG_VERSION");
const DEFAULT_TEMPLATE: &str = "%(title)s-%(id)s.%(ext)s";
/// How many extraction/download jobs may run at once. Each job is blocking.
const MAX_JOBS: usize = 4;

struct AppState {
    started: Instant,
    jobs: Arc<Semaphore>,
}

#[tokio::main]
async fn main() {
    let state = Arc::new(AppState {
        started: Instant::now(),
        jobs: Arc::new(Semaphore::new(MAX_JOBS)),
    });

    let app = Router::new()
        .route("/", get(index_asset))
        .route("/api/health", get(health))
        .route("/api/info", post(info))
        .route("/api/download", get(download))
        .route("/apk", get(apk_download))
        .route("/TubeReap-0.0.1A.apk", get(apk_download))
        // React build output (hashed assets under /assets, fonts, favicon);
        // unknown paths fall back to index.html inside the handler.
        .route("/{*path}", get(frontend_asset))
        .fallback(not_found)
        .layer(middleware::from_fn(local_apk_only))
        .with_state(state);

    let port: u16 = std::env::var("PORT")
        .ok()
        .and_then(|value| value.parse().ok())
        .unwrap_or(8090);
    let addr = SocketAddr::from(([0, 0, 0, 0], port));

    let listener = match tokio::net::TcpListener::bind(addr).await {
        Ok(listener) => listener,
        Err(err) => {
            eprintln!("Không mở được cổng {port}: {err}");
            std::process::exit(1);
        }
    };

    println!("🦀 TubeReap web v{VERSION} — http://localhost:{port}");
    println!("   API: curl http://localhost:{port}/api/health");

    axum::serve(listener, app)
        .with_graceful_shutdown(shutdown_signal())
        .await
        .expect("server lỗi");
}

/* --------------------------- React frontend --------------------------- */

async fn index_asset(headers: HeaderMap) -> Response {
    let Some(file) = FrontendAssets::get("index.html") else {
        return missing_frontend();
    };

    let mut body = file.data.into_owned();

    // Some Chromium forks (CocCoc) and Samsung Internet decide whether to
    // force-darken a page from the initial HTML. For those browsers, bake
    // the saved theme into the meta tag served on this first response so
    // the decision is already correct before any script runs.
    let ua = headers
        .get(header::USER_AGENT)
        .and_then(|value| value.to_str().ok())
        .unwrap_or("");
    if is_forced_dark_ua(ua) {
        let cookie = headers
            .get(header::COOKIE)
            .and_then(|value| value.to_str().ok())
            .unwrap_or("");
        if cookie.contains("tubereap-theme=light") {
            patch_color_scheme_meta(&mut body, "only light");
        } else if cookie.contains("tubereap-theme=dark") {
            patch_color_scheme_meta(&mut body, "dark");
        }
    }

    (
        [
            (header::CONTENT_TYPE, "text/html; charset=utf-8"),
            (header::CACHE_CONTROL, "no-cache"),
        ],
        Bytes::from(body),
    )
        .into_response()
}

fn is_forced_dark_ua(ua: &str) -> bool {
    let ua = ua.to_ascii_lowercase();
    ua.contains("samsungbrowser") || ua.contains("cocbrowser") || ua.contains("coccoc")
}

fn patch_color_scheme_meta(body: &mut Vec<u8>, value: &str) {
    let needle = b"content=\"light dark\"";
    if let Some(pos) = body.windows(needle.len()).position(|w| w == needle) {
        let replacement = format!("content=\"{value}\"");
        body.splice(pos..pos + needle.len(), replacement.bytes());
    }
}

async fn frontend_asset(headers: HeaderMap, Path(path): Path<String>) -> Response {
    // Reject traversal-ish paths; RustEmbed keys are exact relative paths.
    let clean = path.trim_start_matches('/');
    if clean.split('/').any(|part| part == ".." || part.is_empty()) {
        return index_asset(headers).await;
    }
    embedded_response(clean).unwrap_or_else(|| {
        // SPA fallback: client-side routing owns unknown paths.
        embedded_response("index.html").unwrap_or_else(missing_frontend)
    })
}

fn embedded_response(path: &str) -> Option<Response> {
    let file = FrontendAssets::get(path)?;
    // Vite emits content-hashed JS/CSS under assets/; fonts are static.
    // Both can be cached forever — a rebuild changes their URLs/names.
    let cache = if path.starts_with("assets/") || path.starts_with("fonts/") {
        "public, max-age=31536000, immutable"
    } else {
        "no-cache"
    };
    Some(
        (
            [
                (header::CONTENT_TYPE, mime_for(path)),
                (header::CACHE_CONTROL, cache),
            ],
            Bytes::copy_from_slice(&file.data),
        )
            .into_response(),
    )
}

fn missing_frontend() -> Response {
    error(
        StatusCode::INTERNAL_SERVER_ERROR,
        "Chưa build frontend. Chạy: cd frontend && npm install && npm run build, rồi cargo build --release.",
    )
}

fn mime_for(path: &str) -> &'static str {
    match path
        .rsplit('.')
        .next()
        .unwrap_or("")
        .to_ascii_lowercase()
        .as_str()
    {
        "html" => "text/html; charset=utf-8",
        "css" => "text/css; charset=utf-8",
        "js" | "mjs" => "text/javascript; charset=utf-8",
        "json" => "application/json",
        "png" => "image/png",
        "jpg" | "jpeg" => "image/jpeg",
        "svg" => "image/svg+xml",
        "ico" => "image/x-icon",
        "ttf" => "font/ttf",
        "woff" => "font/woff",
        "woff2" => "font/woff2",
        "txt" => "text/plain; charset=utf-8",
        "webmanifest" => "application/manifest+json",
        _ => "application/octet-stream",
    }
}

async fn not_found() -> Response {
    error(StatusCode::NOT_FOUND, "Trang này không tồn tại.")
}

/* -------------------------------- API -------------------------------- */

#[derive(Serialize)]
struct Health {
    status: &'static str,
    version: &'static str,
    uptime_secs: u64,
}

async fn health(State(state): State<Arc<AppState>>) -> Json<Health> {
    Json(Health {
        status: "ok",
        version: VERSION,
        uptime_secs: state.started.elapsed().as_secs(),
    })
}

/// Locally, `localhost:8080` is an APK handout: opening the server on the
/// phone downloads the signed build instead of the web UI. The public
/// Serveo URL keeps the full app, and API/health checks still work.
async fn local_apk_only(req: Request, next: Next) -> Response {
    let local = req
        .headers()
        .get(header::HOST)
        .and_then(|value| value.to_str().ok())
        .map(is_local_host)
        .unwrap_or(false);

    let path = req.uri().path();
    let keep = !local
        || path == "/apk"
        || path == "/TubeReap-0.0.1A.apk"
        || path.starts_with("/api/")
        || path == "/icon.png"
        || path == "/icon-tubereap.png"
        || path == "/favicon.ico";

    if keep {
        next.run(req).await
    } else {
        apk_download().await
    }
}

fn is_local_host(host: &str) -> bool {
    let hostname = host.rsplit_once(':').map_or(host, |(name, _)| name);
    hostname.eq_ignore_ascii_case("localhost")
        || hostname == "127.0.0.1"
        || hostname == "[::1]"
}

/// Locate the locally built APK. The deploy script runs the server from
/// `webapp/`, so the repository copy is one directory up.
fn apk_path() -> std::path::PathBuf {
    if let Ok(path) = std::env::var("APK_PATH") {
        if !path.trim().is_empty() {
            return std::path::PathBuf::from(path);
        }
    }
    let mut candidates = vec![
        std::path::PathBuf::from("../android/TubeReap-0.0.1A.apk"),
        std::path::PathBuf::from("android/TubeReap-0.0.1A.apk"),
    ];
    if let Ok(home) = std::env::var("HOME") {
        candidates.push(
            std::path::PathBuf::from(home).join("tubereap/android/TubeReap-0.0.1A.apk"),
        );
    }
    candidates
        .into_iter()
        .find(|path| path.is_file())
        .unwrap_or_else(|| std::path::PathBuf::from("../android/TubeReap-0.0.1A.apk"))
}

/// GET /apk — serve the signed Android build from the same origin as the app.
async fn apk_download() -> Response {
    let filename = "TubeReap-0.0.1A.apk";
    let path = apk_path();
    let bytes = match tokio::fs::read(&path).await {
        Ok(bytes) => bytes,
        Err(err) => {
            eprintln!("Không đọc được APK tại {}: {err}", path.display());
            return error(
                StatusCode::NOT_FOUND,
                "Chưa có APK trên server. Hãy build bằng android/build-apk.sh trước.",
            );
        }
    };
    Response::builder()
        .header(
            header::CONTENT_TYPE,
            "application/vnd.android.package-archive",
        )
        .header(header::CONTENT_DISPOSITION, content_disposition(filename))
        .header(header::CONTENT_LENGTH, bytes.len())
        .header(header::CACHE_CONTROL, "public, max-age=3600")
        .body(Body::from(bytes))
        .unwrap_or_else(|_| {
            error(
                StatusCode::INTERNAL_SERVER_ERROR,
                "Không tạo được phản hồi APK.",
            )
        })
}

#[derive(Deserialize)]
struct UrlRequest {
    url: String,
}

#[derive(Serialize, Clone)]
struct FormatDto {
    format_id: String,
    ext: String,
    resolution: String,
    note: String,
    height: Option<u64>,
    tbr: Option<f64>,
    filesize: Option<u64>,
    audio_only: bool,
    protocol: Option<String>,
    selected: bool,
}

#[derive(Serialize, Clone)]
struct ThumbnailDto {
    url: String,
    width: Option<u64>,
    height: Option<u64>,
}

#[derive(Serialize)]
struct InfoDto {
    id: String,
    title: String,
    uploader: Option<String>,
    duration: Option<i64>,
    thumbnail: Option<String>,
    thumbnails: Vec<ThumbnailDto>,
    webpage_url: Option<String>,
    extractor: Option<String>,
    best: String,
    formats: Vec<FormatDto>,
}

/// POST /api/info — extract metadata + the format list.
async fn info(State(state): State<Arc<AppState>>, Json(req): Json<UrlRequest>) -> Response {
    let url = match validate_url(&req.url) {
        Ok(url) => url,
        Err(message) => return error(StatusCode::BAD_REQUEST, message),
    };

    let Ok(permit) = state.jobs.clone().acquire_owned().await else {
        return error(StatusCode::SERVICE_UNAVAILABLE, "Server đang bận.");
    };

    let join = tokio::task::spawn_blocking(move || {
        let _permit = permit;
        build_info(&url)
    })
    .await;

    match join {
        Ok(Ok(dto)) => Json(dto).into_response(),
        Ok(Err(message)) => error(StatusCode::BAD_GATEWAY, message),
        Err(err) => error(
            StatusCode::INTERNAL_SERVER_ERROR,
            format!("Tác vụ phân tích lỗi: {err}"),
        ),
    }
}

fn core_build_info(url: &str) -> Result<InfoDto, String> {
    let http = HttpClient::new();
    let mut video = ytdl::extract_video(&http, url).map_err(|err| err.to_string())?;
    ytdl::process_info(&mut video, "best").map_err(|err| err.to_string())?;

    let selected_id = video.format_id.clone();
    let best = selected_id.clone().unwrap_or_else(|| "best".to_string());
    let formats = video
        .formats
        .iter()
        .map(|format| {
            let id = format
                .format_id
                .clone()
                .unwrap_or_else(|| "default".to_string());
            FormatDto {
                selected: selected_id.as_deref() == Some(id.as_str()),
                format_id: id,
                ext: format
                    .ext
                    .clone()
                    .or_else(|| video.ext.clone())
                    .unwrap_or_else(|| "unknown".to_string()),
                resolution: ytdl::format_resolution(format),
                note: ytdl::format_note(format),
                height: format.height,
                tbr: format.tbr,
                filesize: format.filesize.or(format.filesize_approx),
                audio_only: format.vcodec.as_deref() == Some("none"),
                protocol: format.protocol.clone(),
            }
        })
        .collect();

    let mut thumbnails: Vec<ThumbnailDto> = video
        .thumbnails
        .iter()
        .map(|t| ThumbnailDto {
            url: t.url.clone(),
            width: t.width,
            height: t.height,
        })
        .collect();
    if thumbnails.is_empty() {
        if let Some(single) = &video.thumbnail {
            thumbnails.push(ThumbnailDto {
                url: single.clone(),
                width: None,
                height: None,
            });
        }
    }

    Ok(InfoDto {
        id: video.id.clone(),
        title: video.title.clone(),
        uploader: video.uploader.clone(),
        duration: video.duration,
        thumbnail: video.thumbnail.clone(),
        thumbnails,
        webpage_url: video.webpage_url.clone(),
        extractor: video.extractor_key.clone().or(video.extractor.clone()),
        best,
        formats,
    })
}

/* ------------------------- yt-dlp bridge ------------------------- */
// The Rust core intentionally has no YouTube extractor (see PLAN.md).
// For YouTube URLs (and as a fallback when the core cannot handle a
// page) the web server delegates extraction to the `yt-dlp` binary
// (override with YTDLP_PATH) and merges split audio/video streams
// with ffmpeg when available. Progressive/direct formats stream
// as-is; nothing is buffered on disk either way.

fn yt_dlp_bin() -> String {
    std::env::var("YTDLP_PATH").unwrap_or_else(|_| "yt-dlp".to_string())
}

fn yt_dlp_available() -> bool {
    Command::new(yt_dlp_bin())
        .arg("--version")
        .stdin(Stdio::null())
        .stdout(Stdio::null())
        .stderr(Stdio::null())
        .status()
        .map(|status| status.success())
        .unwrap_or(false)
}

/// Run a tool, capturing stdout to a temp file (no pipe deadlock),
/// with a hard timeout. Returns stdout on success, stderr tail on failure.
fn run_capture(exe: &str, args: &[String], timeout: Duration) -> Result<String, String> {
    let stamp = SystemTime::now()
        .duration_since(UNIX_EPOCH)
        .map(|d| d.as_nanos())
        .unwrap_or(0);
    let dir = std::env::temp_dir();
    let out_path = dir.join(format!("tubereap-out-{stamp}.txt"));
    let err_path = dir.join(format!("tubereap-err-{stamp}.txt"));
    let out_file = File::create(&out_path).map_err(|e| format!("Không tạo được tệp tạm: {e}"))?;
    let err_file = File::create(&err_path).map_err(|e| format!("Không tạo được tệp tạm: {e}"))?;

    let mut child = Command::new(exe)
        .args(args)
        .stdin(Stdio::null())
        .stdout(Stdio::from(out_file))
        .stderr(Stdio::from(err_file))
        .spawn()
        .map_err(|e| {
            format!(
                "Không khởi chạy được {exe}: {e}. Hãy cài yt-dlp (pip install yt-dlp) hoặc đặt biến YTDLP_PATH."
            )
        })?;

    let deadline = Instant::now() + timeout;
    let status = loop {
        match child.try_wait() {
            Ok(Some(status)) => break status,
            Ok(None) => {
                if Instant::now() >= deadline {
                    let _ = child.kill();
                    let _ = child.wait();
                    let _ = std::fs::remove_file(&out_path);
                    let _ = std::fs::remove_file(&err_path);
                    return Err(format!(
                        "{exe} quá thời gian cho phép ({}s).",
                        timeout.as_secs()
                    ));
                }
                std::thread::sleep(Duration::from_millis(100));
            }
            Err(e) => {
                let _ = std::fs::remove_file(&out_path);
                let _ = std::fs::remove_file(&err_path);
                return Err(format!("Lỗi chờ {exe}: {e}"));
            }
        }
    };

    let stdout = std::fs::read_to_string(&out_path).unwrap_or_default();
    let stderr = std::fs::read_to_string(&err_path).unwrap_or_default();
    let _ = std::fs::remove_file(&out_path);
    let _ = std::fs::remove_file(&err_path);

    if !status.success() {
        let mut lines: Vec<&str> = stderr.lines().rev().take(3).collect();
        lines.reverse();
        let detail = lines.join(" | ");
        return Err(if detail.is_empty() {
            format!("{exe} thất bại ({status}).")
        } else {
            format!("{exe} thất bại ({status}): {detail}")
        });
    }
    Ok(stdout)
}

fn yt_dlp_json(url: &str, format_spec: Option<&str>) -> Result<serde_json::Value, String> {
    let mut args: Vec<String> = vec!["-j".into(), "--no-playlist".into(), "--no-warnings".into()];
    if let Some(spec) = format_spec {
        args.push("-f".into());
        args.push(spec.to_string());
    }
    args.push("--".into());
    args.push(url.to_string());
    let text = run_capture(&yt_dlp_bin(), &args, Duration::from_secs(120))?;
    serde_json::from_str(&text).map_err(|e| format!("yt-dlp trả JSON không hợp lệ: {e}"))
}

fn is_youtube_url(url: &str) -> bool {
    let Ok(parsed) = url::Url::parse(url) else {
        return false;
    };
    let Some(host) = parsed.host_str() else {
        return false;
    };
    let host = host.to_ascii_lowercase();
    host == "youtube.com"
        || host.ends_with(".youtube.com")
        || host == "youtu.be"
        || host.ends_with(".youtube-nocookie.com")
}

fn build_info(url: &str) -> Result<InfoDto, String> {
    if is_youtube_url(url) {
        return yt_dlp_info(url);
    }
    match core_build_info(url) {
        Ok(dto) => Ok(dto),
        Err(core_err) => {
            if yt_dlp_available() {
                yt_dlp_info(url).map_err(|_| core_err)
            } else {
                Err(core_err)
            }
        }
    }
}

fn yt_dlp_info(url: &str) -> Result<InfoDto, String> {
    let value = yt_dlp_json(url, None)?;
    parse_yt_dlp_info(&value, url)
        .ok_or_else(|| "yt-dlp không tìm thấy định dạng tải được ở liên kết này.".to_string())
}

fn json_str<'a>(v: &'a serde_json::Value, key: &str) -> Option<&'a str> {
    v.get(key).and_then(|x| x.as_str())
}

fn json_u64(v: &serde_json::Value, key: &str) -> Option<u64> {
    v.get(key).and_then(|x| x.as_u64())
}

fn json_f64(v: &serde_json::Value, key: &str) -> Option<f64> {
    v.get(key).and_then(|x| x.as_f64())
}

/// Map a `yt-dlp -j` document to the web DTO. Keeps progressive and
/// video-only (to be merged server-side) rows plus audio rows;
/// drops storyboards and deduplicates by (height, ext) preferring
/// direct https URLs over HLS manifests.
fn parse_yt_dlp_info(v: &serde_json::Value, source_url: &str) -> Option<InfoDto> {
    let formats = v.get("formats")?.as_array()?;

    let mut videos: std::collections::HashMap<(u64, String), (i32, f64, FormatDto)> =
        std::collections::HashMap::new();
    let mut audios: std::collections::HashMap<(String, i64), (i64, FormatDto)> =
        std::collections::HashMap::new();
    let mut progressive_ids: std::collections::HashSet<String> = std::collections::HashSet::new();

    for f in formats {
        let media_url = match json_str(f, "url").filter(|u| !u.is_empty()) {
            Some(u) => u,
            None => match json_str(f, "manifest_url").filter(|u| !u.is_empty()) {
                Some(u) => u,
                None => continue,
            },
        };
        let ext = json_str(f, "ext").unwrap_or("bin").to_string();
        if ext == "mhtml" {
            continue;
        }
        let note = json_str(f, "format_note").unwrap_or("").to_string();
        if note.contains("storyboard") {
            continue;
        }
        let vcodec = json_str(f, "vcodec").unwrap_or("");
        let acodec = json_str(f, "acodec").unwrap_or("");
        if vcodec == "none" && acodec == "none" {
            continue;
        }

        let audio_only = vcodec == "none";
        let progressive = !vcodec.is_empty() && !acodec.is_empty() && acodec != "none";
        let height = json_u64(f, "height");
        let width = json_u64(f, "width");
        let resolution = match (width, height) {
            (Some(w), Some(h)) => format!("{w}x{h}"),
            (_, Some(h)) => format!("{h}p"),
            _ => json_str(f, "resolution").unwrap_or("unknown").to_string(),
        };

        let dto = FormatDto {
            format_id: json_str(f, "format_id").unwrap_or("best").to_string(),
            ext: ext.clone(),
            resolution,
            note,
            height,
            tbr: json_f64(f, "tbr"),
            filesize: json_u64(f, "filesize").or_else(|| json_u64(f, "filesize_approx")),
            audio_only,
            protocol: json_str(f, "protocol").map(|s| s.to_string()),
            selected: false,
        };

        if audio_only {
            let key = (ext.clone(), dto.tbr.map(|t| t.round() as i64).unwrap_or(-1));
            let size = dto.filesize.unwrap_or(0) as i64;
            match audios.get(&key) {
                Some((existing, _)) if *existing >= size => {}
                _ => {
                    audios.insert(key, (size, dto));
                }
            }
        } else {
            if progressive {
                progressive_ids.insert(dto.format_id.clone());
            }
            let direct_score = if media_url.contains(".m3u8") { 0 } else { 1 };
            let cand_tbr = dto.tbr.unwrap_or(0.0);
            let key = (height.unwrap_or(0), ext.clone());
            let replace = match videos.get(&key) {
                Some((score, tbr, _)) => (direct_score, cand_tbr) > (*score, *tbr),
                None => true,
            };
            if replace {
                videos.insert(key, (direct_score, cand_tbr, dto));
            }
        }
    }

    let mut video_rows: Vec<FormatDto> = videos.into_values().map(|(_, _, d)| d).collect();
    video_rows.sort_by(|a, b| {
        (b.height.unwrap_or(0), b.filesize.unwrap_or(0))
            .cmp(&(a.height.unwrap_or(0), a.filesize.unwrap_or(0)))
    });
    let mut audio_rows: Vec<FormatDto> = audios.into_values().map(|(_, d)| d).collect();
    audio_rows.sort_by(|a, b| {
        b.tbr
            .unwrap_or(0.0)
            .partial_cmp(&a.tbr.unwrap_or(0.0))
            .unwrap_or(std::cmp::Ordering::Equal)
            .then_with(|| b.filesize.unwrap_or(0).cmp(&a.filesize.unwrap_or(0)))
    });

    if video_rows.is_empty() && audio_rows.is_empty() {
        return None;
    }

    let best_id = video_rows
        .iter()
        .find(|row| progressive_ids.contains(&row.format_id))
        .map(|row| row.format_id.clone())
        .or_else(|| video_rows.first().map(|row| row.format_id.clone()))
        .or_else(|| audio_rows.first().map(|row| row.format_id.clone()))?;

    for row in video_rows.iter_mut().chain(audio_rows.iter_mut()) {
        row.selected = row.format_id == best_id;
    }

    let mut all = video_rows;
    all.extend(audio_rows);

    let mut thumbnails: Vec<ThumbnailDto> = Vec::new();
    {
        let mut seen: std::collections::HashSet<String> = std::collections::HashSet::new();
        if let Some(arr) = v.get("thumbnails").and_then(|x| x.as_array()) {
            for t in arr {
                if let Some(raw_url) = json_str(t, "url") {
                    // Bo anh storyboard (ten file la so hoac mq<so>).
                    let base = raw_url
                        .split('?')
                        .next()
                        .unwrap_or("")
                        .rsplit('/')
                        .next()
                        .unwrap_or("");
                    let stem = base.split('.').next().unwrap_or("");
                    let storyboard = !stem.is_empty()
                        && (stem.bytes().all(|b| b.is_ascii_digit())
                            || ["mq", "hq", "sd"].iter().any(|prefix| {
                                stem.len() > prefix.len()
                                    && stem.starts_with(prefix)
                                    && stem[prefix.len()..].bytes().all(|b| b.is_ascii_digit())
                            }));
                    if storyboard {
                        continue;
                    }
                    let url = if let Some(rest) = raw_url.strip_prefix("//") {
                        format!("https://{rest}")
                    } else {
                        raw_url.to_string()
                    };
                    if seen.insert(url.clone()) {
                        thumbnails.push(ThumbnailDto {
                            url,
                            width: json_u64(t, "width"),
                            height: json_u64(t, "height"),
                        });
                    }
                }
            }
        }
        if thumbnails.is_empty() {
            if let Some(single) = json_str(v, "thumbnail") {
                thumbnails.push(ThumbnailDto {
                    url: single.to_string(),
                    width: None,
                    height: None,
                });
            }
        }
    }

    Some(InfoDto {
        id: json_str(v, "id").unwrap_or("video").to_string(),
        title: json_str(v, "title").unwrap_or("video").to_string(),
        uploader: json_str(v, "uploader")
            .or_else(|| json_str(v, "channel"))
            .map(|s| s.to_string()),
        duration: json_u64(v, "duration").map(|d| d as i64),
        thumbnail: json_str(v, "thumbnail").map(|s| s.to_string()),
        thumbnails,
        webpage_url: Some(json_str(v, "webpage_url").unwrap_or(source_url).to_string()),
        extractor: Some(
            if is_youtube_url(source_url) {
                "YouTube"
            } else {
                "yt-dlp"
            }
            .to_string(),
        ),
        best: best_id,
        formats: all,
    })
}

#[derive(Deserialize)]
struct DownloadQuery {
    url: String,
    #[serde(default)]
    format: Option<String>,
    /// `probe=1`: extract + open the source, reply with headers only.
    /// The web UI uses this to surface extraction errors as JSON before
    /// triggering the real download, so a failure never saves an error file.
    #[serde(default)]
    probe: Option<String>,
    /// Set on the redirected copy of a download so it is not redirected again.
    #[serde(default)]
    direct: Option<String>,
}

/// Optional public base URL (for example a Cloudflare quick tunnel) that
/// should serve the media bytes instead of the Serveo tunnel. Serveo cuts
/// responses that run longer than ~10 seconds, so large downloads are
/// redirected around it while the UI stays on the stable named URL.
fn download_redirect_base() -> Option<String> {
    let from_file = std::env::var("DOWNLOAD_BASE_FILE")
        .ok()
        .and_then(|path| std::fs::read_to_string(path).ok());
    let value = from_file.or_else(|| std::env::var("PUBLIC_DOWNLOAD_BASE").ok())?;
    let value = value.trim().trim_end_matches('/');
    if (value.starts_with("https://") || value.starts_with("http://"))
        && !value.contains(char::is_whitespace)
    {
        Some(value.to_string())
    } else {
        None
    }
}

/// Host part of an absolute URL.
fn url_host(value: &str) -> &str {
    value
        .split("://")
        .nth(1)
        .unwrap_or(value)
        .split('/')
        .next()
        .unwrap_or("")
}

/// Localhost and LAN clients do not need the Cloudflare detour: they can
/// stream from the local server directly.
fn is_local_request_host(host: &str) -> bool {
    let hostname = if let Some(rest) = host.strip_prefix('[') {
        rest.split(']').next().unwrap_or("")
    } else {
        host.split(':').next().unwrap_or("")
    }
    .to_ascii_lowercase();
    if hostname == "localhost" || hostname == "::1" || hostname == "127.0.0.1" {
        return true;
    }
    if hostname.ends_with(".local") {
        return true;
    }
    if hostname.starts_with("192.168.") || hostname.starts_with("10.") {
        return true;
    }
    if let Some(rest) = hostname.strip_prefix("172.") {
        if let Some(octet) = rest.split('.').next().and_then(|s| s.parse::<u8>().ok()) {
            if (16..=31).contains(&octet) {
                return true;
            }
        }
    }
    false
}

/// GET /api/download — proxy the selected media to the browser.
async fn download(
    State(state): State<Arc<AppState>>,
    headers: HeaderMap,
    OriginalUri(uri): OriginalUri,
    Query(query): Query<DownloadQuery>,
) -> Response {
    let probe_only = query.probe.as_deref() == Some("1");
    if !probe_only && query.direct.as_deref() != Some("1") {
        if let Some(base) = download_redirect_base() {
            let host = headers
                .get(header::HOST)
                .and_then(|value| value.to_str().ok())
                .unwrap_or("");
            if !is_local_request_host(host) && !host.eq_ignore_ascii_case(url_host(&base)) {
                let separator = if uri.to_string().contains('?') {
                    '&'
                } else {
                    '?'
                };
                let location = format!("{base}{uri}{separator}direct=1");
                return Redirect::temporary(&location).into_response();
            }
        }
    }

    let url = match validate_url(&query.url) {
        Ok(url) => url,
        Err(message) => return error(StatusCode::BAD_REQUEST, message),
    };
    let format = match query.format {
        Some(spec) if !spec.trim().is_empty() => spec.trim().to_string(),
        _ => "best".to_string(),
    };
    if format.len() > 64
        || !format
            .chars()
            .all(|c| c.is_ascii_alphanumeric() || "-_./+*:,[]".contains(c))
    {
        return error(StatusCode::BAD_REQUEST, "Mã định dạng không hợp lệ.");
    }

    let Ok(permit) = state.jobs.clone().acquire_owned().await else {
        return error(StatusCode::SERVICE_UNAVAILABLE, "Server đang bận.");
    };

    let (meta_tx, meta_rx) = oneshot::channel::<Result<MediaMeta, String>>();
    let (chunk_tx, chunk_rx) = mpsc::channel::<Result<Bytes, std::io::Error>>(8);

    tokio::task::spawn_blocking(move || {
        let _permit = permit;
        stream_media(&url, &format, probe_only, meta_tx, chunk_tx);
    });

    let meta = match meta_rx.await {
        Ok(Ok(meta)) => meta,
        Ok(Err(message)) => return error(StatusCode::BAD_GATEWAY, message),
        Err(_) => {
            return error(
                StatusCode::INTERNAL_SERVER_ERROR,
                "Tác vụ tải dừng bất thường.",
            )
        }
    };

    let disposition = content_disposition(&meta.filename);
    let mut builder = Response::builder()
        .status(StatusCode::OK)
        .header(header::CONTENT_TYPE, meta.content_type)
        .header(header::CONTENT_DISPOSITION, disposition)
        .header(header::CACHE_CONTROL, "no-store")
        .header("x-content-type-options", "nosniff");

    // A probe replies with headers only, so it must not promise a body length.
    if !probe_only {
        if let Some(length) = meta.content_length {
            builder = builder.header(header::CONTENT_LENGTH, length);
        }
    }

    builder
        .body(Body::from_stream(ReceiverStream::new(chunk_rx)))
        .unwrap_or_else(|_| {
            error(
                StatusCode::INTERNAL_SERVER_ERROR,
                "Không tạo được phản hồi tải xuống.",
            )
        })
}

struct MediaMeta {
    filename: String,
    content_type: String,
    content_length: Option<u64>,
}

struct OpenedMedia {
    meta: MediaMeta,
    reader: Box<dyn Read + Send>,
}

/// Extract once, open the media URL and reply with everything needed to
/// build the HTTP response, then stream the body into `chunk_tx`.
fn stream_media(
    url: &str,
    format: &str,
    probe_only: bool,
    meta_tx: oneshot::Sender<Result<MediaMeta, String>>,
    chunk_tx: mpsc::Sender<Result<Bytes, std::io::Error>>,
) {
    let opened = match open_media(url, format) {
        Ok(opened) => opened,
        Err(message) => {
            let _ = meta_tx.send(Err(message));
            return;
        }
    };

    let OpenedMedia { meta, mut reader } = opened;
    if meta_tx.send(Ok(meta)).is_err() {
        return;
    }
    if probe_only {
        // Headers are on their way; drop the body without streaming it.
        return;
    }

    let mut buffer = vec![0u8; 64 * 1024];
    loop {
        match reader.read(&mut buffer) {
            Ok(0) => break,
            Ok(read) => {
                if chunk_tx
                    .blocking_send(Ok(Bytes::copy_from_slice(&buffer[..read])))
                    .is_err()
                {
                    break;
                }
            }
            Err(err) => {
                let _ = chunk_tx.blocking_send(Err(std::io::Error::other(err.to_string())));
                break;
            }
        }
    }
}

fn core_open_media(url: &str, format: &str) -> Result<OpenedMedia, String> {
    let http = HttpClient::new();
    let mut video = ytdl::extract_video(&http, url).map_err(|err| err.to_string())?;
    let selected = ytdl::process_info(&mut video, format).map_err(|err| err.to_string())?;
    if selected > 1 {
        return Err(
            "Chọn nhiều định dạng cùng lúc chưa được hỗ trợ. Hãy chọn một mã format.".to_string(),
        );
    }

    let media = video
        .url
        .clone()
        .ok_or_else(|| "Không tìm thấy liên kết media trong trang.".to_string())?;

    if matches!(video.protocol.as_deref(), Some("m3u8") | Some("f4m")) {
        return Err("Luồng HLS/F4M nằm ngoài phạm vi bản MVP.".to_string());
    }

    let filename = filename_for(&video);
    let referer = video.webpage_url.clone().filter(|page| page != &media);
    open_direct_url(&media, &filename, referer.as_deref())
}

fn open_direct_url(
    media: &str,
    filename: &str,
    referer: Option<&str>,
) -> Result<OpenedMedia, String> {
    let agent = ureq::AgentBuilder::new()
        .timeout_connect(Duration::from_secs(20))
        .timeout_read(Duration::from_secs(60))
        .redirects(10)
        .build();

    let mut request = agent
        .get(media)
        .set("User-Agent", tubereap::http::USER_AGENT)
        .set("Accept-Encoding", "identity");

    if let Some(page) = referer {
        if page != media {
            request = request.set("Referer", page);
        }
    }

    let response = match request.call() {
        Ok(response) => response,
        Err(ureq::Error::Status(code, _)) => {
            return Err(format!("Máy chủ nguồn trả về HTTP {code}."))
        }
        Err(ureq::Error::Transport(err)) => {
            return Err(format!("Không kết nối được tới nguồn: {err}"))
        }
    };

    if response.status() != 200 {
        return Err(format!("Máy chủ nguồn trả về HTTP {}.", response.status()));
    }

    let content_type = response
        .header("Content-Type")
        .map(|value| value.split(';').next().unwrap_or(value).trim().to_string())
        .filter(|value| !value.is_empty())
        .unwrap_or_else(|| "application/octet-stream".to_string());
    let content_length = response
        .header("Content-Length")
        .and_then(|value| value.trim().parse::<u64>().ok());

    Ok(OpenedMedia {
        meta: MediaMeta {
            filename: filename.to_string(),
            content_type,
            content_length,
        },
        reader: Box::new(response.into_reader()),
    })
}

fn open_media(url: &str, format: &str) -> Result<OpenedMedia, String> {
    if is_youtube_url(url) {
        return yt_dlp_open_media(url, format);
    }
    match core_open_media(url, format) {
        Ok(opened) => Ok(opened),
        Err(core_err) => {
            if yt_dlp_available() {
                yt_dlp_open_media(url, format)
            } else {
                Err(core_err)
            }
        }
    }
}

enum ResolvedMedia {
    Direct {
        url: String,
        filename: String,
        referer: Option<String>,
    },
    Merge {
        video_url: String,
        audio_url: String,
        filename: String,
        container: &'static str,
    },
    Hls {
        url: String,
        filename: String,
    },
    Mp3 {
        url: String,
        filename: String,
        bitrate: u32,
    },
    /// Khong co URL truc tiep (SABR/HLS): de yt-dlp tu tai roi day stdout.
    Pipe {
        args: Vec<String>,
        filename: String,
        content_type: String,
    },
    /// yt-dlp tai va ghep video+audio ra stdout (MPEG-TS), ffmpeg remux sang
    /// container phu hop de trinh duyet phat duoc.
    PipeRemux {
        args: Vec<String>,
        filename: String,
        container: &'static str,
    },
    /// yt-dlp tai audio goc ra stdout, ffmpeg ma hoa thanh MP3.
    PipeMp3 {
        args: Vec<String>,
        filename: String,
        bitrate: u32,
    },
}

fn translate_spec(spec: &str) -> String {
    match spec {
        "mp3" => "bestaudio/best".to_string(),
        "mp4" | "webm" | "mkv" | "m4a" | "opus" => {
            format!("best[ext={spec}]/worst[ext={spec}]")
        }
        other => other.to_string(),
    }
}

fn yt_dlp_open_media(url: &str, spec: &str) -> Result<OpenedMedia, String> {
    match yt_dlp_resolve(url, spec)? {
        ResolvedMedia::Direct {
            url: media_url,
            filename,
            referer,
        } => open_direct_url(&media_url, &filename, referer.as_deref()),
        ResolvedMedia::Merge {
            video_url,
            audio_url,
            filename,
            container,
        } => {
            let reader = spawn_ffmpeg_merge(&video_url, &audio_url, container)?;
            Ok(OpenedMedia {
                meta: MediaMeta {
                    filename,
                    content_type: if container == "mp4" {
                        "video/mp4".to_string()
                    } else {
                        "video/x-matroska".to_string()
                    },
                    content_length: None,
                },
                reader: Box::new(reader),
            })
        }
        ResolvedMedia::Mp3 {
            url: media_url,
            filename,
            bitrate,
        } => {
            let reader = spawn_ffmpeg_mp3(&media_url, bitrate)?;
            Ok(OpenedMedia {
                meta: MediaMeta {
                    filename,
                    content_type: "audio/mpeg".to_string(),
                    content_length: None,
                },
                reader: Box::new(reader),
            })
        }
        ResolvedMedia::Pipe {
            args,
            filename,
            content_type,
        } => {
            let reader = spawn_yt_dlp_pipe(&args)?;
            Ok(OpenedMedia {
                meta: MediaMeta {
                    filename,
                    content_type,
                    content_length: None,
                },
                reader: Box::new(reader),
            })
        }
        ResolvedMedia::PipeRemux {
            args,
            filename,
            container,
        } => {
            let reader = spawn_ytdlp_remux(&args, container)?;
            Ok(OpenedMedia {
                meta: MediaMeta {
                    filename,
                    content_type: if container == "mp4" {
                        "video/mp4".to_string()
                    } else {
                        "video/x-matroska".to_string()
                    },
                    content_length: None,
                },
                reader: Box::new(reader),
            })
        }
        ResolvedMedia::PipeMp3 {
            args,
            filename,
            bitrate,
        } => {
            let reader = spawn_ytdlp_mp3(&args, bitrate)?;
            Ok(OpenedMedia {
                meta: MediaMeta {
                    filename,
                    content_type: "audio/mpeg".to_string(),
                    content_length: None,
                },
                reader: Box::new(reader),
            })
        }
        ResolvedMedia::Hls {
            url: manifest,
            filename,
        } => {
            let reader = spawn_ffmpeg_single(&manifest)?;
            Ok(OpenedMedia {
                meta: MediaMeta {
                    filename,
                    content_type: "video/mp4".to_string(),
                    content_length: None,
                },
                reader: Box::new(reader),
            })
        }
    }
}

/// Prefer the exact requested format, but fall back to another MP4 of the
/// same height or lower when YouTube makes it unavailable (PO token, region,
/// or a format that exists in the listing but cannot be fetched).
fn yt_video_pair_spec(yt_spec: &str, height: Option<u64>) -> String {
    let base = if yt_spec.contains('+') {
        yt_spec.to_string()
    } else {
        format!("{yt_spec}+bestaudio[ext=m4a]/{yt_spec}+bestaudio")
    };
    let limit = height.map(|h| format!("[height<={h}]")).unwrap_or_default();
    format!(
        "{base}/bestvideo[ext=mp4]{limit}+bestaudio[ext=m4a]/best[ext=mp4]{limit}/best[ext=mp4]/best"
    )
}

/// Same idea for a format that already contains audio.
fn yt_muxed_spec(yt_spec: &str, height: Option<u64>) -> String {
    match height {
        Some(h) => format!("{yt_spec}/best[ext=mp4][height<={h}]/best[ext=mp4]/best"),
        None => format!("{yt_spec}/best[ext=mp4]/best"),
    }
}

fn merge_pair(
    req: &[serde_json::Value],
    title: &str,
    id: &str,
    source_url: &str,
    yt_spec: &str,
) -> Result<ResolvedMedia, String> {
    let vext = json_str(&req[0], "ext").unwrap_or("mp4");
    let aext = json_str(&req[1], "ext").unwrap_or("");
    let container: &'static str = if vext == "mp4" && (aext == "m4a" || aext == "mp4") {
        "mp4"
    } else {
        "mkv"
    };
    let filename = sanitize_filename(&format!("{title}-{id}.{container}"));
    if is_youtube_url(source_url) {
        let pair_spec = yt_video_pair_spec(yt_spec, json_u64(&req[0], "height"));
        return Ok(ResolvedMedia::PipeRemux {
            args: yt_pipe_args(source_url, &pair_spec, Some(container)),
            filename,
            container,
        });
    }
    let video_url = json_str(&req[0], "url").filter(|u| !u.is_empty());
    let audio_url = json_str(&req[1], "url").filter(|u| !u.is_empty());
    match (video_url, audio_url) {
        (Some(v), Some(a)) => Ok(ResolvedMedia::Merge {
            video_url: v.to_string(),
            audio_url: a.to_string(),
            filename,
            container,
        }),
        _ => {
            let pair_spec = format!("{yt_spec}+bestaudio[ext=m4a]/{yt_spec}+bestaudio");
            Ok(ResolvedMedia::Pipe {
                args: yt_pipe_args(source_url, &pair_spec, Some(container)),
                filename,
                content_type: if container == "mp4" {
                    "video/mp4".to_string()
                } else {
                    "video/x-matroska".to_string()
                },
            })
        }
    }
}

fn resolve_single(
    f: &serde_json::Value,
    title: &str,
    id: &str,
    webpage: Option<String>,
    source_url: &str,
    yt_spec: &str,
) -> Result<ResolvedMedia, String> {
    let ext = json_str(f, "ext").unwrap_or("bin").to_string();
    let vcodec = json_str(f, "vcodec").unwrap_or("");
    let acodec = json_str(f, "acodec").unwrap_or("");
    let video_only = !vcodec.is_empty() && vcodec != "none" && acodec == "none";
    let audio_only = vcodec == "none";

    // YouTube's direct googlevideo URLs are throttled to a few KB/s for
    // non-yt-dlp clients, which makes long downloads stall behind free
    // tunnels. Let yt-dlp fetch the bytes and pipe them to the browser.
    if is_youtube_url(source_url) {
        if video_only {
            let pair_spec = yt_video_pair_spec(yt_spec, json_u64(f, "height"));
            let container: &'static str = if ext == "mp4" { "mp4" } else { "mkv" };
            return Ok(ResolvedMedia::PipeRemux {
                args: yt_pipe_args(source_url, &pair_spec, Some(container)),
                filename: sanitize_filename(&format!("{title}-{id}.{container}")),
                container,
            });
        }
        let spec = if audio_only {
            format!("{yt_spec}/bestaudio[ext=m4a]/bestaudio/best")
        } else {
            yt_muxed_spec(yt_spec, json_u64(f, "height"))
        };
        return Ok(ResolvedMedia::Pipe {
            args: yt_pipe_args(source_url, &spec, None),
            filename: sanitize_filename(&format!("{title}-{id}.{ext}")),
            content_type: content_type_for_ext(&ext, audio_only),
        });
    }

    let media = json_str(f, "url")
        .filter(|u| !u.is_empty())
        .map(|s| s.to_string())
        .or_else(|| json_str(f, "manifest_url").map(|s| s.to_string()));

    let Some(media) = media else {
        // Khong co URL truc tiep (SABR): de yt-dlp tu tai roi day stdout.
        if video_only {
            let pair_spec = yt_video_pair_spec(yt_spec, json_u64(f, "height"));
            let container: &'static str = if ext == "mp4" { "mp4" } else { "mkv" };
            return Ok(ResolvedMedia::Pipe {
                args: yt_pipe_args(source_url, &pair_spec, Some(container)),
                filename: sanitize_filename(&format!("{title}-{id}.{container}")),
                content_type: if container == "mp4" {
                    "video/mp4".to_string()
                } else {
                    "video/x-matroska".to_string()
                },
            });
        }
        let spec = if audio_only {
            format!("{yt_spec}/bestaudio[ext=m4a]/bestaudio/best")
        } else {
            yt_muxed_spec(yt_spec, json_u64(f, "height"))
        };
        return Ok(ResolvedMedia::Pipe {
            args: yt_pipe_args(source_url, &spec, None),
            filename: sanitize_filename(&format!("{title}-{id}.{ext}")),
            content_type: content_type_for_ext(&ext, audio_only),
        });
    };

    if media.contains(".m3u8") {
        return Ok(ResolvedMedia::Hls {
            filename: sanitize_filename(&format!("{title}-{id}.mp4")),
            url: media,
        });
    }

    if video_only {
        let pair_spec = format!("{yt_spec}+bestaudio[ext=m4a]/{yt_spec}+bestaudio");
        let v2 = yt_dlp_json(source_url, Some(&pair_spec))?;
        if let Some(req) = v2
            .get("requested_formats")
            .and_then(|x| x.as_array())
            .filter(|r| r.len() >= 2)
        {
            return merge_pair(req, title, id, source_url, yt_spec);
        }
        return Err("Không ghép được video + audio (thiếu định dạng audio).".to_string());
    }

    Ok(ResolvedMedia::Direct {
        filename: sanitize_filename(&format!("{title}-{id}.{ext}")),
        url: media,
        referer: webpage,
    })
}

fn parse_mp3_spec(spec: &str) -> Option<(String, u32)> {
    let rest = spec.strip_prefix("mp3:")?;
    let (id, kbps) = rest.rsplit_once(':')?;
    if id.is_empty() {
        return None;
    }
    Some((id.to_string(), kbps.parse().ok()?))
}

fn find_format_value<'a>(v: &'a serde_json::Value, id: &str) -> Option<&'a serde_json::Value> {
    if let Some(req) = v.get("requested_formats").and_then(|x| x.as_array()) {
        if let Some(f) = req.iter().find(|f| json_str(f, "format_id") == Some(id)) {
            return Some(f);
        }
    }
    if let Some(fmts) = v.get("formats").and_then(|x| x.as_array()) {
        if let Some(f) = fmts.iter().find(|f| json_str(f, "format_id") == Some(id)) {
            return Some(f);
        }
    }
    if json_str(v, "format_id") == Some(id) {
        return Some(v);
    }
    None
}

fn resolve_mp3(url: &str, src_id: &str, bitrate: u32) -> Result<ResolvedMedia, String> {
    // Thu dung dung format id; neu yt-dlp khong nhan id do (link truc tiep),
    // lay thong tin chung roi chon format yt-dlp da chon / dinh dang dau tien.
    let v = yt_dlp_json(url, Some(src_id)).or_else(|_| yt_dlp_json(url, None))?;
    let title = json_str(&v, "title").unwrap_or("video").to_string();
    let id = json_str(&v, "id").unwrap_or("video").to_string();
    if is_youtube_url(url) {
        return Ok(ResolvedMedia::PipeMp3 {
            args: yt_audio_pipe_args(url, src_id),
            filename: sanitize_filename(&format!("{title}-{id}.mp3")),
            bitrate,
        });
    }
    let f = find_format_value(&v, src_id)
        .or_else(|| {
            v.get("requested_formats")
                .and_then(|x| x.as_array())
                .and_then(|arr| arr.first())
        })
        .or_else(|| {
            v.get("formats")
                .and_then(|x| x.as_array())
                .and_then(|arr| arr.first())
        })
        .or_else(|| {
            if json_str(&v, "url").is_some() {
                Some(&v)
            } else {
                None
            }
        })
        .ok_or_else(|| "Không tìm thấy định dạng audio nguồn.".to_string())?;
    let ext = json_str(f, "ext").unwrap_or("").to_string();
    let filename = sanitize_filename(&format!("{title}-{id}.mp3"));
    let media = json_str(f, "url").filter(|u| !u.is_empty());
    match media {
        Some(media) if ext == "mp3" => {
            let referer = json_str(&v, "webpage_url").map(|s| s.to_string());
            return Ok(ResolvedMedia::Direct {
                url: media.to_string(),
                filename,
                referer,
            });
        }
        Some(media) => {
            return Ok(ResolvedMedia::Mp3 {
                url: media.to_string(),
                filename,
                bitrate,
            });
        }
        None => {
            return Ok(ResolvedMedia::PipeMp3 {
                args: yt_audio_pipe_args(url, src_id),
                filename,
                bitrate,
            });
        }
    }
}

fn yt_dlp_resolve(url: &str, spec: &str) -> Result<ResolvedMedia, String> {
    if let Some((src_id, bitrate)) = parse_mp3_spec(spec) {
        return resolve_mp3(url, &src_id, bitrate);
    }
    if !yt_dlp_available() {
        return Err(
            "Server chưa cài yt-dlp nên không tải được link này. Hãy cài yt-dlp (pip install yt-dlp) hoặc đặt biến YTDLP_PATH."
                .to_string(),
        );
    }
    let yt_spec = translate_spec(spec);
    let v = yt_dlp_json(url, Some(&yt_spec))?;
    let title = json_str(&v, "title").unwrap_or("video").to_string();
    let id = json_str(&v, "id").unwrap_or("video").to_string();
    let webpage = json_str(&v, "webpage_url").map(|s| s.to_string());

    if let Some(req) = v
        .get("requested_formats")
        .and_then(|x| x.as_array())
        .filter(|r| !r.is_empty())
    {
        if req.len() >= 2 {
            return merge_pair(req, &title, &id, url, &yt_spec);
        }
        return resolve_single(&req[0], &title, &id, webpage, url, &yt_spec);
    }
    resolve_single(&v, &title, &id, webpage, url, &yt_spec)
}

struct ProcessReader {
    child: Child,
    stdout: ChildStdout,
    /// Upstream process in a pipeline (for example yt-dlp feeding ffmpeg).
    extra: Option<Child>,
}

impl Read for ProcessReader {
    fn read(&mut self, buf: &mut [u8]) -> std::io::Result<usize> {
        self.stdout.read(buf)
    }
}

impl Drop for ProcessReader {
    fn drop(&mut self) {
        if matches!(self.child.try_wait(), Ok(None)) {
            let _ = self.child.kill();
        }
        if let Some(extra) = self.extra.as_mut() {
            if matches!(extra.try_wait(), Ok(None)) {
                let _ = extra.kill();
            }
        }
    }
}

fn ffmpeg_bin() -> String {
    std::env::var("FFMPEG_PATH").unwrap_or_else(|_| "ffmpeg".to_string())
}

fn yt_pipe_args(url: &str, format_arg: &str, merge: Option<&str>) -> Vec<String> {
    let mut args: Vec<String> = vec![
        "--no-warnings".to_string(),
        "--no-playlist".to_string(),
        "-f".to_string(),
        format_arg.to_string(),
    ];
    if let Some(container) = merge {
        args.push("--merge-output-format".to_string());
        args.push(container.to_string());
    }
    args.extend([
        "-o".to_string(),
        "-".to_string(),
        "--".to_string(),
        url.to_string(),
    ]);
    args
}

fn yt_audio_pipe_args(url: &str, src_id: &str) -> Vec<String> {
    vec![
        "--no-warnings".to_string(),
        "--no-playlist".to_string(),
        "-f".to_string(),
        format!("{src_id}/bestaudio[ext=m4a]/bestaudio/best"),
        "-o".to_string(),
        "-".to_string(),
        "--".to_string(),
        url.to_string(),
    ]
}

fn spawn_yt_dlp_pipe(args: &[String]) -> Result<ProcessReader, String> {
    let mut child = Command::new(yt_dlp_bin())
        .args(args)
        .stdin(Stdio::null())
        .stdout(Stdio::piped())
        .stderr(Stdio::null())
        .spawn()
        .map_err(|e| format!("Không khởi chạy được yt-dlp: {e}"))?;
    let stdout = child
        .stdout
        .take()
        .ok_or_else(|| "yt-dlp không có stdout.".to_string())?;
    Ok(ProcessReader {
        child,
        stdout,
        extra: None,
    })
}

fn spawn_ytdlp_ffmpeg(args: &[String], ffargs: &[String]) -> Result<ProcessReader, String> {
    let mut ytdlp = Command::new(yt_dlp_bin())
        .args(args)
        .stdin(Stdio::null())
        .stdout(Stdio::piped())
        .stderr(Stdio::null())
        .spawn()
        .map_err(|e| format!("Không khởi chạy được yt-dlp: {e}"))?;
    let ytdlp_out = ytdlp
        .stdout
        .take()
        .ok_or_else(|| "yt-dlp không có stdout.".to_string())?;

    let mut ffmpeg = Command::new(ffmpeg_bin())
        .args(ffargs)
        .stdin(Stdio::from(ytdlp_out))
        .stdout(Stdio::piped())
        .stderr(Stdio::null())
        .spawn()
        .map_err(|e| {
            let _ = ytdlp.kill();
            format!("Không khởi chạy được ffmpeg: {e}")
        })?;
    let stdout = ffmpeg
        .stdout
        .take()
        .ok_or_else(|| "ffmpeg không có stdout.".to_string())?;
    Ok(ProcessReader {
        child: ffmpeg,
        stdout,
        extra: Some(ytdlp),
    })
}

/// Let yt-dlp fetch and merge video+audio, then remux its MPEG-TS stdout
/// into the requested container without re-encoding.
fn spawn_ytdlp_remux(args: &[String], container: &str) -> Result<ProcessReader, String> {
    let mut ffargs: Vec<String> = vec![
        "-hide_banner".into(),
        "-loglevel".into(),
        "error".into(),
        "-i".into(),
        "pipe:0".into(),
        "-c".into(),
        "copy".into(),
    ];
    if container == "mp4" {
        ffargs.extend([
            "-bsf:a".into(),
            "aac_adtstoasc".into(),
            "-movflags".into(),
            "frag_keyframe+empty_moov".into(),
            "-f".into(),
            "mp4".into(),
        ]);
    } else {
        ffargs.extend(["-f".into(), "matroska".into()]);
    }
    ffargs.push("pipe:1".into());
    spawn_ytdlp_ffmpeg(args, &ffargs)
}

/// Let yt-dlp fetch the source audio, then encode it to MP3 on the fly.
fn spawn_ytdlp_mp3(args: &[String], bitrate: u32) -> Result<ProcessReader, String> {
    let ffargs = vec![
        "-hide_banner".to_string(),
        "-loglevel".to_string(),
        "error".to_string(),
        "-i".to_string(),
        "pipe:0".to_string(),
        "-vn".to_string(),
        "-c:a".to_string(),
        "libmp3lame".to_string(),
        "-b:a".to_string(),
        format!("{bitrate}k"),
        "-f".to_string(),
        "mp3".to_string(),
        "pipe:1".to_string(),
    ];
    spawn_ytdlp_ffmpeg(args, &ffargs)
}

fn content_type_for_ext(ext: &str, audio_only: bool) -> String {
    match ext {
        "mp4" => {
            if audio_only {
                "audio/mp4"
            } else {
                "video/mp4"
            }
        }
        "webm" => {
            if audio_only {
                "audio/webm"
            } else {
                "video/webm"
            }
        }
        "m4a" => "audio/mp4",
        "mp3" => "audio/mpeg",
        "mkv" => "video/x-matroska",
        _ => "application/octet-stream",
    }
    .to_string()
}

fn spawn_ffmpeg(args: &[String]) -> Result<ProcessReader, String> {
    let mut child = Command::new(ffmpeg_bin())
        .args(args)
        .stdin(Stdio::null())
        .stdout(Stdio::piped())
        .stderr(Stdio::null())
        .spawn()
        .map_err(|e| format!("Không khởi chạy được ffmpeg: {e}"))?;
    let stdout = child
        .stdout
        .take()
        .ok_or_else(|| "ffmpeg không có stdout.".to_string())?;
    Ok(ProcessReader {
        child,
        stdout,
        extra: None,
    })
}

fn spawn_ffmpeg_merge(video: &str, audio: &str, container: &str) -> Result<ProcessReader, String> {
    let mut args: Vec<String> = vec![
        "-hide_banner".into(),
        "-loglevel".into(),
        "error".into(),
        "-i".into(),
        video.to_string(),
        "-i".into(),
        audio.to_string(),
        "-map".into(),
        "0:v:0".into(),
        "-map".into(),
        "1:a:0".into(),
        "-c".into(),
        "copy".into(),
    ];
    if container == "mp4" {
        args.extend([
            "-movflags".to_string(),
            "frag_keyframe+empty_moov".to_string(),
            "-f".to_string(),
            "mp4".to_string(),
        ]);
    } else {
        args.extend(["-f".to_string(), "matroska".to_string()]);
    }
    args.push("pipe:1".to_string());
    spawn_ffmpeg(&args)
}

fn spawn_ffmpeg_single(input: &str) -> Result<ProcessReader, String> {
    let args: Vec<String> = vec![
        "-hide_banner".into(),
        "-loglevel".into(),
        "error".into(),
        "-i".into(),
        input.to_string(),
        "-c".into(),
        "copy".into(),
        "-movflags".into(),
        "frag_keyframe+empty_moov".into(),
        "-f".into(),
        "mp4".into(),
        "pipe:1".into(),
    ];
    spawn_ffmpeg(&args)
}

fn spawn_ffmpeg_mp3(input: &str, bitrate_kbps: u32) -> Result<ProcessReader, String> {
    let args: Vec<String> = vec![
        "-hide_banner".into(),
        "-loglevel".into(),
        "error".into(),
        "-i".into(),
        input.to_string(),
        "-vn".into(),
        "-c:a".into(),
        "libmp3lame".into(),
        "-b:a".into(),
        format!("{bitrate_kbps}k"),
        "-f".into(),
        "mp3".into(),
        "pipe:1".into(),
    ];
    spawn_ffmpeg(&args)
}

fn filename_for(video: &VideoInfo) -> String {
    let raw = tubereap::util::template::prepare_filename(video, DEFAULT_TEMPLATE, "NA")
        .unwrap_or_else(|_| {
            format!(
                "{}.{}",
                video.id,
                video.ext.clone().unwrap_or_else(|| "bin".to_string())
            )
        });
    sanitize_filename(&raw)
}

fn sanitize_filename(name: &str) -> String {
    let cleaned: String = name
        .chars()
        .map(|c| {
            if c.is_control() || "/\\:*?\"<>|".contains(c) {
                '_'
            } else {
                c
            }
        })
        .collect();
    let cleaned = cleaned.trim().trim_matches('.').trim();
    let mut out: String = cleaned.chars().take(120).collect();
    if out.is_empty() {
        out = "tubereap-media".to_string();
    }
    out
}

fn content_disposition(filename: &str) -> String {
    let ascii: String = filename
        .chars()
        .map(|c| {
            if c.is_ascii_alphanumeric() || "-_.".contains(c) {
                c
            } else {
                '_'
            }
        })
        .collect();
    format!(
        "attachment; filename=\"{ascii}\"; filename*=UTF-8''{}",
        rfc5987(filename)
    )
}

/// Percent-encode a filename for the RFC 5987 `filename*` parameter.
fn rfc5987(value: &str) -> String {
    let mut out = String::with_capacity(value.len());
    for byte in value.bytes() {
        match byte {
            b'A'..=b'Z'
            | b'a'..=b'z'
            | b'0'..=b'9'
            | b'!'
            | b'#'
            | b'$'
            | b'&'
            | b'+'
            | b'-'
            | b'.'
            | b'^'
            | b'_'
            | b'`'
            | b'|'
            | b'~' => out.push(byte as char),
            _ => out.push_str(&format!("%{byte:02X}")),
        }
    }
    out
}

fn error(status: StatusCode, message: impl Into<String>) -> Response {
    let message: String = message.into();
    (status, Json(serde_json::json!({ "error": message }))).into_response()
}

fn validate_url(raw: &str) -> Result<String, String> {
    let url = raw.trim();
    if url.is_empty() {
        return Err("Hãy nhập liên kết media trước khi tải.".to_string());
    }
    if url.len() > 4096 {
        return Err("Liên kết quá dài.".to_string());
    }
    let parsed = url::Url::parse(url)
        .map_err(|_| "Hãy nhập một URL hợp lệ bắt đầu bằng https:// hoặc http://.".to_string())?;
    if !matches!(parsed.scheme(), "http" | "https") {
        return Err("Chỉ hỗ trợ liên kết http:// và https://.".to_string());
    }
    if parsed.host_str().is_none() {
        return Err("URL thiếu tên miền.".to_string());
    }
    Ok(parsed.to_string())
}

async fn shutdown_signal() {
    let _ = tokio::signal::ctrl_c().await;
    println!("\n👋 Đang tắt TubeReap web…");
}

#[cfg(test)]
mod tests {
    use super::*;

    #[test]
    fn rejects_non_http_urls() {
        assert!(validate_url("file:///etc/passwd").is_err());
        assert!(validate_url("javascript:alert(1)").is_err());
        assert!(validate_url("").is_err());
        assert!(validate_url("https://example.com/a.mp4").is_ok());
    }

    #[test]
    fn rfc5987_encodes_utf8() {
        assert_eq!(rfc5987("Video mới.mp4"), "Video%20m%E1%BB%9Bi.mp4");
    }

    #[test]
    fn filename_is_header_safe() {
        assert_eq!(sanitize_filename("a/b:c?.mp4"), "a_b_c_.mp4");
    }

    #[test]
    fn disposition_has_both_names() {
        let value = content_disposition("Nhạc.mp3");
        assert!(value.starts_with("attachment; filename=\"Nh_c.mp3\""));
        assert!(value.contains("filename*=UTF-8''Nh%E1%BA%A1c.mp3"));
    }

    #[test]
    fn detects_youtube_urls() {
        assert!(is_youtube_url("https://www.youtube.com/watch?v=abc"));
        assert!(is_youtube_url("https://youtu.be/abc"));
        assert!(is_youtube_url("https://music.youtube.com/watch?v=abc"));
        assert!(!is_youtube_url("https://example.com/video.mp4"));
        assert!(!is_youtube_url("not a url"));
    }

    #[test]
    fn detects_local_hosts() {
        assert!(is_local_host("localhost:8080"));
        assert!(is_local_host("LOCALHOST"));
        assert!(is_local_host("127.0.0.1:8080"));
        assert!(is_local_host("[::1]:8080"));
        assert!(!is_local_host("tubereap.serveousercontent.com"));
        assert!(!is_local_host("192.168.1.10:8080"));
    }

    #[test]
    fn parses_mp3_spec() {
        assert_eq!(
            parse_mp3_spec("mp3:251:128"),
            Some(("251".to_string(), 128))
        );
        assert_eq!(parse_mp3_spec("251"), None);
        assert_eq!(parse_mp3_spec("mp3::128"), None);
        assert_eq!(parse_mp3_spec("mp3:251:abc"), None);
    }

    #[test]
    fn parses_yt_dlp_formats_and_dedupes() {
        let v = serde_json::json!({
            "id": "abc123",
            "title": "Test Video",
            "uploader": "Tester",
            "duration": 61,
            "thumbnail": "https://example.com/t.jpg",
            "webpage_url": "https://www.youtube.com/watch?v=abc123",
            "formats": [
                {"format_id":"22","ext":"mp4","url":"https://example.com/720.mp4","protocol":"https","width":1280,"height":720,"vcodec":"avc1","acodec":"mp4a","tbr":1200.0,"filesize":1000,"format_note":"720p"},
                {"format_id":"137","ext":"mp4","url":"https://example.com/1080.mp4","protocol":"https","width":1920,"height":1080,"vcodec":"avc1","acodec":"none","tbr":2500.0,"format_note":"1080p"},
                {"format_id":"248","ext":"webm","url":"https://example.com/1080.webm","protocol":"https","width":1920,"height":1080,"vcodec":"vp9","acodec":"none","tbr":1800.0},
                {"format_id":"399","ext":"mp4","url":"https://example.com/1080.m3u8","protocol":"m3u8_native","height":1080,"vcodec":"av01","acodec":"none","tbr":1500.0},
                {"format_id":"sb0","ext":"mhtml","url":"https://example.com/sb.jpg","protocol":"mhtml","vcodec":"none","acodec":"none","format_note":"storyboard"},
                {"format_id":"140","ext":"m4a","url":"https://example.com/a.m4a","protocol":"https","vcodec":"none","acodec":"mp4a","tbr":128.0},
                {"format_id":"251","ext":"webm","url":"https://example.com/a.webm","protocol":"https","vcodec":"none","acodec":"opus","tbr":140.0}
            ]
        });
        let dto = parse_yt_dlp_info(&v, "https://www.youtube.com/watch?v=abc123").expect("dto");
        assert_eq!(dto.title, "Test Video");
        assert_eq!(dto.best, "22");
        assert_eq!(dto.formats.iter().filter(|f| !f.audio_only).count(), 3);
        assert_eq!(dto.formats.iter().filter(|f| f.audio_only).count(), 2);
        assert!(dto
            .formats
            .iter()
            .all(|f| f.format_id != "sb0" && f.format_id != "399"));
        assert!(dto
            .formats
            .iter()
            .any(|f| f.format_id == "22" && f.selected));
    }
}
