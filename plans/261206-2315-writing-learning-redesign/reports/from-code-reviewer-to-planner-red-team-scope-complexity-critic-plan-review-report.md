# Red team: scope and complexity critic, with contract checks

Reviewer: code-reviewer (red team, scope and complexity critic, contract verifier)
Plan: `plans/261206-2315-writing-learning-redesign/` (plan.md and phases 01 to 09)
Date: 2026-12-06
Method: every claim was checked with Grep, Glob and Read against `services/*`, `shared/common-events`, `docs/contracts` and `frontend/src`. Nothing was built or run.

---

## Finding 1: SHORT grades cannot be stored as GRADED because a DB check needs `overall_band`, and no phase adds the migration that relaxes it
- **Severity:** Critical
- **Location:** Phase 3, sections "Requirements" (`overall_band` = null) and "Related Code Files"; plan.md section "Nhánh và PR" (the migration list)
- **Flaw:** Phase 3 makes `overall_band` null for SHORT. However, `lesson_writing_submissions_check` requires `overall_band IS NOT NULL` whenever `status = 'GRADED'`. The plan lists only V76, V77 and V78 for learning-service: counting flag, cleanup, review. None of them changes this constraint, and phase 3 lists no migration at all.
- **Failure scenario:** The first SHORT essay that finishes grading reaches `submission.markGraded(...)` and `essays.save(...)` in `SubmitLessonEssayUseCase.finish`, and the save violates the CHECK. The transaction rolls back. The background (Premium) job retries or marks the essay FAILED. No SHORT essay ever becomes GRADED, so lesson completion (phase 4), mastery (phase 1) and the whole IELTS 6.0 pilot stall. Phase 3's unit tests with fakes stay green, so the plan's TDD gate does not catch this. Only the phase 7 manual run does.
- **Evidence:**
  - `services/learning-service/src/main/resources/db/migration/V59__premium_free_grading.sql:4-6`: `status <> 'GRADED' OR (result IS NOT NULL AND overall_band IS NOT NULL AND passed IS NOT NULL ...)`
  - `V2__lesson_writing.sql:20` `overall_band NUMERIC(2,1)`, `:25` (the original check)
  - `SubmitLessonEssayUseCase.java:248-249` (`markGraded` then `save`)
  - Plan phase 3: "`passed` của bài = … `overall_band` = null."
  - plan.md: "learning-service: V76 …, V77 …, V78 …" (no constraint change)
- **Suggested fix:** Add a learning migration in phase 3 that rewrites `lesson_writing_submissions_check` as `overall_band IS NOT NULL OR prompt_snapshot->>'task' = 'SHORT'`. Also add a Testcontainers repository test that saves a GRADED SHORT row.

## Finding 2: Phase 5 leaves out the Assessment schema and the rubric dependency that block every SHORT examiner review, and proposes a new table where the repo uses JSONB columns
- **Severity:** High
- **Location:** Phase 5, sections "Architecture" ("bảng lưu judgment checklist (migration V39)") and "Requirements"
- **Flaw:** Phase 5 describes only "a table to store checklist judgments". Each of the following constraints and calls rejects a SHORT review today:
  1. `human_review_submissions.task` is limited by a CHECK to `TASK_1` or `TASK_2`.
  2. A completed review must have non-null `band`, `criteria` and `feedback`. A checklist review has no band.
  3. `rubric_snapshot` is NOT NULL.
  4. On the Learning side, `HumanReviewUseCase.request` and `ApplyHumanReviewResultUseCase.readContent` both call `content.getActiveRubric(essay.prompt().task())`. Content accepts rubrics only for `TASK_1`, `TASK_2` and `SPEAKING`, so neither call can succeed for SHORT.
  The existing pattern for a new kind of review result is a JSONB column on the same row (`criteria`, `annotations`, and `speaking_detail` for Speaking reviews), each with a shape CHECK. A separate table is not needed.
- **Failure scenario:**
  - With only "a new table" built, Assessment's insert of a SHORT review fails the `task` CHECK, so the learner's credit is consumed and then refunded on refusal.
  - If that is patched, completing the review fails the band CHECK.
  - If that is patched too, Learning's event handler throws in `readContent`, because there is no SHORT rubric. The event is retried 5 times and then dead-lettered. Mastery is never applied, and the "end-to-end local" success criterion fails late.
