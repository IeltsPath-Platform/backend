# Content implementation handoff

Date: 2026-12-11

Status: **DONE_WITH_CONCERNS**. All assigned Content API rows and owned production pages/pickers are implemented. Focused backend verification passed, including ArchitectureTest. Final frontend, browser, performance, and broader service verification remain with the primary agent as detailed below. No commit, push, deployment, shared-module edit, or further agent delegation was performed by this worker.

## Implemented API coverage

All paths below use the `/api/content/admin` prefix. Search responses use the approved `content`, `size`, `hasMore`, `nextCursor`, nullable `totalElements` envelope.

| GET path | Implemented behavior |
|---|---|
| `/courses/search` | Course code/name search, status/selected-ID filters, stable server sorting; existing image URL resolution retained. |
| `/curriculum/search` | Finds courses/topics/lessons in unopened branches and includes bounded breadcrumb context. |
| `/topics/search` | Course/parent/selected-ID scope, sibling ordering, unassigned topics and totals. |
| `/topics/{id}/lessons/search` | Topic-scoped lesson title/code search, filters, sorting, exact totals and bounded KP enrichment. |
| `/knowledge-points/search` | Code/name, skill, CEFR, status, course and selected-ID filters; NULL skill and NONE CEFR remain reachable. |
| `/knowledge-points/{id}/relations/search` | Paged relation search with endpoint names and authorization on both endpoints. |
| `/knowledge-points/context/search` | Bounded selected-node context with paged edges and hydrated endpoint nodes. |
| `/knowledge-tree/health/search` | Server-computed health/level violations and searchable enriched rows. |
| `/error-types/search` | Code/name/category/review/status/KP filters and bounded selected-code lookup. EXAMINER receives ACTIVE codes with existing Writing category/non-SPK_ and Speaking SPK_ rules, regardless of review status. |
| `/questions/search` | Code search, all catalog/ownership filters, bounded importRef results, selected IDs and exact totals. |
| `/packages/search` | All package catalogs use server code/name search, filters and sorting before keyset pagination. |
| `/packages/summary` | Same-scope package tab/filter counts and placement pool summaries without fetching every package. |
| `/ai-drafts/search` | Creator-scoped metadata search, kind/status/origin filters, origin labels, item counts; omits large result/source payloads. |
| `/rubrics/search` | Searchable active rubric metadata. |
| `/rubrics/versions/search` | Author-only version metadata, draft filters and deterministic version ordering. |
| `/rubrics/{code}/{version}` | Added author detail read to hydrate a selected version for editing. Existing writes remain unchanged. |
| `/writing-review-coverage/search` | SQL aggregate of published Writing SHORT evidence by KP, including active zero-count KPs and legacy codes. |
| `/writing-review-coverage/{code}/packages/search` | Paged contributing packages; package-code search does not narrow the evidence count. |
| `/writing-review-coverage/summary` | Exact coverage tab counts using the existing threshold of three distinct question versions. |

The implementation follows controller -> use case -> read port -> JDBC. Queries apply effective authorization, literal folded search and filters before tuple keyset predicates; they fetch size+1 and calculate totals using the same predicates. Cursors carry actual last-row sort/id keys, are signed with a service-specific derived key, and bind resource, principal, visibility, q, sort and filters. Default expiry is PT30M through `app.search.cursor-ttl`; the optional cursor secret falls back to the existing internal JWT secret. Invalid requests/cursors map locally to HTTP 400 with a Vietnamese message and error code.

New V174/V175 migrations provide the PostgreSQL folding function and search indexes. V175 aligns combining-mark and whitespace handling with Java folding and rebuilds dependent indexes. No preexisting migration was edited. Public JSON fields are explicitly projected; internal error model definitions/selectability/writing-task/trap fields are excluded. Inactive KPs and their relations remain author-only. Existing learner APIs, legacy read endpoints, and writes were retained.

Writing aggregation preserves PRACTICE_SET with no lesson, the current published package version, a single WRITING skill, ESSAY/SHORT checklist semantics, trimmed string KP codes and DISTINCT questionVersion counting. Duplicate appearances of one version cannot inflate coverage. The threshold remains three. The contributing-package preview opens the published version used by the aggregate.

## Owned frontend coverage

