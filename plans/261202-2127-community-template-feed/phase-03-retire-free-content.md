# Phase 3: Gỡ nội dung tự do an toàn

## Gỡ
Trả `410 Gone` ("Tính năng này đã ngừng, bạn có thể chia sẻ thành tích lên bảng tin") trong một bản phát hành, sau đó
mới xóa code:
- `POST /posts`, `PUT /posts/{id}`
- bình luận: `/posts/{postId}/comments`, `/comments/{id}`, `/comments/{commentId}/replies`,
  `/comments/{commentId}/reactions/{type}`, `/comments/{id}/status`
- `/users/mention-suggestions`
- `/reports`, `/admin/reports`, `/admin/reports/{reportId}/decision`
- `/posts/bookmarked`, `/posts/{postId}/bookmark`
- `CommunityMediaController` (`POST /images`) và cấu hình bucket của community
- tham số tìm kiếm `q` của `GET /posts`

## Giữ
- `GET /posts/{id}` (link chia sẻ), `DELETE /posts/{id}` (tác giả xóa), `PUT /posts/{id}/status` (admin ẩn)
- follow, block, relationship, hồ sơ công khai
- purge khi xóa tài khoản, outbox relay

## Event và hạ tầng
- Ngừng phát `community.post-commented.v1`, `community.comment-replied.v1`, `community.comment-mentioned.v1`.
  - Giữ hằng trong `common-events`; Notification giữ consumer để xử lý nốt event còn trong queue.
  - `docs/contracts/community-events-v1.md`: ghi ba event trên là deprecated.
- Gateway: gỡ route upload ảnh của community khỏi tier `upload` trong `config-repo/api-gateway.yaml`.

## Dữ liệu
- Không xóa bảng hay dữ liệu. Xóa hẳn là migration riêng, cần duyệt.

## Kiểm
- `mvn -q -pl services/community-service -am test`
- `mvn -q -pl services/notification-service -am test`
- `mvn -q -pl infra/api-gateway test`

## Rollback
- Dữ liệu còn nguyên: revert commit của phase này là route cũ chạy lại.
