# Assessment / Learning / monitoring implementation

Status: DONE_WITH_CONCERNS — full owned implementation complete; final focused checks passed. Updated 2026-12-11.

## Delivered behavior

- Assessment uses signed, principal/permission/filter-bound SQL keysets and size+1. Filters/counts run before paging. One grading query spans QUEUED/PROCESSING and preserves the draft-as-in-progress rule, chosen-examiner/pool privacy, and blind response projection. QA excludes self review, respects claim expiry, and scopes mine to the reviewer. Completed history remains the current examiner's structured reviews.
- Queue counts ALL/QUEUED/PROCESSING/DUE_SOON/OVERDUE apply q/skill/source/task/permission, omit the tab's workState/deadline, and share a cursor-retained asOf. Selected total applies every filter. Due soon remains 36–48 hours; overdue >=48 hours. ATTENTION_FIRST globally orders dashboard urgency before its bounded sample.
- Quality joins the local directory before name/ID filtering and aggregate sorting. Incomplete seed returns 503 STAFF_DIRECTORY_UNAVAILABLE. Null/deleted names use a stable UUID tie-breaker. Search never calls User. Legacy qualityWithNames keeps its fallback response while prohibiting HTTP inside an outer transaction.
- StaffDirectoryChangedV1 accepts strictly greater revisions. Account deletion clears sync work and keeps a nameless directory tombstone, including when deletion arrives before a first name event; authoritative deletion also wins against an already-running stale insert snapshot. Durable tombstones plus deleted_users protect deletion. Reconcile claims <=50 local examiner IDs with SKIP LOCKED and a two-minute lease, ends that transaction, calls User through ResilientCall with Assessment service identity, then applies/releases in a separate transaction. Stale workers cannot write.
- Learning preserves EXAMINER scope, ID/subjectRef search, queue/status/kind filters, existing subject enrichment, and sync/write behavior. Keysets use createdAt/UUID.
- Gateway owns technical queries only. DLQ fanout covers exactly eight owners with bounded concurrency/timeouts/resilience and internal ADMIN JWT. Missing owners/counts remain explicit. Immutable shared Redis snapshots last 60 seconds; no in-memory fallback. Owner count facets apply q/includeEmpty and omit only service. Existing health responses, owner replay, and <=50-message head peek remain compatible.
- Owned frontend lists use useCursorList and direct APIs with actual hasMore/totals. Completed dates convert local days to UTC [from,to). Writing/Speaking pickers search Content and retain selections; saved draft labels/validation use exact-code lookups in <=50-code batches.
- Claim/grading writes, chosen teacher, TEST/MOCK, point charging/refunds, replay APIs, and legacy endpoint response shapes were not changed by this worker.

## New APIs

All use q,size(1–50; default20),cursor,includeTotal,sort and CursorPage. Queue responses add counts. Monitoring adds checkedAt,partial,unavailableServices,messageCounts.

| GET path | Permission, filters, sort |
|---|---|
| /api/assessments/grading-jobs/search | EXAMINER; mode=HUMAN,status CSV,skill,source,task,deadline,workState; DUE_FIRST/DUE_LAST/CREATED_ASC/CREATED_DESC/ATTENTION_FIRST |
| /api/assessments/examiners/me/completed/search | EXAMINER owner; skill,source,from,to; COMPLETED_DESC/ASC, null completion last |
| /api/assessments/qa-reviews/queue/search | CONTENT_AUTHOR; q,skill,source,task,deadline/status; DUE_FIRST/DUE_LAST/CREATED_ASC/DESC |
| /api/assessments/qa-reviews/mine/search | CONTENT_AUTHOR owner; same; also CLAIMED_ASC default |
| /api/assessments/admin/examiner-quality/search | CONTENT_AUTHOR; folded name/UUID; DIFFERENCE_DESC/COUNT_DESC/RATE_DESC/NAME_ASC |
| /api/learning/admin/work-items/search | EXAMINER; queue=EXAMINER,status,kind; CREATED_ASC/DESC |
| /api/admin/system/services/search | ADMIN; serviceId/display-name q,status; NAME_ASC/STATUS_ASC/INSTANCES_DESC |
| /api/admin/system/dead-letter-queues/search | ADMIN; service/queue/scope q,service,includeEmpty; NAME_ASC/MESSAGES_ASC/DESC |

