# Quản lý chi tiêu (QLCT)

App Android quản lý thu chi cá nhân và quỹ chung, có AI đọc hóa đơn, phân tích chi tiêu và gợi ý nơi mua rẻ.
Bài tập lớn — app viết bằng **Java** (XML View, MVVM, Hilt, Retrofit), backend là **Supabase**
(Postgres + RLS + Edge Functions), AI dùng **OpenAI API**.

| Tài liệu | Nội dung |
|---|---|
| [docs/REQUIREMENTS.md](docs/REQUIREMENTS.md) | Hệ thống phải làm gì: yêu cầu chức năng kèm tiêu chí nghiệm thu, yêu cầu phi chức năng |
| [docs/DESIGN.md](docs/DESIGN.md) | Làm thế nào: kiến trúc, quyết định thiết kế, ERD, phân quyền, API, thuật toán |
| [docs/PLAN.md](docs/PLAN.md) | Làm theo thứ tự nào: các phase, task, rủi ro, kịch bản demo |
| [docs/NEW-DESIGN-PLAN.md](docs/NEW-DESIGN-PLAN.md) | Giao diện Nếp mới (nhánh `new-design-update`) nối vào backend: đối chiếu, backend mới, tiến độ |
| [docs/SETUP-PRODUCTION.md](docs/SETUP-PRODUCTION.md) | Đưa backend lên production từ A đến Z: Supabase, AI, Firebase (push), Brevo (email), deploy, kiểm tra, xử lý sự cố |

## Cấu trúc repo

