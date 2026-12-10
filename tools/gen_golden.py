#!/usr/bin/env python3
"""Generate golden fixtures from the pinned youtube-dl Python source.

Run from the repository root:
    PYTHONPATH=../youtube-dl-src python3 tools/gen_golden.py utils \
        > rust/tubereap/tests/fixtures/golden/utils.json

The fixtures are committed so `cargo test` never needs Python. Provenance
(commit hash and Python version) is embedded in the output.
"""
import json
import os
import subprocess
import sys

SRC = os.environ.get("YOUTUBE_DL_SRC", os.path.join(os.path.dirname(__file__), "..", "..", "youtube-dl-src"))
sys.path.insert(0, os.path.abspath(SRC))

from youtube_dl import YoutubeDL  # noqa: E402
from youtube_dl import utils  # noqa: E402


def meta():
    try:
        commit = subprocess.check_output(
            ["git", "-C", SRC, "rev-parse", "HEAD"], text=True).strip()
    except Exception:
        commit = "unknown"
    return {
        "source": "youtube-dl",
        "commit": commit,
        "python": sys.version.split()[0],
        "generator": "tools/gen_golden.py",
    }


def utils_cases():
    entities = [
        "a &amp; b", "&quot;x&quot;", "&#39;", "&#x41;", "&#x1F600;",
        "&notanentity;", "A & B", "&;", "&amp", "&&amp;", "&lt;&gt;",
        "&nbsp;", "&copy;", "&Eacute;", "&mdash;", "&hellip;",
        "&frac12;", "&sup2;", "&euro;", "&Alpha;", "&alpha;",
        "&CounterClockwiseContourIntegral;", "&NotEqualTilde;",
        "x&y;", "&amp;amp;", "&#0;", "&#x110000;",
    ]
    clean = [
        "a<br>b", "a<BR />b", "<p>a</p><p>b</p>", "<b>A &amp; B</b>",
        "  x  ", "line1\nline2", "<i>a</i><br/><br /><b>b</b>",
        "a < b", "<!-- comment -->text", "<p>one</p><p>two</p>",
    ]
    names = [
        "A & B: test/title", "  keep  ", "a__b___c", "__a__", "---",
        "...", "", "a?b\"c:d/e\\f|g*h<i>j", "clip 00:12:34 end",
        "a\tb\x7fc", "Ünïcode ß", "x:y:z", "with . dots", "..hidden",
        "trailing.", "_-lead", "-lead",
    ]
    ids = ["__a__", "a:b", "a/b", "00:01"]
    bytes_cases = [0, 1, 999, 1024, 1025, 102400, 1500000, 1073741824]
    secs = [0, 1, 59, 60, 61, 3599, 3600, 3601, 7322]
    ext_urls = [
        "http://x/a.mp4", "http://x/a.mp4?x=1", "http://x/a.mp4/",
        "http://x/a", "http://x/a.", "http://x/a.tar.gz",
        "http://x/a.MP4", "http://x/a?f=b.mp4", "http://x/a/b/",
        "http://x/a.m3u8?token=1",
    ]
    urls = ["//cdn.test/a", "httpss://x/a", "rmtp://x/a", "rmtps://x/a",
            "https://x/a", "http://x/a"]
    basenames = [
        "https://example.test/a/b.mp4?x=1", "https://example.test/a/",
        "https://example.test", "http://x/a/b/", "file:///a/b.mp4",
    ]
    joins = [
        ("https://example.test/a/b", "c.mp4"),
        ("https://example.test/a/", "/c.mp4"),
        ("https://example.test/a/", "c.mp4"),
        ("https://example.test/a", "//cdn.test/c.mp4"),
        ("https://example.test/a", "ftp://x/y"),
        ("https://example.test/a", ""),
        ("https://example.test/a", "?q=1"),
        ("https://example.test/a", "#frag"),
    ]
    info = {
        "id": "abc123",
        "title": "A & B: test/title",
        "ext": "mp4",
        "width": 1280,
        "height": 720,
        "uploader": "Some One",
        "uploader_id": "some_one",
        "duration": 62,
        "timestamp": 1420070400.0,
        "format_id": "http-720p",
        "webpage_url": "https://example.test/v/abc123",
        "n_entries": 1,
        "playlist_index": 1,
    }
    templates = [
        "%(title)s-%(id)s.%(ext)s",
        "%(uploader)s/%(uploader_id)s/%(id)s.%(ext)s",
        "%(duration)s-%(timestamp)s.%(ext)s",
        "%(resolution)s.%(ext)s",
        "%(missing)s-%(id)s.%(ext)s",
        "100%%-%(id)s.%(ext)s",
        "%(title)s$(id)s.%(ext)s",
        "%(playlist_index)s-%(n_entries)s.%(ext)s",
    ]

    ydl = YoutubeDL({"quiet": True, "outtmpl": "%(title)s-%(id)s.%(ext)s"})
    template_cases = []
    for tmpl in templates:
        ydl.params["outtmpl"] = tmpl
        try:
            name = ydl.prepare_filename(dict(info))
        except Exception as err:  # pragma: no cover - report, do not invent
            template_cases.append({"template": tmpl, "error": repr(err)})
            continue
        finally:
            ydl.params["outtmpl"] = "%(title)s-%(id)s.%(ext)s"
        template_cases.append({"template": tmpl, "filename": name})

    return {
        "meta": meta(),
        "unescape_html": [{"input": s, "output": utils.unescapeHTML(s)} for s in entities],
        "clean_html": [{"input": s, "output": utils.clean_html(s)} for s in clean],
        "sanitize_filename": [
            {"input": s, "is_id": False, "output": utils.sanitize_filename(s)}
            for s in names
        ] + [
            {"input": s, "is_id": True, "output": utils.sanitize_filename(s, is_id=True)}
            for s in ids
        ],
        "format_bytes": [
            {"input": v, "output": utils.format_bytes(v)} for v in bytes_cases
        ] + [{"input": None, "output": utils.format_bytes(None)}],
        "format_seconds": [
            {"input": v, "output": utils.formatSeconds(v)} for v in secs
        ],
        "determine_ext": [
            {"input": u, "output": utils.determine_ext(u)} for u in ext_urls
        ],
        "sanitize_url": [
            {"input": u, "output": utils.sanitize_url(u)} for u in urls
        ],
        "url_basename": [
            {"input": u, "output": utils.url_basename(u)} for u in basenames
        ],
        "urljoin": [
            {"base": b, "path": p, "output": utils.urljoin(b, p)} for b, p in joins
        ],
        "prepare_filename": template_cases,
    }


