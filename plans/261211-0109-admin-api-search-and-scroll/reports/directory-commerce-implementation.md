# User / Access / Library implementation

Status: DONE_WITH_CONCERNS — all owned implementation and backend verification complete (2026-12-11). Remaining concerns are primary-owned frontend/browser and production-scale verification; no owned implementation is blocked and no owned test process remains running.

## Coverage

All owned approved matrix rows have dedicated cursor endpoints. Existing public and numbered-page APIs remain available. Each DB query applies q, authorization, filters and allowlisted sorting before the keyset predicate and `LIMIT size+1`; counts use the same matching scope before continuation. New `JdbcCursorQuery` adapters use signed `common-search` cursors bound to principal, role scope, resource, filters and sort. Read transactions use repeatable read within a request; no transaction crosses requests or covers HTTP.

| Service | Implemented routes and behavior |
|---|---|
| User | `/api/users/admin/users/search` (ADMIN, role/status/excludeSelf, name/created sort); `/api/users/learners/search` (STAFF_MANAGER, CUSTOMER projection); `/api/users/admin/users/{id}/{auth-events,login-history}/search` (ADMIN, q/date/event/success filters). Audit search uses masked IP and never JSON detail. |
| User directory | `/internal/users/sales-staff/search` and bounded `/lookup` (STAFF_MANAGER); `/internal/users/staff-directory/v1/lookup` (Assessment service identity + CUSTOMER only, 1–50 IDs). Staff directory contract: [directory-contract.md](directory-contract.md). |
| Access | `/api/access/manager/batches/search`; `/manager/batches/{code}/keys/search`; `/sale/issued/search`; `/manager/sales/search` and bounded `/lookup`; `/key-products/search`; `/manager/overview/{batches,products}/search`; `/sale/stock/{batches,products}/search`. Sales ownership always comes from the authenticated subject. Only displayed key hints are searched; ciphertext/hash/full codes are not returned. |
| Sales directory | User filters, sorts and pages globally. Access enriches only that returned batch of at most 50 IDs and preserves User order, cursor and count. HTTP happens before bounded local holdings reads, outside transactions. |
| Library | `/api/content/admin/vocabulary/{items,topics,sets}/search`; `/sets/{id}/words/search`; bounded `/topics/lookup` and `/items/lookup`; author-only partial reorder `PUT /sets/{id}/items/order`. q/lang/CEFR/topic/set/status/senseStatus/kind filters stay in SQL. `senseStatus=ACTIVE` uses same-sense matching before count/keyset, returns only active senses, recomputes hydrated counts and binds the filter into cursor scope. Partial reorder preserves every omitted member. Library never calls Content. |

## Frontend

Users list, security history and login history use `useCursorList`, shared count/sentinel, navbar q on the list, and local history q/date/type/result filters. Existing drawers and account actions are retained.

Point management covers batch list/details, issued keys, learner point adjustment, sale stock issuance, manager overview batch/product breakdowns, direct issuance, product selection and sales allocation/reassignment. Batch details resolve only displayed sales IDs in batches of at most 50. Selected products, sales and allocation quantities survive new searches. Stock/overview charts retain visible growing tables, and pickers use real scroll lists so an always-visible sentinel cannot accidentally fetch the entire catalog. The five-key creation confirmation remains a deliberately bounded preview on the compatible old API.

Vocabulary items/topics/sets and words use direct server search. Selected topics and item details use bounded author-only lookup. The existing forms and reorder modal are retained; visible adjacent word groups are reordered with immediate bounded writes, never by replacing a partially loaded membership list.

## Configuration and migrations

- Owned POMs depend on `shared/common-search`.
- User: new V30 staff projection/triggers/outbox and V31 fold/search/keyset indexes.
- Access: new V24 fold/search/keyset indexes.
- Library: new V49 fold/search/keyset indexes.
- Optional `app.search.cursor-secret`, falling back to the existing configured `app.auth.internal-jwt-secret`; no hardcoded production fallback. Optional positive `app.search.cursor-ttl`, default PT30M. Primary owns config-repo/environment wiring.
- Only new shared files: `StaffDirectoryChangedV1.java` and `StaffDirectoryMessaging.java`; existing event schemas unchanged. User lifecycle writes revisioned events through existing transactional outbox. Historical staff survives role removal; deletion clears names and emits retained tombstones. Seed/reconcile is bounded and Assessment-only.

