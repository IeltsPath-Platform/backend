# Assessment integration fixes

Status: DONE — all five scoped fixes are implemented and focused verification passed. Ownership of Assessment directory fixes/tests and `frontend/src/features/admin/system/pages/{ServicesPage,DeadLetterPage}.tsx` is released to primary as of 2026-12-11 14:52 Asia/Bangkok. No other modules, shared source, or frontend files were edited. Primary owns global checks and documentation.

## Investigation milestone

- Confirmed listener retries currently use `basicNack` and broker DLX instead of confirmed shared retries.
- Confirmed HTTP directory client overwrites correlation context with a random UUID.
- Confirmed new untracked Assessment V85 follows historical V49; only the new migration will become V50.
- Confirmed discovery inserts all QA examiner IDs and reconciliation performs per-entry reads/writes.
- Reading existing graph and contracts before implementation. Focused tests have not run; one Assessment Maven invocation is reserved until implementation is complete and other Maven processes have stopped.
- Initial Git status required command-local `-c safe.directory=<repository>` because sandbox identity differs from repository owner. No global configuration changed.

## Verification

PASS: the single focused Assessment Maven run exited **0** with **49 tests passed across 12 classes, 0 failures, 0 errors, 0 skipped**. Started 2026-12-11 14:49:13 and finished 14:50:58 Asia/Bangkok. Native exit code was captured immediately after Maven, independently of PowerShell stderr warnings. The result JSON and final `NATIVE_EXIT_CODE=0` log line agree. No frontend tests/build/typecheck/lint/graph regeneration, broad backend suite, commit, push, or deployment was performed by this fixer.

## Implementation milestone

- Listener now uses injected shared `MessageRetry`; confirmed retry precedes ACK, confirmation errors propagate without ACK, and exhaustion/contract failures use `DeadLetterParking`. Shared `RetryTopology` routes final rejection to the registered DLQ. Existing queue/DLQ names remain unchanged.
- Removed the HTTP correlation override. Added real HTTP tests using the shared observability customizer and real `ResilientCall`, including a transient 503 retry.
- Renamed only new source V85 to V50. Discovery excludes already-known/deleted identities before DISTINCT/ORDER/LIMIT 50. Existing V13 index `(examiner_id, created_at DESC)` covers QA discovery; V50 adds a partial `(lease_token, user_id)` index for the bounded reconciliation fence instead of a redundant QA index.
- Reconciliation now locks at most 50 claimed, unexpired, token-matched IDs in one query, batch-upserts accepted entries, then releases answered IDs once. Missing response IDs retain their lease for retry. Revision/deletion upsert predicates are unchanged.
- ServicesPage and DeadLetterPage metadata require their identity-scoped cursor list's success status. Refresh handlers/timers remain unchanged.
- Existing graph inspected: `backend/graphify-out/2026-12-11/graph.json` identified MessageRetry, RetryTopology, DeadLetterParking, Assessment deletion adapter and migration test. Graph was not regenerated.
- Focused listener/topology/HTTP tests added; database concurrency/bounds tests in progress. Maven has not run. Other Java processes are present, so test scheduling will be checked before starting.

## Ready for focused verification

- Added eight real PostgreSQL projection tests: 121 distinct candidates with duplicate QA rows, two workers with held row locks, one fence/batch/release for 50 entries, dropped/unclaimed/foreign response IDs, expired/replaced leases, revision/deletion/missing-identity invariants, oversized batches, and V50 schema/index assertions. New integration tests require Docker rather than silently skipping.
- Historical table-count regression is explicitly pinned to V49 (36 tables); its V50 assertions now live in the new projection test (38 tables). Existing ClosedFallbackReviewsMigrationTest already explicitly targets V49 and was preserved.
- Added Assessment test-only correlated-confirm/returns/mandatory defaults, matching production config, because the shared retry bean correctly rejects Spring contexts configured without publisher confirms.
- Read-only static checks: scoped `git diff --check` passed for backend and the two frontend files. No historical migration source is modified. Generated target/classes currently contains V50 and no stale renamed V85, so no removal was needed.
- Docker server 29.1.3 is available. At 2026-12-11 14:07 Asia/Bangkok, primary's `target/verify-admin-search.ps1` is running Content then Learning then Gateway suites. Assessment Maven remains NOT STARTED to avoid overlap. Ready to claim the test slot after that pipeline completes.

## Unresolved / handoff

No unresolved owned implementation failures remain. Ownership is released. Primary retains broad backend checks, frontend runtime/tests/build/typecheck/lint, frontend fixture updates outside this scope, and global documentation. The focused runner has exited; no waiting helper remains. Exactly one Assessment Maven invocation ran after primary's runner exited. No tests were skipped and no assertions were weakened.

## Exact owned files

Under `backend/services/assessment-service/`:

- `src/main/java/com/ieltspath/assessment/infrastructure/messaging/StaffDirectoryListener.java`
- `src/main/java/com/ieltspath/assessment/infrastructure/messaging/StaffDirectoryMessagingConfig.java`
- `src/main/java/com/ieltspath/assessment/infrastructure/client/RestStaffDirectoryClient.java`
- `src/main/java/com/ieltspath/assessment/infrastructure/persistence/adapter/JdbcStaffDirectoryProjection.java`
- `src/main/resources/db/migration/V50__admin_search_and_staff_directory.sql` (renamed new/unapplied V85; historical sources untouched)
- `src/test/java/com/ieltspath/assessment/infrastructure/messaging/StaffDirectoryListenerTest.java` (new)
- `src/test/java/com/ieltspath/assessment/infrastructure/messaging/StaffDirectoryMessagingConfigTest.java` (new)
- `src/test/java/com/ieltspath/assessment/infrastructure/client/RestStaffDirectoryClientTest.java` (new)
- `src/test/java/com/ieltspath/assessment/infrastructure/persistence/StaffDirectoryProjectionIntegrationTest.java` (new)
- `src/test/java/com/ieltspath/assessment/infrastructure/persistence/DropGradingPointCostsMigrationTest.java`
- `src/test/resources/application.properties`

