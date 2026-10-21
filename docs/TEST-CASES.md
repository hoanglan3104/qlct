# Bảng test case

> Bản v0.1, ngày 2026-10-20 (PLAN P9.1). Mỗi dòng là một Acceptance Criteria trong
> [`REQUIREMENTS.md`](REQUIREMENTS.md) hoặc một kịch bản demo trong [`PLAN.md`](PLAN.md) Mục 6.
>
> **Môi trường:** Supabase local (`supabase start`, Postgres 17), Edge Function với `AI_PROVIDER=fake`
> (chưa có key OpenAI), app debug trên **Redmi Note 8, Android 11** qua `adb reverse`, tài khoản demo
> `demo.an@qlct.local` từ `npm run db:seed-demo`.

**Cách kiểm**

| Ký hiệu | Nghĩa | Chạy lại bằng |
|---|---|---|
| RLS | `scripts/test-rls.mjs` — 3 người dùng thật gọi API bằng JWT của mình | `npm run test:rls` |
| FN | `scripts/test-functions.mjs` — gọi thật các Edge Function | `npm run test:integration` |
| DENO | Unit test Edge Function | `npm run test:functions` |
| JU | Unit test Android (JUnit) | `./gradlew testDebugUnitTest` |
| MÁY | Thao tác trên máy thật, có ảnh ở [`screenshots/`](screenshots/) | thủ công |

**Kết quả:** ✅ đạt · 🟡 đạt một phần / chỉ kiểm phía server · ⬜ chưa kiểm (ghi lý do)

**Tổng hợp lần chạy 2026-10-20:** RLS 62/62 · FN 27/27 · DENO 27/27 · JU 42/42.

## Tài khoản (F0.1)

| ID | Tiêu chí | Cách kiểm | Kết quả |
|---|---|---|---|
| F0.1-1 | Đăng ký email đã tồn tại → báo lỗi, không tạo tài khoản | RLS; JU `ErrorMapperTest` (câu "Email đã được sử dụng.") | ✅ |
| F0.1-2 | Đăng ký xong có sổ cá nhân + danh mục mặc định | RLS | ✅ |
| F0.1-3 | Mở lại app vẫn đăng nhập | MÁY (force-stop rồi mở lại) | ✅ |
| F0.1-4 | Máy thứ hai cùng tài khoản thấy cùng dữ liệu | Dữ liệu chỉ nằm ở server; RLS đăng nhập lại bằng token mới | 🟡 chưa thử máy thứ hai |

## Thu chi cá nhân (F1.1, F1.3, F1.4)

| ID | Tiêu chí | Cách kiểm | Kết quả |
|---|---|---|---|
| F1.1-1 | Thêm khoản chi → đầu danh sách ngày, số dư giảm đúng | MÁY: "Cà phê 35.000 đ", số dư 8.915.500 → 8.880.500 | ✅ |
| F1.1-2 | Số tiền ≤ 0 / trống → không lưu, báo tại ô | JU `FormValidationTest`; RLS (server từ chối số âm) | ✅ |
| F1.1-3 | Sửa số tiền → số dư, biểu đồ cập nhật | RLS (sửa có version); số liệu luôn tính lại từ DB (D10) | ✅ |
| F1.1-4 | Xoá → hỏi xác nhận; "Hoàn tác" 5 giây | MÁY: xoá rồi Hoàn tác, DB version 4 → 5 → 6 | ✅ |
| F1.1-5 | Lọc khoảng ngày, danh mục, loại; tìm theo ghi chú | MÁY: "Chọn ngày…" 12–18/10, tìm "Grab", chạm danh mục từ biểu đồ | ✅ |
| F1.1-6 | Từ màn chính tới lưu ≤ 3 lần chạm + gõ | MÁY: Thêm → ô số tiền → Lưu (danh mục tự chọn khi gõ ghi chú) | ✅ |
| F1.3-1 | Ảnh sản phẩm + tên + giá + cửa hàng → khoản chi có ảnh | Code (`ScanFragment` → form) | ⬜ chưa chụp ảnh trên máy |
| F1.3-2 | Có cửa hàng → giá vào bảng giá | RLS/SQL: trigger `item_to_price` sinh 62 mức giá từ dòng hàng trong dữ liệu demo | ✅ |
| F1.3-3 | Ảnh lưu ≤ 500 KB | Code `ImageCompressor` (1600 px, JPEG 80 → 40) | ⬜ chưa đo trên ảnh thật |
| F1.4-1 | Gợi ý sẵn một danh mục, đổi được | MÁY: gõ "Ca phe" → "Ăn uống · Tự chọn theo ghi chú" | ✅ |
| F1.4-2 | Đổi danh mục → lần sau gợi ý theo luật mới | JU + DENO (luật cửa hàng / từ khoá thắng từ điển) | 🟡 chưa thử trên máy |
| F1.4-3 | Bộ 50 giao dịch có nhãn: đúng ≥ 80% | JU `CategoryAccuracyTest`: 50/50 | ✅ (lạc quan — bộ test do chính người viết từ điển soạn) |

