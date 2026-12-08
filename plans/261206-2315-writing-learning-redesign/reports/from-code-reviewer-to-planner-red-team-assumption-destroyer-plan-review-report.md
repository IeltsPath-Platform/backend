# Red-team plan review — Assumption Destroyer / Scope Auditor

Plan: `plans/261206-2315-writing-learning-redesign/` (plan.md + phase 01–09). Source of product truth: `plans/reports/brainstorm-261205-2317-writing-learning-redesign-report.md`.
Method: every claim checked by Grep/Read against backend + frontend code. No build/test run (not in scope).

## Finding 1: Brainstorm decision "topic gate must reach band" is not implemented by any phase
- **Severity:** Critical
- **Location:** Phase 7, sections "Requirements" (Kiểm tra chặng) and "Risk Assessment"; plan.md "Acceptance"
- **Flaw:** Brainstorm §2 fixes "Cổng qua chặng: Bài kiểm tra chặng **phải đạt band**". Today the first topic test completes the topic and opens the next one at any score. Phase 7 only says "pass theo band đề" and treats it as "kiểm ở bước 1, nếu thiếu thì thêm task backend nhỏ". The grading part already works. The gate rule is the missing part, and it is not small: it is the shared, cross-skill topic-progress rule. plan.md Acceptance does not mention it at all.
- **Failure scenario:** A learner fails the Task 1 essay of the topic test (essay graded 0/1). `recordFirstTest` marks the topic COMPLETED and the next Writing chặng opens. Every phase's tests pass, and the product decision is silently dropped. If someone adds it late as a "small task" by changing `applyTopicGate`, Reading/Listening topics also change behaviour. Brainstorm §2 says R/L/S must stay unchanged.
- **Evidence:**
  - `services/learning-service/.../assessment/usecase/ApplyAssessmentResultUseCase.java:217-241`: "The first topic test ever taken finishes the topic ... whatever the percent; 70% or more also passes the topic"; `curriculum.recordFirstTest(...)` runs whatever `passed` is.
  - `AGENTS.md` §3.8: "lần thi topic test đầu tiên (điểm nào cũng được) hoàn tất topic ... và mở topic sau".
  - `assessment-service/.../GateResultAssembler.java:62-63`: an essay item only passes or fails by `band >= passBand`. So the "band" grading exists, but the gate ignores it.
  - Plan phase-07 L41 says "pass theo band đề". Phase-07 L93 says "nếu thiếu thì thêm task backend nhỏ".
- **Suggested fix:** Add an explicit backend task, either a phase 7a or one inside phase 4: a skill-scoped topic-gate rule (a WRITING topic opens the next topic only when PASSED), retake semantics, how this interacts with mid-course score / `CourseScoreCalculator`, regression tests for R/L, and a plan.md acceptance line.

## Finding 2: Completing a lesson from `SubmitLessonEssayUseCase.finish` needs Content reads that finish never makes (transaction/lock violation)
- **Severity:** Critical
- **Location:** Phase 4, sections "Architecture" and "Risk Assessment" (the risk only says "cùng transaction với GRADED, dưới learner lock")
- **Flaw:** Lesson completion is not pure state. It needs the lesson's block list, the topic's lesson summaries (`TopicCompletion.onLessonCompleted(..., remote.summaries())`) and the lesson's Practice sets (`practice.refreshPassForLesson(..., sets)`). All three come from Content. `finish` runs inside `RemoteReads.run(transaction, seeded(...), ...)`, and `seeded` prefetches only `knowledgePointSequence`. It is also called from the background `WritingGradingJob` (Premium) and from the learner's next read, and neither path loads the lesson. The plan never says how these reads move outside the transaction.
- **Failure scenario:** An implementer calls `LessonCompletion` from `finish`. It reads Content inside the transaction under the advisory lock. This breaks AGENTS.md §3.9/§5 ("TUYỆT ĐỐI KHÔNG giữ transaction hoặc khóa khi gọi HTTP"). With `remote-call-guard=FAIL` (compose default) every lesson essay grade fails at settle. In unit tests it passes, because "Test dùng Content giả nên guard không thấy lời gọi Content" (CLAUDE.md §4). Alternatively, completion is skipped in the job path, and Premium learners whose essays settle in the background never get the lesson completed.
- **Evidence:**
  - `SubmitLessonEssayUseCase.java:134-135` (`RemoteReads.run(transaction, seeded(charged), ...)`); `:151-158` (only the KP sequence is prefetched); `:209-251` (`finish` has no lesson, summaries or practice sets).
  - `CompleteLessonUseCase.java:46-49`: "Content is read first (the lesson, its topic's lessons, the Practice sets)", then used at `:63-64`.
  - `SubmitLessonExerciseUseCase.java:182-184, 296-299`: Practice sets prefetched with `Prefetched` before the transaction.
