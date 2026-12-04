# Community 2.0: Bảng tin chia sẻ theo mẫu

- Ngày: 02/12/2026
- Trạng thái: leader đã duyệt (02/12/2026). Đợt 1 backend (phase 1-3) đã code xong trên nhánh
  `feat/community-template-feed`, chưa commit; phase 4 (web, mobile) đã code xong trên nhánh cùng tên ở hai repo,
  chưa commit, chưa kiểm tay trên trình duyệt/thiết bị. Q1-Q6 dùng đề xuất mặc định.
  Lệch so với phase 2: cột `share_value` là `INTEGER` thay vì `JSONB` (đủ cho huy hiệu; thẻ "Lên band" ở đợt 2 cần
  migration thêm cột).
- Phạm vi: `community-service`, một endpoint nội bộ ở `learning-service`, frontend web, mobile
- Thay thế plan định hướng [261128-2223-community-achievement-feed](../261128-2223-community-achievement-feed/plan.md).
  Plan đó chỉ chia sẻ huy hiệu. Plan này có thêm các mẫu chia sẻ khác, cách cổ vũ thay cho bình luận, và nhóm tính năng
  riêng của IELTSPath.

---

## 1. Tóm tắt

Hiện tại người dùng tự viết bài, đăng ảnh và bình luận. Ai cũng có thể đăng nội dung không phù hợp. Báo cáo phải chờ
admin xử lý tay, và hệ thống chưa có luật cấm đăng hay phạt người vi phạm.

Đề xuất: **bỏ toàn bộ nội dung tự do** (chữ, ảnh, bình luận). Bảng tin chỉ còn **thẻ chia sẻ theo mẫu có sẵn**, giống
Duolingo: thẻ chuỗi ngày học, thẻ huy hiệu, thẻ hoàn thành khóa... Server dựng mọi chữ trên thẻ từ dữ liệu đã xác minh.
Người khác chỉ tương tác bằng một bộ nút cổ vũ cố định.

Khi không còn chữ nào do người dùng tự viết thì cũng không còn gì phải kiểm duyệt. Vì vậy không cần xây hệ thống ban,
strike hay kháng cáo.

Để không thành bản sao Duolingo, plan thêm một số thẻ chỉ app luyện IELTS mới có: band ước tính tăng, cụm từ IELTS lưu
được vào bộ thẻ, rủ bạn học cùng bài, cam kết tuần (mục 5).

---

## 2. Hiện trạng và vấn đề (đã kiểm trên code)

| Điểm | Hiện tại | Vấn đề |
| --- | --- | --- |
| Đăng bài | Chữ tự do, 6 chủ đề, ảnh tải lên Supabase, nền màu | Nội dung không kiểm soát được: spam, quảng cáo, nội dung xấu |
| Bình luận | Bình luận, trả lời, nhắc tên (mention), 4 loại cảm xúc | Thêm một chỗ phải kiểm duyệt, dễ thành nơi cãi nhau |
| Báo cáo | Mỗi người báo một lần mỗi nội dung; admin xử lý từng báo cáo | Không tự ẩn khi nhiều người báo; admin phải trực |
| Hình phạt | Admin chỉ ẩn nội dung | Không có luật ban. Chỉ có cách khóa cả tài khoản, quá nặng với lỗi nhỏ |
| Người duyệt | Chỉ `ADMIN` | Không có đội kiểm duyệt riêng |

**Kết luận:** gốc của vấn đề là hệ thống nhận nội dung tự do mà không có đội và quy trình kiểm duyệt. Thêm nút ban chỉ
chữa triệu chứng. Bỏ nội dung tự do thì bỏ được nguyên nhân.

---

## 3. Các phương án đã cân nhắc

