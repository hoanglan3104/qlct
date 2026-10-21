# Requirements — App Android quản lý chi tiêu (QLCT)

> Bản v0.2, ngày 2026-10-20. Người đọc: Linh, giảng viên, người code và người test.
> Tài liệu này nói **hệ thống phải làm gì**. Làm thế nào → [`DESIGN.md`](DESIGN.md).
> Thứ tự làm → [`PLAN.md`](PLAN.md).

Quy ước: ✅ đã chốt · ⚠️ giả định · ❓ câu hỏi mở (danh sách ở cuối [`PLAN.md`](PLAN.md)).
Ưu tiên (Must / Should / Could) lấy theo [`PLAN.md`](PLAN.md) Mục 3.

---

## 1. Glossary

| Thuật ngữ | Nghĩa | Trong code / DB |
|---|---|---|
| người dùng | Người có tài khoản trong app | `User` (`auth.users` + bảng `profiles`) |
| sổ | Nơi chứa giao dịch. Mỗi người dùng có đúng một sổ cá nhân, và có thể tham gia nhiều quỹ chung | `Ledger`, bảng `ledgers` |
| sổ cá nhân | Sổ chỉ một người dùng thấy | `ledgers.kind = 'personal'` |
| quỹ chung | Sổ nhiều người cùng quản lý (ví dụ hai vợ chồng, nhóm bạn ở trọ) | `ledgers.kind = 'shared'` |
| thành viên quỹ | Người dùng có quyền trên một quỹ chung, kèm vai trò | `LedgerMember`, bảng `ledger_members` |
| chủ quỹ | Người tạo quỹ chung, có toàn quyền trên quỹ | `ledger_members.role = 'owner'` |
| giao dịch | Một lần tiền vào hoặc ra, thuộc đúng một sổ | `Transaction`, bảng `transactions` |
| khoản thu / khoản chi | Giao dịch tiền vào / tiền ra | `transactions.type = 'income' \| 'expense'` |
| khoản đóng góp | Tiền một thành viên nộp vào quỹ chung | `transactions.type = 'contribution'` |
| danh mục | Nhóm phân loại giao dịch: Ăn uống, Mua sắm, Đi lại… | `Category`, bảng `categories` |
| hóa đơn | Ảnh hóa đơn bán lẻ, bill siêu thị, nhà hàng | `attachments.kind = 'receipt'` |
| bill chuyển khoản | Ảnh chụp màn hình xác nhận chuyển khoản của app ngân hàng / ví | `attachments.kind = 'transfer_slip'` |
| ảnh sản phẩm | Ảnh món hàng không có hóa đơn, giá nhập tay | `attachments.kind = 'product_photo'` |
| dòng hàng | Một món trên hóa đơn: tên, số lượng, đơn giá | `TransactionItem`, bảng `transaction_items` |
| ngân sách | Hạn mức chi cho một danh mục (hoặc tổng) trong một tháng | `Budget`, bảng `budgets` |
| chi tiêu bất thường | Giao dịch lệch rõ so với thói quen của chính người dùng trong cùng danh mục | `Anomaly` (tính khi đọc, không lưu bảng) |
| cửa hàng | Nơi bán có tên và vị trí | `Store`, bảng `stores` |
| bảng giá | Giá một sản phẩm tại một cửa hàng ở một thời điểm | `PriceObservation`, bảng `price_observations` |
| lộ trình mua sắm | Thứ tự ghé các cửa hàng để mua đủ một danh sách hàng | `ShoppingPlan` (tính khi đọc) |
| nhận xét AI | Đoạn văn AI viết để diễn giải số liệu thống kê của một tháng | `Insight`, bảng `insights` |

---

## 2. Actor