def format_cases():
    formats = [
        {"format_id": "a", "url": "https://x/a.webm", "ext": "webm",
         "vcodec": "none", "acodec": "opus", "abr": 50},
        {"format_id": "b", "url": "https://x/b.mp4", "ext": "mp4",
         "vcodec": "avc1.4d401e", "acodec": "none", "height": 360},
        {"format_id": "c", "url": "https://x/c.mp4", "ext": "mp4",
         "vcodec": "avc1.4d401f", "acodec": "aac", "height": 720},
        {"format_id": "d", "url": "https://x/d.webm", "ext": "webm",
         "vcodec": "vp9", "acodec": "none", "height": 1080},
        {"format_id": "e", "url": "https://x/e.m4a", "ext": "m4a",
         "vcodec": "none", "acodec": "aac", "abr": 128},
    ]
    audio_only = [formats[0], formats[4]]
    video_only = [formats[1], formats[3]]
    specs = ["best", "worst", "bestvideo", "worstvideo", "bestaudio",
             "worstaudio", "all", "mp4", "webm", "a", "missing"]

    ydl = YoutubeDL({"quiet": True})

    def run(spec, fmt_list, incomplete):
        try:
            selector = ydl.build_format_selector(spec)
            ctx = {"formats": [dict(f) for f in fmt_list],
                   "incomplete_formats": incomplete}
            return {"format_ids": [f["format_id"] for f in selector(ctx)]}
        except Exception as err:
            return {"error_type": type(err).__name__, "error": str(err)}

    def incomplete_for(fmt_list):
        return (
            all(f.get("vcodec") != "none" and f.get("acodec") == "none" for f in fmt_list)
            or all(f.get("vcodec") == "none" and f.get("acodec") != "none" for f in fmt_list)
        )

    cases = []
    for spec in specs:
        cases.append({
            "spec": spec,
            "formats": "mixed",
            "result": run(spec, formats, incomplete_for(formats)),
        })
    for label, fmt_list in (("audio_only", audio_only), ("video_only", video_only)):
        for spec in ("best", "worst"):
            cases.append({
                "spec": spec,
                "formats": label,
                "result": run(spec, fmt_list, incomplete_for(fmt_list)),
            })
    return {"meta": meta(), "formats": formats, "audio_only": audio_only,
            "video_only": video_only, "cases": cases}


