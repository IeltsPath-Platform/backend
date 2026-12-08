# Assessment grading v1

Updated: 2026-12-09. Base path `/api/assessments`. Identity comes from the verified
internal JWT. All queue and grading endpoints require `EXAMINER`.
Customer submission/job creation and owner-only job lookup keep their existing contracts.

## Blind examiner queue

| Method | Path | Behavior |
| --- | --- | --- |
| GET | `/grading-jobs?mode=HUMAN&status=QUEUED&page=0&size=20` | Oldest first, stable tie break by job id. `page >= 0`, `size` 1–100. Only HUMAN mode. Status: QUEUED, PROCESSING, COMPLETED, FAILED, CANCELLED. |
| POST | `/grading-jobs/{id}/claim` | Returns the assigned queue entry. Existing live claim or unavailable terminal job: 409, `code: JOB_ALREADY_CLAIMED`. Missing/non-human id: 404. |
| GET | `/grading-jobs/{id}/essay` | Only the assigned examiner; otherwise 403. Missing/non-human job: 404. |

List response: `{content: [...], page, size, totalElements}`. Each entry contains
`id`, `submissionId`, `attemptId`, `attemptItemId`, `attemptType`, `source`, `skill`,
`task`, `status`, `reason`, `assignedExaminerId`, `claimedAt`, `createdAt`,
`waitSeconds`, `overdue`, and `systemSent`. Attempt fields may be null for standalone submissions.
For attempt jobs, `source` is the attempt type; standalone review jobs use `LESSON`
or `PRACTICE`, `MOCK`, `TEST`. Timestamps use ISO-8601 UTC. Reason is COURSE_GATE_POLICY,
LLM_FAILED, LLM_QUOTA, LLM_NOT_CONFIGURED, HUMAN_CREDIT, or QA_SAMPLE. QA_SAMPLE
jobs use the QA review routes in [admin-area-v1](admin-area-v1.md#examiner-quality-review).

A claim remains QUEUED until finalization, so the default queue shows its assignee.
A job a learner chose an examiner for can be claimed only by that examiner
([`human-review-v1`](human-review-v1.md)); the learner may replace
the examiner once the job is late, which drops the previous claim and unfinished review.
After **more than 24 hours**, an unfinished claim on a `QA_SAMPLE` job can be replaced
by another examiner. Reading/saving/finalizing uses the current assignee. Claims and
result writes lock the same job rows.

Because result finalization covers the whole attempt, claiming an essay also claims
the other unassigned/expired HUMAN jobs of that attempt. A live claim held by another
examiner blocks the claim. This keeps one examiner responsible for the attempt.
Standalone jobs are claimed individually.

Standalone system reviews (`human_review_submission_id` set, no requested examiner, reason `LLM_FAILED`, `LLM_QUOTA`,
`LLM_NOT_CONFIGURED` or `COURSE_GATE_POLICY`) use a shared pool and return `systemSent=true`. Both list rows and total
counts include only unassigned pool jobs, the caller's own claims, and unfinished claims older than 48 hours. Claiming
changes only the assignee and claim time; it never sets the requested examiner. Concurrent claims have one winner.
Taking over a claim clears the previous draft and revokes the previous holder's access. Paid requests and QA samples
keep their existing rules. The examiner dashboard also counts pool jobs held by the caller.

Essay response: `{jobId, attemptId, attemptItemId, prompt, essay, task, rubric, source}`.
`prompt` is the snapshotted Content stem (standalone: submission stem). `source` is
the attempt type for attempt jobs, or `LESSON`/`PRACTICE`/`MOCK`/`TEST` for standalone reviews.
`rubric` is the stored rubric snapshot for a standalone review; it is currently
`null` for regular attempt jobs. The response contains no answer snapshot. The stored
AI job records the rubric and shared template version as `prompt_version` in the form
`<rubricCode>@<rubricVersion>+tpl<templateVersion>`.
Queue, claim and essay responses never include LLM bands, criteria, feedback or raw
job entities. They also never include the answer snapshot.

## Grading and finalization

The legacy attempt endpoints remain for existing attached jobs and manual regrades. New course-test reviews use the
standalone review endpoints described in [human-review-v1](human-review-v1.md):

The existing endpoints remain:

1. `POST /grading/attempts/{attemptId}/results` opens a DRAFT, optional `{overallBand}`.
2. `PUT /grading/results/{resultId}/details` saves the examiner's item scores,
   skill scores, error codes, KP judgments and overall band.
3. `POST /grading/results/{resultId}/finalize` completes a fully graded result and
   writes `AssessmentCompleted.v2` to the outbox in the same transaction.

Queued essays require the assigned examiner for every step. For each submitted
COURSE_GATE writing essay, put its explicit band in the existing JSON **string**
`itemResults[].feedbackSnapshot`; overall attempt band and item points are separate:

```json
{
  "overallBand": 6.5,
  "itemResults": [{
    "attemptItemId": "00000000-0000-4000-8000-000000000001",
    "score": 1,
    "maxScore": 1,
    "correct": true,
    "feedbackSnapshot": "{\"band\":6.5,\"criteria\":[{\"code\":\"TR\",\"band\":6.5}]}"
  }]
}
```

Band must be numeric 0–9 in half-band steps. Missing/invalid essay band blocks
finalization with 400; result, queue and comparisons remain uncommitted. Rubric
criteria are stored as supplied; rubric validation is deferred. Error codes must
exist in the active catalog or saving returns 422 `UNKNOWN_ERROR_CODE`.
Every item still requires score/maxScore; finalization is idempotent for an already
completed result version. A regrade opens another result version and reopens its
completed HUMAN jobs as unassigned QUEUED jobs that still belong to the examiner the
learner chose. That examiner claims the attempt again before reading essays or saving
details; no other examiner can take the regrade, as there is no shared queue.
Learners cannot modify course result details through the legacy owner route.

## Course essay policy and comparisons

On submission, each nonblank COURSE_GATE essay queues an AI preview and a standalone `TEST` review with reason
`COURSE_GATE_POLICY`. Any examiner can claim it through the shared pool. LLM completion cannot finalize the course
result. Each teacher band passes the essay when it meets the frozen `passBand`; objective items retain deterministic
grading. Blank essays earn zero immediately and create neither AI nor examiner work.

TOPIC_GATE and OFFICIAL_PRACTICE essays enter the same pool on AI failure, missing configuration or quota exhaustion.
A first `partial` result contains only graded items; it may contain none. Completion of all reviews creates one new
full version, preserving the first completion time. Pending essays never receive a fabricated zero. Course tests wait
for all reviews before producing a completed result. Placement and mock behavior is unchanged.

Each submitted essay has one comparison row keyed by submission id. Actual LLM
completion upserts band, criteria and the applied prompt version; examiner
finalization upserts explicit essay band, criteria, catalog error codes and examiner
identity/time, using the actual assigned submission even if another submission
was sent later. Either order preserves the other half. A grader-supplied essay band
also records comparisons when a non-course attempt is manually regraded.

When the LLM fails or is unavailable, examiner finalization remains possible and
`llm_*` stays null. No default band is invented to fill a comparison. A placement
fallback band is not recorded as an actual LLM grade. Comparisons are internal;
no comparison-reading endpoint is exposed to examiners.

## Learner result while an examiner is pending

`GET /attempts/{id}/result` keeps owner checks and adds `awaitingExaminer: boolean`.
Each item may include `examinerReview: {status: "PENDING" | "DONE", band, criteria, feedback}`; pending bands,
criteria and feedback are null. A done review's `criteria` contains `{criterion, band, comment}` entries.
Absent reviews are omitted. Only graded items contribute to score/maxScore; clients must hide the interim percentage
and pass/fail labels while awaiting an examiner. An essay-only partial result is not a 0% failure.
The existing nullable `percent` in Assessment practice history is null for a partial result, including an empty one;
the latest complete version restores it. Band statistics receive no interim `skill_scores` for these tests.

Solutions are available for OFFICIAL_PRACTICE, or when no examiner is pending and percent is at least 70.
Without a completed result, an owned attempt with an open review returns 404 with
`details.code = RESULT_PENDING_EXAMINER` and “Bài đã nộp và đang chờ giáo viên chấm. Kết quả hiện khi chấm xong.”
Starting COURSE_GATE for the same learner/package version while an earlier course review is open returns 409 with
`details.code = COURSE_TEST_PENDING` and “Bài thi cuối khóa trước đang chờ giáo viên chấm. Bạn xem kết quả khi chấm xong.”

The recovery scheduler converts legacy open attached HUMAN jobs with the four system reasons to standalone reviews,
including previously chosen examiners. Blank essays receive zero. Old jobs become CANCELLED without an event; old
result drafts are retained and completion writes a new version. Unsupported attempt types are logged and untouched.

## Provisional learner feedback

`GET /attempts/{id}/provisional-feedback` is owner-only and COURSE_GATE-only (404
for another learner or another attempt type):

```json
{
  "pendingExaminer": true,
  "message": "Đang chờ giám khảo. Nhận xét tạm thời, chưa phải kết quả chính thức.",
  "essays": [{"attemptItemId": "...", "summary": "...", "comments": ["..."], "focus": ["..."]}]
}
```

Only text from completed LLM feedback's summary, criteria comments and focus is
projected. Band fields, scores and raw JSON are excluded. Before LLM completion or
after a model failure, essays may be empty. After examiner finalization,
`pendingExaminer` is false and the message explains the comments remain provisional.
The normal learner result endpoint continues to return only completed results.

## AI rubric evaluation and activation (removed)

The AI evaluation routes (`/api/assessments/admin/ai-gold-essays`, `/ai-gold-essays/import-comparisons`, `/ai-evaluations`,
`/ai-prompt-activations`), the internal `GET /internal/assessments/ai-prompt-activations` lookup and the `assessment.ai-eval.*`
settings no longer exist; they answer `404`. Both essay graders read Content's `ACTIVE` rubric when they grade, so a rubric
made active takes effect on the next grading and no prompt version is pinned. The tables `ai_gold_essays`, `ai_eval_runs`,
`ai_eval_items`, `ai_eval_daily_usage` and `ai_prompt_activations` are kept but unused. V39 seeded both tasks as `ACTIVE`, with
`source_note` identifying them as AI drafts that have not been reviewed by an IELTS expert.

## Placement grading and retakes

Placement grading is automatic. Listening and Reading use the existing raw-score-to-band tables. Writing uses graded
submitted essays, with Task 2 weighted twice as much as Task 1. An omitted essay contributes 0; if a submitted essay
does not receive a grade, Writing is omitted from the result and `partial` is true. Speaking is omitted unless
`assessment.placement.speaking-band` is configured; no default Speaking score is added.

The overall band is the mean of the available skill bands rounded to a half band, then capped by the package pool:
`BAND_0_3` → 3.0, `BAND_3_5` → 5.0, `BAND_5_9` → 9.0. The completed result and
`AssessmentCompleted.v2.data.overall_band` contain the capped band. `GET /attempts/{id}/placement-result` also returns
`pool`, `ceiling`, `reachedCeiling` and `partial`, alongside skill bands and report sections. Placement attempts are
limited independently to three started attempts in a rolling 24-hour window; the fourth start is rejected with HTTP
429 `PLACEMENT_LIMIT_REACHED`. See [placement-retake-v1](placement-retake-v1.md) for assignment, cancellation and quota
behavior.
