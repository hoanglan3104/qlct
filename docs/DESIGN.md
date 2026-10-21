# Design — App Android quản lý chi tiêu (QLCT)

> Bản v0.3, ngày 2026-10-20 — cập nhật theo hệ thống đã cài đặt (Phase 1–8). Chỗ nào code làm khác thiết kế
> ban đầu đều ghi rõ lý do ngay tại mục đó. Người đọc: người code, người review, và phần "Thiết kế" của báo cáo.
> Tài liệu này nói **làm thế nào**. Requirement (mã `F…`, `BR-…`, `NFR-…`) ở
> [`REQUIREMENTS.md`](REQUIREMENTS.md); thứ tự làm ở [`PLAN.md`](PLAN.md). Glossary ở đầu REQUIREMENTS.

Quy ước: ✅ đã chốt · ⚠️ giả định / đề xuất chưa chốt · ❓ câu hỏi mở.
Quyết định nào còn ⚠️ được chốt trong Phase 0 của [`PLAN.md`](PLAN.md).

---

## 1. Tổng quan kiến trúc

```mermaid
flowchart LR
  subgraph Phone["App Android (Java + XML View)"]
    UI[Fragment + XML] --> VM[ViewModel]
    VM --> Repo[Repository]
    VM --> Opt[ShoppingOptimizer<br/>chạy trên máy]
  end

  subgraph Supabase
    Auth[Auth]
    DB[(Postgres<br/>+ RLS + trigger + RPC)]
    ST[Storage<br/>bucket private]
    RT[Realtime]
    EF[Edge Functions]
  end

  Repo -->|"REST: PostgREST / RPC"| DB
  Repo --> Auth
  Repo -->|upload ảnh| ST
  Repo -.->|"polling 5s, WebSocket nếu kịp"| RT
  Repo -->|"extract-receipt, monthly-insight"| EF

  EF -->|vision + text| AI[(OpenAI API)]
  DB -->|"pg_net khi có notification mới"| EF
  EF -->|push| FCM[(Firebase Cloud Messaging)]
  EF -->|email| Mail[(Dịch vụ email)]
  FCM --> Phone
```

Ba nguyên tắc định hình phần còn lại:

1. **Quyền nằm ở database** (RLS), không ở app. App chỉ ẩn nút cho dễ nhìn — NFR-4, F3.4 AC1.
2. **Số liệu do code tính, AI chỉ đọc ảnh và viết văn** — F2.1 AC2, F4.4 AC2.
3. **Mọi khoá bí mật nằm ở Edge Function secrets.** App chỉ có `SUPABASE_URL` và anon key, vốn được
   thiết kế để công khai và bị RLS giới hạn — NFR-5.

---

## 2. Quyết định thiết kế

### D1. App: Java + XML View, MVVM ✅ (Tan chốt, 2026-10-19)

- App viết hoàn toàn bằng **Java**; build script dùng Gradle **Groovy** (`build.gradle`) để repo không
  có dòng Kotlin nào.
- UI bằng XML layout + Material Components, một Activity nhiều Fragment (Navigation Component).
  Jetpack Compose **không dùng được** vì chỉ viết được bằng Kotlin.
- MVVM: `Fragment` ← `LiveData` ← `ViewModel` → `Repository`.
- **Thay vì:** Kotlin + Compose (đề xuất ở bản v0.1 của tài liệu này).
- **Đánh đổi:** nhiều code hơn (adapter `RecyclerView`, ViewBinding, callback); một số thư viện
  Kotlin-first phải thay bằng thư viện Java (Mục 3.1); không dùng được `supabase-kt` → xem D11.

### D2. Backend: Supabase (free tier) ✅ (Tan chốt, 2026-10-19)

- **Thay vì:** Firebase (Firestore + Cloud Functions); tự viết backend Node / Spring.
- **Vì:**
  - Free tier dùng được không cần thẻ thanh toán. Với Firebase, Cloud Functions bắt buộc gói Blaze
    (cần thẻ) — mà OCR / AI / gửi push đều cần chạy code phía server.
  - Quyền quỹ chung (F3.4) diễn đạt bằng RLS policy ngắn gọn hơn Firestore rules.
  - Thống kê (F4.x) là `GROUP BY` thông thường trên Postgres.
  - ERD trong báo cáo khớp 1:1 với schema thật.
- **Đánh đổi:** Supabase không có SDK Java cho Android → app tự gọi REST (D11); project free tier tạm
  dừng khi không hoạt động (PLAN R3); push vẫn cần một project Firebase riêng chỉ để dùng FCM (miễn phí).
- Edge Functions của Supabase chỉ viết được bằng TypeScript. ✅ Yêu cầu "dùng Java" chỉ áp cho app
  Android; backend là Supabase (Tan chốt, 2026-10-19).

### D3. Online-first, không đồng bộ offline ⚠️

- **Thay vì:** ghi vào DB cục bộ rồi đồng bộ sau.
- **Vì:** đồng bộ offline có xử lý conflict là vài tuần công — quá lớn so với phạm vi bài tập lớn.
- **Đánh đổi:** cần mạng để ghi giao dịch. Bù bằng NFR-7: mất mạng không crash, giữ nguyên form. Ghi
  vào mục "Hạn chế và hướng phát triển" của báo cáo.

### D4. Mọi giao dịch thuộc một sổ ⚠️

Sổ cá nhân và quỹ chung dùng **cùng một bảng** `ledgers`, phân biệt bằng `kind`. Sổ cá nhân là sổ có
đúng một thành viên với vai trò `owner`.

- **Thay vì:** `transactions.user_id` cho giao dịch cá nhân và bảng riêng cho quỹ chung.
- **Vì:** thống kê, ngân sách, cảnh báo, AI nhận xét viết một lần là chạy cho cả hai loại sổ; RLS chỉ
  có một luật "là thành viên của sổ".
- **Đánh đổi:** truy vấn nào cũng phải lọc theo `ledger_id`; tạo user mới phải tạo kèm sổ cá nhân
  (trigger, xem Mục 4.3).

### D5. Tiền là `bigint` VND ✅ (BR-1)

- **Thay vì:** `numeric` / `double`. **Vì:** `double` sai số khi cộng dồn. Phía Java dùng `long` (không dùng `double`, `float`).
- **Đánh đổi:** mọi chỗ hiển thị phải qua một hàm format chung `Money.format()`.

### D6. AI: OpenAI API, gọi qua Edge Function ✅ (Tan chốt, 2026-10-19)

- Dùng API key OpenAI trả theo lượt của Tan, gọi thẳng `api.openai.com` bằng SDK chính thức `openai`
  (npm) trong Edge Function. Không qua proxy trung gian (9router…).
- ✏️ **Cập nhật 2026-10-20 (Tan đổi quyết định):** bản demo trên Supabase thật gọi qua **9router** (endpoint
  tương thích OpenAI) bằng secret `OPENAI_BASE_URL`; để trống thì vẫn là `api.openai.com`. Model đang dùng:
  `cx/gpt-5.6-luna` đọc ảnh, `cx/gpt-6-luna` viết nhận xét — chọn trên một ảnh hoá đơn giả (5/5 trường đúng),
  **chưa** chạy spike trên ảnh thật (PLAN P0.4). Các model GPT-5.4/5.5, GPT-6 sol/astra bị router từ chối.
  - Router **bỏ qua `response_format`**, nên schema được ghi thêm vào prompt hệ thống (`withSchema`) và
    `ai.ts` kiểm tra đủ khoá bắt buộc; thiếu khoá thì xử lý như JSON hỏng (thử lại 1 lần → 422).
  - ⚠️ Endpoint router hiện là `http://` (không mã hoá): key router và ảnh hoá đơn đi qua mạng ở dạng rõ. Chấp
    nhận cho bài tập lớn; dùng thật thì phải đặt router sau HTTPS.
