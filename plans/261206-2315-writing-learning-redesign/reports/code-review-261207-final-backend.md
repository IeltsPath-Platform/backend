# Final backend code review: Writing learning redesign

Branch `feat/writing-first-attempt-mastery`, range `4a94efc0..HEAD`. Review only; no source, test, migration or doc was edited.

## Limits of this review (read first)

- The Bash tool failed on every call in this session ("set-up takes up nearly all the shell accepts"). I could not run `git log`, `git diff 4a94efc0..HEAD --stat`, `mvn`, or `psql`. The commit range was therefore **not enumerated**. I located the changed code from the phase implementation reports, `Grep`/`Glob`, and by reading the files. Files I did not open are not covered.
- Nothing was compiled or run. The caller states the suites are green; I did not rerun them.
- Every finding below was traced in the source. Items I could not trace are in "Unresolved questions".

## Findings by severity

### HIGH

None confirmed.

### MEDIUM

**M1. Reporting an AI score on a Writing-review essay frees the prompt but keeps the evidence (and a Mentor review of that essay counts it twice).**
- `services/learning-service/.../application/staff/service/AiResultEvidenceDrop.java:70-86`, `.../review/usecase/SubmitWritingReviewUseCase.java:164-172`, `.../writing/usecase/ApplyHumanReviewResultUseCase.java:291-299,340-351`, `.../writing/usecase/HumanReviewUseCase.java:93-141`.
- Scenario A (report). Review essay E (SHORT, lesson-bound, `practiceAttemptId` set) is graded by AI and decided by `SubmitWritingReviewUseCase`. Evidence is written with `LessonEvidenceReference.forPracticeSet(command.requestId() /*review submit request*/, qv, kp)`. The learner reports E's AI result with `SCORE` and an examiner accepts. `AiResultEvidenceDrop.ofEssay` calls `counting.release(userId, E.id)` (prompt freed), then `ofPracticeAnswers` looks up `attempts.findOwned(...).requestId()`. The review attempt is a FREE attempt that is never submitted as a set, so `requestId` is null and the method returns `Set.of()`. Result: the prompt is free, the wrong AI evidence stays, mastery is not rebuilt, and the next essay on the same question counts again (duplicate evidence for one prompt).
- Scenario B (Mentor). `HumanReviewUseCase.request` accepts any owned GRADED essay (no check for `practiceAttemptId != null` with a FREE attempt, unlike `SubmitPracticeEssayToExaminerUseCase.owned` which refuses FREE). When the examiner result arrives, `replacesAi` is true (E holds the prompt), but `aiReferences` only adds `forPracticeSet(attempt.requestId...)` when the attempt request id is non-null, so the review-set evidence is not removed. `HUMAN_REVIEW` evidence is appended on top: one prompt, two evidence sets.
- Fix: key review evidence by something the drop/replace paths can recompute (for example use the essay id in `forPracticeSet`, or add a dedicated `forWritingReview(essayId, kp)` reference and remove it in both places), or refuse `HumanReviewUseCase.request` for essays whose attempt is a Writing-review attempt. Add a test per scenario.

