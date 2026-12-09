# access-service

Gói học, subscription, activation key và ví point. Cổng 8084, DB `access_db` (Postgres local 5432). Cấu hình runtime:
`infra/config-server/config-repo/access-service.yaml`.

## Endpoint

| Nhóm | Path | Ai gọi |
| --- | --- | --- |
| Catalog | `GET /api/access/plans`, `GET /api/access/key-products` | Người dùng đăng nhập |
| Học viên | `GET /api/access/me/subscription`, `GET /api/access/me/points`, `GET /api/access/me/points/history` (lọc tùy chọn `type`, `direction=IN|OUT`), `POST /api/access/me/keys/activate` | Người dùng đăng nhập, theo subject của token |
| Điều chỉnh điểm | `POST /api/access/admin/points/adjust` | `STAFF_MANAGER` |
| Thao tác trên user khác | `GET /api/access/users/{userId}/entitlement`, `POST /api/access/points/refund` | Chỉ `ADMIN`; chưa service nào gọi |
| Nội bộ | `POST /internal/access/points/debit` | Service khác, mang bearer của học viên. Không có route cộng điểm: điểm chỉ được cộng qua message `points.grant.requested` (queue `access.points-grant`) |
| Credit examiner MOCK | `POST /internal/access/mock-examiner-credits/consume`, `…/close` | Chỉ service identity của Assessment; body `{userId, creditKey}`, dùng credit Premium |
| Quản lý bán hàng | `/api/access/manager/**` (tạo gói `plans`, loại mã `key-products`, tạo đợt, giao, thu hồi, phát, xuất CSV) | `STAFF_MANAGER` (không có ADMIN) |
| Sale | `/api/access/sale/**` (kho của tôi, phát key, key đã phát) | `SALES_STAFF`, chỉ key của chính mình |

Hợp đồng đầy đủ, trạng thái key và mã lỗi: `docs/contracts/key-distribution-v1.md`.

## Key theo đợt

- Đợt tối đa 1000 key, key mã hóa AES-256-GCM. Khóa `ACCESS_KEY_CODE_SECRET` (Base64 của 32 byte) chỉ đặt trong `.env`;
  thiếu thì không tạo được đợt, kích hoạt key vẫn chạy.
- Key của đợt chỉ kích hoạt được sau khi đã phát (`issued_at`). Mã lẻ sinh trước đây không thuộc đợt, kích hoạt như cũ.
- Mọi lần xem mã, xuất CSV, giao, cân lại, thu hồi, phát được ghi vào `key_audit_log` (V14). Nhật ký không chứa mã.
- Danh sách sale lấy từ user-service qua `USER_SERVICE_URL` (`GET /internal/users/sales-staff`).

## Luật của `/internal/access/**`

- Gateway chặn `/internal/**` với client; chỉ service gọi trực tiếp được.
- Credit MOCK dùng terminal key (V23): `close` hoàn một lần nếu đã trừ và chặn consume đến trễ, kể cả close đến trước debit. Assessment lưu intent V43 và đối soát sau lỗi/restart; không đổi consume/refund của lesson/practice. Chi tiết service token, response và recovery: [mock-exam-v1](../../docs/contracts/mock-exam-v1.md#durable-examiner-credit-recovery).
- Debit chỉ cho **chính subject của token**: `userId` trong body khác subject → 403.
- Idempotency theo `idempotencyKey`: gửi lại cùng nội dung (`userId`, `amount`, `referenceType`, `referenceId`) → trả ledger
  cũ, ví trừ một lần; dùng lại key cho nội dung khác → 409. Hai request song song cùng key → cả hai nhận cùng ledger.
- Thiếu point → 402.
- Credit nhận `userId`, `amount` (1–100), `reason` (`STREAK_MILESTONE`, `KP_MASTERED`, `DAILY_QUEST`, `BADGE`),
  `referenceId` và `idempotencyKey`. Credit chỉ được cho subject của internal JWT. Gửi lại cùng key và nội dung trả lại
  kết quả ban đầu; dùng lại key với nội dung khác trả 409. `STREAK_MILESTONE`, `KP_MASTERED` và `DAILY_QUEST` dùng chung
  mức kiếm tối đa theo UTC là `access.points.daily-earn-limit` (mặc định 20); vượt mức chỉ cộng phần còn lại và trả
  `capped: true`, hết mức trả `granted: 0`. `BADGE` không dùng và không làm tăng mức trần ngày.
- Debit với `referenceType` `HEART_REFILL` hoặc `STREAK_FREEZE` được ghi lần lượt là `HEART_REFILL_DEBIT` và
  `STREAK_FREEZE_DEBIT`; các reference hiện có vẫn được ghi `AI_GRADING_DEBIT`.

## Đổi route

- `POST /api/access/points/debit` đã chuyển sang `POST /internal/access/points/debit` (path cũ trả 404).
- Refund, entitlement giữ path cũ nhưng chỉ `ADMIN` (trước đây mọi người đăng nhập đều gọi được).
- Đã bỏ: `/api/access/admin/subscriptions/grant`, `/admin/keys/generate`, `/admin/keys/{id}/revoke` và
  `/api/access/users/{userId}/consume-human-grading`. `/admin/plans`, `/admin/key-products` chuyển sang `/api/access/manager/**`.
- Kích hoạt mã Premium phát `access.subscription-granted.v1` (`docs/contracts/subscription-granted-v1.md`).

## Test

`mvn -q -pl services/access-service -am test`
