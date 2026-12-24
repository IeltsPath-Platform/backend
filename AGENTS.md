# AGENTS.md - Quy tắc bắt buộc cho AI Agent

- Phiên bản: 2.3
- Cập nhật bổ sung: 2026-12-10 — mua hồi tim/bảo vệ streak lưu intent và kết quả bền, gửi lại không cấp quyền lợi lần nữa; lỗi Learning có thêm `message` cùng nội dung `detail` (§3.8).
- Cập nhật bổ sung: 2026-12-10 — phí point, thế hệ gửi giáo viên, tự hủy/hết hạn hàng chung LESSON/PRACTICE và giữ ghi âm sau đóng bài (§3.8).
- Cập nhật bổ sung: 2026-12-10 — trắc nghiệm KP Writing ghi mastery ngoài khối bài tập lesson; không sinh bài ôn thường từ câu sai, không backfill (§3.8).
- Cập nhật lần cuối: 2026-12-11 (hợp đồng search quản trị và common-search); 2026-12-05 (learning không giữ transaction hay khóa khi gọi service khác: `RemoteReads`, `RemoteCallGuard` ở mặc định FAIL của compose local); 2026-12-02 (báo cáo kết quả AI ở §3.8; sửa mô tả Mentor chữa essay: có thay bằng chứng Writing); 2026-11-27 (thêm `shared/common-test`: đóng Spring context sau mỗi lớp test; CI chia 4 job song song); 2026-11-26 (Learning topic catalog Redis cache; job dọn outbox chỉ xóa dòng đã phát quá `retention-days`, giữ pending và lỗi); 2026-11-18 (luật thang bài ôn, chẩn đoán dò ngược, giỏ ôn và nguồn điểm `ReviewReevaluation`; placement chia ba kho đề và cho làm lại, bỏ luật "chỉ làm một lần" ở §3.8); 2026-11-14 (bài ôn tiêu chí Writing ôn KP của mã lỗi gặp nhiều nhất); 2026-11-13 (khối `judgments` khi chấm Writing chỉ dùng KP của đề, `kpj3`); 2026-11-12 (ngoại lệ `chartFacts`: học viên nhận phát biểu đúng cho câu số liệu viết sai); 2026-11-11 (ghi chú gamification học từ vựng mobile ở §3.8; thêm common-llm); 2026-11-02 (thêm §3.9 và nhóm điều cấm "Pattern hệ thống" ở §5: resilience, outbox, idempotency, scheduler, storage; bổ sung Redis, Resilience4j, Micrometer/OpenTelemetry, Supabase vào stack và hai module shared mới); 2026-10-30 (Content gọi Library một chiều, Library không gọi Content; Notification đã có DB, listener và API; mặc định DB của config-repo là `localhost:5440`); 2026-10-26 (bốn queue thông báo chấm bài của Notification dùng helper trong `common-events`; 2026-10-19 bổ sung `common-events`); dữ kiện khác giữ mốc kiểm 2026-10-07 sau course path, placement recommendation và course gate
- Dự án: `IELTSPath` (Maven coordinates: `com.ieltspath:code-base:1.0-SNAPSHOT`)
- Kiến trúc chi tiết (sơ đồ, flow, data ownership, quyết định): [`docs/system-architecture.md`](docs/system-architecture.md)

**Thứ tự ưu tiên:** `.sdd/global/constitution.md` (invariant cấp dự án, LOCKED) → file này (quy tắc vận hành cho agent;
các `CLAUDE.md` chỉ bổ sung ngữ cảnh chạy, không đặt quy tắc riêng) → tài liệu mô tả. `.sdd/global/system-architecture.md` và `.sdd/constraints/global.md` là baseline 2026-09-18, lỗi thời về
messaging, dịch vụ học (AI Learning Python cũ đã bị xóa) và danh sách service; khi lệch về dữ kiện thì code, file này và `docs/system-architecture.md` đúng.

## 1. Tổng quan dự án

`IELTSPath` là backend microservices cho nền tảng học IELTS. Repository không phải đặc tả sản phẩm hoàn chỉnh; không
suy diễn khả năng nghiệp vụ ngoài các module dưới đây.

| Module | Trách nhiệm |
| --- | --- |
| `infra/config-server`, `infra/eureka-server` | Cấu hình tập trung (`config-repo/`), service registry. |
| `infra/api-gateway` | Ingress WebFlux: xác thực external JWT, ký internal JWT, routing, CORS. |
| `shared/common-security` | Thư viện security servlet dùng chung (internal JWT, `CanonicalRoles`, `CurrentUserProvider`); không deploy độc lập. |
| `shared/common-search` | JSON danh sách quản trị, kiểm tra tham số, chuẩn hóa từ khóa và cursor ký theo người gọi/bộ lọc; không chứa SQL, Spring component hoặc quyền nghiệp vụ. Contract: `docs/contracts/admin-search-v1.md`. |
| `shared/common-events` | Thư viện tên exchange/routing key/header, record payload và helper `MessageRetry`/`RetryTopology`/`DeadLetterParking`/`UserDeletedMessageHandler` dùng chung; không deploy độc lập. |
| `shared/common-storage` | Thư viện lưu object dùng chung (`ObjectStorage`, client Supabase Storage, `ObjectKeys`, `UploadPolicy`); không deploy độc lập; service tự cấu hình bucket. |
| `shared/common-resilience` | Thư viện `ResilientCall` (circuit breaker, retry, bulkhead bằng Resilience4j) cho lời gọi HTTP đồng bộ giữa service và tới LLM; không deploy độc lập. |
| `shared/common-llm` | Client OpenAI-compatible dùng chung cho Learning, Assessment và Content; luật model, lỗi an toàn, metric thời gian/token; không chứa prompt hay parser nghiệp vụ. |
| `shared/common-grading` | Chấm câu trắc nghiệm và điền từ theo answer-spec v1 (`AnswerSpecGrader`, `ErrorTagger`), dùng chung cho Learning và Assessment; Java thuần, không database, không gọi mạng; không chấm Writing hay Speaking. |
| `shared/common-test` | Hỗ trợ test: đóng Spring context sau mỗi lớp test, trước khi Testcontainers dừng container (đăng ký bằng `META-INF/spring.factories`); chỉ dùng ở scope `test`. |
| `shared/common-outbox` | Relay outbox dùng chung: `JdbcOutboxStore` (giành lô bằng lease), `OutboxRelay` (publish ngoài transaction, backoff, `failed_at`), `AmqpOutboxPublisher` (confirm và mandatory), job dọn dòng đã phát; cấu hình `app.outbox.*`; mỗi service khai báo bảng và định tuyến của mình; không deploy độc lập. |
| `shared/common-observability` | Thư viện `correlationId` (MDC, header HTTP, header AMQP), metric outbox và DLQ, trace context cho outbox; không deploy độc lập. |
| `services/user-service` | Tài khoản, role, auth token, hồ sơ học viên (có múi giờ). Mục tiêu học, activity và thời gian học do learning-service giữ; streak cũng vậy. |
| `services/content-service` | Curriculum: topic, knowledge point, câu hỏi, gói nội dung, asset. Khu author: soạn gói và đề cuối, tải audio, bản nháp AI (câu hỏi, bộ luyện tập), soạn course tay từ cây tri thức. Nội dung AI luôn qua bản nháp (`ai_drafts`) và người duyệt; AI không dựng course. |
| `services/library-service` | Cổng 8081, `library_db` (Compose PostgreSQL host 5440): catalog từ vựng/video và thư viện cá nhân; Gateway chuyển `/api/content/{videos,vocabulary}`, `/api/content/admin/vocabulary` và năm nhóm `/api/learning-support` tương ứng tới đây. |
| `services/assessment-service` | Làm bài, chấm objective/LLM cho essay gate và EXAMINER, kết quả; phát `AssessmentCompleted.v2`. |
| `services/access-service` | Gói, subscription, activation key, điểm. |
| `services/game-service` | Phòng game, trận, phiên chơi, WebSocket. |
| `services/community-service` | Bài viết, bình luận, reaction, kiểm duyệt. |
| `services/notification-service` | Cổng 8088, `notification_db` (Compose PostgreSQL host 5440, migration V1-V4: `notifications`, `notification_preferences`): nhận event RabbitMQ (bốn queue chấm bài `notification.grading-{requested,completed,due-soon,overdue}.v1` và `community.notifications.v1`), lưu hộp thư thông báo, tùy chọn thông báo theo loại sự kiện. Route `/api/notifications/**`. |
| `services/learning-service` | Cổng 8086, `learning_db` (Compose PostgreSQL host 5440): thứ tự topic, bài học, nộp bài, cổng mở bài, mastery theo KP, bài ôn, giao mã đề cuối, consumer `AssessmentCompleted.v2`, mục tiêu học, activity, thời gian học và streak. Route `/api/learning/**`; Gateway còn chuyển các path công khai cũ của goal, activity và study-time tới đây. |
| `services/grading-service` | Cổng 8090, `grading_db` (Compose PostgreSQL host 5440): chấm bài viết và bài nói bằng AI cho service khác. Nhận yêu cầu `grading.writing-requested.v1` và `grading.speaking-requested.v1` qua exchange `grading.events`, tự giữ hàng đợi và thử lại, trả kết quả theo `grading.{writing,speaking}-completed.v1.<requester>`; hạn mức ngày của bài viết đếm ở đây, của Speaking luyện tập đếm ở Learning. Learning gửi bài luyện tập (bài học, bài luyện, viết tự do, luyện nói), Assessment gửi bài viết và bài nói trong bài thi. Route `/api/grading/**` chỉ có quản trị dead-letter. |
| `services/chatbot-service` | Python (uv), chưa có API: chatbot tra từ vựng và trả lời từ lý thuyết bài học, dữ liệu xuất từ migration của content và library. Không thuộc reactor Maven, Compose hay deploy; các pattern Java ở §3.9 không áp dụng. |

Mỗi business service sở hữu một database PostgreSQL riêng. Gateway chuyển nhóm activity tới user-service;
không còn route tổng quát `/api/learning-support/**`.

## 2. Tech Stack - Bắt buộc tuân thủ

Chỉ dùng công nghệ đã có trong repository. Không thêm framework, thư viện lớn, database, công nghệ messaging, thành
phần hạ tầng hoặc architectural pattern mới nếu chưa được phê duyệt rõ ràng.

