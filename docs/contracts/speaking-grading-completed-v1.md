# SpeakingGradingCompleted.v1

> **The events in this contract were removed on 2026-12-24.** Assessment now sends the work to grading-service over the `grading.events` exchange (`AGENTS.md` §3.6; payloads in `shared/common-events`, package `events/grading`). Kept for the learner-facing parts and as history.

Learning publishes one result through its transactional outbox for each accepted placement request. Assessment deduplicates by `event_id` and attempt. `status` is `GRADED` or `FAILED`; failed results have no band and are treated as partial under placement rule R3. Feedback contains learner-facing Vietnamese text only.

```json
{
  "event_id": "uuid",
  "event_type": "SpeakingGradingCompleted.v1",
  "occurred_at": "ISO-8601",
  "source": "learning-service",
  "data": {
    "attempt_id": "uuid", "user_id": "uuid", "status": "GRADED",
    "band": 6.5,
    "criteria": [{"code": "FC", "band": 7.0, "comment": "Nhận xét tiếng Việt."}],
    "summary": "Nhận xét tổng quan tiếng Việt.",
    "rubric_code": "SPEAKING", "rubric_version": 1, "failure_code": null
  }
}
```

The `band` is the mean of the four criteria, rounded to the nearest half band. Learning also keeps the whole graded result (transcripts, pronunciation, errors) in `placement_speaking_jobs.result` and serves it to the learner with `GET /api/learning/test-grades/{attemptId}` ([placement-writing-grading-v1](essay-grading-v1.md#learner-read)); it never travels in this event.

Correlation and trace context are carried in AMQP headers and stored with the outbox row. Neither event may contain transcript, recording bytes, or signed URL. See also [SpeakingGradingRequested.v1](speaking-grading-requested-v1.md).

If every recording has an empty speech analysis, Learning emits `FAILED` with `failure_code: NO_SPEECH` immediately, without an LLM call or retry. Assessment does not send silent recordings to an examiner. A placement has no Speaking band in this case. The same worker handles mock exams; mock grading treats `NO_SPEECH` as band 0 without a refund. Deploy these consumers together with the silence detection change.

For placement, technical failures `NOT_CONFIGURED`, `SPEECH_FAILED`, `RUBRIC_UNAVAILABLE`, `TRANSCRIPT_TOO_LONG`, `LLM_FAILED`, `GRADING_FAILED` and `INVALID_RESULT` create a shared examiner review. Assessment's own deadline adds `TIMEOUT` to that list. `RECORDING_UNAVAILABLE` cannot be reviewed. Learning sends it only when the storage confirms that a recording is missing; any other storage failure is retried and then sent as `GRADING_FAILED`, so an examiner grades it. The event shape is unchanged.
