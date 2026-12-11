---
phase: 6
title: "Measure again and docs"
status: in-progress
priority: P1
effort: "1d"
dependencies: [3, 4, 5]
---

# Phase 6: Measure again and docs

## Overview

Đo lại bằng LLM thật trên đúng sáu nguồn của phase 2, chỉnh ngưỡng nếu cần, cập nhật tài liệu.

## Requirements

- Cùng nguồn, cùng mô hình, cùng hai người chấm, cùng bảng chấm với phase 2.
  <!-- Updated: Validation Session 1 - 9 lượt, nhóm tự chấm -->
- Mục tiêu: ít nhất 80% câu được giữ dùng ngay, không câu nào sai đáp án.

## Implementation Steps

1. Chạy lại 6 lượt trong đề và 3 lượt trong bài học. Lượt bài học nay dùng bài đọc hoặc transcript.
2. Ghi `reports/after-quality-report.md`: bảng trước và sau, số câu bị loại theo lý do, tỉ lệ author đổi KP gợi ý.
3. Chỉnh theo số liệu, mỗi lần một thứ rồi đo lại nguồn bị ảnh hưởng:

| Dấu hiệu | Chỉnh |
| --- | --- |
| Nhiều câu tốt bị loại vì câu trích | Sửa prompt hoặc cách chuẩn hóa, không bỏ kiểm tra |
| Nhiều câu tốt bị loại vì trùng đáp án | Tăng `same-answer-threshold` |
| Số câu dùng được thường thiếu so với yêu cầu | Xin mô hình dư 2 câu, vẫn giữ đúng số author yêu cầu |
| Còn câu sai đáp án | Sửa prompt của dạng đó; vẫn sai thì báo chủ dự án trước khi phát hành dạng đó |

4. Kiểm tay: đề chủ đề từ lúc sinh tới lúc xuất bản; bài học từ lúc dán bài đọc tới lúc học viên làm; hai tab cùng sửa một bản nháp; tải lại
   trang khi đang sinh; màn hình hẹp; chỉ dùng bàn phím.
5. Cập nhật tài liệu cho khớp code:
   - `docs/contracts/ai-drafts-v1.md`: `evidence`, `knowledgePointId`, nguồn và ngưỡng `lesson-sources` của bài học, đường dẫn và mã lỗi mới, `max-answer-words`
   - Contract soạn bài học: `POST /lessons/{lessonId}/passages`
   - `docs/ai-policy.md`: nguồn gửi cho mô hình, phiên bản prompt, kết quả đo
   - `services/content-service/README.md` nếu có nêu các khóa cấu hình đã đổi
6. Chạy `graphify update .` ở hai repo.

## Success Criteria

- [ ] Có bảng so sánh trước và sau trên cùng sáu nguồn.
- [ ] Đạt mục tiêu, hoặc chủ dự án đã xem số liệu và quyết định.
- [ ] Tài liệu khớp code; không còn nhắc prompt hay ngưỡng cũ.
- [ ] `mvn -q -pl services/content-service -am test`, `mvn -q -pl infra/api-gateway test`, `npm run typecheck`, `npm run lint`,
      `npm run build` đạt.

## Risk Assessment

| Rủi ro | Xử lý |
| --- | --- |
| Nhà cung cấp đổi mô hình giữa hai lần đo | So tên mô hình trong bản nháp; khác thì chạy lại baseline trên commit của phase 1 |
| Chỉnh prompt quá khớp với sáu nguồn | Thử thêm hai nguồn chưa dùng trước khi chốt |
