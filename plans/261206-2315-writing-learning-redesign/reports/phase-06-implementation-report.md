# Phase 6 implementation report: Writing reviews as short writing

Scope: backend learning-service only (plus docs/contracts and AGENTS.md). Nothing compiled or run: the shell and Maven
were not usable in this session, so every edit was re-read by hand. The controller must compile and run the tests.
No migration (learning's next free version stays V79). No commit.

## Spike result

The plan is feasible without a migration and without cutting scope.

| Question | Answer |
|---|---|
| Does review -> practice attempt work with a 1-question SHORT practice set? | Yes. A review set is assigned like any other (`review_sets` row, package/version of the SHORT set). A FREE-origin `PracticeAttempt` is opened on the same package (`PracticeAttempt.startFree`), which the existing `PracticeAttemptViewAssembler` already shows with `format`, `maxWords` and checklist. The learner writes through the existing `POST /practice-attempts/{id}/essays/{questionVersionId}/submissions`. The attempt is never submitted as a set (`FreePracticeSubmission` refuses essay sets anyway); the review decides itself. |
| Can the THEORY stage be the first step for Writing? | Yes. `ReviewItem.startWithReminder()` puts a fresh Writing review (blocking or optional) at THEORY (`WRONG_IN_LESSON`). The learner leaves it with the existing `theory-check` (empty answers are accepted; quick check is optional). |
| What must change in the content search? | Learning sends `minQuestions=1` (already accepted by Content) plus a new additive `shortWritingOnly=true` on `/practice-sets/search` and `/practice-sets/availability`. Content ignores unknown JSON properties, so nothing breaks, but Content cannot yet tell a SHORT prompt from an MCQ set. See "Content change needed". |
| Two blockers found | (1) `lesson_writing_submissions` with source PRACTICE_ITEM needs a non-null `lesson_id`, while a FREE attempt has no lesson: the essay of a review attempt is filed under the review's `lesson_id` (`ReviewItemRepository.lessonOfOpenWritingSet`). (2) The examiner route refuses FREE attempts, so review essays are AI-only. |

## Design

Routing: `GetReviewUseCase` / `SubmitReviewUseCase` delegate to `GetWritingReviewUseCase` / `SubmitWritingReviewUseCase` when
`ReviewItem.isWritingReview()` (`trigger_kind = WRITING_CRITERION`). The MCQ flow is untouched.

1. **Open (GET).** Fresh review with something to remind (lesson theory of the point, or the learner's own failed sentence):
   `startWithReminder()`, response `stage=THEORY`, `writing.failedSentence` (no `set`, empty `quickCheck`). Otherwise straight to the prompt.
   After the reminder (`theory-check`) the next GET assigns one unseen prompt (`WritingReviewSets.nextPrompt`, Content read
   outside any transaction/lock), opens the FREE attempt and returns `set {reviewSetId, packageId, packageVersionId, questions: []}`
   plus `writing.attempt` (the attempt view). Repeated GETs return the same set and attempt. A stale open set (version gone) is discarded.
2. **Reminder sentence.** `WritingFailureQuote` quotes the learner's own words from the grade: FAIL checklist item, FAIL
   question-point judgment, FAIL criterion sub-judgment, then a non-suggestion correction on the point. Source essay: the one that failed the
   newest answered prompt, else the essay that raised the review. Bands-only grades quote nothing (field omitted).
3. **Decide (POST submissions, `answers: []`).** `SubmitWritingReviewUseCase` takes the FIRST graded essay of the attempt for the
   prompt (`firstGradedForPractice`); revisions never change the outcome. Pass -> DONE. Fail -> back to THEORY (`SECOND_FAIL`),
   next GET shows the newest failed sentence. Second failed prompt: blocking review -> optional (`release()`, `REPEATED_FAIL`);
   optional review -> SKIPPED. No unseen prompt left: blocking -> optional, optional -> SKIPPED.
   Errors: `THEORY_REQUIRED`, `REVIEW_SET_CLOSED`, `INVALID_ANSWERS` (422, non-empty answers), `ESSAY_NOT_GRADED`, `REQUEST_CONFLICT`; replay returns the stored result.
4. **Evidence.** First graded essay counts once per prompt through `WritingMasteryCounting.claim` (source PRACTICE); evidence source
   `PRACTICE_SET` (reference `LessonEvidenceReference.forPracticeSet(requestId, questionVersion, point)`), question event source
   `REVIEW_SET`, no XP. A prompt already counted by another essay decides the review but writes no evidence.
5. **Creation and promotion.** Writing availability now uses `shortWritingAvailability` (no min-3). `FailedWritingCriterion.band`
   is nullable and `WritingEvidenceRule` adds a `judgedFail` entry for a question point the grade judged FAIL (sorted before banded
   criteria), so SHORT-checklist and judgment failures create reviews. `WritingCriterionReviews.promoteRepeated` (called from
   `CriterionReviewCompletion` under the learner lock, before creating) makes a waiting optional review blocking when another
   counted AI essay finds the point weak again (examiner path already did this).
6. **Writing MCQ mistakes** create no ordinary reviews and error-trap reviews stay: already handled by `WritingObjectiveFilter` (not changed here).

## Files changed (all under `services/learning-service/src/main/java/com/ieltspath/learning/` unless noted)

New: `application/review/usecase/GetWritingReviewUseCase.java`, `application/review/usecase/SubmitWritingReviewUseCase.java`,
`application/review/service/WritingReviewSets.java`, `domain/writing/service/WritingFailureQuote.java`.

Modified: `domain/review/aggregate/ReviewItem.java` (isWritingReview, startWithReminder, recordWritingResult, writingPoolExhausted, limit constant);
`domain/writing/vo/FailedWritingCriterion.java` (nullable band, judgedFail); `domain/writing/service/WritingCriterionReviewRule.java` (null-band ordering);
`domain/mastery/service/WritingEvidenceRule.java`; `domain/review/repository/ReviewItemRepository.java` + `infrastructure/persistence/JdbcReviewItemRepository.java`
(sourceSubmissionOf, lessonOfOpenWritingSet); `domain/writing/repository/WritingSubmissionRepository.java` + `infrastructure/persistence/JdbcWritingSubmissionRepository.java`
(firstGradedForPractice, latestFailedForReview); `application/shared/port/PracticeContent.java` (shortWritingAvailability, searchShortWritingSets defaults);
`infrastructure/client/RestLearningContentClient.java`; `application/review/result/ReviewResult.java` (+`writing`, `WritingReview`, `FailedSentence`; 19-arg constructor kept);
`api/review/dto/response/ReviewResponse.java`; `application/review/usecase/GetReviewUseCase.java`, `SubmitReviewUseCase.java` (extra last constructor arg);
`application/writing/usecase/SubmitPracticeEssayUseCase.java` (extra last constructor arg `ReviewItemRepository`; a FREE attempt takes an essay only for an open Writing review set);
`application/writing/service/WritingCriterionReviews.java` (writingAvailabilityOf, promoteRepeated); `application/review/service/CriterionReviewCompletion.java`;
`application/writing/usecase/ApplyHumanReviewResultUseCase.java` (writingAvailabilityOf).

Docs: `docs/contracts/lesson-learning-v1.md` (new subsection "Writing criterion reviews are short writing"), `docs/contracts/learning-content-internal-v1.md`
(`shortWritingOnly`), `docs/contracts/lesson-writing-v1.md`, `docs/contracts/human-review-completed-v1.md`, `AGENTS.md` (Writing reviews paragraph).

Tests, existing updated: `WritingCriterionReviewsTest`, `SubmitPracticeAttemptUseCaseTest`, `HumanReviewIntegrationTest`, `PracticeEssayToExaminerIntegrationTest`,
`LessonWritingIntegrationTest`, `PracticeEssayIntegrationTest` (Writing criterion availability now stubbed on `shortWritingAvailability`);
constructor fixtures in `GetReviewUseCaseTest`, `SubmitReviewUseCaseTest`, `SubmitPracticeEssayExaminerGuardTest`; `WritingEvidenceRuleTest`,
`WritingCriterionReviewRuleTest`, `ReviewItemTest`, `JdbcReviewItemRepositoryIntegrationTest`, `RestLearningContentClientTest` (new cases).

Tests, new: `GetWritingReviewUseCaseTest`, `SubmitWritingReviewUseCaseTest`, `WritingReviewSetsTest`, `WritingFailureQuoteTest`,
`SubmitPracticeEssayReviewAttemptTest`, `WritingReviewEssayLookupIntegrationTest` (Testcontainers).

## Migration

None. Learning's next free version remains V79. The frozen ArchUnit cycle store was not edited; no new cross-module edge was
introduced beyond ones that already exist (review -> writing/practice/mastery, writing -> review repository).

## Content change needed (content-service, not edited here)

`POST /internal/learning-content/practice-sets/search` and `POST .../practice-sets/availability` must accept an optional boolean
`shortWritingOnly` (default false). When true, return/count only PUBLISHED, free-standing (`lesson_id/topic_id/course_id` NULL)
`PRACTICE_SET` packages that have exactly one question, that question being an `ESSAY` whose `answer_spec.task = 'SHORT'`, mapped
to the requested KP, with the same exclusions and ordering as today. `minQuestions=1` is already accepted. Until this ships,
availability counts can include MCQ sets, so a review may be raised for a point with no SHORT prompt; opening it then finds none
and treats the pool as exhausted (blocking -> optional, optional -> skipped). The 27 `PS-WR-*` sets from the content seed are the
intended pool.

## Deviations and known limits

- Sample answer comes with `writing.attempt` (attempt view), not with the reminder.
- No in-review revision decision: the first graded essay decides; later revisions are practice only.
- Review essays are AI-only (examiner route refuses FREE attempts) and give no XP.
- (Resolved, see the addendum below.) An accepted AI-result report on a review essay did not retract its evidence.
- A review started from the review basket for a Writing point with no existing review still gets the multiple-choice flow (basket/availability untouched).
- `DiagnosticFlow` probe reviews for Writing points were not changed.
- Optional Writing review that fails two prompts becomes SKIPPED (spec: 2 failed prompts => optional; an optional review has nothing lower to fall to).
- Judged-FAIL question points now also create reviews for ordinary lesson/practice essays with `kpj3` judgments (previously only criteria bands did); this follows the spec's review sources.

## Unverified

- Nothing compiled, no test run. Highest-risk spots for the first compile: the new test fixtures (Mockito stubs on `LearningContentClient` default methods, `WritingGrade`/`PracticeAttemptView` constructors), `GetWritingReviewUseCaseTest` transaction stub, and `WritingReviewEssayLookupIntegrationTest` (assumes `practice_attempts` accepts a FREE attempt insert through `PracticeAttemptRepository.insert`, and GRADED rows can be written through the three-step save).
- Existing integration tests that stub Writing availability were switched to `shortWritingAvailability`; any other test that creates Writing criterion reviews through a Mockito `PracticeContent` and still stubs `practiceSetAvailability` would now get no review.
- ArchUnit run and the layering rule on `WritingReviewSets` (application service reading domain repositories) were checked by reading only.

## Addendum: review essays and the AI-result report

Finding: review-essay evidence was keyed by the review-submit request id, but the review's FREE attempt is never submitted as a set (`attempt.requestId()` is null). An accepted `SCORE` report released the prompt but could not find the rows, so wrong evidence stayed, mastery was not rebuilt and the next essay on the prompt counted again; a Mentor request could also stack human evidence on the AI rows.

Fix (learning-service only):
- `SubmitWritingReviewUseCase`: evidence rows (`practice_set`) are keyed `LessonEvidenceReference.forWriting(essay.id(), point)`, the scheme the lesson-essay path and `ApplyHumanReviewResultUseCase.aiReferences` already use.
- `AiResultEvidenceDrop`: an essay whose attempt is FREE (only possible for a Writing review's open set) is resolved by the same essay-keyed references, source `PRACTICE_SET`; shared helper `removeKeyedByEssay` with the lesson-essay branch. The prompt claim is still released, and `ResolveAiResultReportUseCase` rebuilds profiles for the returned points.
- `HumanReviewUseCase.request`: refuses the essay of a FREE attempt with `409 REVIEW_ESSAY_AI_ONLY` (Vietnamese message) before any credit call or review creation (new last constructor arg `PracticeAttemptRepository`; only `HumanReviewShortWritingTest` builds it directly).
- Docs: `lesson-writing-v1.md`, `human-review-v1.md`, `ai-result-report-v1.md`, `AGENTS.md`.

Tests added or changed:
- `AiResultEvidenceDropTest`: review essay takes back exactly the essay-keyed `PRACTICE_SET` rows and returns their points; report releases the claim so the next essay claims the prompt and a further one does not (counts once).
- `HumanReviewShortWritingTest`: refused Mentor request, no `consumeCredit`, no `createReview`.
- `SubmitWritingReviewUseCaseTest`: evidence row source and reference pinned to the essay key.

Limit: not compiled and not run (no usable shell). Evidence recorded before this change, if any, stays keyed by the old request id and is not retracted; the Writing review flow is new in this phase, so none is expected in real data.
