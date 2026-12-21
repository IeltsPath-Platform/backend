# Kiến trúc hệ thống IELTSPath (backend)

- Cập nhật lần cuối: 2026-12-11 (common-search và hợp đồng cursor quản trị); 2026-12-08 (MOCK AI/examiner và credit recovery); 2026-11-18 (thang bài ôn, chẩn đoán dò ngược, giỏ ôn và mastery); 2026-11-11 (common-llm); 2026-10-25; thêm KP con theo mã lỗi, bằng chứng `error_trap`, chọn bộ theo bẫy, phản hồi `fixHint` và `ERROR_PATTERN` cho Learning
- Đọc khi cần hiểu toàn hệ thống. Quy tắc bắt buộc nằm ở [`AGENTS.md`](../AGENTS.md); hướng dẫn chạy chi tiết ở
  [`local-development.md`](local-development.md); tổng quan và bảng pattern ở [`README.md`](../README.md).
  Code là nguồn đúng khi tài liệu này lệch.

## 1. Tổng quan

IELTSPath là backend microservices cho nền tảng học IELTS: 3 service hạ tầng Spring Cloud, 9 thư viện kỹ thuật dùng
chung (một trong số đó chỉ dùng cho test) và 9 business service Java (Spring Boot, Maven reactor): tổng cộng 21 module (3 infra + 9 shared + 9 business). Service học AI Learning viết bằng Python đã được thay bằng
`learning-service` Java ngày 2026-10-01. Mỗi business service sở hữu database PostgreSQL riêng. Client chỉ gọi qua API Gateway.

```text
                        config-repo (native)
                              |
                         Config Server :8888
                          /           \
                   Eureka :8761      (mọi service Java đọc config khi khởi động)
                        ^
                        | đăng ký / tìm instance (lb://)
Client --> API Gateway :8080 --(internal JWT)--> user :8085, content :8082, library :8081,
               |                                 assessment :8083, access :8084, game :8087 (+ws), notification :8088,
               |                                 community :8089, learning :8086

assessment --outbox--> RabbitMQ exchange assessment.events --assessment.completed.v2--> learning consumer
assessment --HTTP--> content, user        game --HTTP--> library, content
community --HTTP--> user, learning (streak)
content --HTTP--> library                 learning --HTTP--> content (/internal/learning-content/*)
```

`third_party/deeptutor` là bản clone DeepTutor dùng để đọc; công thức mastery của learning-service được port từ đó, không service nào build hay import thư mục này.

## 2. Service và dữ liệu

| Service | Bounded context | Database (chạy ở) | Route Gateway |
| --- | --- | --- | --- |
| `infra/config-server` | Cấu hình tập trung từ `infra/config-server/config-repo/` | — | — |
| `infra/eureka-server` | Service registry | — | — |
| `infra/api-gateway` | Ingress WebFlux: xác thực external JWT, ký internal JWT, routing, CORS, correlation id | — | — |
| `shared/common-security` | Thư viện: security servlet cho downstream, internal JWT, `CanonicalRoles`, `CurrentUserProvider` | — | — |
| `shared/common-search` | Thư viện: JSON cursor, chuẩn hóa q, kiểm tra tham số và chữ ký theo resource/caller/filter; không chứa Spring/JDBC hoặc quyền nghiệp vụ | — | — |
| `user-service` | Tài khoản, role, đăng nhập/refresh/logout, hồ sơ học viên (gồm avatar Supabase và múi giờ), đổi mật khẩu | `user_db` (Compose PostgreSQL host 5440; các bảng mục tiêu học, activity, thời gian học và streak đã chuyển sang learning và bị xóa ở V19) | `/auth/**`, `/api/users/**` (trừ goal và study-time) |
| `content-service` | Course theo band, topic, knowledge point, câu hỏi (có version), gói nội dung/bài đọc, asset; snapshot grammar cho game | `content_db` (Compose PostgreSQL host 5440; V7 xóa năm bảng catalog) | `/api/content/**` trừ nhóm từ vựng/video |
| `library-service` | Catalog từ vựng/video (V1, năm bảng; V19 mở rộng CEFR/chủ đề/bộ từ), flashcard/deck, note, tiến độ video (V2, sáu bảng; bảng đoạn đã lưu không còn API) | `library_db` (Compose PostgreSQL host 5440) | `/api/content/{videos,vocabulary}/**`, `/api/content/admin/vocabulary/**`, `/api/learning-support/{flashcards,decks,notes,video-progress}/**` |
| `assessment-service` | Lượt làm bài, chấm tự động và LLM cho thi topic/course, chấm EXAMINER, kết quả (có version), bài nộp, video practice; phát `AssessmentCompleted.v2` | `assessment_db` (Compose PostgreSQL host 5440) | `/api/assessments/**` |
| `access-service` | Gói, subscription, activation key, ví điểm và sổ điểm | `access_db` (Compose PostgreSQL host 5440) | `/api/access/**` |
| `game-service` | Phòng game, trận, phiên chơi, WebSocket realtime | `game_db` (Compose PostgreSQL host 5440) | `/api/games/**`, `/ws/games/**` |
| `community-service` | Bảng tin thẻ thành tích đã xác minh (chia sẻ, thả tim/cổ vũ, theo dõi, chặn); từ 2026-12-02 không nhận chữ, ảnh hay bình luận tự do | `community_db` (Compose PostgreSQL host 5440) | `/api/community/**` |
| `notification-service` | Thông báo bền vững từ Community events, REST unread/read và STOMP push | `notification_db` (Compose PostgreSQL host 5440) | `/api/notifications/**`, `/ws/notifications` |
| `writing` (bài đã chấm) | Có hai nơi lưu, có chủ đích: bài luyện (lesson, Practice, tự do) ở learning-service; bài thi gate và EXAMINER ở assessment-service. Lịch sử Writing của học viên chỉ lấy từ learning-service. |
| `learning-service` | Placement recommendation; topic path theo course (một chuỗi cho mọi skill), bài học, Practice theo bài, mastery theo KP và KP con mã lỗi, phản hồi fix hint, thang ôn tập, course/topic progress và giao mã đề cuối; mục tiêu học, activity, thời gian học và streak; nhận kết quả thi chính thức | `learning_db` (Compose PostgreSQL host 5440; `learner_placements`, `course_progress`, `course_test_assignments`, `learning_goals`, `learning_activities`, `practice_sessions`, `study_*`; V40 tạo các bảng goal/activity/study, V51 tạo practice sessions) | `/api/learning/**`; Gateway viết lại `/api/users/me/learning-goals/**`, `/api/users/{id}/learning-goals/**`, `/api/users/me/study-sessions/**`, `/api/users/me/statistics/study-time`, `/api/learning-support/activities/**` sang đây |

Learning cấp `practice_sessions` cho Writing, Speaking và Vocabulary với thời hạn sáu giờ. Khi ghi thời gian, service xác minh ID, chủ sở hữu, loại và hạn phiên ngay trong `learning_db`; các nguồn này không gắn course và chỉ cộng vào tổng `ALL`. Endpoint cấp phiên là `POST /api/learning/practice-sessions`, dùng rate-limit tier `default` của route `/api/learning/**`.

Library owns the standalone vocabulary dictionary taxonomy in `vocabulary_topics` and vocabulary sets. These are separate from Content's curriculum `topics`; catalog reads do not call Content or synchronize curriculum topic IDs. Each sense's CEFR level lives in Library, and its IELTS band range is derived by Library domain rules rather than stored as a second level.

Content creates a child trap KP for each active error type with a parent KP. Its internal topic sequence includes children
only when Learning requests `includeErrorTraps=true`; normal curriculum reads exclude them. Learning maps tagged wrong
answers to those child IDs using its local catalog, stores weighted `error_trap` evidence without a Content request, and
uses the weakest eligible child to select parent practice sets. Result feedback resolves active error names and `fixHint`
after grading as a best-effort read. Report and tree responses nest children with learner evidence under their parent.

Chi tiết schema: [`.sdd/database/DATABASE_V5.md`](../.sdd/database/DATABASE_V5.md). Service Java tự chạy Flyway khi khởi
động (`src/main/resources/db/migration`).
Gateway giữ các path công khai nhưng trỏ từng nhóm tới chủ sở hữu mới; không còn route tổng quát
`/api/learning-support/**`. Library V2 có bốn FK `ON DELETE RESTRICT` tới catalog. Library V43 thêm `outbox_events` và relay cho nhắc ôn từ vựng hằng ngày (`library.vocabulary-review-due.v1`).

### Tìm kiếm quản trị

Bảy runtime **Content, Library, User, Access, Assessment, Learning và API Gateway** sở hữu các endpoint đọc `/search`. Sáu business owner lọc, sắp xếp, đếm và keyset trong database của mình; `common-search` chỉ cung cấp kỹ thuật dùng chung. JSON mặc định là `content,size,hasMore,nextCursor,totalElements` với tổng nullable. Count tính trước continuation; facets được mô tả riêng, không suy từ số dòng frontend đã tải. API cũ/học viên và các hành động nghiệp vụ giữ hợp đồng; Library thêm partial reorder bảo toàn thành viên chưa tải. [Contract và ma trận route](contracts/admin-search-v1.md).

Cursor ký sống mặc định 30 phút, gắn người gọi/phạm vi/bộ lọc; không giữ transaction xuyên request hoặc đóng băng dữ liệu DB. Gateway tìm metadata giám sát qua snapshot bất biến trong Redis dùng chung, TTL **60 giây từ lúc tạo**, độc lập với TTL cursor. Snapshot thiếu owner trả partial/null count; Redis lỗi trả 503. [Giám sát](contracts/system-monitoring-v1.md) không tìm nội dung message hay thay đổi peek/replay.

User phát revision tên/tombstone qua outbox; Assessment giữ projection tên để lọc/sort chất lượng giám khảo trước phân trang. Reconcile theo lô tối đa 50, HTTP ngoài transaction/khóa; search không gọi User, trả 503 khi projection chưa được khởi tạo đầy đủ. Xem [staff directory](contracts/staff-directory-v1.md). Access tìm directory sales ở User trước rồi enrich tối đa 50 ID, giữ thứ tự/cursor/count.

Trước khi dùng các API mới trong runtime: áp migrations mới, build/restart bảy owner với `common-search`, đồng bộ cấu hình Config Server và bật User directory trước khi sử dụng tìm chất lượng QA. `app.search.cursor-secret`/`app.search.cursor-ttl` được cấp qua `ADMIN_SEARCH_CURSOR_SECRET` (fallback secret JWT nội bộ hiện có)/`ADMIN_SEARCH_CURSOR_TTL` (PT30M). Mọi instance cùng owner phải dùng cùng seed; đổi seed vô hiệu cursor cũ, và bean lấy cấu hình khi khởi động. Đây là yêu cầu rollout, không ghi nhận một lần deploy hoặc kết quả đo EXPLAIN/trình duyệt.

## 3. Giao tiếp giữa service

### Đồng bộ (HTTP)