| Khu vực | Công nghệ đã được xác minh |
| --- | --- |
| Java build | Java 21; Maven multi-module (23 module trong reactor: 3 infra, 10 shared, 10 business); Maven Compiler Plugin 3.14.0; Surefire 3.5.3 ở module đã cấu hình. |
| Java framework | Spring Boot 3.5.14; Spring Cloud 2025.0.0 (Config, Netflix Eureka, Gateway Server WebFlux + Reactor). |
| Persistence (Java) | Spring Data JPA, Hibernate, PostgreSQL JDBC, Flyway (chạy khi service khởi động). |
| Bảo mật | Spring Security, OAuth2 Resource Server, Nimbus JWT, HMAC-SHA256 JWT, BCrypt. |
| Messaging | RabbitMQ 3.13; Spring AMQP (`spring-boot-starter-amqp`): assessment phát, learning-service nhận. |
| Realtime | Spring WebSocket (game-service). |
| Redis | Redis 7: rate limit ở Gateway, giới hạn đăng nhập, ticket WebSocket của game, pub/sub đẩy realtime (kênh không bền). |
| Resilience | Resilience4j 2.4.0, chỉ dùng qua `common-resilience` (`ResilientCall`). |
| Quan sát | Micrometer, Micrometer Tracing + OpenTelemetry qua `common-observability`; Prometheus, Loki, Tempo, Alloy, Grafana là stack tùy chọn (`docker-compose.observability.yml`, profile `observability`). |
| Lưu file | Supabase Storage qua `common-storage`. |
| Shared code | `common-security` auto-configuration; `common-events` (tên/hình dạng event, helper retry AMQP); MapStruct 1.6.3; Lombok 1.18.46. |
| API docs | springdoc-openapi 2.8.17 (duyệt 2026-10-02): `webmvc-api` ở user/access/assessment/learning, `webflux-ui` ở Gateway gom Swagger UI; chỉ route luồng chính, không `/internal/**`. |
| Kiểm thử | JUnit Jupiter, Spring Boot Test, Mockito, Spring Security Test, Testcontainers PostgreSQL. |
| Container | Docker Compose, `postgres:15-alpine`, `rabbitmq:3.13-management-alpine`, Eclipse Temurin 21. |
| CI | GitHub Actions `.github/workflows/ci.yml`: mỗi PR và push vào `main` chạy `mvn -B -ntp verify` trên 4 job song song `content`, `learning`, `assessment-library-community`, `others` (`others` gồm mọi module còn lại, kể cả module mới; JDK 21, Testcontainers trên Docker của runner), một job kiểm tra khai báo test và `docker compose config --quiet` với `.env` giả. Mỗi service là một repo riêng (git submodule trong `services/`) có CI riêng gọi `service-ci.yml` của repo này; cách sửa một service ở `README.md`. `images.yml` build image lên GHCR; `deploy.yml` chạy tay qua SSH trong environment `production` (xem `docs/deployment.md`). |

Repository **chưa có**: frontend, file OpenAPI được track,
formatter, linter, coverage gate. Bổ sung các thành phần này là quyết định thiết kế, không phải mở rộng mặc định.

## 3. Nguyên tắc kiến trúc

Dự án dùng DDD, Clean Architecture và Microservices. Đây là ràng buộc bắt buộc, kể cả khi code hiện tại có điểm chưa
nhất quán từ trước (xem §7). Trước khi thiết kế hoặc sửa code, đối chiếu §3.9 để biết pattern bắt buộc; tự dựng
cơ chế song song với pattern đã có là vi phạm (§5).

### 3.1 Layer và hướng phụ thuộc (service Java)

```text
api -> application -> domain
infrastructure -> domain (và application/port nếu có)
config -> framework wiring
```

- `domain`: aggregate, entity, value object, domain exception, repository contract.
- `application`: command/result (query khi cần), `*UseCase`; phụ thuộc repository contract hoặc `application/port`, không
  phụ thuộc JPA repository hay adapter.
- `infrastructure`: JPA entity, Spring Data repository, MapStruct mapper, repository adapter, HTTP client, messaging.
- `api`: controller, DTO, exception handler, filter; controller gọi use case và map sang response.
- Code mới trong `domain` KHÔNG ĐƯỢC import `api`, `application`, `infrastructure`, Spring, JPA, HTTP hoặc class của gateway.
- Code mới trong `application` KHÔNG ĐƯỢC import `api` hoặc `infrastructure`.
- Infrastructure triển khai contract hướng vào trong; KHÔNG chứa business rule.
- user-service dùng `domain/repository` làm persistence contract, không có `port`; assessment, game và learning có
  `application/port` cho client/outbox/ticket/store. Giữ convention của service đang sửa.
- learning-service chia theo layer trước, module sau: `com.ieltspath.learning.<api|application|domain>.<module>.<lớp con>`
  (ví dụ `application.practice.usecase`, `domain.mastery.vo`, `api.study.controller`). Module: `curriculum`, `practice`,
  `review`, `mastery`, `writing`, `speaking`, `assessment`, `gamification`, `staff`, `study`, `shared` (cái dùng chung).
  `infrastructure` giữ nguyên theo kỹ thuật (`persistence`, `client`, `messaging`...), không chia theo module. Class mới
  đặt vào module của nghiệp vụ nó phục vụ; không tạo package `usecase`, `vo`... trực tiếp dưới layer. Hai luật ArchUnit
  chặn cạnh phụ thuộc mới nằm trên một vòng giữa các module con của `application` và của `domain`; các vòng đã có
  được đóng băng trong store, gỡ dần thay vì thêm.
- Đọc Content từ learning qua cổng hẹp theo nhóm người dùng (CurriculumContent, PracticeContent, TestPackageContent,
  KnowledgeContent, GradingContent trong pplication.shared.port); LearningContentClient chỉ ghép năm cổng đó cho
  adapter RestLearningContentClient và giữ các record. Class mới nhận cổng nó cần, không nhận LearningContentClient.

### 3.1.1 Template bắt buộc cho business service Java mới

```text
src/main/java/com/ieltspath/<service>
|-- domain         aggregate, entity, vo, event, exception, repository
|-- application    command, query, result, usecase, port, exception
|-- api            controller, dto
`-- infrastructure persistence, client, messaging, scheduler, config
```

- Khi cần service ngoài, broker, storage hoặc clock: định nghĩa `application/port`, adapter ở infrastructure.
- Tách domain aggregate khỏi JPA entity. Mỗi service mới sở hữu database và domain model riêng.
- Không tạo package `port`, `client`, `messaging`, `scheduler`, CQRS query hoặc domain event rỗng; chỉ thêm khi use case cần.

### 3.2 DDD building block

- Business validation và state transition nằm trong aggregate/value object hoặc use case phù hợp.
- Không tự tạo domain event, factory, CQRS query object hay domain service chỉ để cấu trúc trông đầy đủ/đối xứng.

### 3.3 Presentation, validation, error handling và logging

- Mapping trong controller là nguồn tham chiếu chính thức của API; contract nằm ở `docs/contracts/`.
- Request DTO dùng Bean Validation + `@Valid`; domain vẫn tự bảo vệ invariant.
- Mở rộng `GlobalExceptionHandler` → `ErrorResponse` của service thay vì trả error body tự phát.
- Giữ và forward `X-Correlation-Id`. Không log credential, token, password, nội dung hội thoại, prompt hay API key.
- Lấy danh tính bằng `CurrentUserProvider` (`common-security`); không tin header `X-User-*` do client gửi.
- **Mọi thông báo lỗi trả về client MUST là tiếng Việt có dấu.** Frontend chỉ hiện nguyên `message` của backend lên toast, nên một câu tiếng Anh ở đây là người dùng đọc thấy tiếng Anh. Áp dụng cho: tham số của `super(...)` trong exception nghiệp vụ, `IllegalArgumentException`/`IllegalStateException` mà handler chuyển thành 400/409, chuỗi cố định trong `GlobalExceptionHandler` ("Dữ liệu gửi lên không hợp lệ", không phải "Validation failed"), và `message = "…"` của Bean Validation. Viết câu cho người dùng hành động được: nói ô hay thao tác nào sai và cách sửa, không nhét UUID, tên lớp hay tên trường kỹ thuật vào câu; dữ liệu máy đọc (id, danh sách) để trong `details`.
  - Lỗi gắn với một trường hợp nghiệp vụ cần frontend xử lý riêng thì thêm `details.code` ổn định (chữ in hoa, gạch dưới); **không dùng chính mã làm `message`** (ví dụ `super("PLACEMENT_POOL_REQUIRED")`), và handler không so sánh `ex.getMessage()` để nhận ra loại lỗi.
  - Lớp chốt chặn: `buildResponse` của mọi `GlobalExceptionHandler` MUST gọi `VietnameseErrorMessages.userFacing(status, message)` (`common-security`). Câu không có chữ cái tiếng Việt bị thay bằng câu chung theo mã trạng thái và bản gốc được ghi log; đây là lưới đỡ, không phải lý do để bỏ dịch tại nguồn, vì câu chung mất nội dung cụ thể.
  - Bean Validation không đặt `message` thì lấy câu mặc định tiếng Việt từ `ValidationMessages.properties` (`common-security`); chỉ đặt `message` riêng khi câu cần nêu tên ô ("Mã kích hoạt không được để trống").
  - Test dùng `hasMessageContaining`/`jsonPath("$.message")` MUST so khớp với câu tiếng Việt. Message log nội bộ (`log.warn`, `log.error`) không thuộc quy tắc này.
  - Service mới có `GlobalExceptionHandler` mà chưa nối `VietnameseErrorMessages` là chưa xong.

### 3.4 Ranh giới bảo mật

- `user-service` phát hành external HMAC JWT; refresh token chỉ lưu dạng hash.
- `api-gateway` xác thực external JWT, route mọi service qua Eureka (`lb://`) và thay Authorization bằng internal HMAC JWT sống ngắn cho các path trong `internal-jwt-paths`. Gateway dùng `SecurityWebFilterChain` riêng; không áp servlet auto-configuration cho Gateway.
- Service servlet dùng `CommonSecurityAutoConfiguration` để xác thực internal token (issuer đúng, subject UUID, có expiry,
  role thuộc `CanonicalRoles.ALL`: `ADMIN`, `CUSTOMER`, `CONTENT_AUTHOR`, `EXAMINER`, `SALES_STAFF`). Claim và role
  constant quản lý tập trung trong `common-security`.
- Khóa Supabase (`SUPABASE_SECRET_KEY`) bỏ qua RLS: chỉ nằm trong `.env` (gitignored), chỉ service bật `app.storage.enabled` mới nhận biến này qua config-repo. Đây là quy ước và cấu hình, **không** phải kiểm soát kỹ thuật: mọi service import `.env` gốc. Xoay khóa: tạo khóa mới → cập nhật `.env` → khởi động lại các service dùng storage (khóa gắn vào `RestClient` khi tạo bean, `refresh` không áp lại) → thu hồi khóa cũ.
- `EXTERNAL_JWT_SECRET` và `GATEWAY_INTERNAL_JWT_SECRET` tách biệt, Base64, ≥ 32 byte. Không bao giờ chép giá trị thật vào
  code, tài liệu, test, log hoặc commit.

### 3.5 Ranh giới microservice

- Mỗi service sở hữu bounded context và database; không đọc/ghi database hay dùng chung JPA entity của service khác.
- Gọi đồng bộ service-to-service bằng HTTP tới endpoint nội bộ hoặc public của service đích, kèm bearer của request và
  `X-Correlation-Id` (như assessment → content, content → library, game → library/content, learning → content/access/user/assessment).
  Learning gọi user-service chỉ để đọc múi giờ học (`/internal/users/{id}/study-timezone`; lỗi thì dùng múi giờ đã lưu
  lần gần nhất, rồi `Asia/Ho_Chi_Minh`) và tên hiển thị (`/internal/users/display-names`; lỗi thì bảng league vẫn trả, thiếu tên).
  Learning gọi assessment để xác minh bài thi thuộc về người học khi mở phiên học (`/api/assessments/me/statistics/study-context`).
