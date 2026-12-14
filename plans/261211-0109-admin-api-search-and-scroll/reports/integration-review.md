# Independent integration review — administration search and scrolling

Reviewed 2026-12-11, Asia/Bangkok (+07). Findings rechecked against source at 14:06. Primary and the integration fixer were editing concurrently; the findings below refer to source actually read, not the earlier coordinator list.

Status: DONE_WITH_CONCERNS

## Confirmed actionable findings

### 1. P2 — Knowledge pickers automatically consume all continuation pages

- Locations: `frontend/src/features/admin/course-drafts/components/CourseKnowledgeDialog.tsx:112`; `frontend/src/features/admin/knowledge-graph/components/PrerequisitePicker.tsx:37`.
- Reproduction: use a catalog larger than 50 points. Open the lesson knowledge-point dialog, or scroll the prerequisite picker footer into view, and leave the results scroller stationary. Both place `ContentListFooter` **after** the scrolling result element. The dialog list has `overflow-y:auto` (`course-drafts/course-drafts.css:123`); the prerequisite list is capped at 260px and scrolls internally (`knowledge-graph.css:85`). Appending results therefore does not move the observed footer out of view.
- Cause/effect: `InfiniteSentinel.tsx:49` observes the footer using its nearest scrolling **ancestor**, then re-observes after each completed request. Neither results scroller is an ancestor of these footers. A visible footer keeps requesting the next cursor until exhaustion, recreating fetch-all behavior and growing browser state without user scrolling.
- Fix direction: put the sentinel inside each actual scrolling results container, after its rows; preserve valid list markup, keyboard load/retry, and counts. Verify with multiple pages that no further request occurs once the scrollable viewport is filled. This is established by the DOM/CSS/observer source; no browser run is claimed.

### 2. P2 — Three point-management routes have no input that can supply their server search keyword

- Location: `frontend/src/features/admin/components/AdminNavigationSearch.tsx:36` (missing route entries, followed by `return null` at line 39).
- Affected callers:
  - `frontend/src/features/point-management/sale/IssuePage.tsx:14`: stock products and stock batches.
  - `frontend/src/features/point-management/sale-manager/OverviewPage.tsx:19`: product/batch aggregates, recent batches, and sales directory.
  - `frontend/src/features/point-management/sale-manager/IssueDirectPage.tsx:16`: product catalog.
- Reproduction: visit `/point-management/sale/issue`, `/point-management/sale-manager/overview`, or `/point-management/sale-manager/issue`. These pages read only `useDebouncedAdminSearch()` for `q`; none renders a local keyword input. The shared navigation whitelist excludes all three routes. `AdminSearchProvider.tsx:9` resets the query on navigation, so their requests can only browse with an empty keyword.
- Impact: records outside the loaded prefix can be reached by scrolling but cannot be searched. The approved matrix explicitly includes stock, overview child lists, and product catalogs; the dashboard exemption covers static aggregates, not these dynamic lists.
- Fix direction: give each dynamic list/catalog a reachable search input, or connect an appropriate navigation input where that matches the page design. The approved matrix prefers local catalog search for issuance forms. Confirm a keyword matching only a later record reaches the corresponding server request and returns it in the first page.

### 3. P3 — Newly selected prerequisite labels disappear when the query changes

- Location: `frontend/src/features/admin/knowledge-graph/components/PrerequisitePicker.tsx:24`.
- Reproduction: create a knowledge point, search for a prerequisite outside the initial result page, select it, then search for a different point. The selected row becomes its UUID.
- Cause: label resolution checks only `candidates` and the current `list.items`. `KnowledgePointDrawer.tsx:193` supplies the edited point plus its original prerequisites, not newly selected remote results. A new search resets the current results. The ID remains selected, but its code/name is lost, making the pending prerequisite set difficult to review before saving.
- Fix direction: retain selected row metadata independently of search results, or hydrate selected IDs through bounded lookup batches. Keep labels stable across search/filter changes and continuation/retry; do not restore a fetch-all candidate list.

