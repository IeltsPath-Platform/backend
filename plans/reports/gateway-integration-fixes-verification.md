# Kiểm chứng sửa lỗi tích hợp Gateway

Ngày: 2026-12-10. Nhánh `fix/gateway-integration-defects`, tạo từ `dev`. Chưa commit, push hay tạo PR.

## 1. Xác minh và thay đổi

| Nhóm | Kết quả đối chiếu code và kiểm chứng |
| --- | --- |
| Redis timeout | Nhận định đúng: hai config service thiếu timeout; `LettuceClientConfiguration` mặc định 60 giây. Thêm timeout lệnh/kết nối 500 ms, biến `GATEWAY_REDIS_TIMEOUT`, `GATEWAY_REDIS_CONNECT_TIMEOUT`, `USER_REDIS_TIMEOUT`, `USER_REDIS_CONNECT_TIMEOUT`. Không sửa config chung. |
| Gateway khi mất Redis | Fail-open đúng. Nhận diện lỗi bằng header rỗng sai: test với `RedisRateLimiter` thật tái hiện counter 0 thay vì 1. SCG trả token còn lại `-1`; filter dùng `limiter.getRemainingHeader()` để đọc tín hiệu này. Test chứng minh allowed/429 bình thường không tăng counter. |
| Login khi mất Redis | Fail-closed đúng. Chẩn đoán cần sửa 500/tiếng Anh không đúng với nhánh hiện tại: handler vốn đã trả 503, tiếng Việt và top-level `code`. Giữ chúng; bổ sung lời nhắc thử lại và `details.code=LOGIN_TEMPORARILY_UNAVAILABLE`. |
| Correlation ID | Nhận định đúng: GlobalFilter chạy sau Security, chưa lọc ID. Chuyển thành WebFilter `HIGHEST_PRECEDENCE`, regex `[A-Za-z0-9._-]{1,100}`, giữ attribute, forward ID đã lọc và chốt một giá trị response trước commit. CORS dùng một danh sách có Authorization, Content-Type, Date, X-Correlation-Id. |
| Gateway tiếng Việt | Nhận định đúng: 401/403 dùng message và reason phrase tiếng Anh. Dùng đúng hai câu yêu cầu; tách bảng reason phrase hiện có thành `GatewayErrorMessages`, dùng chung ở ba nơi. |
| User / Library | Thiếu `userFacing` đúng. Đã nối vào đường tạo response và log câu bị thay; Library bao gồm cả nhánh Study trả body trực tiếp. Dịch literal ở Library, giữ nghĩa nhánh learning-support. Test cũ của User còn mong câu tiếng Anh đã được cập nhật. |
| Community | Nhận định đúng. Dịch literal của lỗi quyền, không tìm thấy, tham số, ràng buộc, dung lượng, lưu trữ, body, cập nhật đồng thời và lỗi bất ngờ. Tên tham số nằm ở `details.parameter`. |
| Access / Assessment / Content / Game / Notification / Learning | Không tìm thấy message cố định tiếng Anh còn phải dịch trong GlobalExceptionHandler. Không sửa sáu handler này. `Bad Request` của Access và `Request failed` của Assessment thuộc trường `error`; message idempotency của Access đã là tiếng Việt. Giữ nguyên reason phrase/status. Learning vốn trả 422 cho JSON hỏng; không đổi thành 400. |

Không sửa exception application/domain, dependency, migration, ArchUnit store hoặc frontend.

## 2. Test đã chạy

Số test dưới đây là từng lượt Maven (có thể lặp giữa các lượt), gồm module shared khi dùng `-am`. “Đỏ” cộng assertion failure và error. Log và JSON thống kê từng lượt nằm ở `target/gateway-verification/` (gitignored).

| Lượt | Kết quả cuối | Tổng / xanh | Đỏ | Skip |
| --- | --- | ---: | ---: | ---: |
| gateway-focused-final | Xanh | 39 / 39 | 0 | 0 |
| gateway-full | Xanh | 101 / 101 | 0 | 0 |
| user-focused | Xanh | 24 / 24 | 0 | 0 |
| user-handler-final | Xanh | 16 / 16 | 0 | 0 |
| user-full-final | Xanh | 701 / 698 | 0 | 3 |
| library-focused | Xanh | 10 / 10 | 0 | 0 |
| library-full | Xanh | 711 / 708 | 0 | 3 |
| community-focused-final | Xanh | 11 / 11 | 0 | 0 |
| community-full | Xanh | 466 / 463 | 0 | 3 |
| access-focused | Xanh | 5 / 5 | 0 | 0 |
| access-architecture | Xanh | 1 / 1 | 0 | 0 |
| assessment-focused | Xanh | 5 / 5 | 0 | 0 |
| assessment-architecture | Xanh | 1 / 1 | 0 | 0 |
| content-focused | Xanh | 5 / 5 | 0 | 0 |
| content-architecture | Xanh | 1 / 1 | 0 | 0 |
| game-focused | Xanh | 8 / 8 | 0 | 0 |
| game-architecture | Xanh | 1 / 1 | 0 | 0 |
| notification-focused | Xanh | 16 / 16 | 0 | 0 |
| notification-architecture | Xanh | 1 / 1 | 0 | 0 |
| learning-focused | Xanh | 6 / 6 | 0 | 0 |
| learning-architecture | Xanh | 3 / 3 | 0 | 0 |

