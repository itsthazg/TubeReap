# TubeReap - UI/UX spec (from Figma)

Source: Figma file "Untitled" (code layer "Nâng cấp giao diện chuyên nghiệp", 1280x1080 desktop frame, with built-in mobile breakpoints at <=640 / <=510 / <=420 px). Everything below was read from the design's own code and CSS, so the values are exact unless marked "(guess)".

Target: Android app in `android/` (Java, `MainActivity.java`, no layout XML). Implement the PHONE layout. Keep all download logic and the Rust binary call unchanged. All visible text is Vietnamese; copy strings verbatim.

## 1. Fonts

- Sans: **Be Vietnam Pro** 400 / 500 / 600 / 700. All UI text.
- Mono: **IBM Plex Mono** 400 / 500 / 600. URLs, format field, numbers, timestamps, `code`, log, output path.
- Both are open-source Google Fonts (SIL OFL). Bundle the .ttf files in the app (assets or res/font). Fallback: system sans / monospace.
- Headings use negative letter-spacing: h1 -0.06em, h2 -0.055em (hero) / -0.025em (panels), wordmark -0.055em.

## 2. Color tokens

Theme = light | dark | system (default system, follows device night mode). Alpha colors given as Android ARGB.

| Token | Light | Dark |
|---|---|---|
| canvas (screen bg) | #FDFDFF | #404040 |
| surface (cards, top bar) | #FFFFFF | #4A4749 |
| ink (main text) | #262124 | #F8F1F2 |
| muted (secondary text) | #686067 | #D4CACD |
| line (borders) | #EAE3E6 | #615A5E |
| field (input bg) | #FBF9FB | #403D3F |
| field-border | #DED3D9 | #766B72 |
| hover / pressed | #F4EEF1 | #58525A |
| accent | #EE7272 | #FF7272 |
| accent-hover | #E96668 | #FF8C8C |
| accent-text | #9D363D | #FF9B9B |
| accent-soft | #FCECED | #59393F |
| accent-border | #F1C7CB | #85575E |
| on-accent (text on accent) | #30181C | #30181C |
| hero bg | #FFF1F2 | #53393E |
| hero-grid | #1CA63748 | #26FF9B9B |
| hero-outline | #30B64A55 | #42FF9B9B |
| log-inset | #F8F5F7 | #383537 |
| success text / bg / border | #28634C / #E9F4EE / #CFE8DB | #A6DFC1 / #2F4639 / #456253 |
| warning text / bg / border | #924926 / #FFF1E6 / #F2DFD0 | #FFB68F / #51392E / #6E4E3E |
| working text / bg / border | #375B87 / #EBF2FD / #D9E6F5 | #A9CDFA / #33425A / #465971 |

Radii: panel 16, control 8, small control 6, theme/segmented pill 9, bottom dock 18, dock item 13, brand mark 10.
Focus ring: 2px accent-text. Input focus: border accent-text plus 2px accent-soft ring.

## 3. Components

- **Panel**: surface bg, 1px line border, radius 16.
- **Panel heading**: padding 22/24 (17/16 on phone), bottom border line. Icon tile 40x40, radius 8, bg accent-soft, icon color accent-text. Title 16/700, subtitle 12 muted (3 top margin).
- **Input group**: min height 48, radius 8, bg field, 1px field-border, left icon 18-19 (muted), text mono 14/500 (16 on phone, placeholder 12 muted). Invalid: border accent-text and error text 12 accent-text below.
- **Paste button** (inside the URL field, right): min height 34, radius 6, 1px line border, surface bg, "Dán" 12/600 with clipboard icon 15.
- **Primary button**: min height 44, radius 8, bg accent, text on-accent 13/600, icon 18, gap 8, min width 148 (flex 1 on phone). Pressed: accent-hover and scale 0.98. Disabled: opacity 0.75. While busy shows a 16px spinner (2px ring, 750ms) and the label "Đang tải…".
- **Secondary button**: min height 44, radius 8, surface bg, 1px field-border, 13/600. Active (expanded): accent-soft bg, accent-border, accent-text.
- **Status badge** (padding 4/8, radius 6, 11/600, 6px dot): ready "Sẵn sàng" and success "Đã gửi tệp" use success colors; working "Đang tải" uses working colors; warning "Cần kiểm tra" uses warning colors.
- **Segmented control**: pill radius 9, padding 3, bg field, 1px line. Buttons min height 36, padding 12, radius 6, 12/600. Selected: accent-soft bg, accent-border, accent-text.
- **Switch**: 46x28, radius 14, 1px field-border, bg field, knob 20 (muted). On: bg and border accent, knob on-accent, knob moves 18.
- **Select**: min height 44, min width 168 (full width on phone), radius 8, bg field, 13.
- **Format chips**: grid of buttons, min height 40, radius 6, surface bg, 1px line. Content: mono code (accent-text, 600, min width 34) plus label 12. Selected: accent-soft bg, accent-border.
- **Log line**: row `time (mono, muted) | kind (34px, 600) | text`. Kind colors: INFO muted, OK success, WARN warning. Gap 7-10, font mono 11-12, line height 1.65.
- **Activity row**: icon tile 26x26 radius 6 (info: field/muted, ok: success-bg/success, warn: warning-bg/warning), text 13 (12 on phone), time mono 11 muted right. 1px line between rows.

