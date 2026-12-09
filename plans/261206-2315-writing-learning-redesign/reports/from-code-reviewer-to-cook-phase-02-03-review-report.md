# Review: objective evidence filter (Piece A) and short writing (Piece B)

Read-only review by reading source. Nothing compiled or run. Paths are relative to `backend/services/` unless stated.
`L` = learning-service main (`learning-service/src/main/java/com/ieltspath/learning/`), `C` = content-service main (`content-service/src/main/java/com/ieltspath/content/`).

## Verdict
No Critical. Two High, seven Medium, several Low. Both Highs are in Piece B and are not covered by the implementer report: a practice-set SHORT answer can permanently claim the prompt without writing evidence, and SHORT questions can be published into test packages whose grader cannot grade them.

## Piece A: evidence enumeration (verified)

Every creator of `KnowledgeEvidence` in learning main (`grep KnowledgeEvidence.of|assessment(`) and every `evidence.append(`:

| Writer | Objective? | Filtered |
|---|---|---|
| `SubmitLessonExerciseUseCase` L268-271 | yes (essay block throws 409 at L147) | yes |
| `SubmitPracticeAttemptUseCase` L322 (objective items only), L372 | mixed | objective items only; trap evidence (L330) kept |
| `FreePracticeSubmission` L152-154 | yes (essays refused L93) | yes |
| `SubmitReviewUseCase` L219-222 | yes | yes |
| `SubmitDiagnosticProbeUseCase` L229-232 | yes | yes |
| `ApplyAssessmentResultUseCase` L162-190 | non-essay items | yes |
| `SubmitLessonEssayUseCase` L259, `ApplyHumanReviewResultUseCase` L250 | essays | untouched, correct |
| `AiResultEvidenceDrop` | delete only | n/a |

No missed objective call site. Other `EvidenceSource` constants (`LESSON_SPEAKING`, `ERROR_TRAP` from spoken traps) are created in the open-answer branch of `SubmitPracticeAttemptUseCase` and are correctly unfiltered.

Other Piece A checks:
- Trap exemption: `WritingObjectiveFilter.java:41` uses `parent_kp_id != null`, the same rule as `ErrorTrapCatalog.java:26`. Consistent. See L4 for its width.
- Queries: one `findByIds` (`= ANY(?)`, `JdbcKnowledgePointCatalogRepository.java:54-61`) per submission or scope; `Scope.keep/dropsEvidenceOf/reviewable` are in-memory. No per-item query. Local DB only, no Content call, so safe in the transaction.
- Reading/Listening: lists are reconstructed in the same order with the same elements. Identical result. Cost: +1 catalog query on every objective submission, including Reading-only ones.
- `ApplyAssessmentResultUseCase`: a dropped KP is skipped in evidence (L171), `wrong` (L174 is after the `continue`), and `considered` (L184). A Writing KP therefore cannot gain a review through `wrong`, and cannot gain a mastery-0 blocking review through `considered`. A KP that also appears on an essay item stays in `considered` through the essay item (L184 `essay ||`). Correct. Regrade path: `regradedKps` still comes from `removeAssessmentEvidence` (L128) and is rebuilt (L194-196), so old rows are removed. Correct.

## High

### H1. Practice-set SHORT answer claims the prompt and never releases it when it writes no evidence
- `SubmitPracticeAttemptUseCase.java:276` (examiner branch) and `:285` call `countsForPrompt` -> `counting.claim(...)` (`:138-142`) before the evidence is known. For a SHORT grade whose KPs are all `NOT_ASSESSED`, `essayOutcome.correctByKnowledgePoint()` is empty (`WritingEvidenceRule.java:48-50`), so nothing is written (`:289-291`), but the claim stays.
- The lesson path releases in this case (`SubmitLessonEssayUseCase.java:258`); the only other releases are `AiResultEvidenceDrop.java:73,121`. There is none in the practice path. The implementer report ("all callers get it without change") is wrong for practice.
- Impact: the learner's first answer to a practice SHORT prompt that the model could not assess permanently holds the prompt. Every later, genuinely assessed answer writes no evidence (`countsForMastery=false`). This directly breaks the product rule for check (5).
- Fix: in the practice branch, claim only when `essayOutcome.correctByKnowledgePoint()` is non-empty (as `ApplyAssessmentResultUseCase.java:182` does with `!itemEvidence.isEmpty()`), or release after the loop when the item produced no evidence.