| Actor | Mô tả |
|---|---|
| Khách | Chưa đăng nhập. Chỉ đăng ký / đăng nhập được |
| Người dùng | Đã đăng nhập. Quản lý sổ cá nhân, tạo hoặc tham gia quỹ chung |
| Chủ quỹ | Người dùng giữ vai trò chủ trên một quỹ chung |
| Thành viên quỹ | Người dùng giữ vai trò thành viên trên một quỹ chung |
| Hệ thống AI | Dịch vụ bên ngoài đọc ảnh và viết nhận xét. Không tự ghi dữ liệu — mọi kết quả qua người dùng xác nhận hoặc chỉ để hiển thị |
| Bộ lập lịch | Tác vụ chạy định kỳ của hệ thống: kiểm tra ngân sách, phát hiện bất thường, gửi email |

---

## 3. Quy tắc nghiệp vụ chung

- **BR-1** ✅ Số tiền là VND, số nguyên, không có phần lẻ. Hiển thị dạng `35.000 đ`.
- **BR-2** Mỗi giao dịch thuộc đúng một sổ và đúng một danh mục. Khoản đóng góp chỉ có trong quỹ chung.
- **BR-3** Giao dịch sinh ra từ AI **không bao giờ được lưu khi người dùng chưa xác nhận**.
- **BR-4** Số dư sổ = tổng khoản thu + tổng khoản đóng góp − tổng khoản chi.
- **BR-5** Trong quỹ chung, sửa hoặc xoá giao dịch không làm mất lịch sử: luôn xem được giá trị cũ,
  ai sửa, lúc nào.
- **BR-6** Ngày giao dịch là ngày người dùng chọn (mặc định hôm nay), không phải ngày nhập. Múi giờ
  `Asia/Ho_Chi_Minh`.
- **BR-7** Danh mục mặc định — khoản chi: Ăn uống, Mua sắm, Đi lại, Sinh hoạt (điện, nước, internet),
  Nhà ở, Sức khỏe, Học tập, Giải trí, Hiếu hỉ, Khác. Khoản thu: Lương, Thưởng, Được cho / tặng,
  Thu khác. Người dùng thêm được danh mục riêng; không xoá được danh mục mặc định.

---

## 4. Functional Requirements

Mỗi requirement có Acceptance Criteria (AC) viết được thành test case. Mã khớp với [`PLAN.md`](PLAN.md).

### F0. Tài khoản

**F0.1 Đăng ký, đăng nhập, đăng xuất** — Must
⚠️ Giả định: đăng ký bằng email + mật khẩu; đăng nhập Google là tuỳ chọn thêm nếu kịp.

- AC1: Đăng ký với email đã tồn tại → báo lỗi "Email đã được sử dụng", không tạo tài khoản mới.
- AC2: Đăng ký xong → người dùng có sẵn một sổ cá nhân và bộ danh mục mặc định (BR-7).
- AC3: Tắt app, mở lại → vẫn đăng nhập, không phải nhập lại mật khẩu.
- AC4: Đăng nhập cùng tài khoản trên máy thứ hai → thấy cùng dữ liệu.

### F1. Quản lý thu chi cá nhân

**F1.1 Nhập giao dịch thủ công** — Must

- AC1: Thêm khoản chi gồm số tiền, danh mục, ngày, ghi chú (tuỳ chọn) → xuất hiện ở đầu danh sách
  ngày tương ứng, số dư giảm đúng số tiền.
- AC2: Số tiền ≤ 0 hoặc để trống → không lưu được, báo lỗi ngay tại ô nhập.
- AC3: Sửa số tiền một giao dịch → số dư và mọi biểu đồ liên quan cập nhật theo.
- AC4: Xoá giao dịch → app hỏi xác nhận; sau khi xoá có "Hoàn tác" trong 5 giây.
- AC5: Lọc danh sách theo khoảng ngày, danh mục, loại (thu / chi); tìm theo ghi chú.
- AC6: Từ màn hình chính tới lúc lưu xong một khoản chi: ≤ 3 lần chạm cộng phần gõ số tiền.

**F1.2 Trích xuất giao dịch từ ảnh hóa đơn / bill chuyển khoản** — Must

