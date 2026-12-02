# Phase 06: Examiner alerts and response deadline

Status: done (02/12/2026, built on `feat/ai-result-report`). Depends on phase 2 (learning reports, `AiResultReportResolved.v1`) and phase 4 (notification
consumer).

## Context

- Contract: `docs/contracts/ai-result-report-v1.md`.
- Examiner digest mail that already exists: `LearningMailUseCase.examinerNewJob` / `flushExaminerDigests`
  (notification-service), one mail per examiner per hour, respects the learning-mail switch and the daily cap.
- Examiner list: `GET /internal/users/examiners` (user-service `ExaminerController`). Examiner email addresses: the contact
  store notification already keeps from `UserEmailVerificationState` events.
- Reports are not assigned to one examiner: every examiner sees the `EXAMINER` work queue.

## Requirements

1. **New-report alert.** When reports are waiting, every examiner gets them in an hourly digest mail: "Có N báo cáo kết quả
   AI mới cần xem", oldest first, each line = kind (Writing / Speaking / Bài thi) + reason + age, link to the work queue.
   No mail in an hour with no new report. The web menu item "Việc cần làm" shows a count badge of open reports.
2. **Response deadline.** A report should be answered within `learning.ai-result-report.response-hours` (default 72) of
   being sent. `dueAt = createdAt + response-hours` is returned in the report view (learner and staff) and the work item.
   - Work queue: open reports sorted by `dueAt`; a red "Quá hạn" tag once `dueAt` has passed; a "Còn X giờ" tag in the
     last 24 hours.
   - The examiner digest gets a second block "N báo cáo đã quá hạn" while any report is overdue (at most one mail per hour,
     same digest).
   - Learner status "Chờ xử lý" adds "Giám khảo sẽ phản hồi trước <dueAt>".
   - Overdue changes nothing else: no auto-accept, no refund.

## Built differently from the design below

- No user-service endpoint listed every examiner (`/internal/users/examiners` needs ids; `/api/users/examiners` lists only
  those accepting submissions and needs a signed-in caller). Added `GET /internal/users/examiner-ids`; Notification calls it
  with its own short-lived internal token, as Assessment's scheduled workers do.
- Overdue reminders: an hourly reminder would use up each examiner's daily mail cap and hold back new-report digests, so
  an overdue-only digest goes out at most once a day; a digest with new reports still carries the overdue count.
- `dueAt` is stored (`ai_result_reports.due_at`, V71) instead of computed, so a later change of `response-hours` does
  not move a deadline the learner was shown. The work item detail carries it too.
- The badge counts open report items through the existing list (`size=1`, `totalElements`), refreshed every 5 minutes
  and after each decision.
- Found while building: the web work-item schema did not accept the `AI_RESULT_REPORT` subject Learning sends, so the
  examiner queue failed to load against the real backend (the tests used `subject: null`). Fixed with a test in the real
  shape.

## Design

- Learning writes a second event `AiResultReportCreated.v1` (`eventId, reportId, userId, subjectType, reason, createdAt,
  dueAt`) to its outbox in the report-creation transaction; record + constants in `common-events`.
- Notification keeps `ai_report_alerts(report_id PK, subject_type, reason, created_at, due_at, digested_at, resolved_at)`:
  insert on Created (idempotent on `report_id`), set `resolved_at` on Resolved.
- `AiReportDigestJob` (hourly, advisory lock so one instance runs it): reads reports with `digested_at IS NULL` or overdue
  and unresolved; if none, stops. Fetches the examiner list once from user-service through `ResilientCall` (READ), outside
  any transaction; sends one mail per examiner through the existing learning-mail path; marks the new ones `digested_at`.
  User-service unreachable → skip this run, retry next hour.
- New HTTP edge notification → user-service: add `USER_SERVICE_URL` to `config-repo/notification-service.yaml`, a row in
  the "Đồng bộ (HTTP)" table of `docs/system-architecture.md`, and a row in "Scheduler và nhiều instance".
  `ServiceDependencyGraphTest` must stay green (user-service does not call notification).
- Badge: count of open `AI_RESULT_REPORT` work items from the existing work-items list (`total` or a `count` query param);
  no new endpoint if the list already returns a total.

## Files

- learning-service: `dueAt` on report view + work item detail, `AiResultReportCreated.v1` outbox write, config property.
- shared/common-events: `AiResultReportCreatedV1` + constants.
- notification-service: migration `ai_report_alerts`, listeners for Created/Resolved, `AiReportDigestJob`, user-service
  client, mail template `ai-report-digest`.
- infra/config-server/config-repo: `learning-service.yaml` (`response-hours`), `notification-service.yaml`
  (`USER_SERVICE_URL`, digest cron).
- frontend: badge on "Việc cần làm", deadline tags in the work queue, deadline line in the learner status.
- docs: contract sections for the new event and `dueAt`, system-architecture tables.

## Tests

- learning: `dueAt` computed from config; Created event written with the report.
- notification: Created/Resolved idempotent; digest sends nothing when there is nothing new or overdue; one mail per
  examiner; overdue block appears after `dueAt`; user-service down → no mail, rows not marked.
- `ServiceDependencyGraphTest`, web tests for badge and tags.

## Risks

- Examiner list grows: one call per hour, paginated if the endpoint is paginated.
- Mail volume: capped by the existing daily cap and the learning-mail switch; examiners who switch mail off still see the
  badge.