- Courses, curriculum search, course tabs, topic branches, topic/lesson pickers and topic lessons consume cursor APIs. Deep-linked items beyond the first page are resolved by bounded selected-ID lookups. Reorder dialogs page actual visible sibling rows; submission waits for a complete unfiltered sibling set because the existing write contract replaces the full order.
- Knowledge graph/table, health, node relations, prerequisites, lesson KP selection and course KP selection use remote search and bounded context. Aggregate counts distinguish full counts from bounded ID samples. Loaded graph edges are labeled as loaded; partial context is not treated as proof that a node has no relations. Existing missing-prerequisite warnings and Add prerequisites remain available.
- Question bank/chooser, question SHORT checklist linked-KP lookup, package list, Practice Library, Placement Tests, Mock Tests, Writing coverage/contributing packages, Error Types, AI Drafts and rubric metadata/version selection use server search/filter/sort and cursor loading. The `listAllPackages` implementation and Writing preview fanout aggregate were removed from production code.
- ContentSelect now opens a real scrolling result list, with the sentinel inside that list; native collapsed options cannot trigger automatic traversal of the whole catalog. It retains selected-ID lookup, form identity/ARIA/error wiring and loading/retry states.
- Shared useCursorList/cursorPage, InfiniteCount and InfiniteSentinel are consumed from the primary agent's shared implementation. Navbar text is debounced. Shared hook ownership covers auth identity resets and stale-request handling.
- VocabularySensePicker sends `senseStatus=ACTIVE` to Library and does not filter inactive senses after a page arrives. At final source inspection Library had added this parameter to its controller/use case/port, SQL matching and cursor filter scope, and returned-sense shaping. This closes the earlier missing-contract concern in code; this worker did not run Library tests or a cross-service browser check. Library currently shapes hydrated senses for the already-bounded item page in Java; its owner is responsible for confirming the required SQL/hydration behavior and bounded payload.

CourseKnowledgeDialog scope review: current callers are KnowledgeSelectField -> LessonKnowledgeField. No live course-draft band/skills-scoped caller remains after course-draft retirement in V173. The compatible `offered` prop is selected-ID data for that caller, not an authoritative course catalog scope. NULL skill, ALL and the unlevelled NONE group are preserved; select-all is explicitly limited to loaded points.

## Exact files changed by this worker

Paths in this section are relative to the named repository. Preexisting changes listed in the following section are not attributed to this worker.

Backend modified:

```text
services/content-service/pom.xml
services/content-service/src/main/java/com/ieltspath/content/api/controller/RubricController.java
services/content-service/src/main/java/com/ieltspath/content/api/exception/GlobalExceptionHandler.java
services/content-service/src/main/java/com/ieltspath/content/application/usecase/ManageRubricsUseCase.java
```

Backend added:

```text
services/content-service/src/main/java/com/ieltspath/content/api/controller/AdminContentSearchController.java
services/content-service/src/main/java/com/ieltspath/content/application/port/AdminContentSearchReader.java
services/content-service/src/main/java/com/ieltspath/content/application/usecase/SearchAdminContentUseCase.java
services/content-service/src/main/java/com/ieltspath/content/infrastructure/config/ContentSearchConfiguration.java
services/content-service/src/main/java/com/ieltspath/content/infrastructure/persistence/adapter/AdminContentSearchSql.java
services/content-service/src/main/java/com/ieltspath/content/infrastructure/persistence/adapter/CurriculumSearchSql.java
services/content-service/src/main/java/com/ieltspath/content/infrastructure/persistence/adapter/JdbcAdminContentSearchReader.java
services/content-service/src/main/java/com/ieltspath/content/infrastructure/persistence/adapter/WritingCoverageSql.java
services/content-service/src/main/resources/db/migration/V174__admin_content_search.sql
services/content-service/src/main/resources/db/migration/V175__align_admin_search_folding_and_indexes.sql
services/content-service/src/test/java/com/ieltspath/content/api/controller/AdminContentSearchControllerTest.java
services/content-service/src/test/java/com/ieltspath/content/infrastructure/persistence/adapter/AdminContentSearchIntegrationTest.java
```

Frontend added:

```text
src/features/admin/course-drafts/api/contentSearchApi.ts
src/features/admin/course-drafts/lib/useContentList.ts
src/features/admin/course-drafts/components/ContentListFooter.tsx
src/features/admin/course-drafts/components/ContentSelect.tsx
src/features/admin/courses/components/TopicReorderDialog.tsx
```

