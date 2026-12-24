# Lesson learning API v1 — proposed contract

**Status: approved 2026-10-01.** This document describes the intended learner HTTP API; it does not claim it is deployed. Examples use actual lesson/question/package codes and text from [`seed-content.md`](../../plans/260930-2057-mvp-reading-writing-listening-roadmap/seed-content.md). The existing V4 UUIDs for DEMO_READING and KP1 are real; other UUIDs and timestamps illustrate relationships because the V9 seed leaves their assignment to the migration.

**Implementation status (2026-10-07):** Java Learning Service implements every route below, including course listing, placement-based course recommendations, course-final-test assignment and the `COURSE_GATE` consumer path. Learning Service consumes `AssessmentCompleted.v2` to apply assignments and pass topics/courses; Assessment auto-grades objective final tests.

**Later additions (2026-10-17):** optional reviews and the review basket, `GET /suggestions` and the `blocking` review field are below; mastery report and rules are in [learner-report-v1](learner-report-v1.md), prerequisite diagnosis in [diagnostics-v1](diagnostics-v1.md), course scoring in [course-score-v1](course-score-v1.md), essay revision in [essay-revision-v1](essay-revision-v1.md), Mentor review in [human-review-v1](human-review-v1.md), and the staff area in [learning-staff-area-v1](learning-staff-area-v1.md). Topic status gains `COMPLETED` (first topic test taken below 70%).

**Reading hints (2026-10-02):** lesson exercise questions and submission results add an always-present nullable `hint` field, with the policy below. Review set and quick-check questions carry the question's `hint` (2026-10-03); review results keep `hint: null`; final assessments are unchanged.

**Vocabulary blocks (2026-10-21):** `GET /lessons/{id}` exposes ordered vocabulary sense IDs; Library resolves their display metadata. Vocabulary is supplemental and does not gate lesson completion or write mastery evidence.

The MVP app displays course, topic and lesson status. The Java Learning Service owns learner placements, course/topic progress, mastery evidence, reviews and test assignments. The placement test is optional: every course is open with or without it, and a placement only recommends a course without changing topic state. Course topics progress independently per skill, in `sequenceOrder` within each `(courseId, skill)` group; topics without a course share one group. Lesson content uses the separate course-skill paywall below. Reviews still gate work by skill. A course-final-test assignment uses a package code once before rotating; since 2026-10-17 the course is passed by the weighted total score, not by the course test alone ([course-score-v1](course-score-v1.md)), and neither the course test nor a topic test below 70% blocks the next topic. Topic order, course id and skill are stored in `topic_progress`; topic and course pass timestamps are one-way. Tutor, practice notebook, learner memory, learning goals and LLM ordering are removed.

## Learner routes

### Course practice tests

`GET /api/learning/courses/{id}/practice-tests` requires CUSTOMER and uses the verified learner id. It refreshes the
active curriculum and returns an ordered array of `{packageId, packageVersionId, code, title, afterTopicSequence,
status, percent}`. An absent/inactive course returns `404 COURSE_NOT_FOUND`. A milestone is `LOCKED` until the topic
at that one-based position **within its course** is PASSED; it is then `AVAILABLE`. Once its assignment has consumed
a result, it is `DONE` with `percent` from 0 to 100. Before consumption `percent` is null. Passing topics in another
course never unlocks this milestone. This gate does not change topic/course progression or the course-score formula.

`POST /api/learning/courses/{id}/practice-tests/{packageId}/assignments` takes no body and returns
`{assignmentId, packageId, packageVersionId}`. It returns `403 PRACTICE_TEST_LOCKED` for a locked milestone and
`404 PRACTICE_TEST_NOT_FOUND` for a package outside this course's published milestones. Concurrent/repeated requests
return the same open assignment. The learner starts an Assessment attempt using the returned version; Content type
`PRACTICE_TEST` determines attempt type `OFFICIAL_PRACTICE`. Submitted essays enter the existing quota-controlled AI
grading queue, with the existing EXAMINER fallback.

An unconsumed assignment matches the learner, frozen package version, and a result completed at or after assignment.
As with topic-test consumption, the first matching completed result applied by the consumer freezes its percentage;
replays, regrades and later attempts cannot change it. Regrading an already-applied free attempt cannot consume a
later assignment. After DONE the assignment route permits retakes using the currently published version without
creating another scored assignment. Evidence and question events still follow normal result-version idempotency.

Free `OFFICIAL_PRACTICE` results without a matching assignment (the practice library: Listening, Reading, Writing and Speaking
tests) log their question events only. They write no mastery evidence, change no mastery profile, make no review, and give no
course marks or topic progression. A regrade of such an attempt removes any evidence an earlier rule had written for it. The
attempt that counts for a course milestone keeps writing evidence, and so does its regrade. `OFFICIAL_PRACTICE` never invokes the
blocking-review generator. Reviews that were already pending from other sources are unaffected.

All routes in this section have prefix `/api/learning`, require the learner bearer token through Gateway, and are scoped to the verified user id. Response JSON uses camelCase. Content reads forward the bearer and `X-Correlation-Id`; a Content `404` becomes `404 NOT_FOUND`, and other dependency failures remain `502`/`503`. Lists are ordered by the Content `sortOrder` and stable ids. Learners cannot call Content's internal API or list packages/questions through public `/api/content` routes.

### `GET /topics`

Refreshes the shared `knowledge_point_catalog` and the user's topic order from one Content `topic-sequence` read. Returns `[{topicId, code, name, description, sequenceOrder, status, completedLessonCount, accessLevel, skill, hasTopicTest, course}]`, where `course` is `{courseId, code, name, bandLevel, coverImageUrl, description}`. The descriptions and `coverImageUrl` are nullable and remain null when returned by an older Content service or unset in Content. `accessLevel` remains for compatibility and is `FREE` for course topics; Premium access is applied at the lesson gate, not as a topic-level lock. Topics are ordered by course band, topic `sortOrder`, then `topicId`. Within each `(courseId, skill)` group, a topic is `PASSED` when `passed_at` exists; otherwise the first unpassed topic is `IN_PROGRESS` and later topics are `LOCKED`. Topics whose course is not yet known share one separate null-course group. Removed topics have no sequence order and are omitted.

```json
[
  {"topicId":"10000000-0000-4000-8000-000000000001","code":"DEMO_READING","name":"Demo IELTS Reading","sequenceOrder":1,"status":"IN_PROGRESS","completedLessonCount":0,"accessLevel":"FREE","skill":"READING","hasTopicTest":true,"course":{"courseId":"30000000-0000-4000-8000-000000000001","code":"IELTS_5_5","name":"IELTS 5.5","bandLevel":5.5}},
  {"topicId":"20000000-0000-4000-8000-000000000002","code":"TFNG_SKILLS","name":"True / False / Not Given","sequenceOrder":2,"status":"LOCKED","completedLessonCount":0,"accessLevel":"FREE","skill":"READING","hasTopicTest":true,"course":{"courseId":"30000000-0000-4000-8000-000000000001","code":"IELTS_5_5","name":"IELTS 5.5","bandLevel":5.5}},
  {"topicId":"24000000-0000-4000-8000-010000000001","code":"PREMIUM_MATCHING_INFO","name":"Matching Information","sequenceOrder":4,"status":"LOCKED","completedLessonCount":0,"accessLevel":"PREMIUM","skill":"READING","hasTopicTest":true,"course":{"courseId":"30000000-0000-4000-8000-000000000001","code":"IELTS_5_5","name":"IELTS 5.5","bandLevel":5.5}}
]
```

### `GET /courses`

Available only to role `CUSTOMER`. Returns courses ordered by `bandLevel` as `[{courseId, code, name, bandLevel, coverImageUrl, description, topicCount, passedTopicCount, completedLessons, totalLessons, lastStudiedAt, recommended, testStatus, skillPrices, comboUnlockPoints, unlockedSkills, comboUnlocked, comboPayablePoints, availableSkills, premium, free}]`. `coverImageUrl` and `description` are nullable. `free` (added 2026-11-03) is true for a course open to everyone: none of its lessons or knowledge points sits behind the course paywall, so no purchase or Premium is needed, a lesson of it is never a `freePreview`, and the course has no `skillPrices` or `comboUnlockPoints`. `skillPrices` maps purchasable `LISTENING`, `READING`, `WRITING` and `SPEAKING` skills to positive Points prices; absent keys are not for sale. `comboUnlockPoints` is the configured full combo price, while `comboPayablePoints` is the server-calculated remaining price after active skill purchases. `unlockedSkills` and `comboUnlocked` report durable ownership; `availableSkills` excludes skills not offered by Content. `premium` reports whether the learner currently has Premium. A recommendation uses the learner's latest non-null `overall_band` from a `PLACEMENT` result: the lowest course band at or above it, or the highest course if no band is high enough. Without a placement, no course is recommended. Placement never changes topic status. `testStatus` is `NONE` when the course has no published final test, `LOCKED` while a course topic remains unpassed, `AVAILABLE` once all topics pass, and `PASSED` after the course test reaches 70%.

### `POST /courses/{id}/unlocks`

