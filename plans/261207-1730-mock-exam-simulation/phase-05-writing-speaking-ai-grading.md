---
phase: 5
title: "Chấm Writing + Speaking bằng AI, band tổng"
status: in-progress
priority: P1
dependencies: [3]
---

# Phase 5: Chấm Writing + Speaking bằng AI, band tổng

## Hiện trạng
`EnqueueGateEssayGradingService` (29, 66-108) đưa PLACEMENT sang `PlacementGradingService`, các bài cổng sang job chấm essay, còn MOCK chỉ qua `autoGrader.gradeIfObjective` nên Writing và Speaking không bao giờ được chấm và không có kết quả. `PlacementGradingService` (116-252) đã làm đúng việc cần: xếp job essay AI và `SpeakingGradingRequestedV1`, tính band từng kỹ năng và band tổng (trung bình làm tròn 0.5), chờ bất đồng bộ (`completeIfGraded`, `PlacementSpeakingTimeoutScheduler`, `PlacementSpeakingCompletedListener`).

## Việc cần làm
- **Nhờ examiner sau khi có kết quả**: mỗi kỹ năng Writing và Speaking nhờ riêng. Điều kiện: AI đã chấm xong kỹ năng đó, phần làm không trống và đủ độ dài tối thiểu (Speaking có bản ghi đã tải lên trước hạn), còn trong 7 ngày sau khi thi. Phí lúc nhờ: Free trừ điểm, Premium trừ hạn mức credit giám khảo qua Access (`consume` và `refund` idempotent theo lượt và kỹ năng). Không đủ điểm hoặc hết hạn mức thì từ chối với lỗi tiếng Việt, không trừ gì. Mở rộng luồng nhờ Mentor của Learning hoặc dùng hàng chờ examiner của Assessment cho nguồn mới (câu hỏi mở 5). Examiner không nhận, bài bị hủy hoặc quá hạn thì hoàn phí và giữ nguyên điểm AI.
- **Examiner chấm xong**: thay điểm AI của kỹ năng đó, tính lại band tổng, cập nhật điểm lưu để lịch sử band đọc đúng; thông báo cho học viên.
- **Bài tự nộp khi hết giờ**: phần đang làm được nộp như đang có; bản ghi Speaking đã tải lên trước hạn (cộng grace) thì tính, phần chưa lên coi như chưa trả lời.
- **Band tổng**: tính khi AI chấm xong đủ 4 kỹ năng (trung bình làm tròn 0.5); trong lúc chờ AI, kết quả trả từng kỹ năng đã có và trạng thái phần còn chờ. Sự kiện `assessment-completed` chỉ gửi khi đủ 4 kỹ năng.
- **Chấm MOCK**: tổng quát hóa `PlacementGradingService` (hoặc nhân bản có chọn lọc) cho MOCK; bỏ `PlacementBandCeiling`; band tổng = trung bình bốn kỹ năng làm tròn 0.5.
- **Writing**: đưa hai task của MOCK sang job chấm essay AI (hạn mức riêng của thi thử, không dùng chung hạn 20 essay/ngày); band Writing từ tiêu chí.
- **Speaking**: nhận bản ghi từng phần (giới hạn kích thước theo cấu hình Speaking), gửi chấm AI qua Learning; chờ có timeout như placement; hết timeout thì kết quả đánh dấu rõ phần chưa chấm được và hoàn lượt theo luật phase 3.
- **Kết quả và sự kiện**: lưu đúng bốn dòng `SkillScore` (để `GetBandHistoryUseCase` và `JdbcBandStatisticsStore` hiển thị MOCK). `assessment-completed` thêm trường tùy chọn band từng kỹ năng (additive, không đổi version nếu Learning cũ đọc được); Learning vẫn coi MOCK là loại có kết quả để tạo bài ôn.
- **Mastery**: theo câu hỏi mở 1. Đề xuất mặc định: essay và Speaking của MOCK không ghi mastery; thêm test cố định hành vi.
- **Hoàn lượt**: lượt MOCK không có kết quả đủ thì hoàn lượt và điểm (đã định ở phase 3).

## Kiểm chứng
Test: lượt đủ bốn kỹ năng ra band tổng đúng, thiếu Speaking vì timeout, essay AI thất bại, band history thấy lượt MOCK, sự kiện có trường mới và parser cũ không lỗi. Test tích hợp với Postgres và RabbitMQ.

## Rủi ro
Chi phí AI mỗi lượt (2 essay + 3 phần Speaking): giữ giới hạn ngày. Kết quả đến sau nên giao diện cần polling (phase 6). Chấm Speaking từ bản ghi của học viên tự thu có chất lượng khác thi thật với giám khảo.

## Đã làm (2026-12-07)
- Assessment: `MockExamAiGrading` gửi essay và bản ghi Speaking sang Learning chấm AI khi nộp bài, hoàn tất kết quả khi đủ 4 kỹ năng (band tổng = trung bình bốn kỹ năng làm tròn 0.5, không trần pool). `AttemptGradingRouter` chọn nhánh hoàn tất cho placement / mock / bài cổng. Phần để trống = band 0, không gọi AI. Essay và Speaking không phán đúng/sai nên không ghi mastery.
- AI chấm hỏng (essay không có band, Speaking FAILED hoặc quá hạn): kết quả `partial`, không có band tổng; sự kiện `AssessmentCompleted.v2` có thêm trường tùy chọn `partial` (chỉ gửi khi true, chỉ MOCK); Learning (`RefundMockExamFeeUseCase`) hoàn phí bằng grant `AI_GRADING_REFUND`; lượt 24h không tính kết quả `partial`. Bỏ endpoint void (không cần).
- Learning: essay của thi thử không dùng hạn 20 essay/ngày (nhận biết qua `mock_exam_starts.attempt_id`).

## Hoãn lại (quyết định của chủ dự án, 2026-12-07)
- **Nhờ examiner chấm lại**: làm sau khi có giao diện thi. Phát hiện: luồng examiner hiện có chỉ trừ credit Premium, Free không có giá điểm nào; luồng Mentor gắn với bài Writing/Speaking luyện tập của Learning chứ không phải `learner_submissions` của Assessment, một review = một essay = một band, và chưa có cách thay band một kỹ năng trong kết quả COMPLETED. Cần thiết kế riêng (nguồn MOCK, màn xem cho examiner, thay band + tính lại band tổng, hoàn phí khi quá hạn) và chốt giá cho Free.