| | A. Giữ đăng tự do, thêm kiểm duyệt | **B. Chỉ thẻ chia sẻ theo mẫu (đề xuất)** |
| --- | --- | --- |
| Làm gì | Gom báo cáo, tự ẩn khi đủ N báo cáo, strike, cấm đăng có thời hạn, kháng cáo, lọc từ cấm | Chỉ đăng thẻ có sẵn do server xác minh; tương tác bằng tim và nút cổ vũ cố định |
| Khối lượng | Lớn: 3-4 bảng mới, job hết hạn ban, màn kháng cáo, màn admin | Vừa: 1 migration, 1 endpoint nội bộ, gỡ route cũ |
| Cần người kiểm duyệt | Có, liên tục | Gần như không |
| Rủi ro | Bị lợi dụng (rủ nhau báo cáo người vô tội để họ bị tự ẩn), lọc từ cấm dễ lách | Mất phần thảo luận tự do |
| Hợp với sản phẩm | Diễn đàn | App học có gamification (đã có streak, huy hiệu, league, XP) |

Chọn **B**. Learning đã có sẵn nguồn thành tích tin cậy (huy hiệu, streak, kết quả khóa). Phần thảo luận tự do không
phải mục tiêu chính của app học.

---

## 4. Thiết kế đợt 1 (MVP): thẻ thành tích + cổ vũ

### 4.1 Các loại thẻ

Mọi thẻ chỉ chứa **mã loại + số liệu** do server lấy từ Learning. Client tự dựng tiêu đề, icon, màu theo mã. Người
dùng không gõ được chữ nào lên thẻ.

| Loại thẻ | Ví dụ hiển thị | Nguồn dữ liệu (đã có) |
| --- | --- | --- |
| Chuỗi ngày học | "Đạt chuỗi 30 ngày học liên tiếp! 🔥" | Huy hiệu `STREAK_7`, `STREAK_30`, `STREAK_100` |
| Huy hiệu | "Đã thành thạo 50 kiến thức" | `KP_MAINTAIN_10/50`, `LEVEL_10`, `QUESTS_30` |
| Cột mốc khóa học | "Hoàn thành bài thi chủ đề đầu tiên", "Đã đạt khóa học" | `FIRST_TOPIC_TEST`, `COURSE_PASSED` |

### 4.2 Luồng chia sẻ

```text
Học viên bấm "Chia sẻ lên bảng tin" (màn huy hiệu / màn chúc mừng sau bài)
  → POST /api/community/shares  { type, code }
  → Community gọi Learning (ResilientCall, READ, ngoài transaction):
      GET /internal/learning/users/{userId}/shareables
      → Learning trả danh sách thành tích người này thật sự có (mã, số liệu, ngày đạt)
  → Có mã đó: Community tạo post kind=TEMPLATE, chép số liệu từ Learning (không lấy từ client)
  → Không có: 403 "Bạn chưa đạt thành tích này"
  → Learning lỗi: 503 "Chưa chia sẻ được, vui lòng thử lại sau"
```

- **Chống spam:** mỗi thành tích chia sẻ được một lần (unique `author_id + share_code`). Chia sẻ lại thì trả về bài cũ.
- **Không tự đăng:** học viên tự bấm chia sẻ (tôn trọng riêng tư). Tự đăng là tùy chọn ở đợt 2.
- **Không tạo vòng gọi:** Community đã gọi Learning để lấy streak, nên đây không phải cạnh gọi mới.

### 4.3 Tương tác: thay bình luận bằng nút cổ vũ

| Giữ / Thêm | Bỏ |
| --- | --- |
| ❤️ Thả tim (đếm như ảnh mẫu) | Bình luận, trả lời, nhắc tên |
| Bộ cổ vũ cố định: 🎉 Chúc mừng · 💪 Cố lên · 🔥 Đỉnh quá | Đăng ảnh, video, nền màu |
| Dòng "Lâm và nhiều người khác đã thích" | 4 loại cảm xúc cũ (`LIKE`, `HELPFUL`, `ACCURATE`...) |
| Nút chia sẻ ra ngoài (share sheet của điện thoại) | Lưu bài (bookmark), tìm kiếm toàn văn |
| Theo dõi, chặn, xóa bài của mình | Báo cáo và hàng chờ báo cáo của admin |

Event `community.post-reacted.v1` chỉ mang `postId` nên Notification vẫn báo "có người cổ vũ bạn" mà không phải đổi
contract.

### 4.4 Kiểm duyệt còn lại

