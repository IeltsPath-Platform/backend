# AI result report v1

A learner reports an AI grading result (wrong score, wrong feedback, offensive content). An examiner accepts or
dismisses the report. Learning owns reports. Google Play requires in-app reporting of AI-generated content.

## Subjects

| `subjectType` | `subjectId` | AI grading | Points refunded on accept | Evidence dropped on accept |
| --- | --- | --- | --- | --- |
| `WRITING_SUBMISSION` | writing submission id (`lesson_writing_submissions.id`; lesson essay, revision, short writing answer (`task` `SHORT`), Practice essay, free writing) | Learning `EssayGrader` | `point_cost` when > 0 and `debit_ledger_entry_id` is set | lesson essay / revision / short answer: `lesson_writing` evidence of the submission; the prompt is also released (`writing_counted_prompts`) when this essay was the one that counted for it, so the next essay on the prompt counts. Practice essay: evidence of that question in the attempt (`practice_set`, `error_trap`), and the same prompt release; free writing: none. Practice essays are not used in the IELTS 6.0 Writing course |
| `SPEAKING_SUBMISSION` | speaking submission id (`speaking_submissions.id`; free Speaking, Practice Speaking) | Learning `SpeakingGrader` | as above | Practice Speaking: evidence of that question in the attempt (`lesson_speaking`, `error_trap`); free Speaking: none |
| `ASSESSMENT_ESSAY` | `attemptItemId` of an essay Learning graded for Assessment (`essay_grading_jobs`; placement, topic test, course test, official practice) | Learning `EssayGrader` | never (free) | `assessment` evidence of that essay item; placement has none |
| `PLACEMENT_SPEAKING` | placement attempt id (`placement_speaking_jobs.attempt_id`; the Speaking part of a placement test, graded for Assessment) | Learning `SpeakingGrader` | never (free) | none: the placement test writes no learning evidence |

Evidence and reviews change only when the examiner accepts with `fault = SCORE` (below). A report never changes the band, the test score, topic completion, course score, placement band, XP, streak, quests,
badges or a Practice pass. Mastery profiles of the learner are rebuilt after evidence is dropped. Reviews created by the
reported grading:

- optional reviews still pending (`WRITING_CRITERION`, `SPEAKING_CRITERION`, and `ERROR_PATTERN` from its trap
  evidence) become `CANCELLED`, a status that counts neither as done nor as skipped;
- blocking `PRACTICE` reviews of that Practice attempt for the knowledge points of the reported question stay
  `PENDING` but stop blocking, the same way a review unblocks after repeated failed sets;
- reviews already done or skipped are left as they are.

Only a result graded by AI and visible to the learner can be reported (status `GRADED`; for `ASSESSMENT_ESSAY`, a
completed Learning grading job; for `PLACEMENT_SPEAKING`, a placement Speaking job in status `GRADED` with a result). One report per subject, ever.

## Learner API (role `CUSTOMER`)

`POST /api/learning/ai-result-reports`

```json
{ "subjectType": "WRITING_SUBMISSION", "subjectId": "<uuid>", "reason": "WRONG_SCORE", "note": "optional, <= 1000 chars" }
```

`reason`: `OFFENSIVE`, `WRONG_SCORE`, `WRONG_FEEDBACK`, `OTHER`. `note` is required when `reason` is `OTHER`.

`201` returns the report view below. Errors (Vietnamese `message`, stable `details.code`):

| Status | `details.code` | When |
| --- | --- | --- |
| 400 | — | validation (unknown type/reason, note too long, missing note for `OTHER`) |
| 404 | `AI_RESULT_NOT_FOUND` | subject missing or not the caller's |
| 409 | `AI_RESULT_NOT_REPORTABLE` | not graded yet, or not graded by AI |
| 409 | `AI_RESULT_ALREADY_REPORTED` | a report exists for the subject; `details.reportId` holds it |
| 409 | `AI_RESULT_TOO_OLD` | the result was graded more than `max-age-days` ago |
| 429 | `AI_RESULT_REPORT_LIMIT` | the learner already sent `daily-limit` reports in the last 24 hours |

