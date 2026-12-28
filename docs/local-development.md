# Chạy và cấu hình local

> **Phần chấm bài bằng AI trong tài liệu này đã lỗi thời (2026-12-24).** Mọi bài viết và bài nói nay do grading-service chấm qua exchange `grading.events`; Learning và Assessment không còn bộ chấm, biến LLM hay khóa Azure. Mô tả hiện hành ở `AGENTS.md` §3.6; tên và hình dạng event ở `shared/common-events`, gói `events/grading`.

Hướng dẫn build, chạy bằng Docker, biến môi trường, tài khoản demo và Swagger. Tổng quan hệ thống và các pattern ở [`README.md`](../README.md); kiến trúc chi tiết ở [`system-architecture.md`](system-architecture.md).

## 1. Biên dịch dự án

Mở terminal tại thư mục gốc của dự án và chạy:

```bash
mvn clean compile -DskipTests
```

Kiểm thử riêng tên event, payload và helper retry:

```bash
mvn -q -pl shared/common-events test
```

*(Nếu hiển thị `BUILD SUCCESS` là toàn bộ cấu trúc dự án và các module con đã hợp lệ).*

## 2. Khởi chạy backend bằng Docker

Compose khởi chạy PostgreSQL (mỗi service vẫn có database riêng), RabbitMQ, Config Server, Eureka, Gateway và các
service đã triển khai. Các database schema và dữ liệu demo được nạp bởi Flyway; tài khoản và điểm demo bật mặc định
trong môi trường local. Đặt biến môi trường của mục 4 trong `.env` ở root, kiểm cấu hình rồi khởi chạy:

```powershell
docker compose config --quiet
docker compose up -d --build
```

PostgreSQL được publish ở host port `5440` và chứa database riêng cho user, content, assessment, access, learning,
library, game, community và notification. `docker compose down` giữ dữ liệu; thêm `-v` để xóa database và khởi tạo lại toàn bộ seed.

**Cạm bẫy khi dùng volume PostgreSQL cũ:** `infra/postgres/init-databases.sql` chỉ chạy khi volume `postgres-data` được khởi tạo lần đầu. Nếu đã có volume trước khi thêm Notification Service, cần tạo database một lần thủ công nếu chưa có: `docker compose exec postgres psql -U postgres -d postgres -c "CREATE DATABASE notification_db;"`. Không chạy lệnh nếu database đã tồn tại.

**Sau khi `git pull`, build lại mọi service, không chỉ service bạn sửa.** Cấu hình ở Config Server và các file dữ liệu demo trong image đi cùng nhau: image cũ chứa `afterMigrate__demo_data.sql` cần biến `${demoUserId}` mà cấu hình mới không còn cung cấp, nên `access-service` và `assessment-service` khởi động lại liên tục cho tới khi được build lại (đổi từ commit `1a660e92`). Chạy `docker compose up -d --build` cho cả stack, hoặc ít nhất `config-server` cùng mọi service có file dữ liệu demo.

Sau khi tạo lại container Gateway, chờ khoảng 1–2 phút để Eureka cập nhật định tuyến trước khi kiểm tra các route qua Gateway.

**Stack quan sát (tùy chọn):** log tập trung và trace (Loki, Tempo, Alloy, Grafana) chạy bằng profile riêng, mặc định tắt. Cần `GRAFANA_ADMIN_PASSWORD` trong `.env`, và bật thêm `TRACING_ENABLED=true` nếu muốn gửi trace:

```powershell
docker compose --profile observability -f docker-compose.yml -f docker-compose.observability.yml up -d
```

Grafana chỉ mở trên `127.0.0.1:3000`. Chi tiết ở [`system-architecture.md`](system-architecture.md) mục "Tracing và log tập trung".

## 3. Quản lý schema bằng Flyway

Với service sử dụng Flyway, migration tự chạy khi service khởi động. Khi thay đổi schema:

1. Thêm file SQL vào `services/<service-name>/src/main/resources/db/migration/`.
2. Đặt tên theo mẫu `V<version>__<short_description>.sql`: version tăng dần, mô tả viết thường và dùng dấu gạch dưới; ví dụ `V1__create_initial_schema.sql`.
3. Không sửa migration đã được áp dụng; tạo migration mới với version tiếp theo cho mọi thay đổi schema.

