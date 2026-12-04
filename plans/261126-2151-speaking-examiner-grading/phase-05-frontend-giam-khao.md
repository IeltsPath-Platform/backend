---
phase: 5
title: "Frontend giám khảo"
status: pending
priority: P1
dependencies: [2]
---

# Phase 5: Frontend giám khảo

## Overview

Thay trang trống "Chấm Speaking" bằng hàng việc, màn chấm và màn xem lại.

## Requirements

- Theo quy ước UI khu quản trị (`.sdd/constraints/admin-ui.md`, `.adm-*`).
- Chấm mù: không hiện danh tính học viên.
- Nghe từng câu; URL ký xin khi bấm phát, hết hạn thì xin lại; không lưu URL.
- Tự lưu nháp như Writing.

## Architecture

- Hàng việc: tách `WritingQueuePage` thành bản nhận `skill` (đang lọc cứng `'WRITING'`).
- Màn chấm: trái là danh sách câu + trình phát; phải là `BandStepper` + `CommentBox` cho FC, LR, GRA, PR + nhận xét chung.
- Đường dẫn: `grading/speaking`, `grading/speaking/:jobId`, `grading/speaking/:jobId/review` (menu đã có).

## Related Code Files

(dưới `src/features`)

- Modify: `examiner/grading/{api/examinerGradingApi.ts,types.ts,pages/SpeakingGradingPage.tsx,pages/WritingQueuePage.tsx}`, `admin/AdminRoutes.tsx`
- Create: `examiner/grading/pages/{SpeakingJobPage,SpeakingReviewedPage}.tsx`, `components/RecordingList.tsx`

## Implementation Steps

1. API + schema.
2. Hàng việc theo skill.
3. Màn chấm + nháp.
4. Màn xem lại; số liệu dashboard nếu đang chỉ đếm Writing.

## Success Criteria

- [ ] Test: hàng Speaking chỉ có bài Speaking; không gửi được khi thiếu band; nghe được bằng bàn phím.

## Risk Assessment

- Hàng việc lọc `skill` ở client trên dữ liệu phân trang: nhiều bài có thể làm thiếu dòng → nếu gặp, thêm tham số `skill` ở API.
- Job `SPEAKING` từ bài thi (không phải review độc lập) có thể lẫn vào hàng → quyết định hiển thị khi làm, ghi vào PR.
