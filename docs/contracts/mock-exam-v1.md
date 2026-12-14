# Mock exam v1

Updated: 2026-12-08. A mock exam is the whole IELTS test taken in one go: Listening, then Reading, then Writing, then Speaking, each against its own clock that the server owns. Writing and Speaking are graded by AI when the exam is handed in. Learning owns the fee and the learner-facing start; Assessment owns the attempt, the clocks, the grading and the result; Content owns the published exams.

## Learner routes (through Gateway, role `CUSTOMER`)

### `GET /api/learning/mock-exams`

The published mock exams and what a start costs this learner.

```json
{
  "premium": false,
  "pointCost": 12,
  "exams": [
    {"packageId":"…","packageVersionId":"…","code":"MOCK-1","title":"Mock exam 1","premiumOnly":false,"examQuarter":"2026-Q4"}
  ]
}
```

`pointCost` is `learning.mock-exam.free-point-cost` for a Free learner and `0` for a Premium learner. `premiumOnly` is true for an exam whose package carries a `required_feature_key`; only a Premium learner may start it (the web shows it locked to the others).

Content V171 supplies five published demo exams, `MOCK-01` through `MOCK-05`; only the fifth is Premium-only. Each has its own cloned `EXAM` questions, assembled from existing practice packages with shared passages, audio and charts. They reuse practice content rather than introducing five independent new test sets. The seed needs the earlier practice seeds and their storage assets.

`examQuarter` (`YYYY-Qn`, or null) is the quarter the content author gave the mock test; the web filters by it. The author reads and sets it with `GET` / `PUT /api/content/admin/packages/{id}/exam-quarter` `{examQuarter}` (role `CONTENT_AUTHOR`; mock tests only; blank clears it; it may change after publication). It does not affect publishing, starting or grading.

### `POST /api/learning/mock-exams/starts`

Header `Idempotency-Key` (a UUID the client keeps until the start is settled), body `{"packageVersionId":"…"}`. Returns `{attemptId, alreadyOpen, pointsCharged}`.

- A learner has one mock exam open at a time. Asking again while one runs returns it with `alreadyOpen: true` and charges nothing.
- Repeating a request with the same key returns the same exam and never charges twice.
- Learning asks Assessment what it would refuse (`GET /internal/assessments/mock-attempts/eligibility`) **before** taking the fee, so a learner at the limit or without Premium is never charged. A refusal that still comes after the fee (the learner started elsewhere in between) gives the fee back as a refund grant of the debit, reason `AI_GRADING_REFUND`, reference type `MOCK_EXAM`.

| Status | Code | Meaning |
|---|---|---|
| 429 | `MOCK_LIMIT_REACHED` | The 24-hour limit is used (Free 1, Premium 3). |
| 403 | `PREMIUM_REQUIRED` | The exam is Premium-only. |
| 402 | `INSUFFICIENT_POINTS` | The learner cannot pay the fee. |
| 409 | `MOCK_START_CANCELLED` | The start was cancelled before it opened. |
| 503 | `MOCK_EXAM_UNAVAILABLE` | Assessment or Access could not be reached; nothing was kept, repeat the same request. |

### Taking the exam (Assessment, role `CUSTOMER`)

The exam uses the ordinary attempt routes: `GET /api/assessments/attempts/{id}`, `…/structure`, `…/responses`, `PUT` a response, `POST …/sections/{sectionId}/start` and `…/complete`.

- `structure` carries `serverNow` (the server clock when it was read) and, per section, `deadlineAt`. A client counts down to `deadlineAt` using only the time it measured since reading `serverNow`, so the learner's own clock never matters.
- Each skill has a deadline set when the previous skill ends (the first when the exam starts). Its duration is the time limit on that skill's first package section; later parts share the same clock and have no separate time limit.
- **Completing any part of a skill completes the whole skill** and starts the next skill's clock. A completed or locked skill cannot be reopened and its answers cannot be changed: saving a response after the skill locked, or after the exam ended, is refused with `InvalidAssessmentState`.
- The server enforces the deadline lazily on every read (`structure`, `GET attempt`, saving a response) and by a sweep (`assessment.mock.sweep-ms`, 15 s). It waits `assessment.mock.grace-seconds` (10 s) past the deadline so a client that hands in on time is not refused for latency. Reloading or losing the connection never stops a clock.
- When the last skill ends, the attempt is submitted and graded. The web client warns at 10 and 5 minutes left and hands the skill in by itself at zero.

- An essay or a recording sent for a mock exam's item after its skill ended (handed in, locked by the clock, or the exam over) is refused with `InvalidAssessmentState` on `POST /api/assessments/submissions`. The submitted `skill` must be the skill of the item's section, otherwise it is refused the same way. A repeat of a submission already taken (same `submissionKey`) is still answered. Speaking recordings are WAV only (`POST /api/assessments/speaking-recordings`).

