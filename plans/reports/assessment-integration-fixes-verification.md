# Assessment integration defect verification

Ngày đối chiếu: 2026-12-10. Branch: `fix/gateway-integration-defects`.
Nguồn: [tab Assessment của bảng lỗi](https://docs.google.com/spreadsheets/d/1p2lu1Y4qQfjSeEM3SW4Ixmc8rwsYBtfAwBvfckBvDwY/edit?gid=767589462#gid=767589462).
Bảng được đọc qua CSV export công khai. Chỉ đọc bảng, không thay đổi trạng thái trên Google Sheets.

## Đối chiếu

| Dòng trong bảng | Kết quả đọc code hiện tại | Xử lý |
| --- | --- | --- |
| DEF-ASM-03 — vượt Premium | Đề luyện và thi thử đã hỏi Access trước khi tạo. Guard đề luyện còn phụ thuộc `practiceTest`, bỏ lọt loại đề khác được Content gắn `requiredFeatureKey`. | Bổ sung kiểm chứng và hoàn thiện guard ở bước tạo; giữ việc gọi Access ngoài transaction. |
| DEF-ADM-03 — route/id sai trả 500 | UUID sai đã trả 400; route không tồn tại chưa có mapping cho `NoResourceFoundException`/`NoHandlerFoundException`. | Thêm 404 đúng envelope; lỗi tham số dùng câu tiếng Việt cố định, không đưa giá trị đầu vào vào log. Đây là lỗi HTTP thực tế dù bảng đánh dấu ngoài yêu cầu SRS. |
| DEF-ASM-01 — enum JSON sai trả 500 | `HttpMessageNotReadableException` đã được xử lý thành 400. | Giữ code, thêm regression test. |
| DEF-WRT-03 — tên tiêu chí Mentor sai | Writing chỉ kiểm band, Learning chỉ hiểu bốn tên camelCase; nhận `TR`/`GRA` hoặc tên lạ sẽ mất evidence. | Kiểm đủ bốn tên chuẩn đúng một lần trước lưu và outbox; null entry trả 400; giữ checklist SHORT và bộ tiêu chí Speaking. |
| DEF-ASM-02 — thông báo tiếng Anh | Các câu được dẫn trong bảng đã dịch; lưới bảo đảm tiếng Việt đã có. Một số nhánh hủy review, đọc recording và QA còn dùng tiếng Anh và bị thay bằng thông báo chung. | Dịch tại nguồn để trả thông báo tiếng Việt có ngữ cảnh. |

## Phạm vi và quyết định

- Không migration; không backfill điểm hoặc event; không sửa frontend, Gateway, Learning hoặc shared.
- Không thay giá, quota, timer, phép chấm hoặc cơ chế outbox. Không thêm lời gọi HTTP/khóa/transaction.
- Writing dùng chính tên frontend và Learning đã thống nhất: `taskResponse`, `coherence`, `lexical`, `grammar`.
  Mã rubric `TA`/`TR`/`CC`/`LR`/`GRA` không phải tên tiêu chí HTTP. Fixture dùng mã hoặc chỉ một tiêu chí được sửa thành payload hợp lệ;
  vẫn giữ kiểm tra điểm, idempotency, sự kiện, phân quyền và TEST/MOCK/placement.
- Giữ nguyên band tổng do examiner gửi theo contract hiện có; thay đổi tập trung vào tiêu chí bị thiếu hoặc không ánh xạ được.
- SHORT vẫn dùng checklist, Speaking vẫn dùng `FC`, `LR`, `GRA`, `PR`; draft vẫn được thiếu tiêu chí.
- Không đổi dữ liệu hoàn tất cũ. Payload hoàn tất mới phải qua validation; không có ngoại lệ cho tên tiêu chí sai.
- Guard Premium dùng metadata Content và subscription đang hiệu lực, không tin `requiredFeatureKey` hay loại đề do client tự gửi.
  Áp dụng cho mọi loại đề hỗ trợ có tag; không thay luật tiến độ/đọc snapshot của lượt đã bắt đầu hoặc luồng MOCK riêng.

## Kiểm chứng

Các lệnh dùng wrapper `target/run-gateway-verification.ps1`: đặt Java 21, chạy Maven `-q -pl services/assessment-service -am test`,
thêm `-Dtest=<danh sách> -Dsurefire.failIfNoSpecifiedTests=false` cho lượt chọn test.
Log và tổng kết nằm trong `target/gateway-verification/assessment-defects-*.log` / `.json` (không commit).

| Lượt | Kết quả |
| --- | --- |
| `assessment-defects-reproduce` — 4 lớp | 34 test, 13 đỏ, 21 xanh, 0 skip: sai/thiếu/trùng/null tiêu chí; route 500; thông báo tham số chung. Test resource sau đó đổi từ gọi trực tiếp handler sang qua MVC dispatch. |
| `assessment-defects-focused` — cùng 4 lớp | 34 xanh, 0 đỏ, 0 skip. |
| `assessment-defects-regression` — 14 lớp | 135 test: 131 xanh, 3 failure + 1 error, 0 skip. Một fixture còn chỉ một `TR`; hai assertion placement còn đợi `TR`; test mới đếm outbox cả database thay vì review hiện tại. Đã sửa payload/assertion và lọc theo `aggregate_id`. |
| `assessment-premium-reproduce` — 1 lớp | 19 test: 16 xanh, 3 đỏ, 0 skip; tái hiện TOPIC_TEST/COURSE_TEST/PLACEMENT_TEST gắn Premium vẫn tạo attempt khi chưa có gói. |
| `assessment-defects-regression-final` — 16 lớp | 150 xanh, 0 failure/error, 0 skip; gồm Speaking, SHORT, TEST, MOCK, placement và review tự chọn. |
| `assessment-request-guards` — 1 lớp | 8 test: 1 xanh, 7 đỏ vì fixture mới dùng sai mode `UNTIMED` (enum thực tế là `STANDARD`/`TIMED`), bị JSON validation chặn trước use case. Đã sửa fixture thành `STANDARD`, không đổi production để nới enum. |
| `assessment-request-guards-final` — 1 lớp | 8 xanh, 0 failure/error, 0 skip. |
| `assessment-defects-full` — toàn bộ Assessment + shared | Exit 0; 195 suite, 996 test: 993 xanh, 0 failure/error, 3 skip. Riêng Assessment: 759 xanh, 0 skip; shared: 234 xanh, 3 skip. |
| `assessment-defects-architecture` — ArchitectureTest riêng | Exit 0; 1 xanh, 0 failure/error/skip. |
| Graphify | `graphify update .` exit 0; 35.476 nodes, 138.393 edges. Có cảnh báo cũ thiếu `tree_sitter_sql` nên không phân tích 476 file SQL; không cài thêm parser hay chạy LLM labeling. |

Lệnh full: `mvn -q -pl services/assessment-service -am test`.
Lệnh kiến trúc: `mvn -q -pl services/assessment-service -am -Dtest=ArchitectureTest -Dsurefire.failIfNoSpecifiedTests=false test`.
`git diff --check` cũng exit 0. Không còn test đỏ ở các lượt kiểm chứng cuối.

Ba test skip đều thuộc `SupabaseStorageContractTest`: `wrongKeyIsRejectedWithoutLeakingIt`,
`writesReadsSignsAndDeletesOnlyInsideTheTestBucket`, `keyIsServerSecretNotJwt`.
Nguyên nhân: thiếu `STORAGE_CONTRACT_URL`, `STORAGE_CONTRACT_KEY_FILE`, `STORAGE_CONTRACT_BUCKET` để chạy với Supabase thật.
Các test PostgreSQL/RabbitMQ Testcontainers của Assessment đã chạy, không skip.

Các lớp được chạy riêng ở lượt hồi quy cuối (tất cả xanh, 0 failure/error/skip):

| Lớp | Số test |
| --- | ---: |
| HttpRequestErrorHandlingTest | 5 |
| HumanReviewCriteriaValidationTest | 12 |
| HumanReviewServiceShortChecklistTest | 6 |
| ExaminerHistoryIntegrationTest | 2 |
| GetSpeakingRecordingUrlUseCaseTest | 5 |
| HumanReviewFlowIntegrationTest | 16 |
| MockExamFallbackIntegrationTest | 7 |
| MockExaminerIntegrationTest | 2 |
| PlacementExaminerFallbackIntegrationTest | 17 |
| ShortChecklistReviewIntegrationTest | 6 |
| SpeakingHumanReviewIntegrationTest | 13 |
| StartAssessmentAttemptUseCaseTest | 19 |
| StartMockAttemptUseCaseTest | 7 |
| SystemHumanReviewIntegrationTest | 15 |
| TestExaminerFallbackIntegrationTest | 14 |
| AccessLearnerEntitlementClientTest | 4 |
| AssessmentRequestGuardsIntegrationTest (lượt HTTP riêng) | 8 |

## File sửa

Production (Assessment):

- [StartAssessmentAttemptUseCase.java](../../services/assessment-service/src/main/java/com/ieltspath/assessment/application/usecase/StartAssessmentAttemptUseCase.java): kiểm Premium cho mọi loại đề có tag.
- [HumanReviewService.java](../../services/assessment-service/src/main/java/com/ieltspath/assessment/application/service/HumanReviewService.java): xác thực bốn tiêu chí Writing; lỗi hủy review tiếng Việt.
- [CompleteHumanReviewRequest.java](../../services/assessment-service/src/main/java/com/ieltspath/assessment/api/dto/request/CompleteHumanReviewRequest.java): từ chối phần tử tiêu chí null ngay tại API.
- [GlobalExceptionHandler.java](../../services/assessment-service/src/main/java/com/ieltspath/assessment/api/exception/GlobalExceptionHandler.java): route thiếu trả 404, lỗi tham số 400 với thông báo cố định.
- [ExaminerQaService.java](../../services/assessment-service/src/main/java/com/ieltspath/assessment/application/service/ExaminerQaService.java): thông báo thiếu tiêu chí tiếng Việt.
- [GetSpeakingRecordingUrlUseCase.java](../../services/assessment-service/src/main/java/com/ieltspath/assessment/application/usecase/GetSpeakingRecordingUrlUseCase.java): thông báo recording đã xóa hoặc key sai tiếng Việt.

Test mới:

- [AssessmentRequestGuardsIntegrationTest.java](../../services/assessment-service/src/test/java/com/ieltspath/assessment/application/usecase/AssessmentRequestGuardsIntegrationTest.java): HTTP thật trong Spring context với JWT và PostgreSQL; chặn Premium, Access 503, không ghi attempt khi bị từ chối, không gọi Content/Access trong transaction, đọc snapshot và ownership; route/id/enum sai.
- [HumanReviewCriteriaValidationTest.java](../../services/assessment-service/src/test/java/com/ieltspath/assessment/application/service/HumanReviewCriteriaValidationTest.java): tiêu chí lạ, thiếu, thừa, trùng, sai bộ, rỗng/null; không lưu/phát sự kiện khi sai; tên hợp lệ giữ nguyên trong sự kiện.
- [HttpRequestErrorHandlingTest.java](../../services/assessment-service/src/test/java/com/ieltspath/assessment/api/exception/HttpRequestErrorHandlingTest.java): MVC mapping cho route/resource, UUID, enum, JSON và message tiếng Việt.

Test cập nhật (cùng `services/assessment-service/src/test/java/com/ieltspath/assessment`):

- `application/usecase/StartAssessmentAttemptUseCaseTest.java` — quyền Premium, Access lỗi, đề free, thứ tự đọc trước lưu.
- `application/usecase/GetSpeakingRecordingUrlUseCaseTest.java` — lỗi tiếng Việt và không ký URL khi key không thuộc owner.
- `application/usecase/HumanReviewFlowIntegrationTest.java` — payload đủ bốn tiêu chí, sự kiện đúng bốn tên, gửi sai không đổi DB/outbox rồi vẫn sửa và hoàn tất được.
- `application/service/HumanReviewServiceShortChecklistTest.java` — fixture bài dài đúng contract, giữ assertion checklist và event.
- `application/usecase/ExaminerHistoryIntegrationTest.java`, `MockExamFallbackIntegrationTest.java`, `MockExaminerIntegrationTest.java`,
  `PlacementExaminerFallbackIntegrationTest.java`, `TestExaminerFallbackIntegrationTest.java`, `SystemHumanReviewIntegrationTest.java`
  — fixture bốn tiêu chí, giữ kiểm chứng các luồng cũ.

Tài liệu: [Assessment README](../../services/assessment-service/README.md),
[human-review-v1](../../docs/contracts/human-review-v1.md),
[human-review-completed-v1](../../docs/contracts/human-review-completed-v1.md),
[practice-tests-v1](../../docs/contracts/practice-tests-v1.md), báo cáo này.

Không sửa migration, frontend hoặc thay đổi đang dở của service khác. Chưa commit/push.

## Review và giới hạn

- Đối chiếu diff theo `ck:code-review`: giữ layer, dùng port entitlement/ResilientCall có sẵn, bước bắt đầu bài gọi HTTP trước transaction,
  không thêm ghi DB/outbox trước validation, không bỏ kiểm ownership hoặc JWT. Không có công cụ subagent trong phiên;
  review này do cùng agent thực hiện, không phải review độc lập.
- Regression qua HTTP dùng Spring MockMvc, PostgreSQL Testcontainers và Content/Access giả; không gọi các service triển khai thật
  hoặc đổi dữ liệu môi trường đang chạy. Không chạy test frontend vì không sửa frontend.
- Nội dung bảng đã được kiểm bằng code và test local; không tuyên bố đã chạy lại toàn bộ kịch bản Integration Test của nhóm QA trên môi trường của họ.
- Không còn quyết định sản phẩm cần hỏi. Guard áp dụng khi bắt đầu lượt làm bài; không thu hồi snapshot của lượt đã bắt đầu.