Khi đổi nhánh mà gặp checksum mismatch hoặc migration đã chạy nhưng thiếu file local, đối chiếu tên file và checksum
với lịch sử Git trước. Giữ nguyên migration đã chạy từ nhánh chính và đánh số tiếp theo cho migration mới của nhánh
tính năng nếu trùng version. Không dùng `repair` để thay checksum của hai migration có nội dung khác nhau: thao tác
này chỉ đổi lịch sử Flyway, không chạy SQL còn thiếu.

## 4. Chạy luồng chính local (học bài → đề cuối → Learning Service)

Google sign-in dùng OAuth client ID lấy từ Google Cloud Console; đặt danh sách client ID phân cách bằng dấu phẩy trong `GOOGLE_CLIENT_IDS` để bật.

Luồng: học viên gọi `GET /api/learning/topics` → học từng bài, nộp khối bài tập (`/api/learning/lessons/**`) → bài ôn khi
KP yếu (`/api/learning/reviews/**`) → nhận mã đề (`POST /api/learning/topics/{id}/test-assignments`) → làm đề ở
`/api/assessments/**` → outbox → RabbitMQ → consumer của Learning Service ghi bằng chứng và mở topic kế. Mọi service
Java chạy trên host (IDE hoặc `java -jar`); Compose chỉ chạy DB và RabbitMQ. Contract: `docs/contracts/lesson-learning-v1.md`,
`lesson-writing-v1.md`, `assessment-completed-v2.md`.

Copy `.env.example` thành `.env` rồi điền giá trị riêng. JWT, mật khẩu DB, RabbitMQ và Redis không có giá trị dự phòng trong config-repo: thiếu biến bắt buộc thì service không khởi động. Các khóa LLM, Speech và Storage vẫn tùy chọn; thiếu thì tính năng tương ứng không khả dụng.

**Tài liệu bài học demo của IELTS 6.0** (migration Content `V156`): slide và tài liệu PDF nằm trong bucket riêng tư của
project Supabase chung, dưới `lesson-document/demo-seed-261201/`. Cần `SUPABASE_URL` và `SUPABASE_SECRET_KEY` của project
đó; thiếu thì cả lời gọi tài nguyên bài học (tóm tắt, slide, tài liệu) trả 503 `STORAGE_UNAVAILABLE`. Dùng project
Supabase khác thì tải file lên trước bằng `scripts/demo-lesson-files/upload_demo_lesson_files.py`. Audio của các bộ nghe số
(`V158`, `listening/demo/trap-number-format-1..4.mp3`) cũng nằm trong project chung.

**Demo luồng học thích ứng với `premium@ielts.demo`** (cần Python 3 và `psql`; tài khoản có sẵn trong dữ liệu demo). Đặt trong `.env` trước khi khởi động service: `SUPABASE_URL`, `SUPABASE_SECRET_KEY` của project chung; để chấm Writing bằng AI thì thêm `LEARNING_LLM_BASE_URL`, `LEARNING_LLM_API_KEY`, `LEARNING_LLM_MODEL`.

1. Kéo code, chạy lại các service để Flyway nạp Content tới `V185` và Learning `V78`–`V80`.
2. Lần đầu trên một máy: chạy `scripts/demo-learner-state/setup-premium.cmd`. Script xóa dữ liệu học có sẵn của tài khoản
   (chép ra CSV trước), giữ gói Premium. Khi script yêu cầu, chạy lại `LearningServiceApplication`; cửa sổ tự chạy tiếp và lưu bản chụp.
3. Trước mỗi lần demo, chạy `scripts/demo-learner-state/reset-premium.cmd` (vài giây, không cần restart).

Kịch bản, đáp án và lời thoại: `scripts/demo-learner-state/demo-adaptive-6-0-premium.xlsx`. Bản chụp nằm ở
`~/ieltspath-demo-backups`, không nằm trong repo.

Chạy trên host: mỗi service đọc `.env` gốc (đánh đổi của môi trường dev). Trong Docker, `.env` không vào image; mỗi container chỉ nhận biến Compose truyền. Giá trị bí mật cũ trong lịch sử git coi là đã lộ: mọi môi trường ngoài máy dev phải dùng giá trị mới; thao tác này không tự xoay khóa.

**Biến môi trường** (đặt trong `.env` ở root, file này đã được gitignore; không commit giá trị):

