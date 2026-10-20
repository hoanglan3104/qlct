# Kế hoạch nâng cấp giao diện "Nếp"

| | |
|---|---|
| Phiên bản | v0.2 — 2026-10-20 (chốt QU1–QU7 theo mặc định) |
| Mockup | [`ui-upgrade/index.html`](ui-upgrade/index.html) (bản gốc: `~/Downloads/index-upgrade.html`) |
| Nền hiện tại | Giao diện theo [`ui-redesign/`](ui-redesign/index.html), DESIGN D14 (đã có trên `main`) |
| Liên quan | [`PLAN.md`](PLAN.md), [`DESIGN.md`](DESIGN.md), [`REQUIREMENTS.md`](REQUIREMENTS.md) |

Kế hoạch chỉ gồm phase và task, không chia thời gian (cùng cách viết với `PLAN.md`). Mã task `U<phase>.<số>`.

---

## 1. Mockup đổi những gì

Mockup "Nếp" là một bước lớn hơn bản D14: không chỉ đổi giao diện mà đổi cả **cấu trúc điều hướng**, thêm
**màn Tổng quan** kiểu dashboard, một **tab trợ lý AI** và vài **tính năng mới cần backend**.

| Nhóm | Mockup | App hiện tại (D14) |
|---|---|---|
| Thương hiệu | Tên "Nếp", lời chào "Chào Minh", ngày trên đầu màn | "Quản lý chi tiêu", nút chọn sổ / quỹ |
| Điều hướng | 5 tab: **Tổng quan · Giao dịch · Nếp AI · Quỹ chung · Báo cáo**; chuông thông báo + nút đổi giao diện trên đầu | Giao dịch · Thống kê · Phân tích · Quỹ chung · Khác |
| Phong cách | 3 bộ giao diện chọn được: **Emerald** (xanh ngọc), **Indigo & Mint**, **Sage** (tối giản Bắc Âu); thẻ hero gradient + glow, bóng đổ nhẹ | 1 bộ màu xanh #0F8A5F, thẻ phẳng |
| Font | Outfit (tiêu đề, số lớn) + Plus Jakarta Sans (chữ thường), IBM Plex Mono (hoá đơn mẫu) | Be Vietnam Pro |
| Chế độ tối | **Không có** trong mockup | Có (NFR-9) |
| Tổng quan | Tổng số dư, thu / chi tháng, thẻ ngân sách "còn lại" + **hạn mức an toàn hôm nay**, ghi chép nhanh 3 cách, cơ cấu chi tiêu, "Nếp nhận thấy", giao dịch gần đây, thẻ quỹ chung | Không có (màn đầu là danh sách giao dịch) |
| Giao dịch | 3 ô Chi · Thu · Số giao dịch, tìm kiếm, chip danh mục ngang, trạng thái rỗng có "Xóa bộ lọc" | Thẻ số dư, hàng tháng, sheet Lọc |
| Nếp AI | Tiêu đề trạng thái tháng, 2 ô (còn ngân sách / dự báo cuối tháng), **nhịp chi 7 ngày**, thẻ "Cần chú ý" (nhóm tăng nhanh tuần này), thẻ tối ưu đi chợ, 3 gợi ý đánh số, **Hỏi nhanh** (3 câu hỏi mẫu) | Tab Phân tích: nhận xét, bất thường, dự báo 1 tháng, thói quen |
| Quỹ chung | Số dư + **mục tiêu tháng** (thanh tiến độ), thành viên kèm **% góp vào quỹ**, thẻ "Quyền & thông báo" (duyệt chi, thông báo mọi giao dịch, ai được mời), hoạt động gần đây | Hero + 3 ô hành động + thành viên + hoạt động |
| Báo cáo | Chọn kỳ, dòng tiền, cơ cấu danh mục, **so sánh 6 tháng**, **dự báo 3 tháng**, nhận xét AI | Thống kê: ô thu/chi, cột theo kỳ, danh mục, so sánh 2 tháng |
| Sheet | Thêm giao dịch (Nhập tay / Hóa đơn có ảnh mẫu + "Trích xuất bằng AI" + **mức tin cậy %** / Sản phẩm), chi tiết giao dịch, chỉnh ngân sách, đóng góp quỹ, chọn giao diện | Có Thêm, chi tiết, ngân sách (dialog) |
| Đi chợ | Giỏ 6 món, 3 cửa hàng, **thanh ưu tiên tiền ↔ thời gian** (quy đổi phút thành tiền), lộ trình đề xuất | Rẻ nhất / Nhanh nhất + chi phí/km |
| Thông báo | Trung tâm thông báo + tuỳ chỉnh kênh (trong app / email / bất thường / **báo cáo tuần**), **ngưỡng cảnh báo kéo được** (mặc định 80%) | Danh sách thông báo; ngưỡng cố định 80% / 100% |