## Configuration for primary

- All owned modules add common-search; Gateway also adds common-resilience.
- Optional app.search.cursor-secret falls back to app.auth.internal-jwt-secret (configured strong secret >=32 UTF-8 bytes). app.search.cursor-ttl defaults PT30M. Separate purpose names: assessment / learning / apigateway. Instances of a service must share the configured secret. No production secret added.
- Gateway requires configured shared Redis; monitoring snapshot TTL is fixed60 seconds.
- Assessment uses existing assessment.user.base-url and AssessmentServiceTokenProvider for POST /internal/users/staff-directory/v1/lookup.
- assessment.staff-directory.reconcile-enabled defaults true; reconcile-delay-ms and reconcile-initial-delay-ms default30000. Existing assessment.messaging consumer/retry properties apply to the durable directory queue and its replay registration. Context fixtures without a database can disable the scheduler.
- New migrations only: Assessment V85__admin_search_and_staff_directory.sql; Learning V87__work_item_cursor_search.sql. No applied migration or Assessment V84-or-earlier was edited.

## Integration and remaining verification

1. Content dependency has landed and was source-verified: ERROR_TYPES permits EXAMINER; SQL forces ACTIVE without an APPROVED restriction, applies Writing categories/non-SPK_ or Speaking SPK_ predicates, and exact codes before paging. Both code and CODE_ASC sorts work. Owned adapters use code and selected-code batches <=50. Content owns its backend verification; primary owns combined browser/Network verification.
2. Primary owns final permitted frontend verification (typecheck/ESLint and browser/Network) and shared navigation search registration. No frontend tests/build/typecheck/ESLint were run here; verification was source review and scoped git diff --check. Existing FE fixtures still need cursor endpoint/response updates, roles in auth mocks, and radio/checkbox picker interactions if frontend testing is later authorized.
3. Primary owns optional config-repo environment mapping and final combined-worker verification. Production-sized EXPLAIN/latency measurement was not performed; no production performance claim is made.

## Verification