Requires role `CUSTOMER`, body `{"target":"LISTENING"}` (or `READING`, `WRITING`, `SPEAKING`, `COMBO`) and a UUID `Idempotency-Key` header. Returns `{courseId, target, pointCost, status, ledgerEntryId}`. The Learning Service stores a pending intent before asking Access to debit Points; retries with the same key replay/reconcile that purchase without a second debit. An insufficient balance cancels the pending intent. `409 ALREADY_UNLOCKED`, `409 NOT_FOR_SALE`, and `409 SKILL_NOT_AVAILABLE` describe refused purchases. `402 INSUFFICIENT_POINTS` means the balance cannot cover the purchase; `503 ACCESS_UNAVAILABLE` means Access could not confirm the debit, so the pending intent is reconciled on retry. Combo payable price is computed from actual active skill purchase costs and cannot be overridden by the client.

### Lesson paywall

Lesson summaries include `paywall` and `freePreview`; `LOCKED` remains the progress status (previous lessons/reviews), so a paywall lock is represented separately. Access is granted in this order: the first three published lessons of each course skill, active skill/combo unlock, grandfathered progress that predates V39, then active Premium. A failed Premium lookup returns `503` only when none of those earlier rules grants access. `GET /lessons/{id}`, resources, practice-set listing, lesson submissions/completion, and free practice use this gate. Free practice refuses a paywalled knowledge point with `403 PAYWALL` before creating an attempt or charging hearts; knowledge tree points carry `locked` and disable free practice while gated. Topics without a course are not paywalled.

### Placement assignment and retakes

The placement assignment, attempt and retake contract is maintained in
[placement-retake-v1](placement-retake-v1.md). The learner options route is
`GET /api/learning/placement-test/options`; assignment and release use
`POST /api/learning/placement-test/assignments` and
`POST /api/learning/placement-test/assignments/{id}/release`. No learning route requires a placement. A completed
Assessment result stores the latest diagnostic placement band and updates the optional course recommendation.

### `POST /courses/{id}/test-assignments`

Available only to role `CUSTOMER`; request body is empty. Requires all topics in the course to be `PASSED`, else `403 COURSE_TEST_LOCKED`. A course without a published final test returns `409 NO_COURSE_TEST`; an already passed course returns `409 COURSE_ALREADY_PASSED`; a course id not in the active sequence returns `404 COURSE_NOT_FOUND`. A pending assignment is returned unchanged; otherwise Learning assigns the least recently used published package. No package available returns `409 TEST_UNAVAILABLE`. Response: `{assignmentId, packageId, packageVersionId}`. Start an Assessment attempt with the returned package version; Assessment emits `COURSE_GATE`, and a result at or above 70% passes the course without changing topic states.

### `GET /mastery`

Returns `[{knowledgePointId, topicId, skill, mastery, evidenceCount}]` for KPs in `knowledge_point_catalog`, using only the verified user's `kp_evidence`. `mastery` is a number from 0 to 1; `evidenceCount` counts the user's stored evidence for that KP. No learning goal or aggregate learning state is required.

Example after Lan completes L1:

```json
[{"knowledgePointId":"20000000-0000-4000-8000-020000000003","topicId":"10000000-0000-4000-8000-000000000001","skill":"READING","mastery":0.729,"evidenceCount":4}]
```

### `GET /topics/{id}/lessons`

Returns `{topicId, skill, hasTopicTest, lessons, testStatus}` for any topic. A `LOCKED` topic still lists its lessons so the course can be read ahead: every lesson is `LOCKED` with `practiceStatus: LOCKED` and no `blockingReviewId`, `paywall` and `freePreview` are computed as for any learner, and `testStatus` is `LOCKED` (`NONE` when the topic has no test). Opening, submitting or completing a lesson of a locked topic still returns `403 TOPIC_LOCKED`. Lesson statuses are `LOCKED`, `AVAILABLE`, or `COMPLETED`. A lesson that is not completed is `AVAILABLE` only when every earlier lesson of the topic is `COMPLETED` and its Practice is `PASSED`; otherwise it is `LOCKED`. Each lesson also has `practiceStatus` (`LOCKED`, `REQUIRED`, `PASSED`) and nullable `practicePassReason` (`FIRST_SUBMISSION`, `REVIEW_FINISHED`, `ALL_SETS_ATTEMPTED`, `NO_PRACTICE`, `ATTEMPT_NOT_BLOCKED`). `testStatus` is `LOCKED`, `AVAILABLE`, `PASSED`, or `NONE` when `hasTopicTest=false`. A test is available only after all topic lessons are completed, all their practice statuses are `PASSED`, and no review of the same skill (or unassigned skill) is pending. Completing every published lesson passes a topic without a test.

```json
{
  "topicId":"10000000-0000-4000-8000-000000000001","skill":"READING","hasTopicTest":true,"testStatus":"LOCKED",
  "lessons":[
    {"lessonId":"20000000-0000-4000-8000-000000000101","code":"L1","title":"Câu chủ đề nằm ở đâu","sortOrder":1,"status":"AVAILABLE","practiceStatus":"LOCKED","practicePassReason":null},
    {"lessonId":"20000000-0000-4000-8000-000000000102","code":"L2","title":"Ý chính của cả bài","sortOrder":2,"status":"LOCKED","practiceStatus":"LOCKED","practicePassReason":null},
    {"lessonId":"20000000-0000-4000-8000-000000000103","code":"L3","title":"Ý chính hay chi tiết?","sortOrder":3,"status":"LOCKED","practiceStatus":"LOCKED","practicePassReason":null},
    {"lessonId":"20000000-0000-4000-8000-000000000104","code":"L4","title":"Dạng Matching Headings","sortOrder":4,"status":"LOCKED","practiceStatus":"LOCKED","practicePassReason":null}
  ]
}
```

### `GET /lessons/{id}`

Lesson metadata adds `skill` from Content. A pending review blocks only lessons of the same skill; a legacy review with `skill: null` blocks every skill. The existing gate error precedence and HTTP 403 remain unchanged.

This GET, submissions, and completion share the lesson gate. For reading, a completed lesson or the lesson owning a pending review stays readable for revision; submissions and completion still enforce blocking reviews. Error precedence: blocking pending review (`REVIEW_REQUIRED`), topic not current (`TOPIC_LOCKED`), earlier lesson incomplete (`LESSON_LOCKED`), then an earlier lesson whose Practice is not passed (`PRACTICE_REQUIRED`, `403`, with `lessonIds` in lesson order). A blocking pending review blocks a lesson when it has the lesson's skill or no skill, **or** when it belongs to an earlier lesson of the same topic, whatever its skill; `reviews` lists them so the client can lead the learner into the review. `PRACTICE_REQUIRED` is only returned when no blocking review is pending. The first lesson of a topic has no earlier lesson and needs no Practice. Returns metadata and ordered `blocks`. A question object has **only** `questionVersionId`, `sortOrder`, `stem`, `options`, `hint`; an asset can provide passage text alongside it. Exercise blocks carry `blockKind`: `EXERCISE` for auto-graded questions, `ESSAY` for a Writing essay block shaped as in [`lesson-writing-v1`](lesson-writing-v1.md) (an essay block never counts toward lesson completion, and exercise submissions to it return `409 ESSAY_BLOCK`). An `ASSET` block gives `{id, assetType, textContent?, mediaUrl?, durationSeconds?, transcript?}`: a `PASSAGE` has `textContent`; media has `mediaUrl` (never the stored reference); an `AUDIO` asset gains `transcript` only once the lesson is completed, and before that the key is absent because the transcript gives the answers away. Do not pass through Content's `answerSpec`, `explanation`, KP mappings, or solution fields. `options=null` means a fill response; a non-null array means choose an `optionKey`, including the three TFNG keys. A passed exercise block gains a separate `solutions` array of `{questionVersionId, correctAnswer, explanation}`; an unpassed block omits the `solutions` key entirely.

`hint` is always present, including when `null`, so the key does not disclose which questions have author-written hints. Learning Service reveals Content's hint only for a gradable `FILL`, or a gradable `CHOICE` with at least three options (including TFNG). Empty/absent CHOICE options are treated as the fixed three-choice TFNG fallback; one or two options and unsupported/ungradable specs are ineligible. Legacy gradable specs without `type` follow the grader's CHOICE default. A question must have been answered incorrectly in **any** saved submission for the same verified user, lesson and block, and the block must not have passed. Once opened, its hint remains even after a later correct answer while the block still fails. Before the first wrong answer, without a Content hint, or after the block has passed, `hint=null`. The runtime rule does not filter by skill; current Content seed supplies Reading hints and leaves Listening hints null. Essay prompts do not use this field.

A `VOCABULARY` block contains `blockId`, `blockType`, `sortOrder`, and the ordered `vocabularySenseIds`. It has no completion state: `passed` is null and omitted by the response DTO's null-field policy. In the L1 seed, the block is first (`sortOrder: 0`) and carries these eight sense IDs:

```json
{
  "blockId":"7c000000-0000-4000-8000-000000000001",
  "blockType":"VOCABULARY",
  "sortOrder":0,
  "vocabularySenseIds":[
    "7a000000-0000-4000-8000-000000000001",
    "7a000000-0000-4000-8000-000000000002",
    "7a000000-0000-4000-8000-000000000003",
    "7a000000-0000-4000-8000-000000000004",
    "7a000000-0000-4000-8000-000000000005",
    "7a000000-0000-4000-8000-000000000006",
    "7a000000-0000-4000-8000-000000000007",
    "7a000000-0000-4000-8000-000000000008"
  ]
}
```

