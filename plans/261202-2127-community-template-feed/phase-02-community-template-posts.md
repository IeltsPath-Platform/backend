# Phase 2: Community tạo thẻ mẫu, cổ vũ, lọc bảng tin

## API
- `POST /api/community/shares` body `{ type, code }`:
  - 201 tạo mới; 200 trả bài cũ nếu đã chia sẻ;
  - 403 `details.code=ACHIEVEMENT_NOT_EARNED`, message "Bạn chưa đạt thành tích này";
  - 503 khi Learning lỗi, không tạo bài.
- `GET /api/community/posts?scope=FOLLOWING|ALL&cursor=`: chỉ trả `kind = TEMPLATE`, giữ cursor pagination hiện có.
- `GET /api/community/users/{userId}/posts`: cũng chỉ trả `TEMPLATE` (theo Q2).
- `PUT|DELETE /api/community/posts/{postId}/reactions/{type}`: giữ endpoint; `type` chỉ nhận `HEART`, `CONGRATS`,
  `CHEER`, `FIRE` (theo Q3). `PostResponse` trả số lượng từng loại và tối đa 3 người thả gần nhất (cho dòng
  "X và nhiều người khác đã thích").
- Mọi message lỗi tiếng Việt có dấu; mã máy đọc để trong `details.code`.

## Migration mới (V16, không sửa migration cũ)
Đối chiếu tên bảng và cột với V1/V2 trước khi viết.
```sql
ALTER TABLE posts ADD COLUMN kind VARCHAR(16) NOT NULL DEFAULT 'FREE'
    CHECK (kind IN ('FREE','TEMPLATE'));
ALTER TABLE posts ADD COLUMN share_type VARCHAR(32);
ALTER TABLE posts ADD COLUMN share_code VARCHAR(64);
ALTER TABLE posts ADD COLUMN share_value JSONB;          -- số liệu chép từ Learning
ALTER TABLE posts ADD COLUMN achieved_at TIMESTAMPTZ;
ALTER TABLE posts ADD CONSTRAINT chk_posts_template
    CHECK ((kind = 'TEMPLATE') = (share_code IS NOT NULL));
CREATE UNIQUE INDEX uq_posts_author_share ON posts(author_id, share_type, share_code)
    WHERE kind = 'TEMPLATE' AND status <> 'DELETED';
CREATE INDEX idx_posts_template_feed ON posts(created_at DESC, id)
    WHERE kind = 'TEMPLATE' AND status = 'ACTIVE';
```
- Reaction: kiểm `CHECK` của cột reaction type ở V1/V2/V11; nếu có ràng buộc giá trị thì migration mở rộng sang 4 giá trị mới.
  Reaction cũ (`LIKE`, `LOVE`, `HELPFUL`, `ACCURATE`) chỉ gắn với bài `FREE` đã ẩn, giữ nguyên.
- Cột `share_value` kiểu `jsonb` phải map bằng `@JdbcTypeCode(SqlTypes.JSON)` (xem cạm bẫy trong CLAUDE.md).

## Code
- Domain: `Post` thêm `kind`, `shareType`, `shareCode`, `shareValue`; factory `Post.template(...)`. VO `PostKind`,
  `ShareType`. `ReactionType` thêm 4 giá trị mới (giữ giá trị cũ để đọc dữ liệu cũ, API không nhận).
- Application: `ShareTemplateUseCase`:
  1. gọi port `ShareableLookup` **trước, ngoài transaction**;
  2. mở transaction ngắn: insert, hoặc đọc bài cũ khi trùng.
- Port `ShareableLookup`, adapter mở rộng `LearningStatsClient` hoặc client mới theo cùng mẫu (`CallKind.READ`).
- Server không chứa chữ hiển thị; response trả `shareType`, `shareCode`, `shareValue`, `achievedAt`.
- Outbox: không thêm event. `post-reacted` giữ nguyên payload (`postId`).

## Test
- Testcontainers: migration chạy trên dữ liệu cũ; chia sẻ hai lần chỉ ra một dòng; bảng tin không lẫn bài `FREE`.
- Mockito: Learning không có mã → 403; Learning sập → 503 và không insert.
- `ArchitectureTest`.

## Rủi ro
- Request đồng thời: unique index chặn bản thứ hai; bắt `DataIntegrityViolationException` rồi đọc lại.
