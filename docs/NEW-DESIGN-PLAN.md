# Kế hoạch: nối giao diện mới (`new-design-update`) vào backend

Nhánh `new-design-update` (Linh, 2026-10-20/21) là một app Android viết lại từ đầu theo thiết kế mới: package
`com.nep.expense`, 5 tab (Tổng quan · Giao dịch · Nếp AI · Quỹ chung · Báo cáo), màn Thông báo, Tối ưu đi chợ, các sheet
Thêm giao dịch / Ngân sách / Đóng góp / Chi tiết. Toàn bộ dữ liệu là **mẫu cố định** trong `data/Repo.java`, lưu bằng
`SharedPreferences`; không có đăng nhập, không gọi backend. Commit "clear fe" xoá luôn `supabase/`, `scripts/`, `docs/`,
test và app cũ, nên **không merge thẳng** nhánh này vào `main`.

Việc làm ở nhánh `feat/new-design-backend` (tách từ `main`): giữ backend, tài liệu, test; đưa giao diện mới vào; thay
dữ liệu mẫu bằng Supabase thật; thêm phần backend giao diện mới cần mà chưa có.

---

## 1. Quyết định

| # | Câu hỏi | Quyết định |
|---|---|---|
| ND1 | Phạm vi | Nối giao diện mới vào backend thật (người dùng chọn 2026-10-21) |
| ND2 | "Chủ quỹ duyệt chi" | **Làm thật** (người dùng chọn 2026-10-21) — thay quyết định QU5 của đợt UI-UPGRADE |
| ND3 | `applicationId` | Giữ `vn.linhdo.qlct`: push Firebase (`qlct-4d3f4`) đã đăng ký cho package này; đổi thì phải đăng ký lại |
| ND4 | Package Java | Chuyển code giao diện mới từ `com.nep.expense` sang `vn.linhdo.qlct.nep`; giữ `vn.linhdo.qlct.{core,data,di,domain}` của app cũ (client Supabase, token, repository, thuật toán đã có test) |
| ND5 | DI | Giữ Hilt; `Repo` của giao diện mới thành lớp mặt tiền (facade) gọi các repository cũ, vẫn giữ API `Repo.get(context)` + listener để không phải viết lại từng màn |
| ND6 | App cũ | Xoá màn hình cũ (`vn.linhdo.qlct.ui.*`) sau khi giao diện mới đủ chức năng; test thuật toán (`domain`, `core`) giữ nguyên |
| ND7 | Bộ giao diện Emerald / Indigo / Sage (U6) | Bỏ theo thiết kế mới (một bộ màu, font IBM Plex Sans + Lora); ghi lại trong DESIGN |
| ND8 | Đơn vị tiền | IBM Plex Sans đủ dấu tiếng Việt và "₫"; Lora (tiêu đề) thiếu "₫" — kiểm trên máy chỗ Lora hiện số tiền |
| ND9 | Chế độ tối | Giao diện mới chưa có `values-night`: thêm bản tối ở N5 để giữ NFR-9 |
| ND10 | Duyệt chi | Bảng `expense_requests` riêng: khoản chờ duyệt chưa vào `transactions`, nên mọi số dư / thống kê / ngân sách tự loại khoản chờ mà không phải sửa từng hàm |

## 2. Đối chiếu giao diện mới ↔ backend

