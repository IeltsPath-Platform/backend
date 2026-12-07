---
phase: 5
title: "Chấm Writing + Speaking bằng AI, examiner và band tổng"
status: in-progress
priority: P1
dependencies: [3]
---

# Phase 5: Writing, Speaking và band tổng

## Đã triển khai

- Assessment `MockExamAiGrading` gửi essay và bản ghi Speaking sang Learning khi nộp; `AttemptGradingRouter` chọn nhánh MOCK. Không áp trần band placement. Overall là trung bình bốn kỹ năng làm tròn 0.5; Task 2 Writing có trọng số gấp đôi Task 1.
- Draft Writing đã lưu được chuyển thành submission khi tự nộp. Phần trống cho band 0, không gọi AI. Essay mock không dùng hạn 20 essay/ngày; Writing và Speaking không ghi mastery.
- Essay không có band, Speaking FAILED hoặc timeout tạo kết quả `partial`, không có overall. `AssessmentCompleted.v2` mang `partial`; Learning hoàn phí bằng `AI_GRADING_REFUND`, lượt partial không tính vào giới hạn 24h.
- `MockExaminerUseCase` nhận nhờ chấm riêng Writing/Speaking qua Assessment; source `MOCK`, trong 7 ngày sau nộp, sau khi AI chấm bài thực tế. Essay đạt `assessment.mock.examiner-min-words` (50); Speaking phải có bản ghi.
- Phí theo human review hiện có: **chỉ Premium**, 1 credit mỗi essay đủ điều kiện (hai task là 2), 1 credit cho cả Speaking. Free không có phí point. Chính sách này thay đề xuất Free trả point ban đầu; xem [contract](../../docs/contracts/mock-exam-v1.md).
- Examiner dùng queue hiện có, xem được chart Task 1 và bản ghi Speaking. Khi không còn review đang mở và ít nhất một review được chấm, `MockExaminerResultService` ghi version mới: thay band kỹ năng dù cao hay thấp hơn, tính lại overall; essay bị hủy giữ band AI. Không phát `HumanReviewCompleted` sang Learning.
- Hủy/chuyển examiner/quá hạn dùng luật human review hiện có. Frontend đã hiển thị trạng thái và nhận xét examiner.

## Còn thực hiện và kiểm chứng

- [x] Đã sửa tài chính (2026-12-08): Assessment V43 có intent bền `PENDING` / `REFUND_PENDING`, generation/work snapshot; Access V23 terminal close chặn consume trễ sau hoàn. Recovery dùng service identity, 30000 ms/batch100, HTTP ngoài transaction.
- [x] Focused actual PostgreSQL: Assessment recovery 5 test, Access 11 test (6 mới + 5 legacy) pass; xem log báo cáo.
- [ ] Chốt full Assessment suite sau sửa fixture và thay đổi tài chính. Ba test fixture đã chạy lại riêng; full rerun còn chờ.
- [ ] Kiểm tay Writing/Speaking từ AI tới examiner hoàn tất, band history và overall đổi đúng, hủy quá hạn hoàn credit.

## Bằng chứng và giới hạn

Log và kiểm tra chưa chạy ở [reports/verification.md](./reports/verification.md). Test LLM stub không chứng minh AI/audio thật hoạt động. Giữ phase `in-progress` tới khi phần tài chính và kiểm chứng bắt buộc xong.

## Rủi ro và khôi phục

Một lượt gồm hai essay và nhiều bản ghi nên chi phí được giới hạn bằng lượt thi riêng. Kết quả bất đồng bộ cần polling. Khi tạm dừng rollout, giữ kết quả AI và dữ liệu review/intent để đối soát; không xóa hoặc sửa migration đã áp dụng.
