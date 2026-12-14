---
phase: 1
title: "Hàng chờ chung cho bài hệ thống gửi"
status: pending
priority: P1
dependencies: []
---

# Phase 1: Hàng chờ chung cho bài hệ thống gửi

## Overview

Assessment tạo được "bài gửi giáo viên chấm" không chỉ định ai; mọi giáo viên thấy, một người nhận rồi chấm. Sau phase này
chưa nơi nào tạo bài như vậy ngoài test (phase 3 đến 6 mới tạo).

`A/` = `services/assessment-service/src/main/java/com/ieltspath/assessment/`, `FE/` = `../frontend/src/features/`.

## Định nghĩa "việc hàng chung"

```sql
grading_mode = 'HUMAN'
AND human_review_submission_id IS NOT NULL
AND requested_examiner_id IS NULL          -- requested_at cũng NULL (check V17)
AND reason IN ('LLM_FAILED','LLM_QUOTA','LLM_NOT_CONFIGURED','COURSE_GATE_POLICY')
```

Giáo viên E thấy và nhận được khi: là việc hàng chung **và** (`assigned_examiner_id IS NULL` hoặc `= E` hoặc
`claimed_at < now - 48h`). Việc cũ gắn attempt (`human_review_submission_id IS NULL`) không thuộc định nghĩa này.

## Requirements

- Không trừ credit, không tự hết hạn, học viên không đổi giáo viên, không hủy, không "tiếp tục chờ".
- Không phát event "có yêu cầu chấm mới" cho một giáo viên (phase 7 báo gộp).
- Việc đã nhận quá 48 giờ chưa xong thì giáo viên khác nhận lại được; người cũ không lưu nháp hay hoàn tất được nữa.
- Yêu cầu trả credit (`HUMAN_CREDIT`) và `QA_SAMPLE` không đổi hành vi.
- Bản ghi Speaking mà một bài chấm còn mở đang dùng thì không bị dọn theo hạn 90 ngày. Xóa tài khoản vẫn xóa ghi âm.

## Bối cảnh trong code

- `A/infrastructure/persistence/adapter/JdbcExaminerQueueStore.java`
  - `page()` (54-64): phạm vi là `requested_examiner_id = :examiner AND reason <> 'QA_SAMPLE'`. Câu đếm (dòng 62) không có
    alias `j`, câu danh sách thì có.
  - `claim()` (79-132): điều kiện lặp **hai lần** (CTE và `UPDATE`); đổi người chấm thì xóa nháp (109-130).
  - Cờ quá hạn dùng `COALESCE(requested_at, created_at) <= now - 48h`: đã đúng cho hàng chung.
- `A/application/service/HumanReviewService.java`: `createPrepared` (70-91) gọi `assignments.requireAvailable` và
  `announcer.announce`; `requireOwnedRecordings` (117-131) chỉ kiểm bản ghi bài thi khi nguồn là `MOCK`.
- `A/infrastructure/persistence/adapter/JdbcHumanReviewStore.java`: `create` ghi cứng `reason='HUMAN_CREDIT'` và giáo viên
  được chỉ định (50-57), idempotent theo `request_id`, `source_submission_id` UNIQUE. `find` (118-126) trả
  `requested_examiner_id` làm `examinerId`. Lưu nháp và hoàn tất đã theo `assigned_examiner_id`.
- `A/application/service/ExaminerAssignmentService.java`: `choose` (125-151) cho học viên chọn khi chưa có giáo viên được chỉ
  định; `mine()`/`cancelAt()` (153-198) sẽ hiện `AWAITING_CHOICE` hoặc lỗi null cho việc hàng chung.
- Các job sắp hạn, quá hạn, hết hạn đã lọc `requested_examiner_id IS NOT NULL` (`JdbcDueSoonNoticeStore`,
  `JdbcOverdueNoticeStore`, `JdbcGradingExpiryStore`).
- Event `HumanReviewCompletedV1` và `GradingCompletedV1` không mang mã giáo viên.

## Architecture

- `HumanReviewStore.CreateReview(...)` thêm `systemReason` (nullable). Đúng một trong `examinerId`, `systemReason` khác null.
  Có `systemReason`: ghi `reason = systemReason`, `requested_*` null, bỏ `requireAvailable` và `announce`.
- `A/api/dto/request/CreateHumanReviewRequest`: `examinerId` bỏ `@NotNull`; thêm `systemReason`
  (`@Pattern LLM_FAILED|LLM_QUOTA|LLM_NOT_CONFIGURED`); `@AssertTrue` bắt đúng một trong hai. Route `/internal/**` không đi
  qua Gateway.
- Nguồn bài gửi thêm `TEST` (migration mới sửa check; check hiện ở V42 là `LESSON`, `PRACTICE`, `MOCK`).
- `requireOwnedRecordings`: nguồn `TEST` kiểm bản ghi bài thi giống `MOCK` (`isExamRecordingOwnedBy`).
- Nhận việc chỉ ghi `assigned_examiner_id` và `claimed_at`, không ghi `requested_*`.
- Trạng thái học viên: thêm `ExaminerAssignmentPolicy.State.IN_POOL` cho việc hàng chung còn mở, `canChoose=false`,
  `canCancel=false`, `deadline=null`, `cancelAt=null`. `choose`, `keepWaiting`, `cancel` từ chối:
  "Bài này do hệ thống gửi cho giáo viên, bạn không cần chọn giáo viên."
