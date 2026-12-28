# Speaking practice grading contract v1

> **Since 2026-12-24 grading-service does the analysis and the grading.** The `learning.speech.*` settings and Learning jobs described here no longer apply; see `AGENTS.md` §3.6.

**Addition 2026-12-09:** submission reads and practice `latest` include `examinerFallbackAvailable:boolean`.
Eligible `NEEDS_EXAMINER` answers with every recording uploaded may be sent, for the points an AI grading would have cost and no credit, through
[examiner fallback](human-review-v1.md#examiner-fallback-after-an-ai-failure-approved-2026-12-09-fee-changed-2026-12-10), with explicit listening consent.
`NEEDS_EXAMINER` means grading could not finish; only a successfully dispatched `AWAITING_EXAMINER` is waiting for a teacher.

**Addition 2026-12-10:** an unfinished LESSON/PRACTICE fallback review expires after configurable 96 hours or can be
cancelled earlier at `POST /api/learning/examiner-reviews/{reviewSubmissionId}/cancel`. Learning refunds its points once,
keeps the daily send counted, removes the review mapping, and restores `NEEDS_EXAMINER` with the original cost/failure code.
Each resend has a new generation, debit and request id. A finished review never refunds. Sending alone never completed
lesson Speaking practice, so closure needs no lesson-completion revocation. Chosen-examiner, TEST and MOCK rules stay unchanged.

## Recording retention after fallback closure

Pending, uncompleted fallback recordings stay available while awaiting an examiner. After each accepted send closes,
retention ends at `GREATEST(created_at + learning.speaking.retention-days, latest closed_at +
learning.speaking.fallback-closed-retention-hours)`, defaults **90 days** and **96 hours**. The latter is configurable
with `LEARNING_SPEAKING_FALLBACK_CLOSED_RETENTION_HOURS`. A closure of a later generation restarts its grace; a
10-day-old submission still keeps the normal 90-day window. Definite dispatch refusals do not extend the window.

Cleanup rechecks eligibility under the learner advisory lock and `FOR UPDATE SKIP LOCKED` before writing a durable
`speaking_recording_purges` row and deleting the expired submission together with its recordings, analyses and context.
Completed fallback reviews use the normal 90-day window; accepted closures also keep their configurable 96-hour grace.
A deleted submission returns 404 on read or resend, and the learner must create a new submission to record again.
No update clears the result of a `GRADED` submission. Nonfallback submissions keep their existing deletion/30-day examiner-grace behavior.
File-deletion workers claim the durable rows with `FOR UPDATE SKIP LOCKED` and a 10-minute lease, delete through
`ObjectStorage` outside transactions, and remove the intent only after success. Failure/crash leaves the intent to retry;
repeating deletion of an already-removed object is safe. A failed preparation logs only submission id and exception type,
then continues with the other rows; a run stops when no rows can be prepared. No audio or transcript is logged.

## AI grading

Learning owns Speaking submissions and grades. `POST /api/learning/speaking-practice/submissions` requires consent and
an active grading feature. `/terms` includes `enabled`; clients must not offer submission when it is false. V44 stores
the question text and active rubric snapshot with the submission before the background job starts, so retries use the
same content and rubric version.

The grading states are `QUEUED`, `ANALYZING`, `GRADING`, `PAYMENT_PENDING`, `GRADED`, `FAILED_RETRYABLE`, and
`NEEDS_EXAMINER`. The job analyzes each recording once and caches the transcript, the confidence and the score of every
word and every sound. It stores a validated grade as `PAYMENT_PENDING` and stops: the access service accepts a debit only
from the wallet's owner, and a background job holds no learner token. The learner's own request then calls
`POST /api/learning/speaking-practice/submissions/{id}/settle`, which debits with idempotency key
`speaking:{userId}:{requestId}`, changes to `GRADED` only after Access confirms the debit, in one transaction. The grade changes no mastery here; see
"Answer inside a lesson's practice set" for the only way a Speaking grade reaches it. It answers 402 `INSUFFICIENT_POINTS` when the balance is short (the grade is kept, calling again
after a top-up settles it) and 503 `ACCESS_UNAVAILABLE` when points cannot be reached. The result page calls it by itself,
so the learner presses nothing.

Workers. Completing a submission wakes a grading worker at once (`learning.speaking.wake-on-submit`), and a periodic poll
(`learning.speaking.job-delay-ms`) finds what a wake-up missed, including retryable and stalled submissions. An instance
grades up to `learning.speaking.grading-workers` submissions at the same time and analyses the recordings of one submission
at the same time (`learning.speaking.analysis-parallelism`); Azure's `learning.speech.max-concurrent` caps all analyses
together and the `llm` bulkhead caps the model calls (a grading asks four at once), so these are raised together. The claim
is `FOR UPDATE SKIP LOCKED`, so several workers or instances never take the same submission, and a worker touches its row at
a third of `stale-after-seconds`, so a slow step is not taken over. No status or endpoint changes.

Stopping an instance. A stopping instance claims nothing new and gives the submissions it is grading 25 seconds to finish
(under the 30 s of Spring's shutdown phase and the container's 40 s grace). One that is still running after that is handed
back: it becomes `FAILED_RETRYABLE` with failure code `INSTANCE_STOPPED` and the claim does not count as an attempt, so a
deploy neither leaves a submission waiting for `stale-after-seconds` nor uses up its attempts. If the hand-back cannot be
saved, another instance takes the row over once it is stale, as before.

Retry wait. A grading that failed for a reason that may pass (`FAILED_RETRYABLE`) waits `learning.speaking.retry-delay-seconds`
(10 by default, `LEARNING_SPEAKING_RETRY_DELAY_SECONDS`) and is tried again, up to `max-attempts` (2); the poll adds up to
`job-delay-ms` (5 s) to the wait. When the last attempt fails the submission becomes `NEEDS_EXAMINER` with
`MAX_ATTEMPTS_REACHED` at once, without another retry wait.

Release order. The learner's result page in the frontend repository can ship before or after this change:
it lays a weakness out by the labels `Sửa:` / `Quy tắc:` / `Luyện:` of prompt `spk7` and shows an older one, or one without
the labels, as plain text; it also removes `SPK_*` codes from stored feedback. Backend first is the usual order. The
`[speaking-timing]` console line of the frontend and the timing logs below are independent of each other.

Timing logs. They name the submission and carry no learner words. Every line of a grading's worker thread, including the
model calls, carries the `submissionId`.
- Azure: `Speech analysis done: ... part, audioSeconds, analysisMs, outcome` for each recording (`outcome` is `ok` or the failure
  code, such as `SPEECH_TIMEOUT`); `analysisMs` against `audioSeconds` shows whether analysing runs close to real time.
- Model: `LLM call: model, task, submissionId, millis, promptTokens, completionTokens, reasoningTokens, finishReason` for every
  attempt (`task` is FC, LR, GRA, OVERVIEW or SYNTHESIS; `-` where a value is unknown, for example a provider that reports no
  usage), and `LLM call failed: ... millis, reason` when the provider fails or times out. `Speaking LLM calls done:
  firstRoundMs, synthesisMs, totalMs` gives the two rounds of a grading. A `finishReason` of `length` means the answer was cut.
- Whole grading: `Speaking submission graded: recordings, sinceCreatedMs, sinceQueuedMs, queueWaitMs, analysisMs, gradingMs,
  totalMs`. `sinceCreatedMs` counts from the learner's browser opening the submission (so it holds the uploads), `sinceQueuedMs`
  from the submission being completed, both up to the grade being stored; `queueWaitMs` is the wait for a free worker.
- Release: `Speaking grade released: sinceCreatedMs, sinceQueuedMs, waitedForLearnerMs`, written when the learner's own request
  releases the grade. `waitedForLearnerMs` is how long the finished grade waited for the page to ask for it (its polling
  interval). The timer `learning.speaking.stage` (stages `since_created`, `queue_wait`, `analysis`, `grading`, `total`) holds the
  same numbers for Micrometer.
- Browser: the learner's page writes `[speaking-timing] {...}` to the console when the grade is on screen: `openMs`, `uploadMs`,
  `completeMs`, `gradingMs`, `releaseMs`, `totalMs` and `polls`, from the moment the learner pressed send.

`GET /api/learning/speaking-practice/submissions/{id}` returns the learner-safe `display` object as `result` only once the
submission is `GRADED`; a grade that is not yet paid for is never shown. It contains estimated criterion bands and
comments, transcript quality, transcripts, rhythm, pronunciation summary, weak words, and criteria below the configured
pass band. Internal `signals` are stored beside `display` in JSONB but are not returned to the learner. Signals record
transcript quality, bands, mapped criterion KPs, evidence usability, and the prompt/rubric identifiers; LLM wording never
drives mastery. Speaking practice is outside the course, so a graded submission writes no mastery evidence; the `speaking_practice` evidence source remains only for rows written before this rule.

Pronunciation detail. Azure scores at phoneme granularity with IPA symbols, and keeps for every sound the sound it heard
instead when that was not the expected one. The scores are the speech service's and are final: the model never changes
them and never gives the Pronunciation band. The prompt carries a `<pronunciation_detail>` block (the weak words with
the score of each sound, and the sounds weak in several places); the model answers with `pronunciationNotes` (a word, one of
its sounds, and a tip in Vietnamese), and the validator keeps only notes for a word, and a sound of that word, that the
block listed. `display.pronunciation` carries `weakWords[]` (`word`, `accuracy`, `errorType`, `sounds[]`, `tip`) and
`weakSounds[]` (`symbol`, `count`, `accuracy`, `heardAs`, `words`, `tip`); `display.transcripts[].words[]` carries every
word with its `accuracy`, `errorType` and `sounds[]` (`symbol`, `accuracy`, `heardAs`). An analysis cached before sounds were
kept has no sounds: its words read as empty and the block is left out of the prompt.
The starter rubric and the interim pronunciation band table are calibration placeholders, so grading is off by default:
set `LEARNING_SPEAKING_ENABLED=true` to try it. `/terms.enabled` is true only when the flag is on and Azure Speech and the
LLM are both configured; creating a submission otherwise answers 503 `SPEAKING_GRADING_DISABLED`.

Grading context. The grading job holds no learner token and cannot call Content. `POST .../complete` therefore captures,
in the learner's request, the active rubric (as before) and the Speaking error types (`SPK_*`) and knowledge points, and
stores the latter two in `speaking_grading_contexts` (V45). The job reads them from there. If Content cannot be reached at
that moment the context is stored empty: the grade is still given, without error codes or personal advice.

Listing mistakes. The grader reports a mistake in `display.errors` only with an offered `SPK_*` code, so every grammar and
vocabulary mistake it has to list needs one (V115 and V124: tense, verb form, agreement, plural and past endings, articles,
prepositions, word order, missing subject or verb, run-on sentences, complex structures, word choice, word form, translation
from Vietnamese, repeated words, misused idioms, register; V125 adds wandering sentence, repeated idea and undeveloped idea
for coherence). Prompt version `spk8` (2026-11-29) is `spk7` that forbids the names of the speech measures and of the
prompt's tags (`mean_run_words`, `words_per_minute`, ...) in any text for the learner, which the model had copied into its
comments; it says what they mean in Vietnamese instead. Prompt version `spk7` is `spk6` with every weakness asked for in one fixed form: a title with how often and where,
the learner's words in double quotes, then `Sửa:` (corrected words in double quotes), `Quy tắc:` (the rule) and `Luyện:` (one
exercise). The result page lays a weakness out by these labels; a weakness without them is still shown, as plain text. Prompt
version `spk6` is `spk5` with the shape of the reply written last, after the list of allowed codes, and
with a sample band: with `deepseek-flash` about half of the criterion answers left the band out when the shape stood in the
middle of the prompt, and an answer without a band is refused. A refused answer is asked again once with the rule it broke
(`reason` in the log: `BAND_MISSING`, `WRONG_CRITERION`, ...), and a band written beside `criteria` instead of inside its entry
is accepted. Whether a band may be a half band follows the rubric the grade is made against: when no band descriptor of the rubric
is a half band (rubric v6, migration V143) the validator refuses a half band of FC, LR and GRA (`BAND_NOT_WHOLE`) and the
call is asked again with the rule; while the first rubric (half bands described) is active a half band is accepted. So rolling
the rubric back or forward needs no code change, and the Pronunciation band and the overall band may still be half bands.
Prompt version `spk5` asks each criterion call for every place a mistake happens, one entry per place with
its own part, exact excerpt and a solution, never only the fault: the corrected sentence and rule for GRA, the better word
and alternatives for LR, and for FC how to cut, link, develop or replace the sentence, written about the learner's own topic.
Up to 15 entries per criterion and 45 in all; a weakness may be up to 850 characters. Entries that carry a code, a part or an
excerpt that is not valid are dropped as before. Every `SPK_*` code has a trap point under the point it is linked to (Content
V160), so a marked code is evidence against that trap point; a code without one (an unknown or retired code) only explains the
result and adds no evidence. The same codes are the ones an examiner chooses when grading a Speaking answer
([`human-review-v1.md`](human-review-v1.md)).

