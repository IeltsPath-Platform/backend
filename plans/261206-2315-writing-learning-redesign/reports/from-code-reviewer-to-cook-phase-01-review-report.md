# Review: writing first-attempt counting rule (uncommitted, branch feat/writing-first-attempt-mastery)

Method: static read only. No git, no build, no tests (Bash unavailable). The implementer ran nothing either, so compile and
test status is unknown. Line numbers refer to the working tree.

Scope read in full: V76, WritingMasteryCounting, EssayPrompts, SubmitLessonEssayUseCase, ApplyHumanReviewResultUseCase,
SubmitPracticeEssayUseCase, SubmitPracticeEssayToExaminerUseCase, SubmitPracticeAttemptUseCase, ApplyAssessmentResultUseCase,
AiResultEvidenceDrop, JdbcWritingCountedPromptRepository, JdbcAssessmentEssayLookup, domain VOs/repo, Content reader greps,
docs greps. Not read: git diff of unchanged hunks, tests.

## Critical
None found.

## High
None confirmed. Finding M1 becomes High if MOCK essays do write evidence today (verify, see below).

## Medium

### M1. Assessment essays Learning did not grade still write essay evidence with no claim
`ApplyAssessmentResultUseCase.java:156-158` identifies essays only through `essay_grading_jobs` (`JdbcAssessmentEssayLookup.java:63-72`).
An essay that Assessment sent straight to an examiner (MOCK per CLAUDE.md section 5, or any essay routed to EXAMINER before Learning
received a grading request) has no job row, so `essay == false`: its judged items go through the objective-answer branch
(lines 159-177), write `ASSESSMENT` evidence every time the test is retaken, and never touch `writing_counted_prompts`.
This is a path that writes essay evidence without claiming. Plan text limited scope to "essays recognised via Learning's table",
so this is a spec gap rather than a coding slip, but it contradicts the stated product rule (examiner-graded essays included).
Verify: does a MOCK/EXAMINER-routed essay item arrive in `AssessmentResult.items()` with a non-null `correctnessFor`? If yes, rate High.
Fix options: carry an `essay` marker or `questionId` on the result item (additive event field), or identify essays from the item's `answerSpec.type`.

### M2. Practice: examiner result applied before the set is submitted gives double evidence for one essay
Reachable: an AI-graded (GRADED) practice essay can be sent for review (`HumanReviewUseCase.java:85`), and the examiner may answer before
the learner submits the set. Then:
- `ApplyHumanReviewResultUseCase.java:219-223`: no holder (practice claims only at set submit), so the examiner claims with ref = essayId and writes `HUMAN_REVIEW` evidence; `replacesAi` is false so no AI rows are removed (none exist yet).
- `SubmitPracticeAttemptUseCase.java:61-68 (PracticeAnswerSources)` returns the essay as `byExaminer=false` because status is GRADED; `:275` `countsForPrompt` re-claims the same ref (idempotent true, `JdbcWritingCountedPromptRepository.java:30-35`) and writes AI `PRACTICE_SET` evidence for the same essay on top.
Rule violated: "an examiner result on the counted essay replaces that essay's AI evidence". Existing before the change, but the new table now makes it a rule violation with a held row.
Fix: in the AI branch of `executeLocked`, skip evidence when a human outcome exists for `essay.id()` (`outcomes.resultOf`), or treat such an essay as `byExaminer`.

### M3. Accepted AI-result report releases the prompt while the examiner's evidence for that same essay stays
`AiResultEvidenceDrop.java:73` releases by `essay.id()`, but only AI sources are removed (`:82`, `:85`). A GRADED essay stays reportable after an examiner replaced its AI evidence (`ReportedResult.java:43`, reportable = GRADED). After a SCORE acceptance the examiner's `HUMAN_REVIEW` rows for that essay remain in `kp_evidence`, the row is gone, and the next essay on the prompt claims and writes evidence: two counted essays for one prompt. Needs a product decision (should an accepted AI report also drop that essay's human evidence, or should release be skipped when an examiner outcome exists for it?).

