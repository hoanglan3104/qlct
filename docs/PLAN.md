# Kế hoạch triển khai — App Android quản lý chi tiêu (QLCT)

> Trạng thái: **Bản nháp v0.1** — viết ngày 2026-10-19, chưa có xác nhận từ khách hàng.
> Người đọc: PM/BA, dev Android, dev backend, người theo dõi tiến độ.
> Tài liệu này trả lời **làm theo thứ tự nào, phụ thuộc gì, rủi ro gì**. Thiết kế chi tiết (schema,
> API contract, màn hình) sẽ nằm ở `docs/DESIGN.md` và requirement chi tiết ở `docs/REQUIREMENTS.md`
> — hai file này được viết trong Giai đoạn 0.

Quy ước đánh dấu:

- ✅ **Đã chốt** — có xác nhận, ghi rõ ai và ngày nào
- ⚠️ **Giả định** — đang dùng để lập kế hoạch, chưa ai xác nhận; ghi kèm hệ quả nếu sai
- ❓ **Câu hỏi mở** — cần người khác trả lời, ghi rõ nó chặn việc gì

Hiện tại **chưa có mục nào ✅** — mọi lựa chọn bên dưới là đề xuất, cần chốt ở cuối Giai đoạn 0.

---

## 1. Glossary

| Thuật ngữ | Nghĩa | Trong code / DB (đề xuất) |
|---|---|---|
| giao dịch | Một lần tiền vào hoặc ra, thuộc đúng một sổ | `Transaction`, bảng `transactions` |
| khoản thu / khoản chi | Giao dịch tiền vào / tiền ra | `Transaction.type = 'income' \| 'expense'` |
| danh mục | Nhóm phân loại chi tiêu: ăn uống, mua sắm, đi lại, sinh hoạt… | `Category`, bảng `categories` |
| sổ cá nhân | Nơi chứa giao dịch của riêng một người | `Ledger.kind = 'personal'` |
| quỹ chung | Sổ do nhiều người cùng quản lý (ví dụ hai vợ chồng) | `Ledger.kind = 'shared'` |
| thành viên quỹ | Một người có quyền trên quỹ chung, kèm vai trò | `LedgerMember`, bảng `ledger_members` |
| khoản đóng góp | Tiền một thành viên nộp vào quỹ chung | `Transaction.type = 'contribution'` |
| hóa đơn | Ảnh hóa đơn bán lẻ / bill siêu thị, nhà hàng | `Attachment.kind = 'receipt'` |
| bill chuyển khoản | Ảnh chụp màn hình xác nhận chuyển khoản của app ngân hàng / ví | `Attachment.kind = 'transfer_slip'` |
| ảnh sản phẩm | Ảnh món hàng không có hóa đơn, giá nhập tay | `Attachment.kind = 'product_photo'` |
| ngân sách | Hạn mức chi cho một danh mục (hoặc tổng) trong một kỳ | `Budget`, bảng `budgets` |
| chi tiêu bất thường | Giao dịch / mức chi lệch rõ so với thói quen của chính người dùng | `Anomaly` |
| bảng giá | Giá một sản phẩm tại một cửa hàng ở một thời điểm | `PriceObservation` |
| lộ trình mua sắm | Thứ tự ghé các cửa hàng để mua một danh sách hàng | `ShoppingRoute` |

---

## 2. Mục tiêu và Definition of Done

**Mục tiêu:** phát hành trên Google Play một app Android giúp người dùng ghi thu chi nhanh (kể cả
từ ảnh), xem thống kê, nhận cảnh báo, quản lý quỹ chung với người khác, và nhận gợi ý tiết kiệm từ AI.

**Definition of Done cho toàn dự án:**

1. App ở trạng thái **Production** trên Google Play, đã qua review, có Privacy Policy và form
   Data safety + Financial features declaration được duyệt.
2. Mọi tính năng trong bảng ở Mục 3 có trạng thái "Đã release" hoặc được khách hàng **đồng ý bằng
   văn bản** dời sang phiên bản sau.