## Đọc hóa đơn bằng AI (F1.2)

Kiểm bằng AI giả (`AI_PROVIDER=fake`). Độ chính xác và thời gian với OpenAI thật chưa đo được vì chưa có key và
bộ ảnh thật (PLAN P0.3, P0.4, P3.11).

| ID | Tiêu chí | Cách kiểm | Kết quả |
|---|---|---|---|
| F1.2-1 | Chụp / chọn ảnh; chọn loại hoặc để AI tự nhận | Code (menu 4 lựa chọn); FN (`kindHint` null) | 🟡 chưa chụp trên máy |
| F1.2-2 | Lần đầu hỏi đồng ý gửi ảnh cho AI | FN: chưa đồng ý → 403 `consent_required` | ✅ |
| F1.2-3 | Hóa đơn: tổng tiền, ngày, cửa hàng, danh mục, dòng hàng | FN | ✅ |
| F1.2-4 | Bill: chỉ lưu 4 số cuối tài khoản | FN + DENO (`maskAccountNumbers`), không có số đầy đủ trong `extractions` | ✅ |
| F1.2-5 | Màn xác nhận, trường không chắc chắn được tô | FN (`lowConfidence`); code tô vàng `bg_warning_field` | 🟡 chưa xem trên máy |
| F1.2-6 | Ảnh không đọc được → báo lý do, nhập tay giữ ảnh | FN: 422 `unreadable`; DENO: JSON hỏng 2 lần → 422 | ✅ |
| F1.2-7 | ≤ 15 giây (p90, 4G) | — | ⬜ cần OpenAI thật |
| F1.2-8 | Số tiền đúng ≥ 90%, ngày ≥ 85% | — | ⬜ cần spike ảnh thật |
| F1.2-9 | Ảnh gốc lưu kèm, xem lại được | RLS: signed URL; người ngoài không tải được | ✅ |

## Quỹ chung (F3.1–F3.4)

| ID | Tiêu chí | Cách kiểm | Kết quả |
|---|---|---|---|
| F3.1-1 | Tạo quỹ → thành chủ quỹ | RLS | ✅ |
| F3.1-2 | Mã / link mời → tham gia | RLS (`accept_invite`); MÁY: mở `qlct://invite/ABCD2345` hiện hộp "Tham gia quỹ chung", mã sai → 400 + câu tiếng Việt | ✅ |
| F3.1-3 | Mã hết hạn sau 7 ngày hoặc khi huỷ | MÁY: "Quản lý mã mời" → huỷ, DB `revoked_at` có giá trị; hạn 7 ngày là mặc định cột | 🟡 chưa kiểm hết hạn thật |
| F3.1-4 | Nhiều quỹ, chuyển sổ một chỗ | MÁY: bấm tiêu đề → danh sách sổ | ✅ |
| F3.2-1 | Mỗi giao dịch ghi ai tạo | MÁY (tên người tạo trên từng dòng của quỹ) | ✅ |
| F3.2-2 | Số dư + đóng góp / chi theo thành viên trong kỳ | MÁY: "từ trước tới nay" 12.000.000 × 2 = tổng đóng góp 24.000.000; RLS `member_summary` | ✅ |
| F3.2-3 | Lọc giao dịch theo thành viên | Code (chạm thành viên → danh sách `createdBy`) | 🟡 chưa chạm trên máy |
| F3.3-1 | Máy B thấy giao dịch mới ≤ 5 giây | Polling 5 giây (DESIGN 3.4). Phiên fork đo trên máy thật ~2,5 giây | 🟡 chưa thử 2 máy trong phiên này |
| F3.3-2 | Thêm cùng lúc không mất; sửa trùng phát hiện được | RLS: sửa với version cũ → 0 dòng | ✅ |
| F3.4-1 | Quyền kiểm ở server | RLS: B sửa giao dịch của A → 0 dòng; B không mời / không đặt ngân sách được | ✅ |
| F3.4-2 | Lịch sử: ai tạo, ai sửa trước / sau, mục Đã xoá | MÁY: "Bình tạo" → "An sửa: Danh mục Mua sắm → Ăn uống" → xoá → khôi phục | ✅ |
| F3.4-3 | Rời / bị xoá → giao dịch còn, vẫn ghi tên | RLS: xoá tài khoản B → khoản đóng góp vẫn còn | ✅ |

