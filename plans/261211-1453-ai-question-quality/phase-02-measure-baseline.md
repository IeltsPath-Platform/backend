---
phase: 2
title: "Measure baseline"
status: completed
priority: P1
effort: "0.5d"
dependencies: [1]
---

# Phase 2: Measure baseline

## Overview

Chạy LLM thật với prompt hiện tại để có số so sánh. Tính năng chưa có lượt thử LLM thật nào được ghi lại. Không sửa code.

## Requirements

- Sáu nguồn cố định: 3 bài Reading, 3 transcript Listening, dễ, vừa và khó. Phase 6 dùng lại đúng sáu nguồn này.
- Cùng mô hình cho hai lượt đo. Ghi tên mô hình và phiên bản prompt lưu trong bản nháp.

## Implementation Steps

1. Chọn nguồn có sẵn trong dữ liệu mẫu (đề Listening ở V98, V100; bài đọc ở V105, V108). Ghi mã phần hoặc mã bài học, không chép văn bản.
2. Chạy stack local theo `docs/local-development.md`, dùng cấu hình `CONTENT_LLM_*`; để trống thì service lấy `LEARNING_LLM_*`.
3. Tạo đề nháp thử chứa sáu nguồn. Mỗi nguồn một lượt, mỗi lượt xin 5 câu:

<!-- Updated: Validation Session 1 - 9 lượt thay cho 18, nhóm tự chấm -->

| Nguồn | Dạng câu |
| --- | --- |
| Reading dễ / vừa / khó | Trắc nghiệm / True/False/Not Given / điền từ |
| Listening dễ / vừa / khó | Điền từ / trắc nghiệm / điền từ |

4. Thêm 3 lượt sinh từ bài học: 2 KP Reading, 1 KP Listening, để ghi lại câu thiếu nguồn.
5. Tổng 9 lượt, khoảng 45 câu.
6. Hai thành viên chấm độc lập từng câu bằng cách đối chiếu nguồn, rồi thống nhất các câu chấm lệch:

| Cột | Giá trị |
| --- | --- |
| Đáp án | đúng / sai / có hai đáp án đúng |
| Dùng được | dùng ngay / cần sửa / bỏ |
| Ngôn ngữ | câu hỏi tiếng Anh, giải thích tiếng Việt: đạt / không |

7. Ghi vào `reports/baseline-quality-report.md` của kế hoạch này: số câu xin, giữ, bị loại theo lý do, bảng chấm và số câu hai người chấm lệch. Không dán nguồn, prompt hay phản hồi thô.

## Success Criteria

- [ ] Có báo cáo baseline cho đủ 9 lượt, kèm tên mô hình và phiên bản prompt.
- [ ] Có tỉ lệ câu dùng ngay và số câu sai đáp án.

## Risk Assessment

| Rủi ro | Xử lý |
| --- | --- |
| Máy thiếu RAM khi chạy cả stack | Tắt các service không cần (game, community, notification) |
| Mẫu nhỏ nên số liệu dao động | Chỉ dùng để so trước/sau trên cùng nguồn, không công bố như chỉ số chung |
| Nhóm chấm không đánh giá được độ giống đề IELTS | Báo cáo chỉ kết luận về đúng đáp án và mức dùng được, không kết luận về độ khó |
