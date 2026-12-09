---
phase: 1
title: "Writing first-attempt counting rule"
status: completed
priority: P1
dependencies: []
---

# Phase 1: Writing first-attempt counting rule
<!-- Updated: Red Team Session 1 - bảng đề đã tính thay cờ trên bài nộp; áp cho practice + bài kiểm tra; gỡ khi báo cáo AI được chấp nhận; bỏ backfill (reseed demo) -->

## Overview
Một luật đếm cho **mọi** bài viết có tính mastery: essay bài học, essay practice, essay trong bài kiểm tra (chặng/khoá), giám khảo. **Chỉ lần chấm thành công đầu tiên của người học trên một đề** ghi evidence. Sửa lỗ hổng: đường giám khảo và lượt làm lại practice hiện cộng mastery lặp lại.

## Requirements
- **Khoá đề = `questionId`** (đã chốt ở validate). Content gửi `questionId` cho câu essay của block bài học và item của gói (practice / ôn tập / bài kiểm tra); Learning **bắt buộc** có `questionId` cho mọi bài viết mới (thiếu → lỗi cấu hình, không lặng lẽ rơi về version).
- Bảng **đề đã tính** là nguồn sự thật: mỗi (user, questionId) tối đa một dòng (khoá chính), ghi bài nào đã được tính (`source`: LESSON | PRACTICE | ASSESSMENT, `submission_ref`).
- Đường AI essay bài học (`SubmitLessonEssayUseCase.finish`): nếu đề chưa có dòng → thêm dòng, ghi evidence `lesson_writing`. Có dòng rồi → không evidence (vẫn chấm, vẫn nhận xét, event `first_submission=false`).
- Đường practice essay (`SubmitPracticeAttemptUseCase`, cả nhánh AI lẫn `byExaminer`): evidence của câu essay chỉ ghi khi bộ `counted` **và** đề chưa có dòng; ghi xong thì thêm dòng.
- Essay trong bài kiểm tra (`ApplyAssessmentResultUseCase`, câu essay nhận ra qua bảng chấm essay assessment của Learning): cùng luật — thi lại cùng đề không ghi thêm.
- Giám khảo (`ApplyHumanReviewResultUseCase`):
  - bài được chấm **chính là bài đã được tính** → xoá evidence AI của bài đó, ghi `human_review` (như hiện nay);
  - đề **chưa có dòng** → bài này thành bài được tính, thêm dòng, ghi `human_review`;
  - đề đã có dòng trỏ bài khác → không ghi evidence, chỉ lưu study points / outcome.
- "Lần đầu" theo **thứ tự chấm xong** (đã chốt ở validate).
- Báo cáo AI sai được chấp nhận (`AiResultEvidenceDrop`, `ResolveAiResultReportUseCase`) trên bài đang được tính → xoá evidence (như hiện nay) **và xoá dòng** → bài viết sau trên đề được tính.
- Mọi evidence bài viết (lesson, practice essay, giám khảo, essay bài kiểm tra) mang `question_version_id` (`KnowledgeEvidence.forQuestion` / tương đương cho assessment) để MP-1 `same-item-days` hoạt động.
- `failedCriteria` (ôn tập tiêu chí) chỉ sinh từ bài được tính.
- Free writing: không đổi.
- **Không backfill.** Chưa deploy; dữ liệu demo sẽ được reseed sau khi merge (đã chốt). Ghi bước reseed + rebuild mastery vào runbook (phase 9).

## Architecture
- learning-service migration **V76**: bảng `writing_counted_prompts (user_id UUID, question_id UUID, source TEXT, submission_ref UUID, counted_at TIMESTAMPTZ, PRIMARY KEY (user_id, question_id))` + cột `lesson_writing_submissions.question_id UUID` (bài mới bắt buộc; dòng cũ để NULL — demo reseed).
- Service `WritingMasteryCounting` (application/writing/service): `boolean claim(userId, questionId, source, ref)` (insert nếu chưa có, trả về đã giành được hay chưa), `Optional<Ref> countedOf(userId, questionId)`, `release(userId, ref)`. Mọi caller đã giữ learner lock (`SubmitLessonEssayUseCase` L210, `ApplyHumanReviewResultUseCase` L188, `SubmitPracticeAttemptUseCase` L174, assessment apply) → không race; khoá chính là lưới an toàn.
- content-service: `JdbcLearningContentReader` (câu của block bài học, item của gói) trả thêm `questionId`; learning `LearningContentClient.Question` / `Item` + `EssayPrompt` + `EssayPrompts` mang `questionId`. Deploy Content (contract) **sau** Learning đọc được trường tuỳ chọn — xem thứ tự deploy ở plan.md.