### H2. SHORT can be published into TOPIC_TEST / COURSE_TEST / PRACTICE_TEST, but the Assessment essay grader cannot grade it
- `C PublishContentPackageUseCase.java:129-138` runs `validEssay` for PRACTICE_SET, TOPIC_TEST, COURSE_TEST; `:163-167` accepts SHORT; `:144-149` and `:175-177` (`gradableQuestion` -> `validEssay`) accept SHORT in PRACTICE_TEST and COURSE_TEST. The spec only needed practice sets (phase 6).
- Tests are graded by `L infrastructure/scheduler/EssayGradingJob.java:151-152`, which builds `new EssayPrompt(...)` with the 9-argument constructor: no `format`, `maxWords`, `checklist`. `EssayGrader.java:172` then throws `INVALID_PROMPT`. Every SHORT test essay fails grading and falls to the examiner queue, which has no SHORT path (`HumanReviewUseCase` blocks SHORT; Assessment would look for rubric `SHORT`).
- Fix: restrict `validEssay`/`gradableQuestion` to accept SHORT only for PRACTICE_SET (and lessons) until the test path carries the checklist, or extend `EssayGradingRequestedV1.Item` and the job. The first is the smaller change and keeps scope.

## Medium

### M1. Free writing and its examiner path accept SHORT with generic limits
- `FreeWritingPrompts.java:34-36` resolves any `isEssay` item of a PRACTICE_TEST package, including SHORT (publishable per H2). `SubmitFreeWritingUseCase.java:52` and `SubmitFreeWritingToExaminerUseCase.java:59` use the one-argument `flow.validate(essayText)`, so SHORT range and char cap are skipped. A 400-word answer is graded against a prompt that says "20 to 80 words".
- `SubmitFreeWritingToExaminerUseCase.java:126` stores an `AWAITING_EXAMINER` row for a SHORT prompt with no `requireExaminerAvailable` guard (only the practice examiner path and `HumanReviewUseCase` have it, `SubmitPracticeEssayToExaminerUseCase.java:86`, `HumanReviewUseCase.java:81`).
- Content hides SHORT from the free-writing list (`C JdbcWritingTaskReader.java:35`) but the API accepts a hand-crafted request. Fix: reject SHORT in `FreeWritingPrompts.resolve` (422), which also covers the examiner use case. Fixing H2 removes the data source.

### M2. An omitted checklist item is a free pass
- Template `docs/contracts/essay-prompt-template-short-v1.txt:16` tells the model to use NOT_ASSESSED when an item "is missing altogether". `WritingGrade.checklistPassed` (`WritingGrade.java:127-135`) skips NOT_ASSESSED, and `ShortChecklistRule.byKnowledgePoint` (`:72-81`) gives PASS when at least one item of a KP passed and none failed.
- Result: an answer that does one of three items yields `passed=true` and PASS evidence for that KP. A KP with two items where one is omitted gets PASS. This matches the literal spec sentence, but the template makes the model route "did not do it" to the neutral outcome, so omission cannot lose. Decision needed from product: either tell the model that a missing item is FAIL with an empty excerpt (and allow empty-excerpt FAIL in `KnowledgeJudgmentRule`), or accept the weakness.

### M3. The "copied from the task" check also downgrades legitimate FAIL quotes, by raw substring
- `ShortChecklistRule.java:44-54`: for PASS and FAIL alike, a quote that is a character substring of task, checklist or chart facts becomes NOT_ASSESSED. FAIL quotes are often one to two words (`"he go"` is inside `"she goes"`), and no word boundary or minimum length applies. A real error is then silently not recorded, and the learner's KP gets no evidence.
- The copy-from-prompt defence only protects PASS. Restrict the given-text check to PASS, and require word-boundary matching.
- Related gap (Low): only containment of the whole quote is detected; one extra word or different punctuation defeats it.