- Final Assessment verification: `mvn -q -pl services/assessment-service -am test '-Dtest=AssessmentCursorSearchIntegrationTest,AssessmentSearchControllerTest,ExaminerQualityNamesTest,ArchitectureTest,UserDeletionPurgeIntegrationTest,DeadLetterReplayConfigTest,ClosedFallbackReviewsMigrationTest,DropGradingPointCostsMigrationTest' '-Dsurefire.failIfNoSpecifiedTests=false'` passed25/25,0 failures/errors/skips; Maven exit code0 captured explicitly. Breakdown: SQL/projection/concurrent deletion11, MVC3, legacy names3, Architecture1, account purge3, DLQ routes1, V49 migration compatibility2, table preservation1. All six full-suite failures pass in this rerun. Log: assessment-final-verified-tests.log. The earlier identical rerun also had25 green XML tests but PowerShell status1 from a Mockito stderr warning; it is retained as assessment-final-regression-tests.log.
- Compile passed: `mvn -q -pl services/learning-service,services/assessment-service,infra/api-gateway -am compile -DskipTests`.
- Initial focused PostgreSQL: AssessmentCursorSearchIntegrationTest8, AssessmentSearchControllerTest2, ExaminerQualityNamesTest3, Assessment ArchitectureTest1 passed. Learning WorkItemCursorSearchIntegrationTest1 + ArchitectureTest3 passed.
- Full reactor command: `mvn -q -pl services/assessment-service,services/learning-service,infra/api-gateway -am test`. Stopped at Gateway:95 tests,0 failures,1 timeout,0 skipped. Existing PublicApiDocsEnabledTest exceeded its5-second response timeout. Identical isolated rerun passed1/1, exit0, without changing timeout settings.
- Gateway final focused: `mvn -q -pl infra/api-gateway -am test '-Dtest=MonitoringSearchIntegrationTest,DeadLetterMetadataClientTest' '-Dsurefire.failIfNoSpecifiedTests=false'` passed10/10 (7 Redis/search +3 HTTP). InternalPathSecurityTest passed6/6 in the full run.
- Earlier Assessment focused: `mvn -q -pl services/assessment-service -am test '-Dtest=AssessmentCursorSearchIntegrationTest,AssessmentSearchControllerTest,ExaminerQualityNamesTest,ArchitectureTest' '-Dsurefire.failIfNoSpecifiedTests=false'` passed17/17: SQL/projection/transaction10, MVC3, legacy names3, architecture1;0 skipped.
- Broader Learning run was stopped after90 completed class reports /515 tests:0 assertion failures,4 errors,0 skipped. One existing RabbitMQ container timed out on startup; three new MVC tests used an invalid raw secret fixture. Fixture corrected to base64-encoded32 random bytes; final targeted reruns passed as recorded below. The killed in-flight class is not counted as completed. Assessment had not been reached in that reactor, so its full suite was launched separately.
- Final Learning checks passed8/8 across final runs: WorkItemCursorSearchIntegrationTest1; LearningDeadLetterReplayIntegrationTest1; WorkItemSearchControllerTest3; ArchitectureTest3. RabbitMQ retry succeeded. The MVC retry first exposed a real422 conversion response inherited from legacy handling; a controller-local400 handler fixed the new search contract without changing old endpoints.
- Final conversion/architecture command: `mvn -q -pl services/learning-service -am test '-Dtest=WorkItemSearchControllerTest,ArchitectureTest' '-Dsurefire.failIfNoSpecifiedTests=false'` exited0,6/6. Log learning-binding-final-tests.log. Earlier SQL/Rabbit checks are in learning-final-focused-tests.log.
- Full Assessment command `mvn -q -pl services/assessment-service -am test` completed740 tests:6 assertion failures,0 errors,0 skipped. DLQ expected-set omitted the new route(1); legacy V49 migration test targeted latest while asserting49(2); fixed latest-schema table count omitted directory tables(1); new directory tables lacked deletion invariant/purge handling(2). Corrected all six causes; final focused regression results follow. The full suite is not claimed green. No applied migrations were edited.
- Maven used authorized elevated execution for local cache/Docker. Initial sandbox-network and unquoted PowerShell -D errors occurred before tests and were corrected. No tests weakened or deliberately skipped.
- Logs: assessment-focused-tests.log; assessment-learning-gateway-full-tests.log; gateway-public-docs-retest.log; gateway-monitoring-final-tests.log; assessment-final-focused-tests.log; assessment-learning-full-tests.log; learning-final-focused-tests.log; learning-binding-final-tests.log; assessment-full-tests.log; assessment-final-regression-tests.log; assessment-final-verified-tests.log.

## Exact files

The appended inventory distinguishes worker additions from existing files it touched. Other uncommitted legacy controllers/stores/tests were preserved. No shared/User/Content/config-repo/root-pom/global-doc files were edited.

### Assessment new

