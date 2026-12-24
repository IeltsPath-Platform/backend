# Access points contract v1

`shared/common-events` mã hóa tên exchange, routing key và payload của grant điểm (`PointsGrantMessaging`, `PointsGrantRequested`, `PointsGrantSettled`). Đổi tên hoặc hình dạng phải đổi module và file này cùng lúc.

Access owns point balances and enforces the daily earning limit. All `/internal/**` routes require a verified internal
service JWT; the Gateway blocks them from public clients.

## Spending points from a service

`POST /internal/access/points/debit` is service-to-service only and requires the caller identity to match `userId`.
The JSON body is `{userId, amount, referenceType, referenceId, idempotencyKey, description}`; `amount` must be positive,
`referenceId` is a UUID, and repeating an identical idempotency key returns the existing debit result rather than taking
Points again. Learning uses `referenceType: "COURSE_UNLOCK"` for durable course-skill purchases; the ledger transaction
type is `COURSE_UNLOCK_DEBIT`. The caller records a pending purchase before this debit and replays it with the same key
if the response is lost.

## Point history of a learner

`GET /api/access/me/points/history?offset=&limit=&type=&direction=` returns the learner's own ledger entries, newest first:
`id`, `userId`, `delta`, `balanceAfter`, `transactionType`, `referenceType`, `referenceId`, `description`, `createdAt`.
Every change of a wallet writes one entry. `limit` is 1 through 100 (default 20) and `offset` is a multiple of `limit`.
Both filters are optional: `type` is one ledger transaction type, `direction` is `IN` (points added) or `OUT` (points
taken). An unknown value is refused with `400`.

## Premium lookup and human-grading credits

`GET /internal/access/users/{userId}/premium` returns `{"premium": true|false}`. It accepts an internal `CUSTOMER` or
`ADMIN` token and deliberately does not require the token subject to equal `{userId}`: Learning and Assessment background
workers use service-subject tokens. The response contains only the boolean. Public clients cannot reach `/internal/**`.

`POST /internal/access/human-grading/consume` and `/refund` are idempotent by `submissionId`. A consume spends one credit
from the active subscription's daily allowance, or a bonus credit once the allowance of the day is used up, records which of
the two (`DAILY` or `BONUS`) with the consumption and writes the outbox event; the response is
`{ "submissionId", "remainingCredits", "charged": true }` where `remainingCredits` is what is left today plus the bonus
credits. A repeat returns `charged: false` without spending again. Refunding a charged consumption puts a `DAILY` credit spent
on the current day (`Asia/Ho_Chi_Minh`) back into the allowance; a `DAILY` credit spent on an earlier day, and any
`BONUS` credit, is added to the bonus credits. Without an active subscription or a remaining credit, consume returns
`402 HUMAN_GRADING_CREDIT_REQUIRED`.

`GET /api/access/me/subscription` returns `remainingCredits` (bonus credits included) and `humanGradingBonusCredits`.

## Wallet limit

A wallet holds at most `access.points.max-balance` points (`ACCESS_POINTS_MAX_BALANCE`, default 1000).

| Points added by | When it would pass the limit |
| --- | --- |
| Activation key | Refused with `400 POINT_BALANCE_LIMIT`; the key stays unused. |
| Manual adjustment | Refused with `400 POINT_BALANCE_LIMIT`. Deductions are always allowed. |
| Learning reward, `BADGE` included | Granted only up to the limit and answered `capped`; the rest is not owed later. |
| Refund | Given back in full, so the balance may pass the limit. |

A point product larger than the limit cannot be created (`400 POINT_BALANCE_LIMIT`). A wallet already above the limit
keeps its balance.

## Earning points

Points are earned only through the `points.grant.requested` message below. Access exposes no HTTP route that credits
points: `/internal/**` accepts any verified internal JWT, so a credit route would let any service, or anyone holding a
learner's internal token, mint unlimited points. `POST /internal/access/points/credit` does not exist and returns `404`.

Learning gives no points as a reward. The only grant it sends is `AI_GRADING_REFUND`; Access still accepts the four
reward reasons below so that grants queued before rewards were removed can be settled.

`reason` is one of `STREAK_MILESTONE`, `KP_MASTERED`, `DAILY_QUEST`, `BADGE`, or `AI_GRADING_REFUND`. `amount` is 1 through 100,
`referenceId` is 1 through 100 characters, and the idempotency key (the grant ID) is at most 120 characters.