- Mọi lời gọi AI đi qua một module `_shared/ai.ts` với hai hàm `extractReceipt(image, kindHint)` và
  `writeInsight(stats)` — Edge Function không gọi SDK trực tiếp, để test được bằng bản giả (Mục 9).
- Secrets ở Supabase: `OPENAI_API_KEY`, `OPENAI_MODEL_VISION` (đọc ảnh), `OPENAI_MODEL_TEXT` (viết
  nhận xét). Model cụ thể **chọn ở spike** (PLAN P0.4): so một model nhỏ / rẻ với một model lớn
  hơn, cùng có vision, lấy model rẻ nhất đạt cổng. Đổi model chỉ cần đổi secret, không deploy lại.
- Đọc ảnh: gửi ảnh dạng base64 kèm **Structured Outputs** (`json_schema`) để OpenAI trả JSON đúng
  schema của `draft` ở Mục 5.3; Edge Function vẫn validate lại (Mục 6.1).
- Giới hạn chi phí: đặt **budget limit** cho project trên OpenAI dashboard; quota mỗi người dùng
  ⚠️ 30 lượt đọc ảnh / ngày, vượt thì trả `429 ai_quota`; cache kết quả (PLAN R2).
- **Vì sao không dùng AI có sẵn của Supabase:** Supabase chỉ có sẵn model embedding `gte-small`
  (biến câu chữ thành vector, dùng với `pgvector`). Model sinh văn bản phải tự host Ollama / Llamafile
  rồi trỏ `AI_INFERENCE_API_HOST` tới đó — tốn máy chủ, và model nhỏ tự host đọc hóa đơn tiếng Việt
  kém hơn nhiều.
- **Vì sao không qua 9router:** 9router chạy ở `localhost` thì Edge Function trên cloud không gọi tới
  được; muốn dùng phải deploy thêm một server. Gọi thẳng OpenAI bớt một chặng có thể hỏng.
- **Vì sao không gọi thẳng từ app:** key nằm trong APK là bị lộ (NFR-5); đổi model không cần build lại
  app; cache được kết quả.
- **Vì sao không dùng OCR thuần (ML Kit, Tesseract) rồi tự parse:** mỗi siêu thị, mỗi ngân hàng một bố
  cục; viết parser cho từng loại không kịp. LLM có vision trả thẳng JSON có cấu trúc.
- **Đánh đổi:** tốn tiền theo lượt gọi; phụ thuộc mạng; kết quả không tất định — vì thế luôn có màn xác
  nhận (BR-3). Ảnh người dùng được gửi sang OpenAI → bắt buộc có bước đồng ý (F1.2 AC2).

### D7. Lộ trình mua sắm tính trên máy, vét cạn tập nhỏ ⚠️

- **Thay vì:** gọi API bản đồ (Distance Matrix / Directions) và thuật toán TSP tổng quát.
- **Vì:** với ≤ 8 cửa hàng ứng viên và ≤ 3 cửa hàng mỗi chuyến, vét cạn chỉ ~92 tập con × ≤ 6 thứ tự
  — tính tức thì, không tốn tiền API, unit test được hoàn toàn. Chỉ đường thì mở Google Maps bằng
  intent.
- **Đánh đổi:** khoảng cách là đường chim bay × hệ số đường đi (⚠️ 1,3), không phải đường thật. Nâng
  cấp được bằng OSRM `table` API nếu còn thời gian — chỉ thay hàm `distance()`.
- **Điểm xuất phát (F2.4 AC1):** vị trí GPS, một cửa hàng trong danh sách, hoặc toạ độ / link Google Maps dán
  vào (`GeoParser`). Thay cho "chọn trên bản đồ" vì app không nhúng Maps SDK — nhúng bản đồ cần API key
  có tài khoản thanh toán.
- **Cửa hàng người dùng tự thêm** chỉ vào được lộ trình khi có toạ độ. Ở form giao dịch, người dùng tự tick
  "Ghi vị trí hiện tại làm vị trí cửa hàng mới" (không lấy vị trí ngầm).

### D8. Lịch sử bằng trigger + xoá mềm + version ⚠️ (BR-5, F3.4 AC2)

- Không ai `DELETE` được giao dịch (revoke quyền). "Xoá" là `UPDATE … SET deleted_at = now()`.
- Trigger `tx_validate` (BEFORE INSERT / UPDATE) tăng `version`, đặt `updated_by`, chặn đổi sổ / người tạo,
  kiểm danh mục đúng loại và khoản đóng góp chỉ ở quỹ chung. Trigger `tx_audit` (AFTER UPDATE) ghi giá trị
  cũ / mới vào `transaction_revisions`.
- Người dùng xoá tài khoản: khoá ngoại đặt `created_by` / `updated_by` thành null, giao dịch trong quỹ chung
  vẫn còn (F3.4 AC3). Hai trigger trên nhận ra trường hợp này và bỏ qua, không tính là một lần "sửa".
- Cột `version int`: app gửi `UPDATE … WHERE id = ? AND version = ?`. 0 dòng bị ảnh hưởng → người khác
  vừa sửa → app báo "Giao dịch đã được người khác cập nhật" và tải lại (F3.3 AC2).
- **Thay vì:** ghi lịch sử từ app. **Vì:** app có thể quên ghi, hoặc bị gọi API thẳng bỏ qua app.

### D9. Thông báo qua bảng outbox `notifications` ⚠️

- Trigger hoặc SQL function chỉ **ghi một dòng** vào `notifications`. Trigger `notification_dispatch` trên
  bảng này gọi Edge Function `dispatch-notification` qua `pg_net` (bất đồng bộ) để gửi FCM và / hoặc email.
- URL project và secret nội bộ lấy từ **Vault** (`project_url`, `internal_secret`), nên migration không phụ
  thuộc môi trường; thiếu secret thì bỏ qua, không làm hỏng việc ghi dữ liệu. Function kiểm header
  `x-internal-secret` thay cho JWT (`verify_jwt = false`).
- **Thay vì:** Database Webhook cấu hình trên dashboard — không nằm trong migration nên không tái tạo được
  bằng `supabase db reset` / `db push`.
- `dedupe_key` unique đảm bảo mỗi ngưỡng ngân sách chỉ báo một lần mỗi tháng (F5.1a AC2).
- Bảng này cũng là danh sách "Thông báo" trong app.
- **Thay vì:** gửi push ngay trong trigger. **Vì:** trigger không gọi HTTP ổn định được; tách ra thì
  gửi lỗi không làm hỏng việc lưu giao dịch.

### D10. Số liệu thống kê là SQL function (RPC) — một nguồn cho cả biểu đồ và AI ⚠️

- Biểu đồ F4.x và Edge Function `monthly-insight` gọi **cùng** các RPC ở Mục 5.2.
- **Vì:** đảm bảo F4.4 AC2 — con số AI nhắc tới chính là con số trên biểu đồ.
- **Đánh đổi:** logic nằm trong SQL, khó debug hơn Java; bù bằng test SQL (Mục 9).

### D11. App gọi Supabase qua REST bằng Retrofit ⚠️

