---
phase: 1
title: "Bỏ QUIZ"
status: completed
priority: P1
dependencies: []
---

# Phase 1: Bỏ QUIZ

## Vì sao
QUIZ chỉ là tên loại chừa sẵn: không có luật publish riêng, không có màn cho học viên, không có tài liệu. Bỏ để khỏi để lại một loại bài không ai làm.

## Việc cần làm

**Content**
- `PackageType.java`: bỏ `QUIZ` (dòng 8) và mã tiền tố `QZ` (dòng 23).
- Migration mới: siết `content_packages_package_type_check` (định nghĩa gần nhất ở V28) không còn `QUIZ`.
- Test: `ContentPackageControllerTest`, `ChangePackageVisibilityUseCaseTest`, `CreateContentPackageUseCaseTest`, `GetReadingPassageUseCaseTest`, `LearningContentUseCasesTest`, `ContentPackageTest`, `CourseCoverageAnalyzerTest`, `LessonAuthoringIntegrationTest`, `JdbcAuthorPackageReaderTest`.

**Assessment**
- `AttemptType.java`: bỏ `QUIZ` (enum dòng 6, case dòng 22).
- Migration mới: định nghĩa lại CHECK của `attempt_type` (V1 dòng 7, V5 dòng 20) không còn `QUIZ`.
- Test: `AssessmentAnswerExposureWebMvcTest`, `AssessmentCompletedEventFactoryTest`, `AutoGradingIntegrationTest`, `CreateAssessmentResultUseCaseTest`, `SaveAttemptResponseUseCaseTest`, `StartAssessmentAttemptUseCaseTest`, `AssessmentAttemptTest`, `ContentPackageClientTest`, `AssessmentOutboxIntegrationTest`.

**Learning**
- `ApplyAssessmentResultUseCase` (`REVIEWED_TYPES`) và `AssessmentCompletedParser` (`TYPES`): bỏ `"QUIZ"`.
- Giữ chấp nhận sự kiện cũ có `assessment_type = QUIZ` nếu outbox còn tồn: kiểm tra trước khi bỏ khỏi parser (xem rủi ro).

**Frontend**
- `PackageCreateForm.tsx:20`, `packageLabels.ts:5-6`, `types.ts:4`, `CodeSettingsPage.tsx:26` (tiền tố `QZ`); test `packageApi.test.ts`, `PackageCreateForm.test.tsx`.

**Tài liệu**
- `assessment-completed-v2.md:70`, `content-package-authoring-v1.md:232`, `learning-content-internal-v1.md`, `lesson-learning-v1.md`, README của assessment, content, learning; `.sdd/database/DATABASE_V5.md`.

## Dữ liệu
Không có migration hay seed nào chèn QUIZ, nhưng form tạo package từng cho tạo QUIZ nên môi trường có thể còn dòng QUIZ. Migration phải xử lý các dòng đó (lưu trữ hoặc xóa) hoặc kiểm tra trước và dừng rõ ràng, không siết ràng buộc mù. Chọn cách xử lý theo câu hỏi mở 4.

## Kiểm chứng
Migration chạy được trên DB có sẵn dòng QUIZ và trên DB trống; test từng service xanh; không còn chữ `QUIZ` trong code (trừ ghi chú migration).

## Rủi ro
Sự kiện `assessment-completed` loại QUIZ còn trong outbox hoặc queue khi deploy: parser phải không làm hỏng việc xử lý các sự kiện đó.
