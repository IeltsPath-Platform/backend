# Tiến độ sửa review kiến trúc backend

Cập nhật: 05/12/2026. Nguồn đúng về từng phase là các file `phase-*.md` cùng thư mục; file này chỉ ghi đã làm tới đâu và việc còn lại. Backend PR đã merge nằm trong `main` hoặc `dev` (từ 04/12 PR backend mở vào `dev`).

## Tóm tắt

| Phase | Nội dung | Trạng thái | PR |
| --- | --- | --- | --- |
| 1 | HTTP ra khỏi transaction và khóa ở learning | Phần lớn xong; còn PR đang mở, chưa chạy toàn bộ test learning sau khi gộp | Đã merge: #267, #316–#324, #326. Đang mở: #327, #328, #329, #330, #331, #334, #335 |
| 2 | Thu hồi access token qua Redis | Xong | [#268](https://github.com/IeltsPath-Platform/backend/pull/268) |
| 3 | Gỡ đánh giá AI và cơ chế ghim phiên bản prompt | Xong | #273, #274; web [frontend #142](https://github.com/IeltsPath-Platform/frontend/pull/142) |
| 4 | Persistence ra khỏi application, luật ArchUnit mới | Xong | #278, #279, #284–#290, #304 |
| 5 | Các vi phạm layer nhỏ | Xong | #281, #282, #283 |
| 6 | Một cơ chế retry consumer | Xong | #269, #293–#303 |
| 7 | Outbox relay dùng chung | Xong | #305, #306, #308, #310–#314 |
| 8 | Module con cho learning | Xong | [#339](https://github.com/IeltsPath-Platform/backend/pull/339): chia 11 module và luật ArchUnit; PR tiếp theo: tách `LearningContentClient` thành năm cổng hẹp và tách hai cộng tác viên khỏi `SubmitPracticeAttemptUseCase`. Các vòng cũ đóng băng theo thiết kế |
| 9 | Dọn hạ tầng lặp và tài liệu lệch | Xong | #291, #292, #293, #337 (request factory chung), #338 (quy ước khóa Redis) |
| 10 | Gỡ "Việc cần làm" của content author và số liệu đi kèm | Xong | #272, #275; web [frontend #142](https://github.com/IeltsPath-Platform/frontend/pull/142) |
| 11 | Gỡ bộ chấm essay dự phòng của Assessment | Xong | #276, #277, #280 |

## Đã làm

### Phase 2: thu hồi token (PR #268)

- Mỗi lần thu hồi (một phiên hoặc cả tài khoản) ghi thêm một dòng vào bảng `access_token_revocations` (migration `V26` của user-service) trong cùng transaction.
- Ghi khóa Redis sau commit, thử lại tối đa 3 lần cách 30 ms.
- `RevocationReconcileJob` chạy mỗi phút, ghi lại vào Redis các dòng còn trong vòng đời access token và xóa dòng quá hạn. Ghi lại cùng giá trị thì vô hại nên nhiều instance cùng chạy được.
- `RevocationKeys` trong `common-security` là nơi duy nhất đặt tên khóa, dùng ở cả user-service và Gateway. Gateway bỏ khóa `auth:revoked:jti:` không ai ghi.
- Giữ quyết định đã chọn: Redis không trả lời thì Gateway vẫn cho request đi qua và đếm lỗi.

### Phase 6: retry consumer (PR #269, #293–#303)

- `MessageRetry.retryLater` gửi bản retry kèm publisher confirm và chỉ trả về sau khi broker xác nhận. Từ chối, không định tuyến được, hết hạn 5 giây hoặc mất kết nối thì ném `AmqpException`, listener lỗi và container trả bản gốc về queue; consumer idempotent nên xử lý lại an toàn. `MessageRetry` báo lỗi ngay lúc khởi động nếu template không bật publisher confirm.
- Helper chung để park message vào DLQ và xử lý sự kiện xóa người dùng trong `common-events`; các service dùng lại thay cho bản riêng của mình.

### Phase 7: outbox relay (PR #305, #306, #308, #310–#314)

- Module `common-outbox` có relay dùng chung; user, library, access, community, assessment và learning phát event qua module này thay cho bản relay tự viết.

### Phase 3, 10, 11

- Phase 3 và 10: Learning chấm Writing theo rubric "Đang dùng", không còn nhánh "đã ghim"; Assessment gỡ công cụ đánh giá AI; Learning bỏ hàng việc của content author và các số liệu đi kèm; Content bỏ hai lookup chỉ phục vụ hàng việc đó. Web gỡ các màn hình tương ứng (frontend #142).
- Phase 11: Learning thử lại essay bài thi với độ trễ tăng dần và đếm hạn mức ngày; Assessment chỉ chuyển essay sang Learning và bỏ bộ chấm dự phòng.

### Phase 4, 5

- Application và domain không còn import JDBC hay `EntityManager`; luật ArchUnit mới (#304) khóa lại.
- Các lỗi nghiệp vụ của access, content, library được đặt tên theo loại và ánh xạ sang HTTP ở layer API.

### Phase 1: HTTP ra khỏi transaction và khóa

- Học viên vẫn có một khóa advisory trong transaction; giờ không use case nào của learning gọi Content, Access, User hay LLM khi đang giữ transaction hoặc khóa. Ba cách xử lý: đọc trước khi mở transaction khi dữ liệu luôn cần; `RemoteReads` khi dữ liệu chỉ cần sau khi luật DB chạy (transaction dừng ở lời gọi chưa có câu trả lời, gọi khi không giữ gì, chạy lại); việc tùy chọn cần Content (bài ôn lỗi bẫy, bài ôn tiêu chí) chỉ chọn ứng viên trong transaction và tạo sau commit trong transaction ngắn, lỗi ở bước này được ghi log và không hủy bài nộp. Các use case chỉ đọc không mở transaction quanh lời gọi từ xa.
- Đã chuyển: nộp bài tập lesson, nộp Practice, nộp và mở bài ôn, giỏ ôn, luyện tự do, chẩn đoán dò ngược, essay lesson, mở khóa course, giao đề topic/course, streak, hearts, các use case đọc.
- `RemoteCallGuard` (#267) bọc các client `Rest*`; test chạy chế độ `FAIL`. Lớp bọc không thấy Content giả trong test, nên việc kiểm "không có lời gọi trong transaction" ở các use case dùng Content giả dựa vào đọc code.

## Còn lại

| Việc | Ghi chú |
| --- | --- |
| Phase 1: merge các PR đang mở | #327 trước (các PR sau chứa commit của nó), rồi #328–#331, #334; #335 là tài liệu và cấu hình guard. PR đóng #332, #333 trùng với #324. |
| Phase 1: chạy toàn bộ test learning sau khi gộp | Từng PR chỉ chạy các lớp test liên quan. |
| Phase 1: theo dõi sau deploy | Counter `learning.remote_call.in_transaction`. `docker-compose.yml` local đặt `LEARNING_REMOTE_CALL_GUARD=FAIL` (sau khi #335 merge); config-repo mặc định `COUNT`. |
| Phase 8 | Tách learning thành 10 module con `learning.<layer>.<module>` (layer trước). Làm sau khi các PR phase 1 đang mở được merge: phase này đổi package của gần như mọi file learning nên xung đột với chúng. |
| Dọn worktree phụ | Sau khi các PR trên merge. |

## Lưu ý khi merge và triển khai

- Phase 2: migration `V26` mới cho user-service; build lại `common-security`, Gateway và user-service.
- Phase 6: access và notification có publisher confirm trong `application.yml`; service không có cấu hình này sẽ không khởi động.
- Phase 1: các PR #327–#331 và #334 chứa commit của nhau (merge theo thứ tự số). `dev` và `main` đang lệch nhau (PR #324 nằm ở `main`); cần đồng bộ trước khi gộp.
- PR backend vào `dev`, không vào `main`.

## Việc liên quan ngoài plan

- Báo cáo kết quả AI cho Speaking thi đầu vào: backend [#266](https://github.com/IeltsPath-Platform/backend/pull/266) đã merge; web [frontend #141](https://github.com/IeltsPath-Platform/frontend/pull/141). Mobile cần thêm nút báo cáo ở phía mobile.
- Backend [#265](https://github.com/IeltsPath-Platform/backend/pull/265) (push mở thẳng kết quả được báo cáo, đổi "giáo viên", quét điểm thưởng mỗi 5 giây) đã merge.

## Câu hỏi còn mở

- Không có câu hỏi nào chặn việc làm phase 8 hoặc phase 9.
