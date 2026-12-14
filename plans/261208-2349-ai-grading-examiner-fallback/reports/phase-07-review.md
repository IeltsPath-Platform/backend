# Email bài mới và bài chờ quá hạn

Ngày 2026-12-09. Implementation, test tập trung và hồi quy toàn backend đã xong.

Commit backend `82dfaadc` (`feat(grading): notify examiners about waiting pool jobs`). Frontend không đổi trong phần này.
Plans và báo cáo chỉ lưu tại workspace, không commit.

## Thay đổi

- Assessment: `AnnounceGradingPoolUseCase`, `GradingPoolNoticeStore` / JDBC adapter, `GradingPoolNoticeScheduler`, migration
  mới `V48__grading_pool_notices.sql`. Cột `pool_notified_at` chỉ đánh dấu các việc HUMAN hệ thống còn mở, không đụng luồng
  chỉ định giáo viên trả credit. Một transaction khóa advisory, lấy snapshot, đánh dấu và ghi outbox. Bài mới gộp theo giờ;
  không có bài mới mà còn quá 48h thì nhắc theo ngày Việt Nam. Không tự hủy.
- common-events: `GradingPoolWaitingV1`, routing key, `GradingPoolWaitingTopology`; Assessment và Notification luôn khai báo
  cùng queue/retry/DLQ. Assessment outbox đã có route thứ mười, vẫn trong giới hạn `Map.of`.
- Notification: `GradingPoolWaitingListener`, `GradingPoolWaitingUseCase`, config messaging, DLQ replay và mẫu
  `examiner-pool-waiting` tiếng Việt. Id cố định theo giáo viên/kỳ qua `LearningMailUseCase`; trần ba mail/ngày, contact,
  opt-out giữ nguyên. Mail tắt vẫn consume/ack; lỗi roster/gửi đi retry, lỗi contract vào DLQ; không có giáo viên thì ack.
- Contract mới `docs/contracts/grading-pool-waiting-v1.md`; thêm dòng scheduler vào `docs/system-architecture.md` và toggle
  template trong `infra/config-server/config-repo/notification-service.yaml`. Không cần migration Notification.
- Frontend: không có thay đổi theo mục Frontend của phase này.
- Hồi quy toàn frontend cuối: **3.231 pass, 0 fail/skip**, lint/typecheck/build pass; lệnh và lịch sử các lượt lỗi
  trước nằm trong `acceptance-final.md`.

## Kiểm chứng thật

- Baseline:
  `mvn -B -ntp -pl services/assessment-service,services/notification-service -am -Dtest=*Outbox*Test,GradingOverdueBrokerIntegrationTest,AiReportDigest*Test,LearningMail*Test,MailTemplatePreviewTest,*Topology*Test -Dsurefire.failIfNoSpecifiedTests=false test`
  — **78 pass, 0 fail/error/skip**, BUILD SUCCESS (`pool-baseline.log`).
- Test mới được viết trước implementation. Lượt đỏ đầu `-Dtest=GradingPool*Test` dừng ở compile vì chưa có event record mới
  (`pool-red.log`); đây là red về capability chưa tồn tại, **không phải assertion hành vi đã chạy**.
- Focused đầu:
  `mvn -B -ntp -pl services/assessment-service,services/notification-service -am -Dtest=GradingPool*Test,AssessmentOutbox*Test,MailTemplatePreviewTest -Dsurefire.failIfNoSpecifiedTests=false test`
  — **16 pass, 0 fail, 1 error, 0 skip**, exit 1 (`pool-focused.log`). Error do fixture paid job thiếu `requested_at`, vi phạm
  constraint cặp thời điểm/giáo viên; đã sửa fixture. Notification chưa chạy ở lượt này do reactor dừng tại Assessment.
- Lượt `pool-verified.log`: **25 pass, 1 fail, 1 error, 0 skip**, exit 1. Hai lỗi fixture Notification: lifecycle bean
  gọi mock trước assertion không-tương-tác, và `when(...)` khi restub kích hoạt exception cũ. Đã tách lịch sử lifecycle
  khỏi hành vi listener và dùng `doReturn` để đổi stub; giữ nguyên assertion nghiệp vụ.
- Chạy lại đúng lệnh focused trên: **27 pass, 0 fail/error/skip**, BUILD SUCCESS, exit 0 (`pool-confirmed.log`).
  Testcontainers PostgreSQL/RabbitMQ thực sự chạy.
- Toàn backend: `mvn -B -ntp -fae test` — **7.278 pass, 0 fail/error, 6 skip**, BUILD SUCCESS, exit 0
  (`final-backend-all.log`, 65 phút, kết thúc 14:22:37 +07 ngày 09/12/2026). Assessment **707 pass**, Notification
  **239 pass**, common-events **52 pass**. Skip: 3 Supabase live, 2 Azure live, 1 tiện ích ghi lại file Excel mẫu;
  không test Docker nào bị skip và không tính skip thành pass.
- Lượt `pool-focused-final.log` bị chủ động ngắt để giảm tranh RAM (máy còn khoảng 500 MB khả dụng khi Maven và Vitest
  chạy cùng lúc). Chưa có kết quả đầy đủ, không tính pass. Các lượt tiếp theo chạy tuần tự, không nới assertion/timeout.