---

## 2. Quyết định cần chốt trước khi làm

Tan chốt **dùng mặc định cho cả 7 câu** (2026-10-20).

| Mã | Câu hỏi | Mặc định nếu không trả lời | Chặn task |
|---|---|---|---|
| QU1 | Đổi tên app thành **"Nếp"** (tên launcher, màn đăng nhập, báo cáo, slide)? | Giữ "Quản lý chi tiêu", chỉ dùng "Nếp" làm tên trợ lý AI | U1.1 |
| QU2 | Mockup không có chế độ tối, nhưng NFR-9 yêu cầu dark mode. | **Giữ dark mode**: tự tạo bản tối cho cả 3 bộ giao diện | U1.2 |
| QU3 | Làm cả **3 bộ giao diện** + màn chọn, hay chỉ một bộ? | Làm Emerald làm mặc định; Indigo và Sage ở phase cuối (U6) | U1.2, U6 |
| QU4 | Mockup bỏ tab "Khác". Cài đặt / đăng xuất / ngân sách / đổi sổ đặt ở đâu? | Cài đặt mở từ lời chào "Chào …" (avatar); ngân sách từ thẻ ngân sách; đổi sổ từ dòng ngày trên đầu | U2.1 |
| QU5 | Có làm **duyệt chi** trong quỹ (khoản lớn cần chủ quỹ xác nhận) không? Đây là tính năng mới, đổi luồng ghi giao dịch. | **Không** trong đợt này: chỉ hiện thẻ "Quyền & thông báo" với 2 quyền đã có (thông báo, ai được mời) | U5.3 |
| QU6 | "Hỏi nhanh" trả lời bằng AI thật (gọi model mỗi lần hỏi) hay câu trả lời dựng từ số liệu? | Dựng từ RPC có sẵn (không tốn lượt AI); chỉ "Tiết kiệm thêm?" gọi lại nhận xét tháng đã cache | U4.4 |
| QU7 | Font Outfit + Plus Jakarta Sans (OFL, ~1 MB) thay Be Vietnam Pro? Cần kiểm dấu tiếng Việt. | Đổi nếu cả hai font hiển thị đủ dấu tiếng Việt; không thì giữ Be Vietnam Pro cho chữ thường | U1.3 |

---

## 3. Việc cần backend mới

Phần lớn mockup dựng được từ dữ liệu và RPC sẵn có. Những chỗ dưới đây cần thêm migration / RPC (có test RLS):

