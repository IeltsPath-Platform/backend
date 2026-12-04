# Phase 11: Gỡ bộ chấm essay dự phòng của Assessment

Không thuộc finding nào của bản review: quyết định ngày 02/12/2026, khi rà các kết quả AI chưa báo cáo được. Effort: M. Đã quyết, không còn câu hỏi chờ duyệt. Làm sau phase 3 (phase 3 sửa cùng các lớp chấm của Assessment).

## Quyết định (02/12/2026)

Essay trong bài thi (thi đầu vào, thi chủ đề, thi cuối khóa, đề luyện chính thức) chỉ còn **một** bộ chấm AI: bộ chấm Writing của Learning. Bộ chấm dự phòng của Assessment (`GradeGateEssayJobUseCase` cùng client AI, hạn mức và prompt riêng) bị gỡ.

Lý do:

- Hai bộ chấm cùng chấm một việc với hai mẫu prompt khác nhau.
- Điểm do bộ chấm dự phòng chấm không báo cáo được qua loại `ASSESSMENT_ESSAY` (không có bản chấm trong Learning); muốn báo cáo được phải thêm lời gọi vòng giữa hai service.
- Việc ghi so sánh AI với giám khảo mà nó phục vụ thuộc màn hình đánh giá AI đã gỡ ở phase 3.

Giữ nguyên luật hiện có khi AI không chấm được essay bài thi (`AGENTS.md` §3.6): thi chủ đề, thi cuối khóa, đề luyện chính thức chuyển giám khảo; thi đầu vào ra kết quả một phần không có điểm Writing.

Hai việc làm trước khi gỡ, để không có khoảng trống:

1. **Learning chịu được lỗi tạm thời** (thay phần bộ chấm dự phòng đang làm khi Learning lỗi hoặc im lặng).
2. **Learning có hạn mức ngày cho essay bài thi**: 20 bài mỗi học viên mỗi ngày, Premium 40 (bằng hạn mức hiện tại của bộ chấm dự phòng), đếm riêng với Writing luyện tập.

## Context

Hiện trạng trên `main` @ `e8996fd1`.

**Luồng hiện tại** (`docs/contracts/essay-grading-v1.md`):

1. Khi nộp bài, Assessment xếp mỗi essay một job AI (`grading_jobs`). Nếu `assessment.essay-grading.enabled` (config-repo: `true`), `EssayGradingDelegation` đánh dấu job `PROCESSING` và gửi `EssayGradingRequested.v1` sang Learning. Essay thiếu đề, thiếu Task hoặc Task 1 thiếu dữ liệu biểu đồ được giữ lại cho bộ chấm dự phòng.
2. Learning (`EssayGradingJob`) chấm: thử lại tối đa `learning.essay-grading.max-attempts` (2) lần cách `retry-delay-seconds` (30) giây, bỏ sau `give-up-after-seconds` (540); essay chấm hỏng trả `FAILED`.
3. Assessment nhận kết quả: essay `FAILED` quay về `QUEUED` cho bộ chấm dự phòng; job Learning không trả lời sau `stuck-after` (10 phút) cũng được bộ chấm dự phòng nhận (`requeueStuck`).
4. Bộ chấm dự phòng (`GradeGateEssayJobUseCase`, chạy bởi `GateEssayGradingScheduler`): kiểm hạn mức (`assessment.llm-grading.daily-limit` 20, `premium-daily-limit` 40, `AssessmentLlmQuota`, Premium qua `PremiumLookup`), chấm bằng `OpenAiCompatibleEssayGrader`; không chấm được thì `handOver`: chuyển giám khảo, hoặc kết quả một phần với thi đầu vào.

**Essay thiếu dữ liệu đề không cần xử lý riêng.** Content không cho xuất bản câu essay như vậy (`PublishQuestionVersionUseCase.validateEssay`: Task phải là `TASK_1`/`TASK_2`, Task 1 phải có dữ liệu biểu đồ 1–2000 ký tự). Bộ chấm dự phòng cũng từ chối chính các essay này (`INVALID_PROMPT`) rồi chuyển giám khảo. Sau phase này, essay như vậy (chỉ có thể đến từ dữ liệu cũ) chuyển thẳng theo luật ở trên.

