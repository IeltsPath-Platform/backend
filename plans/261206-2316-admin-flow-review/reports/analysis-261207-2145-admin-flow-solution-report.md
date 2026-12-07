# Luồng Admin: phương án sửa và câu hỏi cần chốt

Ngày 07/12/2026. Đối chiếu trên nhánh `feat/admin-root-protection` (BE và FE). Phân tích này viết trước khi sửa code. Sau đó đã làm D0 (bỏ admin sửa họ tên, SĐT); phần còn lại chưa làm.

## 1. Kết luận

- Hướng của `plan.md` đúng. Tài liệu Dead-letter là chi tiết cho mục 10 (câu D6).
- Chưa nên code theo nguyên văn: còn 8 chỗ hở (mục 3), trong đó chỗ A, B làm sai ngay khi chạy.
- Đã đối chiếu code: mục 1–12 và 14 của plan khớp (mục 12 chỉ kiểm phần quyền ở backend). Mục 13 (ngày UTC) chưa kiểm.

## 2. Luồng Admin sau khi sửa

"Admin" = admin thường, "Gốc" = admin gốc.

| Thao tác | Lên chính mình | Lên người không phải admin | Lên admin khác | Lên admin gốc |
|---|---|---|---|---|
| Xem chi tiết, lịch sử | được | được | được | được |
| Sửa họ tên, SĐT | chỉ ở trang Hồ sơ | không | không | không |
| Phân quyền | không | Gốc | Gốc | không |
| Đặt lại mật khẩu | không (dùng Đổi mật khẩu) | Admin, Gốc | Gốc | không |
| Khóa, mở khóa | không | Admin, Gốc | Gốc | không |
| Chỉnh điểm | không | Admin, Gốc, chỉ học viên | không | không |

Điều kiện chung:

- Tạo tài khoản nhân sự: Admin hoặc Gốc. Tạo tài khoản ADMIN: chỉ Gốc.
- Tài khoản đã xóa (`DELETED`): chỉ xem.
- Tài khoản chỉ đăng nhập Google: không đặt lại mật khẩu.
- Không khóa hay gỡ quyền admin đang hoạt động cuối cùng.
- Mọi luật chặn ở backend; web chỉ ẩn nút cho khớp.

## 3. Chỗ hở của plan và cách sửa

**A. Lộ thông tin trình duyệt của admin (đã sửa ngày 07/12, chưa commit; còn thêm đường thứ ba là admin gỡ liên kết Google, cũng đã sửa).** `ROLE_CHANGED` và `ACCOUNT_STATUS_CHANGED` ghi không có `actorId`. `SecurityEventsController.forOwner` chỉ giấu IP và trình duyệt khi có `actorId`, nên người bị đổi quyền hoặc bị khóa (sau khi được mở) xem `/me/security-events` sẽ thấy IP đã che một phần và user agent của admin.
Sửa: thêm `actorId` vào hai sự kiện, có test. Làm đầu tiên.

**B. Bỏ ô trạng thái làm tài khoản `INACTIVE` bị kẹt.** `canToggleLock` chỉ cho `ACTIVE` và `LOCKED`. Làm D1(a) theo phase 4 thì tài khoản đã "Xóa" trước đây không còn cách bật lại.
Sửa: "Mở khóa" áp dụng cả cho `INACTIVE`. Backend `PUT /{id}/status` chỉ nhận `ACTIVE`, `LOCKED` (hiện nhận cả `INACTIVE`, `PENDING_VERIFY`).

**C. Nhân sự không còn đường xóa tài khoản.** `DeleteMyAccountUseCase` chặn nhân sự tự xóa và bảo họ nhờ quản trị viên "xóa tài khoản". Admin chỉ có khóa hoặc ngưng, không ẩn danh hóa được.
Sửa: theo câu hỏi 1.

