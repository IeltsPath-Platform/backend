# Assessment / Learning / monitoring progress

Status: DONE_WITH_CONCERNS (2026-12-11). See assessment-monitoring-implementation.md for final evidence and remaining primary verification.

- Read approved plan/report and existing blind queue, QA, work queue contracts; used `graphify query` for discovery.
- Adding dedicated cursor read paths; preserving claim/grading/write APIs and existing clients.
- Directory contract not present yet. Need `StaffDirectoryChangedV1` exchange/routing constants, durable revision (including tombstones), internal <=50-ID seed lookup with service identity. Name projection will refuse incomplete name searches and reconcile outside transactions.
- Primary configuration needed: optional `app.search.cursor-secret`, `app.search.cursor-ttl` (default PT30M); fallback existing `app.auth.internal-jwt-secret` in Assessment/Learning and Gateway auth internal secret. Gateway snapshots require shared Redis, TTL 60 seconds.
- No frontend tests/build/typecheck/ESLint/graph refresh will be run by this worker.
- Baseline Git status needs per-command `-c safe.directory=...` in sandbox; no global Git configuration changes.

## Implemented so far

- Learning work-item cursor API and Assessment queue/completed/QA/quality queries. Grading counts derive from common SQL predicates and cursor-retained time.
- User directory contract read; projection consumer, leased <=50-ID reconciliation, tombstone defense added. New Assessment V85, Learning V86 only.
- Cursor config reads app.auth.internal-jwt-secret fallback in all three modules; optional app.search.cursor-secret and app.search.cursor-ttl=PT30M.
- Initial compile blocked by sandbox network; authorized elevated Maven compile succeeded after correcting an import. New directory additions still to be validated.
- Need primary to disable assessment.staff-directory.reconcile-enabled in broad context fixtures if those fixtures do not own a database; normal runtime defaults enabled.
- Frontend and Gateway snapshot wiring in progress.

## Integration status

- Owned list pages now use useCursorList and direct /search APIs: Writing/Speaking queues + completed, QA queue/mine/quality, Learning work queue, Gateway services/DLQ.
- Gateway metadata fanout uses 4 bounded workers, ResilientCall, timeout, 8 fixed owners, internal ADMIN JWT, Redis-only 60-second immutable snapshots. Missing owners stay explicit/null, replay and <=50 peek remain per-owner.
- Docker available with authorized elevated execution. Focused PostgreSQL cursor and architecture tests are running.
- Additional Content contract needed for examiner error pickers (inside owned Writing/Speaking grading screens): active error types /search accessible to EXAMINER; Writing exclusion of SPK_ codes and categories GRAMMAR,VOCABULARY,COHERENCE,TASK,SPELLING_NUMBER; Speaking SPK_ prefix. Need bounded code lookup for selected draft codes to retain current validation without loading all errors. Primary/Content worker please document endpoint and skill/code filters. No Content/shared modifications made here.

## Verification update

- Learning: WorkItemCursorSearchIntegrationTest 1/1 and ArchitectureTest 3/3 passed on PostgreSQL Docker.
- Assessment: controller permission/binding tests 2/2 passed; quality legacy tests 3/3 passed. PostgreSQL tests caught deadline timestamp inference, now explicitly cast; fixture constraints corrected without changing production constraints. Re-run in assessment-focused-tests.log.
- Gateway: real Redis snapshot tests 5/5 passed; security suite still running.
- Legacy qualityWithNames and directory orchestration use Propagation.NEVER: remote calls cannot run with an outer transaction holding locks. Reconciliation's leased claim and apply each use short separate transactions.
- Found an additional examiner notification redirect loading a truncated queue: now asks the search endpoint for the specific job ID. Dashboard no longer merges 100-row status pages; it uses one globally ordered bounded server sample and true total.
- No frontend checks executed. Self-review uses ck:code-review, no agents spawned.

## Picker contract required now

