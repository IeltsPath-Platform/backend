# Phase 10: Gỡ "Việc cần làm" của content author và các số liệu đi kèm

Không thuộc finding nào của bản review: đây là dọn chức năng đã ẩn, đưa vào plan này theo yêu cầu (02/12/2026). Effort: M. Đã quyết, không còn câu hỏi chờ duyệt.

## Quyết định (02/12/2026)

Menu của content author đang ẩn hai mục. Cả hai được gỡ khỏi web và backend:

| Mục đang ẩn | Gỡ ở đâu |
| --- | --- |
| Đánh giá AI chấm Writing (`/content-author/ai-evaluation`) | [Phase 3](./phase-03-go-danh-gia-ai-va-ghim-phien-ban-prompt.md) |
| Việc cần làm (`/content-author/work-items`) | Phase này |

Cùng với "Việc cần làm", gỡ luôn mọi thứ chỉ tồn tại để phục vụ bốn loại cảnh báo của nó:

| Phần | Hiện ở đâu | Sau phase này |
| --- | --- | --- |
| Hàng việc của content author (KP thiếu bài luyện, câu quá dễ, câu quá khó, quan hệ tiên quyết đáng ngờ) | Màn hình đã ẩn; ô số và danh sách ở trang "Tổng quan nội dung" | Gỡ |
| Thống kê câu hỏi "Khó nhất / Dễ nhất" | Trang "Tổng quan nội dung" | Gỡ |
| Số liệu chất lượng cây (cạnh tiên quyết, KP) | Chỉ có API, không màn hình nào dùng | Gỡ |
| Ghi nhận "KP thiếu bài luyện" (`content_gap_signals`) | Ghi ngầm khi bài ôn hết bộ luyện | Thôi ghi |

Giữ nguyên: "Việc cần làm" của **giám khảo** (`/examiner/work-items`: học viên cần phụ đạo, cờ bất thường, báo cáo kết quả AI); các khối còn lại của trang "Tổng quan nội dung" (số KP, độ phủ câu hỏi, sức khỏe cây tri thức lấy từ Content); luật chẩn đoán và bài ôn.

## Context

Hiện trạng trên `main` @ `e8996fd1`.

**Web** (`frontend/src/features/admin/`)

- `adminMenu.ts`: mục `/content-author/work-items` có `offMenu: true`. `AdminRoutes.tsx`: route `work-items` của content author dựng `<WorkQueuePage />`, mặc định `queue = 'CONTENT_AUTHOR'`.
- `overview/pages/OverviewPage.tsx`:
  - ô số "Việc của R&D đang mở" và danh sách việc có link "Xem tất cả" (`fetchAuthorWorkItems`);
  - khối "Khó nhất / Dễ nhất" (`QuestionStatRows`), lấy `fetchQuestionStats` từ Learning và `fetchQuestionLabels` từ Content để hiện tên câu.
- `work-queue/`: `types.ts`, `lib/workQueueLabels.ts`, `pages/WorkQueuePage.tsx`, `api/workQueueApi.ts` có nhánh riêng cho bốn loại việc của content author. Cùng thư mục này phục vụ hàng việc của giám khảo.

**Learning** (`services/learning-service`)

- `domain/vo/StaffRecords.java`: `Queue { EXAMINER, CONTENT_AUTHOR }`; `WorkKind` có `CONTENT_GAP`, `QUESTION_TOO_EASY`, `QUESTION_TOO_HARD`, `EDGE_SUSPECT`; các record `QuestionStat`, `EdgeStat`, `KnowledgePointStat`.
- `application/service/WorkItemSync.java`: mỗi lần đồng bộ tạo việc cho cả hai hàng. Phần của content author đọc `contentGapKnowledgePoints`, `questionStats`, `edgeStats`, gọi Content lấy nhãn độ khó và dùng `QuestionDifficultyRules`, `TreeQualitySettings` (`learning.tree-quality.*`, chỉ có giá trị mặc định trong code).
- `application/service/WorkItemSubjectResolver.java`: tra tên KP, câu hỏi, cạnh qua `content.workItemSubjects` (`POST /internal/learning-content/work-item-subjects`). Nhánh `AI_RESULT_REPORT` không gọi Content.
- `application/usecase/StaffInsightUseCase.java`: chỉ có `questionStats`, `treeQuality`, `thresholds`; phục vụ `GET /api/learning/admin/question-stats` và `/admin/tree-quality` ở `StaffAdminController`.
- `api/controller/StaffAdminController.java`: `GET` và `PATCH /api/learning/admin/work-items` cho phép `EXAMINER` và `CONTENT_AUTHOR`.
- `application/service/DiagnosticFlow.java` gọi `diagnostics.recordContentGap` ở ba chỗ; `JdbcDiagnosticRepository.recordContentGap` ghi `content_gap_signals`.

