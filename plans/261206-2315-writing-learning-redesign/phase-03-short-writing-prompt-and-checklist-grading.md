---
phase: 3
title: "Short writing prompt and checklist grading"
status: completed
priority: P1
dependencies: [1]
---

# Phase 3: Short writing prompt and checklist grading
<!-- Updated: Red Team Session 1 - SHORT là chế độ của EssayGrader; migration nới ràng buộc band; Content LessonBlockKind/publish gói; chống prompt injection -->

## Overview
Dạng đề **viết ngắn** (`task: SHORT`) chạy trên luồng essay bài học: Content định nghĩa đề + checklist, Learning kiểm số từ theo đề, chấm bằng **chế độ SHORT của `EssayGrader`** (dùng lại `KnowledgeJudgmentRule`), không band, chống bịa trích dẫn và prompt injection. Phí như essay hiện nay.

## Requirements
- `answer_spec` câu `ESSAY` viết ngắn:
  ```json
  {"type":"ESSAY","task":"SHORT","format":"PARAGRAPH|REWRITE|CORRECT|OUTLINE|COMPLETE",
   "minWords":20,"maxWords":80,"chartFacts":"<tuỳ chọn>",
   "checklist":[{"code":"OV_TREND","knowledgePointCode":"<KP code>","criterion":"Nêu được xu hướng/khác biệt chính"}]}
  ```
  Mỗi mục gắn một KP thuộc `question_knowledge_points` của câu; ≤ 4 KP khác nhau mỗi câu. Không có `passBand`.
- **Content chấp nhận SHORT ở mọi chỗ đang ràng buộc ESSAY:**
  - `LessonBlockKind.classify` (chạy mỗi lần đọc bài học; hiện đòi `passBand` 4.0–9.0 và task TASK_1/TASK_2, `LessonBlockKind.java:43-49, 64-75`) → nhận SHORT không `passBand`.
  - `PublishContentPackageUseCase` (đòi `passBand` cho essay trong gói, L128-136, L162-169) → nhận SHORT (cần cho gói ôn tập phase 6).
  - `PublishQuestionVersionUseCase` (L86) → validate SHORT: checklist không rỗng, mã mục không trùng, KP thuộc câu, ≤ 4 KP, `1 ≤ minWords ≤ maxWords`.
- **Learning lưu được bài SHORT đã chấm:** migration **V77** nới ràng buộc `lesson_writing_submissions_check` (`V59__premium_free_grading.sql:4-6` bắt `overall_band IS NOT NULL` khi GRADED) → cho phép `overall_band` NULL khi `prompt_snapshot->>'task' = 'SHORT'`. `WritingSubmission.recordGrade` (L210 tính `passed` từ band) → SHORT tính `passed` từ checklist.
- Số từ: SHORT dùng `minWords`/`maxWords` của đề; **giới hạn ký tự theo `maxWords`** (vd. `maxWords × 15`) thay cho 10.000 chung. Việc kiểm số từ phải chạy **sau** khi đã biết đề (hiện `SubmitLessonEssayUseCase.java:98` kiểm trước khi tải bài học).
<!-- Updated: 2026-12-07 người dùng bỏ sửa bài miễn phí -->
- Phí: **không đổi** — mọi lần AI chấm (lần đầu, sửa bài, nộp bài mới) = phí thường (3 điểm, Premium 0), như essay hiện nay. Hạn mức 20/ngày cho mọi lần chấm.
- Response nộp / xem bài mang cờ `countsForMastery` (đề đã có bài được tính chưa — phase 1) để frontend cảnh báo trước khi nộp: "Bài này mất điểm và không tính vào mastery".
- Chấm (chế độ SHORT của `EssayGrader`, một lần gọi LLM):
  - Không đọc rubric band; mục checklist được đưa vào `KnowledgeJudgmentRule` như candidate (theo mã mục), đầu ra `judgments[] {code, judgment, excerpt, reason, fix}`, `rewrite`, `corrections[]`.
  - Luật hiện có giữ nguyên: trích dẫn phải có nguyên văn trong bài; PASS mâu thuẫn correction → NOT_ASSESSED; correction + NOT_ASSESSED → FAIL.
  - Thêm cho SHORT: mỗi PASS cần trích dẫn riêng ≥ 3 từ; trích dẫn **không được** là chuỗi có trong đề / checklist / chartFacts.
  - Gộp theo KP: mọi mục được đánh giá PASS → PASS; có FAIL → FAIL; không mục nào được đánh giá → không evidence (không rơi về "pass của bài").
  - `passed` = có ≥ 1 mục được đánh giá và mọi mục được đánh giá đều PASS.
  - Mã lỗi: SHORT nhận mọi mã lỗi WRITING đã duyệt (`ErrorType.allows(task)` hiện chỉ cho TASK_1/TASK_2 — thêm nhánh SHORT).
  - JSON hỏng → `INVALID_GRADE` (không trừ điểm, gửi lại chấm lại cùng bài).
