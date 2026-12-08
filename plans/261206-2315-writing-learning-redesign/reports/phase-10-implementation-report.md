# Phase 10 implementation report: Writing review content seed

Status: DONE_WITH_CONCERNS (nothing compiled or run; Maven and the shell were not available to this agent)

## Migrations

| Version | File | Content |
| --- | --- | --- |
| V164 | `services/content-service/src/main/resources/db/migration/V164__ielts_6_0_writing_review_prompts.sql` | 27 short review prompts (3 per point, 9 points) and the Vietnamese recap fill |
| V165 | `services/content-service/src/main/resources/db/migration/V165__writing_error_trap_sets_topup.sql` | 4 trap points, 8 trap sets (32 multiple-choice questions) |

No applied migration was edited.

## V164

- One pg_temp helper writes a review set: question (ESSAY, WRITING, LEARNING, PUBLISHED, code from the `QUESTION` counter),
  published version (difficulty MEDIUM, hint in Vietnamese, explanation starting `Model answer:`), one KP mapping at weight 1.0,
  a published unlinked PRACTICE_SET (`lesson_id` and `topic_id` NULL) with one version, one section and one section question.
- Ids are `md5('ielts60-writing-review:...:' || set_code)::uuid`; a set whose code exists is skipped, so a second run changes nothing.
- The helper refuses a spec whose checklist names more than one KP or has fewer than 2 or more than 3 items, and fails on an unknown KP code.
- Package codes: `PS-WR-<TAG>-<n>`, n = 1..3. Tags and points:
  - TOPIC_SENTENCE: DEMO_WRITING_TOPIC_SENTENCE
  - OPINION: TR_W_OPINION
  - DEVELOP_OPINION: DEMO_READING_W2_OPINION
  - OVERVIEW: DEMO_READING_W1_CHART
  - TREND: DEMO_WRITING_TREND_LANGUAGE
  - PERFECT: G60_PERFECT_TENSES
  - KEY_FEATURES: W60_T1_KEY_FEATURES
  - LINKING: DEMO_WRITING_LINKING
  - COHESION: W60_PARAGRAPH_COHESION
- Each point has a mix of formats (PARAGRAPH, REWRITE, CORRECT, OUTLINE, COMPLETE). Word ranges are within 25..120.
- Task 1 style points (OVERVIEW, TREND, PERFECT, KEY_FEATURES) carry `chartFacts` (all under 400 characters; the limit is 2,000). Data in stems and facts was cross-checked (totals, differences, highest and lowest).
- Topics rotate (tourism, housing, energy, museums, school sport, zoos, internet access, rainfall, commuting, sleep, rent, ...) and differ from the lesson, full-essay and final-test prompts. Content is Academic only. All text is original.
- Recap fill: a final UPDATE sets a short Vietnamese description (rule, one correct and one wrong example) for each of the 9 points whose description is NULL, blank or ASCII-only. A Vietnamese description is kept. In practice this changes G60_PERFECT_TENSES; the lesson summaries (V156 and V162) already cover every point.
- The file header says the content is AI-authored and needs examiner review.

## V165 (error-trap top-up)

- Scope is four Writing grammar codes that had a grammar point but no trap point and no trap sets: RUN_ON_SENTENCE, PAST_SIMPLE_TENSE, COMPARISON, PASSIVE_VOICE.
- Creates `TRAP_<CODE>` points under the same topic as the parent (as V118 did), links `error_types.trap_knowledge_point_id`, and aborts with an exception when any of the four lacks an active trap point under an active parent, topic and course.
- Sets `PS-TRAP-<CODE>-1` and `-2`: 4 multiple-choice questions each, mapped to the PARENT point, `answer_spec.distractors = {optionKey: CODE}` on the wrong options that show the error (at least 2 per set). No correct key is more than half of a set. No stem repeats within a code.
- Parent points: W50_COMPOUND_SENTENCES, G40_PAST_SIMPLE, G55_COMPARISON, G55_PASSIVE_VOICE.
- The IDE shows a false syntax error at the `DO $$` block; V118 has the same construct.

## Tests

- New `WritingReviewContentSeedMigrationTest` (Testcontainers, disabled without Docker): at least 3 review prompts per point, valid short spec (`ShortWritingSpec.valid`), checklist only on its own point with 2..3 items, no `passBand`, `Model answer:` explanation, hint, `chartFacts` for the Task 1 points, 27 sets total, no review question in a lesson block or another package, stems distinct from every other question, a Vietnamese recap source and a published lesson summary per point, the 8 grammar codes each with a trap point and at least 2 sets of 3 or more questions with at least 2 trap questions, and no trap-set question on a trap point.
- `ErrorTrapCoverageMigrationTest`: expected `PS-TRAP-%` count changed 87 to 95 (79 existing + 8 grammar + 8 top-up).
- `ErrorTrapKnowledgePointMigrationTest` migrates to version 79 only, so V165 does not affect it.
- Other full-migration tests were read for assumptions that V164 and V165 could break (`Ielts60WritingSeedMigrationTest`, `LessonPipelineSeedTest`, `CourseLadderSeedTest`); none counts unlinked sets or trap sets.

## Decisions and deviations

- Trap top-up is limited to 4 codes. The other Writing codes were left untrapped on purpose; NO_CLEAR_POSITION is pinned by an existing test.
- Review sets hold exactly 1 question, which makes them free-standing sets; like the existing free-standing sets they can be listed by the free-practice and review searches. The learning review search has a default `minQuestions` of 3, so a one-question set is below that default. This is for the learning side to confirm.
- Package code naming is `PS-WR-<TAG>-<n>`, parallel to `PS-SCR-*` and `PS-TRAP-*`.

## Unverified

- Nothing was compiled or run. SQL was re-read line by line for quoting (no apostrophes or `$` inside literals), ids, column names (checked against V115, V161, V163) and JSON shape.
- Count of 27 sets and the `PS-TRAP-%` total of 95 depend on the migrations applying cleanly.
