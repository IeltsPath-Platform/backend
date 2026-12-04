# Phase 5 (đợt 2): Tính năng khác biệt

Chỉ làm những mục leader chọn ở Q5. Mỗi mục là một PR riêng. Mục nào cũng giữ nguyên luật: chữ trên thẻ do hệ thống dựng,
người dùng không gõ tự do.

## D3. Nút "Học cùng" (thấp)
- Client: thẻ `COURSE_PASSED`/`FIRST_TOPIC_TEST` có nút mở topic/course tương ứng; thẻ liên quan từ vựng có nút
  "Thách đấu" mở tạo phòng game-service.
- Backend: có thể cần thêm `topicId`/`courseId` vào `shareValue` ở phase 1. Không có endpoint mới.

## D6. Thẻ thăng hạng league (thấp)
- Learning: `shareables` trả `LEAGUE_PROMOTED` với hạng mới và tuần, lấy từ dữ liệu chốt tuần của league.
- Unique theo `(author, LEAGUE_PROMOTED, <tuần>)`.

## D1. Thẻ "Lên band" (vừa)
- Learning: `shareables` trả `BAND_UP` khi band ước tính của một kỹ năng cao hơn mốc đã chia sẻ trước (so với bản chụp
  tuần trước trong `SnapshotJob`). `shareValue = { skill, from, to }`.
- Thẻ ghi rõ "ước tính" (báo cáo Learning luôn coi band là ước tính).
- Chỉ chia sẻ khi band tăng; không có thẻ band giảm.

## D2. Cụm từ IELTS + "Lưu vào bộ thẻ" (vừa)
- Nguồn: catalog từ vựng của Library (nội dung đội content soạn), chỉ những từ người dùng đã học hoặc đã lưu.
- Thêm cạnh gọi **community → library**. Trước khi làm phải kiểm `ServiceDependencyGraphTest`: library hiện không gọi
  community, nhưng phải xác nhận lại. Khai báo `LIBRARY_SERVICE_URL` trong config-repo của community, ghi bảng HTTP.
- Nút "Lưu vào bộ thẻ" gọi thẳng API flashcard sẵn có của Library từ client; community không lưu hộ.

## D5. Tổng kết tuần (vừa)
- Learning: `shareables` trả `WEEKLY_RECAP` từ bản chụp tuần (`SnapshotJob`): số ngày học, số câu, KP thành thạo mới.
- Hiển thị chỉ số đã có trong snapshot, không tính lại.

## D4. Cam kết tuần (vừa-lớn)
- Danh sách mẫu cố định ("Học 5 ngày", "Làm 2 bài Writing", "Ôn 50 từ").
- Phải quyết định cam kết lưu ở Learning (gần dữ liệu tiến độ) hay Community. Đề xuất Learning, vì kết quả cuối tuần
  cần dữ liệu activity; Community chỉ nhận thẻ `COMMITMENT_KEPT` qua `shareables`.
- Cần contract riêng; ước lượng lại sau khi chốt thiết kế.

## D7. Tùy chọn riêng tư (thấp)
- Bảng `community_share_preferences(user_id, share_type, auto_share)` và cờ ẩn khỏi bảng tin.
- Tự chia sẻ cần nguồn kích hoạt: hoặc client gọi `POST /shares` ngay sau màn chúc mừng khi cờ bật (đơn giản), hoặc
  consumer event từ Learning (phức tạp hơn, cần event mới). Đề xuất cách đầu.

## Kiểm
- Mỗi mục: test use case + Testcontainers cho query mới, `ArchitectureTest`, `ServiceDependencyGraphTest` nếu thêm cạnh gọi.