3. Crash-free users ≥ 99,5% trong 14 ngày đầu sau khi release (đo bằng Firebase Crashlytics).
4. Có runbook vận hành backend (deploy, rollback, xem log, xoay API key) và hướng dẫn bàn giao.

---

## 3. Phạm vi và phân rã tính năng

Mã tính năng dùng xuyên suốt tài liệu và task tracker. Cột "Độ chắc chắn" nói ta biết làm được tới
đâu **trước khi** spike, không phải độ khó code.

| Mã | Tính năng | Phiên bản | Độ khó | Độ chắc chắn |
|---|---|---|---|---|
| F1.1 | Nhập khoản thu, khoản chi thủ công | v1.0 | Thấp | Cao |
| F1.2 | Upload hóa đơn / bill chuyển khoản → AI trích xuất giao dịch | v1.0 | Cao | **Trung bình** — phụ thuộc spike OCR |
| F1.3 | Chụp ảnh sản phẩm + nhập giá tay | v1.0 | Thấp | Cao |
| F1.4 | Tự động phân loại danh mục | v1.0 | Trung bình | Cao |
| F3.1 | Nhiều người cùng quản lý quỹ chung | v1.0 | Cao | Cao |
| F3.2 | Theo dõi khoản đóng góp, thu chi của từng thành viên | v1.0 | Trung bình | Cao |
| F3.3 | Đồng bộ giao dịch và số dư quỹ chung | v1.0 | Cao | Trung bình — conflict khi offline |
| F3.4 | Phân quyền, lịch sử giao dịch minh bạch | v1.0 | Trung bình | Cao |
| F4.1 | Biểu đồ thu chi theo ngày / tuần / tháng / năm | v1.0 | Thấp | Cao |
| F4.2 | Biểu đồ cơ cấu chi tiêu theo danh mục | v1.0 | Thấp | Cao |
| F4.3 | So sánh chi tiêu giữa các tháng | v1.0 | Thấp | Cao |
| F5.1a | Cảnh báo vượt ngân sách | v1.0 | Thấp | Cao |
| F5.2 | Thông báo trong app (push) và email | v1.0 | Trung bình | Cao |
| F2.1 | AI phân tích thói quen mua sắm | v1.1 | Trung bình | Trung bình |
| F2.2 | Đề xuất tiết kiệm, điều chỉnh ngân sách | v1.1 | Trung bình | Trung bình |
| F4.4 | AI nhận xét biểu đồ, xu hướng, phát hiện chi tiêu bất thường | v1.1 | Trung bình | Trung bình |
| F4.5 | Dự báo xu hướng chi tiêu | v1.1 | Trung bình | Trung bình |
| F5.1b | Cảnh báo giao dịch bất thường | v1.1 | Trung bình | Trung bình |
| F5.3 | Phân tích thói quen sinh hoạt | v1.1 | ? | **Thấp** — chưa rõ nghĩa, xem Q7 |
| F2.3 | So sánh giá sản phẩm giữa các cửa hàng | v1.2 | Cao | **Thấp** — phụ thuộc nguồn dữ liệu giá |
| F2.4 | Tối ưu lộ trình mua sắm (thời gian + chi phí đi lại + tiền hàng) | v1.2 | Rất cao | **Thấp** |
| F2.5 | Gợi ý mua ở một cửa hàng hay kết hợp nhiều cửa hàng | v1.2 | Cao | **Thấp** — phụ thuộc F2.3, F2.4 |

**Vì sao chia ba phiên bản:**

- **v1.0** là phần app đứng được một mình và người dùng thấy giá trị ngay ngày đầu.
- **v1.1 (AI phân tích)** cố ý release **sau** v1.0 khoảng một tháng — không phải vì khó, mà vì
  phân tích thói quen, phát hiện bất thường và dự báo **cần lịch sử giao dịch**. Ngày đầu cài app,
  người dùng chưa có dữ liệu, tính năng này chỉ hiện ra câu trả lời rỗng hoặc vô nghĩa.