Tách riêng service trong các lượt full: Gateway **101/101**, User **492/492**, Library **502/502**, Community **257/257** xanh, không skip. Mỗi lượt full User/Library/Community còn chạy 209 test shared (206 xanh, 3 skip). ArchitectureTest của ba service này đã chạy trong lượt full.

Các test mới/mở rộng kiểm tra: Redis thật dừng container, route Gateway qua HTTP thật tới backend giả lập, counter với allowed/429/outage; ID 401/403/CORS, ID hợp lệ/không hợp lệ/100–101 ký tự, ID forwarded và header không trùng; handler User/Library/Community cho JSON 400, method 405, denied 403, not-found 404 và unexpected 500. Library kiểm cả hai nhánh đường dẫn; Community kiểm message cụ thể của storage/constraint/upload/conflict và giữ code nghiệp vụ.

Ba skip trong các lượt full `-am` là `SupabaseStorageContractTest`: `wrongKeyIsRejectedWithoutLeakingIt`, `writesReadsSignsAndDeletesOnlyInsideTheTestBucket`, `keyIsServerSecretNotJwt`. Lý do gốc: `contract test needs STORAGE_CONTRACT_URL, STORAGE_CONTRACT_KEY_FILE and STORAGE_CONTRACT_BUCKET`. Không cấu hình hay gọi Supabase thật. Docker hoạt động; các test Redis mới không bị skip.

Các lỗi đã gặp rồi sửa, không bỏ test:

| Lượt / test | Lỗi nguyên văn và xử lý |
| --- | --- |
| Gateway lần đầu, testCompile | `package com.ieltspath.commonsecurity.revocation does not exist` — artifact shared trong Maven cache cũ; build/install lại shared hiện tại. |
| Gateway, testCompile sau thêm test | `unreported exception java.lang.Exception; must be caught or declared to be thrown` — tạo token trước lambda Consumer. |
| Community, testCompile của probe mới | `switch expression does not have any result expressions` — đổi probe thành `throw switch` trả đối tượng exception; giữ nguyên các assertion. |
| RedisRateLimitOutageTest trước sửa phép đo | `Status expected:<200 OK> but was:<403 FORBIDDEN>` — client mock dùng URI tương đối với Origin; test cuối dùng client HTTP thật và đã kiểm CORS. |
| RedisRateLimitOutageTest trước sửa counter | `expected: 1.0` / `but was: 0.0` — lỗi production đã tái hiện và sửa theo token còn lại `-1`. |
| successfulRequestsExposeTheSameHeadersAsSecurityErrors | `Expecting actual: []` / `to contain exactly (and in same order): ["Authorization", "Content-Type", "Date", "X-Correlation-Id"]` / `but could not find the following elements: ["Authorization", "Content-Type", "Date", "X-Correlation-Id"]` — sửa URI của exchange test thành tuyệt đối. |
| UserErrorResponseTest.existingUserErrorFormatIsPreserved | `expected: <invalid user request> but was: <Dữ liệu gửi lên không hợp lệ.>` — cập nhật assertion theo message tiếng Việt mới, giữ kiểm tra status/error. Lượt full đầu: 701 test, 1 đỏ, 3 skip; đã chạy lại full. |

Build chuẩn bị cache: `mvn -q -pl shared/common-security -am install '-DskipTests'` thành công; đây không phải lượt kiểm thử. Không chạy `docker compose config --quiet` vì không sửa compose/observability. Không chạy toàn bộ sáu service chỉ rà soát; chạy test hẹp và ArchitectureTest như bảng/lệnh dưới.

Lệnh kiểm chứng (theo thứ tự từng nhóm; ArchitectureTest chạy riêng):

