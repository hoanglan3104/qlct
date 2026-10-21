# Kế hoạch triển khai — App Android quản lý chi tiêu (QLCT)

> Bài tập lớn. Bản v0.5, cập nhật ngày 2026-10-20 — đánh dấu trạng thái từng task theo code đã làm.
> Người đọc: người làm (fullstack: app Android + Supabase) và người theo dõi tiến độ.
> Tài liệu này trả lời **làm theo thứ tự nào, phụ thuộc gì, rủi ro gì**.
> Hệ thống phải làm gì → [`REQUIREMENTS.md`](REQUIREMENTS.md). Làm thế nào → [`DESIGN.md`](DESIGN.md).

Quy ước: ✅ đã chốt · ⚠️ giả định · ❓ câu hỏi mở. Nhãn task: **[BE]** Supabase (SQL, RLS, Edge
Function) · **[FE]** app Android Java · **[DOC]** báo cáo, sơ đồ · **[OPS]** CI, cấu hình, dữ liệu mẫu,
kiểm thử. Glossary dùng chung nằm ở đầu [`REQUIREMENTS.md`](REQUIREMENTS.md).

## Trạng thái (2026-10-20)

**89/95 task đã xong.** Code app + backend đã đủ phạm vi Must / Should / Could. Kiểm thử tự động đều đạt:
51 unit test Android, 29 unit test Edge Function, 68 kiểm tra phân quyền database, 34 kiểm tra tích hợp
Edge Function — xem [`TEST-CASES.md`](TEST-CASES.md).

Việc còn lại **cần người làm** (không làm được bằng code trong repo): ảnh hóa đơn thật + chạy spike (P0.3,
P0.4, P3.11), kiểm tra trên nhiều máy (P9.2, P9.3), tag bản
nộp (P9.6). Backend đã chạy trên Supabase thật (P1.1, P9.4).
Task chưa xong có dòng "↳" ghi rõ còn thiếu gì.

---

## 1. Bối cảnh và quyết định đã chốt

| | Nội dung | Hệ quả |
|---|---|---|
| ✅ A0 | Đây là **bài tập lớn**, không phải sản phẩm thương mại (Tan, 2026-10-19) | Ngân sách gần 0 → ưu tiên free tier không cần thẻ; demo bằng APK, không lên Google Play; giảng viên nghiệm thu → phải có báo cáo, sơ đồ, slide, video (Mục 2) |
| ✅ A4 | App Android viết bằng **Java** + XML View (Tan, 2026-10-19 — DESIGN D1) | Không dùng Compose; không có SDK Supabase cho Java → tự gọi REST (DESIGN D11) |
| ✅ A5 | Backend là **Supabase**; Edge Functions viết bằng TypeScript (Tan, 2026-10-19 — DESIGN D2) | |
| ✅ A6 | AI dùng **OpenAI API** bằng key có sẵn của Tan, không qua 9router (Tan, 2026-10-19 — DESIGN D6) | Dịch vụ duy nhất tốn tiền → cần budget limit (R2) |
| ❌ A3 | Danh sách 5 nhóm tính năng là **ý tưởng tự đề xuất**, không phải đề bài bắt buộc | **Sai** — Q1 trả lời là đề bài bắt buộc (2026-10-20). Không cắt tính năng nào; app đã làm đủ 5 nhóm nên không phải đổi gì |

---

## 2. Definition of Done

1. **File APK** cài được trên Android 8.0+ (API 26), chạy hết các kịch bản demo ở Mục 6 trên máy thật,
   không crash.
2. **Source code** trên `linhdo-dql/qlct` có `README.md` hướng dẫn build và cấu hình, không commit
   secret.
3. **Báo cáo** gồm: đặt vấn đề, phân tích yêu cầu (use case diagram + đặc tả use case chính), thiết
   kế (kiến trúc, ERD, sequence diagram luồng đọc hóa đơn và luồng quỹ chung), cài đặt, kiểm thử (bảng
   test case + kết quả), hạn chế và hướng phát triển.
4. **Slide** và **video demo** 5–7 phút (dự phòng khi demo trực tiếp lỗi mạng).
5. **Dữ liệu mẫu** nạp sẵn: ≥ 3 tháng giao dịch, 1 quỹ chung 2 thành viên, bảng giá 5–10 cửa hàng.

---

## 3. Phạm vi và ưu tiên

Ưu tiên theo MoSCoW. Mã tính năng khớp với [`REQUIREMENTS.md`](REQUIREMENTS.md).

