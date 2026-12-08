---
title: "Rà soát và sửa luồng màn hình Admin"
status: đã làm, chờ merge
priority: P1
branch: "feat/admin-flow-review"
tags: [user-service, access-service, learning-service, frontend, rbac, audit]
created: "2026-12-06T23:16:00+07:00"
---

# Plan: Rà soát luồng Admin

Phạm vi: vai trò `ADMIN` trên web: 4 màn `/admin/system`, `/admin/users`, `/admin/services`, `/admin/activity` và các
API chỉ dành cho ADMIN ở backend. Nền: plan `261127-2040-admin-system-only-roles` (Admin chỉ quản lý hệ thống và người
dùng) và `261204-2206-admin-peer-protection` (admin gốc, đã commit `77587b24`).

Mọi dẫn chứng dưới đây đã kiểm trên code nhánh `feat/admin-root-protection` ngày 2026-12-06.

## Tiến độ (2026-12-07)

Leader duyệt các đề xuất trong `reports/analysis-261207-2145-admin-flow-solution-report.md`. Làm trên nhánh
`feat/admin-flow-review` (tách từ `dev`, backend và web), đã commit.

| Mục | Kết quả |
|---|---|
| 1, 2, 3, 5, 6, 8, 9, 10, 13, 14 | Đã làm |
| 4 (chỉnh điểm, phase 2) | Leader đã làm trên `dev`, không làm lại. Riêng web: tài khoản đã xóa không còn chỉnh được |
| 7 (ADMIN kiêm vai trò) | `dev` đã có luật "một tài khoản một vai trò" |
| 11 (giới hạn bài giám khảo) | **Giữ API.** Plan ghi giám khảo tự chỉnh được là sai: `/me/examiner-profile` không có `dailyLimit` |
| 12 (cộng đồng) | `dev` đã đổi thành chỉ dành cho học viên |

Leader duyệt ngày 2026-12-08: sửa `DeadLetterReplayer` (`common-events`) ngay trong nhánh này; chạy lại bị dừng giữa
chừng trả 503 thay vì 500; bỏ các API quản trị của user-service đã ghi trong `docs/contracts/user-management-v1.md`.
Content, Community, Game, Library cũng có API xem và chạy lại hàng đợi lỗi `user-deleted`.

Khác với plan gốc: D3 giữ mật khẩu tạm, không bắt đổi lần đầu; không làm màn nhật ký chung (xem trong Chi tiết người
dùng); hàng đợi lỗi là màn riêng `/admin/dead-letters` (leader yêu cầu tách khỏi trang Dịch vụ ngày 2026-12-08); Access, Assessment, Learning, Notification có API chạy
lại và xem metadata tin lỗi. Test case: `reports/test-cases-261208-0846-admin-flow-report.md` (chưa chép vào Report 5.0).

## 1. Vấn đề tìm thấy

### P0: sai quyền hoặc sai nghĩa

| # | Vấn đề | Dẫn chứng |
|---|---|---|
| 1 | Admin thường **sửa được họ tên, SĐT của admin khác và của admin gốc**. Luật admin gốc chỉ gắn vào đổi vai trò, khóa, xóa, đặt lại mật khẩu; bỏ sót "Chỉnh sửa". FE cũng mở "Chỉnh sửa" cho mọi hàng. **Nhóm chốt 2026-12-06: Admin không được sửa thông tin cá nhân của người dùng** → bỏ hẳn chức năng (xem D0). | `PUT /api/users/{id}` → `UpdateUserUseCase` không gọi `AdminManagementPolicy`; `UserRowMenu` mục `edit` không có `disabled` |
| 2 | "Xóa tài khoản" thực ra chỉ chuyển sang `INACTIVE` (`user.deactivate()`), giống hệt chọn "Ngưng hoạt động" ở ô trạng thái, và bật lại được. Hộp xác nhận lại nói "không thể hoàn tác". Hai nút làm một việc, câu chữ sai. | `DeleteUserUseCase` → `User.deactivate()`; `UsersPage.removeUser` |
| 3 | Các API quản trị phụ không qua luật admin gốc và không ghi nhật ký: `PUT/DELETE /api/users/{id}/profile`, `DELETE /{id}/oauth/{provider}`, `GET/DELETE /{id}/action-tokens`. Web không dùng API nào trong số này. Admin thường gỡ được liên kết Google, xóa hồ sơ học tập của admin gốc. | `UserManagementController`; `DeleteLearnerProfileUseCase`, `RevokeUserActionTokensUseCase` không khóa, không kiểm |
| 4 | Điều chỉnh điểm: (a) không lưu ai đã chỉnh; (b) dùng lại `idempotencyKey` với số điểm khác vẫn trả kết quả cũ thay vì `409` (trái AGENTS §3.9); (c) admin **tự cộng điểm cho chính mình** được; (d) mục này hiện cả trên hàng admin, giám khảo, nhân sự; (e) không có trần, không thấy số dư trước khi chỉnh. | `AdjustPointsUseCase`, `AdminAccessController`, `UserRowMenu` mục `points` |
| 5 | Nhật ký quản trị thiếu người thực hiện: `ROLE_CHANGED`, `ACCOUNT_STATUS_CHANGED` không ghi `actorId`, không ghi vai trò trước/sau; tạo, sửa, xóa tài khoản không ghi gì. Chỉ đặt lại mật khẩu ghi `actorId`. Không có màn nào xem được nhật ký. | `AssignRoleUseCase`, `ChangeUserStatusUseCase`, `CreateUserUseCase`, `UpdateUserUseCase`, `DeleteUserUseCase`; `GET /{id}/auth-events` có nhưng web chưa gọi |