- `services/assessment-service/src/main/java/com/ieltspath/assessment/api/controller/AssessmentSearchController.java`
- `services/assessment-service/src/main/java/com/ieltspath/assessment/application/exception/StaffDirectoryUnavailableException.java`
- `services/assessment-service/src/main/java/com/ieltspath/assessment/application/port/AssessmentSearchStore.java`
- `services/assessment-service/src/main/java/com/ieltspath/assessment/application/port/StaffDirectoryClient.java`
- `services/assessment-service/src/main/java/com/ieltspath/assessment/application/port/StaffDirectoryProjection.java`
- `services/assessment-service/src/main/java/com/ieltspath/assessment/application/query/GradingSearchFilter.java`
- `services/assessment-service/src/main/java/com/ieltspath/assessment/application/usecase/ReconcileStaffDirectoryUseCase.java`
- `services/assessment-service/src/main/java/com/ieltspath/assessment/application/usecase/SearchAssessmentUseCase.java`
- `services/assessment-service/src/main/java/com/ieltspath/assessment/infrastructure/client/RestStaffDirectoryClient.java`
- `services/assessment-service/src/main/java/com/ieltspath/assessment/infrastructure/config/SearchConfig.java`
- `services/assessment-service/src/main/java/com/ieltspath/assessment/infrastructure/messaging/StaffDirectoryListener.java`
- `services/assessment-service/src/main/java/com/ieltspath/assessment/infrastructure/messaging/StaffDirectoryMessagingConfig.java`
- `services/assessment-service/src/main/java/com/ieltspath/assessment/infrastructure/persistence/adapter/JdbcAssessmentSearchStore.java`
- `services/assessment-service/src/main/java/com/ieltspath/assessment/infrastructure/persistence/adapter/JdbcStaffDirectoryProjection.java`
- `services/assessment-service/src/main/java/com/ieltspath/assessment/infrastructure/scheduler/StaffDirectoryReconcileJob.java`
- `services/assessment-service/src/main/resources/db/migration/V85__admin_search_and_staff_directory.sql`
- `services/assessment-service/src/test/java/com/ieltspath/assessment/api/controller/AssessmentSearchControllerTest.java`
- `services/assessment-service/src/test/java/com/ieltspath/assessment/infrastructure/persistence/AssessmentCursorSearchIntegrationTest.java`

### Learning new

- `services/learning-service/src/main/java/com/ieltspath/learning/api/staff/controller/WorkItemSearchController.java`
- `services/learning-service/src/main/java/com/ieltspath/learning/application/staff/port/WorkItemSearch.java`
- `services/learning-service/src/main/java/com/ieltspath/learning/application/staff/usecase/SearchWorkItemsUseCase.java`
- `services/learning-service/src/main/java/com/ieltspath/learning/infrastructure/config/SearchConfig.java`
- `services/learning-service/src/main/java/com/ieltspath/learning/infrastructure/persistence/JdbcWorkItemSearch.java`
- `services/learning-service/src/main/resources/db/migration/V87__work_item_cursor_search.sql`
- `services/learning-service/src/test/java/com/ieltspath/learning/api/staff/controller/WorkItemSearchControllerTest.java`
- `services/learning-service/src/test/java/com/ieltspath/learning/infrastructure/persistence/WorkItemCursorSearchIntegrationTest.java`

### Gateway new

- `infra/api-gateway/src/main/java/com/ieltspath/apigateway/monitoring/DeadLetterMetadataClient.java`
- `infra/api-gateway/src/main/java/com/ieltspath/apigateway/monitoring/MonitoringSearchController.java`
- `infra/api-gateway/src/main/java/com/ieltspath/apigateway/monitoring/MonitoringSearchErrors.java`
- `infra/api-gateway/src/main/java/com/ieltspath/apigateway/monitoring/MonitoringSearchService.java`
- `infra/api-gateway/src/main/java/com/ieltspath/apigateway/monitoring/MonitoringSnapshots.java`
- `infra/api-gateway/src/main/java/com/ieltspath/apigateway/monitoring/SearchConfig.java`
- `infra/api-gateway/src/test/java/com/ieltspath/apigateway/monitoring/DeadLetterMetadataClientTest.java`
- `infra/api-gateway/src/test/java/com/ieltspath/apigateway/monitoring/MonitoringSearchIntegrationTest.java`

### Existing backend files touched