Chatbot Python cũng dùng file `.env` chung này. Từ `services/chatbot-service`, chạy
`uv run --env-file ../../.env main.py`; không tạo `.env` riêng trong service. Nhóm tùy chọn
`DEEPSEEK_API_KEY`, `DEEPSEEK_BASE_URL` (mặc định `https://api.deepseek.com`) và `DEEPSEEK_MODEL`
(mặc định `deepseek-flash`) chỉ dùng cho chatbot; tra từ không cần API key.

| Biến                                                                        | Dùng cho                                                                                                                                                                                                                                                                                                              |
| --------------------------------------------------------------------------- | --------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------- |
| `POSTGRES_PASSWORD`                                                         | Mật khẩu PostgreSQL dùng bởi các database riêng của từng service; host port mặc định `5440`                                                                                                                                                                                                                           |
| `REDIS_PASSWORD` | Redis used by rate limits and the Learning topic cache; Compose requires this variable |
| `GAME_WEBSOCKET_ALLOWED_ORIGINS`                                            | Trang web được mở WebSocket game, phân tách bằng dấu phẩy, `*` thay cho phần bất kỳ (mặc định `http://localhost:5173`). Production đặt origin của web, ví dụ `https://app.example.com`; Expo bản web cũng cần origin của nó ở đây. App native không cần: nó gửi Origin trùng địa chỉ API nên được nhận như cùng nguồn |
| `RABBITMQ_USERNAME`, `RABBITMQ_PASSWORD`                                    | Broker trong compose; assessment và Learning Service trên host phải dùng đúng cặp này (mặc định `guest` sẽ fail)                                                                                                                                                                                                      |
| `SMTP_HOST`, `SMTP_PORT`, `SMTP_USERNAME`, `SMTP_PASSWORD`, `SMTP_AUTH`, `SMTP_STARTTLS`, `MAIL_FROM` | SMTP cho email đặt lại mật khẩu; lưu trong `.env`, không commit mật khẩu. Local Mailpit dùng host `mailpit`, cổng `1025`, không bật auth/STARTTLS. |
| `NOTIFICATION_MAIL_ENABLED`, `FRONTEND_BASE_URL` | Bật consumer email và đặt origin dùng cho liên kết trong mail (Compose mặc định `https://ieltspath.site`; chạy local đặt `http://localhost:5173`); local bật bằng `NOTIFICATION_MAIL_ENABLED=true` cùng profile `dev-mail`. |
| `NOTIFICATION_MAIL_UNSUBSCRIBE_SECRET`, `NOTIFICATION_API_BASE_URL` | Khóa ký link hủy nhận mail (ít nhất 32 ký tự ngẫu nhiên, ví dụ `openssl rand -base64 48`; không commit) và địa chỉ Gateway đặt trước `/mail/unsubscribe` (Compose mặc định `https://api.ieltspath.site`; chạy local đặt `http://localhost:<MVP_GATEWAY_PORT>`). Thiếu khóa thì mọi email học tập (chấm bài, kết quả thi, phản hồi báo cáo kết quả AI) tắt và queue của chúng không được khai báo; email mật khẩu và xác minh vẫn gửi. |
| `GATEWAY_INTERNAL_JWT_SECRET`                                               | Gateway và toàn bộ downstream service phải dùng cùng giá trị, lệch sẽ trả 401                                                                                                                                                                                                                                         |
| `EXTERNAL_JWT_SECRET`                                                       | User Service ký token, Gateway xác thực                                                                                                                                                                                                                                                                               |
| `GOOGLE_CLIENT_IDS`                                                         | Client ID OAuth Google được phép xuất hiện trong `aud`/`azp`, phân tách bằng dấu phẩy. Để trống thì User Service vẫn khởi động nhưng `POST /auth/google` trả 503. Không commit client ID thật. |
| `CONTENT_MEDIA_BASE_URL`                                                    | Prefix https của bucket công khai `media` cho asset PUBLIC; thiếu thì key PUBLIC trả 500 `INVALID_MEDIA_REFERENCE`                                                                                                                                                                                                    |
| `CONTENT_PREMIUM_MEDIA_BUCKET`                                              | Bucket riêng tư cho audio lesson PREMIUM và PDF tài liệu bài học; mặc định `media-premium`, URL ký có hạn 900 giây. Bucket phải cho phép `application/pdf`                                                                                                                                                                                                                            |
| `LEARNING_LLM_BASE_URL`, `LEARNING_LLM_API_KEY`, `LEARNING_LLM_MODEL`       | Endpoint OpenAI-compatible để Learning Service chấm bài luận Writing; thiếu thì nộp bài luận trả 503 `GRADING_UNAVAILABLE`. API key là secret. Gemini: base URL `https://generativelanguage.googleapis.com/v1beta/openai`, model `gemini-3.8-flash` (đã thử 2026-10-02; `gemini-2.5-flash` không còn cấp cho key mới) |
| `LEARNING_LLM_REASONING_EFFORT`                                             | Mức suy luận gửi cho model. Với `gemini-3.8-flash` đặt `low`: mặc định của client cho `gemini-3*` là `minimal`, model này trả 400                                                                                                                                                                                     |
| `LEARNING_SPEECH_KEY`, `LEARNING_SPEECH_REGION`, `LEARNING_SPEECH_LOCALE` | Azure Speech cho luyện tập Speaking chấm bằng AI (Learning Service): khóa và vùng của tài nguyên Speech (ví dụ `eastasia`), giọng chuẩn để chấm phát âm (mặc định `en-US`, chỉ `en-US` có điểm ngữ điệu). Khóa là secret, chỉ để trong `.env`. Thiếu khóa hoặc vùng thì phân tích giọng nói bị từ chối (`SPEECH_NOT_CONFIGURED`), phần khác vẫn chạy. Bản ghi gửi lên phải là WAV 16 kHz mono 16-bit |
| `LEARNING_SPEECH_MAX_CONCURRENT`, `LEARNING_SPEAKING_ANALYSIS_PARALLELISM`, `LEARNING_SCHEDULER_POOL_SIZE` | Tốc độ chấm của Learning Service: tổng số ghi âm Azure phân tích cùng lúc (mặc định `16`), số ghi âm cùng lúc của một bài luyện hoặc bài thi (mặc định `8`), số job định kỳ chạy cùng lúc (mặc định `5`; đặt `1` thì Speaking và Writing của một bài thi chấm nối tiếp). Mặc định dành cho Azure Speech gói Standard (S0); gói Free (F0) chỉ cho một yêu cầu cùng lúc nên phải đặt hai biến đầu là `1` |
| `LEARNING_SPEAKING_ENABLED`, `LEARNING_SPEAKING_DAILY_LIMIT`, `LEARNING_SPEAKING_HISTORY_EXTRA_KP_CODES` | Bật chấm Speaking bằng AI (mặc định `false` vì rubric Speaking và bảng band phát âm chưa được giám khảo duyệt; đặt `true` để thử. Cần đặt `LEARNING_SPEECH_KEY`, `LEARNING_SPEECH_REGION`, `LEARNING_LLM_*` thì học viên mới được mời chấm, thiếu một trong ba thì `/terms` trả `enabled=false`), số bài chấm tối đa mỗi học viên mỗi ngày (mặc định `5`), và danh sách mã KP từ Writing (cách nhau dấu phẩy) được phép đưa vào phần lịch sử học viên cho LLM (mặc định rỗng) |
| `LEARNING_SPEAKING_POINT_COST`, `LEARNING_SPEAKING_BUCKET`, `LEARNING_SPEAKING_RETENTION_DAYS` | Luyện tập Speaking chấm bằng AI của Learning Service: giá điểm một bài (mặc định `5`, tạm thời), bucket (mặc định `speaking-recordings`, ghi dưới tiền tố `practice/`), số ngày giữ ghi âm (mặc định `90`). Lưu file cần `SUPABASE_URL` và `SUPABASE_SECRET_KEY`; thiếu thì upload ghi âm trả 503 `STORAGE_UNAVAILABLE`, phần khác vẫn chạy |
| `GRAFANA_ADMIN_PASSWORD` | Mật khẩu admin Grafana, bắt buộc khi chạy stack observability (profile `observability`) |