**Learning hiện không có hạn mức cho essay bài thi**: `EssayGradingJob` không gọi `LlmUsageQuota`. Cổng này đã dùng cho Writing luyện tập (`EssaySubmissionFlow`, kind riêng, `learning.writing.daily-grading-limit` 20).

## Requirements

1. Essay bài thi chỉ được chấm bởi Learning. Không còn client AI, hạn mức, prompt hay scheduler chấm essay trong Assessment.
2. Learning thử lại lỗi tạm thời: tối đa 4 lần, khoảng cách tăng dần (30 giây, 1 phút, 2 phút, 4 phút). Hết lượt thì trả `FAILED`.
3. Assessment gửi lại yêu cầu khi Learning không trả lời: sau `stuck-after` (10 phút) gửi lại `EssayGradingRequested.v1` cho các essay còn `PROCESSING`, tối đa 2 lần; hết lượt thì áp luật "AI không chấm được".
4. Essay `FAILED` từ Learning, hoặc essay không gửi được sang Learning: áp luật "AI không chấm được" ngay (giám khảo, hoặc kết quả một phần với thi đầu vào). Mã lý do giữ như hiện tại (`LLM_FAILED`, `LLM_QUOTA`) để hàng giám khảo không đổi.
5. Learning có hạn mức ngày cho essay bài thi: `learning.essay-grading.daily-limit` 20, `learning.essay-grading.premium-daily-limit` 40, cùng múi giờ với Writing luyện tập, kind riêng (`ASSESSMENT_ESSAY`). Vượt hạn mức: essay `FAILED` với mã `DAILY_LIMIT_REACHED`, Assessment chuyển lý do `LLM_QUOTA`.
6. Learning biết học viên có Premium không mà không gọi HTTP trong job: dùng thông tin Premium Assessment gửi kèm yêu cầu (trường mới, tùy chọn, trong `EssayGradingRequested.v1`), hoặc tra Access ngoài transaction và khóa như mọi lời gọi khác. Chọn khi làm, ghi vào contract.
7. Báo cáo kết quả AI: mọi essay bài thi do AI chấm báo cáo được qua `ASSESSMENT_ESSAY`; `ai-result-report-v1.md` bỏ mọi ngoại lệ về bộ chấm dự phòng.
8. Không migration phá dữ liệu: bảng `grading_jobs`, `essay_grade_comparisons`, bảng đếm hạn mức của Assessment giữ nguyên; dòng cũ không ai đọc nữa thì để lại.

## Files

```text
learning-service
  sửa   infrastructure/scheduler/EssayGradingJob.java       (thử lại tăng dần, hạn mức kind ASSESSMENT_ESSAY, Premium)
        application/port/EssayGradingJobStore.java + adapter JDBC   (lịch thử lại)
        test: EssayGradingJob*Test, test tích hợp của essay bài thi
  config  learning-service.yaml: learning.essay-grading.{max-attempts: 4, daily-limit: 20, premium-daily-limit: 40}

common-events
  sửa   EssayGradingRequestedV1 (trường Premium tùy chọn, nếu chọn cách đó ở Requirement 6)

assessment-service
  xóa   application/usecase/GradeGateEssayJobUseCase.java
        application/port/EssayGradingPort.java, AssessmentLlmQuota.java, PremiumLookup.java (nếu không còn ai dùng)
        infrastructure/client/OpenAiCompatibleEssayGrader.java, RubricPromptBuilder.java,
                              ContentRubricClient.java, AccessPremiumClient.java (nếu không còn ai dùng)
        infrastructure/persistence/adapter/JdbcAssessmentLlmQuota.java
        infrastructure/scheduler/GateEssayGradingScheduler.java
        infrastructure/config/AssessmentLlmProperties.java
        application/port/ActiveRubricProvider.java
        test của các lớp trên
  sửa   application/service/EssayGradingDelegation.java     (luôn gửi; essay không gửi được thì áp luật ngay; bỏ cờ enabled)
        GateEssayJobStore + JdbcGateEssayJobStore           (requeueStuck → gửi lại có giới hạn, rồi chuyển giám khảo)
        listener nhận EssayGradingCompleted.v1               (FAILED → áp luật thay vì quay về QUEUED)
        test liên quan
  config  assessment-service.yaml: bỏ assessment.llm-grading.*, assessment.essay-grading.enabled;
          thêm số lần gửi lại

Ngoài service
  docker-compose.yml, .env.example, scripts/production/render-env.py, config.example.json, test-production.py
                                                        (bỏ ASSESSMENT_LLM_*, ASSESSMENT_ESSAY_GRADING_ENABLED)
  docs/contracts/essay-grading-v1.md                    (luồng mới, bỏ "Assessment keeps its own essay grader as the fallback")
  docs/contracts/ai-result-report-v1.md                 (bỏ ngoại lệ bộ chấm dự phòng)
  docs/ai-policy.md, docs/system-architecture.md, docs/local-development.md
  services/assessment-service/README.md, AGENTS.md §3.6 và §3.8, CLAUDE.md §3 và §5
```

