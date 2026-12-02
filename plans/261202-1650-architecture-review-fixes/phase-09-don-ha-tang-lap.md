# Phase 09: Dọn hạ tầng lặp và tài liệu lệch

Finding: F13 (Low) và các điểm nhỏ ghi nhận khi đối chiếu. Effort: S mỗi mục. Làm khi tiện, mỗi mục một PR. Mục 9.3 (jitter) **cần duyệt** vì đổi hành vi `ResilientCall`.

## 9.1 Một factory cho `RestClient` giữa các service

- Hiện tại: 23 client tự dựng `SimpleClientHttpRequestFactory` với timeout viết cứng (thường 2 giây kết nối, 5 giây đọc), ví dụ `assessment/infrastructure/client/ContentPackageClient.java:37-38`.
- Sửa: một helper dùng chung (đặt trong `common-resilience`, cạnh `ResilientCall`) dựng `RestClient` từ `RestClient.Builder`, base URL và timeout; giá trị mặc định lấy từ config (`app.http.connect-timeout`, `app.http.read-timeout`), client nào cần khác thì khai riêng. Giá trị mặc định bằng giá trị đang viết cứng, nên hành vi không đổi.
- Chuyển từng service một.

## 9.2 Token service cho job nền

- Hiện tại: `assessment/infrastructure/client/AssessmentServiceTokenProvider.java` ký token nội bộ sống 5 phút cho job không có caller; nhánh `feat/ai-result-report` chép đoạn này vào `notification/infrastructure/client/UserExaminerRosterClient.java`.
- Sửa: một lớp trong `common-security` (ví dụ `ServiceTokenIssuer`, nhận tên service) dùng `InternalJwtProperties`; hai nơi trên dùng nó. Claim, thời hạn và role giữ nguyên. Làm sau khi nhánh đó merge.

## 9.3 Jitter cho retry của `ResilientCall` (cần duyệt)

- Hiện tại: retry cố định 200 ms (`infra/config-server/config-repo/application.yaml:61-62`).
- Sửa: thêm jitter ngẫu nhiên để nhiều instance không thử lại cùng lúc. Đây là đổi hành vi pattern dùng chung: PR riêng, cập nhật `docs/system-architecture.md` mục resilience.

## 9.4 Một listener container factory ở notification

- Hiện tại: 17 file khai báo `SimpleRabbitListenerContainerFactory` giống nhau (ví dụ `notification/infrastructure/GradingRequestedMessagingConfig.java:35-41`).
- Sửa: một bean factory dùng chung cho các listener có cùng cấu hình; file nào thật sự khác (prefetch, ack mode) thì giữ và ghi lý do. Kiểm từng file trước khi gộp.

## 9.5 Quy ước khóa Redis và single-flight cho cache topic

- Ghi quy ước tiền tố `<service>:<mục đích>:` vào `docs/system-architecture.md` §9; khóa mới theo quy ước, khóa cũ giữ nguyên (đổi tên khóa đang dùng không đáng rủi ro). Khóa thu hồi token do phase 2 xử lý.
- `learning/infrastructure/cache/RedisTopicCatalog.java:49-54` không có single-flight: rủi ro thấp ở quy mô hiện tại. Chỉ làm khi metric cho thấy nhiều request cùng miss; không làm trước.

## 9.6 Tài liệu lệch

- `docs/system-architecture.md` ghi "42 phương thức `@Scheduled` trong 41 file"; thực tế 54 annotation trong 53 file. Bỏ con số khỏi câu (bảng bên dưới mới là nguồn đúng) và bổ sung các job còn thiếu trong bảng.
- Đối chiếu bảng "Đồng bộ (HTTP)" với `*_SERVICE_URL` trong config-repo (đồ thị hiện tại ghi trong report đối chiếu).
- Ghi nhận trong `docs/system-architecture.md` §11: learning và assessment phụ thuộc nhau hai chiều nếu tính cả event (HTTP một chiều, event chiều ngược lại), nên hai service khó deploy độc lập.

## Tests

- 9.1, 9.2, 9.4: test hiện có của từng client và listener giữ xanh; `ServiceDependencyGraphTest` xanh.
- 9.2: test so claim của token trước và sau.
- 9.3: test đơn vị của `ResilientCall` cho khoảng trễ có jitter.

## Risks và rollback

- 9.1 và 9.4 là gộp code lặp: rủi ro là gộp nhầm một cấu hình khác biệt có chủ đích. So từng file trước khi gộp.
- Rollback: mỗi mục một PR.