## Obsolete frontend fixtures confirmed by source inspection

These are conversion-related fixture/contract mismatches, not reviewer-executed test failures. Do not run frontend tests to close this review.

- `frontend/src/features/admin/packages/pages/MockTestsPage.test.tsx:8`, `PlacementTestsPage.test.tsx:8`, and `PracticeLibraryPage.test.tsx:8` still stub `listAllPackages`; MockTests also asserts that call at line 52. Current `packages/lib/useTestCatalog.tsx:26` calls `useContentList('packages', ...)` and `packageSummary`. Replace the old fetch-all mock/expectations with the actual cursor/summary boundary and first/continuation fixtures.
- `frontend/src/features/admin/packages/pages/WritingReviewSetsPage.test.tsx:8` still mocks `listAllPackages` and `fetchKnowledgeTree`, while the page now uses writing-coverage search/summary and contribution-package search.
- `frontend/src/features/admin/packages/components/PackageCreateForm.test.tsx:6` and `packages/pages/PackagesPage.test.tsx:9` retain old course/topic/lesson fetch-all picker mocks. Their pickers now use remote Content search and selected-ID hydration.
- `frontend/src/features/admin/knowledge-graph/pages/KnowledgeGraphPage.test.tsx:9`, `knowledge-graph/components/KnowledgePointDrawer.test.tsx:6`, and `lessons/components/LessonEditorDrawer.test.tsx:15` still model whole-tree/whole-point-list loading. Update them to the actual point/context/relation cursor responses, including incomplete prerequisite context.
- `frontend/src/features/examiner/grading/pages/ExaminerGradingPages.test.tsx:14` and `examiner/dashboard/pages/ExaminerDashboardPages.test.tsx:10` mock a session without `roles`. The newly used `useCursorList.ts:43` and `useAdminResource.ts:27` spread `session.roles`, so those fixture objects no longer satisfy the consumed session shape. Supply realistic role arrays and update replaced queue APIs.
- The primary already converted `packages/api/packageApi.test.ts` to `searchPackages` first/continuation fixtures. That earlier stale fixture is **not** an open finding.

## Earlier coordinator concerns rechecked against current source

The following are not reported as current defects:

- Assessment retry/correlation/migration: `StaffDirectoryListener` now delegates transient failures to `MessageRetry`, parks contract/exhausted failures, and ACKs only after successful retry forwarding; `StaffDirectoryMessagingConfig` uses `RetryTopology`. `RestStaffDirectoryClient` no longer overwrites the shared correlation header. The new migration is now `V50__admin_search_and_staff_directory.sql` after historical V49; V85 is absent. Latest listener/projection/migration mtimes are 13:59:57, 14:01:26, and 14:01:27 respectively. Fresh verification of these edits remains separate below.
- Assessment reconciliation now limits discovery insertion to 50 missing IDs, leases at most 50, reads held IDs in one locked batch, checks token and lease expiry, and uses batch upsert plus one reschedule update. HTTP remains between DB transactions. This resolves the previously observed unbounded insertion and per-ID lock queries. No query-cost/latency claim is made without representative EXPLAIN.
- `ServicesPage.tsx:42` and `DeadLetterPage.tsx:37` now gate metadata on successful identity-scoped list loading. The earlier metadata carry-over concern is closed in current source.
- User/Access/Library search configuration now consumes `app.search.cursor-ttl` as `Duration`. User's application read ports follow the existing tracked `SalesStaffReader` convention; no new architecture violation is established.
- `ContentSelect` now has an actual results scroller and bounded selected-ID hydration. The course-tabs continuation was also moved into its horizontal strip by primary. Those fixes do not resolve the two separate picker locations in finding 1.
- `LessonKnowledgeField` loads prerequisite context and retains warnings/Add prerequisites; it no longer hardcodes empty edges. Knowledge-point editing waits for complete original prerequisite relations before enabling replacement. Course dialog SQL preserves skill ALL/null and CEFR NONE, and select-all is explicitly limited to loaded rows. No current band-scoped course-draft caller was found, so the stale offered-scope concern is not repeated.
- Examiner error-code search permits ACTIVE codes independently of review status, preserves Writing/Speaking rules, supports selected-code lookup, and aligns caller sort aliases. Library active-sense matching is applied before count/keyset and to bounded hydration, rather than filtering a returned page.
- Content list projections are explicit; draft results/source text and error-model configuration are omitted. Access search rows expose masked hints rather than complete activation keys. No evidence supported the hypothetical missing Content timestamp-column concern; the reviewed sort expressions have source columns or typed-null projections.
- Learning's work-item synchronization predates this task and performs local DB work. Its existing broad synchronization is not labeled a newly introduced defect. Existing unrelated dirty files were preserved and were not used as evidence of regressions.

