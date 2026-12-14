# Frontend cursor fixture maintenance

Status: DONE_WITH_CONCERNS — fixture changes complete; ownership released to primary. Updated 2026-12-11.

Read frontend AGENTS.md, README, relevant Constitution/global/admin UI constraints and infinite-scroll decision, approved backend plan, integration review, and current production boundaries. Only the tests listed below, one test-only helper, and this report were edited. Production source, unrelated changes, and primary-owned `frontend/src/features/admin/packages/api/packageApi.test.ts` were left untouched.

Changed files and boundaries (paths relative to the workspace):

| File | Fixture/assertion conversion |
| --- | --- |
| `frontend/src/features/admin/packages/pages/MockTestsPage.test.tsx` | `listAllPackages` to `searchContent('packages')`; explicit first/continuation pages and independent `packageSummary`; access, counts, create/archive behavior retained. |
| `frontend/src/features/admin/packages/pages/PlacementTestsPage.test.tsx` | Cursor package pages, remote pool filter, independent published-pool summary; pool locking and draft movement retained. |
| `frontend/src/features/admin/packages/pages/PracticeLibraryPage.test.tsx` | Cursor package pages and independent summary; remote skill filter, source/access display, hide/restore and edits retained. |
| `frontend/src/features/admin/packages/pages/WritingReviewSetsPage.test.tsx` | `writing-review-coverage` search/summary and on-demand contributing-package search replace package-preview/tree enumeration; 0/2/3 prompt warnings, ordering, missing-name fallback, retry and empty cases retained. |
| `frontend/src/features/admin/packages/components/PackageCreateForm.test.tsx` | Expandable remote course/topic/lesson pickers and selected-ID hydration replace native-select/fetch-all fixtures; selected labels and create payloads asserted. |
| `frontend/src/features/admin/packages/pages/PackagesPage.test.tsx` | `searchPackages(filters, cursor, signal)`, navbar search context, remote pickers, selected-ID lookup, continuation and removal of appended rows after filter reset. |
| `frontend/src/features/admin/packages/pages/PackageAuthoring.integration.test.tsx` | HTTP `/search` routes and cursor envelopes for packages/courses/topics/questions; expandable picker interaction and selected-ID requests; authoring/write assertions retained. |
| `frontend/src/features/admin/packages/components/SectionQuestionsEditor.test.tsx` | Question-bank mock now uses `searchQuestions` and cursor responses. |
| `frontend/src/features/admin/knowledge-graph/pages/KnowledgeGraphPage.test.tsx` | Separate point search, selected-ID lookup, context and relation pages replace whole-tree reads; flat table/order/warnings, remote filters, context chart, detail/edit/write cases preserved. |
| `frontend/src/features/admin/knowledge-graph/components/KnowledgePointDrawer.test.tsx` | Remote topic/prerequisite candidates; complete prerequisite replacement gate, continuation failure/retry, complete edited set, and selected-label retention across search. |
| `frontend/src/features/admin/lessons/components/LessonEditorDrawer.test.tsx` | Selected point/context pages, partial-context warning and continuation, prerequisite addition, cursor question search and actual vocabulary HTTP boundary. |
| `frontend/src/features/admin/lessons/components/TopicLessonsDrawer.test.tsx` | Resource-scoped `topics/{id}/lessons` search plus point/context and question-search mocks; reload/reorder/write assertions retained. |
| `frontend/src/features/admin/lessons/components/QuestionChooser.test.tsx` | `searchQuestions` with first/continuation responses; filter, ownership, selection and retry expectations retained. |
| `frontend/src/features/admin/lessons/components/VocabularySensePicker.test.tsx` | Actual `apiRequest` cursor endpoint replaces `suggestVocabulary`; debounce, one-character search, cancellation, continuation/retry, selected meanings and creation remain covered. |
| `frontend/src/features/admin/course-drafts/components/CourseKnowledgeDialog.test.tsx` | `offered` supplies selected-row metadata only; remote catalog, skill/CEFR/query filters, continuation and loaded-row-only selection; limits and retained selection preserved. |
| `frontend/src/features/examiner/grading/pages/ExaminerGradingPages.test.tsx` | Auth includes EXAMINER roles; unified queue and completed-history cursor HTTP fixtures, server filters/counts and 20/20/5 continuation scenario; remote error catalog and selected-code lookup, radio/checkbox interaction; draft/write/anonymity assertions retained. |
| `frontend/src/features/examiner/dashboard/pages/ExaminerDashboardPages.test.tsx` | Auth roles and bounded open-job cursor sample with server total, size 50 and `ATTENTION_FIRST`; existing completed-sample API preserved. |
| `frontend/src/test/cursor-fixtures.ts` | New test-only cursor-envelope helper; continuation totals/cursors are explicit at call sites. |

Verification performed: manual source/diff review, scoped searches for obsolete boundaries, read-only case-count comparison, encoding review and scoped `git diff --check`. No existing cases were skipped or removed; added cases remain inside existing suites. No new test suite was created.

Remaining risks and intentionally unchanged fixtures:

- **Tests, build, typecheck, lint and graphify were not run**, as explicitly prohibited. No passing runtime or type-level result is claimed. Primary owns those final checks, especially asynchronous picker hydration, cursor scrolling and HTTP schema parsing.
- No remaining mocks of the listed removed boundaries were found in the scanned owned component/page tests. The additional obsolete fixtures found during the scan are included above.
- The dashboard completed-results sample still calls the numbered `listMyCompletedReviews` API in current production, so its legacy response remains intentional. Queue/history pages use the cursor endpoint.
- Legacy `suggestVocabulary` API tests and the pure writing-coverage calculation tests remain unchanged because those exports still exist; they are not mocks of the converted UI boundary.
- This scope does not verify monitoring pages, point-management inputs, or primary-owned picker production fixes. No broader regression suite, exhaustive date-range/history pagination scenario, or end-to-end browser check was added or executed.

No agents, commit, push, publish or deploy. Ownership of all listed fixture files is released.