## Implementation steps

Ba PR, merge theo đúng thứ tự này; không có lúc nào essay bị bỏ rơi.

1. **Learning: thử lại và hạn mức.** Tăng `max-attempts` lên 4 với khoảng cách tăng dần; thêm hạn mức kind `ASSESSMENT_ESSAY` (20/40) gọi `LlmUsageQuota` trước lời gọi AI, trả lại lượt (`release`) khi lời gọi không ra kết quả, như `EssaySubmissionFlow`. Thêm cách biết Premium theo Requirement 6. Lúc này bộ chấm dự phòng vẫn còn, nên PR này không đổi gì nếu hỏng.
2. **Assessment: bỏ đường dự phòng, giữ luật cuối.**
   - `EssayGradingDelegation`: luôn gửi; essay không đọc được hoặc thiếu dữ liệu đề thì áp luật "AI không chấm được" ngay.
   - Kết quả `FAILED` từ Learning: áp luật ngay, lý do `LLM_QUOTA` khi mã là `DAILY_LIMIT_REACHED`, còn lại `LLM_FAILED`.
   - Job im lặng quá `stuck-after`: gửi lại tối đa 2 lần (đếm trên job), rồi áp luật.
   - Xóa `GradeGateEssayJobUseCase`, scheduler, client AI, hạn mức, Premium lookup nếu không còn ai dùng, config `llm-grading.*` và cờ `essay-grading.enabled`.
3. **Cấu hình và tài liệu:** bỏ biến `ASSESSMENT_LLM_*` khỏi compose, `.env.example`, script production và test của nó; cập nhật contract và tài liệu theo danh sách ở trên.

## Tests

- Learning: lỗi tạm thời hai lần rồi thành công → `GRADED`; lỗi 4 lần → `FAILED`; học viên đã chấm 20 essay bài thi trong ngày → essay thứ 21 `FAILED` với `DAILY_LIMIT_REACHED` mà không gọi AI; Premium được 40; Writing luyện tập và essay bài thi không ăn lượt của nhau.
- Assessment: `FAILED` → thi chủ đề có job giám khảo lý do `LLM_FAILED`, thi đầu vào ra kết quả một phần; `DAILY_LIMIT_REACHED` → lý do `LLM_QUOTA`; job im lặng được gửi lại đúng 2 lần rồi chuyển giám khảo; kết quả muộn cho job đã xong không đổi gì.
- Không còn bean hay cấu hình nào của client AI trong Assessment (context khởi động không cần `ASSESSMENT_LLM_*`).
- `test-production.py` xanh sau khi bỏ biến; `docker compose config --quiet` xanh.
- Báo cáo kết quả AI: essay thi chủ đề vừa chấm báo cáo được qua `ASSESSMENT_ESSAY`.

## Risks và rollback

- **Lỗi riêng của Learning kéo dài** làm nhiều essay đến tay giám khảo hơn trước, vì không còn ai chấm thay. Thử lại tăng dần và gửi lại giảm phần này; lỗi của nhà cung cấp AI thì trước đây bộ chấm dự phòng cũng hỏng theo.
- **Hạn mức mới chạy ở Learning**: số lượt đã dùng trong ngày ở Assessment không được chuyển sang. Ngày deploy, học viên có thể được thêm tối đa 20 (40) lượt. Chấp nhận.
- Thay đổi contract event (`EssayGradingRequested.v1` nếu thêm trường Premium; trường tùy chọn nên consumer cũ vẫn đọc được) và hành vi của luồng chấm: ghi vào contract cùng PR.
- Rollback: revert PR 3 rồi PR 2 đưa bộ chấm dự phòng trở lại; cấu hình `ASSESSMENT_LLM_*` phải còn trong `.env` của môi trường đó. PR 1 giữ lại được độc lập.