- **Evidence:**
  - `services/assessment-service/src/main/resources/db/migration/V14__standalone_human_reviews.sql:7` `task … CHECK (task IN ('TASK_1','TASK_2'))`, `:10` `rubric_snapshot JSONB NOT NULL`, `:17-19` completion CHECK requiring `band`, `criteria`, `feedback`
  - `V15__human_review_annotations.sql:10-17` and `V32__speaking_human_reviews.sql:4-15` (the JSONB column pattern)
  - `services/learning-service/.../writing/usecase/HumanReviewUseCase.java:89` `content.getActiveRubric(essay.prompt().task())`
  - `ApplyHumanReviewResultUseCase.java:148` (same call)
  - `services/content-service/.../ManageRubricsUseCase.java:74` (accepts only `TASK_1`, `TASK_2`, `SPEAKING`)
- **Suggested fix:** V39 should do three things:
  1. Extend the `task` CHECK to include `SHORT`.
  2. Add a `checklist JSONB` column with a shape CHECK.
  3. Rewrite the completion CHECK as "band and criteria required unless `task = 'SHORT'`, in which case `checklist` is required".
  No new table. In Learning, skip both rubric reads for SHORT and send the checklist in place of `rubricCode`/`rubricVersion`. List all of this in the phase 5 file list.

## Finding 3: The event contract work is hedged ("v2 if needed") when the parser already ignores extra fields; the shared event record is missing from the file list; and the proposed `note` breaks the contract's no-free-text rule
- **Severity:** High
- **Location:** Phase 5, sections "Requirements" ("nếu contract/parser hiện tại không cho trường lạ thì nâng `human-review-completed` lên v2") and "Risk Assessment" (Learning listens to v1 and v2); Phase 9 ("human-review-completed-v1.md (hoặc v2)")
- **Flaw:** The question the plan defers is already answered by the code:
  - `HumanReviewCompletedParser` reads a `JsonNode` tree and pulls named fields, so an extra `checklist` array is ignored by the deployed Learning. A v2 routing key, a dual-listener transition and a new DLQ topology are not needed.
  - The publisher-side type is the shared record `HumanReviewCompletedV1` in `shared/common-events`. That record must gain a field, and it is not in the phase 5 file list.
  - The proposed event element `{code, judgment, note}` carries examiner free text. The v1 contract says the event carries no comment or feedback text. Learning has no use for `note` (study points come from FAIL items), and the learner reads the review through `GET …/human-review` anyway.
- **Failure scenario:**
  - The implementer follows the "v2" branch "to be safe". The result is a second event type, a second queue and DLQ, and a deploy-order constraint (phase 5 risk: "Learning nghe cả v1 và v2"). That is real cost with no benefit.
  - Separately, if `note` is added, examiner free text flows into the Learning broker and DLQ, which breaks the stated data-minimisation rule of the contract.
- **Evidence:**
  - `services/learning-service/.../infrastructure/messaging/HumanReviewCompletedParser.java:30` (`json.readTree(body)`), `:38-53` (reads only `criteria`, `errorCodes` and ids)
  - `shared/common-events/src/main/java/com/ieltspath/events/assessment/HumanReviewCompletedV1.java:14-16` (fixed record components)
  - `docs/contracts/human-review-completed-v1.md:32`: "No essay text, comment, feedback, excerpt, suggestion … is in the event."
- **Suggested fix:**
  - Commit to an additive v1 change: optional `checklist: [{code, judgment}]`, no `note`.
  - Add `HumanReviewCompletedV1.java` (plus a `ChecklistItem` record) and the Assessment publisher to the phase 5 file list.
  - Remove the v2 and dual-listening text from phases 5 and 9.