| Giao diện mới | Backend hiện có | Việc cần làm |
|---|---|---|
| Giao dịch: thêm / xoá / chi tiết, tìm, lọc danh mục, nhóm theo ngày | `transactions`, xoá mềm + lịch sử, `version` | Nối dữ liệu |
| Tổng quan: số dư, thu / chi tháng, ngân sách, hạn mức an toàn hôm nay, dự báo, cơ cấu chi | RPC số dư, thống kê, `budgets`, `forecast_months` | Nối dữ liệu; tính hạn mức an toàn ở app như cũ |
| Thêm giao dịch → Hóa đơn (AI đọc ảnh, mức tin cậy, danh sách món) | `extract-receipt`, `attachments`, consent | Nối; bỏ "Dùng hóa đơn mẫu" khỏi bản thật |
| Thêm giao dịch → Sản phẩm (ảnh sản phẩm, không có hóa đơn) | `attachments` (Storage) | Lưu ảnh vào Storage thay vì chỉ trên máy |
| Nếp AI: nhận xét, dự báo, nhịp 7 ngày, bất thường, hỏi nhanh | `monthly-insight`, `weekly_rhythm`, `anomalies`, RPC hỏi nhanh (U4) | Thay câu chữ cố định bằng số liệu thật |
| Tối ưu đi chợ: giỏ hàng, phương án, lộ trình | `prices_for_items`, `ShoppingOptimizer` | Nối dữ liệu |
| Báo cáo Ngày / Tuần / Tháng / Năm | `stats_by_period`, so sánh kỳ | Nối dữ liệu |
| Quỹ chung: số dư, mục tiêu tháng, % góp, hoạt động, đóng góp | `ledgers.monthly_goal`, đóng góp, thành viên | Nối dữ liệu |
| Quỹ chung → "Chỉ quản trị viên duyệt chi" | **Chưa có** | ND2: luồng duyệt chi (mục 3) |
| Quỹ chung → "Thành viên được mời người mới" | Chỉ chủ quỹ tạo mã mời | Cờ `ledgers.members_can_invite` + sửa RPC tạo mã mời |
| Quỹ chung → "Thông báo cho mọi người" | `notify_prefs.fund_tx` (từng người) | Nối vào cài đặt của người đang xem |
| Thông báo: push / email / bất thường / ngưỡng % | `notify_prefs`, `profiles.budget_alert_pct` | Nối dữ liệu |
| Thông báo → **tóm tắt tuần** | Chỉ có tóm tắt tháng | Thêm tóm tắt tuần (mục 3) |
| Thông báo → **địa chỉ email nhận** | Gửi tới email đăng nhập | Thêm `profiles.notify_email` (mục 3) |
| Đăng nhập / đăng ký | Supabase Auth | **Giao diện mới chưa có màn này** — dựng theo style mới |
| Đổi sổ (cá nhân ↔ quỹ), tạo / tham gia quỹ | Có | Giao diện mới chỉ có 1 quỹ cố định — thêm chọn sổ theo style mới |

## 3. Backend mới

- **Duyệt chi (ND2):**
  - `ledgers.approval_threshold bigint` (null = tắt). Chỉ chủ quỹ được đặt (RLS / grant cột).
  - `transactions.status text` gồm `approved | pending | rejected`, mặc định `approved`. Trigger: khoản chi của thành viên
    (không phải chủ quỹ) trong quỹ chung, số tiền ≥ ngưỡng thì vào `pending`.
  - Khoản `pending` / `rejected` không tính vào số dư, thống kê, ngân sách, dự báo, bất thường.
  - RPC `review_transaction(id, approve bool, note text)`: chỉ chủ quỹ; ghi lịch sử sửa.
  - Thông báo `approval_request` cho chủ quỹ và `approval_result` cho người tạo khoản chi.
  - Test RLS: thành viên không tự duyệt; người ngoài không xem; khoản chờ duyệt không vào số dư.
- **Mời thành viên:** cờ `ledgers.members_can_invite boolean default false`; `create_invite` cho phép thành viên khi cờ bật.
- **Tóm tắt tuần:** khoá `weekly_digest` trong `notify_prefs`; `generate_weekly_digest()` + `pg_cron` sáng thứ Hai
  (giờ Việt Nam); thêm `weekly_digest` vào danh sách loại thông báo được gửi email.
- **Email nhận thông báo:** `profiles.notify_email text` (kiểm định dạng), `dispatch-notification` gửi tới
  `coalesce(notify_email, email)`.

## 4. Các phase

### Phase N0 — Ghép mã nguồn

- [x] **N0.1** Đưa `app/` của giao diện mới vào nhánh này: đổi package sang `vn.linhdo.qlct.nep`, namespace / applicationId
  `vn.linhdo.qlct`, gộp `build.gradle` (Hilt, Retrofit, Firebase, MPAndroidChart… của app cũ + thư viện giao diện mới),
  font, màu, drawable. Giữ `core`, `data`, `di`, `domain` cũ.
- [x] **N0.2** App build được, chạy với `Repo` mẫu; unit test cũ vẫn đạt.
  ↳ Hàm thuần còn nằm trong màn cũ chuyển sang `domain/BudgetMath`, `domain/TransactionRules`, `Extraction.confidencePercent()` (test đi theo, 51/51). Push chuyển sang `vn.linhdo.qlct.push`, thông báo mở màn Thông báo mới.