| Caller | Callee | Endpoint | Cấu hình base URL |
| --- | --- | --- | --- |
| content | access | `GET /api/access/me/subscription` (quyền Premium cho nội dung đề luyện, ngoài transaction) | `ACCESS_SERVICE_URL` (khóa `content.access.base-url`, mặc định `http://localhost:8084`) |
| assessment | content | `GET /internal/learning-content/package-versions/{id}` khi tạo attempt (ngoài transaction) | `CONTENT_SERVICE_URL` |
| content | library | `GET /api/content/vocabulary/senses`, `POST /api/content/admin/vocabulary/bulk` khi duyệt course draft và soạn lesson, bearer của tác giả | `LIBRARY_SERVICE_URL` (khóa `content.library.base-url`, mặc định `http://localhost:8081`) |
| community | user | `POST /internal/users/public-profiles`, `GET /internal/users/public-profiles/search`, bearer của người xem | `USER_SERVICE_URL` (khóa `community.user-service.base-url`) |
| community | learning | `GET /internal/learning/users/{userId}/shareables` (thành tích được chia sẻ lên bảng tin; lỗi thì `503`, không tạo thẻ); `POST /internal/learning/streaks` (streak và band mục tiêu của mục tiêu `ACTIVE` của tối đa 100 học viên một lần, thêm cạnh hồ sơ công khai; lỗi thì ẩn cả hai, hồ sơ vẫn trả) | `LEARNING_SERVICE_URL` (khóa `community.learning-service.base-url`, mặc định `http://localhost:8086`) |
| game (`VOCABULARY`) | library | `POST /internal/game-content/snapshots` | `LIBRARY_SERVICE_URL` (mặc định `http://localhost:8081`) |
| game (`GRAMMAR`) | content | `POST /internal/game-content/snapshots` | `CONTENT_SERVICE_URL` |
| learning | content | `/internal/learning-content/{topic-sequence,topics/{id}/lessons,lessons/{id},lessons/{id}/practice-sets,topics/{id}/practice-sets,topics/{id}/test-packages,practice-sets/search,practice-sets/availability,package-versions/{id}}` | `CONTENT_SERVICE_URL` (mặc định `http://localhost:8082`) |
| learning | user | `GET /internal/users/{id}/study-timezone` khi mở phiên học (lỗi thì dùng múi giờ đã lưu rồi `Asia/Ho_Chi_Minh`), `POST /internal/users/display-names` cho bảng league | `USER_SERVICE_URL` (mặc định `http://localhost:8085`) |
| notification | user | `GET /internal/users/examiner-ids` một lần mỗi lượt gửi email tổng hợp báo cáo kết quả AI cho giám khảo (job theo giờ, token nội bộ của Notification, ngoài transaction); lỗi thì bỏ lượt, báo cáo chờ lượt sau | `USER_SERVICE_URL` (khóa `notification.user.base-url`, mặc định `http://localhost:8085`) |
| access | user | `GET /internal/users/sales-staff` giữ API cũ; `GET /internal/users/sales-staff/search` và `POST /internal/users/sales-staff/lookup` cho directory cursor/nhãn (tối đa 50 ID), bearer STAFF_MANAGER/correlation của người gọi; HTTP ngoài transaction | `USER_SERVICE_URL` (khóa `access.user.base-url`, mặc định `http://localhost:8085`) |
| assessment | user | `POST /internal/users/display-names` lấy tên giám khảo cho bảng chất lượng chấm; lỗi thì bảng vẫn trả, thiếu tên | `USER_SERVICE_URL` (khóa `assessment.user.base-url`, mặc định `http://localhost:8085`) |
| assessment | user | `POST /internal/users/staff-directory/v1/lookup` khởi tạo/đối soát tên tối đa 50 giám khảo cho chỉ mục tìm kiếm QA; token dịch vụ Assessment, ngoài transaction và khóa. Tên thay đổi qua outbox `user.staff-directory-changed.v1`; xem [contract](contracts/staff-directory-v1.md) | `USER_SERVICE_URL` (khóa `assessment.user.base-url`, mặc định `http://localhost:8085`) |
| learning | assessment | `GET /api/assessments/me/statistics/study-context` xác minh bài thi của người học khi mở phiên học; `GET /api/assessments/attempts/placement/current` khi bỏ lượt giao đề đầu vào (ngoài transaction, bearer của học viên; lượt đã nộp thì không bỏ được) | `ASSESSMENT_SERVICE_URL` (mặc định `http://localhost:8083`) |
| library | access | `GET /api/access/me/subscription` for cached Premium heart capacity; `POST /internal/access/points/debit` for durable vocabulary heart/freeze purchases, outside transactions and user locks | `ACCESS_SERVICE_URL` (key `library.access.base-url`, default `http://localhost:8084`) |
| learning | access | `GET /api/access/me/points` (số dư), `POST /internal/access/points/debit` (AI grading and durable course-skill unlock purchases) | `ACCESS_SERVICE_URL` (mặc định `http://localhost:8084`) |
| learning | access | `GET /internal/access/users/{userId}/premium` (quota job Speaking, ngoài transaction và khóa) | `ACCESS_SERVICE_URL` (mặc định `http://localhost:8084`) |
| assessment | access | `GET /internal/access/users/{userId}/premium` (quota chấm essay nền, ngoài transaction và khóa) | `ACCESS_SERVICE_URL` (khóa `assessment.access.base-url`, mặc định `http://localhost:8084`) |
| learning | LLM (ngoài hệ thống) | `POST {base}/chat/completions` (OpenAI-compatible) khi chấm bài luận, ngoài mọi transaction | `LEARNING_LLM_BASE_URL`, `LEARNING_LLM_API_KEY`, `LEARNING_LLM_MODEL` |
| learning | Azure Speech (ngoài hệ thống) | Speech SDK (`client-sdk` 1.53.0), một lượt nhận dạng liên tục cho cả ghi âm, đẩy audio qua stream (không ghi file); chạy ngoài transaction. Không qua `ResilientCall` (SDK tự mở kết nối); số phân tích chạy cùng lúc bị giới hạn bằng `learning.speech.max-concurrent` | `LEARNING_SPEECH_KEY`, `LEARNING_SPEECH_REGION`, `LEARNING_SPEECH_LOCALE` |

Assessment và Content gọi LLM qua `shared/common-llm`; cấu hình, port, prompt và parser vẫn thuộc từng service. Learning giữ OpenAI-compatible client riêng để hỗ trợ ngân sách token/timeout theo từng lượt và retry transient chỉ cho các lượt chấm Speaking; các lượt chấm khác không retry. Template essay gốc chỉ ở `docs/contracts/essay-prompt-template-v*.txt`, Maven chép vào classpath Learning và Assessment.

Timer `llm.call.duration` và counter `llm.tokens` mang nhãn `service`, `model`, `purpose`, `outcome`; token thêm `direction=input|output`. Không có user hay nội dung trong metric. Provider thiếu `usage` thì không tăng counter token.

Access chạy đối soát ví với ledger theo lịch khi `access.points.reconciliation.enabled=true` (mặc định tắt). Counter `points.reconciliation.mismatch` đếm từng ví lệch; log cảnh báo chỉ có user ID và số dư/tổng ledger, không có email hay dữ liệu cá nhân. Chu kỳ mặc định là 24 giờ, tối đa 100 dòng mỗi lần (`access.points.reconciliation.interval`, `access.points.reconciliation.max-rows`). Use case chỉ đọc và báo cáo, không sửa số dư.

Các lời gọi HTTP đồng bộ dùng `shared/common-resilience`: retry tối đa một lần sau 200 ms chỉ cho lỗi kết nối/timeout và HTTP 5xx; chỉ `READ` và `IDEMPOTENT_WRITE` được retry. Circuit breaker dùng chung theo dịch vụ đích (content, access, user, assessment, library, learning, llm), mở 30 giây sau ngưỡng lỗi cấu hình; LLM có semaphore tối đa 12 lời gọi đồng thời mỗi service, riêng learning là 16. Lỗi breaker/bulkhead được client ánh xạ về contract lỗi của service gọi.

Gateway đặt connect timeout 2 giây và response timeout mặc định 15 giây. Route upload và AI của assessment dùng 120 giây; ba endpoint chấm essay của Learning dùng 60 giây và tier rate limit `ai`; POST tạo AI draft `PRACTICE_SET` và `SECTION_QUESTIONS` của Content dùng tier `ai` cùng response timeout 210 giây theo timeout LLM mặc định 180 giây. Polling, mở bản nháp và đọc allowance không đi qua tier gọi AI. Content gọi LLM như `WRITE`, không retry.

Assessment, content, game và learning gọi thẳng service đích (không qua Gateway), kèm bearer của request và `X-Correlation-Id`.
Content dùng timeout kết nối 2 giây, đọc 5 giây khi gọi Library; Library không đáp được thì Content trả 503 mã `VOCABULARY_SERVICE_UNAVAILABLE`. Library không gọi Content. Hai nơi cài snapshot game theo
cùng [contract](contracts/game-content-snapshot-v1.md). Learning gọi Content qua API nội bộ (Gateway chặn `/internal/**`,
contract [`learning-content-internal-v1`](contracts/learning-content-internal-v1.md)); Content là nơi duy nhất ghép URL media.

Content resolve asset `PUBLIC` bằng `CONTENT_MEDIA_BASE_URL` của bucket `media`; asset `PREMIUM` được cấp URL ký từ
bucket riêng tư `media-premium`. Learning chỉ xin URL ký sau khi lesson gate cho phép đọc. URL `https://` đầy đủ vẫn
được giữ nguyên; Learning và Assessment chuyển tiếp URL đã resolve, không ghép lại. Transcript nằm trong
`content_assets.text_content`: Learning trả khi bài
hoàn thành, hoặc sau khi nộp practice attempt hay set ôn; Assessment giữ trong snapshot server và trả `sectionSolutions`
khi kết quả ≥ 70%.

### Lưu trữ file (Supabase Storage)

Các service dùng chung quy ước bucket và khóa object dưới đây. Cùng chủ và cùng chính sách thì dùng chung bucket, phân
biệt bằng tiền tố khóa; khác chính sách thì dùng bucket mới; khác service thì không dùng chung bucket.

| Bucket | Công khai | Dùng để | Giới hạn | Loại file (MIME) | Chủ | Khóa thường gặp | Trạng thái |
| --- | --- | --- | --- | --- | --- | --- | --- |
| `avatars` | có | Ảnh đại diện học viên | 2 MB | png, jpeg, webp | user-service | `images/{userId}/{uuid}.{ext}` | đã có |
| `flashcards` | có | Ảnh thẻ, bìa bộ thẻ, bìa chủ đề và bộ từ vựng | 2 MB | png, jpeg, webp | library-service | `images/{userId}/{uuid}.{ext}`; bìa chủ đề/bộ từ `catalog-cover/{userId}/{uuid}.{ext}` | đã có |
| `community` | có | Ảnh bài đăng cộng đồng (ngừng nhận ảnh mới từ 2026-12-02; file cũ giữ nguyên) | 5 MB | png, jpeg, webp, gif | community-service | `community/post/{userId}/{uuid}.{ext}` | ngừng tải lên |
| `media` | có | Audio và ảnh nội dung bài học; ảnh nghĩa và audio phát âm từ vựng | 25 MB (ảnh nghĩa và phát âm từ vựng tối đa 2 MB) | mpeg, mp4, wav, ogg, png, jpeg, webp | content-service, library-service | seed: `listening/demo/ls1.mp3`; content upload API: `content-audio/{userId}/{uuid}.{ext}`; từ vựng: ảnh nghĩa `vocabulary/images/{uuid}.{ext}`, phát âm `vocabulary/pronunciation/{us\|uk}/{slug}.{ext}` | đã có |
| `speaking-recordings` | không | Ghi âm Speaking của học viên | 10 MB (nâng từ 5 MB; learning-service cần 10 MB, assessment-service vẫn giới hạn 5 MB trong code và chỉ nhận WAV) | webm, mp4, ogg, mpeg, wav | assessment-service (tiền tố `speaking/`), learning-service (tiền tố `practice/`) | `speaking/{userId}/{uuid}.{ext}`; luyện tập chấm bằng AI: `practice/{userId}/{yyyy-MM-dd}_{submissionId}/part{n}_q{nn}[_r{k}].{ext}` | đang dùng (assessment và luyện tập Speaking chấm bằng AI) |
| `media-premium` | không | Audio PREMIUM và PDF tài liệu bài học, chỉ phát bằng URL ký | 25 MB (PDF tối đa 20 MB) | mpeg, mp4, wav, ogg, pdf | content-service | audio như `media`; tài liệu `lesson-document/{userId}/{uuid}.pdf` | đã có; cần thêm `application/pdf` vào loại file cho phép |

