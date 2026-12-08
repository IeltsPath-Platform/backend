# Phase 4: Web (`FE/frontend/src/features/admin`)

Liên quan: mọi mục của `plan.md`. Làm sau khi API của phase 1–3 đã merge (riêng phần bỏ nút làm cùng lúc).

## Menu Admin sau khi sửa

| Mục | Đường dẫn | Ghi chú |
|---|---|---|
| Tổng quan hệ thống | `/admin/system` | dùng `GET /api/users/admin/stats` |
| Người dùng | `/admin/users` | |
| Nhật ký quản trị | `/admin/audit` | mới, nếu làm API nhật ký chung ở phase 1 bước 4 |
| Dịch vụ | `/admin/services` | thêm tab "Hàng đợi lỗi" (dead-letter) |
| Thống kê học viên | `/admin/activity` | đổi tên từ "Hoạt động", ghi chú ngày theo giờ VN |

## Màn Người dùng

1. `UserRowMenu` (D0): bỏ mục "Chỉnh sửa" (`onEdit`). "Điều chỉnh điểm" chỉ hiện ở hàng có vai trò `CUSTOMER` và không
   phải chính mình (mục 4). Menu sau khi sửa:
   - hàng người khác: Chi tiết · Phân quyền (chỉ admin gốc) · Đặt lại mật khẩu · Khóa/Mở khóa · Điều chỉnh điểm (học viên) · Lịch sử đăng nhập;
   - hàng của chính mình: Chi tiết · Đổi mật khẩu (sang trang Hồ sơ) · Lịch sử đăng nhập; sửa tên/SĐT ở trang Hồ sơ.
2. `UserEditor`: bỏ phần `profile` (form họ tên, SĐT, ô trạng thái, nút Xóa theo D1a); component chỉ còn phần Phân quyền,
   đổi tên cho đúng (ví dụ `RoleEditor`). Khóa/Mở khóa chỉ ở menu, khóa mở hộp chọn lý do (mục 9).
   Modal Chi tiết: bỏ nút "Sửa", chỉ còn "Đóng". Bỏ `updateUser` khỏi `userAdminApi` và `profileSchema` khỏi `UsersPage`.
3. `CreateUserForm`: bỏ lựa chọn `CUSTOMER`, không chọn sẵn vai trò; chọn ADMIN thì các ô khác tắt (D4, D5). (D3b) bỏ
   ô mật khẩu, thay bằng dòng "Người dùng sẽ nhận email để tự đặt mật khẩu".
4. Modal chi tiết: thêm "Quản trị viên gốc", "Email đã xác minh", "Cách đăng nhập" (mật khẩu/Google), và tab "Nhật ký"
   gọi `GET /api/users/{id}/auth-events` (mục 5, 14).
5. `AdjustPointsForm`: hiện số dư và 10 giao dịch gần nhất trước khi nhập; ánh xạ `SELF_POINT_ADJUSTMENT`,
   `IDEMPOTENCY_KEY_REUSED`, vượt trần sang câu tiếng Việt.
6. `userErrors.ts`: thêm mã mới; bỏ `deleteUser` khỏi `userAdminApi` (D1a).

## Màn Tổng quan

- `SystemOverviewPage`: bỏ `listAllUsers`, dùng `fetchUserStats`. Bỏ `listAllUsers` khỏi API.

## Màn Dịch vụ

- Tab "Hàng đợi lỗi": ba khối access, learning, notification; mỗi queue hiện số tin, nút "Phát lại" có hộp xác nhận.

## Test

- Cập nhật `UsersPage.menu.test.tsx`, `UsersPage.test.tsx`, `SystemOverviewPage.test.tsx`, `ActivityPage.test.tsx`.
- Thêm test: không hàng nào có "Chỉnh sửa", modal Chi tiết không có nút "Sửa"; hàng nhân sự không có "Điều chỉnh điểm";
  khóa không chọn lý do thì không gửi.
- Chạy test web của thư mục `features/admin` và lint.