KEEP_FIELDS = (
    "id", "title", "ext", "format_id", "width", "height", "duration",
    "timestamp", "upload_date", "uploader", "uploader_id", "thumbnail",
    "description", "webpage_url", "direct", "playlist", "playlist_id",
    "playlist_title", "playlist_index", "n_entries", "is_live",
)
KEEP_FORMAT_FIELDS = (
    "format_id", "url", "ext", "width", "height", "fps", "tbr", "vcodec",
    "acodec",
)


def slim(info):
    if not isinstance(info, dict):
        return info
    out = {key: info.get(key) for key in KEEP_FIELDS if key in info}
    if info.get("formats"):
        out["formats"] = [
            {key: f.get(key) for key in KEEP_FORMAT_FIELDS if key in f}
            for f in info["formats"]
        ]
    if info.get("thumbnails"):
        out["thumbnails"] = [
            {k: t.get(k) for k in ("id", "url", "width") if k in t}
            for t in info["thumbnails"]
        ]
    return out


def normalize(value, base):
    host = base.split("://", 1)[-1]
    if isinstance(value, str):
        return value.replace(base, "{base}").replace(host, "{host}")
    if isinstance(value, list):
        return [normalize(item, base) for item in value]
    if isinstance(value, dict):
        return {key: normalize(item, base) for key, item in value.items()}
    return value


