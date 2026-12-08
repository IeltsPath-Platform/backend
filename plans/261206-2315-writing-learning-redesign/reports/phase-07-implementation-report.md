# Phase 7 implementation report: IELTS 6.0 Writing content seed

Nothing was run (no shell). All SQL and the test are unexecuted; Flyway and Testcontainers runs by the controller are the first real check.

## Files created
- `services/content-service/src/main/resources/db/migration/V160__ielts_6_0_writing_regroup.sql`
- `.../V161__ielts_6_0_writing_short_tasks.sql`
- `.../V162__ielts_6_0_writing_full_essay_lessons.sql`
- `.../V163__ielts_6_0_writing_topic_tests.sql`
- `services/content-service/src/test/java/com/ieltspath/content/infrastructure/persistence/Ielts60WritingSeedMigrationTest.java`

Max version before: V159 (verified). No Java main code touched, no existing migration edited.

## V160 regroup
- Topic rows keep ids and sort orders (601 / 604 / 611), so the practice-test milestone anchor (position of DEMO_LISTENING) is unchanged:
  - `TREES_WRITING` -> "Task 2: mở bài và lập luận": W3, T1_W, W2, then W60-4.
  - `DEMO_WRITING` -> "Task 1: mô tả số liệu": W1, W5, W60-1, W60-2, then W60-5.
  - `IELTS_6_0_WRITING` -> "Task 2: mạch lạc và hai quan điểm": W4, W60-3, T2_W, then W60-6.
- Lesson order deviates from the plan's proposal, forced by prerequisites (CourseLadderSeedTest rule: a prerequisite's earliest lesson in the same chặng must not come after the dependent's):
  - `DEMO_READING_W2_OPINION` needs `TR_W_OPINION` (taught by T1_W), so T1_W comes before W2.
  - `W60_T1_KEY_FEATURES` (W60-2) needs `G60_PERFECT_TENSES`, trend language (W5, W60-1) and `DEMO_READING_W1_CHART`, so W60-2 is last of the brick lessons.
- Lessons are shifted +1000 first, then placed (unique (topic, sort_order)).
- Duplicate merge: `V60_DATA_TREND_WORDS` is merged into `DEMO_WRITING_TREND_LANGUAGE` (kept: active in the catalog, has the practice sets, linked to criterion LR). Moved: question_knowledge_points, lesson_knowledge_points, lesson_block_knowledge_points, prerequisites (both directions), error_types.knowledge_point_id; then the row is deleted. These are all tables with an FK to knowledge_points (grep of REFERENCES knowledge_points).
- Points follow their lesson's chặng via `knowledge_points.topic_id`. The five `DEMO_WRITING_CRITERION_*` points move to the last chặng: they depend on points of all three chặng and the ladder rule compares topic order.
- `TR_W_OPINION` is taught by T1_W (chặng 1) and revisited by T2_W (chặng 3); it lives in chặng 1.
- Prerequisites re-asserted with `ON CONFLICT DO NOTHING`: W2_OPINION<-TR_W_OPINION, KEY_FEATURES<-{W1_CHART, G60_PERFECT_TENSES, TREND_LANGUAGE}.
- Every PRACTICE_SET with `lesson_id` in the 10 lessons gets `lesson_id = NULL, topic_id = NULL`. Packages and questions stay (V61, V63, V67, V106, V156, V89 sets).

## V161 SHORT tasks
- Helpers `pg_temp.wr6_question`, `wr6_short`, `wr6_choice`. Ids are `md5('ielts60-writing:...')::uuid` (deterministic, re-runnable); question codes come from `code_counters` QUESTION like V156; versions are PUBLISHED v1 with `current_published_version_id` set.
- 10 SHORT questions (one per brick lesson), formats PARAGRAPH / OUTLINE / CORRECT / REWRITE, 2-4 checklist items, 1-2 KPs each (<= 4), model answer in `explanation` ("Model answer: ..."), Vietnamese `hint`, `chartFacts` for W1, W5, W60-1, W60-2 (figures also in the stem, no image needed for SHORT). Topics: education (W3, W60-3), urban (T1_W, W60-1), work (W2), health (W1), tech/education (W5), environment (W60-2), consumer (W4), community/tech (T2_W).
- Block placement: a lesson that already had an essay block (W1, W2, T1_W, T2_W) reuses that block id (old essay question is only unlinked, left PUBLISHED and orphaned). Others get a new EXERCISE block at max(sort_order)+1. No reordering of existing blocks (keeps `LessonPipelineSeedTest` block-id order for W1/W2).
- T1_W and T2_W get a new MCQ block (3 questions each, KP `TR_W_OPINION`) at the end.
- Existing MCQ blocks are trimmed to 3 questions (extra rows deleted from `lesson_block_questions`, questions kept). Not topped up: if an existing block has < 2 questions the test will say so.

