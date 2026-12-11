# Kiểm chứng tìm kiếm quản trị và cuộn tải thêm

Ngày: 2026-12-11. Trạng thái: **đã triển khai source và hoàn tất các lượt kiểm chứng tự động; còn lỗi test Redis và chưa nghiệm thu runtime**, chưa commit/push/deploy.

## Phạm vi triển khai

Các danh sách động và bộ chọn trong ADMIN, CONTENT_AUTHOR, EXAMINER, STAFF_MANAGER và SALES_STAFF gửi từ khóa/bộ lọc/sort tới API. Cursor mới có chữ ký, gắn với người gọi và điều kiện truy vấn; frontend dùng `nextCursor` để tải tiếp. Hợp đồng tại [admin-search-v1.md](../../../docs/contracts/admin-search-v1.md).

| Owner | Phạm vi |
|---|---|
| Content | Khóa học/chủ đề/bài học; câu hỏi; các thư viện đề/gói/bài ôn Writing; kiến thức/quan hệ; mã lỗi; rubric; bản nháp AI; các bộ chọn và tổng số/facet. |
| Library | Từ, chủ đề, bộ từ, từ trong bộ, lookup đã chọn và đổi thứ tự giữ các mục chưa tải. |
| User | Người dùng, nhật ký tài khoản/đăng nhập, bộ chọn học viên/sales; directory giám khảo theo phiên bản. |
| Access | Sản phẩm, đợt key, key trong đợt/đã cấp, tồn kho, bảng tổng quan và bộ chọn sales. |
| Assessment | Hàng chấm, lịch sử đã chấm, chấm lại, chất lượng giám khảo và đồng bộ directory. |
| Learning | Hàng việc theo queue/trạng thái/loại và mã tham chiếu. |
| Gateway | Danh sách dịch vụ và metadata hàng đợi lỗi trên snapshot Redis. |

Dashboard chỉ có số liệu, cấu hình, hồ sơ và chi tiết một bản ghi không có search toàn trang. Bộ chọn động bên trong vẫn có search riêng. Xem message DLQ vẫn là preview có giới hạn; không phải tìm toàn bộ nội dung message.

## Review đã xử lý

- Bộ chọn kiến thức trong CourseKnowledgeDialog và PrerequisitePicker đặt sentinel trong vùng cuộn thực tế. CourseTabs dùng root cuộn ngang. Thu gọn nhóm kiến thức tạm dừng tự tải, vẫn cho bấm Tải thêm.
- Tên tiên quyết đã chọn được giữ khi đổi từ khóa. Các lookup theo ID có giới hạn và không tải toàn catalog.
- Overview quản lý key có search trên navigation; hai form cấp key có input tìm danh mục riêng.
- Consumer directory dùng retry có confirm trước ACK; HTTP giữ correlation; reconcile nhận tối đa 50 mục và kiểm tra lease/version. Migration Assessment mới là V50, không sửa migration lịch sử.
- Placeholder rubric chỉ ghi tìm mã, đúng trường API hỗ trợ.
- Fixture frontend được chuyển cùng hợp đồng; không chạy bộ test frontend theo yêu cầu.

## Kết quả kiểm chứng

Các lượt đã chạy trước bước nghiệm thu cuối được giữ nguyên trong [implementation-progress.md](implementation-progress.md) và các báo cáo owner. Không ghép XML của nhiều lượt thành một lượt full-suite xanh. Bảng dưới ghi kết quả của các lệnh đã kết thúc; số test của mỗi service không cộng thêm các module shared chạy qua `-am`.

