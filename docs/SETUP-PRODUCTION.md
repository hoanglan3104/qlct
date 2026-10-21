# Đưa backend lên production (từ A đến Z)

Hướng dẫn dựng backend thật cho app QLCT trên free tier: Supabase (database, auth, Edge Function), AI qua OpenAI
hoặc endpoint tương thích, push qua Firebase Cloud Messaging, email qua Brevo. Làm theo thứ tự từ bước 1 đến bước 10;
mỗi bước ghi rõ việc **bạn phải tự làm** (tài khoản, key) và việc script làm thay.

Chạy backend trên máy (Supabase local, Docker) xem [README](../README.md#chạy-backend-trên-máy-supabase-local).
Kiến trúc và lý do chọn dịch vụ: [DESIGN](DESIGN.md) (D6 AI, D9 thông báo, mục 7 push / email).

## Mục lục

1. [Chuẩn bị](#1-chuẩn-bị)
2. [Supabase: tài khoản và CLI](#2-supabase-tài-khoản-và-cli)
3. [AI: OpenAI hoặc endpoint tương thích](#3-ai-openai-hoặc-endpoint-tương-thích)
4. [Push: Firebase Cloud Messaging](#4-push-firebase-cloud-messaging)
5. [Email: Brevo](#5-email-brevo)
6. [Điền `.env.production`](#6-điền-envproduction)
7. [Chạy script deploy](#7-chạy-script-deploy)
8. [Trỏ app sang project thật và build APK](#8-trỏ-app-sang-project-thật-và-build-apk)
9. [Dữ liệu demo](#9-dữ-liệu-demo)
10. [Kiểm tra sau khi deploy](#10-kiểm-tra-sau-khi-deploy)
11. [Vận hành và cập nhật](#11-vận-hành-và-cập-nhật)
12. [Xử lý sự cố](#12-xử-lý-sự-cố)
13. [Bảo mật](#13-bảo-mật)

---

## 1. Chuẩn bị

Cài trên máy:

- Node.js 20 trở lên. `npm install` ở thư mục gốc cài sẵn Supabase CLI và Deno vào `node_modules/`.
- JDK 17 và Android SDK (compileSdk 36) để build app. **Không cần Docker** cho production (Docker chỉ cho Supabase local).

```bash
npm install
```

Tài khoản cần có (đều có gói miễn phí):

| Dịch vụ | Dùng cho | Bắt buộc? |
|---|---|---|
| [supabase.com](https://supabase.com) | Database, đăng nhập, Edge Function, lịch chạy (`pg_cron`) | Có |
| OpenAI (hoặc endpoint tương thích OpenAI) | Đọc hoá đơn, nhận xét tháng | Có (hoặc `AI_PROVIDER=fake` để demo không AI) |
| [Firebase](https://console.firebase.google.com) | Push lên điện thoại | Không — thiếu thì vẫn có thông báo trong app |
| [Brevo](https://www.brevo.com) | Email vượt ngân sách, tóm tắt tháng | Không — thiếu thì không gửi email |

## 2. Supabase: tài khoản và CLI

1. Đăng ký supabase.com (đăng nhập bằng GitHub là nhanh nhất).
2. Đăng nhập CLI; lệnh mở trình duyệt để xác nhận:

   ```bash
   npx supabase login
   ```

Không cần tự tạo project trên dashboard: script ở [bước 7](#7-chạy-script-deploy) tạo project `qlct` ở Singapore
(`ap-southeast-1`). Đã có project thì truyền `--ref <project-ref>` (ref là phần `xxxx` trong `https://xxxx.supabase.co`).

## 3. AI: OpenAI hoặc endpoint tương thích

Cần 3 giá trị:

- `OPENAI_API_KEY`: key của OpenAI (platform.openai.com → API keys) hoặc của endpoint tương thích.
- `OPENAI_MODEL_VISION`: model đọc ảnh hoá đơn. `OPENAI_MODEL_TEXT`: model viết nhận xét tháng. Code **không đặt
  model mặc định** (DESIGN D6) — chọn theo spike đọc hoá đơn ([README](../README.md#spike-đọc-hóa-đơn-plan-phase-0)).
- `OPENAI_BASE_URL` (chỉ khi không dùng OpenAI): URL gốc `…/v1` của endpoint tương thích (router, Gemini…). Edge
  Function chạy trên cloud nên URL này **phải truy cập được từ Internet**, không dùng `localhost` hay IP nội bộ.

Endpoint tương thích có thể bỏ qua `response_format`; code đã ghi schema JSON vào prompt và kiểm tra kết quả trả về,
nên vẫn chạy được.

`AI_DAILY_QUOTA` (mặc định 30) giới hạn số lần gọi AI mỗi người mỗi ngày. Trước buổi demo, đặt **budget limit** trong
dashboard OpenAI (PLAN R2).

## 4. Push: Firebase Cloud Messaging

Bỏ qua bước này nếu không cần push: app vẫn chạy, thông báo vẫn có trong màn Thông báo.

1. Vào [Firebase console](https://console.firebase.google.com) bằng tài khoản Google **cá nhân, không thuộc tổ chức**
   (Google Workspace / Cloud organization). Tổ chức thường bật chính sách *Disable service account key creation*, khi
   đó bước 4 báo "Key creation is not allowed on this service account".
2. **Create a new Firebase project** → tên `qlct` → có thể tắt Gemini và Google Analytics (FCM không cần) → Create.
   Gói Spark (miễn phí) là đủ.
3. **Add app → Android**, package name `vn.linhdo.qlct` → Register app → tải `google-services.json` và đặt vào
   `app/google-services.json` (đã có trong `.gitignore`). Bỏ qua các bước "Add Firebase SDK": project đã cấu hình
   sẵn, Gradle tự bật FCM khi thấy file này.
4. **Project settings → Service accounts → Generate new private key** → tải file JSON. Đây là **bí mật**: không
   commit, không gửi qua chat. Có thể cất ở `supabase/.firebase-service-account.json` (đã gitignore).
5. Đưa nguyên nội dung file JSON vào `FIREBASE_SERVICE_ACCOUNT` ở [bước 6](#6-điền-envproduction), viết trên
   **một dòng** và bọc trong dấu nháy đơn. Lệnh sau ghi thẳng vào file, không in khoá ra màn hình:

   ```bash
   python3 -c "import json,re; k=json.dumps(json.load(open('supabase/.firebase-service-account.json')),separators=(',',':')); p='supabase/functions/.env.production'; t=open(p).read(); open(p,'w').write(re.sub(r'^FIREBASE_SERVICE_ACCOUNT=.*$', lambda m: \"FIREBASE_SERVICE_ACCOUNT='\"+k+\"'\", t, flags=re.M))"
   ```

Đổi `google-services.json` (ví dụ chuyển sang project Firebase khác) thì **cài lại APK** để app lấy token FCM mới;
token cũ vẫn được FCM nhận (HTTP 200) nhưng không tới máy.

## 5. Email: Brevo

Bỏ qua nếu không cần email. Gói miễn phí gửi 300 email / ngày.

1. Đăng ký [brevo.com](https://www.brevo.com). Địa chỉ dùng để đăng ký thường đã là người gửi được xác minh; muốn dùng
   địa chỉ khác thì vào **Senders, Domains & Dedicated IPs → Add sender** và bấm link xác minh trong email.
2. **SMTP & API → API keys → Generate API key**. Lần đầu Brevo bắt **xác minh số điện thoại** (mã SMS).
   - Access: **Restricted**, chỉ đặt *Transactional email* = **All**, các quyền khác để None.
   - Khoá chỉ hiện **một lần**: bấm copy rồi dán ngay vào `BREVO_API_KEY` ở [bước 6](#6-điền-envproduction).
3. `EMAIL_FROM` = địa chỉ người gửi đã xác minh; `EMAIL_FROM_NAME` = tên hiển thị (mặc định "Quản lý chi tiêu").
4. `EMAIL_PROVIDER` phải là `brevo`. Giá trị `log` chỉ in email ra log (dành cho local), có khoá Brevo cũng không gửi.

Gửi từ địa chỉ Gmail / Yahoo (freemail): Brevo tự đổi người gửi hiển thị sang `…@<số>.brevosend.com` để qua được DMARC;
email vẫn tới nơi. Muốn giữ đúng địa chỉ thì xác thực một tên miền riêng (DKIM / DMARC) trong Brevo.

## 6. Điền `.env.production`

Chạy script lần đầu: nó tạo `supabase/functions/.env.production` (quyền 600, không commit) với `INTERNAL_SECRET`
sinh ngẫu nhiên, `AI_PROVIDER=openai`, `EMAIL_PROVIDER=brevo`, rồi dừng lại để bạn điền:

```bash
npm run deploy:supabase
```

| Biến | Bắt buộc | Lấy ở đâu |
|---|---|---|
| `INTERNAL_SECRET` | Có | Script tự sinh; database dùng để gọi Edge Function |
| `AI_PROVIDER` | Có | `openai` (thật) hoặc `fake` (AI giả, chỉ để demo) |
| `OPENAI_API_KEY`, `OPENAI_MODEL_VISION`, `OPENAI_MODEL_TEXT` | Có khi `AI_PROVIDER=openai` | [Bước 3](#3-ai-openai-hoặc-endpoint-tương-thích) |
| `OPENAI_BASE_URL` | Không | [Bước 3](#3-ai-openai-hoặc-endpoint-tương-thích), chỉ khi không dùng OpenAI |
| `AI_DAILY_QUOTA` | Không | Mặc định 30 lần / người / ngày |
| `FIREBASE_SERVICE_ACCOUNT` | Không | [Bước 4](#4-push-firebase-cloud-messaging) |
| `EMAIL_PROVIDER`, `BREVO_API_KEY`, `EMAIL_FROM`, `EMAIL_FROM_NAME` | Không | [Bước 5](#5-email-brevo) |

Script dừng và báo lỗi nếu thiếu biến bắt buộc; thiếu push / email thì chỉ cảnh báo.

## 7. Chạy script deploy

```bash
npm run deploy:supabase
```

[`scripts/deploy-supabase.mjs`](../scripts/deploy-supabase.mjs) chạy lại được nhiều lần (bước nào đã xong thì làm lại
cũng không hỏng). Lần lượt:

1. Tạo project `qlct` (hoặc dùng `--ref`), chờ project sẵn sàng, `link`.
2. `db push`: áp toàn bộ `supabase/migrations/` (schema, RLS, trigger, RPC, lịch `pg_cron`).
3. `config push`: cấu hình auth trong `supabase/config.toml` (quan trọng nhất: tắt xác nhận email).
4. Nạp cửa hàng và bảng giá mẫu (`supabase/seed_sample_prices.sql`).
5. Tạo / cập nhật secret Vault `project_url`, `internal_secret` để database gọi Edge Function qua `pg_net`.
6. `secrets set` các biến ở [bước 6](#6-điền-envproduction).
7. `functions deploy --use-api` (đóng gói trên server, không cần Docker): `extract-receipt`, `monthly-insight`,
   `dispatch-notification`, `cleanup-attachments`.
8. Gọi thử REST và Edge Function, in URL + anon key.

| Tham số | Tác dụng |
|---|---|
| `--ref <project-ref>` | Dùng project có sẵn |
| `--name`, `--region`, `--org` | Tên / vùng / tổ chức khi tạo project mới |
| `--app` | Ghi URL + anon key vào `local.properties` ([bước 8](#8-trỏ-app-sang-project-thật-và-build-apk)) |
| `--seed-demo` | Nạp dữ liệu demo ([bước 9](#9-dữ-liệu-demo)) |
| `--dry-run` | Chỉ in các bước, không gọi Supabase |

Mật khẩu database sinh ngẫu nhiên và lưu ở `supabase/.deploy.local.json` (không commit), cùng project ref.

**Không** dùng `db push --include-seed`: `supabase/seed.sql` chứa secret Vault của máy local (`http://kong:8000`),
đẩy lên project thật thì database gọi Edge Function sai địa chỉ.

## 8. Trỏ app sang project thật và build APK

```bash
npm run deploy:supabase -- --app
```

Lệnh ghi `SUPABASE_URL` và `SUPABASE_ANON_KEY` của project vào `local.properties` (giá trị local cũ giữ lại dạng
comment). Có push thì đặt `app/google-services.json` từ [bước 4](#4-push-firebase-cloud-messaging) trước khi build.

```bash
./gradlew assembleRelease
```

APK ở `app/build/outputs/apk/release/`. Bản release ký bằng debug key để cài thẳng lên máy (đủ cho bài tập lớn,
không dùng để lên Google Play). Cài lên máy đang nối adb:

```bash
./gradlew installRelease
```

## 9. Dữ liệu demo

Nạp 2 tài khoản demo (`demo.an@qlct.local` chủ quỹ, `demo.binh@qlct.local` thành viên), 3 tháng giao dịch có 5
khoản bất thường cài sẵn, quỹ chung "Nhà mình", ngân sách. Trên project thật dùng **mật khẩu riêng**:

```bash
DEMO_PASSWORD=<mật khẩu riêng> npm run deploy:supabase -- --seed-demo
```

Địa chỉ `@qlct.local` không nhận email thật; muốn thử email thì dùng tài khoản đăng ký bằng hộp thư thật.

## 10. Kiểm tra sau khi deploy

**Trọn luồng với AI thật** (tạo user tạm, quét ảnh hoá đơn, vượt ngân sách sinh thông báo qua `pg_net`, nhận xét
tháng, rồi xoá user tạm). Service role key lấy bằng `npx supabase projects api-keys --project-ref <ref>`:

```bash
SUPABASE_URL=... SUPABASE_ANON_KEY=... SUPABASE_SERVICE_ROLE_KEY=... npm run smoke:cloud -- <ảnh-hoá-đơn.jpg>
```

**Push:** đăng nhập app trên điện thoại (app gửi token FCM lên bảng `device_tokens`), đưa app ra nền, rồi thêm một
thông báo thử; thông báo phải hiện ở khay hệ thống trong vài giây:

```bash
SUPABASE_DB_PASSWORD=<dbPassword trong supabase/.deploy.local.json> npx supabase db query --linked "insert into notifications (user_id, kind, dedupe_key, title, body) select id, 'anomaly', 'test-' || extract(epoch from now())::bigint, 'Thử push', 'Thông báo thử' from auth.users where email = '<email người dùng>'"
```

Cột `pushed_at` có giá trị nghĩa là FCM đã nhận. Đổi `kind` thành `budget_100` để thử cả email (cần người dùng có
hộp thư thật và bật email trong Thông báo → Tuỳ chỉnh); `emailed_at` có giá trị nghĩa là Brevo đã nhận, xem
**Transactional → Logs** trên Brevo để thấy "Delivered". Thử xong thì xoá dòng thử:

```bash
SUPABASE_DB_PASSWORD=... npx supabase db query --linked "delete from notifications where dedupe_key like 'test-%'"
```

Kết quả đã kiểm trên project thật: [TEST-CASES](TEST-CASES.md) (mục "Trên Supabase thật").

## 11. Vận hành và cập nhật

- **Lịch chạy** (`pg_cron`, giờ UTC): `qlct-monthly-digest` lúc 01:00 ngày 1 hằng tháng (tóm tắt tháng → thông báo
  + email); `qlct-cleanup-attachments` lúc 19:00 hằng ngày (02:00 giờ Việt Nam: xoá ảnh chụp rồi bỏ ngang quá 24 giờ và ảnh của
  sổ đã bị xoá).
- **Thêm migration mới**: chạy lại `npm run deploy:supabase`, hoặc chỉ đẩy database:

  ```bash
  SUPABASE_DB_PASSWORD=<dbPassword> npx supabase db push --linked --yes
  ```

- **Đổi một secret** (ví dụ xoay khoá): sửa `.env.production` rồi chạy lại script; hoặc đặt riêng biến đó bằng
  `npx supabase secrets set --project-ref <ref> --env-file <file chỉ chứa dòng đó>`.
- **Free tier tạm dừng project** sau một thời gian không hoạt động: mở dashboard, bấm Restore (PLAN R3). Script cũng
  báo khi project đang tạm dừng.
- Trước buổi demo: kiểm budget OpenAI, mở app một lần để project không bị tạm dừng.

## 12. Xử lý sự cố

| Triệu chứng | Nguyên nhân | Cách sửa |
|---|---|---|
| Firebase báo "Key creation is not allowed on this service account" | Project nằm trong tổ chức có chính sách cấm tạo khoá | Tạo project bằng tài khoản Google cá nhân không thuộc tổ chức ([bước 4](#4-push-firebase-cloud-messaging)) |
| `pushed_at` có giá trị nhưng máy không hiện thông báo | Token FCM cũ (đổi `google-services.json` mà chưa cài lại app) | Cài lại APK, mở app để gửi token mới |
| Push hiện khi app mở nhưng không hiện khi app đóng (máy Xiaomi / MIUI) | MIUI chặn app chạy nền | Cho app **Tự khởi động** và bỏ tiết kiệm pin cho app trong cài đặt máy |
| Đã điền khoá Brevo nhưng không có email | `EMAIL_PROVIDER=log` | Đặt `EMAIL_PROVIDER=brevo`, đẩy lại secret |
| Brevo không cho tạo API key | Chưa xác minh số điện thoại | Làm theo hộp thoại xác minh SMS của Brevo |
| Edge Function AI lỗi kết nối | `OPENAI_BASE_URL` là địa chỉ nội bộ | Dùng URL truy cập được từ Internet |
| `db query -f` báo lỗi nhiều câu lệnh | `db query` chỉ chạy một câu | Dùng `db push` (migration) hoặc tách từng câu |
| App gọi API bị lỗi 401 / không tải dữ liệu | `local.properties` còn trỏ về local | Chạy `npm run deploy:supabase -- --app` rồi build lại |
| Project không phản hồi, dashboard ghi "Paused" | Free tier tạm dừng project | Restore trên dashboard ([bước 11](#11-vận-hành-và-cập-nhật)) |

## 13. Bảo mật

- App chỉ chứa `SUPABASE_URL` và anon key — vốn công khai, bị giới hạn bởi RLS. Key AI, service account FCM, key
  email chỉ nằm ở Supabase secrets (DESIGN D6, NFR-5).
- Không commit: `local.properties`, `app/google-services.json`, `supabase/functions/.env`, `supabase/functions/.env.production`,
  `supabase/.deploy.local.json`, `supabase/.firebase-service-account.json`, ảnh trong `spike/ocr/images/`.
- Lộ khoá thì xoay ngay: Firebase → Service accounts → xoá khoá cũ, tạo khoá mới; Brevo → API keys → xoá, tạo lại;
  OpenAI → revoke key. Sau đó cập nhật `.env.production` và đẩy lại secret.