- **Suggested fix:** Phase 4 must specify a `RemoteReads` contract for `seeded()`: lesson, `remote.summaries()`, lesson Practice sets and topic sequence, keyed per submission. Do the same for the new `SubmitLessonEssayToExaminerUseCase`. Add a test that runs `finish` with a Content stub that throws when called inside a transaction.

## Finding 3: `POST /lessons/{id}/complete` lets a learner finish a "Viết cả bài" lesson without writing
- **Severity:** High
- **Location:** Phase 4, sections "Requirements" ("không cần `POST /lessons/{id}/complete`") and "Related Code Files" (CompleteLessonUseCase is not listed)
- **Flaw:** `CompleteLessonUseCase` refuses only lessons that have `isExercise()` blocks. `isExercise()` explicitly excludes essay blocks. A lesson made of TEXT + one ESSAY block (exactly what phase 7 seeds as "Viết cả bài") is therefore completable via `/complete` with no submission. Phase 4 changes `SubmitLessonExerciseUseCase` and `GetLessonUseCase` but leaves this entry point open.
- **Failure scenario:** A learner (or a stale or alternative client) calls `POST /api/learning/lessons/{vietCaBai}/complete`. The lesson is completed and the topic test is assignable. This breaks the plan.md acceptance line "Bài Writing chưa nộp bài viết → bài sau `LESSON_LOCKED`". The frontend hides the button only because it counts `block.type === 'EXERCISE'`, so the server has no rule of its own here.
- **Evidence:**
  - `CompleteLessonUseCase.java:57-59`: `if (lesson.blocks().stream().anyMatch(Block::isExercise)) throw ... LESSON_HAS_EXERCISES`.
  - `LearningContentClient.java:299-305`: `isExercise()` = `"EXERCISE".equals(blockType) && !isEssay()`.
  - Frontend `LessonPage.tsx:164-165`: the client-side guard only.
- **Suggested fix:** Add `CompleteLessonUseCase` to phase 4. Refuse when any essay block is not "done", using the same `LessonCompletion` service. Add a test: essay-only lesson, `/complete` without a submission → 409.

## Finding 4: The practice-essay examiner hole the brainstorm names stays open (and becomes double counting)
- **Severity:** High
- **Location:** Phase 1, "Requirements" ("Đường AI của practice essay ... giữ nguyên ... luật giám khảo ở trên áp cho cả practice essay") and "Architecture" (backfill)
- **Flaw:** The `counts_for_mastery` flag is set only by `SubmitLessonEssayUseCase.finish` and the examiner path. Practice-set AI evidence is written per package at set submission (`counted`) and never flags any submission. So for practice essays, "Đề chưa có bài nào được tính" is always true until an examiner result arrives. The V76 backfill also considers only `lesson_writing`/`human_review` evidence, not `practice_set`.
- **Failure scenario:** Attempt 1 of a practice set writes AI `practice_set` evidence for essay E1, with no flag. The learner retakes the set (`counted=false`) and sends E2 to an examiner. Phase 1 logic finds no flagged submission on the question, so E2 becomes "counted" and writes `human_review` evidence. `aiReferences(E2)` only removes E2's own references, so E1's AI rows stay. The result is double evidence from a retake, which is exactly brainstorm §1 problem 2 ("bài trong lượt làm lại bộ, gửi giám khảo vẫn cộng mastery"). Phase 7 removes practice only from 6.0, so the other courses keep this path (plan.md: "các khoá khác tự hưởng luật mastery mới").
- **Evidence:**
  - `SubmitPracticeAttemptUseCase.java:204` (`counted = !revealed.contains(packageId)`), `:278` (evidence only when counted, no submission flag).
  - `ApplyHumanReviewResultUseCase.java:251-262`: AI references are computed for the reviewed essay only.
  - Brainstorm L18: "bài trong lượt làm lại bộ, gửi giám khảo vẫn cộng mastery".
  - Phase-01 tests 9–10 cover only "practice essay gửi thẳng" and lesson cases.