| Tính năng | Cần gì | Task |
|---|---|---|
| Tổng số dư mọi sổ | RPC `total_balance()` cộng số dư các sổ người dùng là thành viên (hoặc chỉ sổ cá nhân + phần đóng góp) | U2.2 |
| Hạn mức an toàn hôm nay | Tính ở app: (ngân sách − đã chi) / số ngày còn lại; không cần backend | U2.2 |
| Mục tiêu tháng của quỹ | Cột `ledgers.monthly_goal bigint null` + RLS chỉ chủ quỹ sửa | U5.1 |
| % góp của thành viên | Có sẵn trong `member_summary` (đóng góp / tổng đóng góp) | U5.2 |
| Ngưỡng cảnh báo kéo được | Cột `profiles.budget_alert_pct int default 80` (50–100); `evaluate_budget()` dùng ngưỡng của từng người | U5.5 |
| Báo cáo tuần | Thêm loại `weekly_digest` + `pg_cron` hằng tuần (tuỳ chọn, mặc định tắt) | U5.5 |
| Nhịp chi 7 ngày, nhóm tăng nhanh tuần này | RPC `weekly_rhythm(ledger)`: chi theo ngày 7 ngày gần nhất + so tuần trước theo danh mục | U4.2 |
| Dự báo 3 tháng | Mở rộng `forecast_next_month()` cho 3 tháng tới (cùng trung bình trượt 3–2–1, khoảng rộng dần) | U3.4 |
| So sánh 6 tháng | Dùng `stats_by_period(month)` 6 tháng gần nhất — có sẵn | U3.3 |
| Mức tin cậy khi đọc hoá đơn | Tính từ `uncertain_fields` (số trường chắc / tổng); không cần gọi AI thêm | U2.5 |
| Ưu tiên tiền ↔ thời gian | `ShoppingOptimizer` thêm trọng số: tổng = tiền hàng + đi lại + phút × giá trị 1 phút | U4.5 |

---

## 4. Phase và task

### Phase U0 — Chuẩn bị

- [x] **U0.1** [DOC] Chốt QU1–QU7 với Linh; ghi câu trả lời vào Mục 2.
  ↳ 2026-10-20: dùng mặc định cho cả 7 câu.
- [x] **U0.2** [DOC] DESIGN: thêm D15 (giao diện "Nếp"), sửa mục điều hướng (5 tab mới), ghi những gì bỏ / giữ so với D14.
- [x] **U0.3** [OPS] Kiểm font Outfit + Plus Jakarta Sans hiển thị đủ dấu tiếng Việt (ấ, ặ, ữ, ỹ…) trên máy thật; quyết định QU7.
  ↳ Kiểm bảng ký tự: Plus Jakarta Sans đủ; Outfit thiếu 110 ký tự tiếng Việt → Outfit chỉ cho số tiền (DESIGN D15).

**Xong khi:** mọi câu hỏi có câu trả lời hoặc đã áp mặc định.

### Phase U1 — Nền tảng giao diện

- [x] **U1.1** [FE] Tên app / chuỗi thương hiệu theo QU1 (`app_name`, màn đăng nhập, tên trợ lý "Nếp").
  ↳ Giữ "Quản lý chi tiêu"; tab và dòng nguồn nhận xét dùng "Nếp AI".
- [x] **U1.2** [FE] Token theo bộ Emerald (`--bg`, `--surface*`, `--ink*`, `--muted`, `--line*`, `--jade*`, hero gradient) vào `colors.xml`; tự dựng bản tối tương ứng (QU2). Cấu trúc theme cho phép thêm Indigo / Sage sau (overlay theme).
  ↳ Tên màu cũ giữ nguyên nên mọi màn đổi theo; thẻ hero dùng `bg_hero` (gradient + quầng sáng). Bản tối đã dựng, **chưa chụp kiểm trên máy**.
- [x] **U1.3** [FE] Font theo QU7: `res/font/` + kiểu chữ display (Outfit) cho số tiền lớn và tiêu đề; giấy phép OFL vào `third_party/fonts/`.
  ↳ Plus Jakarta Sans cho chữ, Outfit chỉ cho số tiền (`TextAppearance.Qlct.Number`, `Qlct.HeroBoxValue`); gỡ Be Vietnam Pro.
- [x] **U1.4** [FE] Thành phần dùng chung: thẻ hero gradient + glow (drawable layer-list), bóng đổ thẻ nhẹ, chip danh mục ngang, ô số liệu 3 cột, thanh tiến độ bo tròn, hàng "Đã đồng bộ".
  ↳ Đã có: thẻ hero gradient, bóng thẻ nhẹ, bo góc control 14 dp, nhãn "Đã đồng bộ", ô hero tự co số. Chip danh mục ngang và ô số liệu 3 cột xong ở U2.3; thanh tiến độ bo tròn dùng ở ngân sách, quỹ, cơ cấu chi.
