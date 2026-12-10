# Dùng tên miền riêng tubereap.com

Mục tiêu kiến trúc:

- `tubereap.com` → **web app** (server Rust đang chạy ở localhost:8080) qua Cloudflare Tunnel có tên (named tunnel)
- `www.tubereap.com` → trang giới thiệu (GitHub Pages từ thư mục `docs/`)

## Bước 1 — Đăng ký tên miền (bạn tự làm, cần thanh toán)

Tên `tubereap.com` hiện chưa có người đăng ký (kiểm tra RDAP 21:xx ngày 10/12/2026).
Cách rẻ và liền mạch nhất là đăng ký ngay tại Cloudflare (giá gốc của nhà đăng ký, khoảng 10 USD/năm, kèm DNS miễn phí):

1. Tạo tài khoản miễn phí tại <https://dash.cloudflare.com>.
2. Mục **Domains → Register** → nhập `tubereap.com` → mua (thanh toán bằng thẻ).
   Đăng ký tại Cloudflare thì tên miền tự động có DNS zone trong tài khoản, không cần đổi nameserver.
3. Nếu mua ở nơi khác (Porkbun, Namecheap, Mắt Bão…): sau khi mua, vào Cloudflare **Add a site** với `tubereap.com`,
   rồi sang bên bán đổi nameserver về 2 nameserver Cloudflare cấp.

## Bước 2 — Nối domain vào server (làm trên máy này sau khi có domain)

Chạy lần lượt (sẽ cần mở trình duyệt điện thoại để đăng nhập Cloudflare một lần):

```sh
cloudflared tunnel login
cloudflared tunnel create tubereap
cloudflared tunnel route dns tubereap tubereap.com
cp deploy/cloudflared-config.example.yml ~/.cloudflared/config.yml   # sửa đường dẫn thư mục cho đúng
cloudflared tunnel run tubereap
```

Tunnel nhanh `*.trycloudflare.com` đang mở hiện tại sẽ được thay bằng
`tubereap.com` cố định — server vẫn chạy trên máy này ở cổng 8080 như cũ.

## Bước 3 — Trang giới thiệu ở www.tubereap.com

1. Thêm file `docs/CNAME` với nội dung một dòng: `www.tubereap.com`
2. Trong Cloudflare DNS của zone `tubereap.com`, thêm bản ghi:
   - Loại **CNAME**, Tên **www**, Giá trị **itsthazg.github.io**, Proxy status: **DNS only** (tắt đám mây cam, nếu không Pages sẽ lỗi chứng chỉ)
3. Chờ DNS lan truyền (vài phút), mở <https://www.tubereap.com> kiểm tra.

## Bước 4 — Kiểm tra

```sh
curl -I https://tubereap.com
curl https://tubereap.com/api/health
```

Cả hai phải trả 200 và JSON `{"status":"ok","version":"0.0.1-alpha",...}`.
