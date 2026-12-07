# Phase 6 frontend implementation report: Writing reviews as short writing

Scope: frontend only (`frontend/src/features/learning-path`, `frontend/src/types/learningPath.ts`). Nothing run: no
npm/typecheck/eslint/vitest in this session; every edited file was re-read by hand. The controller must run them. No commit.

## Flow

`ReviewPage` -> `ReviewView` now computes `writing = PENDING && triggerKind === WRITING_CRITERION && state ACTIVE`. For such a review the
generic theory gate, auto theory-check and question set are replaced by `WritingReviewFlow`. Reading/Listening reviews (and a finished or
diagnosing Writing review) keep the old path unchanged.

1. **Reminder** (`stage THEORY`): `WritingReviewReminder` shows the learner's own failed sentence (`writing.failedSentence`: excerpt, reason, fix; omitted when absent), the lesson theory (`theory`), and a button "Đã nhớ, viết bài mới" which calls the existing `submitTheoryCheck` with `answers: []` (reuses `ReviewView.confirmTheory`, then reload). Nothing opens by itself.
2. **Prompt** (`stage PRACTICE`, `set` + `writing.attempt`): `ReviewShortWriting` shows the prompt, images, word range, checklist, model answer (collapsed), guide (collapsed), editor with word count, cost note. Submit opens `LessonGradeDialog` (AI only, no teacher button; cost 3 points / Premium free from `useLessonGrading`) then `learningApi.submitPracticeEssay(attemptId, questionVersionId, ...)` (same request id kept while the text is unchanged). Result shown with `ShortWritingChecklistResult`.
3. **Decide**: separate button "Chốt kết quả bài ôn" calls `learningApi.submitReview(reviewId, {requestId, setId, answers: []})` (one request id per prompt, replay-safe). Chosen over auto-submit because the backend decides on the FIRST graded essay and a practice essay is refused once the set closes, so the window between first grade and decision is exactly where "rewrite to practise" (costs points, `countsForMastery` false, does not close the review) is possible. A graded essay from an earlier visit is read back (`getWritingSubmission`) and goes straight to the decide button.
4. **Outcome** (`writingReviewOutcome`): DONE -> "Đạt, bài ôn đã hoàn thành" + Học tiếp; PENDING stays blocking -> "Chưa đạt, hãy thử một đề mới" + button that re-reads the review (reminder with the new failed sentence); blocking -> `blocking:false` -> "Bài ôn chuyển sang tự chọn" (reason: 2 failed prompts vs no prompt left from `failedSets`) + Học tiếp / Mở giỏ ôn; SKIPPED -> "Đã bỏ qua bài ôn". `resolvePendingReview` is called when the review stops blocking.
5. Errors: essay (INSUFFICIENT_POINTS, GRADING_UNAVAILABLE, DAILY_LIMIT_REACHED, REVIEW_SET_CLOSED) and decision (REVIEW_SET_CLOSED and THEORY_REQUIRED -> message + page reload; ESSAY_NOT_GRADED -> "chưa được chấm xong") are mapped to Vietnamese copy in `lib/writingReview.ts`.

## Files

New (all under `frontend/src/features/learning-path/`):
- `lib/writingReview.ts` (+ `lib/writingReview.test.ts`): `isWritingReview`, `shortPromptOf`, `writingReviewOutcome`, error messages.
- `components/WritingReviewFlow.tsx` (+ `.test.tsx`): reminder/prompt switch, decision, outcome panel.
- `components/WritingReviewReminder.tsx`, `components/ReviewShortWriting.tsx`, `review-writing.css`.
- `api/writingReviewAdapter.test.ts`, `pages/ReviewPage.writing.test.tsx`.

Modified:
- `types/learningPath.ts`: `ReviewDetail.writing`, `ReviewWriting`, `FailedSentence`, `ReviewSubmissionResult.setPassed?`, `PracticeEssay.short/format/maxWords/checklist` (optional).
- `api/learningAdapters.ts`: DTOs + `mapReviewWriting`; `mapPracticeEssay` keeps `format/maxWords/checklist` and `short: true` only for `task = SHORT` (other essays map exactly as before); `mapReviewSubmission` keeps `setPassed`.
- `pages/ReviewPage.tsx`: writing branch, "đề" wording, step labels.
- `lib/reviewReason.ts`: required Writing review reason no longer says only the examiner promotes it (existing test still matches).

## Not verified / notes

- No typecheck, eslint or vitest run. Highest-risk spots: Dialog (radix) and `LessonGradeDialog` button names in the new tests, the `useLessonGrading` / `LessonSummary` module mocks, `mapEssayGrade(saved.data)` typing (copied from `PracticeEssays`).
- Rewrite after the first grade posts a second essay to `POST /practice-attempts/{id}/essays/{qv}/submissions` with a new `requestId` (the revisions endpoint refuses practice essays, `NOT_REVISABLE`). The backend contract says a second essay on the same attempt is graded and practice only, but this was not exercised against a running backend.
- A SHORT essay inside an ordinary practice set still renders in `PracticeEssays` as before (task null -> Task 1 sections); only the review flow uses the short fields.
- `ApiErrorCode` unchanged: `ESSAY_NOT_GRADED` still maps to `VALIDATION_FAILED`, `THEORY_REQUIRED` to `REVIEW_REQUIRED`; `INVALID_ANSWERS`/`REQUEST_CONFLICT` fall to the generic server message (the UI always sends `answers: []`).
- The review header still says "Ôn kiến thức" as the point title (the API gives no point name); unchanged behaviour.
- Mock learning API (`VITE_USE_MOCK_LEARNING`) has no Writing review data; not extended.
