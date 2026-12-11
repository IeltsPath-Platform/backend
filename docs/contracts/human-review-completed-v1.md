# Examiner's review applied to mastery (v1)

This contract covers a finished Writing review and, since the lesson Speaking examiner flow, a finished Speaking review of a lesson's
practice answer (see the section "Speaking answer of a lesson's practice attempt" below).

When an examiner finishes a standalone Writing review (an essay the learner sent to a teacher from a lesson, a Practice set, or
free writing), Assessment tells Learning what the examiner graded. Learning applies it to the learner's mastery the way it applies
the AI's Writing grade, and creates the optional reviews the result calls for. An essay of free writing (the practice library, no
lesson) is the exception: as with the AI's grade, it moves no mastery and makes no review; the learner only reads the study points.
Contract of the grade itself: [`human-review-v1.md`](human-review-v1.md).

## Event

Published by Assessment on exchange `assessment.events`, routing key `assessment.human-review-completed.v1`, through the same outbox and
relay as the other assessment events (at-least-once). The AMQP `message-id` is the `eventId`.

```json
{
  "eventId": "30000000-0000-4000-8000-000000000001",
  "eventType": "assessment.human-review-completed.v1",
  "occurredAt": "2026-11-05T10:00:00Z",
  "learnerId": "30000000-0000-4000-8000-000000000002",
  "reviewSubmissionId": "30000000-0000-4000-8000-000000000003",
  "sourceSubmissionId": "30000000-0000-4000-8000-000000000004",
  "criteria": [{"criterion": "coherence", "band": 5.0}, {"criterion": "taskResponse", "band": 6.5},
               {"criterion": "lexical", "band": 6.0}, {"criterion": "grammar", "band": 6.5}],
  "errorCodes": [{"code": "LINKER_MISUSE", "count": 2}, {"code": "TENSE", "count": 1}]
}
```

- `criteria[].criterion` is the examiner's name for the criterion: `taskResponse`, `coherence`, `lexical` or `grammar`. Learning maps it to the
  rubric code (`TA` or `TR` for `taskResponse` by task, `CC`, `LR`, `GRA`).
  Assessment requires all four names exactly once when completing a Task 1/Task 2 review; invalid names, duplicates,
  missing criteria and null entries cannot produce a new completion event. Existing stored events are unchanged.
- `errorCodes` lists each code the examiner recorded (in the list or marked in the essay) with how often it was marked in the essay; at
  least 1, most frequent first. Every recorded code is sent; Learning counts only the approved ones.
- `sourceSubmissionId` is the learner's essay in Learning. Learning reads the essay's task, source and prompt from its own store.
- `checklist` is **optional** and only present for a short writing review (`task` SHORT), which is judged against the prompt's checklist
  and has no band: its `criteria` is then `[]`. Each entry is `{"code": "OV_TREND", "judgment": "PASS"}` with `judgment` `PASS` or `FAIL`,
  one entry per checklist item, in the order of the prompt's checklist. For every other review the field is left out (not `null`), so
  an event of a rubric review is exactly as it was before the field existed, and a consumer that ignores unknown fields reads both.
  Learning must be deployed before Assessment starts sending it.
- `taskPoints` is optional for long Writing lesson/practice/free reviews: one to four `{code: "<knowledge-point UUID>",
  judgment: "PASS|FAIL"}` entries, in snapshot order. It is absent for reviews created without task points, SHORT, Speaking,
  TEST and MOCK. Its codes must belong to the prompt frozen with the learner's essay. Empty, duplicate, unknown codes,
  invalid judgments or a message containing both `checklist` and `taskPoints` are refused without writes.
- **No essay text, comment, feedback, excerpt, suggestion, examiner identity, criterion wording or source/task field** is in
  the event. Task point UUIDs are validated against the stored prompt; short checklist KP mappings still come only from it.

## When it is sent

The outbox row is written in the transaction that stores the examiner's review, only by the call that finished it. A repeated completion
of the same review sends nothing. Writing and Speaking reviews are both sent; a Speaking review has the four criteria `FC`, `LR`,
`GRA`, `PR` and, when the examiner heard any, `errorCodes` made only of Speaking codes (`SPK_*`, each with a trap point; one listed
without a mark counts once), and its `sourceSubmissionId` is the learner's Speaking submission in Learning.

## Speaking answer of a lesson's practice attempt

Learning tells a Speaking review from a Writing one by the request it holds for the review id (`speaking_human_review_requests`).
A message whose review belongs to a Speaking submission but names another submission is dead-lettered without retry.

