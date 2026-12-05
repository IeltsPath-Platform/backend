# Plan: Chặn Admin tác động lẫn nhau ở trang Quản lý người dùng

- Ngày: 2026-12-04 | Trạng thái: **Đã triển khai trên nhánh `feat/admin-root-protection` (BE + FE), chưa commit** | Service: `user-service` + FE `admin/users`

## Quyết định đã chốt (leader, 2026-12-05)

- D1.1: phương án **A** (admin gốc bằng cờ `users.root_admin`).
- D1.2: root là **`admin@ielts.demo`** (callback demo đánh dấu; DB không có demo thì operator đặt bằng SQL, xem contract).
- D1.3 / UI: bỏ hẳn "Phân quyền" với admin thường. **Chỉ root được đổi vai trò** (mọi tài khoản, trừ tài khoản gốc) và
  tạo tài khoản ADMIN. Chặt hơn bảng mục 4 bên dưới (bảng đó cho admin thường đổi vai trò non-admin): đã bỏ quyền này.
- `SELF_ADMIN_REMOVAL` không còn đường tới được nên đã xóa; mã lỗi mới trả HTTP 403.
- Phạm vi: menu 3 chấm ở hàng user → Phân quyền, Khóa/Mở khóa, Xóa, Đặt lại mật khẩu.

## 1. Hiện trạng (đã kiểm code)

Controller `UserManagementController` chỉ có `@PreAuthorize("hasRole('ADMIN')")`. Mọi ADMIN ngang quyền nhau. Các luật đang có:

| Thao tác | Use case | Luật hiện có | Hở |
| --- | --- | --- | --- |
| Đổi vai trò | `AssignRoleUseCase` | không tự bỏ ADMIN của mình (`SELF_ADMIN_REMOVAL`); không bỏ ADMIN của admin active cuối (`LAST_ADMIN`); ADMIN không kèm CONTENT_AUTHOR/EXAMINER | Admin A **bỏ ADMIN của admin B** (và ngược lại) tự do; A **cấp ADMIN cho bất kỳ ai** |
| Khóa / đổi trạng thái | `ChangeUserStatusUseCase` | không tự khóa mình; không khóa admin cuối | A khóa B tự do |
| Xóa (vô hiệu hóa) | `DeleteUserUseCase` | không tự xóa; không xóa admin cuối | A xóa B tự do |
| Đặt lại mật khẩu | `AdminResetPasswordUseCase` | không reset của mình | A đặt mật khẩu mới cho B rồi **đăng nhập thành B** (chiếm tài khoản) |

Hai admin song song: khóa `lockActiveAdminUserIds()` đã tuần tự hóa nên không bị mất sạch admin (luật `LAST_ADMIN` giữ). Nhưng "A bỏ quyền B, B bỏ quyền A" vẫn xảy ra: ai bấm trước thắng, người kia bị đá ra (token bị thu hồi). Đó là cái "cấn": không có khái niệm ai được phép đụng ai.

Phía FE (`UserRowMenu`, `UsersPage`): menu chỉ chặn cho **chính mình** (`self`, checkbox ADMIN bị khóa); hàng của admin khác vẫn mở đủ mọi mục.

Ngoài ra `AssignRoleUseCase` còn 3 thông báo lỗi tiếng Anh (`SELF_ADMIN_REMOVAL`, `LAST_ADMIN`, `ROLE_CONFLICT` ở `RoleAssignmentPolicy`) vi phạm AGENTS §3.3 → sửa luôn trong plan này.

## 2. Phương án

| | Mô tả | Ưu | Nhược |
| --- | --- | --- | --- |
| **A. Admin gốc (root) bằng cờ, không thêm role** *(đề xuất)* | Thêm cột `users.root_admin boolean`. Admin thường chỉ quản lý non-admin. Chỉ root được cấp/bỏ ADMIN, khóa/xóa/reset mật khẩu admin khác. Root không bị ai đụng, kể cả root khác. | Rõ ràng, không đổi `CanonicalRoles` (cần duyệt theo AGENTS §5), 1 migration nhỏ, hết xung đột ngang hàng | Cần chọn root đầu tiên (seed/ENV); root là điểm tập trung quyền |
| B. Admin tuyệt đối không đụng admin khác | Không cột mới. Không ai bỏ/khóa/reset admin khác qua UI | Đơn giản nhất | Không có đường nào gỡ một admin sai/bị lộ ngoài sửa DB |
| C. Hai người duyệt | A tạo yêu cầu, admin khác duyệt | Dân chủ | Nặng: bảng yêu cầu, UI duyệt, hết hạn; vi phạm YAGNI cho quy mô hiện tại |

