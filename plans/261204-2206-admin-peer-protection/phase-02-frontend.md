# Phase 2: Frontend (`FE/frontend/src/features/admin/users`)

Phụ thuộc phase 1 (trường `rootAdmin`, mã lỗi). Context: [plan.md](plan.md). Repo FE nằm ngoài repo backend; commit riêng.

## Files

- `types.ts`: thêm `rootAdmin?: boolean` vào `User`.
- `lib/userPermissions.ts` (mới, hàm thuần): `adminActionBlock(actor, target, action)` trả `null` hoặc lý do tiếng Việt; phản chiếu bảng luật mục 4 của plan.md. Actor lấy từ user đăng nhập (đã có `userId`/`email` trong `UsersPage`; cần thêm cờ root của actor từ `GET /api/users/me`/danh sách).
- `components/UserRowMenu.tsx`: nhận thêm `blockReason`; các mục Phân quyền, Khóa/Mở khóa, Đặt lại mật khẩu, (Xóa nếu có) `disabled` khi bị chặn; hiển thị lý do (title/hint). Giữ Chi tiết, Lịch sử đăng nhập, Điều chỉnh điểm.
- `pages/UsersPage.tsx`: tính `blockReason` cho mỗi hàng; trong `RoleChoices` khóa checkbox ADMIN nếu actor không root (không cấp được), giữ `protectedAdmin` cho self.
- `lib/userErrors.ts`: ánh xạ `details.code` mới sang câu tiếng Việt (dự phòng khi backend từ chối).
- Test: `pages/UsersPage.menu.test.tsx` thêm ca: actor thường + hàng admin khác → 4 mục bị khóa; actor root → mở; hàng root → khóa với mọi actor.

## Hành vi UI

| Hàng | Actor thường | Actor root |
| --- | --- | --- |
| Non-admin | đủ mục (trừ cấp ADMIN) | đủ mục |
| Admin thường khác | mục ghi bị khóa, hint "Cần quản trị viên gốc" | đủ mục |
| Root | mục ghi bị khóa, hint "Tài khoản gốc được bảo vệ" | bị khóa |
| Chính mình | như hiện tại | như hiện tại |

UI chỉ gợi ý; backend vẫn là chốt chặn. Khi server trả `PEER_ADMIN_PROTECTED` (dữ liệu cũ trên màn hình), hiện thông báo và `list.refresh()`.

## Kiểm tra

`npm test -- UsersPage` (hoặc lệnh test của FE repo), `tsc`/lint theo script có sẵn; mở thủ công trang Admin/Users với 2 tài khoản admin để xác nhận.