## Verification

- All three services compiled.
- Combined focused run: **25 tests, 0 failures, 0 errors, 0 skipped** (User DB 4 + security 4; Access DB 4 + security 4; Library DB 5 + security 4). Real PostgreSQL/Testcontainers + Flyway verify literal Unicode search, keysets, scoping, count/filter consistency, privacy and reorder preservation. Initial Library fixture errors were fixed by supplying required example sentences.
- Full reactor finished: `mvn.cmd -q -fae -pl services/user-service,services/access-service,services/library-service -am test`; log `services/user-service/target/admin-owned-full-test.log`. Access passed **257 tests** in 67 classes; Library passed **505 tests** in 106 classes, with zero failures/errors/skips. Both include ArchitectureTest. The reactor exited 1 because the original User run had the two migration failures documented below; it is not reported as a green reactor run.
- Manual source review used `ck:code-review`; existing uncommitted changes preserved. No agents, commits, pushes or deployments.
- No frontend tests/build/typecheck/ESLint/graphify were run, per delegated ownership. Primary must run the authorized frontend static checks and browser/Network verification. No production-scale EXPLAIN/latency benchmark has been performed.

The initial full User run executed **496 tests, 1 failure, 1 error, 0 skipped**. The exact table-count assertion needed the new staff_directory table, and a custom-schema migration test exposed the initial public.unaccent assumption. The table assertion now explicitly requires staff_directory (16 total tables). All three NEW search-index migrations resolve extension schemas from PostgreSQL metadata. Historical migrations are unchanged.

The corrected User rerun passed **12 tests, 0 failures/errors/skips**: search DB5, security4, the two migration cases and ArchitectureTest1. Command: `mvn.cmd -q -pl services/user-service -am -Dtest=DropMovedStudyTablesMigrationTest,ExaminerDailyLimitMigrationTest,AdminDirectorySearchIntegrationTest,AdminDirectorySearchSecurityTest,ArchitectureTest -Dsurefire.failIfNoSpecifiedTests=false test`; log `services/user-service/target/admin-owned-migration-retest.log`. This is a targeted rerun, not a second full User run.

Latest completed reports across the full run and corrected rerun total **1,258 tests, 0 failures/errors/skips**: User496, Access257, Library505. Older XML predating this run is excluded. Dedicated search/security/enrichment reports contain **29 passing tests** (User9, Access10, Library10); all three ArchitectureTest reports pass. Library's six SQL cases include active-sense matching/count/hydration/cursor scope and preservation of omitted set members during reorder.

Final User/Access configuration compilation and security/architecture check **passed, native Maven exit 0, 10 tests, 0 failures/errors/skips**, after aligning `app.search.cursor-ttl`: `mvn.cmd -q -pl services/user-service,services/access-service -am -Dtest=AdminDirectorySearchSecurityTest,AdminKeySearchSecurityTest,ArchitectureTest -Dsurefire.failIfNoSpecifiedTests=false test`. Log: `services/user-service/target/admin-owned-final-config-test.log`; exit: `services/user-service/target/admin-owned-final-config-test-exit.txt`. All User/Access main source timestamps precede their compiled classes. Library's full run already compiled and exercised the final configuration and active-sense source.

## Remaining integration verification

- Primary owns final frontend typecheck/ESLint, any graph updates, and browser/Network checks. This worker ran none of those frontend commands and no frontend tests/build. No end-to-end browser pass is claimed.
- No production-scale EXPLAIN/latency benchmark was run. Real PostgreSQL tests establish matching/count/keyset behavior, not large-data latency.
- User full-suite failures were corrected and rerun narrowly as documented; the entire User suite was not repeated. Access and Library completed their full suites successfully.
- Config owners should retain `app.search.cursor-secret`/`app.search.cursor-ttl` wiring. User migration/outbox and the bounded directory contract are ready for Assessment's versioned seed/reconciliation. No publish/deploy/push/commit was performed.
- The exact 77-file manifest below is complete and paths were checked. Previously uncommitted changes remain intact.