- services/assessment-service/pom.xml
- services/assessment-service/src/main/java/com/ieltspath/assessment/api/exception/GlobalExceptionHandler.java
- services/assessment-service/src/main/java/com/ieltspath/assessment/application/service/ExaminerQaService.java
- services/assessment-service/src/main/java/com/ieltspath/assessment/infrastructure/messaging/DeadLetterReplayConfig.java
- services/assessment-service/src/test/java/com/ieltspath/assessment/infrastructure/messaging/DeadLetterReplayConfigTest.java
- services/assessment-service/src/test/java/com/ieltspath/assessment/infrastructure/persistence/ClosedFallbackReviewsMigrationTest.java
- services/assessment-service/src/test/java/com/ieltspath/assessment/infrastructure/persistence/DropGradingPointCostsMigrationTest.java
- services/assessment-service/src/test/java/com/ieltspath/assessment/infrastructure/scheduler/UserDeletionPurgeIntegrationTest.java
- services/assessment-service/src/main/java/com/ieltspath/assessment/infrastructure/persistence/adapter/JdbcDeletedUserStore.java
- services/assessment-service/src/main/java/com/ieltspath/assessment/infrastructure/persistence/adapter/JdbcExaminerQueueStore.java (package-local SQL/row mapper reuse)
- services/learning-service/pom.xml
- services/learning-service/src/main/java/com/ieltspath/learning/api/shared/exception/GlobalExceptionHandler.java
- services/learning-service/src/main/java/com/ieltspath/learning/infrastructure/persistence/JdbcStaffInsightRepository.java (package-local columns/mapper)
- infra/api-gateway/pom.xml
- infra/api-gateway/src/test/java/com/ieltspath/apigateway/security/InternalPathSecurityTest.java

### Frontend

- `frontend/src/features/admin/examiner-review/api/examinerReviewApi.ts`
- `frontend/src/features/admin/examiner-review/pages/ExaminerReviewPage.tsx`
- `frontend/src/features/admin/system/api/deadLetterApi.ts`
- `frontend/src/features/admin/system/api/systemAdminApi.ts`
- `frontend/src/features/admin/system/pages/DeadLetterPage.tsx`
- `frontend/src/features/admin/system/pages/ServicesPage.tsx`
- `frontend/src/features/admin/system/types.ts`
- `frontend/src/features/admin/work-queue/api/workQueueApi.ts`
- `frontend/src/features/admin/work-queue/pages/WorkQueuePage.tsx`
- `frontend/src/features/examiner/dashboard/pages/ExaminerDashboardPage.tsx`
- `frontend/src/features/examiner/grading/api/examinerGradingApi.ts`
- `frontend/src/features/examiner/grading/components/ErrorForm.tsx`
- `frontend/src/features/examiner/grading/components/EssayMarkingPane.tsx`
- `frontend/src/features/examiner/grading/components/SpeakingErrorPicker.tsx`
- `frontend/src/features/examiner/grading/examiner-grading.css`
- `frontend/src/features/examiner/grading/pages/GradingJobRedirect.tsx`
- `frontend/src/features/examiner/grading/pages/SpeakingGradingPage.tsx`
- `frontend/src/features/examiner/grading/pages/WritingGradingPage.tsx`
- `frontend/src/features/examiner/grading/pages/WritingQueuePage.tsx`
- `frontend/src/features/examiner/grading/components/ErrorCatalogPicker.tsx` (new)

## Handoff status

DONE_WITH_CONCERNS. All owned APIs, SQL keysets, directory projection/reconciliation, monitoring snapshots, and frontend consumers are implemented. No known owned implementation blocker remains. Final focused Assessment25, Learning8 and Gateway10 checks pass. Broad results remain separately recorded: Assessment740 with six subsequently fixed assertions; Gateway95 with one existing timeout that passed its retry; Learning515 completed before stopping, with targeted corrections/retry passing. Full Learning completion, primary frontend/browser verification, config mapping, and production-sized query measurements remain. No frontend tests/build/typecheck/ESLint, commit, push or deploy was performed. No applied migration was edited.
