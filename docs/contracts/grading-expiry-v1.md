# Ungraded review expiry contract (v1)

A Mentor review (a Writing or Speaking answer the learner sent to the examiner they chose) must not stay open for ever
because the examiner never grades it and the learner never answers the late notice
([`grading-overdue-v1.md`](grading-overdue-v1.md)). When the learner does nothing for **48 hours after that notice**,
Assessment closes the review: it leaves the examiner's queue, the learner is told, and Access gives the credit back. The
event carries no essay text, no recording, no band and no learner name.

The chosen-examiner policy below is unchanged. System pool reviews of source **LESSON/PRACTICE** additionally expire
96 hours after sending. System TEST/MOCK reviews and legacy jobs attached directly to exam attempts are excluded from
the new pool policy. Having `reviewSubmissionId` alone does not distinguish these cases: TEST/MOCK also create standalone
reviews. Their existing chosen-examiner and credit rules stay unchanged.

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

## System pool reviews (2026-12-10)

- Eligibility: HUMAN job with `human_review_submission_id`, no requested examiner, reason in
  `LLM_FAILED`, `LLM_QUOTA`, `LLM_NOT_CONFIGURED`, `COURSE_GATE_POLICY`, and review source in `LESSON`, `PRACTICE`.
- The deadline is `grading_jobs.created_at + assessment.grading-pool.expiry-hours` (default **96**, environment
  `ASSESSMENT_GRADING_POOL_EXPIRY_HOURS`). No late notice to the learner is required; the existing pool digest to examiners
  continues. Holding a job or saving a draft does not restart its clock.
- Open `QUEUED`/`PROCESSING` jobs are claimed with `FOR UPDATE OF j SKIP LOCKED`. Closing, clearing the draft, marking the
  eligible review `fallback_closed`, and writing the outbox happen in one transaction. A finished job cannot be closed.
- `examinerId` is null, even if an examiner had claimed the pool job. Notification uses the learner as actor.
  Learning returns the points and restores the failed submission; Access acknowledges because no human credit was spent.
- A learner may cancel before the deadline through Learning's existing review cancellation route. Assessment cancellation
  is owned and idempotent, drops drafts, and **does not emit** this expiry event. Learning closes/refunds synchronously into
  its durable reward-grant queue. A completed review returns 409. A cancelled/expired send still counts against daily quota.
- See [fallback generations](human-review-v1.md#closing-and-resending-2026-12-10) for new request ids, refund keys and stale-event guards.

## Event payload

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
- For new eligible pool reviews, `gradingJobId` equals the review id and the generation's request id. This preserves the
  existing payload shape while allowing Learning to reject an old generation without remote calls.
- `submissionId` is the learner's original essay or Speaking answer. It identifies the credit for chosen reviews and the
  fallback generation history in Learning for pool reviews.
- `examinerId` is nullable for a pool expiry; the other identifiers remain required.
- `skill` is `WRITING` or `SPEAKING`.

## When it is sent

The same timer as the late notice (`GradingDeadlineScheduler`, every 5 minutes) looks for open Mentor reviews with a chosen
examiner whose `overdue_notified_at` is 48 hours old or more, and eligible pool reviews sent at least 96 hours ago.
It follows `assessment.outbox.relay.enabled`. The job closing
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
`learnerId`, `actor` = `examinerId` when present, otherwise `learnerId`, `gradingJobId` = the job,
`eventType` = `assessment.grading-cancelled.v1`, with Vietnamese `title` and `body` from `NotificationCopy`. It pushes
`{ id, actorId, eventType, gradingJobId, createdAt }` to the learner on `/user/queue/notifications`. The notice is **not**
switched off by the community preferences and is not listed in `GET /api/notifications/preferences`. There is no e-mail
channel for it.
The web and push copy describe refund of the grading fee (points or credit), so a pool notice never promises a credit.

### Access (`GradingExpiryRefundTopology`)

Queue `access.grading-expiry-refund.v1` (retry `….retry`, 30 seconds, dead-letter `….dlq`, at most 5 retries). Access
refunds the credit spent under `submissionId` for `learnerId`, the same operation as the learner-initiated refund, which is
idempotent per submission (a repeated delivery refunds once). A submission that never spent a credit is acknowledged
(nothing to give back); a submission recorded for another learner is a broken contract and goes to the dead-letter queue;
any other failure is retried.
Pool fallback sends consume no credit, so Access does not change their wallet or credits. Point refunds belong to Learning.

### Learning (`GradingExpiryLearningTopology`)

Queue `learning.grading-expiry.v1` (retry `….retry`, 30 seconds, dead-letter `….dlq`, at most 5 retries), added 2026-12-07.
Learning refuses an event that breaks the contract (not JSON, an event type other than the routing key, a missing or
non-UUID `eventId`, `learnerId`, `submissionId` or `gradingJobId`) into the dead-letter queue. For Writing and Speaking it
first checks fallback sends. Under the learner lock, in one local transaction, it checks the current generation/review,
ignores closed/completed/stale sends, queues the idempotent point refund, closes that generation, removes its request
mapping and restores `FAILED` or `NEEDS_EXAMINER` with the original point cost and failure code. No HTTP occurs in the
consumer. A positive cost with no recorded debit ledger produces an ids-only warning rather than an unbacked refund.
The first accepted send may have unrelated legacy job/review ids, including when earlier generations were refused during
a rolling upgrade; it must have no earlier accepted send. Later accepted sends match job/review/request ids.

After commit, Writing revokes its lesson block only if the essay is still failed and no current review keeps it done.
Speaking did not finish its lesson practice by being sent, so no revocation is needed. When there is no fallback send,
the original behavior remains: Writing marks its chosen request closed and revokes completion if no other essay keeps
the block done; Speaking is acknowledged. See [`lesson-writing-v1.md`](lesson-writing-v1.md).
Repeated delivery changes nothing; temporary failures use shared `MessageRetry`. Another learner's submission changes nothing.

## Reading it

`GET /api/assessments/grading-jobs/mine` items gain `cancelAt`, `autoCancelled` and `keptWaiting`. `cancelAt` is when an open
Mentor review is closed if nothing changes: `overdue_notified_at` + 48 hours, or, before the notice went out, `requestedAt` +
96 hours. An eligible open pool job reports `createdAt` + configured pool expiry and `canCancel: true`.
`cancelAt` is null for system TEST/MOCK pool jobs, direct attempt jobs, closed jobs and chosen jobs kept waiting
(`keptWaiting: true`). `autoCancelled` is true when the system closed the job; `state` is
`CANCELLED` in both cases. `GET /api/notifications` items carry `gradingJobId` as for the late notice.

## Queue infrastructure

Deploy Learning's generation-aware consumer **before** enabling Assessment's pool expiry. An older Learning consumer
cannot refund these events (and ignores Speaking), so starting expiry first can close a paid send without compensation.
Deploy Notification's nullable-examiner support before pool events are emitted as well.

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