| Lệnh/nhóm | Trạng thái cuối |
|---|---|
| common-search | Lượt hẹp đã xanh 16 test; 0 fail/error/skip. |
| Content full | Xanh 1.540 test ở 263 suite, 0 fail/error/skip; Maven exit0, kết thúc 14:48. Lệnh `mvn.cmd -q -pl services/content-service -am test -DargLine=-Xmx1024m`; log `target/admin-search-full-content-service.log`. |
| Access full | Owner đã chạy xanh 257 test; 0 fail/error/skip. |
| Library full | Owner đã chạy xanh 505 test; 0 fail/error/skip. |
| Assessment integration fixes | Xanh 49 test ở 12 suite, 0 fail/error/skip; Maven exit0, 14:49–14:50. Lệnh đầy đủ và suite trong [báo cáo tích hợp](assessment-integration-fixes.md). |
| Learning focused/full | Lượt hẹp xanh 17 test ở 4 suite (WorkItemCursorSearchIntegrationTest, WorkItemSearchControllerTest, StaffAreaIntegrationTest, ArchitectureTest), 0 fail/error/skip. Full 14:52–16:03: **đỏ**, 2.723 test ở 345 suite; 2.719 pass, 0 failure, 2 error Redis, 2 skip Azure Speech, native exit1. Log `target/admin-search-learning-full.log`. |
| RedisTopicCatalogTest chạy riêng | **Đỏ**, 6 test: 5 pass, 1 error, 0 failure/skip; native exit1, 16:27–16:30. `expiredEntryIsReloadedFromContent` lỗi kết nối trong bước chuẩn bị với timeout khởi tạo 200 ms. Log `target/admin-search-redis-cache-isolated.log`. |
| User full | Xanh 496 test ở 127 suite, 0 failure/error/skip; native exit0, 16:03–16:13. Log `target/admin-search-user-full.log`. |
| Assessment full | Xanh 767 test ở 140 suite, 0 failure/error/skip; native exit0, 16:13–16:22. Log `target/admin-search-assessment-full.log`. |
| Gateway full | Xanh 96 test ở 26 suite, 0 failure/error/skip; native exit0, 16:22–16:23. Log `target/admin-search-gateway-full.log`. |
| ArchitectureTest sáu service | Xanh 8 kiểm tra ở 6 suite (Content, Library, User, Access, Assessment, Learning), 0 failure/error/skip; native exit0, 16:23–16:27. Log `target/admin-search-architecture.log`. |
| Frontend typecheck / ESLint | Lượt cuối sau mọi chỉnh sửa source: `npm.cmd run typecheck` exit0 (14:59–15:03); `npm.cmd run lint` exit0 (15:03–15:09), không warning/error. Lượt cũ có warning được giữ trong lịch sử, không dùng làm kết quả cuối. |
| Frontend tests / build | Không chạy theo yêu cầu. |
| Graphify backend/frontend | Cả hai `graphify update .` exit0. Frontend: 10.684 node, 29.315 cạnh. Backend: 35.592 node, 138.522 cạnh, hoàn tất 16:41. Có thông báo tên community cần gán nhãn lại. Backend không phân tích 484 file SQL do thiếu dependency tùy chọn `tree_sitter_sql`; không tự cài thêm dependency. |

Các lượt full cuối dùng `mvn.cmd -q -pl <module> -am test -DargLine=-Xmx768m`, lần lượt với `services/learning-service`, `services/user-service`, `services/assessment-service`, `infra/api-gateway`. Content dùng heap test 1.024 MB như lệnh trong bảng. Lượt Access/Library nằm trong lệnh `mvn.cmd -q -fae -pl services/user-service,services/access-service,services/library-service -am test` trước đó: hai service này xanh nhưng reactor lúc đó exit1 vì lỗi User; không gọi toàn reactor đó là xanh. Lượt full User cuối đã được chạy độc lập và đạt 496 test.

Lượt kiến trúc cuối:

```text
mvn.cmd -q -pl services/content-service,services/library-service,services/user-service,services/access-service,services/assessment-service,services/learning-service -am test -DargLine=-Xmx768m -Dtest=ArchitectureTest -Dsurefire.failIfNoSpecifiedTests=false
```

Lượt chạy riêng Redis:

```text
mvn.cmd -q -pl services/learning-service -am test -Dtest=RedisTopicCatalogTest -Dsurefire.failIfNoSpecifiedTests=false -DargLine=-Xmx768m
```

`git diff --check` đạt ở cả hai repository; cả hai vẫn trên `feat/admin-navigation-search`. Diff các migration đã tracked rỗng. Không có file source frontend nào thay đổi sau lượt typecheck cuối; các cập nhật sau đó là báo cáo và graph đã bị Git ignore.

## Giới hạn kiểm chứng và chạy ứng dụng

- Lượt Learning đầy đủ kết thúc với hai lỗi tại `RedisTopicCatalogTest.expiredEntryIsReloadedFromContent` và `malformedJsonIsReplacedFromContentAndCountedAsAnError`: kết nối Redis thất bại trong `@BeforeEach`, có timeout khởi tạo 200 ms. Lượt chạy riêng vẫn còn lỗi ở test đầu; đây là lỗi chưa giải quyết. File test và `RedisTopicCatalog.java` có diff rỗng, không bị sửa trong đợt tìm kiếm quản trị này. Không nới assertion, không đổi kết quả full dựa trên XML của lượt chạy riêng.
- Hai test `AzureSpeechClientLiveTest.analysesARealRecordingEndToEnd` và `aRefusedKeyIsAPermanentFailureNotOneToRetry` tự skip vì thiếu `LEARNING_SPEECH_KEY`. Không bỏ kiểm tra qua tham số Maven và không thay điều kiện skip.
- Kiểm tra lại lúc 16:35: Vite `localhost:5173` trả 200; Gateway `localhost:8080/actuator/health` không kết nối được (WebException, không nhận HTTP status). Chưa kiểm chứng luồng trình duyệt/Network với các API mới.
- Chưa chạy EXPLAIN hoặc benchmark trên dữ liệu đại diện lớn. Test PostgreSQL kiểm chứng tính đúng của filter/count/keyset, không chứng minh độ trễ production.
- Chưa chạy migration trên database ứng dụng của người dùng. Trước khi dùng UI mới, cần backend tương ứng: Content, Library, User, Access, Assessment, Learning, Gateway và cấu hình mới tại Config Server. `common-search` là thư viện, không phải service cần khởi động riêng.
- Không có câu hỏi sản phẩm còn mở; các mục trên là giới hạn kiểm chứng/triển khai.
