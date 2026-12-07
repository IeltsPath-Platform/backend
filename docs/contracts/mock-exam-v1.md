# Mock exam v1

Updated: 2026-12-07. A mock exam is the whole IELTS test taken in one go: Listening, then Reading, then Writing, then Speaking, each against its own clock that the server owns. Writing and Speaking are graded by AI when the exam is handed in. Learning owns the fee and the learner-facing start; Assessment owns the attempt, the clocks, the grading and the result; Content owns the published exams.

## Learner routes (through Gateway, role `CUSTOMER`)

### `GET /api/learning/mock-exams`

The published mock exams and what a start costs this learner.

```json
{
  "premium": false,
  "pointCost": 12,
  "exams": [
    {"packageId":"…","packageVersionId":"…","code":"MOCK-1","title":"Mock exam 1","premiumOnly":false}
  ]
}
```

`pointCost` is `learning.mock-exam.free-point-cost` for a Free learner and `0` for a Premium learner. `premiumOnly` is true for an exam whose package carries a `required_feature_key`; only a Premium learner may start it (the web shows it locked to the others).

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
- Each skill has a deadline set when the previous skill ends (the first when the exam starts). The duration of each section is the time limit of the package's section.
- **Completing any part of a skill completes the whole skill** and starts the next skill's clock. A completed or locked skill cannot be reopened and its answers cannot be changed: saving a response after the skill locked, or after the exam ended, is refused with `InvalidAssessmentState`.
- The server enforces the deadline lazily on every read (`structure`, `GET attempt`, saving a response) and by a sweep (`assessment.mock.sweep-ms`, 15 s). It waits `assessment.mock.grace-seconds` (10 s) past the deadline so a client that hands in on time is not refused for latency. Reloading or losing the connection never stops a clock.
- When the last skill ends, the attempt is submitted and graded. The web client warns at 10 and 5 minutes left and hands the skill in by itself at zero.

- An essay or a recording sent for a mock exam's item after its skill ended (handed in, locked by the clock, or the exam over) is refused with `InvalidAssessmentState` on `POST /api/assessments/submissions`. A repeat of a submission already taken (same `submissionKey`) is still answered.

### `GET /api/assessments/mock-exams/allowance`

What the learner has left of the 24-hour limit: `{limit, used, left, nextAt}`. `limit` is Free 1 or Premium 3; `used` counts the mock attempts started in the last 24 hours, not counting cancelled ones or ones with a partial result; `nextAt` is when the oldest counted attempt leaves the window (its start plus 24 hours), `null` while a slot is free. The web shows it above the exam list.

### `GET /api/assessments/attempts/{attemptId}/mock-result`

The owner's graded exam, in the shape of the placement result (`overallBand`, `completedAt`, `skills[{skill, band}]`, `sections`, `speakingFeedback`, `partial`). `404` until grading completes; a skill without a band is left out of `skills`.

## Grading

- Listening and Reading are graded at once by answer matching and use the practice band tables.
- Writing: each essay that the learner handed in is sent for AI grading. An essay that was **not** handed in but has a saved draft (the browser could not hand it in, or the tab was closed) is graded as written: its draft becomes a submission with key `mock-writing-draft-{attemptItemId}`. An empty draft is band 0 without an AI call. Task 2 weighs twice as much as Task 1.
- Speaking: each recorded take is sent to the Speaking grader; with no recordings the band is 0. The web uploads each take as soon as it is recorded so only submissions are left at the deadline. Speaking is waited for at most `assessment.mock.speaking-timeout-seconds` (600).
- The essays and recordings are never judged right or wrong, so they add no mastery evidence.
- A part that was handed in but could not be graded leaves its skill without a band. The result then has no `overallBand` and `partial: true`.
- **Partial result:** Learning gives the fee back (the same refund grant as above) and the attempt no longer counts toward the 24-hour limit. `AssessmentCompleted.v2` carries the optional `partial` flag for this.

## Internal routes (denied to clients by Gateway)

| Route | Service | Use |
|---|---|---|
| `POST /internal/assessments/mock-attempts` | Assessment | Learning opens the exam once the fee is taken: `{requestId, packageVersionId}` returns `{outcome: CREATED \| REPLAYED \| ALREADY_OPEN, attempt}`. Idempotent by `requestId`. |
| `GET /internal/assessments/mock-attempts/eligibility?packageVersionId=` | Assessment | Refuses what a start would refuse; otherwise `{openAttemptId}`. |
| `GET /internal/learning-content/mock-packages` | Content | Published mock exams: `[{packageId, packageVersionId, code, title, premiumOnly}]`. |

## Configuration

| Key | Default | Service |
|---|---|---|
| `assessment.mock.limit-per-24h.free` | 1 | Assessment |
| `assessment.mock.limit-per-24h.premium` | 3 | Assessment |
| `assessment.mock.grace-seconds` | 10 | Assessment |
| `assessment.mock.sweep-ms` | 15000 | Assessment |
| `assessment.mock.speaking-timeout-seconds` | 600 | Assessment |
| `learning.mock-exam.free-point-cost` | 12 | Learning |

## Not yet part of this contract

- Asking an examiner to grade a mock exam's Writing or Speaking (priced like the existing examiner flow; the fee is not settled with the grading AI refund rules above).