- Lời gọi đồng bộ giữa các service phải một chiều: hai service không được gọi HTTP lẫn nhau, trực tiếp hay qua service thứ ba.
  Client HTTP mới phải ghi vào bảng "Đồng bộ (HTTP)" của `docs/system-architecture.md`, và URL đích khai báo trong
  `infra/config-server/config-repo/<service>.yaml` bằng biến `<TÊN>_SERVICE_URL`. `ServiceDependencyGraphTest`
  (`infra/api-gateway`) dựng đồ thị từ các biến đó và fail khi có vòng; nó không thấy lời gọi không khai báo ở config-repo
  và không tính event. Cần dữ liệu của service đang gọi mình thì nhận qua event hoặc để bên kia đẩy sang, đừng thêm cạnh ngược.
- Bất đồng bộ qua transactional outbox + RabbitMQ; event có version trong tên và contract ở `docs/contracts/`. Consumer
  phải idempotent và có retry/dead-letter (xem consumer của learning-service). Learning không thưởng point; point hoàn cho lượt chấm AI
  đi qua bảng `reward_grants` (outbox) rồi exchange `learning.points` sang access, không gọi HTTP cộng điểm
  (contract C6 trong `plans/261017-1931-mastery-practice-and-progress/reports/work-split.md`, `gamification-v1.md`).
- `shared/` chỉ chứa technical concern dùng chung; không chuyển entity hay use case nghiệp vụ vào đó. Ngoại lệ duy nhất
  (duyệt 2026-12-24): `common-grading` giữ luật chấm câu trắc nghiệm và điền từ, để luyện tập và bài thi luôn chấm như nhau;
  module này chỉ có hàm tính thuần, không Spring, không database, không gọi mạng. `common-events`
  chỉ chứa tên và hình dạng event dùng chung cùng helper AMQP, không có logic nghiệp vụ. Đổi tên exchange/routing key
  hoặc hình dạng payload phải sửa module và contract tương ứng trong `docs/contracts/` cùng lúc.
- Service consumer sở hữu và khai báo queue, retry queue và DLQ, kể cả tên của chúng (ví dụ `community.events.retry`,
  `community.events.dlx`, `community.notifications.v1.dlq` của Notification). `common-events` không chứa các tên này,
  trừ bốn queue chấm bài nêu ngay dưới.
- `MessageRetry` và `RetryTopology` dùng cho hai queue grant (`access.points-grant`, `learning.points-grant-settled`;
  tên queue và cấu hình bean nằm ở service sở hữu) và bốn queue chấm bài của Notification
  `notification.grading-{requested,completed,due-soon,overdue}.v1` (tên nằm trong các lớp
  `Grading{Requested,Completed,DueSoon,Overdue}Topology` của `common-events`). Ngoại lệ: bốn queue chấm bài được khai báo
  ở cả Assessment lẫn Notification từ cùng các lớp đó, và cả hai luôn dùng `AssessmentMessaging.EXCHANGE`, để thông báo
  không mất khi Notification chưa từng khởi động. Ba queue của `assessment.grading-expiry.v1`
  (`notification.grading-expiry.v1` ở Notification, `access.grading-expiry-refund.v1` ở Access, `learning.grading-expiry.v1` ở
  Learning; `GradingExpiry{,Refund,Learning}Topology`, `docs/contracts/grading-expiry-v1.md`) cũng được Assessment khai báo cùng
  consumer để thông báo, lượt chấm hoàn lại và việc thu hồi "đã xong" của block viết không mất.
  Consumer assessment của Learning và consumer Community của Notification
  vẫn giữ retry/topology riêng; không dùng hai helper này. Đổi tên queue hoặc payload của bốn queue chấm bài phải sửa
  `common-events` và contract tương ứng (`docs/contracts/grading-*-v1.md`) cùng lúc.
- Chưa có API version prefix. Giữ path tương thích; đánh giá mọi consumer trước khi đổi API, event hoặc JWT claim contract.
- Gateway chỉ chứa routing, security, CORS, filter, observability; KHÔNG chứa business logic.

### 3.6 Configuration và runtime

- Bootstrap setting ở `src/main/resources/application.y(a)ml` của module; runtime setting ở
  `infra/config-server/config-repo/<service>.yaml` (+ `application.yaml` dùng chung). Không lặp setting Eureka client toàn cục.
- Gateway và mọi service Java nghiệp vụ import `.env` ở root (`optional:file:../../.env[.properties]`; config-server và
  eureka-server thì không); Compose cũng nội suy file này. `.env` không commit. Root chỉ có một
  `docker-compose.yml`: PostgreSQL chạy ở host port 5440 với database riêng cho mỗi service, RabbitMQ, hạ tầng Spring,
  và các service đã triển khai. Các biến bắt buộc là `POSTGRES_PASSWORD`, `REDIS_PASSWORD`, `RABBITMQ_USERNAME`, `RABBITMQ_PASSWORD`,
  `EXTERNAL_JWT_SECRET`, `GATEWAY_INTERNAL_JWT_SECRET`; có thể override cổng bằng `MVP_POSTGRES_PORT`,
  `RABBITMQ_HOST_PORT`, `MVP_RABBITMQ_UI_PORT`, `MVP_GATEWAY_PORT`, `MVP_EUREKA_PORT`.
- Essay của mọi bài thi (đầu vào, chủ đề, cuối khóa, official practice, thi thử) do Grading chấm: Assessment gửi mỗi essay một yêu cầu
  `grading.writing-requested.v1` (requester `assessment`) và nhận trả lời qua hàng đợi `assessment.writing-grading.completed.v1`. Assessment chỉ giữ band và
  nhận xét ngắn; Learning nghe cùng yêu cầu và trả lời đó, giữ bản chi tiết trong `test_essay_grades` để học viên đọc. Assessment không có client LLM, hạn mức
  hay biến `ASSESSMENT_LLM_*`; Grading đếm hạn mức ngày (20, Premium 40), trừ essay thi thử. Essay không chấm được (lỗi, hết hạn mức, đề thiếu dữ liệu, dài quá
  20.000 ký tự) chuyển sang bài độc lập nguồn `TEST` trong hàng chung cho thi chủ đề/đề luyện; thi cuối luôn gửi giáo viên, AI chỉ xem trước.
  Thi chủ đề/đề luyện phát kết quả tạm rồi một version đủ, giữ `completedAt`; thi đầu vào vẫn ra kết quả thiếu Writing; yêu cầu im lặng quá
  `assessment.essay-grading.stuck-after` (10 phút) được gửi lại tối đa `resend-limit` (2) lần với cùng mã yêu cầu rồi chuyển giám khảo.
  `AssessmentCompleted.v2` đánh dấu essay đã gửi AI bằng `essay_sent_to_ai`, vì bản sao của Learning có thể tới sau kết quả. Không ghi essay/prompt vào log.
- `ASSESSMENT_GRADING_SERVICE_WRITING_ENABLED=false` đưa essay bài thi về bộ chấm cũ của Learning qua `EssayGradingRequested.v1` và
  `EssayGradingCompleted.v1` (thử tối đa 4 lần, hạn mức đếm trong Learning); essay đã gửi vẫn nhận trả lời từ nơi đã nhận nó. Chạy Assessment trên host mà
  không có Grading thì đặt biến này là `false`. Triển khai Grading và Learning trước Assessment.
- Bài viết luyện tập đi: Learning lưu `GRADING` → `GradingServiceJob` trừ lượt ngày, ghi `writing_grading_requests` và outbox trong một transaction → Grading chấm →
  `WritingGradingCompletedListener` ghi điểm đúng một lần cho mỗi yêu cầu. Không có trả lời thì gửi lại sau 5 phút (cùng mã), báo hỏng và trả lượt sau 15 phút.
  `LEARNING_GRADING_SERVICE_WRITING_ENABLED=false` để Learning tự chấm lại; bài đã gửi vẫn chờ kết quả từ Grading. Chạy Learning trên host mà không có Grading thì đặt biến này là `false`.
- Speaking của thi đầu vào và thi thử do Grading chấm: khi nộp, Assessment gửi mọi bản thu của lượt thi trong một yêu cầu
  `grading.speaking-requested.v1` (requester `assessment`) và nhận trả lời qua `assessment.speaking-grading.completed.v1`. Trả lời đầu tiên được giữ;
  quá hạn (10 phút, thi thử theo `ASSESSMENT_MOCK_SPEAKING_TIMEOUT_SECONDS`) là lỗi `TIMEOUT`. Learning nghe cùng yêu cầu và trả lời, giữ bản chi tiết trong
  `placement_speaking_jobs` để học viên đọc. `ASSESSMENT_GRADING_SERVICE_SPEAKING_ENABLED=false` đưa về bộ chấm cũ của Learning qua
  `SpeakingGradingRequested.v1`; bài đã gửi vẫn nhận trả lời từ nơi đã nhận nó.
- Speaking luyện tập: bài nộp `QUEUED` → `SpeakingGradingServiceJob` trừ lượt ngày, ghi `speaking_grading_requests` và outbox trong một transaction → Grading
  chấm → `SpeakingGradeCompletedListener` ghi điểm đúng một lần. Không có trả lời thì gửi lại sau 5 phút (cùng mã), báo hỏng và trả lượt sau 30 phút.
  `LEARNING_GRADING_SERVICE_SPEAKING_ENABLED=false` để Learning tự chấm lại. Khi công tắc bật, Learning không biết Grading có khóa Azure hay chưa: thiếu khóa thì
  Grading trả lời `NOT_CONFIGURED` cho từng bài. Chạy Learning hoặc Assessment trên host mà không có Grading thì đặt biến của service đó là `false`.
- Grading đọc bản thu từ Supabase (`SUPABASE_URL`, `SUPABASE_SECRET_KEY`, bucket `GRADING_SPEAKING_BUCKET`) và phân tích bằng Azure Speech (`GRADING_SPEECH_{KEY,REGION,LOCALE}`);
  biến không đặt thì dùng `LEARNING_SPEECH_*` và `LEARNING_SPEAKING_BUCKET`. Không ghi lời nói của học viên vào log.
- Grading dùng `GRADING_LLM_{BASE_URL,API_KEY,MODEL,REASONING_EFFORT}`; biến nào không đặt thì dùng `LEARNING_LLM_*` tương ứng. Luật chấm đọc cùng
  các biến `LEARNING_WRITING_*` với Learning, để hai bên cho cùng band khi cả hai còn chấm được.
- Content sinh bản nháp bằng OpenAI-compatible LLM qua `CONTENT_LLM_BASE_URL`, `CONTENT_LLM_API_KEY`,
  `CONTENT_LLM_MODEL` (khóa chỉ ở `.env` không commit; biến nào không đặt thì dùng giá trị `LEARNING_LLM_*` tương ứng,
  nên một cấu hình mô hình đủ cho cả hai service). Thiếu cấu hình thì bản nháp `FAILED` với `NOT_CONFIGURED`, service
  vẫn chạy. Nhóm `content.ai.*` (số bản nháp mỗi lượt, thời gian coi là treo, `daily-limit`, `max-items-per-request`,
  `quota-zone`). Tải
  audio của author cần `SUPABASE_URL`/`SUPABASE_SECRET_KEY` và `CONTENT_MEDIA_BUCKET`, thiếu thì trả 503. Assessment đọc
  tên giám khảo từ user-service qua `assessment.user.base-url` (`USER_SERVICE_URL`).