**Content** (`services/content-service`)

- `InternalWorkItemSubjectController` (`POST /internal/learning-content/work-item-subjects`), `GetWorkItemSubjectsUseCase`, `WorkItemSubjectsResult`, `LearningContentReader.workItemSubjects`: người gọi duy nhất là `WorkItemSubjectResolver` của Learning.
- `AdminOverviewController.questionLabels` (`GET /api/content/admin/overview/question-labels`), `GetContentOverviewUseCase.questionLabels`, `ContentOverviewReader.questionLabels`: người gọi duy nhất là khối "Khó nhất / Dễ nhất" trên web.

**Không đụng**

- `LearningContentClient.questionDifficulties`: `GamificationRecorder` còn dùng.
- `question_attempt_events` và dữ liệu chẩn đoán: báo cáo học viên và luật bài ôn còn dùng.
- Bảng `work_items`, `content_gap_signals`, ràng buộc `CHECK` và các dòng cũ: không migration phá dữ liệu.

## Requirements

1. Web không còn route, mục menu, ô số, danh sách việc của content author và khối "Khó nhất / Dễ nhất". Hàng việc của giám khảo và các khối khác của trang Tổng quan chạy như cũ.
2. Learning không tạo thêm việc cho hàng `CONTENT_AUTHOR`; hai endpoint `work-items` chỉ còn cho `EXAMINER`, role `CONTENT_AUTHOR` gọi vào nhận 403.
3. Không còn `GET /api/learning/admin/question-stats`, `/admin/tree-quality`, `POST /internal/learning-content/work-item-subjects`, `GET /api/content/admin/overview/question-labels`.
4. Chẩn đoán và bài ôn giữ nguyên mọi kết quả (bài ôn `SKIPPED`, probe `NO_SET`, phiên `NO_PREREQUISITES`); chỉ bỏ lệnh ghi `content_gap_signals`.
5. Đồng bộ và danh sách hàng việc không còn gọi Content.
6. Không migration phá dữ liệu. Dòng cũ của hàng `CONTENT_AUTHOR` nằm lại và không bao giờ được nạp: mọi truy vấn đọc `work_items` lọc theo hàng `EXAMINER`.
7. Contract và tài liệu khớp với code trong cùng PR.

## Files

