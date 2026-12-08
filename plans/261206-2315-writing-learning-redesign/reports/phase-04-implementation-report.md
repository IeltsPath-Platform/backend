# Phase 4 implementation report: lesson completion with writing blocks

Status: code and tests written, NOT compiled and NOT run (no shell was available). Everything below was checked by reading signatures, constructors and fixtures. Expect a first round of compile or fixture fixes from the controller's run.

## Decisions

- **"Done" rule lives in SQL**: `WritingSubmissionRepository.doneBlocks(userId, blockIds)` = lesson-block essay that is `GRADED`, or `AWAITING_EXAMINER` with a `human_review_requests` row that is not closed. One query, used by every path.
- **Closed requests**: `human_review_requests` keeps its row after a cancel (the credit goes back, a repeat answers `REVIEW_CANCELLED`), so a new column marks it closed. Migration `V78__human_review_request_closed.sql` (`closed_at`). Learning cannot ask Assessment for the review state without HTTP, so the local mark is the source of truth for "done".
- **One service, `LessonCompletion`** (`application/curriculum/service`): `read` / `readToRecord` / `readToHeal` (Content reads, no transaction), `recordWriting`, `heal`, `onCompleted`, `requirementsMet`, `writingDone`, `revokeWriting` (DB only). Used by exercise submit, essay finish (incl. Premium job path via `settle`), examiner request, `GET lesson` self-heal, `/complete`, revocation.
- **A done writing block is recorded with `LessonProgress.passBlock`**. A lesson already completed is never touched by a writing block (`recordWriting`/`heal` return early), so "completed before stays completed" holds: revocation only acts on a block that is recorded as passed, which legacy lessons never have.
- **Content outside transactions**:
  - essay AI: `SubmitLessonEssayUseCase.seeded()` now also puts `LessonCompletion.readToRecord(...)` into `RemoteReads` (key `lessonCompletion`); `finish` reads it with `reads.get`. Runs on the job path too.
  - examiner: `readToRecord` before the second transaction.
  - revocation: needs no Content at all (block id and lesson id come from the stored essay; the block is required by definition, so removing it un-completes).
  - GET lesson: `readToHeal` (only the Practice sets; lesson and summaries are already in hand), only when something is missing.
  - If Content does not answer for `readToRecord` / `readToHeal`, the grade / review request is kept, a warning is logged, and the next `GET lesson` heals. This avoids failing a request after its side effect.
- **Examiner direct submission**: new `ExaminerEssaySubmission` (`application/writing/service`) = lookup by requestId + `sameEssay` check, store in one transaction (via an `Intake` that does the pre-transaction reads and returns the storing step), `HumanReviewUseCase.request` with no transaction, then an optional after-review hook. `SubmitPracticeEssayToExaminerUseCase` and `SubmitFreeWritingToExaminerUseCase` now delegate to it (same order of checks and errors). New `SubmitLessonEssayToExaminerUseCase`; its hook marks the block done in a second transaction under the learner lock (idempotent on resend). SHORT is refused with `EXAMINER_NOT_AVAILABLE_FOR_SHORT` before anything is stored.
- **Revocation**: `RevokeExaminerReviewUseCase(userId, submissionId)`: lock, close the request, if the essay is a lesson block essay then `LessonCompletion.revokeWriting` (block un-passed only when no other `GRADED`/open-request essay keeps it; lesson un-completed if it was completed; a topic without a topic test that was passed only through lessons loses its pass). Called from `HumanReviewUseCase.cancel` (after cancel + refund) and from the new expiry listener.
- **Persistence for revocation**: `save` methods never clear a completion or a topic pass (`COALESCE`), so added `LessonProgressRepository.revoke` and `LearnerCurriculumRepository.revokePass` (explicit writes), plus aggregate methods `LessonProgress.unpassBlock/uncomplete`, `TopicProgress.revokePass`, `LearnerCurriculum.revokePass`. Course-level progress is not revoked.
- **`/complete`**: 409 `LESSON_HAS_WRITING` (Vietnamese message) while any writing block is not done; still 409 `LESSON_HAS_EXERCISES` first. A lesson of only writing blocks completes when its writing is done, no `/complete` needed.

## Did I add an Assessment event? Partly: reused the existing one, added a queue