**D. Tiêu chí "mọi thao tác đều có nhật ký" chưa đạt được như plan viết.**
- `AuthAuditSupport` ghi kiểu cố gắng hết sức: lỗi thì chỉ log cảnh báo, thao tác vẫn thành công.
- Ghi bằng transaction riêng (`REQUIRES_NEW`), nên có thể còn dòng nhật ký cho thao tác bị rollback.
- Nhật ký bị dọn sau 365 ngày.
- Điểm nằm ở DB của access, không vào được nhật ký của user-service.
- Loại sự kiện mới (`ADMIN_USER_CREATED`) phải thêm vào `GetAuthAuditEventsUseCase.EVENT_TYPES`, nếu không lọc sẽ báo lỗi.
- Khóa `reason` đang chứa tên trạng thái; lý do khóa cần khóa riêng `lockReason` trong danh sách cho phép.

Sửa: ghi tiêu chí là "thao tác thành công được ghi nhật ký (best-effort), giữ 365 ngày; điểm tra trong sổ điểm". Muốn chắc chắn tuyệt đối thì phải ghi cùng transaction (câu hỏi 4).

**E. D3 tốn hơn plan nghĩ.** "Bắt đổi mật khẩu lần đầu" phải chặn ở mọi service, tức thêm claim JWT hoặc luật ở Gateway. Email mời cần event và contract mới. Cả hai đều cần duyệt theo `AGENTS.md` §5.
Đề xuất: đợt này giữ mật khẩu tạm, làm email mời ở đợt sau.

**F. Chỉnh điểm.**
- "Chỉ học viên" mới chặn ở web. Lý do plan không kiểm ở backend ("tránh thêm cạnh HTTP") không đúng: access đã gọi user-service (`RestSaleDirectory`). Thêm một API nội bộ trả vai trò và trạng thái, gọi qua `ResilientCall`, ngoài transaction; user-service lỗi thì trả 503.
- `delta = 0` đang được nhận: từ chối. Trần phải kiểm cả hai chiều.
- Hai lần chỉnh đồng thời đụng `@Version` hoặc khóa idempotency duy nhất: cần trả 409, không phải 500 (chưa kiểm hiện trả gì).

**G. Tab hàng đợi lỗi sẽ báo thiếu.** Chỉ 15 DLQ được đăng ký (access 1, learning 3, notification 11; tài liệu ghi notification 8 là đã cũ). Ngoài danh sách còn nhiều DLQ, đáng chú ý:
- `access.grading-expiry-refund.v1.dlq`: hoàn lượt chấm cho học viên (tài liệu Dead-letter bỏ sót);
- `access.user-email-verification-state.v1.dlq`;
- phần lớn các queue `notification.learning-*`;
- hai DLQ chấm bài của assessment (assessment không có API dead-letter nào);
- các DLQ `*.user-deleted.v1.dlq`.

Sửa: đăng ký ít nhất các DLQ của access, learning, notification; màn hình ghi rõ phạm vi để "0 tin" không bị hiểu là hệ thống không lỗi.

**H. Chạy lại không phải lúc nào cũng vô hại.** Tin cũ có thể đã hết ý nghĩa (link đặt lại mật khẩu, nhắc sắp hết hạn). Một số route của notification phát lại qua exchange chung, nên consumer khác cũng nhận (ví dụ hết hạn chấm đi cả tới luồng hoàn lượt của access; consumer này ghi là idempotent).
Sửa: hộp xác nhận hiện tên hàng đợi, số tin và cảnh báo; log kèm id admin.

## 4. Đề xuất cho D1–D8

