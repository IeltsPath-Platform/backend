# Essay grading v1

Essays of placement (`PLACEMENT`), topic (`TOPIC_GATE`), course (`COURSE_GATE`) and official practice
(`OFFICIAL_PRACTICE`) tests are graded by Learning's essay grader, the one used for course and free Writing practice,
so every test result can show the same detail. Grading costs no points and records no learning evidence: the test result that
Assessment publishes carries it. Assessment keeps its own essay grader as the fallback.

Until 2026-11-28 the events were called `PlacementWritingGradingRequested.v1` and `PlacementWritingGradingCompleted.v1`
and served the placement test only; they were renamed before any deployment.

## Flow

1. On submit, Assessment queues an AI job per sent essay (`grading_jobs`, key `gate-essay:<attemptItemId>:ai`) as before.
   When `assessment.essay-grading.enabled` is true (default), it marks those jobs `PROCESSING` and writes
   `EssayGradingRequested.v1` to `outbox_events` in the same transaction. An essay whose prompt Learning cannot
   use (no stem or task, Task 1 without chart facts) stays `QUEUED` for the local grader.
2. Learning stores the request in `essay_grading_jobs` (queue `learning.essay-grading.requested.v1`,
   retry and DLQ), grades every essay outside the claim transaction, keeps the whole grade, and writes
   `EssayGradingCompleted.v1` to `placement_speaking_outbox` (shared with the Speaking results).
3. Assessment (queue `assessment.essay-grading.completed.v1`, retry and DLQ) completes the graded jobs with
   the band and comments, in the JSON shape its own grader stores, records the grade in `essay_grade_comparisons` as
   the local grader does, then completes the attempt when nothing is pending: the placement result for a placement test,
   the gate result otherwise. A course test still waits for its examiner; the AI grade is a preview. A `FAILED` essay
   goes back to `QUEUED` and the local grader grades it; for a topic, course or official practice test that grader still
   hands the essay to an examiner when it fails too.
4. A job Learning never answers is picked up again by the local grader after `stuck-after` (10 minutes), like any stuck
   AI job. A late answer for a job already completed changes nothing.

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
  "speaking": {"status": "GRADED", "result": { "...": "the display object of a Speaking practice result" }},
  "writing": [{"attemptItemId": "uuid", "submission": { "...": "a Writing submission response, submissionId = attemptItemId" }}]
}
```

`speaking` is null when no recording was sent; its `result` is null unless graded. `writing` lists graded essays only. The
web shows these with the same components as practice: the placement report, and the topic and official practice test
results under each essay question (not the course test, whose band comes from the examiner). It falls back to the
comments in the result
when the detail is missing.
