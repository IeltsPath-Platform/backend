# Kiểm chứng sửa lỗi Learning — 2026-12-10

Nguồn: [tab Learning trong danh sách lỗi Integration Test](https://docs.google.com/spreadsheets/d/1p2lu1Y4qQfjSeEM3SW4Ixmc8rwsYBtfAwBvfckBvDwY/edit?gid=846083495#gid=846083495).
Nhánh làm việc: `fix/gateway-integration-defects`. Chưa commit, push hoặc deploy.

## Phạm vi và kết quả sửa

| Mục trong sheet | Đối chiếu và xử lý |
| --- | --- |
| DEF-GAM-01, DEF-SEC-04 | Cùng lỗi cấp lại quyền lợi bằng mã mua cũ. Lưu intent và kết quả bền; replay không hồi thêm tim hoặc cấp lại freeze đã tiêu hao. |
| DEF-WRT-02 | Free Writing AI: cùng mã nhưng khác nội dung, câu hỏi hoặc chủ bài trả 409 `REQUEST_CONFLICT`; kiểm tra lại dưới khóa học viên để chặn race. Retry giống hệt vẫn tiếp tục trạng thái cũ. |
| DEF-ACC-04 | Thêm `message` bằng `detail` trong `LearningErrorResponse`, giữ các trường cũ và dữ liệu mở khóa. Câu lỗi trả người dùng vẫn bằng tiếng Việt. |
| DEF-WRT-01 | Thiếu `scope` hiện đã là 422, không phải 500. Giữ hành vi và thêm test HTTP hồi quy. |
| DEF-GAM-03 | Các câu lỗi gamification đã có tiếng Việt. Giữ hành vi, kiểm tra cả `message` và `detail`. |
| DEF-MST-01 | Không ghi/gửi `content_gap_signals` là thiết kế hiện hành. Chỉ đính chính câu tài liệu cũ mâu thuẫn với phần cuối cùng của contract. |

## Quyết định kỹ thuật

- Thêm migration Learning `V86__gamification_purchases.sql`; không sửa migration cũ. Giá và mức tim được chốt vào intent trước thanh toán.
- Access tiếp tục nhận khóa idempotency là `requestId` của client; tham chiếu thanh toán là ID lượt mua do server tạo. Một mã không dùng chung cho học viên khác hay loại quyền lợi khác.
- Lưu quyền lợi và kết quả JSON gốc trong cùng transaction, dưới khóa học viên. HTTP chạy sau commit intent và ngoài khóa/transaction. Gửi lại trả kết quả gốc dù quyền lợi đã tiêu hao.
- Mỗi lần gọi thanh toán được đánh dấu bền. Phản hồi thiếu điểm không đóng intent khi vẫn còn lần gọi chưa rõ kết quả. Timeout, tiến trình bị ngắt hoặc lưu kết quả thất bại vẫn có thể đối soát bằng retry cùng mã hoặc GET trạng thái. Chỉ một intent đang chờ cho mỗi học viên và loại quyền lợi.
- Khóa cũ đã có receipt ở Access nhưng chưa có intent Learning không đủ thông tin để dựng lại quyền lợi an toàn. Tham chiếu cũ bị Access từ chối; trả 409, không cấp thêm quyền lợi. Không backfill receipt cũ; giao dịch cũ đang dở khi nâng cấp cần đối soát riêng trước khi mua mới.
- Bảng mới được thêm vào luồng xóa dữ liệu khi xóa tài khoản. Không thay đổi logic lesson, tự chọn giáo viên, bài thi, thi thử hay công thức mastery.

## Kiểm chứng

Maven chạy với Java 21; test tích hợp dùng PostgreSQL/RabbitMQ Testcontainers. Access/Content/LLM được giả lập trong các test nghiệp vụ; không tuyên bố đã chạy E2E trên môi trường deploy.

| Lượt | Tổng test | Đỏ | Skip | Trạng thái |
| --- | ---: | ---: | ---: | --- |
| Hẹp đầu tiên | 60 | 6 | 0 | Đỏ do fixture mock/thể loại exception; đã sửa |
| Hẹp chạy lại | 60 | 0 | 0 | Xanh |
| Thanh toán đồng thời | 9 | 0 | 0 | Xanh |
| Toàn bộ lần đầu, gồm shared | 2974 | 22 | 5 | 19 kỳ vọng JSON cũ, 2 thiếu dọn bảng mua, 1 đếm bảng; đã sửa |
| Hẹp cuối, 14 lớp | 125 | 0 | 0 | Xanh |
| Toàn bộ cuối, gồm shared | 2976 | 0 | 5 | Xanh, exit 0: 2971 test pass |
| Architecture riêng | 3 | 0 | 0 | Xanh, exit 0 |

Lượt toàn bộ cuối gồm 345 suite Learning (2.739 test: 2.737 pass, 2 skip) và 58 suite shared (237 test: 234 pass, 3 skip).
Không còn test đỏ. Lượt kiến trúc riêng chạy `com.ieltspath.learning.ArchitectureTest`, cả 3 test đều pass.

Chi tiết lượt hẹp cuối (tất cả xanh, không skip):

| Lớp test | Số test |
| --- | ---: |
| VietnameseErrorMessagesRegressionTest | 3 |
| PointsPurchaseErrorsTest | 5 |
| LessonLearningWebMvcTest | 47 |
| ErrorResponseContractTest | 3 |
| SubmissionHistoryControllerTest | 8 |
| WritingWebMvcTest | 9 |
| StreakUseCaseTest | 10 |
| SubmitFreeWritingUseCaseTest | 8 |
| FreeWritingIntegrationTest | 5 |
| GamificationPurchaseIntegrationTest | 11 |
| HeartsIntegrationTest | 4 |
| StreakIntegrationTest | 7 |
| UserDeletionPurgeIntegrationTest | 3 |
| LearningServiceApplicationTests | 2 |

Lệnh hẹp cuối:

```powershell
mvn -q -pl services/learning-service -am test -Dtest=StreakUseCaseTest,HeartsIntegrationTest,StreakIntegrationTest,GamificationPurchaseIntegrationTest,SubmitFreeWritingUseCaseTest,FreeWritingIntegrationTest,ErrorResponseContractTest,SubmissionHistoryControllerTest,PointsPurchaseErrorsTest,VietnameseErrorMessagesRegressionTest,LessonLearningWebMvcTest,WritingWebMvcTest,UserDeletionPurgeIntegrationTest,LearningServiceApplicationTests -Dsurefire.failIfNoSpecifiedTests=false
```

Lệnh toàn bộ và kiến trúc:

```powershell
mvn -q -pl services/learning-service -am test
mvn -q -pl services/learning-service -am test -Dtest=ArchitectureTest -Dsurefire.failIfNoSpecifiedTests=false
```

Các trường hợp mới đã kiểm chứng: dùng hết quyền lợi rồi replay; khóa sai học viên/loại mua; receipt cũ bị 409; giữ giá/tham chiếu khi retry; Access timeout; thiếu xác nhận ledger; rollback khi lưu kết quả hỏng; hai instance cùng gửi; phản hồi thiếu điểm đua với debit thành công; giữ intent để khôi phục sau lỗi đồng thời; Writing đổi bài ở bốn trạng thái và khi request khác vừa commit; `message` và `detail` cùng câu tiếng Việt; thiếu `scope` trả 422; dọn bản ghi mua khi xóa tài khoản.

Log và tổng hợp JSON từng lượt nằm trong `target/gateway-verification/learning-*.log` và `learning-*.json` (không commit).
Ở lượt toàn bộ cuối, 3 test `SupabaseStorageContractTest` bỏ qua vì chưa đủ cấu hình bucket/credential của test thật;
2 test `AzureSpeechClientLiveTest` bỏ qua do điều kiện biến môi trường `LEARNING_SPEECH_KEY`. Không thêm skip hoặc tắt test nào.
`graphify update .` sau các sửa cuối đã hoàn tất (exit 0; 35.431 node, 138.260 edge). Cảnh báo có sẵn: thiếu `tree_sitter_sql`, nên graph không phân tích SQL; Flyway và các test PostgreSQL mới là kiểm chứng migration. Các liên kết tới file trong báo cáo đã được kiểm tra, không có liên kết thiếu file.
Không sửa frontend, không chạy test frontend. Câu hỏi nghiệp vụ còn mở: không có.

## File sửa hoặc thêm trong lượt này

- [AGENTS.md](../../AGENTS.md)
- [docs/contracts/diagnostics-v1.md](../../docs/contracts/diagnostics-v1.md)
- [docs/contracts/gamification-v1.md](../../docs/contracts/gamification-v1.md)
- [docs/contracts/lesson-learning-v1.md](../../docs/contracts/lesson-learning-v1.md)
- [docs/contracts/lesson-writing-v1.md](../../docs/contracts/lesson-writing-v1.md)
- [services/learning-service/src/main/java/com/ieltspath/learning/api/shared/exception/LearningErrorResponse.java](../../services/learning-service/src/main/java/com/ieltspath/learning/api/shared/exception/LearningErrorResponse.java)
- [services/learning-service/src/main/java/com/ieltspath/learning/application/gamification/service/GamificationPurchases.java](../../services/learning-service/src/main/java/com/ieltspath/learning/application/gamification/service/GamificationPurchases.java)
- [services/learning-service/src/main/java/com/ieltspath/learning/application/gamification/service/HeartsService.java](../../services/learning-service/src/main/java/com/ieltspath/learning/application/gamification/service/HeartsService.java)
- [services/learning-service/src/main/java/com/ieltspath/learning/application/gamification/usecase/HeartsUseCase.java](../../services/learning-service/src/main/java/com/ieltspath/learning/application/gamification/usecase/HeartsUseCase.java)
- [services/learning-service/src/main/java/com/ieltspath/learning/application/gamification/usecase/StreakUseCase.java](../../services/learning-service/src/main/java/com/ieltspath/learning/application/gamification/usecase/StreakUseCase.java)
- [services/learning-service/src/main/java/com/ieltspath/learning/application/shared/exception/AccessUnavailableException.java](../../services/learning-service/src/main/java/com/ieltspath/learning/application/shared/exception/AccessUnavailableException.java)
- [services/learning-service/src/main/java/com/ieltspath/learning/application/writing/usecase/SubmitFreeWritingUseCase.java](../../services/learning-service/src/main/java/com/ieltspath/learning/application/writing/usecase/SubmitFreeWritingUseCase.java)
- [services/learning-service/src/main/java/com/ieltspath/learning/domain/gamification/repository/GamificationPurchaseRepository.java](../../services/learning-service/src/main/java/com/ieltspath/learning/domain/gamification/repository/GamificationPurchaseRepository.java)
- [services/learning-service/src/main/java/com/ieltspath/learning/domain/gamification/vo/GamificationPurchase.java](../../services/learning-service/src/main/java/com/ieltspath/learning/domain/gamification/vo/GamificationPurchase.java)
- [services/learning-service/src/main/java/com/ieltspath/learning/infrastructure/persistence/JdbcGamificationPurchaseRepository.java](../../services/learning-service/src/main/java/com/ieltspath/learning/infrastructure/persistence/JdbcGamificationPurchaseRepository.java)
- [services/learning-service/src/main/java/com/ieltspath/learning/infrastructure/scheduler/UserDeletionJobWorker.java](../../services/learning-service/src/main/java/com/ieltspath/learning/infrastructure/scheduler/UserDeletionJobWorker.java)
- [services/learning-service/src/main/resources/db/migration/V86__gamification_purchases.sql](../../services/learning-service/src/main/resources/db/migration/V86__gamification_purchases.sql)
- [services/learning-service/src/test/java/com/ieltspath/learning/api/gamification/controller/PointsPurchaseErrorsTest.java](../../services/learning-service/src/test/java/com/ieltspath/learning/api/gamification/controller/PointsPurchaseErrorsTest.java)
- [services/learning-service/src/test/java/com/ieltspath/learning/api/LessonLearningWebMvcTest.java](../../services/learning-service/src/test/java/com/ieltspath/learning/api/LessonLearningWebMvcTest.java)
- [services/learning-service/src/test/java/com/ieltspath/learning/api/shared/exception/ErrorResponseContractTest.java](../../services/learning-service/src/test/java/com/ieltspath/learning/api/shared/exception/ErrorResponseContractTest.java)
- [services/learning-service/src/test/java/com/ieltspath/learning/api/writing/controller/SubmissionHistoryControllerTest.java](../../services/learning-service/src/test/java/com/ieltspath/learning/api/writing/controller/SubmissionHistoryControllerTest.java)
- [services/learning-service/src/test/java/com/ieltspath/learning/application/gamification/usecase/StreakUseCaseTest.java](../../services/learning-service/src/test/java/com/ieltspath/learning/application/gamification/usecase/StreakUseCaseTest.java)
- [services/learning-service/src/test/java/com/ieltspath/learning/application/writing/usecase/SubmitFreeWritingUseCaseTest.java](../../services/learning-service/src/test/java/com/ieltspath/learning/application/writing/usecase/SubmitFreeWritingUseCaseTest.java)
- [services/learning-service/src/test/java/com/ieltspath/learning/infrastructure/persistence/FreeWritingIntegrationTest.java](../../services/learning-service/src/test/java/com/ieltspath/learning/infrastructure/persistence/FreeWritingIntegrationTest.java)
- [services/learning-service/src/test/java/com/ieltspath/learning/infrastructure/persistence/GamificationPurchaseIntegrationTest.java](../../services/learning-service/src/test/java/com/ieltspath/learning/infrastructure/persistence/GamificationPurchaseIntegrationTest.java)
- [services/learning-service/src/test/java/com/ieltspath/learning/infrastructure/persistence/HeartsIntegrationTest.java](../../services/learning-service/src/test/java/com/ieltspath/learning/infrastructure/persistence/HeartsIntegrationTest.java)
- [services/learning-service/src/test/java/com/ieltspath/learning/infrastructure/persistence/StreakIntegrationTest.java](../../services/learning-service/src/test/java/com/ieltspath/learning/infrastructure/persistence/StreakIntegrationTest.java)
- [services/learning-service/src/test/java/com/ieltspath/learning/LearningServiceApplicationTests.java](../../services/learning-service/src/test/java/com/ieltspath/learning/LearningServiceApplicationTests.java)