Resolve metadata with Library `GET /api/content/vocabulary/senses?ids=<comma-separated-UUIDs>`. The `ids` parameter must contain 1–100 valid UUIDs; an empty value, malformed UUID, or more than 100 IDs returns `400`. The response is an array in requested-ID order; missing or inactive senses are omitted. Each response object has exactly `senseId`, `vocabularyItemId`, `lemma`, `ipa`, `pronunciationAudioReference`, `partOfSpeech`, `englishDefinition`, `vietnameseMeaning`, `exampleSentence`, and `imageUrl`. `pronunciationAudioReference` is the preferred audio in US → UK → legacy-column order, returned as a complete HTTPS URL or null.

For flashcards, each sense ID can identify a `VOCABULARY_SENSE` card by `vocabularySenseId` through the existing flashcard module. Card creation, deck UX, and any vocabulary completion policy remain deferred; this adds no review endpoint. Vocabulary SRS does not write `kp_evidence`; `VOCABULARY` mastery continues to come from scored exercises.

The following is the L1-B5 portion of L1. The full response also contains L1's text, roof passage, and L1-B2 exercise; it contains all Q1, Q11, Q12 in L1-B5.

```json
{
  "lessonId":"20000000-0000-4000-8000-000000000101","topicId":"10000000-0000-4000-8000-000000000001","code":"L1","title":"Câu chủ đề nằm ở đâu","sortOrder":1,"status":"AVAILABLE","skill":"READING",
  "blocks":[
    {"blockId":"20000000-0000-4000-8000-000000000205","blockType":"EXERCISE","sortOrder":5,"passed":false,"questions":[
      {"questionVersionId":"20000000-0000-4000-8000-000000000001","sortOrder":1,"stem":"Which sentence is the topic sentence of paragraph C?","options":[{"optionKey":"A","content":"Green roofs also manage rainwater.","sortOrder":1},{"optionKey":"B","content":"The soil soaks up much of a heavy shower and releases it slowly…","sortOrder":2},{"optionKey":"C","content":"In Copenhagen, new flat roofs must now be planted for this reason.","sortOrder":3}],"hint":null},
      {"questionVersionId":"20000000-0000-4000-8000-000000000011","sortOrder":2,"stem":"Which sentence tells you what paragraph D is about?","options":[{"optionKey":"A","content":"Not everyone is convinced.","sortOrder":1},{"optionKey":"B","content":"Critics point out that green roofs are expensive to install and need regular care…","sortOrder":2},{"optionKey":"C","content":"…many older buildings are not strong enough to carry the extra weight.","sortOrder":3}],"hint":null},
      {"questionVersionId":"20000000-0000-4000-8000-000000000012","sortOrder":3,"stem":"Complete with ONE WORD from paragraph D: people who doubt green roofs are called ______.","options":null,"hint":null}
    ]}
  ]
}
```

### `POST /lessons/{id}/exercises/{blockId}/submissions`

Request: `{requestId, answers:[{questionVersionId, answer, durationMs?}]}`. `requestId` is a UUID; one answer for **every** question in the block is required (`422` if missing/duplicate/foreign). Reuse of a request id for the same user, lesson, and block returns the saved response; reuse in a different scope is `409 REQUEST_CONFLICT`. Reattempts submit the whole same block with a new request id. The pass threshold is at least 70% of possible score; for L1-B5's three one-point questions, 2/3 fails and 3/3 passes. Only the **first submission** for a user and block contributes mastery evidence, whether it passed or failed. Later attempts can complete the block but never add evidence. If the block completes the lesson, mark the lesson complete in the same PostgreSQL transaction, serialized by a transaction-scoped advisory lock for the user. Lesson completion does not create a review.

Every result carries `hint` and, passed or not, `correctAnswer` and `explanation` (2026-12-13; SRS UC Answer Lesson Exercises step 5): `{questionVersionId, correct, correctAnswer, explanation, hint}`. On failure, `hint` applies the GET policy to the union of previously wrong questions and this submission's wrong answers, including previously wrong questions now answered correctly; on passing it is null. A response saved before 2026-12-13 for a failed block replays in its old `{questionVersionId, correct, hint}` shape. A block that passed earlier keeps hints null even if a later attempt fails. Replaying a `requestId` returns its original saved response, including hints, even after passing or Content edits. Hint history uses one extra query per GET or new submission; replay needs no Content read or hint query. Mastery evidence and the formula do not change, and no `hints_used` is recorded.

```json
{"requestId":"20000000-0000-4000-8000-000000000801","answers":[{"questionVersionId":"20000000-0000-4000-8000-000000000001","answer":"A"},{"questionVersionId":"20000000-0000-4000-8000-000000000011","answer":"B"},{"questionVersionId":"20000000-0000-4000-8000-000000000012","answer":"critics"}]}
```

The first response, 2/3, is:

```json
{"blockPassed":false,"lessonCompleted":false,"results":[{"questionVersionId":"20000000-0000-4000-8000-000000000001","correct":true,"hint":null},{"questionVersionId":"20000000-0000-4000-8000-000000000011","correct":false,"hint":"Câu báo trước nội dung cả đoạn D thường ngắn và khái quát. Câu nêu một lý do cụ thể chỉ là chi tiết."},{"questionVersionId":"20000000-0000-4000-8000-000000000012","correct":true,"hint":null}]}
```

A new request with Q11=`A` passes 3/3; each result then adds the solution. Q12's `correctAnswer` is `critics` (the first accepted answer):

```json
{"blockPassed":true,"lessonCompleted":true,"results":[{"questionVersionId":"20000000-0000-4000-8000-000000000001","correct":true,"hint":null,"correctAnswer":"A","explanation":"\"Green roofs also manage rainwater\" nêu chủ đề. Câu B giải thích cách làm, câu C là ví dụ."},{"questionVersionId":"20000000-0000-4000-8000-000000000011","correct":true,"hint":null,"correctAnswer":"A","explanation":"\"Not everyone is convinced\" báo trước cả đoạn nói về ý kiến phản đối. Câu B chỉ là một lý do cụ thể."},{"questionVersionId":"20000000-0000-4000-8000-000000000012","correct":true,"hint":null,"correctAnswer":"critics","explanation":"Đoạn D: \"Critics point out that…\". Không phân biệt hoa thường."}]}
```

### `POST /lessons/{id}/complete`

Only a lesson with **no** `EXERCISE` block can be completed this way; a lesson with exercises returns `409`. The same lesson gate applies. Empty request body. Idempotent completion returns `{lessonId, status:"COMPLETED"}`. Every V9 seed lesson has an exercise, so there is no valid seed success example. Calling this route for L1 returns an error:

```json
{"detail":"L1 contains exercise blocks","code":"LESSON_HAS_EXERCISES"}
```

### Lesson practice

`GET /lessons/{id}/practice-sets` returns `{lessonId, skill, lessonCompleted, practiceStatus, practicePassReason, items}`. Each item has `{packageId, code, title, questionCount, accessLevel, status, bestPercent, lastAttemptId, revealed}`. `accessLevel` is `FREE` or `PREMIUM`; Learning does not check entitlement. Item `status` is `LOCKED` before lesson completion or during a pending review of that skill, otherwise `AVAILABLE`, `IN_PROGRESS`, `PASSED`, or `ATTEMPTED`. `revealed` means the learner has submitted either a practice attempt or a review set for that package. The catalog remains readable while locked.

`POST /lessons/{id}/practice-attempts` takes `{packageId}` and returns HTTP 201 with `{attemptId, packageId, packageVersionId, passage?, audio?, questions}`. Starting the same package while an attempt is open returns that attempt and keeps its pinned package version. The package must belong to the lesson. `GET /practice-attempts/{id}` returns the owned attempt's question view, or its saved submission response after submission; another learner's attempt returns 404. Questions expose only `questionVersionId`, `sortOrder`, `stem`, `options`, and `hint`; audio exposes `mediaUrl` and `durationSeconds`. Neither route exposes `answerSpec`, `explanation`, solutions, or transcript before submission.

A Practice set may hold items answered by speaking. The attempt view then lists them in the section as `recorded[]`:
`{questionVersionId, sortOrder, stem, durationSeconds, passBand, latestSubmission:{id, status, overallBand?, passed?}}`, the band
and verdict appearing only once the newest recorded answer of this attempt is `GRADED`. `POST /practice-attempts/{id}/speaking-submissions`
opens that answer (see [speaking-practice-grading-v1](speaking-practice-grading-v1.md)); submitting the attempt answers
`409 SPEAKING_NOT_GRADED` until it is graded, and recorded items are not part of `answers[]`.

