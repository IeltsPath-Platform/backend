---
phase: 5
title: "Thi thử"
status: complete
priority: P2
dependencies: [1, 3, 4]
---

# Phase 5: Thi thử

## Overview

Phần thi thử không chấm được vì lỗi kỹ thuật tự được gửi giáo viên; đã gửi thì không hoàn point.

`A/` = `services/assessment-service/src/main/java/com/ieltspath/assessment/`, `FE/` = `../frontend/src/features/`.

## Requirements

- Gửi giáo viên: mọi essay đã nộp mà không có band; Speaking `FAILED` trừ `RECORDING_UNAVAILABLE` và `NO_SPEECH`.
- `NO_SPEECH` (mã do phase 4 thêm vào bộ chấm ghi âm dùng chung): band Speaking 0 như bỏ trống; không gửi, không hoàn.
- Hoàn phí và trả lại lượt 24 giờ **chỉ khi** còn phần không chấm được **và không gửi giáo viên được**.
- Bài hệ thống gửi không tạo intent credit, không trừ hay hoàn credit.
- Chấm xong: version mới có band giáo viên, band tổng khi đủ bốn kỹ năng; không trừ lại phí, không phát sang Learning (như
  hiện nay).
- Học viên không trả credit chấm lại kỹ năng đang chờ hàng chung.
- Đường trả credit hiện có giữ nguyên.

## Bối cảnh trong code

- `A/.../MockExamAiGrading`: `completeIfGraded` (154-171), `finish` (173-246); `partial = !complete`.
- `A/infrastructure/persistence/repository/AssessmentAttemptJpaRepository` (19-33): hai truy vấn lượt 24 giờ **bỏ** attempt có
  kết quả `partial = true`.
- Learning hoàn phí khi event `MOCK` có `partial` (`ApplyAssessmentResultUseCase` dòng 146).
- `MockExaminerUseCase`: `request` (dòng 113) lặng lẽ trả overview nếu đã có review; `cancel` (128-144) và
  `MockExaminerResultService.onJobsClosed` (76-83) gọi `intents.refundPending` theo `creditKey`; `option` (187-209).
- `MockExaminerResultService.apply` (85-123) chờ đủ review của kỹ năng rồi ghi version + 1; `writingBand` ghép band AI và band
  giáo viên theo essay.
- Migration V42 `mock_examiner_reviews` (`credit_key NOT NULL`), V43 `mock_examiner_credit_intents`, `..._credit_work` (chỉ cho
  đường credit).
- `JdbcMockExaminerStore.link` (44-51); dòng 57-67 đọc `requested_examiner_id` (null với bài hệ thống gửi).

## Architecture

- Migration mới:
  - `ALTER TABLE assessment_results ADD COLUMN refundable boolean NOT NULL DEFAULT false;` rồi
    `UPDATE assessment_results SET refundable = partial;`
  - `mock_examiner_reviews.credit_key` bỏ `NOT NULL`.
- Hai nghĩa tách nhau: `partial` = kết quả còn thiếu điểm (màn hình); `refundable` = phải hoàn phí và trả lượt.
  - Hai truy vấn lượt 24 giờ đổi sang `r.refundable = true`.
  - Event `MOCK`: trường `partial` của event lấy từ `refundable` (nghĩa phía Learning giữ nguyên, Learning không phải sửa).
  - `MockExaminerResultService.apply` chép `refundable` của version trước.
  - Đường tạo kết quả khác (đầu vào, bài thi trong khóa) đặt `refundable = false`.
- `finish`: cùng transaction, gọi `SystemExaminerReviews` với nguồn `MOCK`,
  `requestId = nameUUID("mock-fallback:" + attemptId + ":" + itemId)` (Speaking dùng `"speaking"`),
  `sourceSubmissionId = learner_submissions.id`; `link` nhận `creditKey = null` (`Types.OTHER`).
  `refundable = partial && có kỹ năng thiếu điểm mà không gửi được`.
- `cancel`, `onJobsClosed`: bỏ qua dòng `creditKey` null khi hoàn credit.
- `request` khi kỹ năng đang có bài hệ thống gửi mở: 409 "Phần này đang chờ giáo viên chấm, bạn không cần gửi thêm."
- `option`: thêm `systemSent`, `credits = 0`, `cancellable = false`.
- Báo cáo thi thử (`GetMockResultUseCase`): essay/Speaking giáo viên đã chấm thì lấy band và nhận xét của giáo viên; response
  thêm `refundable`, `pendingExaminerSkills`.

## Frontend

- `FE/mock-exam/MockExamResultPage.tsx` (144-146):
  - `refundable`: giữ câu hoàn phí hiện có.
  - có `pendingExaminerSkills`: "Phần {kỹ năng} đang chờ giáo viên chấm nên chưa có band tổng. Điểm đã trả không được hoàn;
    band sẽ cập nhật khi chấm xong."
  - Dùng trạng thái "đang chờ" của `ReportSkillPanels` (phase 4).
- `MockExaminerPanel.tsx` + `mockExamApi.ts`: `systemSent` thì ghi "Hệ thống đã gửi phần này cho giáo viên, bạn không mất lượt
  chấm.", không nút gửi, không nút hủy, không khối "giáo viên trễ".
- `MockExamLibraryPage.tsx` (dòng 101): "Nếu hệ thống không chấm tự động được, bài được chuyển cho giáo viên chấm và phí không
  hoàn. Phí chỉ hoàn khi bài không thể chấm được (ví dụ mất bản ghi âm)."
- `MockExamResultPage.test.tsx` (dòng 112): sửa theo câu mới.

## Related Code Files

- Modify: `MockExamAiGrading`, `MockExaminerUseCase`, `MockExaminerResultService`, `JdbcMockExaminerStore`,
  `AssessmentAttemptJpaRepository`, `AssessmentResult` + entity, `AssessmentCompletedEventFactory`, `GetMockResultUseCase`
  và DTO
- Create: migration
- Modify: `docs/contracts/mock-exam-v1.md`, `AGENTS.md` §3.8 (đoạn thi thử)

## Implementation Steps

1. Chạy test hiện có của thi thử để lấy mốc xanh.
2. Viết test:
   - Writing lỗi một essay: v1 `partial`, `refundable=false`, một bài hàng chung, không có dòng intent credit; event không
     `partial`; lượt 24 giờ bị tính.
   - Speaking lỗi: một bài có bản ghi.
   - Mất ghi âm: `refundable=true`, event `partial`, lượt được trả, không tạo bài.
   - Writing gửi được + Speaking mất ghi âm: `refundable=true`, Writing vẫn được gửi.
   - `NO_SPEECH`: band Speaking 0, không gửi, không hoàn.
   - Chấm xong: v2 đúng band, `refundable` giữ; Learning không nhận event mới.
   - Nhờ chấm lại kỹ năng đang chờ: 409, không trừ credit. Job đóng việc không gọi hoàn credit cho dòng null.
   - Dữ liệu cũ: attempt `partial` trước migration vẫn không tính lượt.
3. Migration, tạo bài, ráp kết quả, response, web.

## Success Criteria

- [x] Tắt AI, thi thử đủ bốn phần: point không hoàn, có bài hàng chung, chấm xong thấy band và nhận xét.
- [x] Đường trả credit cũ xanh.

## Risk Assessment

- Quên một nơi còn đọc `partial` để hoàn phí hay đếm lượt: grep `partial` trong Assessment, xét từng chỗ.
- Học viên đã trả point mà chưa ai chấm: không tự hoàn; dựa vào email gộp và nhắc quá hạn (phase 7).