`AI_GRADING_REFUND` gives back the points of an AI grading whose report an examiner accepted
(`ai-result-report-v1.md`). Its `referenceId` is the id of the `AI_GRADING_DEBIT` ledger entry being refunded: the entry
must belong to the same user and be at least `amount` points, and each debit is refunded at most once. Anything else is
answered `FAILED` with `INVALID_PAYLOAD`. A refund is written as an `AI_GRADING_REFUND` ledger entry, is never capped and
does not count toward the daily learning-reward limit.

The mock exam reuses `AI_GRADING_REFUND` for the fee a Free learner paid to start it (`mock-exam-v1.md`): the debit has
reference type `MOCK_EXAM`, and Learning refunds it when the exam could not be opened after the fee was taken, or when the
graded result is `partial`. The refund rules above are unchanged: the entry is the learner's own debit and is refunded at most once.

The daily learning-reward limit is shared by `STREAK_MILESTONE`, `KP_MASTERED`, and `DAILY_QUEST`, uses a rolling 24 hours (not a calendar day), and
defaults to 20 points. `BADGE` grants are exempt from the daily limit and do not count toward the daily total. Configure the limit
with `access.points.daily-earn-limit` or `ACCESS_POINTS_DAILY_EARN_LIMIT`. A partially granted request is `capped`;
when no points remain, nothing is granted and no ledger entry is written. Replaying the same grant with the same user,
amount, reason, and reference returns the original result without crediting again. Reusing the grant ID with different
request data is a conflict.

## Learning reward messages (C6)

Access consumes `points.grant.requested` on durable queue `access.points-grant`, bound to durable topic exchange
`learning.points` with routing key `points.grant.requested`.

Learning publishes with publisher confirms and mandatory routing. A grant counts as sent only after the broker confirms
it and no queue returned it as unroutable; the queue is declared by Access, so a grant sent before Access has declared
it is returned, stays pending without using up one of its sends, and goes out on a later run. A grant given up after
its last send is logged as a warning with its id and the reason.

```json
{
  "grantId": "<uuid>",
  "userId": "<uuid>",
  "amount": 1,
  "reason": "DAILY_QUEST",
  "referenceId": "<reason-specific-reference>"
}
```

The reason set and amount/reference limits are the ones above. Access uses `grantId` as the idempotency key.
The daily limit applies to the three non-badge reasons; `BADGE` grants are cut only by the wallet limit
and are excluded from the amount counted for the rolling 24 hours.
It publishes a result to `learning.points` with routing key `points.grant.settled`:

```json
{
  "grantId": "<uuid>",
  "status": "GRANTED",
  "error": null
}
```

## Failures, retry and dead letters

The grant queue `access.points-grant` dead-letters to `access.points-grant.dlq` (through the direct exchange
`access.points-grant.dlx`), and the consumer never puts a refused message back on the queue. A payload that cannot
be read is answered `FAILED` as below. A grant that violates a database constraint is refused and dead-lettered. Any
other failure is treated as temporary: the message is parked on `access.points-grant.retry`, which holds it for 30
seconds and hands it back to the grant queue, up to 5 times; after that it is dead-lettered. The count travels in the
`x-retry-count` header. Crediting is idempotent per grant ID, so handling a message again never pays twice.

Queue arguments cannot change once a queue exists. A broker that already holds `access.points-grant` (or Learning's
`learning.points-grant-settled`) declared without the dead-letter arguments answers `PRECONDITION_FAILED` at start-up
until that queue is deleted; neither queue exists on `main`, so only development brokers that ran this branch need it.

`status` is `GRANTED`, `CAPPED`, or `FAILED`. Invalid payloads, including an unknown reason, return `FAILED` with
`error: "INVALID_PAYLOAD"`. Reusing a grant ID with different request data returns `FAILED` with
`error: "GRANT_ID_CONFLICT"`. A repeated identical grant is safe and does not add points twice; the settled status
reflects the original credit result.

## Manual adjustment

`POST /api/access/admin/points/adjust` requires `STAFF_MANAGER`; `ADMIN` is refused with 403 (changed 2026-12-08). The
path is unchanged. The manager finds the learner with `GET /api/users/learners`, see
[`user-management-v1.md`](user-management-v1.md).
