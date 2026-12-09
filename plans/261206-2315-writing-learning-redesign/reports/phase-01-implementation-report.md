# Phase 1 implementation report: writing first-attempt counting rule

Branch: `feat/writing-first-attempt-mastery` (not committed, not pushed).

## Verification status (read first)

The Bash tool failed on every call in this session ("set-up takes up nearly all the shell accepts") and no PowerShell tool was
available to the agent. **No command was run: nothing was compiled, no test was run, no red/green cycle was observed.**
Everything below was written and reviewed by reading code only. The controller must run, from the backend folder:

1. `mvn -q -pl services/content-service -am test` (at least `LearningContentQuestionIdIntegrationTest`, `InternalLearningContentControllerTest`)
2. `mvn -q -pl services/learning-service -am test` (full), including `ArchitectureTest`.

Most likely places for a compile or runtime slip (could not be checked): the new/edited test fixtures that call the widened
`LearningContentClient.Question`/`Item` and `EssayPrompt` constructors, the Mockito captors in
`ApplyAssessmentEssayCountingTest`, and the Testcontainers tests (`SubmitLessonEssayCountingTest`,
`JdbcWritingCountedPromptsTest`, `LearningContentQuestionIdIntegrationTest`).

## What changed

Rule: only the first successfully graded essay of a learner on a prompt writes evidence; later essays are graded and
commented only. State lives in `writing_counted_prompts (user_id, question_id, source, submission_ref, counted_at)`, PK
`(user_id, question_id)`.

### content-service
- `LessonContentResult.Question`, `PackageVersionContentResult.Item`: new trailing `questionId` (legacy constructors kept).
- `LessonContentResponse.Question`, `PackageVersionContentResponse.Item`: expose `questionId`.
- `JdbcLearningContentReader`: selects `qv.question_id` for lesson block questions and package items.

### learning-service (main)
- `V76__writing_counted_prompts.sql`: table + `lesson_writing_submissions.question_id UUID NULL` (no backfill).
- Domain: `CountedPrompt` (+ `Source` LESSON | PRACTICE | ASSESSMENT), `WritingCountedPromptRepository` (`claim`, `find`, `release`).
- Infrastructure: `JdbcWritingCountedPromptRepository` (single-statement idempotent claim), `JdbcWritingSubmissionRepository` writes `question_id`,
  `JdbcAssessmentEssayLookup.essayQuestionVersions`, `UserDeletionJobWorker.USER_TABLES` += `writing_counted_prompts` (purge-coverage test requires it).
- Application: `WritingMasteryCounting` (`claim`, `countedOf`, `release`, `assessmentRef`), `EssayPrompts.countable` (503
  `ESSAY_PROMPT_UNIDENTIFIED`, Vietnamese message), `EssayPrompt.questionId`, `LearningContentClient.Question/Item.questionId`
  (optional when read), `AssessmentEssayLookup.essayQuestionVersions`.
- Wiring:
  - `SubmitLessonEssayUseCase`: `firstAttempt` = claim of the prompt (replaces `!blockPassed`); the order prefetch is skipped when the prompt is already held;
    evidence carries `question_version_id`; new essays refused when the prompt has no `questionId`.
  - `ApplyHumanReviewResultUseCase`: 3 branches (holder is this essay: replace AI evidence; no holder: claim, source LESSON or PRACTICE, write
    human evidence; other holder: study points/outcome only, no evidence, no review changes). Human and trap evidence carry `question_version_id`.
  - `SubmitPracticeAttemptUseCase`: AI essay and examiner-graded essay write evidence only when the set `counted` and `claim` succeeds
    (this essay holds or takes the prompt); `failedCriteria` only then.
  - `SubmitPracticeEssayUseCase`, `SubmitPracticeEssayToExaminerUseCase`: refuse an item with no `questionId` before storing.
  - `ApplyAssessmentResultUseCase`: essay items found through `AssessmentEssayLookup.essayQuestionVersions`; an item with judged evidence must win the
    claim, otherwise its evidence, `considered` and `wrong` KPs are skipped. Essay evidence carries `question_version_id`; choice items untouched.
  - `AiResultEvidenceDrop`: releases the prompt held by the dropped essay (lesson/practice by submission id, assessment by `assessmentRef`).
- `WritingSubmissionViewAssembler` keeps `blockPassed` (sample answer only). `countsForMastery` flag not added. Free writing untouched.

### docs
- `AGENTS.md` (3.8), `docs/contracts/lesson-writing-v1.md`, `docs/contracts/learning-content-internal-v1.md` updated for the rule and the new field.

### tests
New: `JdbcWritingCountedPromptsTest`, `SubmitLessonEssayCountingTest` (6 plan cases + missing questionId + released prompt), `ApplyAssessmentEssayCountingTest` (5),
`LearningContentQuestionIdIntegrationTest` (content, 3), `InMemoryCountedPrompts` (test fake).
Extended: `ApplyHumanReviewResultUseCaseTest` (+4), `SubmitPracticeAttemptUseCaseTest` (+6), `AiResultEvidenceDropTest` (+4), `PracticeEssayToExaminerIntegrationTest` (+1),
`InternalLearningContentControllerTest` (questionId assertions).
Updated for the new rule/constructors/fixtures: `LessonWritingIntegrationTest` (old "every essay until block passed" tests rewritten; revision evidence and report revision delta), `PracticeEssayIntegrationTest`,
`HumanReviewIntegrationTest`, `SubmitPracticeEssayExaminerGuardTest`, `SubmitPracticeAttemptSpeakingTest`, `ApplyPlacementResultUseCaseTest`, `UserDeletionLearningTest`,
`AiResultReportIntegrationTest`, `AiResultReportFlowIntegrationTest`, `AiResultReportAcceptanceIntegrationTest`, `AiResultReportFixtures`, `LearningContentClientTestSupport` (made public).

## Deviations and decisions

1. **Assessment essays are keyed by question version, not question id.** The `EssayGradingRequested`/`AssessmentCompleted` events carry only `questionVersionId`, and Learning
   may not call Content from a consumer. Adding `questionId` to the shared event would be a cross-service contract change outside this phase. Effect: a retaken test (same
   package version) is deduplicated; a rewritten version of a test question, or the same prompt used in a lesson and a test, counts again. The claim ref is
   `assessmentRef(attemptId, questionVersionId)`, stable across regrades and recomputable by the report-drop path. Follow-up if wanted: add optional `questionId` to the event items.
2. **An essay whose prompt has no `questionId` never counts** (claim returns false), also on the examiner path. New essays are refused instead (503). Old rows are expected to be reseeded.
3. `claim` returns true when the same ref already holds the prompt (idempotent), false when another holds it.
4. Practice essay: the claim happens when the set is submitted (AI) or when the examiner result is applied, not when the essay is graded.
5. `failedCriteria` keeps the existing `previousSubmissionId == null` condition on top of "is counted".
6. `LearningContentClientTestSupport` made public so the new test can live in the `writing.usecase` package.
7. The plan's "WritingSubmission aggregate" edit was not needed: the prompt snapshot (JSON) already carries `questionId`; the new column is written on insert only.

## Not done / open
- Nothing was executed (see top). No ArchUnit frozen store edit was made; the new code adds no new module-to-module edge (staff, assessment, practice already depend on writing).
- No SQL cleanup or backfill, as decided.
- Unresolved: whether to propagate `questionId` through the assessment events (decision 1).
