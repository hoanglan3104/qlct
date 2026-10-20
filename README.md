# Quản lý chi tiêu (QLCT)

App Android quản lý thu chi cá nhân và quỹ chung, có AI đọc hóa đơn, phân tích chi tiêu và gợi ý nơi mua rẻ.
Bài tập lớn — app viết bằng **Java** (XML View, MVVM, Hilt, Retrofit), backend là **Supabase**
(Postgres + RLS + Edge Functions), AI dùng **OpenAI API**.

| Tài liệu | Nội dung |
|---|---|
| [docs/REQUIREMENTS.md](docs/REQUIREMENTS.md) | Hệ thống phải làm gì: yêu cầu chức năng kèm tiêu chí nghiệm thu, yêu cầu phi chức năng |
| [docs/DESIGN.md](docs/DESIGN.md) | Làm thế nào: kiến trúc, quyết định thiết kế, ERD, phân quyền, API, thuật toán |
| [docs/PLAN.md](docs/PLAN.md) | Làm theo thứ tự nào: các phase, task, rủi ro, kịch bản demo |

## Cấu trúc repo

```text
app/                    App Android (Java). Mã nguồn: app/src/main/java/vn/linhdo/qlct/
supabase/
  migrations/           Schema, RLS, trigger, RPC — áp theo thứ tự tên file
  functions/            Edge Functions (TypeScript/Deno): extract-receipt, monthly-insight,
                        dispatch-notification, cleanup-attachments; _shared/ là code dùng chung + unit test
  seed.sql              Chỉ cho local: secret Vault để database gọi được Edge Function
  seed_sample_prices.sql  Cửa hàng + bảng giá MẪU cho demo so sánh giá
scripts/                seed-demo.mjs (dữ liệu demo), seed-perf.mjs (2.000 giao dịch), test-rls.mjs, test-functions.mjs
spike/ocr/              Script đo độ chính xác đọc hóa đơn của các model OpenAI (PLAN Phase 0)
.github/workflows/      CI: test Android + build APK, test Edge Function, test database
```

## Cần cài

- JDK 17 trở lên, Android SDK (compileSdk 36). Android Studio là cách nhanh nhất để có cả hai.
- Node.js 20 trở lên. `npm install` sẽ cài sẵn Supabase CLI và Deno vào `node_modules/`.
- Docker (để chạy Supabase local).

## Chạy backend trên máy (Supabase local)

```bash
npm install
```

```bash
npm run db:start
```

Lệnh trên in ra `API_URL`, `ANON_KEY`, `SERVICE_ROLE_KEY`. Database được tạo từ `supabase/migrations/` và
`seed*.sql`. Muốn tạo lại từ đầu thì chạy `npm run db:reset`.

Tạo file secret cho Edge Function rồi chạy chúng:

```bash
cp supabase/functions/.env.example supabase/functions/.env
```

Sửa `supabase/functions/.env`: dev không có key OpenAI thì để `AI_PROVIDER=fake` (AI trả kết quả mẫu cố định);
có key thì đặt `AI_PROVIDER=openai`, `OPENAI_API_KEY`, `OPENAI_MODEL_VISION`, `OPENAI_MODEL_TEXT`.

```bash
npm run functions:serve
```

Nạp dữ liệu demo — 3 tháng giao dịch có 5 khoản chi bất thường cài sẵn, quỹ chung 2 người, ngân sách:

```bash
npm run db:seed-demo
```

Tài khoản demo local: `demo.an@qlct.local` (chủ quỹ) và `demo.binh@qlct.local` (thành viên), mật khẩu mặc định
`demo1234` (đặt `DEMO_PASSWORD` để đổi). Chỉ dùng cho local; trên project thật hãy đặt mật khẩu khác.

Đo hiệu năng danh sách (NFR-3): `node scripts/seed-perf.mjs` tạo tài khoản `demo.nhieu@qlct.local` với 2.000
giao dịch trong 365 ngày.

## Chạy app trên điện thoại thật

1. Tạo `local.properties` ở thư mục gốc (file này không commit):

   ```properties
   sdk.dir=/đường/dẫn/tới/Android/Sdk
   SUPABASE_URL=http://127.0.0.1:54321
   SUPABASE_ANON_KEY=<ANON_KEY in ra từ npm run db:start>
   ```

2. Bật gỡ lỗi USB hoặc gỡ lỗi không dây trên điện thoại, kiểm tra `adb devices` thấy máy.
3. Cho điện thoại gọi Supabase trên máy tính qua `127.0.0.1`:

   ```bash
   adb reverse tcp:54321 tcp:54321
   ```