- Mọi nội dung AI sinh ra (câu hỏi, bộ luyện tập) chỉ là bản nháp: người duyệt chọn rồi mới tạo nội dung `DRAFT` thường, còn phải
  xuất bản như mọi nội dung khác; không có đường nào từ bản nháp tới học viên. Nội dung nhập từ Excel đi qua cùng luật.
- Chạy local bằng container: `docker compose up -d --build` khởi chạy PostgreSQL, RabbitMQ, Config Server, Eureka,
  Gateway và các service đã triển khai; Flyway của từng service tạo schema/seed trong database riêng. Để chạy Java từ
  IDE, dùng `docker compose up -d postgres rabbitmq` rồi trỏ các `*_DB_URL` tới `localhost:${MVP_POSTGRES_PORT:-5440}/<service>_db`; thứ tự service trên host là Config Server → Eureka → Gateway → business service.
  User/access ghi 18 tài khoản test (mỗi role, mỗi trạng thái học viên; mật khẩu công khai) trừ khi `DEMO_DATA_ENABLED=false`;
  mặc định bật, production tắt. Cùng biến này bật 40 học viên mẫu không đăng nhập được và dữ liệu mẫu của learning,
  library, community, notification. Danh sách ở `docs/local-development.md`.
  Game chọn snapshot `VOCABULARY` từ library và `GRAMMAR` từ content; trong Compose các base URL trỏ theo tên service.
  Chi tiết: `docs/local-development.md`, `docs/system-architecture.md` §7.
- Nhóm cấu hình nghiệp vụ: `learning.mastery.*` (ngưỡng mastery, lịch ôn; Admin ghi đè ở `learning_rule_configs`),
  `learning.flags.*` (ngưỡng cờ bất thường), `content.ai.*` (bản nháp AI và hạn mức của khu author), `learning.writing.*` (hạn mức chấm essay), `learning.free-practice.*`
  (số gói dự trữ cho bài ôn), `learning.gamification.*` (múi giờ mặc định, XP, tim, nhiệm vụ), `learning.rewards.*` (gửi
  point hoàn sang access, relay chạy mỗi 5 giây), `learning.snapshots.*` (bản chụp tuần/tháng, giữ 12 tuần/36 tháng), `learning.league.*` (chốt
  tuần), `learning.user.base-url` (gọi user-service), `assessment.qa.*` (tỷ lệ lấy mẫu QA
  Mentor). Trọng số và ngưỡng điểm khóa nằm trong DB (`course_score_configs`), không trong yaml. Chính sách dùng AI:
  `docs/ai-policy.md`.
- `learning.error-trap.*` configures the optional parent review generated when a trap child enters `PRIORITY` and its
  response limit. Trap evidence uses source `error_trap` at weight 0.3; it does not consume the MP-1.0 practice-answer
  limit. Evidence writes resolve error-code-to-child mappings from Learning's local catalog and must not make an HTTP
  request to Content. Content lookup for learner-facing `name` and `fixHint` happens after grading and is best-effort.
- `Dockerfile.spring-service` build module Maven theo `MODULE_PATH`; Config Server có Dockerfile riêng.

### 3.7 Hiệu năng persistence, N+1 và độ phức tạp

- Giữ fetch plan tường minh theo nhu cầu response (ví dụ `@EntityGraph(attributePaths = "roles")` ở `UserJpaRepository`);
  không đổi toàn cục sang `EAGER` để che lazy loading hay N+1.
- Trước khi thêm endpoint đọc collection/relation, xác định dữ liệu response cần và tạo query có fetch plan/projection tương ứng.
- TUYỆT ĐỐI KHÔNG gọi repository, external client hoặc lazy relation trong vòng lặp; gom key, query theo tập, ghép bằng `Map`/`Set`.
- `findAll()` không phân trang là baseline cũ; endpoint danh sách mới phải phân trang/giới hạn, filter/sort ở database.
- Request path với dữ liệu biến thiên: ưu tiên O(n)/O(n log n); O(n^2) chỉ khi cận nhỏ được chứng minh và giải thích gần code.
- Query phức tạp: thêm/cập nhật integration test Testcontainers và review SQL. Chưa có query-count gate tự động.

### 3.8 Learning Service

- Trạng thái nằm trong aggregate (`LessonProgress`, `LearnerCurriculum`, `ReviewItem`, `TopicTestAssignment`,
  `WritingSubmission`); thay đổi trạng thái qua method của aggregate rồi lưu bằng `domain/repository`, adapter JDBC
  không chứa luật. Khóa, replay theo `requestId`, hạn mức LLM là port ở `application/port`.
- Bằng chứng học lưu theo user ở `kp_evidence` (kèm `question_version_id` khi có câu hỏi). Công thức mặc định là
  `MasteryCalculator` (port `compute_mastery` của DeepTutor v1.6.9, Apache-2.0; giữ comment ghi nguồn và giá trị test gốc):
  5 kết quả gần nhất, không giảm theo thời gian; nó vẫn là giá trị dự phòng trong code (test chạy trên nó) và chọn lại được
  bằng `LEARNING_MASTERY_POLICY=DEEPTUTOR`. Công thức mặc định của Config Server từ 2026-10-18 là MP-1.0
  (`Mp1MasteryCalculator`, `learning.mastery.policy=MP1`): cửa sổ 8 bằng chứng, tối đa 3 bài luyện, trọng số nguồn, giảm theo tuổi (half-life 30
  ngày), cùng câu trong 7 ngày tính một lần, tier `INSUFFICIENT` khi chưa đủ dữ liệu, biên đệm 0.03 khi đổi tier. Điểm
  MP-1.0 giảm theo thời gian qua `MasteryDecayJob`. Đổi công thức phải chạy rebuild cho mọi hồ sơ.
- Error trap evidence is a separate `error_trap` source with weight 0.3 and a profile per child KP. Main parent error is
  the weakest child with enough MP-1.0 data (stable error-code tie-break). Trap children are nested under parents in the
  learner report/tree only after evidence; exclude child KPs from parent-only rollups, availability, and progression.
- Skill của lesson suy ra từ câu hỏi trong các block; lesson có thể chứa nhiều skill. Khóa lesson, review và Practice
  được áp theo từng skill; bài học hoàn thành theo các block bắt buộc, Practice phải đạt riêng cho từng skill có yêu cầu.
  Block viết (essay, mọi task) cũng bắt buộc: xong khi block có bài chấm xong (đạt hay không) hoặc bài gửi thẳng giám khảo mà
  yêu cầu giám khảo đã được lưu; review huỷ hoặc hết hạn mà không còn bài nào khác giữ block thì block và hoàn thành bài bị thu
  hồi. Một luật duy nhất (`LessonCompletion`) dùng cho nộp trắc nghiệm, chấm essay, gửi giám khảo, thu hồi, mở bài và
  `/complete`; Content đọc trước transaction (`lesson-writing-v1.md`).
- Thứ tự topic theo user từ Content `topic-sequence`, không LLM/goal; mỗi course là một chuỗi chung mọi skill. Placement
  không bắt buộc: mọi course luôn mở; band chỉ gợi ý course và không đổi trạng thái topic. Đề placement chia theo ba
  kho (`BAND_0_3`, `BAND_3_5`, `BAND_5_9`, trần band 3.0/5.0/9.0) và học viên làm lại được: Learning cho tối đa 3
  assignment trong mỗi 24 giờ trượt (assignment chưa hoàn thành có thể release, không tính vào hạn mức), Assessment độc
  lập giới hạn 3 lượt placement đã bắt đầu trong mỗi 24 giờ trượt (vượt thì `429 PLACEMENT_LIMIT_REACHED`); kết quả mới
  nhất thay band cũ (`docs/contracts/placement-retake-v1.md`). Lesson sau chỉ mở khi mọi lesson trước đã hoàn thành **và** Practice của chúng đã đạt
  (`403 PRACTICE_REQUIRED` + `lessonIds`); bài ôn còn chờ của lesson trước chặn lesson sau bất kể skill
  (`403 REVIEW_REQUIRED`). Bài ôn chặn quay lại lý thuyết sau set trượt thứ nhất và thứ ba; set thứ ba dùng lý do
  `REPEATED_FAIL`. Trượt set thứ hai mở chẩn đoán dò ngược ở lần GET bài ôn kế tiếp, không mở trong lúc nộp. Mỗi bài ôn gốc
  chỉ có một phiên chẩn đoán; bài ôn sinh từ chẩn đoán không bị chẩn đoán lại. GET bài ôn có thể giao set, tự hoàn tất bước
  lý thuyết không còn nội dung, đánh dấu `SKIPPED` khi không còn gói chưa xem, hoặc mở phiên chẩn đoán. `diagnosticSessionId`
  là null khi phiên kết thúc mà không có probe. Phiên chẩn đoán chỉ được bỏ qua sau khi đã có ít nhất một probe `ANSWERED`;
  probe `SKIPPED` hoặc `NO_SET` là chưa biết, không được tính là KP hổng; probe không có set không ghi nhận gì (bảng `content_gap_signals` giữ nguyên, không ai ghi hay đọc).
  Khi mở chẩn đoán, lỗi Content trả 503 và không giao set; không có KP tiên quyết thì phiên kết luận `NO_PREREQUISITES`
  không có probe. Bài ôn `DIAGNOSTIC` cho KP không thuộc bài học trả lý thuyết rỗng (`NO_LESSON`) và bỏ qua bước đó.
  Số set trượt được đếm từ `review_sets` sau mốc `review_items.failures_counted_from` (mốc null nghĩa là đếm toàn bộ);
  nâng bài ôn lên chặn lại đặt mốc mới, không xóa lịch sử. Sau N set trượt (`learning.review.unblock-after-failed-sets`,
  mặc định 4 và tối thiểu 4), bài ôn chuyển thành không chặn nhưng vẫn `PENDING`, vào giỏ ôn với lý do `UNBLOCKED`;
  lesson sau, Practice và thi topic được mở. Nếu không chặn, bài ôn chỉ có một set: đạt thì `DONE`, trượt thì `SKIPPED`.
  Bài ôn chỉ `SKIPPED` do hết gói khi không còn package chưa xem. Bài ôn **chặn** (`blocking = true`) vẫn chặn Practice
  và thi topic của cùng skill; bài ôn **tùy chọn** không chặn.
  Practice tự do không tạo bài ôn chặn; bằng chứng lỗi bẫy có thể tạo bài ôn tùy chọn `ERROR_PATTERN` khi KP cha thành
  `PRIORITY`. Practice test tự do không ghi bằng chứng; bài luyện Practice thuộc lesson/course thì ghi bằng chứng như luật
  trên. Thi cuối course không chặn tiến độ topic hay course khác.
  `LessonAccessGate` và use case trong `services/learning-service/src/main/java/com/ieltspath/learning/` quyết định cổng
  bài; trạng thái topic suy ra khi đọc. `GET /topics/{id}/lessons` của topic `LOCKED` vẫn trả danh sách bài, mọi bài
  `LOCKED` (để xem trước lộ trình); mở bài của topic đó vẫn `403 TOPIC_LOCKED`.