Hệ quả trực tiếp của D1. Supabase là các HTTP API chuẩn, nên app dùng Retrofit + OkHttp + Gson gọi thẳng:

| Dịch vụ | Endpoint | Ghi chú |
|---|---|---|
| Auth | `POST /auth/v1/signup`, `POST /auth/v1/token?grant_type=password \| refresh_token`, `POST /auth/v1/logout` | Token lưu `SharedPreferences` private ⚠️ |
| Database | `GET/POST/PATCH /rest/v1/<bảng>?<filter>`, `POST /rest/v1/rpc/<function>` | Header `apikey` + `Authorization: Bearer <JWT>` |
| Storage | `POST /storage/v1/object/attachments/<path>`, `POST /storage/v1/object/sign/attachments/<path>` | Upload ảnh, lấy signed URL |
| Edge Functions | `POST /functions/v1/<tên>` | |

- Một `OkHttp Interceptor` gắn `apikey` và JWT vào mọi request; một `Authenticator` gặp `401` thì gọi
  `refresh_token` một lần rồi gửi lại.
- **Thay vì:**
  - `supabase-kt` gọi từ Java — mọi hàm là `suspend` của Kotlin, gọi từ Java phải tự bọc coroutine,
    và vẫn phải thêm Kotlin vào build.
  - Đổi hẳn sang Firebase (SDK Java tốt, realtime sẵn) — nhưng mất lý do chọn ở D2: code phía server
    cần gói Blaze (cần thẻ), mất RLS và SQL cho thống kê.
- **Đánh đổi:** tự viết làm mới token và tự lo realtime (Mục 3.4); khoảng 2–3 ngày công thêm ở task
  P1.9 (PLAN R8). Chỉ viết endpoint nào thực sự dùng, không viết thành SDK đầy đủ.

---

### D12. Ảnh: dùng ứng dụng camera của hệ thống, không dùng CameraX

- `ActivityResultContracts.TakePicture` + Photo Picker (máy cũ không có Photo Picker thì `GetContent`).
- **Thay vì:** CameraX (bản thiết kế đầu). **Vì:** ít code hơn nhiều, không cần quyền `CAMERA`, ảnh chụp
  bằng app camera của máy thường tốt hơn. **Đánh đổi:** không vẽ được khung căn hóa đơn trên màn chụp.

### D13. Khoá màn hình dọc

- Hai Activity khai báo `screenOrientation="portrait"`. **Vì:** chạy trên máy thật thấy ở chiều ngang các
  nút nổi che số dư và màn "Khác" bị cắt; app quản lý chi tiêu dùng một tay, chiều dọc là đủ.
  **Đánh đổi:** không hỗ trợ máy tính bảng nằm ngang.

### D14. Giao diện theo mockup `docs/ui-redesign/index.html` ✅ (Tan duyệt, 2026-10-20)

- Ưu tiên thao tác trước, thẩm mỹ sau: chạm dễ bằng một tay, đọc lướt được số tiền, **màu đỏ chỉ dùng để cảnh báo**
  (khoản chi hiện màu chữ thường; vượt ngân sách mới đỏ).
- Token Material 3 sáng / tối trong `res/values(-night)/colors.xml`, màu riêng cho từng danh mục; font
  **Be Vietnam Pro** (OFL, `third_party/fonts/`) nhúng trong `res/font/`, cỡ chữ theo sp (NFR-8); icon danh mục
  là vector Material Rounded theo cột `categories.icon`.
- Giao dịch: nút chọn sổ / quỹ trên thanh tiêu đề, thẻ số dư có thanh ngân sách tháng, hàng kỳ ‹ Tháng › + sheet
  Lọc, nhóm theo ngày thành thẻ, vuốt trái để xoá + Hoàn tác, băng mất mạng thay cho lỗi cả màn (NFR-7), một nút
  Thêm mở sheet (Quét hóa đơn nổi bật nhất).
- Form: số tiền to ở giữa + chip +000 / 50k / 100k / 200k, lưới danh mục, nút Lưu bám trên bàn phím.
- Thống kê: ô Thu / Chi so kỳ trước; biểu đồ vẫn có cột thu và chi cạnh nhau (F4.1 AC2) nhưng chỉ tô màu nhóm
  đang chọn; danh mục dạng danh sách có thanh phần trăm thay biểu đồ tròn.
- Phân tích: mỗi loại một thẻ; bất thường so sánh "Khoản này × N Thường chi"; dự báo có thanh khoảng thấp–cao.
- Quỹ: 3 ô Đóng góp · Chi từ quỹ · Mời, "Hoạt động gần đây", thao tác quản trị trong menu ⋮ (Rời / Xoá quỹ tách nhóm).
- Lộ trình: phương án tốt nhất dạng timeline, phương án khác một dòng kèm chênh lệch; giữ dòng nói rõ giá mẫu.
- **Chưa làm** so với mockup: skeleton khi tải (vẫn dùng vòng quay kéo xuống); chip số tiền là mức cố định
  50k / 100k / 200k, chưa theo mức hay dùng; lưới danh mục theo `sort_order`, chưa sắp theo tần suất.

### D15. Nâng cấp giao diện "Nếp" theo `docs/ui-upgrade/index.html` 🔄 (Tan chốt mặc định QU1–QU7, 2026-10-20)

Kế hoạch: [`UI-UPGRADE-PLAN.md`](UI-UPGRADE-PLAN.md). Thay D14 dần theo phase U1–U6.

- **Điều hướng 5 tab:** Tổng quan · Giao dịch · Nếp AI · Quỹ chung · Báo cáo. Bỏ tab "Khác": cài đặt mở từ lời
  chào trên đầu màn, ngân sách từ thẻ ngân sách, đổi sổ / quỹ từ dòng ngày trên đầu (QU4). ID đích cũ trong
  `nav_graph` giữ nguyên để deep link thông báo / `qlct://invite` không gãy.
- **Tên:** app vẫn là "Quản lý chi tiêu"; "Nếp" là tên trợ lý AI và tab Nếp AI (QU1).
- **Màu:** bộ Emerald làm mặc định, kèm bản tối tự dựng vì mockup không có dark mode mà NFR-9 bắt buộc (QU2).
  Indigo & Mint và Sage làm ở phase cuối (QU3).
- **Font (U0.3, kiểm bảng ký tự 2026-10-20):** Plus Jakarta Sans đủ toàn bộ dấu tiếng Việt → dùng cho **mọi chữ**.
  Outfit thiếu 110 ký tự (ơ, ư, ạ, ả, ẫ, ỹ…) nhưng đủ chữ số, ".", "đ", "%", "×", "−" → **chỉ dùng cho chuỗi số tiền**
  (số dư, số tiền lớn, ô số liệu; kiểu `TextAppearance.Qlct.Number`). Bỏ Be Vietnam Pro (thay D14).
- **Không làm trong đợt này:** duyệt chi trong quỹ (QU5; về sau làm ở D16). "Hỏi nhanh" dựng câu trả lời từ RPC, không gọi AI
  mỗi lần hỏi (QU6).

### D16. Giao diện Nếp mới (nhánh `new-design-update`) nối vào backend 🔄 (người dùng chọn, 2026-10-21)

Kế hoạch: [`NEW-DESIGN-PLAN.md`](NEW-DESIGN-PLAN.md). Thay giao diện D15.

- **Mã nguồn:** code giao diện mới chuyển từ `com.nep.expense` sang `vn.linhdo.qlct.nep`; `applicationId` giữ
  `vn.linhdo.qlct` để push Firebase không phải đăng ký lại. Giữ `core`, `data`, `di`, `domain` của app cũ (client
  Supabase, token, repository, thuật toán đã có test); màn hình cũ (`vn.linhdo.qlct.ui`) xoá.
