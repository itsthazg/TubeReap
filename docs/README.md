# TubeReap — trang giới thiệu

Trang tĩnh cho TubeReap: HTML, CSS và JavaScript thuần, không cần bước build.
Thiết kế mới dành riêng cho web, dùng lại màu thương hiệu, logo và bộ font
Be Vietnam Pro / IBM Plex Mono của app.

## Chạy thử tại máy

Mở trực tiếp `index.html` trong trình duyệt, hoặc chạy một web server tĩnh
để kiểm tra đường dẫn tương đối:

```sh
npx serve docs
```

## Cấu trúc

- `index.html` — nội dung một trang: giới thiệu, tính năng, cách hoạt động,
  phạm vi và liên kết GitHub.
- `styles.css` — design token sáng/tối, bố cục responsive.
- `script.js` — đổi theme (lưu vào `localStorage`), menu di động, hiệu ứng
  hiện dần, nút sao chép lệnh.
- `assets/fonts/` — font và giấy phép OFL.
- `favicon.png`, `assets/brand-mark.png`, `assets/icon.png` — biểu tượng lấy từ app.

## Xuất bản

Trang được xuất bản bằng GitHub Pages từ nhánh `master`, thư mục `/docs`:

<https://itsthazg.github.io/TubeReap/>

Không có nút tải APK trên trang; APK không được đưa vào repo (xem `.gitignore`).
