---
phase: 4
title: "Thi đầu vào"
status: complete
priority: P2
dependencies: [1, 2, 3]
---

# Phase 4: Thi đầu vào

## Overview

Writing hoặc Speaking chấm lỗi: học viên thấy ngay phần đã chấm; giáo viên chấm xong thì band và khóa gợi ý cập nhật.

`A/` = `services/assessment-service/src/main/java/com/ieltspath/assessment/`,
`L/` = `services/learning-service/src/main/java/com/ieltspath/learning/`, `FE/` = `../frontend/src/features/`.

## Requirements

- Chỉ gửi giáo viên khi lỗi kỹ thuật:

| Phần | Gửi | Không gửi |
| --- | --- | --- |
| Writing | Mọi essay **đã nộp** mà không có band (mọi lý do, kể cả hết hạn mức) | Essay không nộp hoặc bỏ trống |
| Speaking | `NOT_CONFIGURED`, `SPEECH_FAILED`, `RUBRIC_UNAVAILABLE`, `TRANSCRIPT_TOO_LONG`, `LLM_FAILED`, `GRADING_FAILED`, `INVALID_RESULT`, `TIMEOUT` | `RECORDING_UNAVAILABLE` (không có gì để nghe), `NO_SPEECH` (mã mới), không ghi âm |

- Writing một task AI chấm được, một task lỗi: chỉ gửi task lỗi; band Writing ghép cả hai theo trọng số task.
- Band kỹ năng chỉ công bố khi mọi bài giáo viên của kỹ năng đó đã chấm; mỗi kỹ năng xong thì ra một version.
- Version mới vẫn áp trần theo kho đề (`BAND_0_3`, `BAND_3_5`, `BAND_5_9`), giữ `completedAt` của version 1, phát sang
  Learning.
- Học viên được báo trước khi ghi âm là giáo viên có thể nghe.

## Bối cảnh trong code

- `A/application/usecase/PlacementGradingService`: `onSubmit` (115-142); `completeIfGraded` (152-173, trả false nếu đã có kết
  quả); `finish` (179-252) tính band, ghi version cứng 1, nguồn điểm chỉ `AI`/`AUTO`; trần kho đề qua `bandsBySkill` và
  `ceiling.apply`.
- `TIMEOUT` do `A/.../JdbcPlacementSpeakingGradeStore.failExpired` (113-123) đặt.
- `L/.../PlacementSpeakingGradingJob` **không** phát hiện ghi âm im lặng; bài luyện có (`SpeakingGradingJob` ~281:
  `analyses.stream().allMatch(SpeechAnalysis::isEmpty)`).
- `PlacementReportAssembler` (62-64, 120-124) và `GetPlacementResultUseCase.speakingFeedback` chỉ đọc nhận xét AI.

## Architecture

- Learning: `PlacementSpeakingGradingJob` trả `FAILED` mã `NO_SPEECH` khi mọi bản ghi đều trống (không gọi LLM). Kiểm
  Assessment nhận mã mới (cột, check, parser) và kiểm `docs/contracts/` của event chấm Speaking đầu vào. Job này cũng chấm
  Speaking **thi thử**; thi thử xử lý `NO_SPEECH` ở phase 5, nên phase 4 và 5 triển khai cùng đợt.
- `finish` tách phần ghép kết quả thành một hàm dùng cho cả version 1 và version sau: band = AI ∪ giáo viên, nguồn
  `HUMAN` cho điểm giáo viên, version = trước + 1, `completedAt` = trước. Không viết công thức band thứ hai.
- Cùng transaction với version 1: gọi `SystemExaminerReviews` (phase 3) cho từng essay lỗi và cho Speaking lỗi gửi được
  (một bài chứa các bản ghi), liên kết qua `test_examiner_reviews`.
- `TestExaminerResultService`: attempt `PLACEMENT` thì ráp theo hàm trên; khóa kết quả theo attempt.
- `requireOwnedRecordings` đã chấp nhận bản ghi bài thi cho nguồn `TEST` (phase 1); kiểm bằng test với bản ghi đầu vào.
- Báo cáo: `PlacementReportAssembler` lấy band và nhận xét của bài giáo viên (nhận xét chung → `summary`, tiêu chí →
  `criteria`) cho đúng essay và Speaking; không có thì như cũ.
- `PlacementResultResponse` thêm `pendingExaminerSkills: ["WRITING","SPEAKING"]`.

## Frontend

- `FE/learning-path/placement/PlacementResultView.tsx` (dòng 177): có `pendingExaminerSkills` thì ghi "Phần {kỹ năng} đang
  chờ giáo viên chấm. Band và khóa gợi ý sẽ cập nhật khi chấm xong." thay cho câu "chưa thể chấm tự động"; câu cũ chỉ còn cho
  trường hợp `partial` mà không có gì đang chờ.
- `ReportSkillPanels.tsx`: `EssayBody` (132-142) và `NotGradedReport`, `SpeakingReport` có thêm trạng thái "đang chờ giáo viên
  chấm" (prop mới, thi thử dùng chung ở phase 5). Essay giáo viên đã chấm đi qua bảng nhận xét có sẵn của `EssayBody`.
- `SpeakingSectionRunner.tsx` (dùng chung thi đầu vào và thi thử): trước khi ghi câu đầu hiện một câu "Nếu hệ thống không chấm
  tự động được, giáo viên IELTSPath sẽ nghe bản ghi của bạn để chấm."
- Khóa gợi ý đọc từ Learning nên tự đổi sau khi tải lại; không thêm polling.

## Related Code Files

- Modify (Assessment): `PlacementGradingService`, `TestExaminerResultService`, `PlacementReportAssembler`,
  `GetPlacementResultUseCase`, `PlacementResultResponse`
- Modify (Learning): `PlacementSpeakingGradingJob`
- Modify: web ở trên; `docs/contracts/placement-retake-v1.md` hoặc contract kết quả đầu vào đang mô tả các trường này

## Implementation Steps

1. Chạy test hiện có của placement grading (cả hai service) để lấy mốc xanh.
2. Viết test:
   - Writing lỗi: v1 không có band Writing, có bài hàng chung. Chấm xong: v2 có Writing, band tổng đổi, trần đúng,
     `completedAt` bằng v1.
   - Một task AI chấm, một task giáo viên chấm: ghép đúng trọng số.
   - Speaking lỗi từng mã trong cột "Gửi" (test tham số): bài gửi có đủ bản ghi, giáo viên nghe được.
   - `RECORDING_UNAVAILABLE`, `NO_SPEECH`, essay trống: không gửi.
   - Mọi bản ghi im lặng: job trả `NO_SPEECH`.
   - Cả hai kỹ năng lỗi, chấm lần lượt: hai version tăng dần, không mất kỹ năng đã chấm.
   - Báo cáo hiện nhận xét giáo viên.
3. Learning `NO_SPEECH`, Assessment ghép và tạo bài, báo cáo, web.

## Success Criteria

- [ ] Kịch bản thi đầu vào trong `plan.md` chạy tay đạt, gồm khóa gợi ý đổi theo band mới.
- [ ] Làm lại bài đầu vào trong lúc chờ không bị bản chấm muộn đè (test ở phase 2).

## Risk Assessment

- Bản ghi bị dọn trước khi chấm: phase 1 đã giữ; thêm test với bản ghi đầu vào.
