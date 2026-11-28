# Phase 2: one grader for every Assessment essay

## Requirements

- Topic tests (`TOPIC_GATE`), course tests (`COURSE_GATE`) and official practice (`OFFICIAL_PRACTICE`) essays go to
  Learning's `EssayGrader` through the bridge built for placement (`PlacementWritingDelegation`,
  `PlacementWritingGradingJob`, `docs/contracts/placement-writing-grading-v1.md`).
- Fallbacks unchanged: an essay Learning fails or does not answer within `stuck-after` goes back to Assessment's
  grader; for gate tests that grader still hands over to an examiner when it fails.
- Course tests keep their rule: the AI grade is a preview and the examiner's grade is final
  (`GateResultAssembler.completeIfGraded` returns early for `COURSE_GATE`).
- The test result screens show the practice Writing result when Learning graded the essay, as the placement report does.

## Code facts

- `EnqueueGateEssayGradingService` (lines 85-96) queues the AI jobs for the three test types; call the delegation after
  `enqueueAi`, inside the same transaction.
- On a result, `PlacementWritingCompletedListener` calls `PlacementGradingService.completeIfGraded` only. It must
  complete the attempt the way `GradeGateEssayJobUseCase.completeAttempt` does: placement or `GateResultAssembler`.
- Learning keeps one `placement_writing_jobs` row per attempt; nothing in it is placement-specific.
- The learner read `GET /api/learning/placement-grades/{attemptId}` is generic as well.

## Naming (open question in plan.md)

Proposed, before any deploy: events `EssayGradingRequested.v1` / `EssayGradingCompleted.v1`, Learning table renamed by
a new migration, endpoint `GET /api/learning/test-grades/{attemptId}` (web updated), contract
`docs/contracts/test-essay-grading-v1.md`.

## Steps

1. Assessment: delegation for the three test types; listener completes placement or gate attempts.
2. Optional rename (above).
3. Web: topic and course test results embed `WritingResultDetail` when the band matches, otherwise keep today's comments.
4. Contracts: the essay grading contract, `assessment-grading-v1.md`; record the reversed decision in the old plan.

## Tests

- Integration: a topic test essay graded by Learning completes the attempt; a failed one falls back to the local grader
  and then to an examiner; a course test stays waiting for the examiner.
- Web: topic test result with and without detail.

## Risks

- Gate tests decide progress (topic pass, course score): a grading difference between the two graders changes outcomes.
  Measure on the gold set before switching (see the evaluation answer, item 4).
- No per-day LLM quota on this path; tests are bounded by attempt rules, as for placement.