## Finding 4: The `origin` field plus the `MasteryEvidenceWriter` choke point plus an ArchUnit rule is more machinery than needed, and it does not fit two of the paths it claims to cover
- **Severity:** High
- **Location:** Phase 2, sections "Architecture" (the `origin` field, `MasteryEvidenceWriter.record`, the call-site list) and "Risk Assessment" (ArchUnit)
- **Flaw:** The plan changes `KnowledgeEvidence`, which is built in 38 places across 19 files, and routes every writer through `record() = append + recordEvidence`, all to filter something that only objective call sites produce. Checking the real code:
  - Only 8 classes call `evidence.append`. `AiResultEvidenceDrop` only removes rows. `ErrorTrapEvidence.append` only builds a list. Speaking has no repository append of its own.
  - Two of the listed production paths do not use the `append + recordEvidence` pair:
    - `ApplyHumanReviewResultUseCase` appends, then calls `profiles.rebuild` after removing the AI rows.
    - `ApplyAssessmentResultUseCase` calls `rebuild` on a regrade.
  - So the "single choke point" either needs a second mode or is bypassed, which defeats its own ArchUnit rule.
  - The evidence on the production paths (lesson essay, human review, Speaking) needs no filtering at all.
- **Failure scenario:**
  - The PR touches every evidence writer, including the human-review and Speaking paths, which the plan itself says must not change.
  - It adds a record component that every test constructing `KnowledgeEvidence` must accommodate.
  - It requires a catalog lookup on every write.
  - Either the regrade or human-review path is forced through a writer API that does not fit it (append + rebuild), or the ArchUnit rule gets an exception list. That is a large regression surface for a filter that belongs in about 6 places.
- **Evidence:**
  - Grep `\.append\(|recordEvidence\(` in learning-service main gives repository appends only at:
    - `ApplyAssessmentResultUseCase.java:160`
    - `SubmitLessonExerciseUseCase.java:263`
    - `FreePracticeSubmission.java:147`
    - `SubmitPracticeAttemptUseCase.java:331`
    - `SubmitDiagnosticProbeUseCase.java:225`
    - `SubmitReviewUseCase.java:215`
    - `ApplyHumanReviewResultUseCase.java:223`
    - `SubmitLessonEssayUseCase.java:240`
  - `ApplyHumanReviewResultUseCase.java:214-226` (remove, append, `profiles.rebuild`)
  - `ApplyAssessmentResultUseCase.java:160-168` (append, then `rebuild` when `applied.isPresent()`)
  - `AiResultEvidenceDrop.java:75,110,118` (only `removeBySourceReferences`)
  - The objective branch of the practice set is isolated at `SubmitPracticeAttemptUseCase.java:274-276`
  - `KnowledgeEvidence` construction: 38 occurrences across 19 files (Grep count)
- **Suggested fix:** Drop `origin` and `MasteryEvidenceWriter`. Add one domain helper, for example `WritingObjectiveEvidence.drop(list, writingKps)`, and call it at the 6 objective sites:
  - lesson exercise
  - free practice
  - review set
  - diagnostic probe
  - the `else` branch of the practice set, plus its distractor error traps
  - assessment items that are not essays
  Pass the unfiltered list to `dueReviews` as today. Leave the essay, human-review and Speaking code untouched. Test the helper plus one regression test per site.

## Finding 5: The V76 backfill and the V77 cleanup ask SQL for links that are not stored, so as written they delete nothing or the wrong rows
- **Severity:** High
- **Location:** Phase 1, section "Architecture" ("Backfill trong V76 … bài … có evidence `lesson_writing`/`human_review` sớm nhất"); Phase 2, section "Architecture" (V77: "`assessment` có `question_version_id` không thuộc câu essay đã chấm")
- **Flaw:** `kp_evidence` has no submission or item column. Its `source_reference_id` is a UUIDv5 hash computed in Java, and the learning migrations have no `uuid-ossp` extension to recompute it. The rows the plan wants to find look like this:
  - **Assessment evidence:** built by `KnowledgeEvidence.assessment(...)` through the 6-argument constructor, so `question_version_id` is NULL.
  - **Lesson-writing and human-review evidence:** also NULL `question_version_id` today (no `forQuestion`).
  Consequences:
  - V77's `question_version_id NOT IN (...)` evaluates to NULL for every assessment row, so it deletes nothing. A variant written with `IS NULL OR` deletes every WRITING-KP assessment row, essay rows included.
  - V76 cannot tell which submission "has the earliest evidence".
  - Learning cannot backfill the new `question_id` column, because it has no access to the Content DB. So `COALESCE(question_id, question_version_id)` puts old rows (keyed by version id) and new rows (keyed by question id) in different key spaces. The partial unique index and `hasCountedSubmission(questionId)` never see the old counted rows.