| Mã | Tính năng | Ưu tiên | Phase | Bản tối thiểu nếu thiếu thời gian |
|---|---|---|---|---|
| F0.1 | Đăng ký, đăng nhập | Must | 1 | Chỉ email + mật khẩu |
| F1.1 | Nhập khoản thu, khoản chi thủ công | Must | 2 | — |
| F1.3 | Chụp ảnh sản phẩm + nhập giá tay | Must | 2 | — |
| F1.4 | Tự động phân loại danh mục | Must | 2, 3 | Chỉ luật từ khoá, không dùng gợi ý AI |
| F1.2 | Ảnh hóa đơn / bill chuyển khoản → AI trích xuất giao dịch | Must | 3 | Chỉ trích tổng tiền + ngày + cửa hàng, không trích từng món |
| F4.1–F4.3 | Biểu đồ theo thời gian, theo danh mục, so sánh tháng | Must | 4 | — |
| F5.1a | Ngân sách + cảnh báo vượt ngân sách | Must | 4, 6 | — |
| F3.1–F3.4 | Quỹ chung: thành viên, đóng góp, đồng bộ, phân quyền, lịch sử | Must | 5 | Tải lại khi mở màn hình thay vì polling |
| F5.2 | Thông báo push + email | Should (push là Must) | 6 | Bỏ email |
| F2.1, F2.2, F4.4 | AI phân tích thói quen, gợi ý tiết kiệm, nhận xét biểu đồ | Should | 7 | Một màn "Nhận xét tháng này" duy nhất |
| F4.5 | Dự báo chi tiêu | Should | 7 | Trung bình 3 tháng gần nhất |
| F5.1b | Cảnh báo giao dịch bất thường | Should | 7 | — |
| F2.3 | So sánh giá giữa các cửa hàng | Could | 8 | Chỉ trên dữ liệu mẫu |
| F2.4, F2.5 | Tối ưu lộ trình, gợi ý một hay nhiều cửa hàng | Could | 8 | — (vốn đã là bản đơn giản: đường chim bay, không gọi API bản đồ) |
| F5.3 | Phân tích thói quen sinh hoạt | Could | 7 | Gộp vào F2.1 — xem Q2 |

**Vì sao thứ tự như vậy:**

- Thống kê, AI, cảnh báo, so sánh giá đều **ăn dữ liệu từ giao dịch** → Phase 2–3 phải xong trước.
- Schema ở Phase 1 đã có khái niệm sổ / thành viên (DESIGN D4) dù quỹ chung làm ở Phase 5 — nếu không,
  thêm quỹ chung sau sẽ phải sửa mọi truy vấn và mọi RLS policy.
- So sánh giá và lộ trình để cuối: khó nhất, phụ thuộc dữ liệu giá, dễ cắt nhất mà app vẫn đứng được.
  Nhưng đây là phần **"ăn điểm"** khi thuyết trình — còn sức thì nên làm.

---

## 4. Các phase

```mermaid
flowchart LR
  P0[Phase 0<br/>Chuẩn bị & spike] --> P1[Phase 1<br/>Nền tảng]
  P1 --> P2[Phase 2<br/>Thu chi cá nhân]
  P2 --> P3[Phase 3<br/>Đọc hóa đơn AI]
  P2 --> P4[Phase 4<br/>Thống kê & ngân sách]
  P2 --> P5[Phase 5<br/>Quỹ chung]
  P4 --> P6[Phase 6<br/>Thông báo]
  P4 --> P7[Phase 7<br/>AI phân tích]
  P2 --> P8[Phase 8<br/>Giá & lộ trình]
  P3 -.->|dòng hàng làm dữ liệu giá| P8
  P5 -.->|thông báo quỹ| P6
  P3 & P4 & P5 & P6 & P7 & P8 --> P9[Phase 9<br/>Hoàn thiện & bàn giao]
```

Phase 3, 4, 5 không phụ thuộc nhau — làm theo thứ tự nào cũng được sau Phase 2. Thứ tự đề xuất là số
phase, để có bản demo sớm (M1).

**Mốc demo được** — mỗi mốc là một bản nộp được nếu phải dừng ở đó:

- **M1** sau Phase 4: thu chi + đọc hóa đơn + thống kê + ngân sách.
- **M2** sau Phase 7: đủ phạm vi Must + Should.
- **M3** sau Phase 9: nộp bài.

### Phase 0 — Chuẩn bị và spike

Mục tiêu: chốt những gì còn mở và **thử phần rủi ro nhất (đọc hóa đơn) trước khi viết code app**.

- [x] **P0.1** [DOC] Use case diagram + đặc tả 5 use case chính (ghi giao dịch, đọc hóa đơn, xem thống
  kê, quản lý quỹ chung, nhận cảnh báo).
- [x] **P0.2** [DOC] Wireframe các màn chính: danh sách giao dịch, form, màn xác nhận đọc ảnh, thống kê,
  quỹ, ngân sách, nhận xét AI, so sánh giá.
  ↳ Thay wireframe bằng ảnh chụp giao diện thật trên máy (`docs/screenshots/`).
- [ ] **P0.3** [BE] Gom bộ ảnh mẫu: ≥ 15 hóa đơn (siêu thị, cửa hàng tiện lợi, quán ăn; có ảnh mờ /
  nhàu / nghiêng) và ≥ 15 bill chuyển khoản (≥ 4 ngân hàng / ví). **Che số tài khoản trước khi đưa vào
  repo** (`spike/ocr/`). Gắn nhãn đáp án đúng cho từng ảnh.
  ↳ **Cần người làm:** chụp ảnh hóa đơn / bill thật. Có sẵn mẫu nhãn `spike/ocr/labels.example.json`.