Content lưu `access_tier` cùng asset. `PUBLIC` dùng URL công khai của `media`; `PREMIUM` dùng URL ký của
`media-premium` với TTL 900 giây. Learning kiểm tra lesson gate trước khi Content tạo URL ký. URL ký chỉ giữ ở response,
không lưu vào DB hoặc log; frontend có thể xin URL mới khi URL hiện tại hết hạn.

Ví dụ URL công khai và URL ký, cùng các quy tắc tạo, kiểm tra khóa và giới hạn TTL, được ghi trong
[`shared/common-storage/README.md`](../shared/common-storage/README.md).

### Bất đồng bộ (RabbitMQ)

Tên exchange, routing key, header và hình dạng payload của event dùng chung nằm ở `shared/common-events`
(`PointsGrantMessaging`, `AssessmentMessaging`, `CommunityMessaging`, cùng record payload và helper `MessageRetry`,
`RetryTopology` cho hai queue grant). Đổi chúng phải đổi module và file trong `docs/contracts/` cùng lúc.
Service consumer sở hữu queue, retry queue và DLQ của mình, kể cả tên của chúng: topology retry của Learning
(assessment), Access (grant) và Notification (community, dùng header `community-retry-count`) giữ ở service.

```text
assessment: SubmitAssessmentAttemptUseCase -> AutoGradeAttemptService (mọi câu tự chấm được)
            hoặc FinalizeAssessmentResultUseCase (người chấm)
  -> AssessmentResultCompleter -> AssessmentCompletedEventFactory -> outbox_events (cùng transaction)
  -> OutboxRelayScheduler / OutboxRelay (`common-outbox`) -> AmqpOutboxPublisher (publisher confirm)
  -> exchange assessment.events, routing key assessment.completed.v2
assessment: khi bật `assessment.placement.speaking-grading.enabled`, ghi `SpeakingGradingRequested.v1` vào outbox cùng transaction;
            consumer kết quả chấm lưu trạng thái idempotent rồi chỉ hoàn tất placement khi Writing và Speaking đã xong
            hoặc Speaking quá hạn 10 phút (lỗi ghi nhận `partial`, không chuyển người chấm)
learning: PlacementSpeakingRequestedListener (ack thủ công, chống trùng theo event/attempt)
  -> queue learning.placement-speaking-grading.requested.v1 (retry có TTL, vi phạm contract/hết lượt -> DLQ)
  -> placement_speaking_jobs -> job claim `FOR UPDATE SKIP LOCKED`
  -> tải WAV từ common-storage, gọi Azure Speech và SpeakingGrader ngoài transaction
  -> placement_speaking_outbox / relay -> SpeakingGradingCompleted.v1 -> Assessment
  (luồng placement không trừ point, không dùng quota luyện tập, không ghi mastery)
learning: AssessmentCompletedListener (ack thủ công)
  -> queue learning.assessment-completed.v2 (retry qua ...v2.retry có TTL, vi phạm contract/hết lượt -> ...v2.dlq)
  -> AssessmentCompletedParser -> ApplyAssessmentResultUseCase (một transaction, khóa theo user):
     version theo (attempt, result_version) -> kp_evidence -> TOPIC_GATE dùng lần giao mã đề -> chèn bài ôn
     (mastery < 0.6; stage ban đầu xét lúc học viên mở bài ôn, vì consumer không gọi Content)
```

Contract: [`docs/contracts/assessment-completed-v2.md`](contracts/assessment-completed-v2.md). Bằng chứng gắn với user nên áp
dụng được ngay, kể cả khi học viên chưa gọi API học.

Luồng `SubscriptionGranted` của Access thông báo cho người dùng khi kích hoạt mã Premium:

| Producer | Consumer | Queue / retry / DLQ | Contract |
| --- | --- | --- | --- |
| Access `ActivateKeyUseCase` ghi `SubscriptionGranted` vào `outbox_events` cùng transaction; relay dùng chung (`common-outbox`) publish với confirm tới exchange `access.events`, routing key `access.subscription-granted.v1` | Notification `SubscriptionGrantedListener` gọi `RecordSubscriptionGrantedUseCase`; `eventId` chống ghi thông báo trùng | `notification.subscription-granted.v1`; retry `notification.subscription-granted.v1.retry`; DLQ `notification.subscription-granted.v1.dlq` | [`subscription-granted-v1.md`](contracts/subscription-granted-v1.md) |
| Library `QueueVocabularyReviewDueUseCase` (lịch hằng ngày 08:00 giờ Việt Nam) ghi `VocabularyReviewDue` vào `outbox_events`, mỗi học viên một dòng mỗi ngày; `LibraryOutboxRelay` publish có confirm tới exchange `library.events`, routing key `library.vocabulary-review-due.v1` | Notification `VocabularyReviewDueListener` gọi `RecordVocabularyReviewDueUseCase`; `eventId` chống ghi thông báo trùng | `notification.vocabulary-review-due.v1`; retry `notification.vocabulary-review-due.v1.retry`; DLQ `notification.vocabulary-review-due.v1.dlq` | [`vocabulary-review-due-v1.md`](contracts/vocabulary-review-due-v1.md) |
| Assessment ghi `SpeakingGradingRequested.v1` vào `outbox_events` cùng giao dịch submit khi cờ bật; Learning lưu job theo event/attempt, chấm qua storage/Azure/LLM rồi ghi `SpeakingGradingCompleted.v1` vào `placement_speaking_outbox`; Assessment áp kết quả idempotent | Learning `learning.placement-speaking-grading.requested.v1` (retry/DLQ); Assessment `assessment.placement-speaking-grading.completed.v1` (retry/DLQ) | Hai consumer ACK sau commit; timeout Speaking 10 phút hoàn tất placement dạng partial | [`speaking-grading-requested-v1.md`](contracts/speaking-grading-requested-v1.md), [`speaking-grading-completed-v1.md`](contracts/speaking-grading-completed-v1.md) |
| Bài thi đầu vào, thi chủ đề, thi cuối khóa và official practice: Assessment ghi `EssayGradingRequested.v1` cùng giao dịch submit và đánh dấu job essay `PROCESSING`; Learning chấm bằng bộ chấm Writing của khóa học/luyện tự do, giữ kết quả đầy đủ, ghi `EssayGradingCompleted.v1` vào `placement_speaking_outbox` | Learning `learning.essay-grading.requested.v1` (retry/DLQ); Assessment `assessment.essay-grading.completed.v1` (retry/DLQ) | Essay lỗi hoặc hết hạn mức chuyển giám khảo ngay; không được trả lời trong 10 phút thì gửi lại (tối đa 2 lần) rồi chuyển giám khảo | [`essay-grading-v1.md`](contracts/essay-grading-v1.md) |
| Giám khảo xử lý báo cáo kết quả AI: Learning ghi `AiResultReportResolved.v1` vào `placement_speaking_outbox` cùng giao dịch quyết định, relay publish lên exchange `learning.events`; Notification tạo thông báo trong hộp thư và gửi email theo đường email học tập. Hoàn point đi qua `reward_grants` (lý do `AI_GRADING_REFUND`) như mọi grant khác | Notification `notification.ai-result-report-resolved.v1` (hộp thư + push) và `notification.learning-ai-result-report-resolved.v1` (email), mỗi queue có retry/DLQ; báo cáo mới (`AiResultReportCreated.v1`) vào `notification.learning-ai-result-report-created.v1` để gửi email tổng hợp cho giám khảo | Cả hai idempotent theo `eventId`; ACK sau commit | [`ai-result-report-v1.md`](contracts/ai-result-report-v1.md), [`access-points-v1.md`](contracts/access-points-v1.md) |
| User `ForgotPasswordUseCase` ghi token hash và `PasswordResetRequestedV1` trong cùng transaction; relay dùng chung (`common-outbox`) publish có confirm, sau đó xóa payload | Notification `PasswordResetRequestedListener` gửi SMTP và deduplicates bằng `eventId` | `notification.password-reset-requested.v1` (+ retry, DLQ) | [`password-reset-requested-v1.md`](contracts/password-reset-requested-v1.md) |
| User `DeleteMyAccountUseCase` đánh dấu `DELETED`, ẩn danh PII, thu hồi refresh/access token và ghi `UserDeletedV1` vào `outbox_events` cùng transaction; `UserOutboxRelay` phát tới `user.events` (`user.deleted.v1`) | Mỗi service consumer ghi tombstone `deleted_users`, xóa/ẩn danh dữ liệu theo lô (và file Supabase Storage ngoài transaction) | `<svc>.user-deleted.v1` (+ retry, DLQ) cho `learning`, `assessment`, `library`, `access`, `notification`, `game`, `community`, `content` | [`user-deleted-v1.md`](contracts/user-deleted-v1.md) |
| User: mọi use case thu hồi phiên (đăng xuất, thu hồi một/tất cả/tất cả trừ phiên hiện tại, đổi/đặt lại mật khẩu, thao tác admin, phát hiện dùng lại refresh token, phiên hết hạn) ghi `UserSessionsRevokedV1` vào `outbox_events` cùng transaction thu hồi refresh token (`SessionRevocationOutbox`); `UserOutboxRelay` phát tới `user.events` (`user.sessions-revoked.v1`) | Notification `UserSessionsRevokedListener` tắt thiết bị push của các phiên đó (thiết bị lưu `session_id` = claim `sid` khi đăng ký); `eventId` ghi vào `processed_session_revocations` cùng transaction, ACK sau commit | `notification.user-sessions-revoked.v1` (+ retry TTL, DLQ) | [`user-sessions-revoked-v1.md`](contracts/user-sessions-revoked-v1.md) |

Lỗi xử lý tạm thời được chuyển qua retry queue; lỗi payload hoặc vi phạm contract được dead-letter. Retry queue trả message về đúng exchange nguồn với routing key ban đầu, nên consumer nhận lại đúng contract (`RetryTopologyTest`). Khi Community park message vào DLQ, consumer ghi routing key gốc vào header `x-original-routing-key`, vì routing key của dead-letter là tên DLQ; replay đọc header này để gửi lại đúng đường. Content và Game không có outbox: bảng đã bị xóa vì không có service nào đọc event của hai bên.

### Correlation ID và metric

`common-observability` đặt `correlationId` trong MDC cho mỗi request và chuyển tiếp header `X-Correlation-Id` qua HTTP
client. Với event đi qua outbox, adapter ghi giá trị MDC vào cột nullable `correlation_id` ngay lúc lưu: `outbox_events`
ở Assessment, Community, Access, User, `reward_grants` ở Learning và `placement_speaking_outbox` ở Learning. Relay có thể chạy ở thread khác; publisher đọc id đã lưu
và gửi header RabbitMQ `x-correlation-id`, không đưa id vào payload. Event cũ hoặc do scheduler tạo không có id thì bỏ
header; listener tạo context mới và xóa MDC sau khi xử lý.

### Tracing và log tập trung (tùy chọn)

Tracing dùng Micrometer Tracing với OpenTelemetry và gửi OTLP. Mặc định tắt (`TRACING_ENABLED=false`), nên chạy thường không đổi hành vi. Khi bật, Gateway và các service gửi span tới Alloy (`OTLP_TRACES_ENDPOINT`, mặc định `http://alloy:4318/v1/traces`); Alloy chuyển trace tới Tempo. Alloy cũng đọc log container và đẩy vào Loki. Grafana đọc cả Tempo và Loki, nhảy hai chiều giữa log và trace.

