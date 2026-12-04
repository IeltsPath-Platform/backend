# Phase 05: Các vi phạm layer nhỏ

Finding: F8, F9 (Medium), F11, F12 (Low). Effort: S mỗi mục. Không cần duyệt trước. Mỗi mục một PR, độc lập nhau.

## 5.1 Event nội bộ phát từ adapter (F8)

- Hiện tại: `learning/infrastructure/persistence/JdbcQuestionEventLog.java:67` gọi `publisher.publishEvent(new QuestionEventsAppended(...))`. Streak, nhiệm vụ ngày và cờ bất thường chạy từ event này (listener `BEFORE_COMMIT`), nên hành vi ứng dụng phụ thuộc vào cài đặt repository.
- Sửa: `QuestionEventLog.append` trả về các event **mới** của lần ghi (đúng thứ hiện đang phát). Một service ở application (ví dụ `QuestionEvents.record(events)`) gọi `append` rồi tự `publishEvent`. Mọi nơi đang gọi `QuestionEventLog.append` chuyển sang service này, để chỉ có một điểm phát.
- Giữ nguyên: pha `BEFORE_COMMIT`, nội dung event (chỉ các câu mới, nên nộp lặp không cộng thêm).
- Test: nộp lần đầu phát event với đúng các câu mới; nộp lặp không phát; test streak/quest hiện có giữ xanh.

## 5.2 Domain import application, application import infrastructure (F9)

Vi phạm đang đóng băng trong `archunit_store` (xóa đúng các dòng này khi sửa):

- **learning (4 dòng):** `domain/service/MainErrorRule` dùng `application/service/ErrorTrapCatalog.ErrorTraps`. Sửa: chuyển record `ErrorTraps` về `domain/vo`; `ErrorTrapCatalog` trả kiểu domain.
- **content (10 dòng):** `application/service/QuestionDraftGenerator` và `application/usecase/RequestPracticeSetDraftUseCase` dùng `infrastructure/config/ContentAiProperties`. Sửa: interface ở `application/port` (ví dụ `DraftGenerationSettings`) với đúng các giá trị hai lớp cần; `ContentAiProperties` implement nó.
- **content, controller gọi repository:** `api/controller/SectionQuestionDraftController.java:26,44` import `domain.repository.AiDraftRepository`; `AiDraftAllowanceController.java:6` import `ContentAiProperties`. Sửa: use case đọc bản nháp và use case đọc hạn mức; controller chỉ gọi use case.

Sau mỗi PR: chạy `ArchitectureTest` của service; store phải giảm đúng số dòng, cuối cùng rỗng.

## 5.3 Khái niệm HTTP và framework trong application (F11)

- `HttpStatus` trong `access/application/exception/KeyDistributionException`, `content/application/exception/SectionDraftException` và các use case của content (`ApproveQuestionDraftUseCase:35`, `EditDraftItemUseCase`, `PublishSectionDraftQuestionsUseCase`, `RequestQuestionDraftUseCase`), `library/application/service/StudyAttemptService.java:8`.
- Sửa: exception mang mã lỗi ổn định (và loại lỗi: không tìm thấy, xung đột, không hợp lệ); `GlobalExceptionHandler` ánh xạ sang status. Status trả về client giữ nguyên, kiểm bằng test `@WebMvcTest` hiện có.
- `user/application/usecase/JwtTokenService.java:6-10` dùng `JwtEncoder`: tách port `TokenIssuer` ở application, cài đặt Nimbus ở infrastructure. Token phát ra (claim, thời hạn, thuật toán) không đổi; test so token trước và sau.

## 5.4 Aggregate và kiểu domain lộ ra ngoài (F12)

- `user/domain/aggregate/User.java:19-21` có `@Builder @AllArgsConstructor`: tạo được aggregate ở trạng thái bất kỳ. Sửa: constructor đầy đủ thành private; `restore(...)` cho mapper persistence; các factory theo nghiệp vụ cho tạo mới. Nơi đang dùng builder ngoài mapper và test chuyển sang factory.
- `learning/api/controller/BadgeController.java:36` trả kiểu của domain repository: thêm DTO response, JSON giữ nguyên tên trường (test so JSON).

## Risks và rollback

- 5.1 là mục duy nhất động vào luồng nộp bài: làm riêng, chạy toàn bộ test learning.
- 5.3 dễ lệch status: mỗi exception đổi kèm test status tương ứng.
- Rollback: mỗi mục một PR.
