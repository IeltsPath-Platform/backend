# Phase 03: Đánh giá AI của assessment, port và job bền

Finding: F2 (phần assessment), F3. Effort: M. Không cần duyệt trước; có một câu hỏi nghiệp vụ.

## Context

- `assessment/application/service/AiEvaluationService.java` (423 dòng): giữ `JdbcTemplate` (dòng 35), viết SQL trực tiếp (77, 95, 128…), gọi `rubrics.getActive()` qua HTTP trong `@Transactional start()` (dòng ~126), rồi `CompletableFuture.runAsync` trong `afterCommit` (dòng ~148).
- `assessment/application/service/AiEvaluationReadService.java` cũng dùng `JdbcTemplate` để đọc run và kết quả: chuyển các truy vấn đọc sang cùng port (hoặc một port đọc riêng) trong phase này.
- Instance chết giữa chừng: run kẹt `RUNNING`, hạn mức ngày (`ai_eval_daily_usage`) đã trừ, không có job nào nhận lại.
- Mẫu để theo: `learning/infrastructure/scheduler/WritingGradingJob.java` (giành theo lease, LLM ngoài transaction, bỏ sau `max-attempts`) và `assessment/.../JdbcGateEssayJobStore.java:163` (`FOR UPDATE SKIP LOCKED`).

## Câu hỏi nghiệp vụ

Run thất bại giữa chừng có hoàn phần hạn mức ngày của các bài chưa chấm không? Hiện tại không hoàn. Mặc định của plan: giữ như hiện tại.

## Requirements

1. `AiEvaluationService` và `AiEvaluationReadService` không còn SQL, không còn `JdbcTemplate`; chỉ điều phối qua port.
2. Không lời gọi HTTP/LLM nào trong transaction.
3. Run được xử lý bởi job có claim: instance chết thì instance khác nhận lại; quá số lần thử thì run đóng `FAILED` kèm lý do.
4. API và kết quả đánh giá (số liệu, cách tính) giữ nguyên.

## Files

```text
assessment/application/port/AiEvaluationStore.java                         (mới, interface)
assessment/application/service/AiEvaluationService.java                    (chỉ còn điều phối)
assessment/infrastructure/persistence/adapter/JdbcAiEvaluationStore.java   (mới, SQL chuyển nguyên văn)
assessment/infrastructure/scheduler/AiEvaluationJob.java                   (mới)
src/main/resources/db/migration/V<n>__ai_eval_run_claims.sql               (cột claim cho ai_eval_runs)
infra/config-server/config-repo/assessment-service.yaml                    (poll, lease, max-attempts)
docs/system-architecture.md                                                (bảng Scheduler)
```

## Implementation steps

1. **Khóa hành vi.** Test tích hợp cho `start()`, tiến trình một run và kết quả tổng hợp với gold set mẫu và `LlmClient` giả; test hạn mức ngày.
2. **Tách port.** Chuyển từng câu SQL sang `JdbcAiEvaluationStore` nguyên văn; `AiEvaluationService` gọi port. Chưa đổi luồng.
3. **Đưa HTTP ra ngoài transaction.** `rubrics.getActive(task)` gọi trước; transaction chỉ còn: kiểm hạn mức, ghi run. Dùng `TransactionTemplate` như mẫu.
4. **Job bền.**
   - Migration: `ai_eval_runs` thêm `claimed_at`, `attempts`, (nếu cần) trạng thái `QUEUED`. Kết quả từng bài (`ai_eval_results` hoặc bảng tương đương) phải có khóa duy nhất `(run_id, gold_essay_id)` để chấm lại không ghi trùng.
   - `start()` chỉ ghi run `QUEUED` và trả id.
   - `AiEvaluationJob`: giành run `QUEUED` hoặc `RUNNING` có `claimed_at` quá lease bằng `FOR UPDATE SKIP LOCKED` trong transaction ngắn; chấm các bài chưa có kết quả, LLM ngoài transaction; ghi từng kết quả; xong thì tổng hợp. Dùng token service của assessment (`AssessmentServiceTokenProvider`) như hiện tại.
   - Quá `max-attempts`: `FAILED` với `failure_code`, không chấm tiếp.
5. Bỏ `CompletableFuture` và đoạn `registerSynchronization`.
6. Thêm dòng vào bảng "Scheduler và nhiều instance".

## Tests

- Run bị bỏ dở (đặt `claimed_at` cũ) được nhận lại và chỉ chấm các bài còn thiếu; không có kết quả trùng.
- Hai instance giành cùng lúc: mỗi run một instance.
- LLM lỗi liên tục: run thành `FAILED` sau `max-attempts`; hạn mức theo câu trả lời của câu hỏi nghiệp vụ.
- `rubrics.getActive` lỗi: không ghi run, không trừ hạn mức.
- `ArchitectureTest` của assessment xanh; test của bước 1 giữ xanh.

## Risks và rollback

- Run đang `RUNNING` lúc deploy: migration đặt `claimed_at = NULL` để job nhận lại.
- Chấm lại sau crash tốn thêm lượt LLM cho các bài đang chấm dở: chấp nhận, giới hạn bởi `max-attempts`.
- Rollback: PR tách port (bước 2) và PR job (bước 4) revert riêng được; migration chỉ thêm cột.
