# Phase 01: HTTP ra khỏi transaction và khóa ở learning

Finding: F1 (High). Effort: L. Không cần duyệt trước.

## Context

- `AGENTS.md` §5: không giữ transaction hoặc khóa khi gọi HTTP/LLM; §3.9 dòng "Gọi HTTP sang service khác".
- Mẫu đúng đã có: `learning/application/usecase/SubmitLessonEssayUseCase.java:107-119` (đọc từ xa, rồi `TransactionTemplate` ngắn).
- Pool DB của learning: 8 kết nối (`infra/config-server/config-repo/learning-service.yaml:20`); read timeout Content 5 giây, retry 1 lần. Tám request chờ Content là cạn pool, consumer RabbitMQ và scheduler đứng theo.

## Requirements

1. Trong các use case dưới đây, không lời gọi HTTP nào chạy khi đang có transaction hoặc `pg_advisory_xact_lock`.
2. Nghiệp vụ, response, mã lỗi, replay theo `requestId` giữ nguyên.
3. Có cơ chế tự động bắt vi phạm mới (ArchUnit không kiểm được điều này).

## Phạm vi

23 use case vừa `@Transactional` vừa dùng client port (đếm trên `main` @ `56627495`), cộng `UnlockCourseUseCase` (gọi Access qua `ReconcilePendingCourseUnlocks`):

- **Nhóm A, ghi qua HTTP khi giữ khóa (làm đầu tiên):** `UnlockCourseUseCase` (`reconciler.debit` tại dòng 93).
- **Nhóm B, có khóa learner + đọc từ xa:** `SubmitPracticeAttemptUseCase`, `SubmitLessonExerciseUseCase`, `StartPracticeAttemptUseCase`, `StartFreePracticeUseCase`, `AssignTopicTestUseCase`, `AssignCourseTestUseCase`, `CompleteLessonUseCase`, `CreatePlacementAssignment`, `ReviewPracticeAttemptUseCase`, `RefreshLearningTopicsUseCase`.
- **Nhóm C, chỉ đọc (giữ kết nối, không giữ khóa):** `GetLearnerTreeUseCase`, `GetLearningProgressStatisticsUseCase`, `GetLessonPracticeSetsUseCase`, `GetLessonResourcesUseCase`, `GetLessonUseCase`, `GetPracticeAttemptUseCase`, `GetStudyContextUseCase`, `GetSuggestionsUseCase`, `GetTopicLessonsUseCase`, `ListCoursesUseCase`, `ListPracticeTestsUseCase`, `StaffInsightUseCase`, `StreakUseCase`.

Bản review đã xác minh 5 lớp; các lớp còn lại phải được xác minh ở bước 1 trước khi sửa (một số có thể chỉ khai báo port mà không gọi trong transaction).

## Implementation steps

1. **Rà từng lớp**, ghi bảng vào `reports/`: use case, có khóa không, lời gọi từ xa nào, đọc hay ghi, gọi trước hay sau khóa. Loại các lớp không thật sự vi phạm.
2. **Dựng cơ chế bắt vi phạm trước khi sửa.** Một decorator cho các client port (`LearningContentClient`, client Access, Assessment, User) kiểm `TransactionSynchronizationManager.isActualTransactionActive()`:
   - trong test: ném `AssertionError` (bật qua property test);
   - khi chạy thật: chỉ tăng counter Micrometer `learning.remote_call.in_transaction{target,operation}` và log một dòng cảnh báo, không chặn.
   Chạy bộ test hiện có với decorator bật để có danh sách vi phạm thật (đối chiếu bảng ở bước 1).
3. **Nhóm A.** `UnlockCourseUseCase` đã có intent `PENDING`: transaction 1 ghi intent → debit Access ngoài transaction → transaction 2 xác nhận hoặc hủy. `ReconcilePendingCourseUnlocks` giữ vai trò đối soát khi bước giữa hỏng.
4. **Nhóm B**, mỗi use case một PR, theo khuôn:

   ```java
   Lesson lesson = content.getLesson(lessonId);          // HTTP, chưa có transaction hay khóa
   return transaction.execute(status -> {
       lock.lock(userId);
       return applyRules(userId, lesson);                // luật giữ nguyên
   });
   ```

   `LessonAccess.authorize` và `PracticeAccess.require` đang trộn đọc Content với đọc DB: tách thành `load(lessonId)` (từ xa) và `authorize(userId, lesson)` (DB, trong khóa).
5. **Nhóm C.** Bỏ `@Transactional` bao ngoài; đọc từ xa trước, phần đọc DB chạy trong `@Transactional(readOnly = true)` ngắn hoặc không transaction nếu chỉ một truy vấn.
6. Khi cả ba nhóm xong: chuyển decorator ở môi trường thật sang chế độ ném lỗi trong profile dev/test, giữ counter ở production.
7. Cập nhật `docs/system-architecture.md` (mục transaction và HTTP) và ghi cơ chế decorator vào bảng "Không kiểm tĩnh được" của `AGENTS.md`/`CLAUDE.md`.

## Tests

- Decorator bật trong mọi `@SpringBootTest` và test use case có Testcontainers của learning.
- Mỗi use case: test hiện có giữ xanh; thêm test replay cùng `requestId` và test hai request đồng thời của một learner (kết quả như trước khi sửa).
- Một test tải: stub Content trễ 3 giây, 16 request đồng thời vào một use case nhóm B, đồng thời gọi một endpoint chỉ đọc DB; endpoint đó phải trả lời dưới 1 giây (trước khi sửa: chờ pool).

## Risks và rollback

- Dữ liệu Content đọc trước khóa có thể cũ hơn vài mili giây. Hiện khóa learner cũng không bảo vệ dữ liệu Content, nên ngữ nghĩa không đổi; test tương tranh xác nhận.
- Chia transaction làm lộ trạng thái trung gian: chỉ chia ở những chỗ đã có intent/idempotency (`UnlockCourse`); các use case khác vẫn một transaction, chỉ dời lời đọc ra trước.
- Rollback: mỗi use case một PR, revert riêng được. Decorator ở chế độ chỉ đếm nên không chặn production.