def extractor_cases():
    import threading
    from http.server import BaseHTTPRequestHandler, ThreadingHTTPServer
    from youtube_dl.extractor.vimeo import VimeoIE

    root = os.path.join(os.path.dirname(os.path.abspath(__file__)),
                        "..", "rust", "tubereap", "tests", "fixtures", "http")

    class Handler(BaseHTTPRequestHandler):
        protocol_version = "HTTP/1.1"

        def log_message(self, fmt, *args):
            pass

        def _payload(self):
            path = self.path.split("?", 1)[0]
            if path.startswith("/media/"):
                name = path.rsplit("/", 1)[-1]
                if name == "poster.jpg":
                    return "image/jpeg", b"\xff\xd8\xff\xe0fakejpeg"
                if name == "sample.mp4":
                    return "video/mp4", bytes(range(256)) * 400
                if name == "sample.webm":
                    return "video/webm", bytes(range(255, -1, -1)) * 200
                if name == "audio.m4a":
                    return "audio/mp4", (bytes(range(256)) * 400)[:4096]
                return None, None
            if path == "/vimeo/config.json":
                return "application/json", open(
                    os.path.join(root, "vimeo", "config.json"), "rb").read()
            if path.startswith("/page/"):
                name = os.path.basename(path)
                with open(os.path.join(root, "page", name), "rb") as handle:
                    return "text/html; charset=utf-8", handle.read()
            return None, None

        def do_HEAD(self):
            ctype, body = self._payload()
            if ctype is None:
                self.send_error(404)
                return
            self.send_response(200)
            self.send_header("Content-Type", ctype)
            self.send_header("Content-Length", str(len(body)))
            self.send_header("Accept-Ranges", "bytes")
            self.send_header("Last-Modified", "Thu, 01 Jan 2015 00:00:00 GMT")
            self.end_headers()

        def do_GET(self):
            ctype, body = self._payload()
            if ctype is None:
                self.send_error(404)
                return
            self.send_response(200)
            self.send_header("Content-Type", ctype)
            self.send_header("Content-Length", str(len(body)))
            self.send_header("Accept-Ranges", "bytes")
            self.send_header("Last-Modified", "Thu, 01 Jan 2015 00:00:00 GMT")
            self.end_headers()
            self.wfile.write(body)

    server = ThreadingHTTPServer(("127.0.0.1", 0), Handler)
    server.daemon_threads = True
    thread = threading.Thread(target=server.serve_forever, daemon=True)
    thread.start()
    base = "http://127.0.0.1:%d" % server.server_address[1]

    try:
        cases = []
        env = dict(os.environ, PYTHONPATH=os.path.abspath(SRC))
        for path in (
            "/page/html5.html",
            "/page/og.html",
            "/page/plain.html",
            "/media/sample.mp4",
            "/media/audio.m4a",
        ):
            url = base + path
            result = subprocess.run(
                [sys.executable, "-m", "youtube_dl", "--dump-json",
                 "--no-warnings", url],
                capture_output=True, text=True, env=env, timeout=60)
            if result.returncode != 0:
                message = result.stderr.strip().splitlines()[-1] if result.stderr.strip() else ""
                cases.append({"path": path, "error": message})
                continue
            info = json.loads(result.stdout)
            case = {"path": path, "info": slim(info)}
            listing = subprocess.run(
                [sys.executable, "-m", "youtube_dl", "-F",
                 "--no-warnings", url],
                capture_output=True, text=True, env=env, timeout=60)
            if listing.returncode == 0:
                lines = listing.stdout.splitlines()
                start = next((i for i, line in enumerate(lines)
                              if line.startswith("[info] Available formats")),
                             None)
                if start is not None:
                    end = next((i for i in range(start + 1, len(lines))
                                if lines[i].startswith("[")), len(lines))
                    case["list_formats"] = "\n".join(lines[start:end])
            cases.append(case)
    finally:
        server.shutdown()
        server.server_close()

    # Vimeo config parsing only: the full extractor needs live vimeo.com.
    VimeoIE._extract_original_format = lambda *args, **kwargs: None
    with open(os.path.join(root, "vimeo", "config.json")) as handle:
        config = json.load(handle)
    import contextlib
    import io
    ydl = YoutubeDL({"quiet": True})
    ie = VimeoIE(ydl)
    vimeo_info = ie._parse_config(config, "76979871")
    ie._vimeo_sort_formats(vimeo_info["formats"])
    listing = io.StringIO()
    with contextlib.redirect_stdout(listing):
        listing_ydl = YoutubeDL({"quiet": False})
        listing_ydl.list_formats(vimeo_info)
    return {
        "meta": meta(),
        "cases": normalize(cases, base),
        "vimeo_config": config,
        "vimeo_info": slim(vimeo_info),
        "vimeo_list_formats": listing.getvalue().rstrip("\n"),
    }


