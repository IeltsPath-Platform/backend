# Red-team review: failure mode analyst (flow tracer)

Plan: `plans/261206-2315-writing-learning-redesign/` (plan.md + phase-01 … phase-09)
Method: traced lesson essay submit → WritingGradingJob → settle/finish; human review request → HumanReviewCompletedListener → ApplyHumanReviewResultUseCase; lesson exercise submit → completion → LessonAccess gates; assessment-completed → ApplyAssessmentResultUseCase. Grep/Read only, no build or test run.

## Finding 1: SHORT writing with null `overall_band` can never reach GRADED (DB CHECK and aggregate both block it)
- **Severity:** Critical
- **Location:** Phase 3, sections "Requirements" (`overall_band = null`) and "Related Code Files" (no migration listed)
- **Flaw:** The plan stores SHORT grades with `overall_band = null`. The table rejects that: a GRADED row must have a non-null band. The aggregate also works out `passed` from `grade.overallBand()`. No phase adds a migration to relax the CHECK. Phase 3 lists no migration at all, and V76/V77/V78 do other things.
- **Failure scenario:** A Premium learner, or anyone submitting a free SHORT revision (`pointCost == 0`), submits. `WritingGradingJob.grade` → `settlement.settle` → `finish` → `submission.markGraded` → `essays.save`, and the save fails with a check violation. The job catches `RuntimeException` and only logs it. The row is now PAYMENT_PENDING, and only GRADING rows get reclaimed, so nothing retries it. Every later GET calls `settle` and fails the same way. Phase 4 counts a block as done only when it is GRADED, so the lesson never completes and the next lesson stays `LESSON_LOCKED` for good. A non-Premium learner gets debited first (`charge` debits before `finish`), then hits the same failure on every read.
- **Evidence:**
  - `learning-service/.../db/migration/V59__premium_free_grading.sql:4-6`: `CHECK (status <> 'GRADED' OR (result IS NOT NULL AND overall_band IS NOT NULL AND passed IS NOT NULL ...))`
  - `WritingSubmission.java:210`: `this.passed = prompt.passBand() != null && grade.overallBand().compareTo(prompt.passBand()) >= 0;` (SHORT has no passBand, so passed is always false, or an NPE if the order is changed)
  - `WritingGradingJob.java:71-81` (a RuntimeException is only logged); `EssaySubmissionFlow.java:146-150` (debit happens before `finish`)
  - Plan phase 3: "`passed` của bài = … `overall_band` = null."
- **Suggested fix:** Add a learning migration in phase 3 (for example V77, shifting the others) that relaxes the CHECK to `overall_band IS NOT NULL OR prompt_snapshot->>'task' = 'SHORT'`. Move the `passed` rule into the aggregate, branching on task. Add a Testcontainers test that saves a GRADED SHORT row.

## Finding 2: The `questionId` key splits pre-deploy and post-deploy essays, and the V76 backfill cannot be written in SQL
- **Severity:** High
- **Location:** Phase 1, section "Architecture" (COALESCE key, V76 backfill)
- **Flaw:** (a) The Learning DB has no `question_id` anywhere, and the qvid→questionId mapping lives only in Content's database. V76 therefore cannot backfill `question_id`. Old rows stay keyed by `question_version_id`, while every new row (including revisions, whose prompt is rebuilt from Content at submit time) is keyed by `questionId`. `hasCountedSubmission(userId, Q)` and the partial unique index compare different values, so they never see the old counted essay. (b) The backfill rule "earliest GRADED with `lesson_writing`/`human_review` evidence" cannot be expressed in SQL. `kp_evidence` has no submission column, and the link is a UUIDv5 hash (`forWriting(submissionId, kp)`, `forHumanReview(reviewId, kp)`). No `uuid-ossp`/`pgcrypto` extension is installed. `lesson_writing` evidence also has a NULL `question_version_id`.
- **Failure scenario:** Essay A was graded and counted before deploy, and its row keeps `question_id` NULL, so it is keyed by qvid1. After deploy the learner revises A. `startGrading` builds the prompt from `block.questions().getFirst()`, which now carries `questionId` Q. Then `hasCountedSubmission(Q)` returns false, so the revision becomes counted and writes evidence again. This reopens exactly the hole phase 1 sets out to close. If Learning is deployed before Content sends `questionId`, every row created in that window is also keyed by qvid.
- **Evidence:**
  - Grep `question_id|questionId` across `learning-service/src/main/resources/db/migration` gives 0 matches.
  - `SubmitLessonEssayUseCase.java:187-189`: revision prompt is `EssayPrompts.of(block.questions().getFirst())`, read fresh from Content.
  - `LessonEvidenceReference.java:33-34, 51-53`: `uuid5(WRITING_NAMESPACE, submissionId + ":" + kpId)`
  - `V1__learning_schema.sql:90-103` (`kp_evidence`: no submission id); grep `uuid-ossp|uuid_generate_v5|pgcrypto` in learning migrations gives 0 matches.
  - `SubmitLessonEssayUseCase.java:233-234`: evidence is built with `KnowledgeEvidence.of(...)` and no `forQuestion`, so `question_version_id` is NULL.
  - Plan: "Dòng cũ không có `question_id` … khoá = `COALESCE(question_id, question_version_id)`".
