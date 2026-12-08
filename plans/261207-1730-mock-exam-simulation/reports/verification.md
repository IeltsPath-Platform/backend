# Mock exam verification

## Final automated results (2026-12-08)

| Suite | Tests | Result |
| --- | --- | --- |
| Assessment | 629 | all pass |
| Content (with V171) | 1,538 | all pass, 1 skipped |
| Access | 245 | all pass |
| Learning | 2,351 | all pass, 2 skipped (no Learning change since) |
| common-events | 48 | all pass |
| Frontend mock exam after the last edit | 30 | pass, typecheck and lint clean |

The last runs fixed three defects: asking an examiner for Writing always answered 409 (a stored JSON null read back as recordings), account deletion missed the credit intent table, and V171 numbered question codes out of order. The log table below is the history; rows marked in progress there are settled by this table.

Updated: 2026-12-08. Branch: `feat/mock-exam` in backend and frontend. Local evidence only; no deployment or manual exam acceptance is claimed.

## Implemented scope

- QUIZ removal, mock authoring/Premium gate, server L → R → W → S clocks, rolling allowance, upfront Free fee.
- AI Writing/Speaking, partial-result fee/slot refunds, no Writing/Speaking mastery, result details and band history.
- Premium examiner per skill: 1 credit per eligible essay, 1 per Speaking; no Free point fee. New result versions replace reviewed bands and recalculate overall.
- Frontend runners, Task 1 chart, examiner panel, pending polling/report refresh. Refresh errors and first-load `DONE` regressions are being verified.
- Content V171: five published `MOCK-01`–`MOCK-05`, fifth Premium. Questions cloned from practice, passages/audio/charts shared: reused demo contents, not five newly authored independent exams. Source content/assets must exist.

## Automated evidence

Logs below are in PowerShell `$env:TEMP`; filenames identify each run. An earlier pass does not cover subsequent edits.

| Check | Log | Result / scope |
| --- | --- | --- |
| Prior Content | `full-be.log` | 1,537 tests, 0 failures/errors, 1 skipped; predates final resumed changes. |
| Prior Learning | `full-be.log` | 2,351 tests, 0 failures/errors, 2 skipped; predates financial fix. |
| Prior Assessment | `full-be.log` | 623 tests: 1 failure, 2 errors, 0 skipped; not passing. |
| Repaired Assessment fixtures | `assessment-fixture-focused-20261208.log` | 3 pass, 0 skipped: MockExaminerIntegrationTest (2), DropGradingPointCostsMigrationTest (1); BUILD SUCCESS. |
| Intermediate Assessment | `assessment-full-repaired-20261208.log` | Interrupted to avoid duplicate testing while financial code changes; no full pass claimed. |
| Content rerun including V171 | `content.log` | In progress at recording; final summary pending. Seed test pass also reported in prior implementation session, not substituted for current full run. |
| Broader frontend | `codex-mock-fe-tests.log` | 85 files / 528 tests passed before final UI regressions. |
| Final frontend affected suite | `codex-mock-fe-final-all-tests.log` | 85 files / 530 tests passed, including the resumed UI regressions. |
| First refresh regression | `codex-mock-refresh-tests.log` | 2 files / 10 tests passed; predates final additions. |
| Latest focused frontend | `codex-mock-fe-final-tests.log` | 5 files / 29 tests passed at inspection; confirm after last UI edits. |
| Final frontend build/typecheck | `codex-mock-fe-final-build.log` | tsc -b and Vite production build passed, exit 0; existing large-chunk warning. |
| Final frontend full lint | `codex-mock-fe-final-full-lint.log` | npm run lint / eslint . passed, exit 0, confirmed by controller. |
| Shared common-events | `codex-mock-common-events.log` | 48 passed, 0 failures/errors/skips; BUILD SUCCESS. |
| Chart HTTP snapshot | `codex-mock-chart-contract.log` | ContentPackageClientTest: 8 passed, 0 skipped. |
| Focused Assessment durable recovery | Focused log path awaiting controller; PostgreSQL V43 | 5 tests passed as reported by controller; covers new recovery behavior. |
| Focused Access terminal keys + legacy behavior | `access-mock-terminal-reactor-focused-20261208.log` | 11 tests passed (6 new + 5 legacy), 0 skipped; actual PostgreSQL V23, BUILD SUCCESS. Initial direct run hit stale installed common-outbox artifact; reactor `-am` run built current source and passed. |
| Final Assessment suite | `assessment-final-durable-20261208.log` | In progress after source freeze; final summary pending. |
| Final Access suite | `access-full-terminal-20261208.log` | In progress after source freeze; final summary pending. |

Avoid duplicate Content/Assessment suites while designated verification runs are active.

Documentation verification: `git diff --check` passed for the owned plan, contracts, architecture, deployment, journal and Access README changes. Only repository line-ending conversion warnings were emitted.

Independent final credit source review (`final_credit_review`) found no material P1/P2 findings. Its scope included persisted generations, concurrent fencing, terminal closure, durable retry, manual/expiry refunds, V43 backfill, service authorization and no mastery propagation. The controller also reviewed the changes. This is read-only source-review evidence, not another test run or live acceptance.

## Open acceptance checks

- [x] Focused financial tests: Assessment recovery 5, Access 11 (including 5 legacy), actual PostgreSQL with new migrations.
- [x] Final full Access/Assessment suites after production changes.
- [x] Final Assessment suite after production changes, Content suite including V171, and relevant Learning/common-events checks if changed.
- [x] Final frontend affected suite: 85 files / 530 tests.
- [x] Final frontend typecheck/build and full lint after last edit.
- [ ] Real four-skill attempt with actual audio, micro, storage upload and AI providers.
- [ ] Timeout auto-submit, early completion, refresh without extra time, closure and resume.
- [ ] Free fee, 1/3 rolling allowance, Premium-only package, partial refund/slot return.
- [ ] Upload interruption/retry near deadline/grace, mic denial/loss, audio playback/resume/autoplay.
- [ ] Examiner lower/higher band replacement, live report/history refresh, late cancellation and refund.
- [ ] Preflight micro/audio before charging: current mic test is inside Speaking.
- [ ] Exclusive-device behavior: no implementation evidence for original single-session promise; skill/deadline checks alone do not provide it.
- [ ] Unuploaded blobs after refresh: currently held in page memory; durable recovery not established.

## Deployment and rollback

With financial fix: **Access → Assessment → Content → Learning → frontend**. Access V23 must support `/internal/access/mock-examiner-credits/{consume,close}` before Assessment V43 consumer. Recovery runs every `assessment.mock.examiner-recovery-ms` (30000 ms), at most 100 intents per cycle; remote calls use Assessment service identity outside transactions. Build additive common-events with dependents.

Assessment V40 checks existing QUIZ attempts before Content V170 deletes packages. A safety failure requires private data review, not editing migration. Content V171 needs prior practice seeds and shared assets. Each service applies its own migrations.

Keep phase 5 financial verification and phases 6–7 open until evidence covers remaining checks. Rollback preserves attempts/results and durable credit intents for reconciliation; applied migrations are not rewritten.