- AC1: Người dùng chụp mới hoặc chọn ảnh từ thư viện; chọn loại "Hóa đơn" hoặc "Bill chuyển khoản"
  (hoặc để app tự nhận).
- AC2: Lần đầu dùng tính năng, app hiện thông báo ảnh sẽ được gửi tới dịch vụ AI bên ngoài để đọc, và
  chỉ tiếp tục khi người dùng đồng ý.
- AC3: Với hóa đơn: app điền sẵn số tiền tổng, ngày, tên cửa hàng, gợi ý danh mục; nếu đọc được thì
  kèm danh sách dòng hàng (tên, số lượng, đơn giá).
- AC4: Với bill chuyển khoản: app điền sẵn số tiền, ngày giờ, tên người nhận, nội dung chuyển khoản.
  **Số tài khoản không được lưu đầy đủ trong dữ liệu giao dịch** — chỉ giữ 4 số cuối. Ảnh gốc vẫn
  chứa số đầy đủ, nên ảnh chỉ thành viên của sổ đó xem được.
- AC5: Kết quả hiện ở **màn xác nhận**; người dùng sửa được mọi trường trước khi lưu (BR-3). Trường AI
  không chắc chắn được đánh dấu để người dùng chú ý.
- AC6: Ảnh không đọc được (không có chữ, quá mờ) → báo rõ lý do và cho chuyển sang nhập tay với ảnh
  đã đính kèm, không mất ảnh.
- AC7: Từ lúc gửi ảnh tới lúc hiện màn xác nhận ≤ 15 giây với mạng 4G (đo trên bộ ảnh mẫu, p90).
- AC8: Trên bộ ảnh mẫu của spike (PLAN P0.3–P0.4): số tiền đúng ≥ 90%, ngày đúng ≥ 85%.
- AC9: Ảnh gốc được lưu kèm giao dịch và xem lại được.

**F1.3 Ghi khoản chi bằng ảnh sản phẩm** — Must

- AC1: Chụp ảnh món hàng, nhập tên sản phẩm, giá, (tuỳ chọn) cửa hàng → lưu thành một khoản chi có ảnh
  đính kèm.
- AC2: Nếu có chọn cửa hàng, giá đó được thêm vào bảng giá (dùng cho F2.3).
- AC3: Ảnh được nén trước khi tải lên; một ảnh lưu trữ ≤ 500 KB.

**F1.4 Tự động phân loại danh mục** — Must

- AC1: Khi nhập tay hoặc từ ảnh, app gợi ý sẵn một danh mục; người dùng đổi được.
- AC2: Người dùng đổi danh mục cho giao dịch ở cửa hàng X (hoặc ghi chú chứa từ khoá Y) → các giao dịch
  sau ở X (hoặc chứa Y) được gợi ý danh mục mới.
- AC3: Trên bộ 50 giao dịch mẫu có nhãn sẵn: gợi ý đúng ≥ 80%.

### F3. Quỹ chung

**F3.1 Tạo quỹ chung và mời thành viên** — Must

- AC1: Người dùng tạo quỹ với tên và (tuỳ chọn) mô tả → trở thành chủ quỹ.
- AC2: Chủ quỹ tạo mã mời / link mời; người nhận mở link hoặc nhập mã → tham gia với vai trò thành viên.
- AC3: Mã mời hết hạn sau 7 ngày ⚠️ hoặc khi chủ quỹ huỷ.
- AC4: Một người dùng tham gia được nhiều quỹ; chuyển giữa sổ cá nhân và các quỹ từ một chỗ.

**F3.2 Theo dõi đóng góp và thu chi theo thành viên** — Must

- AC1: Mỗi giao dịch trong quỹ ghi rõ ai tạo.
- AC2: Màn tổng quan quỹ hiển thị số dư, và với mỗi thành viên: tổng đóng góp, tổng chi đã ghi, trong
  kỳ đang chọn.
- AC3: Lọc giao dịch trong quỹ theo thành viên.

**F3.3 Đồng bộ giao dịch và số dư** — Must

