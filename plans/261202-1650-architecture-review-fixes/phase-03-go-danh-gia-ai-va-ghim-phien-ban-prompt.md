# Phase 03: Gỡ chức năng đánh giá AI và cơ chế ghim phiên bản prompt

Finding: F3, F2 (phần assessment). Effort: M. Đã quyết, không còn câu hỏi chờ duyệt.

## Quyết định (02/12/2026)

1. Chức năng "Đánh giá AI chấm Writing" của tác giả nội dung (so sánh lệch điểm giữa giám khảo và AI) đã bị bỏ. Phase này **gỡ code** thay vì tách port và dựng job bền như bản plan đầu.
2. Gỡ luôn **cơ chế ghim**: nút "Kích hoạt bản này" của màn hình đó ghim AI vào một phiên bản rubric đã kiểm tra. Sau phase này chỉ còn một luật: **AI luôn chấm theo rubric "Đang dùng" (`ACTIVE`) trên trang "Rubric chấm Writing"**.

Trang "Rubric chấm Writing" và phần quản lý rubric của Content không đổi.

Hệ quả đã chấp nhận: không còn bước "phải đánh giá đạt ngưỡng rồi mới cho AI dùng rubric mới". Rubric được chuyển sang "Đang dùng" là có hiệu lực ngay ở lần chấm kế tiếp.

Hai finding biến mất cùng với code:

- F3: `AiEvaluationService.start()` gọi HTTP trong transaction, chạy nền bằng `CompletableFuture` sau commit, run kẹt `RUNNING` khi instance chết.
- F2 (phần assessment): `AiEvaluationService` và `AiEvaluationReadService` giữ `JdbcTemplate` và SQL ở tầng application.

## Context

Hiện trạng trên `main` @ `e8996fd1`.

**Chức năng đánh giá AI**

- Web: mục menu đã ẩn (`offMenu: true` ở `frontend/src/features/admin/adminMenu.ts`), nhưng route `/content-author/ai-evaluation` và hai trang trong `features/admin/ai-evaluation/` vẫn còn.
- Backend còn nguyên: 8 endpoint dưới `/api/assessments/admin` (`ai-gold-essays`, `ai-gold-essays/import-comparisons`, `ai-evaluations`, `ai-evaluations/{id}`, `ai-prompt-activations`), hai service, cấu hình `assessment.ai-eval.*`, route riêng ở Gateway.

**Cơ chế ghim**

- Bảng `ai_prompt_activations` (assessment) giữ mỗi task một dòng `prompt_version` dạng `<mã rubric>@<phiên bản>+tpl<template>`. Đường ghi duy nhất là `POST /api/assessments/admin/ai-prompt-activations`, đòi một run đã đạt ngưỡng. Không migration nào ghi sẵn dòng, nên database mới không có ghim.
- Learning: mỗi lần chấm, `EssayGrader.grade` gọi `EssayPromptActivationProvider.activatedVersion` (`RestEssayPromptActivationClient` → `GET /internal/assessments/ai-prompt-activations`).
  - Không có ghim: lấy rubric `ACTIVE` (`content.getActiveRubric`) và template `learning.writing.default-template` (mặc định `v3`).
  - Có ghim: lấy đúng phiên bản rubric đó (`content.getRubricVersion`), kể cả khi đã `RETIRED`; lệch thì `PROMPT_VERSION_UNAVAILABLE`.
- Assessment (bộ chấm dự phòng): `GradeGateEssayJobUseCase.activatedVersion` đọc `PromptActivationProvider`, truyền `expectedPromptVersion` vào `EssayGradingPort.Prompt`; `OpenAiCompatibleEssayGrader` xử lý hai nhánh giống Learning. Không có ghim thì dùng rubric `ACTIVE` và template đầu tiên.

## Requirements

1. Không còn endpoint, service, cấu hình và màn hình của chức năng đánh giá AI.
2. Hai bộ chấm không đọc ghim nữa: luôn dùng rubric `ACTIVE` của Content. Template giữ đúng hành vi "chưa ghim" hiện có của từng bộ chấm (Learning: `learning.writing.default-template`; bộ chấm dự phòng của Assessment: template đầu tiên).
3. Learning không còn gọi Assessment trước mỗi lần chấm essay.
4. `promptVersion` lưu kèm mỗi bài chấm giữ nguyên định dạng `<mã rubric>@<phiên bản>+tpl<template>`; bài đã chấm trước đó đọc như cũ.
5. Không migration phá dữ liệu: các bảng `ai_gold_essays`, `ai_eval_runs`, `ai_eval_items`, `ai_eval_daily_usage`, `ai_prompt_activations` giữ nguyên, chỉ không còn ai đọc để chấm. Xóa bảng là quyết định riêng, cần duyệt rõ (`AGENTS.md` §5).
6. Contract và tài liệu khớp với code trong cùng PR.

