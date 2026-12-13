# Placement assignment and retake v1

Updated: 2026-11-29 (essay band in the placement report); 2026-11-28 (placement history); 2026-11-18. This contract covers Learning's pool-based exam assignment and Assessment's independent started-attempt limit. Placement is optional: it informs the learner's diagnostic band and course recommendation but does not gate courses, topics or lessons.

## Learning routes

All routes require a learner bearer token through Gateway and role `CUSTOMER`. The learner identity comes from the verified token. Content's internal placement catalogue is not exposed to learners.

### `GET /api/learning/placement-test` (deprecated)

Kept unchanged for clients that predate the pools (the mobile app); the web app does not use it. A learner without a placement gets `{packageId, packageVersionId}` of a randomly chosen exam of the `BAND_5_9` pool, so a shortened exam is never handed to such a client. A learner who already has a placement gets `409 PLACEMENT_ALREADY_DONE`; with no published exam in the pool the route returns `404 NO_PLACEMENT_TEST`. It records no assignment and has no retake, but Assessment still caps the band at the pool of the exam and applies its own started-attempt limit. Remove it once the mobile app uses the routes below.

### `GET /api/learning/placement-test/options`

Returns the available exam count for each pool, the Learning assignment limit, the learner's current quota and latest placement state. `nextRetakeAt` is null while an assignment is available; at the limit it is the earliest counted assignment's `assignedAt + 24 hours`.

```json
{
  "pools": [
    {"pool":"BAND_0_3","examCount":2},
    {"pool":"BAND_3_5","examCount":2},
    {"pool":"BAND_5_9","examCount":1}
  ],
  "limitPer24h":3,
  "retakesLeft":2,
  "nextRetakeAt":null,
  "hasPlacement":true,
  "currentBand":5.5,
  "openAssignment":null
}
```

`openAssignment`, when present, contains `{assignmentId, pool, packageId, packageVersionId, retakesLeft, nextRetakeAt}`. It is the learner's newest incomplete, unreleased assignment assigned within the 15-minute reuse window (2026-12-13; SRS UC-12 step 3): picking its pool again continues that test, while an older assignment is not offered and picking a pool gives a new test.

### `POST /api/learning/placement-test/assignments`

Request: `{"pool":"BAND_0_3"}`. Valid pools are `BAND_0_3`, `BAND_3_5` and `BAND_5_9`. Returns `{assignmentId, pool, packageId, packageVersionId, retakesLeft, nextRetakeAt}`. The returned `packageVersionId` is used to start an Assessment attempt; the client should resume an existing in-progress placement attempt before requesting another assignment.

Learning permits three unreleased assignments per learner in a rolling 24-hour window. The window counts `assignedAt > now - 24 hours`; released assignments are excluded. At the limit, the route returns HTTP 429 `PLACEMENT_LIMIT_REACHED`. When an incomplete assignment for the same pool is less than 15 minutes old, the same assignment is returned and does not consume another slot. Assessment separately limits started attempts (below). Both services give the slot back for an abandoned try: Learning when the assignment is released, Assessment when the attempt is cancelled, so the number of tries left that Learning reports matches what Assessment will accept.

Assignment reads the published catalogue of every pool in one call to Content (`pool=ALL`), outside the database transaction and without holding any lock, and groups it by pool. The catalogue is cached for 30 seconds. If no published package is available, the route returns 404 `NO_PLACEMENT_TEST`. An unused package is selected at random; after all packages in the pool have been assigned, Learning chooses the package with the oldest latest assignment. Released assignments are excluded from this rotation.

### `POST /api/learning/placement-test/assignments/{assignmentId}/release`

Releases any owned, incomplete assignment and returns `204 No Content`. Use it when an assignment cannot be used to start its exam. A released assignment no longer appears as open, consumes no Learning quota and does not count in package rotation. Completed or unowned assignments return 404 `PLACEMENT_ASSIGNMENT_NOT_FOUND`.

## Assessment attempt limit and grading

Assessment independently allows three started `PLACEMENT` attempts per learner in a rolling 24-hour window. A fourth start returns HTTP 429 `PLACEMENT_LIMIT_REACHED`. Cancellation is available only to the owner of an in-progress placement attempt through `POST /api/assessments/attempts/{id}/cancel`; **a cancelled attempt is not counted**, the same way a released assignment is not counted by Learning. This Assessment limit applies even when an attempt was started without a Learning assignment.

Every skill band stays inside what the chosen exam can show (since 2026-11-29; the pool ceilings are `BAND_0_3` → 3.0, `BAND_3_5` → 5.0, `BAND_5_9` → 9.0):

- Listening and Reading: on `BAND_0_3` and `BAND_3_5` the share of correct answers is spread over 0 to the ceiling, rounded to the nearest half band, with no floor (all correct on `BAND_0_3` is 3.0, half is 1.5; 40% on `BAND_3_5` is 2.0). On `BAND_5_9`, and for a legacy attempt without a pool, the correct-answer count converts through the IELTS 40-question tables. The linear spread is the product owner's rule, not yet checked by an examiner.
- Writing uses graded submitted essays, with Task 2 weighted twice as much as Task 1. An essay not submitted contributes 0. If a submitted essay has no grade when the result is completed, Writing is omitted and `partial` is true.
- Speaking uses the grade of the recording, or `assessment.placement.speaking-band` when Speaking grading is off; it is omitted when there is neither.
- A Writing or Speaking band above the ceiling is held at the ceiling. The graded band itself stays in the essay job and the Speaking job.

