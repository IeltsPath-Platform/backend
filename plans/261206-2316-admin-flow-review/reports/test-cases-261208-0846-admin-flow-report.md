# Test case luồng Admin

Phạm vi: vai trò `ADMIN` trên web và API. "e2e" là kiểm qua Gateway trên stack Docker local; "tự động" là test trong repo.

| Mã | Chức năng | Bước | Kết quả mong đợi | Cách kiểm |
|---|---|---|---|---|
| ADM-01 | Quyền truy cập | Gọi API admin không token, bằng học viên, bằng tác giả | 401, 403, 403 | e2e |
| ADM-02 | Tạo nhân sự | Admin gốc tạo giám khảo, admin | 201 | e2e |
| ADM-03 | Tạo tài khoản | Chọn vai trò Học viên, để trống vai trò | 409 `STAFF_ROLE_REQUIRED` | e2e, tự động |
| ADM-04 | Một vai trò | Gửi hai vai trò | 422 `ROLE_CONFLICT` | e2e, tự động |
| ADM-05 | Bảo vệ admin | Admin thường khóa, đặt lại mật khẩu, phân quyền admin khác hoặc admin gốc | 403 `PEER_ADMIN_PROTECTED` hoặc `ROOT_ADMIN_PROTECTED` | e2e, tự động |
| ADM-06 | Quyền của admin gốc | Admin thường tạo admin hoặc phân quyền | 403 `ADMIN_GRANT_ROOT_ONLY`, `ROLE_CHANGE_ROOT_ONLY` | e2e, tự động |
| ADM-07 | Tự thao tác | Tự khóa mình, tự đặt lại mật khẩu ở khu quản trị | 409 | e2e, tự động |
| ADM-08 | Khóa tài khoản | Khóa không có lý do hoặc lý do lạ | 400 | e2e, tự động |
| ADM-09 | Khóa tài khoản | Khóa kèm lý do, rồi đăng nhập và dùng token cũ (cấp trước đó hơn 1 giây) | Đăng nhập 401, token cũ 401 | e2e |
| ADM-10 | Mở khóa | Mở khóa tài khoản | 200, đăng nhập lại được | e2e |
| ADM-11 | Nhật ký tài khoản | Xem Chi tiết người dùng sau khi tạo, khóa, phân quyền | Có người thực hiện, lý do khóa, vai trò trước và sau | e2e, tự động |
| ADM-12 | API đã bỏ | Sửa họ tên, xóa tài khoản người khác, đọc action token | Bị từ chối, dữ liệu không đổi | e2e |
| ADM-13 | Hồ sơ của mình | Admin tự sửa họ tên, SĐT | 200 | e2e |
| ADM-14 | Dữ liệu không đọc được | Id sai dạng, vai trò không tồn tại | 400 tiếng Việt, không phải 500 | tự động |
| ADM-15 | Thống kê tài khoản | Mở Tổng quan hệ thống | Số theo vai trò và trạng thái khớp danh sách | e2e, giao diện |
| ADM-16 | Dịch vụ | Mở trang Dịch vụ | 12/12 UP | giao diện |
| ADM-17 | Thống kê học viên | Xem theo khoảng ngày | Ngày tính theo giờ Việt Nam | tự động |
| DLQ-01 | Danh sách hàng đợi lỗi | Mở menu "Hàng đợi lỗi" (`/admin/dead-letters`) | 8 cột theo service, đủ hàng đợi, có số tin; một service lỗi không làm mất cột khác | e2e, tự động |
| DLQ-02 | Xem tin lỗi | Bấm "Xem tin" | Có mã tin, lý do, số lần; không có nội dung; số tin không đổi | tự động |
| DLQ-03 | Chạy lại | Bấm "Chạy lại", hủy rồi đồng ý | Chỉ chạy khi đồng ý; log có id admin | tự động |
| DLQ-04 | Chạy lại lỗi giữa chừng | Broker không nhận tin | 503 `DEAD_LETTER_REPLAY_STOPPED`, tin còn nguyên | tự động |
| DLQ-05 | Tên hàng đợi lạ | Gọi tên không đăng ký | 404 `UNKNOWN_DEAD_LETTER_QUEUE` | e2e, tự động |
| DLQ-06 | Cảnh báo | Hàng đợi còn tin quá 10 phút | Prometheus bật `DeadLetterMessagesWaiting` | `promtool test rules` |
| DLQ-07 | Chạy lại sau khi đã sửa lỗi | `scripts/dev/demo-dead-letters.ps1 -Kind Fixable`, rồi "Chạy lại" | Tin được xử lý, hàng đợi trống | thủ công |
| DLQ-08 | Chạy lại khi chưa sửa lỗi | `scripts/dev/demo-dead-letters.ps1 -Kind Invalid`, rồi "Chạy lại" | Tin quay lại hàng đợi lỗi, số tin không giảm | thủ công |

Chỉnh điểm (gói và điểm) do phần việc riêng trên `dev` đảm nhận, không nằm trong bảng này.