### Phase N1 — Đăng nhập và sổ

- [x] **N1.1** Màn đăng nhập / đăng ký theo style mới (dùng `AuthRepository`); chưa đăng nhập thì vào màn này.
- [x] **N1.2** Chọn sổ (cá nhân / các quỹ), tạo quỹ, tham gia bằng mã, link mời `qlct://invite/…`.
  ↳ Chạm dòng nhỏ trên thanh tiêu đề: chọn sổ cá nhân / quỹ, tạo quỹ, nhập mã mời; link `qlct://invite/…` hỏi rồi tham gia. Tab Quỹ chung chưa có quỹ thì hiện thẻ Tạo quỹ / Nhập mã mời.
- [x] **N1.3** Tài khoản: tên hiển thị, đăng xuất, xoá tài khoản, quyền gửi ảnh cho AI.
  ↳ Chạm lời chào ở Tổng quan: đổi tên hiển thị, bật / tắt quyền gửi ảnh cho AI, đăng xuất (gỡ token push).

### Phase N2 — `Repo` dùng dữ liệu thật

- [x] **N2.1** `Repo` thành facade: tải giao dịch, danh mục, ngân sách, số dư từ Supabase; cache trong bộ nhớ; listener
  như cũ; lỗi mạng hiện băng "mất mạng" (NFR-7), không crash.
  ↳ Hilt EntryPoint lấy repository cũ; bản chụp gồm sổ đang xem, quỹ chung, danh mục server (hình theo icon), giao dịch
  (300 gần nhất + đủ tháng hiện tại), số dư, ngân sách tổng, 12 tháng, đóng góp, hoạt động quỹ, yêu cầu chờ duyệt, cài đặt
  thông báo. Lỗi hiện toast của thiết kế. `Dates` dùng ngày thật thay ngày cố định 20/10/2026. Mất mạng: hero ghi "Mất mạng · dữ liệu cũ".
- [x] **N2.2** Thêm / sửa / xoá (xoá mềm + Hoàn tác), chi tiết + lịch sử sửa, phân trang cho danh sách dài (NFR-3).
  ↳ Xoá mềm có "Hoàn tác" trên toast; "Giao dịch đã xoá" (dưới danh sách ở tab Giao dịch, thiết kế mới không có) để khôi phục khoản cũ; chi tiết có lịch sử sửa; danh sách dựng 60 dòng / lần, "Xem thêm" tải tiếp 300 dòng từ server.
- [x] **N2.3** Tổng quan, Báo cáo (Ngày / Tuần / Tháng / Năm) từ RPC thống kê; hạn mức an toàn hôm nay, dự báo.
  ↳ Ngày / Tuần / Tháng tính từ giao dịch đã tải; Năm và "6 tháng gần đây" từ `stats_by_period`; dự báo 3 mốc từ `forecast_months`; câu so sánh tháng, nhãn xu hướng tính thật.
- [x] **N2.4** Ngân sách (sheet), thông báo + cài đặt (push / email / bất thường / ngưỡng), badge chưa đọc.
  ↳ Thông báo: danh sách thật, chấm chưa đọc, badge số trên chuông; ngưỡng ghi khi thả thanh trượt; nút cuối màn lưu email nhận.

### Phase N3 — Tính năng AI và quỹ

- [x] **N3.1** Thêm giao dịch → Hóa đơn: chụp / chọn ảnh, consent, `extract-receipt`, tô vàng trường không chắc, lưu kèm món.
  ↳ Chọn ảnh → nén → Storage → `extract-receipt`; lần đầu hỏi đồng ý gửi ảnh cho AI; mức tin cậy và ô "AI chưa chắc" tính từ kết quả; lưu kèm món + ảnh. Bỏ "Dùng hóa đơn mẫu".
- [x] **N3.2** Thêm giao dịch → Sản phẩm: ảnh lưu Storage.
  ↳ Ảnh sản phẩm tải lên Storage (`product_photo`) rồi gắn vào giao dịch.
