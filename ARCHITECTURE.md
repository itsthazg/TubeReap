# Kiến trúc SOLID — Web & Android APK

Refactor theo 5 nguyên lý SOLID (như video đã trình bày), giữ nguyên
hành vi và giao diện. Mục tiêu: sửa một chỗ không lỗi cả hệ thống —
mỗi module một trách nhiệm, mở rộng bằng cách thêm mới thay vì sửa cũ,
phụ thuộc vào abstraction thay vì class cụ thể.

## S — Single Responsibility (mỗi module một việc)

**Web** (`webapp/frontend/src/`): `App.tsx` giảm từ 2103 xuống ~430 dòng,
chỉ còn giữ state và điều phối.

| Module | Trách nhiệm duy nhất |
|---|---|
| `api.ts` | Gọi API của Rust server (`/api/info`, `/api/health`, tải xuống) |
| `lib/formats.ts` | Logic thuần: chia Video/Audio/Other, nhãn định dạng |
| `lib/theme.ts` / `lib/settings.ts` / `lib/log.ts` | Theme / lưu cài đặt / nhật ký |
| `lib/strings.ts` | Toàn bộ text EN/VI (APK dùng cùng bảng này) |
| `hooks/useServerHealth.ts` | Poll sức khỏe server mỗi 30 giây |
| `screens/*.tsx` | Render từng màn hình (Overview/Download/Log/Settings) |
| `components/*` | Icon, nút bấm, topbar, dock, footer, overlay |

**APK** (`android/src/com/tubereap/app/`): tách khỏi `MainActivity`
(1592 → ~1300 dòng):

- `FileNamer` — đặt tên file, MIME, chống trùng tên.
- `LegalDialogs` — dựng dialog Điều khoản/Bảo mật/Cookie.
- `CookieBanner` — dựng banner cookie.
- `HealthMonitor` — poll `/api/health` (chạy trên `Api` + `Listener`).
- `Server` — chỉ còn việc HTTP thuần.

## O — Open/Closed (mở để mở rộng, hạn chế sửa cũ)

- Web: danh sách tab định dạng là dữ liệu (`FMT_TABS`) và hàng được dựng
  qua bảng `ROW_BUILDERS` trong `lib/formats.ts`. Thêm tab mới = thêm
  một builder + một dòng cấu hình; `FormatTable` không phải sửa.
- APK: tab Audio/Video/Other nằm trong một mảng cấu hình duy nhất ở
  `DownloadScreen`; thêm tab là thêm một phần tử, logic vẽ/styling giữ
  nguyên.

## L — Liskov Substitution (thay thế được mà không phá chương trình)

- Web: `SegmentedControl` dùng chung cho chọn theme và chọn ngôn ngữ —
  cùng một contract, thay thế lẫn nhau; trước đây hai khối JSX trùng lặp.
- APK: `Server implements Api` — `MainActivity` và `HealthMonitor` chỉ
  làm việc với `Api`, nên một bản giả lập (fake) thay vào được ngay khi
  test mà không đổi code gọi.

## I — Interface Segregation (interface nhỏ, vừa việc)

- Web: mỗi màn hình có interface props riêng (`OverviewScreenProps`,
  `DownloadScreenProps`, `LogScreenProps`, `SettingsScreenProps`) —
  màn hình chỉ nhận đúng những gì nó dùng, không nhận cả “một cục” state.
- APK: `Host` béo (~35 method) được tách thành các lát nhỏ:
  `BaseHost` (dùng chung), `StatusHost`, `OverviewHost`, `DownloadHost`,
  `LogHost`, `SettingsHost`. Mỗi screen chỉ phụ thuộc lát của mình;
  `Host` tổng hợp chỉ còn để `MainActivity` (nơi cài đặt) dùng. Các
  method không ai dùng (`serverBase`, `cookieConsent`…) đã bị loại.

## D — Dependency Inversion (phụ thuộc abstraction)

- Web: các screen nhận callback (`onDownload`, `handleFetchInfo`,
  `onClearLog`…) qua props — không tự gọi API hay đụng vào store cụ thể.
- APK: UI phụ thuộc vào `Api` interface và các `*Host` interface;
  `HealthMonitor` nhận `Api` + `Listener` từ bên ngoài. Đổi transport
  (HTTP khác, fake cho test) không phải sửa UI.

## Kiểm chứng

- Web: `npm run build` (tsc + vite) đạt.
- APK: `bash android/build-apk.sh` đạt, `apksigner verify` đạt,
  không có WebView trong DEX.
- Hành vi/giao diện không đổi: cùng chuỗi text, cùng theme tokens,
  cùng API (`/api/info`, `/api/health`, `/api/download?probe=1`).
- Server Rust (`webapp/src/main.rs`) giữ nguyên — refactor chỉ áp dụng
  cho hai front end.