- **Failure scenario:** After deploy and the mastery rebuild, objective Writing evidence from the V61 topic test (10 multiple-choice questions) is still in `kp_evidence`. The dashboard keeps showing quiz-earned Writing mastery, which is the exact defect the redesign targets. On demo data, a learner's old counted essay is invisible to the new key, so the next essay on the same question counts again.
- **Evidence:**
  - `services/learning-service/.../domain/mastery/vo/KnowledgeEvidence.java:22-25, 32-36` (`assessment(...)` gives `questionVersionId = null`)
  - `LessonEvidenceReference.java:56-61` (`uuid5(...)` hash)
  - `V1__learning_schema.sql:90-100` (the `kp_evidence` columns: no submission or item id)
  - `V23__mastery_mp1.sql:9` (the only `question_version_id` column)
  - Grep `uuid_generate_v5|uuid-ossp|pgcrypto` in learning migrations: no matches
  - `SubmitLessonEssayUseCase.java:233-234` and `ApplyHumanReviewResultUseCase.java:217-218` (no `forQuestion`)
- **Suggested fix:**
  - V76: no backfill (the plan already says the data is undeployed demo data and phase 7 reseeds it), or backfill from `lesson_writing_submissions` alone (earliest non-free GRADED row per user and `question_version_id`). Drop the COALESCE index.
  - V77, assessment rows: join through `question_attempt_events` (`source='assessment'`, which has `question_version_id`, and `source_reference_id = item_result_id`, as `JdbcAssessmentEssayLookup.java:47-50` already does), or delete WRITING-KP assessment rows whose attempt has no `essay_grading_jobs` row.
  - Add a migration test with an assessment row.

## Finding 6: The counting flag, the partial unique index and a new counting service duplicate what the learner lock and the existing submission table already guarantee
- **Severity:** Medium
- **Location:** Phase 1, section "Architecture" (V76 `counts_for_mastery` plus partial unique index, `WritingMasteryCounting`, `hasCountedSubmission`)
- **Flaw:** Phase 1 itself states that both writers already hold the learner lock. Under that lock, "is there already a counted essay on this question?" is answerable from data that already exists:
  - `lesson_writing_submissions` has `question_version_id`, `status` and `graded_at`.
  - `human_review_outcomes` has one row per applied examiner review.
  So the flag, the COALESCE partial unique index and the backfill (see Finding 5) are redundant state.
  The index also adds a new failure mode. A constraint violation inside the AI grading `finish` (a background job for Premium) turns a graded essay into a retried or failed job instead of a "not counted" result.
  The plan also leaves the AI result report contract unaddressed. When `AiResultEvidenceDrop` accepts a report and removes the evidence of the counted essay, the flag stays `true`. The question is then permanently "spent" with no evidence, and `ai-result-report-v1.md` is not updated for this.
- **Failure scenario:**
  1. An examiner accepts an AI result report on a learner's first SHORT essay. The evidence is dropped.
  2. The learner rewrites the essay.
  3. The new essay never counts, because `hasCountedSubmission` is true. The KP sits at "chưa có dữ liệu" (no data) with no way back.
  Separately, any bug in the order of flag writes surfaces as a unique-violation 500 in the grading job, not as a test failure.
- **Evidence:**
  - `SubmitLessonEssayUseCase.java:210` (`lock.lock`) and `ApplyHumanReviewResultUseCase.java:188` (`lock.lock`)
  - `V2__lesson_writing.sql:8,15,25` (`question_version_id`, `status`, `graded_at` already present)
  - `V46__human_review_evidence.sql:9-15` (`human_review_outcomes` with `submission_id UNIQUE`)
  - `AiResultEvidenceDrop.java:65-75` (drops lesson essay evidence and does not know about counting)