- The learner may send the recorded answer of a lesson's practice attempt to an examiner: `POST /api/learning/practice-attempts/{id}/speaking-submissions`
  with `gradingMode: "EXAMINER"` (Premium, no points, then the same send/review/cancel endpoints as a free Speaking answer). Only one
  grade per attempt: while the examiner still has the answer (`409 EXAMINER_REVIEW_PENDING`) or once graded
  (`409 SPEAKING_ALREADY_GRADED`) a second answer is refused; a cancelled request frees the attempt.
- When the event arrives, Learning keeps the grade (`speaking_examiner_outcomes`: overall band as the mean of the four bands to the
  nearest half band, each criterion with the knowledge point the Speaking rubric maps it to, and the `SPK_*` codes the examiner
  chose as `signals.errors`, in the shape an AI grade keeps its marked errors; a code of another skill is dropped).
- The same message moves mastery, as an examiner's Writing review does (an attempt that belongs to no lesson, or a free-practice
  attempt, moves nothing). In one transaction under the learner's lock, with Content read beforehand:
  - each criterion is evidence for its own knowledge point (`source = human_review`, weight 0.75), correct when its band reaches
    the item's pass band (the pass band of the set's first recorded item, or the practice default when it names none);
  - each chosen code is one wrong answer on its trap point (`source = error_trap`, weight 0.3, once per trap point; a code with no
    trap point is ignored), and the mastery of the affected points is rebuilt;
  - optional reviews, at most `learning.human-review.review-limit` (default 2) in total: the marked errors first (`ERROR_PATTERN`,
    on the parent point, when a practice set with at least two matching traps exists), then the weakest criteria
    (`SPEAKING_CRITERION`). They are never blocking.
  A repeated message changes nothing: the grade is kept once per answer.
  Only the first time a set is done counts: when the learner redoes a set they already handed in (the same package as an
  earlier submitted attempt), the grade is still kept and shown, but writes no evidence and makes no review, whoever grades it.
- Submitting the attempt then counts only the question's own knowledge points, on the examiner's pass (the item's pass band against
  the overall band; `source = lesson_speaking`, counted once per package, as for the AI). It writes no criterion or trap evidence
  and makes no review, because the grade did so already. Until the examiner has graded, submitting answers `409 SPEAKING_NOT_GRADED`.
  The attempt view shows the answer `AWAITING_EXAMINER` while the examiner has it and `GRADED` with the band once the grade is kept.
- A Speaking answer outside a lesson's attempt (free practice, a test) records nothing, as with the AI.

## What Learning does

Queue `learning.human-review-completed.v1` (retry after 30 s, at most 5 retries, then the DLQ `learning.human-review-completed.v1.dlq`).
A message that breaks the contract, or whose essay is not the learner's, is dead-lettered without retry. Any other failure is retried.
A `checklist` that is empty, repeats a code, or judges neither `PASS` nor `FAIL` breaks the contract. So does a review whose kind does not
match the essay: a `checklist` for an essay whose prompt is not short writing, no `checklist` for a short writing essay, or a checklist
whose codes are not exactly the items of the essay's stored prompt. Nothing is written for such a message.

In one transaction under the learner's lock:

1. **Applied once per essay.** If the essay already has applied study points, nothing changes.
   **Free writing stops after the study points (step 7):** steps 2 to 6 are skipped for an essay that belongs to no lesson, so no
   evidence is written, no AI evidence is removed, no mastery is rebuilt and no review is made.
2. **Criteria.** Each criterion band reaching the prompt's pass band is correct for its knowledge point; a lower band is wrong and
   is a failed criterion. Two criteria on one point must both pass.
   **Question points.** Explicit `taskPoints` PASS/FAIL overrides the essay's overall pass for those points. Other prompt
   points (including beyond four and legacy requests) use the overall pass when `passBand` is present. A rubric criterion
   wins if it maps to the same KP. All these points are applied at review completion, even before a practice set is submitted.
3. **Counting.** The result is evidence only when this essay counts for its prompt (`questionId`, the rule in
   [lesson-writing-v1](lesson-writing-v1.md)): either this essay already holds the prompt, or no essay does and this one takes it.
   When it already holds the prompt, the AI's criterion and question evidence for this essay (lesson or practice) is removed first, so the
   examiner's result replaces it, and only that source is touched; evidence of other sources stays. When another essay holds the
   prompt (a revision, a later essay, a retaken Practice set or test), steps 2 to 6 are skipped: the result is feedback only, with
   study points (step 7) and the pass result, and no evidence, no AI evidence removed, no mastery rebuild and no review.
4. **Evidence (`source = human_review`, weight 0.75 by default, `learning.mastery.mp1.source-weights.human-review`).** One answer per
   criterion or question point, correct or not as above.