- **Dữ liệu:** `nep/data/Repo` là lớp mặt tiền giữ API đồng bộ của bản prototype (các màn đọc trường / gọi hàm, đăng
  ký listener) nhưng là bản chụp tải từ Supabase qua repository cũ (Hilt EntryPoint); tải lại trên luồng nền, ghi
  xong thì tải lại; lỗi hiện toast của thiết kế. Không còn chữ / số cố định của prototype (ngày 20/10, Minh & Lan…).
- **Duyệt chi (F3.5):** yêu cầu nằm ở bảng riêng `expense_requests`; duyệt thì mới thành dòng `transactions`, nên mọi
  RPC số dư / thống kê / ngân sách / dự báo không phải sửa. Trigger `tx_validate` chặn thành viên ghi thẳng khoản từ
  ngưỡng; `review_expense_request()` (security definer, chỉ chủ quỹ) tạo giao dịch đứng tên người gửi.
- **Màu và chữ:** bảng màu Nếp (xanh rừng / jade), font IBM Plex Sans (đủ dấu tiếng Việt và "₫") + Lora cho tiêu đề.
  Thêm bản tối (`values-night`, `jade_fill` cho nền đặc chữ trắng) vì NFR-9; tắt ép tối của hệ thống ở API 29+.
  Bỏ ba bộ màu Emerald / Indigo / Sage của D15.
- **Danh sách dài (NFR-3):** tải 300 giao dịch gần nhất (+ đủ tháng hiện tại), dựng 60 dòng mỗi lần, nút "Xem thêm"
  dựng tiếp hoặc tải thêm 300 dòng từ server. Mất mạng: thẻ hero ghi "Mất mạng · dữ liệu cũ", giữ bản chụp cũ.

## 3. App Android

### 3.1 Thư viện

Mọi thư viện dưới đây có API dùng tự nhiên từ Java.

| Việc | Thư viện | Ghi chú |
|---|---|---|
| UI | XML layout, Material Components (Material 3 theme), ViewBinding | Dark mode qua `Theme.Material3.DayNight` (NFR-9) |
| Điều hướng | Navigation Component (Fragment) | Một `MainActivity`, mỗi màn một `Fragment` |
| Danh sách | `RecyclerView` + `ListAdapter` / `DiffUtil` | NFR-3 |
| State | Jetpack `ViewModel` + `LiveData` | |
| DI | Hilt | Hỗ trợ Java đầy đủ |
| Chạy nền | `ExecutorService` dùng chung trong repository | Code tuần tự trên thread nền, kết quả `postValue` về `LiveData`. Không dùng RxJava để khỏi học thêm |
| HTTP | Retrofit + OkHttp + Gson | D11 |
| Biểu đồ | MPAndroidChart | Cột (F4.1), pie / donut (F4.2). Thư viện ít cập nhật nhưng ổn định, có nhiều ví dụ Java |
| Camera | App camera của hệ thống + Photo Picker (D12) | Ảnh được thu nhỏ cạnh dài 1600 px, JPEG chất lượng 80 (giảm dần nếu > 500 KB) trước khi upload (F1.3 AC3) |
| Ảnh | Glide | |
| Push | Firebase Cloud Messaging | Chỉ dùng FCM, không dùng Firestore |
| Vị trí | Fused Location Provider | F2.4 |
| Test | JUnit 4, Mockito, `InstantTaskExecutorRule` (test `LiveData`), MockWebServer (test Retrofit) | |

Phiên bản cụ thể chốt trong `gradle/libs.versions.toml` khi tạo project (PLAN P1.7), không ghi ở đây để
khỏi lệch.

### 3.2 Cấu trúc package

Một module `app`, chia package theo tính năng — đủ cho 1 người làm, không cần multi-module.

```text
app/src/main/java/.../qlct/
  core/           Money, DateUtils, Result<T>, AppExecutors, view dùng chung
  data/
    remote/       Retrofit service interface, AuthInterceptor, TokenAuthenticator, DTO
    repository/   *Repository — nơi duy nhất gọi remote/
  feature/
    auth/         F0.1
    ledger/       chọn sổ, tạo quỹ, mời, thành viên (F3.1, F3.4)
    transaction/  danh sách, form, chi tiết + lịch sử (F1.1, F3.2, F3.4)
    scan/         camera, upload, màn xác nhận (F1.2, F1.3)
    stats/        biểu đồ, so sánh tháng (F4.1–F4.3)
    budget/       ngân sách (F5.1a)
    insight/      nhận xét AI, dự báo, thói quen (F2.1, F2.2, F4.4, F4.5)
    shopping/     so sánh giá, lộ trình (F2.3–F2.5) — ShoppingOptimizer ở đây
    notification/ danh sách thông báo, cài đặt, FirebaseMessagingService (F5.2)
```

Mỗi màn gồm `XxxFragment` + `fragment_xxx.xml` + `XxxViewModel`. Luồng dữ liệu: `Fragment` quan sát
`LiveData<UiState>` ← `ViewModel` → `Repository` → Retrofit. `UiState` là một class bất biến có
`loading`, `error`, `data`. ViewModel không gọi Retrofit trực tiếp để test được bằng fake repository.

### 3.3 Cấu hình và secret

- `local.properties` (không commit): `SUPABASE_URL`, `SUPABASE_ANON_KEY` → `buildConfigField` trong
  `app/build.gradle` → `BuildConfig`.
- `google-services.json` (không commit): cấu hình FCM. README hướng dẫn tự tải từ Firebase console.
- Không có key AI, key email, service account FCM trong app — chúng ở Edge Function secrets (NFR-5).

### 3.4 Đồng bộ quỹ chung (F3.3)

Không có SDK Java cho Supabase Realtime (D11), nên chia hai mức:

1. **Mặc định — polling ⚠️:** khi màn quỹ đang hiển thị (`onStart` → `onStop` của Fragment), cứ 5 giây
   gọi `GET /rest/v1/transactions?ledger_id=eq.<id>&updated_at=gt.<lần cuối>` cùng RPC
   `ledger_balance`. Đạt F3.3 AC1 (≤ 5 giây), viết trong vài giờ, quyền vẫn do RLS kiểm. Rời màn hình
   là dừng, không chạy nền.
2. **Nâng cấp nếu còn thời gian:** OkHttp `WebSocket` nối Supabase Realtime (giao thức Phoenix channel:
   `phx_join` kênh `postgres_changes` lọc `ledger_id`, heartbeat mỗi 30 giây). Realtime áp RLS nên người
   không phải thành viên không nhận được sự kiện. Mất kết nối → quay về polling.

- **Vì sao polling trước:** với vài người dùng lúc demo, chi phí request không đáng kể; WebSocket tự
  cài giao thức là phần dễ trễ nhất của Phase 5.
- **Đánh đổi:** chậm tối đa 5 giây thay vì gần như tức thì; ghi rõ trong báo cáo.

---

## 4. Dữ liệu

### 4.1 ERD