## Acceptance coverage and remaining verification

Source review covered shared cursor request/codec/scope/page code, frontend cursor schema/hook/navigation/sentinels, and the new Content, Library, User, Access, Assessment, Learning, and Gateway query/API/client paths.

| Area | Evidence inspected and limits |
|---|---|
| Cursor contract | Signed service-specific keys, expiry/scope binding, size 1–50, size+1 probes, last-returned-row cursors, stable IDs, null handling, totals before continuation. FE abort/stale guards, identity/role resets, retained first total, load-more errors and invalid/expired-cursor restart were read. |
| Content and pickers | Catalog filters/facets, curriculum context, prerequisite/selected-ID APIs, error-code picker, rubric/draft projections, Writing distinct-question coverage and zero/unlevelled points, and completeness gates for reorder/replacement. Findings 1 and 3 remain. |
| User / Access / Library | Restricted learners, private histories, masked audit search, sales ownership, User-before-Access sales pagination, batched enrichment, same-sense vocabulary predicates and partial reorder preservation. Finding 2 remains. |
| Assessment / Learning | Queue ownership/blindness, multiple statuses, self-review exclusions, completed ownership, directory event ordering/deletion tombstones, leases/fencing, and DB-only transaction boundaries. Claim/grading/points write paths were not rewritten as part of this review. |
| Gateway | Bounded owner metadata, concurrency/timeouts, partial/unavailable state, shared Redis snapshot continuation and expiry, and owner authorization. No multi-instance runtime exercise was performed by this reviewer. |

Missing verification is **not** converted into speculative defects:

1. No reviewer-run tests, lint, typecheck, builds, browser/Network checks, or graph updates. Reviewer commands were file/search/diff/graph discovery and existing-report inspection only. Graph timestamps were backend 00:20:49 and frontend 00:52:41 on 2026-12-11; frontend discovery found existing route relationships, while backend discovery had no matching new symbols. These predate the implementation, so current source/manifests were used for new paths.
2. Final frontend typecheck/ESLint and role-based browser/Network evidence remain primary-owned. Existing primary reports record failed intermediate typechecks and interrupted whole-frontend lint; neither is a final pass. Browser scenarios must include all three routes in finding 2, >50-row pickers, selected labels across queries, empty/unlevelled choices, stale cursors, failed continuation/retry, and account/role switches.
3. Latest inspected Assessment SQL/controller/architecture XML is from 13:53–13:54 and predates the 13:59–14:01 integration fixes. It cannot verify the new listener, renamed migration, batched reconciliation, or metadata changes. Await the integration fixer's focused results, including retry confirmation failure/no early ACK, exhaustion, deletion/out-of-order events, and lease fencing.
4. Existing focused tests cover representative boundaries and >50 records, not an exhaustive resource × allowed-sort × duplicate/null-boundary matrix. In particular, Learning's stored cursor SQL report contains one test. No complete evidence was found for every allowed sort on first/last/null/duplicate boundaries across all resources. This is an acceptance-evidence gap, not a claim that an untested sort is broken.
5. No representative query plans or large-data timing were inspected. SQL limits and bounded ID batches establish result bounds, not bounded database scan cost. Full Learning completion and a post-fix broad Assessment result are not established by the reports below.

