# Phase 02: Thu hồi access token qua Redis

Finding: F10 (Medium, bảo mật). Effort: S. Quyết định chính đã có (02/12/2026); còn một quyết định nhỏ về khóa `jti`.

## Context

- `user/infrastructure/adapter/RedisAccessTokenRevocationStore.java:27,32,39-53`: ghi `auth:revoked:sid:<sessionId>` và `auth:revoked:user:<userId>` sau commit; lỗi Redis chỉ được log cảnh báo.
- `infra/api-gateway/.../security/RevocationChecker.java:26-28`: đọc ba khóa `sid`, `jti`, `user`, timeout 100 ms; lỗi hoặc quá hạn thì coi như chưa thu hồi. Khóa `auth:revoked:jti:` không nơi nào ghi.
- Tên khóa là chuỗi lặp ở hai module, không có hằng số chung.

Hậu quả hiện tại: một lần ghi Redis thất bại thì token đã thu hồi (đăng xuất, khóa tài khoản, đổi mật khẩu) vẫn dùng được tới khi hết hạn.

## Quyết định

1. **Đã quyết (02/12/2026):** Redis không trả lời khi Gateway kiểm tra thì vẫn cho request đi qua, như hiện tại (ưu tiên sẵn sàng; access token sống ngắn). Phía ghi được sửa để lần ghi hỏng được bù. Không làm chế độ chặn.
2. **Còn mở:** khóa `jti`: có nhu cầu thu hồi từng token không? Mặc định của plan: không, bỏ khỏi Gateway (YAGNI).

## Requirements

1. Một lần ghi Redis thất bại không làm mất việc thu hồi: được ghi lại trong thời gian ngắn.
2. Tên khóa và TTL định nghĩa một nơi, dùng ở cả user-service và Gateway.
3. Gateway không đọc khóa mà không ai ghi.

## Files

- `shared/common-security`: lớp hằng `RevocationKeys` (tiền tố, hàm dựng khóa). Gateway không dùng auto-configuration servlet của module này nhưng dùng được lớp hằng; kiểm dependency của Gateway trước.
- `services/user-service/.../RedisAccessTokenRevocationStore.java`, một job đối soát mới ở `infrastructure/scheduler`.
- `infra/api-gateway/.../RevocationChecker.java`.
- `docs/system-architecture.md` (bảng Scheduler, mục Redis), `AGENTS.md` §3.4.

## Implementation steps

1. Thêm `RevocationKeys` vào `common-security`; thay chuỗi ở cả hai nơi. Test hợp đồng: user-service ghi khóa nào thì Gateway đọc đúng khóa đó.
2. Phía ghi: thử lại ngắn (2–3 lần, cách nhau vài chục mili giây) trong `afterCommit`.
3. Job đối soát ở user-service: mỗi phút đọc các phiên và tài khoản bị thu hồi trong khoảng thời gian bằng TTL của access token (dữ liệu này đã có trong DB của user-service) và `SET` lại vào Redis. Thao tác lặp an toàn, nên chạy trên nhiều instance không cần khóa.
4. Bỏ khóa `jti` khỏi Gateway, hoặc thêm nơi ghi nếu quyết định 2 là "có".
5. Metric: counter lỗi ghi thu hồi, counter Gateway cho qua vì Redis lỗi.

## Tests

- user-service: Redis ném lỗi ở lần ghi đầu → lần thử lại ghi được; mọi lần thử hỏng → job đối soát ghi lại (Testcontainers Redis).
- Gateway: token của phiên đã thu hồi bị từ chối; Redis quá hạn → request vẫn đi qua và counter tăng; không còn đọc `jti`.
- `AuthRouteConsistencyTest` và các test bảo mật hiện có giữ xanh.

## Risks và rollback

- Job đối soát đọc DB mỗi phút: truy vấn theo index thời gian thu hồi, giới hạn theo TTL token.
- Rủi ro còn lại sau khi sửa: Redis chết hẳn thì token đã thu hồi vẫn dùng được tới khi Redis hồi phục hoặc token hết hạn. Đã chấp nhận (quyết định 1); theo dõi bằng counter "Gateway cho qua vì Redis lỗi".
- Rollback: revert PR; khóa Redis có TTL nên không cần dọn.