**M2. Examiner-graded MOCK/QUIZ essays are treated as objective items and lose their Writing evidence (and never claim a prompt).**
- `.../assessment/usecase/ApplyAssessmentResultUseCase.java:159-182`, `.../infrastructure/persistence/JdbcAssessmentEssayLookup.java:63-72`, `.../mastery/service/WritingObjectiveFilter.java`.
- `essayQuestions` comes only from `essay_grading_jobs` (essays Learning grades). The AGENTS rule says MOCK essays stay with the EXAMINER, so they have no such job row. For those items `essay == false`, so `objectiveScope.dropsEvidenceOf(kp)` is true for every Writing-skill KP and `continue` skips the evidence; no claim is made. A MOCK Writing result therefore writes no mastery evidence at all, while `AGENTS.md` 3.8 says the counting rule applies "ở mọi đường (… essay bài kiểm tra …, giám khảo)".
- Fix (if MOCK Writing is meant to count): identify examiner-graded essay items by item type or answer spec in the result (not only by Learning's job table) and run them through the claim path. If MOCK is meant to be excluded, say so in AGENTS.md 3.8 and the contract, and add a test that pins it.

**M3. V160 moves lessons between topics in Content, but Learning's `lesson_progress.topic_id` for existing learners is not moved.**
- `services/content-service/.../db/migration/V160__ielts_6_0_writing_regroup.sql:73-79` (for example W60-1 and W60-2 move from `IELTS_6_0_WRITING` to `DEMO_WRITING`; W60-1/2/3 were created there by V106). Consumers: `JdbcLessonProgressRepository.findByTopic/completedCountsByTopic` (lines 30-37, 80-87), used by `LessonAccess` (line 170), `TopicCompletion` (line 38), `GetTopicLessonsUseCase` (line 83), `AssignTopicTestUseCase` (line 109).
- Scenario on a populated DB: a learner who completed W60-1 has `lesson_progress.topic_id = IELTS_6_0_WRITING`. After deploy the lesson belongs to `DEMO_WRITING`; `findByTopic(DEMO_WRITING)` no longer returns that row, so W60-1 shows incomplete, W60-2 is gated as "previous lesson incomplete", `AssignTopicTestUseCase` says `TEST_LOCKED`, and topic completion counts are wrong. It heals only when the learner opens each moved lesson (`LessonAccess.refresh` calls `progress.place(...)`), which they have no reason to do.
- Fix: look the progress row up by lesson id for gating and completion (ignore the stored topic), or add a Learning reconcile step that re-places progress rows from the Content lesson list (job or on-read), and add a regression test with a progress row under the old topic. At minimum document the one-time reopen requirement in the deploy notes.

**M4. V160 deletes the duplicate knowledge point `V60_DATA_TREND_WORDS`; Learning keeps its id.**
- `V160...sql:15-53`. Content references are all remapped (I checked every `REFERENCES knowledge_points` in the content migrations: only `lesson_knowledge_points`, `lesson_block_knowledge_points`, `question_knowledge_points`, `knowledge_point_prerequisites`, `error_types.knowledge_point_id` can hold it; V116/V69/V71/V79 reference other points). Learning has no remap: `kp_evidence`, `kp_mastery_profiles`/histories, `review_items.knowledge_point_id` and `learner catalog` rows for id `45000000-0000-4000-8000-020000000010` stay orphaned (grep found no Learning migration or code referring to the code or id). The phase report only says "rebuild mastery after deploy"; a rebuild reads the same evidence rows and does not move them to the surviving point.
- Failure: a learner with weak "trend words" mastery keeps a PENDING review or a profile row for a point Content no longer returns; the review cannot open (Content 404/NO_LESSON) and the learner's real trend-language evidence does not count toward `DEMO_WRITING_TREND_LANGUAGE`.
- Fix: add a Learning migration that rewrites the id in the Learning tables (the id is a fixed seed UUID, so it can be done in SQL), or purge those rows deliberately and say so.

### LOW

**L1. Practice essay claims the prompt when the set is submitted, not when the essay finishes grading.** `SubmitPracticeAttemptUseCase.java:138-142,276,289` vs `AGENTS.md` 3.8 ("đầu tiên là bài chấm xong trước"). Practice essay graded at T1, lesson essay on the same question graded at T2 > T1, practice set submitted at T3 > T2: the lesson essay holds the prompt. Recorded as decision 4 in the Phase 1 report, but AGENTS.md states the opposite rule; reword AGENTS.md or move the claim to essay finish.

**L2. Report on a lesson essay that an examiner has already replaced frees the prompt while `HUMAN_REVIEW` evidence stays.** `AiResultEvidenceDrop.ofEssay` always calls `counting.release` and removes only `LESSON_WRITING` rows; the examiner's rows are untouched. `AiResultSubjects.find` accepts any owned essay, with no check for an applied examiner result. Next essay on the prompt counts again. Skip the release when the essay's examiner result is applied (`outcomes.studyPointsOf(essayId).isPresent()`), or reject the report.

**L3. No backfill of `writing_counted_prompts` for essays graded before V76.** A learner who already has evidence from an old essay on a prompt can write again and count a second time; old rows (`lesson_writing_submissions.question_id` NULL) can never be matched. Matches the stated "no backfill" decision; note it in the release notes so mastery jumps are expected.

**L4. `HumanReviewService.complete` validates the checklist before the assigned-examiner check.** `HumanReviewService.java:142-144` calls `store.checklistCodesOf(jobId)` and may throw `ChecklistIncompleteException` (with `expectedCodes`) before `store.complete` verifies `assigned_examiner_id`. Any `EXAMINER` can read another job's checklist codes with a bad payload. Codes are not sensitive; still, check the assignment first.

**L5. Examiner "finished" history excludes SHORT reviews** (`JdbcExaminerHistoryStore.java:26`, `h.band IS NOT NULL`). Documented limitation; the examiner cannot see or re-open past SHORT work. Use `j.status='COMPLETED'` instead.

**L6. Task 1 full-essay lessons and the Task 1 topic test point at image keys and lesson files that are not in the repo** (`V162` lines 64-69, 119-127; `V163` lines 64-69). Until an environment uploads them, the images and slide/handout files are broken. README documents the keys; add a deploy checklist item. Also `V162` vocabulary rows reference Library sense ids with no FK (cross-service): unverified on a real Library.

**L7. `V164` overwrites `knowledge_points.description` when it is empty or ASCII-only** (lines 304-318). An author-edited English description on production is replaced by seed text. Restrict to rows still equal to the seeded description, or skip when `updated_at` changed after the seed.

**L8. AI-authored Writing seed content is inserted as `PUBLISHED`** (V161-V165). AGENTS.md says AI content only reaches learners through the draft and reviewer path. Earlier seeds (V70 etc.) set the precedent and each file carries the "needs examiner review" header; flag it for the release checklist.

**L9. `WritingSubmissionViewAssembler(WritingSubmissionRepository)` single-argument constructor is used only by a test** (`countsForMastery` becomes null in that mode). Dead in production code; remove it and let the test pass a counting mock.

**L10. `WritingReviewSets.nextPrompt` sends every revealed and assigned package id as `NOT IN (:excludePackageIds)`** (`JdbcLearningContentReader.java:664`, `WritingReviewSets.java:69-72`). The list grows with the learner's history; fine now, unbounded later. Exclude in Learning after a larger candidate page, or cap.

**L11. `ApplyAssessmentResultUseCase` logs `QuestionAttemptEvent` with `first_submission=true` for every essay item** (line 138), including essays that did not claim the prompt. Reporting consumers that read `first_submission` will over-count. Pass `counted` after the claim decision.

## Checked and found fine

- **Counting rule core**: `WritingMasteryCounting.claim` single-statement upsert is idempotent for the same ref and false for another ref; `release` deletes by `(user_id, submission_ref)` only, so it cannot free another essay's claim. All writers (`SubmitLessonEssayUseCase.finish`, `SubmitPracticeAttemptUseCase`, `SubmitWritingReviewUseCase`, `ApplyHumanReviewResultUseCase`, `ApplyAssessmentResultUseCase`, `AiResultEvidenceDrop`) run under `lock.lock(userId)` in a transaction; Content reads happen before (`RemoteReads`, `prepare`). FAILED essays never reach a claim (`finish` runs only for charged GRADED; `firstGradedForPractice` filters `status='GRADED'`). Replays: lesson `settle` returns early on GRADED; practice attempt replays return the stored response; assessment replays are blocked by `appliedVersion`; examiner events are blocked by `studyPointsOf`. Assessment regrade keeps the same ref (`assessmentRef(attempt, qv)`), so v2 re-claims. An essay that writes no evidence releases its claim (lesson path, SHORT examiner path, SHORT practice path).
- **Free writing** (`SubmitFreeWritingUseCase`) makes no claim and writes no mastery.
- **V39 (assessment)**: the DO block finds the two V14 inline checks by definition. Walked V14/V15/V16/V32/V33: only the V14 task check (`'TASK_1'`) and the V14 completion check (`completed_at IS NULL` plus `criteria IS NULL`) match; the V15 `annotations/completed_at IS NOT NULL` check does not match `completed_at IS NULL`, and the V32 skill-shape check contains neither text, so exactly 2 are dropped. New checks accept every existing row shape (banded Writing, Speaking with NULL task, open rows). The `checklist` column is nullable, so rolling the code back is safe.
- **Event v1 compatibility**: `HumanReviewCompletedV1.checklist` is optional with `@JsonInclude(NON_NULL)` and the 8-argument constructor remains; the Learning parser treats absent/null as banded and dead-letters a malformed checklist. Deploy order Learning then Assessment holds: an old Assessment answers a SHORT create with a definite 4xx, which `RestHumanReviewClient` maps to `HUMAN_REVIEW_REJECTED`, which `HumanReviewUseCase.request` refunds when it charged.
- **Dead letters / CHECKLIST_INCOMPLETE**: shape mismatch between the essay and the event checklist, unknown codes, and "review not asked for this essay" raise `IllegalArgumentException` (DLQ, not retried); Content outage raises other exceptions (retry). SHORT with no evidence-writing KP does not keep the claim.
- **Revocation**: `GradingExpiryLearningTopology` is declared in both Assessment and Learning from the same helper; the expiry event is written to the outbox in the same transaction as the job cancel (`ExpireUngradedReviewsUseCase`); the claim query uses `FOR UPDATE SKIP LOCKED`. `RevokeExaminerReviewUseCase` is idempotent (`closed_at IS NULL` update, `revokeWriting` is a no-op when the block is not recorded or another essay keeps it done), reads no Content, runs under the learner lock; learner cancel and Assessment expiry share it. Listener logs ids only.
- **LessonCompletion**: `CompleteLessonUseCase` raises `LESSON_HAS_WRITING` (essay blocks are excluded from `isExercise`, so the order of the two checks is right); `readToRecord`/`readToHeal` read Content outside the transaction and degrade to "heal on open"; completed lessons are never un-completed by new writing blocks.
- **Writing reviews**: ownership is checked first in `GetReviewUseCase/SubmitReviewUseCase` (`ownedReview` before dispatch, 404 for another user); replay checks compare user, review and set; `GetWritingReviewUseCase` reads Content before the transaction and revalidates state under the lock with at most two passes; the exhausted pool makes a blocking review optional and skips an optional one; the failed-prompt limit follows the AGENTS.md rules.
- **Dynamic SQL in `JdbcLearningContentReader`**: `SHORT_WRITING_ONLY` is a constant appended after formatting; the only `formatted()` inputs are constants and `Boolean`-derived choices; all values go through named parameters. No injection path.
- **Seeds V160-V165**: ids are deterministic and every function skips when the object exists (idempotent on re-run); the `UPDATE ... lessons` shift of `sort_order + 1000` avoids the unique clash; no live content is deleted (old essay questions are archived only when no block/section uses them; old Writing topic tests are archived, and an already-assigned open topic test still resolves because assignments read the published version, not the package status); error-trap top-up refuses to finish when its preconditions are missing.
- **Security**: new/changed endpoints keep `@PreAuthorize`; Learning never returns `answerSpec` or `chartFacts` (`PracticeAttemptView` comment and fields); review checklist views show wording, not KPs; no payload logging found. No plan/phase/AI mentions were found in the learning, content and assessment `src` trees (grep).

## Unresolved questions

1. M2: is MOCK/QUIZ Writing intentionally excluded from mastery? AGENTS.md 3.8 reads as included.
2. M3: is production data already past V160 for real learners (so the reopen-to-heal behaviour is acceptable), or demo-only?
3. L6: do the vocabulary sense ids in V162 exist in every Library database that will run this migration?
4. Coverage gap: I could not enumerate the commit range or run the suites; a final `git diff --stat` pass and a full `mvn verify` remain the controller's job.

Status: DONE_WITH_CONCERNS
Summary: HIGH 0, MEDIUM 4, LOW 11
Concerns/Blockers: Bash was unusable, so the diff range was not enumerated and no test was rerun; the review is source-reading only.