## Thống kê (F4.1–F4.3)

| ID | Tiêu chí | Cách kiểm | Kết quả |
|---|---|---|---|
| F4.1-1 | Kỳ ngày / tuần / tháng / năm | MÁY | ✅ |
| F4.1-2 | Cột thu – chi, chạm hiện số | MÁY | ✅ |
| F4.1-3 | Tổng khớp tính tay | MÁY: tuần 19–25/10 chi 165.000 đ = tổng danh sách; RLS `stats_by_period` | ✅ |
| F4.2-1 | Donut theo danh mục, % + số tiền | MÁY | ✅ |
| F4.2-2 | Chạm danh mục → danh sách | MÁY: "Ăn uống · Tuần 19/10 – 25/10" | ✅ |
| F4.3-1 | So sánh 2 tháng theo danh mục | MÁY: T9 vs T10, tổng 12,3tr → 8,1tr (−33%) | ✅ |

## AI phân tích (F2.1, F2.2, F4.4, F4.5)

| ID | Tiêu chí | Cách kiểm | Kết quả |
|---|---|---|---|
| F4.4-1 | Nhận xét ≤ 150 từ | MÁY (AI giả) | 🟡 nội dung thật phụ thuộc OpenAI |
| F4.4-2 | Mọi con số khớp thống kê | DENO: AI bịa số 2 lần → văn bản mẫu; số làm tròn "8,3 triệu" được chấp nhận | ✅ |
| F4.4-3 | Không gọi AI lại khi dữ liệu không đổi | FN (`cached: true`) | ✅ |
| F4.4-4 | < 10 giao dịch → "Chưa đủ dữ liệu" | FN | ✅ |
| F4.5-1 | Dự báo kèm khoảng thấp – cao | MÁY: "Khoảng 10.910.000 đ (thấp 9.102.000 – cao 12.718.000)" | ✅ |
| F4.5-2 | < 2 tháng → "Cần ít nhất 2 tháng dữ liệu" | Code + SQL (`forecast_next_month` không trả dòng) | 🟡 chưa xem trên máy |
| F2.1-1 | Ngày, khung giờ, top cửa hàng, top danh mục | MÁY (`06-phan-tich-thoi-quen.png`) | ✅ |
| F2.1-2 | Chỉ số do hệ thống tính | Thiết kế D10: `spending_habits` là SQL | ✅ |
| F2.2-1 | 1–3 đề xuất gắn danh mục + con số | FN (`category_id`, `suggested_budget` > 0) | ✅ |
| F2.2-2 | Chỉ đổi ngân sách khi bấm "Áp dụng" | Code (`applySuggestion`) | 🟡 chưa bấm trên máy |

## Giá và lộ trình (F2.3–F2.5)

| ID | Tiêu chí | Cách kiểm | Kết quả |
|---|---|---|---|
| F2.3-1 | Tìm sản phẩm → cửa hàng rẻ → đắt, kèm ngày | RLS (`search_prices`, bỏ dấu vẫn khớp) | ✅ |
| F2.3-2 | Nguồn: hóa đơn, ảnh sản phẩm, mẫu | SQL: 140 giá mẫu + 62 giá từ dòng hàng | ✅ |
| F2.3-3 | Giá > 90 ngày đánh dấu | SQL `is_stale` | 🟡 dữ liệu mẫu chưa có giá cũ |
| F2.4-1 | Danh sách món, điểm xuất phát, chi phí / km | MÁY: xuất phát từ "Siêu thị Mi Mi Xuân Thủy"; JU `GeoParserTest` | ✅ |
| F2.4-2 | ≤ 3 phương án đủ thông tin | MÁY (`12-lo-trinh-ket-qua.png`); JU `ShoppingOptimizerTest` | ✅ |
| F2.4-3 | Sắp theo chi phí / thời gian | JU | ✅ |
| F2.4-4 | Món không có giá → liệt kê riêng | JU | ✅ |
| F2.5-1 | Luôn có phương án một cửa hàng | MÁY (phương án 1); JU | ✅ |
| F2.5-2 | Số tiền tiết kiệm so với mua một chỗ | JU; MÁY ("Mua hết ở một cửa hàng là có lợi nhất") | ✅ |