Đề xuất **A**.

## 3. Quyết định D1 cần bạn xác nhận

1. Chọn A / B / C.
2. Với A: ai là root đầu tiên? Đề xuất migration đặt root cho **admin active được tạo sớm nhất** và cho phép đổi bằng biến môi trường seed (`demo` data đã có admin test).
3. Admin thường có được **cấp ADMIN** cho user khác không? Đề xuất: **không** (chỉ root), vì đó là leo thang đặc quyền.

## 4. Bảng luật đích (phương án A)

Ký hiệu: actor = người thao tác, target = người bị thao tác.

| Target | Actor thường (ADMIN) | Actor root |
| --- | --- | --- |
| Non-admin (đổi vai trò không chạm ADMIN, khóa, xóa, reset mật khẩu) | Cho phép | Cho phép |
| Cấp ADMIN cho non-admin | **Chặn** `ADMIN_GRANT_ROOT_ONLY` | Cho phép |
| Admin thường khác | **Chặn** `PEER_ADMIN_PROTECTED` (mọi thao tác ghi) | Cho phép (còn luật `LAST_ADMIN`) |
| Root | **Chặn** `ROOT_ADMIN_PROTECTED` | **Chặn** (root không tự đổi, không bị root khác đổi) |
| Chính mình | Luật tự thân hiện có giữ nguyên | giữ nguyên |

Không cho xóa/bỏ cờ root qua API; chuyển giao root là việc riêng (ngoài phạm vi, làm bằng migration/ops khi cần).

## 5. Phase

| Phase | Nội dung | File |
| --- | --- | --- |
| 1 | Backend: cột root, policy domain, gắn vào 4 use case, thông báo tiếng Việt, test | [phase-01-backend.md](phase-01-backend.md) |
| 2 | Frontend: ẩn/khóa mục menu theo luật, tooltip lý do, ánh xạ mã lỗi mới | [phase-02-frontend.md](phase-02-frontend.md) |
| 3 | Docs: `docs/system-architecture.md` (luật quản trị user), contract nếu có | trong phase 1 |

## 6. Tiêu chí nghiệm thu

- Admin thường gọi `PUT /api/users/{adminKhác}/roles|status`, `PUT .../password`, `DELETE` → 403/409 với `details.code` đúng, thông báo tiếng Việt có dấu.
- Hai admin thường cùng bấm bỏ quyền nhau: cả hai đều bị từ chối, không ai mất quyền.
- Root bỏ ADMIN của admin thường thành công, phiên của người đó bị thu hồi như hiện tại.
- Luật `LAST_ADMIN` và luật tự thân hiện có không đổi.
- UI: hàng admin khác (với actor thường) không cho Phân quyền/Khóa/Xóa/Đặt lại mật khẩu, có lý do hiển thị; Chi tiết, Lịch sử đăng nhập vẫn xem được.
- `ArchitectureTest` và test user-service xanh.

## 7. Rủi ro

- Backend phải là nguồn chặn chính; UI chỉ gợi ý (không tin FE).
- Quyền root đọc từ DB trong transaction đã khóa, không đọc từ JWT claim (claim không đổi, `CanonicalRoles` giữ nguyên).
- Migration mới, không sửa migration cũ. Rollback: bỏ cột, hành vi về như hiện tại.
- Nếu đổi API response để FE biết `rootAdmin`, đây là thay đổi contract thêm trường (tương thích ngược) → cập nhật docs.

## Câu hỏi chưa chốt

- Chọn phương án nào (D1.1) và root đầu tiên là ai (D1.2)?
- Có cần cho root chuyển giao quyền root trong UI không, hay làm tay bằng ops?
