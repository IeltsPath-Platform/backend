# Phase 07, bước 1: so sánh 7 outbox relay

Ngày: 04/12/2026. Đối chiếu trên `main` sau khi merge các PR phase 6. Chỉ đọc code, không đổi hệ thống.

## 1. Bảng so sánh

| | user | access | assessment | community | library | learning (speaking/essay/report) | learning (`reward_grants`) |
| --- | --- | --- | --- | --- | --- | --- | --- |
| Bảng | `outbox_events` | `outbox_events` | `outbox_events` | `outbox_events` | `outbox_events` (V43) | `placement_speaking_outbox` | `reward_grants` |
| Trạng thái | cột `status` PENDING/PUBLISHED/FAILED | `status` | không có `status`; chờ = `published_at IS NULL`, hết lượt = `retry_count >= max` | không có `status`; `published_at`, `failed_at` | `status` | không có `status`; chờ = `published_at IS NULL` | `status` PENDING + `attempts`, xem mục 3 |
| Giành lô | `FOR UPDATE SKIP LOCKED` trong `@Transactional` | như user | như user | `UPDATE ... SET next_attempt_at = now()+lease ... RETURNING` (lease 60 giây) | `FOR UPDATE SKIP LOCKED` trong `@Transactional` | `FOR UPDATE SKIP LOCKED` trong `@Transactional` | `FOR UPDATE SKIP LOCKED` + advisory lock |
| Publish chờ confirm | trong transaction giữ khóa dòng | như user | như user | **ngoài** transaction | trong transaction giữ khóa | trong transaction giữ khóa | trong transaction giữ khóa |
| Số lần thử tối đa | 5 | 20 | 20 | 12 | 20 | **không giới hạn** | `max-sends` (resend), xem mục 3 |
| Backoff | không | không | không | có: `2^retry_count` giây, trần 3600 | không | không | không (resend sau `resendAfter`, 5 phút) |
| Khi lỗi | `retry_count+1`, `last_error`; đủ lượt thì `FAILED` | như user | `retry_count+1`, `last_error`; không có trạng thái FAILED, dòng chỉ không được giành nữa | `retry_count+1`, đặt `next_attempt_at`; đủ lượt thì `failed_at`; loại event lạ thì `failed_at` ngay | như user (cắt `last_error` 500 ký tự) | `retry_count+1`, `last_error`; thử lại mãi mỗi giây | dừng lô lỗi, giữ nguyên số lần gửi |
| Dừng cả lô khi lỗi broker | không (mỗi dòng chờ confirm riêng) | không | không | **có** (`break`: một lần broker sập tốn một timeout) | không | không | không |
| Metric | `outbox.relay.failures` | `outbox.relay.failures` | không | log | `outbox.relay.failures` | log | log |
| `correlation_id` | có | có | có (V21) | có | có | có | có (V41) |
| `trace_context` | có | có | có (V22) | có (V10) | có cột (V43) nhưng không ai ghi vào và relay không mở trace (sự kiện do job lịch sinh ra, không có request) | có | có (V42) |
| Nudge sau commit | không | không | **có** (`OutboxRelayNudge`, `AFTER_COMMIT`, cho dòng khẩn của giám khảo) | không | không | không | không |
| Chu kỳ | 2 giây | 2 giây | 2 giây | 2 giây | 2 giây | 1 giây | 1 phút |
| Việc phụ | `expireLinkPayloads`: xóa payload chứa token link sau 15/60 phút | không | không | sắp xếp lô theo `created_at, id` | không | định tuyến 4 loại event tới 2 exchange | gửi sang Access và chờ Access trả lời |
| Purge | `OutboxPurgeJob` (30 ngày, lô 1000) | như user | như user | như user (giữ `failed_at`) | như user | **không có** | không có |

Số lần thử khác nhau (5/20/20/12/20/không giới hạn) và chỉ community có backoff: khớp với bản review. Hai điểm bản review chưa nêu:

- Library có cột `trace_context` và `correlation_id` (V43) nhưng không ghi vào: nơi ghi (`ReviewDueRemindersJdbcAdapter`) chạy từ job lịch, không có request hay trace. Bản đầu của báo cáo ghi nhầm là thiếu cột; đã sửa.
- **`placement_speaking_outbox` thử lại vô hạn, không backoff, không FAILED, không purge**: một dòng lỗi vĩnh viễn (ví dụ `Unknown Learning outbox event type`) bị thử mỗi giây mãi và bảng không bao giờ dọn. `markPublished` còn tăng `retry_count` (nên cột này không nói được số lần lỗi thật).

## 2. Thứ tự event theo aggregate

Kết luận: **không luồng nào cần thứ tự nghiêm ngặt giữa các event của cùng aggregate**, nên module chung không cần khóa theo aggregate. Lý do theo từng luồng đã đọc:

- Mỗi consumer idempotent theo `eventId` (yêu cầu có sẵn ở `AGENTS.md` §3.9).
- `AssessmentCompleted.v2`: Learning ghi theo `(attempt_id, result_version)`, tức đã chịu được đến sai thứ tự giữa các version.
- Grading requested/completed/due-soon/overdue (assessment) và kết quả chấm essay/speaking (learning): mỗi event là một sự kiện độc lập theo `jobId`/`attemptItemId`, không event nào suy ra từ event trước.
- `AiResultReportCreated` và `AiResultReportResolved`: Notification xử lý `Resolved` độc lập (lưu một mục hộp thư, đã đọc `AiResultReportResolvedListener`), không cần `Created` đến trước.
- Community: relay hiện sắp xếp trong lô theo `created_at, id`, nhưng với nhiều instance hoặc backoff thì thứ tự đã không được bảo đảm; consumer (Notification) lưu từng event theo `eventId`.
- Hai event liên tiếp của cùng một người dùng ở user-service (đổi mật khẩu, thu hồi phiên) tác động độc lập.

Chưa đọc hết mọi consumer của access (`SubscriptionGranted` và các event điểm); ghi vào câu hỏi mở.

## 3. `reward_grants` không nên vào module chung

Đây không phải outbox "phát một lần": grant ở trạng thái `PENDING` sau khi gửi, chờ Access trả lời (`settle`), và gửi lại sau `resendAfter` (5 phút) nếu chưa có câu trả lời, tối đa `maxSends` lần rồi mới `FAILED`. `attempts` đếm lần gửi chứ không đếm lần lỗi; lỗi broker không tăng bộ đếm. Máy trạng thái khác hẳn một outbox. Đề xuất: **giữ nguyên `RewardGrantRelayJob`, bỏ khỏi phạm vi phase 7** (kế hoạch ghi "chỉ chuyển phần relay", nhưng phần relay ở đây chỉ là một lời gọi `publisher.publish` bên trong logic gửi lại).

## 4. Đề xuất chính sách chung (cần bạn duyệt)

