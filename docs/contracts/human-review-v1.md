# Independent human review contract (v1)

## Examiner fallback after an AI failure (approved 2026-12-09, fee changed 2026-12-10)

Learner endpoints: `POST /api/learning/writing-submissions/{id}/examiner-fallback` (no body), and
`POST /api/learning/speaking-practice/submissions/{id}/examiner-fallback` with `{"consent":true}`.
Both return `{submissionId,status:"AWAITING_EXAMINER",remainingToday}`.
**Fee (2026-12-10):** the learner pays the points the failed AI grading would have cost (`originalPointCost` of the
submission; Premium paid nothing, so nothing is taken). No human-grading credit is used. Learning debits Access outside
any transaction or lock with reference type `EXAMINER_FALLBACK`, reference id the submission id and idempotency key
`examiner-fallback:{submissionId}` for the first send (later generations append `:{generation}`), so retrying the same send reuses its debit. Not enough points answers
`402 INSUFFICIENT_POINTS`: the submission returns to its failed state and the place is freed. An unreachable Access
answers `503 PAYMENT_UNAVAILABLE` and keeps the reservation; the same call finishes it. If Assessment definitely
refuses the review, the debit is given back with an `AI_GRADING_REFUND` grant keyed by submission and generation, referencing
the debit's ledger entry. A finished review is never refunded. An unfinished pool review is refunded when Assessment
closes it after 96 hours, or when the learner cancels it earlier; see [grading expiry](grading-expiry-v1.md).
The shared daily limit is 2 sends, or 4 for confirmed Premium, in `learning.writing.quota-timezone`. Every accepted
generation counts on its send day, including cancelled/expired sends. Only a definitive dispatch/payment refusal releases quota.
An unavailable Premium check uses the Free limit; reads never check Premium. Gateway uses the existing `ai` tier.

Writing must be `FAILED` with `LLM_UNAVAILABLE`, `AI_BUSY`, `INVALID_GRADE`, `INVALID_PROMPT`, `RUBRIC_UNAVAILABLE`,
`PROMPT_VERSION_UNAVAILABLE` or `GRADING_ABANDONED`. Review-set essays remain excluded (`409 REVIEW_ESSAY_AI_ONLY`).
Speaking must be `NEEDS_EXAMINER`, have every recording uploaded, and have `TRANSCRIPT_TOO_LONG`, `RUBRIC_UNUSABLE`,
`INVALID_GRADE`, `SPEECH_RESULT_INVALID` or `MAX_ATTEMPTS_REACHED`. Missing consent answers `422 CONSENT_REQUIRED`.
Other ineligible submissions answer `409 EXAMINER_FALLBACK_NOT_ALLOWED`; an exhausted daily limit answers
`429 EXAMINER_FALLBACK_LIMIT`. All messages are Vietnamese.

Learning reserves one place under the learner lock, changes to `AWAITING_EXAMINER` with zero point cost (Speaking also
changes to `EXAMINER`), takes the fee, then calls Assessment outside the transaction with `systemReason:"LLM_FAILED"`, no examinerId,
and a stable requestId per generation. `RUBRIC_UNAVAILABLE` alone permits a placeholder rubric
`{code:"IELTS_<task>",version:1,criteria:[]}`. Checklists use the normal review builder. Long free-writing submissions
omit `promptSnapshot.taskPoints` entirely (never an empty array); lesson/course/practice-set essays keep their task points.
Definite rejection restores the original state and point cost and releases the place. Timeout or uncertain delivery
keeps the reservation; calling the same endpoint finishes it without a second place or duplicate review. Sending
fails with `503 EXAMINER_FALLBACK_UNAVAILABLE`. Early completion events may attach to the reserved submission.
A lesson writing block completes only after dispatch succeeds. A practice set cannot grade the same answer again or
be submitted while waiting for its teacher. Pending system Speaking recordings are retained.

Every Writing/Speaking submission read and lesson/practice `latest` now includes `examinerFallbackAvailable:boolean`.
It is true only when eligible, or when a reserved send has no local review yet. It is independent of remaining quota.
The frontend displays retry and send actions only from this flag; Speaking requires explicit listening consent.
Paid examiner requests keep their existing credit and choice behavior.

### Closing and resending (2026-12-10)

Only system pool reviews of source `LESSON` or `PRACTICE` use this policy. Source `TEST`/`MOCK` can also have a
`human_review_submission_id`, but never enter this closure/refund path. A claimed draft does not extend the deadline.
Assessment closes the job and removes its draft atomically. Automatic closure emits `GradingExpiryV1` with null
`examinerId`; learner cancellation emits no expiry event and therefore no incorrect automatic-expiry notification.

`POST /api/learning/examiner-reviews/{reviewSubmissionId}/cancel` works for both fallback skills at any time while
ungraded. Learning calls Assessment outside its transaction, then under the learner lock queues the point refund,
sets `closed_at`, removes the current request mapping, and restores `FAILED` (Writing) or `NEEDS_EXAMINER` (Speaking),
including the original point cost and failure code. Repeating cancellation, even after a newer send, does not refund
again or change the new send. Lesson Writing completion is revoked after commit if no other essay keeps the block done;
Speaking needs no revocation because merely sending it did not complete its practice. The frontend offers **Hủy chờ**,
confirms the refund, shows backend errors in a toast, and reloads the original submission after success.

Learning V85 keeps one `examiner_fallback_sends` row per `(submission_id, generation)`, with debit ledger, review id,
closure/completion timestamps and `released` for definite refusals. A refusal keeps its generation history so a refunded
debit is never reused. `find` returns the newest generation; cancellation/expiry never removes a daily counted send.
Debit ledger is recorded immediately after payment and before dispatch. Refund grants use UUID-v5 of the existing
refund namespace and `{submissionId}` for generation 1, `{submissionId}:{generation}` afterwards.
Request ids use `UUID.nameUUIDFromBytes` of UTF-8 `human-review:{submissionId}` for generation 1, with `:{generation}`
for later sends. Assessment V49 permits another review only when all previous reviews of the source are closed fallbacks; it preserves
the uniqueness rule for chosen-examiner, TEST and MOCK reviews. New eligible fallback request, review and job ids are equal,
allowing expiry correlation from the existing event's `gradingJobId` without HTTP or an event shape change. Migrated first
sends retain their stored random review id; only the first accepted send permits the legacy unrelated job id. During a
rolling upgrade it may follow refused generations, which cannot have emitted expiry events. No earlier accepted send
is allowed for this legacy exception, so an old expiry cannot close a later accepted send. Completion arriving before
the create response may attach an unrelated legacy review id under the same first-accepted-send guard; a completion
from an earlier accepted generation cannot attach to the next reservation.
Completion and closure check the current generation under the learner lock. Late events from earlier generations are ignored;
completed sends never refund. Positive-cost closure without a recorded ledger warns with submission/generation ids only.