Nếu mật khẩu có ký tự đặc biệt, hãy percent-encode hoặc chọn giá trị an toàn cho URL, vì nó nằm trong URL DB/AMQP.

**Thứ tự khởi động:**

1. Chạy toàn stack trong container: `docker compose up -d --build`. Init script tạo database riêng cho từng service;
   Flyway áp schema/seed nội dung và tài khoản test (bảng "Tài khoản test" bên dưới).
2. Hoặc chạy Java từ IDE: `docker compose up -d postgres rabbitmq redis`, đặt từng `*_DB_URL` về
   `jdbc:postgresql://localhost:5440/<service>_db` và password bằng `POSTGRES_PASSWORD`; sau đó chạy Config Server →
   Eureka → Gateway → các business service. Các Spring module tự nạp `.env` ở root repository. Gateway và business
   service cùng Eureka không khởi động khi không gọi được Config Server (`spring.cloud.config.fail-fast`; business service thử lại
   khoảng 33 giây trước khi dừng), nên hãy chạy Config Server trước. Chỉ tắt bằng `SPRING_CLOUD_CONFIG_ENABLED=false`
   khi bạn tự cung cấp đủ cấu hình qua biến môi trường.
3. Mở Swagger tại Gateway `http://localhost:8080/swagger-ui.html`.