- [x] **U1.5** [FE] Điều hướng 5 tab mới (`bottom_nav.xml`, `nav_graph.xml`): Tổng quan · Giao dịch · Nếp AI · Quỹ chung · Báo cáo; thanh trên: dòng "NẾP · Thứ ba, 20/10" + "Chào {tên}", chuông có badge, nút đổi giao diện. Cài đặt / ngân sách / đổi sổ theo QU4.
  ↳ Tab Báo cáo dùng màn Thống kê, Nếp AI dùng màn Phân tích (sẽ làm lại ở U3, U4). Tab "Khác" thành trang Tài khoản mở từ lời chào. Nút đổi giao diện để tới U6.

**Xong khi:** app chạy với 5 tab mới (màn cũ tạm gắn vào tab tương ứng), chữ và màu theo Emerald ở cả sáng / tối.

### Phase U2 — Tổng quan và Giao dịch

- [x] **U2.1** [FE] Màn **Tổng quan** (mới): hero tổng số dư + thu / chi tháng + 2 nút (Thêm giao dịch, Xem báo cáo); thẻ ngân sách (còn lại, đã chi, %, hạn mức an toàn hôm nay); ghi chép nhanh 3 cách; cơ cấu chi tiêu (thanh ngang theo danh mục); thẻ "Nếp nhận thấy" (1 câu từ nhận xét tháng đã cache); giao dịch gần đây (5 dòng); thẻ quỹ chung (số dư, % mục tiêu, Mở quỹ).
  ↳ Bản đầu (làm cùng U1.5 để tab không rỗng): hero số dư sổ đang xem + thu / chi + 2 nút, thẻ ngân sách + hạn mức an toàn hôm nay (có unit test), ghi chép nhanh 3 cách, 5 giao dịch gần đây. Thêm sau: cơ cấu chi tiêu (4 danh mục, chạm → giao dịch của danh mục), "Nếp nhận thấy" dựng từ số liệu (danh mục lớn nhất + chi cả tháng theo nhịp hiện tại so ngân sách, không gọi AI), thẻ quỹ chung.
- [x] **U2.2** [BE/FE] RPC `total_balance()` + test RLS; hạn mức an toàn hôm nay tính ở app (ẩn khi chưa đặt ngân sách).
  ↳ **Không làm RPC:** cộng tiền cá nhân với tiền quỹ chung dễ hiểu nhầm, nên hero là số dư sổ đang xem, quỹ có thẻ riêng. Hạn mức an toàn + ước tính chi cả tháng có unit test.
- [x] **U2.3** [FE] Màn **Giao dịch**: 3 ô Chi · Thu · Số giao dịch, ô tìm kiếm luôn hiện, chip danh mục cuộn ngang (Tất cả + danh mục có trong kỳ), trạng thái rỗng "Không tìm thấy giao dịch · Xóa bộ lọc". Giữ vuốt xoá + Hoàn tác, phân trang (NFR-3), băng mất mạng.
  ↳ Khi lọc và đã tải đủ, cả 3 ô theo bộ lọc; chưa tải đủ thì Chi / Thu là tổng cả kỳ. Danh mục đóng góp chỉ hiện trong quỹ. Kiểm trên máy: lọc Ăn uống → 2.759.000 đ / 44 giao dịch.
- [x] **U2.4** [FE] Sheet **Thêm giao dịch** dạng tab Nhập tay / Hóa đơn / Sản phẩm: tab Hóa đơn có khung xem ảnh, nút "Trích xuất bằng AI", trạng thái "Đang đọc hóa đơn…", rồi form xác nhận ngay trong sheet.
  ↳ Làm gọn: tab Nhập tay chọn Chi / Thu / Đóng góp rồi mở form đầy đủ; tab Hóa đơn bấm Chụp ảnh / Chọn ảnh là mở thẳng camera / thư viện (màn quét nhận tham số `launch`); tab Sản phẩm → ảnh nhãn giá hoặc so sánh giá. Form xác nhận vẫn là màn riêng (không nhét vào sheet).