- `traceId` nằm trong MDC và log JSON cùng `correlationId`. Hai id này khác nhau, và không id nào là label Loki.
- Trace context của event qua outbox được lưu trong cột `trace_context` cạnh `correlation_id` (Access V9, Assessment V22, Community V10, Learning V42), rồi đi qua RabbitMQ bằng header W3C `traceparent`.
- Hạ tầng nằm trong `docker-compose.observability.yml`, chạy cùng `docker-compose.yml` với profile `observability`. Cần `GRAFANA_ADMIN_PASSWORD` trong `.env`. Chỉ Grafana publish cổng, và chỉ trên `127.0.0.1:3000`; Loki, Tempo và Alloy không mở ra host.
- Grafana tự nạp datasource và dashboard từ `infra/grafana/provisioning`. Dashboard `ieltspath-overview` (tổng quan, lưu lượng, tài nguyên, hàng đợi, đăng nhập và chấm AI) chỉ dùng metrics Prometheus. Sửa trên giao diện không lưu được; hãy export JSON và thay file trong `dashboards/`.

Các service Java mở `/actuator/prometheus` trong mạng nội bộ; Gateway không route actuator của service khác. Cổng 8080
của Gateway là cổng public nên không phát metric ở đó: Gateway phục vụ `/actuator/prometheus` trên cổng riêng
`GATEWAY_METRICS_PORT` (9464 trong Compose, không publish ra ngoài; không đặt biến thì không mở cổng), gồm cả
`rate_limit_rejected_total`, `rate_limit_backend_errors_total` và `gateway_auth_revocation_errors_total`. Metric
`dead_letter_messages{queue}` là gauge độ sâu DLQ hiện tại ở mọi service có consumer RabbitMQ. Nếu broker
không trả được số lượng, gauge trả `NaN` để biểu thị trạng thái chưa biết. `infra/prometheus/rules/dead-letters.yml` cảnh
báo khi một DLQ còn tin hoặc không đọc được quá 10 phút; cảnh báo chỉ tồn tại khi chạy profile `observability` và repo
chưa cấu hình nơi nhận (Alertmanager).

## 4. Mô hình bảo mật

```text
Client --external JWT--> Gateway: kiểm issuer, subject UUID, role hợp lệ
       Gateway --ký internal JWT (HMAC, issuer riêng, ~60 s)--> service trong internal-jwt-paths
       Service Java: CommonSecurityAutoConfiguration -> CurrentUserProvider -> controller
```

- `user-service` ký external HMAC JWT và chỉ lưu refresh token dạng hash; refresh token dùng một lần.
- Gateway (WebFlux) có `SecurityWebFilterChain` riêng; `InternalJwtGatewayFilter` thay header Authorization cho các path
  trong `internal-jwt-paths`. Public: `/auth/login|refresh|logout|forgot-password|reset-password|google`, `/api/users/register`,
  `/ws/games/**`.
- Downstream không bao giờ tin header `X-User-*`; test MVC của user-service chứng minh token external và header giả bị từ chối.
- Role chuẩn (`CanonicalRoles.ALL`): `ADMIN`, `CUSTOMER`, `CONTENT_AUTHOR`, `EXAMINER`, `SALES_STAFF`. Đăng ký công khai
  chỉ tạo `CUSTOMER`.
- Trong quản lý user, ADMIN không ngang quyền nhau: chỉ quản trị viên gốc (`users.root_admin`, một tài khoản, chỉ đặt
  bằng SQL; demo là `admin@ielts.demo`) được phân quyền, cấp ADMIN và khóa/đặt lại mật khẩu admin khác; không ai đổi
  tài khoản gốc qua API. Đây là cờ trong DB, không phải role mới (`AdminManagementPolicy`, `docs/contracts/user-management-v1.md`).
- Từ 2026-12-07, với tài khoản người khác ADMIN chỉ: xem, tạo tài khoản nhân sự, phân quyền (admin gốc), đặt lại mật khẩu,
  khóa (bắt buộc lý do)/mở khóa và điều chỉnh point. ADMIN không sửa họ tên, SĐT, hồ sơ học tập và không có thao tác xóa
  tài khoản (khác SRS v1 FT-08 và màn User Detail của FDS v1). Mỗi thao tác tạo, phân quyền, khóa, đặt lại mật khẩu ghi
  `actorId` vào `auth_audit_events` (best-effort, giữ 365 ngày); lịch sử point nằm ở access-service.
- Chạy lại dead-letter: `/api/{access,assessments,learning,notifications,content,community,games,library}/admin/dead-letters`,
  mọi ADMIN; log ghi id người chạy, hàng đợi, `max`, số đã chuyển và còn lại. Mọi service có consumer đều đăng ký đủ DLQ
  của mình, kể cả DLQ `user-deleted` của Content, Community, Game, Library (Gateway chuyển `/api/library/admin/**` tới
  Library); test chặn DLQ mới mà thiếu route ở Notification và các service mới thêm. Listener
  kiểm routing key thì chạy lại qua exchange nguồn, còn lại gửi thẳng về queue. `GET .../{queue}/messages` chỉ trả
  metadata, không trả nội dung tin. Chạy lại dừng giữa chừng trả 503 kèm số đã chuyển (`shared/common-events/README.md`).
- Hai secret tách biệt: `EXTERNAL_JWT_SECRET`, `GATEWAY_INTERNAL_JWT_SECRET` (Base64, ≥ 32 byte). Giá trị không ghi trong
  tài liệu. Game WebSocket xác thực bằng ticket ngắn hạn cấp qua REST (`/ws/games/**` là public ở Gateway).

## 5. Kiến trúc bên trong service

### Service Java (DDD + Clean Architecture)

```text
api ----------> application ----------> domain
                     |                    ^
                     v                    |
               (application/port)   infrastructure (JPA entity/repository, mapper, adapter, client, messaging)
```

- `domain`: aggregate, entity, value object, domain exception, repository contract. Không phụ thuộc Spring/JPA/HTTP.
- `application`: `*UseCase`, command/result (và query ở community, library); gọi repository contract. Assessment
  và game có thêm `application/port` cho client, outbox, WebSocket ticket; user-service dùng `domain/repository`.
- `infrastructure`: `*JpaEntity`, `*JpaRepository`, MapStruct mapper, `*RepositoryAdapter`, HTTP client, messaging.
- `api`: controller, DTO, `GlobalExceptionHandler` → `ErrorResponse`, filter log có `X-Correlation-Id`.
- Thực tế còn thực dụng: use case dùng `@Service`/`@Transactional` của Spring.
- Learning (service lớn nhất) chia thêm thành module con theo layer trước: `learning.<api|application|domain>.<module>.<lớp con>`
  với module `curriculum`, `practice`, `review`, `mastery`, `writing`, `speaking`, `assessment`, `gamification`, `staff`,
  `study` và `shared`. `infrastructure` không chia theo module (theo kỹ thuật: `persistence`, `client`, `messaging`,
  `scheduler`, `config`, `adapter`, `cache`), nên các luật ArchUnit theo layer giữ nguyên. Hai luật mới kiểm vòng phụ thuộc
  giữa các module con của `application` và `domain`: hiện `application` còn 39 cạnh nằm trên vòng (chín module đan vào nhau,
  quanh `practice`, `review`, `mastery`, `curriculum`), `domain` còn một vòng `practice` ↔ `review`; tất cả nằm trong
  `archunit_store`, cạnh mới thì test đỏ. Gỡ vòng là việc về sau, không thuộc lần chia module này.
- Learning đọc Content qua năm cổng hẹp trong `application.shared.port`: `CurriculumContent` (topic, lesson, tài liệu bài),
  `PracticeContent` (bộ luyện tập, package version), `TestPackageContent` (đề topic/course/placement, mốc practice test),
  `KnowledgeContent` (tiên quyết, gợi ý) và `GradingContent` (rubric, mã lỗi). `LearningContentClient` kế thừa cả năm
  để `RestLearningContentClient` là adapter duy nhất; nhãn `target` của metric `learning.remote_call.in_transaction`
  là tên cổng hẹp đã khai báo method.
## 6. Luồng chính

### Đăng nhập và token

```text
Client -> Gateway (public /auth/login) -> user-service LoginUseCase -> UserRepository
       -> AuthTokenIssuer -> external JWT + refresh token (hash trong user_db) [+ cookie nếu APP_AUTH_COOKIE_ENABLED]
```

Google sign-in uses `POST /auth/google`: the User Service validates Google's RS256 ID token through its private Nimbus
decoder/JWKS cache, links by provider subject or verified email, then issues the standard auth token and cookies. Linking
a password account clears its password and revokes refresh tokens under `UserLock`. The JWKS request uses bounded
connect/read timeouts and does not replace the application's normal external `JwtDecoder`.

`RefreshTokenUseCase` hash token nhận vào, chỉ consume token còn hiệu lực một lần, kiểm user active rồi phát cặp mới.

### Học topic và bài (Learning Service)

```text
GET /api/learning/placement-test/options -> Learning assignments + Content internal placement-packages?pool=...
  -> số đề theo pool, quota 3 assignment/24h, band placement mới nhất, assignment đang mở
POST /api/learning/placement-test/assignments -> gán đề theo pool; POST .../assignments/{id}/release -> bỏ assignment chưa làm
(placement không bắt buộc: không route học nào đòi learner_placements; Assessment độc lập giới hạn 3 lượt bắt đầu/24h)
GET /api/learning/courses -> refresh từ Content topic-sequence + course_progress + learner_placements
  -> danh sách course theo band, recommended lấy từ placement (chỉ gợi ý; mọi course luôn mở)
GET /api/learning/topics -> một lần gọi Content topic-sequence -> knowledge_point_catalog + topic_progress (course_id,
  skill, has_topic_test, sequence_order) -> trạng thái theo từng course: PASSED / IN_PROGRESS (topic đầu chưa đạt
  trong course) / LOCKED; mọi course đều mở và chuỗi không tách skill
GET /api/learning/lessons/{id} -> Content trả block VOCABULARY cùng danh sách vocabularySenseIds theo thứ tự;
  client có thể lấy chi tiết qua Library GET /api/content/vocabulary/senses?ids=...; block không chặn hoàn thành bài
POST /api/learning/lessons/{id}/exercises/{blockId}/submissions -> khóa theo user -> cổng (REVIEW_REQUIRED: bài ôn chờ
  của lesson trước hoặc cùng skill, TOPIC_LOCKED, LESSON_LOCKED, PRACTICE_REQUIRED: Practice lesson trước phải đạt)
  -> chấm answer-spec-v1 -> bằng chứng lần nộp đầu; xong bài không tạo bài ôn;
  topic không có thi cuối thì PASSED khi xong mọi bài
POST /api/learning/lessons/{id}/practice-attempts -> nộp -> lời giải; lần nộp đầu của package chưa lộ ghi bằng chứng
  practice_set; < 70% tạo bài ôn cho KP < 70% (còn package chưa lộ); lưu lesson_practice_passes khi bài qua Practice
GET /api/learning/topics/{id}/lessons -> topic LOCKED vẫn trả danh sách bài, mọi bài LOCKED (đọc trước lộ trình);
  mở bài của topic đó vẫn 403 TOPIC_LOCKED
GET /api/learning/reviews/{id} -> có thể giao set, hoàn tất THEORY nếu không còn lý thuyết, hoặc chuyển SKIPPED nếu
  không còn package chưa xem; GET sau set trượt thứ hai mở phiên chẩn đoán nếu chưa có phiên; session không có probe
  được kết luận ngay và diagnosticSessionId trả null
POST /api/learning/reviews/{id}/submissions -> mỗi set một lần, luôn có lời giải; đạt >=70% -> DONE;
  bài ôn chặn trượt lần 1 hoặc 3 -> THEORY (lần 3: REPEATED_FAIL), lần 2 -> chờ GET kế tiếp để chẩn đoán;
  tới N set trượt (learning.review.unblock-after-failed-sets, mặc định 4, tối thiểu 4) -> vẫn PENDING nhưng
  blocking=false và vào giỏ ôn; bài ôn tùy chọn có một set, đạt -> DONE, trượt -> SKIPPED
POST /api/learning/reviews/{id}/theory-check -> không ghi bằng chứng -> PRACTICE; bài học bị archive được xem như
  không có lý thuyết để đọc, GET tự hoàn tất THEORY và theory-check vẫn hợp lệ
POST /api/learning/topics/{id}/test-assignments -> REVIEW_REQUIRED, PRACTICE_REQUIRED (mọi bài phải qua Practice),
  TEST_LOCKED -> một mã đề dùng một lần, xoay vòng theo package
POST /api/learning/courses/{id}/test-assignments -> cần mọi topic trong course PASSED -> một COURSE_TEST assignment
  -> Assessment attempt COURSE_GATE -> đạt >= 70% thì course_progress PASSED; không chặn topic khác
```

