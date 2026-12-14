# TubeReap Web — bản web của app Android

Biến app Android (`../android/`) thành web app: dán URL → server Rust phân
tích bằng core `tubereap` (`../rust/tubereap`) → chọn format → server tải hộ
và stream tệp về trình duyệt.

Frontend viết bằng **React 19 + [Animate UI](https://github.com/imskyleen/animate-ui)**
(`@animate-ui/react` primitives cho Radix UI, dựng trên Motion): Tabs cho
thanh dock + chuyển màn hình, Accordion cho panel nhật ký, Switch cho cài đặt.
Giao diện tiếng Việt, đúng thiết kế trong `../DESIGN.md` (4 màn hình: Tổng
quan, Tải xuống, Nhật ký, Cài đặt), dùng lại font Be Vietnam Pro /
IBM Plex Mono và thương hiệu từ `../docs/`. Bản build frontend được nhúng vào
binary Rust bằng `rust-embed` — vẫn là **một file thực thi duy nhất**.

## Chạy thử

Cách 1 — bản production (một binary):

```sh
cd webapp/frontend && npm install && npm run build   # -> frontend/dist
cd .. && cargo build --release
PORT=8090 ./target/release/tubereap-web               # mở http://localhost:8090
```

Cách 2 — dev, nóng (Vite tự proxy `/api` sang Rust ở cổng 8080):

```sh
# terminal 1: Rust API
cd webapp && PORT=8080 cargo run --release
# terminal 2: frontend
cd webapp/frontend && npm install && npm run dev      # mở http://localhost:5173
```

Lưu ý: crate dùng đường dẫn `../rust/tubereap`; frontend lấy font/ảnh từ
`../docs/` (đã copy vào `frontend/public/`). Phải build frontend **trước**
`cargo build` — sửa code React xong cần `npm run build` lại rồi build Rust lại
vì `dist/` được nhúng lúc biên dịch. Trên Termux, TypeScript phải là bản 5.x
(bản mới nhất dạng native chưa hỗ trợ Android ARM).

## API

| Method | Endpoint | Mô tả |
| ------ | -------- | ----- |
| GET | `/api/health` | `{"status":"ok","version":"0.1.0","uptime_secs":…}` |
| POST | `/api/info` | `{"url":"…"}` → metadata + danh sách format (`best` là format được chọn mặc định) |
| GET | `/api/download?url=…&format=best` | Stream media đã chọn về trình duyệt (`Content-Disposition: attachment` kèm tên tệp UTF-8) |
| GET | `/api/download?…&probe=1` | Chỉ phân tích + mở nguồn, trả header, không gửi body — giao diện dùng để báo lỗi sớm bằng JSON thay vì tải nhầm file lỗi |

Ví dụ:

```sh
curl -X POST localhost:8090/api/info \
  -H 'Content-Type: application/json' \
  -d '{"url":"https://example.com/video.mp4"}'
curl -OJ "localhost:8090/api/download?url=https%3A%2F%2Fexample.com%2Fvideo.mp4&format=best"
```

### YouTube và các trang khác (yt-dlp bridge)

Lõi Rust không có extractor YouTube (xem `../PLAN.md`). Với link
YouTube — và làm dự phòng khi lõi không xử lý được một trang — web
server gọi binary **`yt-dlp`** (đặt đường dẫn bằng biến `YTDLP_PATH`,
mặc định `yt-dlp` trong PATH):

```sh
pip install yt-dlp     # hoặc tải binary yt-dlp standalone
```

Định dạng video-only được ghép với audio-only bằng **ffmpeg**
(`FFMPEG_PATH`) rồi stream về trình duyệt; định dạng gộp sẵn và
audio tải thẳng. Dockerfile ở thư mục này đã cài sẵn yt-dlp + ffmpeg.
Không có yt-dlp, web vẫn tải được link trực tiếp/HTML5/OG qua lõi Rust
và sẽ báo lỗi rõ ràng khi gặp link YouTube.

### Giới hạn

- Playlist không được mở rộng (`--no-playlist`); DRM không hỗ trợ.
- Ghép video+audio cần `ffmpeg` trên server; không có ffmpeg thì các
  dòng video-only không tải được (audio và định dạng gộp sẵn vẫn được).
- Chọn nhiều format cùng lúc (`bestvideo+bestaudio`) bị từ chối bằng lỗi rõ ràng.
- Tối đa 4 tác vụ phân tích/tải chạy đồng thời; thừa thì chờ trong hàng đợi.
- Server đứng trung gian đường truyền: URL người dùng dán sẽ được server truy cập.

## Deploy miễn phí

**Cách nhanh nhất — Cloudflare Tunnel** (server vẫn chạy trên điện thoại/máy nhà):

```sh
cloudflared tunnel --url http://localhost:8090
```

**Termux + Serveo** — bản công khai hiện tại chạy trên điện thoại, Serveo giữ
tên miền miễn phí và script tự kết nối lại khi tunnel bị ngắt:

```sh
# từ gốc repo, sau khi đã build webapp và có APK trong android/
setsid nohup ./deploy/serveo-tunnels.sh >/dev/null 2>&1 &
```

- Web: <https://tubereap.serveousercontent.com>
- APK: <https://tubereap.serveousercontent.com/apk>

Web server đọc APK từ `../android/TubeReap-0.0.1A.apk` (hoặc biến
`APK_PATH`) và phục vụ tại `/apk`, nên bản chạy ở `localhost:8080` cũng tải
được APK mà không cần tunnel phụ. Nút **Tải APK** nằm ở trang Tổng quan,
Cài đặt và chân trang và dùng `/apk?v=5` để tránh cache bản APK cũ.

APK hiện tại là ứng dụng Android native thật (giao diện Java, không
WebView) phản ánh đúng web app này, build bằng
`bash android/build-apk.sh`. Nó gọi API JSON của server TubeReap
(`127.0.0.1:8080` khi server Termux đang chạy trên điện thoại, nếu không
thì URL Serveo công khai) rồi đưa file vào thư mục Tải xuống qua
DownloadManager. Đây là client native của server, không phải bản tải
offline độc lập; `localhost:8080` vẫn là giao diện web đầy đủ.

Script khởi động web server ở `localhost:8080` và HTTP server tĩnh ở
`localhost:8081` nếu chúng chưa chạy, giữ wake-lock trên Termux, rồi mở hai
tunnel Serveo. Log nằm trong `~/.tubereap-tunnels/`.

Serveo miễn phí cắt response sau khoảng 10 giây, nên script còn mở thêm một
Cloudflare quick tunnel và ghi URL hiện tại vào
`~/.tubereap-tunnels/download-base.txt`. Web server đọc file này và chuyển
hướng riêng `/api/download` sang Cloudflare; giao diện vẫn nằm ở URL Serveo
ổn định, còn file lớn tải qua Cloudflare. Nếu file không tồn tại, download
quay lại Serveo (phù hợp file nhỏ).

**Render (1-click bằng Blueprint)** — repo có sẵn `render.yaml` ở gốc:
đăng nhập render.com → **New → Web Service** → chọn repo này →
Render tự đọc `render.yaml` (Docker, free plan, Dockerfile
`webapp/Dockerfile`, ngữ cảnh build là gốc repo) → tạo xong có URL
`https://tubereap-xxxx.onrender.com`. Free tier ngủ sau ~15 phút
không dùng; request đầu tiên đánh thức mất ~30–60 giây.

**Koyeb / Fly.io bằng Docker** — `Dockerfile` trong thư mục này dùng
ngữ cảnh build là **gốc repo** và đường dẫn `webapp/Dockerfile`:

```sh
# từ gốc repo
docker build -f webapp/Dockerfile -t tubereap-web .
docker run -p 8090:8090 tubereap-web
```

**VPS free tier** — build binary x86_64 qua GitHub Actions hoặc Docker
(binary build trên Termux là ARM Android, không chạy trên VPS x86), copy lên
VPS, chạy bằng systemd với `Environment=PORT=8090`.

Không deploy được bản web này lên GitHub Pages: Pages chỉ phục vụ file tĩnh,
trong khi tính năng cốt lõi cần server Rust chạy liên tục. Trang tĩnh giới
thiệu trong `../docs/` vẫn giữ nguyên cho mục đích đó.

## Cấu trúc

```
webapp/
├── Cargo.toml            # axum + tokio + rust-embed, phụ thuộc ../rust/tubereap
├── Dockerfile            # 2 stage (Node build frontend, Rust build server)
├── src/main.rs           # server + API + yt-dlp bridge + phục vụ frontend/dist
└── frontend/             # React 19 + Vite + @animate-ui/react + motion
    ├── index.html
    ├── vite.config.ts    # dev proxy /api -> localhost:8080
    ├── public/           # fonts (từ ../web), brand-mark.png, favicon.png
    └── src/
        ├── main.tsx
        ├── api.ts        # client cho /api/info, /api/download, /api/health
        ├── App.tsx       # 4 màn hình + boot screen, cài đặt, nhật ký
        └── styles.css    # token sáng/tối khớp Theme.java của app Android
```

Bản HTML/CSS/JS thuần trước đây nằm ở `static/` trong các commit trước
(`189ddba`); frontend React thay thế hoàn toàn bản đó. Cài đặt và số đếm lượt
tải vẫn dùng khóa `localStorage` cũ (`tubereap-settings-v1`, `tubereap-counts-v1`) nên
không mất dữ liệu khi chuyển đổi.
