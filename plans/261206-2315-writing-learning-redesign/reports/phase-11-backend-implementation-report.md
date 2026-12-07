# Phase 11 backend implementation report: content author support for short writing and standalone review sets

Status: DONE_WITH_CONCERNS (nothing compiled or run; Maven and the shell were not available to this agent)

## Scope

Content service only (code, tests, `docs/contracts`). Learning service, assessment service, shared and frontend were not touched.

## Behaviour added

1. SHORT writing block in lesson authoring
   - `LessonAuthoringRepositoryAdapter.exerciseBlockIssues` accepts an essay block whose question has `answerSpec.task = "SHORT"` and checks it with the same `ShortWritingSpec` rules used on publish, against the KPs the question is mapped to (one KP code query).
   - Issue codes on `LESSON_NOT_PUBLISHABLE`: `ESSAY_TASK_INVALID` (mixed or empty block, or a Task 1 / Task 2 prompt without a valid band, chart facts or image), `ESSAY_SHORT_INVALID` (format, word range, chart facts), `ESSAY_CHECKLIST_INVALID` (checklist rules).
2. Short writing on question publish
   - `ShortWritingSpec.problem` returns `SHAPE` or `CHECKLIST`; `valid` delegates to it, so there is one copy of the rules.
   - `PublishQuestionVersionUseCase.validateShort` throws the new `ShortWritingInvalidException` (extends `QuestionVersionNotPublishableException`, so existing catches still work). `GlobalExceptionHandler.handleShortWritingInvalid` answers 422 with a Vietnamese message and `details.code` = `ESSAY_SHORT_INVALID` or `ESSAY_CHECKLIST_INVALID`. Bulk publishing keeps `QUESTION_VERSION_NOT_PUBLISHABLE`.
3. Standalone PRACTICE_SET
   - Create and update already worked without a lesson (null `lessonId` allowed for PRACTICE_SET, `PKG` code pattern). No creation-path change; a test and the contract now state it.
   - List filters added on `GET /api/content/admin/packages`: `knowledgePointId` (UUID; keeps packages whose shown version holds a question mapped to the point) and `standalone` (Boolean; true keeps packages bound to no lesson, topic or course; false or omitted applies no filter). They combine with the existing filters.
   - `AuthorPackageReader.Filter` grew to 12 components (`knowledgePointId`, `standalone` added at the end); a 10-argument convenience constructor was added and the older constructors delegate to it, so existing callers compile unchanged. The count query joins the shape tables when a KP filter or skill filter is present.
4. Vietnamese validation errors for the cases above; stable codes only in `details.code`.

## Files changed (content-service)

Main:
- `application/port/AuthorPackageReader.java`
- `infrastructure/persistence/adapter/JdbcAuthorPackageReader.java`
- `api/controller/ContentPackageAuthoringController.java`
- `application/service/ShortWritingSpec.java`
- `domain/exception/QuestionVersionNotPublishableException.java` (protected message constructor)
- `domain/exception/ShortWritingInvalidException.java` (new)
- `application/usecase/PublishQuestionVersionUseCase.java`
- `api/exception/GlobalExceptionHandler.java`
- `infrastructure/persistence/adapter/LessonAuthoringRepositoryAdapter.java`

Tests:
- `api/controller/ContentPackageAuthoringErrorTest.java` (2 added)
- `infrastructure/persistence/LessonAuthoringIntegrationTest.java` (2 added, helpers)
- `application/usecase/PublishQuestionVersionUseCaseTest.java` (`refusalCode`, 1 added)
- `api/exception/ShortWritingInvalidResponseTest.java` (new)
- `infrastructure/persistence/adapter/JdbcAuthorPackageReaderTest.java` (KP and standalone filters)

Docs:
- `docs/contracts/lesson-authoring-v1.md`
- `docs/contracts/question-publication-v1.md`
- `docs/contracts/content-package-authoring-v1.md`

Phase 10 files (migrations V164, V165, `WritingReviewContentSeedMigrationTest`, `ErrorTrapCoverageMigrationTest`) are in the phase 10 report.

## Unverified

- Nothing compiled or run. Call sites of `AuthorPackageReader.Filter` were checked by search (all go through the older constructors or the new 10-argument one), and the `JdbcAuthorPackageReader` SQL was assembled with explicit leading spaces so clauses do not join into `WHERE TRUEAND`.
- `ESSAY_TASK_INVALID` semantics: it was the existing issue for essay blocks; it now covers only Task 1 / Task 2 and block-shape problems, and a short prompt reports its own two codes. A client that treated every essay issue as `ESSAY_TASK_INVALID` should read the new codes.
- The review search of the learning service defaults `minQuestions` to 3; the seeded one-question review sets sit below it (see phase 10 report).