Frontend modified:

```text
src/features/admin/ai-drafts/pages/AiDraftsPage.tsx
src/features/admin/course-drafts/components/CourseKnowledgeDialog.tsx
src/features/admin/courses/components/CourseTabs.tsx
src/features/admin/courses/components/TopicForm.tsx
src/features/admin/courses/components/TopicTree.tsx
src/features/admin/courses/pages/CoursesPage.tsx
src/features/admin/courses/types.ts
src/features/admin/error-types/pages/ErrorTypesPage.tsx
src/features/admin/error-types/types.ts
src/features/admin/knowledge-graph/components/KnowledgePointDrawer.tsx
src/features/admin/knowledge-graph/components/KnowledgeTable.tsx
src/features/admin/knowledge-graph/components/NodeDetailDialog.tsx
src/features/admin/knowledge-graph/components/PrerequisitePicker.tsx
src/features/admin/knowledge-graph/pages/KnowledgeGraphPage.tsx
src/features/admin/knowledge-graph/types.ts
src/features/admin/lessons/components/LessonKnowledgeField.tsx
src/features/admin/lessons/components/QuestionChooser.tsx
src/features/admin/lessons/components/TopicLessonsPanel.tsx
src/features/admin/lessons/components/VocabularySensePicker.tsx
src/features/admin/lessons/types.ts
src/features/admin/packages/api/packageApi.ts
src/features/admin/packages/components/PackageCreateForm.tsx
src/features/admin/packages/components/PackagePreviewDialog.tsx
src/features/admin/packages/components/PlacementPoolSummary.tsx
src/features/admin/packages/lib/useTestCatalog.tsx
src/features/admin/packages/lib/writingReviewCoverage.ts
src/features/admin/packages/pages/MockTestsPage.tsx
src/features/admin/packages/pages/PackagesPage.tsx
src/features/admin/packages/pages/PlacementTestsPage.tsx
src/features/admin/packages/pages/PracticeLibraryPage.tsx
src/features/admin/packages/pages/WritingReviewSetsPage.tsx
src/features/admin/questions/api/questionApi.ts
src/features/admin/questions/components/VersionForm.tsx
src/features/admin/questions/pages/QuestionBankPage.tsx
src/features/admin/rubrics/api/rubricApi.ts
src/features/admin/rubrics/components/RubricVersionDraftAction.tsx
src/features/admin/rubrics/pages/RubricsPage.tsx
src/features/admin/rubrics/types.ts
```

Content-specific reports added/updated:

```text
plans/261211-0109-admin-api-search-and-scroll/reports/content-progress.md
plans/261211-0109-admin-api-search-and-scroll/reports/content-implementation.md
plans/261211-0109-admin-api-search-and-scroll/reports/content-service-test-selection.txt
```

Preserved preexisting owned working-tree changes include backend AiDraftController, AiDraftReviewUseCases, AiDraftRepository, JdbcAiDraftRepository and JdbcAiDraftStoreTest; frontend ai-drafts/api/aiDraftApi.ts and types.ts, courses/lib/courseSearch.ts, ErrorTypeForm/error-types.css/ErrorTypesPage.test.tsx, questions/KnowledgePointPicker and packages/PackageTestTable. Existing drawer/menu improvements in files also changed by this worker were retained. This is not a clean-baseline diff or a claim of authorship over every line shown by git.

## Verification actually run

Working directory `backend`, elevated access to the existing Maven cache:

```powershell
mvn -o -q "-Dmaven.repo.local=C:/Users/Admin/.m2/repository" -pl services/content-service -am -DskipTests compile
```

Result: **PASS, exit 0**. Initial online compile was blocked by sandbox Maven Central access; the initial offline sandbox run could not read the cached antlr JAR. Neither blocked attempt is counted as a product-test run. Elevated offline compilation succeeded.

Final focused test command, working directory `backend`:

```powershell
mvn -o -q "-Dmaven.repo.local=C:/Users/Admin/.m2/repository" -pl services/content-service -am "-Dtest=AdminContentSearchIntegrationTest,AdminContentSearchControllerTest,ArchitectureTest" "-Dsurefire.failIfNoSpecifiedTests=false" test > services/content-service/target/admin-search-final-test.log 2>&1
exit $LASTEXITCODE
```

