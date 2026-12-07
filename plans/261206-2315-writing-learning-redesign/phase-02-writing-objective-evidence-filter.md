---
phase: 2
title: "Writing objective evidence filter"
status: completed
priority: P1
dependencies: [1]
---

# Phase 2: Writing objective evidence filter
<!-- Updated: Red Team Session 1 - hàm lọc thuần ở 6 chỗ trắc nghiệm thay origin + writer chung; miễn lọc điểm bẫy lỗi; không migration dọn (reseed demo) -->

## Overview
Trắc nghiệm / điền từ trên KP có skill WRITING không ghi mastery. Bài viết (essay, viết ngắn, giám khảo, essay bài kiểm tra) không bị đụng tới. Làm bằng **một hàm lọc thuần** áp ngay trước `append` ở các chỗ ghi evidence trắc nghiệm — không thêm thuộc tính vào `KnowledgeEvidence`, không gom mọi lần ghi về một writer.

## Requirements
- Lọc ở 6 chỗ ghi evidence **trắc nghiệm** (đã kiểm bằng grep `evidence.append(`):
  1. `SubmitLessonExerciseUseCase` (L257-265)
  2. `SubmitPracticeAttemptUseCase` — chỉ nhánh câu objective (L274-276) và evidence bẫy lỗi từ câu objective; nhánh essay/speaking giữ nguyên
  3. `FreePracticeSubmission`
  4. `SubmitReviewUseCase`
  5. `SubmitDiagnosticProbeUseCase`
  6. `ApplyAssessmentResultUseCase` — chỉ item **không phải** essay (essay nhận ra qua bảng chấm essay assessment của Learning, như `JdbcAssessmentEssayLookup`)
- Không đụng: `SubmitLessonEssayUseCase`, `ApplyHumanReviewResultUseCase` (bài viết); `AiResultEvidenceDrop` (chỉ xoá); các chỗ rebuild giữ nguyên cách gọi (`rebuild` sau khi append danh sách đã lọc).
- Bỏ evidence khi KP có `knowledge_point_catalog.skill = 'WRITING'` **trừ điểm bẫy lỗi** (sub-KP bẫy lỗi ngữ pháp — đã chốt miễn lọc, để ôn tập bẫy lỗi vẫn chạy vì `ErrorTrapReviews.due()` dựa trên mức mastery của điểm bẫy).
- Vẫn log `QuestionAttemptEvent`, vẫn tính pass block / bộ. **Ôn tập:** trắc nghiệm sai trên KP Writing không sinh ôn tập (đã chốt 2026-12-07, làm ở phase 6); ôn bẫy lỗi từ đáp án nhiễu giữ như cũ.
- KP skill khác WRITING và Speaking: không đổi.
- **Không migration dọn dữ liệu.** Chưa deploy → reseed demo + rebuild mastery (đã chốt, runbook phase 9).

## Architecture
- `WritingObjectiveEvidence` (domain/mastery/service, hàm thuần): `List<KnowledgeEvidence> keep(List<KnowledgeEvidence> objective, Map<UUID, LearningSkill> skillByKp, Set<UUID> trapKps)`.
- Dữ liệu: skill theo KP từ `knowledge_point_catalog` (thêm `skillsOf(Collection<UUID>)` vào repository catalog nếu chưa có); tập điểm bẫy từ catalog bẫy lỗi (`ErrorTrapCatalog` / `ErrorTraps.trapKpByCode`).
- Mỗi call site: `evidence.append(userId, filter.keep(objectiveList, ...))` rồi `recordEvidence` / `rebuild` như cũ với danh sách đã lọc.

## Related Code Files
- Create: `.../domain/mastery/service/WritingObjectiveEvidence.java`
- Modify: 6 call site ở trên; `JdbcKnowledgePointCatalogRepository` + port (nếu cần `skillsOf`)

## Tests first (viết trước, phải đỏ)
- `WritingObjectiveEvidenceTest`: bỏ KP WRITING; giữ KP bẫy (skill WRITING); giữ READING/LISTENING/SPEAKING; KP không có trong catalog → giữ; rỗng sau lọc.
- `SubmitLessonExerciseUseCase`: block trắc nghiệm bài Writing → không evidence cho KP Writing, có event; Reading → như cũ.
- `SubmitPracticeAttemptUseCaseTest`: bộ trắc nghiệm Writing → không evidence; câu essay → giữ; câu sai có đáp án nhiễu bẫy → evidence bẫy vẫn ghi, ôn tập bẫy vẫn tạo.
- `ApplyAssessmentResultUseCase`: câu trắc nghiệm KP WRITING bỏ, câu essay giữ.
- `SubmitReviewUseCase`, `SubmitDiagnosticProbeUseCase`, `FreePracticeSubmission`: ca KP WRITING → không evidence.

## Implementation Steps
1. Viết tests, chạy thấy đỏ.
2. Hàm lọc + `skillsOf`.
3. Áp ở 6 call site.
4. Chạy toàn bộ suite learning-service (thay đổi dùng chung).

## Success Criteria
- [ ] Tests xanh; suite learning-service xanh (flaky đã biết ghi rõ).
- [ ] Reading/Listening/Speaking: test hồi quy không đổi kết quả.
- [ ] Ôn tập bẫy lỗi từ trắc nghiệm Writing vẫn được tạo.

## Risk Assessment
- **Sót call site trắc nghiệm mới sau này** → ghi quy ước trong tài liệu mastery (phase 9) và test cho từng call site.
- Rollback: `keep` trả nguyên danh sách.