- **Suggested fix:** Run the backfill in Java, as a Flyway Java migration or a one-time ApplicationRunner that holds the learner lock. It should ask Content for qvid→questionId and recompute the uuid5 references to find the earliest counted essay. Until that finishes, fail closed: treat any NULL-`question_id` counted row as matching every version of its question, using a Content-provided list of version ids. Also deploy Content first and gate on it.

## Finding 3: The Writing evidence filter silently turns off error-trap reviews from Writing multiple-choice questions
- **Severity:** High
- **Location:** Phase 2, sections "Requirements" ("vẫn tạo ôn tập … `ErrorTrapEvidence.dueReviews` phải nhận danh sách chưa lọc") and "Risk Assessment"
- **Flaw:** Trap knowledge points take their skill from the parent KP. For example, `TRAP_LINKER_MISUSE` has parent `DEMO_WRITING_LINKING`, so its skill is WRITING. Objective `error_trap` evidence on those KPs is what moves their mastery profile. `ErrorTrapReviews.due()` ignores the evidence list it is given and decides from the stored profile: the trap KP must have a profile, and its tier must be PRIORITY. If `MasteryEvidenceWriter` drops OBJECTIVE evidence on WRITING KPs, trap profiles stop moving, and passing the unfiltered list does not help. V77 also leaves old objective `error_trap` rows in place, so a learner keeps a frozen trap profile from old data.
- **Failure scenario:** A learner keeps choosing the wrong connector in a Writing lesson's multiple-choice block. The `error_trap` evidence is filtered out, so `findErrorTrapProfiles` has no PRIORITY row and `due()` returns an empty list. No ERROR_PATTERN review is ever created. That contradicts the plan's "Giữ bộ bẫy lỗi trắc nghiệm hiện có (chỉ để luyện)" and acceptance item "vẫn tạo ôn tập khi sai".
- **Evidence:**
  - `content-service/.../V79__error_trap_knowledge_points.sql:5-11` and `V118__map_grammar_error_codes_to_knowledge_points.sql:24-30`: trap KP `skill` = `parent.skill`, `topic_id` = `parent.topic_id`
  - `V80__seed_error_trap_practice_data.sql:21-22`: `'LINKER_MISUSE' … 'DEMO_WRITING_LINKING' … 'WRITING'`
  - `ErrorTrapReviews.java:147-160`: `filter(byTrap::containsKey)` … `if (byTrap.get(trapKp).tier() != MasteryTier.PRIORITY) continue;`
- **Suggested fix:** Decide this explicitly. Either exempt trap KPs (catalog `parent_kp_id IS NOT NULL`) from the WRITING filter, or rewrite trap-review eligibility so it no longer depends on mastery profiles. Add a test: a wrong Writing multiple-choice answer three times in a row must still create an ERROR_PATTERN review. Make V77 consistent with whichever rule is chosen.