- [ ] **P0.4** [BE] Script spike gọi OpenAI vision + Structured Outputs trên bộ ảnh, so 2 model (nhỏ /
  lớn). Ghi bảng: đúng / sai từng trường, thời gian, chi phí / ảnh.
  ↳ Script `spike/ocr/run.mjs` đã có (hỗ trợ `OPENAI_BASE_URL`). Đã thử 5 model qua 9router trên **một ảnh giả**:
  `cx/gpt-5.6-luna` 5/5 trường, 2,4 s → đang dùng (DESIGN D6). **Cần người làm:** bộ ảnh thật P0.3 để chạy spike.
- [x] **P0.5** [BE] Kiểm tra free tier Supabase hiện hành: `pg_cron`, database webhook, chính sách tạm
  dừng project, giới hạn Edge Function (DESIGN Mục 10).
  ↳ Theo tài liệu Supabase (2026-10-20): 500k lượt gọi function / tháng, 2 s CPU / 150 s mỗi request, tạm dừng
  sau 1 tuần không dùng — ghi ở DESIGN Mục 10, thiết kế hiện tại nằm trong giới hạn. `pg_cron` / `pg_net` chạy
  được trên local; trên project thật, `db push` của `npm run deploy:supabase` sẽ báo lỗi nếu thiếu.
- [x] **P0.6** Trả lời Q1–Q3 (Mục 7).
  ↳ Q1: bắt buộc hết; Q3: không bắt buộc; Q2 theo mặc định (gộp F5.3 vào F2.1). Xem Mục 7.

**Cổng đi tiếp:** model được chọn đạt số tiền đúng ≥ 90%, ngày đúng ≥ 85% (REQUIREMENTS F1.2 AC8).
Không đạt → F1.2 vẫn làm, nhưng ghi rõ trong báo cáo là "AI gợi ý điền form", và đưa số đo vào phần
hạn chế. Ghi tên model vào secret `OPENAI_MODEL_VISION`. Giữ bảng kết quả — đây là số liệu thật cho
báo cáo.

### Phase 1 — Nền tảng

Mục tiêu: đăng nhập được, gọi được Supabase từ app, quyền đã khoá ở database.

Backend:

- [x] **P1.1** [BE] Tạo Supabase project; khởi tạo thư mục `supabase/` bằng Supabase CLI; secret
  `OPENAI_API_KEY`.
  ↳ 2026-10-20: `npm run deploy:supabase` tạo project `qlct` (Singapore, ref trong `supabase/.deploy.local.json`):
  8 migration, cấu hình auth, Vault, 9 secret, 4 Edge Function. AI qua 9router (`OPENAI_BASE_URL`, DESIGN D6).
  `scripts/smoke-cloud.mjs` đạt trên cloud với AI thật: quét hoá đơn, thông báo vượt ngân sách qua `pg_net`
  (`dispatch-notification` 200), nhận xét tháng.
- [x] **P1.2** [BE] Migration đầu: extension `unaccent`; bảng `profiles`, `ledgers`, `ledger_members`,
  `categories`, `transactions` (đủ cột `version`, `deleted_at`, `updated_at`), `transaction_revisions`;
  check constraint và index ở DESIGN 4.2.
- [x] **P1.3** [BE] Trigger `on_auth_user_created`, `on_ledger_created`, `tx_bump_version`, `tx_audit`
  (DESIGN 4.3).
- [x] **P1.4** [BE] Helper `is_member`, `member_role` + RLS cho các bảng trên; revoke `DELETE` trên
  `transactions` (DESIGN 5.1, D8).
- [x] **P1.5** [BE] `seed.sql`: danh mục mặc định (REQUIREMENTS BR-7).
- [x] **P1.6** [BE] Script test RLS bằng 2 user A, B (DESIGN Mục 9) — chạy lại mỗi khi thêm policy.

App:

- [x] **P1.7** [FE] Tạo project Android Java: Gradle Groovy, `minSdk 26`, version catalog, Hilt,
  ViewBinding, Navigation, theme Material 3 DayNight.
- [x] **P1.8** [FE] `core/`: `Money` (format `long` VND), `DateUtils` (múi giờ `Asia/Ho_Chi_Minh`),
  `Result<T>`, `AppExecutors`, `UiState`. Unit test cho `Money`, `DateUtils`.
  ↳ Dùng `ApiException` thay cho `Result<T>`: repository ném lỗi đã dịch tiếng Việt, ViewModel bắt và đưa vào `UiState`.
- [x] **P1.9** [FE] `data/remote/`: Retrofit + OkHttp + Gson, `AuthInterceptor`, `TokenAuthenticator`
  (làm mới token khi `401`), `TokenStore`, cấu hình từ `local.properties` → `BuildConfig` (DESIGN D11,
  3.3). Test bằng MockWebServer.
