---
phase: 4
title: "Màn thi thử Listening + Reading"
status: completed
priority: P1
dependencies: [3]
---

# Phase 4: Màn thi thử Listening + Reading

## Giao diện
Giống giao diện thi IELTS trên máy của IDP, tức giao diện thi thật mà phòng luyện đề 4 kỹ năng đang dùng: Reading chia hai cột (passage bên trái, câu hỏi bên phải), thanh câu hỏi đánh số theo part ở dưới, đồng hồ trên đầu, tô sáng và ghi chú trên passage, chỉnh cỡ chữ, nút hoàn thành. Dùng lại component của phòng luyện đề, không làm lại: `features/practice/reading/ReadingWorkspaceParts`, `ReadingToolRail`, `ExamAnnotationUi` và `useExamAnnotations`, `ExamFinishBar`; `features/practice/components/QuestionNavigation`, `QuestionMap`, `PracticeSettingsPopover`, `PracticePassage`, `PassageTools`; `features/practice/listening/ListeningExamAudio`, `ListeningToolRail`, `ListeningQuestionPanel`. Bước đầu của phase: đối chiếu từng chi tiết với giao diện IDP (header, đánh dấu câu để xem lại, chuyển part, cảnh báo giờ, màn hình chờ giữa các phần), ghi cái đã có và cái còn thiếu, rồi chỉ làm phần thiếu.

## Cơ sở dùng lại
Khung làm bài của đề đầu vào: `features/learning-path/pages/PlacementPage.tsx` và `features/learning-path/placement/*` (`PlacementExamShell`, `ObjectiveSectionRunner`, `placementPolling`, `PlacementFinalReview`, `PlacementResultView`). Đồng hồ đếm ngược và tự nộp của `features/practice/reading/ReadingPracticePage.tsx`; âm thanh `ListeningExamAudio/examPlayback.ts`. `sectionClock.ts` hiện đếm lên, cần thêm đếm ngược.

## Việc cần làm
- **Route và menu học viên**: trang thư viện đề thi thử (danh sách đề, nhãn Premium, số lượt còn lại trong 24h, phí điểm), trang bắt đầu và xác nhận ("Bắt đầu sẽ tính giờ"), trang làm bài, trang kết quả.
- **Màn làm bài**: header có tên phần, đồng hồ đếm ngược theo hạn server (đồng bộ với giờ server khi tải và định kỳ), cảnh báo 10' và 5' đã chốt, nút sang phần sau có xác nhận ("không quay lại được"), tự chuyển và tự nộp khi hết giờ.
- **Listening**: phát một lần, không tua lại; rà lại sau mỗi phần và 2' kiểm tra cuối. Nhớ vị trí khi refresh.
- **Reading**: các passage và câu hỏi, cho chuyển giữa passage trong cùng phần; điểm số lưu liên tục.
- **Mất kết nối và refresh**: tải lại lượt, giờ lấy từ server, khôi phục câu trả lời đã lưu.
- **Kết quả**: đã tích hợp report đủ bốn kỹ năng ở phase 6; chờ AI Writing/Speaking, sau đó hiển thị Listening/Reading cùng report chi tiết. Không còn placeholder "phase sau".
- Bỏ chữ QUIZ nếu còn sót ở frontend (đã xử lý ở phase 1).

## Kiểm chứng
Vitest cho đồng hồ, tự nộp, khóa phần, refresh, lỗi giới hạn lượt, đề premium bị từ chối; chạy tay một đề có audio thật. `tsc`, `eslint`, `build` sạch.

## Rủi ro
Đồng hồ client lệch giờ máy; luôn hiệu chỉnh theo giờ server. Âm thanh bị chặn tự phát trên một số trình duyệt: cần thao tác bấm để bắt đầu phát.
