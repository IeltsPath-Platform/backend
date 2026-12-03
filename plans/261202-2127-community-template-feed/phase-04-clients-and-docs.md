# Phase 4: Web, mobile, tài liệu

## Web (`FE/frontend`) và mobile
- Bảng tin: thẻ gồm avatar, tên, thời gian ("22 tiếng"), câu dựng theo `shareCode` + `shareValue`, hình minh họa
  theo loại thẻ, nút ❤️ có số đếm, hàng nút cổ vũ, nút chia sẻ ra ngoài, dòng "X và nhiều người khác đã thích".
- Màn huy hiệu và màn chúc mừng sau bài: nút "Chia sẻ lên bảng tin"; đổi thành "Đã chia sẻ" khi đã có bài.
- Gỡ: ô soạn bài, chọn ảnh/nền, bình luận, báo cáo, bookmark, ô tìm kiếm, hàng chờ báo cáo của admin.
- Bảng câu hiển thị theo mã đặt ở client (dịch được, không phụ thuộc server).

## Kiểm tay
1. Chia sẻ huy hiệu hai lần: chỉ một bài.
2. Sửa request để chia sẻ mã chưa đạt: 403, toast tiếng Việt.
3. Người khác thả 🎉: chuông nhảy realtime.
4. Tắt learning-service rồi chia sẻ: 503, toast tiếng Việt.
5. App bản cũ gọi `POST /posts`: 410 với thông báo tiếng Việt.

## Tài liệu
- `services/community-service/README.md`
- `docs/system-architecture.md`: luồng community, bảng HTTP, mục quyết định ("bỏ nội dung tự do để không còn gì phải
  kiểm duyệt")
- `docs/contracts/community-events-v1.md`, contract mới `docs/contracts/community-share-v1.md`