- **v1.2 (so sánh giá + lộ trình)** có độ bất định cao nhất: cần dữ liệu giá mà hiện chưa có nguồn
  (xem R4). Không nên để phần này chặn ngày release của phần còn lại.

---

## 4. Quyết định kỹ thuật cần chốt ở Giai đoạn 0

Mục này chỉ ghi quyết định ở mức ảnh hưởng tới kế hoạch. Chi tiết nằm ở `docs/DESIGN.md`.

### D1. Nền tảng app — ⚠️ đề xuất: Kotlin + Jetpack Compose (native)

- **Thay vì:** Flutter, React Native, Kotlin Multiplatform.
- **Vì:** yêu cầu chỉ nói Android; native cho CameraX, ML Kit, WorkManager, widget và notification
  ít ma sát nhất.
- **Đánh đổi:** nếu sau này cần iOS phải viết lại UI. **Nếu khách hàng có kế hoạch iOS trong 12
  tháng tới thì đổi sang Flutter hoặc KMP ngay từ đầu** — xem Q2. Đây là câu hỏi phải trả lời trước
  khi viết dòng code đầu tiên.

### D2. Backend — ⚠️ đề xuất: Supabase (Postgres + Auth + Storage + Edge Functions)

- **Thay vì:** Firebase (Firestore), hoặc tự dựng backend Node/NestJS + Postgres.
- **Vì:** quỹ chung cần phân quyền theo từng sổ và lịch sử không sửa được — Postgres +
  Row Level Security diễn đạt việc này tự nhiên hơn Firestore rules; thống kê (group by tháng, danh
  mục) là truy vấn SQL thường. So với tự dựng backend thì nhanh hơn khoảng 3–4 tuần ở Giai đoạn 1.
- **Đánh đổi:** phụ thuộc vendor cho Auth và Realtime; nếu cần rời Supabase thì dữ liệu là Postgres
  chuẩn nên migrate được, nhưng phải viết lại phần Auth và Edge Functions. Push notification vẫn dùng
  FCM.

### D3. Offline-first — ⚠️ đề xuất: có

- Ghi giao dịch phải chạy được khi mất mạng (đang đứng quầy thu ngân, trong hầm gửi xe). App ghi vào
  Room trước, đồng bộ lên server sau bằng WorkManager.
- **Hệ quả lên kế hoạch:** phải thiết kế cơ chế sync và xử lý conflict ngay ở Giai đoạn 1, không đợi
  tới Giai đoạn quỹ chung.

### D4. Mô hình dữ liệu: mọi giao dịch thuộc một sổ — ⚠️ đề xuất: làm từ Giai đoạn 1

- Ngay cả khi chỉ có sổ cá nhân, schema đã có khái niệm `Ledger` và `LedgerMember`. Sổ cá nhân chỉ
  là sổ có một thành viên.
- **Vì:** nếu Giai đoạn 2 thiết kế giao dịch "thuộc về user" rồi Giai đoạn 4 mới thêm quỹ chung thì
  phải migrate toàn bộ dữ liệu và viết lại phần sync — đây là lỗi kế hoạch hay gặp nhất với loại app
  này.
- Giao dịch trong quỹ chung là **append-only**: sửa / xoá tạo bản ghi điều chỉnh mới, không ghi đè.
  Đây vừa là yêu cầu "minh bạch lịch sử" (F3.4) vừa là cách tránh conflict khi hai người sửa offline.

### D5. Tiền lưu bằng số nguyên VND — ⚠️ đề xuất

- **Thay vì:** `float` / `decimal`. **Vì:** `float` sai số khi cộng dồn. **Đánh đổi:** nếu sau này
  hỗ trợ ngoại tệ có phần lẻ phải migrate — xem Q6.

### D6. AI / OCR — ⚠️ đề xuất: LLM có vision gọi qua backend, không gọi thẳng từ app

- Ảnh hóa đơn / bill → Edge Function → LLM có vision trả về JSON có cấu trúc (số tiền, ngày, cửa
  hàng, danh sách món, người nhận). ML Kit Text Recognition on-device chỉ dùng để kiểm tra nhanh "ảnh
  có chữ không" trước khi gửi, tiết kiệm chi phí.