Số set trượt được đếm từ các dòng `review_sets` đã nộp trượt sau `review_items.failures_counted_from`; null nghĩa là
đếm toàn bộ lịch sử. Mỗi lần nâng lại bài ôn thành chặn tạo mốc mới, không xóa hay sửa `review_sets`. Hạ cấp giữ bài ôn
`PENDING`, nhưng nó không chặn lesson sau, Practice hoặc thi topic; trong cùng transaction nó cũng được gỡ khỏi danh sách
`waiting_on_review_ids` của bài ôn gốc. Một bài ôn chỉ thành `SKIPPED` do hết gói khi không còn package chưa xem.

Chẩn đoán dò ngược bắt đầu cho bài ôn chặn sau set trượt thứ hai hoặc hết gói, tối đa ba tầng và sáu probe. Lỗi Content
khi GET phải trả 503 trước khi giao set. Không có KP tiên quyết thì phiên kết luận `NO_PREREQUISITES` mà không tạo probe;
probe thiếu set không còn ghi nhận gì (bảng `content_gap_signals` giữ nguyên nhưng không ai ghi hay đọc), còn `SKIPPED` và `NO_SET` có nghĩa là chưa biết, không phải KP hổng. Chỉ cho
bỏ qua phiên sau ít nhất một probe `ANSWERED`; probe đang mở được đánh dấu `SKIPPED` và nhả package. Probe submission
replay đọc response đã lưu trước mọi lời gọi Content. Bài ôn do chẩn đoán sinh ra không mở phiên chẩn đoán khác.
Nếu KP chẩn đoán không thuộc bài học, theory rỗng, scope `NO_LESSON`, và bỏ qua bước THEORY.

`GET /api/learning/review-basket` đặt bài ôn chặn ở `required`. Nhóm `weak` gồm bài ôn đã hạ cấp (`UNBLOCKED`), KP
`PRIORITY` không có bài ôn đang mở nhưng có bài học hoàn thành dạy KP và còn package vượt reserve; nhóm `due` gồm KP
đến hạn và tối đa 10 KP decay có `last_evidence_at` cũ nhất. Decay được đánh dấu ở `kp_mastery_profiles.decayed_from_tier`
khi job chuyển KP đủ dữ liệu từ `CONSOLIDATE`/`MAINTAIN` sang `INSUFFICIENT`; chỉ ghi từ lúc triển khai, không backfill.
Badge `due` đếm cùng tập với giỏ ôn. Start mới `PRIORITY`/`DECAYED` kiểm bài học, paywall, lọc package
`requiredFeatureKey` nếu không Premium, và giữ reserve trước khi tạo bài ôn tùy chọn có trigger tương ứng; start
`CONSOLIDATE`/`MAINTAIN` giữ luật lọc gói cũ. Start trả `409 NO_UNREVEALED_SET` nếu số package chưa xem không vượt reserve.

`ReviewReevaluation` quyết định bài ôn sau thi bằng điểm lưu trong `kp_mastery_profiles` theo `learning.mastery.policy`;
`GET /api/learning/mastery` vẫn dùng `MasteryCalculator` (SRS FT-26). Luyện tự do không tạo bài ôn chặn, nhưng có thể
tạo bài ôn tùy chọn `ERROR_PATTERN` khi KP bẫy làm KP cha thành `PRIORITY`.

Các use case `GetReview`, `SubmitReview`, `SubmitTheoryCheck`, `GetDiagnosticProbe`, `SubmitDiagnosticProbe`,
`SkipDiagnostic`, `StartBasketReview` và `GetReviewBasket` chuẩn bị Content ngoài transaction/khóa học viên rồi khóa,
đọc lại và kiểm tra dữ liệu trước khi ghi. Khi triển khai rollback image cũ sau V56/V57, trước tiên phải chạy
[`rollback-data-fixup.sql`](../plans/261118-1825-adaptive-review-flow-fixes/reports/rollback-data-fixup.sql), vì binary cũ
không đọc được các enum mới. V56–V58 thêm cột và nới CHECK; V56 cũng gán `NO_PREREQUISITES` cho các phiên đã kết luận
không có probe. Flyway không rollback các migration này.

Learning không gọi Content, Access, User hay LLM khi đang giữ transaction hoặc khóa học viên. Cách làm theo từng tình huống:
(1) dữ liệu luôn cần thì đọc trước khi mở transaction; (2) dữ liệu chỉ cần sau khi luật DB đã chạy thì use case chạy qua
`RemoteReads`: transaction dừng ở lời gọi chưa có câu trả lời (rollback, không giữ gì), lời gọi được thực hiện khi không giữ gì,
rồi luật chạy lại với câu trả lời. Lời gọi và thứ tự giữ nguyên như trước, nên lỗi từ service khác vẫn dừng request ở đúng điểm cũ;
(3) việc tùy chọn cần Content (bài ôn lỗi bẫy `TrapReviewCompletion`, bài ôn tiêu chí Writing/Speaking
`CriterionReviewCompletion`) chỉ chọn ứng viên trong transaction và được tạo sau commit trong một transaction ngắn; lỗi ở bước này
được ghi log và không hủy bài nộp. Endpoint chỉ đọc không mở transaction quanh lời gọi từ xa. `RemoteCallGuard` đếm lời gọi trong
transaction (`learning.remote_call.in_transaction`) và ném lỗi khi `learning.remote-call-guard=FAIL`, mặc định của test và của
`docker-compose.yml` local.

Khi nộp `TOPIC_GATE`/`OFFICIAL_PRACTICE`, essay có nội dung được Learning chấm miễn phí qua outbox
`EssayGradingRequested.v1`/`EssayGradingCompleted.v1`. Lỗi, thiếu cấu hình hay hết quota tạo bài độc lập nguồn `TEST`
trong hàng chờ chung. Assessment phát kết quả tạm chỉ gồm câu đã chấm, rồi một version đủ khi giáo viên chấm hết,
giữ `completedAt`. `COURSE_GATE` luôn gửi essay có nội dung vào hàng chung; AI chỉ xem trước. Essay trống được 0,
không tạo job. Khóa theo attempt ngăn hai giáo viên phát trùng version; QA và comparison được ghi cùng transaction.
`MOCK` có luồng riêng: AI chấm Writing/Speaking khi nộp, kể cả tự nộp; draft đã lưu được chấm,
phần trống có band 0. Lỗi chấm tạo kết quả partial, Learning hoàn phí và Assessment trả lượt 24h. Sau AI, học viên Premium
có thể nhờ examiner chấm lại từng kỹ năng bằng credit (một mỗi essay, một cho Speaking); kết quả tạo version mới và tính lại
overall, không phát mastery Writing/Speaking. Xem [`contracts/mock-exam-v1.md`](contracts/mock-exam-v1.md).

Examiner chấm xong một bài Writing gửi từ lesson/Practice/free writing: Assessment ghi `assessment.human-review-completed.v1`
(band tiêu chí và mã lỗi, hoặc PASS/FAIL theo checklist với bài viết ngắn, không có văn bản) cùng transaction với kết quả.
Learning áp kết quả vào mastery như bài AI, chỉ khi bài đó là bài được tính của đề (`questionId`): evidence `human_review`
thay evidence AI của cùng bài, mã lỗi đã duyệt thành evidence `error_trap`, và tạo tối đa 2 bài ôn không chặn. Bài khác của
cùng đề chỉ nhận nhận xét và điểm cần học.
Bài free writing (kho luyện tập, không thuộc lesson) là ngoại lệ, giống khi AI chấm: không ghi evidence, không đổi mastery, không tạo
bài ôn; học viên chỉ đọc "điểm cần học". Xem `docs/contracts/human-review-completed-v1.md`.

Gợi ý Reading (`question_versions.hint`, Content V13) do Content lưu và trả qua
`/internal/learning-content/lessons/{id}`; Learning Service Java quyết định hiển thị cho câu `FILL` hoặc `CHOICE`
hợp lệ có ≥3 lựa chọn (TFNG hỗ trợ options thiếu/rỗng). Câu từng sai trong cùng user/bài/khối mở gợi ý khi khối chưa đạt,
giữ cả khi câu đúng ở lần sau nhưng khối vẫn trượt; khối đạt thì `hint = null`. Lịch sử lấy từ mọi
`lesson_exercise_submissions.response.results`; replay `requestId` trả response đã lưu, không đổi evidence/mastery lần nộp đầu.

### Catalog, thư viện cá nhân và game

```text
Client -> Gateway -> library: từ vựng/video, flashcard/deck, note, tiến độ và đoạn video đã lưu
Client -> Gateway -> user: POST/GET activity (giữ prefix /api/learning-support)
Client -> Gateway -> game: tạo phòng/phiên chơi -> chọn snapshot theo learningDomain
                              VOCABULARY -> library; GRAMMAR -> content
```

Năm bảng catalog và sáu bảng thư viện cá nhân thuộc `library_db`; mục tiêu học, `learning_activities` và dữ liệu thời gian học thuộc `learning_db` (các bảng cũ trong `user_db` đã bị xóa ở migration V19, nên dữ liệu phải được chép sang learning trước); streak do `learner_streaks` của learning giữ.
Game lưu snapshot để chơi; hai service cung cấp cùng request/response nội bộ.

### Kết quả thi → mastery

Học viên lấy mã đề từ learning (`POST /api/learning/topics/{id}/test-assignments`), tạo attempt bằng
`packageVersionId` (assessment đọc đề từ content, tự suy loại attempt), nộp bài → assessment tự chấm câu khách quan
(câu không chấm được thì chờ người chấm) → `AssessmentCompleted.v2` (mục 3) → Learning Service ghi bằng chứng, đề cuối đạt
≥ 70% thì topic PASSED; `GET /api/learning/mastery` và `GET /api/learning/topics` phản ánh kết quả. Học viên xem điểm,
đúng/sai ở `GET /api/assessments/attempts/{id}/result`; lời giải chỉ hiện khi đạt ≥ 70%.

Assessment không gọi User lấy goal; attempt mới và event có `learning_goal_id` null. Consumer Learning không gọi
HTTP và không cần path hoặc trạng thái học có sẵn. Trong một transaction khóa theo user, version bằng/cũ bị bỏ qua;
version cao hơn thay evidence của attempt. `PLACEMENT` lưu `overall_band` mới nhất (Assessment tự chấm: Listening/Reading theo
% đúng, Writing theo bài luận đã chấm, Speaking chỉ khi có cấu hình; kỹ năng chưa chấm được bị bỏ khỏi kết quả. Band tổng là
trung bình các kỹ năng có band, làm tròn 0.5 rồi giới hạn theo pool 3.0/5.0/9.0), không ghi mastery hay đổi trạng thái topic;
band chỉ dùng để đánh dấu course được gợi ý. `TOPIC_GATE` tìm assignment cùng user/package version, còn mở và đã giao
trước khi attempt hoàn tất; lần giao được consume cả khi trượt; đạt ≥70% ghi `passed_at` một chiều. `COURSE_GATE` dùng
quy tắc tương tự cho `course_test_assignments`; đạt ≥70% ghi `course_progress.passed_at`. ACK sau commit; topic kế trong
cùng course mở theo trạng thái suy ra khi đọc. Course test không chặn topic hay course khác.