## 4. Shell (all screens)

- **Top bar**: surface bg, bottom border line, height 68 (62 on phone). Left: brand icon 38x38 (34 on small) radius 10, bg accent-soft, 1px accent-border, then "TubeReap" 19-21/700 and under it "Media downloader" 10/500 muted. Right: theme switch pill with two 34x32 icon buttons (sun, moon); selected one uses accent-soft, accent-border, accent-text.
- **Page margin**: 16 on phone.
- **Intro** under the top bar (top padding 26, bottom 18): h1 = screen name, 32/700, then description 13 muted. On "Tổng quan" the status badge sits at the right of the title.
- **Footer** (above the dock): "TubeReap | Bản thử nghiệm" (TubeReap in ink 700) and, with the code icon, "Dự án Rust từ youtube-dl". 12 muted, top border line. Bottom padding 104 so content clears the dock.
- **Bottom dock** (floating nav): fixed, bottom 14 (or safe-area inset), left/right 12, padding 6, gap 4, radius 18, 1px line border, surface bg at 94% opacity, shadow 0 8 24 black 12%. 4 equal items, min height 54, radius 13: icon 19 above label 11/600. Normal: muted. Active: accent-soft bg, accent-border, accent-text. Items: Tổng quan (grid), Tải xuống (download), Nhật ký (terminal), Cài đặt (sliders).
- Screen change: content fades in and rises 6px (210ms), scroll to top, focus the title.

## 5. Screens (phone)

### 5.0 Boot screen
Full screen canvas bg, centered column: app icon (80-144 dp, about 26% of screen height), wordmark image 184 wide (max 56% of width), a 92x3 track (accent-soft) with a 38% accent bar sliding left to right (680ms), caption "Đang mở TubeReap…" 12 muted. About 1s then fades out. Skip it if the setting "Màn hình khởi động" is off or animations are disabled.

### 5.1 Tổng quan
- Title "Tổng quan", description "Theo dõi các lượt tải và hoạt động trong phiên này."
- **Hero** (min height 190, radius 16, hero bg, 1px accent-border): left column (padding 18/16): h2 "Tải xuống media" 24-28/700, text "Lưu video và âm thanh từ liên kết trực tiếp." 12 muted (max about 36 characters wide), primary button "Tạo lượt tải" with download icon, top margin 15, goes to Tải xuống. Right column (about 31% width, margin 10): rounded 10 tile with a 15px square grid (hero-grid) and inset outline hero-outline, app icon centered (about 87% of tile width, soft drop shadow).
- **Metrics**: 3 equal cards in a row, gap 6, top margin 12, bottom 16. Each card: panel, min height 106, padding 8, content bottom-aligned. Icon tile 23x23 top-left (icon 14), then big number (mono 26/600, letter-spacing -0.05em, formatted vi-VN), then label 11/600 ink. The sub-note is hidden on phone.
  1. "Tệp đã gửi" (check icon, note "Chuyển đến trình duyệt")
  2. "Lượt tải lỗi" (alert icon, note "Cần kiểm tra lại")
  3. "Mục nhật ký" (terminal icon, note "Trong phiên hiện tại")
- **Hoạt động gần đây** panel: heading row (padding 17/12): title 16/700 and "Những cập nhật mới nhất trong phiên." 12 muted; link "Xem nhật ký" + arrow icon (accent-text, 12/600) opens Nhật ký. List = the 3 newest log entries, newest first. Empty text: "Chưa có mục nào trong nhật ký."