- **Suggested fix:**
  - Keep the agreed `question_id` column.
  - Replace the flag, index and service with one repository query under the lock: "another non-free submission by the user on this question that is GRADED, or that has a `human_review_outcomes` row, excluding submissions whose AI grade was discredited".
  - Put the 3-branch decision as a private method in each use case, or as a small domain rule, with no new application service.
  - Add the report interaction to phase 1 tests and to the `ai-result-report-v1` documentation.

## Finding 7: `ShortWritingGrader`, a new template and a new `checklist[]` API reimplement the judgment engine that already grades per-item PASS/FAIL/NOT_ASSESSED with checked excerpts
- **Severity:** High
- **Location:** Phase 3, section "Architecture" (`ShortWritingGrader`, `short-writing-checklist-v1.txt`, "`EssaySubmissionFlow.grade` chọn grader theo task", the `WritingGrade` checklist field, the API `checklist[]`)
- **Flaw:** `KnowledgeJudgmentRule` already does all of the following:
  - matches model entries to candidates grouped by `criterionCode` (`judge(..., matchCriterion=true)`)
  - checks that each excerpt appears verbatim in the essay
  - downgrades a PASS that conflicts with a correction
  - truncates the reason
  `EssayKnowledgeJudge` already builds the prompt block, parses `judgments[]` from the same LLM response and stores the result as `taskKnowledgePointJudgments`, which the API already returns to the frontend. A checklist item is just a `Candidate(criterionCode = itemCode, knowledgePointId, code, name = criterion)`.
  The plan instead builds a second grader, a second prompt contract, a second grade shape, a second API field and a grader switch in `EssaySubmissionFlow`.
  The plan's rules also diverge silently from the existing rule: today a correction plus NOT_ASSESSED becomes FAIL, and the plan does not say whether SHORT keeps that. Two rule sets will drift.
  Phase 3 also misses that `ErrorType.allows(task)` matches only `TASK_1` or `TASK_2` lists. For task `SHORT`, only codes with an empty `writingTasks` list are allowed, which quietly shrinks the `corrections[]` the plan relies on.
- **Failure scenario:**
  - Two LLM pipelines to calibrate, version and keep in step.
  - The frontend has to render two judgment shapes (`taskKnowledgePointJudgments` for essays, `checklist[]` for SHORT).
  - The AI result report, stored-grade reading and the evidence rule all need branches for both shapes.
  - Phase 3 grows from "a SHORT mode" into a parallel subsystem. Meanwhile the excerpt-checking tests the plan asks for already exist for the shared rule.
- **Evidence:**
  - `services/learning-service/.../domain/mastery/service/KnowledgeJudgmentRule.java:17-19` (`Candidate(criterionCode, …)`, `Raw(criterionCode, …)`), `:24-27` (criterion-grouped `judge`), `:47-58` (verbatim excerpt check), `:60-71` (correction override)
  - `.../application/writing/service/EssayKnowledgeJudge.java:70-106` (parse, judge, `withTaskKnowledgePointJudgments`)
  - `docs/contracts/lesson-writing-v1.md:172-176` (`taskKnowledgePointJudgments` already returned)
  - `LearningContentClient.java:90-95,122` (`writingTasks.isEmpty() || writingTasks.contains(task)`)
- **Suggested fix:** Implement SHORT as a mode of the existing `EssayGrader`:
  - Omit the band criteria block.
  - Feed the checklist items as `Candidate`s with `criterionCode = item code` and reuse `judge(...)`.
  - Keep them in the existing judgments structure, with `criterionCode` acting as the item code.
  - Add only `rewrite` and a null band.
  - Make one explicit decision on the correction-to-FAIL rule for SHORT.
  - Allow SHORT in `ErrorType.allows`, or map SHORT to `TASK_2` codes.

