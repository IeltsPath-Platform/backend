# Phase 1: user-service

Liên quan: mục 1, 2, 3, 5, 6, 7, 8, 9 của `plan.md`. Các bước có ghi (D…) chỉ làm theo lựa chọn đã chốt.

## Việc cần làm

1. **Bỏ quyền Admin sửa thông tin người dùng** (mục 1, D0 đã chốt)
   - Xóa `PUT /api/users/{id}` (`updateUser`) khỏi `UserManagementController`; xóa `UpdateUserRequest` nếu không còn
     nơi dùng.
   - **Giữ** `UpdateUserUseCase`: `UserController` còn dùng cho người dùng tự sửa hồ sơ của mình (`/me`). Không thêm
     `actorId` hay luật admin gốc vào use case này nữa.
   - Test: sửa `UserManagementControllerSecurityTest` (bỏ ca `PUT /{id}`, thêm ca ADMIN gọi → 404/405);
     `UserControllerSecurityTest`, `UpdateUserUseCaseTest` giữ nguyên.
   - Kiểm `docs/contracts/` và Swagger `springdoc.paths-to-match` không còn nhắc path này.

2. **Xóa tài khoản** (mục 2, D1)
   - (a): bỏ `DELETE /api/users/{id}` và `DeleteUserUseCase`; chỉ còn `PUT /{id}/status`. Ô trạng thái chỉ còn
     `ACTIVE` ↔ `LOCKED`; `INACTIVE` giữ trong enum cho dữ liệu cũ, admin không chọn được nữa.
   - (c): giữ API, chỉ đổi câu chữ ở web.

3. **Khóa có lý do** (mục 9)
   - `ChangeUserStatusRequest` thêm `reason` (enum `LockReason`: `SPAM`, `ABUSE`, `SECURITY`, `USER_REQUEST`, `OTHER`),
     bắt buộc khi `status = LOCKED`; ghi vào nhật ký. Không thêm cột vào `users`.

4. **Nhật ký quản trị** (mục 5)
   - Dùng bảng `auth_audit_events` và `AuthAuditSupport` đã có. Thêm khóa an toàn `roles` (chuỗi `ADMIN,EXAMINER` khớp
     regex hiện tại nếu đổi dấu phẩy thành `_`/`-`, hoặc mở rộng regex cho dấu phẩy) và `previousRoles`.
   - Mọi use case quản trị ghi `actorId`: `ADMIN_USER_CREATED`, `ROLE_CHANGED`
     (+ `previousRoles`, `roles`), `ACCOUNT_STATUS_CHANGED` (+ `reason`), `PASSWORD_RESET` (đã có).
   - API đọc: dùng `GET /api/users/{id}/auth-events` đã có (lọc theo người bị tác động). Thêm
     `GET /api/users/admin/audit?actorId=&type=&page=&size=` có phân trang nếu làm màn nhật ký chung (phase 4); cần
     index `(event_type, created_at)` và biểu thức trên `detail->>'actorId'` → migration mới.

5. **Thống kê cho Tổng quan** (mục 6)
   - `GET /api/users/admin/stats` → `{ total, byStatus: {ACTIVE: n, …}, byRole: {ADMIN: n, …} }`, hai câu `COUNT … GROUP BY`
     ở repository, không tải entity.
   - Bỏ `GET /api/users/admin/all` và `GetAllUsersUseCase` sau khi web chuyển sang stats.

6. **ADMIN không kiêm vai trò** (mục 7, D4)
   - `RoleAssignmentPolicy.validate`: có `ADMIN` thì tập vai trò phải đúng `{ADMIN}`; mã lỗi giữ `ROLE_CONFLICT`, câu
     "Tài khoản Quản trị viên chỉ có một vai trò Quản trị viên." Áp dụng cho tạo mới và đổi vai trò.

7. **Tạo tài khoản nhân sự** (mục 8, D3, D5)
   - D5: `CreateUserUseCase` từ chối `CUSTOMER` và tập rỗng (không còn mặc định `CUSTOMER`).
   - D3(b): không nhận `password`; tạo tài khoản với mật khẩu ngẫu nhiên không ai biết, sinh action token
     `PASSWORD_RESET` thời hạn 72 giờ, ghi `UserNoticeOutbox` event mời (event mới `StaffInvitedV1` + template ở
     notification-service, contract mới `docs/contracts/staff-invited-v1.md`).
   - D3(a): giữ mật khẩu tạm, thêm cờ `password_change_required` (migration) và chặn mọi API trừ đổi mật khẩu đến khi đổi.

8. **Bỏ API phụ** (mục 3, D2)
   - Bỏ `PUT/DELETE /{id}/profile`, `GET/DELETE /{id}/action-tokens`, (tùy D2) `DELETE /{id}/oauth/{provider}` khỏi
     `UserManagementController`. Use case nào không còn ai gọi thì xóa.

## Test

- Mockito cho từng use case: actor thường × target {học viên, admin khác, gốc, chính mình}.
- `@WebMvcTest` cho API mới/bỏ (404 cho path đã bỏ), message tiếng Việt.
- Testcontainers cho câu đếm stats và câu lọc nhật ký.
- `mvn -q -pl services/user-service -am test`, rồi `ArchitectureTest`.

## Rủi ro

- Bỏ API là đổi contract: kiểm mobile không gọi các path đó (`grep` thư mục `mobile`) trước khi xóa.
- Dữ liệu cũ ADMIN kiêm vai trò khác: không migrate; luật chỉ chạy khi lưu.
