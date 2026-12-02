# Phase 03: Gỡ chức năng đánh giá AI khỏi assessment

Finding: F3, F2 (phần assessment). Effort: S–M. **Cần duyệt trước**: cách đổi phiên bản prompt sau khi gỡ (câu hỏi bên dưới).

## Quyết định (02/12/2026)

Chức năng "Đánh giá AI chấm Writing" của tác giả nội dung đã bị bỏ. Vì vậy phase này **gỡ code** thay vì tách port và dựng job bền như bản plan đầu. Hai finding biến mất cùng với code:

- F3: `AiEvaluationService.start()` gọi HTTP trong transaction, chạy nền bằng `CompletableFuture` sau commit, run kẹt `RUNNING` khi instance chết.
- F2 (phần assessment): `AiEvaluationService` và `AiEvaluationReadService` giữ `JdbcTemplate` và SQL ở tầng application.

Câu hỏi "run thất bại có hoàn hạn mức ngày không" không còn cần trả lời.

## Context

Hiện trạng trên `main` @ `e8996fd1`:

- Web: mục menu đã ẩn (`offMenu: true` ở `frontend/src/features/admin/adminMenu.ts`), nhưng route `/content-author/ai-evaluation` và hai trang trong `features/admin/ai-evaluation/` vẫn còn.
- Backend còn nguyên: 8 endpoint dưới `/api/assessments/admin` (`ai-gold-essays`, `ai-gold-essays/import-comparisons`, `ai-evaluations`, `ai-evaluations/{id}`, `ai-prompt-activations`), hai service, cấu hình `assessment.ai-eval.*`, route riêng ở Gateway.

**Phần phải giữ.** Phiên bản prompt đang kích hoạt vẫn được hai bộ chấm đọc mỗi lần chấm:

- Learning: `RestEssayPromptActivationClient` gọi `GET /internal/assessments/ai-prompt-activations`, `EssayGrader` dùng kết quả để chọn phiên bản prompt và so model, reasoning effort.
- Assessment: `GradeGateEssayJobUseCase` (bộ chấm dự phòng) gọi `PromptActivationProvider.activatedVersion`.
- `JdbcPromptActivationProvider.activation` nối `ai_prompt_activations` với `ai_eval_runs` để lấy model và reasoning effort, nên cả hai bảng phải còn.
- `JdbcDeletedUserStore` xóa bài mẫu của tài khoản bị xóa (`ai_eval_items`, `ai_gold_essays`): giữ chừng nào bảng còn.

**Hệ quả cần biết.** `POST /api/assessments/admin/ai-prompt-activations` là đường ghi duy nhất của `ai_prompt_activations`, và nó đòi một run đã đạt ngưỡng. Gỡ chức năng thì không còn cách nào đổi phiên bản prompt qua API: phiên bản đang kích hoạt đứng yên ở giá trị hiện có. `docs/ai-policy.md` (mục kích hoạt) đang ghi "đổi phiên bản chỉ sau khi có lần đánh giá AI đạt ngưỡng": câu này phải viết lại.

## Câu hỏi cần duyệt

Sau khi gỡ, đổi phiên bản prompt đang kích hoạt bằng cách nào?

- **Mặc định của plan:** bằng migration Flyway trong chính PR đưa prompt mới vào, được review như code. Không có màn hình, không có API.
- Phương án khác: giữ lại riêng endpoint kích hoạt và bỏ điều kiện "run đã đạt". Không khuyến nghị: ai có quyền tác giả cũng đổi được prompt chấm mà không qua kiểm tra nào.

## Requirements

1. Không còn endpoint, service, cấu hình và màn hình của chức năng đánh giá AI.
2. Đường đọc phiên bản prompt đang kích hoạt giữ nguyên hành vi: Learning và bộ chấm dự phòng của Assessment chấm ra cùng kết quả như trước khi gỡ.
3. Không migration phá dữ liệu: các bảng `ai_gold_essays`, `ai_eval_runs`, `ai_eval_items`, `ai_eval_daily_usage`, `ai_prompt_activations` giữ nguyên. Xóa bảng là quyết định riêng, cần duyệt rõ (`AGENTS.md` §5).
4. Contract và tài liệu khớp với code trong cùng PR.

## Files