- AC1: Máy A thêm giao dịch vào quỹ → máy B đang mở quỹ đó thấy giao dịch mới và số dư mới trong
  ≤ 5 giây (khi cả hai có mạng).
  Bản tối thiểu (PLAN Mục 3): máy B thấy khi mở lại màn hình hoặc kéo để làm mới.
- AC2: Hai người thêm giao dịch cùng lúc → không mất giao dịch nào, số dư hai máy giống nhau.

**F3.4 Phân quyền và lịch sử minh bạch** — Must

| Hành động | Chủ quỹ | Thành viên |
|---|---|---|
| Xem giao dịch, số dư, lịch sử | ✓ | ✓ |
| Thêm khoản thu / chi / đóng góp | ✓ | ✓ |
| Sửa / xoá giao dịch của chính mình | ✓ | ✓ |
| Sửa / xoá giao dịch của người khác | ✓ | ✗ |
| Mời / xoá thành viên, đổi tên quỹ, xoá quỹ | ✓ | ✗ |

⚠️ Giả định 2 vai trò. Vai trò "Chỉ xem" là Could.

**F3.5 Duyệt chi trong quỹ** — Should (thêm 2026-10-21 theo giao diện Nếp mới, NEW-DESIGN-PLAN ND2)

- AC1: Chủ quỹ bật / tắt duyệt chi và đặt mức (mặc định 1.000.000 đ); thành viên không đổi được.
- AC2: Khi bật, khoản chi của thành viên từ mức đó trở lên không ghi thẳng mà thành yêu cầu "Chờ duyệt"; chủ quỹ
  nhận thông báo.
- AC3: Khoản chờ duyệt không tính vào số dư, thống kê, ngân sách, dự báo cho tới khi được duyệt.
- AC4: Chủ quỹ duyệt (thành giao dịch đứng tên người gửi, giữ món và ảnh) hoặc từ chối (kèm lý do); người gửi nhận
  kết quả. Người gửi huỷ được yêu cầu còn chờ.
- AC5: Chủ quỹ cho phép / không cho phép thành viên tạo mã mời (mặc định chỉ chủ quỹ).

- AC1: Mọi quyền trong bảng được **kiểm ở phía server**, không chỉ ẩn nút: thành viên gửi thẳng yêu
  cầu sửa giao dịch của người khác → bị từ chối.
- AC2: Mở một giao dịch trong quỹ → xem được toàn bộ lịch sử: tạo bởi ai, lúc nào; mỗi lần sửa ghi giá
  trị trước / sau, ai sửa, lúc nào; giao dịch đã xoá vẫn xem được trong mục "Đã xoá".
- AC3: Thành viên rời quỹ hoặc bị xoá → giao dịch họ đã tạo vẫn còn và vẫn ghi tên họ.

### F4. Thống kê và trực quan hoá

**F4.1 Biểu đồ thu chi theo thời gian** — Must

- AC1: Chọn kỳ: ngày (trong tuần), tuần (trong tháng), tháng (trong năm), năm.
- AC2: Biểu đồ cột thu và chi cạnh nhau; chạm một cột → hiện số tiền chính xác.
- AC3: Tổng trên biểu đồ khớp tổng tính tay từ danh sách giao dịch cùng kỳ (sai số 0 đ).

**F4.2 Cơ cấu chi tiêu theo danh mục** — Must

- AC1: Biểu đồ tròn / donut theo danh mục cho kỳ đang chọn, kèm % và số tiền.
- AC2: Chạm một danh mục → mở danh sách giao dịch của danh mục đó trong kỳ.

**F4.3 So sánh giữa các tháng** — Must

- AC1: Chọn 2 tháng → bảng so sánh theo danh mục: số tiền mỗi tháng, chênh lệch, % tăng / giảm.

**F4.4 AI nhận xét xu hướng** — Should

- AC1: Màn "Nhận xét tháng này" có đoạn văn ≤ 150 từ: danh mục tăng / giảm mạnh nhất, so với tháng
  trước, giao dịch bất thường (F5.1b) nếu có.