- [x] **N3.3** Nếp AI: nhận xét tháng, nhịp 7 ngày, bất thường, hỏi nhanh — số liệu thật, không câu cố định.
  ↳ Nhóm tăng nhanh (7 ngày so 7 ngày trước), khoản bất thường (`detect_anomalies`), gợi ý từ nhận xét tháng của AI nếu có, không thì dựng từ số liệu; 3 câu hỏi nhanh trả lời bằng số thật.
- [x] **N3.4** Tối ưu đi chợ: giỏ hàng, `prices_for_items`, phương án + lộ trình.
  ↳ Giỏ hàng sửa được (lưu trên máy), giá từ `prices_for_items`, phương án từ `ShoppingOptimizer` (đã có unit test), nút mở Google Maps chỉ đường. Kiểm trên máy: 7 cửa hàng, phương án 2 điểm tiết kiệm 14.912 đ.
- [x] **N3.5** Quỹ chung: mục tiêu tháng, % góp, hoạt động, đóng góp, mời, cài đặt quỹ.
  ↳ Thành viên thật + % góp, đóng góp đứng tên người đang đăng nhập (server bắt buộc), nút Mời tạo mã + chia sẻ, công tắc quyền chỉ chủ quỹ đổi được.

### Phase N4 — Backend mới

- [x] **N4.1** Migration duyệt chi + RPC `review_transaction` + thông báo + test RLS; giao diện: khoản "Chờ duyệt",
  màn / sheet duyệt cho chủ quỹ.
  ↳ Backend xong ở local (`20261021000100_new_design_backend.sql`, 28 kiểm tra RLS mới, 96/96); `Repo.addTransaction` tự gửi yêu cầu khi vượt ngưỡng. Giao diện: khu "Chờ duyệt" ở tab Quỹ chung (chủ quỹ Duyệt / Từ chối kèm lý do, người gửi Huỷ), chạm dòng mô tả để đổi mức. Kiểm trên cloud 2026-10-21: yêu cầu 1.200.000 đ của Bình → push cho An → duyệt trong app → giao dịch đứng tên Bình kèm món (đã dọn dữ liệu thử).
- [x] **N4.2** `members_can_invite` + test RLS.
- [x] **N4.3** Tóm tắt tuần (`weekly_digest`) + test.
- [x] **N4.4** `profiles.notify_email` + `dispatch-notification` + test tích hợp.
  ↳ Email gửi tới `coalesce(notify_email, email)`; tóm tắt tuần cũng gửi email. Test tích hợp chạy lại ở N5.
- [x] **N4.5** Đẩy migration và Edge Function lên project thật.
  ↳ 2026-10-21: `db push` + deploy `dispatch-notification`; có lịch `qlct-weekly-digest`.

### Phase N5 — Kiểm tra và tài liệu

- [x] **N5.1** Xoá màn hình cũ không còn dùng; unit test, test RLS, test tích hợp, Deno, Lint 0 lỗi.
  ↳ Unit 51/51, RLS 96/96, tích hợp 34/34, Deno 29/29, Lint 0 lỗi / 0 `NewApi` (sửa 14 lỗi của mã giao diện mới: `app:tint`, thanh điều hướng API 27, nút quay lại). Bản tối: `values-night` + theme DayNight (ND9).
- [ ] **N5.2** Kiểm trên Redmi: sáng / tối, cỡ chữ lớn, push, email, 2 tài khoản cùng quỹ (duyệt chi).
  ↳ Đã kiểm: sáng, tối (ép trong bản build thử), duyệt chi (Bình giả lập bằng service role), push của thông báo chờ duyệt. Còn: tối theo cài đặt máy, cỡ chữ lớn, 2 máy thật.
- [ ] **N5.3** Cập nhật DESIGN (D16), REQUIREMENTS (duyệt chi, tóm tắt tuần), TEST-CASES, BAO-CAO, README, ảnh chụp, slide.
  ↳ Xong: DESIGN D16, REQUIREMENTS F3.5 + F5.2 AC5–AC6, TEST-CASES, README, chụp lại `docs/screenshots/` (giao diện mới, sáng, cỡ chữ mặc định) và bảng ảnh BAO-CAO 4.2. Còn: ảnh đăng nhập mới (phải đăng xuất), slide (đợi merge vào main).

**Xong khi:** giao diện mới chạy với dữ liệu thật trên Supabase cloud, mọi test đạt, tài liệu khớp.
