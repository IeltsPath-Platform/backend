---
phase: 2
title: "Learning nhận điểm chấm sau"
status: pending
priority: P1
dependencies: []
---

# Phase 2: Learning nhận điểm chấm sau

## Overview

Learning xử lý đúng kết quả tạm (version 1, `partial`) rồi kết quả đủ (version 2 trở lên) của thi chủ đề, đề luyện theo mốc
và thi đầu vào. **Triển khai trước Assessment.**

`L/` = `services/learning-service/src/main/java/com/ieltspath/learning/`, `FE/` = `../frontend/src/features/`.

## Requirements

- Thi chủ đề version 1 `partial=true`: ghi bằng chứng, tính "Hoàn thành", mở chủ đề tiếp; **chưa** đánh "Đạt", chưa tạo cờ
  cần ôn giữa khóa.
- `item_results` rỗng (đề chỉ có bài viết) vẫn tính là đã thi và mở chủ đề tiếp.
- Version sau: sửa điểm của đúng lần thi đó; nếu lần đó là lần thi đầu của chủ đề thì sửa điểm giữa khóa; đủ 70% thì Đạt;
  đủ điểm rồi mới xét cờ giữa khóa.
- Đề luyện theo mốc: version sau sửa phần trăm của assignment.
- Còn chủ đề hoặc đề mốc chờ điểm thì chưa quyết Đạt hay `REMEDIATION` cho khóa. Điểm về đủ thì quyết ngay trong cùng
  transaction.
- Khóa đang `REMEDIATION` mà tổng mới đủ ngưỡng thì thành Đạt. Không bao giờ hạ.
- Điểm tạm không bao giờ hiện ra như điểm thật.
- Thi đầu vào: bản chấm sau của lần cũ không đè lần mới.
- Kết quả không có `partial` chạy y như trước.

## Bối cảnh trong code

- `L/application/assessment/usecase/ApplyAssessmentResultUseCase.java`: idempotent theo version (124-129); version ≥ 2 gỡ rồi
  ghi lại bằng chứng và event (130-134); dòng 146 `MOCK && partial` thì hoàn point; `applyTopicGate` (269-292) và
  `applyCourseGate` (298-316) dùng `findOpenForAttempt` nên version 2 **không tìm thấy gì**; `reviews.execute(userId,
  considered, wrong)` (dòng 215) tạo bài ôn.
- `TopicTestAssignment.consume` ném lỗi nếu đã dùng; `TopicProgress.recordFirstTest` trả false nếu đã có `testedAt`.
- **Ba câu SQL lặng lẽ không ghi lần hai** (sửa domain thôi là không đủ; mỗi chỗ cần câu cập nhật mới và test Testcontainers):
  - `L/infrastructure/persistence/JdbcTopicTestAssignmentRepository` (67-86): upsert có `WHERE ... consumed_at IS NULL`.
  - `JdbcPracticeTestAssignmentRepository` (~42-47): `WHERE ... consumed_attempt_id IS NULL`.
  - `JdbcLearnerCurriculumRepository` (56-57): `first_test_percent` chỉ ghi khi `tested_at IS NULL`.
- **Bài ôn bị tạo lại:** `ReviewReevaluation.execute` chỉ loại KP đang có bài ôn `PENDING`. Chạy lại ở version 2 sẽ tạo lại bài
  ôn **chặn** cho KP mà học viên đã làm xong bài ôn giữa version 1 và 2.
- `CourseOutcomeService`: `afterTopicTest` (64-76), `afterCourseTest` (82-103). `CourseScoreService.evaluate` dùng trung bình
  `firstTestPercent` và `JdbcCourseScoreData.practiceTestPercents` (dòng 36).
- `AssignCourseTestUseCase` chỉ chặn thi lại khi khóa đã Đạt hoặc `REMEDIATION` chưa ôn xong.
- Web không đọc endpoint điểm khóa (`GetCourseScoreUseCase`).

## Architecture

- Migration: `topic_test_assignments` thêm `awaiting_examiner boolean NOT NULL DEFAULT false`, `counted_first_test boolean
  NOT NULL DEFAULT false`; `practice_test_assignments` thêm `awaiting_examiner`.
- Version 1 `partial` (thi chủ đề): dùng assignment như thường với phần trăm tạm, đặt `awaiting_examiner`, ghi
  `counted_first_test` theo `recordFirstTest`; không `pass`, chỉ xét huy hiệu, không cờ.
- Version ≥ 2: tìm assignment theo `consumed_attempt_id` với `FOR UPDATE`. Đang chờ thì: sửa phần trăm (domain method mới,
  `consume` giữ nguyên); không còn `partial` thì bỏ cờ chờ; `counted_first_test` thì sửa `first_test_percent`; ≥ 70 thì
  `pass`; xét cờ giữa khóa (dùng **toàn bộ** câu sai); rồi `reconsider` khóa. Không đang chờ: giữ hành vi hiện tại.
- Version 2 đến trước version 1: version 1 bị bỏ qua theo luật version hiện có.
- Bài ôn ở version ≥ 2 của lần đang chờ: trước khi `removeAssessmentEvents`, đọc `questionVersionId` đã có ở version trước;
  chỉ đưa `considered`/`wrong` của câu **mới** vào `reviews.execute`.