- **API key không bao giờ nằm trong APK** — APK bị decompile là lộ key.
- **Con số trong phân tích / dự báo do code tính, LLM chỉ diễn giải.** Phát hiện bất thường dùng
  thống kê trên lịch sử của chính người dùng; dự báo dùng mô hình chuỗi thời gian đơn giản. LLM nhận
  số liệu đã tổng hợp và viết nhận xét — không để LLM tự cộng trừ, vì nó có thể bịa số.
- Chọn nhà cung cấp và model cụ thể sau spike ở Giai đoạn 0, dựa trên độ chính xác thật trên bộ ảnh
  mẫu và chi phí / lượt.

### D7. Bản đồ & lộ trình — ❓ chưa đề xuất, chốt ở spike v1.2

- Ứng viên: Google Maps Platform, Goong, Vietmap, OSRM tự host. Khác nhau lớn về chi phí và độ phủ dữ
  liệu cửa hàng ở Việt Nam. Không cần chốt sớm vì v1.2 nằm cuối kế hoạch.

---

## 5. Các giai đoạn

⚠️ **Giả định về nhân sự** (nếu sai, toàn bộ ngày tháng phải tính lại):
1 dev Android full-time, 1 dev backend full-time, 1 designer UI/UX bán thời gian (≈50%), 1 QA bán
thời gian (≈50% từ Giai đoạn 2), 1 PM/BA là đầu mối với khách hàng.

⚠️ **Giả định ngày bắt đầu:** 2026-10-26 (thứ Hai). Đã trừ Tết Dương lịch 2027-01-01 và khoảng một
tuần nghỉ Tết Nguyên đán (mùng 1 Tết Đinh Mùi là 2027-02-06).

| Giai đoạn | Thời gian | Kết quả bàn giao |
|---|---|---|
| G0. Chuẩn bị & spike | 2026-10-26 → 2026-11-06 | REQUIREMENTS, DESIGN, wireframe, kết quả spike |
| G1. Nền tảng | 2026-11-09 → 2026-11-20 | App khung chạy được, đăng nhập, sync |
| G2. Thu chi cá nhân | 2026-11-23 → 2026-12-18 | F1.1–F1.4 |
| G3. Thống kê, ngân sách, thông báo | 2026-12-21 → 2027-01-08 | F4.1–F4.3, F5.1a, F5.2 — **M1: Internal beta** |
| G4. Quỹ chung | 2027-01-11 → 2027-02-12 | F3.1–F3.4 (gồm ~1 tuần nghỉ Tết) |
| G5. Hardening & phát hành | 2027-02-15 → 2027-03-05 | **M2: v1.0 Production** |
| G6. AI phân tích | 2027-03-08 → 2027-03-26 | F2.1, F2.2, F4.4, F4.5, F5.1b, F5.3 — **M3: v1.1** |
| G7. So sánh giá & lộ trình | 2027-03-29 → 2027-04-23 | F2.3–F2.5 — **M4: v1.2** (có điều kiện, xem G7) |

Tổng: 26 tuần lịch (đã gồm tuần nghỉ Tết), v1.0 nộp production sau 19 tuần.

### G0. Chuẩn bị & spike — 2026-10-26 → 2026-11-06

Việc cần làm:

- Trả lời các câu hỏi mở ở Mục 8, nhất là Q1–Q4. **Không bắt đầu G1 khi Q2 chưa có câu trả lời.**
- Viết `docs/REQUIREMENTS.md` (Functional Requirement + Acceptance Criteria cho từng mã ở Mục 3) và
  `docs/DESIGN.md` (schema, sync, API, quyết định D1–D6 sau khi chốt).
- Designer: user flow + wireframe cho G2–G4; danh sách danh mục mặc định.
- **Spike OCR:** gom ≥ 60 ảnh thật — ≥ 30 hóa đơn (siêu thị, cửa hàng tiện lợi, nhà hàng, hóa đơn
  nhiệt bị mờ / nhàu) và ≥ 30 bill chuyển khoản (ít nhất 6 ngân hàng / ví phổ biến). Chạy qua 2–3
  model ứng viên, đo độ chính xác từng trường và chi phí / ảnh.