## Files

```text
Frontend (repo riêng)
  xóa   src/features/admin/ai-evaluation/
  sửa   src/features/admin/AdminRoutes.tsx, adminMenu.ts, adminMenu.test.ts

learning-service
  xóa   application/port/EssayPromptActivationProvider.java
        infrastructure/client/RestEssayPromptActivationClient.java
        test: RestEssayPromptActivationClientTest
  sửa   application/service/EssayGrader.java            (bỏ tham số activations, nhánh có ghim, resolveRubric theo phiên bản)
        application/port/LearningContentClient.java,
        infrastructure/client/RestLearningContentClient.java   (bỏ getRubricVersion nếu không còn ai gọi)
        application/service/WritingSettings.java        (chú thích của defaultTemplate)
        test: EssayGraderTest, EssayGraderNextBandTest, EssayGraderSecondTemplateTest, EssayGraderTaskChecksTest,
              FreeWritingIntegrationTest, FreeWritingToExaminerIntegrationTest, LessonWritingIntegrationTest,
              PracticeEssayIntegrationTest

assessment-service
  xóa   api/controller/AiEvaluationController.java, AiEvaluationReadController.java
        api/controller/InternalPromptActivationController.java
        api/dto/request/CreateAiEvaluationRequest.java
        application/service/AiEvaluationService.java, AiEvaluationReadService.java
        application/port/EvaluationRunSettings.java, PromptActivationProvider.java
        infrastructure/client/ConfiguredEvaluationRunSettings.java
        infrastructure/persistence/adapter/JdbcPromptActivationProvider.java
        test: AiEvaluationControllerTest, AiEvaluationControllerWebMvcTest,
              AiEvaluationEssayFailureTest, AiEvaluationServiceTest
  sửa   application/usecase/GradeGateEssayJobUseCase.java           (bỏ activations và activatedVersion())
        application/port/EssayGradingPort.java                      (Prompt bỏ expectedPromptVersion)
        infrastructure/client/OpenAiCompatibleEssayGrader.java      (bỏ nhánh có ghim)
        application/port/ActiveRubricProvider.java,
        infrastructure/client/ContentRubricClient.java              (bỏ getVersion nếu không còn ai gọi)
        src/main/resources/application.yml                          (bỏ assessment.ai-eval.*)
        test: GradeGateEssayJobUseCaseTest, ReviewReadsAuthorizationTest, ReviewReadsIntegrationTest
  giữ   infrastructure/persistence/adapter/JdbcDeletedUserStore.java  (bảng còn thì việc xóa dữ liệu tài khoản còn)
        mọi migration đã có

Ngoài service
  infra/config-server/config-repo/assessment-service.yaml   (bỏ assessment.ai-eval.*)
  infra/config-server/config-repo/learning-service.yaml     (sửa chú thích của default-template)
  infra/config-server/config-repo/api-gateway.yaml          (bỏ bốn path ai-* khỏi route; giữ /attempts/*/submit)
  docs/ai-policy.md                                         (viết lại đoạn bootstrap và kích hoạt thành một luật)
  docs/contracts/assessment-grading-v1.md                   (bỏ mục "AI rubric evaluation and activation" và "Internal activation lookup")
  docs/contracts/lesson-writing-v1.md                       (đoạn nói về promptVersion và activation)
  docs/system-architecture.md                               (bảng "Đồng bộ (HTTP)": learning → assessment bớt lần đọc activation)
  services/assessment-service/README.md, AGENTS.md §3.6 và §3.8   (bỏ nhắc tới ai-eval và "activation")
```

Không đụng: Content (trang rubric, endpoint đọc rubric theo phiên bản vẫn do Content sở hữu), bộ chấm Speaking, mã lỗi đã lưu trong bài chấm cũ.

## Implementation steps

Ba PR, merge theo đúng thứ tự này.

1. **Frontend.** Xóa route, hai trang, client API và mục menu của màn hình đánh giá AI. Sau PR này không còn nơi nào gọi 8 endpoint admin.
2. **Learning bỏ đọc ghim.**
   - Trước khi sửa: xác nhận bộ test hiện có đã khóa nhánh "chưa ghim" (rubric `ACTIVE`, template mặc định, `promptVersion` đúng định dạng). Thiếu thì bổ sung trước.
   - `EssayGrader`: bỏ `EssayPromptActivationProvider` khỏi các constructor; `grade` luôn lấy `content.getActiveRubric(task)` và `settings.defaultTemplate()`; xóa nhánh so `expectedVersion`, `resolveRubric` theo phiên bản, `templateVersionOf`.
   - Xóa port, client REST và test của nó; metric `learning.writing.activation_mismatch` mất theo (không dashboard hay cảnh báo nào trong repo dùng nó).
   - Sửa các test đang dựng `EssayGrader` với activation giả; test của nhánh "có ghim" bị xóa.
   - `PROMPT_VERSION_UNAVAILABLE`: bộ chấm không phát ra nữa. Giữ mã này ở những nơi đọc trạng thái đã lưu (ví dụ danh sách mã lỗi tạm thời trong `EssaySubmissionFlow`) nếu bài cũ còn mang nó.
