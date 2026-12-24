# Essay grading v1

> **The events in this contract were removed on 2026-12-24.** Assessment now sends the work to grading-service over the `grading.events` exchange (`AGENTS.md` §3.6; payloads in `shared/common-events`, package `events/grading`). Kept for the learner-facing parts and as history.

Essays of placement (`PLACEMENT`), topic (`TOPIC_GATE`), course (`COURSE_GATE`) and official practice
(`OFFICIAL_PRACTICE`) tests are graded by Learning's essay grader, the one used for course and free Writing practice,
so every test result can show the same detail. Grading costs no points and records no learning evidence: the test result that
Assessment publishes carries it. Learning is the only AI grader of these essays; Assessment has no grader of its own.

Until 2026-11-28 the events were called `PlacementWritingGradingRequested.v1` and `PlacementWritingGradingCompleted.v1`
and served the placement test only; they were renamed before any deployment.

## Flow

1. On submit, Assessment queues an AI job per sent essay (`grading_jobs`, key `gate-essay:<attemptItemId>:ai`) as before (an essay
   of only whitespace counts as not sent: it gets no job, is not sent to Learning and earns zero), marks
   those jobs `PROCESSING` (remembering the request id and that it was sent once) and writes `EssayGradingRequested.v1` to
   `outbox_events` in the same transaction. An essay whose prompt Learning cannot use (no stem or task, Task 1 without chart
   facts; Content does not publish such questions, so only old data) is moved on at once by the rule in step 4 and nothing is
   sent for it.
2. Learning stores the request in `essay_grading_jobs` (queue `learning.essay-grading.requested.v1`,
   retry and DLQ), grades every essay outside the claim transaction, keeps the whole grade, and writes
   `EssayGradingCompleted.v1` to `placement_speaking_outbox` (shared with the Speaking results).
3. Assessment (queue `assessment.essay-grading.completed.v1`, retry and DLQ) applies the result in one transaction: a `GRADED`
   essay completes its job with the band and comments, in the JSON shape the examiner comparison reads, and is recorded in
   `essay_grade_comparisons`; a `FAILED` essay is moved on by the rule in step 4 at once. Then it completes the attempt when
   nothing is pending: the placement result for a placement test, the gate result otherwise. A course test still waits for
   its examiner; the AI grade is a preview. A result for a job that has already moved on changes nothing.
4. **An essay nobody graded** (Learning failed it, the learner was past the daily allowance, or Learning never answered) is moved
   on by one rule: placement completes without a Writing band (unchanged). Topic and official practice tests create
   standalone source `TEST` reviews in the shared examiner pool, using the frozen submission and question snapshots.
   Their first result is `partial`, omitting only pending essays, even when no items remain. Once all reviews finish,
   one complete next version retains the original `completedAt`. Course essays with content always enter this pool
   with `COURSE_GATE_POLICY`; their AI jobs are previews and failures only fail those jobs. Course results wait for all
   reviews. Blank essays earn zero without a review. Fallback reasons are `LLM_FAILED`, `LLM_QUOTA` for
   `DAILY_LIMIT_REACHED`, and `LLM_NOT_CONFIGURED` for `NOT_CONFIGURED`.
5. **A request Learning never answers.** After `assessment.essay-grading.stuck-after` (10 minutes) Assessment sends the request
   again, up to `assessment.essay-grading.resend-limit` (2) times, with the same request id: a new `outbox_events` row carries the
   same payload, so Learning applies it once and a request it already holds is not graded twice. A scheduler checks every minute and
   locks the waiting jobs row by row, so several instances can run it. When the resends are used and the request is still
   unanswered, the essay is moved on by the rule in step 4 with the code `NO_ANSWER`.

Learning retries a run only when no essay was graded, so a graded essay is never graded twice. It makes up to 4 attempts
(`learning.essay-grading.max-attempts`), waiting 30 seconds after the first, then 60 and 120
(`learning.essay-grading.retry-delay-seconds`, doubling). After the last attempt the items are published as `FAILED` with
the failure code of the last try.

