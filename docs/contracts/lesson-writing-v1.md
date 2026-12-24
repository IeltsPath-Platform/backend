# Lesson writing API v1

**Addition 2026-12-09:** submission responses and `latestSubmission` (also practice essay/recorded `latest`) include
`examinerFallbackAvailable:boolean`; see [examiner fallback](human-review-v1.md#examiner-fallback-after-an-ai-failure-approved-2026-12-09-fee-changed-2026-12-10).
An unconfigured grader saves `FAILED/LLM_UNAVAILABLE` before answering `503 GRADING_UNAVAILABLE`, including the saved
id in both the existing `submissionId` and additive `details.submissionId` (`details.code` is also present).
This applies to lesson, practice-set and free-writing submissions. The failed grading itself debits no point and consumes no daily grading quota; sending the essay to an examiner afterwards costs the points the AI grading would have.
A grading attempt that does not persist a grade returns its consumed daily quota once, including invalid grades and
claims abandoned while grading. Retrying preserves the stored essay; the client keeps the draft after failure.

**Addition 2026-12-10:** an unfinished LESSON/PRACTICE fallback send closes after configurable 96 hours or when its owner
cancels waiting. Learning refunds that send's points once, keeps the daily send counted, restores `FAILED` with its original
failure code and point cost, and removes its review mapping. AI retry (including Practice and free writing) then uses the
existing failed-submission path; another examiner send uses a new generation and fee. A finished review never refunds.
Long free-writing examiner requests omit `promptSnapshot.taskPoints`; lesson/course/practice-set requests keep them.

**Status: approved 2026-10-01.** Owner: Learning Service (`/api/learning`). Extends
[`lesson-learning-v1.md`](lesson-learning-v1.md) with Writing essay blocks: Task 2 and Task 1 Academic (added 2026-10-01).

**Implemented 2026-10-01** in `learning-service` (`SubmitLessonEssayUseCase`, `GetWritingSubmissionUseCase`, `EssayGrader`), Task 1 and Task 2 alike.
In `latestSubmission`, `overallBand` and `passed` are `null` unless the submission is `GRADED`, so a withheld grade is
never visible. `failureCode` values: `LLM_UNAVAILABLE`, `INVALID_GRADE`, `INVALID_PROMPT`, `DAILY_LIMIT_REACHED`,
`GRADING_ABANDONED`. A resend of a `FAILED` `requestId` grades the essay text stored with it, not a new text.

Band scores are an **estimate** produced by an LLM against the public IELTS band descriptors. They are not an official
IELTS result.

## Essay blocks inside a lesson

Content marks an `EXERCISE` block that holds exactly one `ESSAY` question with `blockKind = "ESSAY"`
([`learning-content-internal-v1.md`](learning-content-internal-v1.md)). Learning Service applies these rules on top of
`lesson-learning-v1`:

- `GET /lessons/{id}` returns an essay block as
  `{blockId, blockType: "EXERCISE", blockKind: "ESSAY", sortOrder, question: {questionVersionId, stem, task, minWords, passBand, images}, latestSubmission, sampleAnswer?}`.
  `images` is `[{mediaUrl, altText}]` in Content `sortOrder` (empty for Task 2). Clients render it only through `<img src>`, never as inline SVG, because `mediaUrl` may be a `data:image/svg+xml` URI. `chartFacts` is never returned.
  `latestSubmission` is `{id, status, overallBand, passed}` of the learner's newest submission for the block, or `null`.
  `sampleAnswer` (the Content `explanation`) is present only after the learner has passed the block. `answerSpec` is
  never returned. Auto-graded blocks gain `blockKind: "EXERCISE"` and are otherwise unchanged.
- A lesson is complete when every block with `blockKind = "EXERCISE"` has passed **and** every essay block (any task,
  `SHORT` included) is **done**. An essay block is done when
  the learner has an essay on it that is `GRADED` (passed or not), or one `AWAITING_EXAMINER` whose examiner review request
  is stored and not closed ([`human-review-v1`](human-review-v1.md)). `GRADING`, `PAYMENT_PENDING`, `FAILED`, and an essay
  waiting for an examiner without a stored request do not make a block done; free writing and practice essays never do.
  A lesson of only essay blocks ("Viết cả bài") completes as soon as they are done, with no call to
  `POST /lessons/{id}/complete`. A lesson with neither an exercise nor an essay block uses `POST /lessons/{id}/complete`.
  A done essay block is recorded as passed in the learner's progress (like an exercise block). A lesson already completed
  keeps its completion; its essay blocks change nothing.
- `POST /lessons/{id}/complete` → 409 `LESSON_HAS_EXERCISES` while the lesson has an exercise block, and 409
  `LESSON_HAS_WRITING` while any essay block is not done.
- What completes a lesson (an exercise submission, an essay graded, an essay sent to an examiner, `POST …/complete`) is one
  rule. Opening a lesson (`GET /lessons/{id}`) also records an essay block that is done but missing from the progress and
  completes the lesson when nothing else is missing, so a completion that failed midway is made good.
- Content is never asked while a database transaction is open: what completing the lesson needs (the lesson, the lessons
  of its topic, the lesson's Practice sets) is read first, including when the grading job settles a Premium essay. If
  Content does not answer then, the grade or the review request is kept and the block is recorded the next time the lesson
  is opened.
- `POST /lessons/{id}/exercises/{blockId}/submissions` on an essay block → 409 `ESSAY_BLOCK`.
- Lesson gates (`REVIEW_REQUIRED`, `TOPIC_LOCKED`, `LESSON_LOCKED`) apply to essay submissions exactly as to exercises.

## Course practice essays (2026-10-20)

Practice sets are not attached to the IELTS 6.0 Writing lessons; this section applies to the other courses.

The open attempt returned by `POST /api/learning/lessons/{lessonId}/practice-attempts` and
`GET /api/learning/practice-attempts/{attemptId}` contains essays in `sections[].essays`, alongside the section's
auto-graded questions. Each essay has `{questionVersionId, sortOrder, stem, task, minWords, passBand,
latestSubmission, guide, images}`. `guide` is learner-facing Markdown or null, separate from the grading explanation;
`images` is an ordered array of `{mediaUrl, altText}`, empty for a prompt with no attached image. URLs are validated
by Content and rendered as image sources. The response does not expose `chartFacts`, `answerSpec` or `explanation`.

Course Writing uses Introduction/Overview/Body 1/Body 2 for Task 1 and Introduction/Body 1/Body 2/Conclusion for Task 2.
The frontend joins non-empty parts with paragraph breaks and submits the same `{requestId, essayText}` payload to
`POST /api/learning/practice-attempts/{attemptId}/essays/{questionVersionId}/submissions`. Grading, charging and the
requirement to grade every essay before finishing the set are unchanged. The chart URLs are also frozen in the
submission's existing prompt snapshot. No timer is introduced; dictionary lookup remains available beside the editor.

Content V64 seeds the initial guides and four public Supabase chart references for the ten V63 course Writing tasks.
V66 adds paraphrasing and vocabulary guidance to those ten guides and clarifies Task 1 overview choices. V67 adds a
third W1 Task 1 table prompt and its fifth chart reference. Image upload is performed by the content owner; files and exact URLs are in
[course-writing-charts](../assets/course-writing-charts/README.md).

## Short writing (task `SHORT`, added 2026-12-07)

A short writing prompt is an `ESSAY` block whose question has `answerSpec.task = "SHORT"`
([`learning-content-internal-v1.md`](learning-content-internal-v1.md)). It runs through the same submit, grading, settle and
revision flow as any lesson essay, with these differences:

- `GET /lessons/{id}`: the `question` also has `format`, `maxWords` and `checklist: [{code, criterion}]`, which are left out for Task 1 and Task 2; `passBand` is `null`.
  The knowledge points behind the checklist are never returned.
- Word rules come from the prompt: `minWords` to `maxWords` words (`422 ESSAY_TOO_SHORT` / `ESSAY_TOO_LONG`) and at most
  `maxWords × 15` characters (and never more than `learning.writing.max-chars`). The global 50-word minimum applies to Task 1 and Task 2 only.
  Because the range depends on the prompt, it is checked once the lesson has been read; only an empty essay or one over `learning.writing.max-chars` is refused before that.
  A prompt whose spec is incomplete answers `503 ESSAY_PROMPT_INVALID`.
- Fees are unchanged: every AI grading, a revision included, costs `learning.writing.point-cost` (Premium: 0) and counts against the daily limit.
- Grading is one LLM request with `docs/contracts/essay-prompt-template-short-v1.txt` (`promptVersion` `SHORT_CHECKLIST@1+tplshort-v1`); it does not read the rubric.
  The learner's answer is sent inside `<essay>` with closing tags made harmless and the model is told to treat it as data. A reply that is not a JSON object whose `judgments` name at least one checklist code is `INVALID_GRADE` (no charge, same as an essay).
- Result (`GET /writing-submissions/{id}` and the submit response): `overallBand` is absent, `criteria` is `[]`, and the grade adds
  `checklist: [{code, knowledgePointId?, judgment: "PASS" | "FAIL" | "NOT_ASSESSED", excerpt?, reason?, fix?}]` (one entry per checklist item, in checklist order) and `rewrite` (the answer rewritten in English; absent when the model gave none or gave Vietnamese).
  `excerpt` is an exact part of the learner's answer. A judgment is changed to `NOT_ASSESSED` when its quotation is not in the answer, except a `FAIL` with no quotation and a reason: that item is missing altogether, so it stays `FAIL` without an `excerpt`. A judgment is also held to these rules: a `PASS` is changed when its quotation is whole-word text of the task, the checklist or the chart facts (case and spacing ignored) or has fewer than 3 words (a `FAIL` is never changed for these two); a `PASS` of a point the corrections show to be wrong is `NOT_ASSESSED`, and an unassessed item with such a correction is `FAIL`.
  `passed` is true when at least one item was assessed and every assessed item is `PASS`.
  `taskKnowledgePointJudgments` is the per-point result (all assessed items `PASS` gives `PASS`, any `FAIL` gives `FAIL`, none assessed gives `NOT_ASSESSED`, which is no evidence); a point it could not assess gets no mastery evidence, not the pass of the whole answer.
  `corrections` use every approved Writing error code. Band caps, next bands, criterion study points and task checks do not apply.
- `countsForMastery` (all essay results, added 2026-12-07): true when this essay holds the prompt that counts toward mastery, or when no essay does yet (so a first essay counts); false when an earlier essay already holds it or the prompt has no question id. Clients warn before a submit that will cost points but not count.
- Writing progress (`GET /writing/progress`) lists Task 1 and Task 2 only; a short answer is never part of it, and `task=SHORT` is `400 INVALID_TASK`.
- Examiner: a short answer can be reviewed by an examiner on every examiner path (a lesson review request, an essay sent straight to an examiner from a lesson, a practice essay or a free-writing essay sent to an examiner). The examiner judges each checklist item `PASS` or `FAIL`; there is no band and no rubric, so Learning never asks Content for a rubric for it. The review is created with `task` `SHORT` and the prompt's checklist items (`code`, `criterion`; never the knowledge point), see [`human-review-v1.md`](human-review-v1.md#short-writing-reviews). A short answer whose stored prompt has no checklist is `409 NOT_REVIEWABLE` on a review request, before any credit is spent. `GET /writing-submissions/{id}/human-review` returns `checklist: [{code, judgment, criterion}]` for a finished short review (left out for every other review); `criterion` is the wording of the item from the stored prompt, `null` when that prompt has no item with the code, and `band` is `null`. The result is applied to mastery per knowledge point on the same counting rule as the AI's checklist grade ([`human-review-completed-v1.md`](human-review-completed-v1.md#a-short-writing-review)); a failed item becomes a study point of kind `KNOWLEDGE_POINT`.

## `POST /lessons/{lessonId}/essays/{blockId}/submissions`

Request: `{"requestId":"<UUID>","essayText":"..."}`. Since 2026-11-29 the essay is graded **in the background**: the
request answers `{submissionId, status: "GRADING"}` and `WritingGradingJob` grades it with one LLM request for both
criterion bands and the judgments of the question's knowledge points (the same for practice essays, free writing and
revisions). The client reads `GET /writing-submissions/{id}` until the grade is there.

Order: request: validate input → look up `requestId` → load the lesson from Content → check the point balance → gate
check and record `GRADING` → answer. Job: daily grading limit → LLM grading → store the grade as `PAYMENT_PENDING`; with
nothing owed (Premium) it also records `GRADED` and the mastery evidence. Otherwise the learner's next read (or a resend)
debits the points and records `GRADED` and the evidence: Access lets only the learner debit their own wallet.

The job claims essays with `FOR UPDATE SKIP LOCKED` and a lease (`learning.writing.job.lease-seconds`, 120): an essay
whose job died is graded again, and one claimed `learning.writing.job.max-attempts` (2) times without an answer becomes
`FAILED` with `GRADING_ABANDONED`.

Response 200 of a graded essay (a resend after grading, or the read):

```json
{
  "submissionId":"…","status":"GRADED","task":"TASK_2","wordCount":312,
  "overallBand":6.5,"passed":true,
  "criteria":[
    {"code":"TR","band":6.5,"strengths":["…"],"improvements":["…"]},
    {"code":"CC","band":6.0,"strengths":["…"],"improvements":["…"],
     "knowledgePointJudgments":[{"knowledgePointId":"…","code":"DEMO_WRITING_LINKING",
       "name":"Từ nối và mạch lạc","judgment":"FAIL","excerpt":"…","reason":"Dùng từ nối phù hợp."}]},
    {"code":"LR","band":6.5,"strengths":["…"],"improvements":["…"]},
    {"code":"GRA","band":6.5,"strengths":["…"],"improvements":["…"]}
  ],
  "corrections":[{"excerpt":"peoples can save","suggestion":"people can save","category":"GRAMMAR","errorCode":"PLURAL_FORM"}],
  "studyPoints":[
    {"kind":"CRITERION","criterionCode":"CC","band":5.5,"knowledgePointId":"3c000000-0000-4000-8000-020000000003","code":"DEMO_WRITING_CRITERION_CC","name":"Mạch lạc và liên kết (CC)","title":"Mạch lạc và liên kết (CC)","reason":"Nối câu bằng từ nối đúng chức năng."},
    {"kind":"KNOWLEDGE_POINT","criterionCode":"CC","band":6.0,"knowledgePointId":"…","code":"DEMO_WRITING_LINKING","name":"Từ nối và mạch lạc","title":"Từ nối và mạch lạc","reason":"Dùng từ nối phù hợp.","excerpt":"…","practiceKnowledgePointId":"…"},
    {"kind":"AI","title":"Cohesive Devices","reason":"Dùng từ nối tự nhiên để liên kết câu và đoạn mạch lạc."}
  ],
  "summary":"…","pointsCharged":3,"sampleAnswer":"…"
}
```

- `criteria`: exactly `TR`, `CC`, `LR`, `GRA` for `TASK_2`, and `TA`, `CC`, `LR`, `GRA` for `TASK_1` (Task Achievement, judged against the question's `chartFacts`); each band is 0–9 in steps of 0.5; `strengths` and `improvements` hold at
  most 3 items of ≤ 300 characters.
- `overallBand` is computed by Learning Service, not taken from the LLM: the mean of the four bands rounded to the
  nearest half band, with .25 rounding up to .5 and .75 up to the next whole band.
- `corrections`: at most 10 with prompt template `v1`, at most `learning.writing.max-corrections` (default 30, range 1–50)
  with template `v2`; `excerpt` is an exact substring of the essay; `category` remains the broad category
  (`GRAMMAR`, `VOCABULARY`, `COHERENCE`, `TASK` or `OTHER`) and the additive `errorCode` identifies a matching active,
  human-approved Content error type. A correction with an unknown, inactive or unapproved `errorCode` is omitted.
  Each correction also carries `errorName`, `fixHint` and `severity` (1–3) copied from that error type when the grade
  is stored, and `practiceKnowledgePointId` with `practiceKnowledgePointCode` only when the error type maps to a knowledge point that has a practice set.
  These fields are absent (not null) on grades stored before they were added and are not backfilled.
- `model` is stored with the grade for audit (value of `LEARNING_LLM_MODEL`); the learner API does not return it.
- Quota: a grading that fails for a system reason (`LLM_UNAVAILABLE`, `AI_BUSY`, `RUBRIC_UNAVAILABLE`,
  `PROMPT_VERSION_UNAVAILABLE`) gives its daily grading unit back. `INVALID_GRADE` keeps the unit, because a malformed
  output may be caused by the essay itself.
- `bandLimits` (optional, present only when a cap lowered a band): `[{reason, criterion, cap, message}]`, the same shape
  as Speaking's `bandLimits` plus `criterion` (TA, TR, CC, GRA or LR). `reason` is `TOO_SHORT`, `OFF_TOPIC`, `T1_NO_OVERVIEW`,
  `PARTIAL_ANSWER`, `NO_POSITION`, `DENSE_GRAMMAR`, `DENSE_IMPEDING_GRAMMAR`, `DENSE_VOCABULARY`, `DENSE_COHERENCE`, `WRONG_DATA` or
  `WRONG_DATA_OVERVIEW`. A criterion lowered by a cap carries `limited: true`. Caps are off until
  `learning.writing.band-caps-enabled` is true and the thresholds are set; while off, responses carry neither field.
  The length rule needs only the essay. `T1_NO_OVERVIEW` fires when the second prompt template reports
  `hasOverview = false`; `PARTIAL_ANSWER` and `NO_POSITION` fire from the Task 2 checks below. Since 2026-11-29 `OFF_TOPIC`
  caps TR when those checks list at least one requirement and mark every one `NONE` (it then comes with
  `PARTIAL_ANSWER`, and the lower cap wins); it never fires on Task 1, where the wrong-data rules apply. The six density reasons are counted from the corrections of the grade, not by the model:
  `DENSE_GRAMMAR` and `DENSE_VOCABULARY` cap GRA and LR when the share of sentences with a grammar or a vocabulary error
  reaches `learning.writing.density.grammar-share` or `vocabulary-share`; `DENSE_COHERENCE` caps CC when the share of
  sentences with a coherence error (category `COHERENCE`: a wrong linking word, an unclear reference) reaches
  `coherence-share`; `DENSE_IMPEDING_GRAMMAR` caps GRA when the share of sentences with a grammar error that the
  model flagged `impedesMeaning: true` (the reader has to guess the meaning) reaches `impeding-grammar-share`; for
  Task 1, `WRONG_DATA` caps TA when the
  share of chart statements judged wrong reaches `wrong-data-share`, and `WRONG_DATA_OVERVIEW` caps it lower when the
  overview is also wrong. A correction that is only a suggestion is not counted. Each cap is set by a
  `learning.writing.density.*-band-cap` key and a blank cap switches its rule off. The shared configuration leaves
  `DENSE_GRAMMAR` off: grammar errors in most sentences also appear in band 5 essays whose meaning stays clear.
- `dataChecks` (Task 1, only for a grade made with the second prompt template; absent otherwise):
  `{wrong: [{excerpt, expected}], correctCount, hasOverview?, overviewAccurate?, hasPersonalOpinion?}`. `wrong` lists the
  sentences of the essay that contradict the chart; `expected` is a short Vietnamese statement of what the chart shows.
  Sentences judged right come back only as `correctCount`. A flag the model did not give is omitted. The chart facts
  themselves are never returned. A wrong figure also appears in `corrections` with the code `T1_DATA_MISREPORTED`. When the model gave no such entry, Learning adds one
whose `suggestion` is the sentence itself and whose `reason` is the `expected` statement. A `suggestion` that contains Vietnamese is emptied
(the correction keeps its excerpt and reason), so no Vietnamese text reaches a corrected essay. A `suggestion` is at most 600
characters and a criterion `comment` at most 300, both cut at a sentence end when one is near the limit.
- `taskChecks` (Task 2, same condition): `{questionParts: [{part, addressed, excerpt?}], position?: {required, stated,
  excerpt?, consistent?, conflictExcerpt?}, outline: [{role, mainIdea, developed, excerpt?}], partialAnswer, noPosition,
  inconsistentPosition, noConclusion}`. `addressed` is `FULL`, `PARTIAL` or `NONE`; `role` is `INTRODUCTION`, `BODY` or
  `CONCLUSION`. `questionParts` has at most 4 items and `outline` at most 8. The four flags are derived: `partialAnswer`
  when some part is not `FULL`; `noPosition` when the question asks for an opinion and the essay gives none;
  `noConclusion` only when an outline was returned and has no `CONCLUSION`. These checks add no evidence and no
  correction; they are shown to the learner and feed the band caps.
- `corrections[]` also carries `start` and `end` (the character range `[start, end)` of `excerpt` in `essayText`) and,
  from the second prompt template, `reason` (one Vietnamese sentence naming the broken rule) and `certainty` (`ERROR` or
  `SUGGESTION`; a missing value reads as `ERROR`). Each quotation takes the first occurrence that no earlier correction
  with the same quotation took; a quotation with no free occurrence has no `start`/`end`. Overlapping quotations of
  different corrections each keep their own range; the client decides which one to draw.
- `errorGroups` (absent when there are no errors): `[{errorCode, errorName, category, count, severity, fixHint,
  example?: {wrong, right}, practiceKnowledgePointId?}]`, worst first by `count x severity`, fallback codes (`*_OTHER`) last.
  Only `ERROR` corrections count; a `SUGGESTION` never starts a group.
- `priorities` (absent when there is nothing to prioritise): at most 3 items
  `{title, explanation, excerpts, action, errorCodes, practiceKnowledgePointId?, source}`. `source = AI` when the model
  chose them (second prompt template); otherwise `RULE`: the three worst `errorGroups`, with `title = errorName`,
  `action = fixHint` and the first correction of the group as the excerpt. `errorGroups` and `priorities` are worked out
  when the grade is read, from what is stored; no call to Content or the model is made.
- `criteria[].evidence` and `criteria[].descriptor` (second prompt template only, omitted when empty): the quotations that
  support the band and the rubric descriptor that matched.
- `criteria[].nextBand` (`{band, descriptor}`, omitted at the top of the rubric and for grades stored before it was kept):
  the lowest band the rubric describes above the band shown, which is the capped band when a cap applied. It is
  taken from the rubric at grading time and stored with the grade.
- `revision` (only for an essay sent again, see [essay-revision-v1](essay-revision-v1.md)):
  `{previousSubmissionId, fixedCodes, repeatedCodes, newCodes}`. The error codes of the version before are compared with
  those of this one: fixed (gone), repeated (in both), new (only here). Suggestions and fallback codes (`*_OTHER`) do not
  count. Omitted when the earlier version cannot be read.
- Every quotation in these fields is an exact part of `essayText`; one that was not is dropped. A reply with a missing or
  malformed `taskChecks` gives empty lists and unknown flags, and never fails the grade.
- `summary` ≤ 600 characters. `passed = overallBand ≥ passBand`. `sampleAnswer` only when `passed` or the block was
  passed before.

`studyPoints` (added 2026-10-21) is always an array for a `GRADED` essay, possibly `[]`. It is computed once during
grading, outside the submission transaction, and stored in the grade JSON; reads never recalculate it. Older grades
without this field return `[]`. Null fields inside a point are omitted.

Each criterion also includes `knowledgePointJudgments`, an ordered array that is `[]` for grades without stored judgments
and always `[]` for a grade made with `kpj3`; only grades made with `kpj2` (judged on the sub-points of a criterion) carry
entries there. The judgments of a `kpj3` grade belong to no criterion and are returned in the top-level array
`taskKnowledgePointJudgments` (added 2026-11-13), omitted when empty. **Frontend must read this field to show them.**
Each judgment, in either place, has `knowledgePointId`, `code`, `name`, and `judgment` (`PASS`, `FAIL` or `NOT_ASSESSED`);
`excerpt` and `reason` are omitted when no evidence is available.

The judgments block of the prompt contains exactly the knowledge points attached to the question
(`question_knowledge_points`), at most 4, in the question's order and without repeats; a point the Content catalog does
not know is left out. A question without knowledge points has no `judgments` block, no `judgmentVersion` and an empty
`taskKnowledgePointJudgments`. Learning appends `essay-kp-judgment-v3` to the band template of any version; one response
supplies `criteria`, `judgments` (right after `criteria`), `corrections`, `summary` and `focus`. A failed judgment adds a
`studyPoints` entry of kind `KNOWLEDGE_POINT` without `criterionCode` and `band`, after the criterion entries and before the
model's `focus` entries; its `practiceKnowledgePointId` is the point itself when it has a practice set, otherwise absent.
This applies to course essays, Practice essays and free writing alike. `promptVersion` is
`<rubricCode>@<rubricVersion>+tplv1`, `+tplv2` (second template, `docs/contracts/essay-prompt-template-v2.txt`) or `+tplv3` (third,
`docs/contracts/essay-prompt-template-v3.txt`, which asks for `taskChecks` first and for the sentence rules of the corrections), where the
rubric is the one Content marks `ACTIVE` when the essay is graded and the template is the configured default; an administrator no longer pins a
version. The default template is set by `learning.writing.default-template` and has been `v3` since 2026-11-14 (`v2` from 2026-11-12), chosen by the product owner without an examiner gold set. Template `v2` additionally returns, and the grade JSON stores (not yet exposed by the API),
per correction a `reason` (at most 300 characters, optional) and `certainty` (`ERROR` or `SUGGESTION`; missing or unknown reads as
`ERROR`; a `SUGGESTION` never creates a knowledge-point `FAIL` and is not counted in the essay event's `error_code`), per criterion
`evidence` (exact quotations, at most 3; a quotation not in the essay is dropped and the band is kept) and `descriptor`, at most 3
`priorities` and one `errorExamples` entry per error code in `corrections`. Missing optional parts never make the grade `INVALID_GRADE`.
Internal grade JSON stores `judgmentVersion=kpj3` whenever the prompt carried the judgments
block (even if the response has no judgments array), otherwise null; grades stored as `kpj2` keep that value. This version is not
exposed by the API. `EssayKnowledgeJudge` validates the received data without LLM or clock
dependencies; the grader supplies a lazy Content catalog, loaded at most once per grading and only when the question has
knowledge points.
The essay template's single source is `docs/contracts/essay-prompt-template-v*.txt`; Maven copies it to the root
classpath of Learning and Assessment. Each grader owns the `<rubricCode>@<rubricVersion>+tpl<templateVersion>`
identifier; the shared LLM transport does not construct or interpret it.
Missing or malformed judgments preserve a valid band and leave the affected model
judgments `NOT_ASSESSED`; validated corrections whose active error type maps to a knowledge point of the question can still
produce `FAIL`. For course essays and Practice essays a question point judged `PASS` is recorded as correct and one judged
`FAIL` as wrong; a point not judged (`NOT_ASSESSED`, or not put to the model) takes the pass or fail of the whole essay, and a
criterion point of the same id still follows its band. Free writing records no mastery evidence. Corrections and judgments come from the same model response and are checked against application rules.

There is no second request to repair JSON and no automatic HTTP retry for provider 429/503. Invalid JSON or invalid
criterion bands fail with stored `INVALID_GRADE` (public `GRADING_UNAVAILABLE`), without charging points. A provider
failure or timeout fails the grading without charging points. The single request uses
`learning.writing.grading-timeout-seconds` (default 20 s); there is no separate judgment timeout or skip setting.

| Kind | Fields and meaning |
| --- | --- |
| `CRITERION` | `criterionCode`, `band` and `knowledgePointId` are required. Only criteria with `band < passBand` and a mapped KP qualify; no criterion points when `passBand` is null. `code`, `name`, `title` and `reason` are optional snapshots of Content's KP details; `title` is its name, and `reason` prefers `canDo` over `description` (maximum 300 characters). If Content is unavailable, grading still succeeds without those details. |
| `AI` | `kind`, `title` and optional `reason` describe a model `focus` entry. At most four entries, split at the first colon, with title limited to 80 and reason to 300 characters; blank or non-text entries are discarded. |
| `KNOWLEDGE_POINT` | A knowledge point judged `FAIL`. For a `kpj3` grade it is a point of the question: no `criterionCode` and no `band`, the point's fields, exact validated `excerpt` and `reason`; `practiceKnowledgePointId` is the point's own ID when it has a practice set, otherwise absent. A grade stored as `kpj2` carries the parent `criterionCode` and `band` of a failed sub-point, and its `practiceKnowledgePointId` falls back to the parent criterion point. |

Study points keep criterion points in their existing band/rubric order, then the failed question points in the
question's order, then AI points in model order. (A `kpj2` grade keeps its older order: failed sub-points directly after the
criterion point they belong to.)
The same response applies to lesson, course Practice, free-writing and revision submissions. Mentor review and
Assessment result shapes are unchanged. The learner can use a criterion point's KP ID with the existing
[free-practice API](free-practice-v1.md); its reserve and exhaustion rules still apply.

## `POST /lessons/{lessonId}/essays/{blockId}/examiner-submissions`

Added 2026-12-07. Sends the essay of a lesson's writing block straight to the examiner the learner chose, in place of the AI
grade (the lesson counterpart of `POST /practice-attempts/{id}/essays/{questionVersionId}/examiner-submissions` and
`POST /free-writing/examiner-submissions`, which share its steps). Request:
`{"requestId":"<UUID>","essayText":"...","examinerId":"<UUID>"}`; `requestId` and `examinerId` are required (422 when
missing). The response is the submission, status `AWAITING_EXAMINER`, with no grade; the examiner's review is read from
`GET /writing-submissions/{id}/human-review`.

Order: validate the text → look up `requestId` → load the lesson from Content (the block must be an essay block with a
question id) → check the word range (a short answer is held to its own range) → gate check, then store the essay `AWAITING_EXAMINER` (point cost 0) → spend the human-grading credit and create the
review at Assessment (no transaction open) → store the request → mark the block done and complete the lesson when nothing
else is missing (a second short transaction under the learner's lock; what it needs from Content is read before it opens).
The block is done only after the request is stored: a missing credit (`402 HUMAN_GRADING_CREDIT_REQUIRED`) or a refusal from
Assessment (`409 EXAMINER_UNAVAILABLE`, …; the credit is given back) leaves the essay stored, the block not done, and the
lesson as it was.

Resending the same `requestId` continues the essay already stored (also to another examiner after a refusal) and runs the
last step again; it never stores, spends or asks twice. A stored `requestId` that belongs to another learner, lesson or
block, or that is not an essay waiting for an examiner → `409 REQUEST_CONFLICT`. A block with a non-stale `GRADING` essay →
`409 GRADING_IN_PROGRESS`. The lesson gates apply as to any essay (`403 LESSON_LOCKED`, `TOPIC_LOCKED`, `REVIEW_REQUIRED`).

### When an examiner review no longer stands

A review the learner cancels (`POST /api/learning/examiner-reviews/{reviewSubmissionId}/cancel`) or that Assessment closes
because nobody graded it ([`grading-expiry-v1`](grading-expiry-v1.md); Learning consumes the event from
`learning.grading-expiry.v1`) is marked closed on its chosen-examiner request. For a fallback send, the request mapping is
removed instead, the send generation is closed/refunded, and the essay returns to `FAILED`. The essay then no longer
finishes its block. When no other essay keeps the block done (a `GRADED` essay, or another open request), the block is taken
back from the progress; if it had finished the lesson, the lesson is no longer completed and a topic that had been passed
only through its lessons (a topic without a topic test) is no longer passed. The learner writes again with the AI or sends
the essay to an examiner again. A lesson completed without a recorded essay block has none to take back and is never
un-completed. Taking back is idempotent and reads nothing from Content. It never changes mastery evidence.

## `GET /writing-submissions/{submissionId}`

Only the owner can read a submission; another user's id → 404.

| `status` | Body |
| --- | --- |
| `GRADED` | Same as the POST response |
| `PAYMENT_PENDING` | `{submissionId, status, code}`; the grade is withheld until payment succeeds. Reading it tries the debit: a success answers `GRADED`; a failure stays `PAYMENT_PENDING` with `code` `INSUFFICIENT_POINTS` or `PAYMENT_UNAVAILABLE` |
| `GRADING`, `FAILED` | `{submissionId, status, failureCode}`; `FAILED` carries what the job met: `DAILY_LIMIT_REACHED`, `INVALID_GRADE`, `LLM_UNAVAILABLE`, `AI_BUSY`, `RUBRIC_UNAVAILABLE`, `GRADING_ABANDONED`… |

## Revisions and Mentor review

A graded lesson essay can be rewritten and sent again (`POST /writing-submissions/{id}/revisions`, `GET
/writing-submissions/{id}/history`): see [essay-revision-v1](essay-revision-v1.md). A learner with a human-grading credit
can ask a Mentor to review a graded essay (`POST`/`GET /writing-submissions/{id}/human-review`): see
[human-review-v1](human-review-v1.md). A Mentor review does change evidence: once the examiner finishes it, its criterion
results replace this essay's AI criterion evidence when it is the essay that counts for its prompt (or, when no essay counts
yet, make it the one that counts); on any other essay of the prompt they are kept as study points only. Its marked errors
count against their trap points (see
[human-review-completed-v1](human-review-completed-v1.md)). Asking for a review still changes no gate.

## Idempotency and payment

- For free Writing AI submissions, reusing a `requestId` with a different essay text, question version or learner returns
  `409 REQUEST_CONFLICT`, including `FAILED`, `GRADING`, `PAYMENT_PENDING` and `GRADED` submissions. The request is checked
  again under the learner lock before restarting or creating grading. A changed draft needs a new request ID; an identical
  retry retains the behavior below. Examiner-selected submissions keep their existing retry contract.
- `requestId` identifies one grading. Resending the same `requestId`: `GRADED` → the stored response; `PAYMENT_PENDING`
  → retry the debit only (the LLM is not called again); `FAILED` → queued again on the same submission; `GRADING` → the
  submission as it is. A new `requestId` for a block whose essay is `GRADING` → 409 `GRADING_IN_PROGRESS`, unless that
  essay has waited more than 120 s, which is then given up.
- 3 points per successful grading (Access Service, `POST /internal/access/points/debit`, idempotency key
  `lesson-writing:{userId}:{requestId}`). Points are charged only after the LLM grade succeeds; there is no refund.
- At most one `GRADING` submission per learner and block.
- Daily limit: at most 20 gradings per learner per day by default (`Asia/Ho_Chi_Minh`), counted when the job calls the LLM.
  Exceeding it → the submission ends `FAILED` with `DAILY_LIMIT_REACHED`, no LLM call, no charge.
- Premium grading: an active Premium learner is graded at `pointCost: 0` without a balance check or points debit.
  Writing, Practice and free-writing submissions use `learning.writing.premium-daily-grading-limit` (default 20);
  other learners use `learning.writing.daily-grading-limit` (default 20 in Config Server). A failed Premium lookup
  falls back to the normal paid path and limit.
- Mastery evidence (`source = lesson_writing`) is recorded only for the first successfully graded essay of a learner on a
  prompt, a prompt being the question (`questionId`) whatever its version (table `writing_counted_prompts`, one row per
  learner and prompt). "First" is the first to finish grading; a `FAILED` grading never counts. A revision, a later essay on
  the same prompt, a retaken Practice set, a retaken test and an examiner review of another essay of the prompt are graded
  and commented but write no evidence. An accepted AI-result report with fault `SCORE` on the essay that counts takes its
  evidence back and frees the prompt, so the next essay on it counts. Each row carries the `question_version_id` of the
  essay. A new essay is refused with `503 ESSAY_PROMPT_UNIDENTIFIED` while Content sends no `questionId` for its prompt.
  An essay of a mock or quiz that only an examiner grades has no grading job in Learning: it writes no Writing evidence and
  does not take its prompt.
  It has one row per knowledge point of the question, and one row per rubric criterion whose knowledge
  point is mapped, with `correct = criterion band >= passBand`. A question point judged `PASS` is `correct = true` and one
  judged `FAIL` is `correct = false`, whatever the essay's pass band; a point judged `NOT_ASSESSED`, or not put to the model
  (left out of the prompt, or beyond the first four), takes `correct = passed`. Criterion band evidence takes priority when
  the same KP is mapped twice, and a question point's judgment overrides the essay's pass result. Criterion knowledge points
  appear only in `studyPoints[]`; a question point's judgment appears in `taskKnowledgePointJudgments[]`. A grade stored as
  `kpj2` is read with the older rule: sub-point judgments decide their own points. The question's event carries the most
  frequent correction `errorCode`; the knowledge point of a correction's error code adds no evidence. A short answer's
  evidence comes from its checklist, grouped by knowledge point (see [Short writing](#short-writing-task-short-added-2026-12-07)).
  Multiple-choice answers on a Writing point never write this evidence ([lesson-learning-v1](lesson-learning-v1.md)).

## Optional criterion reviews

When a lesson essay records evidence, or a lesson Practice package is submitted with `countedAsEvidence = true`,
failed rubric criterion KPs may receive optional reviews in the same transaction as their evidence. A criterion fails
only when its band is strictly below the prompt's pass band (5.5 against 5.5 passes). A question knowledge point that the
grade judged `FAIL` (a checklist or knowledge point judgment, with no band) is also a weak point and can create the same
review; it sorts before every banded criterion. Existing evidence, including `kpj2` sub-point judgments, is unchanged.

The criterion decides whether there is a review; the errors of the essay decide what it practises. For each weak
criterion the review practises the knowledge point of the error code met most often among that criterion's errors:
corrections that are not `SUGGESTION` and whose code belongs to the criterion (`VOCABULARY` for LR, `GRAMMAR` for GRA,
`COHERENCE` for CC, `TASK` for TA and TR; the word-level codes `WORD_FORM`, `NOUN_PLURAL` and `WRITING_SPELLING` count for
LR). Codes are ranked by how often they occur, then by the higher `severity`, then by code. The first knowledge point in
that order that has no `PENDING` review and still has an eligible unrevealed set is practised; when none has, the review
practises the criterion's own point (`DEMO_WRITING_CRITERION_*`) on the same terms. A knowledge point is the one of an
error code only when the correction carries a `practiceKnowledgePointId`, which the grade keeps only for a point with a
practice set. This applies to AI grading of lesson and course Practice essays; Mentor results, Speaking and free writing
are unchanged. Mastery is unchanged: the criterion's band is still evidence for its own point.

The service selects the lowest criterion bands first, breaking ties by KP code, and creates at most
`learning.writing.criterion-review-limit` reviews per submission (default `2`, pending user/mentor confirmation).
A criterion whose own point, or a review made for it, is `PENDING` is skipped, so a criterion has one waiting review. Content must have an eligible unrevealed
**short writing prompt** (a one-question `ESSAY` set with `task: SHORT`, `PS-WR-*`) for the point to practise; packages already
revealed in Practice/review or assigned in any review are excluded. Availability is checked once for all candidate KPs, with
`minQuestions = 1` and `shortWritingOnly = true` ([learning-content-internal-v1](learning-content-internal-v1.md)). Such a review
is written, not answered with multiple choice: see [lesson-learning-v1](lesson-learning-v1.md#writing-criterion-reviews-are-short-writing-not-multiple-choice).
A criterion found weak by an AI-graded counted essay while an optional review of it from another essay waits makes that
review blocking, as an examiner's grade does.

Each new review stores the essay's lesson ID, `skill = WRITING`, `blocking = false`, and
`trigger_kind = WRITING_CRITERION`. Its `knowledge_point_id` is the point it practises; `criterion_knowledge_point_id`
keeps the criterion's own point so that an examiner's result finds the review: a criterion graded below the pass band
makes its waiting review blocking, one graded at or above it closes the review. While optional these reviews never block
lessons, Practice or topic tests and do not change Practice clearance; a blocking one blocks like any blocking review of its
skill. They are accessible through `GET /reviews`, `GET /review-basket` (in `weak` when absent from
`required`, `consolidate` and `due`), and the existing review start/submission routes. A successful review set writes `review_set` evidence and updates mastery.
Replaying an existing submission or resubmitting a revealed Practice package creates no additional reviews.

The essay a learner writes for such a review is graded by the AI alone: it cannot be sent to a Mentor
(`409 REVIEW_ESSAY_AI_ONLY`, see [human-review-v1](human-review-v1.md)). Its first graded essay on a prompt that does not
yet count writes practice evidence (`source = practice_set`) whose reference is keyed by the essay, like a lesson essay's.
An accepted AI-result report with fault `SCORE` on that essay therefore takes the evidence back, rebuilds the learner's
mastery and frees the prompt, so the next essay on it counts exactly once. The review's outcome is not reopened.

Free writing and essay revisions do not create criterion reviews in this version. Free writing has no lesson,
while `review_items.lesson_id` remains required. A revision writes no evidence while its prompt already counts for
another essay, and never triggers these optional reviews. Learners cannot start a new `PRIORITY` review themselves; basket start only reopens an
existing pending review for that tier.

## Errors

Body `{message, detail, code}`, as in `lesson-learning-v1`. Both text fields contain the same Vietnamese message.

| HTTP | `code` | When |
| --- | --- | --- |
| 403 | `LESSON_LOCKED`, `TOPIC_LOCKED`, `REVIEW_REQUIRED` | Lesson gate |
| 404 | `NOT_FOUND` | Lesson, block or submission not found for this learner |
| 409 | `NOT_ESSAY_BLOCK` | Essay submitted to a block whose `blockKind` is not `ESSAY` |
| 409 | `ESSAY_BLOCK` | Exercise submission sent to an essay block |
| 409 | `LESSON_HAS_WRITING` | `POST /lessons/{id}/complete` while an essay block of the lesson is not done |
| 409 | `EXAMINER_UNAVAILABLE`, `HUMAN_GRADING_CONFLICT`, `HUMAN_REVIEW_REJECTED` | `…/examiner-submissions`: Assessment refused the review |
| 402 | `HUMAN_GRADING_CREDIT_REQUIRED` | `…/examiner-submissions` without a human-grading credit |
| 400 | `EXAMINER_REQUIRED` | `…/examiner-submissions` without `examinerId` |
| 409 | `REQUEST_CONFLICT` | `requestId` already used for another learner, lesson or block; a free Writing AI retry changes the question or essay text; or an examiner resend whose essay is not waiting for an examiner |
| 409 | `GRADING_IN_PROGRESS` | The block already has a recent `GRADING` submission |
| 409 | `ESSAY_PAYMENT_PENDING` | The block, the question of the practice attempt, or the free writing prompt has a graded essay still `PAYMENT_PENDING`; the body names it in `submissionId`. Reading that essay retries the debit |
| 503 | `ENTITLEMENT_UNAVAILABLE` | Sending an essay to the AI when Access cannot say whether the learner has Premium: nothing stored, no charge. It is not treated as "no Premium", which would charge a Premium learner points |
| 409 | `NOT_REVIEWABLE` | `…/human-review` request for an essay that is neither graded nor waiting for an examiner, or a short answer whose prompt has no checklist (before any credit is spent) |
| 409 | `REVIEW_ESSAY_AI_ONLY` | `…/human-review` request for the essay of a Writing criterion review: the AI alone grades it (before any credit is spent) |
| 503 | `ESSAY_PROMPT_UNIDENTIFIED` | Content sent no question id for the prompt: nothing stored, no charge |
| 503 | `ESSAY_PROMPT_INVALID` | A short prompt whose word range or checklist is incomplete |
| 422 | `ESSAY_EMPTY`, `ESSAY_TOO_SHORT`, `ESSAY_TOO_LONG` | Empty; under 50 words; over 1,000 words or 10,000 characters; for a short answer, outside its `minWords`–`maxWords` or over `maxWords × 15` characters. Checked before the balance or the LLM |
| 402 | `INSUFFICIENT_POINTS` | Balance below the cost before grading (no LLM call), or, on a resend, debit refused after grading (`PAYMENT_PENDING`, with `submissionId`) |
| 503 | `GRADING_UNAVAILABLE` | LLM not configured when the essay is sent; no row, no charge |
| 503 | `PAYMENT_UNAVAILABLE` | On a resend: Access Service failed during the debit; status `PAYMENT_PENDING`, resend the same `requestId` |

Failures met by the grading job (daily limit, invalid reply, LLM down) are not HTTP errors: the submission ends `FAILED`
with its `failureCode`, read with `GET /writing-submissions/{id}`.

## Free Writing practice tests

Submitting a free Writing essay for a tagged practice test requires an active Premium subscription before quota, balance, grading, lock or transaction work. A missing subscription returns HTTP 403 PREMIUM_REQUIRED; an unavailable entitlement lookup returns HTTP 503 ENTITLEMENT_UNAVAILABLE. Both responses contain details.code and a Vietnamese user message. A stored request replay does not perform another entitlement check.
