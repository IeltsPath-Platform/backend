# Phase 06: Một cơ chế retry consumer

Finding: F4, F6 (Medium). Effort: M. **Đã duyệt (02/12/2026)**: đổi hành vi `MessageRetry` là đổi pattern dùng chung (`AGENTS.md` §5), đã được duyệt cùng việc gộp các cơ chế retry về một helper. `feat/ai-result-report` đã merge (PR #263); hai consumer nhánh đó thêm cũng dùng `MessageRetry` và nằm trong phạm vi phase này.

Ưu tiên: làm ngay sau phase 1. Production chạy 1 instance mỗi service (quyết định 02/12/2026), nhưng lỗi mất message khi retry không phụ thuộc số instance: kết nối tới broker rớt đúng lúc gửi bản retry thì một instance cũng mất.

## Context

Ba cơ chế retry đang chạy song song:

1. `shared/common-events/.../messaging/MessageRetry.java`: `retryLater` gửi message sang retry queue (`rabbit.send("", retryQueue, message)`) rồi trả về; listener ack bản gốc. Không chờ broker xác nhận, nên có cửa sổ mất message khi kết nối rớt giữa hai bước. 20 file gọi `retryLater`.
2. Listener tự đọc header `x-death` và tự park vào DLQ có chờ confirm (ví dụ `learning/infrastructure/messaging/UserDeletedListener.java:67-99`). 14 file.
3. Retry riêng của consumer assessment ở learning và consumer Community ở notification (ghi trong `AGENTS.md` §3.5).

`UserDeletedListener` có 8 bản gần giống nhau (access, assessment, community, content, game, learning, library, notification).

## Requirements

1. Bản gốc chỉ được ack sau khi bản retry đã được broker xác nhận; không xác nhận được thì bản gốc được trả lại hàng đợi.
2. Một helper trong `common-events` cho cả retry lẫn park vào DLQ; listener không tự đọc `x-death`.
3. Service consumer vẫn sở hữu tên queue, retry queue, DLQ (không đưa tên vào thư viện, trừ bốn queue chấm bài đã là ngoại lệ).
4. Số lần thử, độ trễ, tên queue của từng consumer giữ nguyên.

## Implementation steps

1. **Khóa hành vi.** Liệt kê mọi consumer (queue, cơ chế, số lần thử, độ trễ, DLQ) vào `reports/`. Xác nhận mỗi consumer có test broker; thiếu thì bổ sung trước.
2. **Sửa `MessageRetry.retryLater`** để chờ confirm, ví dụ:

   ```java
   rabbit.invoke(operations -> {
       operations.send("", retryQueue, message);
       operations.waitForConfirmsOrDie(CONFIRM_TIMEOUT_MS);
       return null;
   });
   ```

   Lỗi hoặc quá hạn: ném exception để container nack/requeue bản gốc. Điều kiện: `RabbitTemplate` của mọi service dùng helper phải bật publisher confirm (`publisher-confirm-type`); kiểm và bổ sung trong config-repo của các service chưa có (notification, learning, user, game, content cần xác minh).
3. **Thêm phần park vào DLQ** vào helper (logic hiện ở `UserDeletedListener.park`: publish có confirm rồi mới ack), và hàm đếm số lần thất bại từ `x-death`.
4. **Chuyển 14 listener tự viết** sang helper, mỗi service một PR.
5. **Gộp `UserDeletedListener`.** Phần chung (đọc message, kiểm contract, retry, park) vào một lớp trong `common-events`; mỗi service chỉ còn khai tên queue và callback xóa dữ liệu của mình. Contract `user-deleted` và thứ tự xóa của từng service không đổi.
6. **Hai consumer có retry riêng** (assessment ở learning, Community ở notification): đánh giá riêng; chỉ chuyển nếu giữ được đúng ngữ nghĩa hiện tại, nếu không ghi lý do giữ lại vào `AGENTS.md` §3.5.
7. Cập nhật `AGENTS.md` §3.5, §3.9 và bảng pattern trong `README.md`.

## Tests

- Unit cho helper: confirm thành công → trả về; confirm thất bại hoặc quá hạn → ném, bản gốc không được ack; quá số lần thử → reject không requeue.
- Test broker hiện có của từng consumer giữ xanh (retry rồi thành công, hết lượt vào DLQ, replay từ DLQ).
- Test broker mới: retry queue không tồn tại (mandatory return) → bản gốc không mất.

## Risks và rollback

- Chờ confirm làm mỗi lần retry chậm thêm vài mili giây: chỉ xảy ra ở đường lỗi.
- Bật publisher confirm ở service chưa bật có thể lộ lỗi cấu hình (return callback): làm từng service, theo dõi metric DLQ.
- Requeue bản gốc khi confirm hỏng có thể tạo bản trùng: consumer đã idempotent theo `eventId` (yêu cầu sẵn có của §3.9).
- Rollback: PR sửa helper revert riêng; các PR chuyển listener độc lập theo service.
