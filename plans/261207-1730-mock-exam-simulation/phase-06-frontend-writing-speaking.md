---
phase: 6
title: "Màn thi thử Writing + Speaking và kết quả"
status: in-progress
priority: P1
dependencies: [4, 5]
---

# Phase 6: Màn thi thử Writing + Speaking và kết quả

## Cơ sở dùng lại
Writing theo giao diện thi thật của phòng luyện đề: `features/practice/writing/WritingExamPage` (hai cột, đề bên trái, ô viết bên phải, đếm từ, đồng hồ, tự nộp khi hết giờ). Speaking không có trên máy ở IDP (thi trực tiếp với giám khảo), nên giao diện thu âm theo phòng luyện Speaking hiện có. Cùng với:
`features/learning-path/placement/WritingSectionRunner`, `SpeakingSectionRunner`, `useMicRecorder`, `speakingRecordingApi`, `PlacementFinalReview`, `PlacementResultView`, `placementPolling`.

## Việc cần làm
- **Nhờ examiner trên trang kết quả**: mỗi kỹ năng Writing và Speaking có nút "Nhờ giám khảo chấm" khi đủ điều kiện (AI đã chấm, phần làm đủ dài, còn trong thời hạn); hiện phí trước khi xác nhận (Free: điểm; Premium: credit còn lại); lý do bị từ chối hiển thị rõ (trống, quá ngắn, hết hạn, thiếu điểm hoặc credit).
- **Kết quả**: từng kỹ năng có trạng thái (AI đã chấm / chờ giám khảo / giám khảo đã chấm); khi examiner chấm xong hiện cả điểm AI và điểm giám khảo, band tổng được cập nhật; thông báo khi examiner chấm xong.
- **Writing**: hai task trong một hạn 60'; đếm từ, nhắc đủ số từ tối thiểu cho từng task; tự lưu nháp; tự nộp khi hết giờ.
- **Speaking**: ba phần, thu âm trực tiếp bằng micro, giới hạn theo đề; Part 2 có 1' chuẩn bị; kiểm tra micro trước khi bắt đầu; nộp từng phần lên kho; xử lý mất mạng khi tải lên (thử lại, báo rõ phần nào chưa lên).
- **Kết quả**: chờ chấm với trạng thái từng kỹ năng, polling có giới hạn; khi xong hiện band bốn kỹ năng, band tổng, nhận xét từng task, đáp án và giải thích Listening và Reading; xem lại bài đã nộp.
- **Overview**: biểu đồ lịch sử band hiện lượt MOCK (dữ liệu từ phase 5).
- **Đề không đủ bốn kỹ năng** (đề cũ): không cho bắt đầu, báo lỗi rõ.

## Kiểm chứng
Vitest cho Writing, Speaking (mock micro), chờ kết quả, lỗi tải lên; chạy tay một lượt đủ 4 kỹ năng với AI thật. `tsc`, `eslint`, `build` sạch.

## Rủi ro
Quyền truy cập micro bị từ chối hoặc trình duyệt không hỗ trợ: cần màn hướng dẫn và không cho bắt đầu Speaking khi chưa kiểm tra xong. Mất kết nối giữa chừng phải không mất bản ghi đã thu.
