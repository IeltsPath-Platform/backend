# CLAUDE.md — IELTSPath backend

- Cập nhật bổ sung: 2026-12-11 — thêm `common-search` và đồng bộ danh sách module với reactor.
- Cập nhật lần cuối: 2026-11-27 (thêm `common-test`; CI chia 4 job song song); 2026-11-11 (thêm common-llm); 2026-11-02 (thêm hai module shared, trỏ tới pattern bắt buộc ở `AGENTS.md` §3.9, sửa trạng thái relay outbox); 2026-10-30 (Content gọi Library một chiều, Library không gọi Content; Notification đã có DB, listener và API; mặc định DB của config-repo là `localhost:5440`); 2026-10-26 (bốn queue thông báo chấm bài của Notification dùng helper trong `common-events`; 2026-10-19 bổ sung `common-events`); thay đổi URL service giữ mốc 2026-10-15; dữ kiện kiến trúc khác đã kiểm ngày 2026-10-07 sau course path, placement recommendation và course gate. Về dữ kiện, code là nguồn đúng khi tài
  liệu lệch; về quy tắc, xem thứ tự ưu tiên đầu `AGENTS.md`.
- Quy tắc bắt buộc (stack, layer, bảo mật, điều cấm, quy trình) nằm trong `AGENTS.md`, được nạp ngay dưới đây.
- Kiến trúc, flow, quyết định: `docs/system-architecture.md`.
- Pattern hệ thống phải áp dụng (resilience, outbox, idempotency, scheduler, storage…): `AGENTS.md` §3.9; bảng tổng hợp ở `README.md`.

@AGENTS.md

## 1. Hệ thống

Microservices cho nền tảng học IELTS. Client → API Gateway (8080) → service; Gateway xác thực external JWT rồi ký
internal JWT cho downstream. 10 service Java nghiệp vụ (Spring Boot, Maven reactor, Eureka `lb://`). Assessment báo kết quả
thi cho Learning Service qua outbox + RabbitMQ: exchange `assessment.events`, routing key `assessment.completed.v2`,
queue `learning.assessment-completed.v2` (có retry
và DLQ). Mỗi service sở hữu một PostgreSQL DB.

## 2. Module

Reactor gồm 23 module: 3 infra, 10 shared, 10 business. Mười module shared là thư viện, không deploy độc lập.