## Finding 8: Phase 4 leaves `POST /lessons/{id}/complete` open, so the 3 "Viết cả bài" lessons can be completed without writing; it also adds a third copy of the send-to-examiner use case
- **Severity:** High
- **Location:** Phase 4, sections "Requirements" ("Bài chỉ có block viết … không cần `POST /lessons/{id}/complete`") and "Related Code Files" (`CompleteLessonUseCase` is not listed; `SubmitLessonEssayToExaminerUseCase` is created)
- **Flaw:** `CompleteLessonUseCase` refuses only lessons that contain an `isExercise()` block, and `isExercise()` excludes essay blocks by definition. Phase 7's "Viết cả bài" lessons have only TEXT and ESSAY blocks, so the existing endpoint completes them immediately. The frontend already calls this endpoint. Phase 4 changes how lessons get completed but never closes this route.
  Separately, the new `SubmitLessonEssayToExaminerUseCase` is a third near-copy of `SubmitPracticeEssayToExaminerUseCase` and `SubmitFreeWritingToExaminerUseCase`. All three do the same steps: validate, idempotent request id, store `AWAITING_EXAMINER` under the lock, then `reviews.request`.
- **Failure scenario:**
  - A learner opens a "Viết cả bài" lesson, presses the existing "complete" action (or the API is called directly), and the next lesson and topic open without any writing. This directly breaks the plan-wide acceptance rule "Bài Writing chưa nộp bài viết → bài sau `LESSON_LOCKED`" for 3 of the 13 lessons.
  - The copied examiner use case brings its own copy of `requireNoOtherGrade` and `sameEssay`, which will drift from the other two copies.
- **Evidence:**
  - `services/learning-service/.../curriculum/usecase/CompleteLessonUseCase.java:57-59` (refuses only `Block::isExercise`)
  - `LearningContentClient.java:299-300` (`isExercise = "EXERCISE" && !isEssay()`)
  - `frontend/src/features/learning-path/api/httpLearningApi.ts:402-403` (`/lessons/${lessonId}/complete`)
  - `SubmitPracticeEssayToExaminerUseCase.java:69-91,113-145` (the pattern being copied); `SubmitFreeWritingToExaminerUseCase.java` exists
- **Suggested fix:**
  - Add a 409 `LESSON_HAS_WRITING` in `CompleteLessonUseCase` for lessons with essay blocks, plus a test.
  - Make the send-to-examiner path one use case parameterised by owner (lesson block, practice item, free), or at least extract the shared store and guard logic, instead of adding a third copy.

## Finding 9: Phase 6 builds new review machinery (`WRITING_TASK` review type, `REVIEW_WRITING` source, new use case, new Content API, V78) next to an existing path that already sends a weak Writing point to an unseen practice set with essay items
- **Severity:** High
- **Location:** Phase 6, sections "Architecture" and "Related Code Files"
- **Flaw:** Most of what phase 6 needs already exists:
  - `WRITING_CRITERION` reviews already pick an unseen practice set per KP, excluding revealed and assigned packages.
  - Practice sets already contain ESSAY items, graded through the shared essay flow and counted only on the first submission of the set (`counted`).
  - Revision, examiner submission and AI result report handling already work for practice essays.
  The new `REVIEW_WRITING` source, by contrast, spreads changes across many contracts, none of which the plan lists:
  - `lesson_writing_submissions_source_check` and `chk_lesson_writing_source` (owner XOR rules)
  - the `HumanReviewUseCase` mapping `blockId != null ? "LESSON" : "PRACTICE"`, against Assessment's `source IN ('LESSON','PRACTICE')`
  - the routing by owner in `AiResultEvidenceDrop.ofEssay`
  - `isFree()` semantics in `ApplyHumanReviewResultUseCase`
  - the examiner list in the staff area
- **Failure scenario:** The phase that the plan itself calls "the largest in design" becomes larger. A review essay sent to an examiner is recorded as `PRACTICE` in Assessment, and an accepted AI result report on it drops nothing (it has no `practiceAttemptId` and no `blockId`). Either the pilot slips, or phase 6 is cut after the spike, leaving about 20 seeded review prompts unused (see Finding 10).
- **Evidence:**
  - `services/learning-service/.../writing/service/WritingCriterionReviews.java:27` (`MIN_SET_QUESTIONS = 3`), `:74-82` (unseen sets via `revealedPackageIds` and `assignedPackageIds`), `:85-92`
  - `SubmitPracticeAttemptUseCase.java:191,204,253-259` (essay items, first-count `counted`)
  - `V12__free_writing_submissions.sql:3-5,10-14` (source CHECK and owner XOR)
  - `HumanReviewUseCase.java:95` (`"LESSON" : "PRACTICE"`)
  - `assessment-service/.../V14__standalone_human_reviews.sql:6` (`source IN ('LESSON','PRACTICE')`)
  - `AiResultEvidenceDrop.java:65-78`