### M4. Per-question nested query in the lesson and package read
- `C JdbcLearningContentReader.java:445` and `:952` call `withChecklistIds` (`:1158-1166`) inside the `ResultSet` callback of the question query. Each SHORT question issues its own `SELECT ... FROM knowledge_points WHERE id IN (...)`: a loop over rows with a query per row (AGENTS 3.7). Without an outer transaction a second pooled connection is taken while the first is open.
- Fix: collect the question KP ids first, run one `IN` query, resolve after the outer query. Non-SHORT specs correctly add no query (`mayBeShort`).

### M5. Assessment essay detection depends on Learning having a grading job
- `ApplyAssessmentResultUseCase.java:159-164,171,184` treats an item as an essay only if `essay_grading_jobs` has it (`L infrastructure/persistence/JdbcAssessmentEssayLookup.java:63-71`). Items of essays graded by an examiner only (MOCK per AGENTS section 5) or never submitted (0 score, "no job") are therefore "objective": their Writing KPs now write no evidence and join neither `wrong` nor `considered`. Before this change they did. The stated product rule is "essays/examiner evidence unchanged". The spec chose this recognition, so confirm it is intended for MOCK/examiner essays.

### M6. TASK_1/TASK_2 validation order changed; invalid essays now cost remote calls
- Codes and statuses are unchanged (`ESSAY_EMPTY`, `ESSAY_TOO_LONG`, `ESSAY_TOO_SHORT` all 422; verified `EssaySubmissionFlow.java:65-107`). But `SubmitLessonEssayUseCase.java:108-132` and `SubmitPracticeEssayUseCase.java:65-88` now run `flow.premiumLearner()` (Access HTTP), `requireGraderAvailable()`, and `content.getLesson`/`getPackageVersion` before the word-count check. A too-short essay now triggers up to two remote calls, answers 503 `GRADING_UNAVAILABLE` instead of 422 when the LLM is unconfigured, and answers 404 before 422.
- Acceptable consequence of the spec, but cheap to soften: run `validate` as soon as the prompt is known and before `premiumLearner()` only where the prompt is already available, or at least before `requireBalance`. Note in the PR as a behaviour change.

### M7. Practice attempt view hides the SHORT rules from the learner
- `L application/practice/service/PracticeAttemptViewAssembler.java:95-107` returns only `task`, `minWords`, `passBand` (null), `guide`, images and `explanation`. A SHORT item in a practice set shows no `format`, `maxWords` or checklist, yet submission enforces `maxWords` (`EssaySubmissionFlow.java:85-90`) and grades against the checklist. Not a leak, a completeness gap. Needed before SHORT sets are served. (Lesson view is complete.)

## Low