### P1: trái quy tắc dự án hoặc trái quyết định 27/11

| # | Vấn đề | Dẫn chứng |
|---|---|---|
| 6 | Tổng quan hệ thống tải **toàn bộ** người dùng (`findAll()` không phân trang) chỉ để đếm theo vai trò, trạng thái. Trái AGENTS §3.7; chậm dần theo số học viên. | `GET /api/users/admin/all` → `GetAllUsersUseCase`; `SystemOverviewPage` |
| 7 | ADMIN được kiêm `STAFF_MANAGER`, `SALES_STAFF`, `CUSTOMER`. Kiêm `STAFF_MANAGER` thì Admin lại tạo gói, loại mã: ngược quyết định 27/11 "Admin không tham gia bán mã". | `RoleAssignmentPolicy` chỉ cấm ADMIN + CONTENT_AUTHOR/EXAMINER |
| 8 | Form "Tài khoản nhân sự mới" mặc định chọn `CUSTOMER`; admin đặt mật khẩu và biết mật khẩu đó; tài khoản `ACTIVE` ngay, email chưa xác minh, người được tạo không nhận email nào. | `CreateUserForm`, `CreateUserUseCase`, `User.register` |
| 9 | Khóa tài khoản không có lý do. Người bị khóa và admin khác không biết vì sao. | `useUserLock`, `ChangeUserStatusRequest` |

### P2: thiếu màn hình cho API đã có, hoặc gây hiểu nhầm

| # | Vấn đề | Dẫn chứng |
|---|---|---|
| 10 | Ba service có API xem và phát lại dead-letter cho ADMIN, web không có màn nào. Trang "Dịch vụ" chỉ có trạng thái Eureka. | `DeadLetterAdminController` ở access, learning, notification |
| 11 | `PUT /api/users/{id}/examiner-profile/capacity` chỉ ADMIN gọi được, web không có chỗ dùng. | `ExaminerController` |
| 12 | Kiểm duyệt cộng đồng: backend cho ADMIN ẩn/xóa bài, nhưng Admin đăng nhập bị đưa vào `/admin`, trang cộng đồng không có nút ẩn; cộng đồng nay là bản tin mẫu (bài tự sinh), báo cáo đã bỏ. | `CommunityActor.administrator`, `RetiredCommunityController` |
| 13 | Trang "Hoạt động" là thống kê học viên (DAU/WAU/MAU), dễ bị hiểu là nhật ký thao tác của admin. Ngày tính theo UTC, lệch 7 giờ so với giờ Việt Nam. | `ActivityPage` |
| 14 | Chi tiết người dùng không hiện: admin gốc, email đã xác minh, đăng nhập bằng Google hay mật khẩu. Response đã có các trường này. | `UsersPage` modal `viewing` |

## 2. Quyết định

### Đã chốt

- **D0 (nhóm chốt 2026-12-06): Admin không sửa họ tên, số điện thoại của người dùng.** Thông tin cá nhân do người dùng tự
  sửa ở trang Hồ sơ (`PUT /api/users/me`, giữ nguyên). Với tài khoản người khác, Admin chỉ: xem, đặt lại mật khẩu,
  khóa/mở khóa, điều chỉnh điểm (học viên), xem lịch sử đăng nhập; admin gốc thêm Phân quyền.
  Lệch với SRS v1 FT-08 ("reads and updates a user's name and phone number") và FDS v1 màn User Detail (ô Full name /
  Phone, `admin.updateUser`): phase 5 ghi lại thay đổi này trong tài liệu.

### Cần chốt