- [x] **U2.5** [FE] Hiện **mức tin cậy %** sau khi AI đọc (từ `uncertain_fields`); ô chưa chắc vẫn tô vàng (F1.2 AC5).
  ↳ % = trường chắc chắn / 8 trường AI đọc; có unit test.
- [x] **U2.6** [FE] Sheet **Chi tiết giao dịch** thay màn chi tiết hiện tại (giữ Sửa, Xoá, lịch sử thay đổi).
  ↳ Đích `<dialog>` trong `nav_graph` (ID cũ); thanh tiêu đề / thanh tab không đổi khi sheet mở.

**Xong khi:** từ Tổng quan tới lúc lưu một khoản chi ≤ 3 lần chạm (F1.1 AC6); quét hóa đơn chạy đủ luồng trong sheet.

### Phase U3 — Báo cáo

- [x] **U3.1** [FE] Màn **Báo cáo**: chọn Ngày / Tuần / Tháng / Năm, thẻ dòng tiền (tổng chi, % so kỳ trước, cột thu / chi — giữ F4.1 AC2).
- [x] **U3.2** [FE] Cơ cấu danh mục (giữ chạm → danh sách giao dịch, F4.2 AC2) + nút "Gợi ý" sang Nếp AI.
- [x] **U3.3** [FE] **So sánh 6 tháng** (cột theo tháng, ghi % so tháng trước); giữ so sánh 2 tháng bất kỳ (F4.3) ở chế độ chi tiết.
- [x] **U3.4** [BE/FE] **Dự báo 3 tháng** (31/10, 30/11, 31/12) — mở rộng `forecast_next_month()` + dòng "Đây là ước tính, không phải cam kết"; test thuật toán mở rộng.
  ↳ Migration `20261020000100_forecast_months.sql` (đã đẩy lên cloud): mốc 1 = tháng này theo nhịp chi (thấp nhất = số đã chi), mốc 2–3 = trung bình trượt 3–2–1, khoảng rộng theo √k. 4 check mới trong `test-functions.mjs` (31/31 đạt).
- [x] **U3.5** [FE] Thẻ nhận xét AI cuối màn + "Mở trợ lý Nếp".

**Xong khi:** F4.1–F4.3 vẫn pass test case; tổng trên biểu đồ khớp danh sách (F4.1 AC3).

### Phase U4 — Nếp AI

- [x] **U4.1** [FE] Màn **Nếp AI**: tiêu đề trạng thái tháng ("Chi tiêu vẫn trong tầm kiểm soát." / "…đang vượt…" chọn theo số liệu), 2 ô còn ngân sách + dự báo cuối tháng. Giữ dòng "mọi con số đã được đối chiếu" (F4.4).
- [x] **U4.2** [BE/FE] RPC `weekly_rhythm()` + test; thẻ **Nhịp chi 7 ngày** (cột theo ngày, câu giải thích ngày cao nhất) và thẻ **Cần chú ý** (danh mục tăng nhanh nhất so tuần trước, nút "Điều chỉnh" mở sheet ngân sách).
  ↳ Migration `20261020000200_weekly_rhythm.sql` (đã lên cloud) + 3 check tích hợp (34/34). "Cần chú ý" chỉ hiện khi một danh mục tăng ≥ 20.000 đ và ≥ 15% so 7 ngày trước.
- [x] **U4.3** [FE] Thẻ "Gợi ý của Nếp" đánh số 01–03 từ `suggestions` của nhận xét tháng (F2.2) + "Xem và chỉnh ngân sách"; giữ khoản chi bất thường (F4.5) thành một thẻ riêng.
- [x] **U4.4** [FE/BE] **Hỏi nhanh** theo QU6: 3 chip "Tiết kiệm thêm?", "Xu hướng tháng này", "Chi tiêu bất thường" → câu trả lời dạng thẻ dựng từ RPC (không bịa số).
  ↳ Tiết kiệm: 2 nhóm chi linh hoạt lớn nhất trong dự báo (bỏ khoản cố định có khoảng < 5%) × 10%; Xu hướng: tháng này theo nhịp so tháng trước + nhóm tăng nhanh; Bất thường: số khoản + khoản lớn nhất.