## Scheduler và nhiều instance

Bảng dưới liệt kê các job nền và cách mỗi job tránh xử lý trùng khi chạy nhiều instance; job mới phải thêm một dòng vào đây. Cơ chế chống xử lý trùng theo mã đang chạy:

| Service | Job / lịch | Cơ chế cạnh tranh | HTTP/LLM khi giữ khóa hoặc transaction |
|---|---|---|---|
| game | `RocketRoundScheduler` | Khóa hàng trận (`FOR UPDATE`) và kiểm trạng thái vòng khi settle; hai lịch trùng không đóng vòng hai lần | Không |
| game | `SoloTimeoutScheduler` | Khóa trận và người chơi (`FOR UPDATE OF m,p`), kiểm deadline; hai lịch trùng chỉ trừ một mạng | Không |
| game | `LobbySeatScheduler` | Khóa hàng phòng (`FOR UPDATE`) rồi kiểm lại hạn giữ chỗ trước khi cho rời phòng; hai lịch trùng chỉ cho rời một lần | Không |
| game | `RoomEventChannelSupervisor` | Mỗi instance tự đăng ký lại Redis pub/sub của nó | Không |
| notification | `NoticePushChannelConfig` | Mỗi instance tự đăng ký lại Redis pub/sub của nó | Không |
| notification | `PushDeliveryScheduler` | Claim batch bằng `FOR UPDATE SKIP LOCKED`; lease/fencing lưu trong Notification DB | Firebase call ngoài transaction; delivery bền trong PostgreSQL |
| các service đã chuyển sang `common-outbox` (user, library, access, community, assessment, learning: `placement_speaking_outbox`) | `OutboxRelayScheduler` | Giành lô bằng lease: một câu `UPDATE ... SET next_attempt_at = now()+lease ... FOR UPDATE SKIP LOCKED RETURNING` trong transaction ngắn; publish có confirm **ngoài** transaction, không giữ khóa dòng; lỗi thì backoff `2^n` giây (trần 1 giờ) tới `max-attempts` (12) rồi `failed_at`; lỗi broker dừng cả lô. Instance chết sau khi publish thì phát lại một lần sau khi lease hết (consumer idempotent) | Broker ngoài transaction |
| các service đã chuyển sang `common-outbox` (user, library, access, community, assessment, learning: `placement_speaking_outbox`) | `OutboxPurgeJob` | Chỉ xóa dòng đã phát quá 30 ngày theo lô (`FOR UPDATE SKIP LOCKED`); dòng chờ và `failed_at` được giữ | Không |
| user | `LinkPayloadExpiryScheduler` | Một câu `UPDATE` xóa token thô khỏi event link đặt lại mật khẩu (15 phút) và xác minh email (60 phút) chưa phát được, rồi đánh `failed_at`; chạy lặp an toàn | Không |
| access | `SubscriptionExpiryNoticeScheduler` | Mỗi bộ (subscription, stage, ngày hết hạn) được giành bằng `INSERT ... ON CONFLICT DO NOTHING` trước khi phát event; hai lịch trùng chỉ phát một lần, gia hạn thì được báo lại cho hạn mới | Không |
| access | `SubscriptionLapseScheduler` | Một câu cập nhật theo lô chuyển subscription `ACTIVE` đã quá hạn sang `EXPIRED`; chạy lặp vẫn an toàn | Không |
| library | `VocabularyReviewDueScheduler` | Event id cố định theo (học viên, ngày) và `INSERT ... ON CONFLICT DO NOTHING` vào outbox; hai instance cùng chạy chỉ ghi một dòng | Không |
| notification | `LearningMailScheduler.flushExaminerDigests` (mỗi phút) | Bài mới của từng giám khảo được giành bằng một lệnh `DELETE ... RETURNING`; instance không giành được gì thì không gửi. Email có id theo (giám khảo, các bài trong mail), không tính vào trần 3 mail mỗi ngày; gửi lỗi thì trả bài lại và thử lại giám khảo đó sau 10 phút | Gửi SMTP ngoài transaction |
| notification | `LearningMailScheduler.flushAiReportDigests` (mỗi giờ) | Báo cáo mới được giành bằng một lệnh `UPDATE ... WHERE digested_at IS NULL RETURNING`; instance không giành được gì thì không gửi. Mỗi email có id cố định theo (giám khảo, giờ) hoặc (giám khảo, ngày) và log gửi chỉ nhận một lần | Gọi user-service trước khi giành, ngoài transaction; SMTP ngoài transaction |
| notification | `NotificationRetentionScheduler` | Xóa theo cutoff và lô giới hạn; chạy lặp an toàn | Không |
| assessment | `TestExaminerRecoveryScheduler` | Mỗi phút lấy tối đa 100 ID việc HUMAN cũ; mỗi việc dùng transaction `REQUIRES_NEW`, kiểm lại điều kiện và giành bằng `FOR UPDATE OF j SKIP LOCKED`. Khóa attempt, request id cố định và liên kết unique chống trùng; chuyển việc cũ CANCELLED không phát event; giữ draft cũ, tạo version mới. Việc lỗi chỉ rollback chính nó, log ID/loại lỗi rồi xử lý tiếp; loại attempt ngoài ba gate giữ nguyên. Cấu hình `assessment.test-examiner-recovery.enabled` (mặc định true), `.interval` (PT1M) | Không gọi HTTP |
| assessment | `EssayGradingResendScheduler` | Khóa các job đang chờ từng dòng (`FOR UPDATE SKIP LOCKED`); gửi lại cùng mã yêu cầu, hết lượt thì chuyển giám khảo trong cùng transaction | Không gọi HTTP |
| assessment | `GradingDeadlineScheduler` | Store chọn các job bằng `FOR UPDATE SKIP LOCKED`; đóng/bỏ nháp/ghi outbox trong transaction. Giữ luật Mentor: nhắc 36h, quá hạn 48h, tự hủy 48h sau thông báo nếu không trả lời, Access hoàn credit. Hàng chung LESSON/PRACTICE tự đóng sau `assessment.grading-pool.expiry-hours` (96, env `ASSESSMENT_GRADING_POOL_EXPIRY_HOURS`), không cần báo trễ; Learning hoàn point theo thế hệ qua `assessment.grading-expiry.v1`. TEST/MOCK không vào nhánh pool mới (`grading-expiry-v1.md`) | Không |
| assessment | `SpeakingRecordingRetentionScheduler` | Xóa theo ngưỡng thời gian; chạy lặp an toàn | Không |
| assessment | `StaffDirectoryReconcileJob` | Mỗi lượt phát hiện tối đa 50 ID chưa lên lịch, claim tối đa 50 bằng `FOR UPDATE SKIP LOCKED`, lease hai phút; khóa theo token chưa hết hạn rồi batch-upsert revision mới hơn, không khôi phục tên đã xóa. Mặc định chạy mỗi 30 giây; đối soát lại sau một giờ | User lookup qua `ResilientCall` sau transaction claim, giữ correlation; lưu/release trong transaction ngắn |
| assessment | `GradingPoolNoticeScheduler` (đầu mỗi giờ VN) | Advisory transaction lock; snapshot khóa các việc hệ thống còn mở, đánh `pool_notified_at` và ghi outbox cùng transaction. Khóa kỳ giờ/ngày bằng event id cố định; kiểm trước khi đánh dấu để bài đến sau chờ giờ kế. Outbox giữ tối thiểu hai ngày; quá hạn >48h nhắc tối đa mỗi ngày VN. Scheduler này chỉ nhắc; việc đóng pool LESSON/PRACTICE do `GradingDeadlineScheduler` | Không; relay phát sau commit, Notification lấy roster/gửi mail ngoài transaction |
| assessment | `PlacementSpeakingTimeoutScheduler` | Lấy tối đa 50 lượt quá hạn (không khóa); mỗi lượt một transaction: giành dòng bằng `FOR UPDATE SKIP LOCKED`, chuyển `FAILED` một lần rồi hoàn tất chấm. Lượt lỗi chỉ rollback chính nó, ghi log và thử lại ở lượt quét sau | Không |
| assessment | `MockExamDeadlineScheduler` | Khóa từng lượt quá hạn bằng `FOR UPDATE SKIP LOCKED`; khóa kỹ năng và tự nộp dựa trên mốc server đã lưu; chạy nhiều instance không nộp trùng | Chấm/gọi service sau transaction quét |
| assessment | `MockExaminerCreditRecoveryScheduler` | Assessment V43 lưu intent duy nhất đang hoạt động theo lượt/kỹ năng, generation và work snapshot bất biến; cập nhật trạng thái có khóa ngắn. Nhiều instance có thể replay cùng key; Access V23 idempotent debit và terminal close chặn worker cũ trừ lại sau hoàn. Quét tối đa 100 intent mỗi `assessment.mock.examiner-recovery-ms` (30000 ms) | Access/User qua resilience ngoài transaction và khóa; `REFUND_PENDING` giữ lại đến khi close được xác nhận |
| content | `ScheduledPublishJob` | Advisory lock tránh hai instance publish cùng đợt | Không |
| content | `AiDraftScheduler` | Claim từng bản nháp bằng `FOR UPDATE SKIP LOCKED`, tăng `attempt_count` và gán `claim_token`; cập nhật kết quả có điều kiện theo token. Bản treo được đưa lại hàng chờ tối đa ba lần, sau đó thất bại và hoàn lượt trong cùng transaction | Generator/LLM ngoài transaction claim; claim cũ không thể ghi đè lượt mới |
| learning | `LeagueCloseJob` | Advisory transaction lock quanh cập nhật tuần | Không |
| learning | `InactivityFlagJob` | Advisory transaction lock quanh tính và ghi cờ | Không |
| learning | `SnapshotJob` (weekly) | Advisory transaction lock theo kỳ snapshot | Không |
| learning | `SnapshotJob` (monthly) | Advisory transaction lock theo kỳ snapshot | Không |
| learning | `RewardGrantRelayJob` | Advisory transaction lock và `SKIP LOCKED` cho batch | Broker trong transaction ngắn |
| learning | `PlacementSpeakingGradingJob` | Claim batch bằng `FOR UPDATE SKIP LOCKED`; lease cho phép nhận lại job treo | Storage, Azure Speech và LLM ngoài transaction claim và transaction ghi |
| learning | `WritingGradingJob` | Claim batch bằng `FOR UPDATE SKIP LOCKED` trên `lesson_writing_submissions`, lease `claimed_at`; quá `max-attempts` thì `FAILED` | LLM ngoài transaction; trừ điểm và ghi bằng chứng ở transaction riêng (học viên Premium) hoặc ở lần đọc của học viên |
| learning | `EssayGradingJob` | Claim batch bằng `FOR UPDATE SKIP LOCKED`; lease cho phép nhận lại job treo | LLM ngoài transaction claim và transaction ghi; job không được trả lời thì Assessment gửi lại sau 10 phút (tối đa 2 lần) rồi chuyển giám khảo |
| learning | `SpeakingGradingJob` | Claim bài Speaking bằng `FOR UPDATE SKIP LOCKED`; nhiều worker và nhiều instance không nhận cùng bài | Storage, Azure Speech và LLM ngoài transaction claim và transaction ghi |
| learning | `SpeakingRecordingRetentionJob` | Khóa học viên và kiểm lại hạn bằng `FOR UPDATE SKIP LOCKED`, ghi intent `speaking_recording_purges` rồi bỏ tham chiếu ghi âm; worker claim intent với lease 10 phút và SKIP LOCKED. Fallback đang chờ giữ ghi âm; sau đóng giữ tới max(tạo + 90 ngày, đóng lần cuối + `learning.speaking.fallback-closed-retention-hours`), mặc định 96 giờ, env `LEARNING_SPEAKING_FALLBACK_CLOSED_RETENTION_HOURS`. Bài fallback đã kết thúc được xóa cả dòng khi hết hạn giữ; lỗi chuẩn bị một bài không chặn các bài còn lại; bài tự chọn giữ luật cũ | Xóa qua ObjectStorage ngoài transaction; chỉ xóa intent khi thành công, lỗi/crash thử lại sau lease |
| access | `WalletReconciliationScheduler` | Chỉ đọc và đối chiếu số dư với sổ cái; mặc định tắt (`access.points.reconciliation.enabled`) | Không |
| learning | `MasteryDecayJob` | Session advisory lock; các batch ghi theo transaction riêng | Không |
| user | `LoginHistoryRetentionScheduler` | Xóa theo cutoff thời gian; chạy lặp an toàn | Không |
| user | `AuthAuditPurgeScheduler` | Xóa từng lô bằng `FOR UPDATE SKIP LOCKED`; giữ dữ liệu 365 ngày theo mặc định | Không |
| user | `RefreshTokenCleanupJob` | Xóa tối đa 1000 token hết hạn hoặc đã thu hồi quá 30 ngày bằng `FOR UPDATE SKIP LOCKED`; nhiều instance không giữ cùng hàng | Không |
| user | `RevocationReconcileJob` | Mỗi phút ghi lại vào Redis các dòng `access_token_revocations` còn trong vòng đời access token (ghi lại cùng giá trị thì vô hại, nên mọi instance cùng chạy được); xóa dòng quá vòng đời | Ghi Redis, không giữ khóa hay transaction |
| learning, assessment, library, access, notification, game, community, content | `UserDeletionJobWorker` | Claim job từ `user_deletion_jobs` bằng `FOR UPDATE SKIP LOCKED` với lease, tối đa 10 lần rồi `FAILED`; job crash ở lần cuối thành `FAILED` khi hết lease; xóa/ẩn danh theo lô | Xóa file Supabase Storage (`speaking-recordings`, `flashcards`) ngoài transaction |
| user | `AvatarDeletionJob` | Claim `pending_avatar_deletions` bằng `FOR UPDATE SKIP LOCKED` với lease; xóa hàng khi storage xác nhận (404 chỉ được tính khi kiểm tra tồn tại xác nhận bucket còn dùng được); lỗi thì thử lại với độ trễ gấp đôi, tối đa 6 giờ, không bỏ cuộc, từ lần thứ 10 ghi `log.error` | Xóa ảnh đại diện trên Supabase Storage ngoài transaction |