Limits (`learning.ai-result-report.*`): `daily-limit` 5 reports per learner in a rolling 24 hours, every report sent
counting whatever its status; `max-age-days` 30, measured from the grading time of the result. Messages: "Bạn đã gửi 5
báo cáo trong 24 giờ qua. Hãy thử lại sau." and "Chỉ báo cáo được kết quả chấm trong 30 ngày gần đây."

`GET /api/learning/ai-result-reports?subjectType=...&subjectId=...` returns the caller's report view for the subject,
or `404` with `AI_RESULT_REPORT_NOT_FOUND` when none.

`GET /api/learning/ai-result-reports/mine?page=0&size=20` lists the caller's reports, newest first: `{items, page, size,
hasNext}`, each item the report view plus `attemptId` (the assessment attempt for `ASSESSMENT_ESSAY`, the placement attempt for `PLACEMENT_SPEAKING`, else null) and `promptPreview` (at most 160 characters of the question or the test title, as
the submission history shows it) so the list needs no other call. `size` 1–50, default 20.

Report view:

```json
{
  "id": "<uuid>",
  "subjectType": "WRITING_SUBMISSION",
  "subjectId": "<uuid>",
  "reason": "WRONG_SCORE",
  "note": "...",
  "status": "PENDING | ACCEPTED | DISMISSED",
  "fault": "SCORE | FEEDBACK, null unless ACCEPTED",
  "resolutionNote": "examiner note shown to the learner, null while pending",
  "refundedPoints": 3,
  "createdAt": "...",
  "resolvedAt": null,
  "dueAt": "..."
}
```

`refundedPoints` is the amount queued for refund on accept (0 when nothing was charged or on dismiss). `dueAt` is when an
examiner should have answered: `createdAt` plus `learning.ai-result-report.response-hours` (72) at the time the report was
sent, kept with the report so a later change of the setting does not move it (reports sent before it existed got 72
hours). Passing it changes nothing but how the report is shown: no automatic decision, no refund.

## Staff API (role `EXAMINER`)

Each new report adds a work item of kind `AI_RESULT_REPORT` to the `EXAMINER` queue (`subject_ref` = report id), so it
appears in `GET /api/learning/admin/work-items`. Resolving the report marks the work item `DONE`. Its `subject` is
`{ "type": "AI_RESULT_REPORT", "id": <report id>, "subjectType", "reason", "dueAt" }` (`dueAt` null on items made
before reports had a deadline); its `detail` JSON carries the same `subjectType`, `reason` and `dueAt`. The queue lists
items oldest first, which is also the order of their deadlines.

`GET /api/learning/admin/ai-result-reports/{id}` returns the report view plus `learnerId`, `question` (the prompt),
`text` (the learner's essay or speaking transcript), `overallBand` and `result` (the AI result as stored: criteria and
feedback) for review.

A work item of kind `AI_RESULT_REPORT` cannot be set to `DONE` through `PATCH /admin/work-items/{id}` (409
`AI_RESULT_REPORT_NOT_DECIDED`): only the resolution closes it. Like the endpoint's other errors, the body is
`{ "detail": "<Vietnamese message>", "code": "AI_RESULT_REPORT_NOT_DECIDED" }`.

`POST /api/learning/admin/ai-result-reports/{id}/resolution`

```json
{ "decision": "ACCEPT", "fault": "SCORE", "note": "required, <= 1000 chars, shown to the learner" }
```

`decision`: `ACCEPT` or `DISMISS`. `fault` is required with `ACCEPT` and absent with `DISMISS`:

- `SCORE`: the AI score is wrong. Refund, drop the evidence, handle the reviews (below).
- `FEEDBACK`: the score is right, only the feedback is wrong or unsuitable. Refund only; evidence, mastery and reviews
  stay as they are.

`200` returns the report view. `409` `AI_RESULT_REPORT_RESOLVED` if already resolved. The learner's reason is only a hint;
the examiner decides the fault.

Accept, in one transaction under the learner's advisory lock: for `SCORE` drop the evidence, rebuild the learner's mastery
profiles and handle the reviews. Each kind of result takes back its own rows by the reference that wrote them: a lesson
essay and the essay of a Writing criterion review by the essay and the knowledge point, a Practice answer by the
attempt's submit request and question, an Assessment essay by the result version and item. The review essay's prompt
claim is released too, so the learner's next essay on that prompt counts; for both faults, when points were charged, queue a refund in `reward_grants` (reason
`AI_GRADING_REFUND`, grant id = UUIDv5 of the report id, `referenceId` = the debit ledger entry id). The refund reaches
Access over `learning.points` like every other grant (`access-points-v1.md`).

## Event: `AiResultReportCreated.v1`

Learning writes it to the same outbox in the transaction that creates the report, so the examiners can be alerted.
Record `com.ieltspath.events.learning.AiResultReportCreatedV1`, routing key `AiResultReportCreated.v1` on
`learning.events` (`LearningMessaging.AI_RESULT_REPORT_CREATED_ROUTING_KEY`). It does not carry the learner's note.

```json
{ "eventId": "<UUIDv5 of the report id>", "reportId": "<uuid>", "userId": "<learner>",
  "subjectType": "SPEAKING_SUBMISSION", "reason": "WRONG_SCORE",
  "createdAt": "2026-12-02T08:00:00Z", "dueAt": "2026-12-05T08:00:00Z" }