Frontend:

- `frontend/src/features/admin/system/pages/ServicesPage.tsx`
- `frontend/src/features/admin/system/pages/DeadLetterPage.tsx`

This report is the only plan/documentation file changed. Disposable runner/output files are under `backend/target/`.

## Focused command and artifacts

Working directory: `backend`; Java 21 (`D:/jdk-21`), `MAVEN_OPTS=-Xmx512m`.

```powershell
mvn.cmd -q -pl services/assessment-service -am test '-Dtest=StaffDirectoryListenerTest,StaffDirectoryMessagingConfigTest,RestStaffDirectoryClientTest,StaffDirectoryProjectionIntegrationTest,AssessmentCursorSearchIntegrationTest,AssessmentSearchControllerTest,MigrationVersionUniquenessTest,ClosedFallbackReviewsMigrationTest,DropGradingPointCostsMigrationTest,DeadLetterReplayConfigTest,UserDeletionPurgeIntegrationTest,AssessmentPrometheusSecurityIntegrationTest' '-Dsurefire.failIfNoSpecifiedTests=false' '-DargLine=-Xmx768m'
```

- Runner: `target/run-assessment-integration-fixes.ps1`
- Scheduling: `target/assessment-integration-fixes-schedule.log`
- Maven output: `target/assessment-integration-fixes-tests.log`
- Native exit code and fresh XML totals: `target/assessment-integration-fixes-tests-result.json`
- Runner captures `$LASTEXITCODE` immediately after Maven and propagates it; only XML files written after this run starts count toward the result.

Final native exit code: **0**. Passed: **49**. Failed: **0**. Errors: **0**. Skipped: **0**.

| Focused test class | Passed |
| --- | ---: |
| StaffDirectoryListenerTest | 11 |
| StaffDirectoryMessagingConfigTest | 3 |
| RestStaffDirectoryClientTest | 4 |
| StaffDirectoryProjectionIntegrationTest | 8 |
| AssessmentCursorSearchIntegrationTest | 11 |
| AssessmentSearchControllerTest | 3 |
| MigrationVersionUniquenessTest | 1 |
| ClosedFallbackReviewsMigrationTest | 2 |
| DropGradingPointCostsMigrationTest | 1 |
| DeadLetterReplayConfigTest | 1 |
| UserDeletionPurgeIntegrationTest | 3 |
| AssessmentPrometheusSecurityIntegrationTest | 1 |

The new tests cover success ACK ordering, positive/negative/missing publisher confirms, publish failure with no early ACK, exhausted/invalid payload DLQ ordering, durable retry topology, startup confirm validation, real HTTP correlation propagation through a 503 retry, bounded discovery, concurrently held leases, one fence/batch/release for 50 entries, expired/replaced tokens, dropped/unclaimed/foreign response IDs, monotonic revisions, deletion protection, and migration resources/indexes. Existing use-case tests verify the HTTP lookup occurs outside transactions and rejects an outer transaction.

Final read-only checks also passed (exit 0):

```powershell
git -c safe.directory=C:/Users/Admin/OneDrive/Desktop/capstone-fall26/backend -C backend diff --check -- services/assessment-service
git -c safe.directory=C:/Users/Admin/OneDrive/Desktop/capstone-fall26/frontend -C frontend diff --check -- src/features/admin/system/pages/ServicesPage.tsx src/features/admin/system/pages/DeadLetterPage.tsx
git -c safe.directory=C:/Users/Admin/OneDrive/Desktop/capstone-fall26/backend -C backend diff --exit-code -- services/assessment-service/src/main/resources/db/migration
```

The last command reports no tracked historical migration changes. Source and generated resources contain V50 and no renamed V85. Frontend inspection confirms both metadata gates require `status === 'success'`; refresh timers, handlers, and cursor-hook behavior are preserved. Frontend execution checks were intentionally not run under the delegated scope; they are primary's work.

### Scheduling checkpoint — 2026-12-11 14:37 Asia/Bangkok

Implementation is complete, but primary's Content Maven process (235992), owned by pipeline PowerShell process 231760, is still running. Its pipeline also schedules Learning and Gateway. Assessment has invoked Maven **zero times**. The waiting helper now guards primary process 231760 as well as all Maven processes, preventing overlap during inter-module report collection; the initial helper was intentionally stopped before Maven to strengthen that guard. A request to reserve the next focused Assessment slot was sent asynchronously. Ownership remains with this fixer; test results and final handoff are pending.

### Focused run started — 2026-12-11 14:49:13 Asia/Bangkok

Primary's runner exited and the idle checks passed. The single authorized Assessment Maven invocation has now started. Compilation completed and focused HTTP/controller tests are running; final native exit code and fresh XML totals remain pending. Ownership remains with this fixer.

### Final handoff — 2026-12-11 14:52 Asia/Bangkok

All 49 focused tests passed, native Maven exit 0, with zero failures/errors/skips. The final Spring context check passed with the test publisher-confirm settings. Final scoped diff checks passed; historical migration sources remain untouched and both metadata gates are present. The runner exited normally and ownership is released. No unresolved owned issue remains; primary can proceed with its remaining global checks and documentation.

DONE — ownership released.