- Điểm và kết quả khóa: lần thi topic test đầu tiên (điểm nào cũng được) hoàn tất topic (`COMPLETED` dưới 70%, `PASSED`
  từ 70%) và mở topic sau; course test mở khi mọi topic đã thi. Course test quyết định khóa như topic test: đạt từ 70% thì
  `PASSED`, dưới 70% thì `REMEDIATION`, được thi lại ngay, bài ôn là tự nguyện; điểm tổng có trọng số (Process, giữa khóa, cuối khóa;
  Admin chỉnh ở `course_score_configs`) vẫn được tính và lưu làm điểm thành phần, không quyết định đạt khóa (`CourseScoreCalculator`, `CourseOutcomeService`; contract `docs/contracts/course-score-v1.md`).
- Chẩn đoán dò ngược: sau set trượt thứ hai hoặc khi hết package, GET bài ôn kế tiếp chuẩn bị và mở phiên cho KP tiên
  quyết (tối đa 3 tầng, 6 probe). Phiên chỉ được chẩn đoán một lần trên mỗi bài ôn gốc; KP gốc chỉ nhận bài ôn chặn
  `DIAGNOSTIC` khi có kết luận tìm thấy KP hổng, và bài ôn gốc chờ các bài đó (`PrerequisiteDiagnosis`, `DiagnosticFlow`).
  Bỏ qua cần ít nhất một probe đã trả lời; `SKIPPED`/`NO_SET` là kết quả chưa biết. Không có KP tiên quyết thì lưu phiên
  `NO_PREREQUISITES` không probe và không đưa `diagnosticSessionId` vào response bài ôn. Replay probe trả response đã lưu trước khi gọi Content.
- Mastery theo KP: `kp_mastery_profiles` ghi cùng transaction với bằng chứng (`MasteryProfileUpdater`), ba mức
  `PRIORITY`/`CONSOLIDATE`/`MAINTAIN` và hạn ôn; Admin đổi ngưỡng ở `learning_rule_configs` và chạy lại nền.
  `ReviewReevaluation` dùng điểm mastery lưu trong hồ sơ này theo `learning.mastery.policy`; `GET /api/learning/mastery`
  tiếp tục dùng `MasteryCalculator` (SRS FT-26). `MasteryDecayJob` đánh dấu KP từng đủ dữ liệu nhưng decay xuống
  `INSUFFICIENT` bằng `decayed_from_tier`; chỉ ghi từ lúc triển khai, không backfill. Giỏ ôn có tối đa 10 KP decay cũ nhất.
  Mọi câu trả lời ghi một dòng vào `question_attempt_events` (thời gian, mã lỗi). Báo cáo `GET /api/learning/report`.
- Khu quản trị: cờ bất thường (`learner_flags`, `FlagDetector` chạy sau commit, transaction riêng), hàng việc của giám khảo
  (`work_items`, chỉ được ghi nơi phát sinh, hiện là báo cáo kết quả AI; mở danh sách chỉ đọc, không còn đồng bộ bài ôn khắc phục hay cờ bất thường vào hàng việc; không còn hàng việc của content author, thống kê câu hay chất lượng cây; `learning-staff-area-v1.md`).
- Essay: sửa và nộp lại essay lesson tối đa 3 lần, chỉ từ bản mới nhất (`essay-revision-v1.md`); học viên có tín dụng
  nhờ Mentor chữa essay lesson/Practice đã chấm (`human-review-v1.md`): kết quả của giám khảo thay bằng chứng Writing do AI ghi
  (`lesson_writing`, `practice_set`) cho KP tiêu chí và KP của đề, dựng lại hồ sơ mastery và đóng bài ôn tùy chọn
  `WRITING_CRITERION` của KP đạt; không đổi cổng bài học hay Practice đã đạt. Writing dài gửi tối đa 4 KP hợp lệ theo thứ tự
  đề qua `promptSnapshot.taskPoints`; giáo viên đánh đủ PASS/FAIL, band tiêu chí thắng khi trùng KP. KP còn lại dùng đạt/trượt
  cả bài khi có `passBand`. KP trượt được đánh rõ (cả checklist SHORT) tạo bài ôn viết ngắn theo availability và luật nâng/đóng
  đang có. Kết quả mới ghi mọi KP ngay khi giáo viên chấm; `human_review_outcomes.question_points_applied` ngăn nộp bộ luyện
  ghi lại evidence. Kết quả đã áp từ trước giữ hành vi cũ; viết tự do và bài không được tính không ghi tiến độ hay tạo bài ôn.
- Luật đếm bài viết: mỗi đề viết (`questionId` của Content, mọi version của câu hỏi là một đề) chỉ lần chấm thành công đầu tiên
  của học viên ghi bằng chứng, ở mọi đường (essay lesson, essay Practice, essay bài kiểm tra do AI chấm, giám khảo chấm essay lesson/Practice; essay của
  bài MOCK/QUIZ chỉ có giám khảo chấm không ghi bằng chứng Writing và không chiếm đề); "đầu tiên" là bài chấm
  xong trước và `FAILED` không bao giờ tính. Bài sửa, bài viết lại, làm lại Practice, thi lại và giám khảo chấm bài khác của cùng
  đề vẫn được chấm và nhận xét nhưng không ghi bằng chứng; giám khảo chấm đúng bài đang được tính thì thay bằng chứng AI của bài
  đó, còn khi đề chưa có bài nào được tính thì bài đó trở thành bài được tính. Bảng `writing_counted_prompts` (một dòng mỗi học
  viên và đề) giữ bài được tính; báo cáo AI sai (lỗi `SCORE`) được chấp nhận trên bài đó thì bỏ bằng chứng và xoá dòng để bài sau
  được tính. Bằng chứng bài viết mang `question_version_id`. Essay bài kiểm tra do Learning chấm nhận ra đề qua question version
  của bài thi (Content không gửi `questionId` cho Learning ở đường này). Bài viết mới bắt buộc có `questionId` (thiếu thì
  `503 ESSAY_PROMPT_UNIDENTIFIED`); bài cũ không có `questionId` không bao giờ được tính.
- Bằng chứng essay (lesson và Practice): mỗi tiêu chí rubric (TA/TR, CC, LR, GRA) là một bằng chứng riêng cho KP tiêu
  chí được ánh xạ (`DEMO_WRITING_CRITERION_*`, bảng `writing_criterion_knowledge_points` ở Content), đúng khi band tiêu chí
  >= `passBand`. Khối `judgments` trong prompt chỉ chứa KP gắn với đề (`question_knowledge_points`, tối đa 4, theo thứ tự của
  đề; KP mà catalog không tra được thì bỏ khỏi prompt) và được đánh giá cùng band trong đúng một request LLM (`kpj3`, file
  `essay-kp-judgment-v3.txt`); đề không có KP thì không có khối `judgments` và `judgmentVersion` null. Không còn dùng KP con theo tiêu chí
  (`subKnowledgePoints`) khi dựng prompt; dữ liệu và API cũ giữ nguyên để đọc bài `kpj2`. Chỉ `PASS`/`FAIL` có excerpt
  nguyên văn mới được nhận (trừ mục checklist viết ngắn `FAIL` vì thiếu hẳn nội dung: không có gì để trích, giữ `FAIL` khi có lý do). KP của đề có judgment `PASS` ghi đúng, `FAIL` ghi sai; `NOT_ASSESSED`, hoặc KP không có trong
  prompt (bị bỏ, hoặc vượt 4), nhận đạt/trượt của cả bài như trước. Correction có error type gắn đúng KP của đề có thể hạ
  `PASS` xuống `NOT_ASSESSED` hoặc nâng `NOT_ASSESSED` thành `FAIL`. KP tiêu chí thắng nếu cùng ID; judgment của KP đề thắng
  kết quả cả bài. KP của mã lỗi trong correction không tạo bằng chứng. Bài `kpj2` cũ đi theo luật cũ (KP con theo tiêu chí).
  Judgment của KP đề nằm ở trường `taskKnowledgePointJudgments` của grade (không thuộc tiêu chí nào; `criteria[].knowledgePointJudgments`
  luôn rỗng với bài `kpj3`); bài cũ đọc thành `[]`. `judgments` thiếu/sai thì giữ band hợp lệ, KP `NOT_ASSESSED` trừ `FAIL` từ correction
  đã kiểm tra. Hai phần đến từ cùng output AI; đối chiếu correction là luật application. `EssayKnowledgeJudge` không dùng
  LLM/clock; catalog Content được lấy qua supplier do grader cung cấp, tối đa một lần mỗi lần chấm, và chỉ khi đề có KP.
  Không có call sửa JSON hay HTTP retry tự động cho 429/503; JSON/band sai là `INVALID_GRADE`, không thu points. Timeout chung
  `learning.writing.grading-timeout-seconds` mặc định 20 giây, không còn timeout/skip riêng cho judgment; quota một lượt.
  `promptVersion` vẫn `+tplv1`/`+tplv2`/`+tplv3` cho template band (rubric luôn là bản `ACTIVE` lúc chấm, không còn ghim phiên bản); `judgmentVersion=kpj3` ở JSON lưu bất cứ khi nào prompt có
  khối `judgments`, kể cả khi mô hình không trả mảng. API không phát `judgmentVersion`. Luyện tập tự do (`PT-WRITING-*`, kho đề
  `SubmitFreeWritingUseCase`) cũng nhận judgments và gợi ý học nhưng **không ghi mastery**.
  Event essay vẫn một dòng cho KP của đề, `error_code` là mã lỗi gặp nhiều nhất. Bằng chứng tiêu chí và KP con của essay
  Practice không được XP mốc. Essay lesson/Practice tính evidence có thể tạo bài ôn tùy chọn `WRITING_CRITERION` cho tiêu chí
  rớt (mặc định tối đa 2, `learning.writing.criterion-review-limit`): tiêu chí rớt quyết định có bài ôn, còn nội dung ôn là KP của mã lỗi
  gặp nhiều nhất thuộc tiêu chí đó (đếm từ corrections không phải `SUGGESTION`, hòa thì `severity` cao hơn rồi mã A→Z), dự phòng là KP tiêu
  chí; `review_items.criterion_knowledge_point_id` giữ KP tiêu chí để Mentor nâng/đóng đúng bài ôn. Không tạo cho bài viết tự do hay revision; KP của đề có judgment `FAIL` (checklist SHORT hoặc judgment KP, không có band) cũng là điểm yếu và tạo được bài ôn như tiêu chí rớt.
  Bài ôn `WRITING_CRITERION` là **viết ngắn**, không phải trắc nghiệm: bộ luyện là gói `PRACTICE_SET` một câu `ESSAY` `task: SHORT`
  (`PS-WR-*`); Learning gửi `minQuestions=1` + `shortWritingOnly=true` cho search/availability (Content cần hỗ trợ cờ này,
  `learning-content-internal-v1.md`), chỉ chọn gói đúng một câu SHORT có `questionId`. Mở bài ôn là bước nhắc lại trước (stage
  `THEORY`, câu sai thật của học viên trích từ bài chấm gần nhất nếu có, `WritingFailureQuote`), sau đó một đề mới và một lượt
  luyện tập tự do (`PracticeAttempt` FREE) để viết qua `POST /practice-attempts/{id}/essays/...` (chỉ AI; FREE chỉ nhận essay khi
  là set đang mở của bài ôn Writing, gắn lesson của bài ôn). `POST /reviews/{id}/submissions` (answers rỗng) quyết định theo
  **bài đầu tiên được chấm** của đề: đạt → `DONE`; bài sửa không đổi kết quả. Trượt → quay lại nhắc lại; trượt đề thứ hai thì bài
  ôn chặn thành tùy chọn (tùy chọn thì `SKIPPED`); hết đề chưa xem cũng vậy. Bằng chứng của bài đầu tiên ghi một lần qua luật đếm
  (`practice_set`, event `REVIEW_SET`), không XP; evidence khóa theo essay (`LessonEvidenceReference.forWriting`) vì attempt của
  bài ôn không bao giờ nộp như một set, nên báo lỗi AI `SCORE` được chấp nhận gỡ được evidence, dựng lại mastery và trả đề
  (`AiResultEvidenceDrop`). Essay của bài ôn chỉ do AI chấm: gửi giám khảo bị từ chối `409 REVIEW_ESSAY_AI_ONLY` trước khi trừ
  lượt. Bài ôn tùy chọn mà tiêu chí yếu lại ở bài được tính khác (AI hoặc giám khảo)
  thì thành bắt buộc (`WritingCriterionReviews.promoteRepeated`, `promoteCriterionReviewsToBlocking`). Sai trắc nghiệm trên KP
  Writing không tạo bài ôn thường (`WritingObjectiveFilter`), nhưng câu đúng và sai đều ghi bằng chứng mastery ở luyện tự do,
  Practice, bài ôn (kể cả giỏ ôn), probe chẩn đoán và kết quả thi thuộc phạm vi vốn ghi mastery. Chỉ khối bài tập trong lesson
  (`lesson_exercise`) vẫn lọc bằng chứng trắc nghiệm KP Writing không phải bẫy lỗi. Không backfill hay rebuild hàng loạt;
  bằng chứng cũ giữ nguyên. Trọng số MP-1.0: thi/bài ôn/probe 1,0, luyện tập 0,6; chỉ luyện tập bị giới hạn 3 câu trong cửa sổ 8.
  Bài viết, luật đếm đề và bài ôn bẫy lỗi `ERROR_PATTERN` giữ nguyên. Bài ôn mở từ giỏ cho
  KP Writing chưa có bài ôn vẫn dùng bộ trắc nghiệm.
  Mỗi KP tiêu chí có 3 bộ luyện tự do demo (`PS-WCR-*`, V70;
  nội dung AI soạn, cần giám khảo IELTS duyệt). Kết quả chấm trả thêm `studyPoints` (KP tiêu chí yếu, KP của đề có judgment
  `FAIL`, đặt sau các gợi ý tiêu chí và trước `focus` của LLM, không có `criterionCode`/`band`; rồi `focus` của LLM), tính một
  lần lúc chấm và lưu trong JSON bài chấm; bài cũ trả mảng rỗng.