### M4. Practice essay claims at set submit, not when graded ("first to finish grading" not met)
`SubmitPracticeAttemptUseCase.java:134-138, 266, 275`. Practice essay graded at T1, lesson essay on the same prompt graded at T2 > T1 claims at finish (`SubmitLessonEssayUseCase.java:228`); the practice set submitted later loses. By the stated rule the practice essay was first. Implementer lists this (deviation 4) but AGENTS.md section 3.8 (new paragraph) states "bài chấm xong trước", so docs and code disagree. Content publish rules (`questionsUsedElsewhere`, JdbcLearningContentReader.java:669-699) forbid one question being in a lesson and a package, which makes the cross-source case rare; the within-practice case (retake of a set whose package is revealed) is unaffected. Either document "claimed when the set counts it" or accept as Low.

### M5. Assessment essay dedupe keyed by question VERSION id (the known deviation): documentation issue plus a limited correctness risk
- Not an id collision risk: UUID spaces are random, PK `(user_id, question_id)` cannot clash between a question id and a version id in practice.
- Correctness effect: a republished test package with a new question version of the same prompt counts again (product rule says every version is one prompt). Cross-source double counting (lesson vs test) is largely blocked by Content's one-owner rule, so exposure is limited to test package re-versions.
- Naming hazard: column `question_id` holds a version id for `ASSESSMENT` rows (`V76:6-9`, `ApplyAssessmentResultUseCase.java:206`, `AiResultEvidenceDrop.java:121`). V76 comment covers `submission_ref` only. Add a comment on the column in a follow-up migration or document in AGENTS.md 3.8 explicitly (the AGENTS text says "qua question version" but not that the same column mixes keys).
- Cheapest real fix: add optional `questionId` to the essay items of `EssayGradingRequested` (Learning stores payload in `essay_grading_jobs`, so the lookup could read it with no Content call). Needs contract approval.

### M6. Non-counted assessment essay is also dropped from `considered` and `wrong`
`ApplyAssessmentResultUseCase.java:173` `continue` skips lines 174-176, so a retaken test's essay KPs no longer feed `reviews.execute(userId, considered, wrong)` (line 196) or `afterTopicTest/afterCourseTest(..., wrong)` (lines 194-195). The rule only says "no evidence". Practice (`SubmitPracticeAttemptUseCase.java:251-254`) still feeds non-counted essay outcomes into review planning, so the two paths now differ. Decide intentionally; if reviews must keep working, move the `considered/wrong` updates above the `continue` and skip only `judged.addAll`.

### M7. A claim can be held with zero evidence written
- Lesson: `SubmitLessonEssayUseCase.java:228` claims, then evidence is written only for KPs in `known` (lines 244-253). An essay whose prompt has no KP, or whose KPs are all unknown to the learner's catalog, holds the prompt and counts nothing; a later essay can never count.
- Assessment regrade: v1 judged essay claims (`:173`); v2 where the essay is no longer judged, or an OFFICIAL_PRACTICE regrade with `!countsForCourse` (`:148-151`), removes the evidence (`:125`) but leaves the row. Held, no evidence.
Fix: claim only when at least one evidence row will be written (lesson), and release the ref when a regrade removes all evidence of that essay (assessment).

## Low

- L1. Events: `question_attempt_events.first_submission` is `counted` (set level) for practice essays that did not claim (`SubmitPracticeAttemptUseCase.java:315-317`) and always `true` for assessment (`ApplyAssessmentResultUseCase.java:135`), but `false` for non-counted lesson essays (`SubmitLessonEssayUseCase.java:234-236`). `QuestRules.isPracticeAnswer` (QuestRules.java:49-54) uses it for daily quests, so the lesson essay behaviour change (previously "block not passed yet") also changes quest progress. Intentional? Also `docs/contracts/lesson-learning-v1.md:501` still describes `first_submission` without the writing rule.
- L2. `lesson_writing_submissions.question_id` (V76:18, `JdbcWritingSubmissionRepository.java:108,133`) is written but never read, not indexed: dead column. The prompt snapshot already carries the id. Drop from scope or use it.
- L3. Free writing snapshots now store `questionId` too (`EssayPrompts.of(item)` in SubmitFreeWriting*). No behaviour change (all claim/release sites check `isFree()` or are unreachable for free), but the `EssayPrompt` Javadoc (`EssayPrompt.java:11-12`) says it is null for free writing, which is no longer true.
- L4. AGENTS.md header "Cập nhật lần cuối" not advanced for the section 3.8 edit.
- L5. `WritingMasteryCounting` uses a hard-coded `Clock.systemUTC()` (fine, repo-wide pattern); it is a thin pass-through with null guards.