- Mở tài khoản Google Play Console. **Xác định loại tài khoản** (cá nhân hay tổ chức) — xem R6.

Kết quả kiểm chứng được:

- REQUIREMENTS + DESIGN được khách hàng duyệt (ghi ngày duyệt vào tài liệu, đổi ⚠️ thành ✅).
- Báo cáo spike OCR: bảng độ chính xác theo trường × model × loại ảnh, chi phí trung bình / ảnh,
  model được chọn.

**Cổng đi tiếp:** trường **số tiền** đúng ≥ 95% và **ngày** đúng ≥ 90% trên bộ ảnh mẫu. Nếu không đạt,
F1.2 vẫn làm nhưng đổi thành "AI gợi ý điền form", màn xác nhận trở thành bắt buộc và nổi bật hơn —
báo khách hàng trước khi vào G2.

### G1. Nền tảng — 2026-11-09 → 2026-11-20

- Android: project Compose, kiến trúc module, Hilt, Room, navigation, design system cơ bản (màu,
  typography, component), dark mode.
- Backend: Supabase project (dev + prod tách riêng), schema `Ledger` / `LedgerMember` /
  `Transaction` / `Category` theo D4, RLS policy, Storage bucket cho ảnh.
- Đăng nhập (⚠️ giả định: Google Sign-In + email OTP — xem Q5).
- Khung sync offline: ghi Room → hàng đợi → đẩy lên server → kéo thay đổi về.
- CI: build + unit test + lint mỗi PR; build AAB ký sẵn cho nhánh release. Crashlytics.

Kết quả kiểm chứng được: tạo một giao dịch giả khi tắt mạng, bật mạng lại → giao dịch xuất hiện trên
server và trên máy thứ hai đăng nhập cùng tài khoản, không trùng bản ghi.

### G2. Thu chi cá nhân — 2026-11-23 → 2026-12-18

- F1.1: form nhập nhanh (số tiền, danh mục, ngày, ghi chú), danh sách giao dịch, sửa / xoá, tìm kiếm.
- F1.3: chụp ảnh sản phẩm bằng CameraX, nén ảnh trước khi upload, nhập giá tay.
- F1.2: chụp / chọn ảnh hóa đơn hoặc bill → gửi backend → **màn xác nhận** cho người dùng sửa từng
  trường trước khi lưu. Không bao giờ tự lưu giao dịch từ OCR khi chưa xác nhận. Bill chuyển khoản
  chứa số tài khoản → che số tài khoản trước khi lưu ảnh (xem R5).
- F1.4: phân loại theo luật (từ khoá, tên cửa hàng) trước, LLM chỉ khi luật không khớp; khi người
  dùng sửa danh mục, ghi nhớ để lần sau cùng cửa hàng tự đúng.

Kết quả kiểm chứng được: QA chạy bộ ảnh mẫu G0 qua app thật, từ lúc chụp tới lúc lưu ≤ 3 thao tác
với ảnh rõ; ≥ 80% giao dịch nhập tay được gợi ý đúng danh mục sau 2 tuần dùng thử nội bộ.

### G3. Thống kê, ngân sách, thông báo — 2026-12-21 → 2027-01-08

- F4.1–F4.3: biểu đồ theo ngày / tuần / tháng / năm, cơ cấu danh mục, so sánh tháng. Tính trên Room
  để chạy được offline.
- Ngân sách theo danh mục và tổng, theo tháng.
- F5.1a: cảnh báo khi chạm 80% và 100% ngân sách (⚠️ ngưỡng giả định).
- F5.2: push qua FCM; email qua dịch vụ gửi mail giao dịch. Người dùng bật / tắt từng loại thông báo.

**M1 — Internal beta (2027-01-08):** phát hành lên kênh Closed testing của Google Play cho nhóm nội
bộ + người dùng thử của khách hàng. Bắt đầu đếm 14 ngày closed test nếu là tài khoản cá nhân (R6).