Busy provider. A grade is five model calls (FC, LR, GRA, overview, synthesis) and one failed call spoils it, so each call is
asked again, up to two tries two seconds apart, when the provider answers 5xx (Google's "high demand" 503) or the
connection fails. A 429 is never asked again because it means the quota is gone. Writing and every other LLM call keep their
single request. When the tries run out the submission is `FAILED_RETRYABLE` with `LLM_UNAVAILABLE` and the job tries the
whole grade again as before.

Recordings without speech. When the speech analysis finds no spoken word in any recording, the submission ends as
`ABANDONED` with failure code `NO_SPEECH` before any quota, LLM call or charge, and the learner may record again.

Daily limit. One unit of `speaking_grading` is taken just before the LLM call and given back when that call produces no
grade. A learner who has reached the limit has the submission wait (`FAILED_RETRYABLE`, `DAILY_LIMIT_REACHED`); that wait
does not count as a grading attempt, so it never turns into `NEEDS_EXAMINER`.

Premium grading. An active Premium learner's Speaking submission has `pointCost: 0`; creation does not check the point
balance and settling the grade does not debit points. The daily limit is `learning.speaking.premium-daily-grading-limit`
(default 10), compared with 5 for other learners. A failed background Premium lookup uses the normal limit.

Transcript quality is `LOW` only when the mean ASR confidence is under 0.85. A high share of badly pronounced words keeps
a transcript from being `HIGH` but does not make it `LOW`, so weak speakers' results still reach the learning path.

## Answer inside a lesson's practice set

A lesson of the Speaking chặng has a practice set (code `SPK-REC-n`) whose single question is answered by recording: its
answer spec is `{"type":"SPEAKING","durationSeconds":N,"passBand":B}`. The learner opens the answer with
`POST /api/learning/practice-attempts/{attemptId}/speaking-submissions` (`{requestId, consent}`, 201), which behaves as
`POST /submissions` above (consent, points checked and not charged, one waiting submission per learner) and stores the
`lesson_id` and `practice_attempt_id` (V47) on the submission. The recording is then stored and completed through the same
`/submissions/{id}/recordings/{questionVersionId}` and `/complete` routes, and graded and settled as above (5 points,
charged only after a valid grade). Errors: 409 `ATTEMPT_SUBMITTED`, 409 `FREE_PRACTICE_SPEAKING_UNSUPPORTED`,
409 `SPEAKING_ALREADY_GRADED` (an attempt keeps one graded answer; a new attempt answers again), plus the errors of
`POST /submissions`. Repeating a `requestId` returns the same submission.

The grade reaches mastery only through `POST /practice-attempts/{id}/submissions`: the attempt cannot be submitted until its
newest answer is `GRADED` (409 `SPEAKING_NOT_GRADED`). A counted submission then writes `lesson_speaking` evidence with the
weight of an essay (`Mp1Params`), judged at the item's `passBand` (the practice pass band when the item names none; a single
answer has no overall band, so its band is the mean of its criterion bands to the nearest half band):

