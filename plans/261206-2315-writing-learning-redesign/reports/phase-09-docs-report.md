# Phase 9 docs report: Writing learning redesign

Status: DONE_WITH_CONCERNS. Docs only; no code, tests, migrations or plan files were edited. Nothing was committed.
Shell was unavailable (Bash refused to run), so `validate-docs.cjs`, `repomix` and `git log` were not run. All checks were made by reading code and files with Read, Grep and Glob.

## Files changed

| File | Change |
| --- | --- |
| `docs/contracts/lesson-writing-v1.md` | Removed the "changed 2026-12-07" history note from the completion rule; `passBand` is `null` (not absent) for SHORT; examiner GET returns `criterion` in `checklist`; Practice note for IELTS 6.0; error table fixed (a merged row) and extended (`EXAMINER_REQUIRED`, `NOT_REVIEWABLE`, `ESSAY_PROMPT_UNIDENTIFIED`, `ESSAY_PROMPT_INVALID`, word-range rule for SHORT); mastery bullet now says short-answer evidence comes from the checklist and MCQ on Writing writes none; plan numbers removed from the header. |
| `docs/contracts/human-review-v1.md` | `POST .../human-review` accepts `AWAITING_EXAMINER` essays (other statuses `409 NOT_REVIEWABLE`). |
| `docs/contracts/human-review-completed-v1.md` | Step 3 rewritten as the counting rule: evidence only when the essay counts for its prompt; when another essay holds the prompt, steps 2 to 6 are skipped (feedback and study points only). |
| `docs/contracts/ai-result-report-v1.md` | `WRITING_SUBMISSION` row includes SHORT and the prompt release; Practice essays not used in IELTS 6.0 Writing. |
| `docs/contracts/learning-content-internal-v1.md` | Stored SHORT spec example no longer shows `knowledgePointId` (served form only); publish refusal names `TOPIC_TEST`, `COURSE_TEST`, `PRACTICE_TEST`; note on the 27 seeded Writing review sets (`PS-WR-*`, V164, AI-authored). |
| `docs/contracts/lesson-learning-v1.md` | New bullet: MCQ on a Writing point writes no mastery (error-trap children exempt). `first_submission` for lesson essays follows the counting rule. Lesson-essay `error_code` is the most frequent correction code (the old "null" statement was wrong). Short answer reads no rubric. |
| `docs/contracts/free-practice-v1.md` | Mastery sentence: Writing-point MCQ excepted. |
| `docs/contracts/essay-revision-v1.md` | A revision writes evidence only when no other essay counts for its prompt. |
| `docs/system-architecture.md` | Examiner paragraph (§ async results): applied to mastery only for the counted essay; checklist PASS/FAIL for short answers. |
| `docs/local-development.md` | Demo setup loads Content `V156`–`V165` and Learning `V76`–`V78` (was `V156`–`V159`). |
| `docs/deployment.md` | New section "Writing learning redesign rollout" before "Optional observability": 6-step deploy order, migrations per service, reseed and rebuild steps with the real mechanisms, manual content notes. |
| `AGENTS.md` (§3.8, one line) | Essay evidence follows the per-prompt counting rule, not "first submission of the block". Header version and changelog not changed. |

Not changed (checked, consistent): `lesson-authoring-v1.md` (already lists SHORT), `question-publication-v1.md` (already SHORT-aware), `ai-policy.md` (essay fee applies to all lesson essays), `essay-prompt-template-*.txt`, `writing-progress-v1.md` (SHORT excluded by query), `human-review-completed-v1` wording for SHORT (verified), `thay-doi-nghiep-vu-truoc-sau-plan-moi.md` (a dated business-change record; left as history).

## Statements verified against code (kept or written)