| Module | Ngôn ngữ | Cổng | DB (nơi chạy) | Route Gateway |
| --- | --- | --- | --- | --- |
| `infra/config-server` | Java | 8888 | — | — |
| `infra/eureka-server` | Java | 8761 | — | — |
| `infra/api-gateway` | Java (WebFlux) | 8080 | — | — |
| `shared/common-security` | Java lib | — | — | — |
| `shared/common-search` | Java lib (tham số search, JSON danh sách và cursor ký theo phạm vi) | — | — | — |
| `shared/common-events` | Java lib (tên/hình dạng event, `MessageRetry`, `RetryTopology`, `DeadLetterParking`, `UserDeletedMessageHandler`) | — | — | — |
| `shared/common-storage` | Java lib | — | — | — |
| `shared/common-llm` | Java lib (client LLM, metric thời gian/token) | — | — | — |
| `shared/common-grading` | Java lib thuần (chấm trắc nghiệm và điền từ, dùng chung cho Learning và Assessment) | — | — | — |
| `shared/common-test` | Java lib chỉ cho test (đóng Spring context sau mỗi lớp test) | — | — | — |
| `shared/common-resilience` | Java lib (`ResilientCall`: circuit breaker, retry, bulkhead) | — | — | — |
| `shared/common-outbox` | Java lib (relay outbox dùng chung: lease, backoff, publish có confirm, dọn dòng đã phát) | — | — | — |
| `shared/common-observability` | Java lib (`correlationId`, metric outbox/DLQ, trace context) | — | — | — |
| `services/user-service` | Java | 8085 | `user_db` (Compose PostgreSQL host 5440) | `/auth/**`, `/api/users/**` (trừ goal và study-time đã chuyển sang learning) |
| `services/content-service` | Java | 8082 | `content_db` (Compose PostgreSQL host 5440) | `/api/content/**` trừ ba nhóm catalog chuyển tới library |
| `services/library-service` | Java | 8081 | `library_db` (Compose PostgreSQL host 5440) | `/api/content/{videos,vocabulary}/**`, `/api/content/admin/vocabulary/**`, `/api/learning-support/{flashcards,decks,notes,video-progress}/**` |
| `services/assessment-service` | Java | 8083 | `assessment_db` (Compose PostgreSQL host 5440) | `/api/assessments/**` |
| `services/access-service` | Java | 8084 | `access_db` (Compose PostgreSQL host 5440) | `/api/access/**` |
| `services/game-service` | Java | 8087 | `game_db` (Compose PostgreSQL host 5440) | `/api/games/**`, ws `/ws/games/**` |
| `services/notification-service` | Java | 8088 | `notification_db` (Compose PostgreSQL host 5440) | `/api/notifications/**` (hộp thư, đã đọc, tùy chọn); nhận event chấm bài và Community qua RabbitMQ |
| `services/community-service` | Java | 8089 | `community_db` (Compose PostgreSQL host 5440) | `/api/community/**` |
| `services/learning-service` | Java | 8086 | `learning_db` (Compose PostgreSQL host 5440) | `/api/learning/**`, và các path công khai cũ của goal, activity, study-time (Gateway viết lại) |
| `services/grading-service` | Java | 8090 | `grading_db` (Compose PostgreSQL host 5440) | `/api/grading/**` (chỉ quản trị dead-letter); chấm bài viết và bài nói bằng AI, bài luyện tập do Learning gửi và bài thi do Assessment gửi, qua RabbitMQ |
| `services/chatbot-service` | Python (uv), không thuộc reactor Maven | — | — | — (chạy `uv run main.py`, test `uv run pytest`) |

`common-events` mã hóa exchange/routing key/header và record payload cho points, assessment, community, grading. Đổi tên hoặc
hình dạng event phải đổi module và contract tương ứng cùng lúc. Service consumer giữ quyền sở hữu queue, kể cả retry và DLQ của
mình; các tên đó không nằm trong thư viện, trừ bốn queue `notification.grading-{requested,completed,due-soon,overdue}.v1`:
tên nằm trong các lớp `Grading*Topology` của `common-events` và được khai báo ở cả Assessment lẫn Notification, để thông báo
không mất khi Notification chưa từng khởi động. `MessageRetry`/`RetryTopology` dùng cho hai queue grant và bốn queue chấm bài
của Notification; Learning assessment và consumer Community của Notification giữ cơ chế retry riêng.

Nguồn: `application.yml` từng module (`SERVER_PORT`), `infra/config-server/config-repo/*.yaml`, `docker-compose.yml`.

## 3. Chạy local

- Root `docker-compose.yml` là Compose duy nhất: một PostgreSQL server ở host port 5440 có database riêng cho từng
  service đã triển khai; init script tạo các database, Flyway của mỗi service tạo schema và seed.
- `.env` ở root (gitignored) chứa mật khẩu và secret: compose nội suy nó; Gateway và mọi service Java nghiệp vụ import nó
  (`optional:file:../../.env[.properties]`; config-server, eureka-server thì không). Chỉ ghi tên biến, không ghi giá trị.
  Compose cần `POSTGRES_PASSWORD`, `REDIS_PASSWORD`, `RABBITMQ_USERNAME`, `RABBITMQ_PASSWORD`, `EXTERNAL_JWT_SECRET`,
  `GATEWAY_INTERNAL_JWT_SECRET`. Chấm bài luận cần `LEARNING_LLM_BASE_URL`, `LEARNING_LLM_API_KEY`,
  `LEARNING_LLM_MODEL` (hoặc `GRADING_LLM_*` cùng tên; thiếu thì bài luận báo không chấm được, phần khác vẫn chạy). Mọi bài luyện tập và essay trong bài thi do
  Grading chấm (Learning và Assessment không có biến LLM; thi chủ đề/đề luyện thiếu cấu hình chuyển nguồn `TEST` vào hàng chung, thi cuối luôn chờ giáo viên) và access-service đang chạy
  (`ACCESS_SERVICE_URL`, mặc định `http://localhost:8084`); content cần `CONTENT_MEDIA_BASE_URL` (https của bucket mp3) cho bài Listening.