## Existing test evidence inspected — commands run by others

All times below are **2026-12-11 +07**, from existing Surefire XML file mtimes. Counts are tests/failures/errors/skips; these are stored suite results, not a new consolidated run or tests executed by this reviewer.

| Module / suites | Timestamp(s) | Stored counts |
|---|---|---|
| common-search: CursorCodec, CursorPage, SearchRequest | 14:02:21–14:02:22 | 8/0/0/0 + 5/0/0/0 + 3/0/0/0 |
| Content: AdminContentSearchController, AdminContentSearchIntegration, Architecture | 13:37:19, 13:38:04, 13:38:17 | 6/0/0/0 + 9/0/0/0 + 1/0/0/0 |
| Library: AdminVocabularySearchSecurity, AdminVocabularySearchIntegration, Architecture | 13:47:39, 13:48:35, 13:58:19 | 4/0/0/0 + 6/0/0/0 + 1/0/0/0 |
| User: AdminDirectorySearchIntegration, AdminDirectorySearchSecurity, Architecture | 13:41:28, 14:00:03, 14:00:13 | 5/0/0/0 + 4/0/0/0 + 1/0/0/0 |
| Access: AdminKeySearchIntegration, AdminKeySearchSecurity, Architecture | 13:43:31, 14:00:46, 14:00:55 | 4/0/0/0 + 4/0/0/0 + 1/0/0/0 |
| Access: SalesSearchEnrichment, RestSaleSearch | 13:40:43, 13:40:44 | 1/0/0/0 + 1/0/0/0 |
| Assessment: AssessmentSearchController, AssessmentCursorSearchIntegration, Architecture | 13:53:23, 13:53:44, 13:54:23 | 3/0/0/0 + 11/0/0/0 + 1/0/0/0 |
| Learning: WorkItemCursorSearchIntegration, WorkItemSearchController, Architecture | 13:30:52, 13:34:31, 13:35:03 | 1/0/0/0 + 3/0/0/0 + 3/0/0/0 |
| Gateway: DeadLetterMetadataClient, MonitoringSearchIntegration | 13:13:52, 13:14:49 | 3/0/0/0 + 7/0/0/0 |
| Gateway: PublicApiDocsEnabled isolated retry | 13:09:29 | 1/0/0/0 |

Worker report attribution:

- `content-implementation.md` (mtime 13:47:57): reports focused SQL9 + MVC6 + Architecture1 passing; no completed broad Content result.
- `directory-commerce-implementation.md` (mtime 14:02:02): reports full Access257 and Library505 passing. Its combined reactor exited 1 due to the initial User migration failures; the corrected User 12-test rerun and later User/Access 10-test config/security/architecture run passed. The report's combined latest-XML total is not a second successful full reactor run.
- `assessment-monitoring-implementation.md` (mtime 13:55:18): reports focused Assessment25, Learning8, Gateway10 passing before the integration-fixer edits. It separately records Assessment740 with six subsequently corrected assertions, incomplete Learning515, and Gateway95 with one timeout followed by the isolated passing retry. These are not represented here as green final broad suites.
- `assessment-integration-fixes.md` was still IN_PROGRESS with verification pending when inspected. No test claim is inferred from source edits alone.

Only this report was written. No source/tests were edited; no agents, commit, push, or deployment were initiated.

Status: DONE_WITH_CONCERNS — Three current product defects and obsolete frontend fixtures remain; earlier Assessment/coordinator findings were rechecked and closed in source where fixed. Final static/runtime checks and verification of the newest integration fixes remain with primary.