## Implementation file manifest

Exact source/test paths for this implementation (relative to workspace root; generated target output excluded):

```text
backend/services/user-service/src/test/java/com/ieltspath/user/infrastructure/persistence/DropMovedStudyTablesMigrationTest.java
backend/services/access-service/pom.xml
backend/services/access-service/src/main/java/com/ieltspath/access/api/controller/KeySearchController.java
backend/services/access-service/src/main/java/com/ieltspath/access/api/exception/GlobalExceptionHandler.java
backend/services/access-service/src/main/java/com/ieltspath/access/application/port/KeySearchReader.java
backend/services/access-service/src/main/java/com/ieltspath/access/application/port/SaleDirectory.java
backend/services/access-service/src/main/java/com/ieltspath/access/application/usecase/SearchKeysUseCase.java
backend/services/access-service/src/main/java/com/ieltspath/access/config/AdminSearchConfig.java
backend/services/access-service/src/main/java/com/ieltspath/access/infrastructure/client/RestSaleDirectory.java
backend/services/access-service/src/main/java/com/ieltspath/access/infrastructure/persistence/adapter/JdbcCursorQuery.java
backend/services/access-service/src/main/java/com/ieltspath/access/infrastructure/persistence/adapter/JdbcKeySearchReader.java
backend/services/access-service/src/main/resources/db/migration/V24__admin_search_indexes.sql
backend/services/access-service/src/test/java/com/ieltspath/access/api/controller/AdminKeySearchSecurityTest.java
backend/services/access-service/src/test/java/com/ieltspath/access/application/usecase/SalesSearchEnrichmentTest.java
backend/services/access-service/src/test/java/com/ieltspath/access/infrastructure/client/RestSaleSearchTest.java
backend/services/access-service/src/test/java/com/ieltspath/access/infrastructure/persistence/adapter/AdminKeySearchIntegrationTest.java
backend/services/library-service/pom.xml
backend/services/library-service/src/main/java/com/ieltspath/library/api/controller/VocabularySearchController.java
backend/services/library-service/src/main/java/com/ieltspath/library/api/controller/VocabularySetOrderController.java
backend/services/library-service/src/main/java/com/ieltspath/library/api/exception/GlobalExceptionHandler.java
backend/services/library-service/src/main/java/com/ieltspath/library/application/port/VocabularySearchReader.java
backend/services/library-service/src/main/java/com/ieltspath/library/application/port/VocabularySetOrderStore.java
backend/services/library-service/src/main/java/com/ieltspath/library/application/usecase/ReorderVocabularySetUseCase.java
backend/services/library-service/src/main/java/com/ieltspath/library/application/usecase/SearchAdminVocabularyUseCase.java
backend/services/library-service/src/main/java/com/ieltspath/library/config/AdminSearchConfig.java
backend/services/library-service/src/main/java/com/ieltspath/library/infrastructure/adapter/JdbcCursorQuery.java
backend/services/library-service/src/main/java/com/ieltspath/library/infrastructure/adapter/JdbcVocabularySearchReader.java
backend/services/library-service/src/main/java/com/ieltspath/library/infrastructure/adapter/JdbcVocabularySetOrderStore.java
backend/services/library-service/src/main/java/com/ieltspath/library/infrastructure/adapter/VocabularyCatalogJdbcAdapter.java
backend/services/library-service/src/main/resources/db/migration/V49__admin_search_indexes.sql
backend/services/library-service/src/test/java/com/ieltspath/library/api/controller/AdminVocabularySearchSecurityTest.java
backend/services/library-service/src/test/java/com/ieltspath/library/infrastructure/adapter/AdminVocabularySearchIntegrationTest.java
backend/services/user-service/pom.xml
backend/services/user-service/src/main/java/com/ieltspath/user/api/controller/StaffDirectoryController.java
backend/services/user-service/src/main/java/com/ieltspath/user/api/controller/UserSearchController.java
backend/services/user-service/src/main/java/com/ieltspath/user/api/exception/GlobalExceptionHandler.java
backend/services/user-service/src/main/java/com/ieltspath/user/application/port/StaffDirectoryReader.java
backend/services/user-service/src/main/java/com/ieltspath/user/application/port/UserSearchReader.java
backend/services/user-service/src/main/java/com/ieltspath/user/application/usecase/LookupStaffDirectoryUseCase.java
backend/services/user-service/src/main/java/com/ieltspath/user/application/usecase/SearchUsersUseCase.java
backend/services/user-service/src/main/java/com/ieltspath/user/config/AdminSearchConfig.java
backend/services/user-service/src/main/java/com/ieltspath/user/infrastructure/adapter/JdbcAccountDeletionCleanupAdapter.java
backend/services/user-service/src/main/java/com/ieltspath/user/infrastructure/adapter/JdbcCursorQuery.java
backend/services/user-service/src/main/java/com/ieltspath/user/infrastructure/adapter/JdbcStaffDirectoryReader.java
backend/services/user-service/src/main/java/com/ieltspath/user/infrastructure/adapter/JdbcUserSearchReader.java
backend/services/user-service/src/main/java/com/ieltspath/user/infrastructure/messaging/UserOutboxConfig.java
backend/services/user-service/src/main/resources/db/migration/V30__staff_directory.sql
backend/services/user-service/src/main/resources/db/migration/V31__admin_search_indexes.sql
backend/services/user-service/src/test/java/com/ieltspath/user/api/controller/AdminDirectorySearchSecurityTest.java
backend/services/user-service/src/test/java/com/ieltspath/user/infrastructure/adapter/AdminDirectorySearchIntegrationTest.java
backend/shared/common-events/src/main/java/com/ieltspath/events/user/StaffDirectoryChangedV1.java
backend/shared/common-events/src/main/java/com/ieltspath/events/user/StaffDirectoryMessaging.java
frontend/src/features/admin/users/api/loginHistoryApi.ts
frontend/src/features/admin/users/api/userAdminApi.ts
frontend/src/features/admin/users/components/AccountAuditLog.tsx
frontend/src/features/admin/users/components/LoginHistoryModal.tsx
frontend/src/features/admin/users/lib/auditLabels.ts
frontend/src/features/admin/users/pages/UsersPage.tsx
frontend/src/features/admin/vocabulary/adminVocabularyApi.ts
frontend/src/features/admin/vocabulary/components/TopicSearchPicker.tsx
frontend/src/features/admin/vocabulary/components/VocabularySetWords.tsx
frontend/src/features/admin/vocabulary/pages/AdminVocabularyPage.tsx
frontend/src/features/point-management/api/pointApi.ts
frontend/src/features/point-management/sale-manager/AdjustPointsPage.tsx
frontend/src/features/point-management/sale-manager/BatchDetailPage.tsx
frontend/src/features/point-management/sale-manager/BatchDialogs.tsx
frontend/src/features/point-management/sale-manager/BatchListPage.tsx
frontend/src/features/point-management/sale-manager/CreateBatchPage.tsx
frontend/src/features/point-management/sale-manager/IssueDirectPage.tsx
frontend/src/features/point-management/sale-manager/OverviewPage.tsx
frontend/src/features/point-management/sale/IssuePage.tsx
frontend/src/features/point-management/sale/IssuedKeysPage.tsx
frontend/src/features/point-management/shared/CursorFooter.tsx
frontend/src/features/point-management/shared/CursorListState.tsx
frontend/src/features/point-management/shared/ProductSearch.tsx
frontend/src/features/point-management/shared/StackedBarChart.tsx
frontend/src/features/point-management/shared/usePointCursor.ts
```

Previously uncommitted key-manager/held-filter changes and PointLayout changes were retained; they are not claimed as newly authored by this worker.
