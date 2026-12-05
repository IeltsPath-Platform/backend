# Phase 08: Module con cho learning

Finding: F7 (Medium). Effort: L. **Đã duyệt (02/12/2026)**: bản đồ 10 module bên dưới và cách đóng gói layer trước. Làm cuối cùng: chỉ di chuyển package, đụng rất nhiều file, dễ xung đột với nhánh đang mở.

## Context

- `learning/application/usecase/` khoảng 90 file, `application/service/` khoảng 80 file, đóng gói phẳng theo layer; không ranh giới nội bộ nào được kiểm tra.
- `SubmitPracticeAttemptUseCase` có 25 dependency.
- `application/port/LearningContentClient.java`: 538 dòng, khoảng 17 method, 40 record; mọi use case phụ thuộc cả port dù chỉ dùng vài method.

## Requirements

1. Package của learning chia theo module con; mỗi module vẫn giữ đủ các layer `api`/`application`/`domain`/`infrastructure` theo quy ước hiện có của service (đóng gói layer trước, áp dụng nhất quán).
2. Luật ArchUnit kiểm phụ thuộc giữa các module con: không vòng; vi phạm hiện có được đóng băng, vi phạm mới làm đỏ.
3. `LearningContentClient` tách thành các port theo nhóm người dùng; một adapter cài đặt tất cả.
4. Không đổi hành vi, route, bean name mà config tham chiếu, hay tên bảng.

## Bản đồ module (đã duyệt)

| Module | Nội dung chính |
| --- | --- |
| `curriculum` | thứ tự topic, lesson, cổng mở bài (`LessonAccessGate`), tiến độ lesson |
| `practice` | practice attempt, luyện tự do, practice test |
| `review` | bài ôn, set ôn, chẩn đoán dò ngược, giỏ ôn |
| `mastery` | bằng chứng KP, hồ sơ mastery, decay, error trap |
| `writing` | nộp và chấm essay, revision, tín dụng Mentor |
| `speaking` | nộp và chấm Speaking |
| `assessment` | giao đề, áp kết quả thi, placement, điểm khóa |
| `gamification` | XP, tim, streak, nhiệm vụ, league, huy hiệu, grant thưởng |
| `staff` | cờ bất thường, hàng việc của giám khảo, báo cáo kết quả AI (thống kê câu và chất lượng cây đã gỡ ở phase 10) |
| `study` | mục tiêu học, activity, thời gian học, báo cáo tiến độ, snapshot |

## Implementation steps

1. **Phân loại, chưa sửa code.** Bảng trong `reports/`: mỗi use case, service, port, repository thuộc module nào; các lớp dùng chung (khóa learner, idempotency, hạn mức LLM) vào một package `shared` nội bộ. Dùng `graphify` để lấy đồ thị phụ thuộc hiện tại giữa các nhóm và đánh dấu các cạnh ngược. Bảng dùng để chia PR; lớp nào khó xếp thì ghi lý do chọn.
2. **Cách đóng gói: layer trước** (`learning.<layer>.<module>`, đã duyệt). Ít xáo trộn hơn và giữ nguyên các luật ArchUnit hiện có.
3. **Thêm luật ArchUnit slices** với freeze, trước khi di chuyển, để mọi cạnh mới bị bắt:

   ```java
   slices().matching("..learning.application.(*)..").should().beFreeOfCycles()
   ```

4. **Di chuyển từng module một**, mỗi module một PR, chỉ dùng refactor "move" của IDE, không sửa logic trong cùng PR. Thứ tự: module ít phụ thuộc nhất trước (`study`, `gamification`), `practice` và `curriculum` sau cùng.
5. **Tách `LearningContentClient`** thành các interface theo người dùng (ví dụ nội dung lesson, bộ luyện tập, đề thi, catalog, chủ thể của hàng việc); `RestLearningContentClient` implement tất cả. Use case chỉ nhận interface nó cần. Làm sau khi các module đã ổn định.
6. Giảm dependency của `SubmitPracticeAttemptUseCase` chỉ khi việc tách module làm lộ ra nhóm cộng tác viên rõ ràng (ghi bằng chứng, ghi bài ôn, thưởng); không tách cho đủ số.
7. Cập nhật `AGENTS.md` §3.1/§4, `docs/system-architecture.md`, chạy `graphify update . --force`.

