# Báo cáo rà soát pháp lý website TubeReap

> **Rà soát pháp lý: TubeReap web** (10/12/2026)
>
> 🤖 Báo cáo do AI tạo từ mã nguồn, chỉ để tham khảo, không phải ý kiến pháp lý. Phần lớn mục 🔴 là chỉnh sửa nhỏ trong code, làm được trong vài giờ, không cần quá lo. Việc gì quan trọng thì hỏi lại người làm luật.
>
> **Kết quả quét:** mức 1 (thu thập nhẹ). `scan.sh` trên `webapp/frontend`: không form thu thập dữ liệu cá nhân, không tracking/analytics, không bán hàng, không AI; tín hiệu AUTH là dương tính giả (chữ “đăng nhập” trong FAQ, site không có đăng nhập). Web có xử lý URL người dùng gửi và nhật ký máy chủ tối thiểu.
>
> **Áp dụng:** Bảo vệ dữ liệu cá nhân — mục A (chính sách), B (đồng ý), C (cookie) của `references/01-personal-data-protection.md`. Các mục còn lại không áp dụng vì site không bán hàng, không tài khoản, không quảng cáo, không chatbot AI (TMĐT, bảo vệ người tiêu dùng, quảng cáo, giao dịch điện tử, minh bạch AI, mobile app).

| Mức | Mục | Phát hiện | Căn cứ | Đề xuất |
|---|---|---|---|---|
| 🟢 | A. Chính sách | Đã có Chính sách bảo mật công khai ở footer (6 mục: dữ liệu xử lý, lưu trữ trình duyệt, nhật ký máy chủ, quyền của bạn, biện pháp bảo mật, thay đổi/liên hệ), song ngữ EN/VI | Luật Bảo vệ dữ liệu cá nhân 91/2025/QH15; NĐ 356/2025/NĐ-CP Điều 4, 5 | Giữ nguyên; kênh liên hệ qua GitHub issues đã nêu trong chính sách |
| 🟡 | A. Chính sách | Chính sách trước đây chưa nêu thời hạn lưu nhật ký máy chủ và nhắc dữ liệu nhạy cảm | NĐ 356/2025/NĐ-CP điểm l khoản 1 Điều 4 | Đã bổ sung: nhật ký được luân chuyển/xoá định kỳ; không gửi link chứa bí mật/token cá nhân |
| 🟡 | A. Quyền chủ thể | Mục quyền trước đây chỉ nêu truy cập/xoá ở trình duyệt | Điều 4 khoản 1 Luật 91/2025; Điều 5 NĐ 356/2025 | Đã bổ sung đủ các quyền (biết, truy cập, chỉnh sửa, xoá, hạn chế, phản đối, khiếu nại) kèm thời hạn phản hồi theo Điều 5 NĐ 356/2025 |
| 🟢 | B. Đồng ý | Không có form thu thập dữ liệu cá nhân (ô nhập URL là công cụ tải, không phải form đăng ký/liên hệ); xử lý diễn ra theo hành động chủ động của người dùng (bấm Bắt đầu/Tải xuống) | Điều 9 Luật 91/2025/QH15 | Không cần ô tích đồng ý riêng cho luồng tải hiện tại; nếu sau này thêm tài khoản/form liên hệ phải xin đồng ý trước, không tích sẵn |
| 🟡→🟢 | C. Cookie | Cookie `tubereap-theme` (chức năng nhớ theme) trước đây được đặt ngay khi tải trang, tức trước khi người dùng bấm Chấp nhận trên banner | Điều 9 Luật 91/2025/QH15 (đồng ý trước khi xử lý); Điều 29 khoản 3–4 là chuẩn tham khảo cho cookie | Đã sửa: chỉ đặt cookie sau khi người dùng bấm Chấp nhận; từ chối vẫn dùng đủ chức năng (theme lấy từ hệ thống/localStorage). Không có tracking/analytics/quảng cáo nào |
| 🟢 | C. Cookie | Banner cookie hiện ở lần truy cập đầu, có nút Tìm hiểu thêm mở Chính sách Cookie và nút Chấp nhận lưu lựa chọn | Checklist 01-C | Giữ nguyên |
| 🟢 | F. Hành vi cấm | Không mua bán/chia sẻ dữ liệu; tệp tải không lưu trên server sau khi truyền; không thu thập vượt mục đích tải xuống | Điều 7 Luật 91/2025/QH15 | Giữ nguyên |

**Nghĩa vụ giấy tờ (tối đa 🟡, nên hỏi người làm luật):** nếu triển khai trên hosting nước ngoài (VD Render/Fly.io), URL và nhật ký xử lý trên máy chủ nước ngoài có thể thuộc diện hồ sơ đánh giá tác động chuyển dữ liệu xuyên biên giới (khoản 2 Điều 20 Luật 91/2025) — nên hỏi người làm luật có cần lập hồ sơ không. Đánh giá tác động (DPIA) và chỉ định nhân sự bảo vệ dữ liệu thuộc diện được miễn với hộ kinh doanh/doanh nghiệp siêu nhỏ theo khoản 3 Điều 38 Luật 91/2025 khi không xử lý dữ liệu nhạy cảm quy mô lớn.

## Giới hạn & khuyến nghị

Đây là rà soát sơ bộ do AI thực hiện từ mã nguồn và trang đang chạy, không phải tư vấn pháp lý. Văn bản pháp luật Việt Nam về dữ liệu cá nhân đang trong giai đoạn chuyển tiếp (Luật 91/2025/QH15 và NĐ 356/2025/NĐ-CP hiệu lực 01/01/2026); người vận hành nên kiểm tra lại tình trạng hiệu lực mới nhất tại thuvienphapluat.vn hoặc vbpl.vn trước khi quyết định. Mức phạt chỉ được nêu khi có đủ căn cứ trong checklist 08 — báo cáo này không xác định mức phạt cụ thể cho từng mục. Với các câu hỏi còn mở (hồ sơ chuyển dữ liệu xuyên biên giới khi host ở nước ngoài, nghĩa vụ khi quy mô người dùng tăng), hãy tham vấn luật sư trước khi quyết định cuối cùng.