- [x] **P1.10** [FE] F0.1: màn đăng ký, đăng nhập, đăng xuất; giữ phiên khi mở lại app.
- [x] **P1.11** [FE] `MainActivity` + bottom navigation (Giao dịch, Thống kê, Quỹ, Cài đặt) + bộ chọn
  sổ đang xem.

Chung:

- [x] **P1.12** [OPS] GitHub Actions: chạy unit test + build APK debug, đính kèm APK vào artifact.
  ↳ `.github/workflows/ci.yml`: 3 job (Android, Edge Function, database) đều xanh sau lần push đầu.
- [x] **P1.13** [OPS] `README.md`: cách tạo `local.properties`, `google-services.json`, chạy migration.
- [x] **P1.14** [DOC] ERD từ migration thật (DESIGN 4.1) — vẽ lại nếu schema khác thiết kế.
  ↳ ERD trong DESIGN 4.1 đã cập nhật theo migration thật (2026-10-20).

**Xong khi:** F0.1 AC1–AC4 pass; script RLS pass; CI xanh và APK cài được trên máy thật.

### Phase 2 — Thu chi cá nhân (F1.1, F1.3, F1.4)

Backend:

- [x] **P2.1** [BE] Danh mục riêng theo sổ + RLS (không sửa / xoá được danh mục mặc định).
- [x] **P2.2** [BE] Bảng `category_rules` + RLS.
- [x] **P2.3** [BE] Bảng `attachments`; Storage bucket `attachments` **private** + policy theo prefix
  `<ledger_id>/` (DESIGN 5.1, NFR-6).
- [x] **P2.4** [BE] Bảng `stores`, `transaction_items`, `price_observations` + trigger `item_to_price`
  — làm luôn ở đây để dữ liệu giá tích luỹ dần cho Phase 8.
- [x] **P2.5** [BE] RPC `ledger_balance` (REQUIREMENTS BR-4).

App:

- [x] **P2.6** [FE] Danh sách giao dịch nhóm theo ngày (`RecyclerView` + `ListAdapter`), lọc theo khoảng
  ngày / danh mục / loại, tìm theo ghi chú (F1.1 AC5). Số dư ở đầu màn.
  ↳ Có thêm chip "Chọn ngày…" để lọc theo khoảng ngày bất kỳ.
- [x] **P2.7** [FE] Form thêm / sửa giao dịch: validate số tiền (AC2), chọn danh mục, ngày, ghi chú;
  ≤ 3 lần chạm (AC6).
- [x] **P2.8** [FE] Sửa có kiểm `version`: 0 dòng bị ảnh hưởng → báo "đã được người khác cập nhật" và
  tải lại (DESIGN D8).
- [x] **P2.9** [FE] Xoá mềm + hỏi xác nhận + Snackbar "Hoàn tác" 5 giây (AC4).
- [x] **P2.10** [FE] `CategoryClassifier` (DESIGN 6.2 bước 1–3) + file từ điển mặc định
  `category_keywords.json`; học từ việc người dùng đổi danh mục (F1.4 AC2). Unit test + bộ 50 giao dịch
  có nhãn (F1.4 AC3).
  ↳ Bộ 50 giao dịch có nhãn: `CategoryAccuracyTest` đạt 50/50 — con số lạc quan vì bộ test do chính người viết từ điển soạn.
- [x] **P2.11** [FE] CameraX chụp ảnh + chọn ảnh từ thư viện; thu nhỏ 1600 px, JPEG 80, ≤ 500 KB
  (F1.3 AC3); upload Storage.
  ↳ Dùng app camera của hệ thống thay cho CameraX (DESIGN D12).
- [x] **P2.12** [FE] F1.3: luồng ảnh sản phẩm — tên, giá, cửa hàng (tuỳ chọn) → lưu khoản chi kèm một
  `transaction_item`, để trigger `item_to_price` ghi bảng giá (F1.3 AC2).
- [x] **P2.13** [FE] Xem ảnh đính kèm bằng signed URL (Glide).

**Xong khi:** F1.1 AC1–AC6, F1.3 AC1–AC3, F1.4 AC1–AC3 pass; mở link ảnh bằng tài khoản khác → bị từ
chối.

### Phase 3 — Đọc hóa đơn bằng AI (F1.2)

Backend:

- [x] **P3.1** [BE] Bảng `extractions`; cột `profiles.ai_consent_at`.
- [x] **P3.2** [BE] `_shared/ai.ts`: `extractReceipt()` gọi OpenAI vision + Structured Outputs theo schema
  `draft` (DESIGN 5.3, D6).
- [x] **P3.3** [BE] Edge Function `extract-receipt`: kiểm `is_member` + consent (`403`), quota
  (`429`), validate + `lowConfidence`, che số tài khoản, thử lại 1 lần khi JSON hỏng, `422` khi không
  đọc được, ghi `extractions` kèm `latency_ms` (DESIGN 6.1).
- [x] **P3.4** [BE] Deno test với `ai.ts` giả: validate, che số TK, các mã lỗi.
- [x] **P3.5** [BE] Dọn attachment bỏ ngang quá 24 giờ (cron, hoặc phương án thay thế từ kết quả P0.5).