- Thẻ đều theo mẫu, không có nội dung để báo cáo, nên gỡ báo cáo bài.
- Chỉ còn tên hiển thị và avatar là do người dùng tự đặt. Hai thứ này thuộc user-service; vi phạm thì admin khóa tài
  khoản (đã có `LOCKED`). Xem câu hỏi Q4: có cần nút "báo cáo hồ sơ" không.
- Giữ quyền admin ẩn một bài (`PUT /posts/{id}/status`) làm van an toàn.

### 4.5 Dữ liệu cũ

- **Không xóa dữ liệu.** Bài tự do cũ được đánh dấu `kind = FREE` và ẩn khỏi bảng tin. Bình luận và báo cáo giữ trong DB
  để tra cứu.
- Xóa hẳn các bảng cũ là quyết định riêng, làm sau và phải duyệt (thay đổi phá dữ liệu).

---

## 5. Điểm khác biệt so với Duolingo (đợt 2)

Duolingo dạy ngôn ngữ chung. IELTSPath luyện thi, có band điểm, kỹ năng, khóa học, game đối kháng và thư viện từ vựng.
Các ý tưởng dưới đây tận dụng dữ liệu đã có, nên vẫn **không cần kiểm duyệt** (mọi chữ đều từ hệ thống).

| # | Ý tưởng | Người dùng thấy gì | Vì sao khác Duolingo | Dữ liệu đã có | Công sức |
| --- | --- | --- | --- | --- | --- |
| D1 | **Thẻ "Lên band"** | "Band Writing ước tính tăng 5.5 → 6.0 📈" | Duolingo không có band thi. Đây là thứ học viên IELTS muốn khoe nhất | `estimatedBand` trong báo cáo Learning | Vừa |
| D2 | **Cụm từ IELTS của bạn** (tương tự "đã chia sẻ một câu" trong ảnh) | Thẻ một collocation trong kho từ vựng: "make a significant contribution: đóng góp đáng kể". Người xem bấm **"Lưu vào bộ thẻ"** | Bảng tin thành chỗ học được: lướt feed cũng có từ mới | Catalog từ vựng và flashcard ở Library (nội dung do đội content soạn) | Vừa |
| D3 | **"Học cùng"** trên thẻ | Thẻ "Vừa hoàn thành chủ đề X" có nút "Học chủ đề này"; thẻ game có nút "Thách đấu từ vựng" mở phòng game | Từ khoe thành tích sang rủ nhau học. Tận dụng game-service đã có | Topic ở Content, phòng ở game-service | Thấp: chỉ là deep link phía client |
| D4 | **Cam kết tuần** | Đầu tuần chọn mẫu: "Tuần này mình học 5 ngày" / "...làm 2 bài Writing". Cuối tuần hệ thống tự tạo thẻ "Đã giữ lời ✅". Bạn bè bấm 💪 Cố lên | Lời hứa công khai giúp giữ nhịp. Câu chữ chọn từ danh sách nên không phải kiểm duyệt | Mục tiêu học, activity ở Learning | Vừa-lớn |
| D5 | **Tổng kết tuần** | Thẻ "Tuần của bạn: 5 ngày · 140 câu · 3 kiến thức thành thạo" kiểu Spotify Wrapped thu nhỏ | Tổng kết theo kỹ năng IELTS, không chỉ XP | Bản chụp tuần `SnapshotJob` đã có | Vừa |
| D6 | **Thẻ thăng hạng league** | "Đã lên giải Vàng 🏆" | Có ở Duolingo, nhưng rẻ vì dữ liệu sẵn | `LeagueController` ở Learning | Thấp |
| D7 | **Tùy chọn riêng tư** | Bật/tắt tự động chia sẻ từng loại thẻ; ẩn mình khỏi bảng tin | Học viên ngại khoe band thấp được quyền chọn | Bảng cài đặt mới ở Community | Thấp |

**Đề xuất thứ tự đợt 2:** D3 và D6 trước vì rẻ, D1 và D2 tiếp theo vì tạo khác biệt rõ nhất, D5, D4, D7 sau.

Các ý tưởng **chưa nên làm** (YAGNI):

- Nhóm học hoặc chat: lại sinh ra nội dung tự do, quay về đúng vấn đề kiểm duyệt.
- Chia sẻ bài Writing/Speaking: lộ bài làm, và bài làm là chữ tự do.

