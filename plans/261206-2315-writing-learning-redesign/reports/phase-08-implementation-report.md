# Phase 8 implementation report: frontend writing lesson flow

Repo: `frontend`, branch `feat/writing-learning-redesign`. Nothing was run (no shell): typecheck, vitest and eslint are for the controller.

## Finding that changed the scope

The frontend had **no lesson essay UI at all**. `mapLessonBlocks` dropped `blockKind = ESSAY` blocks, nothing called `POST /lessons/{id}/essays/{blockId}/submissions`, and there was no client for `/writing-submissions/{id}/revisions` or `/history`. The only essay UI was the Practice workspace (`PracticeEssays`). So the lesson writing block, its API client and the revision flow were built new, reusing: `GradeMethod`-style dialogs, `ExaminerPickDialog`, `useWritingWallet`, `getGradingTerms`, `awaitWritingGrade`, `EssayResult` (now exported from `PracticeEssays.tsx`), `ReportAiResult`, `EssaySampleText`.

## Files

Created (`frontend/src/features/learning-path/`):
- `api/lessonWritingApi.ts`: `submitLessonEssay`, `reviseLessonEssay`, `submitLessonEssayToExaminer`, `getLessonEssay`, `getLessonEssayHistory` (own module, `LearningApi` interface and the mock API untouched).
- `lib/lessonWriting.ts`: pure model (state labels, word range, `canSendWriting`, `needsMasteryWarning`, `gradingCostLabel`, `masteryWarning`, judgment view, `highlightSegments`, `checklistRows`, `splitEssayParts`).
- `components/LessonWritingBlock.tsx` (editor, checklist before writing, word counter, grader dialog, examiner path, revision, restore of earlier visit, state badge), `components/LessonGradeDialog.tsx`, `components/ShortWritingChecklistResult.tsx`, `components/useLessonGrading.ts`.
- `lesson-writing.css`.
- Tests: `lib/lessonWriting.test.ts`, `lib/lessonPractice.test.ts`, `api/lessonWritingApi.test.ts`, `api/apiError.writing.test.ts`, `api/learningAdapters.checklist.test.ts`, `components/ShortWritingChecklistResult.test.tsx`, `components/LessonWritingBlock.test.tsx`, `pages/LessonPage.writing.test.tsx`.

Modified:
- `types/learningPath.ts`: `EssayBlockData` (`type: 'ESSAY'`) added to `LessonBlock`; `EssayChecklistItem`, `EssayChecklistResult`, `ShortWritingFormat`, `EssayBlockTask`; `EssayGrade` gains optional `essayText`, `checklist`, `rewrite`, `countsForMastery`.
- `api/learningAdapters.ts`: DTOs, `mapEssayBlock` (only when the block has a `question`, so the existing "essay without question is left out" test still holds), `mapChecklistResults`, `mapEssayGrade` (new fields only when present, so existing `toEqual` tests keep passing).
- `api/apiError.ts`: codes `LESSON_HAS_WRITING`, `EXAMINER_NOT_AVAILABLE_FOR_SHORT`, `REVISION_LIMIT`, `REVISION_NOT_LATEST` with Vietnamese `userMessage`. `api/httpLearningApi.ts`: `LESSON_HAS_WRITING` in its CODE_MAP (for `/complete`).
- `components/LessonExercises.tsx` (renders essay blocks in order), `components/PracticeEssays.tsx` (`export` on `EssayResult` only).
- `pages/LessonPage.tsx`: writing state ("Cần viết bài", message about what it holds back, link "Viết bài", no "Hoàn thành bài" until done), tab named "Bài viết" for writing-only lessons, 409 `LESSON_HAS_WRITING` handling, Practice tab rule. `lib/lessonPractice.ts`: `showsPracticeTab`.
- Mastery "no data": `lib/treeMeta.ts` (`hasNoWritingData`, `pointTierMeta`, `pointMasteryPercent`, `WRITING_NO_DATA_LABEL`), used in `PointDetail`, `KnowledgeTreeNodes`, `KnowledgeTreePage` (row), `ReviewBasketPage` + `guide/MasteryRing` (new optional `skill` prop). Tests added to `treeMeta.test.ts` and `KnowledgeTreePage.test.tsx`.

