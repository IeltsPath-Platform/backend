---
title: "Writing learning redesign"
description: "Writing học bằng viết ngắn trong bài học; mastery Writing chỉ từ bài viết, lần chấm đầu mỗi đề; seed đủ IELTS 6.0"
status: completed
priority: P1
branch: "dev"
tags: [learning-service, content-service, assessment-service, frontend, writing, mastery, tdd]
blockedBy: []
blocks: []
created: "2026-12-06T16:18:02.439Z"
createdBy: "ck:plan"
source: skill
---

# Writing learning redesign

Nguồn: [brainstorm report](../reports/brainstorm-261205-2317-writing-learning-redesign-report.md) — mọi quyết định sản phẩm đã chốt ở đó (2026-12-06). Khi lệch, **report đúng về sản phẩm, plan đúng về kỹ thuật**.
Chế độ `--tdd`: mỗi phase viết test trước, chạy thấy **đỏ đúng lý do**, rồi mới sửa code, rồi chạy lại xanh.

## Overview

Đính chính 2026-12-10: điểm 1 bên dưới được thay bởi [Trắc nghiệm KP Writing tính mastery](../261210-0215-writing-trac-nghiem-tinh-mastery/plan.md): trắc nghiệm ghi mastery ngoài khối bài tập lesson; không sinh bài ôn thường từ câu sai, không backfill. Giữ nguyên phần dưới làm lịch sử quyết định.

1. Mastery của KP skill WRITING chỉ đến từ **bài viết**; trắc nghiệm Writing chỉ để qua bài và tạo ôn tập (điểm bẫy lỗi được miễn lọc).
2. Mỗi đề viết (`questionId`) chỉ **lần chấm thành công đầu tiên** của người học ghi mastery — ở mọi đường: bài học, practice, bài kiểm tra, giám khảo; giám khảo **thay** AI của chính bài đó; bài sửa/bài sau chỉ nhận xét. Sửa lỗ hổng: giám khảo và lượt làm lại practice hiện cộng mastery lặp lại.
3. Dạng đề mới **viết ngắn** (`task: SHORT`), là chế độ của `EssayGrader`: chấm checklist theo KP (không band), số từ theo đề, chống prompt injection. Phí như essay (mọi lần chấm 3 điểm, kể cả sửa bài; Premium miễn phí); bài không tính mastery có cảnh báo trước khi nộp.
4. Bài học Writing xong khi trắc nghiệm đạt **và** block viết đã nộp & được chấm (hoặc yêu cầu giám khảo đã được tạo; huỷ / hết hạn thì thu hồi). `/complete` không bỏ qua được. Bài Writing không còn Practice.
5. Giám khảo có form checklist cho bài ngắn.
6. Ôn tập Writing khác R/L: bài viết ngắn mới (bộ practice 1 câu SHORT qua đường ôn tập có sẵn), có bước nhắc lại kèm câu sai của người học; chỉ đóng khi lần viết đầu đạt; trượt 2 đề hoặc hết đề → tuỳ chọn; chỉ sinh từ bài viết (trắc nghiệm Writing sai không sinh ôn tập, trừ bẫy lỗi).
7. Seed đủ **IELTS 6.0** (Academic): sắp lại 3 chặng theo dạng bài, đề viết ngắn + checklist, bài "Viết cả bài", kiểm tra chặng bằng essay (cổng chặng giữ như Reading/Listening). Phase 10 seed riêng nội dung ôn Writing: đề ôn viết ngắn + nhắc lại, bộ bẫy lỗi bổ sung.
8. Frontend: block viết ngắn, màn hình checklist, trạng thái bài học, bỏ tab Practice Writing, mastery "chưa có dữ liệu".
9. Workspace Content Author (phase 11, mức tối thiểu): soạn đề SHORT + checklist, block SHORT trong bài học không bị báo lỗi, tạo gói ôn không gắn bài, xem trước đúng, danh sách đề ôn Writing theo KP; nhân viên duyệt báo cáo AI thấy checklist.

