---
phase: 7
title: "Tài liệu và kiểm chứng"
status: in-progress
priority: P1
dependencies: [1, 2, 3, 4, 5, 6]
---

# Phase 7: Tài liệu và kiểm chứng

## Tài liệu
- Hợp đồng mới `mock-exam-v1.md`: các route Assessment của thi thử (bắt đầu, mở section, lưu, nộp section, kết quả), mã lỗi (`MOCK_LIMIT_REACHED`, `MOCK_PREMIUM_ONLY`, `MOCK_SECTION_LOCKED`, ...), quy tắc giờ (hạn server, grace, tự nộp), phí và hoàn lượt.
- Cập nhật: `assessment-completed-v2.md` (trường band từng kỹ năng, bỏ QUIZ), `content-package-authoring-v1.md` (luật publish MOCK_TEST, tag premium, archive), `practice-tests-v1.md` nếu có đụng tới.
- `AGENTS.md`: quy tắc MOCK (AI chấm, luật mastery theo câu hỏi mở 1, giới hạn và phí), sửa mục nói essay bài kiểm tra do giám khảo chấm cho khớp.
- `docs/deployment.md`: thứ tự deploy (Assessment trước Content nếu Content bắt đầu gửi giờ và cờ premium), cấu hình giới hạn mới.
- README của các service.

## Kiểm chứng
- Chạy đủ bộ test: assessment, content, learning, common-events (nếu đổi sự kiện, cài lại `shared/common-events`), frontend vitest, `tsc`, `eslint`, build.
- Chạy tay: một đề mock đủ bốn kỹ năng từ danh sách đến kết quả, gồm hết giờ tự nộp, refresh giữa chừng, giới hạn Free và Premium, đề tag premium, mất mạng khi tải bản ghi.
- Ghi kết quả vào `reports/verification.md` của kế hoạch này, kèm các điều chưa kiểm được.

## PR
Mỗi phase một PR vào `dev`, mô tả nêu thứ tự merge và deploy; migration đánh số theo số kế tiếp lúc merge.