- `docker compose up -d --build` chạy toàn stack. Khi chạy service Java từ IDE, khởi động database và broker bằng
  `docker compose up -d postgres rabbitmq redis`, rồi đặt các `*_DB_URL` thành `jdbc:postgresql://localhost:5440/<service>_db`
  và password thành `POSTGRES_PASSWORD`.
- Service Java chạy trên host (IDE hoặc `java -jar`) theo thứ tự: config-server → eureka → api-gateway → user → content →
  library → assessment → các service còn lại (kể cả game-service, xem §5).
- RabbitMQ: AMQP `127.0.0.1:5672`, UI `127.0.0.1:15673`. Learning Service tự khai báo queue, retry queue và DLQ khi khởi động.
- Stack log và trace tùy chọn: `docker compose --profile observability -f docker-compose.yml -f docker-compose.observability.yml up -d` (cần `GRAFANA_ADMIN_PASSWORD` trong `.env`).
- Hướng dẫn luồng chính và cấu hình Compose: `docs/local-development.md`.
- Full stack trong container: `docker compose up -d --build`. Cổng mặc định: Gateway 8080, Eureka 8761, PostgreSQL 5440,
  RabbitMQ 5672/UI 15673. Đổi cổng qua `MVP_GATEWAY_PORT`, `MVP_EUREKA_PORT`, `MVP_POSTGRES_PORT`,
  `RABBITMQ_HOST_PORT`, `MVP_RABBITMQ_UI_PORT`.
- Swagger UI luồng chính: `http://localhost:8080/swagger-ui.html` (Gateway proxy `/api-docs/<service>` → `/v3/api-docs`
  của user/access/assessment/learning). Thêm route vào tài liệu thì sửa `springdoc.paths-to-match` trong config-repo của
  service đó.

## 4. Lệnh hay dùng

```powershell
mvn -q -pl services/<name>-service -am test     # test một service (Testcontainers cần Docker)
mvn -q -pl shared/common-security test
mvn -q -pl shared/common-events test
mvn -q -pl shared/common-storage test
mvn -q -pl infra/api-gateway test
mvn -q -pl services/<name>-service -am -Dtest=ArchitectureTest -Dsurefire.failIfNoSpecifiedTests=false test
mvn -q compile -DskipTests                       # cả reactor; tránh `clean` khi service đang chạy từ IDE
docker compose config --quiet                    # kiểm compose + .env
docker compose ps
```

Kiểm tra kiến trúc (ArchUnit): bảy luật layer và pattern (gồm luật application và domain không dùng JDBC hay `EntityManager`), vi phạm cũ nằm trong `src/test/resources/archunit_store`.
Chỉ vi phạm mới làm đỏ. Không tự tạo hay cập nhật store khi chạy thường; xem `archunit.properties` của từng service.
Learning có thêm hai luật không vòng giữa module con của `application` và `domain` (mỗi cạnh trên một vòng là một vi phạm đóng băng).

Không kiểm tĩnh được: HTTP/LLM có nằm ngoài transaction và khóa không, ResilientCall có bọc mọi lời gọi không, URL HTTP cụ thể.
Lúc chạy, `RemoteCallGuard` của learning bọc các client thật (`Rest*`): lời gọi trong lúc có transaction được đếm ở `learning.remote_call.in_transaction{target,operation}`, và ném lỗi khi `learning.remote-call-guard=FAIL` (mặc định của test và của `docker-compose.yml` local; config-repo mặc định `COUNT`). Test dùng Content giả nên guard không thấy lời gọi Content.