Ngoài phạm vi: General Training; Writing của Foundation/5.0/7.0/8.0 (chỉ 6.0 lần này; code dùng chung nên các khoá khác tự hưởng luật mastery mới); kiểm tra bằng luật không dùng AI cho viết ngắn; đổi tham số MP-1.

## Phases

| Phase | Name | Status | Phụ thuộc | Repo |
|-------|------|--------|-----------|------|
| 1 | [Writing first-attempt counting rule](./phase-01-writing-first-attempt-counting-rule.md) | Completed | — | backend |
| 2 | [Writing objective evidence filter](./phase-02-writing-objective-evidence-filter.md) | Completed | 1 | backend |
| 3 | [Short writing prompt and checklist grading](./phase-03-short-writing-prompt-and-checklist-grading.md) | Completed | 1 | backend |
| 4 | [Lesson completion with writing blocks](./phase-04-lesson-completion-with-writing-blocks.md) | Completed | 3 | backend |
| 5 | [Examiner checklist review](./phase-05-examiner-checklist-review.md) | Completed | 3, 4 | backend + frontend (form giám khảo) |
| 6 | [Writing reviews as short writing](./phase-06-writing-reviews-as-short-writing.md) | Completed | 3, 4 (spike trước phase 7) | backend (learning + content) |
| 7 | [IELTS 6.0 Writing content seed](./phase-07-ielts-6-0-writing-content-seed.md) | Completed | 3, 4 | backend (content-service) |
| 8 | [Frontend writing lesson flow](./phase-08-frontend-writing-lesson-flow.md) | Completed | 3, 4 (mềm: 5, 6) | frontend |
| 9 | [Docs and full verification](./phase-09-docs-and-full-verification.md) | Completed | 1–8, 10, 11 | backend + frontend |
| 10 | [Writing review content seed](./phase-10-writing-review-content-seed.md) | Completed | 3, 7 (sau spike phase 6) | backend (content-service) |
| 11 | [Content Author writing authoring](./phase-11-content-author-writing-authoring.md) | Completed | 3, 6 | frontend (workspace Content Author) + content-service |

Thứ tự gợi ý: 1 → 2 → 3 → 4 → spike phase 6 → 7 → 10 → 8 → 5 → 6 → 11 → 9 (phase 8 làm phần cốt lõi trước, bật UI giám khảo SHORT / ôn tập khi 5, 6 merge). Phase 1–2 nhỏ, có thể thành PR riêng sớm.

## Nhánh và PR

- Backend: nhánh từ `dev`, PR vào `dev` (memory: backend PR target `dev`). **4 PR** (đã chốt): (1–2), (3–4–6), (5), (7 + 10 — nội dung).
- Frontend: nhánh `feat/writing-learning-redesign` từ `dev`, PR vào `dev`.
- Migration mới (số lớn nhất hiện có V159 / V75 / V38 — kiểm lại trước khi tạo):
  - learning-service: V76 bảng đề đã tính + `question_id` (phase 1), V77 nới ràng buộc band cho SHORT (phase 3)
  - content-service: V160–V163 seed 6.0 (phase 7), V164–V165 nội dung ôn Writing: đề ôn viết ngắn + nhắc lại, bộ bẫy lỗi bổ sung (phase 10)
  - assessment-service: V39 checklist giám khảo (phase 5)
- **Không backfill / dọn dữ liệu bằng migration** (đã chốt): sau khi merge, reseed dữ liệu demo và rebuild mastery một lần.

## Thứ tự deploy (bắt buộc)

1. Learning đọc được trường mới dạng tuỳ chọn (`questionId`, checklist, sự kiện có `checklist`) và hỗ trợ SHORT (phase 1–4).
2. Content: contract nội bộ (`questionId`, SHORT) + chấp nhận SHORT khi đọc bài / publish gói.
3. Learning bật bắt buộc `questionId` cho bài viết mới.
4. Assessment: checklist giám khảo (phase 5).
5. Content seed 6.0 (phase 7), rồi nội dung ôn Writing (phase 10).
6. Reseed demo + rebuild mastery.