- AC2: **Mọi con số trong nhận xét phải khớp với số liệu thống kê** của cùng tháng hiển thị trong app.
- AC3: Nhận xét được lưu lại; mở lại màn hình không gọi AI lần nữa trừ khi dữ liệu tháng đó đổi.
- AC4: Có dưới 10 giao dịch trong tháng → hiện "Chưa đủ dữ liệu để nhận xét" thay vì gọi AI.

**F4.5 Dự báo chi tiêu** — Should

- AC1: Dự báo tổng chi tháng tới và theo từng danh mục, hiển thị kèm khoảng (thấp – cao), không chỉ
  một con số.
- AC2: Có dưới 2 tháng dữ liệu → hiện "Cần ít nhất 2 tháng dữ liệu".

### F2. AI phân tích và tối ưu chi tiêu

**F2.1 Phân tích thói quen mua sắm** — Should

- AC1: Hiển thị ít nhất: ngày trong tuần chi nhiều nhất, khung giờ chi nhiều nhất (nếu có giờ), 3 cửa
  hàng ghé nhiều nhất, danh mục chiếm tỷ trọng cao nhất trong 3 tháng gần nhất.
- AC2: Các chỉ số trên do hệ thống tính; AI chỉ viết phần diễn giải.

**F2.2 Đề xuất tiết kiệm và điều chỉnh ngân sách** — Should