Test service học: `mvn -q -pl services/learning-service -am test` (Testcontainers cần Docker).

CI (`.github/workflows/ci.yml`) chạy `mvn -B -ntp verify` trên 4 job song song và `docker compose config --quiet` cho mọi PR vào
`main`. Test Testcontainers tự bỏ qua khi máy không có Docker, nên xanh ở local chưa chắc xanh trên CI.

Mỗi `services/<name>-service` và `infra/{api-gateway,config-server,eureka-server}` là git submodule (repo riêng, nhánh `main`): commit code trong thư mục đó, rồi commit con trỏ
submodule ở repo này. Thư mục nào trống thì chạy `git submodule update --init`.

## 5. Cạm bẫy đã biết

- config-repo của user-service mặc định `LEARNING_SERVICE_URL` và `ASSESSMENT_SERVICE_URL` là localhost (chạy trên host). Docker Compose đặt hai biến này sang tên service trong mạng Docker.
- `CONTENT_SERVICE_URL` của game-service trong config-repo mặc định `http://content-service:8082` (tên trong Docker) và ghi
  đè default local → khi chạy game trên host, đặt `CONTENT_SERVICE_URL=http://localhost:8082`.
- Game gọi library qua `LIBRARY_SERVICE_URL` (mặc định `http://localhost:8081`) cho `VOCABULARY`, gọi content qua
  `CONTENT_SERVICE_URL` cho `GRAMMAR`. Content gọi library qua `LIBRARY_SERVICE_URL` (khóa `content.library.base-url`) để tra và tạo từ vựng khi soạn bài; library không gọi lại content (video chỉ lưu `topicId` như tham chiếu).
- Gateway và 10 business service đặt `spring.cloud.config.fail-fast: true` (business service retry 10 lần, khoảng 33 giây):
  không gọi được Config Server thì service dừng thay vì chạy bằng default localhost; Compose `restart: unless-stopped`
  khởi động lại. Test Spring mới (`@SpringBootTest`, `@WebMvcTest`, `@DataJpaTest`...) phải đặt
  `spring.cloud.config.enabled=false`, thiếu thì context lỗi `ConfigClientFailFastException` sau thời gian retry.
- PostgreSQL init script chỉ chạy khi volume mới được tạo. Volume có từ trước khi thêm grading-service thì tạo database bằng tay:
  `docker compose exec postgres psql -U postgres -c "CREATE DATABASE grading_db"`. `docker compose down -v` xóa schema và toàn bộ seed để khởi tạo lại.
- Jar build bằng `package` không `clean` sau khi code bị xóa/chuyển service vẫn chứa class cũ trong `target/classes` (content
  từng chết khi khởi động vì `VocabularyRepositoryAdapter`): dùng `mvn clean package` khi không có service nào chạy từ IDE.
- Entity map cột `jsonb` từ `String` phải có `@JdbcTypeCode(SqlTypes.JSON)`; thiếu thì PostgreSQL từ chối khi ghi (outbox
  access từng làm mọi lần trừ point lỗi 500). Test Mockito không bắt được, cần test Testcontainers.
- Trong Compose, Game gọi Content và Library qua tên service; khi chạy Game trên host, đặt `CONTENT_SERVICE_URL=http://localhost:8082`.
- Mặc định `*_DB_URL` trong config-repo của mọi service nghiệp vụ trỏ `localhost:5440`, cổng PostgreSQL của Compose; chỉ cần đặt
  `<SERVICE>_DB_PASSWORD` trong `.env` khi chạy trên host. Nếu DB chạy nơi khác, đặt thêm `<SERVICE>_DB_URL`.