### `GET /api/assessments/mock-exams/allowance`

What the learner has left of the 24-hour limit: `{limit, used, left, nextAt}`. `limit` is Free 1 or Premium 3; `used` counts the mock attempts started in the last 24 hours, not counting cancelled ones or ones with a refundable result. A partial result waiting for an examiner still counts. `nextAt` is when the oldest counted attempt leaves the window (its start plus 24 hours), `null` while a slot is free. The web shows it above the exam list.

### `GET /api/assessments/attempts/{attemptId}/mock-result`

The owner's graded exam, in the shape of the placement result (`overallBand`, `completedAt`, `skills[{skill, band}]`, `sections`, `speakingFeedback`, `partial`, `pendingExaminerSkills`) plus `refundable`. `404` until automatic grading completes; a skill without a band is left out of `skills`. `pendingExaminerSkills` lists skills with open examiner work. Teacher essay bands, criteria and comments replace automatic feedback in `sections`; teacher Speaking feedback takes precedence in `speakingFeedback`.

## Grading

- Listening and Reading are graded at once by answer matching and use the practice band tables.
- Writing: each essay that the learner handed in is sent for AI grading. An essay that was **not** handed in but has a saved draft (the browser could not hand it in, or the tab was closed) is graded as written: its draft becomes a submission with key `mock-writing-draft-{attemptItemId}`. An empty draft is band 0 without an AI call. Task 2 weighs twice as much as Task 1.
- Speaking: each recorded take is sent to the Speaking grader; with no recordings the band is 0. The web uploads each take as soon as it is recorded so only submissions are left at the deadline. Speaking is waited for at most `assessment.mock.speaking-timeout-seconds` (600).
- The essays and recordings are never judged right or wrong, so they add no mastery evidence.
- A part that was handed in but could not be graded leaves its skill without a band. The result then has no `overallBand` and `partial: true`.
- **System reviews:** each nonblank failed essay and a failed Speaking section (except `RECORDING_UNAVAILABLE` and `NO_SPEECH`) is sent to the examiner pool, with source `MOCK`. The request key is a stable UUID derived from `mock-fallback:{attemptId}:{itemId}` (or `speaking`); the source submission is the actual learner submission. No credit intent, debit or credit refund is created.
- **Refund:** `partial` means a skill has no band; `refundable` means at least one missing skill cannot be sent to an examiner. Only `refundable` returns the fee and the 24-hour slot. Thus a lost recording refunds even if Writing is waiting for an examiner. `AssessmentCompleted.v2` keeps its existing Learning semantics: its optional `partial` flag is true only when `refundable` is true. Later examiner versions preserve `refundable` and publish no new Learning event.
- **Silence:** `NO_SPEECH` earns Speaking band 0, with no review or refund. A missing recording stays ungraded and refundable.
- Assessment V46 preserves existing refunds by copying old `partial` values to `refundable`; new rows default to false. System review links have a null `credit_key` and are excluded from credit compensation.

## Asking an examiner (Assessment, role `CUSTOMER`)

After the result is out, the learner may have an examiner grade Writing or Speaking again. It is the same examiner review as for practice work ([human-review-v1](human-review-v1.md)) with source `MOCK`, at the same price: Premium human-grading credits only, **one per essay** (a full Writing is two) and **one for the Speaking**.

| Route | Behavior |
|---|---|
| `GET /api/assessments/attempts/{attemptId}/mock-examiner` | `{premium, requestableUntil, skills:[{skill, status: NONE\|PENDING\|DONE\|CANCELLED, credits, blocked: NOT_GRADED\|EXPIRED\|TOO_SHORT\|null, cancellable, refundPending, systemSent, reviews:[{jobId, task, status, band, feedback, examinerId, overdue}]}]}` |
| `POST …/mock-examiner/{WRITING\|SPEAKING}` `{examinerId}` | `202` with the same body. Spends the credits and opens one review per essay long enough, or one for all recordings. Repeating it spends nothing. Refused when the skill is blocked, with `402` without credit, and as any review is when the examiner takes no new work. |
| `POST …/mock-examiner/{skill}/cancel` | Gives up the reviews that are late and have no examiner change left, and refunds their credits. |

