# Learner examiner review: checklist wording

Learner `GET /api/learning/writing-submissions/{id}/human-review` now returns `checklist: [{code, judgment, criterion}]` for a short writing review.

- Source: the checklist of the prompt Learning keeps with the essay (`WritingSubmission.prompt().checklist()`, already loaded by `findOwned`). No HTTP call, no Content call, no transaction or lock change.
- `criterion` is `null` when the stored prompt has no item with the mark's code. The `checklist` field is still omitted for every other review.
- Only learner read endpoint for writing examiner reviews: `HumanReviewController`. `ExaminerReviewController.cancel` returns a cancelled review (no checklist), so unchanged.

## Changed files (services/learning-service unless noted)
- `src/main/java/com/ieltspath/learning/application/writing/usecase/HumanReviewUseCase.java`: new `checklistCriteria(userId, submissionId)` returning code -> criterion.
- `src/main/java/com/ieltspath/learning/api/writing/dto/response/HumanReviewResponse.java`: `checklist` is `List<ChecklistResult>`; `of(review, studyPoints, criteria)`.
- `src/main/java/com/ieltspath/learning/api/writing/controller/HumanReviewController.java`: passes the wording to the response.
- Tests: `HumanReviewShortWritingTest` (3 new), new `api/writing/dto/response/HumanReviewResponseTest`, `HumanReviewControllerTest` (WebMvc GET shape).
- `docs/contracts/human-review-v1.md`: "What the learner reads" updated.