## V162 full-essay lessons
- W60-4 (Task 2 opinion, transport; KPs TS, OP, W2OP), W60-5 (Task 1 bar chart commuters; KPs CH, TR, PF, KF), W60-6 (Task 2 discussion, early language learning; KPs LK, CO, OP). Each: lesson (PUBLISHED, 40 min, last in chặng), `lesson_knowledge_points`, one TEXT block (+ `lesson_block_knowledge_points`), one EXERCISE block with one ESSAY (passBand 6, minWords 250/150/250), model answer in explanation. No MCQ block.
- Task 1: new IMAGE asset (`writing/charts/<asset id>.webp`, id = `md5('ielts60-writing:chart:W60-5')::uuid`, description holds the figures) linked with `content_asset_links`, same mechanism as V64. The image FILE does not exist: it must be uploaded. Reusing the V64/V67 charts was rejected because their data are the practice prompts' data.

## V163 topic tests
- Packages `W6-TT-TASK2-ARGUMENT` (TREES_WRITING, technology/screens, Task 2), `W6-TT-TASK1-DATA` (DEMO_WRITING, working-hours table, Task 1, image asset `md5('ielts60-writing:chart:W6-TT-TASK1-DATA')::uuid`), `W6-TT-TASK2-COHERENCE` (IELTS_6_0_WRITING, tax on unhealthy food, discussion). One section, one essay each, KPs as in the full essays (<= 4).
- Before inserting, every non-archived TOPIC_TEST of the topic is set to ARCHIVED (TR-TOPIC-TEST-WRITING, the V61 set, C60-TT-WRITING), same as V89 retired TR-PS-MIXED. Package versions are left as they were.
- Not checked: how an essay band maps to the % that decides "đạt" (`GateResultAssembler`, plan step 1).

## Test (`Ielts60WritingSeedMigrationTest`, Testcontainers, `disabledWithoutDocker`)
Asserts: topic order/names and lesson order; each brick lesson has one MCQ block of 2-3 questions, exactly one SHORT block of one question, no full-essay block, no empty exercise block; each full-essay lesson has one theory block and one essay block with the right task/minWords/passBand/chartFacts/image; every SHORT spec passes `ShortWritingSpec.valid`, checklist 2-4, KPs == checklist KPs, <= 4, model answer + hint; every essay prompt of the chặng has 1-4 KPs and every KP taught by these lessons has >= 3 essay prompts in its chặng (lesson blocks + final test); no V60_DATA_TREND_WORDS and no duplicate KP names; no PRACTICE_SET linked to these lessons while five named sets still exist unlinked; each topic has exactly one published TOPIC_TEST with one essay (task, passBand, image for Task 1) and at least one archived; prerequisites within the three chặng point to an earlier chặng/lesson; question counter ahead of max code; every lesson reads through `JdbcLearningContentReader` and has exactly one essay-classified block. No separate "from V159" run: a fresh Flyway run is the same path.

## Follow-up after the first Testcontainers run
V160-V163 applied cleanly. Fixes made:
- `Ielts60WritingSeedMigrationTest`: reader test made null-safe (`Block.questions()` is null for TEXT blocks).
- Real SQL change (V161, in place): the old essay questions replaced by SHORT prompts and the MCQ questions trimmed from blocks were left PUBLISHED and used nowhere, which broke `questionVersionsReservedForLearning`. They are now retired: `pg_temp.wr6_retire` archives the question and version when no block or package uses them (never deleted). Trimming now goes through a temp table.
- `LessonPipelineSeedTest` updated for the new Writing structure only: practice-set-per-lesson map (Writing sets removed), Writing KP lists per chặng, Writing chặng exempt from "every lesson offers practice" (W1 has no lesson practice sets), essay-block count 5 -> 14 and the W2 block now SHORT, Task 1 chart test moved to W60-5 (image asset, figures in chartFacts) plus a W1 SHORT chartFacts check, and the reserved-for-learning test excludes archived WRITING versions only. Reading/Listening checks untouched.
- `MultiSkillSeedTest` and similar tests migrate to a fixed `target(...)` and are unaffected; remaining old-name references (PS-W*-WR packages, GrammarVocabularySeedMigrationTest at target 55) still hold.

