# Grading pool waiting v1

Assessment publishes `assessment.grading-pool-waiting.v1` to `assessment.events` with the same routing key. Notification
sends a digest to every active examiner returned by User's existing examiner roster. No HTTP response changes.

```json
{
  "eventId": "6da089dd-8a6d-3ab5-9bc1-83f37c643d01",
  "eventType": "assessment.grading-pool-waiting.v1",
  "occurredAt": "2026-12-09T09:00:00Z",
  "periodKey": "hour:2026-12-09T09:00:00Z",
  "waitingCount": 5,
  "newCount": 2,
  "overdueCount": 1
}
```

All fields are required. Counts are nonnegative integers; `waitingCount` is positive and both other counts are at most
`waitingCount`. At least one of `newCount` or `overdueCount` is positive. The AMQP message id equals `eventId`, and its
routing key and payload `eventType` match the event name. Extra optional fields can be ignored. No learner identity,
essay, recording, examiner identity or feedback is carried.

## Producer

- Open jobs use the existing system-pool predicate: HUMAN, linked human review, no requested examiner, reason
  `LLM_FAILED`, `LLM_QUOTA`, `LLM_NOT_CONFIGURED` or `COURSE_GATE_POLICY`, status QUEUED/PROCESSING. Claimed but unfinished
  system jobs remain open. Paid requests and QA samples are excluded; completed/cancelled jobs are excluded.
- `waitingCount` counts those open jobs. `newCount` counts jobs whose `pool_notified_at` is still null. `overdueCount`
  counts open jobs created strictly more than 48 hours earlier. The digest neither cancels nor reassigns jobs.
- `GradingPoolNoticeScheduler` runs at the start of each hour (Asia/Ho_Chi_Minh); properties
  `assessment.examiner.pool-notice.enabled` (default true) and `.cron` (default `0 0 * * * *`).
- A transaction advisory lock permits one instance to mark/count jobs and write an outbox event atomically. A locked
  snapshot keeps counts consistent with concurrent grading. Rollback restores both notification marks and the event.
- With new jobs, `periodKey` is `hour:` plus `occurredAt` truncated to the UTC hour. Otherwise, overdue jobs cause a
  `day:YYYY-MM-DD` reminder using the Vietnam calendar day. An empty pool or only recent previously notified jobs produce
  no event. At most one event is written per hour; new jobs arriving after that event remain unmarked until a later hour.
  An overdue-only reminder is written at most once per Vietnam day.
- Event id is `UUID.nameUUIDFromBytes(UTF8("grading-pool:" + periodKey))`. The outbox stores the period as aggregate id
  (`GradingPool`). Period deduplication relies on the shared outbox's enforced minimum retention of two days; pending and
  failed rows are retained. The common relay publishes outside the transaction with publisher confirms.
- Assessment migration V48 adds nullable `grading_jobs.pool_notified_at`. Existing open pool jobs enter the first digest.

## Consumer and delivery

Both services declare the identical durable topology **unconditionally** from `GradingPoolWaitingTopology`:

| Route | Name |
|---|---|
| Queue | `notification.grading-pool-waiting.v1` |
| Retry queue | `notification.grading-pool-waiting.v1.retry` (30 seconds, at most five retries) |
| Dead-letter exchange | `notification.grading-pool-waiting.dlx` |
| Dead-letter queue | `notification.grading-pool-waiting.v1.dlq` |

The listener is always registered. If learning mail is unavailable/disabled, it acknowledges a valid event and discards
it. `NOTIFICATION_MAIL_EXAMINER_POOL_WAITING_ENABLED=false` also disables this digest. An empty active roster is logged
and acknowledged. Roster or send failures use `MessageRetry`; malformed contracts go straight to the DLQ. The existing
Notification administrator replay API routes this DLQ through the Assessment exchange.

Each examiner's delivery id is `UUID.nameUUIDFromBytes(UTF8("grading-pool:" + examinerId + ":" + periodKey))`. Existing
delivery records and daily reservations make duplicate events and retries after a partial send safe. Contact lookup,
learning-mail preference, unsubscribe links and the existing **three non-security mails per person per Vietnam day**
cap apply. Missing contacts, opt-out and a held daily slot do not cause retry. SMTP and roster HTTP calls hold no
transaction/lock. SMTP delivery itself retains the existing mail transport guarantees.

Template `EXAMINER_POOL_WAITING` / `examiner-pool-waiting` requires `displayName`, `waitingCount`, `newCount`,
`overdueCount`, `actionLink`, `unsubscribeLink`. Vietnamese HTML/plain text point to `/examiner/grading/writing`.
No Notification migration or frontend change is needed.

## Verification

`GradingPoolNoticeIntegrationTest` covers hourly/daily boundaries, later arrivals, concurrency, rollback and excluded jobs.
`AssessmentOutboxIntegrationTest` proves producer-only queue declaration and relay delivery. `GradingPoolWaitingV1JsonTest`
freezes the payload and forward compatibility. `GradingPoolWaitingBrokerIntegrationTest` covers duplicate/partial sends,
empty roster, retry/DLQ/replay and the daily cap against PostgreSQL/RabbitMQ. `GradingPoolWaitingListenerTest` covers
disabled mail/template and invalid contracts. `MailTemplatePreviewTest` renders the new template.