- Đề luyện theo mốc: cùng cách `awaiting_examiner` / sửa phần trăm. Milestone chỉ mở ở lần đầu như hiện nay.
- Hoãn kết quả khóa: `pending` = có assignment chủ đề `awaiting_examiner` **và** `counted_first_test` trong khóa, hoặc đề mốc
  `awaiting_examiner`. `afterCourseTest` mà `pending`: assignment thi cuối vẫn được dùng, không ghi kết quả khóa.
- `reconsider(userId, courseId)`: `pending` thì thôi; đã `PASSED` thì thôi; chưa có kết quả mà có bài thi cuối đã dùng thì
  chạy `afterCourseTest`, câu sai lấy lại từ `question_attempt_events` của attempt đó; đang `REMEDIATION` thì chỉ nâng lên
  `PASSED` khi đủ điểm.
- Trong lúc chờ, học viên vẫn thi cuối lại được (không thêm luật chặn ở Learning).
- Consumer không gọi HTTP. Version 1 rỗng phải đi qua được `reviews` và `WritingObjectiveFilter` mà không đọc Content.
- Thi đầu vào: version 2 giữ `completedAt` của version 1 nên luật `LearnerPlacement.record` đủ dùng; chỉ thêm test.
- `AssessmentCompletedParser` đã chấp nhận mảng rỗng và `partial` tùy chọn; thêm test khóa lại.

**Response thêm `awaitingExaminer` (và không trả phần trăm tạm: để null):**

- Lịch sử: `JdbcSubmissionHistoryRepository` (loại `TOPIC_TEST`, `PRACTICE_TEST`) → `SubmissionHistoryController`.
- Đề mốc: `ListPracticeTestsUseCase` (dòng 72).
- Điểm khóa: `GetCourseScoreUseCase` (giữ số tính được, thêm cờ).
- Grep mọi chỗ đọc `firstTestPercent` và rà từng chỗ có trả ra ngoài không.

## Frontend

- `FE/practice/history/submissionHistoryApi.ts` + `submissionHistoryView.ts`: mục bài thi có `awaitingExaminer` hiện nhãn
  "Đang chờ giáo viên chấm", không có ô "Điểm" (`percentMark`, dòng 39, 88, 199).
- `FE/learning-path/components/PracticeTestStop.tsx` (55-56), `lib/usePracticeTests.ts`, `api/httpLearningApi.ts` (~488):
  chip "Đang chờ chấm" thay cho `%`.
- Câu ở trang kết quả thi cuối khóa thuộc phase 3.

## Related Code Files

- Modify: `ApplyAssessmentResultUseCase`, `CourseOutcomeService`, `ReviewReevaluation` (hoặc nơi gọi nó), hai aggregate
  assignment, `LearnerCurriculum`/`TopicProgress`, ba repository JDBC ở trên, use case và DTO lịch sử, đề mốc, điểm khóa
- Create: migration Learning
- Modify: `docs/contracts/assessment-completed-v2.md` (dòng 76: `partial` không còn chỉ của `MOCK`; `item_results` rỗng;
  nhiều version; `completedAt` giữ nguyên), `course-score-v1.md`

## Implementation Steps

1. Chạy test hiện có của consumer assessment để lấy mốc xanh.
2. Viết test (Testcontainers cho mọi chỗ ghi):
   - v1 partial: Hoàn thành, không Đạt, không cờ, chủ đề sau mở.
   - v2 ≥ 70: Đạt, điểm giữa khóa đổi **trong DB**. v2 < 70: cờ giữa khóa tạo đúng một lần.
   - v2 của lần thi lại (không phải lần đầu): điểm giữa khóa không đổi.
   - v2 không nhân đôi bằng chứng, huy hiệu; bài ôn đã làm xong giữa v1 và v2 **không** bị tạo lại; câu essay mới sai thì có
     bài ôn.
   - v1 `item_results` rỗng: chủ đề sau mở, không cờ, không bài ôn, không gọi Content.
   - Thi cuối chấm xong khi còn chủ đề chờ: chưa có kết quả khóa; điểm chủ đề về thì quyết (cả hai nhánh Đạt và
     `REMEDIATION`, nhánh sau có bài ôn đúng KP sai của bài thi cuối).
   - `REMEDIATION` thành Đạt khi tổng mới đủ; khóa đã Đạt giữ nguyên.
   - Đề mốc: v2 sửa phần trăm trong DB.
   - Lịch sử và đề mốc trả `awaitingExaminer`, phần trăm null.
   - Placement: v2 của lần cũ sau khi đã có lần mới: band vẫn của lần mới; v2 của lần mới nhất đổi band.
   - Gửi lặp cùng version: bỏ qua. Kết quả không `partial`: như cũ.
3. Migration, domain, repository, use case.
4. Contract, web.

## Success Criteria

- [ ] Test mới và cũ của Learning xanh, không test nào bị bỏ qua vì thiếu Docker.
- [ ] Kết quả không có `partial` chạy y như trước.

## Risk Assessment

- Hoãn kết quả khóa mà không ai quyết lại thì học viên kẹt: `reconsider` chạy trong transaction nhận điểm, có test.
- Ghi lại `question_attempt_events` không cộng streak hay nhiệm vụ (`StreakRecorder`, `QuestService` đã loại kết quả thi).
