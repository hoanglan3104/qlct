# Báo cáo bài tập lớn — Ứng dụng Android quản lý chi tiêu có AI (bản nháp)

> Bản nháp v0.1, ngày 2026-10-20 (PLAN P9.5). Khung và nội dung chính đã đủ; phần cần người viết bổ sung đánh
> dấu **[BỔ SUNG]**. Chi tiết kỹ thuật không chép lại mà dẫn tới tài liệu gốc để không lệch nhau.
> Thông tin sinh viên, lớp, giảng viên hướng dẫn: **[BỔ SUNG]**.

---

## Chương 1. Tổng quan

### 1.1 Đặt vấn đề

Nhiều người trẻ, nhất là sinh viên và các cặp vợ chồng mới, không biết tiền của mình đi đâu trong tháng. Ghi
chép bằng sổ hay Excel thì bỏ dở vì mất công; app quản lý chi tiêu phổ biến hiện nay vẫn bắt nhập tay từng
khoản, ít app giúp hai người cùng quản lý một quỹ chung, và hầu như không app nào nói cho người dùng biết
**nên mua ở đâu** cho rẻ. **[BỔ SUNG: số liệu / khảo sát nếu có]**

### 1.2 Mục tiêu

Xây dựng app Android giúp người dùng:

1. Ghi thu chi nhanh, kể cả bằng **ảnh hóa đơn / bill chuyển khoản** do AI đọc.
2. Xem thống kê trực quan và nhận **nhận xét, dự báo, cảnh báo bất thường** do hệ thống tính và AI diễn giải.
3. Cùng người khác quản lý **quỹ chung** minh bạch: ai góp bao nhiêu, ai chi gì, ai sửa gì.
4. **So sánh giá** giữa các cửa hàng và chọn **lộ trình mua sắm** tốn ít tiền nhất (tính cả chi phí đi lại).

### 1.3 Phạm vi

App Android (Android 8.0 trở lên), tiếng Việt, tiền VND. Không làm iOS / web, không kết nối tài khoản ngân hàng,
không đồng bộ khi mất mạng — xem REQUIREMENTS Mục 6.

### 1.4 Công nghệ

| Phần | Công nghệ | Lý do chọn (chi tiết: DESIGN Mục 2) |
|---|---|---|
| App | Java, XML View, MVVM, Hilt, Retrofit, MPAndroidChart | Yêu cầu dùng Java (D1) |
| Backend | Supabase: PostgreSQL + Row Level Security, Auth, Storage, Edge Functions (TypeScript) | Miễn phí không cần thẻ; phân quyền quỹ chung bằng RLS; thống kê bằng SQL (D2) |
| AI | OpenAI API (đọc ảnh bằng Structured Outputs, viết nhận xét) | D6 |
| Thông báo | Firebase Cloud Messaging, email Brevo | D9 |

---

## Chương 2. Phân tích yêu cầu

- Actor, sơ đồ use case, đặc tả 5 use case chính: [`ANALYSIS.md`](ANALYSIS.md).
- Yêu cầu chức năng kèm tiêu chí nghiệm thu (23 yêu cầu, F0.1 → F5.3) và 9 yêu cầu phi chức năng:
  [`REQUIREMENTS.md`](REQUIREMENTS.md).
- Từ điển thuật ngữ (sổ, quỹ chung, khoản đóng góp, bảng giá…) ở đầu REQUIREMENTS.

**[BỔ SUNG khi chép vào báo cáo Word / PDF:]** xuất sơ đồ use case (mermaid) ra ảnh; chép bảng yêu cầu chức năng
rút gọn (mã, tên, ưu tiên).

---

## Chương 3. Thiết kế

### 3.1 Kiến trúc

Sơ đồ kiến trúc: DESIGN Mục 1. Ba nguyên tắc:

1. **Quyền nằm ở database (RLS)**, không ở app — người dùng gọi thẳng API cũng không vượt quyền được.
2. **Số liệu do SQL tính, AI chỉ đọc ảnh và viết văn** — mọi con số AI viết ra đều được đối chiếu lại.
3. **Mọi khoá bí mật ở server**; APK chỉ có anon key công khai.

### 3.2 Cơ sở dữ liệu

ERD: DESIGN 4.1 (16 bảng). Điểm thiết kế chính:

- Sổ cá nhân và quỹ chung dùng **chung một bảng `ledgers`** (D4) → thống kê, ngân sách, AI viết một lần chạy
  cho cả hai.