```text
app/                    App Android (Java). Mã nguồn: app/src/main/java/vn/linhdo/qlct/ — giao diện ở nep/,
                        dữ liệu / thuật toán ở core/, data/, domain/, push ở push/
supabase/
  migrations/           Schema, RLS, trigger, RPC — áp theo thứ tự tên file
  functions/            Edge Functions (TypeScript/Deno): extract-receipt, monthly-insight,
                        dispatch-notification, cleanup-attachments; _shared/ là code dùng chung + unit test
  seed.sql              Chỉ cho local: secret Vault để database gọi được Edge Function
  seed_sample_prices.sql  Cửa hàng + bảng giá MẪU cho demo so sánh giá
scripts/                seed-demo.mjs (dữ liệu demo), seed-perf.mjs (2.000 giao dịch), deploy-supabase.mjs, test-rls.mjs, test-functions.mjs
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
có key thì đặt `AI_PROVIDER=openai`, `OPENAI_API_KEY`, `OPENAI_MODEL_VISION`, `OPENAI_MODEL_TEXT` (và `OPENAI_BASE_URL`
nếu dùng endpoint tương thích OpenAI khác OpenAI, ví dụ router hoặc Gemini).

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

**Push notification (không bắt buộc, chi tiết: [SETUP-PRODUCTION bước 4](docs/SETUP-PRODUCTION.md#4-push-firebase-cloud-messaging)):** tạo project Firebase, thêm app Android `vn.linhdo.qlct`, tải
`google-services.json` vào `app/` (đã có trong `.gitignore`). Không có file này app vẫn chạy, thông báo vẫn xem được
trong app, chỉ không có push. Phía server: tải service account JSON của project Firebase, đặt nguyên nội dung (một dòng)
vào `FIREBASE_SERVICE_ACCOUNT` trong `supabase/functions/.env`. Tạo project ở tài khoản Google **không thuộc tổ chức** (Google Workspace / Cloud organization):
tổ chức thường bật chính sách cấm tạo khoá service account. Đổi `google-services.json` thì cài lại APK để app lấy token
FCM mới.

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

Kiểm tra trọn luồng trên project đã deploy, với AI thật (tạo một user tạm rồi xoá): quét ảnh hoá đơn, thông báo vượt
ngân sách qua `pg_net`, nhận xét tháng:

```bash
SUPABASE_URL=... SUPABASE_ANON_KEY=... SUPABASE_SERVICE_ROLE_KEY=... npm run smoke:cloud -- <ảnh-hoá-đơn.jpg>
```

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

Hướng dẫn đầy đủ từng bước: [docs/SETUP-PRODUCTION.md](docs/SETUP-PRODUCTION.md).

1. [Chuẩn bị: công cụ, các tài khoản cần có](docs/SETUP-PRODUCTION.md#1-chuẩn-bị)
2. [Supabase: tài khoản và đăng nhập CLI](docs/SETUP-PRODUCTION.md#2-supabase-tài-khoản-và-cli)
3. [AI: OpenAI hoặc endpoint tương thích (key, model, budget)](docs/SETUP-PRODUCTION.md#3-ai-openai-hoặc-endpoint-tương-thích)
4. [Push: tạo project Firebase, `google-services.json`, service account](docs/SETUP-PRODUCTION.md#4-push-firebase-cloud-messaging)
5. [Email: Brevo (người gửi, API key, `EMAIL_PROVIDER=brevo`)](docs/SETUP-PRODUCTION.md#5-email-brevo)
6. [Điền `supabase/functions/.env.production` (bảng biến)](docs/SETUP-PRODUCTION.md#6-điền-envproduction)
7. [Chạy script deploy và các tham số](docs/SETUP-PRODUCTION.md#7-chạy-script-deploy)
8. [Trỏ app sang project thật, build và cài APK](docs/SETUP-PRODUCTION.md#8-trỏ-app-sang-project-thật-và-build-apk)
9. [Dữ liệu demo trên project thật](docs/SETUP-PRODUCTION.md#9-dữ-liệu-demo)
10. [Kiểm tra sau khi deploy: trọn luồng AI, push, email](docs/SETUP-PRODUCTION.md#10-kiểm-tra-sau-khi-deploy)
11. [Vận hành: lịch `pg_cron`, migration mới, đổi secret, project bị tạm dừng](docs/SETUP-PRODUCTION.md#11-vận-hành-và-cập-nhật)
12. [Xử lý sự cố thường gặp](docs/SETUP-PRODUCTION.md#12-xử-lý-sự-cố)
13. [Bảo mật và xoay khoá](docs/SETUP-PRODUCTION.md#13-bảo-mật)

Tóm tắt:

Script `scripts/deploy-supabase.mjs` làm hết, chạy lại được nhiều lần, **không cần Docker** (Docker chỉ cần cho
Supabase local). Phần **bạn phải tự làm** là tài khoản và key:

1. Đăng ký supabase.com, rồi đăng nhập CLI (mở trình duyệt):

   ```bash
   npx supabase login
   ```

2. Chạy script lần đầu — nó tạo `supabase/functions/.env.production` (không commit, `INTERNAL_SECRET` sinh sẵn)
   rồi dừng lại:

   ```bash
   npm run deploy:supabase
   ```

3. Điền `OPENAI_API_KEY`, `OPENAI_MODEL_VISION`, `OPENAI_MODEL_TEXT` vào file đó (dùng endpoint khác OpenAI thì thêm
   `OPENAI_BASE_URL`, phải truy cập được từ Internet vì Edge Function chạy trên cloud). Tuỳ chọn: `FIREBASE_SERVICE_ACCOUNT` (push) và `EMAIL_PROVIDER=brevo` +
   `BREVO_API_KEY`, `EMAIL_FROM` (email; địa chỉ người gửi phải xác minh trên Brevo, tạo API key cần xác minh số điện thoại,
   chỉ cần quyền Transactional email). Để trống thì push tắt, không gửi email.
4. Chạy lại, thêm `--app` để ghi URL + anon key của project vào `local.properties` (giá trị local cũ được giữ lại
   dạng comment), rồi build lại app:

   ```bash
   npm run deploy:supabase -- --app
   ```

Script lần lượt: tạo project `qlct` ở Singapore (`--ref <project-ref>` để dùng project có sẵn, `--name`, `--region`,
`--org` để đổi) → `link` → `db push` → `config push` (cấu hình auth trong `supabase/config.toml`, quan trọng nhất là
tắt xác nhận email) → nạp `seed_sample_prices.sql` → tạo / cập nhật secret Vault `project_url`, `internal_secret` →
`secrets set` → `functions deploy` → gọi thử REST và Edge Function. Mật khẩu database sinh ngẫu nhiên, lưu ở
`supabase/.deploy.local.json` (không commit). `--dry-run` chỉ in các bước.

Không dùng `db push --include-seed`: `supabase/seed.sql` chứa secret Vault của máy local (`http://kong:8000`),
đẩy lên project thật thì database sẽ gọi Edge Function sai địa chỉ.

Dữ liệu demo trên project thật (dùng mật khẩu riêng, không dùng `demo1234`):

```bash
DEMO_PASSWORD=<mật khẩu riêng> npm run deploy:supabase -- --seed-demo
```

Trước buổi demo:

- Đặt **budget limit** cho project trong OpenAI dashboard (PLAN R2).
- Free tier tạm dừng project khi lâu không hoạt động — mở dashboard, bấm Restore nếu cần (PLAN R3). Script cũng báo
  khi project đang tạm dừng.

## Bảo mật

- App chỉ chứa `SUPABASE_URL` và anon key — vốn công khai, bị giới hạn bởi RLS. Key OpenAI, service account FCM,
  key email chỉ nằm ở Supabase secrets (DESIGN D6, NFR-5).
- Không commit: `local.properties`, `app/google-services.json`, `supabase/functions/.env`, ảnh trong `spike/ocr/images/`.