## Checked and found correct (no defect)

(a) Paths: lesson finish incl. job path (`WritingGradingJob` -> `SettleWritingSubmissionUseCase` -> `SubmitLessonEssayUseCase.settle`, FAILED never reaches `finish`); examiner 3 branches; practice AI and `byExaminer`; assessment via lookup; report release. Only unclaimed evidence writers are M1 and M2. Other evidence writers (`SubmitLessonExerciseUseCase`, `SubmitReviewUseCase`, `FreePracticeSubmission`, `SubmitDiagnosticProbeUseCase`) have no essay items (`ESSAY_BLOCK` and `FREE_PRACTICE_ESSAY_UNSUPPORTED` guards).
(b) Non-essay practice items, speaking branch, free writing, placement (returns before essay logic at `ApplyAssessmentResultUseCase.java:138-141`): unchanged by the read.
(c) Every claim/release runs inside a transaction that first takes `lock.lock(userId)`: lesson `finish:222`, examiner `apply:196`, practice `executeLocked:189`, assessment `execute:116`, report `execute:94` (`@Transactional`). No Content/HTTP call added inside any; `EssayPrompts.countable` runs before the transaction in the three submit use cases. `RemoteReads` rollback also rolls the claim back.
(d) Claim and its evidence are always the same transaction, so a rollback cannot leave a held prompt without evidence except the logical cases in M7. Idempotency: examiner re-delivery returns at `:139/:197`; assessment same/older version returns at `:118`; claim is idempotent for the same ref (`JdbcWritingCountedPromptRepository.java:30-35`, single statement, correct under the learner lock).
(e) Branch 1 removes AI rows only when `replacesAi` (`:236-239`); practice AI references use `forPracticeSet(attempt.requestId(), questionVersionId, kp)` (`:285`), consistent with submit (`SubmitPracticeAttemptUseCase.java:302`). Legacy essays (no questionId) become feedback-only even when they hold old AI evidence (accepted, no backfill).
(f) V76: PK `(user_id, question_id)`, `UUID`/`TIMESTAMPTZ` fine, `idx_writing_counted_prompts_ref (user_id, submission_ref)` serves `release` (the statement filters on both). CHECK on source fine. V76 is next after V75; no applied migration edited. `UserDeletionJobWorker` change is the single added table name (line 62).
(g) Content: `questionId` is a trailing, nullable field on the internal response records and on Learning's `Question`/`Item` (legacy constructors kept); additive. No public API or event shape changed; Learning-only 503 `ESSAY_PROMPT_UNIDENTIFIED` is new and Vietnamese. Deploy order is a runtime risk, as the plan says: Learning must go before Content, and in-flight GRADING rows with snapshots lacking `questionId` will finish without evidence.
(h) Layering: new domain types are plain Java; `WritingMasteryCounting` depends on domain repository + `NameUuid`; JDBC only in infrastructure; new module edges (assessment/staff/practice -> writing) already exist (AssessmentEssayLookup port, practice<->writing frozen), so no new frozen-store entries are expected, but ArchUnit was not run. No plan/phase numbers or AI mentions found in the files grepped.

## Unresolved questions
1. Do MOCK / examiner-routed essay items reach `ApplyAssessmentResultUseCase` with judged KPs (M1)?
2. Should an accepted AI report on an essay already replaced by an examiner also remove that essay's human evidence (M3)?
3. Is dropping non-counted assessment essays from `considered`/`wrong` (M6) intended?
4. Is changing lesson-essay `first_submission` semantics (L1) acceptable for daily quests?

Status: DONE_WITH_CONCERNS
Summary: No Critical/High defects confirmed by reading; seven Medium findings (unclaimed examiner-routed assessment essays, practice double evidence after early examiner result, report release leaving human evidence, claim timing, version-keyed assessment rows, review/gate side effect, held-without-evidence cases). Nothing compiled or run, so build and test status remain unverified.