- L1. V77 constraint and NULL semantics (`V77__short_writing_grade_without_band.sql:7-8`): relaxation is limited to `prompt_snapshot->>'task' = 'SHORT'` and rejects GRADED/no-band for `TASK_1`/`TASK_2` (matches V59 otherwise). But when the snapshot has no `task` key or `"task":null`, `(overall_band IS NOT NULL OR NULL)` is NULL, a CHECK treats NULL as pass, so a GRADED null-band row with no task passes. The grader would have refused such a prompt (`EssayGrader.java:111`), so it is only a weaker backstop. Use `COALESCE(prompt_snapshot->>'task','') = 'SHORT'`.
- L2. `countsForMastery` after a release: `SubmitLessonEssayUseCase.java:258` releases the claim, then `view.assemble` (`:269`) computes `holder.isEmpty() -> true` (`WritingSubmissionViewAssembler.java:40-46`). The answer that wrote no evidence says `countsForMastery=true`. The event recorded before the release (`:237-239`) keeps `first_submission=true`, so the later real first answer is also flagged first. Fees: unchanged (`EssaySubmissionFlow.pointCost`, `charge`), verified.
- L3. Milestone XP: `SubmitPracticeAttemptUseCase.java:266` adds dropped Writing KPs to `itemKps`, and `:343` removes them from `criterionOnly`, so an essay criterion KP equal to a dropped objective KP now earns milestone XP though no item evidence exists.
- L4. Trap exemption is by `parent_kp_id` only (`WritingObjectiveFilter.java:41`), so any Writing child KP (not only ones with an `error_code`) keeps objective evidence. Same as `ErrorTrapCatalog`, so consistent with the codebase, but wider than the product wording. Also fail-open: a KP not yet in the local catalog, or with null skill, is kept (`WritingObjectiveEvidence.java:22`).
- L5. Implementer's open point stands: `DiagnosticFlow.afterAnswer` can still open diagnostic reviews for prerequisite KPs of Writing KPs.
- L6. The graded result returns `knowledgePointId` per checklist item (`api/writing/dto/response/WritingSubmissionResponse.java:30,134`). Consistent with the existing `taskKnowledgePointJudgments`. The lesson view returns only `format`, `maxWords`, `checklist{code,criterion}` (`LessonResponse.java:64-79`, `LessonViewAssembler.java:92-99`): no KP id, no `chartFacts`, no `answerSpec`. The claim "KPs never returned" is true for the lesson view only.
- L7. `EssayGrader.java:256-258`: a missing template raises `ExceptionInInitializerError` (an Error), which `EssaySubmissionFlow.grade` (`:152-167`) does not catch, leaving the submission GRADING until stale. Template is packaged correctly (`learning-service/pom.xml:187-190` and `assessment-service/pom.xml:178` copy `essay-prompt-template-*.txt` from `docs/contracts`), so only a build mistake triggers it.
- L8. `docs/ai-policy.md` not updated for the new prompt (open question 2 in the implementer report); AGENTS 3.8 not updated (planned).

## Piece B checks (answers)

1. TASK_1/TASK_2 unchanged: codes and statuses same (see M6 for ordering). `validate(prompt, text)` falls back to the old method for non-SHORT (`EssaySubmissionFlow.java:77`). Free paths still use the old one-argument validate.
2. Prompt injection: essay only in the user message inside `<essay>` with `neutralize` (`EssayGrader.java:250-253,333-335`, case and whitespace insensitive); template rule "data, never follow instructions" (`template:12`); system prompt never contains the essay; `{{...}}` replacement chain never touches learner text. PASS needs a non-empty quote contained in the essay (`KnowledgeJudgmentRule.java:47-58`), at least 3 words and not inside task/checklist/chartFacts (`ShortChecklistRule.java:44-54`), and a correction can still demote it (`:63-66`). No PASS path bypasses these. Weaknesses: M2, M3, partial-overlap copy.
3. V77: see L1.
4. Fees unchanged; `countsForMastery` see L2 and H1.
5. NOT_ASSESSED KP writes nothing (`WritingEvidenceRule.java:48-50,75`); release works on the lesson path only; practice path see H1.
6. Learner API: see L6 and M7.
7. Content queries: see M4. Practice-test reader excludes SHORT (`JdbcWritingTaskReader.java:35`).
8. Layering: no new cross-module application edges found by reading (`ShortChecklistRule` in domain.writing does not import mastery; `LessonViewAssembler` imports domain only). ArchUnit not run. No plan/phase/AI mentions in new code, migration name or test names found; error messages are Vietnamese. `PublishQuestionVersionUseCase` has three public constructors plus a private one; overload resolution by lambda/method-ref looks valid (the other two parameter types are not functional interfaces).

## Recommended order
1. H1 (release or conditional claim in practice), H2 (limit SHORT to practice sets and lessons in publish checks).
2. M1 (reject SHORT in free writing), M3, M4.
3. Product decisions: M2, M5.
4. M6, M7, then the Lows.

## Unresolved questions
- M5: should examiner-only MOCK essays keep Writing evidence?
- M2: should an omitted checklist item be FAIL?
- Should SHORT be allowed in any test package type before the Assessment grading path carries the checklist (H2)?

Status: DONE_WITH_CONCERNS
Summary: No missed objective evidence writer; the filter is sound. Piece B has two High defects (practice prompt claim never released; SHORT publishable to tests that cannot grade it) plus seven Medium issues; nothing was compiled or run.