---

## 6. Kế hoạch triển khai

| Phase | Nội dung | Đợt | Ước lượng | File |
| --- | --- | --- | --- | --- |
| 1 | Learning: endpoint nội bộ trả danh sách thành tích chia sẻ được | 1 | 0.5 ngày | [phase-01](phase-01-learning-shareables-endpoint.md) |
| 2 | Community: thẻ mẫu, cổ vũ, lọc bảng tin, migration | 1 | 1.5-2 ngày | [phase-02](phase-02-community-template-posts.md) |
| 3 | Gỡ đăng tự do, bình luận, báo cáo, upload (an toàn, không xóa dữ liệu) | 1 | 1 ngày | [phase-03](phase-03-retire-free-content.md) |
| 4 | Web + mobile: thẻ, nút cổ vũ, nút chia sẻ; gỡ composer | 1 | 1.5-2 ngày | [phase-04](phase-04-clients-and-docs.md) |
| 5 | Tính năng khác biệt D1-D7 | 2 | 5-7 ngày | [phase-05](phase-05-differentiators.md) |

Phụ thuộc: 1 → 2 → 3. Phase 4 chạy song song với 3 khi API phase 2 đã chốt. Đợt 1 khoảng **4-5 ngày** làm việc.

---

## 7. Tiêu chí hoàn thành đợt 1

- Không còn endpoint nào trong community nhận chữ hoặc ảnh do người dùng tự nhập.
- Chia sẻ thành tích chưa đạt trả 403; chia sẻ lặp trả về đúng bài cũ, không tạo bài mới.
- Learning lỗi thì trả 503 với thông báo tiếng Việt và không tạo bài.
- Thả tim hoặc cổ vũ thì chủ bài nhận thông báo realtime như hiện tại.
- Bài, bình luận, báo cáo cũ còn nguyên trong DB, chỉ ẩn khỏi bảng tin.
- Test Testcontainers cho migration và luồng chia sẻ; `ArchitectureTest` xanh; `ServiceDependencyGraphTest` không có vòng.

---

## 8. Rủi ro

| Rủi ro | Cách xử lý |
| --- | --- |
| Người dùng quen đăng tự do, phản ứng khi mất tính năng | Thông báo trước trong app; bài cũ vẫn còn trong DB nếu cần khôi phục |
| Bảng tin vắng vì ít thẻ | Đợt 2 thêm D1, D2, D5, D6 để có thêm thẻ; D7 có tùy chọn tự đăng |
| FE/mobile bản cũ còn gọi route đã gỡ | Route cũ trả `410 Gone` với thông báo tiếng Việt trong một bản phát hành, sau đó mới xóa code |
| Hai request chia sẻ cùng lúc | Unique index chặn bản thứ hai; bắt lỗi trùng rồi trả bài đã có |
| Admin tắt một mã huy hiệu | Bài đã đăng vẫn giữ; ghi rõ trong contract |

---

## 9. Cần leader quyết định

Theo `AGENTS.md` §5, đổi public route và event contract phải được duyệt.

| # | Câu hỏi | Đề xuất mặc định |
| --- | --- | --- |
| Q1 | Đồng ý bỏ hẳn đăng bài tự do, ảnh và bình luận? | Có |
| Q2 | Bài tự do cũ: ẩn hết, hay vẫn hiện trên trang hồ sơ của tác giả? | Ẩn khỏi bảng tin và hồ sơ; tác giả vẫn xóa được |
| Q3 | Bộ cổ vũ: chỉ ❤️, hay ❤️ + 3 nút 🎉 💪 🔥? | ❤️ + 3 nút |
| Q4 | Có giữ nút "báo cáo hồ sơ" (tên, avatar xấu) không? | Đợt 1 không; admin khóa tài khoản như hiện tại |
| Q5 | Đợt 2 làm những mục nào trong D1-D7? | D3, D6, D1, D2 |
| Q6 | Ngừng phát 3 event bình luận (`post-commented`, `comment-replied`, `comment-mentioned`)? | Có; giữ tên trong `common-events` và consumer bên Notification để xử lý nốt event cũ |
