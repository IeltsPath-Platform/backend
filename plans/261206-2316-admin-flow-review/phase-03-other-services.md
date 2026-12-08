# Phase 3: các service khác

Liên quan: mục 10, 11, 12, 13 của `plan.md`.

## Việc cần làm

1. **Dead-letter** (mục 10, D6): API đã có ở access, learning, notification (`GET /api/{svc}/admin/dead-letters`,
   `POST …/{queue}/replay`). Kiểm Gateway có route cho cả ba path và tier rate limit `default`; không đổi logic.
   Kiểm replay idempotent ở consumer (đã là yêu cầu §3.9) để nút "Phát lại" bấm hai lần không gây hại.
2. **Giới hạn giám khảo** (mục 11, D6): bỏ `PUT /api/users/{id}/examiner-profile/capacity` nếu chốt bỏ; giám khảo tự chỉnh
   qua `/me/examiner-profile`.
3. **Cộng đồng** (mục 12, D7): `CommunityController` đổi `hasAnyRole('CUSTOMER','ADMIN')` thành `hasRole('CUSTOMER')`,
   `CommunityActor.administrator` luôn false rồi xóa nhánh admin trong use case. Kiểm thông báo/feed không phụ thuộc.
4. **Thống kê theo giờ VN** (mục 13, D8): `ActivityStatsController`/use case tính ngày theo `Asia/Ho_Chi_Minh`
   (đặt trong `learning.gamification` hoặc khóa riêng `learning.admin-stats.zone`). Contract response giữ nguyên hình dạng.

## Test

- learning: test use case thống kê với mốc 23:30 UTC (đã sang ngày ở VN).
- community: `@WebMvcTest` token chỉ ADMIN → 403.
- `docker compose config --quiet` nếu đụng config-repo.