```powershell
mvn -q -pl infra/api-gateway test '-Dtest=RedisRateLimitOutageTest,ClientRateLimitGatewayFilterFactoryTest,RedisTimeoutConfigTest,CorrelationIdFilterTest,UnauthorizedResponseCorsTest,GatewayTimeoutTest,TokenRevocationWebFilterTest' '-Dsurefire.failIfNoSpecifiedTests=false'
mvn -q -pl infra/api-gateway test
mvn -q -pl services/user-service -am test '-Dtest=GlobalExceptionHandlerTest,HttpRequestErrorHandlingTest,RedisLoginAttemptLimiterTest,RedisLoginAttemptLimiterOutageTest' '-Dsurefire.failIfNoSpecifiedTests=false'
mvn -q -pl services/user-service -am test '-Dtest=UserErrorResponseTest,GlobalExceptionHandlerTest,HttpRequestErrorHandlingTest' '-Dsurefire.failIfNoSpecifiedTests=false'
mvn -q -pl services/user-service -am test
mvn -q -pl services/library-service -am test '-Dtest=HttpRequestErrorHandlingTest,ErrorResponseContractTest' '-Dsurefire.failIfNoSpecifiedTests=false'
mvn -q -pl services/library-service -am test
mvn -q -pl services/community-service -am test '-Dtest=HttpRequestErrorHandlingTest,ErrorResponseContractTest' '-Dsurefire.failIfNoSpecifiedTests=false'
mvn -q -pl services/community-service -am test
mvn -q -pl services/access-service -am test '-Dtest=HttpRequestErrorHandlingTest,ErrorResponseContractTest' '-Dsurefire.failIfNoSpecifiedTests=false'
mvn -q -pl services/access-service -am test '-Dtest=ArchitectureTest' '-Dsurefire.failIfNoSpecifiedTests=false'
mvn -q -pl services/assessment-service -am test '-Dtest=VietnameseErrorMessagesRegressionTest,ErrorResponseContractTest,PlacementLimitErrorMappingTest' '-Dsurefire.failIfNoSpecifiedTests=false'
mvn -q -pl services/assessment-service -am test '-Dtest=ArchitectureTest' '-Dsurefire.failIfNoSpecifiedTests=false'
mvn -q -pl services/content-service -am test '-Dtest=HttpRequestErrorHandlingTest,ErrorResponseContractTest' '-Dsurefire.failIfNoSpecifiedTests=false'
mvn -q -pl services/content-service -am test '-Dtest=ArchitectureTest' '-Dsurefire.failIfNoSpecifiedTests=false'
mvn -q -pl services/game-service -am test '-Dtest=HttpRequestErrorHandlingTest,ErrorResponseContractTest' '-Dsurefire.failIfNoSpecifiedTests=false'
mvn -q -pl services/game-service -am test '-Dtest=ArchitectureTest' '-Dsurefire.failIfNoSpecifiedTests=false'
mvn -q -pl services/notification-service -am test '-Dtest=NotificationSecurityTest,ErrorResponseContractTest' '-Dsurefire.failIfNoSpecifiedTests=false'
mvn -q -pl services/notification-service -am test '-Dtest=ArchitectureTest' '-Dsurefire.failIfNoSpecifiedTests=false'
mvn -q -pl services/learning-service -am test '-Dtest=VietnameseErrorMessagesRegressionTest,MissingRequestParameterHandlingTest,ErrorResponseContractTest' '-Dsurefire.failIfNoSpecifiedTests=false'
mvn -q -pl services/learning-service -am test '-Dtest=ArchitectureTest' '-Dsurefire.failIfNoSpecifiedTests=false'
```

## 3. Thời gian khi Redis tắt

| Phép đo | Kết quả | Phạm vi |
| --- | --- | --- |
| Trước cấu hình timeout | Chưa đo lại 60 s / 75 s | Đó là số quan sát được cung cấp; không khẳng định đã tái hiện toàn stack hay chứng minh phép cộng 60+15. |
| Timeout 500 ms, trước sửa counter | 516 ms, HTTP 200 nhưng counter 0 | Qua chuỗi route Gateway trong test với RedisRateLimiter thật và Redis đã dừng. |
| GET sau sửa, lượt full cuối | 572 ms, HTTP 200 và counter tăng 1 | HTTP thật vào Gateway, backend giả lập cục bộ; Redis thật đã dừng. Lượt hẹp cuối: 555 ms. |
| checkAllowed sau sửa, lượt full User cuối | 516 ms, LoginLimiterUnavailableException | Bộ giới hạn User thật, Redis Testcontainers đã dừng; không phải toàn HTTP login. Các lượt khác đo 501–517 ms. |
| Toàn POST /auth/login qua Gateway–User | Chưa đo | Test handler HTTP xác nhận 503/message/details.code; không gọi đây là phép đo end-to-end login. |