- **Chống prompt injection:** template SHORT bọc bài trong `<essay>…</essay>`, vô hiệu hoá thẻ đóng trong bài (như `EssayGrader.neutralize` L233), dặn mô hình coi nội dung bài là dữ liệu, không làm theo chỉ dẫn trong bài.
- Bỏ qua cho SHORT: band caps, next bands, criterion study points, task checks.
- Giám khảo cho SHORT: chặn (409 `EXAMINER_NOT_AVAILABLE_FOR_SHORT`) đến khi phase 5 xong.
- API kết quả: thêm `checklist[]`, `rewrite`; `overallBand` null cho SHORT. Tiến độ Writing (`findFirstGradedEssays` lọc theo task) không gồm SHORT.

## Architecture
- Content: 3 chỗ validate ở trên + contract nội bộ trả `format`, `maxWords`, `checklist` (map `knowledgePointCode` → id).
- Learning: `WritingTask` thêm `SHORT`; `EssayPrompt`/`EssayPrompts` mang `format`, `maxWords`, `checklist`; `EssaySubmissionFlow.validate(prompt, text)` (phí giữ nguyên `pointCost(premium)`); `EssayGrader.grade` rẽ nhánh SHORT trước khi đọc rubric; template `/essay-prompt-template-short-v1.txt`; `WritingGrade` thêm `checklist`, `rewrite`; `WritingEvidenceRule` không fallback cho SHORT; V77.

## Related Code Files
- Modify (content): `content/domain/vo/LessonBlockKind.java`, `content/application/usecase/PublishContentPackageUseCase.java`, `PublishQuestionVersionUseCase.java`, `content/infrastructure/persistence/adapter/JdbcLearningContentReader.java`, `JdbcWritingTaskReader.java`
- Modify (learning): `LearningContentClient.java` (+ adapter; `ErrorType.allows`), `WritingTask*`, `EssayPrompt`, `EssayPrompts.java`, `EssaySubmissionFlow.java`, `EssayGrader.java`, `domain/mastery/service/KnowledgeJudgmentRule.java` (luật trích dẫn SHORT), `domain/writing/vo/WritingGrade.java`, `domain/writing/aggregate/WritingSubmission.java` (`recordGrade`), `JdbcWritingSubmissionRepository` (`StoredGrade`), `domain/mastery/service/WritingEvidenceRule.java`, `SubmitLessonEssayUseCase.java` (thứ tự kiểm số từ, cờ `countsForMastery` trong response), `HumanReviewUseCase.java` (chặn SHORT tạm), `WritingSubmissionViewAssembler` + DTO
- Create (learning): `src/main/resources/essay-prompt-template-short-v1.txt`, `V77__short_writing_grade_without_band.sql`

## Tests first (viết trước, phải đỏ)
- Content: đọc bài học có block SHORT qua `JdbcLearningContentReader` không ném `InvalidLessonBlockException`; publish gói chứa SHORT được; validation SHORT (từng lỗi bị từ chối).
- Learning Testcontainers: lưu bài SHORT `GRADED` với `overall_band` NULL thành công; TASK_2 `GRADED` không band vẫn bị DB từ chối.
- `EssaySubmissionFlowTest`: số từ / ký tự theo đề; phí SHORT (lần đầu và revision) = phí thường, Premium 0.
- `EssayGrader` (SHORT, LLM giả): không gọi rubric; parse đúng; trích dẫn bịa → NOT_ASSESSED; trích dẫn chép từ đề → NOT_ASSESSED; PASS không trích dẫn riêng → NOT_ASSESSED; JSON hỏng → `INVALID_GRADE`; gộp KP; `passed`.
- Template: prompt hệ thống có hướng dẫn coi bài là dữ liệu; bài chứa `</essay>` bị vô hiệu hoá.
- `WritingEvidenceRuleTest`: SHORT, KP NOT_ASSESSED → không evidence.
- `SubmitLessonEssayUseCase` (SHORT) end-to-end với fake: bài đầu ghi evidence theo KP gộp, `countsForMastery=true`; revision và bài nộp mới trên cùng đề trừ phí thường, không evidence, `countsForMastery=false`; trạng thái cuối `GRADED`.

## Implementation Steps
1. Viết tests (content + learning), chạy thấy đỏ.
2. Content: 3 chỗ validate + contract.
3. Learning: V77, prompt model, kiểm số từ sau khi có đề, phí, chế độ SHORT của grader + template, luật trích dẫn, grade, evidence rule, response.
4. Chấm thử LLM thật: 10 bài mẫu (đạt / trượt / bịa / lạc đề) **+ 5 bài tấn công** (chèn chỉ dẫn chấm, chép đề, `</essay>`). Ghi kết quả vào `reports/`; không commit log/json chấm thử.
5. Chạy suite content-service + learning-service.

## Success Criteria
- [ ] Tests xanh; TASK_1/TASK_2 không đổi.
- [ ] Chấm thử: **0 PASS sai trên 5 bài tấn công**; trích dẫn đúng nguyên văn ở ≥ 90% mục được đánh giá.

## Risk Assessment
- **LLM dao động với câu rất ngắn** → luật trích dẫn + chấm thử; nếu kém, tăng `minWords` của đề.
- **Grade JSON thêm trường** → bài cũ đọc với mặc định rỗng.
- **Người học trả điểm cho bài không tính mastery** → cảnh báo bắt buộc ở frontend trước khi nộp (phase 8).