- AC1: Đưa ra 1–3 đề xuất cụ thể, mỗi đề xuất gắn với một danh mục và một con số (ví dụ "Giảm Ăn uống
  xuống 1.800.000 đ / tháng").
- AC2: Đề xuất chỉnh ngân sách có nút "Áp dụng"; **không tự đổi ngân sách** khi người dùng chưa bấm.

**F2.3 So sánh giá giữa các cửa hàng** — Could

- AC1: Tìm một sản phẩm → danh sách cửa hàng có giá, sắp xếp từ rẻ tới đắt, kèm ngày ghi nhận giá.
- AC2: Nguồn giá: dòng hàng trên hóa đơn (F1.2), ảnh sản phẩm có cửa hàng (F1.3), và dữ liệu mẫu.
- AC3: Giá cũ hơn 90 ngày ⚠️ được đánh dấu "có thể đã thay đổi".

**F2.4 Tối ưu lộ trình mua sắm** — Could

- AC1: Đầu vào: danh sách sản phẩm cần mua, điểm xuất phát (vị trí GPS, một cửa hàng trong danh sách, hoặc
  toạ độ / link Google Maps dán vào — thay cho chọn trên bản đồ, xem DESIGN D7), chi phí đi lại mỗi km
  (mặc định ⚠️ 2.000 đ / km cho xe máy).
- AC2: Đầu ra: tối đa 3 phương án, mỗi phương án có: các cửa hàng theo thứ tự ghé, tổng tiền hàng,
  chi phí đi lại, tổng quãng đường, thời gian ước tính.
- AC3: Người dùng sắp xếp phương án theo "Tổng chi phí thấp nhất" hoặc "Nhanh nhất".
- AC4: Sản phẩm không có giá ở cửa hàng nào → liệt kê riêng "Chưa có dữ liệu giá", không làm hỏng
  phần còn lại.

**F2.5 Gợi ý mua ở một hay nhiều cửa hàng** — Could

- AC1: Trong các phương án của F2.4 luôn có ít nhất một phương án "Mua hết ở một cửa hàng" (nếu có cửa
  hàng bán đủ) để người dùng so sánh.
- AC2: Hiển thị số tiền tiết kiệm được của phương án tốt nhất so với phương án một cửa hàng.

### F5. Cảnh báo và thông báo

**F5.1a Cảnh báo vượt ngân sách** — Must

- AC1: Người dùng đặt ngân sách tháng cho từng danh mục và / hoặc tổng.
- AC2: Tổng chi danh mục chạm 80% ⚠️ → một thông báo; chạm 100% → một thông báo nữa. Mỗi ngưỡng chỉ báo
  một lần mỗi tháng.
- AC3: Màn ngân sách hiển thị thanh tiến độ đã chi / ngân sách cho từng danh mục.

**F5.1b Cảnh báo giao dịch bất thường** — Should

- AC1: Giao dịch mới lệch rõ so với thói quen của chính người dùng trong cùng danh mục → thông báo
  kèm lý do ("cao gấp 4 lần mức thường chi cho Ăn uống").
- AC2: Danh mục có dưới 5 giao dịch trước đó → không cảnh báo (chưa đủ dữ liệu).
- AC3: Trên dữ liệu mẫu 3 tháng có cài sẵn 5 giao dịch bất thường: phát hiện ≥ 4, báo nhầm ≤ 2.

**F5.2 Kênh thông báo** — Should (push là Must)

- AC1: Thông báo hiện trên thanh thông báo của điện thoại, kể cả khi app đang đóng.
- AC2: Email: cảnh báo vượt 100% ngân sách và tóm tắt cuối tháng ⚠️.
- AC3: Người dùng bật / tắt từng loại thông báo và từng kênh trong Cài đặt.
- AC4: Trong quỹ chung, thành viên khác nhận thông báo khi có giao dịch mới (tắt được).
- AC5: Tóm tắt tuần (thứ Hai, 8:00) bật / tắt được; gửi trong app, push và email (thêm 2026-10-21).
- AC6: Người dùng đặt được địa chỉ email nhận thông báo khác email đăng nhập (thêm 2026-10-21).

**F5.3 Phân tích thói quen sinh hoạt** — Could
❓ Chưa viết được AC — xem PLAN Q2. ⚠️ Nếu không có yêu cầu riêng, gộp vào F2.1.

---

## 5. Non-Functional Requirements

| Mã | Yêu cầu | Cách kiểm |
|---|---|---|
| NFR-1 | Chạy trên Android 8.0 (API 26) trở lên | Cài APK trên máy / emulator API 26 và bản mới nhất |
| NFR-2 | Mở app tới khi thấy màn hình chính ≤ 3 giây trên máy tầm trung (đã đăng nhập) | Đo 5 lần, lấy trung bình |
| NFR-3 | Danh sách 2.000 giao dịch cuộn không giật | Nạp dữ liệu mẫu, kiểm bằng mắt + Profiler |
| NFR-4 | Người dùng chỉ đọc / ghi được sổ mình là thành viên — kiểm ở server | Test gọi API bằng tài khoản không phải thành viên → bị từ chối |
| NFR-5 | Không có khoá bí mật của dịch vụ AI trong APK hay trong repo | Tìm chuỗi key trong APK đã giải nén và trong git history |
| NFR-6 | Không lưu đầy đủ số tài khoản ngân hàng trong dữ liệu giao dịch; ảnh đính kèm chỉ thành viên sổ mở được (F1.2 AC4) | Kiểm dữ liệu trong DB sau khi trích bill mẫu; mở link ảnh bằng tài khoản khác → bị từ chối |
| NFR-7 | Mất mạng giữa chừng → không crash, báo "Không có kết nối", giữ nguyên dữ liệu đang nhập | Tắt mạng ở từng màn hình chính |
| NFR-8 | Giao diện tiếng Việt đầy đủ dấu, không bị cắt chữ ở cỡ chữ hệ thống lớn nhất | Kiểm từng màn ở font scale 1.3 |
| NFR-9 | Hỗ trợ dark mode | Kiểm từng màn ở chế độ tối |

---

## 6. Ngoài phạm vi

- iOS, web.
- Tự động đọc SMS / thông báo biến động số dư của ngân hàng.
- Kết nối trực tiếp tài khoản ngân hàng / ví điện tử.
- Nhiều loại tiền tệ.
- Hoạt động đầy đủ khi offline (ghi khi mất mạng rồi đồng bộ sau). Xem DESIGN D3.
- Đăng lên Google Play.