## Cảnh báo và thông báo (F5)

| ID | Tiêu chí | Cách kiểm | Kết quả |
|---|---|---|---|
| F5.1a-1 | Đặt ngân sách theo danh mục / tổng | MÁY (`08-ngan-sach.png`); RLS | ✅ |
| F5.1a-2 | 80% → 1 thông báo, 100% → 1 nữa, không trùng | RLS | ✅ |
| F5.1a-3 | Thanh tiến độ đã chi / ngân sách | MÁY | ✅ |
| F5.1b-1 | Khoản chi bất thường → thông báo kèm lý do | DB: thông báo `anomaly` cho "Lẩu nướng cuối tuần" 950.000 đ ("cao gấp 23,2 lần") | ✅ |
| F5.1b-2 | < 5 giao dịch trước → không cảnh báo | SQL `anomaly_check` (n ≥ 5) | 🟡 không có test riêng |
| F5.1b-3 | Phát hiện ≥ 4/5, báo nhầm ≤ 2 / tháng | FN: 5/5, 0 báo nhầm | ✅ |
| F5.2-1 | Push hiện khi app đóng | MÁY: app chạy nền, thêm thông báo → `dispatch-notification` gửi FCM → hiện ở khay hệ thống (ảnh `20-push-thong-bao.png`) | ✅ |
| F5.2-2 | Email cho vượt 100% + tóm tắt tháng | CLOUD: thông báo `budget_100` → `dispatch-notification` → Brevo → hộp thư thật (Delivered, 2026-10-21). Tóm tắt tháng dùng cùng đường gửi, chạy bằng `pg_cron` ngày 1 | ✅ (tóm tắt tháng chưa chờ tới ngày 1) |
| F5.2-3 | Bật / tắt từng loại, từng kênh | MÁY (`10-cai-dat.png`); SQL `wants_notification` | 🟡 chưa bật / tắt thử |
| F5.2-4 | Thành viên khác nhận thông báo giao dịch quỹ | RLS | ✅ |

## Yêu cầu phi chức năng

| ID | Tiêu chí | Cách kiểm | Kết quả |
|---|---|---|---|
| NFR-1 | Android 8.0+ | `minSdk 26`; chạy trên Android 11. Android Lint (`lintDebug`): 0 lỗi `NewApi` sau khi sửa theme thanh điều hướng | 🟡 chưa chạy trên máy Android 8 |
| NFR-2 | Mở app ≤ 3 giây | MÁY `am start -W`: 2.313–2.578 ms (lần đầu sau khi cài chậm hơn) | ✅ |
| NFR-3 | 2.000 giao dịch cuộn không giật | MÁY: `scripts/seed-perf.mjs` (2.000 giao dịch), lọc "Tất cả", vuốt nhanh 35 lần tới giao dịch #1 (tải theo trang 200 dòng). `dumpsys gfxinfo`: 3.290 khung hình, giật 2,64 %, p50 8 ms, p95 14 ms, p99 19 ms; bộ nhớ ~120 MB; không crash | ✅ |
| NFR-4 | Quyền kiểm ở server | RLS (68 kiểm tra) | ✅ |
| NFR-5 | Không có secret trong APK / repo | Giải nén APK: chỉ có anon key (role `anon`); git history sạch | ✅ |
| NFR-6 | Không lưu đủ số tài khoản; ảnh chỉ thành viên mở được | FN + RLS | ✅ |
| NFR-7 | Mất mạng không crash, giữ form | Code (`ApiException.network()`) | ⬜ chưa tắt mạng thử (cần đổi cài đặt máy) |
| NFR-8 | Cỡ chữ lớn không cắt chữ | MÁY font scale 1,4: 5 tab, sheet Thêm giao dịch, chi tiết, chọn giao diện ở cả 3 bộ màu; số tiền trong ô hẹp tự co chữ (autosize) | ✅ |
| NFR-9 | Dark mode | MÁY: bật chế độ tối, 3 bộ màu × 5 tab + sheet. Tắt ép tối của MIUI (`forceDarkAllowed=false`, `values-v29`) vì nó đảo màu nút trắng và chip | ✅ |

## Trên Supabase thật (2026-10-20)

`scripts/smoke-cloud.mjs`, project `qlct` (Singapore), AI qua 9router (`cx/gpt-5.6-luna` / `cx/gpt-6-luna`), ảnh
hoá đơn giả 152.000 đ / 4 món:

| Kiểm tra | Kết quả |
|---|---|
| Đăng ký không cần xác nhận email (config push) | ✅ |
| Tải ảnh lên Storage (bucket riêng tư) | ✅ |
| `extract-receipt` với AI thật | ✅ 10,1 s (F1.2 AC7 ≤ 15 s — mới đo 1 ảnh); tổng, ngày, giờ, cửa hàng, 4 món đều đúng |
| Vượt ngân sách → thông báo → `pg_net` gọi `dispatch-notification` | ✅ HTTP 200 |
| `monthly-insight` với AI thật | ✅ 3,9 s, qua kiểm tra số liệu |
| Xoá tài khoản | ✅ |

Trên điện thoại (Redmi Note 8, APK trỏ project thật, tài khoản `demo.an`):

| Kiểm tra | Kết quả |
|---|---|
| Danh sách, thống kê tải từ cloud | ✅ |
| Nhận xét tháng do AI thật viết, có đề xuất ngân sách | ✅ số liệu qua kiểm tra đối chiếu |
| Quỹ chung: khoản chi Bình ghi (giả lập máy thứ hai bằng service key) hiện trên máy An | ✅ sau ~7 s (polling 5 s) |
| Quét hoá đơn từ thư viện, AI tự nhận loại ảnh | ✅ AI đọc 4,8 s (server); tổng, ngày, giờ đúng; danh mục "Mua sắm" |
| Lưu giao dịch từ ảnh | ✅ `source = receipt`, đủ 4 món |
| Giao diện mới (DESIGN D14) ở dark mode: 9 màn chính | ✅ đã sửa nhãn bị cắt, chip xuống dòng, nút sắp xếp bị cắt, ô thói quen lệch, dấu "~" dễ đọc thành dấu trừ |
| Vuốt trái để xoá → Snackbar "Hoàn tác" (F1.1 AC4) | ✅ xoá cập nhật số dư + số giao dịch; Hoàn tác khôi phục đúng dòng |
| Giao diện mới ở light mode | ✅ 16 màn; ảnh trong `screenshots/` (trừ 00-đăng nhập) đã chụp lại bằng giao diện mới |
| Giao diện Nếp ở light mode, cỡ chữ mặc định | ✅ 20 ảnh trong `screenshots/` chụp lại (2026-10-21), trừ 00-đăng nhập |
| Xoá từ màn chi tiết → Hoàn tác; lịch sử ghi "An xoá", "An khôi phục" | ✅ |
| Giao diện Nếp (DESIGN D15): đổi bộ Emerald → Indigo & Mint → Sage từ icon bảng màu | ✅ áp ngay (Activity `recreate()`), giữ tab đang xem; mở lại app vẫn giữ bộ đã chọn |
| 3 bộ giao diện ở sáng và tối, cỡ chữ 1,4 | ✅ 5 tab + sheet; đã sửa hero Sage tối quá sát nền |

## Giao diện Nếp mới (NEW-DESIGN-PLAN, 2026-10-21)

Redmi Note 8, APK trỏ project thật, tài khoản `demo.an`:

| Kiểm tra | Kết quả |
|---|---|
| 5 tab hiện dữ liệu thật, không còn chữ / số cố định của prototype (ngày, tên Minh / Lan, tháng 10) | ✅ |
| Quỹ chung: thành viên An / Bình 50% / 50%, tên quỹ, mục tiêu tháng | ✅ |
| Duyệt chi (F3.5): bật trong app → yêu cầu 1.200.000 đ của Bình → push cho chủ quỹ → Duyệt → giao dịch đứng tên Bình, đủ món | ✅ (RLS 28 kiểm tra mới) |
| Nếp AI: nhóm tăng nhanh, gợi ý từ nhận xét AI đã cache, câu hỏi nhanh | ✅ |
| Tối ưu đi chợ: giá mẫu 7 cửa hàng, phương án + lộ trình | ✅ |
| Thông báo: danh sách thật, chưa đọc, badge | ✅ |
| Giao dịch: "Xem thêm" tải tiếp giao dịch cũ hơn (NFR-3) | ✅ |
| Xoá → toast Hoàn tác; "Giao dịch đã xoá" → khôi phục (F1.1 AC4, F3.4 AC2) | ✅ `deleted_at` về null trên cloud |
| Bản tối (NFR-9) | ✅ 5 tab, ép chế độ tối trong bản build thử |
| Đọc hoá đơn bằng ảnh thật trên giao diện mới | ⬜ cần ảnh hoá đơn thật (PLAN P0.3) |

