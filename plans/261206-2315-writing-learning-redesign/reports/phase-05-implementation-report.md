# Phase 5 implementation report: examiner checklist review for SHORT writing (backend)

Status: code and tests written, **nothing compiled or run** (no shell/Maven in this session). Every edited file was re-read for imports,
signatures and constructor call sites. Frontend, content-service and other phases untouched. Nothing committed.

## Migration

- `services/assessment-service/src/main/resources/db/migration/V39__human_review_short_checklist.sql` (V38 was the last).
  Adds `human_review_submissions.checklist JSONB`; task check now `TASK_1|TASK_2|SHORT`; `rubric_snapshot` nullable with
  `rubric_snapshot IS NOT NULL OR task = 'SHORT'`; completion check: open / banded finished (band+criteria+feedback, checklist NULL,
  task <> SHORT) / SHORT finished (band and criteria NULL, error_codes and checklist NOT NULL). The two V14 checks have generated names:
  a DO block finds them by definition and raises if it does not find exactly two (unverified against a real database).

## Files changed

Shared
- `shared/common-events/.../HumanReviewCompletedV1.java`: optional `checklist` (`@JsonInclude(NON_NULL)`), 8-arg ctor kept, `ChecklistItem(code, judgment)`.
- `shared/common-events/src/test/.../HumanReviewCompletedV1JsonTest.java`: two tests (short event; absent field / old payload).

Assessment
- main: `CreateHumanReviewRequest`, `CompleteHumanReviewRequest`, `CompleteHumanReviewCommand`, `InternalHumanReviewController`,
  `HumanReviewResponse`, `GlobalExceptionHandler` (422 `CHECKLIST_INCOMPLETE`, `details.expectedCodes` comma separated),
  new `ChecklistIncompleteException`, `HumanReviewService`, `HumanReviewCompletedAnnouncer` (7-arg overload, 6-arg kept),
  `HumanReviewStore`, `JdbcHumanReviewStore`, `ExaminerQueueStore` (`Essay.checklist`, `ChecklistItem`), `JdbcExaminerQueueStore`.
- test: new `ShortChecklistReviewIntegrationTest` (Testcontainers), new `HumanReviewServiceShortChecklistTest` (Mockito),
  `InternalHumanReviewControllerTest` (+3 tests).

Learning
- main: `HumanReviewResult` (+`checklist`, `ChecklistMark`), `HumanReviewCompletedParser`, `ApplyHumanReviewResultUseCase`,
  `HumanReviewUseCase` (SHORT branch, `requireExaminerAvailable` and its 409 removed), `HumanReviewClient` (`CreateReview.checklist`,
  `ChecklistItem`, `ChecklistMark`, `Review.checklist`), `RestHumanReviewClient`, api `HumanReviewResponse` (+`checklist`),
  `SubmitLessonEssayToExaminerUseCase`, `SubmitPracticeEssayToExaminerUseCase` (guard removed),
  `SubmitPracticeAttemptUseCase` (one condition, see decisions).
- test: `HumanReviewShortWritingTest` (rewritten), `HumanReviewCompletedParserTest`, `ApplyHumanReviewResultUseCaseTest` (+9 SHORT tests),
  `RestHumanReviewClientTest` (+3), `SubmitLessonShortWritingTest` (refusal test replaced; adds a `HumanReviewClient` mock bean),
  `LessonWritingCompletionIntegrationTest` (refusal test replaced; `shortBlock` now has a real checklist spec).

Docs: `docs/contracts/human-review-v1.md` (new "Short writing reviews" section), `human-review-completed-v1.md` (optional field, dead-letter
rules, "A short writing review" section), `lesson-writing-v1.md` (three `EXAMINER_NOT_AVAILABLE_FOR_SHORT` statements replaced).

## Decisions where the plan was silent (smallest consistent option)

1. Checklist **items** live in `prompt_snapshot->'checklist'` (`[{code, criterion}]`, no knowledge point); the examiner's **judgments** live in
   the new `checklist` column. Keeps create-idempotency comparison stable. Items are validated at create (non-empty, distinct non-blank code).
2. Event for SHORT: `criteria: []`, `checklist` in prompt order. Assessment stores judgments in prompt order whatever order was sent.
3. Wrong checklist at completion (missing / repeated / unknown code, or none) is `422 CHECKLIST_INCOMPLETE`; bad judgment value, band/criteria on
   SHORT, checklist on a banded job, missing band/criteria on a banded job are `400`.
4. Learning refuses (dead-letter via `IllegalArgumentException`) when: checklist present for a non-SHORT essay, absent for a SHORT essay,
   or codes differ from the stored prompt's codes. KPs come only from the stored prompt.
5. Mastery for SHORT reuses `ShortChecklistRule.byKnowledgePoint` (any FAIL = FAIL). When the examiner replaces the AI, evidence refs removed
   cover every point of the question (prompt KPs + checklist KPs), `forWriting` and `forPracticeSet`.
6. A SHORT essay that takes the prompt but writes no evidence releases the claim (mirrors the AI path).
7. Study points for SHORT: marked errors, then `{kind: "KNOWLEDGE_POINT", knowledgePointId, ...}` per point with a failed item. No criterion
   reviews are made, promoted or closed. Stored `overall_band` is NULL, `passed` = every item PASS.
8. `SubmitPracticeAttemptUseCase`: for an essay an examiner graded, the set no longer adds question-point evidence when the prompt is SHORT
   (the checklist already wrote per-point evidence; adding the set's whole-answer pass would double count).
9. `HumanReviewUseCase.request` on a SHORT essay whose stored prompt has no checklist: `409 NOT_REVIEWABLE`, before any credit is spent.
10. Task/rubric: only SHORT may omit `rubric` on create; the SHORT request carries no rubric fields at all.

## Known limitations / not done

- Chart facts are not sent to the examiner (blind review shows prompt stem, answer, checklist only).
- Examiner "finished" history (`h.band IS NOT NULL`) excludes SHORT reviews; documented.
- Frontend examiner form not done (out of scope for this task).
- Deploy order: Learning first, then Assessment (Learning ignores the field until deployed; V39 must precede Assessment code).

## Unverified (could not run)

- Compilation of any module; all unit and Testcontainers tests; V39 against Postgres (DO block constraint discovery, `IS NOT DISTINCT FROM`
  idempotency query, typed `CAST` params in `JdbcHumanReviewStore.complete`).
- Mockito matching in the new tests (`eq(null)` casts, `isNull()` on the band) and the `ArgumentCaptor` of a null value.
- Jackson reading `HumanReviewClient.Review` (record with several constructors, as before) and the `@JsonInclude` on the new component.
