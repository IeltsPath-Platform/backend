---
phase: 3
title: "Bài thi trong khóa"
status: pending
priority: P1
dependencies: [1, 2]
---

# Phase 3: Bài thi trong khóa

## Overview

Essay của thi chủ đề, đề luyện (khi AI lỗi) và thi cuối khóa (luôn luôn) vào hàng chờ chung, chấm được, học viên đọc được
nhận xét; gỡ các việc đang kẹt trong DB.

`A/` = `services/assessment-service/src/main/java/com/ieltspath/assessment/`, `FE/` = `../frontend/src/features/`.

## Requirements

- Thi chủ đề (`TOPIC_GATE`), đề luyện (`OFFICIAL_PRACTICE`): AI lỗi, hết hạn mức hoặc chưa cấu hình thì tạo bài hệ thống gửi
  và phát kết quả tạm `partial` ngay, không gồm essay đang chờ (kể cả khi vì thế danh sách câu rỗng).
- Giáo viên chấm xong **hết**: phát một version mới đủ điểm, giữ `completedAt` của version 1.
- Thi cuối khóa (`COURSE_GATE`): essay luôn do giáo viên chấm; chỉ phát kết quả khi chấm hết.
- Essay bỏ trống: 0 điểm, không gửi.
- Essay đạt khi band giáo viên ≥ `passBand` (luật đang dùng cho AI).
- Học viên xem được: phần đã chấm, phần đang chờ, band và nhận xét của giáo viên.
- Thi đầu vào và thi thử **không** đổi ở phase này.

## Bối cảnh trong code

- `A/application/service/EssayGradingHandOver.handOver` (43-56): nhánh giữ essay chưa chấm (đầu vào, thi thử) giữ nguyên;
  còn lại gọi `jobs.enqueueHuman` tạo việc gắn attempt mà không ai chấm được. Nơi gọi: `EssayGradingDelegation` (cả
  `INVALID_PROMPT`) và `ResendSilentEssayGradingUseCase` (im lặng 10 phút, gửi lại 2 lần).
- `A/application/usecase/EnqueueGateEssayGradingService` (93-98): thi cuối xếp `enqueueAi` (chỉ để xem trước) và
  `enqueueCourseHuman` (tạo cả bài nộp rỗng `course-omitted`).
- `A/application/usecase/AutoGradeAttemptService.grade`: dòng 91-92 trả false cho mọi essay thi cuối; version ghi cứng 1
  (dòng 103); ghi `skill_scores` cho đề luyện (120-127).
- `A/application/usecase/GateResultAssembler.completeIfGraded` (44-67): trả false với thi cuối, khi đã có kết quả, hoặc còn
  việc AI chưa xong.
- `A/application/usecase/AssessmentResultCompleter`: `completedAt = now`; `requireFullyGraded` (77-92) ném lỗi khi thiếu.
- `A/application/event/AssessmentCompletedEventFactory`: ném lỗi khi có câu chưa chấm (54-57); `partial` chỉ cho `MOCK`
  (dòng 77).
- `A/application/usecase/GetAssessmentResultUseCase`: chịu được câu thiếu điểm (`correct=null`); không có kết quả thì 404
  "Không tìm thấy kết quả bài thi."; dòng 90-91 quyết hiện đáp án.
- Learning `GetTestGradesUseCase` (`/api/learning/test-grades/{attemptId}`) chỉ đọc điểm **AI**; bài giáo viên chấm không hiện ở
  đó.
- Bắt đầu lượt thi chỉ cần `packageVersionId` (`StartAssessmentAttemptUseCase`), không gắn assignment.
- Bài thi không có essay `SHORT` (`AnswerSnapshot.gradableEssay()` cần `passBand`).

## Architecture

**Service mới `SystemExaminerReviews`** (phase 4, 5 dùng lại), chỉ đọc DB, không gọi HTTP:

- `promptSnapshot = {stem, images}` lấy từ dữ liệu bài thi đã lưu; rubric thay thế `{"code":"IELTS_<SKILL>","version":1,
  "criteria":[]}` (thi thử đang làm vậy, màn chấm chịu được); `task` lấy từ `answerSpec.task`, mặc định `TASK_2`; Speaking
  `durationMs = 0`.
- Nguồn `TEST`: `requestId = nameUUID("test-review:" + attemptId + ":" + itemId)` (Speaking dùng `"speaking"`),
  `sourceSubmissionId = learner_submissions.id` (Speaking: `nameUUID("test-speaking:" + attemptId)`). Gọi lại không tạo trùng.
- `systemReason`: `NOT_CONFIGURED` → `LLM_NOT_CONFIGURED`, `DAILY_LIMIT_REACHED` → `LLM_QUOTA`, thi cuối →
  `COURSE_GATE_POLICY`, còn lại `LLM_FAILED`. (`COURSE_GATE_POLICY` không đi qua API nội bộ nên `@Pattern` của phase 1 không
  cần chứa nó; kiểm tra ở service cho phép.)