## Đối chiếu yêu cầu và rà code

| Yêu cầu | Bằng chứng |
|---|---|
| Một kỳ giờ; bài mới đến sau không bị đánh dấu mất | `GradingPoolNoticeIntegrationTest.newJobsProduceOneHourlyDigestAndLaterArrivalsWaitForNextHour` |
| Chỉ quá hạn nhắc theo ngày VN | `overdueOnlyRemindersUseVietnamCalendarDays` (qua mốc 17:00 UTC) |
| Hàng rỗng, việc đã đóng/trả phí/QA không gửi; việc mới báo chưa quá hạn không gửi tiếp | `emptyFinishedAssignedPaidAndQaJobsDoNotTriggerMail`, `notifiedRecentJobsDoNotTriggerAnotherMail` |
| Nhiều instance/rollback an toàn | `concurrentInstancesProduceOneDigestEvenWithOverdueJobs`, `rollingBackDigestAlsoRestoresUnnotifiedJobs` với PostgreSQL thật |
| Queue tồn tại trước Notification | `AssessmentOutboxIntegrationTest.poolDigestWaitsInADurableQueueBeforeNotificationStarts` |
| JSON cố định và thêm trường tương thích | `GradingPoolWaitingV1JsonTest` |
| Lặp event và lỗi sau khi gửi một giáo viên | `GradingPoolWaitingBrokerIntegrationTest.duplicateDigestSendsOneMailToEachExaminer`, `partialSendFailureRetriesOnlyTheUnsentExaminer` |
| Roster rỗng/lỗi, retry có confirm, DLQ/replay, contract sai | Các ca còn lại của `GradingPoolWaitingBrokerIntegrationTest`; PostgreSQL/RabbitMQ thật, SMTP giả lập |
| Tắt mail vẫn listener; tắt template; cap ba mail | `GradingPoolWaitingListenerTest`, `fourthNonSecurityMailIsHeldWithoutRetry` |
| Template có đủ biến, HTML/text và link | `MailTemplatePreviewTest`, assertion nội dung trong broker test |

Đã đối chiếu spec trước khi rà transaction, cạnh tranh, khử trùng và điều kiện mail. Không có HTTP/SMTP dưới khóa/transaction.
Không thay pattern outbox/retry/cap dùng chung; không thêm dependency hay migration cũ. Log lỗi chỉ ghi loại exception.
`graphify update .` đã hoàn tất, exit 0 (`pool-graphify-update.log`); parser SQL tùy chọn chưa cài nên SQL không có node.
Không cài thêm dependency, gọi LLM để label hay commit dữ liệu graph.

## Điều chỉnh chi tiết so với plan

- Thêm khóa advisory transaction và kiểm kỳ trước UPDATE. Chỉ UPDATE từng hàng không đủ: instance sau có thể phát một
  reminder ngày ngay sau digest giờ, hoặc đánh dấu bài đến muộn rồi bỏ event trùng giờ. Outbox được giữ tối thiểu hai ngày
  theo invariant `common-outbox`, nên dùng id/kỳ trong outbox làm lịch sử chống trùng; không thêm bảng trạng thái.
- Snapshot khóa các việc còn mở giúp các số đếm thống nhất khi giáo viên đang chấm xong. Giữ đúng định nghĩa pool hiện có.
- Tắt scheduler theo giờ trong resource test của Assessment; integration test gọi use case với thời gian cố định để không
  phụ thuộc thời điểm chạy CI. Scheduler production vẫn bật mặc định.
- Đường config thật là `infra/config-server/config-repo/`, khác ký hiệu rút gọn trong plan.

## Tự thử và triển khai

1. Bật mail local vào Mailpit, đảm bảo User có hai EXAMINER active và Notification có contact. Mở Mailpit UI.
2. Tạo bài hệ thống còn chờ rồi chờ đầu giờ. Kiểm mỗi giáo viên nhận một mail với số đang chờ/mới/quá hạn; link mở
   `/examiner/grading/writing`. Thêm bài ngay sau đó: chờ kỳ giờ kế mới báo.
3. Chỉ trên DB local, dùng bài đã thông báo và lùi `created_at` hơn 48 giờ. Chờ kỳ sau: nhận reminder; kỳ còn lại trong cùng
   ngày VN không gửi thêm nếu không có bài mới. Chấm hết: không còn mail hàng rỗng. Bài không tự hủy.
4. Kiểm tắt template/mail và trần ba mail/ngày; không kỳ vọng mail nếu giáo viên đã hết trần hoặc opt-out.
5. Kiểm DLQ/replay bằng lỗi dịch vụ local; sau khi phục hồi, retry không gửi lại cho giáo viên đã nhận cùng kỳ.

Chưa chạy E2E Mailpit/toàn hệ thống hay SMTP thật. Thứ tự cho riêng phần này: Assessment (V48 + topology/event),
Notification (common-events/listener/template/config). Thứ tự cả tám phần xem `acceptance-final.md`: Learning → web hỗ trợ
IN_POOL → Assessment → Notification; Gateway/config đi với Learning, phối hợp web chấm KP trong cửa sổ Assessment.
