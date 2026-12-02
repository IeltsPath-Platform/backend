# Phase 10: Gỡ "Việc cần làm" của content author

Không thuộc finding nào của bản review: đây là dọn chức năng đã ẩn, đưa vào plan này theo yêu cầu (02/12/2026). Effort: S–M. Đã quyết, không còn câu hỏi chờ duyệt.

## Quyết định (02/12/2026)

Menu của content author đang ẩn hai mục. Cả hai được gỡ khỏi web và backend:

| Mục đang ẩn | Gỡ ở đâu |
| --- | --- |
| Đánh giá AI chấm Writing (`/content-author/ai-evaluation`) | [Phase 3](./phase-03-go-danh-gia-ai-va-ghim-phien-ban-prompt.md) |
| Việc cần làm (`/content-author/work-items`) | Phase này |

"Việc cần làm" của **giám khảo** (`/examiner/work-items`: học viên cần phụ đạo, cờ bất thường, báo cáo kết quả AI) không đổi.

Hệ quả đã chấp nhận: content author không còn danh sách việc do hệ thống tự phát hiện, gồm bốn loại:

- KP thiếu bài luyện (`CONTENT_GAP`). Sau khi gỡ không còn màn hình nào hiện loại này; dữ liệu gốc vẫn được ghi (xem Context).
- Câu quá dễ, câu quá khó (`QUESTION_TOO_EASY`, `QUESTION_TOO_HARD`) và quan hệ tiên quyết đáng ngờ (`EDGE_SUSPECT`). Số liệu gốc vẫn xem được qua thống kê câu hỏi và chất lượng cây ở trang "Tổng quan nội dung".

## Context

Hiện trạng trên `main` @ `e8996fd1`.

**Web** (`frontend/src/features/admin/`)

- `adminMenu.ts`: mục `/content-author/work-items` có `offMenu: true`.
- `AdminRoutes.tsx`: route `work-items` của content author dựng `<WorkQueuePage />`, mặc định `queue = 'CONTENT_AUTHOR'`.
- `overview/pages/OverviewPage.tsx`: ô số "Việc của R&D đang mở" và danh sách việc có link "Xem tất cả", lấy dữ liệu bằng `fetchAuthorWorkItems` (`overview/api/overviewApi.ts`). Đây là đường duy nhất còn dẫn vào màn hình.
- `work-queue/`: `types.ts` (`CONTENT_WORK_KINDS`, `WorkQueueName`), `lib/workQueueLabels.ts`, `pages/WorkQueuePage.tsx` có nhánh riêng cho bốn loại việc của content author. Cùng thư mục này phục vụ hàng việc của giám khảo.

**Backend** (`services/learning-service`)

- `domain/vo/StaffRecords.java`: `Queue { EXAMINER, CONTENT_AUTHOR }`; `WorkKind` có bốn loại của content author.
- `application/service/WorkItemSync.java`: mỗi lần đồng bộ (khi mở danh sách và mỗi 3 giờ qua `WorkItemSyncJob`) tạo việc cho cả hai hàng. Phần của content author đọc `contentGapKnowledgePoints`, `questionStats`, `edgeStats` và gọi Content lấy nhãn độ khó (`questionDifficulties`).
- `application/service/WorkItemSubjectResolver.java`: tra tên KP, câu hỏi, cạnh cho bốn loại đó.
- `api/controller/StaffAdminController.java`: `GET` và `PATCH /api/learning/admin/work-items` cho phép `EXAMINER` và `CONTENT_AUTHOR`; `queues()` đổi role thành hàng việc.

**Phần giữ lại**

- `GET /api/learning/admin/question-stats` và `/admin/tree-quality` (trang Tổng quan đang dùng), `StaffInsightUseCase`, `TreeQualitySettings`, `questionStats`, `edgeStats`.
- Bảng `content_gap_signals` và việc ghi vào nó khi bài ôn hết bộ luyện (`JdbcDiagnosticRepository`): đây là luật của chẩn đoán, không thuộc hàng việc. Sau phase này không còn ai đọc bảng; giữ để dùng lại khi cần.
- Bảng `work_items`, ràng buộc `CHECK` của nó và các dòng cũ của hàng `CONTENT_AUTHOR`.

## Requirements

1. Web không còn route, mục menu, ô số và danh sách việc của content author. Hàng việc của giám khảo chạy như cũ.
2. Backend không tạo thêm việc cho hàng `CONTENT_AUTHOR`; hai endpoint `work-items` chỉ còn cho `EXAMINER`, role `CONTENT_AUTHOR` gọi vào nhận 403.
3. Đồng bộ hàng việc không còn gọi Content. Hàm `questionDifficulties` của `LearningContentClient` giữ nguyên: `GamificationRecorder` và `StaffInsightUseCase` còn dùng.
4. Không migration phá dữ liệu. Dòng cũ của hàng `CONTENT_AUTHOR` nằm lại và không bao giờ được nạp: mọi truy vấn đọc `work_items` lọc theo hàng `EXAMINER`.
5. Contract và tài liệu khớp với code trong cùng PR.

## Files

