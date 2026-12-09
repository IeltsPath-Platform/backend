# Phase 2 implementation report: Writing objective evidence filter

Nothing was compiled or run (no shell). Everything below is checked by reading only.

## Design
- `domain/mastery/service/WritingObjectiveEvidence` (pure): `drops(kp, skillByKp, trapKps)` and `keep(list, skillByKp, trapKps)`. Drops a KP only when its catalog skill is WRITING and it is not an error-trap KP. A KP missing from the catalog is kept. Keeps order. Returns a mutable new list.
- `application/mastery/service/WritingObjectiveFilter` (`@Component`): reads the local `knowledge_point_catalog` once per scope (one `= ANY(?)` query), builds the skill map and trap set (a catalog row with `parent_kp_id` is a trap child, the same rule `ErrorTrapCatalog` uses), then calls the pure function.
  - `keep(List<KnowledgeEvidence>)`: one read for the KPs in the list.
  - `scope(Collection<UUID>)` returns `Scope` with `keep`, `dropsEvidenceOf(kp)` and `reviewable(kps)`. It is used where a submission has many items (practice, assessment) so the catalog is read once, not per item (AGENTS 3.7).
- Port `KnowledgePointCatalogRepository.findByIds(Collection<UUID>)` plus the JDBC adapter. Deviation from the plan's `skillsOf`: it returns whole entries because the trap exemption needs `parent_kp_id` as well as `skill`. No Content call anywhere.
- The new constructor parameter `WritingObjectiveFilter` is the last parameter of each of the six classes.

## Call sites (main)
| Class | Change |
|---|---|
| `SubmitLessonExerciseUseCase` | `counted = writingFilter.keep(firstAnswers)` before `evidence.append`; `recordEvidence` and `dueReviews` use `counted`. No ordinary-KP review is created there, so nothing else changes. |
| `SubmitPracticeAttemptUseCase` | Scope built once from the non-open-answer (objective) items. Each item's evidence goes through `objectiveScope.keep` only when the item is objective. Essay, examiner and speaking branches untouched. Error-trap evidence (`errorTrapEvidence.append`) untouched. Review planner input: for objective items the `ItemOutcome` KPs are `objectiveScope.reviewable(kps)`, so Writing KPs never reach `PracticeReviewPlanner`/`PracticeReviewRule`. `PracticeReviewPlanner` itself is unchanged. |
| `FreePracticeSubmission` | `kept = writingFilter.keep(firstAnswers)` before append, `recordEvidence`, `dueReviews`. Essays are refused in this class, so the whole list is objective. It has no ordinary review. |
| `SubmitReviewUseCase` | `keep` before append, `recordEvidence`, `dueReviews`. A review set only closes its own review and creates no new ordinary review. |
| `SubmitDiagnosticProbeUseCase` | `keep` before append, `recordEvidence`, `dueReviews`. |
| `ApplyAssessmentResultUseCase` | Scope built from the non-essay items. For a non-essay item, a dropped KP is skipped in evidence, in `wrong` and in `considered`. Essay items (found through the existing `essays.essayQuestionVersions`) are unchanged. Leaving the KP out of `considered` matters: `ReviewReevaluation` counts a KP with no profile as mastery 0 and would otherwise create a blocking review. |

Not touched: `SubmitLessonEssayUseCase`, `ApplyHumanReviewResultUseCase`, `AiResultEvidenceDrop`, speaking paths, rebuild logic, `KnowledgeEvidence`, ArchUnit.

## Tests
New:
- `domain/mastery/service/WritingObjectiveEvidenceTest`: drops WRITING, keeps WRITING trap, keeps READING/LISTENING/SPEAKING, keeps a KP unknown to the catalog, keeps order, empty input, `drops` matrix.
- `application/mastery/service/WritingObjectiveFilterTest`: mixed batch with one catalog read, empty input reads nothing, `reviewable` and `dropsEvidenceOf`.
- `application/curriculum/usecase/SubmitLessonExerciseWritingEvidenceTest` (no unit test existed for this class, only Testcontainers ones): Writing KP gives no evidence and the event is still logged; Reading KP gives evidence.
- `application/practice/service/FreePracticeSubmissionWritingTest`: Writing gives no evidence and the events are logged; Reading gives evidence.
- Added to `SubmitPracticeAttemptUseCaseTest`:
  - Writing and Reading wrong-answer items in one set with no section skill: no Writing evidence and no Writing review, the Reading evidence and the Reading review are made, and the trap path still runs.
  - A Writing-only set gives no evidence and no review.
  - A Writing choice item next to an AI-graded essay: the essay evidence is intact.
- Added to `SubmitReviewUseCaseTest` and `SubmitDiagnosticProbeUseCaseTest`: a WRITING KP gives no evidence and the events are logged; a READING KP gives evidence.
- Added to `ApplyAssessmentEssayCountingTest`: a WRITING choice item is dropped from evidence, `considered` and `wrong` while the essay and Reading evidence stay; an essay-only result keeps its evidence; a WRITING error-trap KP on a choice item keeps its evidence.

Existing constructors updated for the new last parameter (real filter over a mock catalog, which drops nothing): `ApplyPlacementResultUseCaseTest`, `UserDeletionLearningTest`, `SubmitPracticeAttemptSpeakingTest`. No existing test asserted evidence for a Writing-skill objective answer (grep of unit and integration tests).

## Not sure it compiles or passes (please run)
- `JdbcKnowledgePointCatalogRepository.findByIds`: `jdbc.query(sql, statement -> {...}, ENTRY)` with a typed `RowMapper` constant. This mirrors `JdbcKnowledgeEvidenceRepository.findByQuestionVersions`, but I did not compile it.
- `SubmitLessonExerciseWritingEvidenceTest` mocks `LessonAccess`, `LessonViewAssembler`, `TopicCompletion` and `LessonProgress` (concrete classes). It needs the mock-maker to handle non-final classes, as other tests already do.
- `SubmitPracticeAttemptUseCaseTest` new tests: the first one relies on the `RemoteReads` re-run (the body runs twice when it asks for set availability), so I used `atLeastOnce` for the trap `append` verification and exact counts only for the write calls that happen after the review plan.
- `SubmitReviewUseCaseTest` new tests: `verify(..., never())` and `atLeastOnce()` are used because the transaction body can run twice (difficulty read).
- The Testcontainers integration tests (`LessonSubmissionIntegrationTest` and others) were not run. They autowire the new bean, which needs `KnowledgePointCatalogRepository`, already a bean.

## Open points for the controller
- Diagnostic probe follow-up: `DiagnosticFlow.afterAnswer` can still open diagnostic reviews for prerequisite KPs of a probed Writing KP, driven by probe pass/fail and not by evidence. The brief named only the practice and assessment planners, so I left it. If Writing prerequisites must not get such reviews, filter in `DiagnosticFlow`.
- There is no migration and there is no data cleanup, as instructed. Existing demo `kp_evidence` rows for Writing objective answers stay until the reseed and rebuild.
- Docs (AGENTS 3.8 mastery section) are not updated here. The plan puts that in the docs phase.

Status: DONE_WITH_CONCERNS (unverified compile and test run).
