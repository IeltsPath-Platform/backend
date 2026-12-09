---
phase: 8
title: "Frontend writing lesson flow"
status: completed
priority: P1
dependencies: [3, 4]   # phase 5 (giám khảo SHORT) và 6 (ôn tập) là phụ thuộc mềm: phần UI tương ứng bật khi chúng merge
---

# Phase 8: Frontend writing lesson flow

Repo: `frontend` (React/TS, vitest), nhánh `feat/writing-learning-redesign` từ `dev`, PR vào `dev`.

## Overview
Người học thấy và dùng được cách học mới trong bài Writing: block viết ngắn, chọn AI / giám khảo, màn hình checklist, sửa bài, cảnh báo bài không tính mastery, trạng thái hoàn thành bài theo bài viết, không còn tab Practice ở bài Writing, mastery Writing "chưa có dữ liệu".

## Requirements
- Block viết trong bài học:
  - SHORT: editor nhỏ, đếm từ theo `minWords`/`maxWords` của đề, nhãn dạng bài (viết lại câu, sửa lỗi, hoàn thành đoạn, lập dàn ý, viết đoạn).
  - TASK_1/TASK_2 ("Viết cả bài"): editor hiện có (khung 4 phần, dàn ý tuỳ chọn).
  - Chọn **AI chấm** (hiện phí, Premium miễn phí) hoặc **giám khảo** (credit) trước khi nộp.
- Kết quả SHORT: danh sách mục ✔ / ✘ / "chưa xác định", trích dẫn được tô trong bài, lý do, gợi ý sửa; câu viết lại mẫu; không hiện band.
<!-- Updated: 2026-12-07 bỏ sửa miễn phí; cảnh báo trước khi nộp bài không tính mastery -->
- Sửa bài: nút "Sửa bài" ghi phí (3 điểm, Premium miễn phí) cho mọi loại bài; số lượt sửa còn lại; so sánh bản trước (đã có).
- **Cảnh báo trước khi nộp** khi `countsForMastery = false` (sửa bài, nộp bài mới trên đề đã tính): hộp xác nhận "Bài này mất 3 điểm và không tính vào mastery — chỉ để luyện và nhận nhận xét." Người học phải xác nhận mới nộp.
- Trạng thái bài học: block viết hiện "Chưa viết / Đang chấm / Đã chấm / Chờ giám khảo"; thông điệp khi bài sau bị khoá vì chưa viết; lỗi hết điểm (402) có hướng dẫn rõ.
<!-- Updated: Red Team Session 1 - /complete 409, thu hồi khi review huỷ/hết hạn -->
- Bài "Viết cả bài" không hiện nút "Hoàn thành" khi chưa viết; xử lý 409 `LESSON_HAS_WRITING` từ `/complete`.
- Review giám khảo bị huỷ / hết hạn và bài học bị thu hồi "xong" → thông báo rõ lý do và hướng làm tiếp (viết với AI hoặc gửi lại giám khảo).
- Kết quả SHORT: mục "chưa xác định" hiển thị trung tính (không tính là trượt).
- Bài Writing không hiện tab Practice (kiểm: tab có tự ẩn khi không có set không; nếu không, ẩn theo skill/không có set).
- Mastery / dashboard: tier `INSUFFICIENT` của KP Writing hiển thị **"Chưa có dữ liệu – hãy viết bài"**, không hiện 0%.
- Ôn tập Writing (phase 6) khi phase 6 đã xong: bước **nhắc lại** (lý thuyết + bài mẫu + câu sai lần trước kèm lý do) → viết ngắn → checklist; hiện số đề còn lại và thông báo khi ôn tập chuyển thành tuỳ chọn (trượt 2 đề / hết đề).

## Architecture
- Tìm component essay hiện có: grep `blockKind`, `ESSAY`, `latestSubmission`, `writing-submissions`, `revis` trong `src/`. Tái dùng editor, polling kết quả (`GET /writing-submissions/{id}`), diff revision.
- Types API: thêm `task: 'SHORT'`, `format`, `maxWords`, `checklist`, `rewrite`, `overallBand: null`; endpoint gửi thẳng giám khảo cho bài học (phase 4).
- Không đổi luồng Reading/Listening.

## Related Code Files
- Modify: component bài học / block essay, trang kết quả essay, hook API writing, types, trang mastery/dashboard, điều hướng tab Practice (đường dẫn cụ thể chốt ở bước 1 bằng grep)
- Create: component `ShortWritingChecklistResult` (tên theo quy ước repo), test kèm

## Tests first (viết trước, phải đỏ)
- Block SHORT: nút nộp tắt khi số từ ngoài khoảng; hiện đúng khoảng.
- Kết quả SHORT: render ✔/✘/chưa xác định, tô trích dẫn, không có band.
- Nút sửa ghi phí; hết lượt sửa → ẩn nút.
- `countsForMastery = false` → nộp phải qua hộp xác nhận cảnh báo; `true` → nộp thẳng.
- Chọn giám khảo gọi đúng endpoint; trạng thái "Chờ giám khảo".
- Bài Writing không có tab Practice; bài Reading vẫn có.
- Mastery tier `INSUFFICIENT` → "Chưa có dữ liệu".
- Lỗi 402 khi nộp → thông điệp hết điểm.

## Implementation Steps
1. Grep và ghi lại các component/route liên quan.
2. Viết tests, thấy đỏ.
3. Types → block SHORT → kết quả checklist → sửa bài → chọn giám khảo → trạng thái bài → tab Practice → mastery empty state.
4. `npm run test`, `npx tsc --noEmit`, `npm run build`; chạy app local đi qua một bài Writing 6.0 (skill `run`).

## Success Criteria
- [ ] Tests mới + toàn bộ vitest xanh (flaky `RubricsPage` khi chạy song song đã biết — ghi rõ nếu gặp, chạy lại riêng).
- [ ] `tsc` và build sạch.
- [ ] Đi tay local: bài viên gạch → viết ngắn → checklist → sửa bài (có cảnh báo) → bài sau mở; Viết cả bài → band.

## Risk Assessment
- **Backend chưa xong phase 5** → ẩn lựa chọn giám khảo cho SHORT sau cờ cấu hình / theo phản hồi 409, bật khi phase 5 merge.
- **Không dùng junction / `git worktree remove --force` với node_modules** (bài học trước: làm rỗng `node_modules` của repo chính).
