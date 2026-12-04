# Phase 01, bước 1: lời gọi sang service khác nằm trong transaction ở learning

Ngày: 04/12/2026. Nguồn: chạy toàn bộ test learning với `learning.remote-call-guard=FAIL` (2261 test) và quét tĩnh lớp `application`.

## 1. Cách bắt vi phạm và giới hạn

`RemoteCallGuard` (đã có từ #267) bọc các client thật (`Rest*`) và kiểm `isActualTransactionActive()`. Bật `FAIL` trong test thì lời gọi trong transaction làm test đỏ. Giới hạn: **test dùng `@MockitoBean` cho `LearningContentClient`**, nên lời gọi tới Content không bị thấy trong test; guard vẫn đếm đủ khi chạy thật (metric `learning.remote_call.in_transaction`). Vì vậy danh sách bên dưới ghép hai nguồn: test (Access) và quét tĩnh (Content và các client khác).

## 2. Vi phạm test bắt được (Access) và đã sửa

| Nơi | Trước | Sau |
| --- | --- | --- |
| `HeartsService.maxFor` (Premium để biết số tim tối đa), gọi từ `SubmitLessonExerciseUseCase`, `SubmitPracticeAttemptUseCase`, `StartPracticeAttemptUseCase`, `StartFreePracticeUseCase`, `HeartsUseCase` | `access.premium()` trong transaction, trong khóa learner | `HeartsService.planMax` gọi trước khi mở transaction; các bước trong khóa nhận số tối đa đã đọc |
| `HeartsService.refill` (trừ điểm hồi tim) | `access.debit` trong transaction và khóa | ba bước: kiểm trong transaction ngắn, trừ điểm (idempotent theo `requestId`) ngoài transaction, hoàn tất trong transaction ngắn |
| `ListCoursesUseCase` (Premium, khóa học miễn phí, đối soát mở khóa còn nợ, thứ tự topic) | tất cả trong một transaction giữ khóa learner | đọc từ xa trước; phần DB là một transaction ngắn dưới khóa |
| `RefreshLearningTopicsUseCase` | đọc Content sau khi lấy khóa | tách `fetchSequence` (HTTP) và `apply` (DB, dưới khóa); `execute` giữ nguyên cho các nơi gọi chưa sửa |

## 3. Còn lại (chưa sửa), từ quét tĩnh

Lớp `application` có `@Transactional` và giữ client của service khác (17 lớp). Cột "khóa" nói lớp có `lock.lock(`.

| Lớp | Client | Khóa | Nhóm | Ghi chú |
| --- | --- | --- | --- | --- |
| `UnlockCourseUseCase` | Access (qua `ReconcilePendingCourseUnlocks`) | có | A (ghi qua HTTP) | `reconciler.debit` giữ khóa; đã có intent `PENDING` nên chia được transaction: ghi intent, trừ điểm ngoài transaction, xác nhận |
| `AssignTopicTestUseCase`, `AssignCourseTestUseCase` | Content | có | B | đọc package đề từ Content dưới khóa |
| `GetLessonResourcesUseCase`, `GetStudyContextUseCase`, `ListPracticeTestsUseCase`, `StreakUseCase` | Content / Assessment / Access | có | B | đọc từ xa dưới khóa |
| `GetLearnerTreeUseCase`, `GetLearningProgressStatisticsUseCase`, `GetLessonPracticeSetsUseCase`, `GetPracticeAttemptUseCase`, `GetSuggestionsUseCase`, `GetTopicLessonsUseCase`, `ReviewPracticeAttemptUseCase` | Content | không | C (chỉ đọc) | giữ kết nối, không giữ khóa |
| `GetLeagueUseCase`, `GetLearnerReportUseCase`, `GetStudyTimeStatisticsUseCase` | User | không | C | tên hiển thị, mục tiêu, múi giờ; đọc từ xa trong transaction chỉ đọc |
| `SubmitLessonExerciseUseCase`, `SubmitPracticeAttemptUseCase`, `StartPracticeAttemptUseCase`, `StartFreePracticeUseCase`, `CompleteLessonUseCase`, `CreatePlacementAssignment` | Content qua `LessonAccess`, `PracticeAccess`, `PaywallGate`, `ErrorTrapEvidence` | có | B | lời gọi Content (bài học, gói đề, mã lỗi) xen kẽ với đọc DB; cần tách `LessonAccess.authorize(userId, lesson)` (đã có) khỏi `load(lessonId)` |

Việc còn lại theo kế hoạch: nhóm A rồi nhóm B (mỗi use case một PR), nhóm C, rồi chuyển guard sang `FAIL` cả ở môi trường dev.

## 4. Chống vi phạm mới

`src/test/resources/application.properties` đặt `learning.remote-call-guard=FAIL`: mọi lời gọi tới client thật trong transaction của test làm test đỏ. Chưa che được Content (xem mục 1); để che được thì cần sửa các use case còn lại rồi đổi test sang dùng client Content giả qua cùng guard.
