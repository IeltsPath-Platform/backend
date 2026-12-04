# Đối chiếu lại review kiến trúc trên `main` @ `56627495`

Ngày: 02/12/2026. Bản review gốc viết trên `main` @ `bf217e05` (PR #243); `main` đã đi thêm 57 commit. Cách kiểm: đọc file trên `origin/main` bằng `git show` / `git grep`, không chạy test, không chạy ArchUnit. Đường dẫn rút gọn: `learning/…` = `services/learning-service/src/main/java/com/ieltspath/learning/…`.

## Kết quả

Cả 13 finding còn đúng. Không finding nào đã được sửa, không finding nào sai.

| ID | Mức | Trạng thái | Bằng chứng trên `56627495` |
| --- | --- | --- | --- |
| F1 | High | Còn nguyên | `AssignTopicTestUseCase:58-72`, `StartPracticeAttemptUseCase:40-45`, `UnlockCourseUseCase:42-93`, `SubmitLessonExerciseUseCase:90-101`: `@Transactional` → `lock.lock` → gọi Content/Access. Pool `maximum-pool-size` 8 (`learning-service.yaml:20`). 23 use case vừa `@Transactional` vừa dùng client port (danh sách ở phase 1) |
| F2 | High | Còn nguyên | `assessment/application/service/AiEvaluationService.java` (423 dòng, `JdbcTemplate`); `assessment/application/usecase/AttemptCreator.java` (bản review ghi nhầm thư mục `service`); `access/application/usecase/CreditPointsWriter.java:28` và `content/application/usecase/SectionQuestionDraftReviewUseCase.java:53` (`EntityManager`). Tổng 5 file ở application import JDBC/JPA: access 1, assessment 3, content 1 |
| F3 | Medium | Còn nguyên | `AiEvaluationService.start()`: `rubrics.getActive()` trong transaction; `CompletableFuture.runAsync` trong `afterCommit`; không có job quét run `RUNNING` bị bỏ dở |
| F4 | Medium | Còn nguyên, rộng hơn | `MessageRetry.retryLater`: `rabbit.send("", retryQueue, message)` rồi trả về, không chờ confirm. 20 file gọi `retryLater`, 14 file tự đọc `x-death` |
| F5 | Medium | Còn nguyên | 7 relay: access, assessment, community, library, user, learning (`PlacementSpeakingOutboxRelay`, `RewardGrantRelayJob`) |
| F6 | Medium | Còn nguyên | 8 bản `UserDeletedListener` (access, assessment, community, content, game, learning, library, notification) |
| F7 | Medium | Còn nguyên | learning vẫn đóng gói phẳng theo layer |
| F8 | Medium | Còn nguyên | `learning/infrastructure/persistence/JdbcQuestionEventLog.java:67` gọi `publisher.publishEvent` |
| F9 | Medium | Còn nguyên | `learning/domain/service/MainErrorRule.java:3` import `application.service.ErrorTrapCatalog.ErrorTraps`; content: `QuestionDraftGenerator`, `RequestPracticeSetDraftUseCase` dùng `infrastructure.config.ContentAiProperties`; hai controller import repository/properties. `archunit_store`: learning 4 dòng, content 10 dòng, 7 service còn lại 0 |
| F10 | Medium | Còn nguyên | Gateway `RevocationChecker:26-28` đọc `auth:revoked:{sid,jti,user}:`; user-service chỉ ghi `sid` và `user` (`RedisAccessTokenRevocationStore:27,32`), lỗi ghi chỉ log cảnh báo; Gateway timeout 100 ms rồi cho qua |
| F11 | Low | Còn nguyên | `HttpStatus` trong application của access và content |
| F12 | Low | Còn nguyên | `user/domain/aggregate/User.java`: `@Getter @Builder @AllArgsConstructor` |
| F13 | Low | Còn nguyên | 17 file khai báo `SimpleRabbitListenerContainerFactory` ở notification; 23 client viết cứng read timeout |

## Khác với bản review

- Health probe: cả 9 file config-repo của service đã có cấu hình probe (bản review ghi mới thấy ở 3).
- Job mới sau bản review (`EssayGradingJob`, `WritingGradingJob` của learning) giành việc theo lease, gọi LLM ngoài transaction, có giới hạn số lần thử: là mẫu để sửa F3.
- `docs/system-architecture.md` ghi "42 phương thức `@Scheduled` trong 41 file"; thực tế 54 annotation trong 53 file.

## Kiến trúc tổng thể

- Đồ thị gọi đồng bộ (từ `*_SERVICE_URL` trong config-repo) khớp sơ đồ của bản review, không có vòng: access→user; assessment→access, content, user; community→learning, user; content→access, library; game→content, library; learning→access, assessment, content, user; library→access.
- Learning và Assessment phụ thuộc nhau hai chiều nếu tính cả event (Learning gọi HTTP sang Assessment; Assessment gửi essay sang Learning chấm qua event). Luật hiện tại cho phép; hai service khó deploy độc lập.

## Nhánh `feat/ai-result-report` (chưa merge)

- Không thêm vi phạm loại F1, F2, F9: use case báo cáo không gọi HTTP trong transaction; application/domain mới không import JDBC, JPA, infrastructure.
- Thêm cạnh `notification → user` (`GET /internal/users/examiner-ids`); không tạo vòng.
- Thừa hưởng F4 (hai consumer mới dùng `MessageRetry`) và F5 (event mới đi qua relay của learning).
- Nợ nhỏ thêm: client của notification chép đoạn ký token service từ assessment và viết cứng timeout (F6/F13); bảng `placement_speaking_outbox` chở 4 loại event.

## Chưa kiểm

ArchUnit chưa chạy lại (chỉ đếm dòng store); an toàn đa instance của `RocketRoundScheduler`, `LobbySeatScheduler`, `SoloTimeoutScheduler`; N+1 và query plan; F7 và F13 chỉ kiểm theo số đếm.
