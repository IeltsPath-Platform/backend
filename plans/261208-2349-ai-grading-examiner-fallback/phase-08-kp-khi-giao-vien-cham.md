---
phase: 8
title: "KP khi giáo viên chấm"
status: completed
priority: P2
dependencies: []
---

# Phase 8: KP khi giáo viên chấm

## Overview

Giáo viên chấm trả KP ngang AI: Writing dài đánh Đạt/Chưa đạt từng KP của đề; Writing ngắn đánh trượt KP thì tạo bài ôn. Áp
dụng cho cả bài gửi bằng credit và bài gửi do AI lỗi. Làm **trước phase 6**.

`A/` = `services/assessment-service/src/main/java/com/ieltspath/assessment/`,
`L/` = `services/learning-service/src/main/java/com/ieltspath/learning/`, `FE/` = `../frontend/src/features/`.

## Requirements

**Writing dài (Task 1, Task 2) của bài học, bộ luyện, viết tự do**

- Màn chấm có danh sách KP của đề; giáo viên phải đánh **từng** KP.
- Chọn KP như AI: KP gắn với đề, theo thứ tự của đề, tối đa 4 (`EssayKnowledgeJudge.MAX_POINTS`), KP không tra được trong
  danh mục thì bỏ.
- Bài được tính: KP đã đánh ghi theo giáo viên; KP của đề không được đánh (vượt 4, bị bỏ, bài gửi trước khi có tính năng) lấy
  đạt/trượt cả bài khi đề có `passBand`, như AI.
- KP trùng KP tiêu chí: band tiêu chí thắng.
- AI đã chấm trước: đánh giá của giáo viên **thay** đánh giá KP của AI.
- KP chưa đạt: hiện trong "cần học", tạo bài ôn không bắt buộc, trượt lặp thì thành bắt buộc. KP đạt: đóng bài ôn không bắt
  buộc của KP đó.
- Viết tự do: chỉ hiện kết quả, không ghi tiến độ, không tạo bài ôn.
- Không áp cho essay bài thi, thi thử, Speaking.

**Writing ngắn**

- KP giáo viên đánh chưa đạt tạo bài ôn như AI (không có bài ôn viết ngắn cho KP đó thì không tạo). KP đạt đóng bài ôn không
  bắt buộc.
- Không đổi màn chấm, contract, database.

## Bối cảnh trong code

- Assessment có `checklist` thì coi là bài chấm **không band** (migration V39). Vì vậy dùng trường riêng `taskPoints`.
- `A/application/service/HumanReviewService.orderedChecklist` (225-248): kiểm "đánh đủ, không thừa", dùng lại được.
- `JdbcExaminerQueueStore.essay()` (133-169) chỉ đọc `prompt_snapshot->'checklist'` cho task `SHORT`.
- `L/.../HumanReviewUseCase` dựng checklist ở 126-150.
- `L/.../ApplyHumanReviewResultUseCase.readContent` (159-199): có sẵn `failedPoints` từ checklist nhưng không đưa vào tạo bài
  ôn (chỉ tiêu chí trượt), nên bài ngắn không bao giờ có bài ôn.
- `L/.../SubmitPracticeAttemptUseCase` (272-299) ghi KP của essay khi nộp bộ.
- `HumanReviewCompletedParser` bỏ qua trường lạ.

## Architecture

- Learning tạo bài gửi: đọc tên và mô tả KP ngoài transaction, gửi `promptSnapshot.taskPoints: [{code, criterion}]`
  (`code` = id KP). Dùng chung phần chọn KP với `EssayKnowledgeJudge`.
- Assessment: migration thêm cột `task_point_judgments jsonb` (chỉ có khi đã chấm, chỉ `TASK_1`/`TASK_2`). Bài có
  `taskPoints` thì request chấm xong bắt buộc `taskPoints: [{code, judgment: PASS|FAIL}]` đủ và đúng mã; bài không có thì
  không nhận trường này.
- `HumanReviewCompletedV1` thêm `taskPoints` tùy chọn (`NON_NULL`), giữ constructor cũ.
- Learning áp kết quả: từ chối `code` không thuộc đề; ghi mọi KP của đề ngay lúc giáo viên chấm xong.
- Bộ luyện: nộp bộ sau đó không ghi lại KP đã ghi, đánh giá AI không đè KP giáo viên đã đánh. Kết quả áp trước khi triển khai
  giữ cách cũ.