- Luyện tự do theo KP (`POST /knowledge-points/{id}/free-practice`) không bao giờ chặn đường học: trượt không sinh bài
  ôn chặn và không khóa gì; mỗi KP luôn giữ lại `learning.free-practice.reserve` gói chưa xem cho bài ôn
  (`free-practice-v1.md`). Bằng chứng luyện tự do là bằng chứng luyện tập (trọng số và trần 3 bài luyện của MP-1.0).
- Học từ vựng trên mobile (library-service) có XP, streak (có freeze) và tim riêng, tách khỏi gamification của Learning theo plan `261106-2330-mobile-vocabulary-study`. Đây là ngoại lệ có chủ đích: "nguồn duy nhất cho thưởng" ở trên chỉ nói về web, và hai chuỗi streak có thể khác nhau.
- Gamification (`gamification-v1.md`): XP chỉ ở lần nộp đầu, đáp án trên trần ngày là XP bóng (không tính); sai câu khách
  quan trừ tim ở bài tập lesson, Practice và luyện tự do (hết tim thì `403 HEARTS_DEPLETED`, bài ôn vẫn nộp được); streak
  tính ở server từ câu trả lời thật theo múi giờ học viên và là nguồn duy nhất cho thưởng (user-service không còn streak; hồ sơ
  công khai lấy streak từ learning qua community); streak và nhiệm vụ ngày chạy trong transaction của lần nộp qua listener `BEFORE_COMMIT` trên
  `QuestionEventsAppended` (mang các câu MỚI của lần ghi, nên nộp lặp không cộng thêm); XP tuần của league và huy hiệu
  được gọi từ nơi phát sinh sự kiện, cùng transaction, và cấp đúng một lần nhờ khóa duy nhất. Mọi thưởng
  XP đi qua sổ `xp_ledger` có khóa duy nhất theo nguồn và tham chiếu; không có thưởng point, `reward_grants` chỉ còn dùng để hoàn point. Mua bằng điểm
  (hồi tim, đóng băng streak) lưu intent `PENDING` trong `gamification_purchases` trước khi gọi Access, dùng `requestId` làm
  khóa idempotent và ID lượt mua do server tạo làm tham chiếu; lưu quyền lợi cùng kết quả gốc trong một transaction.
  Gửi lại mã đã xong trả kết quả gốc, không cấp thêm tim/vật phẩm đã dùng. Retry hoặc GET trạng thái đối soát lượt đang chờ;
  thiếu điểm trả `402 INSUFFICIENT_POINTS`, Access lỗi trả `503 ACCESS_UNAVAILABLE` (chưa xác nhận thanh toán, không khẳng định
  chưa trừ điểm). Mã khác khi còn lượt đang chờ trả `409 PURCHASE_IN_PROGRESS`; mã đã dùng trước cơ chế lưu lượt mua trả
  `409 REQUEST_CONFLICT` khi Access phát hiện tham chiếu cũ; mua mới cần mã mới.
- Báo cáo: `GET /api/learning/report` có khối `skills`, `focus`, `estimatedBand` (luôn là ước tính, band kỹ năng đạt khi
  ≥ 80% KP ở band đó `MAINTAIN`) và `target` (đọc từ user-service); bản chụp tuần/tháng do `SnapshotJob` ghi và
  `progress-snapshots-v1.md` mô tả. Cờ `INACTIVE` mở bằng job hằng ngày và tự đóng khi học viên trả lời lại.
- Mọi lượt ghi của một học viên chạy trong một `@Transactional` mở đầu bằng `pg_advisory_xact_lock` theo user.
- Bài thi trong khóa: essay trống được 0, không gửi giáo viên. Giáo viên chấm nguồn `TEST` ghi comparison và QA,
  ráp `AssessmentCompleted.v2`, không phát `HumanReviewCompleted` sang Learning. Kết quả trả `awaitingExaminer` và
  `items[].examinerReview`; thi cuối chưa có kết quả trả `RESULT_PENDING_EXAMINER`, thi lại cùng đề khi còn chờ trả
  `COURSE_TEST_PENDING`. Học viên đọc band/tiêu chí/nhận xét giáo viên, không đọc điểm AI xem trước như điểm chính thức.
- Bằng chứng bài học chỉ ghi ở lần nộp đầu của mỗi khối (bài viết: chỉ bài được tính của đề, theo luật đếm ở trên); bài ôn ghi mỗi set (nộp một lần); kết quả thi ghi theo
  `(attempt_id, result_version)`, chấm lại thì thay bằng chứng của version cũ.
- Học viên không bao giờ nhận `answerSpec` hay `chartFacts` nguyên văn. Ngoại lệ có chủ đích: sau khi bài Task 1 được
  chấm, học viên nhận phát biểu đúng cho từng câu số liệu họ viết sai (`dataChecks[].expected`, một câu ngắn do model
  viết, tối đa 200 ký tự); không bao giờ trả cả bảng dữ kiện. `explanation` và transcript chỉ có sau khi đạt, **trừ**
  khối bài tập lesson (đáp án và `explanation` trả ở mọi lần nộp, đạt hay không), practice attempt, set ôn và quick-check
  của bài ôn: có ngay sau khi nộp. Essay trong practice attempt còn mang
  `sampleAnswer` (lấy từ `explanation`) ngay khi mở bài, để học viên bật xem bài mẫu trong lúc viết; essay của lesson thì
  vẫn chỉ có sau khi block đạt. Package đã nộp ở Practice hoặc đã giao trong
  bài ôn không bao giờ được giao lại làm set ôn cho chính học viên đó (hết package thì bài ôn `SKIPPED`).
- Báo cáo kết quả AI (`ai-result-report-v1.md`): học viên báo cáo một kết quả AI chấm (Writing, Speaking, essay và
  Speaking của bài thi), mỗi kết quả một lần, tối đa `learning.ai-result-report.daily-limit` (5) báo cáo trong 24 giờ trượt và chỉ kết
  quả chấm trong `max-age-days` (30) ngày. Giám khảo xử lý qua hàng việc (`work_items` loại `AI_RESULT_REPORT`, chỉ đóng bằng
  quyết định). Ghi nhận phải chọn lỗi: `SCORE` thì bỏ bằng chứng của đúng kết quả đó, dựng lại mastery, bài ôn tùy chọn sinh từ
  nó thành `CANCELLED` (không tính là đã làm hay bỏ qua), bài ôn `PRACTICE` chặn của đúng câu đó thành không chặn; `FEEDBACK`
  không đổi bằng chứng hay bài ôn. Cả hai hoàn đúng `point_cost` qua `reward_grants` lý do `AI_GRADING_REFUND` (Premium và bài
  thi không trừ nên không hoàn). Không bao giờ đổi band, điểm thi, topic đã hoàn tất, điểm khóa, band placement, XP, streak,
  nhiệm vụ hay Practice đã đạt. Báo cáo mới ghi `AiResultReportCreated.v1`, quyết định ghi `AiResultReportResolved.v1` vào outbox của Learning
  (`placement_speaking_outbox`). Mỗi báo cáo lưu hạn phản hồi `due_at` = lúc gửi + `response-hours` (72); quá hạn chỉ để
  nhắc, không tự quyết định. Notification gửi email tổng hợp mỗi giờ cho mọi giám khảo đang hoạt động (danh sách id từ
  user-service `/internal/users/examiner-ids`); chỉ còn báo cáo quá hạn thì nhắc tối đa một lần mỗi ngày.
- Thi thử IELTS (`docs/contracts/mock-exam-v1.md`): một đề `MOCK_TEST` làm đủ Listening → Reading → Writing → Speaking, mỗi kỹ năng
  một đồng hồ do Assessment giữ (hạn server, nộp một phần là nộp cả kỹ năng, không mở lại kỹ năng đã khóa, grace 10 giây, lịch
  quét 15 giây). Learning điều phối: Free trả `learning.mock-exam.free-point-cost` (12) điểm trước khi vào thi, Premium không trả;
  giới hạn lượt bắt đầu trong 24 giờ do Assessment giữ (Free 1, Premium 3), một học viên chỉ một lượt đang mở. Đề gắn
  `required_feature_key` chỉ Premium làm được. Listening/Reading chấm khớp đáp án; Writing và Speaking do AI chấm khi nộp, essay chưa
  kịp nộp thì chấm bản nháp đã lưu, và không ghi bằng chứng mastery. Kỹ năng đã nộp mà không chấm được thì kết quả `partial`
  (không band tổng): hệ thống gửi giáo viên miễn phí qua hàng chung, không tạo intent credit, không hoàn point, lượt 24 giờ
  vẫn tính. Chỉ khi còn kỹ năng thiếu điểm mà không gửi giáo viên được (ví dụ `RECORDING_UNAVAILABLE`) mới đặt `refundable`
  để Learning hoàn phí qua `AI_GRADING_REFUND` và trả lượt; event MOCK dùng `partial = refundable`. `NO_SPEECH` tính band 0,
  không gửi, không hoàn. Kết quả giáo viên giữ cờ hoàn phí, trả nhận xét từng bài và không phát thêm event sang Learning. Essay của thi
  thử không tính vào hạn mức essay mỗi ngày. Sau khi có kết quả, học viên Premium nhờ examiner chấm lại Writing (1 credit mỗi
  essay) hoặc Speaking (1 credit) trong 7 ngày, qua đúng hàng chờ chấm người (source `MOCK`); chấm xong ghi phiên bản kết quả
  mới với band của examiner và tính lại band tổng. Examiner MOCK lưu intent/generation bền trước khi trừ credit (Assessment V43),
  đối soát creation/refund qua service identity ngoài transaction; Access V23 terminal close chặn consume trễ sau hoàn.
  Không báo đã hoàn credit khi `refundPending` còn true; không đổi hành vi key human review lesson/practice.