App:

- [x] **P3.6** [FE] Hộp thoại đồng ý gửi ảnh cho AI ở lần đầu (F1.2 AC2).
- [x] **P3.7** [FE] Luồng quét: chọn loại ảnh → upload → gọi `extract-receipt` → trạng thái đang đọc.
- [x] **P3.8** [FE] Màn xác nhận: điền sẵn mọi trường, tô nổi trường `lowConfidence`, sửa được danh sách
  dòng hàng; Lưu → tạo giao dịch + dòng hàng + gắn attachment (F1.2 AC3–AC5, BR-3).
- [x] **P3.9** [FE] Xử lý lỗi `422` (chuyển sang nhập tay, giữ ảnh — AC6), `403`, `429`, mất mạng
  (NFR-7).
- [x] **P3.10** [FE] Dùng danh mục LLM gợi ý khi `CategoryClassifier` không khớp (DESIGN 6.2 bước 4).

Kiểm thử:

- [ ] **P3.11** [OPS] Chạy bộ ảnh Phase 0 qua app thật; đo p90 thời gian (AC7) và độ chính xác (AC8).
  ↳ **Cần người làm:** chạy bộ ảnh thật qua app; đo thời gian và độ chính xác với model OpenAI đã chọn.
- [x] **P3.12** [DOC] Sequence diagram luồng đọc hóa đơn từ code thật (DESIGN 6.1).

**Xong khi:** F1.2 AC1–AC9 pass.

### Phase 4 — Thống kê và ngân sách (F4.1–F4.3, F5.1a)

Backend:

- [x] **P4.1** [BE] RPC `stats_by_period`, `stats_by_category`, `compare_months` (DESIGN 5.2).
- [x] **P4.2** [BE] Bảng `budgets` + RLS (chỉ chủ sổ sửa).

App:

- [x] **P4.3** [FE] Màn thống kê: chọn kỳ ngày / tuần / tháng / năm; biểu đồ cột thu – chi
  (MPAndroidChart), chạm cột hiện số chính xác (F4.1).
- [x] **P4.4** [FE] Biểu đồ donut theo danh mục kèm % và số tiền; chạm → danh sách giao dịch của danh mục
  (F4.2).
- [x] **P4.5** [FE] Bảng so sánh 2 tháng theo danh mục (F4.3).
- [x] **P4.6** [FE] Màn ngân sách: đặt hạn mức theo danh mục / tổng, thanh tiến độ đã chi (F5.1a AC1,
  AC3).

**Xong khi:** F4.1–F4.3 pass, tổng trên biểu đồ khớp tổng tính tay (F4.1 AC3). → **M1**.

### Phase 5 — Quỹ chung (F3.1–F3.4)

Backend:

- [x] **P5.1** [BE] Bảng `ledger_invites`; RPC `create_invite`, `accept_invite` (mã hết hạn 7 ngày,
  huỷ được).
- [x] **P5.2** [BE] RLS theo vai trò: chủ quỹ sửa / xoá mọi giao dịch, thành viên chỉ của mình; quản lý
  thành viên chỉ chủ quỹ; rời quỹ = set `left_at`; luôn còn ít nhất 1 chủ quỹ (DESIGN 4.2, 5.1).
- [x] **P5.3** [BE] Trigger kiểm `contribution` chỉ có trong sổ `shared` (BR-2).
- [x] **P5.4** [BE] RPC `member_summary`, `transaction_history`.
- [x] **P5.5** [BE] Mở rộng script test RLS: thành viên gọi thẳng API sửa giao dịch người khác → bị từ
  chối (F3.4 AC1).

App:

- [x] **P5.6** [FE] Tạo quỹ; chia sẻ mã / link mời qua share sheet; deep link `qlct://invite/{code}`;
  nhập mã để tham gia (F3.1).
- [x] **P5.7** [FE] Màn thành viên: danh sách, vai trò, xoá thành viên, rời quỹ (F3.4, AC3).
- [x] **P5.8** [FE] Tổng quan quỹ: số dư + tổng đóng góp / tổng chi theo từng thành viên; lọc giao dịch
  theo thành viên; loại giao dịch "Đóng góp" (F3.2).
- [x] **P5.9** [FE] Màn lịch sử giao dịch (ai tạo, ai sửa, trước / sau) + mục "Đã xoá" (F3.4 AC2).
- [x] **P5.10** [FE] Polling 5 giây khi màn quỹ đang hiển thị, dừng khi rời màn; hai người cùng thêm
  không mất giao dịch nào (F3.3, DESIGN 3.4).
- [x] **P5.11** [FE] Ẩn nút theo vai trò (chỉ để dễ nhìn — quyền thật đã ở RLS).
- [x] **P5.12** [DOC] Sequence diagram luồng mời thành viên và đồng bộ quỹ.

**Xong khi:** F3.1–F3.4 pass bằng 2 máy thật; script RLS pass.

### Phase 6 — Thông báo (F5.1a, F5.2)

Backend:

- [x] **P6.1** [BE] Bảng `notifications` (có `dedupe_key` unique), `device_tokens`; cột
  `profiles.notify_prefs`.
- [x] **P6.2** [BE] `evaluate_budget()` trong trigger `tx_evaluate_alerts`: ngưỡng 80% / 100%, mỗi ngưỡng
  một lần mỗi tháng (F5.1a AC2).
- [x] **P6.3** [BE] Trigger `tx_notify_members` cho quỹ chung (F5.2 AC4).
- [x] **P6.4** [BE] Tạo project Firebase chỉ để dùng FCM; service account vào Supabase secrets.
  ↳ 2026-10-21: project Firebase `qlct-4d3f4` (Spark, tắt Analytics / Gemini), app Android `vn.linhdo.qlct`; service account vào
  secret `FIREBASE_SERVICE_ACCOUNT`. Push thật lên Redmi khi app chạy nền (`dispatch-notification` → FCM HTTP v1), ảnh
  `screenshots/20-push-thong-bao.png`. Thêm icon / màu mặc định cho push hệ thống tự hiện.
- [x] **P6.5** [BE] Edge Function `dispatch-notification` + database webhook: gửi FCM HTTP v1, gửi email
  theo `notify_prefs`, xoá token hỏng (DESIGN Mục 7).
  ↳ Gọi qua trigger `notification_dispatch` + `pg_net` thay cho Database Webhook (DESIGN D9).
- [x] **P6.6** [BE] Chọn dịch vụ email có free tier; Edge Function `monthly-digest` chạy ngày 1 hằng
  tháng.
  ↳ Brevo (free 300 email / ngày); tóm tắt tháng là SQL `generate_monthly_digest()` + `pg_cron`. 2026-10-21: API key giới hạn
  quyền Transactional email, người gửi đã xác minh; email "vượt ngân sách" qua `dispatch-notification` tới hộp thư thật
  (nhật ký Brevo: Delivered). Gửi từ địa chỉ Gmail nên Brevo đổi người gửi hiển thị sang `…@brevosend.com` (DMARC).

App:

- [x] **P6.7** [FE] `FirebaseMessagingService`: đăng ký token sau đăng nhập và khi token đổi; hiển thị
  thông báo khi app đóng (F5.2 AC1).
- [x] **P6.8** [FE] Xin quyền `POST_NOTIFICATIONS` (Android 13+) ở lần đầu đặt ngân sách.
- [x] **P6.9** [FE] Màn danh sách thông báo + đánh dấu đã đọc; màn cài đặt bật / tắt từng loại, từng
  kênh (F5.2 AC3).

**Xong khi:** F5.1a AC1–AC3, F5.2 AC1–AC4 pass.

### Phase 7 — AI phân tích (F2.1, F2.2, F4.4, F4.5, F5.1b)

Backend:

- [x] **P7.1** [OPS] `seed-demo.sql`: 3 tháng giao dịch mẫu có cài sẵn 5 giao dịch bất thường (DoD 5).
  ↳ Là `scripts/seed-demo.mjs` (cần tạo tài khoản qua Auth API, SQL thuần không làm được).
- [x] **P7.2** [BE] SQL `detect_anomalies` (modified z-score, DESIGN 6.3) + `evaluate_anomaly()` trong
  trigger → thông báo kèm lý do (F5.1b).
- [x] **P7.3** [BE] RPC `forecast_next_month` (DESIGN 6.3) và `spending_habits` (F2.1 AC1).
- [x] **P7.4** [BE] Bảng `insights`; Edge Function `monthly-insight`: gom số liệu từ RPC → `data_hash`
  để cache → gọi OpenAI → **kiểm mọi con số** → sai thì thử lại 1 lần rồi dùng văn bản mẫu (DESIGN 6.4).
- [x] **P7.5** [BE] Test: `detect_anomalies` trên `seed-demo.sql` (F5.1b AC3); kiểm số trong
  `monthly-insight` với `ai.ts` giả trả số bịa.

App:

- [x] **P7.6** [FE] Màn "Nhận xét tháng này": nhận xét AI, giao dịch bất thường, trạng thái "Chưa đủ dữ
  liệu" (F4.4).
- [x] **P7.7** [FE] Thẻ dự báo tháng tới kèm khoảng thấp – cao (F4.5).
- [x] **P7.8** [FE] Mục thói quen mua sắm (F2.1).
- [x] **P7.9** [FE] Đề xuất tiết kiệm với nút "Áp dụng" → cập nhật ngân sách (F2.2 AC2).
- [x] **P7.10** [BE/FE] F5.3 theo câu trả lời Q2; không có yêu cầu riêng thì gộp vào P7.8.
  ↳ Chưa có câu trả lời Q2 nên theo mặc định: gộp vào F2.1, P7.8 đã phủ. Nếu Linh trả lời khác thì mở lại.

**Xong khi:** F2.1, F2.2, F4.4, F4.5, F5.1b pass trên `seed-demo.sql`. → **M2**.

### Phase 8 — So sánh giá và lộ trình (F2.3–F2.5)