- assessment dùng RabbitMQ với `RABBITMQ_USERNAME`/`RABBITMQ_PASSWORD` từ `.env`; mặc định `guest` sẽ bị broker từ chối.
- `GATEWAY_INTERNAL_JWT_SECRET` phải giống nhau ở Gateway, mọi service Java, lệch là 401. Config-repo không còn giá
  trị dự phòng cho JWT, mật khẩu DB, RabbitMQ hoặc Redis: thiếu biến bắt buộc thì service không khởi động. Copy `.env.example` thành `.env` rồi điền giá trị riêng.
- Assessment phát `COURSE_GATE` cho bài thi `COURSE_TEST`; Learning phải được cập nhật để nhận type này trước khi Assessment
  phát event. Nếu event đến Learning bản cũ, nó vào DLQ; restart Learning rồi replay theo quy trình trong contract.
- Essay đã nộp trong `TOPIC_GATE`/`COURSE_GATE` được Grading chấm miễn phí điểm (hạn mức ngày riêng, 20 và Premium 40); thiếu cấu hình,
  thi chủ đề/đề luyện lỗi hoặc hết quota thì gửi bài độc lập nguồn `TEST` vào hàng chung và trả kết quả tạm; đủ điểm thì phát version mới giữ `completedAt`.
  Thi cuối luôn chờ giáo viên; AI chỉ xem trước. Essay trống nhận 0, không tạo job. Kết quả có `awaitingExaminer` và nhận xét giáo viên.
  `MOCK` vẫn do EXAMINER chấm.
- Content và game không còn bảng outbox (đã xóa). User, access, assessment, community, library, grading và learning (`placement_speaking_outbox`) dùng relay chung `common-outbox`; learning còn `reward_grants` với job gửi riêng.
- Role chuẩn là `ADMIN`, `CUSTOMER`, `CONTENT_AUTHOR`, `EXAMINER`, `SALES_STAFF` (`LEARNER` cũ đã đổi thành `CUSTOMER`).
- `graphify-out/` không được commit.
- Bài Listening seed (content V12, reference dạng key) trả 500 `INVALID_MEDIA_REFERENCE` khi thiếu `CONTENT_MEDIA_BASE_URL`;
  URL `https://` đầy đủ không cần base. 12 file mp3 (8 của V12, 4 của placement V27) phải upload đúng key (bảng trong `services/content-service/README.md`).

## 6. Tài liệu tra cứu

| Cần gì | Đọc |
| --- | --- |
| Kiến trúc, flow, giao tiếp, điểm chưa nhất quán | `docs/system-architecture.md` |
| Invariant cấp dự án (ưu tiên cao nhất) | `.sdd/global/constitution.md`; các file khác trong `.sdd/global`, `.sdd/constraints` là baseline cũ |
| Contract HTTP/event | `docs/contracts/` (`lesson-learning-v1`, `lesson-writing-v1`, `learning-content-internal-v1`, `answer-spec-v1`, `assessment-completed-v2`) |
| Schema toàn bộ database | `.sdd/database/DATABASE_V5.md` |
| Chạy local, biến môi trường | `docs/local-development.md`, `infra/README.md`, README từng service |
| Pattern hệ thống bắt buộc | `AGENTS.md` §3.9, `README.md` (bảng pattern) |
| Cấu hình runtime | `infra/config-server/config-repo/<service>.yaml` |
| Kế hoạch và quyết định đang làm | `plans/` (mỗi plan có `plan.md` + phase), `plans/reports/` |

## graphify

Graph ở `graphify-out/` chỉ chứa code first-party (đã loại `third_party/` và `*.md` trong `.graphifyignore`).

- Khi `graphify-out/graph.json` tồn tại, câu hỏi về codebase: chạy `graphify query "<câu hỏi>"`, `graphify explain "<Symbol>"` hoặc
  `graphify path "<A>" "<B>"` trước khi grep/đọc nhiều file. Tên trùng thì dùng `path::Symbol`.
- Chỉ đọc `graphify-out/GRAPH_REPORT.md` khi cần review kiến trúc rộng.
- Sau khi sửa code: `graphify update .` (AST, không tốn API); thêm `--force` khi số node giảm có chủ đích.
