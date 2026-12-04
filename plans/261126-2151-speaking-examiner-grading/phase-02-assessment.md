---
phase: 2
title: "Assessment: review Speaking"
status: pending
priority: P1
dependencies: [1]
---

# Phase 2: Assessment — review độc lập cho Speaking

## Overview

Mở yêu cầu chấm độc lập cho Speaking: lưu danh sách bản ghi, cho giám khảo được chọn nghe và chấm.

## Requirements

- Chức năng: tạo, xếp hàng, nhận, nghe, nháp, hoàn thành, đọc lại, hủy cho review `SPEAKING`.
- Giữ nguyên hợp đồng Writing: field mới là tùy chọn, `skill` mặc định `WRITING`.
- Thông báo lỗi tiếng Việt có dấu (AGENTS §3.3).
- Chỉ giám khảo được giao (và chủ bài) lấy được URL ghi âm; không log URL ký.

## Architecture

Migration mới (số kế tiếp sau phase 1) trên `human_review_submissions`:

- `skill VARCHAR(20) NOT NULL DEFAULT 'WRITING'`
- `essay_text`, `task` cho phép null; `recordings JSONB`
- CHECK: WRITING cần `essay_text` + `task`; SPEAKING cần `recordings` không rỗng, không có essay

`recordings`: `[{ partNo, questionNo, question, objectKey, durationMs }]`.

API:

| Endpoint | Thay đổi |
|---|---|
| `POST /internal/assessments/human-reviews` | thêm `skill`, `recordings`; validate theo skill. Mọi `objectKey` phải bắt đầu `practice/{learnerId}/` |
| `GET /api/assessments/grading-jobs/{id}/essay` | với Speaking trả đề, rubric, danh sách câu (không trả `objectKey`) |
| `GET /api/assessments/grading-jobs/{id}/recordings/{index}/url` (mới) | URL ký TTL 900s; chỉ giám khảo đang giữ hoặc đã chấm job |
| `POST …/{jobId}/human-review` | Speaking: đúng 4 tiêu chí `FC, LR, GRA, PR`; từ chối `annotations` |

Khác:

- `JdbcHumanReviewStore`: bỏ `'WRITING'` ghi cứng; so khớp idempotency gồm cả `skill`, `recordings`.
- `HumanReviewService.create`: `announce(..., skill, ...)`.
- `HumanReviewCompletedAnnouncer` giữ chỉ Writing (không đổi mastery).
- Lịch sử giám khảo (`JdbcExaminerHistoryStore`) và hàng việc đọc được bài không có essay.

## Related Code Files

(dưới `services/assessment-service/src/main`)

- Create: migration `V2x__speaking_human_reviews.sql`
- Modify: `api/dto/request/CreateHumanReviewRequest.java`, `application/port/HumanReviewStore.java`,
  `application/service/HumanReviewService.java`, `infrastructure/persistence/adapter/Jdbc{HumanReview,ExaminerQueue,ExaminerHistory}Store.java`,
  `api/controller/GradingJobController.java`
- Create: use case lấy URL ghi âm của review
- Modify: `docs/contracts/human-review-v1.md`

## Implementation Steps

1. Viết test trước cho: tạo Speaking, key của người khác bị từ chối, giám khảo khác bị 403, tiêu chí sai bị 422.
2. Migration + store.
3. Use case + API.
4. Kiểm thông báo của notification-service có chữ riêng cho Writing không; sửa nếu có.
5. Cập nhật contract.

## Success Criteria

- [ ] Test Writing cũ xanh, không sửa kỳ vọng.
- [ ] Test Testcontainers cho migration và ràng buộc theo skill.
- [ ] `ArchitectureTest` xanh.

## Risk Assessment

- Cùng bucket giữa hai service: kiểm tiền tố khóa theo `learnerId` (tiền lệ: Learning đã đọc ghi âm của Assessment ở placement).
- `LEARNING_SPEAKING_BUCKET` và `ASSESSMENT_SPEAKING_BUCKET` phải cùng giá trị → ghi vào `docs/local-development.md`.