**Bảng mới** `test_examiner_reviews(review_submission_id PK REFERENCES human_review_submissions ON DELETE CASCADE,
attempt_id, attempt_item_id NULL, skill, created_at)`, `UNIQUE NULLS NOT DISTINCT (attempt_id, skill, attempt_item_id)`.

**Chuyển đi:**

- `EssayGradingHandOver`: `COURSE_GATE` chỉ `jobs.fail` (bản xem trước hỏng thì thôi); `TOPIC_GATE`, `OFFICIAL_PRACTICE`:
  `jobs.fail` rồi tạo bài hệ thống gửi thay cho `enqueueHuman`, rồi chạy assembler.
- `EnqueueGateEssayGradingService` thi cuối: giữ `enqueueAi`; thay `enqueueCourseHuman` bằng bài hệ thống gửi cho từng essay
  **có nội dung**; không còn essay nào cần chấm thì ra kết quả ngay.

**Ráp kết quả** (`GateResultAssembler`, khóa `results.lockForAttempt`): xét từng essay: chưa gửi chấm → 0; có dòng trong
`test_examiner_reviews` → chờ hoặc đã có band giáo viên; còn lại theo việc AI.

| Tình huống | Thi chủ đề, đề luyện | Thi cuối |
| --- | --- | --- |
| Còn việc AI chưa xong | chưa làm gì | chưa làm gì (trừ bản xem trước) |
| Chưa có kết quả, mọi essay đã có điểm | version 1 đủ | version 1 đủ |
| Chưa có kết quả, còn chờ giáo viên | version 1 `partial` | chưa làm gì |
| Đã có version partial, còn chờ giáo viên | chưa làm gì (không phát version giữa chừng) | — |
| Đã có version partial, hết chờ | version + 1 đủ, `completedAt` cũ | — |

Kéo theo:

- `AssessmentResultCompleter`: thêm overload nhận `pendingItems` và `completedAt`; chỉ cho thiếu đúng essay đang chờ, chỉ khi
  `partial`.
- `AssessmentCompletedEventFactory`: chỉ bỏ qua câu đang chờ khi `partial`; ghi `partial: true` cho `TOPIC_GATE`,
  `OFFICIAL_PRACTICE`. `MOCK`, đầu vào giữ nguyên.
- `AutoGradeAttemptService`: chỉ trả false cho essay thi cuối khi **chưa** có điểm giáo viên; version không ghi cứng;
  không ghi `skill_scores` khi còn chờ.
- Không cho essay đang chờ 0 điểm.

**`HumanReviewService.complete`:** nguồn `TEST` gọi `TestExaminerResultService.onReviewFinished(reviewSubmissionId)` **trước**
`learningAnnouncer` rồi trả về (cùng cách thi thử đang rẽ). Thông báo "đã chấm xong" cho học viên vẫn phát.

**QA:** đường chấm cũ (`ExaminerGradingPolicy`) gọi `comparisons.recordExaminer` rồi `examinerQa.sampleCompletedEssays`.
Thêm method vào `EssayGradeComparisonStore` upsert từ dữ liệu bài độc lập (submissionId, band, criteria, errorCodes,
examinerId) rồi lấy mẫu (`JdbcExaminerQaRepository.enqueueSample` cần dòng `essay_grade_comparisons`). Không ghi
`error_analysis_items`.

**Response kết quả** (`LearnerAssessmentResult` và `LearnerAssessmentResultResponse`):

- Thêm `awaitingExaminer` (boolean).
- `items[]` thêm `examinerReview` (bỏ khi null): `{status: "PENDING"|"DONE", band, criteria, feedback}`.
- `showSolutions = OFFICIAL_PRACTICE || (!awaitingExaminer && percent >= 70)`.
- Không có kết quả mà attempt còn bài hệ thống gửi mở: vẫn 404 nhưng `details.code = "RESULT_PENDING_EXAMINER"`, message
  "Bài đã nộp và đang chờ giáo viên chấm. Kết quả hiện khi chấm xong."

**Chặn thi cuối trùng:** khi tạo lượt `COURSE_GATE` (`AttemptCreator`), nếu học viên có lượt `COURSE_GATE` cùng
`packageVersionId` còn bài hệ thống gửi mở thì 409 `COURSE_TEST_PENDING`, "Bài thi cuối khóa trước đang chờ giáo viên chấm.
Bạn xem kết quả khi chấm xong."

**Job gỡ việc kẹt:** đọc việc `HUMAN` còn mở (`QUEUED`/`PROCESSING`), gắn attempt (`submission_id` khác null), reason thuộc
bốn reason hàng chung, attempt `TOPIC_GATE`/`COURSE_GATE`/`OFFICIAL_PRACTICE` (kể cả việc học viên đã chọn giáo viên: web
cũng không chấm được). Mỗi essay có nội dung → bài hệ thống gửi; essay trống → 0; đặt việc cũ `CANCELLED` bằng câu cập nhật
trực tiếp (không phát event); chạy assembler. `FOR UPDATE SKIP LOCKED`, chạy lặp an toàn, không xóa dòng. Việc gắn attempt
loại khác thì ghi log và để nguyên.

## Frontend