### G4. Quỹ chung — 2027-01-11 → 2027-02-12

- F3.1: tạo quỹ chung, mời thành viên bằng link / mã, chấp nhận lời mời.
- F3.4: vai trò (⚠️ giả định: chủ quỹ / quản lý / thành viên / chỉ xem — xem Q8); lịch sử thay đổi
  từng giao dịch, ai sửa, lúc nào; quyền được kiểm ở server (RLS), không chỉ ẩn nút trên app.
- F3.2: khoản đóng góp của từng thành viên, tổng đóng góp / tổng chi theo người.
- F3.3: realtime khi online, sync offline theo cơ chế G1; giao dịch append-only theo D4.
- Thông báo cho thành viên khác khi có giao dịch mới trong quỹ (dùng lại F5.2).

Kết quả kiểm chứng được: test hai máy cùng sửa một giao dịch khi đều offline → sau khi online, cả hai
máy thấy cùng số dư và lịch sử ghi đủ cả hai lần sửa. Thành viên "chỉ xem" gọi thẳng API ghi → bị từ
chối.

### G5. Hardening & phát hành — 2027-02-15 → 2027-03-05

- Fix bug từ beta, đo hiệu năng (khởi động lạnh, cuộn danh sách 10.000 giao dịch).
- Bảo mật: rà RLS, khoá app bằng sinh trắc học / PIN (⚠️ giả định là cần), không log dữ liệu tài
  chính, xoá tài khoản và dữ liệu theo yêu cầu người dùng (Google Play bắt buộc).
- Privacy Policy, Data safety form, Financial features declaration, store listing.
- Runbook vận hành backend.

**M2 — v1.0 Production (2027-03-05):** nộp review production. ⚠️ Review có thể mất vài ngày tới hơn
một tuần; ngày lên store thật có thể trễ hơn ngày nộp.

### G6. AI phân tích — 2027-03-08 → 2027-03-26

- F4.4, F5.1b: phát hiện chi tiêu bất thường bằng thống kê trên lịch sử của chính người dùng; cảnh
  báo qua F5.2.
- F4.5: dự báo chi tiêu tháng tới theo danh mục; hiển thị kèm khoảng sai số, không chỉ một con số.
- F2.1, F2.2, F4.4: backend tổng hợp số liệu → LLM viết nhận xét xu hướng và gợi ý tiết kiệm / chỉnh
  ngân sách theo D6. Gợi ý chỉnh ngân sách cần người dùng bấm áp dụng, không tự đổi.
- F5.3: làm theo câu trả lời của Q7. Nếu Q7 chưa có câu trả lời tới 2027-03-08 → dời F5.3 sang v1.2.
- Đặt quota lượt gọi AI / người dùng / tháng (xem R3).

Kết quả kiểm chứng được: với bộ dữ liệu giả lập 6 tháng có cài sẵn 5 giao dịch bất thường, phát hiện
được ≥ 4 và báo nhầm ≤ 2 trên mỗi tháng dữ liệu bình thường (⚠️ ngưỡng giả định, chốt ở REQUIREMENTS).

**M3 — v1.1 (2027-03-26).**

### G7. So sánh giá & lộ trình — 2027-03-29 → 2027-04-23

**Có điều kiện:** chỉ bắt đầu khi Q3 (nguồn dữ liệu giá) có câu trả lời. Nếu không, G7 dời lại và
v1.2 chỉ gồm phần làm được.

- Tuần đầu là spike: chuẩn hoá tên sản phẩm (cùng một món nhưng mỗi hóa đơn ghi một kiểu), chọn nhà
  cung cấp bản đồ (D7), ước lượng chi phí API.
- F2.3: bảng giá lấy từ dòng hàng trên hóa đơn đã OCR ở F1.2 (của chính người dùng, và — nếu khách
  hàng chấp thuận — gộp ẩn danh từ nhiều người dùng). Hiển thị kèm ngày ghi nhận giá.