- **Suggested fix:**
  - Package each review SHORT prompt as a single-item `PRACTICE_SET` with no lesson (the same unlinking phase 7 already does for V63 and V67).
  - Let `WRITING_CRITERION` point to it, with `MIN_SET_QUESTIONS` set to 1 for sets that contain only essays.
  - Reuse the practice essay flow, which phase 3 already teaches about SHORT.
  - This removes V78, the new review type, the new source, the new use case and the new Content API. What is left is the "done when the reviewed KP's items all pass on the essay or one of its revisions" rule and the rotation to the next prompt.

## Finding 10: Phases 6 and 7 depend on each other (V163 waits on the phase 6 spike, phase 6 depends on 7), and the planned pool of 2 prompts per KP fails the existing minimum-size rule
- **Severity:** Medium
- **Location:** plan.md, sections "Phases" (6 depends on 3, 4, 7) and "Thứ tự gợi ý" (7 before 6); Phase 7, section "Requirements" ("Kho đề ôn … đóng gói theo quyết định spike phase 6"); Phase 6, "Implementation Steps" step 1
- **Flaw:**
  - Phase 7 writes V163 (the review pool) before phase 6's spike decides how the pool is packaged.
  - Once merged, migrations are immutable (phase 7 step 4).
  - If the pool is packaged as practice sets (the cheapest option, Finding 9), 2 prompts per KP grouped into one set fall below the minimum of 3 questions per set used by `practiceSetAvailability`, so no review is ever offered.
  - If the spike cuts phase 6 (which the plan allows), V163's about 20 prompts become unused content that still needs expert review.
- **Failure scenario:** V163 merges with a packaging that phase 6 then rejects. A corrective V164 follows, plus a second round of content review on the local app, and the pilot ships with Writing reviews that silently never appear, because `available` is empty for every Writing KP.
- **Evidence:**
  - `WritingCriterionReviews.java:27` (`MIN_SET_QUESTIONS = 3`), `:79-80` (`practiceSetAvailability(pointIds, …, MIN_SET_QUESTIONS)`)
  - Plan phase 7: "Kho đề ôn: 2 đề SHORT / KP Writing … đóng gói theo quyết định spike phase 6"
  - plan.md table: phase 6 depends on "3, 4, 7"
- **Suggested fix:**
  - Run the phase 6 spike before phase 7 starts. It is half a day.
  - Move the review pool out of V163 into a phase 6 migration, so the pool ships with the code that uses it, or is not created at all if phase 6 is cut.
  - Set the packaging rule (one prompt per set, minimum 1 for essay sets) in the plan now.

---

## Not raised (checked, no finding)
- `learning.mastery.rebuild-on-startup` exists (`MasteryProfileBackfillRunner.java:10,20`).
- The topic gate with a single essay works: an essay passes when its band reaches the pass band (`GateResultAssembler.java:56-66`), and the gate passes at 70% (`PassMark.java:7,15-16`), so a one-item gate is a binary pass or fail.
- The frontend already labels the `INSUFFICIENT` tier "Chưa đủ dữ liệu" (`frontend/src/features/learning-path/lib/treeMeta.ts:14`). Phase 8 only needs a copy change, not a new component.

## Unresolved questions
- Should a counted first essay whose AI grade is later discredited (accepted AI result report) free the question so the next essay counts? This is a product question and affects Findings 5 and 6.
- Are any non-6.0 courses still carrying ESSAY practice sets? If not, the phase 1 "examiner rule also for practice essays" covers a path phase 7 removes.

Status: DONE_WITH_CONCERNS
Summary: 10 findings, all backed by code citations. Two block the pilot outright: SHORT grades break the existing DB check on `overall_band` (no migration planned), and Phase 5 misses the Assessment and rubric constraints that reject SHORT reviews. Phases 1, 2, 3 and 6 can each drop a new abstraction (counting flag and index, `origin` and writer, `ShortWritingGrader`, review type and source) in favour of mechanisms that already exist.