```text
Frontend (repo riêng)
  sửa   src/features/admin/AdminRoutes.tsx                    (bỏ route work-items của content author)
        src/features/admin/adminMenu.ts, adminMenu*.test.ts   (bỏ mục menu)
        src/features/admin/overview/pages/OverviewPage.tsx    (bỏ ô "Việc của R&D đang mở" và danh sách việc)
        src/features/admin/overview/api/overviewApi.ts, overview/types.ts   (bỏ fetchAuthorWorkItems và schema của nó)
        src/features/admin/work-queue/types.ts                (bỏ CONTENT_WORK_KINDS, hàng CONTENT_AUTHOR, ba dạng subject KNOWLEDGE_POINT/QUESTION/EDGE nếu không còn dùng)
        src/features/admin/work-queue/lib/workQueueLabels.ts  (bỏ nhãn và mô tả của bốn loại)
        src/features/admin/work-queue/pages/WorkQueuePage.tsx (bỏ mặc định CONTENT_AUTHOR và nhánh hiển thị riêng)
        src/features/admin/work-queue/api/workQueueApi.ts     (bỏ mặc định queue CONTENT_AUTHOR)
        test: WorkQueuePage.test.tsx, OverviewPage test, AdminRoutes.test.tsx

learning-service
  sửa   domain/vo/StaffRecords.java                           (bỏ Queue.CONTENT_AUTHOR và bốn WorkKind)
        application/service/WorkItemSync.java                 (chỉ còn phụ đạo và cờ của giám khảo)
        application/service/WorkItemSubjectResolver.java      (bỏ ba nhánh KP, câu hỏi, cạnh)
        api/controller/StaffAdminController.java              (work-items chỉ cho EXAMINER; bỏ nhánh ROLE_CONTENT_AUTHOR)
        domain/repository/StaffInsightRepository.java,
        infrastructure/persistence/JdbcStaffInsightRepository.java   (bỏ contentGapKnowledgePoints và truy vấn occurrences; đọc work_items luôn lọc theo hàng)
        test: StaffAdminControllerTest, WorkItemSubjectResolverTest, StaffWorkUseCasePaginationTest,
              StaffAreaIntegrationTest, WorkItemSyncJobTest
  giữ   mọi migration đã có; bảng work_items, content_gap_signals

Tài liệu
  docs/contracts/learning-staff-area-v1.md     (bỏ hàng CONTENT_AUTHOR, bốn loại việc và dạng subject của chúng)
  docs/contracts/diagnostics-v1.md             (mục "Content gap signals": bảng vẫn ghi, không còn hàng việc đọc)
  services/learning-service/README.md          (dòng "R&D work queue")
  AGENTS.md §3.8                               ("hàng việc theo vai trò" chỉ còn giám khảo)
```

## Implementation steps

Hai PR, merge theo đúng thứ tự này.

1. **Frontend.** Bỏ ô số và danh sách việc ở trang Tổng quan trước, rồi route và mục menu, cuối cùng dọn `work-queue/` cho chỉ còn hàng của giám khảo. PR này đụng `AdminRoutes.tsx` và `adminMenu.ts` giống PR web của phase 3: làm chung một PR hoặc nối tiếp nhau, không song song.
2. **Backend.**
   - Trước khi sửa: thêm test chèn bằng SQL một dòng `work_items` của hàng `CONTENT_AUTHOR` rồi gọi danh sách của giám khảo, để khóa yêu cầu "dòng cũ không được nạp". Test này phải đỏ nếu một truy vấn quên lọc theo hàng.
   - `StaffAdminController`: đổi `@PreAuthorize` của hai endpoint `work-items` thành `hasRole('EXAMINER')`; `queues()` chỉ còn `EXAMINER`.
   - `WorkItemSync`: bỏ ba vòng lặp của content author, bỏ `difficulties()` và phần nạp dữ liệu tương ứng trong `loadFromContent`; `Loaded` chỉ còn `remediations` và `flags`.
   - `WorkItemSubjectResolver`: bỏ các nhánh của bốn loại; giữ nhánh `AI_RESULT_REPORT`.
   - `StaffRecords`: bỏ `Queue.CONTENT_AUTHOR` và bốn `WorkKind`. Tham số `queue=CONTENT_AUTHOR` hoặc `kind=CONTENT_GAP` gửi lên sẽ nhận 400 như mọi giá trị lạ khác.
   - Dọn repository: bỏ `contentGapKnowledgePoints` và truy vấn `occurrences` của `content_gap_signals`. Không đụng `questionDifficulties`.
3. **Tài liệu** đi cùng PR backend.

## Tests

- Web: typecheck, lint, vitest xanh; mở `/content-author/work-items` rơi vào trang không tìm thấy; trang Tổng quan của content author tải được và không gọi `work-items`; hàng việc của giám khảo (kể cả báo cáo kết quả AI) hiển thị như cũ.
- Backend: `CONTENT_AUTHOR` gọi `GET` và `PATCH /api/learning/admin/work-items` nhận 403; `EXAMINER` nhận đúng danh sách cũ; dòng cũ của hàng `CONTENT_AUTHOR` không xuất hiện và không gây lỗi.
- Một lượt đồng bộ không tạo dòng nào ngoài hàng `EXAMINER` và không gọi Content.
- `GET /admin/question-stats` và `/admin/tree-quality` trả kết quả như trước.
- `ArchitectureTest` và toàn bộ test của learning xanh.

## Risks và rollback

- **Mất cảnh báo "KP thiếu bài luyện".** Đây là loại duy nhất không còn chỗ xem sau khi gỡ. Dữ liệu vẫn nằm trong `content_gap_signals`, nên dựng lại màn hình sau này không mất lịch sử.
- **Bỏ giá trị enum trong khi DB còn dòng cũ.** Một truy vấn đọc `work_items` không lọc theo hàng sẽ lỗi khi gặp `CONTENT_AUTHOR`. Test ở bước 2 khóa điều này.
- Thay đổi contract HTTP: `CONTENT_AUTHOR` mất quyền ở hai endpoint. Người gọi duy nhất là web, nên gỡ web trước.
- Rollback: revert PR backend rồi PR web; bảng và dữ liệu không bị đụng tới, lượt đồng bộ kế tiếp tạo lại việc còn thiếu.