- Tiền là **số nguyên VND** (D5).
- **Không xoá cứng** giao dịch; mọi lần sửa / xoá / khôi phục ghi vào `transaction_revisions` bằng trigger; cột
  `version` phát hiện hai người sửa cùng lúc (D8).

### 3.3 Luồng chính

- Đọc ảnh hóa đơn: sequence diagram DESIGN 6.1.
- Mời thành viên và đồng bộ quỹ chung: DESIGN 6.1b.

### 3.4 Thuật toán

| Bài toán | Cách làm | Tài liệu |
|---|---|---|
| Tự phân loại danh mục | Luật người dùng tự dạy → từ điển từ khoá (cụm dài nhất thắng) → gợi ý AI | DESIGN 6.2 |
| Phát hiện chi tiêu bất thường | Modified z-score (median / MAD) theo danh mục, 90 ngày gần nhất | DESIGN 6.3 |
| Dự báo chi tháng tới | Trung bình trượt có trọng số 3–2–1 ± độ lệch chuẩn | DESIGN 6.3 |
| Kiểm số trong nhận xét AI | Tách mọi con số trong văn bản, đối chiếu với số liệu gửi đi; sai thì thử lại rồi dùng văn bản mẫu | DESIGN 6.4 |
| Lộ trình mua sắm | Vét cạn tập con ≤ 3 cửa hàng trong 8 cửa hàng gần nhất × mọi thứ tự ghé | DESIGN 6.5 |

**[BỔ SUNG:]** giải thích vì sao dùng median / MAD thay cho trung bình / độ lệch chuẩn (DESIGN 6.3 đã có ý), và
độ phức tạp của bài toán lộ trình (92 tập con × ≤ 6 hoán vị).

---

## Chương 4. Cài đặt

### 4.1 Cấu trúc mã nguồn

README mục "Cấu trúc repo"; DESIGN 3.2 (package app), DESIGN Mục 8 (repo).

### 4.2 Giao diện

Giao diện Nếp mới (DESIGN D16, [`NEW-DESIGN-PLAN.md`](NEW-DESIGN-PLAN.md)): 5 tab Tổng quan · Giao dịch · Nếp AI ·
Quỹ chung · Báo cáo; chạm dòng nhỏ trên đầu để đổi sổ / quỹ, chạm lời chào để mở tài khoản. Ảnh chụp trên Redmi Note 8
(Android 11), chế độ sáng, cỡ chữ mặc định, dữ liệu demo trên Supabase thật (tài khoản `demo.an`), 21/10/2026.

| Màn hình | Ảnh |
|---|---|
| Đăng nhập (giao diện cũ, chưa chụp lại) | ![](screenshots/00-dang-nhap.png) |
| Tổng quan: số dư, thu / chi tháng, ngân sách + hạn mức an toàn hôm nay, ghi chép nhanh, cơ cấu chi, "Nếp nhận thấy" | ![](screenshots/01-tong-quan.png) ![](screenshots/01b-tong-quan-duoi.png) |
| Giao dịch: tổng hợp, tìm kiếm, lọc danh mục, nhóm theo ngày | ![](screenshots/02-giao-dich-ca-nhan.png) |
| Thêm giao dịch: nhập tay, đọc hoá đơn bằng AI | ![](screenshots/17-them-giao-dich.png) ![](screenshots/17b-hoa-don.png) |
| Chi tiết + lịch sử sửa, giao dịch đã xoá (khôi phục) | ![](screenshots/15-chi-tiet-lich-su.png) ![](screenshots/16b-giao-dich-da-xoa.png) |
| Báo cáo: dòng tiền theo kỳ, cơ cấu danh mục, 6 tháng, dự báo 3 tháng | ![](screenshots/03-thong-ke.png) ![](screenshots/03b-bao-cao-du-bao.png) |
| Nếp AI: dự báo, nhịp 7 ngày, cần chú ý, gợi ý ngân sách, hỏi nhanh | ![](screenshots/04-phan-tich.png) ![](screenshots/05-phan-tich-du-bao.png) ![](screenshots/06-phan-tich-thoi-quen.png) |
| Tối ưu đi chợ: giá tốt nhất, phương án, lộ trình | ![](screenshots/11-lo-trinh.png) ![](screenshots/12-lo-trinh-ket-qua.png) |
| Quỹ chung: số dư, mục tiêu, thành viên, quyền, hoạt động; đóng góp | ![](screenshots/13-quy-chung.png) ![](screenshots/13b-quy-chung-quyen.png) ![](screenshots/14-dong-gop.png) |
| Duyệt chi (F3.5): khoản chờ chủ quỹ duyệt | ![](screenshots/19-duyet-chi.png) |
| Ngân sách | ![](screenshots/08-ngan-sach.png) |
| Thông báo + cách nhận; push trên thanh thông báo | ![](screenshots/09-thong-bao.png) ![](screenshots/10-cai-dat.png) ![](screenshots/20-push-thong-bao.png) |
| Tài khoản, chọn sổ / quỹ | ![](screenshots/07-khac.png) ![](screenshots/16-chon-so.png) |
| Chế độ tối (NFR-9) | ![](screenshots/18-che-do-toi.png) |