## Related Code Files
- Create: `services/learning-service/src/main/resources/db/migration/V76__writing_counted_prompts.sql`
- Create: `.../application/writing/service/WritingMasteryCounting.java` (+ repository port/JDBC)
- Modify: `.../application/writing/usecase/SubmitLessonEssayUseCase.java` (`seeded`, `finish`)
- Modify: `.../application/writing/usecase/ApplyHumanReviewResultUseCase.java` (`apply`)
- Modify: `.../application/practice/usecase/SubmitPracticeAttemptUseCase.java` (nhánh essay L242-259, `byExaminer` L247-250)
- Modify: `.../application/assessment/usecase/ApplyAssessmentResultUseCase.java` (câu essay)
- Modify: `.../application/staff/service/AiResultEvidenceDrop.java` (release)
- Modify: `.../domain/writing/aggregate/WritingSubmission.java`, `JdbcWritingSubmissionRepository.java` (cột `question_id`)
- Modify (content): `content/infrastructure/persistence/adapter/JdbcLearningContentReader.java` (+ DTO nội bộ)
- Modify (learning): `application/shared/port/LearningContentClient.java` (+ adapter HTTP), `EssayPrompt`, `application/writing/service/EssayPrompts.java`

## Tests first (viết trước, phải đỏ)
- `SubmitLessonEssayCountingTest`:
  1. Bài đầu chấm trượt → evidence (sai), có dòng, event `first_submission=true`.
  2. Bài thứ hai cùng block (không phải revision), đạt → không evidence. *(hiện ghi → đỏ)*
  3. Revision → không evidence.
  4. Bài đầu `FAILED`, lần sau thành công → lần thành công được tính.
  5. Hai version của cùng câu hỏi → bài trên version mới không được tính.
  6. Evidence có `questionVersionId`.
- `ApplyHumanReviewResultUseCaseTest`: giám khảo chấm bài đã tính → thay AI; chấm revision → không evidence *(đỏ)*; practice essay gửi thẳng, đề chưa tính → được tính; gửi lần hai sau khi đã tính → không evidence *(đỏ)*.
- `SubmitPracticeAttemptUseCaseTest`: lượt làm lại bộ, essay gửi giám khảo → không evidence *(đỏ)*; đề đã tính ở bài học → essay practice không ghi.
- `ApplyAssessmentResultUseCase` test: thi lại bài kiểm tra cùng đề essay → không ghi thêm *(đỏ)*; câu trắc nghiệm không bị ảnh hưởng.
- `AiResultEvidenceDrop` / report test: báo cáo được chấp nhận trên bài đang tính → dòng bị xoá; bài sau trên đề được tính.
- Content reader contract test: câu essay của block và item gói có `questionId`.
- `JdbcWritingCountedPromptsTest` (Testcontainers): khoá chính chặn hai dòng; `claim` idempotent.

## Implementation Steps
1. Content trả `questionId` (test contract trước); Learning đọc, bắt buộc cho bài viết mới.
2. Viết các test trên, chạy, xác nhận đỏ đúng lý do.
3. V76 + repository + `WritingMasteryCounting`.
4. Nối vào 4 đường (lesson, practice, assessment essay, giám khảo) + `AiResultEvidenceDrop`.
5. Chạy test package `writing`, `practice`, `assessment`, `mastery`, `staff` của learning-service.

## Success Criteria
- [ ] Tests trên xanh; test cũ khẳng định luật "mọi bài cho đến khi block đạt" đã cập nhật.
- [ ] Không thay đổi free writing, Reading/Listening.

## Risk Assessment
- **Deploy lệch:** Learning chạy trước Content có `questionId` → bài viết mới lỗi cấu hình. Thứ tự deploy cố định ở plan.md (Learning đọc tuỳ chọn → Content → bật bắt buộc). Trong giai đoạn chuyển, thiếu `questionId` thì từ chối nộp với lỗi rõ thay vì ghi sai khoá.
- **Dữ liệu demo cũ** không có dòng trong bảng → reseed (đã chốt).
- Rollback: bỏ gọi `WritingMasteryCounting` (bảng để lại vô hại).