- A skill can be asked for once per attempt, within `assessment.mock.examiner-window-days` (7) after submission, only where the AI graded actual work. An essay under `assessment.mock.examiner-min-words` (50) words is not sent.
- The examiner grades in the ordinary queue; Speaking recordings are the exam's own.
- A system review returns `systemSent: true`, `credits: 0`, `cancellable: false`; it cannot be changed or cancelled by the learner. A request for a skill with an open system review returns `409`: "Phần này đang chờ giáo viên chấm, bạn không cần gửi thêm." The web shows its free status and hides paid send, cancel and late-examiner controls. Paid requests keep the existing rules below.
- When no review of the skill is open any more and at least one was graded, the next result version is written: the skill takes the examiner's band, higher or lower than the AI's, with `grading_source = HUMAN`, and the overall band is worked out again. Writing weighs Task 2 twice; an essay whose review was cancelled keeps its AI band. The report and the examiner overview both show teacher bands and comments.
- A late review follows the usual rules (keep waiting, change examiner twice, cancel, automatic closing with refund); `GET /api/assessments/grading-jobs/mine` lists it.
- No `HumanReviewCompleted` event goes to Learning and nothing writes mastery.

### Durable examiner credit recovery

Before consuming credit, Assessment V43 persists one active intent per attempt/skill and immutable work snapshots with credit keys unique to that request generation. `PENDING` can mean the request is still being opened, with no review jobs yet. Repeating the request or the background scheduler resumes the same generation; it does not create another debit.

A definitive refusal moves the generation to `REFUND_PENDING`; late cancellation also records pending refunds in the same transaction as cancellation. Access is called outside Assessment transactions. Failed calls remain durable and are retried by `MockExaminerCreditRecoveryScheduler` every `assessment.mock.examiner-recovery-ms` (30000 ms by default), in batches of up to 100 intents. `refundPending: true` means the credit return has not been confirmed; clients must not announce that it has already completed. A failed generation closes only after its compensation completes, after which the learner can make a new eligible request.

Access V23 records mock-specific key ownership and terminal closure. Closing a key refunds its debit once if one exists and fences any delayed consume of that key, including when the close arrived first. Ordinary lesson/practice human-review keys keep their existing retry/refund semantics. These routes require Assessment's internal service identity, not a learner bearer:

| Route | Body | Behavior |
|---|---|---|
| `POST /internal/access/mock-examiner-credits/consume` | `{userId, creditKey}` | Idempotently consumes one Premium credit; a terminally closed key returns `409`. |
| `POST /internal/access/mock-examiner-credits/close` | `{userId, creditKey}` | Idempotent final compensation; closes even before a debit exists. |

Both return the existing credit response shape `{submissionId, remainingCredits, charged}` (`submissionId` is the credit key; close returns `charged: false`). Gateway denies internal routes to clients. Deploy Access before the Assessment consumer/recovery scheduler.

## Internal routes (denied to clients by Gateway)

| Route | Service | Use |
|---|---|---|
| `POST /internal/assessments/mock-attempts` | Assessment | Learning opens the exam once the fee is taken: `{requestId, packageVersionId}` returns `{outcome: CREATED \| REPLAYED \| ALREADY_OPEN, attempt}`. Idempotent by `requestId`. |
| `GET /internal/assessments/mock-attempts/eligibility?packageVersionId=` | Assessment | Refuses what a start would refuse; otherwise `{openAttemptId}`. |
| `GET /internal/learning-content/mock-packages` | Content | Published mock exams: `[{packageId, packageVersionId, code, title, premiumOnly}]`. |

## Result grading source

Since 2026-12-14, a skill an examiner graded also carries `examiner` (`{essayText, annotations, errorCodes, speakingDetail, questions}`) on its essays and on `speakingFeedback`, with the shape in [`placement-retake-v1.md`](placement-retake-v1.md). The learner plays their answers and the examiner's model answers with `GET .../mock-result/recordings/{index}/url` and `.../mock-result/model-answers/{index}/url`, under the same rules as the placement endpoints.

Since 2026-12-09, `GET /api/assessments/attempts/{attemptId}/mock-result` adds `gradedBy`
to each `sections[].essays[]` item and to `speakingFeedback` when present, with the same semantics as
[placement results](placement-retake-v1.md): `AI`, `EXAMINER`, or null for unscored/not-submitted work.
`EXAMINER` includes both free system fallback reviews and Premium credit-funded regrading; a cancelled
review retaining the automatic score remains `AI`. Source is per task, including mixed Writing results.
All existing fields remain unchanged. The reference note appears once only on automatic results and never
on examiner results; `speakingFeedback` remains null when no feedback is available.

## Configuration

| Key | Default | Service |
|---|---|---|
| `assessment.mock.limit-per-24h.free` | 1 | Assessment |
| `assessment.mock.limit-per-24h.premium` | 3 | Assessment |
| `assessment.mock.grace-seconds` | 10 | Assessment |
| `assessment.mock.sweep-ms` | 15000 | Assessment |
| `assessment.mock.speaking-timeout-seconds` | 600 | Assessment |
| `assessment.mock.examiner-window-days` | 7 | Assessment |
| `assessment.mock.examiner-min-words` | 50 | Assessment |
| `assessment.mock.examiner-recovery-ms` | 30000 | Assessment |
| `learning.mock-exam.free-point-cost` | 12 | Learning |