## Finding 4: V77 cannot tell essay and objective `assessment` evidence apart, and the single-writer design does not fit the rebuild call sites
- **Severity:** High
- **Location:** Phase 2, sections "Architecture" (V77, `MasteryEvidenceWriter`) and "Success Criteria" ("grep `evidence.append(` chỉ còn trong writer")
- **Flaw:** (a) Assessment evidence is written with `question_version_id = NULL`: `KnowledgeEvidence.assessment` uses the six-argument constructor, and `ApplyAssessmentResultUseCase` never calls `forQuestion`. The V77 rule "`assessment` có `question_version_id` không thuộc câu essay đã chấm" has nothing to compare. `NOT IN` would delete nothing, and `NOT EXISTS` would delete everything, including evidence from topic-gate and course-gate essays. The only real link is `uuid5(resultId, version, itemResultId, kp)`, which SQL cannot compute here. (b) V77 says nothing about objective `error_trap` rows. (c) `MasteryEvidenceWriter.record` wraps append plus `recordEvidence` (RECORD mode). Two call sites append and then call `rebuild` instead: human review (after removing the AI evidence) and assessment regrade. Forcing them through `record`, as the success criterion requires, either changes their mode or keeps the old pairing, which breaks the grep rule.
- **Failure scenario:** On a demo DB with a TOPIC_GATE essay result, V77 written with `NOT EXISTS` deletes the essay-derived WRITING evidence, which is exactly the production evidence the plan says to keep. The rebuild then lowers those KPs. Written with `NOT IN`, it leaves every objective assessment Writing row in place, and the acceptance item "không có dòng kp_evidence … bài kiểm tra" fails.
- **Evidence:**
  - `KnowledgeEvidence.java:32-36` (assessment factory, no qvid); `ApplyAssessmentResultUseCase.java:155-157`
  - `LessonEvidenceReference.java:56` `forAssessment(resultId, resultVersion, itemResultId, kpId)`
  - `JdbcAssessmentEssayLookup.java:45-57`: the existing code resolves essay items through `question_attempt_events` + `assessment_result_versions`, not through `kp_evidence.question_version_id`
  - `ApplyHumanReviewResultUseCase.java:223-226` (`append` then `profiles.rebuild`); `ApplyAssessmentResultUseCase.java:160-165` (`append` then `rebuild` on regrade); `MasteryProfileUpdater.java:79-105` (RECORD and REBUILD are different modes)
- **Suggested fix:** Do the V77 cleanup in Java. For each assessment attempt, resolve essay items through `findEvidenceKey`-style joins, recompute the references, and delete the rest. Add `error_trap` to the cleanup, or exempt it per Finding 3. Give the writer two entry points (`record`, and `replaceAndRebuild(removedKps, appended)`), and state the grep rule as "no `KnowledgeEvidenceRepository.append` outside the writer".

## Finding 5: Lesson completion inside `finish` needs Content data the job path never loads, so Content gets called under the learner lock after the debit
- **Severity:** High
- **Location:** Phase 4, sections "Architecture" (shared `LessonCompletion` called from `SubmitLessonEssayUseCase.finish`) and "Risk Assessment" ("phải nằm trong cùng transaction với GRADED, dưới learner lock")
- **Flaw:** Completing a lesson needs four things: the lesson's block list (all exercise blocks passed and all writing blocks done), `LessonAccess.refresh(userId, lesson, …)`, the topic's lesson summaries for `TopicCompletion`, and the lesson's practice sets for `PracticeProgress.refreshPassForLesson`. `finish` has only the submission. Its pre-read (`seeded`) fetches only the KP sequence. When the summaries or sets are not passed in, `TopicCompletion` and `PracticeProgress` call Content themselves. In the job and GET-settle paths that call would happen inside the transaction while holding the learner lock. The codebase avoids exactly this everywhere else.
- **Failure scenario:** Content is slow, so the learner lock is held for the whole HTTP timeout and every other write for that learner queues behind it. If Content is down, `finish` throws after `charge` has already debited. The row stays PAYMENT_PENDING, the job does not reclaim it, and GET retries hammer Content. A Premium learner's lesson stays incomplete, and the next lesson `LESSON_LOCKED`, until they open the result page again.
- **Evidence:**
  - `SubmitLessonEssayUseCase.java:151-158` (`seeded` reads only `knowledgePointSequence`); `:209-251` (`finish` loads no lesson)
  - `TopicCompletion.java:36`: `if (published == null) published = content.getTopicLessons(topicId);`
  - `PracticeProgress.java:79-81`: `var sets = content.lessonPracticeSets(lessonId);`
  - Convention: `CompleteLessonUseCase.java:45-49` ("Content is read first … the rules run under the lock"); `ApplyHumanReviewResultUseCase.java:57-59`
  - `EssaySubmissionFlow.java:146-150` (debit happens before `finish`); `WritingGradingJob.java:64-81` (only GRADING rows are claimed)
