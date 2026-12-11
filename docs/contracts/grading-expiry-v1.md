# Ungraded review expiry contract (v1)

A Mentor review (a Writing or Speaking answer the learner sent to the examiner they chose) must not stay open for ever
because the examiner never grades it and the learner never answers the late notice
([`grading-overdue-v1.md`](grading-overdue-v1.md)). When the learner does nothing for **48 hours after that notice**,
Assessment closes the review: it leaves the examiner's queue, the learner is told, and Access gives the credit back. The
event carries no essay text, no recording, no band and no learner name.

Exam attempts are **not** covered: a late attempt job holds up a result, has no credit of its own to give back, and keeps
the rules of the late notice. Only jobs with a `reviewSubmissionId` (see [`human-review-v1.md`](human-review-v1.md)) expire.

## The policy

| When | What happens |
|---|---|
| 36 hours after the choice | the examiner is reminded ([`grading-due-soon-v1.md`](grading-due-soon-v1.md)) |
| 48 hours after the choice | the job is `OVERDUE`; the learner is told once ([`grading-overdue-v1.md`](grading-overdue-v1.md)) and may keep waiting, choose another examiner, or cancel |
| **48 hours after that notice** | if the learner did nothing, Assessment **closes** the review: the job becomes `CANCELLED`, an unfinished draft is dropped, the review leaves the examiner's queue, the learner is told, and Access gives the credit back |

- The clock is the moment the notice was recorded (`grading_jobs.overdue_notified_at`), not the moment the job became late.
- "Doing nothing" means no change of examiner, no "keep waiting" and no cancellation. Handing the review to another examiner
  clears the notice mark and the "keep waiting" mark, so the new examiner's 48 hours and then the learner's 48 hours start again.
- The learner who chooses to keep waiting calls `POST /api/assessments/grading-jobs/{id}/keep-waiting`. Assessment records it
  (`grading_jobs.kept_waiting_at`) and never closes that review for lack of an answer: the examiner can still grade it for as
  long as it takes. The mark is stored on the server, so it holds on every device. Repeating the call changes nothing.
- A review the examiner finished is never closed. A review being graded at the moment it expires is still closed, and the
  half-written draft is dropped like any cancelled job's.
- Giving up on purpose (`POST /api/learning/examiner-reviews/{reviewSubmissionId}/cancel`) still works as before.
- No separate warning is sent: the late notice is the warning, and the job's `cancelAt` tells the page when it closes.

## Event

Published by Assessment on exchange `assessment.events`, routing key `assessment.grading-expiry.v1`, through the same outbox
and relay as the other grading events (at-least-once, persistent, confirmed and routed before it counts as sent). The AMQP
`message-id` is the `eventId`.

```json
{
  "eventId": "30000000-0000-4000-8000-000000000001",
  "eventType": "assessment.grading-expiry.v1",
  "occurredAt": "2026-10-31T09:10:00Z",
  "learnerId": "30000000-0000-4000-8000-000000000002",
  "examinerId": "30000000-0000-4000-8000-000000000003",
  "gradingJobId": "30000000-0000-4000-8000-000000000004",
  "submissionId": "30000000-0000-4000-8000-000000000005",
  "skill": "SPEAKING"
}
```

- `gradingJobId` is the learner's job in `GET /api/assessments/grading-jobs/mine`.
- `submissionId` is the learner's essay or Speaking answer the credit was spent for: the key Access refunds.
- `skill` is `WRITING` or `SPEAKING`.

## When it is sent

The same timer as the late notice (`GradingDeadlineScheduler`, every 5 minutes) looks for open Mentor reviews with a chosen
examiner whose `overdue_notified_at` is 48 hours old or more. It follows `assessment.outbox.relay.enabled`. The job closing
(`status` `CANCELLED`, `auto_cancelled_at` set) and its outbox row are written in one transaction, so a crash neither loses
nor repeats the event. `auto_cancelled_at` is how `GET …/grading-jobs/mine` tells a review the system closed
(`autoCancelled: true`) from one the learner gave up. Rows another instance holds are skipped (`FOR UPDATE SKIP LOCKED`), so
any number of instances can run the timer.

## What the consumers do