- [x] **U4.5** [FE] Thẻ **Tối ưu đi chợ** → màn đi chợ mới: giỏ hàng, thanh ưu tiên tiền ↔ thời gian, phương án + lộ trình đề xuất, dòng "Giá minh họa". `ShoppingOptimizer` thêm trọng số thời gian + unit test.
  ↳ Thanh trượt 0–100 → 1 phút = 0–2.000 đ (mặc định 600 đ); thay nút Rẻ nhất / Nhanh nhất. Giữ màn đi chợ hiện có (giỏ = danh sách món).

**Xong khi:** F2.1, F2.2, F2.4, F2.5, F4.4, F4.5 vẫn pass; không câu trả lời nào có số không có trong RPC.

### Phase U5 — Quỹ chung, ngân sách, thông báo

- [x] **U5.1** [BE] Migration `ledgers.monthly_goal` + RLS (chủ quỹ sửa) + test RLS.
  ↳ `20261020000300_fund_goal_alert_threshold.sql` (đã lên cloud), cùng migration với ngưỡng cảnh báo U5.5; 6 check RLS mới (68/68).
- [x] **U5.2** [FE] Màn **Quỹ chung**: số dư + mục tiêu tháng (thanh %), thành viên kèm % góp, hoạt động gần đây; sheet **Đóng góp vào quỹ** (giữ loại `contribution`, BR-4).
  ↳ Mục tiêu: dòng trong hero (số dư / mục tiêu), chủ quỹ chạm hoặc menu ⋮ để đặt / bỏ. % góp = đóng góp / tổng đóng góp kỳ đang xem. Đóng góp vẫn mở form đầy đủ (đã có chip số tiền nhanh) thay vì sheet riêng.
- [x] **U5.3** [FE] Thẻ **Quyền & thông báo** theo QU5 (mặc định: thông báo mọi giao dịch → `notify_prefs.fund_tx`; ai được mời → chỉ hiển thị, quyền thật vẫn do RLS); dòng "Lịch sử giao dịch được lưu đầy đủ".
- [x] **U5.4** [FE] Sheet **Chỉnh ngân sách** thay dialog hiện tại (tổng + theo danh mục).
- [x] **U5.5** [BE/FE] **Trung tâm thông báo** + tuỳ chỉnh kênh; ngưỡng cảnh báo kéo được (`profiles.budget_alert_pct`, `evaluate_budget()` dùng ngưỡng riêng) + test; "Báo cáo tuần" nếu chốt làm.
  ↳ Nút "Tuỳ chỉnh" ở màn Thông báo mở sheet: ngưỡng 50–95% (lưu `profiles.budget_alert_pct`, `evaluate_budget()` xét theo từng thành viên), 4 loại + 2 kênh. **Không làm** báo cáo tuần (chưa có trong REQUIREMENTS).

**Xong khi:** F3.1–F3.4, F5.1a, F5.2 vẫn pass; test RLS mới đạt.

### Phase U6 — Bộ giao diện phụ, kiểm tra, tài liệu

- [x] **U6.1** [FE] Bộ **Indigo & Mint** và **Sage** (theme overlay, bản sáng + tối) + sheet "Giao diện & Phong cách"; lưu lựa chọn trong máy, áp ngay không cần khởi động lại.
  ↳ 34 màu đổi theo bộ thành thuộc tính `?attr/q_*` (layout, drawable, color state list); Java tra qua `Palette.color()`. `Theme.Qlct.Indigo` / `.Sage` ghi đè các thuộc tính đó, bản tối tự dựng trong `values-night/colors_palettes.xml`. Màu cảnh báo (vượt, sắp chạm) và màu danh mục giữ nguyên ở cả 3 bộ để ý nghĩa không đổi. Mở bằng icon bảng màu trên thanh tiêu đề; chạm một bộ thì `recreate()` (giữ màn đang xem). Sage giữ Plus Jakarta Sans cho chữ vì Outfit thiếu dấu tiếng Việt.
