# Course score and outcome v1

A course is passed by its course test at 70% or more, as a topic test is; the weighted total is the outcome's component score. FE: course score page, topic status, Admin score
configuration screen.

## Rules

- **Topic test (mid-course).** The first topic test a learner takes finishes the topic and opens the next one, whatever the
  score. Its percent is the topic's mid-course score. Topic status gains `COMPLETED` (tested, below 70%) next to `PASSED`.
  A topic below 70% may be tested again; only the first test counts for the score.
- **Mid-course remediation.** A first topic test below `midRemediationBelow` (default 60%) creates a `MID_COURSE` flag, open
  while the blocking reviews made by that test are `PENDING`. It never locks the final test.
- **Course test.** Opens when every topic of the course has been tested; scores and pending reviews do not matter.
  Open reviews from a previous final are optional for a retest. Other assignment errors include
  `403 COURSE_TEST_LOCKED` and `409 COURSE_ALREADY_PASSED`.
- **Total** = `processWeight` Process + `midWeight` mid + `finalWeight` final (defaults 0.2 / 0.3 / 0.5).
  - Process = `practiceShare` Practice (mean of first counted Practice submissions of the course's lessons) +
    `practiceTestShare` milestone practice tests (defaults 0.64 / 0.36); free practice tests do not count. The number of
    milestones comes from Content. A request reads it live; applying a course-test result runs outside a request, where
    Content refuses the call for lack of a learner token, so it uses the count kept when the course test was assigned
    (`course_milestone_counts`).
  - mid = mean first-test percent of the course's topics that have a topic test.
  - final = the newest course test.
  - A component the learner has not done is 0. A component the course does not have is left out and its weight shared out
    among the others, inside Process and in the total.
- **Decision.** After each course test: the course test at 70% or more -> `PASSED` (final; the course is passed); below
  70% -> `REMEDIATION`, whatever the total (2026-12-13; SRS v1: the course test works in the same way as a topic test).
  The total is computed and stored with the outcome as its component scores; `passThreshold` no longer decides the course.
  Otherwise `REMEDIATION`: a `POST_COURSE` flag, the most frequent error codes of the test, and the blocking reviews already
  made for its wrong knowledge points. Both `REMEDIATION` (reviews pending) and `RETEST_READY` (none pending) allow immediate retesting. A retest replaces the final component.
- A configuration change moves the totals of undecided courses; a `PASSED` course keeps its decision.
- A partial topic test completes the topic and opens the next one, including an essay-only test with no graded items.
  Passing and mid-course remediation wait until all its scores arrive. The first test's delayed grade updates its
  mid-course score; a retake never replaces that first score. Milestone tests likewise update their original assignment.
- A course with a counted first topic test or milestone awaiting an examiner defers its decision. Its final-test
  assignment is still consumed, and the learner may retake it. When the missing scores arrive, the same transaction
  decides the course using its latest final test and that test's wrong knowledge points. REMEDIATION may upgrade to
  PASSED when the latest course test reaches 70%; PASSED is never downgraded.

## `GET /api/learning/course-tests/{attemptId}/feedback`

A learner may read feedback on their own finished course test. The response includes `courseId`,
`topErrorCodes` in frequency order and `reviewId` for a related pending review, or null.
An unknown attempt or one whose result Learning has yet to receive returns 404.

## `GET /api/learning/courses/{courseId}/score`

Role `CUSTOMER`, own score only. There is no staff endpoint that accepts a learner ID.

```json
{
  "courseId": "…", "status": "REMEDIATION",
  "components": { "practice": 0.8, "practiceTest": null, "process": 0.8, "mid": 0.75, "finalTest": 0.6 },
  "weights": { "process": 0.2, "mid": 0.3, "finalTest": 0.5, "practiceShare": 1.0, "practiceTestShare": 0.0 },
  "total": 0.685, "passThreshold": 0.7, "midRemediationBelow": 0.6,
  "topErrorCodes": ["TFNG_NG_AS_FALSE"],
  "remediation": [{ "kind": "POST_COURSE", "topicId": null, "open": true, "createdAt": "…" }],
  "decidedAt": "…", "awaitingExaminer": false
}
```

`status`: `IN_PROGRESS`, `REMEDIATION`, `RETEST_READY`, `PASSED`. A component is `null` when the course does not have it.
`404 COURSE_NOT_FOUND`.

`awaitingExaminer` is true while a counted first topic test or milestone test in this course awaits grading.
Components and total remain calculable interim values; clients must not present them as final while the flag is true.
The practice-test milestone list also returns `awaitingExaminer`, and its `percent` is null while waiting.

## `GET` / `PUT /api/learning/admin/score-config?courseId=`

Role `CONTENT_AUTHOR`. Without `courseId` it is the default every course without its own configuration follows. `GET` adds
`inherited` (true when the course has none of its own). `PUT` replaces the whole configuration; values are fractions of 1:

```json
{ "processWeight": 0.2, "midWeight": 0.3, "finalWeight": 0.5, "practiceShare": 0.64, "practiceTestShare": 0.36,
  "passThreshold": 0.7, "midRemediationBelow": 0.6 }
```

The three weights must add up to 1, the two shares to 1, `passThreshold` in (0, 1]. Otherwise `400 INVALID_SCORE_CONFIG`; a
missing value is rejected by validation. The change is attributed to the verified admin.