## Kết quả

Bước 1–4 và 7 đã làm trong một PR (một lần di chuyển cho cả 11 module, không chia theo module vì các module đan vào nhau quá dày để merge riêng từng cái):

- Package: `learning.<api|application|domain>.<module>.<lớp con>`, 11 module (10 trong bản đồ cộng `shared`). 575 class main, 202 file test chuyển. `infrastructure` và lớp gốc không chuyển (chủ đích: luật ArchUnit theo layer giữ nguyên).
- Luật ArchUnit mới (`applicationModulesAreFreeOfCycles`, `domainModulesAreFreeOfCycles`): mỗi cạnh giữa hai module nằm trên một vòng là một vi phạm đóng băng. Không dùng `slices().beFreeOfCycles()` vì ArchUnit chỉ báo tối đa 100 vòng và tập vòng báo ra đổi giữa các lần chạy, nên store đóng băng lúc xanh lúc đỏ. Hiện có 39 cạnh trong vòng ở `application` (chín module đan vào nhau) và một vòng `practice` ↔ `review` ở `domain`.
- Mở rộng visibility sang `public` cho vài thành viên mà nay được gọi từ package khác: `GetReviewBasketUseCase.MIN_SET_QUESTIONS` và `isDue`, `HumanReviewUseCase.createWithRetry`/`refused`/`requestId`, `StudyDataExceptionHandler.studyTracking`/`badRequest`, `ApplyAssessmentResultUseCase.setDeletedUsers`.

Bước 5 và 6 làm trong PR thứ hai:

- `LearningContentClient` tách thành năm cổng hẹp trong `application.shared.port`: `CurriculumContent` (topic, lesson, tài liệu bài, metadata tiến độ), `PracticeContent` (bộ luyện tập, package version, độ khó câu), `TestPackageContent` (đề topic/course/placement, mốc practice test), `KnowledgeContent` (tiên quyết, gợi ý), `GradingContent` (rubric, mã lỗi). `LearningContentClient` kế thừa cả năm, vẫn giữ các record, và `RestLearningContentClient` vẫn là adapter duy nhất. 46 class dùng đúng một nhóm nhận thẳng cổng hẹp; 9 class gọi qua nhiều nhóm nhận mỗi nhóm một tham số. Nhãn `target` của metric `learning.remote_call.in_transaction` nay là tên cổng hẹp khai báo method.
- `SubmitPracticeAttemptUseCase` có hai nhóm cộng tác viên rõ ràng, nên tách ra hai class cùng module `practice`: `PracticeAnswerSources` (đọc bài viết và bản ghi âm đã chấm, báo cáo đã được chấp nhận, ngưỡng đạt của câu nói) và `PracticeReviewPlanner` (bài ôn sau bộ đề chưa đạt). Tham số constructor của use case giảm từ 22 xuống 19 (hai class mới nhận sáu dependency cũ). Nhóm ghi bằng chứng và thưởng không tách: chúng đan vào vòng lặp từng câu, tách ra phải đổi hành vi hoặc truyền gần chục tham số.

Vòng đã đóng băng (39 cạnh `application`, một vòng `domain`) giữ nguyên theo yêu cầu 2: đóng băng, không chặn, không thêm.

## Tests

- Toàn bộ test learning sau mỗi PR (di chuyển package phải không đổi một dòng assertion nào).
- `ArchitectureTest`: sáu (hoặc bảy) luật cũ và luật slices mới xanh.
- Khởi động context (`LearningServiceApplicationTests`) để bắt bean bị trùng tên hoặc thiếu sau khi đổi package.

## Risks và rollback

- Xung đột merge với mọi nhánh đang sửa learning: thông báo trước, làm trong khoảng ít PR mở, mỗi module merge trong ngày.
- `archunit_store` và các chuỗi tên lớp trong cấu hình, log, tài liệu có thể trỏ đường dẫn cũ: tìm bằng grep tên package trước khi merge.
- Rollback: từng PR di chuyển revert riêng; luật slices có freeze nên không chặn build khi chưa di chuyển xong.