- Confirmed prefix `SPK_`. Examiner UI now targets `/api/content/admin/error-types/search?active=true&skill=WRITING|SPEAKING&category=...&q=...&sort=code` with normal cursor metadata.
- Please add `skill` and `codes` to ERROR_TYPES allowlist and SQL. WRITING means categories GRAMMAR,VOCABULARY,COHERENCE,TASK,SPELLING_NUMBER and excluding literal SPK_ prefix. SPEAKING means literal SPK_ prefix. Do not require APPROVED (all ACTIVE codes are permitted today).
- Draft labels/validation use same endpoint with `codes=<comma separated <=50 codes>&size=50&active=true&skill=...`, serial bounded chunks only for selected codes. Please apply unique exact-code matching before paging. No catalog enumeration or post-page skill filtering.
- Fresh focused results: Assessment 8 SQL/projection/transaction + 2 controller + 3 legacy names + 1 architecture passed; Gateway Redis 5 + security 6 passed. Adding malformed-date and missing-metadata checks before full suites.

## Current integration and verification

- Completed-date inputs now send local-day UTC boundaries with an exclusive upper bound. Picker selections survive filter/search changes; selected draft codes are looked up in <=50-code batches.
- Dashboard uses server ATTENTION_FIRST rank (overdue, due soon, in progress, available waiting, attempt-only waiting), with actual rank/timestamp/UUID keyset continuation. This fixes a progress item hidden behind >50 older waiting items. Existing claim/grading actions remain unchanged.
- Missing/null DLQ message counts now fail that owner explicitly, never zero; per-instance UNKNOWN health is marked partial. Added HTTP fanout/discovery-boundary tests and Learning EXAMINER endpoint tests.
- Full owned service reactor test command running: `mvn -q -pl services/assessment-service,services/learning-service,infra/api-gateway -am test`; output `assessment-learning-gateway-full-tests.log`.
- Frontend source reviewed and whitespace checked only. Existing FE test fixtures still target old page/array endpoints and will need primary's final test migration; no FE test/build/typecheck/ESLint was run here.

## Full-suite update

- Gateway new tests all passed: Redis snapshot 6, metadata HTTP fanout/null count/discovery timeout 3, security 6. Full Gateway suite reached a 5-second timeout in existing `PublicApiDocsEnabledTest.apiDocumentationIsPublicWhenEnabled`; no assertion regression. Isolated re-run in `gateway-public-docs-retest.log`.
- Reactor stopped at Gateway before Assessment/Learning. Continued those suites via `mvn -q -pl services/assessment-service,services/learning-service -am test` (`assessment-learning-full-tests.log`). No tests disabled or timeout assertions weakened.

- Gateway full-suite exact result: 95 tests, 0 assertion failures, 1 timeout, 0 skipped. The timeout was `PublicApiDocsEnabledTest`; isolated identical test PASSED (exit 0, one test), no source/test timeout change.
- Final monitoring follow-up adds service display-name search (`api gateway`) and owner badge counts honoring q/includeEmpty while omitting the owner facet's own service filter. Focused final Redis/HTTP tests in `gateway-monitoring-final-tests.log`.

- Content contract read again: current sort allowlist uses `code`, so examiner picker adapters now use `sort=code`. Current SearchAdminContentUseCase excludes ERROR_TYPES from examinerResource: primary/Content must permit EXAMINER for this active catalog, add skill/codes filters, and enforce ACTIVE for that role. This is a concrete cross-worker integration blocker, not a request for approval.

- Full Learning suite encountered a RabbitMQ Testcontainers startup timeout in LearningDeadLetterReplayIntegrationTest (waiting for Server startup complete), unrelated to cursor assertions. Suite continues; will report exact counts.
- Self-review found the new Learning MVC test's generated test secret was raw UUID rather than existing security's base64-encoded32-byte format. Fixture corrected before handoff; the already compiled full-suite JVM may still show the old fixture failure, so a focused rerun is required after it ends. Production configuration is unchanged.