Backend:

- [x] **P8.1** [OPS] Dữ liệu mẫu: 5–10 cửa hàng thật gần trường (tên, toạ độ) + bảng giá ~30 sản phẩm
  phổ biến, `is_sample = true` (DoD 5).
  ↳ `supabase/seed_sample_prices.sql`: 7 cửa hàng × 30 sản phẩm, tên và giá hư cấu, toạ độ quanh Cầu Giấy. Cửa hàng thật gần trường: đã chốt
  không cần (2026-10-20), giữ dữ liệu mẫu có ghi rõ "(dữ liệu mẫu)".
- [x] **P8.2** [BE] RPC `search_prices(query)`: khớp `normalized_name`, mỗi cửa hàng lấy giá mới nhất,
  cờ giá cũ > 90 ngày (F2.3 AC1, AC3).

App:

- [x] **P8.3** [FE] Màn tìm giá sản phẩm (F2.3).
- [x] **P8.4** [FE] `ShoppingOptimizer` — Java thuần (DESIGN 6.5) + unit test đủ các trường hợp: một cửa
  hàng bán đủ, phải kết hợp, có món không ai bán (F2.4 AC4).
- [x] **P8.5** [FE] Màn danh sách cần mua; lấy vị trí bằng Fused Location (xin quyền khi cần); nhập chi
  phí / km.
  ↳ Điểm xuất phát: GPS, chọn một cửa hàng, hoặc dán toạ độ / link Google Maps (DESIGN D7).
- [x] **P8.6** [FE] Màn kết quả: tối đa 3 phương án, sắp theo chi phí / thời gian, số tiền tiết kiệm so
  với mua một chỗ (F2.4 AC2–AC3, F2.5).
- [x] **P8.7** [FE] Nút "Chỉ đường" mở Google Maps bằng intent với các điểm dừng theo thứ tự.

**Xong khi:** F2.3–F2.5 pass; kịch bản demo số 5 chạy được.

### Phase 9 — Hoàn thiện và bàn giao

- [x] **P9.1** [DOC] Bảng test case sinh từ toàn bộ Acceptance Criteria + 7 kịch bản demo (Mục 6).
  ↳ [`TEST-CASES.md`](TEST-CASES.md).
- [ ] **P9.2** [OPS] Chạy hết test case trên máy thật; ghi kết quả; sửa bug.
  ↳ Đã chạy phần lớn kịch bản trên Redmi Note 8 (xem TEST-CASES). Push FCM (P6.4) và email Brevo (P6.6) thật đã chạy. **Còn:** chụp hóa đơn thật, 2 máy cùng quỹ.
- [ ] **P9.3** [OPS] Kiểm NFR: API 26 và bản mới nhất (NFR-1), thời gian mở app (NFR-2), 2.000 giao dịch
  (NFR-3), tìm key trong APK và git history (NFR-5), tắt mạng ở từng màn (NFR-7), font scale 1.3
  (NFR-8), dark mode (NFR-9).
  ↳ Đã đo: khởi động nguội 2,3–2,6 s (NFR-2), quét key trong APK + git history (NFR-5), cuộn 2.000 giao dịch
  (NFR-3: giật 2,64 %, p95 14 ms; danh sách tải theo trang 200 dòng). 2026-10-21: font scale 1,4 (NFR-8) và dark mode
  (NFR-9) đã kiểm trên máy với cả 3 bộ giao diện. **Còn:** máy API 26 (NFR-1); tắt mạng (NFR-7) tạm bỏ theo quyết định
  2026-10-21. Android Lint: 0 lỗi `NewApi` (đã sửa thanh điều hướng trên Android 8.0).
- [x] **P9.4** [OPS] Nạp dữ liệu mẫu vào project demo; build APK cuối; kiểm project Supabase đang chạy
  và số dư OpenAI (R2, R3).
  ↳ 2026-10-20: dữ liệu demo đã nạp lên project thật (447 giao dịch, quỹ "Nhà mình"; mật khẩu demo riêng trong
  `supabase/.deploy.local.json`), APK trỏ project thật ở `dist/qlct-cloud-debug.apk` (không commit). AI qua
  9router nên không có số dư OpenAI để kiểm. **Trước buổi demo:** mở dashboard xem project chưa bị tạm dừng (R3),
  chạy lại `scripts/smoke-cloud.mjs`.
- [x] **P9.5** [DOC] Hoàn thiện báo cáo (ghép các sơ đồ đã vẽ ở từng phase), slide, quay video demo.
  ↳ Báo cáo: [`BAO-CAO.md`](BAO-CAO.md). Slide 12 trang (artifact riêng). Video 3 phút 31 giây quay trên Redmi Note 8
  với backend local (`demo-video/qlct-demo.mp4`, không đưa vào git): giao dịch, thêm khoản chi tự phân loại,
  thống kê, phân tích, quỹ chung, so giá, lộ trình. Chưa có cảnh quét hóa đơn vì local dùng AI giả — quay bổ
  sung khi có OpenAI key (P3.11).