Game không cần thêm claim riêng: hàng trận được khóa trước khi cập nhật và trạng thái được kiểm lại. Relay dùng row claim để instance khác có thể xử lý các hàng còn lại.

Redis pub/sub của `game.room-events` và `notification.push` là kênh đẩy không bền; API/DB vẫn là nguồn dữ liệu. Vé WebSocket game lưu với TTL dưới `game:ws-ticket:*`. Compose cho phép scale service ứng dụng bằng `--scale` vì không gán `container_name` và không bind các cổng nội bộ ra host; production (`docker-compose.prod.yml`) chạy 2 replica cho `api-gateway`, `user-service` và `access-service`. Caddy liệt kê tĩnh `ieltspath-api-gateway-1..N` kèm health check chủ động `/actuator/health/liveness` (health check chủ động không hoạt động với upstream DNS động); đổi số replica của gateway thì phải sửa danh sách trong `Caddyfile`. Chỉ chạy trên một VPS nên không chống được mất cả máy.

Notification push FCM dùng `notification_push_deliveries` làm local outbox, được tạo cùng transaction với notification và snapshot thiết bị active. Worker claim bằng lease/fencing, tải lại token/binding hiện tại, commit claim rồi gọi Firebase ngoài transaction. Flags enqueue/worker mặc định tắt; FCM lỗi không ảnh hưởng inbox hay Redis/WebSocket.

## Dừng một instance

Các service Spring dùng graceful shutdown 30 giây; scheduler đợi công việc đang chạy tối đa 20 giây. Compose đặt
`stop_grace_period: 40s`, đủ cho khoảng drain của Spring và thời gian kết thúc JVM. Eureka server cập nhật cache mỗi
3 giây, quét instance hết hạn mỗi 5 giây; client fetch registry mỗi 5 giây với heartbeat 10 giây và lease 30 giây.
Gateway cache danh sách instance 5 giây. JVM của service dùng DNS TTL 5 giây cho các hostname trong Compose.

Các giá trị này rút ngắn thời gian gửi request tới replica đang dừng nhưng Compose không bảo đảm zero-downtime. Khi
deploy VPS, reverse proxy cần health check chủ động, loại instance khỏi pool trước khi dừng và lần lượt thay replica;
cần đặt thời gian drain cho proxy và xử lý riêng kết nối WebSocket. Chưa có phép đo stack thật cho cửa sổ định tuyến;
Claude sẽ ghi số request lỗi và thời gian dừng tới lỗi cuối sau khi chạy phép đo nhiều replica.

## Kiểm chứng reliability

| Kịch bản | Kiểm chứng tự động hiện có hoặc được thêm | Ranh giới |
|---|---|---|
| Server và scheduler chờ công việc trước khi dừng | `GracefulShutdownTest`, `SchedulerShutdownTest` | Kiểm tra config repo và scheduler đang chạy |
| Kích hoạt mã Premium gửi lại cùng khóa | `ConcurrentSubscriptionGrantIntegrationTest` | PostgreSQL Testcontainers, gồm cạnh tranh và outbox |
| Mở breaker và hồi phục downstream | `RestLearningContentClientResilienceTest`, `ResilientCallTest` | Unit/integration test; phép dừng service qua gateway vẫn cần kiểm tay |
| Correlation HTTP → downstream content/assessment → outbox → relay → consumer | `CorrelationAcrossServicesReliabilityTest.sameCorrelationIdInHttpAndConsumerLogs`; `CommunityOutboxRelayIntegrationTest.correlationSurvivesHttpOutboxRelayAndBrokerConsumerLogs` | Learning kiểm hai HTTP client, reward outbox production, relay/publisher production và log consumer với PostgreSQL/RabbitMQ Testcontainers; Community kiểm luồng outbox riêng |
| Auth endpoint rate-limit mapping | `AuthRouteConsistencyTest` | `/auth/login`, `/auth/refresh`, `/auth/forgot-password`, `/auth/reset-password`, `/auth/google`, `/api/users/register` thuộc tier `auth`; `/auth/logout` thuộc tier `default` |
| Message được retry và đưa lại từ DLQ | `SubscriptionGrantedBrokerIntegrationTest`, `ReplayedMessageIsProcessedTest` | RabbitMQ Testcontainers |
| Dừng một replica còn replica khác | Phép đo in-flight và tải Compose trong report E; trạng thái idempotent được đối chiếu bằng `OutboxRelayConcurrencyTest`, `CommunityOutboxRelayConcurrencyTest`, `UnlockCourseFailureWindowTest.retryWithSameKeyWhilePendingDoesNotCreateIntent` | Request đang xử lý hoàn tất 200 và replica còn lại tiếp tục phục vụ; kiểm tra idempotency chạy riêng, không gộp vào cùng phép dừng replica |

## 7. Chạy local (tóm tắt)

- Root `docker-compose.yml` khởi chạy PostgreSQL, RabbitMQ, Config Server, Eureka, Gateway và tất cả service đã triển khai.
  PostgreSQL ở host port 5440, với database riêng mỗi bounded context; `infra/postgres/init-databases.sql` tạo database,
  sau đó Flyway của từng service tạo schema và seed nội dung. User/Access ghi tài khoản test trừ khi
  `DEMO_DATA_ENABLED=false` (production tắt).
- Dùng `docker compose up -d --build` cho toàn stack. Khi chạy Java trên host, dùng `docker compose up -d postgres rabbitmq`
  rồi trỏ `*_DB_URL` tới `localhost:5440/<service>_db`. `.env` ở root được Compose và các service Java nghiệp vụ nạp;
  Config Server và Eureka không nạp file này. Bài Listening cần `CONTENT_MEDIA_BASE_URL`. Game chạy trên host cần đặt
  `CONTENT_SERVICE_URL=http://localhost:8082`; `LIBRARY_SERVICE_URL` mặc định `http://localhost:8081`.

## 8. Quyết định kiến trúc đã quan sát

Không có ADR chính thức; các quyết định sau suy ra từ code, README và lịch sử git.

| Quyết định | Lý do | Trade-off |
| --- | --- | --- |
| Gateway ký internal JWT; downstream chỉ tin internal JWT | Không tin identity header; tập trung validation trong `common-security` | Gateway và service phải cùng contract claim/issuer/role |
| Config Server native + Eureka | Cấu hình tập trung, route `lb://` thay host cố định | Khởi động phụ thuộc thứ tự hạ tầng |
| Domain model tách JPA entity (mapper + adapter) | Giữ JPA ngoài domain | Thêm mapper, lặp model |
| `Dockerfile.spring-service` theo `MODULE_PATH`; Config Server có Dockerfile riêng | Config Server cần đóng gói `config-repo` | Hai kiểu Dockerfile |
| Thay AI Learning Python bằng `learning-service` Java, chỉ giữ tính năng MVP (2026-10-01) | Một stack, dùng chung `common-security`, Eureka, Spring AMQP | Bỏ tutor, practice notebook, learner memory, sắp path bằng LLM |
| Bằng chứng theo user (`kp_evidence`), mastery tính khi đọc bằng `compute_mastery` port từ DeepTutor | Không cần aggregate path; consumer áp dụng được khi chưa có trạng thái học | Thứ tự bằng chứng dựa vào cột `ordinal` |
| Block từ vựng trong bài học (2026-10-21) chỉ cung cấp sense IDs; flashcard SRS dùng `VOCABULARY_SENSE`/`vocabularySenseId` riêng | Nội dung từ vựng bổ trợ, không chặn hoàn thành; SRS không ghi `kp_evidence`, mastery `VOCABULARY` đến từ bài tập được chấm | Tạo card/deck UX và chính sách hoàn thành từ vựng chưa thuộc phạm vi |
| Outbox + RabbitMQ cho assessment → learning; consumer có retry/DLQ | Không mất kết quả thi khi learning tạm lỗi | Thêm broker; outbox các service khác chưa có relay |
| Tách catalog/thư viện cá nhân sang library, activity sang user (streak sau đó về learning) | Mỗi nhóm dữ liệu có service và DB sở hữu rõ ràng, giữ public path | Gateway cần route theo nhóm; game chọn hai nguồn snapshot |

## 9. Pattern đang dùng

Bảng tổng hợp đầy đủ theo nhóm (resilience, idempotency, claim `SKIP LOCKED`, tracing…) nằm ở [`README.md`](../README.md); dưới đây là các pattern có chi tiết cài đặt riêng.

| Pattern | Nơi dùng |
| --- | --- |
| API Gateway, Configuration Server, Service Discovery | `infra/*` |
| Repository Adapter, Aggregate/Value Object, Mapper | Service Java |
| Ports & adapters (`application/port`) | assessment, game, library, learning, content (đọc nội dung học) |
| Transactional outbox + relay có publisher confirm | user, assessment, access, community, library, learning (`placement_speaking_outbox`) qua `common-outbox`; learning (`reward_grants`) giữ job riêng; content và game không có outbox (đã bỏ) |
| Consumer với retry queue TTL và dead-letter queue | learning, access (grant), notification |
| Shared auto-configuration | `common-security` |
| Global exception handler → `ErrorResponse` | Service Java |
| WebSocket với ticket ngắn hạn | game |
| Rate limit dùng chung qua Redis | API Gateway, user-service, community-service |
| Learning topic catalog cache | `TopicCatalog` caches Content topic sequences for display-only reads under `cache:learning:topic-sequence:v1:base` and `cache:learning:topic-sequence:v1:error-traps` (60-second TTL). Redis timeouts/errors and malformed values fall back to Content. Used by reports, review basket/history, quests, diagnostics, suggestions, essay/speaking feedback, and human-review details. `learning.topic.cache` records hit/miss/error. State/access decisions bypass the cache. |