YAML trong từng service Java chỉ chứa cấu hình khởi động để tìm Config Server. Toàn bộ cấu hình runtime
(kể cả cổng HTTP) nằm trong `infra/config-server/config-repo/`; sửa file dùng chung `application.yaml`
hoặc file riêng của service tại đó, và đặt giá trị bí mật trong `.env` chung. Không sao chép cấu hình
runtime vào `src/main/resources/application.yml`. Khi tắt Config Server để chạy test/offline, phải cung
cấp đủ cấu hình riêng cho lượt chạy đó; các test có thể dùng `src/test/resources/config/application.properties`.

Để thử email đặt lại mật khẩu local, chạy `docker compose --profile dev-mail up -d mailpit`, đặt
`NOTIFICATION_MAIL_ENABLED=true` trong `.env`, rồi khởi động Notification Service và User Service. Mailpit nhận SMTP ở
`localhost:1025` và hiển thị thư tại `http://localhost:8025`. Email học tập cần thêm `NOTIFICATION_MAIL_UNSUBSCRIBE_SECRET`
trong `.env`. Notification chỉ biết email của học viên qua event xác minh email, nên tài khoản test seed bằng SQL không có
địa chỉ cho tới khi User Service chạy backfill một lần: khởi động nó với `USER_BACKFILL_VERIFICATIONSTATE_ENABLED=true`
(Notification phải đang chạy với email bật để queue đã có), rồi bỏ biến này. Cấu hình Gmail production dùng `SMTP_HOST=smtp.gmail.com`,
`SMTP_PORT=587`, `SMTP_AUTH=true`, `SMTP_STARTTLS=true`, App Password qua `SMTP_PASSWORD` và `MAIL_FROM` đúng tài khoản.

Gateway giữ path công khai: `/api/content/videos/**`, `/api/content/vocabulary/**` và
`/api/content/admin/vocabulary/**` tới library; `/api/learning-support/{flashcards,decks,notes,video-progress}/**`
tới library; `/api/learning/**` tới learning, cùng goal (`/api/users/me/learning-goals/**`), study-time
(`/api/users/me/study-sessions/**`, `/api/users/me/statistics/study-time`) và activity (`/api/learning-support/activities/**`)
mà Gateway viết lại sang learning. `POST /api/learning/practice-sessions` đi thẳng tới learning-service và dùng tier rate limit `default` từ `default-filters`. Gateway chặn
`/internal/**`. Game chọn snapshot `VOCABULARY` từ library (`LIBRARY_SERVICE_URL` mặc định `http://localhost:8081`),
`GRAMMAR` từ content. Khi game chạy trên host, đặt `CONTENT_SERVICE_URL=http://localhost:8082` vì Config Server vẫn
mặc định địa chỉ `http://content-service:8082`. Library không gọi Content; video chỉ lưu `topicId` như tham chiếu. Content V7 xóa năm bảng catalog;
chỉ cho Flyway chạy migration phá hủy này trên Testcontainers cho tới khi có duyệt riêng đối với `content_db` dùng chung.