- **Suggested fix:** When a counted practice set writes essay evidence, set `counts_for_mastery` on that essay submission. Extend the V76 backfill to `practice_set` essay evidence. Add test: "practice retake essay sent to examiner → no evidence".

## Finding 5: The V76 backfill and V77 cleanup cannot identify the rows they claim to target
- **Severity:** High
- **Location:** Phase 1, "Architecture" (backfill V76); Phase 2, "Architecture" (V77 `assessment` predicate)
- **Flaw:**
  1. V77 deletes `assessment` evidence "có `question_version_id` không thuộc câu essay đã chấm". Assessment evidence is never written with a `question_version_id`: it is always NULL. A `NOT IN`/`NOT EXISTS` predicate then either deletes every Writing assessment row, including topic-test essays (the 1.0-weight evidence MP-1 sufficiency depends on), or deletes none. The runtime classification in phase 2 can use `JdbcAssessmentEssayLookup`, but the SQL migration has no equivalent join key. `source_reference_id` is a UUIDv5 hash and the database has no `uuid-ossp`.
  2. The V76 backfill picks the "bài GRADED có evidence `lesson_writing`/`human_review` sớm nhất". Evidence rows reference `uuid5(WRITING_NAMESPACE, submissionId:kpId)`, which cannot be joined back in SQL without `uuid_generate_v5`. Examiner-only essays stay `AWAITING_EXAMINER` forever, so the `GRADED` filter skips them even though they carry `human_review` evidence.
- **Failure scenario:** After deploy plus the rebuild, Writing KPs lose their topic-test evidence (variant: delete all), or quiz-derived assessment evidence survives (variant: delete none). Learners whose first essay went straight to an examiner get no flag, so their next AI essay on the same question is counted again.
- **Evidence:**
  - `ApplyAssessmentResultUseCase.java:155-157`: `KnowledgeEvidence.assessment(...)` with no `.forQuestion(...)`.
  - `KnowledgeEvidence.java:32-36`: the `assessment` factory leaves `questionVersionId` null.
  - `LessonEvidenceReference.java:51-58`: `forWriting`/`forAssessment` are uuid5.
  - Grep `uuid_generate_v5|uuid-ossp` in learning migrations: 0 matches.
  - `WritingSubmission.java:17`: "an essay sent to an examiner is AWAITING_EXAMINER from the start and stays so".
- **Suggested fix:** Key both migrations on `question_attempt_events`. Writing events carry `source_reference_id = submission.id` and `first_submission` (`SubmitLessonEssayUseCase.java:221-223`). Assessment events carry `source_reference_id = item_result_id` and `question_version_id`, as `JdbcAssessmentEssayLookup.findEvidenceKey` already does. Or do the cleanup as a Java one-shot job that uses the same `LessonEvidenceReference` functions. Add a test with an assessment fixture that contains both an essay item and an MC item.

