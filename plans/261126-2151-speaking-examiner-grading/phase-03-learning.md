---
phase: 3
title: "Learning: gửi, theo dõi, hủy"
status: pending
priority: P1
dependencies: [2]
---

# Phase 3: Learning — gửi bài nói cho giám khảo

## Overview

Học viên mở bài ở chế độ giám khảo, upload như cũ, rồi gửi cho giám khảo đã chọn.

## Requirements

- Cần Premium (`402` khi không có); `point_cost = 0`; không cần Azure/LLM đang bật.
- Idempotent theo submission: gửi lại không trừ lượt hai lần, không tạo hai review.
- Không giữ transaction/khóa khi gọi Access hoặc Assessment (`ResilientCall`).
- Ghi dữ liệu học viên mở đầu bằng advisory lock.

## Architecture

Migration (V61 trở đi):

- `speaking_submissions`: thêm `grading_mode` (`AI` mặc định, `EXAMINER`); status thêm `AWAITING_EXAMINER`.
- Bảng `speaking_human_review_requests(submission_id PK/FK, user_id, review_submission_id, requested_at)`.
  Tách khỏi `human_review_requests` vì bảng đó FK vào bài viết.
- Index "một bài đang chờ" **không** tính `AWAITING_EXAMINER` (bài chờ giáo viên không chặn chấm AI).

API:

| Endpoint | Việc |
|---|---|
| `POST /api/learning/speaking-practice/submissions` | thêm `gradingMode` tùy chọn |
| `POST …/submissions/{id}/send-to-examiner` `{examinerId}` (mới) | đủ bản ghi → `AWAITING_EXAMINER` → consume credit → tạo review |
| `GET …/submissions/{id}/human-review` (mới) | trạng thái, giám khảo, kết quả khi `DONE` |
| `GET /api/learning/examiner-reviews` | gộp cả bài nói, thêm field `skill` |

Quy tắc:

- `/complete` từ chối bài `EXAMINER`; `send-to-examiner` từ chối bài `AI`; job chấm AI không bao giờ claim `AWAITING_EXAMINER`.
- Đã có bài cùng đề + cùng part đang chờ giám khảo → `409 EXAMINER_REVIEW_PENDING` (như Writing).
- Giám khảo từ chối/đầy (`409`): hoàn lượt nếu lần này trừ; bài giữ nguyên để chọn người khác.
- Hủy (khi quá hạn): hủy job ở Assessment rồi hoàn lượt, cho cả hai bảng request.
- Dọn dẹp bản ghi: với bài `AWAITING_EXAMINER` hỏi trạng thái review (ngoài transaction); chưa `DONE/CANCELLED` thì bỏ qua.

## Related Code Files

(dưới `services/learning-service/src/main`)

- Create: migration `V61__speaking_examiner_requests.sql`, use case `SendSpeakingToExaminerUseCase`, repository request
- Modify: `domain/aggregate/SpeakingSubmission.java`, `domain/vo/SpeakingSubmissionStatus.java`,
  `application/usecase/{CreateSpeakingSubmission,HumanReview,ListExaminerReviews}UseCase.java`,
  `application/port/HumanReviewClient.java`, `infrastructure/client/RestHumanReviewClient.java`,
  `infrastructure/scheduler/SpeakingRecordingRetentionJob.java`, `api/controller/SpeakingPracticeController.java`
- Modify: `docs/contracts/speaking-practice-grading-v1.md`, `human-review-v1.md`, `docs/system-architecture.md`

## Implementation Steps

1. Test trạng thái aggregate và use case (402, 409, gửi lại, từ chối rồi chọn người khác).
2. Migration + repository.
3. Use case gửi, đọc, hủy; danh sách review.
4. Retention.
5. Contract; tier rate limit cho endpoint mới ở Gateway (`default`).

## Success Criteria

- [ ] Test luồng AI Speaking cũ xanh.
- [ ] Gọi `send-to-examiner` hai lần → một review, một lần trừ.
- [ ] Bài chờ giám khảo không bị dọn.

## Risk Assessment

- Mất phản hồi từ Access rồi review bị từ chối: lượt đã trừ chỉ được dùng lại khi gửi lại đúng bài đó (lỗi đã có ở Writing, bot Codex nêu ở PR #215). Premium không giới hạn thì không mất gì; nếu bỏ không giới hạn (A1) phải sửa.
- Status mới phải được mọi nơi đọc (lịch sử nộp bài, `findActive`) xử lý.