After a closed Writing fallback is graded by AI, a learner choosing a teacher uses a separate stable request id:
`UUID.nameUUIDFromBytes` of UTF-8 `human-review-chosen:{submissionId}`. Ordinary chosen-teacher requests keep their existing id.
The new chosen review's result is accepted through its saved mapping; a result arriving before that mapping is retried.
Closed fallback results remain ignored and cannot replace the chosen review's result.

After closure, free-writing and Practice AI retry use their existing failed-submission paths. Resending to an examiner
creates generation n+1 with new debit/refund/request keys and consumes another daily send. Speaking can resend only while
all recordings are retained; see [recording retention](speaking-practice-grading-v1.md#recording-retention-after-fallback-closure).
Deploy Learning's consumer and generation support before enabling Assessment pool expiry.

This is the Learning-to-Assessment contract for Mentor feedback on graded lesson and Practice essays. The standalone
submission is stored separately from assessment attempts and results. It does not create an attempt or an assessment
result. When the examiner finishes, Learning applies the grade to the learner's mastery and may create optional reviews:
see [`human-review-completed-v1.md`](human-review-completed-v1.md).

## Learner-facing API (Learning)

Mock exam examiner requests are owned by Assessment and use source `MOCK`; they do not use the Learning request routes below or emit mastery events. They retain the Premium credit price (one per eligible essay, one per Speaking), but use durable request generations and mock-specific terminal credit compensation in Access so a stale request cannot consume a refunded generation again. Recovery and the service-token protected `/internal/access/mock-examiner-credits/consume` and `/close` routes are specified in [mock-exam-v1.md](mock-exam-v1.md#durable-examiner-credit-recovery). Ordinary lesson/practice requests keep the consume/refund behavior described below.

Role `CUSTOMER`, own essays only. Both calls forward the learner's bearer token.

`POST /api/learning/writing-submissions/{id}/human-review` — body `{ "examinerId": "…" }` (required: the learner picks
the examiner from `GET /api/users/examiners`, see [`user-internal-v1.md`](user-internal-v1.md)); `202`,
`{ "reviewSubmissionId": "…", "status": "REQUESTED" }`.
The essay (lesson block or Practice) must be `GRADED`, or `AWAITING_EXAMINER` when it was sent straight to an examiner (no AI grade); any other status answers `409 NOT_REVIEWABLE`. Learning asks Access to consume one human-grading credit for the
essay (idempotent by essay id), then asks Assessment for the review below. An active Premium subscription has a daily allowance
of credits (4 per day for the 30-day package, 8 per day for the 90-day package; the day runs from 00:00 to 24:00 in
`Asia/Ho_Chi_Minh` and the count starts over each day, unused allowance does not carry over); each accepted request spends one credit.
A credit given back after the day it was spent on becomes a **bonus credit**: bonus credits are spent only when today's
allowance is used up, have no upper limit, last as long as the subscription, survive an extension by another key and are not
moved to a later subscription. A credit given back on the day it was spent returns to that day's allowance.
Extending a subscription with another key adds days but keeps the larger daily allowance of the two. The counter is
shared by every flow that asks a teacher to grade (lesson and Practice writing, free writing, Speaking, topic-test essays
and mock tests). A credit is given back only when this call spent it (`charged: true` in the Access
answer) and Assessment refused the review outright (a 4xx answer: nothing was created,
for example `EXAMINER_UNAVAILABLE`: the learner then asks again with another examiner and the credit is spent again).
A timeout, a server error or a lost connection may have left the review behind, so Learning asks once more with the same
request id and, if that fails too, keeps the credit with the essay and answers `503`; asking again reuses it and spends
nothing more. One request per essay: asking again returns the same review and spends nothing. The request id sent to Assessment
is derived from the essay id, so Assessment creates the review once.

`GET /api/learning/writing-submissions/{id}/human-review` — the review as returned by Assessment (below): `status`
`PENDING`, `DONE` or `CANCELLED` (the learner gave up a late request), grade fields only when `DONE`.

`POST /api/learning/free-writing/examiner-submissions` — sends a free-writing essay (a prompt of a practice test) to an
examiner **instead of the AI grader**. Body `{ "requestId", "packageVersionId", "questionVersionId", "essayText",
"examinerId" }`; `200` with the submission, status `AWAITING_EXAMINER` (no grade, `essayText` included). Nothing is graded
by the AI and no point is charged: the learner needs an active **Premium subscription** with a human-grading credit
remaining (`402 HUMAN_GRADING_CREDIT_REQUIRED` otherwise) and the examiner must be able to take it (`409 EXAMINER_UNAVAILABLE`:
full for today, not accepting, or not an examiner; the credit is given back). The essay is checked like an AI-graded one
(`422 ESSAY_EMPTY`, `ESSAY_TOO_SHORT`, `ESSAY_TOO_LONG`, `NOT_A_PRACTICE_TEST`, `404` for a prompt that is not an essay of
the test). `requestId` makes the essay idempotent: sending again with the same id continues the same essay, and after a
refusal the learner sends it again, possibly to another examiner, without a second essay being stored. The learner reads
the result from `GET /api/learning/writing-submissions/{id}` (status) and the examiner's review from
`GET /api/learning/writing-submissions/{id}/human-review` below. **One essay per prompt waits at a time.** A learner who sent a prompt to an examiner, left, and
comes back to write the same prompt again (a new `requestId`) is refused with `409 EXAMINER_REVIEW_PENDING` while that
earlier essay has not been graded: nothing is stored, no credit is spent and the examiner's day is not used. The error
body carries `submissionId`, the essay still waiting, to open its result page. Once the examiner has graded (`DONE`),
the same prompt can be written and sent again, as a new essay that spends a new credit. An essay that never reached an
examiner (refused for credit or availability) does not block. Sending the AI grade for the prompt is a separate path and
is not blocked. `GET /api/learning/free-writing/examiner-submissions/pending?questionVersionId=…` answers `{ "pending":
true, "submissionId": "…" }` or `{ "pending": false }` so the screen can say so before the learner writes; when Assessment
cannot be reached it answers `false` and the send checks again.

An essay or Speaking answer already sent to an examiner in place of a failed AI grade, and still waiting, takes no second
request: the examiner request answers `409 EXAMINER_REVIEW_PENDING` with its `submissionId`, and no credit is spent.

`POST /api/learning/practice-attempts/{attemptId}/essays/{questionVersionId}/examiner-submissions` — sends an essay of
an open practice attempt of a lesson to an examiner **instead of the AI grader**. Body `{ "requestId", "essayText",
"examinerId" }` (`examinerId` required, `422` without it); `200` with the submission, status `AWAITING_EXAMINER`. The
essay keeps its lesson and attempt (source `PRACTICE_ITEM`), so the examiner's grade is applied to mastery like any lesson
essay's (see [`human-review-completed-v1.md`](human-review-completed-v1.md)). Credit, availability, length checks and
`requestId` behave as for free writing above. The lesson gate of the Practice applies (`409 PRACTICE_LOCKED`,
`REVIEW_REQUIRED`), and `409 ATTEMPT_SUBMITTED` once the attempt was handed in. **One grade per question of the attempt:**
it is refused with `409 ESSAY_ALREADY_GRADED` when the AI already graded that question, `409 GRADING_IN_PROGRESS` while
the AI grades it, and `409 EXAMINER_REVIEW_PENDING` (body `submissionId`) while an earlier essay of it is with an
examiner. The other way round, `POST …/essays/{questionVersionId}/submissions` (AI) answers `409 EXAMINER_REVIEW_PENDING`
for a question whose essay is with an examiner, so one essay is never counted twice. An essay whose examiner request was
refused does not hold the question. An attempt whose essay is with an examiner is not handed in: the examiner's grade is
what counts for that essay.

The AI path (`POST /api/learning/free-writing/submissions`,
points) is unchanged; the learner picks one or the other, and which one is open is decided by active Premium status
(examiner) or the points balance (AI).

**A Writing review's essay is AI-only.** The essay written in the attempt of a Writing criterion review (a free attempt
on the review's open set; see [lesson-writing-v1](lesson-writing-v1.md#optional-criterion-reviews)) cannot be sent to a Mentor:
`POST /api/learning/writing-submissions/{id}/human-review` answers `409 REVIEW_ESSAY_AI_ONLY` before any credit is
spent or any review is created, and the examiner-submission route of such an attempt is refused as well.

Errors: `404 NOT_FOUND` (not the caller's), `404 NO_HUMAN_REVIEW` (nothing requested), `409 NOT_REVIEWABLE` (neither graded nor sent to an examiner),
`409 REVIEW_ESSAY_AI_ONLY` (the essay belongs to a Writing review; no credit spent),
`402 HUMAN_GRADING_CREDIT_REQUIRED`, `409 HUMAN_GRADING_CONFLICT`, `409 EXAMINER_UNAVAILABLE` (the chosen examiner is
full, not accepting submissions or not an examiner), `422` (no `examinerId`), `503 HUMAN_REVIEW_UNAVAILABLE`. Learning stores
`human_review_requests` (essay → review id) and, once the grade is applied, `human_review_outcomes` (the study points); the essay
text is sent to Assessment and never logged.

## Create a review

Learning calls Assessment with the learner's own internal JWT after validating that the essay belongs to the current
learner and is already `GRADED`. Access credit consumption remains a separate call authenticated with the learner bearer token.

### `POST /internal/assessments/human-reviews`

```json
{
  "requestId": "8a8ead2e-91cc-42a0-a981-4f7f475f0b2b",
  "learnerId": "c26f2b10-d777-4888-ad68-6a51def59e01",
  "sourceSubmissionId": "9d272143-3d16-4ed8-ad24-f641eab4f906",
  "source": "PRACTICE",
  "task": "TASK_2",
  "promptSnapshot": {"stem": "Some people believe...", "images": [{"url": "https://cdn.example/chart.png", "altText": "Bar chart"}]},
  "essay": "The essay text submitted by the learner.",
  "rubric": {"code": "IELTS_WRITING_TASK_2", "version": 1, "criteria": []},
  "examinerId": "5b1f0c6e-3d0a-4a43-9c0e-0f1d9a7d2c11"
}
```

`promptSnapshot.images` is optional: the chart images of the prompt (Task 1) the learner saw, each `{url, altText?}`, so the
examiner reads the essay against the same chart. Learning sends it only when the prompt has images; an entry without a `url`
is ignored. Reviews created before this field existed have no images.

For `WRITING` `TASK_1`/`TASK_2` from `LESSON` or `PRACTICE`, Learning may also send
`promptSnapshot.taskPoints: [{"code":"<knowledge-point UUID>","criterion":"Name and description"}]`.
These are the first four distinct valid points in the stored prompt's order, selected by `EssayKnowledgeJudge.taskPoints`;
points missing from the catalog are omitted. Free writing is excluded even when its prompt has a question id and attached
knowledge points: it sends only the rubric, receives band criteria and feedback, and records no mastery. Missing task
points do not render a task-point block. The field is omitted when no point can be described. Assessment rejects
empty, duplicate, malformed or more than four entries, and rejects this field for SHORT, Speaking and test/mock reviews.
The snapshot's wording is frozen for the examiner and the learner's result.

The examiner's `GET /api/assessments/grading-jobs/{id}/essay` includes the same optional `taskPoints`.
`POST /api/assessments/grading-jobs/{id}/human-review` must then include
`taskPoints: [{"code":"<knowledge-point UUID>","judgment":"PASS|FAIL"}]`, exactly once for each snapshot code.
Missing, extra, repeated or invalid judgments return 400 with a Vietnamese message. Reviews without snapshot points
reject a non-null `taskPoints` field and retain their existing completion shape. Bands and rubric criteria remain required.
Draft payloads may contain incomplete task judgments. Completion stores judgments in snapshot order so a retry with
the same judgments in another order is idempotent; changing a completed judgment conflicts.
Learner review responses from Assessment and Learning include optional
`taskPoints: [{"code":"<knowledge-point UUID>","judgment":"PASS|FAIL","criterion":"Frozen wording"}]` once DONE.
This is separate from the SHORT `checklist`; task point judgments do not determine the displayed overall band.

Exactly one of `examinerId` and `systemReason` is required. `examinerId` is the examiner the learner chose. For these paid requests, Assessment asks User Service whether that user is an active
examiner who accepts submissions and checks that the examiner has not yet received `dailyLimit` submissions today.
Otherwise nothing is created and the answer is `409` with code `EXAMINER_UNAVAILABLE` and `details.reason`
`NOT_ACCEPTING`, `FULL` or `OVERDUE_BACKLOG` (the examiner has 5 or more open jobs already late, see below);
`503 USER_SERVICE_UNAVAILABLE` when User Service cannot be reached (the request is not accepted without the check). Repeating a `requestId` that already made a review returns it without the check.

The review always belongs to the authenticated learner (the JWT subject). `learnerId` is optional and only checked: a
value that differs from the JWT subject returns `403`.

`source` is `LESSON`, `PRACTICE` or `TEST` (Assessment itself also creates reviews with source `MOCK` for a mock exam, see [mock-exam-v1](mock-exam-v1.md); this route does not accept `MOCK`); `task` is `TASK_1`, `TASK_2` or `SHORT` (see [Short writing reviews](#short-writing-reviews)). `requestId` is the idempotency key. Repeating it
with the same payload returns the same review ID. Reusing it with another payload, or requesting a second review for the
same `sourceSubmissionId`, returns `409`. Assessment creates an independent submission and queues a `HUMAN` job with
reason `HUMAN_CREDIT` for that examiner. The submission appears only in that examiner's queue, with its source and
rubric; it has no attempt or result ID.

When `systemReason` is supplied, it must be `LLM_FAILED`, `LLM_QUOTA` or `LLM_NOT_CONFIGURED`.
Assessment's local services also accept `COURSE_GATE_POLICY`; that reason is not accepted over this internal HTTP route.
These requests create a standalone HUMAN review in the shared pool, with the given reason and null
`requested_examiner_id` / `requested_at`. They do not check examiner availability, consume credits, or emit a
notification addressed to a chosen examiner. A retry with a changed reason conflicts. Source `TEST` Speaking reviews
validate recording keys against the learner's `speaking/{learnerId}/` folder, as mock exam reviews do.

```json
{
  "requestId": "8a8ead2e-91cc-42a0-a981-4f7f475f0b2b",
  "reviewSubmissionId": "19d211e9-c99b-4dd7-bf2d-612fc728d5a4",
  "status": "PENDING"
}
```

## Read a review

### `GET /internal/assessments/human-reviews/{reviewSubmissionId}`

```json
{
  "reviewSubmissionId": "19d211e9-c99b-4dd7-bf2d-612fc728d5a4",
  "examinerId": "5b1f0c6e-3d0a-4a43-9c0e-0f1d9a7d2c11",
  "status": "DONE",
  "band": 6.5,
  "criteria": [
    {"criterion": "taskResponse", "band": 6.5, "comment": "The position is clear."},
    {"criterion": "coherence", "band": 6.0, "comment": "Progression is clear."},
    {"criterion": "lexical", "band": 6.5, "comment": "Vocabulary is appropriate."},
    {"criterion": "grammar", "band": 7.0, "comment": "Sentences are accurate."}
  ],
  "errorCodes": ["LINKER_MISUSE"],
  "feedback": "Develop the main position further.",
  "annotations": [
    {"excerpt": "However, the", "start": 120, "end": 132, "errorCode": "LINKER_MISUSE", "suggestion": "Use \"In addition\" here."},
    {"excerpt": "have rose", "start": 812, "end": 821, "suggestion": "have risen"}
  ]
}
```

`annotations` is omitted when the examiner marked no error. Each entry quotes the essay: `start` and `end` are UTF-16
offsets (the indexes of a Java or JavaScript string), `end` exclusive, and `excerpt` is the text between them.
`suggestion` is the examiner's own wording.

An error code is shown to the learner only while its entry in the error-type catalogue is `APPROVED`. A code still in
review is left out of `errorCodes` and of each annotation (the second entry above has no `errorCode`); the examiner's
`excerpt` and `suggestion` stay. When Content cannot be reached, no code is shown and the review is still returned.

Only the authenticated learner can read their review; another learner's review answers `404`, as an unknown id does.

Pending response uses `status: "PENDING"` with grade fields omitted; a cancelled one uses `status: "CANCELLED"`, also with
no grade. A `DONE` response contains the examiner's overall
band, criteria, error codes, and feedback. `systemSent` distinguishes a system pool review from a credit request and is
passed through Learning to the learner. `examinerId` is the examiner the learner chose, or the actual assignee of a
completed system review (null while that review is pending); the learner reads that
examiner's name, photo, band and certificates from User Service. The examiner does not see the learner (below).

`studyPoints` is added to the `DONE` response (`[]` before the grade is applied): each point is either
`{kind: "ERROR_CODE", errorCode, count, knowledgePointId, code, name, practiceKnowledgePointId?, reviewItemId?}` (a marked error,
on its grammar point) or `{kind: "CRITERION", criterionCode, band, knowledgePointId, code, name, practiceKnowledgePointId?, reviewItemId?}`
(a weak criterion). `reviewItemId` is present when the point has an optional review to study; `practiceKnowledgePointId` when free practice
is available. Only approved error codes appear. The review gates nothing: Practice status and gate results do not change.

## Choosing and replacing the examiner

Credit requests wait for one named examiner, and no other examiner sees them. Legacy attempt jobs without a chosen
examiner still require learner choice. System reviews use the shared queue described below.

A system pool job has `grading_mode='HUMAN'`, a non-null `human_review_submission_id`, null `requested_examiner_id`,
and reason `LLM_FAILED`, `LLM_QUOTA`, `LLM_NOT_CONFIGURED` or `COURSE_GATE_POLICY`. Old jobs attached directly to an
attempt are not pool jobs. Open pool jobs appear as `IN_POOL` to the learner, with `canChoose=false`, `deadline=null`.
Eligible `LESSON`/`PRACTICE` pool jobs have `canCancel=true` and `cancelAt=createdAt + assessment.grading-pool.expiry-hours`
(default 96). TEST/MOCK pool jobs keep `canCancel=false` and `cancelAt=null`. Choosing/replacing the examiner or keeping
waiting returns 400 for any pool job; cancelling still returns 400 for TEST/MOCK pool jobs:
"Bài này do hệ thống gửi cho giáo viên, bạn không cần chọn giáo viên."

Any examiner may see and claim an unassigned pool job. A current holder retains access; another examiner can take over
only when the unfinished claim is older than 48 hours. A takeover clears the old draft, and the previous holder loses
read, draft and completion access. Only LESSON/PRACTICE pool jobs expire automatically after 96 hours or may be cancelled
early; all pool jobs remain excluded from chosen-examiner reminder, overdue and credit-refund processing.
Deleting the holder releases unfinished work to the pool.
The holder's dashboard includes these jobs, but they do not consume the chosen-examiner daily capacity.

Role `CUSTOMER`, own jobs only.

- `GET /api/assessments/grading-jobs/mine` — the learner's human grading jobs:
  `{ id, reviewSubmissionId, skill, source, state, examinerId, requestedAt, deadline, canChoose, changesLeft, createdAt,
  band, completedAt, canCancel, cancelAt, autoCancelled, keptWaiting }`.
  `cancelAt` is when an open Mentor review is closed if nobody grades it (`null` once the learner chose to keep waiting),
  `autoCancelled` is true when the system closed it and `keptWaiting` is true once the learner chose to keep waiting for a late
  examiner (see [`grading-expiry-v1.md`](grading-expiry-v1.md)).
  `systemSent` identifies a system pool review even after it is claimed or closed. `claimedAt` is the actual claim time,
  distinct from `requestedAt` (choosing a teacher is not a claim).
  `state` is `AWAITING_CHOICE` (no examiner yet), `IN_POOL` (system review), `WAITING`, `OVERDUE` (no result 48 hours after `requestedAt`),
  `COMPLETED`, `CANCELLED` (the learner gave the job up, see below) or `CLOSED`. `deadline` is `requestedAt` + 48 hours;
  `changesLeft` starts at 2; `canCancel` is true for an `OVERDUE` chosen job with `changesLeft` 0, or an open eligible pool job.
- `POST /api/assessments/grading-jobs/{id}/keep-waiting` — no body; returns the updated job with `keptWaiting: true` and no
  `cancelAt`. The learner, told the examiner is late, keeps waiting for them; the review is then not closed for lack of an
  answer. Allowed while the job is open, has an examiner and is `OVERDUE`; repeating it changes nothing. Replacing the examiner
  clears it. Errors: `404` (not the caller's job), `409` when the job was cancelled, is already graded, or is not late yet.
- `POST /api/assessments/grading-jobs/{id}/examiner` — body `{ "examinerId": "…" }`; returns the updated job. Allowed
  when the state is `AWAITING_CHOICE`, or `OVERDUE` with `changesLeft > 0`. The whole attempt moves to the new examiner
  (one examiner grades all the open jobs of an attempt) and their 48 hours start again. Errors: `404` (not the
  caller's job), `409 EXAMINER_UNAVAILABLE` (full or not accepting), `409 EXAMINER_CHANGE_NOT_ALLOWED` with
  `details.reason` `NOT_OVERDUE`, `LIMIT_REACHED` or `SAME_EXAMINER`, `409` when grading already finished.
- `POST /internal/assessments/human-reviews/{reviewSubmissionId}/cancel` — the learner gives up a late review whose examiner
  can no longer be changed, or an open LESSON/PRACTICE fallback pool review at any time (called by Learning with the learner's token). The job becomes `CANCELLED`: nobody can claim,
  draft or complete it afterwards (a completion attempt answers `409`), and an unfinished draft is dropped. Answers the review
  with `status` `CANCELLED`; repeating it answers the same. Errors: `404` (not the learner's), `409
  GRADING_CANCEL_NOT_ALLOWED` with `details.reason` `NOT_OVERDUE` or `CHANGES_LEFT`, `409` when the examiner already graded
  it (the grade stays and nothing is cancelled). Giving points or credit back is Learning's step, below.
- `POST /api/learning/examiner-reviews/{reviewSubmissionId}/cancel` — role `CUSTOMER`. Fallback reviews follow the point-refund
  and failed-state path above. For a chosen-examiner review, Learning finds the learner's essay of
  that review, asks Assessment to cancel, then calls Access to refund the credit of that essay (both are idempotent, so after a
  failure the learner repeats the call and what already happened is not repeated). Answers the review with status
  `CANCELLED`. Errors: `404 NO_HUMAN_REVIEW`, `409 REVIEW_CANCEL_NOT_ALLOWED` (not late yet, or a change is left), `409
  HUMAN_GRADING_CONFLICT` (graded meanwhile), `503` when Access or Assessment cannot be reached. A cancelled review reads as
  `status` `CANCELLED` at `GET /api/learning/writing-submissions/{id}/human-review`, no longer blocks the same prompt
  (`EXAMINER_REVIEW_PENDING`), and asking the Mentor again for that same essay answers `409 REVIEW_CANCELLED`: the learner
  sends the essay again as a new one, which spends a new credit. Learning also marks the request closed: an essay of a
  lesson's writing block sent straight to an examiner no longer finishes its block, which is taken back (with the lesson's
  completion it had made) unless another essay keeps it done ([`lesson-writing-v1`](lesson-writing-v1.md)). A review closed by
  Assessment after 48 hours without a grader is treated the same ([`grading-expiry-v1`](grading-expiry-v1.md)).

The flow of one job, from the moment the learner chooses the examiner:

0. **At once**: Assessment tells the **examiner** that a learner chose them (see
   [`grading-requested-v1.md`](grading-requested-v1.md)); the bell lights up and the queue and dashboard load the job without
   a reload.
1. **36 hours** without a result: Assessment reminds the **examiner** once that the job will be late in 12 hours (see
   [`grading-due-soon-v1.md`](grading-due-soon-v1.md)).
2. **48 hours**: the job becomes `OVERDUE`. Assessment announces it once to the **learner** through the notification service
   (see [`grading-overdue-v1.md`](grading-overdue-v1.md)). The late examiner is not told again.
3. The learner has two choices: **keep waiting** for the same examiner (`POST …/{id}/keep-waiting`: the job stays with them,
   can still be graded, and is never closed for lack of an answer) or **ask for another examiner** with `POST …/{id}/examiner`, at most twice and without another credit. The job
   then goes to the examiner the learner picked, not to a shared queue, and the 36 and 48 hours start again.
   Once both changes are used and the job is late again, the learner may instead **cancel** it and take the credit back
   (`POST /api/learning/examiner-reviews/{reviewSubmissionId}/cancel`, above).
3b. **The learner does nothing** (no new examiner, no "keep waiting", no cancel): a Mentor review is not left open for ever.
   **48 hours after the late notice** Assessment
   closes it (`CANCELLED`, `autoCancelled`): it leaves the examiner's queue, the learner is told, and Access gives the credit
   back. Exam attempts are not closed this way. See [`grading-expiry-v1.md`](grading-expiry-v1.md).
4. **Done**: when the examiner finishes, Assessment tells the **learner** (see
   [`grading-completed-v1.md`](grading-completed-v1.md)); the bell opens the list of graded essays, and each essay shows the
   comments and the marked errors.

`reviewSubmissionId` in the `mine` answer is the review id Learning returns for a Practice or Lesson essay
(`GET /api/learning/writing-submissions/{id}/human-review`), so the learner's essay page finds its job; it is `null` for
jobs of an exam attempt.

Speaking recordings referenced by any open human review are excluded from the 90-day retention purge. Once the review
finishes, normal age-based cleanup applies. Account deletion still removes the learner's recordings.

## Examiner completion

`GET /api/assessments/grading-jobs` accepts optional `q` to search the job ID before pagination and total counting. The value is trimmed, case-insensitive and literal (including `%`/`_`), with an optional leading `#` removed. It searches only jobs the caller is already allowed to see and does not search learner identities or submitted content. Empty `q` preserves the existing list.

`GET /api/assessments/grading-jobs` returns the caller's queue: the open jobs whose chosen examiner is the caller,
plus eligible pool jobs (unassigned, held by the caller, or with an unfinished claim older than 48 hours)
(administrators are not granted this endpoint). It does not include the learner's identity. `POST
/api/assessments/grading-jobs/{jobId}/claim` starts the job, and only the chosen examiner may claim it
(`409 JOB_ALREADY_CLAIMED` for anyone else, also for a job nobody was chosen for); `GET /api/assessments/grading-jobs/{jobId}/essay` returns its prompt, `images` (the prompt's chart, empty when it has none), essay, task, source, and rubric without
learner identity. The chosen-examiner restriction does not apply to pool jobs. Only the examiner who claimed it can submit the grade. Sampled quality-check jobs (reason
`QA_SAMPLE`) have no chosen examiner and keep their separate rule: any examiner may claim one after it has waited 24 hours.

An examiner takes at most `dailyLimit` new submissions a day (30 by default, the same for every examiner: `app.user.examiner.daily-limit` of User Service; no role can change it).
The limit is one number for all of the examiner's work, Writing and Speaking together: 20 Writing jobs leave room for 10
Speaking jobs, and neither kind has a quota of its own. A day runs from midnight to midnight in `Asia/Ho_Chi_Minh` (`assessment.examiner.day-timezone`). Every human job handed to
the examiner that day counts, finished or not, from the moment the learner chose them (a job given to someone else
after it was late counts for the new examiner from then on, and stops counting for the old one). Once the limit is
reached, choosing that examiner answers `409 EXAMINER_UNAVAILABLE` with `details.reason` `FULL`, and the learner chooses
another examiner. Jobs already held stay with the examiner. An examiner can also stop accepting new submissions.

An examiner with **5 or more open jobs already late** (chosen 48 hours ago or more, not graded) takes no new submission
either, whatever the day's count: choosing them answers `409 EXAMINER_UNAVAILABLE` with `details.reason` `OVERDUE_BACKLOG`.
It is temporary and needs nobody to lift it: once they grade enough for fewer than 5 to remain late, they can be chosen
again. Their late jobs stay with them and can still be graded; the learners who wait for them keep the choices above. The
limit is `ExaminerAssignmentPolicy.MAX_OVERDUE_OPEN`.

### Which examiners can still be chosen

`GET /api/assessments/examiners/availability?ids=<id>,<id>…` — role `CUSTOMER`, 1 to 50 ids (the ones listed by
`GET /api/users/examiners`). Answers `[{ "examinerId": "…", "full": true, "backlog": false }]`: `full` is true when the
examiner cannot take another submission now (reached today's limit, stopped accepting, or `backlog`); `backlog` is true when
the reason is the late jobs above, so the list can word it "temporarily not taking new submissions". Unknown ids are left
out. The limit itself is not shown. The learner's list greys out the examiners who cannot take one; the check at choosing
time stays the one that counts.

### The examiner's own numbers

`GET /api/assessments/examiners/me/summary` — role `EXAMINER`, for the examiner's dashboard and queue header. Answers

```json
{ "queued": 6, "processing": 2, "dueSoon": 3, "overdue": 1, "completedToday": 3, "completedThisWeek": 11, "receivedToday": 7, "dailyLimit": 30, "overdueLimit": 5 }
```

Only jobs learners chose this examiner for count; quality-assurance samples do not. `queued` and `processing` are the
open jobs by state; `dueSoon` are open jobs chosen at least 36 and less than 48 hours ago (the examiner was reminded);
`overdue` are open jobs chosen 48 hours ago or more. `receivedToday` is what the daily limit counts
(jobs chosen today, graded or not). `completedToday` and `completedThisWeek` use the job's completion time; a day starts
at midnight and a week on Monday, in `assessment.examiner.day-timezone` (default `Asia/Ho_Chi_Minh`, the same zone as the
limit). `dailyLimit` comes from User Service and is `null` when it cannot be reached; the other numbers are still right.
`overdueLimit` is the number of late jobs from which learners cannot choose the examiner (5): with `overdue` at or above it,
the dashboard tells the examiner why and that grading some late jobs opens it again.

### `POST /api/assessments/grading-jobs/{jobId}/human-review`

Role: `EXAMINER`. Overall and criterion bands are IELTS half-bands from 0 through 9.

Writing Task 1/Task 2 completion requires exactly four distinct `criteria[].criterion` names:
`taskResponse`, `coherence`, `lexical`, `grammar`. These are the names Learning maps to its rubric knowledge points
(`TA`/`TR`, `CC`, `LR`, `GRA`); the rubric codes themselves are not accepted as HTTP criterion names.
Unknown, duplicate, missing or null criteria return 400 with a Vietnamese message before the grade or any completion
event is written. SHORT retains its checklist and Speaking retains `FC`, `LR`, `GRA`, `PR`.
Saved drafts may remain incomplete; existing completed grades are not rewritten.

```json
{
  "band": 6.5,
  "criteria": [
    {"criterion": "taskResponse", "band": 6.5, "comment": "The position is clear."},
    {"criterion": "coherence", "band": 6.0, "comment": "Progression is clear."},
    {"criterion": "lexical", "band": 6.5, "comment": "Vocabulary is appropriate."},
    {"criterion": "grammar", "band": 7.0, "comment": "Sentences are accurate."}
  ],
  "errorCodes": ["LINKER_MISUSE", "TENSE"],
  "feedback": "Develop the main position further.",
  "annotations": [
    {"excerpt": "have rose", "start": 812, "end": 821, "errorCode": "TENSE", "suggestion": "have risen"}
  ]
}
```

`annotations` is optional, at most 200 entries. For each entry `excerpt` must be at most 500 characters and equal the
essay between `start` and `end` (`0 <= start < end <= essay length`, UTF-16 offsets), `suggestion` at most 1000.
Every code in `errorCodes` and `annotations` must be an active code of the error-type catalogue, reviewed or not
(`422 UNKNOWN_ERROR_CODE` otherwise); the review status only decides what a learner is shown. A range that does not
quote the essay answers `400`. Nothing is stored when any check fails.

Response: `204 No Content`. Repeating the identical grade (annotations included) is idempotent; a different grade after
completion returns `409`.

### Draft

An examiner who claimed the job can keep an unfinished review. Roles: `EXAMINER`, `ADMIN`.

- `PUT /api/assessments/grading-jobs/{jobId}/human-review/draft` — body: a JSON object, any shape up to 200 KB
  (normally the fields of the grade above, any of them missing). `204`. The first draft sets the review `IN_REVIEW`.
  Replaces the previous draft. `403` when the caller did not claim the job, `404` when it is not a standalone review,
  `409` once it is completed, `400` when the body is not an object or is too large.
- `GET /api/assessments/grading-jobs/{jobId}/human-review/draft` — `200` `{ "payload": {…}, "savedAt": "…" }`, or `204`
  when no draft was saved. Same `403` and `404`.

The draft is never returned to the learner, is removed when the review is completed, and is dropped when another
examiner takes over an expired claim. The strict checks above run only on completion.

### Reading again what the examiner graded

Role `EXAMINER`. An examiner can always read what they finished; nobody else can, and the learner is never named.

- `GET /api/assessments/examiners/me/completed?page=0&size=20&q=` (size 1 to 100, else `400`) — the jobs this examiner
  finished, newest first (optional `q` searches job ID with the same normalization as the open queue; rows and totals are filtered before pagination within the caller's own completed jobs): `{ content: [{ jobId, source, skill, task, band, completedAt }], page, size, totalElements }`. Only
  standalone reviews (Practice, Lesson) with a grade are listed; QA samples are not.
- `GET /api/assessments/examiners/me/completed/{jobId}` — one finished review with what it was about: `{ jobId, source,
  skill, task, prompt, images, essay, band, criteria, errorCodes, feedback, annotations, completedAt }`. Unlike the learner's read,
  `errorCodes` and each annotation's `errorCode` are all there (the examiner may record any active code). `404` when the job
  is another examiner's, is not finished, or has no grade.

The admin screen shows them under the tab "Đã chấm" of the queue, in a block on the dashboard, and in a read-only page.

These `/internal/assessments/...` endpoints require the gateway-signed internal service JWT. If a request has already
consumed a credit but Assessment cannot create the review, Learning calls the Access refund endpoint documented in
[`admin-area-v1.md`](admin-area-v1.md).

## Short writing reviews

A short writing answer (`task` `SHORT`) is judged against the checklist of its prompt, not on a rubric and not with a band. The flow
is the same as for any Writing review (credit, examiner chosen by the learner, one queue entry, blind to the learner).

**Request.** `POST /internal/assessments/human-reviews` with `"task": "SHORT"` and **no** `rubric` (Content has no rubric for short
writing). The checklist travels in the prompt snapshot, at least one item, each with a distinct non-blank `code` and a `criterion`:

```json
{
  "requestId": "8a8ead2e-91cc-42a0-a981-4f7f475f0b2b",
  "sourceSubmissionId": "9d272143-3d16-4ed8-ad24-f641eab4f906",
  "source": "LESSON",
  "task": "SHORT",
  "promptSnapshot": {"stem": "Describe the main trend.",
                     "checklist": [{"code": "OV_TREND", "criterion": "States the overall trend"},
                                   {"code": "DATA_FIG", "criterion": "Quotes a figure"}]},
  "essay": "The chart shows that sales rose sharply.",
  "examinerId": "5b1f0c6e-3d0a-4a43-9c0e-0f1d9a7d2c11"
}
```

A `SHORT` request without a usable checklist is `400`; any other task without a `rubric` is `400`. The checklist items carry no knowledge
point: Learning keeps those with the essay and never sends them.

**What the examiner reads.** `GET /api/assessments/grading-jobs/{jobId}/essay` answers `task` `SHORT`, no rubric and
`checklist: [{code, criterion}]` in the order requested (the field is left out for every other task). The chart facts and the model answer
of the prompt are not sent.

**Completion.** `POST /api/assessments/grading-jobs/{jobId}/human-review` takes the checklist instead of the bands:

```json
{
  "errorCodes": ["LINKER_MISUSE"],
  "feedback": "Optional comment.",
  "annotations": [],
  "checklist": [{"code": "OV_TREND", "judgment": "PASS"}, {"code": "DATA_FIG", "judgment": "FAIL"}]
}
```

- `checklist` is the only field that tells a short review from the others. `judgment` is `PASS` or `FAIL` (`400` otherwise). Every item of
  the review must be judged **exactly once**: a missing, repeated or unknown `code` answers `422 CHECKLIST_INCOMPLETE` with
  `details.expectedCodes` (the review's codes, comma separated). The order the examiner sends is free; Assessment stores them in the
  order of the checklist.
- `band` and `criteria` must not be sent (`400`); `feedback` is optional; `speakingDetail` is not allowed. `errorCodes` is required (it
  may be `[]`) and `annotations` work as for any essay; the same catalogue checks apply.
- A banded review (Task 1, Task 2, Speaking) that sends a `checklist` is `400`, and one without `band`, `criteria` and `feedback` is `400`.
- Repeating the identical review is idempotent (`204`, nothing is announced twice); a different one after completion is `409`.

**What the learner reads.** `GET /internal/assessments/human-reviews/{id}` for a `DONE` short review has `checklist: [{code, judgment}]`
and no `band` and no `criteria` (both are left out, as for a pending review); `errorCodes`, `annotations` and `feedback` (when written) are
as above. Learning passes `checklist` on in `GET /api/learning/writing-submissions/{id}/human-review`, next to the study points, and
adds the wording of each item and whether it is required: `checklist: [{code, judgment, criterion, required}]`. `criterion` is read from the checklist of the prompt Learning
kept with the essay (no call to Assessment or Content) and is `null` when that prompt has no item with the same `code`. The field is
still left out for every other review.

**Applied to mastery.** The completion announces `assessment.human-review-completed.v1` with the optional `checklist`
([`human-review-completed-v1.md`](human-review-completed-v1.md)).

**Not listed.** A short review has no band, so it is not part of the examiner's finished list
(`GET /api/assessments/examiners/me/completed`) nor of the band history built from it.

## Speaking reviews

A review can be for a Speaking practice answer. The flow is the same (credit, examiner chosen by the learner, one queue
entry, blind to the learner); what differs is the content.

`POST /internal/assessments/human-reviews` takes `"skill": "SPEAKING"` (`"WRITING"` when left out, so every Writing
request is unchanged). A Speaking request has **no** `task` and **no** `essay`; it has `recordings` instead, one entry per
answered question, in the order they were given (at most 60):

```json
{
  "requestId": "8a8ead2e-91cc-42a0-a981-4f7f475f0b2b",
  "sourceSubmissionId": "9d272143-3d16-4ed8-ad24-f641eab4f906",
  "source": "PRACTICE",
  "skill": "SPEAKING",
  "promptSnapshot": {"stem": "Part 1: Hometown"},
  "rubric": {"code": "IELTS_SPEAKING", "version": 3, "criteria": []},
  "recordings": [
    {"partNo": 1, "questionNo": 1, "question": "Do you work or study?",
     "objectKey": "practice/{learnerId}/2026-12-02_{submissionId}/part1_q01_ab12cd34.wav", "durationMs": 12000}
  ],
  "examinerId": "5b1f0c6e-3d0a-4a43-9c0e-0f1d9a7d2c11"
}
```

A request that mixes the two shapes (a Speaking request with an essay or task, a Writing request with recordings, or no
recordings for Speaking) answers `400`. Every `objectKey` must be a safe object key inside the authenticated learner's own
folder `practice/{learnerId}/` of the speaking bucket (the bucket Learning stores practice recordings in, so
`LEARNING_SPEAKING_BUCKET` and `ASSESSMENT_SPEAKING_BUCKET` must name the same bucket); any other key answers `400` and
nothing is created. The job is queued with skill `SPEAKING`, and `GradingRequestedV1.skill` is `SPEAKING`.
Idempotency, the examiner checks and the `409` answers are exactly those of a Writing review; the stored payload includes the
skill and recordings, so reusing a `requestId` for a different payload is still a `409`.

For the examiner:

- `GET /api/assessments/grading-jobs/{jobId}/essay` answers `skill: "SPEAKING"`, `essay: null` and
  `recordings: [{index, partNo, questionNo, question, durationMs}]`. The storage key is never in the answer; `index` is the
  position in the list.
- `GET /api/assessments/grading-jobs/{jobId}/recordings/{index}/url` (role `EXAMINER`) answers `{url, expiresInSeconds}`: a
  signed download URL valid for `assessment.speaking.recording-url-ttl-seconds` (default 900). Only the examiner who holds the
  job gets it (`403` for any other, also before the job is claimed). The URL is neither stored nor logged.
- `POST /api/assessments/grading-jobs/{jobId}/human-review` for a Speaking job takes exactly the four criteria `FC`, `LR`,
  `GRA` and `PR`, each once (`400` otherwise), and no `annotations` (there is no text to mark). `errorCodes` may be empty; every code
  in it must start with `SPK_` (`400` otherwise) and be an active code of the catalogue (`422 UNKNOWN_ERROR_CODE`). A Writing
  review in turn refuses any `SPK_` code, in `errorCodes` or in an annotation (`400`): the catalogue shares its categories between
  the skills, and a Speaking code is evidence against a Speaking trap point.
  Repeating the identical grade is idempotent, as for Writing.

A finished Speaking review announces `GradingCompleted` with skill `SPEAKING` to the learner, and also sends
`HumanReviewCompleted.v1` (criteria `FC`, `LR`, `GRA`, `PR` with their bands, `errorCodes` the `SPK_` codes chosen, each counted
once), like a Writing review. Learning
counts it toward mastery only for an answer recorded inside a lesson's practice attempt (see
[`human-review-completed-v1.md`](human-review-completed-v1.md)); for any other Speaking answer it records nothing. The learner reads
the result through `GET /internal/assessments/human-reviews/{id}` (same shape as for Writing, `annotations` null). Cancelling works as
for Writing.

### What a Speaking examiner adds to the bands (`speakingDetail`)

`POST /api/assessments/grading-jobs/{jobId}/human-review` for a Speaking job takes an optional `speakingDetail` object (a Writing
job refuses it with `400`); every part of it is optional. A recording is named by its position `recordingIndex` in the list the
examiner reads (`GET .../essay`); an index the review does not have answers `400` and nothing is stored.

```json
{
  "notes": [
    {"recordingIndex": 0, "atMs": 4200, "category": "PRONUNCIATION", "note": "Âm cuối bị nuốt.", "suggestion": "Đọc rõ /d/ ở worked."}
  ],
  "questions": [
    {"recordingIndex": 1, "comment": "Trả lời ngắn.", "modelAnswerAudio": "model-answer/0b1f…/9c2e….webm"}
  ],
  "summary": {"strengths": "Tự tin.", "fixFirst": ["Mở rộng câu trả lời", "Đọc rõ âm cuối"], "nextBand": "Thêm lý do và ví dụ cho mỗi câu."}
}
```

- `notes` (at most 60): a note pinned to a moment `atMs` (milliseconds from the start of that recording). `category` is one of
  `FLUENCY`, `VOCABULARY`, `GRAMMAR`, `PRONUNCIATION`; `note` is required (at most 500 characters), `suggestion` is optional (at most 500).
- `questions` (at most 60): per question, a short `comment` (at most 1000) and `modelAnswerAudio`, the key returned by the model-answer
  upload below: the examiner's own recording of a better way to say it. A key that is not one this examiner uploaded answers `400`.
  The earlier text field `modelAnswer` is no longer accepted (it is ignored) and is not shown to learners; reviews finished before
  keep it in storage but Learning's clients no longer display it.
- `summary`: `strengths` (at most 1500), `fixFirst` (at most 3 entries of at most 300 characters) and `nextBand` (at most 1500).

### Model answers recorded by the examiner

- `POST /api/assessments/grading-jobs/{jobId}/model-answers` (role `EXAMINER`, multipart field `file`: `audio/webm`, `audio/mp4` or
  `audio/ogg`, at most 3 MB; the client stops a take at 60 seconds) stores one take and answers `201`
  `{mediaReference, contentType, sizeBytes}`; `mediaReference` is the key to put in `questions[].modelAnswerAudio`. Only the examiner
  who holds a Speaking job may upload (`403` otherwise). The key is `model-answer/{examinerId}/{uuid}.{ext}` in the speaking bucket;
  Gateway rate limit tier `upload`.
- `GET /api/assessments/grading-jobs/{jobId}/model-answer-url?key=…` (role `EXAMINER`, holder of the job) answers `{url, expiresInSeconds}`
  to play back one of their own takes (`404` for any other key).
- `GET /internal/assessments/human-reviews/{id}/model-answers/{index}/url` (the learner's bearer) answers `{url, expiresInSeconds}` for
  question `index` of the learner's own `DONE` review; `404` when the examiner recorded none for it or the file is past its retention.
- Files are deleted after `assessment.speaking.retention-days` (default 90) from upload, like the learner's own recordings, whether or
  not a review kept them (table `human_review_model_answers`, migration V33). After that the learner has the notes but not the audio.

It is stored with the review (`human_review_submissions.speaking_detail`) and returned as `speakingDetail` by
`GET /internal/assessments/human-reviews/{id}` once the review is `DONE`; Learning passes it on unchanged in
`GET /api/learning/speaking-practice/submissions/{id}/human-review`. A review completed without it has none. Repeating the identical
grade, detail included, is idempotent; a different detail after completion is a `409`. A body that is not valid JSON or has an
unknown category answers `400`. The draft (`PUT .../human-review/draft`) takes the same object under the same key.