4. Build và cài:

   ```bash
   ./gradlew installDebug
   ```

APK nằm ở `app/build/outputs/apk/debug/app-debug.apk`. Bản release (`./gradlew assembleRelease`) ký bằng debug key
để cài thẳng lên máy — đủ cho bài tập lớn, không dùng để lên Google Play.

**Push notification (không bắt buộc):** tạo project Firebase, thêm app Android `vn.linhdo.qlct`, tải
`google-services.json` vào `app/` (đã có trong `.gitignore`). Không có file này app vẫn chạy, thông báo vẫn xem được
trong app, chỉ không có push. Phía server: tải service account JSON của project Firebase, đặt nguyên nội dung (một dòng)
vào `FIREBASE_SERVICE_ACCOUNT` trong `supabase/functions/.env`.

## Kiểm thử

```bash
./gradlew testDebugUnitTest
```

```bash
npm run test:all
```

`test:all` gồm unit test Edge Function (Deno), `test:rls` (phân quyền + trigger, tạo người dùng mới mỗi lần chạy) và
`test:integration` (gọi thật các Edge Function, cần `npm run functions:serve` với `AI_PROVIDER=fake` và đã
`npm run db:seed-demo`).

## Spike đọc hóa đơn (PLAN Phase 0)

1. Chụp ≥ 15 hóa đơn và ≥ 15 bill chuyển khoản, **che số tài khoản**, đặt vào `spike/ocr/images/`
   (thư mục bị `.gitignore` vì ảnh thật có thông tin cá nhân).
2. Copy `spike/ocr/labels.example.json` thành `spike/ocr/labels.json` và ghi đáp án đúng cho từng ảnh.
3. Chạy với hai model OpenAI có vision (một nhỏ, một lớn), kèm giá để tính chi phí:

   ```bash
   OPENAI_API_KEY=... MODELS=<model-nho>,<model-lon> PRICES='{"<model-nho>":[in,out],"<model-lon>":[in,out]}' npm run spike:ocr
   ```

Bảng kết quả ghi ở `spike/ocr/results/`. Chọn model rẻ nhất đạt cổng (số tiền đúng ≥ 90%, ngày đúng ≥ 85%) và đặt vào
`OPENAI_MODEL_VISION`.

## Đưa backend lên Supabase thật (free tier)

1. Tạo project trên supabase.com, rồi liên kết và đẩy schema:

   ```bash
   npx supabase link --project-ref <project-ref>
   ```

   ```bash
   npx supabase db push
   ```

2. Nạp cửa hàng + bảng giá mẫu: mở SQL Editor của project, dán nội dung `supabase/seed_sample_prices.sql` và chạy.
3. Tạo hai secret Vault để database gọi được Edge Function (SQL Editor). `internal_secret` là một chuỗi ngẫu nhiên dài:

   ```sql
   select vault.create_secret('https://<project-ref>.supabase.co', 'project_url');
   select vault.create_secret('<chuỗi ngẫu nhiên>', 'internal_secret');
   ```

4. Đặt secret cho Edge Function (cùng giá trị `INTERNAL_SECRET` như trên) rồi deploy:

   ```bash
   npx supabase secrets set --env-file supabase/functions/.env.production
   ```

   ```bash
   npx supabase functions deploy
   ```

5. Trong OpenAI dashboard, đặt **budget limit** cho project để không bị tính tiền ngoài dự kiến (PLAN R2).
6. App: đổi `SUPABASE_URL` / `SUPABASE_ANON_KEY` trong `local.properties` sang project thật rồi build lại.
7. Dữ liệu demo trên project thật:

   ```bash
   SUPABASE_URL=... SUPABASE_ANON_KEY=... SUPABASE_SERVICE_ROLE_KEY=... DEMO_PASSWORD=... npm run db:seed-demo
   ```

Lưu ý free tier: project tạm dừng khi lâu không hoạt động — mở dashboard trước buổi demo (PLAN R3).

## Bảo mật

- App chỉ chứa `SUPABASE_URL` và anon key — vốn công khai, bị giới hạn bởi RLS. Key OpenAI, service account FCM,
  key email chỉ nằm ở Supabase secrets (DESIGN D6, NFR-5).
- Không commit: `local.properties`, `app/google-services.json`, `supabase/functions/.env`, ảnh trong `spike/ocr/images/`.