```mermaid
erDiagram
  profiles ||--o{ ledger_members : "là"
  ledgers ||--o{ ledger_members : "có"
  ledgers ||--o{ ledger_invites : "có"
  ledgers ||--o{ transactions : "chứa"
  ledgers ||--o{ categories : "danh mục riêng"
  ledgers ||--o{ budgets : "có"
  ledgers ||--o{ insights : "có"
  categories ||--o{ transactions : "phân loại"
  categories ||--o{ budgets : "giới hạn"
  transactions ||--o{ transaction_items : "gồm"
  transactions ||--o{ transaction_revisions : "lịch sử"
  transactions ||--o{ attachments : "đính kèm"
  attachments ||--o| extractions : "kết quả AI"
  stores ||--o{ transactions : "tại"
  stores ||--o{ price_observations : "có giá"
  profiles ||--o{ category_rules : "học từ"
  profiles ||--o{ notifications : "nhận"
  profiles ||--o{ device_tokens : "có"

  profiles {
    uuid id PK "= auth.users.id"
    text display_name
    text email
    timestamptz ai_consent_at "F1.2 AC2"
    jsonb notify_prefs "F5.2 AC3"
  }
  ledgers {
    uuid id PK
    text kind "personal | shared"
    text name
    text description
    uuid created_by FK
  }
  ledger_members {
    uuid ledger_id PK, FK
    uuid user_id PK, FK
    text role "owner | member"
    timestamptz joined_at
    timestamptz left_at "F3.4 AC3"
  }
  ledger_invites {
    text code PK
    uuid ledger_id FK
    timestamptz expires_at
    timestamptz revoked_at
  }
  categories {
    uuid id PK
    uuid ledger_id FK "null = mặc định BR-7"
    text type "income | expense | contribution"
    text name
    text icon
  }
  transactions {
    uuid id PK
    uuid ledger_id FK
    text type "income | expense | contribution"
    bigint amount "VND, > 0"
    uuid category_id FK
    date occurred_on
    timestamptz occurred_at "có thì dùng cho F2.1"
    text note
    uuid store_id FK
    text merchant_name
    text counterparty "người nhận trên bill"
    text account_last4 "F1.2 AC4"
    text source "manual | receipt | transfer_slip | product_photo"
    uuid created_by FK "null khi người tạo đã xoá tài khoản"
    uuid updated_by FK
    timestamptz created_at
    timestamptz updated_at "dùng cho polling 3.4"
    timestamptz deleted_at "D8"
    int version "D8"
  }
  transaction_items {
    uuid id PK
    uuid transaction_id FK
    text name
    text normalized_name
    numeric quantity
    bigint unit_price
  }
  transaction_revisions {
    bigint id PK
    uuid transaction_id FK
    text action "update | delete | restore"
    jsonb old_row
    jsonb new_row
    uuid changed_by
    timestamptz changed_at
  }
  attachments {
    uuid id PK
    uuid ledger_id FK
    uuid transaction_id FK "null khi chưa xác nhận"
    text kind "receipt | transfer_slip | product_photo"
    text storage_path
  }
  extractions {
    uuid id PK
    uuid attachment_id FK
    uuid created_by FK "đếm quota mỗi ngày"
    text status "ok | unreadable | error"
    text provider
    text model
    jsonb draft "kết quả đã kiểm + che số TK"
    text_array low_confidence
    int latency_ms "F1.2 AC7"
  }
  category_rules {
    uuid id PK
    uuid user_id FK
    text match_type "merchant | keyword"
    text pattern "đã bỏ dấu, chữ thường"
    uuid category_id FK
  }
  budgets {
    uuid id PK
    uuid ledger_id FK
    uuid category_id FK "null = tổng"
    bigint amount "áp dụng mỗi tháng"
  }
  notifications {
    uuid id PK
    uuid user_id FK
    uuid ledger_id FK
    text kind "budget_80 | budget_100 | anomaly | fund_tx | monthly_digest"
    text dedupe_key UK
    text title
    text body
    timestamptz read_at
    timestamptz pushed_at
    timestamptz emailed_at
  }
  device_tokens {
    text token PK
    uuid user_id FK
  }
  stores {
    uuid id PK
    text name
    text address
    float8 lat
    float8 lng
    bool is_sample
  }
  price_observations {
    uuid id PK
    uuid store_id FK
    text product_name
    text normalized_name
    bigint unit_price
    date observed_on
    text source "receipt_item | product_photo | sample"
    uuid transaction_item_id FK
    uuid created_by FK
  }
  insights {
    uuid id PK
    uuid ledger_id FK
    date month
    text data_hash "F4.4 AC3"
    jsonb stats
    text content
    jsonb suggestions "F2.2"
    text source "ai | template"
  }
```

### 4.2 Ràng buộc quan trọng

- `transactions.amount > 0`; `type = 'contribution'` chỉ khi sổ là `shared` (check bằng trigger).
- `ledger_members`: mỗi sổ `personal` có đúng 1 thành viên; mỗi sổ luôn còn ít nhất 1 `owner`.
- `insights`: unique `(ledger_id, month)`.
- `notifications.dedupe_key` ví dụ `budget_80:<budget_id>:2026-11` (D9).
- Index: `transactions (ledger_id, updated_at)` cho polling (3.4).
- Index: `transactions (ledger_id, occurred_on desc) where deleted_at is null` — mọi màn danh sách và
  thống kê đều lọc theo cặp này.
- `normalized_name` / `pattern`: chữ thường, bỏ dấu tiếng Việt (dùng extension `unaccent`), gộp khoảng
  trắng.

### 4.3 Trigger

| Trigger | Bảng | Việc |
|---|---|---|
| `on_auth_user_created` | `auth.users` AFTER INSERT | Tạo `profiles`, sổ cá nhân, thành viên `owner` (F0.1 AC2) |
| `on_ledger_created` | `ledgers` AFTER INSERT | Thêm người tạo làm `owner` |
| `on_profile_deleted` | `profiles` BEFORE DELETE | Xoá sổ cá nhân của người xoá tài khoản; quỹ chung giữ lại |
| `tx_validate` | `transactions` BEFORE INSERT / UPDATE | Người tạo = `auth.uid()`; `version += 1`, `updated_by`, `updated_at`; kiểm danh mục và khoản đóng góp (BR-2) |
| `tx_audit` | `transactions` AFTER UPDATE | Ghi `transaction_revisions` (D8) |
| `tx_evaluate_alerts` | `transactions` AFTER INSERT / UPDATE amount | Gọi `evaluate_budget()` và `evaluate_anomaly()` → ghi `notifications` |
| `tx_notify_members` | `transactions` AFTER INSERT, sổ `shared` | Ghi `notifications` kind `fund_tx` cho các thành viên khác (F5.2 AC4) |
| `item_set_ledger` | `transaction_items` BEFORE INSERT | Dòng hàng luôn cùng sổ với giao dịch cha (cho RLS) |
| `item_to_price` | `transaction_items` AFTER INSERT, giao dịch có `store_id` | Ghi `price_observations` (F2.3 AC2) |
| `notification_dispatch` | `notifications` AFTER INSERT | Gọi `dispatch-notification` qua `pg_net` (D9) |

---

## 5. Phân quyền và API

### 5.1 RLS

Hai helper `SECURITY DEFINER`, `STABLE`:

```sql
is_member(ledger uuid) returns bool   -- có dòng ledger_members, left_at is null, user = auth.uid()
member_role(ledger uuid) returns text -- 'owner' | 'member' | null
```

