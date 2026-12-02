# Phase 07: Outbox relay dùng chung

Finding: F5 (Medium). Effort: L. **Đã duyệt (02/12/2026)**: module `shared/common-outbox`; giữ tên bảng `placement_speaking_outbox`. Còn chốt ở bước 1: thứ tự event và con số retry chung. Làm sau phase 6.

Ưu tiên: sau phase 3–6. Production chạy 1 instance mỗi service (quyết định 02/12/2026), nên phát trùng event do hai relay cùng chạy không xảy ra; phần còn lại của phase là gộp 7 bản relay lặp. Phase này phải xong trước khi tăng số instance của bất kỳ service nào có outbox.

## Context

Bảy relay tự viết (đếm trên `main` @ `56627495`):

| Service | Relay | Bảng |
| --- | --- | --- |
| access | `AccessOutboxRelay` + scheduler | `outbox_events` |
| assessment | `OutboxRelay` + `OutboxRelayNudge` + scheduler | outbox của assessment |
| community | `CommunityOutboxRelay` + scheduler | outbox của community |
| library | `LibraryOutboxRelay` + scheduler | `outbox_events` (V43) |
| user | `UserOutboxRelay` + scheduler | `outbox_events` |
| learning | `PlacementSpeakingOutboxRelay` | `placement_speaking_outbox` (chở kết quả chấm Speaking, kết quả chấm essay và, sau nhánh `feat/ai-result-report`, hai event báo cáo kết quả AI) |
| learning | `RewardGrantRelayJob` | `reward_grants` |

Theo bản review: số lần thử tối đa khác nhau (5, 12, 20), chỉ community có backoff, và publish cùng chờ confirm nằm trong transaction đang giữ row lock. Năm bản `OutboxPurgeJob` gần giống nhau.

## Quyết định và việc chốt ở bước 1

- **Không đổi tên** `placement_speaking_outbox` (quyết định 02/12/2026). PR của learning ghi chú trong `AGENTS.md` §3.8 và `docs/system-architecture.md` rằng bảng chở kết quả chấm Speaking, kết quả chấm essay và hai event báo cáo kết quả AI.
- **Thứ tự event theo aggregate:** người làm đọc code từng luồng và ghi kết luận vào bảng so sánh ở bước 1. Relay nhiều instance với `SKIP LOCKED` không bảo đảm thứ tự; luồng nào cần thì thiết kế phải có khóa theo aggregate. Với 1 instance chưa có rủi ro.
- **Chính sách chung** (số lần thử, backoff, thời gian giữ dòng đã phát, hiện 30 ngày ở phần lớn service): đề xuất con số sau bước so sánh, trình duyệt trong PR của module chung.

## Requirements

1. Một cài đặt relay trong `shared/common-outbox`: giành lô, publish có confirm, đánh dấu đã phát, ghi lỗi với backoff, metric (dùng metric outbox của `common-observability`).
2. Publish và chờ confirm không nằm trong transaction giữ row lock: giành bằng lease (cột `claimed_at`) trong transaction ngắn, publish ngoài transaction, đánh dấu trong transaction ngắn thứ hai. Bảo đảm at-least-once như hiện tại; consumer đã idempotent.
3. Mỗi service chỉ cung cấp: adapter đọc/ghi bảng outbox của mình và hàm ánh xạ loại event sang exchange/routing key.
4. Bảng outbox vẫn có `correlation_id` và `trace_context` (`AGENTS.md` §5); job dọn chỉ xóa dòng đã phát quá `retention-days`.
5. Tên exchange, routing key, payload không đổi.

## Implementation steps

1. **Bảng so sánh.** Ghi vào `reports/` cho từng relay: cột bảng, truy vấn claim, số lần thử, backoff, cách đánh dấu lỗi, metric, có nudge sau commit không. Đây là cơ sở để chốt chính sách chung và kết luận về thứ tự event.
2. **Dựng `shared/common-outbox`** (đăng ký bằng `AutoConfiguration.imports`, chỉ chứa technical concern): port `OutboxStore`, engine `OutboxRelay`, `OutboxPurge`, cấu hình `app.outbox.*`. Test đơn vị và test Testcontainers (PostgreSQL + RabbitMQ) ngay trong module.
3. **Chuyển từng service**, mỗi service một PR, theo thứ tự: user (nhỏ nhất) → library → access → community → assessment (có nudge) → learning (`placement_speaking_outbox`) → learning (`reward_grants`, có vòng đối soát riêng với access: chỉ chuyển phần relay, giữ nguyên logic gửi lại sau 5 phút). Mỗi PR:
   - migration thêm cột còn thiếu (`claimed_at`, `next_attempt_at`), không đổi dữ liệu cũ;
   - adapter của service implement `OutboxStore`;
   - xóa relay, scheduler và purge job cũ của service;
   - cập nhật dòng tương ứng trong bảng "Scheduler và nhiều instance".
4. Cập nhật `AGENTS.md` (§1 bảng module, §2 số module, §3.9 dòng "Phát event"), `CLAUDE.md` §2, `README.md` bảng pattern, `docs/system-architecture.md`.

## Tests

- Module chung: giành lô khi hai instance cùng chạy (không dòng nào phát hai lần trong cùng lease); broker từ chối hoặc không confirm → dòng được thử lại theo backoff; quá số lần thử → `FAILED`, được giữ lại; lease hết hạn → instance khác nhận.
- Mỗi service: test tích hợp outbox hiện có giữ xanh; event tới đúng exchange và routing key, header `correlationId` và trace còn nguyên.
- learning: bốn loại event của `placement_speaking_outbox` vẫn tới đúng nơi; grant thưởng vẫn được access ghi nhận một lần.

## Risks và rollback

- Đổi từ "publish trong transaction giữ lock" sang lease: instance chết sau khi publish, trước khi đánh dấu → phát lại một lần. Consumer idempotent theo `eventId` nên chấp nhận được; nêu rõ trong PR.
- Chính sách retry thống nhất làm đổi hành vi lỗi của vài service (số lần thử): chốt ở bước 1, ghi vào contract nếu contract có nêu.
- Dòng outbox đang chờ lúc deploy: cột mới có mặc định để relay mới nhận ngay.
- Rollback: theo từng service; module chung không ảnh hưởng service chưa chuyển.