| Câu | Đề xuất | So với plan |
|---|---|---|
| D1 Xóa | Bỏ nút Xóa, chỉ Khóa/Mở khóa, kèm sửa B và C | thêm điều kiện |
| D2 API phụ | Bỏ cả bốn nhóm, kể cả gỡ Google | gọn hơn |
| D3 Tạo nhân sự | Giữ mật khẩu tạm đợt này | khác |
| D4 ADMIN kiêm vai trò | Không | giống |
| D5 Tạo CUSTOMER | Không | giống |
| D6 Dead-letter, capacity | Làm tab dead-letter; bỏ API capacity của admin (web không dùng) | giống, kèm G, H |
| D7 Cộng đồng | Bỏ quyền ADMIN (bài chia sẻ chỉ gồm mã thành tích, không có chữ tự do) | giống |
| D8 Giờ thống kê | `Asia/Ho_Chi_Minh` | giống |

Dead-letter N1–N5: đợt này làm N1 (ba service đã có API) và N3 (ghi id admin). Để sau N2 (cảnh báo), N4 (mã lỗi khi dừng giữa chừng), N5 (xem metadata) vì N4, N5 đụng thư viện dùng chung.

## 5. Thứ tự làm

1. Sửa A (nhỏ, độc lập, không chờ câu trả lời nào).
2. Bỏ `PUT /api/users/{id}` và nút "Chỉnh sửa" (D0 đã chốt).
3. user-service: D1, D2, D4, D5, lý do khóa, nhật ký, API thống kê.
4. access-service: chỉnh điểm.
5. Dead-letter, community, giờ thống kê.
6. Web, rồi tài liệu và test case.

Bỏ API nào thì web bỏ lời gọi trước hoặc cùng lúc.

## 6. Câu hỏi cho leader

1. Bỏ nút "Xóa", chỉ giữ Khóa/Mở khóa được không? Khi đó nhân sự nghỉ việc chỉ bị khóa, dữ liệu cá nhân còn nguyên. Có cần xóa hẳn (ẩn danh) tài khoản nhân sự không?
   - Đề xuất: bỏ nút; chưa làm xóa hẳn đợt này. "Mở khóa" áp dụng cả cho tài khoản đang Ngưng hoạt động.
2. Tạo tài khoản nhân sự: giữ mật khẩu tạm do admin đặt, hay làm email mời ngay đợt này?
   - Đề xuất: giữ mật khẩu tạm; email mời làm đợt sau.
3. Tài khoản ADMIN chỉ được có đúng một vai trò ADMIN?
   - Đề xuất: đúng. Tài khoản cũ đang kiêm thì giữ, chỉ chặn khi lưu lại.
4. Nhật ký quản trị: chấp nhận có thể sót khi ghi lỗi, hay bắt buộc không mất dòng nào? Cần màn nhật ký chung hay xem theo từng người là đủ?
   - Đề xuất: giữ cách ghi hiện tại (có thể sót); xem theo từng người, chưa làm màn chung.
5. Chỉnh điểm: chỉ cho học viên và chặn cả ở backend? Trần mỗi lần bao nhiêu?
   - Leader trả lời (07/12): bỏ khỏi phạm vi này, leader đã làm. Mục F và phase 2 không làm nữa.
6. Chạy lại hàng đợi lỗi: mọi admin hay chỉ admin gốc?
   - Đề xuất: mọi admin như hiện tại, thêm hộp xác nhận và ghi id người chạy vào log.
7. Khóa giám khảo hoặc nhân viên bán hàng đang có việc dở thì xử lý việc đó thế nào?
   - Đề xuất: vẫn cho khóa ngay vì lý do an toàn; chuyển giao việc xét ở đợt sau. (Chưa kiểm trong code việc dở hiện đi đâu.)
8. Đồng ý bỏ các API quản trị không màn nào dùng, không cho form nhân sự tạo học viên, bỏ quyền admin ở cộng đồng, và tính thống kê theo giờ Việt Nam không?
   - Đề xuất: đồng ý cả bốn.
9. Buổi họp còn nêu điểm nào ngoài 14 mục trong plan không?
   - Đề xuất: nếu có biên bản hoặc ghi chú họp thì gửi để đối chiếu trước khi làm.