500 ms đủ trong cả hai phép đo (<1,5 s), nên không thêm customizer REJECT_COMMANDS. Lettuce vẫn có thể đợi timeout cho lệnh đã xếp hàng khi mất kết nối; các test chứng minh thời gian được chặn ở cấu hình này.

## 4. Prometheus: NEEDS_CONTEXT

Đúng là exposure riêng của Gateway loại prometheus và Security permit GET `/actuator/**`. Nhưng Gateway còn **thiếu `micrometer-registry-prometheus`**: kiểm POM và classpath thật của lượt test đều không có registry. Các service servlet nhận registry từ common-observability; không được thêm module servlet này vào Gateway.

Đã đọc compose, override observability/prod, Prometheus, Alloy và healthcheck: Prometheus chủ động không scrape Gateway vì actuator dùng cổng public; Alloy chỉ thu log/trace; healthcheck hiện dùng cổng ứng dụng. Với ràng buộc không thêm dependency và giữ public health/info, chưa mở endpoint, chưa đổi scrape/compose/security của actuator.

Cần quyết định tiếp: cho phép bổ sung registry Prometheus trực tiếp vào Gateway và triển khai cổng quản trị nội bộ không publish, kèm cách giữ health/info trên cổng hiện tại và test phân tách hai cổng. Không có metric bị mở công khai bởi diff này.

## 5. Câu tiếng Anh còn ở application/domain

Đếm vị trí literal đầu tiên của `super("...")` hoặc `new ...Exception("...")` trong `src/main/java/**/{application,domain}/**`. Bỏ comment; dùng tập ký tự tiếng Việt cùng helper để phân loại. Đếm vị trí, không khử trùng nội dung; mã ALL_CAPS ghi riêng, không coi là câu tiếng Anh. Không bao gồm chuỗi động hoặc message ở tham số khác. Không sửa các vị trí này.

| Module | Câu tiếng Anh | Literal mã riêng | File nhiều nhất và ví dụ |
| --- | ---: | ---: | --- |
| gateway | 0 | 0 | Không có thư mục application/domain |
| user | 15 | 21 | `ExaminerProfilesUseCase.java` (6 vị trí): At most 10 certificates are allowed |
| learning | 98 | 38 | `SpeakingSubmission.java` (15 vị trí): a Speaking submission needs at least one question |
| community | 38 | 0 | `Post.java` (13 vị trí): A background cannot be combined with images or video |
| notification | 37 | 0 | `SendAccountNoticeMailUseCase.java` (8 vị trí): Password changed event is invalid |
| library | 62 | 12 | `CatalogLimits.java` (7 vị trí): entries are required |

Danh sách vị trí/line đầy đủ tại `target/gateway-verification/english-exceptions.json`. Ví dụ khác: User `GetPublicProfilesUseCase` (3); Learning `ReviewItem` (14), `ApplyHumanReviewResultUseCase` (7); Community `Comment` và `ContentReport` (mỗi file 6); Library `GetGameContentSnapshotUseCase` và `StudyHearts` (mỗi file 5).

## 6. Phạm vi, kiểm tra cuối và file thay đổi

Đã chạy `graphify update .` sau sửa code: exit 0; lần cuối xác nhận không đổi topology. Cảnh báo: 475 file SQL không được trích xuất vì thiếu `tree_sitter_sql`; không cài dependency hay chạy gán nhãn bằng LLM. `git diff --check` xanh. Đối chiếu SHA-256 của cả 6 file trong ba nhóm ngoài phạm vi đều giữ nguyên: knowledge-tree contract, KnowledgeTreeController + test, các file trong rubric-trung-tam-chot và test-cases. Không commit/push/PR, không đổi frontend, migration, POM, config chung hay ArchUnit store.

Câu hỏi còn mở duy nhất thuộc phần Prometheus ở mục 4. Chưa đo toàn stack GET/login trước/sau; không suy diễn số đo kiểm thử thành SRS đã được xác nhận toàn hệ thống.

File sửa/thêm trong tác vụ này:

- [infra/api-gateway/src/main/java/com/ieltspath/apigateway/error/GatewayErrorAttributes.java](../../infra/api-gateway/src/main/java/com/ieltspath/apigateway/error/GatewayErrorAttributes.java)
- [infra/api-gateway/src/main/java/com/ieltspath/apigateway/error/GatewayErrorMessages.java](../../infra/api-gateway/src/main/java/com/ieltspath/apigateway/error/GatewayErrorMessages.java)
- [infra/api-gateway/src/main/java/com/ieltspath/apigateway/filter/CorrelationIdFilter.java](../../infra/api-gateway/src/main/java/com/ieltspath/apigateway/filter/CorrelationIdFilter.java)
- [infra/api-gateway/src/main/java/com/ieltspath/apigateway/ratelimit/ClientRateLimitGatewayFilterFactory.java](../../infra/api-gateway/src/main/java/com/ieltspath/apigateway/ratelimit/ClientRateLimitGatewayFilterFactory.java)
- [infra/api-gateway/src/main/java/com/ieltspath/apigateway/security/SecurityConfig.java](../../infra/api-gateway/src/main/java/com/ieltspath/apigateway/security/SecurityConfig.java)
- [infra/api-gateway/src/main/java/com/ieltspath/apigateway/security/TokenRevocationWebFilter.java](../../infra/api-gateway/src/main/java/com/ieltspath/apigateway/security/TokenRevocationWebFilter.java)
- [infra/api-gateway/src/test/java/com/ieltspath/apigateway/RedisTimeoutConfigTest.java](../../infra/api-gateway/src/test/java/com/ieltspath/apigateway/RedisTimeoutConfigTest.java)
- [infra/api-gateway/src/test/java/com/ieltspath/apigateway/filter/CorrelationIdFilterTest.java](../../infra/api-gateway/src/test/java/com/ieltspath/apigateway/filter/CorrelationIdFilterTest.java)
- [infra/api-gateway/src/test/java/com/ieltspath/apigateway/ratelimit/ClientRateLimitGatewayFilterFactoryTest.java](../../infra/api-gateway/src/test/java/com/ieltspath/apigateway/ratelimit/ClientRateLimitGatewayFilterFactoryTest.java)
- [infra/api-gateway/src/test/java/com/ieltspath/apigateway/ratelimit/RedisRateLimitOutageTest.java](../../infra/api-gateway/src/test/java/com/ieltspath/apigateway/ratelimit/RedisRateLimitOutageTest.java)
- [infra/api-gateway/src/test/java/com/ieltspath/apigateway/security/UnauthorizedResponseCorsTest.java](../../infra/api-gateway/src/test/java/com/ieltspath/apigateway/security/UnauthorizedResponseCorsTest.java)
- [infra/config-server/config-repo/api-gateway.yaml](../../infra/config-server/config-repo/api-gateway.yaml)
- [infra/config-server/config-repo/user-service.yaml](../../infra/config-server/config-repo/user-service.yaml)
- [plans/reports/gateway-integration-fixes-verification.md](../../plans/reports/gateway-integration-fixes-verification.md)
- [services/community-service/src/main/java/com/ieltspath/community/api/exception/GlobalExceptionHandler.java](../../services/community-service/src/main/java/com/ieltspath/community/api/exception/GlobalExceptionHandler.java)
- [services/community-service/src/test/java/com/ieltspath/community/api/exception/HttpRequestErrorHandlingTest.java](../../services/community-service/src/test/java/com/ieltspath/community/api/exception/HttpRequestErrorHandlingTest.java)
- [services/library-service/src/main/java/com/ieltspath/library/api/exception/GlobalExceptionHandler.java](../../services/library-service/src/main/java/com/ieltspath/library/api/exception/GlobalExceptionHandler.java)
- [services/library-service/src/test/java/com/ieltspath/library/api/exception/HttpRequestErrorHandlingTest.java](../../services/library-service/src/test/java/com/ieltspath/library/api/exception/HttpRequestErrorHandlingTest.java)
- [services/user-service/src/main/java/com/ieltspath/user/api/exception/GlobalExceptionHandler.java](../../services/user-service/src/main/java/com/ieltspath/user/api/exception/GlobalExceptionHandler.java)
- [services/user-service/src/test/java/com/ieltspath/user/api/exception/GlobalExceptionHandlerTest.java](../../services/user-service/src/test/java/com/ieltspath/user/api/exception/GlobalExceptionHandlerTest.java)
- [services/user-service/src/test/java/com/ieltspath/user/api/exception/HttpRequestErrorHandlingTest.java](../../services/user-service/src/test/java/com/ieltspath/user/api/exception/HttpRequestErrorHandlingTest.java)
- [services/user-service/src/test/java/com/ieltspath/user/api/exception/UserErrorResponseTest.java](../../services/user-service/src/test/java/com/ieltspath/user/api/exception/UserErrorResponseTest.java)
- [services/user-service/src/test/java/com/ieltspath/user/infrastructure/adapter/RedisLoginAttemptLimiterOutageTest.java](../../services/user-service/src/test/java/com/ieltspath/user/infrastructure/adapter/RedisLoginAttemptLimiterOutageTest.java)