- F2.4, F2.5: với một danh sách cần mua và vị trí hiện tại, so sánh các phương án (một cửa hàng /
  kết hợp nhiều cửa hàng) theo tổng tiền hàng + chi phí đi lại + thời gian. Số cửa hàng ứng viên giới
  hạn nhỏ (⚠️ giả định ≤ 5) để bài toán tính được trong vài giây.

**M4 — v1.2 (2027-04-23).**

---

## 6. Phụ thuộc và đường găng

**Đường găng:** Q2 (có iOS không) → D1 → G1 → G2 (F1.2 phụ thuộc kết quả spike OCR) → G4 (phụ thuộc
khung sync G1) → G5 → M2. Trễ ở bất kỳ mắt xích nào đều đẩy lùi ngày ra v1.0.

Phụ thuộc vào **người khác** — thường là nguyên nhân trượt tiến độ thật:

| Phụ thuộc | Ai | Cần trước | Chặn |
|---|---|---|---|
| Trả lời Q1–Q4 | Khách hàng | 2026-11-04 | G1 |
| Duyệt REQUIREMENTS + wireframe | Khách hàng | 2026-11-06 | G1 |
| Bộ ảnh hóa đơn / bill thật cho spike | Khách hàng + team | 2026-10-30 | Spike OCR |
| Tài khoản Google Play Console, xác minh danh tính | Khách hàng (chủ sở hữu app) | 2026-11-20 | M1 |
| Tài khoản + thanh toán cho nhà cung cấp AI, email, Supabase | Khách hàng | 2026-11-20 | G2 |
| Người dùng thử cho closed testing | Khách hàng | 2027-01-08 | M1, M2 |
| Duyệt Privacy Policy (có tư vấn pháp lý) | Khách hàng | 2027-02-26 | M2 |
| Trả lời Q3 (nguồn dữ liệu giá) | Khách hàng | 2027-03-22 | G7 |

Có thể làm song song: dev backend làm G6 phần thống kê / phát hiện bất thường từ G4 nếu còn thời
gian; designer vẽ trước màn hình G6, G7 trong G4–G5.

---

## 7. Rủi ro và cách giảm thiểu

| Mã | Rủi ro | Tác động | Giảm thiểu |
|---|---|---|---|
| R1 | OCR hóa đơn tiếng Việt kém (hóa đơn nhiệt mờ, nhàu, chụp nghiêng) | F1.2 mất giá trị, người dùng bỏ app | Spike G0 với ảnh thật + cổng 95% / 90%; màn xác nhận bắt buộc; hướng dẫn khung chụp |
| R2 | Bill chuyển khoản mỗi ngân hàng một format, ngân hàng đổi giao diện | Trích sai số tiền / người nhận | Dùng LLM vision thay vì template từng ngân hàng; bộ ảnh test hồi quy theo ngân hàng, chạy lại mỗi khi đổi model |
| R3 | Chi phí AI tăng theo số người dùng | Vượt ngân sách vận hành | Luật trước, LLM sau (F1.4); quota / người dùng; tổng hợp số liệu trước khi gửi LLM; theo dõi chi phí / người dùng hằng tuần |
| R4 | Không có dữ liệu giá đủ dày để so sánh | F2.3–F2.5 không dùng được | Tách thành v1.2 có điều kiện; chỉ làm khi Q3 có câu trả lời |
| R5 | Dữ liệu tài chính + ảnh có số tài khoản là dữ liệu cá nhân nhạy cảm; gửi ảnh ra AI ở nước ngoài là chuyển dữ liệu xuyên biên giới | Rủi ro pháp lý theo Luật Bảo vệ dữ liệu cá nhân và văn bản hướng dẫn | Xin đồng ý rõ ràng trước lần dùng AI đầu tiên; che số tài khoản; mã hoá khi lưu; **cần tư vấn pháp lý trước M2** |
| R6 | Tài khoản Google Play **cá nhân** mới phải closed test với tối thiểu 12 tester trong 14 ngày liên tục trước khi được lên production | Trễ M2 ít nhất 2 tuần | Dùng tài khoản tổ chức nếu được; nếu là cá nhân thì bắt đầu closed test từ M1 (2027-01-08). ⚠️ Kiểm tra lại chính sách hiện hành của Google Play ở G0 |
| R7 | Conflict dữ liệu quỹ chung khi nhiều người sửa offline | Sai số dư, mất niềm tin | Append-only (D4); test hai máy offline ở G4 |
| R8 | Phạm vi "AI" mơ hồ, khách hàng kỳ vọng khác cái làm ra | Làm lại, tranh cãi nghiệm thu | Acceptance Criteria cụ thể trong REQUIREMENTS; demo sớm từng phần ở mỗi mốc |
| R9 | Tối ưu lộ trình là bài toán tổ hợp; chi phí Directions / Distance Matrix API cao | Chậm, tốn tiền | Giới hạn số cửa hàng ứng viên; cache khoảng cách; chọn nhà cung cấp bản đồ sau khi đo chi phí (D7) |

