---
phase: 4
title: "Frontend học viên"
status: pending
priority: P1
dependencies: [3]
---

# Phase 4: Frontend học viên

## Overview

Thêm lựa chọn "Giáo viên" ở bài luyện Speaking và màn theo dõi/kết quả. Dùng lại thành phần của Writing.

## Requirements

- Chỉ ở trang "Xem lại bài" của kho 4 kỹ năng; bài nói trong lesson giữ nguyên (chỉ AI).
- Không Premium: nút giáo viên khóa, nêu lý do.
- Mobile trước, đủ trạng thái chờ/lỗi/rỗng.
- Đồng ý gửi ghi âm: câu chữ nói rõ **giám khảo sẽ nghe** (khác câu hiện tại nói tới AI).

## Architecture

- `useSpeakingGradeFlow`: thêm lại bước chọn người chấm (`GradeMethodDialog`) → `ExaminerPickDialog` → upload → `send-to-examiner`.
  Bài nói trong lesson (`attemptId`) bỏ qua bước chọn.
- `sendSpeakingSubmission`: nhận chế độ; kết thúc bằng `complete` hoặc `send-to-examiner`.
- Trang kết quả: `AWAITING_EXAMINER` hiện thẻ giám khảo, hạn, đổi người khi trễ (như `ExaminerResult`, `LateExaminerNotice`); `DONE` hiện band 4 tiêu chí.
- `ExaminerReviewsPage`: hiện cả Speaking.

## Related Code Files

(dưới `src/features/practice`)

- Modify: `speaking/{useSpeakingGradeFlow.tsx,sendSpeakingSubmission.ts,speakingPracticeApi.ts,SpeakingReviewPage.tsx,SpeakingSubmissionResultPage.tsx,useSpeakingSubmissionResult.ts}`
- Modify: `writing/{ExaminerPickDialog,ExaminerReviewsList,ExaminerReviewsPage}.tsx`, `writing/{examinerReviewsView,gradeOptions}.ts` (nhận skill, bỏ chữ ghi cứng "bài viết")
- Create: `speaking/SpeakingExaminerResult.tsx`

## Implementation Steps

1. Merge `origin/main` vào nhánh.
2. API + schema zod.
3. Luồng gửi.
4. Trang kết quả và danh sách.
5. Kiểm `gradeOptions`: Premium không giới hạn mà `remainingCredits = 0` có bị khóa nhầm không.

## Success Criteria

- [ ] `npm run lint`, `typecheck`, `build`, `npx vitest run` đạt.
- [ ] Test: chọn giáo viên gửi đúng `examinerId`; không Premium bị khóa; lesson không có bước chọn.

## Risk Assessment

- Nhánh đang chờ merge (`fix/speaking-result-ui`) sửa cùng file → merge nó trước.
- Màn giám khảo/giáo viên có chữ riêng cho Writing → rà khi dùng lại.
