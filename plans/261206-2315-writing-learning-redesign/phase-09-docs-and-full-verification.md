---
phase: 9
title: "Docs and full verification"
status: completed
priority: P2
dependencies: [1, 2, 3, 4, 5, 6, 7, 8, 10, 11]
---

# Phase 9: Docs and full verification

## Overview
Cập nhật contract/docs cho đúng hành vi mới và chạy kiểm tra toàn bộ trước khi mở PR cuối.

## Requirements
Docs (đọc file trước khi sửa; chỉ ghi hành vi thật đã merge):
- `docs/contracts/lesson-writing-v1.md`: viết ngắn (`task: SHORT`, checklist, số từ theo đề, phí sửa 0), luật hoàn thành bài (block viết phải nộp & được chấm hoặc gửi giám khảo — thay dòng 26 hiện tại), gửi thẳng giám khảo trong bài học, luật đếm mastery (lần chấm thành công đầu tiên theo thứ tự chấm xong, khoá đề), response `checklist` / `rewrite`.
- `docs/contracts/human-review-completed-v1.md` (hoặc v2): checklist; luật đếm khi giám khảo chấm bài sửa / bài sau.
- `docs/contracts/ai-result-report-v1.md`: dòng `WRITING_SUBMISSION` gồm SHORT; practice essay không còn dùng trong Writing của khoá 6.0.
- `docs/contracts/learning-content-internal-v1.md`: `answer_spec` SHORT, checklist, đề ôn theo KP.
- Tài liệu mastery (tìm trong `docs/`, vd. tài liệu MP-1): KP skill WRITING chỉ nhận evidence từ bài viết; trắc nghiệm Writing không ghi mastery.
- Cập nhật trạng thái các plan liên quan đã có code chạy nhưng còn `pending` (`261105-0015-examiner-review-mastery`, `261101-2358-first-attempt-suggested-review`) — **hỏi người dùng** trước khi đổi.

Kiểm tra:
- Backend: suite đầy đủ learning-service, content-service, assessment-service (kể cả Testcontainers khi có Docker).
- Frontend: vitest, `tsc --noEmit`, build.
- Đi tay local end-to-end khoá 6.0 (3 chặng) + một bài Reading để chắc không hồi quy.
<!-- Updated: Red Team Session 1 - migration mới, reseed demo, thứ tự deploy, cổng chặng -->
- Flyway chạy hết V76–V77 (learning), V160–V165 (content: seed 6.0 + nội dung ôn Writing), V39 (assessment) trên DB trống; rồi **reseed dữ liệu demo** và rebuild mastery một lần (không có backfill).
- Runbook `docs/deployment.md`: thứ tự deploy 6 bước (plan.md), bước reseed demo + rebuild mastery.
- Contract `lesson-writing-v1.md` ghi rõ: cổng kiểm tra chặng Writing giống Reading/Listening; thu hồi "xong" khi review giám khảo huỷ / hết hạn; `/complete` 409 với bài có block viết.

## Related Code Files
- Modify: các file docs ở trên (backend repo `docs/`)
- Modify: `plans/261206-2315-writing-learning-redesign/plan.md` (trạng thái qua `ck plan check`)

## Tests first
Không có code mới; dùng toàn bộ test các phase làm cổng.

## Implementation Steps
1. Sửa docs theo hành vi đã merge; đối chiếu từng khẳng định với code.
2. Chạy toàn bộ kiểm tra ở trên; ghi kết quả (số test, flaky đã biết) vào `reports/verification.md`.
3. Mở PR vào `dev` (backend, frontend); mô tả PR liệt kê thứ tự merge và bước rebuild mastery sau deploy.

## Success Criteria
- [ ] Docs khớp code (không còn câu "essay block không tính vào hoàn thành bài").
- [ ] Mọi suite xanh hoặc flaky đã biết được ghi rõ kèm lần chạy lại riêng.
- [ ] Đi tay 6.0 thành công; Reading không đổi.

## Risk Assessment
- **Thứ tự deploy giữa service** (sự kiện giám khảo, contract nội bộ Content): ghi rõ trong PR — Content và Learning đọc trường mới dạng tuỳ chọn trước, Assessment phát sau.
- **Quên reseed demo / rebuild mastery** → profile cũ còn điểm từ trắc nghiệm Writing và đề cũ chưa có trong bảng đề đã tính: ghi vào runbook `docs/deployment.md`.
