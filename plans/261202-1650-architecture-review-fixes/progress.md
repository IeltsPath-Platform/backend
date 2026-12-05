# Tiến độ sửa review kiến trúc backend

Cập nhật: 03/12/2026. Nguồn đúng về từng phase là các file `phase-*.md` cùng thư mục; file này chỉ ghi đã làm tới đâu và việc còn lại.

## Tóm tắt

| Phase | Nội dung | Trạng thái | PR |
| --- | --- | --- | --- |
| 1 | HTTP ra khỏi transaction và khóa ở learning | Đang làm: mới có công cụ đếm | [backend #267](https://github.com/IeltsPath-Platform/backend/pull/267) |
| 2 | Thu hồi access token qua Redis | Xong | [backend #268](https://github.com/IeltsPath-Platform/backend/pull/268) |
| 3 | Gỡ đánh giá AI và cơ chế ghim phiên bản prompt | Web xong, backend chưa làm | [frontend #142](https://github.com/IeltsPath-Platform/frontend/pull/142) |
| 4 | Persistence ra khỏi application, luật ArchUnit mới | Chưa bắt đầu | |
| 5 | Các vi phạm layer nhỏ | Chưa bắt đầu | |
| 6 | Một cơ chế retry consumer | Xong phần chính | [backend #269](https://github.com/IeltsPath-Platform/backend/pull/269) |
| 7 | Outbox relay dùng chung | Chưa bắt đầu | |
| 8 | Module con cho learning | Một phần | Đã chia 11 module và thêm luật ArchUnit; còn tách `LearningContentClient` và gỡ các vòng đã đóng băng |
| 9 | Dọn hạ tầng lặp và tài liệu lệch | Chưa bắt đầu | |
| 10 | Gỡ "Việc cần làm" của content author và số liệu đi kèm | Web xong, backend chưa làm | [frontend #142](https://github.com/IeltsPath-Platform/frontend/pull/142) |
| 11 | Gỡ bộ chấm essay dự phòng của Assessment | Chưa bắt đầu | |

Cả sáu PR (backend #264, #267, #268, #269, frontend #142) đang mở, CI của GitHub xanh, chưa merge.

## Đã làm

### Phase 2: thu hồi token (PR #268)

- Mỗi lần thu hồi (một phiên hoặc cả tài khoản) ghi thêm một dòng vào bảng `access_token_revocations` (migration `V26` của user-service) trong cùng transaction.
- Ghi khóa Redis sau commit, thử lại tối đa 3 lần cách 30 ms.
- `RevocationReconcileJob` chạy mỗi phút, ghi lại vào Redis các dòng còn trong vòng đời access token và xóa dòng quá hạn. Ghi lại cùng giá trị thì vô hại nên nhiều instance cùng chạy được.
- `RevocationKeys` trong `common-security` là nơi duy nhất đặt tên khóa, dùng ở cả user-service và Gateway. Gateway bỏ khóa `auth:revoked:jti:` không ai ghi.
- Giữ quyết định đã chọn: Redis không trả lời thì Gateway vẫn cho request đi qua và đếm lỗi.
- Test: `common-security`, Gateway, user-service pass.

### Phase 6: retry consumer (PR #269)

- `MessageRetry.retryLater` gửi bản retry kèm publisher confirm và chỉ trả về sau khi broker xác nhận. Từ chối, không định tuyến được, hết hạn 5 giây hoặc mất kết nối thì ném `AmqpException`, listener lỗi và container trả bản gốc về queue; consumer idempotent nên xử lý lại an toàn.
- `MessageRetry` báo lỗi ngay lúc khởi động nếu template không bật publisher confirm. Access và notification bật `publisher-confirm-type: correlated` trong `application.yml` của mình, như learning.
- Test: `MessageRetryTest` (xác nhận, từ chối, hết hạn, không định tuyến, mất kết nối), notification, access, `common-events` pass (479 test); test retry và khởi động context của learning pass.

### Phase 1: công cụ đếm (PR #267)

- `RemoteCallGuard` bọc các client gọi sang service khác của learning. Lời gọi trong lúc có transaction được đếm ở `learning.remote_call.in_transaction{target,operation}` và ghi log một lần cho mỗi cặp. Mặc định chỉ đếm; `learning.remote-call-guard=FAIL` làm lời gọi ném lỗi để test bắt được.
- Toàn bộ 2237 test của learning pass ở chế độ mặc định.

### Phase 3 và 10: phần web (frontend #142)

- Gỡ màn hình "Đánh giá AI chấm Writing" (trang, route, client API, menu).
- Gỡ route và menu "Việc cần làm" của content author, ô "Việc của R&D đang mở" và danh sách việc ở trang Tổng quan, khối "Câu hỏi lệch độ khó" và các lời gọi `work-items`, `question-stats`, `question-labels`.
- "Việc cần làm" của giám khảo và trang "Rubric chấm Writing" giữ nguyên.
- Test: typecheck và lint sạch, 955 test của khu admin pass.

## Phát hiện từ phase 1

- Chạy toàn bộ test learning ở chế độ `FAIL`, test có context Spring chỉ bắt được một vi phạm: `AccessClient#premium`, gọi qua `ListCoursesUseCase` và `HeartsService.maxFor` khi đang giữ khóa của học viên. `HeartsService` dùng ở mọi luồng nộp bài.
- Phần lớn test tích hợp tự dựng use case bằng client giả nên lớp bọc không thấy. Quét tĩnh thấy 37 lớp transactional giữ client từ xa, trực tiếp hoặc qua `LessonAccess`, `PaywallGate`, `PracticeAccess`, `RefreshLearningTopicsUseCase`.
- Các cổng chung đó trộn lời gọi từ xa, đọc DB và ghi trong cùng một hàm, nên phải tách chúng trước, từng use case một, rồi mới đến các use case dùng chúng. Ước tính lớn hơn bản plan.

## Còn lại

| Việc | Ghi chú |
| --- | --- |
| Phase 1: sửa use case | Bắt đầu từ `HeartsService` (đọc gói Premium trước transaction), rồi `RefreshLearningTopicsUseCase`, `LessonAccess`, `PaywallGate`, `PracticeAccess`; sau đó nhóm A, B, C theo [phase-01](./phase-01-learning-http-ngoai-transaction.md). |
| Phase 3 backend | Learning bỏ `EssayPromptActivationProvider` và nhánh "đã ghim" của `EssayGrader`; Assessment gỡ 8 endpoint, hai service, cấu hình `assessment.ai-eval.*`. Khoảng 25 chỗ test chấm Writing đang dùng "ghim" để chọn mẫu prompt (`EssayGraderSecondTemplateTest`, `EssayGraderTaskChecksTest`...) phải chuyển sang `WritingSettings.defaultTemplate`. |
| Phase 10 backend | Learning: bỏ hàng việc `CONTENT_AUTHOR`, `question-stats`, `tree-quality`, thôi ghi `content_gap_signals`; Content: bỏ `work-item-subjects` và `question-labels`. Có test bảo đảm dòng cũ của hàng `CONTENT_AUTHOR` không bị nạp. |
| Phase 11 | Learning thử lại 4 lần và có hạn mức ngày cho essay bài thi (20, Premium 40, đếm riêng); Assessment gỡ bộ chấm dự phòng. |
| Phase 4, 5, 7, 8, 9 | Chưa bắt đầu. |
| Phase 6, phần còn lại | Một helper cho park vào DLQ, gộp 8 bản `UserDeletedListener`, hai consumer có retry riêng. |

Thứ tự đề xuất: phase 10 backend, phase 3 backend, phase 11, 5, 4, rồi 7 và 9; phase 1 làm xen kẽ theo từng use case; phase 8 làm cuối.

## Lưu ý khi merge và triển khai

- Merge [frontend #142](https://github.com/IeltsPath-Platform/frontend/pull/142) trước các PR backend của phase 3 và 10, để web không còn gọi endpoint sắp gỡ.
- Phase 2: migration `V26` mới cho user-service; build lại `common-security`, Gateway và user-service.
- Phase 6: access và notification giờ có publisher confirm trong `application.yml`; service không có cấu hình này sẽ không khởi động.
- Phase 1: sau khi deploy, theo dõi counter `learning.remote_call.in_transaction` để biết lời gọi nào xảy ra thật trên môi trường chạy.

## Việc liên quan ngoài plan

- Báo cáo kết quả AI cho Speaking thi đầu vào: backend [#266](https://github.com/IeltsPath-Platform/backend/pull/266) đã merge; web [frontend #141](https://github.com/IeltsPath-Platform/frontend/pull/141) đang chờ merge. Mobile cần thêm nút báo cáo ở phía mobile.
- Essay do bộ chấm dự phòng của Assessment chấm chưa báo cáo được; hết khi làm phase 11.
- Backend [#265](https://github.com/IeltsPath-Platform/backend/pull/265) (push mở thẳng kết quả được báo cáo, đổi "giáo viên", quét điểm thưởng mỗi 5 giây) đã merge.

## Câu hỏi còn mở

- Không có câu hỏi nào chặn việc bắt đầu một phase. Hai việc chốt khi làm phase 7: thứ tự event theo aggregate, và con số retry/backoff/thời gian giữ dòng đã phát chung.
