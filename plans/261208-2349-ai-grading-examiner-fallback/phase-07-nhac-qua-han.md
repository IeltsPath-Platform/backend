---
phase: 7
title: "Báo giáo viên: bài mới và quá hạn"
status: complete
priority: P2
dependencies: [1]
---

# Phase 7: Báo giáo viên: bài mới và quá hạn

## Overview

**Lịch sử:** luật "không tự hủy" dưới đây được [phase 9](./phase-09-phi-diem-va-het-han-hang-chung.md) thay thế từ
2026-12-10 cho hàng chung nguồn LESSON/PRACTICE: tự đóng sau 96 giờ. TEST/MOCK vẫn không tự đóng theo luật mới.

Mọi giáo viên đang hoạt động được email khi hàng chung có bài mới (gộp, tối đa một lần mỗi giờ) và được nhắc khi còn bài quá
48 giờ. Không tự hủy bài.

`A/` = `services/assessment-service/src/main/java/com/ieltspath/assessment/`,
`N/` = `services/notification-service/src/main/java/com/ieltspath/notification/`.

## Requirements

- Có bài mới từ lần báo trước: tối đa một email mỗi giờ, nêu số bài đang chờ, số mới, số quá hạn.
- Không có bài mới, chỉ còn bài quá hạn: nhắc tối đa một lần mỗi ngày (ngày Việt Nam).
- Hàng trống: không gửi. Không đụng thông báo của yêu cầu chỉ định giáo viên.

## Bối cảnh trong code

- Mẫu làm theo: `N/application/AiReportDigestUseCase` (theo giờ; khóa kỳ `"hour:..."` hoặc `"day:..."`; `digestId = nameUUID`
  theo giáo viên và kỳ; `ExaminerRoster.activeExaminerIds()`), `LearningMailScheduler`, `LearningMailListener` (ack/retry),
  `LearningMailTopology`, `LearningMailMessagingConfig` (bật theo `LearningMailGate.EXPRESSION`),
  `LearningMailUseCase.examiner(...)`.
- Nhật ký gửi khóa theo `(eventId, template)`; có **trần 3 mail không phải bảo mật mỗi người mỗi ngày**
  (`MailDeliveryRepositoryAdapter`), mail bị giữ lại (`HELD`) không phải lỗi.
- `A/infrastructure/messaging/AssessmentOutboxConfig.ROUTING_KEYS` là `Map.of` đang có 9 mục (tối đa 10).

## Architecture

- Assessment, job mỗi giờ, một transaction:
  1. `UPDATE grading_jobs SET pool_notified_at = now() WHERE <việc hàng chung còn mở> AND pool_notified_at IS NULL
     RETURNING id` (cột mới).
  2. Đếm số đang chờ và số quá hạn (`created_at < now - 48h`).
  3. Mới > 0: event kỳ `hour:<giờ cắt tròn>`; không thì quá hạn > 0: kỳ `day:<ngày VN>`; không thì thôi. Ghi outbox.
- Event `GradingPoolWaitingV1{eventId, eventType="assessment.grading-pool-waiting.v1", occurredAt, periodKey, waitingCount,
  newCount, overdueCount}` trong `shared/common-events/.../assessment/`, routing key trong `AssessmentMessaging`, thêm vào
  `ROUTING_KEYS`.
- `GradingPoolWaitingTopology` giống `GradingOverdueTopology` (queue, retry 30 giây tối đa 5 lần, DLQ), khai báo **không điều
  kiện** ở cả Assessment (`AssessmentMessagingConfiguration`) lẫn Notification.
- Notification: listener luôn đăng ký, dùng `ObjectProvider<LearningMailUseCase>` (tắt mail thì ack và bỏ);
  `digestId = nameUUID("grading-pool:" + examinerId + ":" + periodKey)`; lỗi lấy danh sách hoặc gửi thì retry (khử trùng nên
  an toàn); không có giáo viên thì log và ack. Thêm đường replay DLQ trong `DeadLetterReplayConfig`. **Không cần bảng hay
  migration ở Notification.**
- Mẫu mail `MailTemplate.EXAMINER_POOL_WAITING("examiner-pool-waiting", displayName, waitingCount, newCount, overdueCount,
  actionLink, unsubscribeLink)`; file `resources/mail-templates/examiner-pool-waiting/{subject.txt,body.txt,body.html}`
  (tiếng Việt có dấu); `actionLink` tới `/examiner/grading/writing`; bật/tắt:
  `templates.examiner-pool-waiting.enabled: ${NOTIFICATION_MAIL_EXAMINER_POOL_WAITING_ENABLED:true}` trong
  `config-repo/notification-service.yaml`.

## Frontend

Không có.

## Related Code Files

- Create: event, topology (`shared/common-events`), job + migration cột `pool_notified_at` (Assessment), listener + use case +
  mẫu mail (Notification), `docs/contracts/grading-pool-waiting-v1.md`
- Modify: `AssessmentOutboxConfig`, `AssessmentMessagingConfiguration`, `DeadLetterReplayConfig`, `MailTemplate`,
  `config-repo/notification-service.yaml`, `docs/system-architecture.md` (scheduler)

## Implementation Steps

1. Chạy test hiện có của `common-events`, outbox Assessment, mail Notification.
2. Viết test: có bài mới thì một event; chạy lại trong giờ không thêm; chỉ còn quá hạn thì một lần mỗi ngày; hàng trống thì
   thôi; hai instance chạy cùng lúc không phát đôi; consumer nhận lặp chỉ một mail mỗi giáo viên; không có giáo viên không
   lỗi; tắt mail thì ack; `MailTemplatePreviewTest` có mẫu mới.
3. Event, job, listener, mẫu, contract.

## Success Criteria

- [ ] Chạy tay (mail bật ở local): tạo bài mới có một email; lùi dữ liệu 49 giờ có email nhắc.

## Risk Assessment

- Notification chưa từng chạy thì mất event nếu chỉ nó khai báo queue: khai báo ở cả hai bên.
- Giáo viên đã nhận nhiều mail trong ngày thì email này bị giữ vì trần 3 mail: chấp nhận, không nâng trần trong plan này.