def download_cases():
    import hashlib
    import re as _re
    import tempfile
    import threading
    from http.server import BaseHTTPRequestHandler, ThreadingHTTPServer

    sample = bytes(range(256)) * 400
    state = {"requests": [], "failed": False}

    class Handler(BaseHTTPRequestHandler):
        protocol_version = "HTTP/1.1"

        def log_message(self, fmt, *args):
            pass

        def _payload(self):
            path = self.path.split("?", 1)[0]
            if path in ("/media/sample.mp4", "/norange/sample.mp4",
                        "/retry/sample.mp4"):
                return "video/mp4", sample
            return None, None

        def _record(self):
            state["requests"].append({
                "method": self.command,
                "path": self.path.split("?", 1)[0],
                "range": self.headers.get("Range"),
            })

        def _send(self, status, ctype, body, extra=()):
            self.send_response(status)
            self.send_header("Content-Type", ctype)
            self.send_header("Content-Length", str(len(body)))
            for key, value in extra:
                self.send_header(key, value)
            self.end_headers()
            if self.command != "HEAD":
                self.wfile.write(body)

        def do_HEAD(self):
            self._record()
            ctype, body = self._payload()
            if ctype is None:
                self.send_error(404)
                return
            self._send(200, ctype, body, [("Accept-Ranges", "bytes")])

        def do_GET(self):
            self._record()
            ctype, body = self._payload()
            if ctype is None:
                self.send_error(404)
                return
            if (self.path.startswith("/retry/") and not state["failed"]):
                state["failed"] = True
                self._send(503, "text/plain", b"")
                return
            range_header = self.headers.get("Range")
            if range_header and not self.path.startswith("/norange/"):
                match = _re.match(r"bytes=(\d+)-(\d*)$", range_header.strip())
                if match:
                    start = int(match.group(1))
                    end = int(match.group(2)) if match.group(2) else len(body) - 1
                    if start >= len(body):
                        self.send_response(416)
                        self.send_header("Content-Range", "bytes */%d" % len(body))
                        self.send_header("Content-Length", "0")
                        self.end_headers()
                        return
                    end = min(end, len(body) - 1)
                    chunk = body[start:end + 1]
                    self.send_response(206)
                    self.send_header("Content-Type", ctype)
                    self.send_header("Content-Length", str(len(chunk)))
                    self.send_header(
                        "Content-Range",
                        "bytes %d-%d/%d" % (start, end, len(body)))
                    self.send_header("Accept-Ranges", "bytes")
                    self.end_headers()
                    if self.command != "HEAD":
                        self.wfile.write(chunk)
                    return
            self._send(200, ctype, body, [("Accept-Ranges", "bytes")])

    server = ThreadingHTTPServer(("127.0.0.1", 0), Handler)
    server.daemon_threads = True
    thread = threading.Thread(target=server.serve_forever, daemon=True)
    thread.start()
    base = "http://127.0.0.1:%d" % server.server_address[1]

    cases = [
        ("fresh", "/media/sample.mp4", None),
        ("resume", "/media/sample.mp4", "first:1000"),
        ("norange", "/norange/sample.mp4", "first:1000"),
        ("complete", "/media/sample.mp4", "full"),
        ("wrong_length", "/media/sample.mp4", "zeros:200000"),
        ("retry", "/retry/sample.mp4", None),
    ]
    env = dict(os.environ, PYTHONPATH=os.path.abspath(SRC))
    results = []
    try:
        for name, path, part_spec in cases:
            state["requests"] = []
            state["failed"] = False
            with tempfile.TemporaryDirectory() as tmp:
                destination = os.path.join(tmp, "out.mp4")
                part = destination + ".part"
                if part_spec == "full":
                    with open(part, "wb") as handle:
                        handle.write(sample)
                elif part_spec == "first:1000":
                    with open(part, "wb") as handle:
                        handle.write(sample[:1000])
                elif part_spec and part_spec.startswith("zeros:"):
                    with open(part, "wb") as handle:
                        handle.write(b"\0" * int(part_spec.split(":", 1)[1]))
                result = subprocess.run(
                    [sys.executable, "-m", "youtube_dl", "--no-warnings",
                     "--retries", "2", "-o",
                     os.path.join(tmp, "out.%(ext)s"), base + path],
                    capture_output=True, text=True, env=env, timeout=60)
                data = None
                if os.path.exists(destination):
                    with open(destination, "rb") as handle:
                        data = handle.read()
                ranges = [r["range"] for r in state["requests"]
                          if r["method"] == "GET"]
                results.append({
                    "name": name,
                    "path": path,
                    "part": part_spec,
                    "success": result.returncode == 0,
                    "bytes": len(data) if data is not None else None,
                    "sha256": hashlib.sha256(data).hexdigest() if data else None,
                    "part_left": os.path.exists(part),
                    "ranges": ranges,
                })
    finally:
        server.shutdown()
        server.server_close()

    return {"meta": meta(), "sample_sha256": hashlib.sha256(sample).hexdigest(),
            "cases": results}


def main():
    if len(sys.argv) < 2 or sys.argv[1] not in (
            "utils", "formats", "extractors", "downloads"):
        sys.exit("usage: gen_golden.py utils|formats|extractors|downloads")
    if sys.argv[1] == "utils":
        data = utils_cases()
    elif sys.argv[1] == "formats":
        data = format_cases()
    elif sys.argv[1] == "extractors":
        data = extractor_cases()
    else:
        data = download_cases()
    print(json.dumps(data, indent=1, sort_keys=True, ensure_ascii=False))


if __name__ == "__main__":
    main()