- Response review: khi `DONE`, `examinerId = COALESCE(requested_examiner_id, assigned_examiner_id)`; thêm `systemSent`
  (boolean). Learning `HumanReviewClient.Review` nhận thêm `systemSent` và trả ra web.
- Dashboard giáo viên (`JdbcExaminerDashboardStore`, ~35) đếm thêm việc hàng chung đã nhận (`assigned_examiner_id`).
- `JdbcDeletedUserStore` (171-185): giáo viên bị xóa thì việc hàng chung họ đang giữ quay về hàng chung.
- `JdbcSpeakingRecordingStore.findExpired` (44-54) thêm:

```sql
AND NOT EXISTS (
  SELECT 1 FROM human_review_submissions h
  JOIN grading_jobs j ON j.human_review_submission_id = h.id
  WHERE j.status IN ('QUEUED','PROCESSING') AND h.skill = 'SPEAKING'
    AND h.recordings @> jsonb_build_array(jsonb_build_object('objectKey', learner_submissions.audio_reference)))
```

## Frontend

- `FE/examiner/grading/`: việc có `source` là `TEST`/`MOCK` hoặc không có giáo viên được chỉ định hiện nhãn "Hệ thống gửi".
  API hàng chờ chưa trả đủ để phân biệt thì thêm `systemSent` vào response danh sách. Kiểm `lib/gradingLabels.ts` có nhãn
  cho nguồn `TEST`. `canGradeHere` không phải sửa (bài độc lập không có `attemptId`).
- `FE/practice/writing/gradingJobApi.ts` (dòng 5): thêm `IN_POOL` vào `z.enum`. **Thiếu thì cả danh sách việc của học viên
  không đọc được.**
- `FE/practice/writing/GradingJobPage.tsx` (STATE_TEXT, dòng 23): `IN_POOL` = "Đang chờ giáo viên nhận chấm. Bạn không cần
  làm gì thêm."; không nút chọn/hủy. Nguồn `TEST`/`MOCK` đã `COMPLETED`: không dẫn tới trang kết quả bài luyện (dòng 52-55
  tìm review ở Learning, không có), ghi "Giáo viên đã chấm xong. Mở lại bài thi để xem điểm và nhận xét."
- `FE/practice/history/`: kiểm `historyLoaders.ts` không biến việc nguồn `TEST` thành một bài luyện riêng.
- `FE/practice/speaking/SpeakingExaminerResult.tsx`: `systemSent` thì ghi "giáo viên", không ghi "giáo viên bạn đã chọn".

## Related Code Files

- Modify: `HumanReviewService`, `JdbcHumanReviewStore`, `HumanReviewStore`, `InternalHumanReviewController`,
  `CreateHumanReviewRequest`, `JdbcExaminerQueueStore`, `JdbcExaminerDashboardStore`, `JdbcExaminerAssignmentStore`,
  `ExaminerAssignmentPolicy`, `ExaminerAssignmentService`, `JdbcDeletedUserStore`, `JdbcSpeakingRecordingStore`
- Modify (Learning): `HumanReviewClient`, `RestHumanReviewClient`, `HumanReviewResponse` (trường `systemSent`)
- Create: migration Assessment (thêm nguồn `TEST`)
- Modify: `docs/contracts/{assessment-grading-v1,human-review-v1}.md`

## Implementation Steps

1. Chạy test hiện có của human review, hàng giáo viên, assignment để lấy mốc xanh.
2. Viết test (Testcontainers):
   - Hai giáo viên đều thấy việc hàng chung; không thấy việc chỉ định cho người khác (danh sách **và** số đếm).
   - Hai lượt nhận đồng thời: một thành công, một báo lỗi tiếng Việt.
   - Người nhận lưu nháp, nghe ghi âm, hoàn tất được; người khác 403.
   - Nhận quá 48 giờ: người khác nhận lại, nháp bị xóa, người cũ lưu nháp/hoàn tất bị từ chối.
   - Hoàn tất việc hàng chung phát được thông báo cho học viên.
   - Job sắp hạn, quá hạn, hết hạn, hoàn credit không đụng việc hàng chung.
   - Học viên chọn giáo viên, hủy, "tiếp tục chờ": bị từ chối; `mine` trả `IN_POOL`.
   - Tạo cùng `requestId` hai lần: một bài. Request thiếu cả hai hoặc có cả `examinerId` và `systemReason`: 400.
   - Việc `HUMAN_CREDIT` giữ nguyên hành vi.
   - Bản ghi quá 90 ngày: còn bài chấm mở thì giữ; chấm xong thì dọn.
3. Migration, store, service, truy vấn hàng chờ.
4. Contract, web.

## Success Criteria

- [ ] Test mới và cũ xanh.
- [ ] Đã xem mọi chỗ đọc `requested_examiner_id` (grep) và mọi chỗ coi nó khác null với bài độc lập đã sửa.
- [ ] Contract mô tả hàng chờ chung.

## Risk Assessment

- Nới truy vấn làm lộ việc của giáo viên khác: test phủ danh sách, đếm, nhận, chi tiết, ghi âm.
- Web cũ gặp `IN_POOL` sẽ hỏng danh sách: web lên trước Assessment.