```

Notification consumes it on `notification.learning-ai-result-report-created.v1` (with `….retry` and `….dlq`; declared only
when learning mail is configured). The same contract checks as below apply: unreadable, a message id that is not
`eventId`, another routing key, an unknown `subjectType` or `reason`, or `dueAt` not after `createdAt` go to the DLQ. It
keeps the report in `ai_report_alerts` (no learner id, no note), idempotent on `reportId`; the email consumer of
`AiResultReportResolved.v1` closes the row, whichever event arrives first.

**Examiner digest.** Every hour (`notification.mail.ai-report-digest-interval`, default `PT1H`) Notification reads the
ids of all active examiners from user-service (`GET /internal/users/examiner-ids`, see
[`user-internal-v1.md`](user-internal-v1.md)) and mails each of them the template `examiner-ai-reports`:

- new reports since the last digest, oldest first, at most 10 lines ("Writing · Điểm chưa đúng · 2 giờ trước") plus
  "Và N báo cáo khác", and how many open reports are past `dueAt`; one digest per examiner per hour;
- when nothing is new but reports are overdue, one reminder per examiner per day (Vietnam date), so reminders do not
  use up the daily mail cap;
- a report decided before any digest named it is never mailed; examiners who switched learning mail off get none;
- user-service unreachable: the run sends nothing and marks nothing, the reports wait for the next run.

## Event: `AiResultReportResolved.v1`

Learning writes it to its outbox (`placement_speaking_outbox`, the Learning event outbox) in the same transaction as the
resolution and relays it with publisher confirm (AGENTS.md §3.9). Record `com.ieltspath.events.learning.AiResultReportResolvedV1`,
constants in `LearningMessaging`: topic exchange `learning.events`, routing key `AiResultReportResolved.v1`. `fault` is
null on a dismissal; `resolvedAt` is an ISO-8601 string. Payload:

```json
{ "eventId": "<UUIDv5 of the report id>", "reportId": "<uuid>", "userId": "<learner>",
  "subjectType": "WRITING_SUBMISSION", "subjectId": "<uuid>", "attemptId": "<uuid, ASSESSMENT_ESSAY and PLACEMENT_SPEAKING only, else null>",
  "status": "ACCEPTED", "fault": "SCORE", "refundedPoints": 3, "resolutionNote": "<examiner note>",
  "resolvedAt": "2026-12-02T09:30:00Z" }
