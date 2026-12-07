---
phase: 5
title: "Examiner checklist review"
status: completed
priority: P2
dependencies: [3, 4]
---

# Phase 5: Examiner checklist review
<!-- Updated: Red Team Session 1 - cột JSONB thay bảng mới; nới ràng buộc Assessment; rẽ SHORT trước khi đọc rubric; sự kiện v1 thêm trường tuỳ chọn, không ghi chú tự do; kiểm mã mục -->

## Overview
Giám khảo chấm bài viết ngắn bằng checklist (đạt / chưa đạt từng mục), không band. Learning áp kết quả vào mastery theo luật phase 1. Mở đường gửi giám khảo cho SHORT.

## Requirements
- Learning → Assessment khi tạo review SHORT: `task: SHORT`, đề, bài viết, mục `{code, criterion}`; **không** gửi rubric (Content không có rubric SHORT — `ManageRubricsUseCase.java:74`).
- Assessment (theo mẫu JSONB trên cùng dòng như V15/V32/V33, **không** thêm bảng):
  - V39: `human_review_submissions` thêm `checklist JSONB`; ràng buộc `task` (hiện TASK_1|TASK_2, `V14__standalone_human_reviews.sql:7`) cho thêm SHORT; `rubric_snapshot` (NOT NULL, V14:10) được NULL khi SHORT; ràng buộc hoàn tất (band + criteria + feedback, V14:17-19) → SHORT thay bằng `checklist` đủ mục.
  - Form chấm SHORT: giám khảo phải chấm **mọi** mục PASS/FAIL; có thể đánh mã lỗi như essay; không band.
- Sự kiện `human-review-completed`: **giữ v1**, thêm trường tuỳ chọn `checklist: [{code, judgment}]` (parser đã bỏ qua trường lạ, `HumanReviewCompletedParser.java:30, 38-53`). **Không** có ghi chú tự do (contract v1 không mang feedback, `human-review-completed-v1.md:32`). Sửa record dùng chung `shared/common-events/.../HumanReviewCompletedV1.java`.
- Learning:
  - `HumanReviewUseCase.request` và `ApplyHumanReviewResultUseCase.readContent` **rẽ nhánh SHORT trước** `getActiveRubric` (`HumanReviewUseCase.java:89`, `ApplyHumanReviewResultUseCase.java:148`).
  - Mã mục trong sự kiện phải **trùng đúng** tập mã trong đề đã lưu của bài; lệch → từ chối (dead-letter), không ghi gì. KP lấy từ đề đã lưu, không từ sự kiện.
  - Gộp checklist theo KP (luật phase 3) → `human_review` theo luật đếm phase 1; nếu thay AI thì xoá **cả evidence KP của câu** (lesson_writing của bài) chứ không chỉ evidence tiêu chí; mã lỗi → `error_trap`; study points từ mục FAIL.
- Credit giám khảo: như essay.
- Frontend giám khảo (repo frontend): form checklist cho review SHORT.

## Related Code Files
- Assessment: Create `V39__human_review_short_checklist.sql`; Modify domain/request DTO (`CreateHumanReviewRequest`, `CompleteHumanReviewRequest`, `CompleteHumanReviewCommand`), `HumanReviewService`, `JdbcHumanReviewStore`, publisher sự kiện
- Shared: `shared/common-events/.../HumanReviewCompletedV1.java`
- Learning: `application/writing/port/HumanReviewClient.java` (+ adapter), `HumanReviewUseCase.java`, service gửi giám khảo chung (phase 4), `application/writing/command/HumanReviewResult.java`, `infrastructure/messaging/HumanReviewCompletedParser.java`, `ApplyHumanReviewResultUseCase.java`
- Frontend: form chấm của EXAMINER + types + test

## Tests first (viết trước, phải đỏ)
- Assessment (Testcontainers): lưu review SHORT không rubric; hoàn tất thiếu mục → 422; đủ mục → sự kiện có `checklist`; review essay không đổi.
- Learning: sự kiện có / không `checklist` đều parse; mã mục lệch → từ chối, không evidence; SHORT không gọi `getActiveRubric` ở cả request lẫn apply.
- `ApplyHumanReviewResultUseCaseTest` (SHORT): bài được tính → evidence theo KP, evidence AI của câu bị xoá; revision → không evidence; mục FAIL → study point.
- Frontend: form bắt chọn đủ mục; payload đúng.

## Implementation Steps
1. Viết tests 3 nơi, thấy đỏ.
2. Assessment (V39, form, sự kiện) → shared record → Learning → frontend giám khảo.
3. Chạy suite assessment-service, learning-service, frontend.

## Success Criteria
- [ ] Tests xanh; review essay không đổi.
- [ ] End-to-end local: gửi SHORT cho giám khảo → chấm checklist → mastery đúng luật.

## Risk Assessment
- **Thứ tự deploy:** Learning (đọc trường tuỳ chọn, rẽ SHORT) trước Assessment (phát trường mới).