## Câu hỏi mở

Không còn (xem Validation Log). Phase 6 có spike trước; nếu chi phí lớn sẽ hỏi người dùng trước khi cắt khỏi thí điểm.

## Phạm vi đã cắt (người dùng xác nhận 2026-12-06)

- Ôn bẫy lỗi ngữ pháp dạng "sửa lỗi" sinh từ chính câu sai của người học (report mục 3.6) → vòng sau. Vòng này giữ bộ bẫy lỗi trắc nghiệm hiện có (chỉ để luyện; KP skill WRITING không ghi mastery từ đó).

## Acceptance (toàn plan)

- Sửa / viết lại / gửi giám khảo bài sửa / làm lại practice / thi lại bài kiểm tra trên đề đã tính → mastery không đổi.
- Lần chấm thành công đầu tiên của một đề (`questionId`) → evidence đúng một lần, có `question_version_id`; `FAILED` trước đó không tính; báo cáo AI sai được chấp nhận → đề được giải phóng.
- Giám khảo chấm bài đầu tiên → evidence AI của bài (kể cả KP của câu) bị thay, không cộng đôi.
- Trắc nghiệm trên KP WRITING (trừ điểm bẫy lỗi) ở bài học, practice, ôn tập, dò, luyện tự do, bài kiểm tra → không có dòng `kp_evidence` và không sinh ôn tập cho KP Writing (ôn bẫy lỗi vẫn sinh); vẫn có `QuestionAttemptEvent`. Reading/Listening/Speaking không đổi.
- Ôn tập Writing: bước nhắc lại có câu sai của người học; đóng khi lần viết đầu đạt; trượt 2 đề → tuỳ chọn.
- Nội dung ôn 6.0: mỗi KP Writing ≥ 3 đề ôn viết ngắn (không trùng đề bài học) + phần nhắc lại; mỗi mã lỗi WRITING có ≥ 2 bộ bẫy lỗi ≥ 3 câu.
- Content Author tạo / sửa / publish được đề SHORT, block SHORT, gói ôn Writing trên workspace (không cần migration).
- Viết ngắn: lưu được ở `GRADED` không band; số từ / ký tự theo đề; chấm trả checklist; đạt = mọi mục được đánh giá đều đạt; 0 PASS sai trên bộ bài tấn công; mọi lần chấm (kể cả sửa bài) phí như essay; nộp bài không tính mastery phải qua cảnh báo.
- Bài Writing chưa nộp bài viết → bài sau `LESSON_LOCKED`, `/complete` → 409; đã chấm (đạt hay chưa) hoặc yêu cầu giám khảo đã tạo → mở; review huỷ / hết hạn mà không còn bài khác → thu hồi.
- Không có lời gọi Content trong transaction / learner lock trên các đường mới.
- IELTS 6.0: 3 chặng theo dạng bài, mỗi bài có viết ngắn, mỗi chặng có "Viết cả bài" (đề mới) và kiểm tra chặng bằng essay (cổng như R/L); không bài Writing nào còn Practice; mỗi đề ≤ 4 KP; mỗi KP Writing ≥ 3 đề viết trong chặng.
- Dashboard: KP Writing chưa có bài viết → "chưa có dữ liệu".
- Toàn bộ test learning-service, content-service, assessment-service, frontend xanh (ngoại trừ flaky đã biết, ghi rõ).

## Dependencies

- Không chặn / bị chặn bởi plan nào. Liên quan (đã có code chạy, status cũ còn `pending`): [261105-0015-examiner-review-mastery](../261105-0015-examiner-review-mastery/plan.md) (phase 1, 5 sửa luồng của nó), [261101-2358-first-attempt-suggested-review](../261101-2358-first-attempt-suggested-review/plan.md) (cơ chế ôn tập tuỳ chọn → bắt buộc mà phase 6 dùng lại).
- Nội dung AI soạn trong phase 7 cần người có chuyên môn IELTS duyệt trước khi coi là chính thức (như V156).