Assessment averages the available skill bands and rounds to the nearest half band, so the overall band stays inside the pool; the pool ceiling is still applied to it as a safety net. The persisted `overallBand` and `AssessmentCompleted.v2` event carry that value. `uncappedBand` (stored, not sent to the learner) is the overall band of the same answers without the pool's rules: the 40-question tables and the graded bands. The owned `GET /api/assessments/attempts/{id}/placement-result` response includes `pool`, `ceiling`, `reachedCeiling` (the uncapped band reaches the ceiling, never on `BAND_5_9`) and `partial`, in addition to `overallBand`, `completedAt`, skill bands and report sections. Each skill is `{skill, band, atCeiling}`: `atCeiling` is true when the band is at the ceiling of a `BAND_0_3` or `BAND_3_5` exam, so the learner may be above it (the web shows "3.0+"). A result graded before this rule may hold a skill band above the ceiling; it is read held at the ceiling with `atCeiling: true`. The pool and ceiling are null for a legacy placement attempt that has no pool.

Each Writing essay in `sections[].essays[]` is `{task, band, submitted, feedback, gradedBy}`. An essay not submitted or left blank has `submitted: false` and `band: 0.0`. A submitted essay has the grader's band and feedback, or nulls while awaiting a grade. After automated grading finishes, nonblank essays without a band enter the shared examiner pool. The temporary result includes `pendingExaminerSkills` (an array of `WRITING` and/or `SPEAKING`); clients show these as awaiting an examiner and keep already graded tasks visible. Teacher feedback uses the same `summary` and `criteria` shape as automated feedback.

Since 2026-12-09, each essay and `speakingFeedback` (`{summary, criteria, gradedBy}` when present) carries `gradedBy`: `AI` when the displayed score/comments come from automatic grading, `EXAMINER` when they come from an examiner, and null when unscored or not submitted. This is additive; the existing fields retain their meaning. Source is per essay, so Writing tasks can have different sources. Clients show the automatic-grading reference note once per scored automatic result, never for examiner results, and must not infer the source by comparing summary text. While awaiting an examiner, late automatic detail must not replace the waiting state. `speakingFeedback` itself remains null when no feedback is available.

Speaking technical failures `NOT_CONFIGURED`, `SPEECH_FAILED`, `RUBRIC_UNAVAILABLE`, `TRANSCRIPT_TOO_LONG`, `LLM_FAILED`, `GRADING_FAILED`, `INVALID_RESULT` and `TIMEOUT` enter the pool as one review containing the owned recordings. Missing recordings, `RECORDING_UNAVAILABLE` and `NO_SPEECH` never create examiner work and have no Speaking band. Learners are informed before recording that an examiner may listen if automatic grading fails. Recordings with an open examiner review are retained beyond the usual 90 days.

Once all reviews of a skill are complete, Assessment publishes a new result version, using the same task weights, skill rounding and pool ceilings. Teacher scores use source `HUMAN`; the other skills are retained. Every version keeps the first result's `completedAt`. Learning updates the band and course recommendation for the latest placement attempt; a late result of an older attempt cannot replace a newer attempt. Refreshing the report reloads the updated recommendation.

Learning consumes completed Assessment events. For a placement result it best-effort matches the newest open assignment owned by the learner with the same package version and an assignment time no later than `completedAt`; on a match it records the assignment's completion time and attempt id. An assignment match failure is logged and does not roll back the learner's stored placement band.

## Placement history

`GET /api/assessments/attempts/placement/history?page=0&size=10` (role `CUSTOMER`, owner only) lists the learner's `SUBMITTED` placement attempts, newest first. `size` is 1 to 50; a value out of range returns 400.

```json
{
  "items": [
    {"attemptId":"…","pool":"BAND_3_5","submittedAt":"2026-11-28T09:06:00Z","graded":true,"overallBand":4.5,"partial":false}
  ],
  "page":0,
  "size":10,
  "hasNext":false
}
```

`graded` is false while the attempt has no completed result; `overallBand` is then null. The band and `partial` come from the latest completed result version. `pool` is null for an attempt made before pools. The full report of one graded attempt stays at `GET /api/assessments/attempts/{id}/placement-result`.

## Errors

| HTTP | Code | Meaning |
| --- | --- | --- |
| 400 | `INVALID_PLACEMENT_POOL` | Assignment request has a pool outside the supported enum. |
| 404 | `NO_PLACEMENT_TEST` | No published package is available in the requested pool. |
| 404 | `PLACEMENT_ASSIGNMENT_NOT_FOUND` | Assignment is not open and owned by the learner. |
| 429 | `PLACEMENT_LIMIT_REACHED` | Learning assignment quota or Assessment started-attempt quota is exhausted. |

Content provides the internal published catalogue in [learning-content-internal-v1](learning-content-internal-v1.md) and retains `placementPool` in the package-version response. Assessment grading details are in [assessment-grading-v1](assessment-grading-v1.md); the event shape is defined by [assessment-completed-v2](assessment-completed-v2.md).