## Finding 6: Content rejects SHORT at read time and at package publish; phase 3 only "maybe" touches it
- **Severity:** High
- **Location:** Phase 3, "Architecture"/"Related Code Files" (`LessonBlockKind.java` "(nếu ràng buộc ESSAY ở đây)"); Phase 7, "Kho đề ôn"; Phase 6, "Architecture"
- **Flaw:** `LessonBlockKind.classify` is the read-time guard on every essay block. It requires a `passBand` between 4.0 and 9.0 and `task` ∈ {TASK_1, TASK_2}. Phase 3 explicitly says SHORT has "Không có `passBand`", so every lesson containing a SHORT block fails classification. `PublishContentPackageUseCase` also rejects any PRACTICE_SET/TOPIC_TEST package that contains an essay without a numeric `passBand`. The review pool (phase 6/7) must be packaged, because review sets are package-based (`review_sets.package_version_id NOT NULL`). Phase 3's validation list covers only `PublishQuestionVersionUseCase`.
- **Failure scenario:** V161 inserts SHORT blocks directly in SQL, bypassing publish. On the first `GET lesson` Content throws `InvalidLessonBlockException("Band đạt của bài viết phải từ 4.0 đến 9.0")`, and the whole lesson (theory and MC included) becomes unreadable. Later, an author re-publishes a review-pool package and gets "Bài viết cần band đạt từ 0 đến 9".
- **Evidence:**
  - `content-service/.../domain/vo/LessonBlockKind.java:9-10` ("this check on read is what keeps a mixed or malformed block out of lessons"), `:43-49`, `:64-75`.
  - `PublishContentPackageUseCase.java:128-136, 162-169`.
  - `PublishQuestionVersionUseCase.java:86`.
  - `learning-service V1__learning_schema.sql:58-63` (`review_sets ... package_version_id UUID NOT NULL`).
- **Suggested fix:** Make `LessonBlockKind` (SHORT branch: checklist and word limits, no passBand) and `PublishContentPackageUseCase` mandatory phase 3 changes. Add a phase 3 test that reads a lesson with a SHORT block through `JdbcLearningContentReader`. Phase 7's migration test must exercise the read path, not only SQL checks.

## Finding 7: Phase 6 depends on revisions that the domain forbids for block-less essays, and has a circular dependency with phase 7
- **Severity:** High
- **Location:** Phase 6, "Requirements" (completion "ở bài ôn **hoặc một bản sửa**", "sửa miễn phí, tối đa 3") and "Related Code Files"; Phase 7 "Kho đề ôn ... đóng gói theo quyết định spike phase 6"
- **Flaw:**
  1. Revisions exist only for lesson-block essays. The aggregate makes `nextRevisionNo()` empty when `blockId == null`. The revision use case returns 409 `NOT_REVISABLE` for block-less essays and re-enters `SubmitLessonEssayUseCase.execute(lessonId, blockId, ...)`, which loads a lesson block from Content. A `REVIEW_WRITING` essay has no block, so the "bản sửa đạt → ôn tập xong" path and the "hết 3 lần sửa → đề kế tiếp" path cannot run. Phase 6 lists neither `WritingSubmission.nextRevisionNo` nor `SubmitEssayRevisionUseCase`.
  2. Phase 6 depends on phase 7 (frontmatter `[3, 4, 7]`). Phase 7 V163 seeds the review pool "theo quyết định spike phase 6", and the suggested order runs 7 before 6. The packaging decision is needed before it can be made.
- **Failure scenario:** A learner fails a review essay and clicks "Sửa bài" → 409 "Chỉ có thể chỉnh sửa lại bài viết thuộc bài học". The review item never closes through a revision. V163 is either rewritten after merge (forbidden by AGENTS.md §5 once applied) or seeded in a shape the spike later rejects.
- **Evidence:**
  - `WritingSubmission.java:166-168`: `revisable = status == GRADED && blockId != null && revisionNo < MAX_REVISION_NO`.
  - `SubmitEssayRevisionUseCase.java:39-41, 52`.
  - `SubmitLessonEssayUseCase.java:112-116`: the block is looked up in the lesson.
  - Phase-06 frontmatter `dependencies: [3, 4, 7]`, L24, L43; phase-07 L43.