```text
Frontend (repo riêng)
  sửa   src/features/admin/AdminRoutes.tsx                    (bỏ route work-items của content author)
        src/features/admin/adminMenu.ts, adminMenu*.test.ts   (bỏ mục menu)
        src/features/admin/overview/pages/OverviewPage.tsx    (bỏ ô "Việc của R&D đang mở", danh sách việc, khối "Khó nhất / Dễ nhất")
        src/features/admin/overview/api/overviewApi.ts, overview/types.ts
                                                              (bỏ fetchAuthorWorkItems, fetchQuestionStats, fetchQuestionLabels và schema của chúng)
        src/features/admin/overview/lib/, overview.css        (bỏ hàm và kiểu dáng chỉ khối đó dùng)
        src/features/admin/work-queue/types.ts                (bỏ CONTENT_WORK_KINDS, hàng CONTENT_AUTHOR, ba dạng subject KNOWLEDGE_POINT/QUESTION/EDGE)
        src/features/admin/work-queue/lib/workQueueLabels.ts  (bỏ nhãn và mô tả của bốn loại)
        src/features/admin/work-queue/pages/WorkQueuePage.tsx (bỏ mặc định CONTENT_AUTHOR và nhánh hiển thị riêng)
        src/features/admin/work-queue/api/workQueueApi.ts     (bỏ mặc định queue CONTENT_AUTHOR)
        test: WorkQueuePage.test.tsx, OverviewPage.test.tsx, AdminRoutes.test.tsx

learning-service
  xóa   application/usecase/StaffInsightUseCase.java
        application/result/StaffInsightResults.java           (nếu chỉ còn QuestionStats và TreeQuality)
        application/service/TreeQualitySettings.java
        domain/service/QuestionDifficultyRules.java
        test: QuestionDifficultyRulesTest
  sửa   domain/vo/StaffRecords.java                           (bỏ Queue.CONTENT_AUTHOR, bốn WorkKind, QuestionStat, EdgeStat, KnowledgePointStat)
        application/service/WorkItemSync.java                 (chỉ còn phụ đạo và cờ của giám khảo; không còn gọi Content)
        application/service/WorkItemSubjectResolver.java      (chỉ còn nhánh AI_RESULT_REPORT)
        api/controller/StaffAdminController.java              (work-items chỉ cho EXAMINER; bỏ question-stats, tree-quality)
        domain/repository/StaffInsightRepository.java,
        infrastructure/persistence/JdbcStaffInsightRepository.java
                                                              (bỏ contentGapKnowledgePoints, truy vấn occurrences, questionStats, edgeStats, knowledgePointStats;
                                                               đọc work_items luôn lọc theo hàng)
        application/port/LearningContentClient.java,
        infrastructure/client/RestLearningContentClient.java  (bỏ workItemSubjects; giữ questionDifficulties)
        application/service/DiagnosticFlow.java               (bỏ ba lời gọi recordContentGap)
        domain/repository/DiagnosticRepository.java,
        infrastructure/persistence/JdbcDiagnosticRepository.java   (bỏ recordContentGap)
        test: StaffAdminControllerTest, WorkItemSubjectResolverTest, StaffWorkUseCasePaginationTest,
              StaffAreaIntegrationTest, WorkItemSyncJobTest, DiagnosticIntegrationTest
  giữ   mọi migration đã có; bảng work_items, content_gap_signals

content-service
  xóa   api/controller/InternalWorkItemSubjectController.java
        application/usecase/GetWorkItemSubjectsUseCase.java
        application/result/WorkItemSubjectsResult.java
        test: JdbcWorkItemSubjectsTest
  sửa   application/port/LearningContentReader.java,
        infrastructure/persistence/adapter/JdbcLearningContentReader.java   (bỏ workItemSubjects)
        api/controller/AdminOverviewController.java,
        application/usecase/GetContentOverviewUseCase.java,
        application/port/ContentOverviewReader.java,
        infrastructure/persistence/adapter/JdbcContentOverviewReader.java,
        application/result/ContentOverviewResult.java                       (bỏ questionLabels và QuestionLabel)
        test: AdminOverviewControllerTest, JdbcContentOverviewReaderTest

Tài liệu
  docs/contracts/learning-staff-area-v1.md        (bỏ hàng CONTENT_AUTHOR, bốn loại việc, question-stats, tree-quality, learning.tree-quality.*)
  docs/contracts/learning-content-internal-v1.md  (bỏ mục `POST /work-item-subjects`)
  docs/contracts/diagnostics-v1.md                (bỏ mục "Content gap signals" và các câu nhắc tới nó)
  docs/system-architecture.md                     (câu "probe thiếu set ghi content_gap_signals")
  docs/demo/knowledge-tree-demo.md                (bỏ nhắc tree-quality)
  services/learning-service/README.md             (dòng "R&D work queue", question-stats, tree-quality)
  AGENTS.md §3.6 và §3.8                          (bỏ learning.tree-quality.*, "ghi content gap", "thống kê câu và chất lượng cây";
                                                   "hàng việc theo vai trò" chỉ còn giám khảo)
```

## Implementation steps

Ba PR, merge theo đúng thứ tự này: web thôi gọi trước, rồi Learning, rồi Content.