### 5.2 Tải xuống
- Title "Tải xuống", description "Dán đường dẫn tệp, chọn định dạng rồi bắt đầu tải."
- Single column: panel "Thiết lập tải xuống" then panel "Lưu ý khi tải".
- **Panel "Thiết lập tải xuống"** (sliders icon, subtitle "Chọn nguồn và định dạng tệp."). Fields (padding 20/16, gap 19):
  - Label "Liên kết media" (13/600). Input with link icon, placeholder `https://example.com/video.mp4`, "Dán" button at the right inside the field. Errors: "Hãy nhập liên kết media trước khi tải." and "Hãy nhập một URL hợp lệ bắt đầu bằng https:// hoặc http://." Clipboard hint: "Không thể đọc bộ nhớ tạm. Hãy dán trực tiếp vào ô liên kết." and "Bộ nhớ tạm không có văn bản."
  - Label "Định dạng". Input with hash icon, placeholder `best`. Hint 12 muted: "Dùng `best` để giữ tệp gốc, hoặc nhập phần mở rộng như `mp4`." (the two words in mono code chips: hover bg, radius 4).
  - Collapsible block (hidden by default; bg field, 1px line, radius 8, padding 13): text "Chọn định dạng khớp với tệp nguồn." and 4 chips: `best` "Tệp gốc (mặc định)", `mp4` "Video MP4", `webm` "Video WebM", `mp3` "Âm thanh MP3".
  - Action bar (top border line, padding 17/16): secondary button "Định dạng" (list icon; toggles the block above) and primary button "Tải xuống" (download icon, flex 1).
- **Panel "Lưu ý khi tải"** (info icon): "Liên kết trực tiếp" - "Dùng URL trỏ tới tệp video hoặc âm thanh, không phải trang phát." and "Định dạng và vị trí lưu" - "Bản web không chuyển mã. Vị trí lưu do trình duyệt quản lý." (title 13/600, text 12 muted). Footer (top border): status badge and the link "Xem nhật ký".
  - Note for the Android app: the second note describes the web prototype. Rewrite it to match the real app (the Rust CLI does the work, files are saved in the output folder shown on the Nhật ký screen) and ask the owner to confirm the final copy.

### 5.3 Nhật ký
- Title "Nhật ký", description "Xem kết quả và thông báo từ các lượt tải trong phiên."
- One panel: heading (no bottom border) with terminal icon, "Nhật ký hoạt động", "Trạng thái và kết quả tải.", status badge, and a 44x44 chevron button that collapses or expands the panel (chevron rotates 180 degrees, 240ms).
- Body (when expanded, top border line, padding 14/16): toolbar with "PHIÊN HIỆN TẠI" (mono 10, letter-spacing 0.09em, muted) and a ghost button "Xóa nhật ký" (trash icon, 11, disabled at 55% when empty). Log view: min height 192, max 344, scrolls, bg log-inset, 1px line, radius 8, padding 11. Empty text "Chưa có mục nào trong nhật ký." After a failed direct download an underlined accent-text link "Mở liên kết gốc" with the external icon appears at the bottom of the log.
- Footer (bg field, top border line, padding 16, min height 79): folder icon, "Thư mục đầu ra" (12/600) with "· Android" (muted), under it the path in mono 11: `/storage/emulated/0/Android/data/com.tubereap.app/files`, and a 32x32 copy button on the right (copy icon, turns into check after copying). Feedback text success 11: "Đã sao chép đường dẫn." or "Không thể sao chép tự động."
- Initial log entries: OK "TubeReap đã sẵn sàng." and INFO "Đang chờ liên kết media."
- Messages seen in the design: "Đang kết nối tới {host}.", "Đã gửi tệp cho trình duyệt để lưu." (OK), "Không thể tải trực tiếp. Hãy thử mở liên kết gốc." (WARN). Keep the app's real messages; only restyle.

### 5.4 Cài đặt
- Title "Cài đặt", description "Tuỳ chỉnh giao diện, định dạng mặc định và cách nhật ký hoạt động."
- Three stacked panels (gap 18). Each setting row: title 14/600 + description 12 muted on the left, control on the right (wraps below on phone), padding 17/16, top border line between rows.
  1. **Giao diện** (sun icon, or moon icon in dark; "Chọn chủ đề và hiệu ứng khi mở ứng dụng."):
     - "Chủ đề" - "Chế độ hệ thống sẽ tự đổi theo thiết bị của bạn." - segmented: "Hệ thống" / "Sáng" / "Tối".
     - "Màn hình khởi động" - "Hiện logo TubeReap trong khoảng một giây khi mở ứng dụng." - switch.
  2. **Tải xuống** (download icon; "Giá trị mặc định cho mỗi lượt tải mới."):
     - "Định dạng mặc định" - "Áp dụng ngay cho ô định dạng ở trang Tải xuống." - select with options `best — Tệp gốc (mặc định)`, `mp4 — Video MP4`, `webm — Video WebM`, `mp3 — Âm thanh MP3`.
  3. **Nhật ký** (terminal icon; "Điều chỉnh cách ghi và hiển thị hoạt động."):
     - "Tự cuộn tới mục mới nhất" - "Giữ khung nhật ký ở cuối khi có thông báo mới." - switch.
     - "Xoá nhật ký trước mỗi lượt tải" - "Chỉ giữ lại kết quả của lượt tải gần nhất." - switch.
     - Panel footer (top border, padding 16): "Cài đặt được lưu trên trình duyệt này." (change to "thiết bị này" on Android) and secondary button "Khôi phục mặc định".
