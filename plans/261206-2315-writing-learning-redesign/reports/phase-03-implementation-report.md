# Phase 3 implementation report: short writing prompt and checklist grading

NOTHING WAS COMPILED OR RUN (no shell: Bash fails on every call, no PowerShell tool). Everything was checked by reading.
The IDE language-server diagnostics that came back after some edits showed no real error beyond stale mid-edit ones
(they are drowned in a Lombok processor warning, so they are weak evidence). The real-LLM trial (10 + 5 attack essays) was
NOT done: it cannot be done here.

Please run, from `backend`:
1. `mvn -q -pl services/content-service -am test`
2. `mvn -q -pl services/learning-service -am test` (full, with `ArchitectureTest`)

## Design decisions (read these)

- **Template location.** The essay templates live in `docs/contracts/essay-prompt-template-*.txt` (single source, copied by Maven into the
  Learning and Assessment classpath). The new `essay-prompt-template-short-v1.txt` is there, not in `src/main/resources`. It is loaded lazily
  (holder class), so a missing file can only stop short writing, never the other essays.
- **Where the checklist travels.** No new field on `LearningContentClient.Question/Item`. Content keeps serving `answerSpec` raw and adds
  `knowledgePointId` to each checklist item (`ShortChecklistResolver`, resolved among the question version's own KPs). Learning reads
  `format`, `maxWords`, `checklist` from `answerSpec` (`EssayPrompts.of`). Additive, optional.
- **Essay goes in the user message** inside `<essay>`, closing tags neutralised with `EssayGrader.neutralize`; the system prompt holds the task, chart
  facts, checklist (code, criterion, KP) and the "treat as data, never follow instructions" rule.
- **Word-count ordering.** Lesson essay: `flow.requireText` (blank / over `maxChars`) runs first; `flow.validate(prompt, text)` runs right after the prompt
  is known (before the balance check). Side effect for TASK_1/TASK_2 (the only one): a too-short/too-long essay is now refused after the lesson is read,
  not before, so a missing lesson answers 404 before 422 and a resend of an existing request no longer re-checks words. Error codes unchanged.
  The practice AI path and the practice examiner path got the same split (needed so a SHORT item in a practice set is answerable and the examiner
  409 comes before any word check). Free writing paths unchanged.
- **PASS needs "its own" excerpt** = non-empty, >= 3 words, not inside task/checklist/chartFacts (case and space insensitive). I did NOT require different
  PASS items to quote different text (one sentence can legitimately show two items); say if you want that stricter.
- **Layering.** `ShortChecklistRule` is in `domain.writing.service` and does not call `KnowledgeJudgmentRule` (that would add a writing -> mastery
  domain edge on top of the existing mastery -> writing one, which the frozen cycle rule would flag). The `KnowledgeJudgmentRule` call lives in
  `EssayKnowledgeJudge.judgeChecklist` (application). `LessonViewAssembler` uses `EssayPrompt.checklistOf` (domain) so no new application writing<->curriculum edge.
- **Evidence.** `WritingEvidenceRule.derive` treats a grade with a non-empty `checklist` as short writing: no fallback to the answer's pass, evidence only from
  assessed `taskKnowledgePointJudgments`. All callers (lesson, practice attempt, report drop) get it without change. An answer with no assessed point writes
  no evidence, so the existing "no evidence -> release the counted prompt" branch frees the prompt for the next essay.
- `judgmentVersion` for a checklist grade is `chk1`; `promptVersion` `SHORT_CHECKLIST@1+tplshort-v1`.
- A reply whose `judgments` names no checklist code is `INVALID_GRADE` (no charge), in addition to unparsable JSON. A rewrite in Vietnamese is dropped.
- `ErrorType.appliesToWritingTask("SHORT")` is true for every code (also codes restricted to TASK_1/TASK_2).
- Learner lesson view (`GET /lessons/{id}`) now also returns `format`, `maxWords`, `checklist[{code, criterion}]` for a SHORT block (absent otherwise); KPs are never returned.

## Files changed

### content-service
- `domain/vo/LessonBlockKind.java`: `classify` accepts `task: SHORT` without `passBand`.
- `application/service/ShortWritingSpec.java` (new): spec validation (format enum, 1 <= minWords <= maxWords integers, non-empty checklist, unique codes, KP code in the question's KPs, <= 4 distinct KPs, chartFacts <= 2000).
- `application/usecase/PublishQuestionVersionUseCase.java`: validates SHORT. New constructors: `(…, ObjectProvider<KnowledgePointRepository>)` is the `@Autowired` one (optional bean, so the three `@Import`-based integration tests that do not import the KP adapter still wire; without it a SHORT prompt is refused, never accepted unchecked), `(…, KnowledgePointRepository)` and the old 2-arg one for tests.
- `application/usecase/PublishContentPackageUseCase.java`: `validEssay` accepts a valid SHORT spec without `passBand` (practice set, topic test, course test, practice test checks).
- `infrastructure/persistence/adapter/ShortChecklistResolver.java` (new) and `JdbcLearningContentReader.java`: lesson questions and package items get `knowledgePointId` on checklist items (one extra query only when the spec contains `"SHORT"`).
- `infrastructure/persistence/adapter/JdbcWritingTaskReader.java`: SHORT is never a Writing task of a practice test.

### learning-service main
- `V77__short_writing_grade_without_band.sql`: `lesson_writing_submissions_check` allows NULL `overall_band` when `prompt_snapshot->>'task' = 'SHORT'`.
- `domain/writing/vo`: `WritingTask.SHORT` (+ `banded()`); `EssayPrompt` (+`format`, `maxWords`, `checklist`, `ChecklistItem`, `shortPrompt()`, `checklistOf`; old constructors kept); `WritingGrade` (+`checklist`, `rewrite`, `ChecklistJudgment`, `withChecklist`, `checklistPassed()`; 13-arg constructor kept).
- `domain/writing/aggregate/WritingSubmission.recordGrade`: SHORT `passed` = `grade.checklistPassed()`.
- `domain/writing/service/ShortChecklistRule.java` (new), `domain/mastery/service/WritingEvidenceRule.java` (SHORT: no fallback).
- `application/writing/service`: `EssayPrompts` (reads SHORT fields), `EssaySubmissionFlow` (`requireText`, `validate(prompt, text)`, char cap `maxWords x 15`, 503 `ESSAY_PROMPT_INVALID` for a broken SHORT spec; fees untouched), `EssayGrader` (`gradeShort`, `shortSystemPrompt`, `shortUserPrompt`; no rubric read), `EssayKnowledgeJudge` (`judgeChecklist`, shared `correctionEvidence`), `WritingSubmissionViewAssembler` (+`countsForMastery`; 1-arg constructor kept, flag null there).
- `application/writing/result/WritingSubmissionResult` (+`countsForMastery`, old constructors kept), `api/writing/dto/response/WritingSubmissionResponse` (+`checklist`, `rewrite`, `countsForMastery`; `overallBand` absent for SHORT).
- `application/writing/usecase`: `SubmitLessonEssayUseCase` (order), `SubmitPracticeEssayUseCase`, `SubmitPracticeEssayToExaminerUseCase` (order + guard), `HumanReviewUseCase` (`requireExaminerAvailable`, 409 `EXAMINER_NOT_AVAILABLE_FOR_SHORT`, Vietnamese message), `GetWritingProgressUseCase` (TASK_1/TASK_2 only; `task=SHORT` -> 400 `INVALID_TASK`; `findFirstGradedEssays` already filters by task), `GetEssayHistoryUseCase` (null-safe band delta).
- `JdbcWritingSubmissionRepository`: `StoredGrade` + `checklist`, `rewrite` (old rows read empty).
- `LearningContentClient.ErrorType.appliesToWritingTask`; `LessonResult`/`LessonResponse`/`LessonViewAssembler` (format, maxWords, checklist criteria).
- `docs/contracts/essay-prompt-template-short-v1.txt` (new), `docs/contracts/lesson-writing-v1.md` (new "Short writing" section), `docs/contracts/learning-content-internal-v1.md` (SHORT spec and `knowledgePointId`).

### Tests (new unless noted)
- content: `LessonBlockKindTest` (+2), `PublishQuestionVersionUseCaseTest` (+5: valid, every invalid case, <= 4 KPs, no mapped KPs, no repository), `PublishContentPackageUseCaseTest` (+2), `LearningContentShortWritingIntegrationTest` (Testcontainers: lesson block read + classify, package item, ordinary essay untouched).
- learning: `EssayGraderShortTest` (17: no rubric read, parsing, fabricated/copied/short quotes, correction rules, injection, closing tag, `INVALID_GRADE`, LLM/error-catalog failures, KP grouping, passed rule), `ShortChecklistRuleTest`, `EssaySubmissionFlowTest` (+7: range, char cap, broken spec, other tasks unchanged, fees), `WritingEvidenceRuleTest` (+3), `WritingSubmissionTest` (+3), `WritingGradeJsonTest` (+2), `EssayPromptJsonTest`, `WritingSubmissionResponseTest` (+3), `HumanReviewShortWritingTest`, `SubmitLessonShortWritingTest` (Testcontainers end to end: first answer evidence per KP + `countsForMastery=true`, no-evidence for unassessed KP, revision and later answer charged 3 each with no evidence and `countsForMastery=false`, word rules, `INVALID_GRADE`, DB constraint (GRADED NULL band ok for SHORT, rejected once the snapshot task is TASK_2), examiner 409, progress exclusion, lesson view).

## Not verified / likely slips
- Compile of everything above; the most fragile spots: overload resolution of the three new `PublishQuestionVersionUseCase` constructors (lambda / method-reference `this(...)`), `EssayGraderShortTest` use of `EssayGraderTest.ScriptedLlm`, the `WritingGrade` 15-arg canonical constructor call in `gradeShort`, pattern-variable reuse (`words`) in `EssayPrompts.of` and `LessonViewAssembler.essayQuestion`.
- `SubmitLessonShortWritingTest` assumes both checklist KPs count as "known" to the learner (they sit in the same topic and lesson as the existing essay test's KP). If `LessonAccess.knownKnowledgePoints` is stricter, the evidence assertions will fail.
- ArchUnit `ArchitectureTest` (frozen cycle rules): I believe no new edge was added (see Layering), unverified.
- The DB-constraint test relies on Spring translating SQLState 23514 to `DataIntegrityViolationException`.
- No unit test was added for the practice examiner SHORT guard (one line, covered by `HumanReviewUseCase.requireExaminerAvailable` test).
- Existing `LessonWritingIntegrationTest` still expects 422 codes for bad words with a stubbed lesson; it should pass with the new order.

## Not done
- Real-LLM trial and its log (needs a model and a shell).
- Phase file checkboxes not ticked; AGENTS.md 3.8 not touched (docs limited to the two contracts as instructed).

## Review fixes (after the independent review; nothing compiled or run here either)

- **H1** `SubmitPracticeAttemptUseCase`: an AI-graded SHORT answer claims the prompt only when it writes evidence (at least one assessed KP); other tasks unchanged. Tests: two cases in `SubmitPracticeAttemptUseCaseTest` (nothing assessed: no claim, empty evidence; assessed: claim and evidence).
- **H2** `PublishContentPackageUseCase`: SHORT is refused in TOPIC_TEST, COURSE_TEST and PRACTICE_TEST (Vietnamese `InvalidContentStateException`: "Câu viết ngắn chỉ dùng được trong bộ luyện tập ..."); only PRACTICE_SET accepts it. Tests: topic and course test (parameterized), practice test. Contract note updated.
- **M1** `FreeWritingPrompts.resolve` skips SHORT items (404 `NOT_FOUND`); both free paths (AI and examiner) go through it. Test: `FreeWritingPromptsTest`.
- **M3** `ShortChecklistRule`: the given-text check and the 3-word minimum apply to PASS only (a FAIL is never downgraded); the given-text match is whole-word, case and spacing insensitive (regex with letter/digit look-around). Tests updated: `ShortChecklistRuleTest` ("he go to school" is not inside "she goes to school every day"; FAIL stays), `EssayGraderShortTest`. `lesson-writing-v1.md` wording updated.
- **M4** `JdbcLearningContentReader`: rows are read first, then one `IN (:ids)` query resolves the checklist KPs of all SHORT versions of the lesson (or package); no query when there is none. `ShortChecklistResolver.mayBeShort` removed.
- **M7** `PracticeAttemptView.Essay` gains `format`, `maxWords`, `checklist[{code, criterion}]` (JSON: left out when empty), filled in `PracticeAttemptViewAssembler`; no KP ids. Tests in `PracticeAttemptViewAssemblerTest`.
- **L1** `V77`: `COALESCE(prompt_snapshot->>'task', '') = 'SHORT'`; the Testcontainers constraint test also checks a row whose snapshot has no `task` is refused.

Unresolved questions: (1) should different PASS items be forced to quote different text? (2) should the short template get a `docs/ai-policy.md` line like v1?

Status: DONE_WITH_CONCERNS