`FE/learning-path/pages/TopicTestResultPage.tsx`, `api/learningAdapters.ts` (`mapAttemptResult` 1202-1227), kiểu
`~types/learningPath`.

- Adapter mang `awaitingExaminer`, `examinerReview`. `passed` chỉ true khi `!awaitingExaminer && percent >= 70`;
  `topicStatus` khi đang chờ là `COMPLETED`.
- Đang chờ (thi chủ đề, đề luyện): không vòng phần trăm, không "Đạt"/"Chưa đạt lần này". Tiêu đề "Đã nộp bài, một phần đang
  chờ giáo viên chấm"; có câu đã chấm thì ghi "x/y câu đã chấm đúng", không có thì bỏ dòng này. Dưới ghi "Điểm sẽ tự cập
  nhật khi giáo viên chấm xong." Thi chủ đề vẫn có nút sang chủ đề tiếp (bỏ điều kiện `passed` cho nút này khi đang chờ).
- `ResultItem`: câu đang chờ dùng icon đồng hồ và "Đang chờ giáo viên chấm" (hiện tại `correct=null` bị vẽ dấu X).
- Câu có `examinerReview.status = DONE`: khối mở ra "Xem nhận xét của giáo viên · band X" gồm band từng tiêu chí và nhận xét
  chung. Áp dụng cả thi cuối khóa (hiện `useEssayDetails` tắt cho thi cuối; điểm AI xem trước vẫn không hiện).
- Lỗi `RESULT_PENDING_EXAMINER`: màn chờ (không phải màn lỗi), có nút "Về khóa học".
- Thi cuối đạt mà khóa chưa `PASSED`: câu ở dòng 125 đổi thành "Đã đạt điểm bài này. Nếu khóa còn phần chờ giáo viên chấm,
  kết quả khóa có sau khi chấm xong." Bỏ các chữ kỹ thuật `GET /courses`, `GET /topics` ở dòng 124, 127.
- Lỗi `COURSE_TEST_PENDING` khi bấm thi: hiện message của backend.

## Related Code Files

- Modify: `EssayGradingHandOver`, `EnqueueGateEssayGradingService`, `GateResultAssembler`, `AutoGradeAttemptService`,
  `AssessmentResultCompleter`, `AssessmentCompletedEventFactory`, `AttemptGradingRouter`, `HumanReviewService`,
  `GetAssessmentResultUseCase`, `LearnerAssessmentResult(Response)`, `AttemptCreator`, `EssayGradeComparisonStore` và adapter
- Create: `SystemExaminerReviews`, `TestExaminerResultService`, store + migration `test_examiner_reviews`, job gỡ việc kẹt
- Modify: `docs/contracts/{essay-grading-v1,assessment-grading-v1}.md`, `docs/system-architecture.md` (mục "Scheduler và nhiều
  instance"), `AGENTS.md` §3.6 và §3.8, `CLAUDE.md` §5 (câu cũ về essay chuyển EXAMINER)

## Implementation Steps

1. Chạy test hiện có của gate essay, hand-over, kết quả để lấy mốc xanh.
2. Viết test:
   - AI lỗi ở thi chủ đề: có bài hàng chung, v1 `partial` không chứa essay, event có `partial`.
   - Đề chỉ có một essay: v1 `partial` danh sách rỗng, event hợp lệ, xem kết quả được.
   - Kết quả không `partial` mà thiếu câu: vẫn ném lỗi.
   - Hai essay: chấm một chưa phát version; chấm cả hai (đồng thời) phát đúng một version, `completedAt` bằng v1.
   - Thi cuối: nộp xong chưa có kết quả, xem kết quả trả `RESULT_PENDING_EXAMINER`; chấm hết thì v1; essay trống 0 điểm.
   - Thi cuối thi lại cùng đề khi đang chờ: 409; chấm xong thì thi được.
   - Event chấm essay của Learning gửi lặp: không tạo bài trùng.
   - Giáo viên chấm bài `TEST`: không phát `HumanReviewCompleted` sang Learning; có dòng so sánh và mẫu QA.
   - Xem kết quả: `examinerReview` đúng trạng thái; thi chủ đề đang chờ không trả đáp án.
   - Job gỡ kẹt chạy hai lần (và hai instance): một bài duy nhất; chấm xong thì ra kết quả.
3. Migration, `SystemExaminerReviews`, chuyển đi, ráp kết quả, response, job.
4. Web, contract, tài liệu.

## Success Criteria

- [ ] Hai kịch bản thi chủ đề và thi cuối trong `plan.md` chạy tay đạt.
- [ ] Không còn đường nào tạo việc `HUMAN` gắn attempt cho ba loại bài này.
- [ ] `essay_grade_comparisons` vẫn được ghi.

## Risk Assessment

- Ráp hai lần khi hai bài xong cùng lúc: khóa theo attempt, có test.
- Kết quả tạm rỗng bị đọc thành 0 điểm: rà mọi nơi đọc `assessment_results` (thống kê band, lịch sử).
- Gặp đề thi trong khóa có câu Speaking: dừng và hỏi.