```text
Xóa (assessment-service)
  api/controller/AiEvaluationController.java
  api/controller/AiEvaluationReadController.java
  api/dto/request/CreateAiEvaluationRequest.java
  application/service/AiEvaluationService.java
  application/service/AiEvaluationReadService.java
  application/port/EvaluationRunSettings.java
  infrastructure/client/ConfiguredEvaluationRunSettings.java
  test: AiEvaluationControllerTest, AiEvaluationControllerWebMvcTest,
        AiEvaluationEssayFailureTest, AiEvaluationServiceTest

Sửa (assessment-service)
  test: ReviewReadsAuthorizationTest, ReviewReadsIntegrationTest   (bỏ phần của ba danh sách đánh giá AI)
  src/main/resources/application.yml                               (bỏ assessment.ai-eval.*)

Giữ nguyên (assessment-service)
  application/port/PromptActivationProvider.java
  infrastructure/persistence/adapter/JdbcPromptActivationProvider.java
  api/controller/InternalPromptActivationController.java
  infrastructure/persistence/adapter/JdbcDeletedUserStore.java
  mọi migration đã có

Sửa (ngoài service)
  infra/config-server/config-repo/assessment-service.yaml   (bỏ assessment.ai-eval.*)
  infra/config-server/config-repo/api-gateway.yaml          (bỏ bốn path ai-* khỏi route; giữ /attempts/*/submit)
  docs/contracts/assessment-grading-v1.md                   (bỏ mục AI evaluation routes)
  docs/ai-policy.md                                         (viết lại mục kích hoạt theo câu trả lời ở trên)
  services/assessment-service/README.md, AGENTS.md §3.6     (bỏ nhắc tới ai-eval)

Frontend (repo riêng, PR riêng, merge trước PR backend)
  src/features/admin/ai-evaluation/                         (xóa)
  src/features/admin/AdminRoutes.tsx, adminMenu.ts, adminMenu.test.ts
```

## Implementation steps

1. **Khóa đường đọc.** Thêm test trước khi xóa: với một dòng `ai_prompt_activations` trỏ tới một run có sẵn, `GET /internal/assessments/ai-prompt-activations` trả đúng phiên bản, model, reasoning effort; `GradeGateEssayJobUseCase` chấm bằng đúng phiên bản đó. Test này phải tự chèn dữ liệu bằng SQL, không đi qua `AiEvaluationService`.
2. **Frontend.** Xóa route, hai trang, client API và mục menu. Merge trước để không còn nơi nào gọi các endpoint sắp gỡ.
3. **Backend.** Xóa hai controller, hai service, DTO và test của chúng; sửa hai test `ReviewReads*`. `EvaluationRunSettings` và `ConfiguredEvaluationRunSettings` chỉ phục vụ chức năng này nên xóa theo; `ActiveRubricProvider`, `ContentRubricClient`, `EssayGradingPort` còn được bộ chấm dự phòng dùng nên giữ.
4. **Cấu hình.** Bỏ `assessment.ai-eval.*` ở config-repo và `application.yml`; bỏ bốn path khỏi route Gateway, kiểm tra tier rate limit của route còn đúng cho `/attempts/*/submit`.
5. **Tài liệu.** Sửa contract, `docs/ai-policy.md`, README của assessment, `AGENTS.md` §3.6.
6. **ArchUnit.** Nếu `archunit_store` của assessment có dòng nào của hai service vừa xóa thì xóa dòng đó trong cùng PR.

## Tests

- Test của bước 1 xanh trước và sau khi xóa.
- Tám endpoint đã gỡ trả 404 qua Gateway; `/api/assessments/attempts/*/submit` vẫn chạy với timeout cũ.
- `ArchitectureTest` và toàn bộ test của assessment xanh; test của Learning cho `RestEssayPromptActivationClient` và `EssayGrader` xanh.
- Xóa tài khoản có bài mẫu vẫn chạy (`JdbcDeletedUserStore`).
- Web: typecheck, lint, vitest xanh; mở `/content-author/ai-evaluation` rơi vào trang không tìm thấy.

## Risks và rollback

- **Không còn cách đổi phiên bản prompt qua API.** Chấp nhận theo quyết định bỏ chức năng; đường thay thế ghi ở câu hỏi cần duyệt.
- Run đang `RUNNING` lúc deploy sẽ nằm lại trong DB ở trạng thái đó. Không ai đọc nữa; không cần dọn.
- Đây là thay đổi contract HTTP (gỡ endpoint). Người gọi duy nhất là màn hình web đã ẩn, nên gỡ web trước.
- Rollback: revert PR backend đưa chức năng trở lại nguyên vẹn, vì dữ liệu và bảng không bị đụng tới.