| Bảng | SELECT | INSERT | UPDATE | DELETE |
|---|---|---|---|---|
| `ledgers` | `is_member(id)` | chỉ qua RPC `create_shared_ledger` | owner, chỉ cột `name`, `description` | owner, chỉ `shared` |
| `ledger_members` | `is_member(ledger_id)` | chỉ qua RPC `accept_invite` | chỉ qua RPC `set_member_role` | không — rời / xoá thành viên là set `left_at` qua RPC |
| `ledger_invites` | owner | chỉ qua RPC `create_invite` | chỉ qua RPC `revoke_invite` | không |
| `profiles` | chính mình, hoặc người cùng sổ | trigger | chính mình, chỉ `display_name`, `ai_consent_at`, `notify_prefs` | không |
| `transactions` | `is_member(ledger_id)` | `is_member(ledger_id) and created_by = auth.uid()` | `created_by = auth.uid() or member_role(ledger_id) = 'owner'` | **không ai** (D8) |
| `transaction_items`, `attachments` | theo giao dịch / sổ cha | như trên | như trên | như trên |
| `transaction_revisions` | `is_member` của sổ chứa giao dịch | chỉ trigger | không | không |
| `categories` | `ledger_id is null or is_member(ledger_id)` | `is_member(ledger_id)` | `is_member(ledger_id)` và không phải mặc định | như UPDATE |
| `budgets` | `is_member(ledger_id)` | owner | owner | owner |
| `notifications` | `user_id = auth.uid()` | chỉ trigger / Edge Function | `user_id = auth.uid()` (đánh dấu đã đọc) | không |
| `stores` | mẫu, của mình, hoặc gắn với giao dịch trong sổ mình là thành viên | `created_by = auth.uid()`, không được đánh dấu mẫu | như INSERT | như INSERT |
| `price_observations` | `source = 'sample' or created_by = auth.uid()` | `created_by = auth.uid()`, không phải mẫu | không | như INSERT |
| `extractions`, `insights` | của mình / sổ mình | chỉ Edge Function (service role) | không | không |

Storage bucket `attachments` để **private**; policy đọc / ghi theo prefix đường dẫn
`<ledger_id>/<attachment_id>.jpg` và `is_member(ledger_id)` (NFR-6). App xem ảnh bằng signed URL ngắn
hạn.

### 5.2 RPC (Postgres function, gọi qua PostgREST)

Thống kê luôn bỏ giao dịch `deleted_at is not null`.

| RPC | Trả về | Dùng cho |
|---|---|---|
| `ledger_balance(ledger)` | số dư theo BR-4 | màn chính, quỹ |
| `member_summary(ledger, from, to)` | mỗi thành viên: tổng đóng góp, tổng chi | F3.2 AC2 |
| `stats_by_period(ledger, granularity, from, to)` | chuỗi `(bucket, income, expense)` | F4.1 |
| `stats_by_category(ledger, from, to, type)` | `(category, amount, percent)` | F4.2 |
| `compare_months(ledger, m1, m2)` | `(category, a1, a2, diff, pct)` | F4.3 |
| `forecast_next_month(ledger)` | `(category, low, mid, high)` | F4.5 |
| `spending_habits(ledger, months)` | ngày trong tuần, khung giờ, top cửa hàng, top danh mục | F2.1 |
| `detect_anomalies(ledger, from, to)` | giao dịch bất thường + lý do | F4.4, F5.1b |
| `create_shared_ledger(name, description)` | quỹ vừa tạo | F3.1 AC1 |
| `create_invite(ledger)` / `accept_invite(code)` / `revoke_invite(code)` | mã mời / ledger_id | F3.1 |
| `leave_ledger`, `remove_member`, `set_member_role` | — | F3.4 (luôn còn ≥ 1 chủ quỹ) |
| `budget_status(ledger, month)` | đã chi / ngân sách theo danh mục | F5.1a AC3 |
| `monthly_stats(ledger, month)` | toàn bộ số liệu một tháng (JSON) gửi cho LLM | F4.4 (D10) |
| `prices_for_items(items[])` | giá rẻ nhất mỗi món tại mỗi cửa hàng có toạ độ | F2.4 |
| `register_device_token(token)`, `mark_all_notifications_read()` | — | F5.2 |
| `transaction_history(tx)` | các revision | F3.4 AC2 |
| `search_prices(query)` | mỗi cửa hàng: giá mới nhất của sản phẩm khớp `normalized_name`, ngày ghi nhận, cờ giá cũ | F2.3 (Mục 6.5) |

### 5.3 Edge Functions

| Function | Gọi bởi | Việc |
|---|---|---|
| `extract-receipt` | App | Đọc ảnh → bản nháp giao dịch (Mục 6.1) |
| `monthly-insight` | App | Nhận xét AI có cache (Mục 6.4) |
| `dispatch-notification` | Trigger `notification_dispatch` qua `pg_net` | Gửi FCM HTTP v1 và / hoặc email (Brevo) theo `notify_prefs` |
| `cleanup-attachments` | `pg_cron` 19:00 UTC hằng ngày | Xoá ảnh bỏ ngang > 24 giờ và ảnh của sổ đã bị xoá (dùng Storage API) |

Tóm tắt cuối tháng là SQL function `generate_monthly_digest()` do `pg_cron` chạy 01:00 UTC ngày 1 — không
cần Edge Function riêng (bản thiết kế đầu dự định `monthly-digest`), vì chỉ là gom số rồi ghi `notifications`.

⚠️ Đã chạy được trên Supabase local (Postgres 17 có `pg_cron`, `pg_net`, Vault). Chưa kiểm trên project free
tier thật (PLAN P0.5).

**Contract `extract-receipt`:**

```jsonc
// POST /functions/v1/extract-receipt   (Authorization: Bearer <user JWT>)
{ "attachmentId": "uuid", "kindHint": "receipt" | "transfer_slip" | null }

// 200
{
  "extractionId": "uuid",
  "kind": "receipt",
  "draft": {
    "amount": 152000,                 // VND, integer
    "occurredOn": "2026-11-24",
    "occurredAt": "2026-11-24T18:42:00+07:00",   // null nếu không có giờ
    "merchantName": "WinMart Cầu Giấy",
    "counterparty": null,             // người nhận, chỉ có ở transfer_slip
    "accountLast4": null,             // chỉ 4 số cuối
    "note": "...",                    // nội dung CK nếu có
    "suggestedCategoryId": "uuid",
    "items": [ { "name": "Sữa TH 1L", "quantity": 2, "unitPrice": 32000 } ]
  },
  "lowConfidence": ["occurredAt"]     // trường cần người dùng chú ý — F1.2 AC5
}

// 401 { "error": "unauthorized" }
// 403 { "error": "consent_required" }                                         — F1.2 AC2
// 404 { "error": "not_found" }           không phải thành viên sổ / ảnh chưa upload
// 422 { "error": "unreadable", "message": "Ảnh quá mờ, không đọc được chữ" }   — F1.2 AC6, cả khi JSON hỏng 2 lần
// 429 { "error": "ai_quota" }            quá AI_DAILY_QUOTA (mặc định 30) lượt / ngày — PLAN R2
// 502 { "error": "ai_error" } · 503 { "error": "ai_unavailable" }  lỗi phía OpenAI → app cho nhập tay
// kindHint = null: AI tự nhận hóa đơn hay bill (F1.2 AC1)
```

---

## 6. Thuật toán và luồng chính

### 6.1 Trích xuất ảnh (F1.2)

