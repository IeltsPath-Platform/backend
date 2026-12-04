# Phase 1: Learning trả danh sách thành tích chia sẻ được

## Bối cảnh
- `BadgeRules` (learning `domain/service`) định nghĩa mã huy hiệu; `BadgeRepository` lưu huy hiệu đã đạt.
- Community đã gọi Learning `/internal/learning/streaks` qua `LearningStatsClient` (`ResilientCall`), nên cạnh
  community → learning đã có. Không thêm cạnh mới.

## Yêu cầu
- `GET /internal/learning/users/{userId}/shareables` trả `[{ type, code, value, achievedAt }]`.
  - Đợt 1: `type = BADGE` cho 9 mã trong `BadgeRules`. `value` là ngưỡng (ví dụ 30 với `STREAK_30`).
  - Huy hiệu bị admin tắt thì không trả.
  - Đợt 2 thêm `BAND_UP`, `LEAGUE_PROMOTED`, `WEEKLY_RECAP` vào cùng endpoint (phase 5).
- Chỉ nhận internal token. Không mở route qua Gateway.
- Không N+1: một query đọc huy hiệu theo user.

## File
- Sửa: controller internal của Learning theo convention đang có (cạnh endpoint `/internal/learning/streaks`)
- Sửa: `BadgesUseCase` (thêm hàm đọc danh sách chia sẻ được)
- Test: `@WebMvcTest` (200, token sai 401/403), test use case

## Kiểm
- `mvn -q -pl services/learning-service -am test`
- Thêm endpoint vào bảng "Đồng bộ (HTTP)" của `docs/system-architecture.md`

## Rủi ro
- Thấp: chỉ đọc.
