# Phase 5 frontend implementation report: examiner checklist review for SHORT writing

Status: code and tests written, **nothing compiled or run** (no shell in this session). Every edited file re-read for imports and types. Backend untouched, nothing committed.

## Examiner side (`src/features/examiner/grading`)

- `types.ts`: `checklistItemSchema`, `gradingEssaySchema.checklist` (`{code, criterion}[]`, nullish), `judgmentSchema` (PASS | FAIL), `shortCompletionSchema` (checklist min 1, errorCodes, optional trimmed feedback, annotations), `draftPayloadSchema.checklist`.
- `api/examinerGradingApi.ts`: `completeShortGrading` (POST `/human-review` with the short body, no band/criteria).
- `lib/shortChecklist.ts` (new): `Judgments`, `emptyJudgments`, `judgedCount`, `allJudged`, `restoreJudgments`, `restoreShortDraft`, `shortDraftPayload`, `shortCompletionBody` (client validation: every item judged; feedback key omitted when blank), Vietnamese notes.
- `components/ChecklistJudging.tsx` (new): one fieldset per item, radios "Đạt" / "Chưa đạt", progress "Đã chấm x / n mục".
- `components/ShortGradingForm.tsx` (new): checklist + optional "Nhận xét thêm" + error marking; no band/criteria; save draft; complete -> queue. Server message shown as-is on failure (`CHECKLIST_INCOMPLETE` 422 message is already Vietnamese), verdicts kept.
- `components/EssayMarkingPane.tsx`, `components/GradingActionBar.tsx` (new): extracted unchanged from `WritingGradingPage` so both forms share them.
- `pages/WritingGradingPage.tsx`: branches on `essay.task === 'SHORT'`; SHORT with no checklist shows an alert and no form; banded form unchanged apart from using the extracted components.
- `examiner-grading.css`: `.eg-judge*` styles.
- `admin/examiner-review/lib/reviewLabels.ts`: `taskLabel('SHORT')` = "Viết ngắn". `practice/writing/examinerReviewsView.ts`: `taskText('SHORT')`.

## Learner side

- `learning-path/components/LessonWritingBlock.tsx`: teacher choice now open for SHORT (only a revision stays AI-only); `ExaminerPickDialog` no longer applies the 50-word essay minimum to a short answer (its own range is already checked); "Xem bài đã gửi" stores the item wording (`storeResultContext` with new optional `checklist`) because the examiner result names items by code only.
- `LessonGradeDialog.tsx`: comments only.
- `api/apiError.ts`, `lessonWritingApi.ts`: removed `EXAMINER_NOT_AVAILABLE_FOR_SHORT` (backend no longer emits it) and its tests.
- `practice/writing/examinerApi.ts`: `humanReviewSchema.checklist` (`code`, `judgment`, optional `criterion`), study point kind `KNOWLEDGE_POINT`.
- `practice/writing/examinerChecklist.ts`, `ExaminerChecklistResult.tsx` (new): examiner verdicts rendered with the AI result's `lp-short-*` look and `JUDGMENT_VIEW`; no AI note/report button, no quotes/reason/fix.
- `practice/writing/ExaminerResult.tsx`: `Done` shows the checklist result instead of band strip/criteria when the review has a checklist; `ExaminerStudyPoints.tsx` words the knowledge-point kind; `writingText.ts`: `WritingResultContext.checklist?`.

## Tests

- New: `lib/shortChecklist.test.ts`, `practice/writing/examinerChecklist.test.ts`.
- Added to `ExaminerGradingPages.test.tsx` (7 short-writing page tests: render, gating, payload, optional comment, 422 message kept, draft save/restore, no-checklist), `ExaminerResult.test.tsx` (5), `LessonWritingBlock.test.tsx` (dialog now offers teacher for SHORT, send flow, context stored), `examinerReviewsView.test.ts`.
- Removed/replaced: the three tests asserting "short cannot go to an examiner".

## Decisions / concerns

1. The learner's `GET /writing-submissions/{id}/human-review` gives only `{code, judgment}`, no wording. Wording is kept in sessionStorage by the lesson block; a result opened from elsewhere (history, new tab, other browser) shows item codes. Cleanest fix is backend returning `criterion` in the learner checklist (frontend already reads it when present).
2. After the examiner finishes, the lesson block still shows "Chờ giám khảo" + link to the result page (block `latest.status` stays `AWAITING_EXAMINER`); the checklist result is on the result page, not inline in the block.
3. Practice-set screens (`PracticeEssays`) only handle Task 1/2, so nothing there blocked SHORT.
4. Examiner-only PASS/FAIL (no NOT_ASSESSED), per contract; feedback optional and omitted when blank.
5. `docs`/`AGENTS.md` not changed.
6. Unverified: typecheck, eslint, vitest; accessible-name queries in new tests (fieldset legend as group name).