Chữ dùng IBM Plex Sans (đủ dấu tiếng Việt và "₫"), tiêu đề Lora; bảng màu xanh rừng / jade, có bản tối.

**[BỔ SUNG:]** ảnh màn quét hóa đơn và màn xác nhận khi đã có ảnh hóa đơn thật + key OpenAI.

### 4.3 Backend

8 migration SQL (schema, RLS, trigger, RPC theo từng phase), 4 Edge Function, 2 lịch `pg_cron`. Hướng dẫn chạy
local và đưa lên Supabase thật: README.

---

## Chương 5. Kiểm thử

- Chiến lược theo tầng: DESIGN Mục 9.
- Bảng test case đầy đủ (theo từng tiêu chí nghiệm thu + 7 kịch bản demo): [`TEST-CASES.md`](TEST-CASES.md).

| Bộ kiểm thử | Số kiểm tra | Kết quả 2026-10-20 |
|---|---|---|
| Unit test Android (JUnit + MockWebServer) | 42 | Đạt hết |
| Unit test Edge Function (Deno) | 27 | Đạt hết |
| Phân quyền và trigger database (3 người dùng thật) | 62 | Đạt hết |
| Tích hợp Edge Function | 27 | Đạt hết |
| Thủ công trên Redmi Note 8 (Android 11) | xem TEST-CASES | phần lớn đạt; còn mục chờ ảnh thật / Firebase / Brevo |

Một số con số đáng đưa vào báo cáo:

- Phát hiện **5/5** khoản chi bất thường cài sẵn trong 3 tháng dữ liệu demo, **0** báo nhầm.
- Phân loại tự động đúng **50/50** giao dịch mẫu — nhưng bộ mẫu do chính người viết từ điển soạn, nên đây là
  cận trên; cần đo lại trên dữ liệu người dùng thật.
- Khởi động app nguội **2,3–2,6 giây** trên Redmi Note 8 (yêu cầu ≤ 3 giây).
- Kiểm thử trên máy thật, rà soát code và Android Lint tìm ra **9 lỗi**, đã sửa hết (bảng cuối TEST-CASES).

**[BỔ SUNG sau spike:]** bảng độ chính xác đọc hóa đơn theo model (`spike/ocr/results/`), thời gian p90.

---

## Chương 6. Kết luận

### 6.1 Kết quả đạt được

Đủ 5 nhóm chức năng đề ra: thu chi + đọc ảnh bằng AI, AI phân tích và tối ưu chi tiêu (so sánh giá, lộ trình),
quỹ chung có phân quyền và lịch sử, thống kê trực quan, cảnh báo và thông báo.

### 6.2 Hạn chế

- Cần mạng để ghi giao dịch (không đồng bộ offline — DESIGN D3).
- Quỹ chung cập nhật bằng polling 5 giây, không phải realtime thật (DESIGN 3.4).
- Khoảng cách lộ trình là đường chim bay × 1,3, không phải đường đi thật (DESIGN D7); không có bản đồ nhúng.
- Bảng giá mới có dữ liệu mẫu hư cấu và giá từ hóa đơn của chính người dùng.
- Đọc hóa đơn phụ thuộc OpenAI: tốn tiền theo lượt, ảnh được gửi ra nước ngoài (có bước xin đồng ý).
- Token đăng nhập lưu SharedPreferences, chưa mã hoá bằng Android Keystore.

### 6.3 Hướng phát triển

Đồng bộ offline; realtime bằng WebSocket; khoảng cách thật qua OSRM; gộp giá ẩn danh từ nhiều người dùng; đọc
thông báo biến động số dư ngân hàng (cần xem chính sách Google Play); bản iOS.

---

## Phụ lục

- A. Hướng dẫn cài đặt và chạy: [`README.md`](../README.md).
- B. Kế hoạch và trạng thái từng task: [`PLAN.md`](PLAN.md).
- C. Tài khoản demo local: xem README mục "Chạy backend trên máy".