## Follow-up after the full content-service run
- `CourseSkillContentRepairMigrationTest` (test change, numbers fully explained): IELTS 6.0 Writing lessons 10 -> 13 (10 existing + W60-4/5/6, one per chặng; the "13/10" lesson/over-three pair follows); `TREES_WRITING` lessons 2 -> 4 (W3, T1_W, W2, W60-4); `TR-TOPIC-TEST-WRITING` is no longer published (replaced by `W6-TT-TASK2-ARGUMENT`), so the published TR-TOPIC-TEST list has two entries and the test now asserts that package is ARCHIVED; its 7 question versions are untouched. No lesson has two skills (the clean-audit assertions passed).
- `DemoLessonMaterialMigrationTest` (SQL + test): V162 now gives W60-4/5/6 a summary, one SLIDE and two DOCUMENT resources (`lesson-document/demo-seed-261201/w60-N-{slide,handout,practice}.pdf`, same naming as V156) and a VOCABULARY block of six existing Library senses (reused from W2, W1, T2_W). Test: lessons 32 -> 35; Writing lessons are expected to have zero practice sets, other skills still need a positive count. The PDF files are not in the database; the demo upload script needs the stems w60-4, w60-5, w60-6 (not edited here, outside my files).
- `GrammarErrorCodeMappingMigrationTest` (SQL fix, V160): after moving points, every trap point (`error_types.trap_knowledge_point_id`) is moved to its parent point's topic.
- `LessonPipelineSeedTest.everySeededExerciseBlock...`: the reader re-serialises the answer spec, so the `"task": "SHORT"` string check now accepts either spacing; other assertions on that block already held.
- `RubricRepositoryIntegrationTest.rubricOmitsSubKnowledgePoints...` (test change): the two CC sub points now live in different chặng (TOPIC_SENTENCE in the first, LINKING in the last), so the test deactivates the topics of both. Rubric behaviour is unchanged; keeping them together in one topic would contradict the teaching order.
- `Ielts60WritingSeedMigrationTest`: full-essay lessons may now also hold a VOCABULARY block.

## Existing tests likely to fail and need updating (superseded by the sections above)
- `LessonPipelineSeedTest`: DEMO_WRITING knowledge-point list (~l.452-458), lesson-to-practice-set map (~l.612-641, writing sets now have no lesson), the block-order tests of W1/W2 may be fine, lines ~758.
- `MultiSkillSeedTest.skillPracticeSetsStayWithTheirLessonsAndMixedSetIsRetired` (T1_W practice set) and possibly `topicTestsContainOnlyTheTopicSkillAndKeepQuestionIdentities` (TREES_WRITING test replaced).
- Anything asserting the old V61 / C60-TT-WRITING tests or the old topic names (`CourseSkillContentRepairMigrationTest` ~l.161-172 uses TREES_WRITING codes only, probably fine).
- `CourseLadderSeedTest` should still pass (prerequisite order, practisable points via unlinked practice sets, one final test per chặng).

## Unsure about
1. Exact FK coverage for deleting `V60_DATA_TREND_WORDS` (all REFERENCES knowledge_points covered; a surprise FK would fail V160).
2. Which block holds the legacy essay in T1_W/T2_W (found dynamically; if absent a new block is appended).
3. Learning side: mastery rows keyed to the deleted KP id become orphans; rebuild mastery after deploy (already planned). Old lesson essay blocks (V10/V11/V23) keep ids, now holding SHORT questions; their old submissions refer to the old question.
4. Learner-visible block order: W1, W2, T1_W, T2_W show the SHORT block before the MCQ block (old essay position); T1_W/T2_W MCQ block comes after the vocabulary block.
5. Chart images for W60-5 and the Task 1 test are asset rows only; upload files before showing to learners.
6. Content needs IELTS-examiner review (notice in every migration header). LLM grading trial (plan step 4) and user review not done.

Unresolved questions: none blocking.