Nội dung demo Reading, Writing, Listening và lesson nhiều skill nằm trong các migration Content V9–V23. V13 thêm gợi ý
Reading ở Content; Learning Service trả `hint` cho câu từng sai trong cùng user/bài/khối chưa đạt (câu điền hoặc chọn ≥3 phương án,
TFNG hỗ trợ options thiếu/rỗng), giữ tới khi khối đạt. Contract: [lesson-learning-v1](contracts/lesson-learning-v1.md).
Listening cần 8 file mp3 upload
đúng key dưới `CONTENT_MEDIA_BASE_URL` (danh sách trong `services/content-service/README.md`). Thư mục
`third_party/deeptutor` chỉ là bản clone để **đọc**: công thức mastery của Learning Service được port từ đó, không
service nào build hay import thư mục này.
Content seed các bài Reading, Listening, Writing, topic nhiều skill và đề placement `PLACEMENT-4SKILLS` qua các Flyway
migration (V9–V25). Placement không bắt buộc: học viên học được mọi course khi chưa làm; kết quả chỉ dùng để gợi ý course.
Học viên chọn pool qua `GET /api/learning/placement-test/options` và tạo assignment bằng
`POST /api/learning/placement-test/assignments`; Learning giới hạn ba assignment/24 giờ và Assessment giới hạn độc lập
ba lượt đã bắt đầu/24 giờ. Listening/Reading quy đổi theo số câu đúng trên 40. Writing dùng bài luận đã chấm (Task 2
nặng gấp đôi Task 1); bài nộp chưa có band để kết quả partial sẽ không có Writing band. Speaking chỉ được tính khi
`assessment.placement.speaking-band` được cấu hình; mặc định không có band Speaking. Kết quả bị giới hạn theo pool:
3.0, 5.0 hoặc 9.0. Learning tự tạo lộ trình khi học viên gọi `GET /api/learning/topics` lần đầu, nên không cần seed thêm.

**Tài khoản test (chỉ dev, mật khẩu công khai `12345678`):** user-service và access-service ghi 18 tài khoản sau mỗi
lần Flyway chạy (callback `db/callback/afterMigrate__demo_data.sql`), trừ khi `DEMO_DATA_ENABLED=false`. Mặc định bật;
production đặt `false` (`scripts/production/render-env.py`). Ghi một lần: điểm đã tiêu và lượt chấm đã dùng không được nạp lại.

| Tài khoản | Role | Trạng thái, dùng để test |
| --- | --- | --- |
| `admin@ielts.demo` | ADMIN | Quản trị hệ thống, gán role |
| `author@ielts.demo` | CONTENT_AUTHOR | Soạn nội dung |
| `examiner1@ielts.demo`, `examiner2@ielts.demo` | EXAMINER | Giám khảo test, chấm bài trong hàng chung; không hiện trong danh sách học viên chọn |
| `examiner3@ielts.demo` … `examiner8@ielts.demo` | EXAMINER | 6 giảng viên của trung tâm, tên, ảnh và hồ sơ lấy từ `https://thespace.edu.vn/giao-vien-ielts`; ảnh lưu ở Supabase `avatars/lecturers/`; học viên chọn examiner |
| `manager@ielts.demo` | STAFF_MANAGER | Tạo đợt key, phân key cho sale |
| `sale1@ielts.demo`, `sale2@ielts.demo` | SALES_STAFF | Phát key, chuyển key giữa hai sale |
| `free@ielts.demo` | CUSTOMER | 0 điểm, không Premium: học viên mới, thiếu điểm phải nhập key |
| `points@ielts.demo` | CUSTOMER | Ví 1000 điểm: chấm AI, mua mở khóa kỹ năng |
| `premium@ielts.demo` | CUSTOMER | Premium 90 ngày, 8 lượt examiner chấm mỗi ngày, ví 1000 điểm |
| `unverified@ielts.demo` | CUSTOMER | Chưa xác minh email |
| `locked@ielts.demo` | CUSTOMER | `LOCKED`, không đăng nhập được; có sẵn lịch sử đăng nhập sai |
| `hocvien01@ielts.demo` … `hocvien40@ielts.demo` | CUSTOMER | 40 học viên mẫu, **không có mật khẩu nên không đăng nhập được**; chỉ để danh sách người dùng và màn hoạt động của Admin có số liệu |

**Dữ liệu mẫu đi kèm** (cùng cơ chế callback và cùng biến `DEMO_DATA_ENABLED`). Đây là số liệu dựng sẵn, không phải người dùng thật:

| Service | Dữ liệu |
| --- | --- |
| user | Lịch sử đăng nhập của `locked@` và `premium@` |
| learning | Huy hiệu của học viên test; lịch sử trả lời khoảng 13 tuần của 40 học viên mẫu (DAU, WAU, MAU, tỷ lệ quay lại). Mỗi lần khởi động chỉ ghi thêm những ngày còn thiếu |
| library | Sổ tay của `premium@` và `points@`: 12 từ chủ đề Giáo dục ở đủ 5 mức, 5 từ đến hạn ôn, một bộ thẻ, mục tiêu tuần, lịch sử ôn 10 ngày. `free@` để trống |
| community | Bảng tin thành tích, lượt thả tim, theo dõi |
| notification | Hộp thư của `premium@` và `points@`, có cả thông báo đã đọc và chưa đọc |