`GET /practice-attempts/{id}/review` reopens a submitted attempt read-only and returns `{attempt, result}`: `attempt` is the question and essay view of the package version the attempt was pinned to (essays carry the learner's newest submission, graded or not), and `result` is the saved submission response. It exposes nothing the submission did not already show. Each entry of `result.results` carries `submittedAnswer`, the learner's own answer (trimmed, at most 500 characters), so the set can be shown as it was filled in; it is kept in the stored response of Practice and free practice submissions and is absent for a question left unanswered and for an attempt submitted before it was kept, where the client knows a right answer was the right option and has no choice to show for a wrong one. An attempt that is still open returns `409 ATTEMPT_NOT_SUBMITTED`; another learner's attempt returns 404. Starting the same set again ("Làm lại") is unchanged and creates a new attempt.

`POST /practice-attempts/{id}/submissions` takes `{requestId, answers:[{questionVersionId, answer}]}` with exactly one answer per question. It returns `{attemptId, correct, total, percent, passed, countedAsEvidence, results, transcript?, reviewsCreated}`; each result contains `questionVersionId`, `correct`, `correctAnswer`, `explanation`, and `hint:null`. A Listening transcript appears after submission. A repeated `requestId` returns the saved result; another request for a submitted attempt returns `409 ATTEMPT_ALREADY_SUBMITTED`. Passing is at least 70%. Only the first submission of an unrevealed package writes `practice_set` evidence and can give `FIRST_SUBMISSION`; subsequent practice of that package, including after a submitted review set, is graded and revealed but writes no evidence or review. `reviewsCreated` is a list of `{reviewId, knowledgePointId, stage, blocking}`. A knowledge point is weak in a counted submission below 70% when it has at least 2 wrong answers in that set and its own share is under 70%. A weak point with no pending review and an unrevealed eligible set gets a suggested `PRACTICE` review, listed with `blocking: false`; the next lesson stays open. A point that is weak again in another counted set while its suggestion (or an `ERROR_PATTERN` review) is still pending has that review promoted to blocking, listed with `blocking: true`. A point with any other pending optional review (for example one picked from the basket) gets no new review. Lesson completion itself creates no review.

Practice clearance is one-way: after the lesson completes, it passes with the first applicable reason in this order: no practice packages (`NO_PRACTICE`); a practice submission of the skill at 70% or above, the counted first one or a later retry (`FIRST_SUBMISSION`); or at least one practice-triggered review of the skill (or of the lesson, for sets without skills) with none still pending, where completed and skipped reviews both count as finished (`REVIEW_FINISHED`). A submission below 70% never clears the Practice, even when every published set has been tried (SRS DR-21, 2026-12-13): the learner retries a set or finishes the review it raised. `ALL_SETS_ATTEMPTED` is no longer derived and `ATTEMPT_NOT_BLOCKED` was removed; passes stored with `ALL_SETS_ATTEMPTED` before stay passed. The first passing reason is stored and later content changes do not revoke it. Reads calculate status without writing a pass row. A blocking pending same-skill review (or legacy null-skill review) blocks practice; `REVIEW_REQUIRED` remains HTTP 403. An incomplete lesson gives `409 PRACTICE_LOCKED` on start.

### `GET /reviews`

Lists the verified learner's reviews oldest first, without a Content request. Query parameters: `status` defaults to `PENDING`; `skill` optionally selects that skill and legacy null-skill reviews; `limit` defaults to 20, accepts 1–100, and returns HTTP 400 above 100. Each item is `{reviewId, knowledgePointId, lessonId, skill, stage, createdAt, blocking}`; `stage` is `PRACTICE` or `THEORY`, and `blocking` is `false` for an optional review (a UI label "Bắt buộc" / "Tự chọn"). Review skill is filled from the teaching lesson's topic on curriculum refresh when possible.

### `GET /review-basket`

Role `CUSTOMER`. The review basket groups what the learner can review. Nothing in `consolidate`, `due` or `weak` is mandatory,
none of it blocks a lesson, Practice or topic test, and none of it counts toward the Process Score; a result only
updates the mastery profile. `tier` and `mastery` of a `required` item are `null` when the learner has no mastery profile of
the point yet.

```json
{
  "required":    [{"reviewId":"…","knowledgePointId":"…","code":"…","name":"…","lessonId":"…","skill":"READING",
                   "tier":"PRIORITY","mastery":0.25}],
  "consolidate": [{"knowledgePointId":"…","code":"…","name":"…","skill":"READING","tier":"CONSOLIDATE","mastery":0.65,
                   "dueAt":"…","reason":"CONSOLIDATE","hasUnrevealedSet":true,"reviewId":null}],
  "due":         [{"knowledgePointId":"…","code":"…","name":"…","skill":"READING","tier":"MAINTAIN","mastery":0.85,
                   "dueAt":"…","reason":"DUE","hasUnrevealedSet":true,"reviewId":null}],
  "weak":        [{"knowledgePointId":"…","code":"DEMO_WRITING_CRITERION_LR","name":"Lexical Resource",
                   "skill":"WRITING","tier":"PRIORITY","mastery":0.0,"dueAt":null,
                   "reason":"WRITING_CRITERION","hasUnrevealedSet":true,"reviewId":"…"}]
}
```

- `required`: the blocking reviews that are `PENDING`.
- `consolidate`: points at the consolidate tier (mastery 60–79%). `due`: points at the maintain tier whose `dueAt`
  (`next_review_at`) has passed. A point with a blocking review is only listed under `required`.
- A `PRIORITY` point with no open review is also listed in `weak`, reason `PRIORITY`, only when a completed lesson
  teaches it and the number of unseen sets exceeds `learning.free-practice.reserve`. Starting it creates an optional
  review and preserves the reserved sets for required reviews.
- A point is `DECAYED` only when MP-1.0 decay changes a previously `CONSOLIDATE` or `MAINTAIN` profile to
  `INSUFFICIENT`. It appears in `due`, reason `DECAYED`; at most the ten oldest evidence dates are included. This
  marker is recorded after deployment and is not backfilled.
- `hasUnrevealedSet` is true when Content still has a set the learner has not seen, or the point already has an optional
  review in progress (`reviewId`).
- `weak` is an additive array of points with an optional `PENDING` review that appear in none of the other groups,
  sorted by mastery ascending, then KP code. It includes weak Writing criterion points even when their tier is
  `PRIORITY` or they have no review date. `reason` is the review's trigger kind; Writing criterion reviews use
  `WRITING_CRITERION`; Speaking criterion reviews use `SPEAKING_CRITERION`. A review made optional after four failed
  blocking sets uses `UNBLOCKED`. Existing groups keep their shapes and rules.

A counted recorded answer of a lesson Practice can do the same for the Speaking criteria (FC, LR, GRA, PR) below the item's
pass band: `skill = SPEAKING`, `trigger_kind = SPEAKING_CRITERION`, at most two per submission, weakest first. These reviews
never become blocking: an AI grade only suggests, so a weak criterion found again leaves the review optional (see
[speaking-practice-grading-v1](speaking-practice-grading-v1.md)).

A counted lesson Practice essay can create an optional review for a mapped rubric criterion whose band is strictly
below the prompt's pass band. These reviews have `blocking = false`, `skill = WRITING`, and
`trigger_kind = WRITING_CRITERION`; the submission response's `reviewsCreated` does not list criterion reviews. Optional criterion reviews appear in `GET /reviews` (the lesson Practice tab can filter by skill) and the
basket. They never affect lesson gates, Practice clearance or topic test gates. Only `PRACTICE` reviews affect
`PracticeClearance`. They use the normal review endpoints; a set may be a `PS-WCR-*` package that belongs to no lesson.
The associated lesson is a preference when selecting a set, not an eligibility requirement. Passing a set marks the
review `DONE`, writes `review_set` evidence and updates mastery. Optional reviews end `SKIPPED` on a failed set. Exception: a suggested review from Practice (optional, trigger `PRACTICE`) can start at the theory stage, and a failed set turns it blocking and sends it to the theory stage instead of `SKIPPED`.
Creation limits and excluded Writing sources are described in [lesson-writing-v1](lesson-writing-v1.md).

#### Writing criterion reviews are short writing, not multiple choice

A `WRITING_CRITERION` review (`trigger_kind`) is practised by writing, one new short writing prompt at a time. Its set is a
published, free-standing `PRACTICE_SET` package of exactly one `ESSAY` question whose answer spec has `task: "SHORT"` and a
question id (packages `PS-WR-*`); a package of several questions or of another essay task is never given. A review of a
Writing point therefore needs such a package for the point, not three questions: availability and set search for Writing
reviews send `minQuestions = 1` and `shortWritingOnly = true` (see
[learning-content-internal-v1](learning-content-internal-v1.md#post-practice-setssearch)).

- **Reminder first.** The first `GET /reviews/{reviewId}` of a fresh Writing review (blocking or optional) returns `stage: THEORY`
  (`theoryReason: WRONG_IN_LESSON`) when there is anything to remind the learner of: the lesson's theory for the point
  or the learner's own failed sentence. A review with neither goes straight to the prompt. The response then has no `set`, an
  empty `quickCheck` and `writing: {failedSentence: {excerpt, reason?, fix?}}`. The sentence is an exact quote of the learner's
  graded essay (the essay that raised the review, or after a failed prompt the essay that failed it) taken from a FAIL
  checklist item, a FAIL knowledge point judgment, or an error marked against the point; a grade that only has bands quotes
  nothing, and `failedSentence` is then omitted. When that essay was a short answer judged by a checklist the reminder also
  has `writing.failedEssay: {submissionId, prompt, checklist: [{code, criterion}]}`; the client reads the essay and its
  grade from `GET /writing-submissions/{submissionId}`. `POST /reviews/{reviewId}/theory-check` with `answers: []` (the quick check
  is optional) moves the review to `PRACTICE`.
- **Prompt.** At `PRACTICE` the response has `set: {reviewSetId, packageId, packageVersionId, questions: []}` and
  `writing: {attempt}`, where `attempt` is the practice attempt view of the one-question package (the same shape as
  `GET /practice-attempts/{id}`, with the essay's `format`, `maxWords` and checklist). The `sampleAnswer` is withheld
  from both responses until the essay is graded. The attempt is a free practice attempt that belongs to the review; repeated GETs return the same
  set and attempt. `maxFailedSets` is `2` while the review blocks and `null` otherwise.
- **Writing.** The learner writes through `POST /practice-attempts/{attemptId}/essays/{questionVersionId}/submissions`
  (AI grading only; the examiner route refuses it). A free attempt accepts essays only while it is the open set of a
  `WRITING_CRITERION` review, and files the essay under the review's lesson.
- **Deciding.** `POST /reviews/{reviewId}/submissions` with `{reviewSetId, requestId, answers: []}` decides the review from
  the **first graded essay** of the attempt for the prompt; later revisions are practice only and never change the outcome.
  A non-empty `answers` returns `422 INVALID_ANSWERS`; no graded essay yet returns `409 ESSAY_NOT_GRADED`; `THEORY_REQUIRED`,
  `REVIEW_SET_CLOSED` and `REQUEST_CONFLICT` are as for other reviews. A pass makes the review `DONE`. A failed prompt sends the
  review back to the reminder (`THEORY`, `SECOND_FAIL`) which then shows the sentence that failed this prompt. The second
  failed prompt makes a blocking review optional (`blocking: false`, stays `PENDING`, `REPEATED_FAIL`); an optional review that
  fails two prompts becomes `SKIPPED`. The response has `results: []`, `setPassed`, `reviewStatus`, `stage`, `failedSets` and
  `blocking`.
- **Evidence.** The first graded essay counts once per prompt (the counting rule of
  [lesson-writing-v1](lesson-writing-v1.md)): practice evidence (`practice_set` source) for the points the grade judged, and a
  `REVIEW_SET` question event. A prompt another essay already counted decides the review but writes no evidence. Review essays
  cost points like any practice essay and give no XP.
- **No prompt left.** When no unseen short prompt remains, a blocking review becomes optional and an optional one `SKIPPED`;
  the learner is never stuck.
- A criterion found weak by another counted essay (AI or examiner) while an optional review of it from a different essay waits
  makes that review blocking. Multiple-choice mistakes on a Writing point create no ordinary review; `ERROR_PATTERN` reviews
  of error traps are unchanged.
- A review a learner starts from the review basket for a Writing point that has no review yet still uses multiple-choice
  sets; only reviews raised by an essay (`WRITING_CRITERION`) are written.
- **Objective Writing evidence depends on its source (2026-12-10).** Correct and incorrect multiple-choice and fill-in
  answers on a `WRITING` point write `kp_evidence` and update mastery in free practice, Practice, review sets (including
  the basket), diagnostic probes and assessment results that already qualify for mastery. Placement and free
  `OFFICIAL_PRACTICE` results without a course milestone keep their existing exclusions. Only objective answers in
  **lesson exercise blocks** (`lesson_exercise`) still write no evidence for parent Writing points; they remain graded
  and logged. An error-trap child point is exempt, so its evidence and `ERROR_PATTERN` reviews work as before.
  Wrong objective Writing answers do not create ordinary reviews. Diagnostic opening and traversal are unchanged.
  Essays, first-successful-prompt counting and short Writing criterion reviews keep their existing rules
  ([lesson-writing-v1](lesson-writing-v1.md)). No old evidence is backfilled and no bulk rebuild is triggered.
  Under MP-1.0 the configured weights are 1.0 for assessment/review/probe and 0.6 for practice; the cap of three practice
  answers in a window of eight does not apply to assessment, review or probe evidence. Writing `estimatedBand` may rise
  from objective evidence; no separate Writing cap is added.

### `GET /review-basket/summary`

Role `CUSTOMER`. The counts of the basket without its items, for a badge that is read on every page.

```json
{"required":2,"due":5}
```

- `required`: the learner's `PENDING` blocking reviews, the size of `required` in `GET /review-basket`.
- `due`: maintained points whose `dueAt` (`next_review_at`) has come plus up to ten `DECAYED` points, when no blocking
  review holds. It equals the size of `due` in `GET /review-basket`. Error-trap child points are not counted, as in the
  basket.
- `consolidate` and `weak` are not counted: they stay for as long as the learner is unsure and would keep the number high.
- It reads only the learner's own mastery profiles and reviews in Learning's database and never asks Content, so it has
  no `hasUnrevealedSet`: a counted due point may have no unseen set left, which `GET /review-basket` shows.

### `POST /review-basket/{knowledgePointId}/start`

Role `CUSTOMER`. Starts an optional review of the point and returns it like `GET /reviews/{reviewId}`, with the first set.

- The point already has a `PENDING` review (blocking or optional): that review is returned and nothing is created.
  This includes a `WRITING_CRITERION` or `SPEAKING_CRITERION` review at `PRIORITY`; it does not require a lesson teaching that criterion.
- Otherwise the point must be at the consolidate tier, at the maintain tier and due, or be an eligible `PRIORITY` or
  `DECAYED` point; any other point answers `409 NOT_IN_REVIEW_BASKET`. A point no completed lesson teaches answers
  `409 NO_LESSON_FOR_KNOWLEDGE_POINT`. A new `PRIORITY` or `DECAYED` review requires more unseen sets than
  `learning.free-practice.reserve`; otherwise `409 NO_UNREVEALED_SET` is returned, preserving those sets for required
  reviews. Without Premium, packages with a `requiredFeatureKey` are skipped; if no eligible package remains, the same
  `409` is returned.
- The review has `trigger_kind` `CONSOLIDATE`, `MAINTAIN`, `PRIORITY` or `DECAYED`, as appropriate, and is not
  blocking. A `DECAYED` profile's mastery tier is `INSUFFICIENT`, so its trigger is written explicitly.

An error-trap child at `PRIORITY` can create an optional parent review with `trigger_kind: ERROR_PATTERN` after a
lesson, counted Practice, review, counted free-practice or diagnostic submission records its evidence and refreshes mastery.
There is at most one new such review per submission (configurable with `learning.error-trap.review-limit`, default 1).
The child selects the parent review and its practice set; the review always belongs to the parent. A pending review of
that parent suppresses another. The child must have a completed teaching lesson and Content must offer an unseen set
with at least two questions tagged for the child's error code. Content lookup failure does not fail the submission.
Starting a child point from the review basket returns `409 NOT_IN_REVIEW_BASKET`.

An **optional review** is one set with no theory step: passing it ends the review `DONE`, failing it ends it `SKIPPED`.
Both write `review_set` evidence and update the mastery profile. A point can hold only one `PENDING` review, so when a
wrong answer in a graded test or Practice would create a blocking review for a point that has an optional one, that
review is **upgraded**: it becomes blocking and takes the new trigger (`ASSESSMENT` or `PRACTICE`).

A practice test creates no review: neither a **free practice test** (an `OFFICIAL_PRACTICE` result that matches no course
milestone assignment) nor a milestone one. `FREE_PRACTICE_TEST` stays an allowed `trigger_kind` only for reviews made before this
rule.

### `GET /reviews/{reviewId}`

`reviewId` is a UUID. An unknown review or another learner's review returns `404 NOT_FOUND`. Besides `reviewId`, `reviewStatus`, `lessonId`, `theory` and `set`, the response has `knowledgePointId`, `skill`, `stage` (`PRACTICE` or `THEORY`), nullable `theoryReason` (`SECOND_FAIL`, `LOW_SCORE`, `WRONG_IN_LESSON`, `REPEATED_FAIL`), `theoryScope`, `failedSets`, `maxFailedSets` (4 while the review blocks; `null` for optional reviews) and `quickCheck`.

- `theory` is the text of the lesson's TEXT blocks that teach the review's knowledge point (`theoryScope: KNOWLEDGE_POINT`), or every TEXT block when the lesson tags none (`LESSON_FALLBACK`). A `DIAGNOSTIC` review whose point is not taught by that lesson has `theory: []` and `theoryScope: NO_LESSON`; if it is still at `THEORY`, GET completes that step and returns a practice set. Audio transcripts are never part of it.
- At `PRACTICE`, the response has the one open review set, preferring its lesson and excluding every package the learner was given in a review or whose answers were seen in submitted practice. Repeated GETs return the same open set. If no such package remains, the review becomes `SKIPPED` with no set. Set questions use the lesson allowlist with their `hint`; a Listening set adds `audio: {mediaUrl, durationSeconds}` next to `passage` (no transcript). `quickCheck` is empty.
- At `THEORY`, `set` is null and `quickCheck` lists up to 3 auto-graded questions of that lesson tagged with the knowledge point (lesson order, same allowlist with `hint`, no answers). The learner answers them through `theory-check`.
- A review starts at `THEORY` when the knowledge point scored below 40% in the practice attempt that created it (`LOW_SCORE`), or when the learner answered it wrong on the first submission of the lesson's exercises (`WRONG_IN_LESSON`). Practice reviews decide this when created; reviews from assessment results decide it the first time they are opened.
- A review of a parent with a profiled trap child adds optional `errorTrap: {code, name, fixHint}` for the current main error. The main error is the non-`INSUFFICIENT` trap profile with the lowest mastery; ties use error code order. `name` and `fixHint` come from active error types. Missing text or a Content error omits `errorTrap`. The current main error is also sent when searching for the next set, including when the review returns to theory after its first failed set.

After Lan misses L2 Q5, she can receive `PS-KP1-A` and L2 theory:

Review questions and results reuse the lesson DTOs. Set and quick-check questions carry `hint`; results carry `hint:null`. Final assessments and game snapshots do not expose hints.

```json
{
  "reviewId":"20000000-0000-4000-8000-000000000901","reviewStatus":"PENDING","lessonId":"20000000-0000-4000-8000-000000000102",
  "theory":["Ý chính của cả bài là điều mọi đoạn cùng góp vào. Đọc câu chủ đề của từng đoạn rồi tìm điểm chung. Mẹo: Đáp án đúng thường khái quát; đáp án bẫy chỉ đúng với một đoạn."],
  "set":{"reviewSetId":"20000000-0000-4000-8000-000000000902","packageId":"20000000-0000-4000-8000-000000000501","packageVersionId":"20000000-0000-4000-8000-000000000601","passage":"A. Beekeeping is no longer only a country pursuit. In London, Paris and New York, thousands of hives now sit on rooftops and in backyards, kept by office workers, schools and even hotels.\n\nB. Supporters say city bees do well because parks and gardens offer a wide variety of flowers throughout the year. Honey from urban hives often wins prizes for its complex flavour.\n\nC. However, scientists warn that too many hives can harm wild bees. When honeybees are crowded into a small area, they compete with native species for the same limited flowers.","questions":[{"questionVersionId":"20000000-0000-4000-8000-000000000051","sortOrder":1,"stem":"What is the passage mainly about?","options":[{"optionKey":"A","content":"City honey tastes better than country honey","sortOrder":1},{"optionKey":"B","content":"Urban beekeeping is growing, with benefits and risks","sortOrder":2},{"optionKey":"C","content":"Wild bees are disappearing from London","sortOrder":3}],"hint":null}]}
}
```

The example shows BE1; the actual set includes BE1–BE4. `PS-KP1-A` is the seed package code corresponding to the example `packageId`.

Review states (a review repeats new sets until one is passed; Practice and review sets share the lesson's
`PRACTICE_SET` packages, so practice uses up review sets):

```text
                  review created (practice < 70%, or assessment mastery < 0.6)
                     |
        +------------+-----------------------------+
        | PRACTICE                                 | THEORY (KP < 40% in the attempt, or wrong in the lesson)
        v                                          v
   GET: one unrevealed set with hints         GET: KP theory blocks + quick check
   submit set -- >= 70% --> DONE              POST theory-check --> PRACTICE
        `-- fail -- 1st failed set --> THEORY (read the theory once, then a new set)
                 `-- 2nd failed set --> a new set; GET opens prerequisite diagnosis
                 `-- 3rd failed set --> THEORY (REPEATED_FAIL)
                 `-- 4th failed set --> remains PENDING, blocking=false, optional practice
   no unrevealed package left --> SKIPPED (the only way a review ends without a pass)
```

### `POST /reviews/{reviewId}/submissions`

Request: `{reviewSetId, requestId, answers}` with the same answer array shape as a lesson submission and all set questions required. A review at `THEORY` returns `409 THEORY_REQUIRED`. Only the owned, currently open set may be submitted; a different or closed set gives `409 REVIEW_SET_CLOSED`. A set is submitted once, and its first answers write `review_set` mastery evidence. At least 70% makes the review `DONE`. For a blocking review, failed set 1 moves it to `THEORY` (`LOW_SCORE` below 40%, otherwise `SECOND_FAIL`); failed set 2 leaves it at `PRACTICE` and the next GET opens prerequisite diagnosis; failed set 3 moves it to `THEORY` (`REPEATED_FAIL`); failed set 4 leaves it `PENDING` but changes `blocking` to `false`. Its old failures remain in history but no longer count toward the threshold if a later event promotes it back to blocking. An optional `PRACTICE` suggestion becomes blocking only on its first failed set and only if it has never been unblocked. Other optional reviews become `SKIPPED` when their set fails. The response includes `blocking` (nullable only for replay responses written before this field existed), along with `reviewStatus`, `stage`, `failedSets`, `results` with `correctAnswer` and `explanation` for every set, passed or not, and the section `transcript` for a Listening set.

```json
{"reviewSetId":"20000000-0000-4000-8000-000000000902","requestId":"20000000-0000-4000-8000-000000000803","answers":[{"questionVersionId":"20000000-0000-4000-8000-000000000051","answer":"B"},{"questionVersionId":"20000000-0000-4000-8000-000000000052","answer":"A"},{"questionVersionId":"20000000-0000-4000-8000-000000000053","answer":"A"},{"questionVersionId":"20000000-0000-4000-8000-000000000054","answer":"A"}]}
```

```json
{"reviewStatus":"DONE","blocking":true,"stage":"PRACTICE","failedSets":0,"results":[{"questionVersionId":"20000000-0000-4000-8000-000000000051","correct":true,"hint":null,"correctAnswer":"B","explanation":"Đoạn A: đang phát triển; B: lợi ích; C: rủi ro."},{"questionVersionId":"20000000-0000-4000-8000-000000000052","correct":true,"hint":null,"correctAnswer":"A","explanation":"Cả đoạn giải thích vì sao ong thành phố phát triển tốt."},{"questionVersionId":"20000000-0000-4000-8000-000000000053","correct":true,"hint":null,"correctAnswer":"A","explanation":"\"However… can harm wild bees\" là mặt trái."},{"questionVersionId":"20000000-0000-4000-8000-000000000054","correct":true,"hint":null,"correctAnswer":"A","explanation":"Tiêu đề phải bao cả lợi ích lẫn rủi ro."}]}
```

### `POST /topics/{id}/test-assignments`

Only blocking pending reviews of the topic's skill or a legacy null skill block assignment. A topic with `hasTopicTest=false` returns `409 NO_TOPIC_TEST` and passes when all its published lessons are completed.

An unconsumed assignment whose version is no longer offered moves to the currently published version of the same package, or to another published package when its own is gone, and keeps its `assignmentId` (changed 2026-12-13); an attempt started on an earlier version of the same assignment still consumes it. With nothing published the call returns `409 TEST_UNAVAILABLE` and keeps the assignment. The course test assignment follows the same rule.

Requires the topic to be `IN_PROGRESS`, all lessons completed, all lessons practice-cleared, and no pending review of its skill or a legacy null skill. A pending review returns `403 REVIEW_REQUIRED` first; incomplete practice returns `409 PRACTICE_REQUIRED` with `lessonIds`; other locked conditions return `403 TEST_LOCKED`. Empty body. Repeated POSTs return the same unconsumed assignment. After consumption, choose a `packageId` not yet used by this learner/topic; when exhausted, reuse the least recently consumed package with its currently PUBLISHED version. With no available code, return `409 TEST_UNAVAILABLE`. Assignment alone does not submit an assessment or pass the topic.

For `DEMO_READING` the first assignment can be seed code `X1`:

```json
{"assignmentId":"20000000-0000-4000-8000-000000000951","packageId":"20000000-0000-4000-8000-000000000301","packageVersionId":"20000000-0000-4000-8000-000000000401"}
```

**One-use rule for MVP:** Assessment start accepts `packageVersionId` without `assignmentId`. Only the **first completed submission** for `(user, packageVersionId)` after the current assignment's `assignedAt` consumes that assignment and may open the topic. Other attempts of the same version for that assignment do not open the topic, but their results still contribute mastery evidence. After every code has been used, assignment chooses the least recently used package again; a new `assignedAt` starts a new assignment window, and the learner may already know its answers. That repeat-code risk is an accepted MVP limit.

### `POST /reviews/{reviewId}/theory-check`

Request: `{requestId, answers}` with one answer for every `quickCheck` question (`[]` when there is none). Allowed only at `THEORY`, otherwise `409 THEORY_NOT_REQUIRED`. Right or wrong, the review returns to `PRACTICE` and the next GET gives a new set. No mastery evidence is written. A repeated `requestId` returns the saved response; reuse on another review gives `409 REQUEST_CONFLICT`. Response: `{reviewId, correct, total, results:[{questionVersionId, correct, correctAnswer, explanation, hint:null}], stage:"PRACTICE"}`.

## Gamification block and hearts

The responses of `POST /lessons/{id}/exercises/{blockId}/submissions`, of a Practice attempt submission (including free
practice) and of `POST /reviews/{reviewId}/submissions` carry a `gamification` object with the XP, level and hearts effect of
that submission; its fields are in [gamification-v1](gamification-v1.md#the-gamification-block-in-submissions). The heart
fields are `null` for a review set, which costs no hearts.

Starting or submitting a lesson exercise, starting or submitting a Practice attempt, and starting free practice with no hearts
left returns `403 HEARTS_DEPLETED` (`{ "detail", "code", "nextHeartAt", "refillCost" }`). Review submissions are never refused
for hearts, so a learner with no hearts can still clear a blocking review.

## Error body and review rule

Learning-gate errors use `{ "message": string, "detail": string, "code": string, "reviews"?: array, "lessonIds"?: array }`. `message` and `detail` contain identical Vietnamese text; `detail` remains for existing clients. `reviews` is present only for `REVIEW_REQUIRED`, with each entry `{reviewId, lessonId, knowledgePointId, skill?}`; a legacy null skill is omitted. `lessonIds` is present for `PRACTICE_REQUIRED`. Do not return an answer, prompt, or token in an error. Ordinary malformed requests use HTTP 422, including a missing `scope` on submission history; dependency errors retain HTTP 502/503. The abbreviated examples below describe the error conditions; live responses include both Vietnamese text fields.

| HTTP | Code | JSON example |
| --- | --- | --- |
| 403 | `REVIEW_REQUIRED` | `{"detail":"Complete the pending review first","code":"REVIEW_REQUIRED","reviews":[{"reviewId":"20000000-0000-4000-8000-000000000901","lessonId":"20000000-0000-4000-8000-000000000102","knowledgePointId":"10000000-0000-4000-8000-000000000002"}]}` |
| 400 | `INVALID_PLACEMENT_POOL` | `{"detail":"Placement pool is invalid","code":"INVALID_PLACEMENT_POOL"}` |
| 404 | `NO_PLACEMENT_TEST` | `{"detail":"No published placement test is available","code":"NO_PLACEMENT_TEST"}` |
| 404 | `PLACEMENT_ASSIGNMENT_NOT_FOUND` | Assignment is not open, not owned by the caller, or already completed. |
| 429 | `PLACEMENT_LIMIT_REACHED` | Three Learning assignments or three started Assessment placement attempts remain in the rolling 24-hour window. |
| 403 | `TOPIC_LOCKED` | `{"detail":"Topic is locked","code":"TOPIC_LOCKED"}` (opening, submitting or completing a lesson of a locked topic; listing its lessons is allowed) |
| 403 | `LESSON_LOCKED` | `{"detail":"Complete L1 before L2","code":"LESSON_LOCKED"}` |
| 403 | `PRACTICE_REQUIRED` | `{"detail":"Complete practice of the earlier lessons first.","code":"PRACTICE_REQUIRED","lessonIds":["20000000-0000-4000-8000-000000000101"]}` (lesson gate; the same code is `409` when asking for a topic test, below) |
| 403 | `TEST_LOCKED` | `{"detail":"Complete the topic lessons first","code":"TEST_LOCKED"}` |
| 403 | `HEARTS_DEPLETED` | `{"detail":"No hearts left; wait for the next heart or refill with points","code":"HEARTS_DEPLETED","nextHeartAt":"2026-10-18T05:00:00Z","refillCost":5}` |
| 409 | `TEST_UNAVAILABLE` | `{"detail":"No published test code is available","code":"TEST_UNAVAILABLE"}` |
| 409 | `NO_TOPIC_TEST` | `{"detail":"This topic has no final test","code":"NO_TOPIC_TEST"}` |
| 409 | `PRACTICE_LOCKED` | `{"detail":"Complete the lesson before practice","code":"PRACTICE_LOCKED"}` |
| 409 | `PRACTICE_REQUIRED` | `{"detail":"Complete practice for these lessons","code":"PRACTICE_REQUIRED","lessonIds":["20000000-0000-4000-8000-000000000101"]}` |
| 409 | `ATTEMPT_ALREADY_SUBMITTED` | `{"detail":"Practice attempt was already submitted with a different requestId","code":"ATTEMPT_ALREADY_SUBMITTED"}` |
| 409 | `REQUEST_CONFLICT` | `{"detail":"requestId belongs to another submission","code":"REQUEST_CONFLICT"}` |
| 409 | `LESSON_HAS_EXERCISES` | `{"detail":"L1 contains exercise blocks","code":"LESSON_HAS_EXERCISES"}` |
| 409 | `REVIEW_SET_CLOSED` | `{"detail":"Review set is closed","code":"REVIEW_SET_CLOSED"}` |
| 409 | `THEORY_REQUIRED` | `{"detail":"Read the theory before the next set","code":"THEORY_REQUIRED"}` |
| 409 | `THEORY_NOT_REQUIRED` | `{"detail":"This review is not at the theory stage","code":"THEORY_NOT_REQUIRED"}` |
| 409 | `ESSAY_BLOCK` | `{"detail":"Essay blocks are submitted as essays","code":"ESSAY_BLOCK"}` |
| 404 | `NOT_FOUND` | `{"detail":"Lesson was not found","code":"NOT_FOUND"}` |

Practice-triggered review insertion uses the attempt's own score, not mastery: the counted first submission must be below 70%, a KP must be below 70% in that attempt, no review for that KP may be pending, and another unrevealed eligible package must exist. Assessment-triggered review insertion retains the mastery threshold (`learning.review-mastery-threshold`, default `0.6`), wrong-answer, completed teaching lesson, and eligible-practice checks. Lesson completion creates no review. A KP with no remaining eligible package cannot create a practice review. Topic `PASSED` is one-way.

## Assessment changes requiring approval

**Implemented 2026-10-01** as described below. Errors use Assessment's `ErrorResponse`
(`timestamp,status,error,message,path,details`) plus a `code` key on these cases: `409 ATTEMPT_EXPIRED` (submit at or
after `expiresAt`; the attempt is left `EXPIRED`. A practice test, `OFFICIAL_PRACTICE`, is the exception: a late submit
grades the answers saved in time and records `submittedAt = expiresAt`), `422 PACKAGE_NOT_ATTEMPTABLE` (`PRACTICE_SET`, `LESSON`, or a version
with an empty section), `503 CONTENT_UNAVAILABLE` (Content failed or returned an unusable version). An unknown or
unpublished `packageVersionId` is `404`; a result not yet `COMPLETED` is `404` on `GET /attempts/{attemptId}/result`.
`knowledgeSnapshot` is `[{knowledgePointId, weight}]`. A stored `answer` that is not a JSON string scores zero.

These are proposed changes to existing `/api/assessments` routes. The current controller/DTO names are preserved where behavior is unchanged; grader DTOs and `GradingController` stay as they are.

| Route | Contract |
| --- | --- |
| `POST /attempts` | Request becomes `{packageVersionId, mode, channel}`. `mode` remains `STANDARD|TIMED`; `channel` remains `WEB|MOBILE|API`. Assessment fetches the Content package version before writing. It derives `attemptType`: `TOPIC_TEST→TOPIC_GATE`, `COURSE_TEST→COURSE_GATE`, `MOCK_TEST→MOCK`, `PLACEMENT_TEST→PLACEMENT`; `PRACTICE_SET` and `LESSON` return 422. MVP final tests have no time limit, so `expiresAt=null` when version `rules` has no time key. Old `attemptType`, `expiresAt`, `sections` are ignored if sent (Jackson unknown-field behavior), never trusted. The existing `AssessmentAttemptResponse` field names remain `id,userId,packageVersionId,attemptType,mode,channel,status,startedAt,submittedAt,expiresAt,rowVersion,createdAt,updatedAt`. |
| `GET /attempts/{id}/structure` | Existing `sections[].{id,contentSectionId,sortOrder,snapshot,items[]}` and item `{id,questionVersionId,sortOrder,questionSnapshot,knowledgeSnapshot}` names remain. **Remove `answerSnapshot`** from the learner DTO. `snapshot` is now an allowlist **object** `{title,skill,instructions,passage?,audio?}`; `audio` is `{url,durationSeconds}` using Content's resolved `audio.mediaUrl`. `solution` and `transcript` are never exposed here. Missing `skill` in an older JSON snapshot defaults to `READING`; an unparseable snapshot returns null fields without a server error. `questionSnapshot` remains a string containing stem/options only. |
| `PUT /attempts/{id}/items/{itemId}/response` | Existing request remains `{payload,schemaVersion,expectedRevision}`. `payload` remains a string containing JSON `{"answer":"…"}`; see [answer spec](answer-spec-v1.md). Existing `AttemptResponseResponse` field names remain unchanged. |
| `POST /attempts/{id}/submit` | If every item is objectively gradable, save result version 1 as `COMPLETED`, item scores, and outbox in the same transaction. If any item is ungradable, retain the human grading flow. Submitting after expiry persists `EXPIRED` and responds 409 with an expiry code. |
| `GET /attempts/{attemptId}/result` | Learner-only DTO for latest **COMPLETED** version, ignoring a newer DRAFT. It has `id,attemptId,resultVersion,status,completedAt,score,maxScore,percent,items[{attemptItemId,questionVersionId,correct}]`. `solutions[]` with `{attemptItemId,questionVersionId,correctAnswer,explanation}` exists only when `percent >= 70`; below 70 the key is absent. A separate `sectionSolutions[]` with `{attemptSectionId,transcript}` is also present only when `percent >= 70`, for sections whose stored `solution.transcript` is a string; it is `[]` when no section has a transcript and absent below 70. The existing `solutions[]` array is unchanged. Examiner DTO `AssessmentResultResponse` remains `id,attemptId,resultVersion,status,overallBand,completedAt`. |
| `POST /attempts/{attemptId}/result` | Remove the learner route and its learner use-case path. Grader routes under `/api/assessments/grading/**` remain. |

X1/X2/X5 seed versions use `rules={}`, so their `expiresAt` is `null`. The time-limit calculation rule is deferred beyond MVP; a missing time key in `rules` always yields `expiresAt=null`.

Example creation from assigned seed code `X1`:

```json
{"packageVersionId":"20000000-0000-4000-8000-000000000401","mode":"STANDARD","channel":"WEB"}
```

```json
{"id":"20000000-0000-4000-8000-000000000971","userId":"20000000-0000-4000-8000-000000000981","packageVersionId":"20000000-0000-4000-8000-000000000401","attemptType":"TOPIC_GATE","mode":"STANDARD","channel":"WEB","status":"IN_PROGRESS","startedAt":"2026-10-01T09:00:00Z","submittedAt":null,"expiresAt":null,"rowVersion":0,"createdAt":"2026-10-01T09:00:00Z","updatedAt":"2026-10-01T09:00:00Z"}
```

Structure excerpt for X1's Q2 (the full version includes Q14–Q16):

```json
{"sections":[{"id":"20000000-0000-4000-8000-000000000972","contentSectionId":"20000000-0000-4000-8000-000000000701","sortOrder":1,"snapshot":{"title":"Street trees","skill":"READING","instructions":null,"passage":"A. City trees do more than make streets look pleasant. They are one of the cheapest ways to improve life in a crowded city.\n\nB. Trees filter the air. Their leaves trap fine dust from traffic, and a single mature oak can remove several kilograms of pollutants a year.\n\nC. Trees also calm people. In a 2019 study in Toronto, residents of tree-lined streets reported lower stress than people living just two blocks away."},"items":[{"id":"20000000-0000-4000-8000-000000000973","questionVersionId":"20000000-0000-4000-8000-000000000002","sortOrder":1,"questionSnapshot":"{\"stem\":\"What is the passage mainly about?\",\"options\":[{\"optionKey\":\"A\",\"content\":\"How oak trees grow in cities\",\"sortOrder\":1},{\"optionKey\":\"B\",\"content\":\"The ways street trees improve city life\",\"sortOrder\":2},{\"optionKey\":\"C\",\"content\":\"A 2019 study of stress in Toronto\",\"sortOrder\":3}]}","knowledgeSnapshot":"[{\"knowledgePointId\":\"10000000-0000-4000-8000-000000000002\",\"weight\":1.0}]"}]}]}
```

Saving Q2's answer uses the existing request schema:

```json
{"payload":"{\"answer\":\"B\"}","schemaVersion":1,"expectedRevision":0}
```

At 3/4 on X1 (Q15 wrong), `percent=75`, so solutions appear while each item still reports correctness:

```json
{"id":"20000000-0000-4000-8000-000000000975","attemptId":"20000000-0000-4000-8000-000000000971","resultVersion":1,"status":"COMPLETED","completedAt":"2026-10-01T09:10:00Z","score":3,"maxScore":4,"percent":75,"items":[{"attemptItemId":"20000000-0000-4000-8000-000000000973","questionVersionId":"20000000-0000-4000-8000-000000000002","correct":true},{"attemptItemId":"20000000-0000-4000-8000-000000000974","questionVersionId":"20000000-0000-4000-8000-000000000015","correct":false}],"solutions":[{"attemptItemId":"20000000-0000-4000-8000-000000000974","questionVersionId":"20000000-0000-4000-8000-000000000015","correctAnswer":"DETAIL","explanation":"Kết quả nghiên cứu ở Toronto là bằng chứng cho ý \"Trees also calm people\"."}],"sectionSolutions":[]}
```

The item/solution arrays above are excerpts; the actual response includes all four X1 items and, on a passing result, all four solutions. On a 2/4 result, `percent=50`, correctness remains available for every item and both `solutions` and `sectionSolutions` are absent.

Listening sections are stored server-side as `{title,skill,instructions,audio:{url,durationSeconds},solution:{transcript}}`; sections without audio keep `{title,skill,instructions,passage?}`. The learner structure exposes only the audio URL and duration, for example:

```json
{"snapshot":{"title":"Listening","skill":"LISTENING","instructions":"Listen and answer","audio":{"url":"https://cdn.example.com/listening/demo/ls1.mp3","durationSeconds":95}}}
```

On a passing Listening result, section solutions are separate from item solutions:

```json
{"sectionSolutions":[{"attemptSectionId":"20000000-0000-4000-8000-000000000972","transcript":"The library closes at six."}]}
```

These excerpts illustrate the new section fields. Auto-grading, attempt types, outbox and `AssessmentCompleted.v2` are unchanged; the event never includes a transcript.

## Public Content knowledge point API change

`GET /api/content/knowledge-points` removes `bandMin`, `bandMax`, `effectiveBandMin`, `effectiveBandMax` from each KP response. `POST /api/content/knowledge-points` no longer accepts `bandMin` or `bandMax`; old inputs are ignored by the current Jackson unknown-field behavior. Existing keys such as `id`, `topicId`, `code`, `name`, `kind`, `learningType`, `skill`, `description`, and `status` keep their names. Topic band fields stay. This is a public response change for consumers to review before phase 3.

## Delivery order

Deploy the Java Learning Service consumer accepting a nullable `learning_goal_id` and missing `package_version_id` before Assessment starts emitting goal-less events. See [AssessmentCompleted.v2](assessment-completed-v2.md) for retry, idempotency and DLQ replay. Learner access restrictions and internal Content endpoints precede opening this learner API.

## Time per question and the question event log (phase 4)

`durationMs` is an optional, non-negative integer on each answer of a lesson exercise, a Practice submission, and a review set submission. The server clamps it to `[0, 7200000]` and it never affects grading or mastery. Clients that do not measure time omit it.

Every submission writes one row per question to the per-question event log, in the same transaction as its evidence. Each row carries the question, its knowledge points, `correct`, `duration_ms`, the error tag of a wrong objective answer (`error_code`, or null), its source (`lesson_exercise`, `practice_set`, `review_set`, `lesson_writing`, `assessment`), and `first_submission`.

- `first_submission` is true for the first counted submission of a lesson block, Practice package, or review set. A repeat is logged with `first_submission=false` and adds no mastery evidence. For a lesson essay it is true only for the essay that counts for its prompt ([lesson-writing-v1](lesson-writing-v1.md)). Replaying the same `requestId` returns the saved response and writes nothing.
- A lesson essay (a short answer included) is one event for its prompt. Its `error_code` is the most frequent correction error code of the grade, ignoring suggestions, or null when the grade has none.
- An assessment result writes one event per item with the item's `duration_ms` and `error_code` from `AssessmentCompleted.v2`. A regrade replaces only the events of its own attempt.

Assessment's save-response endpoint accepts an optional `elapsedMs`: the learner's running total on that item. The server keeps the larger of the stored and reported values, capped at two hours, so a late, smaller report never shrinks the stored time.

The Practice contract is part of this section: `docs/contracts/practice-v1.md` does not exist in the repo yet, so Practice's `durationMs` is documented here.

Each graded lesson Writing essay and essay Practice submission stores the prompt version used for its LLM grade in
`prompt_version`, formatted as `<rubricCode>@<rubricVersion>+tpl<templateVersion>`. This is an internal audit field and
is not added to learner-facing responses.

A short writing answer (`task` `SHORT`) reads no rubric: it is graded against its own checklist.
For each writing task, Learning's `EssayGrader` grades with Content's current `ACTIVE` rubric
(`GET /internal/learning-content/rubrics/active?task=TASK_1`) and the template set by `learning.writing.default-template`.
It does not call Assessment before grading, and a rubric that becomes `ACTIVE` is used by the next grading. If the rubric
cannot be read, the grading fails with a temporary error (`RUBRIC_UNAVAILABLE`). V39 seeds both tasks as active, while
`source_note` records that the AI draft has not been reviewed by an IELTS expert; being active does not establish expert
approval. See [rubric projections](./learning-content-internal-v1.md#essay-rubrics-phase-11).

## `GET /api/learning/suggestions`

Role `CUSTOMER`. Up to five optional suggestions from published content; they never block progress.

```json
{"suggestions":[{"type":"PRACTICE_SET","id":"…","title":"…","knowledgePointId":"…","knowledgePointCode":"R40_SKIM",
  "reason":"CONSOLIDATE","band":5.5,"skill":"READING","openPath":"/api/learning/review-basket/{kpId}/start"}]}
```

- `reason`: `CONSOLIDATE` (tier 60–79%), `DUE` (strong point whose review date passed), `NEXT_IN_TREE` (a point with no
  evidence yet whose prerequisites are all held firmly). Weak points come first (weakest, then oldest due), then next points.
- One suggestion per point, each item at most once. Never offered: content the learner already did (revealed Practice or
  review sets, assigned practice tests, completed lessons) and anything above the band of the course the learner is
  working in (the placement band before any topic is open; no suggestions without either).
- `type`: `PRACTICE_SET`, `PRACTICE_TEST`, `LESSON`. `openPath` starts it: a lesson route, or the review-basket start for a
  practice set of a weak point; `null` for a practice test (opened from its course list) and for a practice set of a
  `NEXT_IN_TREE` point.
- A point with a blocking review is not suggested; it is already required.

## Error-trap feedback and review detail fields (2026-10-25)

When an incorrect lesson, Practice, review-set, free-practice, or diagnostic answer has a recognized error code, its
result includes optional `error: {code, name, fixHint}`. The text is looked up from active Content error types; an
unknown code or a failed lookup omits `error` without failing the submission. Correct answers and untagged wrong answers
omit the field. `answerSpec` is never returned. Essay results are not tagged by this answer-level field.

`GET /reviews/{reviewId}` and responses from review-basket start include `blocking`, copied from the stored review item.
The review detail uses the stored value for both required and optional reviews. A review triggered as `ERROR_PATTERN`
also has optional `errorTrap: {code, name, fixHint}` for the parent's current main error; ordinary reviews omit it.

## Premium free practice tests

A `PRACTICE_TEST` package with a non-null `requiredFeatureKey` requires an active Premium subscription before Assessment creates an `OFFICIAL_PRACTICE` attempt. Starting a tagged test without Premium returns HTTP 403 with `details.code = PREMIUM_REQUIRED`; if Access cannot confirm the subscription, it returns HTTP 503 with `details.code = ENTITLEMENT_UNAVAILABLE`. Free tests do not call Access. Existing owner-scoped attempt reads and answers use the snapshot captured at start.