1. **Frontend.** Ở trang Tổng quan bỏ ô số, danh sách việc và khối "Khó nhất / Dễ nhất"; bỏ route và mục menu; dọn `work-queue/` cho chỉ còn hàng của giám khảo. PR này đụng `AdminRoutes.tsx` và `adminMenu.ts` giống PR web của phase 3: làm chung một PR hoặc nối tiếp nhau, không song song.
2. **Learning.**
   - Trước khi sửa: thêm test chèn bằng SQL một dòng `work_items` của hàng `CONTENT_AUTHOR` rồi gọi danh sách của giám khảo, để khóa yêu cầu "dòng cũ không được nạp". Test này phải đỏ nếu một truy vấn quên lọc theo hàng.
   - `StaffAdminController`: hai endpoint `work-items` thành `hasRole('EXAMINER')`, `queues()` chỉ còn `EXAMINER`; xóa `question-stats` và `tree-quality` cùng `StaffInsightUseCase`.
   - `WorkItemSync`: bỏ ba vòng lặp của content author và phần nạp dữ liệu tương ứng; `Loaded` chỉ còn `remediations` và `flags`.
   - `WorkItemSubjectResolver`: chỉ còn nhánh `AI_RESULT_REPORT`; xóa `workItemSubjects` khỏi port và client.
   - `StaffRecords`: bỏ `Queue.CONTENT_AUTHOR`, bốn `WorkKind` và ba record số liệu. Tham số `queue=CONTENT_AUTHOR` hoặc `kind=CONTENT_GAP` gửi lên nhận 400 như mọi giá trị lạ khác.
   - Chẩn đoán: bỏ ba lời gọi `recordContentGap` trong `DiagnosticFlow` và hàm tương ứng ở repository. Không đổi nhánh nào khác của `DiagnosticFlow`.
   - Xóa `TreeQualitySettings`, `QuestionDifficultyRules` và test của nó.
3. **Content.** Xóa endpoint `work-item-subjects` và `question-labels` cùng use case, port, truy vấn và test của chúng. Làm sau khi PR Learning và PR web đã merge.
4. **Tài liệu** đi cùng PR đổi hành vi tương ứng.

## Tests

- Web: typecheck, lint, vitest xanh; mở `/content-author/work-items` rơi vào trang không tìm thấy; trang Tổng quan của content author tải được và không gọi `work-items`, `question-stats`, `question-labels`; hàng việc của giám khảo (kể cả báo cáo kết quả AI) hiển thị như cũ.
- Learning: `CONTENT_AUTHOR` gọi `GET` và `PATCH /api/learning/admin/work-items` nhận 403; `EXAMINER` nhận đúng danh sách cũ; dòng cũ của hàng `CONTENT_AUTHOR` không xuất hiện và không gây lỗi.
- Một lượt đồng bộ không tạo dòng nào ngoài hàng `EXAMINER` và không gọi Content; mở danh sách hàng việc cũng không gọi Content.
- `DiagnosticIntegrationTest`: các kết quả chẩn đoán và bài ôn giữ nguyên; sau khi bài ôn hết bộ luyện, `content_gap_signals` không có dòng mới.
- Bốn endpoint ở Requirement 3 trả 404.
- `ArchitectureTest` và toàn bộ test của learning và content xanh; `ServiceDependencyGraphTest` xanh.

## Risks và rollback

- **Content author không còn tín hiệu nào từ dữ liệu học viên** về câu hỏi và cây tri thức: không cảnh báo, không thống kê khó/dễ, không ghi nhận KP thiếu bài luyện. Đã chấp nhận ở quyết định trên. Dữ liệu gốc để dựng lại thống kê câu hỏi (`question_attempt_events`) và chất lượng cây (dữ liệu chẩn đoán) vẫn còn; riêng "KP thiếu bài luyện" sẽ có khoảng trống từ lúc deploy, vì hệ thống thôi ghi.
- **Bỏ giá trị enum trong khi DB còn dòng cũ.** Một truy vấn đọc `work_items` không lọc theo hàng sẽ lỗi khi gặp `CONTENT_AUTHOR`. Test ở bước 2 khóa điều này.
- **Sửa `DiagnosticFlow`** là đụng luồng học của học viên. Giữ thay đổi đúng ba dòng gọi; `DiagnosticIntegrationTest` phải xanh mà không sửa kỳ vọng nào ngoài phần `content_gap_signals`.
- Thay đổi contract HTTP: bốn endpoint bị gỡ, `CONTENT_AUTHOR` mất quyền ở hai endpoint `work-items`. Người gọi chỉ là web và Learning, nên gỡ theo thứ tự web, Learning, Content.
- Rollback: revert theo thứ tự ngược lại. Bảng và dữ liệu không bị đụng tới; lượt đồng bộ kế tiếp tạo lại việc còn thiếu.