## Red Team Review

### Session — 2026-12-06
**Findings:** 16 sau gộp trùng (từ 39 của 4 reviewer: security, failure mode, assumption, scope) — 15 accepted, 1 rejected
**Severity breakdown:** 2 Critical, 12 High, 1 Medium (+1 rejected)
Báo cáo gốc: [reports/](./reports/) (`from-code-reviewer-to-planner-red-team-*-plan-review-report.md`).

| # | Finding | Severity | Disposition | Applied To |
|---|---------|----------|-------------|------------|
| 1 | SHORT không lưu được `GRADED` (ràng buộc band V59; `passed` từ band) | Critical | Accept | Phase 3 (V77, `recordGrade`) |
| 2 | Không phase nào làm "kiểm tra chặng phải đạt band" | Critical | Accept (modified): người dùng chọn **giữ cổng như R/L** | Phase 7, plan |
| 3 | `/complete` bỏ qua bài viết | High | Accept | Phase 4 |
| 4 | Hoàn thành bài trong `finish` gọi Content trong transaction | High | Accept | Phase 4 |
| 5 | Gửi thẳng giám khảo mở khoá trước khi trừ credit; hết hạn 48h hoàn credit | High | Accept (+ người dùng chọn thu hồi khi huỷ/hết hạn) | Phase 4 |
| 6 | Backfill V76 / dọn V77 không viết được bằng SQL | High | Accept (modified): bỏ, **reseed demo** | Phase 1, 2, plan |
| 7 | Luật lần đầu bị lách qua practice / bài kiểm tra; báo cáo AI khoá đề | High | Accept | Phase 1 |
| 8 | `origin` + writer chung không hợp chỗ rebuild; danh sách call site sai | High | Accept | Phase 2 |
| 9 | Lọc trắc nghiệm làm ngừng ôn tập bẫy lỗi | High | Accept (người dùng chọn miễn lọc điểm bẫy) | Phase 2 |
| 10 | Content từ chối SHORT khi đọc bài / publish gói; seed có thể lên trước Learning | High | Accept | Phase 3, plan (thứ tự deploy) |
| 11 | `ShortWritingGrader` lặp `EssayGrader`/`KnowledgeJudgmentRule` | High | Accept | Phase 3 |
| 12 | Kiểm trích dẫn không chặn prompt injection | High | Accept | Phase 3 |
| 13 | Đường giám khảo SHORT vướng ràng buộc Assessment + đọc rubric | High | Accept | Phase 5 |
| 14 | Phase 6: revision không có cho bài ôn, đóng qua bản sửa lách được, vòng phụ thuộc 6↔7, min 3 câu | High | Accept (+ người dùng chọn hết đề → tuỳ chọn) | Phase 6, 7, plan |
| 15 | "≥ 3 essay/KP" chỉ đúng trên giấy (AI phán 4 KP đầu) | Medium | Accept | Phase 7 |
| — | Thay cờ/bảng bằng truy vấn trên dữ liệu cũ | — | Reject | Dữ liệu cũ không phân biệt bài đã tính với bài bị loại (báo cáo AI, practice); bảng rõ ràng hơn |

Quyết định người dùng trong phiên: áp dụng mọi finding đã nhận; cổng kiểm tra chặng giữ như R/L (đổi so với report "phải đạt band"); miễn lọc điểm bẫy lỗi; reseed demo thay backfill; thu hồi "xong" khi review huỷ/hết hạn; hết đề ôn → tuỳ chọn.