```mermaid
sequenceDiagram
  actor U as Người dùng
  participant A as App
  participant S as Storage
  participant F as extract-receipt
  participant L as OpenAI
  participant D as Postgres

  U->>A: Chụp / chọn ảnh
  A->>A: Thu nhỏ, nén JPEG
  A->>D: INSERT attachments (transaction_id = null)
  A->>S: Upload <ledger>/<attachment>.jpg
  A->>F: { attachmentId, kindHint }
  F->>D: Đọc attachment bằng JWT người gọi (RLS: is_member)
  F->>D: ai_consent_at? ai_extractions_today < quota?
  alt chưa đồng ý / hết lượt
    F-->>A: 403 consent_required / 429 ai_quota
  end
  F->>S: Tải ảnh (service role)
  F->>L: Ảnh + prompt + JSON schema (Structured Outputs)
  alt JSON hỏng
    F->>L: Thử lại 1 lần
  end
  L-->>F: JSON
  alt readable = false hoặc JSON vẫn hỏng
    F->>D: INSERT extractions (status unreadable / error)
    F-->>A: 422 unreadable → app mở form nhập tay, giữ ảnh
  end
  F->>F: Validate, che số TK, gợi ý danh mục (6.2)
  F->>D: INSERT extractions (status ok, latency_ms)
  F-->>A: draft + lowConfidence
  A->>U: Màn xác nhận (BR-3)
  U->>A: Sửa, bấm Lưu
  A->>D: INSERT transactions + items, UPDATE attachments.transaction_id
```

Kiểm tra trong function trước khi trả về:

- `amount` là số nguyên > 0; với hóa đơn, nếu có `items` mà tổng items lệch `amount` > 5% → thêm
  `amount` vào `lowConfidence`.
- `occurredOn` parse được và không ở tương lai, không quá 1 năm trước → ngược lại đưa vào
  `lowConfidence`.
- Che số tài khoản: mọi chuỗi ≥ 6 chữ số liên tiếp trong `counterparty`, `note` được thay bằng
  `••••` + 4 số cuối; `accountLast4` chỉ giữ 4 ký tự (F1.2 AC4).
- LLM trả JSON hỏng → thử lại 1 lần → vẫn hỏng thì trả `422`.

Ảnh có attachment nhưng người dùng bỏ ngang không lưu: `cleanup-attachments` dọn sau 24 giờ
(`transaction_id is null`).

### 6.1b Mời thành viên và đồng bộ quỹ chung (F3.1, F3.3)

```mermaid
sequenceDiagram
  actor A as Chủ quỹ (máy A)
  actor B as Thành viên (máy B)
  participant D as Postgres

  A->>D: rpc create_invite(ledger)
  D-->>A: mã 8 ký tự, hết hạn sau 7 ngày
  A->>B: Chia sẻ mã / link qlct://invite/MÃ (Zalo, Messenger…)
  B->>D: rpc accept_invite(MÃ)
  D-->>B: ledger_id (thêm ledger_members role member)
  B->>D: INSERT transactions (contribution 2.000.000)
  D->>D: tx_validate, tx_notify_members → notifications cho A
  loop mỗi 5 giây khi màn quỹ đang mở (DESIGN 3.4)
    A->>D: GET transactions?select=updated_at&order=updated_at.desc&limit=1
    alt updated_at mới hơn lần trước
      A->>D: tải lại số dư + member_summary + danh sách
    end
  end
  A->>D: PATCH transactions?id=…&version=eq.N (sửa)
  alt 0 dòng (B vừa sửa trước)
    D-->>A: [] → "đã được người khác cập nhật", tải lại
  end
```

### 6.2 Phân loại danh mục (F1.4)

Thứ tự, dừng ở bước đầu tiên có kết quả:

1. `category_rules` của người dùng, loại `merchant` khớp `normalized(merchant_name)`.
2. `category_rules` loại `keyword` có `pattern` nằm trong `normalized(note + merchant_name)`.
3. Từ điển mặc định trong code (ví dụ `ca phe|tra sua|pho|com|bun` → Ăn uống; `grab|xang|gui xe|be`
   → Đi lại; `dien|nuoc|internet|evn` → Sinh hoạt; `shopee|lazada|tiki` → Mua sắm).
4. Nếu đi từ ảnh: dùng danh mục LLM đã gợi ý trong cùng lần gọi (không tốn thêm lượt). Nhập tay mà không
   khớp gì → để "Khác", không gọi AI.

Học (F1.4 AC2): người dùng đổi danh mục so với gợi ý → app upsert một `category_rules` loại `merchant`
nếu có tên cửa hàng, ngược lại loại `keyword` với từ đầu tiên có nghĩa của ghi chú.

Bước 1–3 chạy được cả trên app (gợi ý tức thì khi gõ) và trong Edge Function — từ điển mặc định để ở
một file JSON dùng chung.

### 6.3 Bất thường và dự báo

**Chi tiêu bất thường** (F5.1b, F4.4) — modified z-score theo từng danh mục, trên các khoản chi 90 ngày
gần nhất của chính sổ đó, không tính giao dịch đang xét:

```text
n < 5                        → không đánh giá (F5.1b AC2)
m  = median(amounts)
MAD = median(|x - m|)
MAD > 0:  z = 0.6745 · (amount - m) / MAD ;  bất thường nếu z > 3.5
MAD = 0:  bất thường nếu amount > 3 · m
và luôn yêu cầu amount ≥ 100.000 đ ⚠️   (tránh báo vì ly trà đá 10k thành 30k)
lý do   = "cao gấp {round(amount / m, 1)} lần mức thường chi cho {category}"
```

- **Vì sao median / MAD thay vì trung bình / độ lệch chuẩn:** chính các giao dịch bất thường kéo trung
  bình và độ lệch chuẩn lên, làm chúng tự che nhau. Median ít bị ảnh hưởng.
- Ngưỡng 3.5 là giá trị thường dùng cho modified z-score; tinh chỉnh trên dữ liệu mẫu để đạt F5.1b AC3.

**Dự báo** (F4.5) — chỉ dùng các tháng đã kết thúc:

```text
≥ 3 tháng:  mid = (3·T₋₁ + 2·T₋₂ + 1·T₋₃) / 6      (trung bình trượt có trọng số)
2 tháng:    mid = (T₋₁ + T₋₂) / 2
khoảng:     mid ± stddev(tối đa 6 tháng gần nhất);  chỉ 2 tháng → mid ± 20% ⚠️
< 2 tháng:  "Cần ít nhất 2 tháng dữ liệu" (F4.5 AC2)
```

Chọn cách đơn giản có chủ đích: giải thích được trong báo cáo bằng một công thức, và với vài tháng dữ
liệu thì mô hình phức tạp hơn không chính xác hơn.

### 6.4 Nhận xét AI (F2.1, F2.2, F4.4)

1. `monthly-insight(ledger, month)` gọi các RPC ở 5.2 → gom thành object `stats`.
2. `data_hash = sha256(stats)`. Đã có `insights` cùng `(ledger, month, data_hash)` → trả luôn (F4.4 AC3).
3. Dưới 10 giao dịch → trả "Chưa đủ dữ liệu" (F4.4 AC4), không gọi AI.
4. Gửi `stats` cho LLM với chỉ dẫn: chỉ dùng số có trong dữ liệu, ≤ 150 từ, tiếng Việt, cuối cùng là
   1–3 đề xuất dạng JSON `{ categoryId, suggestedBudget, reason }` (F2.2 AC1).
5. **Kiểm số:** tách mọi con số trong văn bản trả về, mỗi số phải khớp (sau khi chuẩn hoá đơn vị
   "1,8 triệu" = 1800000, "%" làm tròn 0 chữ số) với một giá trị trong `stats`. Có số lạ → thử lại 1
   lần → vẫn lạ thì dùng văn bản mẫu điền từ `stats` (F4.4 AC2).
