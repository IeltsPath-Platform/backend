# Gamification v1

Learning Service keeps the learner's XP and level, hearts, streak, daily quests, badges and weekly league. Points live in
Access Service; Learning gives no points as a reward (see [Points](#points)). FE: the dashboard (level, hearts, streak, quests), the badges screen and the league tab.

All routes are under `/api/learning`, role `CUSTOMER` unless stated, and act on the verified caller only. Errors use the
body `{ "message": string, "detail": string, "code": string }`. `message` and `detail` contain the same Vietnamese
text; `detail` is retained for existing clients.

## XP and levels

- A correct first answer earns XP by its difficulty tag: `EASY` 10, `MEDIUM` 15, `HARD` 20, untagged 10. Only the first
  submission of a block or set earns XP; a retake earns none.
- Answer XP counted per learner day is capped (default 100). The part over the cap is stored as shadow XP: it is kept for
  history but is not counted toward the total, the level or the league.
- Milestone XP is not capped: a knowledge point reaching consolidate (+25) and maintain (+50), once per point and only for
  practice evidence; streak milestones; completed daily quests.
- The level is `1 + totalXp / levelXp` (default 1000 XP per level). Reaching a new level refills the hearts for free.
- XP is charged per question, not per item: a question with several items earns XP once, and only when every item of
  it is correct. The same unit counts toward the daily cap.
- The day is the learner's local day. `GET /me/settings` returns `{ "timezone": "Asia/Ho_Chi_Minh" }` (the default until
  chosen); `PUT /me/settings` with `{ "timezone": "<IANA region id>" }` saves it. An offset or abbreviation such as `UTC+3`
  is `400 INVALID_TIMEZONE`.

### `GET /me/progress`

```json
{ "totalXp": 1200, "level": 2, "nextLevelAt": 2000, "xpToNextLevel": 800, "xpToday": 60, "dailyCap": 100 }
```

### The `gamification` block in submissions

The responses of a lesson exercise submission, a Practice attempt submission (including free practice) and a review set
submission carry a `gamification` object with what that submission did:

```json
{ "xpEarned": 40, "xpCapped": false, "totalXp": 1240, "level": 2, "leveledUp": false,
  "heartsLost": 1, "heartsRemaining": 4, "nextHeartAt": "2026-10-18T05:00:00Z" }
```

`xpCapped` is true when an answer went past the daily cap. `heartsLost`, `heartsRemaining` and `nextHeartAt` are `null` for
a submission that costs no hearts (a review set). A replayed `requestId` returns the original response, so a repeat earns
and costs nothing more.

## Hearts

A wrong objective answer costs one heart in a lesson exercise, a lesson Practice set and free practice. Review sets, quick
checks, diagnostic probes, practice tests, topic and course tests, placement and essays cost none. The standard maximum is 5
(PREMIUM 7; Learning reads the plan from Access once per submission, and keeps the stored maximum when Access cannot
answer). One heart comes back every 5 hours while below the maximum; the clock stops while hearts are full. A learner
may finish with zero hearts; the next start or submission of a heart-costing kind is refused until a heart returns.

### `GET /me/hearts`

```json
{ "hearts": 3, "maxHearts": 5, "nextHeartAt": "2026-10-18T05:00:00Z", "refillCost": 5 }
```

`nextHeartAt` is `null` when the hearts are full.

### `POST /me/hearts/refill`

Request `{ "requestId": "<uuid>" }`. Fills the hearts for `refillCost` points. Response: the same body as `GET /me/hearts`.
A completed request replays its original response, even after hearts have been consumed; it neither charges nor refills
again. A new purchase needs a new `requestId`. See [purchase recovery](#purchase-idempotency-and-recovery).

| HTTP | Code | When |
| --- | --- | --- |
| 409 | `HEARTS_FULL` | A new request has nothing to refill |
| 409 | `REQUEST_CONFLICT` | The key belongs to another learner, another purchase kind, or a legacy debit |
| 409 | `PURCHASE_IN_PROGRESS` | Another refill request is still pending; refresh state to reconcile it |
| 402 | `INSUFFICIENT_POINTS` | The balance cannot cover `refillCost` |
| 503 | `ACCESS_UNAVAILABLE` | Payment could not be confirmed; retry the same request or refresh state |

### `403 HEARTS_DEPLETED`

Starting or submitting a lesson exercise, a Practice attempt or free practice with no hearts left returns
`{ "detail": "…", "code": "HEARTS_DEPLETED", "nextHeartAt": "…", "refillCost": 5 }`. Reviews can still be submitted.

## Streak

The streak is counted on the server from submitted answers, in the learner's local day. A day with an answer continues it.
An empty day is covered by a freeze if one is owned, otherwise the streak breaks and the lost length is kept for display.
A graded essay (lesson or Practice) counts as an answered day like any other answer: it writes a question event. User Service no longer keeps a streak: the old client-reported one and its `/api/learning-support/streak` route were removed,
and public profiles take the streak (and the target band) from here (see [`POST /internal/learning/streaks`](#post-internallearningstreaks)).

### `GET /me/streak`

```json
{ "currentDays": 6, "longestDays": 16, "freezeAvailable": false, "nextFreezeCost": 10, "activeToday": true,
  "lostStreakDays": 0, "frozenDays": ["2026-11-08"] }
```

After a break, `currentDays` is 0 and `lostStreakDays` is the length that was lost (for "streak lost, was 16 days").

`frozenDays` are the local dates of the latest run of days a freeze covered, oldest first (`yyyy-MM-dd`); the array is empty
when no freeze was ever used. Only the latest run is kept, so an older run is replaced when a new one starts.

### `POST /me/streak/freeze`

Request `{ "requestId": "<uuid>" }`. Buys a freeze with points. A freeze covers the next empty day from the day it is bought:
today if today is still empty when it is judged, otherwise the first empty day after. At most one freeze is owned. The price
is 10 points times the consecutive frozen days counting this one (10, 20, 30, 40, 50); a sixth consecutive freeze is refused.
Response: the same body as `GET /me/streak`. Replaying a completed `requestId` returns the original response and never
grants another freeze, even if the item was consumed or the price of the next freeze changed.

| HTTP | Code | When |
| --- | --- | --- |
| 409 | `FREEZE_ALREADY_OWNED` | A new request is made while a freeze is already owned |
| 409 | `NO_STREAK_TO_PROTECT` | The current streak is 0 |
| 409 | `FREEZE_LIMIT` | More than 5 consecutive frozen days |
| 409 | `REQUEST_CONFLICT` | The key belongs to another learner, another purchase kind, or a legacy debit |
| 409 | `PURCHASE_IN_PROGRESS` | Another freeze request is still pending; refresh state to reconcile it |
| 402 | `INSUFFICIENT_POINTS` | The balance cannot cover `nextFreezeCost` |
| 503 | `ACCESS_UNAVAILABLE` | Payment could not be confirmed; retry the same request or refresh state |

### Purchase idempotency and recovery

Learning commits a `gamification_purchases` intent (`PENDING`) before calling Access. It freezes the point cost and, for
hearts, the maximum to refill. The debit uses the client `requestId` as its idempotency key and the server purchase ID as
its reference. No transaction or learner lock is held during the Access call. Under the learner lock, the benefit and
its original JSON response are committed together (`COMPLETED`). Concurrent retries may repeat the same idempotent debit,
but only one transaction grants the benefit.

An uncertain Access response, or a failure to save after payment, keeps the intent pending. Retrying the same request or
reading `/me/hearts` or `/me/streak` reconciles the corresponding pending purchase with the same price, reference and key.
The state read remains available during Access outages. Only one pending purchase per learner and kind is allowed.
Each payment attempt is recorded before the remote call. A confirmed insufficient balance is stored as `DECLINED` only
when no other payment is unresolved: replay returns 402 without another debit; after topping up, use a new request ID.
A timeout, interrupted attempt or failed local save keeps the purchase pending, even if another attempt reports an
insufficient balance. It remains recoverable by retry or a state read. A confirmed successful debit takes precedence
over a racing insufficient-balance response and clears the unresolved attempts.

Keys used before durable purchase records existed cannot safely reconstruct their original benefit. Access rejects
their old client-ID reference when the new purchase uses a server-ID reference; Learning returns `409 REQUEST_CONFLICT`
without granting a benefit. The client must use a new key for a new purchase. Existing receipts are not backfilled.
Account deletion removes the learner's purchase records through the existing user-deletion worker.

### What counts as a study day

A day counts when the learner submits an answer in Learning (lesson, Practice, free practice, review, diagnostic): the day
is the one of the submission, in the learner's timezone. An assessment result does not count, for the streak or for the
daily quests: it is finalised when grading ends, which can be days after the learner answered, so crediting it would
pay a day the learner did not study. Applying or regrading a result, or replaying a submission, changes neither.

### Streak rewards

Each multiple of 7 days pays +100 XP; day 30 pays +500 XP. A milestone pays once per streak run.

### `POST /internal/learning/streaks`

Service-to-service only: the Gateway does not route `/internal/**`, and the caller forwards the bearer token and
`X-Correlation-Id` of the request it is serving. Community uses it to show a streak and a target band beside public
profiles, with one call per batch.

```json
{ "userIds": ["<uuid>", "<uuid>"] }
```

`userIds` is required, at most 100. Response:

```json
{
  "streaks": [ { "userId": "<uuid>", "currentDays": 6 } ],
  "targetBands": [ { "userId": "<uuid>", "targetBand": 6.5 } ]
}
```

Each learner is judged on their own local day, as `GET /me/streak` does, so a streak that lapsed reads `0`. The call only
reads: it does not store the lapse. A learner with no streak is left out of `streaks` (the caller shows 0). One query
reads the streaks and one reads the timezones, however many learners are listed.

`targetBands` (added 2026-11-29; older callers ignore it) holds the target band of each listed learner's current goal: the
goal with status `ACTIVE`, of which a learner has at most one. A learner whose goals are all `PAUSED`, `ACHIEVED` or
`ABANDONED`, or who has none, is left out (the caller shows no target band). One more query reads every listed learner's
goal. Both lists are sorted by `userId`.

| HTTP | When |
| --- | --- |
| 422 | `userIds` missing, or more than 100 |
| 401 | No valid token |

## Daily quests

### `GET /me/quests`

Three quests per local day, made on first use of the day in the learner's own request (choosing the weakness target
reads Content with that request's token, so a message consumer never makes them). Content is never called inside a
transaction: `GET /me/quests` asks it between transactions, while quests first made by a submission consider only what
the topic cache already holds, so on a cache miss only a point with a pending blocking review can be the target:

| Type | Done when | Reward |
| --- | --- | --- |
| `PRACTICE` | 5 objective answers (lesson, Practice, free practice, review) | +20 XP |
| `WEAKNESS` | 3 answers on the target point in free practice or review | +30 XP |
| `PRACTICE_PLUS` | 10 objective answers; replaces `WEAKNESS` when no point suits | +30 XP |
| `STREAK` | any new answer submitted today (not an assessment result) | +10 XP |

```json
{ "date": "2026-10-18", "completed": 1,
  "quests": [
    { "type": "PRACTICE", "required": 5, "progress": 5, "completed": true, "xpReward": 20, "pointsReward": 0,
      "target": null },
    { "type": "WEAKNESS", "required": 3, "progress": 1, "completed": false, "xpReward": 30, "pointsReward": 0,
      "target": { "knowledgePointId": "…", "code": "R60_TFNG_F_VS_NG", "name": "…" } },
    { "type": "STREAK", "required": 1, "progress": 0, "completed": false, "xpReward": 10, "pointsReward": 0,
      "target": null } ] }
```

Only the first submission of a question counts, and only judged answers (a graded essay is one); exams and diagnostic probes
do not. The weakness quest counts free practice and review answers on the target point only. The target is a `PRIORITY` or `CONSOLIDATE` point with a practice set or a blocking review, a blocked one first, then the
lowest mastery. A reward is paid once, when the quest completes; there is no claim endpoint.

## Badges

### `GET /me/badges`

The active badges and any inactive badge the learner already holds, ordered by code:

```json
[{ "code": "STREAK_7", "name": "Chuỗi 7 ngày", "description": "…", "rewardPoints": 0, "awarded": true,
   "awardedAt": "2026-10-17T14:00:00Z", "progress": { "current": 7, "target": 7 } },
 { "code": "COURSE_PASSED", "name": "…", "description": "…", "rewardPoints": 0, "awarded": false, "awardedAt": null,
   "progress": null }]
```

`progress` is present for counted badges and `null` for the others. Catalog: `STREAK_7`, `STREAK_30`, `STREAK_100`,
`KP_MAINTAIN_10`, `KP_MAINTAIN_50`, `FIRST_TOPIC_TEST`, `COURSE_PASSED`, `LEVEL_10`, `QUESTS_30`. A badge is awarded once and
never taken back. `rewardPoints` and a quest's `pointsReward` are always 0 and stay in the responses for older clients.

### `PATCH /admin/badges/{code}`

Role `CONTENT_AUTHOR`. Request `{ "active": false }`. A switched-off badge is no longer awarded; those already held are kept. Response
`{ code, name, description, rewardPoints, active }`. `404 BADGE_NOT_FOUND` for an unknown code.

## Weekly league

A league week runs from Sunday 00:00 UTC to the next Sunday 00:00 UTC. A learner with counted XP in the week is placed in a
group of up to 30 learners of the same tier (Bronze, Silver, Gold, Sapphire, Diamond, Ruby, Amethyst) and ranked by weekly
XP; on a tie, whoever reached that XP first ranks higher. When the week closes the top 7 move up a tier and, in a group of
at least 23, ranks 23 and below move down; the others stay. A group of 7 or fewer is promoted whole, and a group under 23
demotes nobody. Amethyst stays at the top and Bronze at the bottom. A learner with no XP in the week is in no group and keeps
their tier. A learner whose previous week has not been closed yet plays the new week in the tier that previous rank leads to
(top 7 up, rank 23 and below down), the same one the close will give them.

### `GET /me/league`

```json
{ "tier": "SILVER", "weekStart": "2026-10-18", "closesAt": "2026-10-25T00:00:00Z", "joined": true,
  "table": [{ "rank": 1, "displayName": "Mina", "weeklyXp": 340, "you": false, "zone": "PROMOTION" },
            { "rank": 2, "displayName": "Lan", "weeklyXp": 280, "you": true, "zone": "PROMOTION" }],
  "groupSize": 30, "promoteTop": 7, "demoteFrom": 23 }
```

`zone` is `PROMOTION`, `SAFE` or `DEMOTION`. The table carries display names only: no email and no id of another learner.
`displayName` is `null` if User Service could not give it. `joined` is false and `table` is empty until the learner earns XP
this week.

### `GET /me/league/history?weeks=8`

`weeks` 1 to 26 (default 8), else `400 INVALID_WEEKS`. Closed weeks, newest first:
`[{ "weekStart": "2026-10-11", "tier": "SILVER", "weeklyXp": 340, "finalRank": 2, "outcome": "PROMOTED" }]`.

## Points

Streaks, quests, badges and mastered knowledge points give no points. Learning still sends one kind of grant through its
reward queue, the refund of AI grading points (`ai-result-report-v1.md`, [Access points contract](access-points-v1.md)).

## Configuration

`learning.gamification.default-timezone`, `learning.gamification.xp.*`, `learning.gamification.hearts.*`,
`learning.gamification.quests.*`, `learning.rewards.*`, `learning.league.close-cron`, `learning.league.close-enabled`.
