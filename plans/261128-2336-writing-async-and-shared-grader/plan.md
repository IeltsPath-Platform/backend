---
title: "Writing grading: asynchronous jobs and one grader for every test"
description: "Grade essays in background jobs instead of inside the request, and grade topic, course and official practice tests with the course/practice grader"
status: done
priority: P1
tags: [learning-service, assessment-service, frontend, writing, llm]
created: "2026-11-28T16:36:00.000Z"
---

# Writing grading: asynchronous jobs and one grader for every test

Requested 2026-11-28 after the Writing grading evaluation (items 5 and 6). Items 2 (web timeout 65 s) and 7 (band caps
on) were done the same day, outside this plan.

## Why

| Today | Effect |
| --- | --- |
| Lesson, practice, free and revision essays are graded inside the HTTP request (`EssaySubmissionFlow.grade`, up to 25 s of model time, Gateway 60 s) | Closing the page, a Gateway timeout or a restart leaves a `GRADING` row that only the next submit of the same question clears after 120 s; the learner sees an error while the grade may still be stored and charged |
| Topic, course and official practice tests are graded by Assessment's short grader (`OpenAiCompatibleEssayGrader`) | Same essay, different prompt pipeline, model settings and quota; the learner gets a band and three comments instead of the practice result |

## Decisions (2026-11-28)

1. Item 6 reverses decision 5 of `plans/writing-grading-upgrade-plan/261111-1102-writing-grading-upgrade/plan.md`
   ("gate tests only share the template"): every Assessment essay is graded by Learning's `EssayGrader` through the
   bridge built for placement. Assessment's grader stays as the fallback, and gate tests keep the examiner hand-over.
2. Item 3 (merge the AI grading report backend) is not done for now.
3. Item 9 (alerting) is not done.

## Phases

| Phase | Work | Services | Depends on | Contract change |
| --- | --- | --- | --- | --- |
| 1 | [Background Writing grading in Learning](./phase-01-async-writing-grading.md) | learning, frontend | - | Yes: submit returns 202 `GRADING` |
| 2 | [One grader for every Assessment essay](./phase-02-shared-grader-for-tests.md) | assessment, learning, frontend | - (independent of 1) | Yes: events renamed, learner read renamed |

Order: phase 2 is smaller and reuses code merged today, so it can go first. Phase 1 is the larger change.

## Answered (2026-11-29)

- The learner may leave while an essay is graded; the result page reads it again until it is graded.
- The placement events were renamed `EssayGradingRequested.v1` / `EssayGradingCompleted.v1` before any deploy.

## Done, and what changed from the phase files

- Points cannot be debited by the job: Access only lets a learner debit their own wallet (`DebitPointsUseCase`). The job
  stores the grade as `PAYMENT_PENDING` and settles it at once only when nothing is owed (Premium); the learner's next
  read settles a paid one (`SettleWritingSubmissionUseCase`). `RestAccessClient` keeps requiring the learner's token.
- The submit endpoints keep HTTP 200 and answer `status: "GRADING"`; the web's submit calls wait for the grade by reading
  the submission, so the screens kept their error handling.
- Course test results do not show the AI essay detail: the examiner's grade is the one that counts.
- 2026-11-29, outside the phases: the off-topic cap now fires on Task 2 when the model marks every requirement of the
  question `NONE` (`Task2Checks.offTopic`); the prompt is unchanged. Task 1 is left to the wrong-data rules.

## Patterns (AGENTS.md §3.9)

- LLM through `common-llm` and `ResilientCall`, outside every transaction and lock.
- Jobs claim with `FOR UPDATE SKIP LOCKED` and a lease, so several instances are safe; add them to the scheduler table.
- Points are debited with the existing idempotency key (the submission), after the grade is stored, as today.
- Events through the outbox; consumers idempotent; contracts updated in the same PR.