- Final Assessment focused command exited0: AssessmentCursorSearchIntegrationTest10 (including >50 waiting-item urgency and real proxy lease/HTTP boundaries), AssessmentSearchControllerTest3 (including malformed dates), ExaminerQualityNamesTest3, ArchitectureTest1. Total17 passed,0 skipped.
- Final Gateway focused exited0:7 Redis/search +3 HTTP fanout tests passed. Full Learning is still progressing; its old compiled MVC fixture failed as expected and source correction is waiting for focused re-run. Full suites have not been claimed green.

- Stopped only owned Learning Surefire PID232388 after recorded failures; completed-report count at stop: 90 classes, [515, 0, 4, 0] (tests/failures/errors/skips). This is partial, not a full-suite pass. New runs: learning-final-focused-tests.log (cursor/MVC/Architecture/Rabbit retry) and assessment-full-tests.log (full Assessment reactor).

- Learning MVC retry caught a real contract issue: malformed `size` inherited legacy422 handling. Added controller-local400 handling for conversion errors, preserving legacy endpoints'422 contract; added malformed includeTotal coverage. A narrow MVC/architecture rerun follows the active focused run.

- Final Learning binding + Architecture rerun exited0:3 MVC +3 architecture passed. Together with the prior final SQL1 and RabbitMQ retry1, all8 targeted Learning checks pass;0 skipped. Full Learning remains explicitly partial (515 completed tests before stop), not a green full-suite claim.

- Cross-worker blocker resolved at source: Content now permits EXAMINER ERROR_TYPES, enforces ACTIVE, preserves DRAFT availability and Writing categories/non-SPK_ or Speaking SPK_ SQL, and supports exact codes <=50. Adapter uses supported sort=code. Content SQL/controller verification remains its owner's responsibility; primary owns combined frontend verification.
- Reconfirmed Learning final XML: MVC3 + Architecture3, all passed. Scoped frontend and backend git diff --check passed (line-ending notices only). Full Assessment is still running; at 13:39 it had52 completed classes/254 tests,0 failures/errors/skips. This is a progress count, not final suite status.

- Deletion invariant review found the two new directory tables were not classified by the existing all-person-columns purge test. Fixed actual handling: delete staff_directory_sync work, retain a nameless staff_directory tombstone, and create that tombstone even when UserDeleted arrives first. In-flight old directory snapshots must respect the authoritative deletion event marker. Added a real PostgreSQL concurrent-lock regression and extended the existing purge assertions; focused rerun waits for the active Assessment suite to finish. No applied migration changed.

- Full Assessment reactor finished:740 tests,6 assertion failures,0 errors,0 skipped (assessment-full-tests.log). Failures: DLQ expectation omitted the new queue1; legacy migration test targeted latest while asserting49 (2); schema table-count expectation did not include the two new tables1; deletion invariant/purge coverage2. All six causes are corrected in source without editing applied migrations or weakening behavior assertions. Final focused command includes cursor/controller/legacy names/Architecture plus all four failing classes; running as assessment-final-regression-tests.log.

- Final regression XML shows25/25 passed,0 skipped: cursor SQL/projection/concurrent deletion11, MVC3, legacy names3, Architecture1, deletion purge3, DLQ routes1, V49 compatibility2, table preservation1. PowerShell returned1 because Mockito writes its JDK-agent warning to stderr (NativeCommandError); no Maven [ERROR] exists and every test report is green. Running one identical confirmation with explicit $LASTEXITCODE capture in assessment-final-verified-tests.log to avoid misreporting a shell status as a Maven failure.

- Final confirmation finished: Maven exit0,25/25 Assessment tests passed,0 failures/errors/skips. Includes all six previously failing assertions and the new concurrent deletion test. No test JVM owned by this worker remains running. Complete handoff: assessment-monitoring-implementation.md; status DONE_WITH_CONCERNS for incomplete broad Learning and primary frontend/production-scale verification, not an unfinished owned implementation.