- Defaults: theme system, boot screen on, default format best, auto scroll on, clear log before each download off. Persist in SharedPreferences.

## 6. Icons

Style: 24x24 viewBox, no fill, 1.7 stroke, round caps and joins, color follows text color (currentColor). Sizes: 15-19 in UI, 20 default. Names used: download, sliders, link, clipboard, hash, list, terminal, chevron, grid, arrow, sun, moon, alert, trash, folder, copy, check, info, external, code. Convert them to VectorDrawables (strokeWidth 1.7, strokeLineCap round, strokeLineJoin round). Source SVG shapes:

```
download:  M12 3v12m-4-4 4 4 4-4 | M4 16v3a1 1 0 0 0 1 1h14a1 1 0 0 0 1-1v-3
sliders:   M4 7h8m4 0h4M4 17h4m4 0h8 | circle(14,7,r2) | circle(10,17,r2)
link:      M10 13a4 4 0 0 0 5.7.3l3.1-3.1a4 4 0 0 0-5.7-5.7l-1.8 1.8 | M14 11a4 4 0 0 0-5.7-.3l-3.1 3.1a4 4 0 0 0 5.7 5.7l1.8-1.8
clipboard: rect(8,3,8x4,r1) | M16 5h3a1 1 0 0 1 1 1v14a1 1 0 0 1-1 1H5a1 1 0 0 1-1-1V6a1 1 0 0 1 1-1h3
hash:      M10 4 8 20m8-16-2 16M4 9h16M3 15h16
list:      M9 6h11M9 12h11M9 18h11M4 6h.01M4 12h.01M4 18h.01
terminal:  m4 6 6 6-6 6m8 0h8
chevron:   m6 9 6 6 6-6
grid:      4 rounded squares: (3,3) (14,3) (3,14) (14,14), each 7x7, r1.2
arrow:     M4 12h15m-6-6 6 6-6 6
sun:       circle(12,12,r4) | M12 2v2m0 16v2M2 12h2m16 0h2M5 5l1.5 1.5m11 11L19 19M5 19l1.5-1.5m11-11L19 5
moon:      M20.8 15.4A9 9 0 0 1 8.6 3.2a9.1 9.1 0 1 0 12.2 12.2Z
alert:     circle(12,12,r9) | M12 8v4m0 4h.01
trash:     M4 7h16M9 7V4h6v3M6 7l1 13h10l1-13M10 11v5m4-5v5
folder:    M3 7a2 2 0 0 1 2-2h4l2 2h8a2 2 0 0 1 2 2v8a2 2 0 0 1-2 2H5a2 2 0 0 1-2-2z
copy:      rect(8,8,12x12,r2) | M16 8V6a2 2 0 0 0-2-2H6a2 2 0 0 0-2 2v8a2 2 0 0 0 2 2h2
check:     m5 12 4 4L19 6
info:      circle(12,12,r9) | M12 11v5m0-8h.01
external:  M13 5h6v6m0-6-8 8m6 0v5a1 1 0 0 1-1 1H6a1 1 0 0 1-1-1V8a1 1 0 0 1 1-1h5
code:      m8 7-5 5 5 5m8-10 5 5-5 5m-3-13-2 16
```

## 7. Brand assets

The design uses 3 images: `tubereap-icon.png` (app logo, shown 38 / 144 / 192 px), `tubereap-wordmark.png` (184x30, boot screen) and `favicon.png`. They are in the Figma code layer. If they are not in the repo yet, the owner must export or provide them. Keep the existing launcher icon unless told otherwise.

## 8. Rules for the implementation

1. Work one screen at a time in this order: shell (top bar, dock, theme), Tổng quan, Tải xuống, Nhật ký, Cài đặt, boot screen. Commit after each screen and wait for approval.
2. Build the UI in Java code (the project has no layout XML). A small `Theme` class with the light and dark token tables above is enough. Do not hardcode colors in views.
3. Do not touch `rust/`, the download logic or the process execution in `MainActivity.java`. Only restyle and restructure the UI.
4. Touch targets at least 44dp. Respect safe-area insets. Keep text contrast as designed.
5. Do not commit `*.keystore` or `*.apk`.
6. Build with `bash android/build-native-apk.sh` and report any error before changing the design.
