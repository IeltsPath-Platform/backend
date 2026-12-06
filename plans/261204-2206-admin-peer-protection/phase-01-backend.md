# Phase 1: Backend (user-service)

Áp dụng sau khi D1 = phương án A được duyệt. Context: [plan.md](plan.md).

## Files

Sửa:
- `domain/aggregate/User.java`: thêm `rootAdmin` (boolean), chỉ đọc từ ngoài.
- `infrastructure/persistence/*UserJpaEntity`, mapper: map cột `root_admin`.
- `application/usecase/AssignRoleUseCase.java`, `ChangeUserStatusUseCase.java`, `DeleteUserUseCase.java`, `AdminResetPasswordUseCase.java`: gọi policy mới.
- `application/command/*`: không đổi (đã có `actorId`; reset dùng `adminId`).
- `domain/service/RoleAssignmentPolicy.java`: chuyển thông báo `ROLE_CONFLICT` sang tiếng Việt.
- `api/dto/response/UserResponse.java`: thêm `rootAdmin` (thêm trường, tương thích ngược).
- `api/controller/UserManagementController.java`: map `rootAdmin`.

Tạo:
- `domain/service/AdminManagementPolicy.java`: hàm thuần, không Spring.
- `src/main/resources/db/migration/V{next}__add_root_admin_flag.sql`: `ALTER TABLE users ADD COLUMN root_admin boolean NOT NULL DEFAULT false`; đặt root cho admin active tạo sớm nhất (cập nhật bằng 1 câu SQL, không destructive).
- Test: `AdminManagementPolicyTest`, bổ sung test 4 use case, 1 test Testcontainers cho migration + khóa song song.

## Policy

```text
AdminManagementPolicy.check(actor, target, action)
  action: GRANT_ADMIN | CHANGE_ROLES | CHANGE_STATUS | DELETE | RESET_PASSWORD
  target.rootAdmin                         -> ROOT_ADMIN_PROTECTED   (mọi actor, mọi action ghi)
  target là ADMIN, actor không root        -> PEER_ADMIN_PROTECTED
  GRANT_ADMIN (thêm ADMIN vào target), actor không root -> ADMIN_GRANT_ROOT_ONLY
```

Quy tắc đặt chỗ gọi: sau `userLock.lock(target)` và sau khi nạp target; đọc `actor` bằng `findById(actorId)` trong cùng transaction (actor đã bị khóa/xóa/bỏ ADMIN giữa chừng thì từ chối). Thứ tự khóa giữ nguyên: `lockActiveAdminUserIds()` → `userLock.lock(target)`; không thêm khóa mới, không gọi HTTP trong transaction.

Luật hiện có giữ nguyên và chạy sau policy: `SELF_ADMIN_REMOVAL`, `LAST_ADMIN`, `SELF_ACCOUNT_CHANGE`, `SELF_PASSWORD_RESET`.

## Mã lỗi và thông báo (tiếng Việt, kèm `details.code`)

| Code | Thông báo |
| --- | --- |
| `PEER_ADMIN_PROTECTED` | "Bạn không thể thay đổi tài khoản của quản trị viên khác. Hãy nhờ quản trị viên gốc thực hiện." |
| `ROOT_ADMIN_PROTECTED` | "Tài khoản quản trị viên gốc được bảo vệ, không thể thay đổi ở đây." |
| `ADMIN_GRANT_ROOT_ONLY` | "Chỉ quản trị viên gốc mới được cấp vai trò Quản trị viên." |
| `SELF_ADMIN_REMOVAL` | "Bạn không thể tự gỡ vai trò Quản trị viên của chính mình." |
| `LAST_ADMIN` | "Không thể gỡ vai trò của quản trị viên đang hoạt động cuối cùng." |
| `ROLE_CONFLICT` | "Quản trị viên không thể kiêm vai trò Content Author hoặc Examiner." |

Dùng `UserManagementRuleViolationException` (đã có, map qua `GlobalExceptionHandler` → `VietnameseErrorMessages`). Kiểm status HTTP hiện tại của exception này trước khi viết test (không đoán).

## Test (hẹp trước)

1. `AdminManagementPolicyTest`: bảng luật mục 4 của plan.md, từng ô.
2. Use case (Mockito): admin thường → admin khác bị chặn ở cả 4 thao tác; root → admin thường qua; ai → root bị chặn; admin thường cấp ADMIN bị chặn.
3. Testcontainers: hai admin thường gửi đồng thời bỏ ADMIN của nhau → cả hai bị 4xx, cả hai còn ADMIN.
4. Chạy: `mvn -q -pl services/user-service -am test`, rồi `-Dtest=ArchitectureTest`.

## Docs

Cập nhật `docs/system-architecture.md` (mục quản trị user/bảo mật): bảng luật mục 4, cờ `root_admin`, cách chuyển giao root. Thêm trường `rootAdmin` vào docs contract user nếu có file mô tả `UserResponse`.

## Rủi ro / rollback

- Migration chọn nhầm root: sửa bằng migration mới hoặc UPDATE ops có phê duyệt; không sửa migration đã áp.
- Rollback: revert code, giữ cột (vô hại), hoặc migration xóa cột theo phê duyệt.