`ExpireUngradedReviewsUseCase` already writes `GradingExpiryV1` (`assessment.grading-expiry.v1`, `submissionId` = Learning's essay id, `skill` WRITING/SPEAKING) to the outbox in the same transaction as the close; Notification and Access consume it, Learning did not. No new event or payload. Added only:
- `common-events/.../GradingExpiryLearningTopology` (queue `learning.grading-expiry.v1`, retry, DLQ, DLX), declared by Assessment (`AssessmentMessagingConfiguration`) and by Learning (`GradingExpiryMessagingConfig`), like the other cross-service queues.
- Learning `GradingExpiryListener` (`MessageRetry`, dead-letter on contract breach, acks non-WRITING, idempotent) and the DLQ replay route in `DeadLetterReplayConfig`.
- Docs: `grading-expiry-v1.md` (Learning consumer, queue table), `human-review-v1.md`, `lesson-writing-v1.md` (completion rule, new endpoint, `/complete` 409, revocation, errors), `AGENTS.md` (three expiry queues, completion rule).

## Files

Created (main): `V78__human_review_request_closed.sql`, `LessonCompletion`, `ExaminerEssaySubmission`, `RevokeExaminerReviewUseCase`, `SubmitLessonEssayToExaminerUseCase`, `SubmitLessonEssayToExaminerRequest`, `GradingExpiryListener`, `GradingExpiryMessagingConfig`, `GradingExpiryLearningTopology` (common-events).

Modified (main, learning): `LessonProgress`, `TopicProgress`, `LearnerCurriculum`, `LessonProgressRepository` + Jdbc, `LearnerCurriculumRepository` + Jdbc, `WritingSubmissionRepository` + Jdbc (`doneBlocks`), `HumanReviewRequestRepository` + Jdbc (`close`), `WritingSubmission` (`startLessonForExaminer`), `TopicCompletion` (`onLessonRevoked`), `SubmitLessonExerciseUseCase`, `CompleteLessonUseCase`, `GetLessonUseCase`, `SubmitLessonEssayUseCase` (constructor + `seeded` + `finish`), `HumanReviewUseCase` (constructor + `cancel`), `SubmitPracticeEssayToExaminerUseCase`, `SubmitFreeWritingToExaminerUseCase`, `WritingController`, `DeadLetterReplayConfig`. Assessment: `AssessmentMessagingConfiguration` (one bean). Constructor changes (only Spring builds them in production): `SubmitLessonExerciseUseCase` (TopicCompletion -> LessonCompletion), `CompleteLessonUseCase`, `GetLessonUseCase`, `SubmitLessonEssayUseCase`, `HumanReviewUseCase`, the two examiner use cases.

Tests: new `LessonWritingCompletionIntegrationTest` (Testcontainers), `LessonProgressRevocationTest`, `GradingExpiryListenerTest`, three cases in `WritingWebMvcTest`. Updated for the new rule / constructors: `SubmitLessonExerciseWritingEvidenceTest`, `PremiumPracticeSubmissionUseCaseTest`, `HumanReviewShortWritingTest`, `WritingWebMvcTest` (extra `@MockitoBean`), `LessonWritingIntegrationTest` (essay block no longer ignored), `ReviewAndTestAssignmentIntegrationTest` and `MultiSkillLessonIntegrationTest` (lessons with an essay block now need it done; truncate lists gained the writing tables).

## Test coverage (all in the new IT unless noted)

Writing lesson not complete until essay graded, next lesson `LESSON_LOCKED`, graded-but-failed counts, FAILED / PAYMENT_PENDING do not and paying completes, last missing piece may be exercise or essay, Premium job settle completes without a read, writing-only lesson + `/complete` 409 `LESSON_HAS_WRITING`, Reading lesson unchanged, examiner: no credit / Assessment refusal -> not done, request stored -> done, resend idempotent (one `createReview`), other learner's requestId -> `REQUEST_CONFLICT`, SHORT refused, cancel revokes (and writing again restores), cancel keeps block when another graded essay exists, expiry event revokes (idempotent; Speaking ignored; other learner's essay ignored; kept when another graded essay), topic pass revoked, GET self-heal (done and not-done cases), legacy completed lesson stays completed. Content-in-transaction: the `getLesson`, `getTopicLessons`, `lessonPracticeSets` stubs of this IT throw `AssertionError` if called while a transaction is active, for every test in the class.

## Could not verify

- Compilation of everything, and every test above. Likely trouble spots: generics/overloads in `LessonWritingCompletionIntegrationTest` fixtures, `Lesson`/`LessonSummary` constructors used with the 8-arg forms (copied from existing tests), Mockito `reset(client)` sequences.
- The "Content call in a transaction" guard is on for all tests of that class; if an unrelated existing path calls `getLesson`/`getTopicLessons`/`lessonPracticeSets` inside a transaction it will show up as an `AssertionError` there (that would be a real finding, not a test bug).
- `ArchitectureTest` frozen cycle store: new edges used are `writing -> curriculum` and `curriculum -> practice`, both already present; no new `curriculum -> writing` edge.
- Assessment/common-events modules were not compiled either (one bean, one topology class).
- Real RabbitMQ topology (queue declared by two services with identical arguments) not exercised.

## Known limits / notes

- A learner whose lesson was un-completed by revocation is locked out of later lessons until they write again (accepted in the plan); the frontend phase must say so.
- Course-level progress (`course_progress`) is not revoked; only the topic pass is.
- `requireNoOtherGrade` of the practice examiner path still treats a closed (cancelled) request as pending, as before; not changed.
- `HumanReviewUseCase.cancel` now fails the call when the revocation step fails (after Assessment and Access already acted); both earlier steps are idempotent so a retry is safe.

## Unresolved questions

- Should a cancelled practice/free review stop blocking a new essay on the same prompt (it still answers `EXAMINER_REVIEW_PENDING` as before)? Not part of this phase.
