# Phase 2: access-service, điều chỉnh điểm

Liên quan: mục 4 của `plan.md`.

## Việc cần làm

1. `AdjustPointsCommand` thêm `actorId` (từ `CurrentUserProvider`).
2. Chặn tự chỉnh: `actorId == userId` → 403, `details.code = SELF_POINT_ADJUSTMENT`, câu tiếng Việt.
3. Idempotency đúng AGENTS §3.9: cùng key mà khác `userId`, `delta` hoặc `reason` → 409
   `IDEMPOTENCY_KEY_REUSED`; cùng payload → trả bản cũ (giữ như nay).
4. Trần mỗi lần: `access.points.admin-adjust-max` (mặc định 10 000, config-repo `access-service.yaml`); vượt → 400.
5. Migration mới: `point_ledger.actor_id uuid null` (dòng cũ để null). Lưu `actorId` khi `transactionType = ADMIN_ADJUSTMENT`.
6. `GET /api/access/admin/points/{userId}` trả số dư hiện tại + 10 dòng ledger gần nhất, để form chỉnh điểm hiện số dư trước.

## Không làm

- Không gọi user-service để kiểm user tồn tại (tránh thêm cạnh HTTP); web chỉ mở form từ hàng học viên có thật.

## Test

- Mockito: tự chỉnh, key trùng khác payload, vượt trần.
- Testcontainers: cột `actor_id` ghi được.
- `mvn -q -pl services/access-service -am test`.