6. Lưu `insights`.

### 6.5 So sánh giá và lộ trình (F2.3–F2.5)

**So sánh giá:** `price_observations` khớp `normalized_name` chứa từ khoá tìm kiếm; mỗi cửa hàng lấy
giá mới nhất; sắp tăng dần; `observed_on` > 90 ngày → cờ "có thể đã thay đổi" (F2.3 AC3).

**Lộ trình** — `ShoppingOptimizer`, Java thuần, không phụ thuộc Android:

```text
Đầu vào: items (≤ 10), vị trí xuất phát o, costPerKm, tốc độ trung bình ⚠️ 25 km/h
1. Ứng viên = 8 cửa hàng gần o nhất có bán ít nhất 1 món trong items.
2. Với mỗi tập con S, |S| ∈ {1, 2, 3}:
     mỗi món gán cho cửa hàng rẻ nhất trong S có bán món đó
     món không cửa hàng nào trong S bán → S thiếu món
     route = hoán vị của S có quãng đường o → … → o nhỏ nhất   (đi rồi về ⚠️)
     km    = Σ haversine × 1.3
     cost  = Σ giá món + km × costPerKm
     time  = km / tốc độ + 10 phút × |S|   (thời gian mua ở mỗi cửa hàng ⚠️)
3. Ưu tiên tập phủ đủ món; nếu không tập nào phủ đủ → phủ nhiều món nhất, liệt kê món thiếu (F2.4 AC4).
4. Trả top 3 theo tiêu chí người dùng chọn (cost hoặc time — F2.4 AC3),
   luôn kèm phương án 1 cửa hàng tốt nhất nếu có cửa hàng bán đủ (F2.5 AC1).
5. savings = cost(phương án 1 cửa hàng tốt nhất) − cost(phương án tốt nhất) (F2.5 AC2).
```

Độ phức tạp: C(8,1) + C(8,2) + C(8,3) = 92 tập con, mỗi tập ≤ 3! = 6 hoán vị → vài trăm phép tính.

---

## 7. Thông báo (F5.1a, F5.2)

- `evaluate_budget(tx)`: tính tổng chi tháng của danh mục (và tổng) sau giao dịch; nếu vượt 80% / 100%
  → `INSERT … ON CONFLICT (dedupe_key) DO NOTHING`.
- `dispatch-notification`: đọc `notify_prefs` của người nhận; gửi FCM tới mọi `device_tokens` của họ;
  với `budget_100` và `monthly_digest` gửi thêm email nếu bật. Ghi `pushed_at` / `emailed_at`. Token FCM
  không còn hợp lệ → xoá khỏi `device_tokens`.
- App đăng ký token FCM sau khi đăng nhập và mỗi khi token đổi (`onNewToken`); Android 13+ xin quyền
  `POST_NOTIFICATIONS` ở lần đầu đặt ngân sách, không xin ngay lúc mở app.
- Email: **Brevo** (free tier, chỉ cần xác minh một địa chỉ người gửi, không cần tên miền riêng); local dùng
  `EMAIL_PROVIDER=log` chỉ in ra log. Key ở Edge Function secrets.

---

## 8. Repo

```text
app/                    project Android
supabase/
  migrations/           *.sql — schema, RLS, trigger, RPC (đánh số theo thời gian)
  functions/
    _shared/            ai.ts (OpenAI + bản giả), receipt.ts, categorize.ts, numbers.ts, insight.ts, fcm.ts, email.ts
                        assets/category_keywords.json — từ điển dùng chung với app (Gradle assets)
    extract-receipt/  monthly-insight/  dispatch-notification/  cleanup-attachments/
  seed.sql              chỉ local: secret Vault
  seed_sample_prices.sql  cửa hàng + bảng giá MẪU (danh mục mặc định nằm trong migration)
scripts/                seed-demo.mjs (3 tháng giao dịch + 5 bất thường + quỹ chung — PLAN DoD 5),
                        test-rls.mjs, test-functions.mjs
spike/ocr/              run.mjs + labels.example.json (ảnh thật bị .gitignore)
docs/                   PLAN, REQUIREMENTS, DESIGN, ANALYSIS, TEST-CASES, BAO-CAO, screenshots/
.github/workflows/      ci.yml — test Android + APK, test Deno, test database
```

---

## 9. Kiểm thử

| Tầng | Cách | Bao phủ |
|---|---|---|
| Java thuần (42 test) | JUnit 4 + Mockito | `Money`, chuẩn hoá tiếng Việt, phân loại 6.2 + bộ 50 giao dịch có nhãn, `ShoppingOptimizer` 6.5, `GeoParser`, dịch lỗi, cú pháp lọc PostgREST |
| Remote | MockWebServer | Đọc / ghi snake_case, xung đột version, làm mới token khi `401`, hết phiên khi refresh token hỏng |
| Database (60 kiểm tra) | `scripts/test-rls.mjs`: 3 user A, B, C gọi API bằng JWT của từng người | RLS, trigger lịch sử, quỹ chung, ngân sách + cảnh báo, Storage, xoá tài khoản |
| Edge Function — đơn vị (27 test) | Deno test với `ai.ts` giả / `fetch` giả | Validate, che số TK, phân loại, kiểm số 6.4 bước 5, thử lại + mã lỗi OpenAI |
| Edge Function — tích hợp (27 kiểm tra) | `scripts/test-functions.mjs` trên Supabase local, `AI_PROVIDER=fake` | Mọi mã lỗi của `extract-receipt`, quota, cache nhận xét, phát hiện bất thường trên dữ liệu demo, dọn ảnh |
| Độ chính xác AI | Chạy lại bộ ảnh spike | F1.2 AC8 |
| Thủ công trên máy thật | Redmi Note 8 (Android 11) qua `adb reverse` | Bảng test case ở [`TEST-CASES.md`](TEST-CASES.md), ảnh ở `docs/screenshots/` |

---

## 10. Câu hỏi mở về thiết kế

- ✅ Free tier Supabase (tra tài liệu Supabase 2026-10-20, PLAN P0.5):
  - **500.000 lượt gọi Edge Function / tháng.** Mỗi lần quét = 1 lượt, mỗi thông báo = 1 lượt
    `dispatch-notification`; demo dùng chưa tới 1%. Vượt quota trên gói free thì không bị tính tiền mà bị
    cảnh báo, sau đó có thể bị hạn chế (API trả 402).
  - **Mỗi request: 2 giây CPU, 150 giây thời gian chạy.** Thời gian chờ OpenAI không tính vào CPU. Mã hoá ảnh
    500 KB sang base64 (`base64FromBytes`) đo được ~0,1 giây CPU → đủ.
  - **`pg_cron`, `pg_net`:** tài liệu không giới hạn theo gói. Migration `000600` tạo hai extension này, nên
    nếu project thật không có thì `db push` trong `scripts/deploy-supabase.mjs` sẽ báo lỗi ngay.
  - **Tạm dừng sau 1 tuần không hoạt động**, tối đa 2 project free đang chạy (project đã tạm dừng không tính).
    → Rủi ro R3: mở dashboard trước buổi demo; script deploy báo khi project đang tạm dừng.
- ❓ Model OpenAI cụ thể cho đọc ảnh và viết nhận xét (D6) — chọn theo kết quả spike (PLAN P0.4).
- ❓ Có cần đăng nhập Google (F0.1) không — thêm việc cấu hình OAuth; chỉ làm nếu kịp.