- Writing ngắn: thêm `failedPoints` vào danh sách tạo bài ôn; danh sách "cần học" không lặp.
- Báo cáo AI sai được chấp nhận và luật đếm bài viết không đổi.

**Thứ tự triển khai:** Learning → Assessment → web giáo viên, trong cùng một đợt (Assessment mới đòi đánh KP mà web cũ không
có ô thì giáo viên không hoàn tất được bài).

## Frontend

- `FE/examiner/grading/pages/WritingGradingPage.tsx`: bài có `taskPoints` hiện khối "KP của đề" dùng lại `ChecklistJudging.tsx`
  (Đạt/Chưa đạt từng dòng), nằm cùng chỗ 4 tiêu chí; chưa đánh đủ thì không hoàn tất được, báo đỏ ngay dưới khối (zod, theo
  luật form); nháp lưu cả phần này.
- `examiner/grading/api/examinerGradingApi.ts`: thêm trường vào response đề bài, nháp và request chấm xong.
- `practice/writing/ExaminerResult.tsx`: học viên thấy danh sách KP với Đạt/Chưa đạt.

## Related Code Files

- Modify (Learning): `HumanReviewUseCase`, `HumanReviewClient`, `RestHumanReviewClient`, `HumanReviewCompletedParser`,
  `HumanReviewResult`, `ApplyHumanReviewResultUseCase`, `SubmitPracticeAttemptUseCase`, `HumanReviewResponse`
- Modify (Assessment): `HumanReviewService`, `CompleteHumanReviewRequest`, `CompleteHumanReviewCommand`, `HumanReviewStore`,
  `JdbcHumanReviewStore`, `JdbcExaminerQueueStore`, `HumanReviewResponse`, `HumanReviewCompletedAnnouncer`
- Modify: `shared/common-events/.../assessment/HumanReviewCompletedV1.java`
- Create: migration Assessment
- Modify: `docs/contracts/{human-review-v1,human-review-completed-v1}.md`, `AGENTS.md` §3.8

## Implementation Steps

1. Chạy test hiện có của human review (hai service) và `common-events`.
2. Viết test:
   - Bài dài ở bài học, giáo viên chấm đầu tiên: KP ghi đúng; KP thứ 5 lấy theo cả bài.
   - KP chưa đạt có bài ôn; trượt lặp thành bắt buộc; đạt thì đóng bài ôn không bắt buộc.
   - AI chấm trước rồi giáo viên: bằng chứng KP của AI bị thay, không ghi đôi.
   - Bộ luyện: cả hai thứ tự (giáo viên chấm rồi nộp bộ; AI chấm rồi giáo viên rồi nộp bộ).
   - Bài không được tính và viết tự do: không ghi tiến độ.
   - Thiếu một KP khi chấm xong: từ chối bằng tiếng Việt; bài không `taskPoints` chấm như cũ.
   - Event cũ không có `taskPoints` vẫn áp được.
   - Writing ngắn: KP chưa đạt có bài ôn; "cần học" không lặp.
3. Writing ngắn (chỉ Learning, tách riêng được).
4. Learning đọc và áp `taskPoints` trong event.
5. Assessment nhận, kiểm, lưu, phát.
6. Learning gửi `taskPoints`; web.

## Success Criteria

- [x] Giáo viên chấm một bài học có KP riêng: tiến độ của học viên đổi đúng KP đã đánh.
- [x] Giáo viên đánh trượt một KP ở bài viết ngắn: học viên thấy bài ôn.
- [x] Bài đang chờ chấm từ trước khi triển khai vẫn chấm xong được.

Bằng chứng test và bước thử tay: [báo cáo kiểm chứng](./reports/phase-08-review.md).

## Risk Assessment

- Ghi đôi KP giữa lúc chấm và lúc nộp bộ: test cả hai thứ tự.
- "Trượt lặp thành bắt buộc" có thể khóa bài sau: đúng như AI đang làm, không thêm luật mới.