- **Suggested fix:** Move the phase 6 spike before phase 7 (make it its own phase 0 deliverable) and make V163 depend on its decision. Add "revisable review essays" (aggregate rule, revision use case not tied to a lesson, a fee path that does not reload a lesson) to phase 6's file list and tests.

## Finding 8: "≥ 3 essay questions per KP" satisfies MP-1 sufficiency only on paper; most of those rows are the essay's overall pass
- **Severity:** Medium
- **Location:** Phase 7, "Ràng buộc kiểm được" and test "Mỗi KP Writing của 6.0 có ≥ 3 câu essay"
- **Flaw:** For TASK_1/TASK_2 essays, only the first 4 question KPs are judged. Every other tagged KP gets the essay's overall pass. A topic-test essay gives every KP on the item the same bit (the item's correct/incorrect). The new Task 1 chặng merges W1 + W60-2 + W5 + W60-1, which already brings `DEMO_WRITING_TREND_LANGUAGE`, `V60_DATA_TREND_WORDS` (a duplicate concept), `G60_PERFECT_TENSES`, `W60_T1_KEY_FEATURES`, plus W1's KPs. That is more than 4, so the "Viết cả bài" and topic-test rows for most KPs are not KP evidence. Phase 3 deliberately removes this fallback for SHORT ("NOT_ASSESSED không rơi về pass của bài"), but the plan keeps it for the two essays that produce 2 of the 3 required rows.
- **Failure scenario:** A learner writes a Task 1 essay that reaches the pass band overall but misuses perfect tenses. `G60_PERFECT_TENSES` (KP #5+, not judged) gets a correct row from "Viết cả bài" and another from the topic test. MP-1 reaches "củng cố/duy trì" for a point the learner got wrong. The phase 7 test passes because it only counts `question_knowledge_points` rows.
- **Evidence:**
  - `EssayKnowledgeJudge.java:30-31, 61-65` (`MAX_POINTS = 4`, "the rest take the essay's pass mark").
  - `WritingEvidenceRule.java:45-46` (`correct.putIfAbsent(kp, passed)`).
  - `AssessmentResult.java:36-41` (`correctnessFor` returns the item's `isCorrect` for every KP).
  - `content V59__writing_topic_as_chapter_two.sql:14-16` (`DEMO_WRITING_TREND_LANGUAGE`); `V106__ielts_6_0_missing_content.sql:244-245`.
- **Suggested fix:** Change the phase 7 constraint to "≥ 3 essays in which the KP is among the judged (first ≤ 4) KPs", and test it by order, not just by membership. Merge or retire duplicate KPs (`DEMO_WRITING_TREND_LANGUAGE` vs `V60_DATA_TREND_WORDS`) in V160. Decide explicitly whether full-essay fallback evidence is acceptable for Writing KPs.

## Finding 9: Phase 2's single writer (`append` + `recordEvidence`) does not match the replace/rebuild call sites, and the call-site list is partly fictional
- **Severity:** Medium
- **Location:** Phase 2, "Architecture" (call-site list, `record(userId, evidence, withoutMilestone)`) and "Success Criteria" ("grep `evidence.append(` chỉ còn trong writer")
- **Flaw:** Two of the eight real `append` sites do not use `recordEvidence`. The examiner path removes AI evidence, appends, then calls `profiles.rebuild(affected)`. The assessment regrade path removes, appends, then rebuilds. Forcing them through `record()` either double-updates profiles (record + rebuild) or loses the "lost" KPs from rebuild. `ErrorTrapEvidence` and `AiResultEvidenceDrop` are listed as call sites but never call `append`: the first only adds to a caller's list, the second only removes. So the "unfiltered list for reviews" contract is not where the plan puts it.
- **Failure scenario:** The implementer routes the examiner path through `record()` → incremental `recordEvidence` on top of `rebuild` → profiles drift from `kp_evidence` until the next rebuild. Or the implementer filters inside `ErrorTrapEvidence.append`, the list given to `dueReviews` is already filtered, and Writing trap reviews stop being created, which phase 2 itself names as a risk.
- **Evidence:**
  - Grep `evidence.append(`: 8 sites (`ApplyAssessmentResultUseCase:160`, `SubmitLessonExerciseUseCase:263`, `FreePracticeSubmission:147`, `SubmitPracticeAttemptUseCase:331`, `SubmitDiagnosticProbeUseCase:225`, `SubmitReviewUseCase:215`, `ApplyHumanReviewResultUseCase:223`, `SubmitLessonEssayUseCase:240`).
  - `ApplyHumanReviewResultUseCase.java:213-226` (`removeWritingEvidence` → `append` → `rebuild`).
  - `ApplyAssessmentResultUseCase.java:116-118, 161-168`.
  - `SubmitLessonExerciseUseCase.java:257-265`: `errorTrapEvidence.append(firstAnswers, ...)` adds to a list, then `dueReviews(userId, firstAnswers)`.
- **Suggested fix:** Give the writer two operations, `record` (append + incremental) and `replace` (remove + append + rebuild), or make it a pure filter `List<KnowledgeEvidence> keep(evidence)` that call sites apply just before `append`. Fix the call-site list to the 8 real sites. Use ArchUnit to restrict `KnowledgeEvidenceRepository.append`.

## Finding 10: The examiner result path cannot handle SHORT, because it reads the band rubric unconditionally
- **Severity:** Medium
- **Location:** Phase 5, "Architecture" (learning: "`ApplyHumanReviewResultUseCase` nhánh SHORT"); Phase 1, "Requirements" ("E đã được tính → xoá evidence AI của E, ghi `human_review` (như hiện nay)")
- **Flaw:** Both the request and the result paths call `content.getActiveRubric(essay.prompt().task())` before any branching, and evidence comes only from rubric-criterion bands mapped to `DEMO_WRITING_CRITERION_*` KPs. There is no rubric for task `SHORT`. Phase 5 describes a "SHORT branch" but not the rubric read in `readContent` that runs before it. Phase 1's "như hiện nay" is also inaccurate: today the examiner replaces only the AI's criterion-KP rows, and the AI's question-KP judgment rows stay. For SHORT, where every evidence row is a question-KP row, phase 1's "AI bị thay" guarantee has no existing implementation to reuse.
- **Failure scenario:** After phase 5, the first SHORT review-completed event reaches `readContent`. `getActiveRubric("SHORT")` returns 404 → exception → retries → DLQ. The learner's examiner result is never applied. Alternatively, the branch is added after the read and the AI's SHORT KP rows are never removed, so the AI and the examiner are both counted.
- **Evidence:**
  - `ApplyHumanReviewResultUseCase.java:148-159`: rubric read, then `rule.derive(task, passBand, marks, pointByRubric, ...)`.
  - `ApplyHumanReviewResultUseCase.java:213-214`: AI references only for `judged` criterion KPs.
  - `HumanReviewUseCase.java:89`: `content.getActiveRubric(essay.prompt().task())` on request.
- **Suggested fix:** In phase 5, branch on task before the rubric read in both `HumanReviewUseCase.request` and `ApplyHumanReviewResultUseCase.readContent`. For SHORT, compute AI references from the essay's aggregated checklist KPs. Add a contract test: SHORT event → AI SHORT rows removed, `human_review` rows written once.

---

Status: DONE_WITH_CONCERNS
Summary: Ten findings backed by the code. Two are critical: the brainstorm's "topic gate must reach band" decision is unowned, and lesson completion from essay `finish` needs Content reads the plan never moves outside the transaction. Several "reuse existing X" claims (revisions, LessonBlockKind/package validation, examiner replacement, migration predicates) do not hold against the code.
Unresolved questions: (a) should a failed Writing topic test block only the Writing track or the whole course sequence? (b) is full-essay pass-mark fallback evidence acceptable for Writing KPs beyond the 4 judged ones?
