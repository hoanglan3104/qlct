# Phân tích yêu cầu — use case

> Bản v0.1, ngày 2026-10-20. Người đọc: giảng viên, phần "Phân tích yêu cầu" của báo cáo.
> Yêu cầu chi tiết kèm tiêu chí nghiệm thu ở [`REQUIREMENTS.md`](REQUIREMENTS.md); tài liệu này chỉ mô tả
> ai dùng hệ thống để làm gì (PLAN P0.1). Thay cho wireframe (P0.2) là ảnh giao diện thật ở
> [`screenshots/`](screenshots/).

## 1. Actor

| Actor | Mô tả |
|---|---|
| Khách | Chưa đăng nhập |
| Người dùng | Đã đăng nhập, có sổ cá nhân |
| Chủ quỹ | Người dùng có vai trò chủ trên một quỹ chung |
| Thành viên quỹ | Người dùng có vai trò thành viên trên một quỹ chung |
| Dịch vụ AI (OpenAI) | Hệ thống ngoài: đọc ảnh, viết nhận xét. Không tự ghi dữ liệu |
| Bộ lập lịch | Tác vụ định kỳ trong database (`pg_cron`): tóm tắt tháng, dọn ảnh |

## 2. Sơ đồ use case

```mermaid
flowchart LR
  Khach([Khách])
  ND([Người dùng])
  CQ([Chủ quỹ])
  TV([Thành viên quỹ])
  AI([Dịch vụ AI])
  LL([Bộ lập lịch])

  subgraph QLCT["App Quản lý chi tiêu"]
    UC01((UC01 Đăng ký / đăng nhập))
    UC02((UC02 Ghi giao dịch))
    UC03((UC03 Ghi bằng ảnh hóa đơn / bill))
    UC04((UC04 Ghi bằng ảnh sản phẩm))
    UC05((UC05 Xem, lọc, tìm giao dịch))
    UC06((UC06 Sửa / xoá / khôi phục))
    UC07((UC07 Xem thống kê))
    UC08((UC08 Đặt ngân sách))
    UC09((UC09 Xem phân tích AI))
    UC10((UC10 So sánh giá & lộ trình))
    UC11((UC11 Tạo quỹ, mời thành viên))
    UC12((UC12 Tham gia quỹ))
    UC13((UC13 Quản lý thành viên))
    UC14((UC14 Nhận thông báo))
    UC15((UC15 Cài đặt))
  end

  Khach --> UC01
  ND --> UC02 & UC03 & UC04 & UC05 & UC06 & UC07 & UC08 & UC09 & UC10 & UC11 & UC12 & UC14 & UC15
  CQ --> UC13
  TV --> UC02
  UC03 -.->|đọc ảnh| AI
  UC09 -.->|viết nhận xét| AI
  LL -.-> UC14
```

Chủ quỹ và thành viên quỹ là người dùng, nên làm được mọi việc của người dùng. Khác biệt duy nhất: chỉ
chủ quỹ quản lý thành viên, đặt ngân sách quỹ, và sửa / xoá giao dịch của người khác (REQUIREMENTS F3.4).

## 3. Danh sách use case

| Use case | Requirement | Ảnh |
|---|---|---|
| UC01 Đăng ký / đăng nhập | F0.1 | `00-dang-nhap.png` |
| UC02 Ghi giao dịch | F1.1, F1.4 | `02-giao-dich-ca-nhan.png` |
| UC03 Ghi bằng ảnh hóa đơn / bill | F1.2, F1.4 | `17b-hoa-don.png` (chưa chụp với hoá đơn thật) |
| UC04 Ghi bằng ảnh sản phẩm | F1.3 | `17-them-giao-dich.png` (tab Sản phẩm) |
| UC05 Xem, lọc, tìm giao dịch | F1.1 AC5 | `02-giao-dich-ca-nhan.png` |
| UC06 Sửa / xoá / khôi phục | F1.1 AC3–AC4, F3.4 AC2 | `15-chi-tiet-lich-su.png`, `16b-giao-dich-da-xoa.png` (xoá có Hoàn tác; khôi phục từ "Giao dịch đã xoá") |
| UC07 Xem thống kê | F4.1–F4.3 | `03-thong-ke.png` |
| UC08 Đặt ngân sách | F5.1a | `08-ngan-sach.png` |
| UC09 Xem phân tích AI | F2.1, F2.2, F4.4, F4.5, F5.1b | `04-phan-tich.png`, `05-…`, `06-…` |
| UC10 So sánh giá & lộ trình | F2.3–F2.5 | `11-lo-trinh.png`, `12-lo-trinh-ket-qua.png` |
| UC11 Tạo quỹ, mời thành viên | F3.1 | `13-quy-chung.png` |
| UC12 Tham gia quỹ | F3.1 AC2 | `16-chon-so.png` |
| UC13 Quản lý thành viên | F3.4 | `13-quy-chung.png` |
| UC14 Nhận thông báo | F5.1a, F5.1b, F5.2 | `09-thong-bao.png` |
| UC15 Cài đặt | F5.2 AC3, F1.2 AC2 | `10-cai-dat.png`, `07-khac.png` |
| UC16 Duyệt chi trong quỹ | F3.5 | `19-duyet-chi.png` |

## 4. Đặc tả 5 use case chính

### UC02 — Ghi giao dịch