## Behaviour decisions

- Warning dialog: shown for **every revision** (revisions never count) and for any submission whose result has `countsForMastery === false`; a first submission goes straight to the grader dialog with no warning. This is slightly broader than "only when `countsForMastery` is false", because the result of the first (counting) essay says `true` and its revision still does not count. Text is exactly "Bài này mất {cost} điểm và không tính vào mastery — chỉ để luyện và nhận nhận xét." and "Bài này không tính vào mastery — …" for Premium. The learner confirms with "Vẫn nộp bài · {cost}".
- Cost label: `Miễn phí` when `isActivePremium(subscription)`, else `{pointCost} điểm` from `GET /free-writing/grading-terms`; unknown price shows no number. Shown on the grader dialog button and on "Sửa bài · …".
- SHORT: only AI (no teacher button); T1/T2 first submission: AI or teacher (teacher via `ExaminerPickDialog`, endpoint `POST /lessons/{lessonId}/essays/{blockId}/examiner-submissions`), revisions AI only. After sending: "Chờ giám khảo" badge, link to the existing examiner result page.
- SHORT submit is disabled outside `[minWords, maxWords]`; T1/T2 only needs non-empty text (the server holds the minimum, as the Practice essays do).
- Revision: `POST /writing-submissions/{id}/revisions` from `reviseFromSubmissionId`; remaining = 3 − (versions − 1); button hidden when `canRevise` false or none left.
- Result for SHORT: ✔/✘/"Chưa xác định" (neutral class), excerpt quoted and marked in the learner's text, reason, "Gợi ý", "Bản viết lại gợi ý", no band. T1/T2 keep the band view (`EssayResult`).
- Lesson page: writing blocks count as done when latest status is `GRADED` or `AWAITING_EXAMINER`; a writing lesson with no Practice sets no longer shows the Practice tab or the "Luyện tập bài này" action; other skills unchanged (`showsPracticeTab` is identical to the old condition for them).

## Assumptions about the API shape (not verifiable here)

- GET lesson essay block: `question{questionVersionId, stem, task, format, minWords, maxWords, passBand, checklist[{code,criterion}], images}`, `latestSubmission{id,status,overallBand,passed}` with status possibly `AWAITING_EXAMINER`, optional `sampleAnswer`.
- `GET /writing-submissions/{id}` returns `essayText` (used to restore the text after a reload) and, for SHORT, `checklist`, `rewrite`, `countsForMastery`; the POST/revision response has the same shape.
- History response uses `versions[]`, `canRevise`, `reviseFromSubmissionId` as in `essay-revision-v1.md`.
- The lesson practice-sets response carries `skill` (it already does in the existing type); the topic `skill` is the fallback.

## Not done / could not verify

- Nothing was compiled or run. Highest-risk spots: type narrowing in `LessonWritingBlock.tsx`, eslint `react-hooks` v7 rules (no setState in effects was the design goal), and Testing Library queries on Radix dialogs (`LessonWritingBlock.test.tsx`).
- "So sánh bản trước" / band-per-version chart does not exist in the frontend, so it was not extended; SHORT has no band to chart.
- Lock message on the topic lesson list ("next lesson locked because writing is not done") is not changed (the lesson summary lists no reason); the message is on the lesson page rail card instead. Revoked "done" (examiner cancelled/expired) is covered only by the generic hint in the "Cần viết bài" card.
- Phase 6 review UI (nhắc lại / ôn tập Writing) is not part of this change.
- The mock learning API (`USE_MOCK_LEARNING`) has no lesson essay support.
- `frontend/docs` not updated.

## Unresolved questions

- Should a revision of an essay that counts warn even though the server's `countsForMastery` for it is `true`? Implemented as yes.
- Does GET lesson expose `AWAITING_EXAMINER` in `latestSubmission`? Assumed yes; otherwise the "Chờ giám khảo" state on reload will not show.