```

Notification owns its queues, retry queues and DLQs, and is idempotent on `eventId`. A message that cannot be read, breaks
this contract (a missing id, an unknown `subjectType`, `status` other than `ACCEPTED`/`DISMISSED`, `ACCEPTED` without a
`fault` or `DISMISSED` with one, negative `refundedPoints`, a message id that is not `eventId`, another routing key) or is
still failing after 5 retries (30 seconds apart) goes to the DLQ, and nothing is stored or mailed for it. Each consumer
acknowledges only after it has written.

| Consumer | Queue | Retry queue | DLQ |
| --- | --- | --- | --- |
| Inbox item and push | `notification.ai-result-report-resolved.v1` | `….retry` | `….dlq` |
| Email (declared only when learning mail is configured, like the other learning mails) | `notification.learning-ai-result-report-resolved.v1` | `….retry` | `….dlq` |

Both queues are bound to `learning.events` with routing key `AiResultReportResolved.v1`. For each event Notification:

- adds one inbox item for the learner (web notification list, WebSocket push and, when enabled, FCM push). The item type is
  `learning.ai-result-report-resolved.v1` (the naming of the other types, `<service>.<event>.v<version>`); the learner can
  switch it off in notification preferences (on by default) and then gets no inbox item and no push, but still the email.
  `actorId` is the learner, `createdAt` is `resolvedAt`, `postId`, `commentId` and `gradingJobId` are null.
  `GET /api/notifications` returns three more fields on every item, null for every other type:

  | Field | Value |
  | --- | --- |
  | `title` | "Giáo viên đã phản hồi báo cáo kết quả AI" |
  | `body` | accepted + `SCORE`: "AI chấm sai điểm, đã hoàn N point." (only "AI chấm sai điểm." when `refundedPoints` is 0); accepted + `FEEDBACK`: "Nhận xét của AI chưa phù hợp, đã hoàn N point." (only "Nhận xét của AI chưa phù hợp." when 0); dismissed: "Kết quả AI được giữ nguyên." |
  | `data` | `{ "reportId", "subjectType", "subjectId", "attemptId" }`, the same values as the event (`attemptId` null unless `ASSESSMENT_ESSAY` or `PLACEMENT_SPEAKING`), so the client opens the result |

  The WebSocket push on `/user/queue/notifications` carries the usual fields plus `title`, `body` and `data`. The FCM push
  has a fixed title ("Giáo viên đã phản hồi báo cáo kết quả AI") and body ("Mở IELTSPath để xem phản hồi của giáo viên."),
  and its data carries `reportId`, `subjectType`, `subjectId` and, for an `ASSESSMENT_ESSAY` or a `PLACEMENT_SPEAKING`, `attemptId` (all strings), so a
  tap opens the reported result without going through the inbox.
  The examiner's note is not part of the inbox item;
- sends the learner one email through the learning-mail path (`LearningMailUseCase`): subject "Giáo viên đã phản hồi
  báo cáo kết quả AI của bạn", the outcome sentence above, the examiner's note and a link, built from
  `notification.mail.frontend-base-url`. The note is HTML-escaped in the HTML part and kept as written in the text part; a
  missing note leaves the note section out. The link is `/practice/writing/submissions/{subjectId}/result` for
  `WRITING_SUBMISSION`, `/practice/speaking/submissions/{subjectId}/result` for `SPEAKING_SUBMISSION`,
  `/learn/results/{attemptId}` for `ASSESSMENT_ESSAY`, `/placement/results/{subjectId}` for `PLACEMENT_SPEAKING`, and `/submission-history?tab=ai-reports` (the learner's list of
  reports) for an `ASSESSMENT_ESSAY` without `attemptId`. As for every learning mail, the learner's learning-mail switch
  applies (off: inbox item yes, email no), a learner without a stored address gets no email, the daily cap of 3
  non-security mails per learner applies, and one email is sent per `eventId` however often the event is delivered.

The examiner's note is learner-facing text written by staff. It is mailed as sent, not kept by Notification, and never
logged; the log lines of Notification carry only the error type of a failure.