| ID | Câu hỏi | Đề xuất của tôi | Lý do |
|---|---|---|---|
| D1 | "Xóa" nghĩa là gì? (a) bỏ nút Xóa, chỉ giữ Khóa/Mở khóa; (b) Xóa = ẩn danh hóa thật, không hoàn tác (dùng lại luồng xóa tài khoản đã có); (c) giữ, chỉ sửa câu chữ thành "Ngưng hoạt động" | **(a)** | Hôm nay Xóa và Khóa cùng chặn đăng nhập và cùng mở lại được; hai nút là thừa. Ẩn danh hóa do admin bấm là thao tác nguy hiểm, nên để người dùng tự yêu cầu |
| D2 | Bốn API phụ ở mục 3: (a) bỏ hẳn; (b) giữ, gắn luật admin gốc và ghi nhật ký | **(a) bỏ**, riêng gỡ liên kết Google thì (b) nếu nhóm cần hỗ trợ người mất tài khoản Google | Không màn nào dùng; mỗi API thừa là một lỗ quyền |
| D3 | Tạo tài khoản nhân sự: (a) giữ mật khẩu tạm do admin đặt; (b) gửi email mời, người được tạo tự đặt mật khẩu | **(b)** nếu còn thời gian, không thì (a) + bắt đổi mật khẩu lần đầu | Admin biết mật khẩu thì đăng nhập thay người khác được; plan 27/11 đã chọn không bắt đổi, nên đây là đổi quyết định cũ, cần bạn đồng ý |
| D4 | ADMIN có được kiêm vai trò khác? | **Không**: ADMIN là vai trò duy nhất của tài khoản đó | Đúng quyết định 27/11; dữ liệu cũ đang kiêm thì giữ, chỉ chặn khi lưu lần sau |
| D5 | Form tạo có cho chọn `CUSTOMER` không? | **Không**: học viên tự đăng ký | Tiêu đề form đã là "nhân sự" |
| D6 | Màn dead-letter (mục 10) và giới hạn bài giám khảo (mục 11) có làm trong đợt này? | **Dead-letter: có** (tab trong "Dịch vụ"); **giới hạn giám khảo: bỏ API admin** vì giám khảo tự chỉnh | Dead-letter là việc vận hành thật của Admin; capacity có hai đường sửa thì dễ giẫm nhau |
| D7 | Kiểm duyệt cộng đồng (mục 12) | **Bỏ quyền ADMIN ở community** | Bài đều tự sinh, không còn báo cáo; giữ quyền mà không có màn là quyền chết |
| D8 | Ngày thống kê: UTC hay `Asia/Ho_Chi_Minh`? | **Asia/Ho_Chi_Minh** | Người xem là nhóm ở Việt Nam |

## 3. Phases

| # | Nội dung | Repo | Phụ thuộc |
|---|---|---|---|
| 1 | [user-service: luật quyền, xóa/khóa, nhật ký, thống kê](phase-01-user-service.md) | backend | D1–D5 |
| 2 | [access-service: điều chỉnh điểm](phase-02-access-points.md) | backend | |
| 3 | [Dọn API thừa, dead-letter, thống kê theo giờ VN](phase-03-other-services.md) | backend | D6–D8 |
| 4 | [Web: màn Người dùng, Tổng quan, Dịch vụ, Nhật ký](phase-04-frontend.md) | frontend | 1, 2, 3 |
| 5 | Tài liệu: `docs/system-architecture.md` (luật quản trị), contract HTTP đổi, Report test case; ghi bỏ "Admin cập nhật tên/SĐT" so với SRS v1 FT-08 và FDS v1 User Detail (D0) | backend, report | 1–4 |

Thứ tự merge: thêm API mới (backend) trước web; bỏ API cũ thì web bỏ nút trước hoặc cùng lúc.

## 4. Tiêu chí nghiệm thu

- [x] `PUT /api/users/{id}` không còn (mọi admin, kể cả gốc); web không còn mục "Chỉnh sửa" và nút "Sửa" ở trang Người dùng.
- [x] Người dùng (kể cả admin) vẫn tự sửa họ tên, SĐT của mình ở trang Hồ sơ qua `PUT /api/users/me`.
- [ ] Mọi thao tác ghi trên tài khoản người khác (tạo, đổi vai trò, khóa, mở khóa, đặt lại mật khẩu, chỉnh điểm) để lại một dòng nhật ký có `actorId`, loại thao tác, người bị tác động, thời điểm; đổi vai trò ghi cả vai trò trước và sau.
- [x] Khóa bắt buộc chọn lý do; lý do hiện trong nhật ký.
- [x] Tổng quan hệ thống không còn gọi `/api/users/admin/all`; số liệu đến từ một truy vấn đếm.
- [x] Không tạo được tài khoản ADMIN kiêm vai trò khác.
- [ ] Chỉnh điểm: tự chỉnh cho mình → 403; cùng key khác payload → 409; ledger lưu người chỉnh; menu chỉ hiện ở hàng học viên.
- [x] Không còn nút nào nói "không thể hoàn tác" cho thao tác hoàn tác được.
- [x] `ArchitectureTest`, test user-service, access-service và test web liên quan đều qua.

## 5. Không làm trong plan này

- Không đổi cơ chế admin gốc (cột `root_admin`, không chuyển giao qua UI).
- Không thêm vai trò mới, không đổi `CanonicalRoles`.
- Không làm 2FA cho admin, không giới hạn IP (ngoài phạm vi đồ án; ghi vào rủi ro).

## 6. Câu hỏi chưa chốt

- D1–D8 ở mục 2 (D0 đã chốt).
- Buổi họp nêu những điểm nào? Đối chiếu với 14 mục trên để bổ sung những gì plan còn thiếu.