### Whole-Plan Consistency Sweep
- Delta: bảng `writing_counted_prompts` thay cờ `counts_for_mastery`; V77 learning = nới ràng buộc band (không còn là dọn evidence); không backfill; hàm lọc `WritingObjectiveEvidence` thay `origin`/`MasteryEvidenceWriter`; SHORT là chế độ của `EssayGrader` (không còn `ShortWritingGrader`); phase 6 dùng practice set (không còn `REVIEW_WRITING`, `SubmitReviewWritingUseCase`, V78); cổng kiểm tra chặng như R/L; "Viết cả bài" dùng đề mới.
- Đã rà toàn bộ phase: phase 1–7 viết lại theo delta; plan.md Overview, bảng phase, migration, thứ tự deploy, acceptance đã cập nhật; phase 8, 9 cập nhật bên dưới. Validation Log giữ nguyên làm lịch sử (V76/V77 trong đó là thiết kế cũ, đã thay bằng Red Team Session này).

## Validation Log

### Session 1 — 2026-12-06

#### Verification Results
- Claims checked: 14
- Verified: 12 | Failed: 0 | Corrected: 2 | Unverified: 0 (đường dẫn component frontend, form giám khảo: plan đã giao bước grep, không khẳng định đường dẫn)
- Tier: Full (9 phase) — rút gọn theo các khẳng định rủi ro nhất
- Đã khớp: `KnowledgeEvidence.forQuestion`; `LessonProgress.passBlock` (`SubmitLessonExerciseUseCase` L236); `HumanReviewUseCase.cancel` chỉ cho review trễ; `Block.isExercise()` loại essay (`LearningContentClient` L299-305); essay trong bài kiểm tra chặng có hạ tầng (`GateEssayJobStore`, assessment-service); template prompt `/essay-prompt-template-<v>.txt` (`EssayGrader` L601); 9 file tạo evidence; `findFirstGradedEssays` lọc theo task; `KnowledgeJudgmentRule` kiểm trích dẫn (L47-55); MP-1 đang bật (`config-repo/learning-service.yaml` L242); số migration lớn nhất V159 / V75 / V38; `docs/contracts/human-review-completed-v1.md`, `lesson-writing-v1.md` tồn tại.
- Đã sửa trong plan:
  1. Phase 1: `LearningContentClient.Question`/`Item` **không có `questionId`** (L309, L400) → thêm vào contract Content.
  2. Phase 2: câu essay của bài kiểm tra **phân biệt được** qua bảng chấm essay assessment của Learning (`JdbcAssessmentEssayLookup`) → lọc và dọn được cả `assessment`.

#### Câu hỏi & quyết định
1. Khoá "đề" cho luật lần đầu? → **Thêm `questionId`** từ Content; dòng cũ dùng `COALESCE(question_id, question_version_id)`. (phase 1)
2. Ôn bẫy lỗi dạng "sửa lỗi" động? → **Cắt vòng này.** (plan: Phạm vi đã cắt; phase 6 đã ghi)
3. Phase 6 trong thí điểm? → **Giữ, spike trước.**
4. "Lần đầu" khi hai bài chồng nhau? → **Bài chấm xong trước.** (phase 1 đã ghi)
5. Chia PR? → **4 PR backend nhỏ + 1 PR frontend**, vào `dev`.
6. Duyệt nội dung 6.0? → **Viết thẳng vào migration**, người dùng duyệt trên app local. (phase 7)

#### Whole-Plan Consistency Sweep
- Đọc lại `plan.md` + 9 phase sau khi cập nhật. Tìm từ cũ: "khoá theo `question_version_id`" (chỉ còn là fallback cho dòng cũ — khớp), "không xoá bằng migration" ở phase 2 (đã thay), "duyệt trong report" ở phase 7 (đã thay ở bước, success criteria, risk), "Câu hỏi mở" (đã đóng), phụ thuộc phase 5/6/8 giữa bảng và frontmatter (khớp: 5→3,4; 6→3,4,7; 8→3,4 mềm 5,6).
- Không còn mâu thuẫn chưa xử lý.