- **Actor:** người dùng (hoặc thành viên quỹ, khi đang xem quỹ chung).
- **Tiền điều kiện:** đã đăng nhập; đang xem một sổ.
- **Luồng chính:**
  1. Người dùng bấm **Thêm** ở tab Giao dịch.
  2. Nhập số tiền; app tự chèn dấu chấm hàng nghìn.
  3. Gõ ghi chú (ví dụ "Cà phê"); app tự gợi ý danh mục (Ăn uống) và ghi "Tự chọn theo ghi chú".
  4. Bấm **Lưu**. App ghi giao dịch, quay lại danh sách; số dư và thu / chi tháng cập nhật.
- **Luồng phụ:**
  - 2a. Số tiền trống hoặc ≤ 0 → báo lỗi ngay tại ô, không lưu.
  - 3a. Người dùng đổi sang danh mục khác gợi ý → lần sau cùng cửa hàng / từ khoá, app gợi ý danh mục mới.
  - 4a. Mất mạng → báo "Không có kết nối", giữ nguyên dữ liệu trên form.
  - 4b. Đang ở quỹ chung → các thành viên khác nhận thông báo "đã chi …".
  - 4c. Giao dịch làm danh mục chạm 80% / 100% ngân sách tháng → thông báo cảnh báo.
- **Hậu điều kiện:** giao dịch có `created_by` là người ghi; thống kê và nhận xét AI tính lại theo dữ liệu mới.

### UC03 — Ghi bằng ảnh hóa đơn / bill chuyển khoản

- **Actor:** người dùng; dịch vụ AI.
- **Tiền điều kiện:** đã đăng nhập.
- **Luồng chính:**
  1. Bấm nút máy ảnh → chọn "Hóa đơn", "Bill chuyển khoản" hoặc "để AI tự nhận".
  2. Chụp ảnh hoặc chọn ảnh có sẵn. App nén ảnh (≤ 500 KB) và tải lên.
  3. Lần đầu dùng: app hỏi đồng ý gửi ảnh cho dịch vụ AI bên ngoài.
  4. AI đọc ảnh; app mở **màn xác nhận** đã điền sẵn số tiền, ngày, cửa hàng / người nhận, từng món. Ô
     AI chưa chắc chắn được tô vàng.
  5. Người dùng sửa nếu cần, bấm **Lưu**.
- **Luồng phụ:**
  - 3a. Từ chối → mở form nhập tay, vẫn đính kèm ảnh.
  - 4a. Ảnh mờ / không phải hóa đơn → báo lý do, nút "Nhập tay" giữ ảnh.
  - 4b. Hết 30 lượt đọc ảnh trong ngày / AI lỗi / mất mạng → như 4a.
  - 4c. Bill chuyển khoản → chỉ lưu 4 số cuối tài khoản nhận.
- **Hậu điều kiện:** chỉ khi người dùng bấm Lưu mới có giao dịch (BR-3); ảnh gốc chỉ thành viên sổ xem được.
  Hóa đơn có cửa hàng → giá từng món vào bảng giá để so sánh.

### UC07 — Xem thống kê

- **Actor:** người dùng.
- **Luồng chính:**
  1. Mở tab Thống kê, chọn Ngày / Tuần / Tháng / Năm và dùng mũi tên để lùi / tiến kỳ.
  2. Xem biểu đồ cột thu – chi; chạm một cột để xem số chính xác.
  3. Xem biểu đồ donut theo danh mục kèm % và số tiền; chạm một danh mục → danh sách giao dịch của danh mục
     trong kỳ.
  4. So sánh hai tháng tuỳ chọn theo từng danh mục.
- **Hậu điều kiện:** không thay đổi dữ liệu. Số liệu do database tính, cùng nguồn với nhận xét AI.

### UC11 + UC12 — Tạo quỹ chung, mời và tham gia

- **Actor:** chủ quỹ, người được mời.
- **Luồng chính:**
  1. Chủ quỹ chọn "Tạo quỹ chung mới", nhập tên.
  2. Ở tab Quỹ chung, bấm **Mời** → app tạo mã 8 ký tự (hết hạn sau 7 ngày) và mở khung chia sẻ, gửi kèm link
     `qlct://invite/MÃ`.
  3. Người được mời mở link (hoặc nhập mã ở "Tham gia bằng mã mời") → xác nhận → trở thành thành viên.
  4. Thành viên ghi khoản đóng góp / khoản chi; máy của chủ quỹ thấy giao dịch mới trong khoảng 5 giây và
     nhận thông báo.
- **Luồng phụ:**
  - 2a. Chủ quỹ huỷ mã trước hạn ở "Quản lý mã mời".
  - 3a. Mã sai, đã huỷ hoặc hết hạn → "Mã mời không hợp lệ hoặc đã hết hạn".
  - 4a. Hai người cùng sửa một giao dịch → người lưu sau được báo "đã được người khác cập nhật", dữ liệu tải lại.
- **Hậu điều kiện:** mọi thay đổi giao dịch trong quỹ có lịch sử ai sửa, lúc nào, trước / sau.

### UC14 — Nhận thông báo

- **Actor:** người dùng; bộ lập lịch.
- **Luồng chính:**
  1. Hệ thống tạo thông báo khi: chi chạm 80% / 100% ngân sách tháng, có khoản chi bất thường, thành viên
     khác thêm giao dịch vào quỹ, hoặc ngày 1 hằng tháng (tóm tắt tháng trước).
  2. Thông báo hiện trên thanh trạng thái (push) và trong danh sách Thông báo của app; vượt 100% ngân sách
     và tóm tắt tháng còn gửi email nếu bật.
  3. Chạm thông báo → mở màn liên quan.
- **Luồng phụ:** người dùng tắt từng loại / từng kênh trong Cài đặt → không nhận loại đó nữa.
- **Hậu điều kiện:** mỗi ngưỡng ngân sách chỉ báo một lần mỗi tháng.