5. **Marked errors (`source = error_trap`, weight 0.3).** Each approved code with a trap point is one wrong answer on that trap point,
   once per review. An unapproved code is neither counted nor shown.
6. **Optional reviews, at most `learning.human-review.review-limit` (default 2) in total.** A new review is never blocking. The marked errors come first
   (`ERROR_PATTERN`, on the parent point, when a practice set with at least two matching traps exists); then the weakest failed criteria
   (`WRITING_CRITERION`, lesson essays only; each is practised by an unseen short writing prompt, see
   [lesson-learning-v1](lesson-learning-v1.md#writing-criterion-reviews-are-short-writing-not-multiple-choice)). A point with a
   pending review is skipped.
   A criterion the examiner finds below the pass band again while a `WRITING_CRITERION` review of that point is still pending
   makes that review blocking (`review_items.blocking`, trigger kept): it then holds the lessons that teach Writing until it is
   done, and the review basket lists it as required. The review must have come from a DIFFERENT essay (`source_submission_id`
   differs from this essay). A review this same essay raised, a review of a Speaking criterion, or a finished review is never
   promoted; a review with no recorded essay (raised before the column existed) counts as another essay. The promotion runs
   before new reviews are chosen and applies to course essays only; a point the examiner passed is not promoted.
   A point the examiner grades at or above the pass band closes its waiting OPTIONAL `WRITING_CRITERION` review (any essay):
   that review becomes `DONE` with `done_at` set. A blocking review is not closed, and a review of another trigger is untouched.
7. **Study points** are stored for the learner (see `GET …/human-review` in [`human-review-v1.md`](human-review-v1.md)).

Explicit failed question points also enter the Writing review selection and promotion/closure rules above. They use
`KNOWLEDGE_POINT` study points without a criterion band; a knowledge point is listed only once. Overall-fail fallback
points still provide evidence but do not independently request a short-writing review. Free writing and non-counted
essays remain feedback only.

New outcomes record `human_review_outcomes.question_points_applied=true` in the same transaction. Submitting the practice
set afterwards adds no essay KP evidence already handled by that outcome, including when an earlier AI grade is present.
Existing outcomes default to false and retain their old submission behavior; they are not replayed or backfilled.

### A short writing review

A short writing answer has no rubric and no band, so Content is not asked for a rubric and steps 2 to 3 and 6 change as follows; steps
1, 4, 5 and 7 are as above.

- **Points.** The checklist items are grouped by knowledge point as the AI's short grade groups them: every required item of a point
  `PASS` is correct for the point, any required `FAIL` makes it wrong; optional items decide neither the point nor the pass result. An item whose prompt has no knowledge point is judged but moves no mastery. Only points
  in the learner's catalog are evidence.
- **Counting.** The same rule as other essays: the first graded essay of a prompt counts. When the examiner grades the essay that holds the
  prompt, the AI's evidence for **every point of the question** (lesson or practice-set references) is removed and the examiner's evidence
  takes its place. When another essay holds the prompt, the result is feedback only: study points and the pass result, no evidence. When
  nothing holds the prompt, this essay takes it, and gives it up again if it wrote no evidence at all.
- **Reviews.** Failed checklist KPs enter `WRITING_CRITERION` selection using short-writing availability. No suitable unseen
  short prompt means no new review. A repeated failure on another counted essay promotes the optional review to blocking;
  passed points close only optional reviews. The marked errors still plan their `ERROR_PATTERN` reviews first, within the
  same limit. Study points are deduplicated.
- **Study points.** Each point with a failed item is `{kind: "KNOWLEDGE_POINT", knowledgePointId, code?, name?, practiceKnowledgePointId?,
  reviewItemId?}`, after the marked errors. The overall band of the stored result is `null`; `passed` is true when every item is `PASS`.
- A practice set that counts a short essay an examiner graded adds no evidence of its own: the checklist already judged its points.

Mastery is rebuilt from the evidence of the affected points; no milestone is emitted. A review that was already `DONE` before this event
existed is not applied afterwards (no backfill).

Deploy the consumer in Learning before Assessment emits task points, then update the examiner web in the same rollout.
Assessment requires the new judgments for snapshots that contain them, so old examiner web cannot finish those jobs.

## Replay

A message in the DLQ is put back on its queue with `POST /api/learning/admin/dead-letters/learning.human-review-completed.v1.dlq/replay`
(the same administration endpoint as the other Learning queues; `GET /api/learning/admin/dead-letters` lists the counts). The application
is idempotent per essay, so a replay after a partial failure applies the grade once.

## Errors and logs

Logs carry the `reviewSubmissionId` and the error type only, never the payload.