Khóa Redis mới đặt tên `<service>:<mục đích>:<định danh>`, ví dụ `game:ws-ticket:<ticket>`; khóa cache thêm tiền tố `cache:` và
số phiên bản của định dạng giá trị, ví dụ `cache:learning:topic-sequence:v1:base`. Mỗi khóa có TTL. Khóa cũ không theo quy ước
(`login:*`, `avatar-upload:`, `community-media-upload:`, `auth:google:nonce:`, `auth:reauth:`, `auth:revoked:*`) giữ nguyên:
đổi tên khóa đang chạy làm mất trạng thái của người dùng đang dùng (lượt đăng nhập, vé xác thực lại, token đã thu hồi) mà
không có lợi tương xứng. Khóa thu hồi token nằm ở `RevocationKeys` và Gateway dùng chung; không đổi tên chúng ở một bên.

Rate limit được cấu hình trong `infra/config-server/config-repo/api-gateway.yaml` theo các tier `auth`, `login`,
`auth-refresh`, `upload`, `ai` và `default`; mỗi tier có `replenishRate` (token/giây) và `burstCapacity`. Gateway ưu tiên
khóa theo subject của JWT; request ẩn danh dùng IP, chỉ tin `X-Forwarded-For` từ proxy thuộc
`gateway.rate-limit.trusted-proxies`. Với header được tin, gateway duyệt các hop từ phải sang trái, bỏ qua proxy
được tin cậy và chọn IP đầu tiên không thuộc danh sách; nếu không còn IP phù hợp thì dùng remote address.
Tier `auth` (1 token/giây, burst 5) áp dụng cho các route gửi mail hoặc nhận mật khẩu: `/auth/forgot-password`,
`/auth/reset-password`, `/auth/verify-email`, `/auth/resend-verification`, `/api/users/register`, `/api/users/me/reauth` và
`DELETE /api/users/me`. Đăng nhập (`/auth/login`, `/auth/google`, `/auth/google/nonce`) dùng tier `login` (2 token/giây,
burst 20), vì cả lớp học hay một mạng di động có thể chung một IP và user-service đã tự giới hạn số lần sai mật khẩu
theo tài khoản và theo IP (`LoginAttemptLimiter`). `/auth/refresh` dùng tier `auth-refresh` (1 token/giây, burst 20);
`/auth/logout` thuộc tier `default`. Mỗi tier có bucket riêng (khóa `<tier>:<client>`). Redis dùng chung trạng thái giữa các gateway instance. Khi Redis lỗi,
gateway cho request thường đi tiếp và ghi metric cảnh báo; login bị fail-closed với HTTP 503 để tránh bỏ qua
giới hạn đăng nhập. Upload avatar, media và ảnh community dùng Redis limiter riêng theo user, với mức lần
lượt 10, 30 và 30 upload mỗi giờ; lỗi Redis ở các limiter upload được fail-open để lỗi hạ tầng không chặn
hoạt động upload.

## 10. Bài học kỹ thuật

- **Gom security downstream vào `common-security`** (`a18a44e`): bỏ `SecurityConfig` riêng của user-service, thêm
  auto-configuration, `CurrentUserProvider`, validator và role chuẩn dùng chung.
- **Docker theo Maven module** (`dac8b03`): root Dockerfile nhận `MODULE_PATH`; Config Server có Dockerfile riêng.
- **Bỏ service Python** (2026-10-01): sau khi đã port engine mastery (`3b97191`), MVP chỉ cần công thức `compute_mastery`;
  viết lại bằng Java bỏ được pipeline test, container và quy tắc riêng của Python.
- **Graph chỉ chứa code first-party** (`9a1f5a8`): `third_party/` từng chiếm ~80% node graphify.

## 11. Điểm chưa nhất quán đã biết

| Điểm | Ghi chú |
| --- | --- |
| Application layer user-service import Spring | Khác Clean Architecture thuần; là baseline hiện hữu |
| `GetAllUsersUseCase` dùng `findAll()` không phân trang | Giới hạn hiện tại |
| Template service mới dùng `application/port`; user-service dùng `domain/repository` | Khác biệt template/hiện hữu |
| `CONTENT_SERVICE_URL` của game trong config-repo mặc định `http://content-service:8082` | Sai khi game chạy trên host; đặt biến này thành `http://localhost:8082` |
| Content V7 xóa vĩnh viễn năm bảng catalog | Chỉ chạy trên Testcontainers cho tới khi duyệt chạy trên `content_db` dùng chung |
| Vòng đời outbox đã phát | User, access, assessment, community và library xóa dòng đã phát sau 30 ngày theo lô; dòng chưa phát, `FAILED`, `NOT_RELAYED` và community `failed_at` được giữ. Access có `AccessOutboxRelay`; content và game đã bỏ bảng outbox |
| Notification nhận Community event qua RabbitMQ và lưu idempotent theo event id | WebSocket chỉ push sau commit; REST là nguồn đồng bộ lại khi reconnect |
| Secret có giá trị fallback trong config-repo được track | Thiếu biến env thì service dùng secret công khai trong repo |
| `.sdd/global/system-architecture.md`, `.sdd/constraints/global.md` (baseline 2026-09-18) ghi không có broker/outbox/learning service | Lỗi thời; `.sdd/global/constitution.md` vẫn là invariant cao nhất. Dữ kiện: code, `AGENTS.md`, tài liệu này |
| Gateway CORS chỉ expose `Authorization`, `Content-Type` | Browser không đọc được header khác (ví dụ `Retry-After`) |
| community có bảng `outbox_events` (V1) | Library có bảng này từ V43; mọi service có outbox dùng relay chung `common-outbox`; content và game đã bỏ bảng outbox |
| Consumer học chưa có automated integration test với RabbitMQ thật | Logic ack/nack/DLQ có unit test với channel giả; áp kết quả có test Postgres thật. [Live E2E 2026-10-02](../plans/260929-1640-lesson-learning-pipeline-mvp/reports/e2e-261002-foundation-learning-pipeline.md) đã kiểm outbox → broker → consumer và replay DLQ với broker thật |
| Giá chấm Writing nằm ở hai nơi | Learning `learning.writing.point-cost` (3) cho bài luận trong bài học; assessment `grading_point_costs.WRITING` cho chấm qua `grading_jobs`. Đổi giá phải sửa cả hai |
| Bài Writing lưu ở hai nơi | Bài luận trong bài học ở `learning_db.lesson_writing_submissions`; Writing trong đề (sau MVP) ở `assessment_db.learner_submissions` |
| Ảnh biểu đồ Task 1 mới dùng tham chiếu media | Content nhận URL `https://` hoặc data URI ảnh Base64 và trả `mediaUrl`; chưa có luồng upload hay tích hợp object storage cho ảnh. Seed dùng SVG data URI; grader đọc `chartFacts`, không đọc ảnh |
| Bản public cũ của audio `listening/demo/ls1.mp3` còn trong `media` | Lesson dùng chung audio đã chuyển sang `PREMIUM` và phát qua URL ký sau lesson gate; Placement dùng khóa public riêng. Xóa object public cũ còn chờ phê duyệt |
| Writing trong Practice và gate dùng chính sách phí khác nhau | Practice trừ điểm; essay trong `TOPIC_GATE`/`COURSE_GATE` chấm miễn phí và có quota riêng ở Assessment |
| Một số ghi Writing chưa theo quy tắc khóa mọi lượt ghi theo user | Bắt đầu/kết thúc chấm có transaction và advisory lock; quota, lưu grade và lỗi trung gian dùng SQL nguyên tử có điều kiện ngoài các transaction này. Dữ kiện hiện tại, không thay quy tắc AGENTS.md §3.8 |
| Listener nhiệm vụ hằng ngày có thể gọi Content trong transaction | `QuestRecorder` chạy ở `BEFORE_COMMIT`; `QuestService.ensureToday` → `weaknessTarget` đọc `Content.getTopicSequence()`. Đây là ngoại lệ hiện hữu với quy tắc §3.9, cần tách bước lấy dữ liệu nếu sửa luồng này. |
| Cổng bài học là authority cho luồng học | `LessonAccessGate` giữ tiến trình review/topic/bài; `PaywallGate` mở 3 bài đầu mỗi skill, skill/combo đã mua, course miễn phí và tiến độ grandfathered. Premium không tự mở bài trả phí. |
| Sơ đồ §1 còn cạnh assessment → user từ baseline cũ | Tạo attempt hiện chỉ đọc Content; không gọi User để lấy goal (xem §3 và §6) |
| Learning và assessment phụ thuộc nhau hai chiều khi tính cả event | HTTP chỉ một chiều (learning → assessment); chiều ngược lại đi qua event (`AssessmentCompleted.v2`, `EssayGradingRequested.v1` và `EssayGradingCompleted.v1`). Hai service vì vậy khó deploy hoặc thay đổi độc lập: đổi contract event phải phối hợp cả hai. `ServiceDependencyGraphTest` không tính event nên không thấy vòng này |

### Mobile vocabulary study ownership

Library owns curated vocabulary units, immutable revisions, attempt snapshots, unit progress, and the independent `vocabulary_study_*` XP/streak/hearts ledgers. Completion and real flashcard reviews maintain this vocabulary streak; only first unit completion can award vocabulary XP. Learning web state is neither imported nor called. The shared Access wallet charges heart/freeze purchases through a durable PENDING intent, an HTTP debit outside transactions/locks, and an idempotent effect transaction. Access plan reads also occur outside transactions and are cached per profile for ten minutes; failures retain the stored heart capacity. Public unit GET paths require explicit allowlists at both Gateway and Library.
# Thu hồi access token

Gateway xác thực external JWT, sau đó kiểm tra hai khóa `auth:revoked:sid:<phiên>` và `auth:revoked:user:<tài khoản>` trong
Redis trước khi chuyển tiếp request; cùng lớp kiểm tra áp dụng cho WebSocket notifications. Tên khóa nằm ở
`RevocationKeys` (`common-security`), dùng chung cho cả hai bên. Mặc định Redis lỗi được xử lý fail-open và ghi metric;
cờ `gateway.auth.revocation.fail-closed` cho phép trả 503 khi cần.

User-service ghi mỗi lần thu hồi thành một dòng `access_token_revocations` trong cùng transaction, rồi ghi khóa Redis sau
commit, thử lại tối đa 3 lần. Nếu Redis vẫn không nhận, `RevocationReconcileJob` ghi lại dòng đó trong vòng một phút (mọi
dòng còn trong vòng đời access token), nên một lần Redis lỗi không làm mất việc thu hồi. Redis ngừng hẳn thì token đã thu hồi
vẫn dùng được tới khi Redis hồi phục hoặc token hết hạn; theo dõi bằng counter `auth.revocation.write.errors` (user-service)
và `gateway.auth.revocation.errors` (Gateway).

Dấu Redis hết hạn theo thời gian sống của access token, nên service khác không dựa vào chúng để biết phiên đã kết thúc.
Cùng transaction thu hồi refresh token, user-service ghi `user.sessions-revoked.v1` vào outbox; Notification dùng event
này để tắt thiết bị push của phiên đã kết thúc ([`user-sessions-revoked-v1.md`](contracts/user-sessions-revoked-v1.md)).

Sensitive account changes can require a one-time reauthentication grant stored by SHA-256 hash in Redis and bound to
the active user session. User-service publishes Google unlink notices through the user outbox; Notification owns the
mail queue, retries, and dead-letter queue.
