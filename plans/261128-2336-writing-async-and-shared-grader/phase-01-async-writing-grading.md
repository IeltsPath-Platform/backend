# Phase 1: background Writing grading in Learning

## Requirements

- `POST` free writing, practice essay, lesson essay and revision: validate, check grader availability, premium and
  balance, create the `WritingSubmission` in `GRADING` with its point cost, and answer **202** `{submissionId, status:
  "GRADING"}`. The same `requestId` returns the same submission.
- A scheduled job grades `GRADING` submissions: daily quota, `EssayGrader`, store the grade, debit points, then the
  source-specific finish (lesson evidence, block pass, criterion reviews, practice attempt, revision delta) in the same
  transaction as today.
- `GET /api/learning/writing-submissions/{id}` reports `GRADING`, `PAYMENT_PENDING`, `GRADED` or `FAILED` with its
  failure code; the web polls it.
- Nothing is charged unless a grade is stored. A learner never waits on an open HTTP request for the model.

## Code facts that shape the work

- `RestAccessClient.forwardRequestHeaders` (line 122) requires the learner's JWT. In a job there is none, so `debit`
  would fail with 401, the same fault the placement bridge had with `RestEssayPromptActivationClient`. Add the worker
  token fallback outside a request, and check that `/internal/access/points/debit` accepts it (the user id is in the
  body).
- `EssaySubmissionFlow.premiumStatus()` reads `/api/access/me/subscription` as the caller. Decide premium at submit time
  and store it with the submission (the point cost already is); the job must not ask again.
- The finish logic lives in each use case (`SubmitLessonEssayUseCase`, `SubmitPracticeEssayUseCase`,
  `SubmitFreeWritingUseCase`, `SubmitEssayRevisionUseCase`). Move each into a completer the job can call by submission
  kind; the submit use cases keep validation and creation only.
- `WritingSubmission.isStale` / `abandon` exist; the job claim replaces the "next submit clears it" recovery.

## Files

- Learning: migration (claim columns on `lesson_writing_submissions`: `claimed_at`, `grading_attempts`, `premium`),
  `WritingGradingJob` (scheduler), `WritingSubmissionRepository` claim methods, the four submit use cases, new
  completers, `EssaySubmissionFlow`, `RestAccessClient`, controllers (202), config `learning.writing.job.*`.
- Docs: `lesson-writing-v1.md`, `essay-revision-v1.md`, the free writing contract, `system-architecture.md` (scheduler table).
- Frontend: `useWritingGrading.ts` and `WritingResultPage.tsx` (navigate at once, poll while `GRADING`, reuse
  `AiWaitPanel`), `PracticeEssays.tsx` / `usePracticeEssayGradeChoice.tsx` (inline polling), history entries for
  `GRADING`; the 65 s timeout added on 2026-11-28 can go back to the default.

## Steps

1. Worker token fallback in `RestAccessClient` (+ test without a security context).
2. Migration and claim (`FOR UPDATE SKIP LOCKED`, lease, at most 2 attempts).
3. Extract the completers; keep today's tests green before changing the controllers.
4. Job: quota, grade, store, debit, complete; failures as today (`QUOTA_RELEASE_CODES`).
5. Controllers answer 202; contracts.
6. Web polling and states; history.

## Tests

- Unit: job paths (graded, invalid grade, LLM down, quota, insufficient points at debit, lease expiry, replay).
- Integration (Testcontainers): claim by two workers, one grade; restart mid-grade.
- Web: free writing and practice essay flows with a `GRADING` then `GRADED` response; leaving and coming back.

## Risks

- Many screens and tests assume the submit returns the grade: keep the change behind one release, update all callers.
- Evidence and reviews now happen seconds later: the lesson page must refresh its gates after the grade arrives.