- Consumer không gọi HTTP; ACK sau khi transaction commit; vi phạm contract hoặc hết lượt thử → DLQ.
- Tác vụ LLM cho học viên phải có hạn mức theo ngày; Writing và Speaking áp dụng quota riêng cho Premium và không trừ điểm khi Premium được xác nhận. Writing bài luyện trả lượt đã lấy đúng một lần khi không lưu được điểm, kể cả điểm không hợp lệ hoặc claim bị bỏ dở. Gửi giáo viên sau lỗi hệ thống dùng hạn mức chung Writing/Speaking: 2 bài/ngày, Premium 4, theo múi giờ hạn mức Writing; mất point bằng một lần AI chấm (Premium không mất), không trừ credit. Hàng chung nguồn LESSON/PRACTICE hoàn point khi hết hạn 96 giờ hoặc học viên hủy mà chưa ai chấm; hạn mức ngày vẫn tính, bài về lỗi và gửi lại bằng thế hệ mới với khóa trừ/hoàn point riêng. TEST/MOCK, bài tự chọn giáo viên giữ luật cũ. Ghi âm Speaking sau mỗi lần đóng giữ tới mốc muộn hơn giữa tạo bài + 90 ngày và đóng bài + 96 giờ (cấu hình được). Viết tự do dài gửi giáo viên bỏ taskPoints, bài lesson/course/bộ luyện giữ KP. Essay bài thi do Learning chấm (`EssayGradingJob`) có hạn mức riêng kind `ASSESSMENT_ESSAY` (20 mỗi ngày, Premium 40, không trừ điểm), thử lại tối đa 4 lần với khoảng cách tăng gấp đôi từ 30 giây, và trả lại lượt khi lần chấm không ra điểm.
### 3.9 Pattern hệ thống: bắt buộc áp dụng

Mỗi thay đổi thuộc các tình huống dưới đây PHẢI dùng pattern đã có và đúng thư viện dùng chung; không tự dựng cơ chế
song song. Bảng tổng hợp và lý do ở `README.md` (mục "Các Pattern Hệ Thống Dùng"), chi tiết ở `docs/system-architecture.md`.
Gặp code cũ lệch pattern: giữ nguyên hành vi, không sửa lây trong task không liên quan, ghi vào mô tả PR.

| Khi bạn... | PHẢI | Chi tiết |
| --- | --- | --- |
| Gọi HTTP sang service khác hoặc LLM | LLM đi qua `common-llm` (vẫn dùng `ResilientCall`); HTTP khác bọc trong `ResilientCall.call(target, CallKind, ...)` của `common-resilience`: `target` là tên service đích (LLM là `llm`); `READ` và `IDEMPOTENT_WRITE` được retry một lần, `WRITE` không retry; bắt `DownstreamUnavailableException` rồi đổi về contract lỗi của service gọi; chạy ngoài transaction và ngoài khóa (learning: đọc trước khi mở transaction; khi chỉ biết cần sau khi luật DB đã chạy thì dùng `RemoteReads`: dừng, đọc ngoài transaction, chạy lại luật; việc tùy chọn cần Content như bài ôn lỗi bẫy hay bài ôn tiêu chí làm sau commit trong transaction ngắn) | `docs/system-architecture.md` §3 |
| Phát event | Ghi bảng outbox cùng transaction với dữ liệu; relay là `common-outbox` (`app.outbox.*`), không tự viết relay mới: giành lô bằng lease, publish ngoài transaction và khóa với publisher confirm, backoff `2^n` giây trần 1 giờ, tối đa 12 lần rồi `failed_at` (giữ lại); service chỉ khai báo `OutboxStore` (bảng) và `OutboxPublisher` (định tuyến); bảng outbox có `correlation_id`, `trace_context`, `failed_at`, `next_attempt_at`; job dọn chỉ xóa dòng đã phát quá `retention-days`, giữ dòng chưa phát, `failed_at` và `NOT_RELAYED`; tên exchange, routing key, payload nằm ở `common-events`, tên có version, contract ở `docs/contracts/`; đổi hình dạng event đã có cần duyệt (§5) | §3.5 |
| Thêm consumer | Idempotent theo khóa tự nhiên (`eventId` hoặc `(attempt, result_version)`); lỗi tạm đi retry queue có TTL qua `MessageRetry`, chỉ ack bản gốc sau khi broker đã xác nhận bản retry (template phải bật `publisher-confirm-type: correlated`, `MessageRetry` báo lỗi khi khởi động nếu thiếu), lỗi contract hoặc hết lượt vào DLQ qua `DeadLetterParking` (ack thủ công); service consumer sở hữu queue, retry queue, DLQ; chỉ ack sau khi ghi xong; mẫu là consumer của learning-service | §3.5 |
| Trừ hoặc cộng điểm, cấp quyền (Premium), mở khóa trả phí | Bắt buộc `Idempotency-Key` hoặc khóa ổn định tương đương (như submission ID); lưu khóa cùng thông tin để phát hiện dùng lại khác payload trong cùng transaction với tác động: cùng khóa và payload trả kết quả cũ, khác payload trả `409`. Cần gọi service khác sau khi ghi thì ghi intent `PENDING` trước rồi đối soát (reconcile) | `docs/saga-course-unlock-and-human-grading.md`, `docs/contracts/subscription-granted-v1.md` |
| Thêm `@Scheduled` hoặc job nền | An toàn khi nhiều instance cùng chạy: claim hàng bằng `FOR UPDATE SKIP LOCKED`, hoặc advisory lock, hoặc thao tác lặp an toàn; HTTP và LLM chạy ngoài khóa và transaction; thêm một dòng vào bảng "Scheduler và nhiều instance" | `docs/system-architecture.md` |
| Ghi dữ liệu học của một học viên (learning-service) | Transaction mở đầu bằng `pg_advisory_xact_lock` theo user | §3.8 |
| Learning display-only topic-sequence cache | Use `TopicCatalog`, versioned Redis keys, and a 60-second TTL; on miss/error read Content. Never cache entitlement, price, quota, progress, or signed URL decisions; state/access paths read Content directly | `docs/system-architecture.md` §9 |
| Thêm route hoặc endpoint công khai ở Gateway | Gán tier rate limit (`auth`, `login`, `auth-refresh`, `upload`, `ai`, `default`) trong `config-repo/api-gateway.yaml`; route thuộc tier `auth`, `login` hoặc `auth-refresh` thì cập nhật `AuthRouteConsistencyTest` | `docs/system-architecture.md` §9 |
| Lưu hoặc phát file | Dùng `ObjectStorage`, `ObjectKeys`, `UploadPolicy` của `common-storage`; bucket theo bảng trong tài liệu kiến trúc; file trả phí phát bằng URL ký ngắn hạn, không lưu URL ký vào DB hoặc log | `docs/system-architecture.md` §3 |
| Log, metric, trace | Giữ `X-Correlation-Id` (filter và client customizer của `common-observability`); id đi qua header, không qua payload event; metric dùng Micrometer; trace context của event lưu ở cột `trace_context` | §3.3 |
| Thêm thư viện dùng chung | Module `shared/common-*` đăng ký bằng `AutoConfiguration.imports`, chỉ chứa technical concern. Ngoại lệ: `common-test` chỉ dùng ở scope `test`, đăng ký `TestExecutionListener` bằng `META-INF/spring.factories`; `common-grading` là hàm tính thuần, không có auto-configuration | §3.5 |
| Đổi hợp đồng HTTP hoặc event | Sửa `docs/contracts/` trong cùng PR với code | §3.3, §3.5 |

## 4. Quy tắc đặt tên file và cấu trúc dự án

```text
shared/common-security/                 thư viện security dùng chung
shared/common-events/                   tên/hình dạng event và helper retry AMQP dùng chung; không deploy độc lập
shared/common-storage/                  thư viện lưu object dùng chung (Supabase Storage)
shared/common-test/                     hỗ trợ test dùng chung; chỉ dùng ở scope test
infra/{api-gateway,config-server,eureka-server}/
infra/config-server/config-repo/        YAML runtime tập trung
services/<name>-service/                service Java: src/main/java/com/ieltspath/<package>/{api,application,domain,infrastructure}
                                        (package bỏ gạch nối, ví dụ library; user-service có thêm config/)
                                        + src/main/resources/db/migration/
docs/contracts/                         contract HTTP/SSE/event
docker-compose.yml                      stack local (database, broker và service đã triển khai)
```

Khi không có convention cụ thể, theo code lân cận trong cùng module.

| Thành phần | Convention |
| --- | --- |
| Java package / type | `com.ieltspath.<module>` viết thường; type PascalCase, một public type mỗi file. |
| Aggregate, VO | `domain/aggregate/<Name>.java`, `domain/vo/<Name>.java` (record hoặc enum). |
| Use case | `application/usecase/<Verb><Noun>UseCase.java`, `application/command/...Command.java`, `application/result/...Result.java`. |
| Repository | `domain/repository/<Name>Repository.java`; adapter `<Name>RepositoryAdapter` ở `infrastructure/adapter` hoặc `infrastructure/persistence` theo service. |
| JPA | `*JpaEntity`, `*JpaRepository`, `*Mapper`, `*Specifications` trong `infrastructure/persistence`. |
| HTTP API | `*Controller`, `*Request`, `*Response`, `GlobalExceptionHandler`. |
| Spring config | `*Config`, `*Properties`, `*AutoConfiguration`. |
| Test Java | Mirror package dưới `src/test/java`, lớp `*Test`. |
| Migration | `V{number}__{description}.sql` (Flyway), version tăng dần. |
| Service/artifact | kebab-case, ví dụ `user-service`. |

## 5. Các pattern bị cấm

### Kiến trúc

