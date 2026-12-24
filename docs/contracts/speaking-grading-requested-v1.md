# SpeakingGradingRequested.v1

> **The events in this contract were removed on 2026-12-24.** Assessment now sends the work to grading-service over the `grading.events` exchange (`AGENTS.md` §3.6; payloads in `shared/common-events`, package `events/grading`). Kept for the learner-facing parts and as history.

Assessment publishes this event through its transactional outbox when a placement submission includes Speaking recordings and `assessment.placement.speaking-grading.enabled` is true. Learning owns the queue and job. The event contains no transcript or signed URL; `object_key` is a storage key in the configured shared `speaking-recordings` bucket.

```json
{
  "event_id": "uuid",
  "event_type": "SpeakingGradingRequested.v1",
  "occurred_at": "ISO-8601",
  "source": "assessment-service",
  "data": {
    "attempt_id": "uuid",
    "user_id": "uuid",
    "items": [{
      "attempt_item_id": "uuid", "part_no": 1, "question_no": 1,
      "question": "Question text", "object_key": "speaking/user/uuid.wav"
    }]
  }
}
```

`question` is read from the question frozen on the attempt item when the attempt started; nothing the learner sends with a
recording can change it. `object_key` points to a WAV recording, the only format Assessment accepts for upload.

The consumer deduplicates by `event_id` and `attempt_id`. It retries transient delivery failures and sends invalid or exhausted messages to its dead-letter queue. Correlation and trace context travel in AMQP headers; they are persisted on outbox rows, not duplicated in this payload.