Three queues are bound to the routing key. **Both Assessment and the consumer declare each queue**, from the same helper in
`common-events`, so a notice, refund or closure published before the consumer ever started is not lost.

### Notification (`GradingExpiryTopology`)

Queue `notification.grading-expiry.v1` (retry `….retry`, 30 seconds, dead-letter `….dlq`, at most 5 retries). Notification
refuses an event that breaks the contract (a missing id, an event type other than the routing key, a `message-id` that is
not the `eventId`) into the dead-letter queue, and otherwise stores one notification per `eventId`: `recipient` =
`learnerId`, `actor` = `examinerId`, `gradingJobId` = the job, `eventType` = `assessment.grading-cancelled.v1`, with Vietnamese
`title` and `body` from `NotificationCopy`. It pushes
`{ id, actorId, eventType, gradingJobId, createdAt }` to the learner on `/user/queue/notifications`. The notice is **not**
switched off by the community preferences and is not listed in `GET /api/notifications/preferences`. There is no e-mail
channel for it.

### Access (`GradingExpiryRefundTopology`)

Queue `access.grading-expiry-refund.v1` (retry `….retry`, 30 seconds, dead-letter `….dlq`, at most 5 retries). Access
refunds the credit spent under `submissionId` for `learnerId`, the same operation as the learner-initiated refund, which is
idempotent per submission (a repeated delivery refunds once). A submission that never spent a credit is acknowledged
(nothing to give back); a submission recorded for another learner is a broken contract and goes to the dead-letter queue;
any other failure is retried.

### Learning (`GradingExpiryLearningTopology`)

Queue `learning.grading-expiry.v1` (retry `….retry`, 30 seconds, dead-letter `….dlq`, at most 5 retries), added 2026-12-07.
Learning refuses an event that breaks the contract (not JSON, an event type other than the routing key, a missing or
non-UUID `eventId`, `learnerId` or `submissionId`) into the dead-letter queue and acknowledges any event whose `skill` is
not `WRITING`. For a Writing review it marks the request of the learner's essay `submissionId` closed and, when the essay
belonged to a lesson's writing block that no other essay keeps done, takes the block (and the lesson's completion it had
made) back: see [`lesson-writing-v1.md`](lesson-writing-v1.md). The step is idempotent per essay, so a repeated delivery
changes nothing; a temporary failure is retried by the shared `MessageRetry`. An event for an essay that is not the learner's
changes nothing.

## Reading it

`GET /api/assessments/grading-jobs/mine` items gain `cancelAt`, `autoCancelled` and `keptWaiting`. `cancelAt` is when an open
Mentor review is closed if nothing changes: `overdue_notified_at` + 48 hours, or, before the notice went out, `requestedAt` +
96 hours; `null` for an exam attempt, once the job is closed, and once the learner chose to keep waiting (`keptWaiting: true`). `autoCancelled` is true when the system closed the job; `state` is
`CANCELLED` in both cases. `GET /api/notifications` items carry `gradingJobId` as for the late notice.

## Queue infrastructure

| What | Notification | Access | Learning |
|---|---|---|---|
| Queue | `notification.grading-expiry.v1` | `access.grading-expiry-refund.v1` | `learning.grading-expiry.v1` |
| Retry queue | `notification.grading-expiry.v1.retry` | `access.grading-expiry-refund.v1.retry` | `learning.grading-expiry.v1.retry` |
| Dead-letter queue (DLQ) | `notification.grading-expiry.v1.dlq` | `access.grading-expiry-refund.v1.dlq` | `learning.grading-expiry.v1.dlq` |
| Dead-letter exchange (DLX) | `notification.grading-expiry.dlx` | `access.grading-expiry-refund.dlx` | `learning.grading-expiry.dlx` |
| Exchange and routing key | `assessment.events` / `assessment.grading-expiry.v1` | the same | the same |

- Whoever changes a queue name, the retry delay, the retry count or the payload must change `GradingExpiryTopology`,
  `GradingExpiryRefundTopology`, `GradingExpiryLearningTopology` (or `GradingExpiryV1`), the consumers and **this contract
  together**.
- The Access and Learning queues are declared by Assessment as well, like Learning's `learning.human-review-completed.v1`: an
  exception to the rule that a consumer owns its queues (`AGENTS.md` §3.5), for the same reason.