- TUYỆT ĐỐI KHÔNG đặt core business rule, persistence access hoặc cross-service call trong controller hoặc gateway filter.
- TUYỆT ĐỐI KHÔNG để domain phụ thuộc HTTP, Spring, JPA, adapter, Gateway hoặc service khác.
- TUYỆT ĐỐI KHÔNG bỏ qua use case để gọi thẳng JPA repository từ `api`.
- TUYỆT ĐỐI KHÔNG tạo entity, table hoặc repository dùng chung giữa bounded context; không truy cập database service khác.
- TUYỆT ĐỐI KHÔNG đổi architecture boundary, public route, event contract, JWT claim hoặc canonical role khi chưa được duyệt.
- TUYỆT ĐỐI KHÔNG đưa `third_party/` vào build, Dockerfile, compose hay classpath của service. Comment ghi nguồn của code
  port (`MasteryCalculator`) là được phép và phải giữ.

### Pattern hệ thống

- TUYỆT ĐỐI KHÔNG gọi HTTP sang service khác hoặc LLM mà không qua `ResilientCall`; không tự dựng retry, circuit breaker hay bulkhead song song.
- TUYỆT ĐỐI KHÔNG giữ transaction hoặc khóa (advisory, row) khi gọi HTTP hoặc LLM.
- TUYỆT ĐỐI KHÔNG phát event bằng `RabbitTemplate` ngay trong use case; ghi outbox cùng transaction rồi để relay publish.
- TUYỆT ĐỐI KHÔNG viết consumer không idempotent, nuốt exception hoặc ack trước khi ghi xong.
- TUYỆT ĐỐI KHÔNG làm thao tác trừ/cộng điểm, cấp quyền hoặc mở khóa trả phí mà không có `Idempotency-Key` hoặc khóa ổn định tương đương.
- TUYỆT ĐỐI KHÔNG thêm `@Scheduled` giả định chỉ một instance chạy.
- TUYỆT ĐỐI KHÔNG gọi Supabase Storage trực tiếp ngoài `common-storage`, và không lưu hoặc log URL ký.
- TUYỆT ĐỐI KHÔNG tạo bảng outbox thiếu `correlation_id` và `trace_context`.
- TUYỆT ĐỐI KHÔNG đổi hành vi pattern dùng chung (`ResilientCall`, `MessageRetry`, `RetryTopology`, outbox relay, rate limit Gateway) như side effect của task chỉ liên quan một service.

### Bảo mật

- TUYỆT ĐỐI KHÔNG commit, hardcode, log, expose hoặc ghi giá trị secret vào tài liệu.
- TUYỆT ĐỐI KHÔNG coi raw identity header là danh tính đã xác thực.
- TUYỆT ĐỐI KHÔNG dùng external JWT secret làm internal JWT secret.
- TUYỆT ĐỐI KHÔNG thêm giá trị dự phòng cho secret trong config-repo. Giá trị cũ trong lịch sử git coi là đã lộ; production phải dùng secret mới.
- TUYỆT ĐỐI KHÔNG tắt JWT validation, method authorization hoặc request validation để feature chạy hay test pass.
- TUYỆT ĐỐI KHÔNG thêm role ngoài `CanonicalRoles.ALL` khi chưa review.
- TUYỆT ĐỐI KHÔNG log nội dung hội thoại, câu trả lời, prompt hay API key của LLM; log chỉ mang id, loại event, mã lỗi.

### Database và API

- TUYỆT ĐỐI KHÔNG sửa, xóa hoặc rewrite migration đã áp dụng; thay đổi schema bằng migration mới.
- TUYỆT ĐỐI KHÔNG destructive schema/data change khi chưa được phê duyệt rõ ràng.
- TUYỆT ĐỐI KHÔNG trả thông báo lỗi tiếng Anh hoặc không dấu cho client (xem 3.3), và không dùng mã lỗi làm `message`.
- TUYỆT ĐỐI KHÔNG expose JPA entity làm request/response DTO.
- TUYỆT ĐỐI KHÔNG âm thầm đổi HTTP status, response schema, HTTP method hoặc inter-service/event contract.
- TUYỆT ĐỐI KHÔNG filter, sort, phân trang tập không giới hạn trong bộ nhớ sau `findAll()`; không tạo N+1.

### Độ phức tạp thuật toán

- TUYỆT ĐỐI KHÔNG đưa O(n^2), sort lặp hoặc lookup tuyến tính lặp vào request path chỉ vì dữ liệu test nhỏ.
- TUYỆT ĐỐI KHÔNG tối ưu bằng cách đổi fetch type toàn cục sang `EAGER`.

### Dependency, test và delivery

- TUYỆT ĐỐI KHÔNG thêm dependency chỉ để tránh tự viết một hành vi nhỏ.
- TUYỆT ĐỐI KHÔNG sửa Docker, config tập trung hoặc shared security như side effect của task chỉ liên quan một service.
- TUYỆT ĐỐI KHÔNG để test gọi LLM thật; dùng `MockRestServiceServer`, `LlmClient` giả hoặc stub OpenAI-compatible cục bộ.
- TUYỆT ĐỐI KHÔNG commit `.env`, credential, build output, bytecode (`__pycache__/`, `*.pyc`) hoặc `graphify-out/`.

## 6. Quy trình phát triển và kiểm chứng

1. Đọc file này, `README.md` và README/config của module bị ảnh hưởng trước khi sửa code.
2. Giữ thay đổi trong đúng bounded context. Chỉ sửa `common-security`, Gateway, Config Server hoặc Docker khi contract thật sự cần.
   Đối chiếu thay đổi với §3.9; mô tả PR nêu pattern đã áp dụng, hoặc lý do nếu lệch.
3. Khi `graphify-out/graph.json` tồn tại, định hướng bằng Graphify trước khi đọc nhiều source (graph đã loại `third_party/`
   và `*.md`). Tên trùng nhau thì dùng dạng `path::Symbol`.

```powershell
graphify query "<câu hỏi về codebase>"
graphify explain "<symbol>"
graphify path "<symbol A>" "<symbol B>"
graphify affected "<symbol thay đổi>"   # node bị ảnh hưởng khi đổi symbol
graphify update .                       # sau khi sửa code; thêm --force khi số node giảm có chủ đích
```

   Chỉ đọc `graphify-out/GRAPH_REPORT.md` khi query/explain/path chưa đủ. Chỉ chạy full build `graphify .` khi graph chưa
   có, bị lỗi hoặc được yêu cầu. Không tự cài Graphify; không commit `.graphify-tools/` hay `graphify-out/`.

4. Thêm test tập trung vào layer bị ảnh hưởng: Mockito cho use case, `@WebMvcTest` cho controller/security, Testcontainers
   cho persistence (cần Docker). Service có Spring test phải khai báo `shared/common-test` ở scope `test`; context bị đóng sau mỗi lớp test nên test không được dựa vào context của lớp khác.
5. Chạy lệnh hẹp nhất trước, mở rộng khi shared contract thay đổi:

```powershell
mvn -q -pl shared/common-security test
mvn -q -pl shared/common-events test
mvn -q -pl shared/common-storage test                # contract test với Supabase thật chỉ chạy khi có STORAGE_CONTRACT_*
mvn -q -pl infra/api-gateway test
mvn -q -pl services/<name>-service -am -Dtest=ArchitectureTest -Dsurefire.failIfNoSpecifiedTests=false test
mvn -q -pl services/<name>-service -am test      # -am build kèm các module shared cần thiết
mvn -q compile -DskipTests                        # cả reactor; không dùng clean khi service đang chạy từ IDE
docker compose config --quiet
```

Kiểm tra kiến trúc (ArchUnit): bảy luật layer và pattern (gồm luật application và domain không dùng JDBC hay `EntityManager`), vi phạm cũ nằm trong `src/test/resources/archunit_store`.
Chỉ vi phạm mới làm đỏ. Không tự tạo hay cập nhật store khi chạy thường; xem `archunit.properties` của từng service.
Learning có thêm hai luật không vòng giữa module con của `application` và `domain` (mỗi cạnh trên một vòng là một vi phạm đóng băng).

Không kiểm tĩnh được: HTTP/LLM có nằm ngoài transaction và khóa không, ResilientCall có bọc mọi lời gọi không, URL HTTP cụ thể.
Lúc chạy, `RemoteCallGuard` của learning bọc các client thật (`Rest*`): lời gọi trong lúc có transaction được đếm ở `learning.remote_call.in_transaction{target,operation}`, và ném lỗi khi `learning.remote-call-guard=FAIL` (mặc định của test và của `docker-compose.yml` local; config-repo mặc định `COUNT`). Test dùng Content giả nên guard không thấy lời gọi Content.

   Build boot jar để chạy (`package`) thì dùng `mvn clean package`: `target/classes` cũ còn class của code đã xóa
   (ví dụ catalog từ vựng chuyển sang library) và làm service không khởi động.

   Learning Service dùng `mvn -q -pl services/learning-service -am test`. Test context và Flyway chạy với
   Testcontainers PostgreSQL; thiếu Docker thì báo rõ test bị skip.

6. Chỉ build/chạy Docker khi daemon khả dụng: `docker compose up -d --build <service...>`, `docker compose ps`.
7. Không tuyên bố check nào đã chạy (CI, lint, coverage, contract test) khi chúng chưa tồn tại hoặc chưa thực sự chạy.
8. Review PR: client HTTP mới nào trỏ tới service đã gọi ngược lại mình thì người viết phải giải thích trong mô tả PR (xem §3.5).
   Reviewer cũng đối chiếu §3.9: thiếu pattern bắt buộc là lý do chặn merge.
9. Commit theo conventional commit; không nhắc việc dùng AI/agent để viết code, số phase hay mã plan trong commit, code
   comment, tên test hay migration (comment ghi nguồn port DeepTutor là chuyện khác và bắt buộc).

## 7. Điểm chưa nhất quán và nội dung cần làm rõ

Danh sách đầy đủ: [`docs/system-architecture.md` §11](docs/system-architecture.md#11-điểm-chưa-nhất-quán-đã-biết).
Những điểm ảnh hưởng trực tiếp tới quy tắc:

- Use case Java mang `@Service`/`@Transactional` của Spring. Code mới vẫn giữ `application` không phụ thuộc `api`/
  `infrastructure` và không đưa dependency dạng này vào `domain`.
- `CONTENT_SERVICE_URL` của game mặc định `http://content-service:8082` trong config-repo; khi chạy game trên host,
  đặt `http://localhost:8082`. `LIBRARY_SERVICE_URL` đã mặc định `http://localhost:8081`.
- Content và game không còn bảng outbox (đã xóa). User, access, assessment, community, library, grading (`outbox_events`) và learning (`placement_speaking_outbox`) phát event qua relay dùng chung `common-outbox` và dọn dòng đã phát sau 30 ngày (grading 7 ngày); lỗi và dòng chưa phát được giữ. `reward_grants` của learning không phải outbox một lần (gửi rồi chờ Access trả lời, gửi lại sau 5 phút) nên giữ `RewardGrantRelayJob` riêng. `placement_speaking_outbox` chở kết quả chấm Speaking, kết quả chấm essay, yêu cầu chấm bài luyện tập gửi Grading và hai event báo cáo kết quả AI; tên bảng giữ nguyên.
- Config-repo yêu cầu JWT, mật khẩu DB, RabbitMQ và Redis qua biến môi trường; không thêm giá trị dự phòng. Thiếu biến bắt buộc thì service không khởi động; `.env.example` chỉ chứa tên và giá trị rỗng.
- Chưa xác định: nơi lưu bản sao lưu DB ngoài VPS, tên miền production, frontend contract, API versioning. CD đã có (workflow chạy tay); chưa chạy lần nào.
