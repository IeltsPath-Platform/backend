# Verification, 2026-12-07

Branches: backend `feat/writing-first-attempt-mastery` (13 commits over `dev`), frontend `feat/writing-learning-redesign` (4 commits over `dev`).

| Suite | Result |
| --- | --- |
| common-events | 50 tests, green |
| assessment-service | 568 tests, green |
| content-service | 1574 tests, 0 failures, 1 skipped |
| learning-service (after the last fix) | 2547 tests, 0 failures, 2 skipped |
| frontend vitest | 3119 tests green; `RubricsPage.test.tsx` times out under load and passes alone |
| frontend tsc, eslint, build | clean |

Not verified:
- Real-LLM grading of SHORT prompts.
- Chart images (V162 W60-5, V163 Task 1 table) and demo PDFs w60-4/5/6 are not uploaded.
- No browser run of the lesson flow.

## Unresolved questions
1. Should examiner-only MOCK/QUIZ Writing essays count toward mastery? Today they lose Writing evidence.
2. Plans `261105-0015-examiner-review-mastery` and `261101-2358-first-attempt-suggested-review` are still `pending` although their code runs.
3. Recompute endpoint is guarded by CONTENT_AUTHOR, not ADMIN: intended?
4. `seed_demo_learner.py` still expects Content up to V157 and the old Writing flow.
5. AGENTS.md header version and changelog are not bumped.
6. V164 overwrites English KP descriptions that are NULL, blank or ASCII-only; all AI-authored seed prompts are PUBLISHED and need an IELTS examiner's review.