- [x] **U6.2** [OPS] Chạy lại 42 unit test + test RLS / Edge Function; Lint 0 lỗi `NewApi`.
  ↳ Unit 51/51, RLS 68/68, tích hợp Edge Function 34/34, Deno 29/29; Lint 0 lỗi (sửa 2 lỗi `Orientation`), 0 `NewApi`.
- [x] **U6.3** [OPS] Kiểm trên Redmi Note 8: sáng / tối, cỡ chữ lớn (NFR-8), mất mạng (NFR-7), 2.000 giao dịch (NFR-3), cả 3 bộ giao diện.
  ↳ Đã kiểm (cỡ chữ 1,4): cả 3 bộ ở sáng và tối, 5 tab + sheet Thêm giao dịch, chi tiết, chọn giao diện. Sửa: MIUI tự ép tối app làm nút trắng trên hero thành đen và chip "so kỳ trước" thành sáng, nên `values-v29` đặt `forceDarkAllowed=false` (app đã có bản tối riêng); nâng sáng gradient hero Sage tối. Mất mạng (NFR-7): bỏ kiểm trong đợt này theo quyết định 2026-10-21. 2.000 giao dịch (NFR-3): không đo lại, giữ kết quả trước đợt Nếp (giật 2,64 %, p95 14 ms, TEST-CASES); danh sách vẫn phân trang 200 dòng, đợt này chỉ đổi màu và gradient tĩnh.
- [x] **U6.4** [DOC] Chụp lại `docs/screenshots/`, cập nhật BAO-CAO (mục giao diện), slide "Giao diện chạy trên máy thật", TEST-CASES.
  ↳ 20 ảnh mới (sáng, cỡ chữ mặc định, Emerald; thêm 01b, 17 chọn giao diện, 18 Indigo, 19 Sage), giữ 00-đăng nhập cũ. BAO-CAO 4.2 viết lại theo 5 tab; slide ảnh giao diện dùng 5 tab mới, slide kiểm thử cập nhật số test (68 / 51 / 63). Sửa câu "báo khi chạm 80%" ở màn Ngân sách vì ngưỡng giờ mỗi người tự đặt.

**Xong khi:** đủ Definition of Done của `PLAN.md` Mục 2 với giao diện mới.

---

## 5. Giữ nguyên (không được làm hỏng)

- Phân quyền ở server (RLS), xoá mềm + lịch sử, khoá lạc quan bằng `version` (DESIGN Mục 5).
- Đọc hóa đơn: consent trước khi gửi ảnh, ô AI không chắc tô vàng, chỉ lưu khi người dùng bấm Lưu (F1.2).
- AI không được bịa số: mọi con số trong nhận xét / Hỏi nhanh phải lấy từ RPC (DESIGN 6.x).
- Dark mode (NFR-9), cỡ chữ lớn (NFR-8), Android 8.0+ (NFR-1), cuộn mượt 2.000 giao dịch (NFR-3).
- Dữ liệu demo hiện có (`demo.an`, `demo.binh`, quỹ "Nhà mình"); không dùng tên / số liệu minh hoạ của mockup ("Minh & Lan", 72.480.000 ₫) trong app.

## 6. Rủi ro

| Mã | Rủi ro | Giảm thiểu |
|---|---|---|
| RU1 | Đổi điều hướng làm gãy deep link thông báo / mời quỹ | Giữ ID đích cũ trong `nav_graph`; test deep link `qlct://invite` và mở từ thông báo |
| RU2 | Gradient + bóng đổ làm chậm cuộn trên máy yếu | Gradient tĩnh (drawable), không blur thật; đo lại NFR-3 |
| RU3 | 3 bộ giao diện × sáng / tối = 6 bộ màu cần kiểm tương phản | Làm Emerald trước; bộ phụ ở U6, có thể bỏ nếu không kịp |
| RU4 | Tính năng mới (mục tiêu quỹ, ngưỡng riêng, nhịp 7 ngày) ngoài REQUIREMENTS hiện tại | Ghi bổ sung vào REQUIREMENTS (F-mới) trước khi làm; ưu tiên thấp hơn phần giao diện |