### Daily allowance

Each grading takes one unit of the learner's allowance for test essays: 20 a day, 40 for a Premium learner
(`learning.essay-grading.daily-limit`, `premium-daily-limit`), counted under the kind `ASSESSMENT_ESSAY`, apart from Writing
practice, and over the same day as Writing practice (`learning.writing.quota-timezone`). Learning asks Access whether the
learner has Premium (`premiumOf`, outside any transaction or lock); when Access does not answer the ordinary limit applies.
A try that gives no grade gives its unit back, so a model fault does not cost the learner's day. A learner past the
allowance gets no grade: the item is published as `FAILED` with `failure_code` `DAILY_LIMIT_REACHED`, and the run is not
tried again, since waiting does not change that. No points are charged either way.

## EssayGradingRequested.v1

Routing key `EssayGradingRequested.v1` on `assessment.events`.

```json
{
  "event_id": "uuid", "event_type": "EssayGradingRequested.v1", "occurred_at": "ISO-8601",
  "source": "assessment-service",
  "data": {
    "attempt_id": "uuid", "user_id": "uuid",
    "items": [{
      "attempt_item_id": "uuid", "question_version_id": "uuid", "stem": "Question text", "task": "TASK_2",
      "min_words": 250, "pass_band": 6.0, "chart_facts": null, "knowledge_point_ids": ["uuid"],
      "essay_text": "The learner's essay"
    }]
  }
}
```

`chart_facts` is required for `TASK_1`. The event carries the essay because Learning has no copy of it; it is removed with
the outbox row when the learner's account is deleted.

## EssayGradingCompleted.v1

Routing key `EssayGradingCompleted.v1` on `assessment.events`.

```json
{
  "event_id": "uuid", "event_type": "EssayGradingCompleted.v1", "occurred_at": "ISO-8601",
  "source": "learning-service",
  "data": {
    "attempt_id": "uuid", "user_id": "uuid",
    "items": [{
      "attempt_item_id": "uuid", "status": "GRADED", "band": 6.0, "summary": "Nhận xét tiếng Việt.",
      "criteria": [{"code": "TR", "band": 6.0, "comment": "Điểm mạnh và điểm cần cải thiện."}],
      "focus": ["Ưu tiên cần sửa"], "prompt_version": "WRITING_TASK_2@1+tpl3", "failure_code": null
    }]
  }
}
```

`status` is `GRADED` or `FAILED`; a failed item has no band and names its `failure_code`. Neither event carries the
prompt sent to the model or the chart facts back.

## Learner read

`GET /api/learning/test-grades/{attemptId}` (role `CUSTOMER`, own attempts only; another learner's attempt answers as
one with nothing graded):

```json
{
  "speaking": {"status": "GRADED", "result": { "...": "the display object of a Speaking practice result" }, "failureCode": null},
  "writing": [{"attemptItemId": "uuid", "submission": { "...": "a Writing submission response, submissionId = attemptItemId" }}]
}
```

`speaking` is null when no recording was sent; its `result` is null unless graded. `failureCode` is set only when `status`
is `FAILED`; on `NO_SPEECH` the placement report tells the learner that no voice was heard and to check the microphone.
`writing` lists graded essays only. The
web shows these with the same components as practice: the placement report, and the topic and official practice test
results under each essay question (not the course test, whose band comes from the examiner). It falls back to the
comments in the result
when the detail is missing.

### Examiner feedback for course tests

`GET /api/assessments/attempts/{id}/result` carries `awaitingExaminer` and each item's optional `examinerReview`
(`PENDING` or `DONE`, band, criterion bands/comments and general feedback). Teacher feedback takes precedence over
AI detail, including course tests. See [assessment-grading-v1](assessment-grading-v1.md).

The `test_examiner_reviews` link and deterministic request id (`test-review:<attempt>:<item>`) prevent duplicates.
Completing a `TEST` review records the comparison and existing QA sample, then assembles the result in the same
transaction; it does not publish `assessment.human-review-completed.v1` to Learning.