Result: **PASS, exit 0; 16 tests, 0 failures, 0 errors, 0 skipped**. Confirmed directly from the final Surefire XML files:

| Class | Tests | Time |
|---|---:|---:|
| AdminContentSearchIntegrationTest | 9 | 39.731s |
| AdminContentSearchControllerTest | 6 | 31.361s |
| ArchitectureTest | 1 | 13.303s |

Coverage includes real PostgreSQL migrations/query execution; records beyond the first 50; exact totals; keysets with duplicate descending keys and null names; accent/case/literal percent/underscore/backslash handling; importRef pagination and ownership; principal/filter cursor mismatch and tampering; invalid bounds/scalars; unopened curriculum branches; large relation/context sets; inactive-KP visibility; Writing duplicate evidence, legacy/zero/threshold/contributing-package behavior; examiner error-code semantics and public field exclusion; HTTP 401/403/400; and legacy-route precedence. This is targeted coverage, not exhaustive combinatorial coverage of every endpoint/filter.

Intermediate failures were corrected: integration fixtures needed unique importRef, required learning_type, the valid PROCEDURE enum and shorter VARCHAR(40) codes; a generic assertion needed a type-safe expression. An earlier all-green XML run returned shell exit 1; only the final explicit-native-exit command above is reported as the final clean pass.

Scoped frontend lint, working directory `frontend`:

```powershell
.\node_modules\.bin\eslint.cmd src/features/admin/courses src/features/admin/course-drafts src/features/admin/knowledge-graph src/features/admin/lessons src/features/admin/questions src/features/admin/packages src/features/admin/error-types src/features/admin/ai-drafts src/features/admin/rubrics
```

Result: **PASS, exit 0** after removing two embedded BOM characters in questionApi/packageApi. Log is under `backend/services/content-service/target/content-eslint.log`. Later narrow lint checks also passed for the final published-preview/drawer/schema and ContentSelect/KnowledgeGraphPage/LessonKnowledgeField/KnowledgePointDrawer changes. No frontend tests, build, typecheck or whole-repository lint/graphify command was run by this worker.

Final whitespace checks, workspace working directory:

```powershell
git -c safe.directory=C:/Users/Admin/OneDrive/Desktop/capstone-fall26/backend -C backend diff --check -- services/content-service
git -c safe.directory=C:/Users/Admin/OneDrive/Desktop/capstone-fall26/frontend -C frontend diff --check -- src/features/admin/courses src/features/admin/course-drafts src/features/admin/knowledge-graph src/features/admin/lessons src/features/admin/questions src/features/admin/packages src/features/admin/error-types src/features/admin/ai-drafts src/features/admin/rubrics
```

Result: **PASS, both exit 0**; Git emitted only LF/CRLF conversion notices. These checks cover tracked diffs. Existing graphify graphs were queried before discovery; no graph regeneration was performed. A local code/spec review was completed without delegation.

## Remaining concerns / primary-agent handoff

1. **Broader Content suite not run.** The coordinator measured 447 MB available RAM and severe paging/~100% CPU during concurrent backend suites and instructed workers not to start additional broad runs. `content-service-test-selection.txt` contains 164 candidate non-Docker/non-SpringBootTest class names, excluding 98 classes by annotation/base-class markers. It is only a prepared selection, not an executed check. The focused service integration/MVC tests and ArchitectureTest above did run.
2. **Final frontend validation belongs to the primary agent.** Full typecheck, final combined ESLint and graphify update are pending at this handoff. Existing frontend behavioral tests still include mocks/imports of replaced legacy array/page APIs and have not been ported comprehensively or run; do not claim they pass. Frontend tests/build were explicitly prohibited for this worker.
3. **Browser/Network checks with real author/examiner accounts were not run.** Verify page/picker scrolling, debounce/reset, selected values, relation warnings, reorder completeness, rubric editing, published Writing previews and authorization in the integrated application.
4. **Performance verification was not run.** No EXPLAIN ANALYZE, production-cardinality/short-q load measurement or deployed-stack validation is claimed. New SQL indexes and actual SQL pagination were covered by migration/query tests, not measured production load.
5. **Library active-sense integration requires its owner's verification.** The previously missing parameter now exists in source and is consumed by Content. Library tests and the complete cross-service behavior were outside this worker's ownership and were not run here.

All remaining concerns are explicitly recorded; no additional user approval is needed to continue the approved integration and verification work.