Thẻ từ vựng đã xóa hoặc đã ôn không bị ghi lại; thông báo mẫu đã xóa thì xuất hiện lại sau lần khởi động kế tiếp.

Tài khoản đăng ký thêm luôn nhận role `CUSTOMER`; ADMIN cấp role khác qua `PUT /api/users/{id}/roles`.

**Tài khoản có quyền trên DB không có tài khoản test (chỉ dev, chỉ trên DB local):**

1. Đăng ký tài khoản qua `POST /api/users/register`. Mọi tài khoản mới đều nhận role `CUSTOMER`.
2. Hệ thống không seed ADMIN. Gán ADMIN cho tài khoản đầu tiên bằng SQL trên `user_db` local:
   ```sql
   INSERT INTO user_roles (user_id, role_id)
   SELECT u.id, r.id FROM users u JOIN roles r ON r.name = 'ADMIN'
   WHERE u.email = '<email của admin>'
   ON CONFLICT DO NOTHING;
   ```
   > ⚠️ Không bao giờ chạy lệnh này trên database dùng chung hoặc production.
3. Admin đăng nhập lại (`POST /auth/login`) để token mang role mới, rồi cấp role khác (ví dụ `EXAMINER`) qua `PUT /api/users/{id}/roles`. Người được cấp cũng phải đăng nhập lại.

Grader (`EXAMINER`/`ADMIN`) chấm qua `/api/assessments/grading/**`, xem `services/assessment-service/README.md`.
Bằng chứng E2E của lần kiểm chứng gần nhất:
`plans/260930-2057-mvp-reading-writing-listening-roadmap/reports/e2e-261002-mvp-reading-writing-listening.md`.

**Chạy backend bằng Docker** (không cần IDE, không cần Postgres local): file `docker-compose.yml` dựng config-server,
Eureka, Gateway, user, content, library, access, assessment, learning, game, community, một PostgreSQL có database riêng
cho từng service, và RabbitMQ. Community ghi transactional outbox; Notification lưu event vào `notification_db` và push qua
`/ws/notifications` sau commit. Gateway xác thực JWT trong WebSocket subprotocol.

```bash
docker compose up -d --build  # lần đầu build lâu; sau đó bỏ --build
docker compose down           # thêm -v để xóa dữ liệu và nạp lại seed
```

Cần trong `.env`: `POSTGRES_PASSWORD`, `REDIS_PASSWORD`, `RABBITMQ_USERNAME`, `RABBITMQ_PASSWORD`, `EXTERNAL_JWT_SECRET`,
`GATEWAY_INTERNAL_JWT_SECRET`; tùy chọn `LEARNING_LLM_*` (chấm Writing, kể cả essay của các bài thi) và
`CONTENT_MEDIA_BASE_URL` (mặc định là URL giữ chỗ, audio chưa phát được). Cổng host: Gateway 8080, Eureka 8761,
Postgres 5440, RabbitMQ 5672/UI 15673; đổi bằng `MVP_GATEWAY_PORT`, `MVP_EUREKA_PORT`, `MVP_POSTGRES_PORT`,
`RABBITMQ_HOST_PORT`, `MVP_RABBITMQ_UI_PORT` nếu cổng đã được dùng.
Config-repo được mount chỉ đọc, sửa YAML xong chỉ cần restart service.

**Swagger UI của luồng chính:** khi Gateway và các service đã chạy, mở `http://localhost:8080/swagger-ui.html`, chọn
tài liệu (user, access, assessment, learning) ở ô "Select a definition". Đăng nhập bằng `POST /auth/login`, bấm
**Authorize** và dán `accessToken` (không kèm chữ `Bearer`); "Try it out" đi qua Gateway như client thật. Tài liệu chỉ
gồm các route của luồng chính (auth, `/api/learning/**`, `/api/assessments/attempts/**`, point của access) và không có
`/internal/**`. Schema sinh từ code, mã lỗi nghiệp vụ xem contract. Tắt bằng `API_DOCS_ENABLED=false` ngoài môi trường dev.