**Điều kiện dừng / rollback:**

- Spike OCR không đạt cổng ở G0 → không dừng dự án, nhưng đổi F1.2 sang "AI gợi ý điền form" và báo
  khách hàng trước khi vào G2.
- Crash-free < 99% trong closed test → không nộp production.
- Sau release: mỗi bản dùng staged rollout của Google Play (bắt đầu 10–20% người dùng); crash tăng
  đột biến → dừng rollout. Thay đổi schema backend phải tương thích ngược ít nhất một phiên bản app,
  vì người dùng không cập nhật app cùng lúc.

---

## 8. Câu hỏi mở

| Mã | Câu hỏi | Ai trả lời | Chặn việc gì |
|---|---|---|---|
| Q1 | Ngân sách, deadline cứng (nếu có), quy mô team thật? Mục 5 đang giả định 2 dev full-time | Khách hàng | Toàn bộ lịch ở Mục 5 |
| Q2 | Có kế hoạch làm iOS trong 12 tháng tới không? | Khách hàng | D1 — chọn native hay cross-platform, phải chốt trước G1 |
| Q3 | Dữ liệu giá để so sánh lấy từ đâu: chỉ hóa đơn của người dùng, gộp ẩn danh từ nhiều người, hay có đối tác / nguồn dữ liệu bên ngoài? | Khách hàng | G7, F2.3–F2.5 |
| Q4 | App miễn phí hay có gói trả phí? Có giới hạn lượt dùng AI không? | Khách hàng | R3, thiết kế quota, có cần tích hợp thanh toán (Google Play Billing) không |
| Q5 | Đăng nhập bằng gì: Google, số điện thoại (OTP SMS tốn phí), email? | Khách hàng | G1 |
| Q6 | Chỉ VND, hay cần nhiều loại tiền tệ? | Khách hàng | D5, schema |
| Q7 | "Phân tích thói quen sinh hoạt dựa trên lịch sử giao dịch" cụ thể là người dùng thấy gì? Khác gì "phân tích thói quen mua sắm" (F2.1)? | Khách hàng | F5.3 — hiện không viết được Acceptance Criteria |
| Q8 | Quỹ chung: tối đa bao nhiêu thành viên? Có những vai trò nào, mỗi vai trò được làm gì? Một người được ở nhiều quỹ không? Có khoản đóng góp định kỳ bắt buộc không? | Khách hàng | G4 |
| Q9 | Có muốn tự động ghi giao dịch từ thông báo biến động số dư của app ngân hàng không? Rất tiện cho người dùng nhưng Google Play hạn chế quyền đọc SMS / thông báo — cần đánh giá chính sách trước khi hứa | Khách hàng → team đánh giá | Có thể thêm phạm vi lớn; chưa nằm trong kế hoạch |
| Q10 | Email gửi những gì: chỉ cảnh báo, hay cả báo cáo tuần / tháng? | Khách hàng | F5.2 |
| Q11 | Có cần xuất dữ liệu (Excel / CSV) và sao lưu / khôi phục không? | Khách hàng | Chưa nằm trong kế hoạch |