| Mục | Đề xuất | Lý do |
| --- | --- | --- |
| Giành lô | Lease: một câu `UPDATE ... SET claimed_at/next_attempt_at ... RETURNING` trong transaction ngắn (mẫu của community) | Cho publish ra ngoài transaction giữ khóa; đã chạy ổn ở community |
| Publish | Ngoài transaction, chờ confirm 5 giây, có `mandatory` (như hiện tại) | Giữ hành vi cũ |
| Đánh dấu | Transaction ngắn thứ hai: `published_at` | |
| Số lần thử tối đa | **12** | Với backoff `2^n` giây, 12 lần trải khoảng 34 phút (1+2+4+...+1024 giây giữa 12 lần thử); bản đầu của báo cáo ghi nhầm 8 giờ, đã sửa sau khi viết mã. Hiện nay 20 lần không backoff chỉ phủ khoảng 40 giây. Muốn chịu sự cố broker cỡ 8 giờ thì đặt 20 lần (`app.outbox.relay.max-attempts`) |
| Backoff | `LEAST(3600, 2^retry_count)` giây; community cũ chặn số mũ ở 11 nên trần thực tế của nó là 2048 giây, module chung sửa lại cho đúng 1 giờ | Thay cho thử lại sau mỗi chu kỳ 2 giây |
| Đủ lượt | `failed_at = now()`, giữ lại, không xóa, có metric và log lỗi | `AGENTS.md` §3.9 |
| Lỗi broker | Dừng cả lô như community | Một lần sự cố tốn một timeout, không tốn một timeout mỗi dòng |
| Thời gian giữ dòng đã phát | 30 ngày (giữ nguyên) | Đang đồng nhất ở 5 service |
| Chu kỳ | 2 giây (learning speaking đổi từ 1 giây lên 2 giây) | Learning speaking là kết quả chấm; trễ thêm 1 giây không đáng kể. Nếu muốn giữ 1 giây thì đặt qua `app.outbox.poll-interval` của service đó |
| Nudge | Giữ `OutboxRelayNudge` của assessment làm hook của service, module chung chỉ cần cho phép gọi "chạy ngay" | Chỉ assessment dùng |
| Việc phụ của user | `expireLinkPayloads` giữ ở user-service, chạy cùng chu kỳ qua một hook sau mỗi lượt | Không thuộc relay chung |

Hậu quả của hợp nhất cần nêu khi duyệt:

- Số lần thử của user giảm từ 5 lên 12 và có backoff; của access/assessment/library giảm từ 20 xuống 12 nhưng kèm backoff, nên thời gian chịu lỗi dài hơn hiện tại (hiện 20 lần × 2 giây ≈ 40 giây; mới 12 lần ≈ 34 phút).
- `placement_speaking_outbox` bắt đầu có giới hạn thử và `failed_at`. Cần cột `failed_at`, `next_attempt_at` và một job purge mới cho bảng này.
- Assessment thêm trạng thái "hết lượt" (hiện chỉ ngừng giành dòng khi `retry_count >= max`, không đánh dấu).
- Với lease, instance chết sau khi publish và trước khi đánh dấu thì phát lại một lần (consumer idempotent).

## 5. Migration cần cho từng service

| Service | Cần thêm |
| --- | --- |
| user | `next_attempt_at`; có sẵn `status`, nên hoặc bỏ `status` và dùng `published_at/failed_at`, hoặc giữ `status` làm nguồn chính. Đề xuất: module chung đọc `published_at`, `failed_at`, `next_attempt_at`; mỗi service thêm `failed_at`, `next_attempt_at` còn thiếu, và `failed_at` được điền từ `status = 'FAILED'` khi migrate |
| access | `failed_at`, `next_attempt_at` |
| assessment | `failed_at`, `next_attempt_at`, `last_error` (đã có) |
| community | không (đã có đủ) |
| library | `failed_at`, `next_attempt_at` |
| learning (`placement_speaking_outbox`) | `failed_at`, `next_attempt_at` |

Cột mặc định NULL nên dòng đang chờ lúc deploy được nhận ngay (`next_attempt_at IS NULL OR <= now()`).

## 6. Câu hỏi mở

1. Duyệt chính sách ở mục 4 (đặc biệt 12 lần thử với backoff và chu kỳ 2 giây).
2. Duyệt bỏ `reward_grants` khỏi phase 7 (mục 3).
3. Dòng `status` của user/access/library: giữ `status` hay chuyển hẳn sang `published_at/failed_at`? Đề xuất ở mục 5 là module chung chỉ dùng ba cột thời gian để một schema chung cho cả 6 bảng; `status` cũ giữ nguyên tới khi code hết đọc nó.
4. Chưa đọc hết consumer của access để kết luận thứ tự cho `SubscriptionGranted`/điểm; sẽ kiểm trong PR của access.