- one row for each knowledge point of the question, correct when that band reaches the pass band;
- one row for the knowledge point of each rubric criterion (`signals.criteria[].kpId`: FC, LR, GRA, PR map to the
  `DEMO_SPEAKING_CRITERION_*` points), correct when the criterion's own band reaches the pass band. A point that is both a
  question point and a criterion point takes the criterion's result;
- one `error_trap` row, always incorrect and with the lower weight of trap evidence, for each distinct error code of
  `signals.errors` that has a trap point in the catalogue. A code with no trap point is ignored.

Speech the grader could not trust (`signals.usableAsEvidence` false) writes none of these and creates no review. Only the
first counted submission of a set counts; a repeat adds nothing.

Reviews follow from the same grade, as they do for Writing. A criterion below the pass band earns one optional review
(trigger `SPEAKING_CRITERION`, skill `SPEAKING`) of its point when a practice set for it is still unseen; at most
`learning.speaking.criterion-review-limit` (default 2, separate from Writing's) are created, weakest band first, and a point
that already has a pending review gets none. An AI grade never makes a review blocking, however often a criterion is weak: a
review stays optional until it is done, as a Writing review graded by the AI does. Only a human examiner's grade can block
(see [human-review-completed-v1](human-review-completed-v1.md)), and only Writing criterion reviews are ever escalated. The `error_trap` rows can
make an optional `ERROR_PATTERN` review of the error's parent point, by the rule of every trap. A recorded answer costs no
heart, and is not part of the clearance of the lesson's Practice beyond the set's own score: the multiple-choice sets of the
lesson remain a way to clear it. A practice outside the course (the catalogue's tests) has no lesson or attempt and never
writes evidence or reviews.

## Free Speaking practice tests

Creating a Speaking submission for a tagged free practice test requires an active Premium subscription before a submission or upload is opened. A missing subscription returns HTTP 403 PREMIUM_REQUIRED; an unavailable entitlement lookup returns HTTP 503 ENTITLEMENT_UNAVAILABLE. Both responses contain details.code and a Vietnamese user message. Existing submission uploads, grading and settlement do not repeat the check.

Any other Speaking submission graded by the AI also answers `503 ENTITLEMENT_UNAVAILABLE` when Access cannot say whether the
learner has Premium, so that a Premium learner is never charged points.

A new submission replaces at once an earlier one that is still `UPLOADING` for the same practice attempt (or, outside an
attempt, for free practice): the earlier one becomes `ABANDONED`. Any other active submission answers
`409 SPEAKING_SUBMISSION_IN_PROGRESS` with its `submissionId`.

## Grading by an examiner

A learner with an active Premium subscription can have a practice answer graded by the examiner they choose instead of the
AI. The choice is made when the submission is opened, before anything is recorded.

- `POST /api/learning/speaking-practice/submissions` takes an optional `gradingMode`, `AI` (default) or `EXAMINER`.
  `EXAMINER` needs consent and Premium: without Premium it answers `403 PREMIUM_REQUIRED` and stores nothing; when Access
  cannot be reached, `503 ENTITLEMENT_UNAVAILABLE`. It costs no points (`pointCost: 0`) and does not depend on the AI grading
  feature being switched on. A learner who still has an earlier answer to the same test (any of the requested parts) waiting for
  its examiner is refused with `409 EXAMINER_REVIEW_PENDING` and that submission's id, until that review is graded or
  cancelled.
- Recordings are stored exactly as for the AI. `POST .../submissions/{id}/complete` on an `EXAMINER` submission answers
  `409 NOT_AI_SUBMISSION`.
- `POST /api/learning/speaking-practice/submissions/{id}/send-to-examiner` with `{"examinerId": "..."}` (`202`) hands the
  submission to that examiner once every question has its recording (`422 SPEAKING_RECORDINGS_MISSING` otherwise). The
  submission becomes `AWAITING_EXAMINER`; Learning spends one examiner credit in Access, idempotent by submission, and has
  Assessment create the review (see `human-review-v1`, "Speaking reviews"). Without a credit left the answer is `402
  HUMAN_GRADING_CREDIT_REQUIRED`; when the examiner cannot take it `409 EXAMINER_UNAVAILABLE` and the credit this call spent
  is given back. The submission stays `AWAITING_EXAMINER`, so the learner sends it again, possibly to another examiner,
  without recording again. Sending again after success changes nothing: no second credit, no second review. An `AI`
  submission answers `409 NOT_EXAMINER_SUBMISSION`.
- `GET .../submissions/{id}/human-review` answers the examiner's review (status `PENDING`, `DONE` or `CANCELLED`, the band,
  the four criteria with their comments and the feedback once `DONE`).
- `AWAITING_EXAMINER` is not an active status: it does not stop the learner from opening another submission and the AI
  worker never takes it. Its recordings are kept 30 days longer than `retention-days` (the examiner needs them until the
  review is over).
- `GET /api/learning/examiner-reviews` lists essays and Speaking answers together, newest first; each item has `skill`
  (`WRITING` or `SPEAKING`). For a Speaking answer `source` is `SPEAKING_PRACTICE`, `task` is the scope (`PART` or `FULL`),
  `promptPreview` the title of the test and `wordCount` 0. `POST /api/learning/examiner-reviews/{reviewSubmissionId}/cancel`
  works for both kinds.

An answer inside a lesson's practice set stays AI-only.

## Listening again to one's own recording

`GET /api/learning/speaking-practice/submissions/{submissionId}/recordings/{questionVersionId}/url` answers
`{url, expiresInSeconds}`: a signed download URL valid for 15 minutes for the learner's own stored recording of that question. Only
the owner of the submission gets it (`404 SPEAKING_RECORDING_NOT_FOUND` for anyone else's, for a question with no stored
recording, or for a key outside the learner's own folder); the URL is neither stored nor logged. Each entry of `recordings` in a
submission answer also carries `question`, the text of the question as it was asked (null for a submission that predates the text
being kept), so a result page can name what each recording answers.

`GET /api/learning/speaking-practice/submissions/{submissionId}/human-review/model-answers/{index}/url` answers `{url, expiresInSeconds}` for the
examiner's recorded model answer to question `index` (its position in the review's recordings) of the learner's own finished review.
Learning forwards it to Assessment's internal endpoint (see `human-review-v1`); `404 MODEL_ANSWER_NOT_FOUND` when the examiner recorded none
for that question or the file is past its retention, `404 NO_HUMAN_REVIEW` when the submission was not sent to an examiner.