3. **Assessment bỏ đọc ghim và gỡ chức năng đánh giá AI.** Tách được thành hai PR nếu muốn review nhỏ hơn.
   - `GradeGateEssayJobUseCase`, `EssayGradingPort.Prompt`, `OpenAiCompatibleEssayGrader`: bỏ `expectedPromptVersion` và nhánh có ghim.
   - Xóa `InternalPromptActivationController`, `PromptActivationProvider`, `JdbcPromptActivationProvider` (Learning đã không gọi từ bước 2).
   - Xóa hai controller, hai service, DTO, `EvaluationRunSettings`, `ConfiguredEvaluationRunSettings` và test của chúng; sửa hai test `ReviewReads*`. `ActiveRubricProvider`, `ContentRubricClient`, `EssayGradingPort` còn được bộ chấm dự phòng dùng nên giữ.
   - Cấu hình: bỏ `assessment.ai-eval.*`; bỏ bốn path khỏi route Gateway, kiểm tra tier rate limit của route còn đúng cho `/attempts/*/submit`.
   - `archunit_store` của assessment: xóa dòng nào thuộc các lớp vừa xóa.
4. **Tài liệu** đi cùng PR đổi hành vi tương ứng (bước 2 và 3), theo danh sách ở mục Files.

**Trước khi deploy lên môi trường đã có dữ liệu:** chạy `SELECT task, prompt_version FROM ai_prompt_activations` trên database của assessment. Có dòng nghĩa là môi trường đó đang bị ghim: sau deploy AI chuyển sang chấm theo rubric "Đang dùng". Mở trang Rubric xác nhận bản "Đang dùng" đúng là bản muốn dùng rồi mới deploy.

## Tests

- Learning: chấm essay dùng rubric `ACTIVE` và template mặc định; `promptVersion` đúng định dạng; không có lời gọi HTTP nào sang Assessment trong lúc chấm. Content trả phiên bản rubric mới thì lần chấm kế tiếp dùng phiên bản đó.
- Assessment: bộ chấm dự phòng dùng rubric `ACTIVE` kể cả khi `ai_prompt_activations` có dòng (test tự chèn dòng bằng SQL để chứng minh ghim bị bỏ qua).
- 8 endpoint admin và `GET /internal/assessments/ai-prompt-activations` trả 404; `/api/assessments/attempts/*/submit` vẫn chạy với timeout cũ.
- `ArchitectureTest` của learning và assessment xanh; `ServiceDependencyGraphTest` xanh; toàn bộ test hai service xanh.
- Xóa tài khoản có bài mẫu vẫn chạy (`JdbcDeletedUserStore`).
- Web: typecheck, lint, vitest xanh; mở `/content-author/ai-evaluation` rơi vào trang không tìm thấy.

## Risks và rollback

- **Rubric mới có hiệu lực ngay, không qua đo lường.** Đã chấp nhận ở quyết định 2. Content vẫn kiểm tra cấu trúc rubric trước khi cho chuyển sang "Đang dùng" (`JdbcRubricRepository.validateForActivation`); đó không phải kiểm tra chất lượng chấm.
- **Môi trường đang bị ghim đổi phiên bản chấm lúc deploy.** Xử lý bằng bước kiểm tra trước khi deploy ở trên. Production chưa deploy lần nào nên không bị.
- **Hai bộ chấm dùng template khác nhau khi không ghim** (Learning theo cấu hình, mặc định `v3`; bộ chấm dự phòng của Assessment dùng template đầu tiên). Đây là hành vi sẵn có của trạng thái "chưa ghim", phase này không đổi. Nếu muốn hai bên giống nhau thì là việc riêng.
- Đây là thay đổi contract HTTP (gỡ endpoint) và hành vi chấm. Người gọi 8 endpoint admin chỉ là màn hình web đã ẩn; người gọi endpoint nội bộ chỉ là Learning. Vì vậy thứ tự merge là frontend, Learning, rồi Assessment.
- Rollback: revert từng PR theo thứ tự ngược lại. Bảng và dữ liệu không bị đụng tới, nên dòng ghim cũ (nếu có) có hiệu lực trở lại sau khi revert.