- Lesson completion: `LessonCompletion`, `CompleteLessonUseCase` (`LESSON_HAS_EXERCISES`, `LESSON_HAS_WRITING`), `doneBlocks` (GRADED, or AWAITING_EXAMINER with an open request). `RevokeExaminerReviewUseCase` (cancel/expiry). Revoke takes the block back only when no other essay keeps it done.
- Examiner send path: `SubmitLessonEssayToExaminerUseCase` and `ExaminerEssaySubmission` order: validate, store AWAITING_EXAMINER, credit and review, then mark done. `EXAMINER_REQUIRED` 400. `POST /lessons/{lessonId}/essays/{blockId}/examiner-submissions` exists (`WritingController`).
- Short writing: `EssaySubmissionFlow.validate` (`minWords`–`maxWords`, `maxWords × 15` chars, `ESSAY_PROMPT_INVALID` 503); `EssayGrader.gradeShort` (prompt `SHORT_CHECKLIST@1+tplshort-v1`, template file exists, `<essay>` wrapping, `INVALID_GRADE` rule); `ShortChecklistRule` (PASS needs ≥3 words and must not quote given text; FAIL never downgraded); `passed` = all assessed items PASS (`WritingGrade.checklistPassed`).
- Fees: `learning.writing.point-cost` = 3 (config-repo); Premium pointCost 0 (`pointCost(premium)`); daily limits; `max-corrections` default 30.
- Response: `countsForMastery` (`WritingSubmissionViewAssembler`); `checklist` item fields; `rewrite`; top-level response is NON_NULL so `overallBand` is absent for SHORT.
- `passBand` has no NON_NULL annotation and no global Jackson inclusion setting, so it is `null` (doc corrected).
- `GET /lessons/{id}` question: `format`, `maxWords`, `checklist` are NON_NULL/NON_EMPTY, so absent for Task 1/2.
- Counting: `finish()` claims `counting.claim` before writing evidence; `release` on no-evidence; `ApplyHumanReviewResultUseCase` replacesAi/claim/feedback-only branches; `AiResultEvidenceDrop.ofEssay` releases the prompt for any essay; `ai-result-report` SCORE path only.
- Error codes present in code: `LESSON_HAS_WRITING`, `ESSAY_BLOCK`, `NOT_ESSAY_BLOCK`, `REQUEST_CONFLICT`, `GRADING_IN_PROGRESS`, `NOT_REVIEWABLE` (review request), `REVIEW_CANCELLED`, `EXAMINER_REQUIRED`, `ESSAY_PROMPT_UNIDENTIFIED` (503), `ESSAY_PROMPT_INVALID` (503), `INVALID_TASK` (400).
- Human review: `HumanReviewUseCase` (no rubric for SHORT, checklist-only request, `NOT_REVIEWABLE`); `HumanReviewResponse.ChecklistResult(code, judgment, criterion)`; `criterion` from prompt; `review` endpoints.
- Content: `ShortWritingSpec.problem` (format list, `minWords` 1..`maxWords`, `chartFacts` ≤2000, checklist ≤4 points, unique codes); `PublishContentPackageUseCase` refuses SHORT in TOPIC_TEST, COURSE_TEST and PRACTICE_TEST; `ShortChecklistResolver` adds `knowledgePointId` when serving; `SHORT_WRITING_ONLY` SQL (free-standing, exactly one question, SHORT); `shortWritingOnly` on search and availability requests; `questionId` on lesson and package items.
- Mastery: `WritingObjectiveFilter` and `WritingObjectiveEvidence.drops` (skill WRITING, not a trap child); used in lesson exercise, practice, free practice, review, diagnostic probe, assessment. Weights in config (`essay` 0.5, `human-review` 0.75, `error-trap` 0.3, `practice` 0.6).
- Rebuild mechanisms: `POST /api/learning/admin/rule-configs/recompute` (guarded by `hasRole('CONTENT_AUTHOR')`); `MasteryProfileMaintenance.startRecompute/recomputeAll`; `learning.mastery.rebuild-on-startup` (`MasteryProfileBackfillRunner`); production renderer has no `MASTERY` key.
- Migrations: learning `V76`–`V78` (no V79); content `V160`–`V165`; assessment `V39`.
- Demo mechanisms: `DEMO_DATA_ENABLED` (default true; production false), `seed_demo_learner.py` (`setup`, `seed --reset`, clears `kp_mastery_profiles`, cancels Premium), `scripts/demo-lesson-files/lessons.json` has W60-1..3 only.
- Manual content: V162 image asset for W60-5 and V163 image for `W6-TT-TASK1-DATA` (files not uploaded, per phase 7 report); W60-4/5/6 PDF stems absent from `lessons.json` (confirmed by grep).

## Could not verify (kept in the docs as written, or not changed)

1. `human-review-v1.md`: "the examiner's read does not send chart facts or the model answer" for SHORT. Not checked in Assessment's essay endpoint.
2. `human-review-v1.md`: a short review is not in `GET /api/assessments/examiners/me/completed` nor the band history. Not checked.
3. `deployment.md`: "a failure other than the listed codes leaves the credit spent" when Assessment is still old. Derived from `HumanReviewUseCase.refused` (code-level only, not run).
4. `learner-report-v1.md` and `admin-area-v1.md` (line 133, "proposed contract"): not read in full; not changed.
5. Whether Assessment's topic and course test paths drop Writing MCQ evidence in the same way as Learning's filter: code shows `writingFilter` in `ApplyAssessmentResultUseCase`; runtime not checked.
6. The V164/V165 headers say "AI-authored" (grep match); the wording was not re-read.

## Unresolved questions (for the user)

1. **Plan status (not changed, as instructed).** `261105-0015-examiner-review-mastery` and `261101-2358-first-attempt-suggested-review` are still `pending` although their code runs. Should their status change? Phase 9 says to ask first.
2. **Old evidence in non-demo data.** The rebuild does not remove `kp_evidence` rows, so any real learner data from before this release keeps old Writing MCQ and old-rule essay evidence. The plan has no cleanup. Is that acceptable if production has no such data yet? Otherwise a targeted cleanup is needed.
3. **Seed and deploy order.** V160–V165 ship in the same Content image as step 2, so the seed runs before Assessment V39 unless it is released separately. Should the seed be split into its own release, or should the order be accepted with the credit caveat above?
4. **Recompute permission.** `RuleConfigController` is guarded by `hasRole('CONTENT_AUTHOR')`, not ADMIN. Is that intended? The runbook states what the code does.
5. **Demo scripts outside docs (not edited).** `scripts/demo-learner-state/seed_demo_learner.py` expects Content up to V157 and the pre-redesign Writing flow, and `demo-adaptive-learning.xlsx` was not opened. Both need an update before the h2 demo.
6. **AGENTS.md header.** Version and "Cập nhật lần cuối" were not bumped for the §3.8 edit. Should they be?
7. **`docs/demo/course-ielts-5-5-mock-content-db.sql`** (demo SQL) was not reviewed for Writing essays.

## Metrics

- 12 files edited (11 docs plus AGENTS.md, one line).
- About 45 statements checked against code. About 15 corrections or additions to existing text.
- Validation: not run (shell unavailable). Link targets checked by Glob: `lesson-learning-v1.md`, `lesson-writing-v1.md`, `human-review-v1.md`, `assets/course-writing-charts/README.md` exist.