- **Suggested fix:** Extend `seeded()`/`RemoteReads` to pre-read the lesson, topic summaries and practice sets, with an inside-lock fallback only for tests. Also make completion self-healing: recompute "all blocks done" on `GetLessonUseCase` and on exercise submit, so a missed completion repairs itself without a write in the job path.

## Finding 6: `POST /lessons/{id}/complete` lets a learner finish a "Viết cả bài" lesson without writing anything
- **Severity:** High
- **Location:** Phase 4, sections "Requirements" ("Bài chỉ có block viết … không cần `POST /lessons/{id}/complete`") and "Related Code Files" (`CompleteLessonUseCase` not listed)
- **Flaw:** `CompleteLessonUseCase` refuses only when a lesson has an `isExercise()` block, and essay blocks are deliberately excluded from `isExercise()`. A lesson made of theory plus one essay block, which is exactly the new "Viết cả bài" lesson, passes that check and completes at once. The plan keeps `isExercise` as it is and never touches this use case.
- **Failure scenario:** The learner opens the "Viết cả bài" lesson. The frontend's complete action, or a direct API call, hits `/complete`. The lesson is marked completed, the next lesson and the topic test unlock, and no essay was ever written. That defeats phase 4's core gate and the acceptance item "Bài Writing chưa nộp bài viết → bài sau `LESSON_LOCKED`".
- **Evidence:**
  - `CompleteLessonUseCase.java:57-61`: `if (lesson.blocks().stream().anyMatch(Block::isExercise)) throw …; … progress.complete(...)`
  - `LearningContentClient.java:299-305` (`isExercise` = `"EXERCISE" && !isEssay()`, confirmed in the plan's own Validation Log)
  - Frontend calls it: `frontend/src/features/learning-path/pages/LessonPage.tsx:178-184`, `api/httpLearningApi.ts:402-403`
- **Suggested fix:** Add `CompleteLessonUseCase` to phase 4. It must refuse (409 `LESSON_HAS_WRITING`) while any essay block is not done, and it should call the same shared `LessonCompletion` predicate. Add a test for the bypass. Make sure the frontend does not show "complete" for lessons that have writing blocks.

## Finding 7: Sending an essay straight to the examiner has no defined transaction boundary for "block done"
- **Severity:** High
- **Location:** Phase 4, sections "Requirements" ("tạo bài `AWAITING_EXAMINER`, trừ credit, tạo review; block xong ngay") and "Architecture" (`passBlock`, "Huỷ giám khảo không bỏ đánh dấu")
- **Flaw:** The pattern being copied runs in two steps: (1) store the AWAITING_EXAMINER essay inside a transaction under the lock, then (2) `HumanReviewUseCase.request` with no transaction and no lock (spend the credit, create the review in Assessment, insert the request row). The plan does not say where `passBlock` and completion run. Inside step 1, the block is marked done before any credit is spent or review created, and phase 4 makes that permanent. After step 2, it needs a third lock and transaction plus Content pre-reads, and the plan does not design that. Learning also keeps no local "cancelled" state, so "yêu cầu giám khảo còn hiệu lực (chưa huỷ)" cannot be checked under the lock.
- **Failure scenario (step 1 variant):** A learner with no examiner credit sends the essay to an examiner. The essay row is saved and the block is marked done, then `consumeCredit` or `createReview` is refused (`EXAMINER_UNAVAILABLE`). The lesson is complete, nobody ever reviews the essay, and the existing comment already admits this orphan state ("an essay whose examiner request never went through").
- **Failure scenario (step 2 variant):** The process crashes after `requests.insert` and before the completion transaction. The review exists but the block is not done, and nothing reconciles it unless the learner resends the same requestId.
- **Evidence:**
  - `SubmitPracticeEssayToExaminerUseCase.java:84-89` (store in a transaction, then `reviews.request` with "No transaction is open"); `:130-133` (an orphan AWAITING_EXAMINER essay with no request is an expected state)
  - `HumanReviewUseCase.java:23-31, 75-107` (no transaction, credit is spent before the review); `:122-128` (`cancel` writes nothing locally)
- **Suggested fix:** Specify the order: mark done in a separate idempotent transaction under the lock, only after `requests.insert` succeeds, with lesson data pre-read. Make the same-requestId resend re-run that step. Have `GetLessonUseCase` reconcile from `human_review_requests`, so an essay with a stored request makes its block done. Never mark the block done in the storing transaction.

## Finding 8: The "first counted essay per prompt" rule is bypassed through Practice, and phase 7 reuses Practice prompts in lessons
- **Severity:** High
- **Location:** Phase 1, section "Requirements" ("Đường AI của practice essay … giữ nguyên"; "luật giám khảo … áp cho cả practice essay"); Phase 7, section "Requirements" ("Viết cả bài … dùng lại đề V63/V67")
- **Flaw:** Practice essays never set `counts_for_mastery`. The AI path is left unchanged, and the V76 backfill flags only rows with `lesson_writing`/`human_review` evidence, not `practice_set`. Worse, when a Practice attempt is submitted and its essay went to an examiner, `SubmitPracticeAttemptUseCase` writes `practice_set` evidence on the question KPs from the examiner's pass, with no counting check. Meanwhile phase 7 makes the V63/V67 Practice essay prompts into lesson "Viết cả bài" blocks.
- **Failure scenario:** A learner wrote V63 essay Q in Practice earlier, so `practice_set` evidence exists and no row is flagged. After the regroup, Q appears as the "Viết cả bài" block, and the lesson essay sees no counted row, so it counts again. That is two evidence rows for one prompt, and MP-1 removes duplicates only "inside a week". Second path: the learner's lesson essay on a prompt is counted, then they send a Practice essay on the same question to an examiner. Phase 1 says the examiner result writes no evidence, but submitting the attempt still writes `practice_set` evidence on the question KPs (L247-250, L278-281).
- **Evidence:**
  - `SubmitPracticeAttemptUseCase.java:247-250` (`essayGrade.byExaminer()` → `evidenceByKp.put(kp, grade.correct())`), `:278-281` (`if (counted) … KnowledgeEvidence.of(…PRACTICE_SET…)`), where `counted` is per set, not per prompt
  - `KnowledgeEvidence.java:9-10` (MP-1 removes duplicates of the same question only within a week)
  - Plan phase 7: "Task 1 đầy đủ (đề V63/V67 + ảnh có sẵn)"
- **Suggested fix:** Apply `WritingMasteryCounting` to the Practice essay AI path and to the attempt-submit examiner branch as well, or state that Practice essays never count. Include practice essays in the V76 backfill, joining `practice_set` by `forPracticeSet(attemptRequestId, qvid, kp)` in Java. Have phase 7 seed fresh prompts for the "Viết cả bài" lessons instead of reusing Practice prompts.

## Finding 9: An upheld AI-result report removes the counted essay's evidence but leaves the prompt marked as counted
- **Severity:** Medium
- **Location:** Phase 1, sections "Requirements" / "Architecture" (counting flag); Phase 2 call-site list (names `AiResultEvidenceDrop` as an append site, but it only removes)
- **Flaw:** `ResolveAiResultReportUseCase` → `AiResultEvidenceDrop.ofEssay` deletes the `lesson_writing` evidence of a reported AI grade. Phase 1 adds `counts_for_mastery` but never says what happens to it when that evidence is taken back. The flag stays true and the partial unique index keeps the slot.
- **Failure scenario:** A learner's first essay on a prompt is counted. They report a wrong AI score, and staff uphold it. The evidence is deleted and the profiles rebuilt. Every later essay or examiner review on that prompt is "not first", so it writes nothing. The learner can never earn mastery from that prompt, and with phase 7's "≥ 3 essays per KP" a single upheld report removes a third of a KP's possible data.
- **Evidence:**
  - `ResolveAiResultReportUseCase.java:123-126` (`evidenceDrop.drop` → `profiles.rebuild`)
  - `AiResultEvidenceDrop.java:65-75` (removes `forWriting(essay.id(), point)` rows; touches no submission state)
- **Suggested fix:** On an upheld report against a counted essay, clear `counts_for_mastery` in the same transaction, so the next successful grade on that prompt counts. Or make the examiner re-grade, if one exists, the counted one. Add this as phase 1 test case 11.

## Finding 10: Cross-service deploy order and SHORT-blind hops break both live flows
- **Severity:** Medium
- **Location:** plan.md, section "Nhánh và PR" (four independent backend PRs); Phase 5, section "Architecture"; Phase 9, section "Risk Assessment"
- **Flaw:**
  - (a) Nothing stops the content seed PR (V160–V163) from being deployed before the Learning SHORT support (phases 3–4). Today's Learning cannot handle `task: "SHORT"`: `WritingTask.parse` returns empty, and `flow.validate(essayText)` applies the global 50-word minimum at L98, before the lesson or prompt is even loaded. A 20-word SHORT answer gets a 422, and the lesson can never be finished. Phase 3's `validate(prompt, text)` also needs that call moved after the lesson load and onto the replay path.
  - (b) Phase 5 handles SHORT only in `HumanReviewUseCase.request`. `ApplyHumanReviewResultUseCase.readContent` still calls `content.getActiveRubric(essay.prompt().task())` on every event, before any branch. For SHORT that lookup has no rubric to return, and the listener treats every non-IllegalArgument failure as temporary and retries.
- **Failure scenario:**
  - (a) Content deploys first. Each 6.0 Writing lesson now has a SHORT block nobody can submit, while the Practice tab is already gone (V160), and learners are stuck.
  - (b) An examiner finishes a SHORT review. The `/rubrics/active?task=SHORT` lookup fails, `retry.retryLater` runs until the message is dead-lettered, and the learner never sees the result or the mastery change.
- **Evidence:**
  - `WritingTask.java:7-27` (only TASK_1/TASK_2); `WritingSettings.java:23` (`minWords` default 50); `SubmitLessonEssayUseCase.java:98` (`flow.validate(essayText)` runs before `content.getLesson` at L112)
  - `ApplyHumanReviewResultUseCase.java:142-159` (rubric read unconditionally in `readContent`); `HumanReviewCompletedListener.java:49-52` (retry on any RuntimeException); `HumanReviewCompletedParser.java:38-42` (`criteria` array is required)
  - Plan phase 9 risk only covers "Content và Learning đọc trường mới dạng tuỳ chọn trước, Assessment phát sau". It says nothing about the content seed depending on Learning.
- **Suggested fix:** Put a hard deploy order in plan.md: Learning (1–4) → Content contract → Assessment V39 → Content seed V160–V163, and either feature-flag the seed or release it in the same rollout. In phase 5, branch `readContent` on SHORT before any rubric lookup. Keep `criteria: []` in SHORT events so older Learning parsers accept them. Add a contract test that pushes a SHORT event through `ApplyHumanReviewResultUseCase` end to end.

---

Status: DONE_WITH_CONCERNS
Summary: Tracing the four flows turned up one Critical blocker: a GRADED SHORT row with a null band violates the V59 CHECK, so SHORT submissions stick at PAYMENT_PENDING and the lesson never completes. Nine more findings are backed by code: a question key that cannot be backfilled, trap reviews that stop, a V77 rule that cannot work, completion missing Content data and lock design, a `/complete` bypass, an undefined examiner-path boundary, counting bypasses through Practice and AI-result reports, and deploy-order gaps.
Concerns: Nothing was built or run. Severities assume the plan is implemented as written.

Unresolved questions:
1. Should trap KPs under WRITING keep objective mastery? (Product call: it decides Finding 3.)
2. Is the demo DB (the h2 seed) expected to survive V76/V77 unchanged, or is a reseed acceptable? This decides how much Java backfill Findings 2, 4 and 8 really need.