## Kịch bản demo (PLAN Mục 6)

| # | Kịch bản | Kết quả |
|---|---|---|
| 1 | Thêm "Cà phê 35.000đ", tự chọn Ăn uống | ✅ MÁY |
| 2 | Chụp hóa đơn siêu thị → điền sẵn → sửa → lưu | 🟡 FN với AI giả; chưa chụp ảnh thật trên máy |
| 3 | Thống kê tháng: cột, donut, so sánh tháng trước | ✅ MÁY |
| 4 | Máy A tạo quỹ, mời máy B, B đóng góp, A thấy cập nhật | 🟡 RLS (2 người dùng); phiên fork đo trên máy ~2,5 s; chưa thử 2 máy trong phiên này |
| 5 | "sữa, trứng, gạo" → so giá, gợi ý nơi mua | ✅ MÁY |
| 6 | Ngân sách Ăn uống, vượt 80% → thông báo | ✅ RLS + danh sách thông báo trên máy; push thật qua FCM (2026-10-21) |
| 7 | "Nhận xét tháng này": tăng mạnh nhất, bất thường, dự báo | ✅ MÁY (AI giả) |

## Lỗi tìm thấy khi kiểm thử và đã sửa

| Lỗi | Phát hiện | Sửa |
|---|---|---|
| Danh sách "Giao dịch đã xoá" luôn trống (lọc `is.not.null` sai cú pháp PostgREST → 400) | MÁY | `Query.isNot()` → `not.is.null`; test JU `QueryTest` + RLS |
| "trung" khớp nhầm "tiệt trùng" khi cửa hàng không bán trứng | MÁY (phương án 3 có 2 lần sữa) | `prices_for_items` chỉ giữ mức khớp tốt nhất; test RLS |
| Mã mời sai trả 500 thay vì 400 | MÁY + logcat | errcode `P0001`; test RLS |
| Nhận xét AI lỗi một lần thì giữ lỗi mãi | MÁY | Tải lại khi quay lại tab nếu lỗi hoặc cũ hơn 1 phút |
| Màn "Khác" không cuộn, nút Cài đặt bị che khi máy nằm ngang | MÁY | `ScrollView`; khoá màn dọc (DESIGN D13) |
| Hoàn tác xoá chỉ hiện khi mở từ danh sách chính | Rà soát code | Snackbar gắn vào Activity + `TransactionRepository.changes()` |
| AI trả JSON hỏng → 502 thay vì 422 | Rà soát code | `AiError` có `retryable`; test DENO |
| Xoá tài khoản bị chặn vì khoá ngoại | Seed lại dữ liệu demo | `created_by` → null khi xoá tài khoản; test RLS |
| Android 8.0: nút điều hướng trắng trên nền sáng, gần như không thấy (`windowLightNavigationBar` cần API 27) | Android Lint `NewApi` | Theme tách `values-v27`; API 26 dùng nền đen |
| Điền khoá Brevo nhưng không có email nào được gửi | CLOUD | `.env.production` sinh từ `.env.example` có `EMAIL_PROVIDER=log`; script deploy giờ đặt `brevo` và cảnh báo khi còn `log` |
| Push do hệ thống tự hiện (app chạy nền) có icon ô vuông xám | MÁY | `default_notification_icon` / `default_notification_color` trong manifest |
| Token FCM trong DB không nhận được tin sau khi đổi `google-services.json` | MÁY (FCM trả 200 nhưng máy không nhận) | Cài lại APK để app lấy token mới; ghi vào README |
| Giao diện Nếp mới: badge chuông không đổi khi có thông báo mới | MÁY | `refreshUnread()` trả số đếm thay vì đọc LiveData chưa kịp cập nhật |
| Giao diện Nếp mới: tab "Tháng" đang chọn ở Báo cáo chữ trắng trên nền sáng (bản tối) | MÁY (ép chế độ tối) | Chữ tab chọn dùng màu `surface` (đảo theo chế độ) |
| Giao diện Nếp mới: "Gạo tẻ rẻ hơn 99.500 đ" (so với gạo ST25) | MÁY | Chênh lệch giá chỉ so cùng sản phẩm |
| Chế độ tối: nút "Thêm giao dịch" trên hero thành viên đen, chip "so kỳ trước" nền sáng chữ mờ | MÁY (MIUI ép tối app) | `android:forceDarkAllowed=false` trong `values-v29` (app có bản tối riêng) |
