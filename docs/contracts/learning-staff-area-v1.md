# Learning staff area v1

The Learning side of the staff area: anomaly flags and the Examiner work queue. The
Assessment and Access side (examiner quality review, paid human grading) is in [admin-area-v1.md](admin-area-v1.md).
Learning keeps ids only; names of courses, knowledge points and users come from Content, User and Access, and the
frontend joins them.

Role: `EXAMINER` works the `EXAMINER` queue. Content authors have no work queue and no statistics read here: the queue,
the question statistics and the tree quality numbers they once had were removed. `GET` and `PATCH` of work items answer
`403` to `CONTENT_AUTHOR`. Old rows of that queue stay in `work_items` and are never loaded.

There is no staff endpoint for reading a learner's data by a user ID. Learners use the self-scoped report and score
endpoints documented in [learner-report-v1](learner-report-v1.md) and [course-score-v1](course-score-v1.md).

## Anomaly flags

Checked for a learner right after their question events commit, in a separate transaction (a failure never affects the
submission). A kind already flagged for the learner in the last 24 hours is not raised again.

| Kind | Rule (defaults, `learning.flags.*`) |
| --- | --- |
| `TOO_FAST_HIGH_SCORE` | In one day, at least 10 graded answers with a duration, median duration under 3000 ms and accuracy at least 90%. |
| `BURST_SUBMISSIONS` | More than 30 events in 10 minutes. |
| `DUPLICATE_ESSAY` | A lesson essay whose normalised text (whitespace removed, lower case) has the SHA-256 of an essay of another learner. |
| `INACTIVE` | A learner who is taking a course and whose last answer is 3 days old or more (`learning.flags.inactive-days`). Opened by a daily job (`learning.flags.inactive-enabled`, `inactive-initial-delay`, `inactive-interval`), not by an answer. At most one open `INACTIVE` flag per learner. |

An open `INACTIVE` flag is dismissed automatically, in the transaction of the answer, when the learner answers again. It then
appears in the `EXAMINER` queue as a `LEARNER_FLAG` work item like any other flag while it is open.

`PATCH /api/learning/admin/flags/{id}` (`EXAMINER`): `{ "status": "CONFIRMED" | "DISMISSED", "note": "…" }`;
records the reviewer. `422 INVALID_FLAG_STATUS` for `OPEN`, `404` when unknown.

## Work queue

`GET /api/learning/admin/work-items?queue=&status=&kind=&q=&page=&size=`: the `EXAMINER` queue (`queue`, when given, can only be
`EXAMINER`; any other value is rejected), one status (`OPEN`, `IN_PROGRESS`, `DONE`, or `ACTIVE` for any unfinished item) and one kind (a value of the table below,
otherwise `400`). `page` is zero-based; `size` defaults to 25 and must be 1–100. The response is `{ "content": [...], "page": 0, "size": 25, "totalElements": 0, "totalPages": 0 }`. Rows and matching totals are filtered in the database and ordered by `created_at`, then `id`. Invalid pagination parameters return HTTP 400 with a Vietnamese message. Listing first adds items for new
work, and a scheduled round does the same every 3 hours (`learning.work-items.sync-interval`, first run after
`sync-initial-delay`, off with `sync-enabled=false`); only one service instance runs a round at a time. Each source becomes
at most one item (`UNIQUE (kind, subject)`) and finished work is never reopened.

| Kind | Queue | Source |
| --- | --- | --- |
| `MID_COURSE_REMEDIATION`, `POST_COURSE_REMEDIATION` | EXAMINER | remediation flags with reviews still pending |
| `LEARNER_FLAG` | EXAMINER | open learner flags |
| `AI_RESULT_REPORT` | EXAMINER | a learner's report of an AI grading result ([ai-result-report-v1](ai-result-report-v1.md)) |

`q` optionally matches a literal substring of the work-item ID or `subjectRef` (report ID), ignoring surrounding whitespace and case. The database applies it to both rows and totals before pagination, together with queue/status/kind. It does not search learner identifiers or report contents. Blank `q` leaves the existing list unchanged.

Each listed item keeps its fields (`subjectRef`, `detail`, …) and gains `subject`, which describes what the item is about.
It is `null` except for `AI_RESULT_REPORT`, where it is
`{"type":"AI_RESULT_REPORT","id","subjectType","reason","dueAt"}`, read from the item itself. Listing never calls another
service. `PATCH` still returns the item without `subject`.

`PATCH /api/learning/admin/work-items/{id}`: `{ "status", "action", "result", "note", "noteVisibleToLearner" }`, all
optional. Taking an item sets the assignee; `OPEN` clears it. A note shown to the learner needs text and an item about a
learner (`422 NOTE_REQUIRED`, `422 NO_LEARNER`). `404` when the item is not in the `EXAMINER` queue.

`GET /api/learning/notes` (`CUSTOMER`): the notes staff chose to show the caller, newest first.

## Activity statistics (`ADMIN`)

`GET /api/learning/admin/activity-stats?from=2026-09-01&to=2026-09-30` (ISO dates, both ends included). Activity means an
answer in the question event log, not a login. Every day and week is in Vietnam time (`Asia/Ho_Chi_Minh`; UTC before
2026-12-07), including `from` and `to`. `weekStart` is the instant of that Monday midnight, so it reads as Sunday 17:00 UTC.

```json
{ "from": "2026-09-01", "to": "2026-09-30",
  "daily": [{ "day": "2026-09-01", "dau": 42, "wau": 120, "mau": 310 }],
  "retention": [{ "weekStart": "2026-08-30T17:00:00Z", "size": 55, "week1": 0.42, "week2": 0.31, "week4": 0.2,
                  "week8": null }] }
```

- `dau`, `wau`, `mau`: distinct learners with an answer that day, in the 7 days up to and including it, and in the 30 days up
  to and including it.
- `retention`: one entry per weekly cohort that starts in the range. A cohort is the learners whose first answer ever fell in
  that week (weeks start on Monday, Vietnam time). `weekN` (N = 1, 2, 4, 8) is the share of the cohort that answered during the 168
  hours that start N weeks after the cohort week, and is `null` while that week has not ended, so it is never shown as a
  false zero.
- `400 INVALID_RANGE` when `to` is before `from`, `400 RANGE_TOO_LONG` for more than 180 days.

## Work-item cursor search

`GET /api/learning/admin/work-items/search` adds the five-field [admin cursor contract](admin-search-v1.md) to the existing EXAMINER work-item scope. Common defaults: size 20 (1–50), includeTotal false; sort CREATED_ASC or CREATED_DESC, default CREATED_ASC, tied by ID.

`queue` is omitted/blank or EXAMINER only. `status` is omitted/blank (all), ACTIVE (not DONE), OPEN, IN_PROGRESS or DONE. `kind` is omitted/blank or MID_COURSE_REMEDIATION, POST_COURSE_REMEDIATION, LEARNER_FLAG, AI_RESULT_REPORT. Literal q matches item ID or subjectRef, never learner identity or report content. Filtering and totals precede continuation; subject metadata is resolved only for the returned batch without remote calls. The search retains existing work synchronization. Invalid search parameters return 400, including binding errors; the legacy endpoint's error behavior is unchanged. Ownership, claim, resolution, notes and learner reads retain their contracts.