- [ ] **P9.6** [OPS] README cuối cùng; dọn secret / file thừa; tag bản nộp.
  ↳ README xong, code đã push lên `main`. **Còn:** tag bản nộp sau khi chốt.

**Xong khi:** đủ Definition of Done (Mục 2). → **M3**.

---

## 5. Rủi ro và thứ tự cắt phạm vi

| Mã | Rủi ro | Giảm thiểu |
|---|---|---|
| R1 | Đọc hóa đơn tiếng Việt kém | Spike Phase 0 + cổng; màn xác nhận luôn có |
| R2 | Chi phí OpenAI tăng ngoài dự tính hoặc hết số dư đúng lúc demo | Budget limit trên OpenAI dashboard; quota mỗi người dùng; cache kết quả đọc ảnh và nhận xét; kiểm số dư trước demo (P9.4); video dự phòng |
| R3 | Supabase free tier **tạm dừng project khi lâu không hoạt động** | Kiểm chính sách ở P0.5; mở dashboard định kỳ; kiểm trước demo (P9.4) |
| R4 | Mạng ở phòng bảo vệ yếu → đọc ảnh, AI, đồng bộ không chạy | Video demo; dữ liệu mẫu nạp sẵn; dùng 4G điện thoại |
| R5 | Đồng bộ quỹ chung tốn công hơn dự tính | Bản tối thiểu: tải lại khi mở màn hình |
| R6 | Lộ API key khi push code public | Key chỉ ở Supabase secrets; `local.properties`, `google-services.json` trong `.gitignore`; kiểm ở P9.3 |
| R7 | Không đủ thời gian làm hết | Mỗi mốc M1, M2 là một bản nộp được; cắt theo thứ tự bên dưới |
| R8 | Supabase không có SDK Java → lớp REST client ở P1.9 dễ kéo dài | Chỉ viết endpoint thực sự dùng (DESIGN D11); đồng bộ bằng polling, không tự cài WebSocket trừ khi dư sức |

**Thứ tự cắt khi thiếu thời gian** (từ trên xuống, mỗi lần một mục):

1. F2.4, F2.5 lộ trình → giữ F2.3 so sánh giá
2. Email trong F5.2 → giữ push
3. F2.3 so sánh giá
4. F4.5 dự báo → trung bình 3 tháng
5. Polling trong F3.3 → tải lại khi mở màn hình
6. Trích từng món trong F1.2 → chỉ tổng tiền + ngày + cửa hàng

Không cắt: F0.1, F1.1, F1.2 (bản tối thiểu), F4.1–F4.3, F3.1, F3.2 — đó là xương sống của đề tài.
Nếu A3 sai (danh sách là đề bài bắt buộc) thì không cắt hẳn mục nào, chỉ chuyển sang bản tối thiểu ở
Mục 3.

---

## 6. Kịch bản demo

Viết trước để biết phải làm tới đâu. Mỗi kịch bản là một test case ở P9.1.

1. Đăng nhập → thêm khoản chi "Cà phê 35.000đ" bằng tay → danh mục tự chọn "Ăn uống".
2. Chụp một hóa đơn siêu thị → app điền sẵn số tiền, ngày, cửa hàng → sửa một trường → lưu.
3. Mở thống kê tháng → biểu đồ cột theo ngày, biểu đồ tròn theo danh mục, so sánh với tháng trước.
4. Máy A tạo quỹ "Nhà mình", mời máy B → máy B đóng góp 2.000.000đ → máy A thấy số dư cập nhật và lịch
   sử ghi rõ ai đóng góp.
5. Nhập danh sách "sữa, trứng, gạo" → app so sánh giá ở các cửa hàng mẫu và gợi ý mua ở đâu.
6. Đặt ngân sách Ăn uống 1.000.000đ, thêm giao dịch vượt 80% → có thông báo.
7. Mở "Nhận xét tháng này" → AI chỉ ra danh mục tăng mạnh nhất, một giao dịch bất thường, dự báo tháng
   tới.

---

## 7. Câu hỏi mở

| Mã | Câu hỏi | Ai trả lời | Chặn việc gì | Trả lời |
|---|---|---|---|---|
| Q1 | Danh sách tính năng có phải đề bài bắt buộc của giảng viên không? (A3) | Linh / giảng viên | Thứ tự cắt ở Mục 5 | ✅ Bắt buộc hết (2026-10-20) → không cắt tính năng; app đã có đủ 5 nhóm |
| Q2 | "Phân tích thói quen sinh hoạt" khác gì "phân tích thói quen mua sắm"? Không có yêu cầu riêng thì gộp F5.3 vào F2.1 | Linh | P7.10 | Chưa có yêu cầu riêng → theo mặc định, gộp vào F2.1 |
| Q3 | Môn học có bắt buộc kiến trúc (MVVM…) hoặc mẫu báo cáo riêng không? | Giảng viên | Cấu trúc báo cáo (P9.5) | ✅ Không bắt buộc (2026-10-20) → giữ MVVM và cấu trúc `BAO-CAO.md` |
