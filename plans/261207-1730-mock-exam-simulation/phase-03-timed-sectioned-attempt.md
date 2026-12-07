---
phase: 3
title: "Lượt thi có giờ, tự nộp, giới hạn và phí (Assessment)"
status: completed
priority: P1
dependencies: [1, 2]
---

# Phase 3: Lượt thi có giờ, tự nộp, giới hạn và phí

## Hiện trạng
- `expiresAt` chỉ đặt cho đề luyện tập TIMED (`StartAssessmentAttemptUseCase` 39, 70-78); MOCK không có hạn.
- Section start/complete chỉ ghi giờ và khóa; không ép thứ tự, không có hạn từng section.
- Không có lịch chạy nền tự nộp; `POST /{id}/expire` do client gọi, không chấm.
- Nộp muộn thành `EXPIRED` và mất điểm (`AssessmentAttempt.submit` 109-124).
- Tự động chấm chỉ lưu `SkillScore` cho `OFFICIAL_PRACTICE` (`AutoGradeAttemptService` 83-131).

## Việc cần làm
- **Hạn từng section**: khi bắt đầu lượt MOCK, snapshot giờ từng section từ Content. Section được mở theo thứ tự L→R→W→S, mỗi section có `deadline = startedAt + timeLimit` do server tính; không mở section sau khi section trước chưa khóa; không sửa section đã khóa.
- **Tự nộp phía server**: lịch chạy nền (chu kỳ ngắn, theo `PlacementSpeakingTimeoutScheduler`) khóa section quá hạn và nộp phần đã làm. Lượt hết hạn được chấm phần đã có, không bị loại. Grace nhỏ cho độ trễ mạng, đặt trong cấu hình.
- **Resume**: GET lượt trả hạn từng section và giờ server; refresh không hồi giờ.
- **Giới hạn và phí**: MOCK có `limit-per-24h` riêng (Free 1, Premium 3, cấu hình ngoài); Free trừ điểm **trước khi tạo lượt** (ý định `PENDING` → gọi Access ngoài transaction → tạo lượt; đối soát như `ReconcilePendingCourseUnlocks`), Premium miễn. Không làm theo luồng essay hiện tại (kiểm số dư lúc nộp, trừ khi chấm xong), vì lượt thi tự nộp khi học viên có thể đã tiêu hết điểm. Lượt không có kết quả thì hoàn lượt và điểm. Mức điểm đặt theo chi phí chấm AI (câu hỏi mở 2). Phí đi qua cơ chế trừ điểm của Assessment đã có cho chấm bài.
- **Người chấm**: lượt MOCK luôn đi đường AI khi nộp, kể cả bài tự nộp khi hết giờ; không có lựa chọn người chấm lúc bắt đầu. Việc nhờ examiner làm sau khi có kết quả (phase 5), với phí tính lúc nhờ. Phase này chỉ chuẩn bị nền: lưu lại mốc nộp từng phần để phase 5 tính thời hạn nhờ examiner.
- **Quyền Premium**: từ chối bắt đầu đề tag premium nếu học viên không Premium, báo lỗi tiếng Việt.
- **Chấm Listening + Reading**: tái dùng `PracticeBandEstimator` cho band từng kỹ năng từ điểm thô; lưu `SkillScore`. (Writing, Speaking để phase 5; lượt MOCK chưa có kết quả đủ cho tới khi xong phase 5, nên ở phase này kết quả chỉ trả hai kỹ năng, không tính band tổng.)

## Kiểm chứng
Test: mở đúng thứ tự, từ chối mở sớm, hết giờ tự khóa và tự nộp, nộp muộn trong grace vẫn nhận, lượt không nộp vẫn chấm phần đã làm, giới hạn Free và Premium, hoàn lượt, đề premium bị từ chối, resume giữ giờ. Test tích hợp với Postgres.

## Rủi ro
Đồng hồ: chỉ dùng giờ server. Hai tab cùng làm một lượt: lưu trả lời phải theo section còn mở. Chạy nhiều bản Assessment: lịch tự nộp phải không nộp trùng (khóa theo dòng).

## Đã làm
- Assessment: đồng hồ từng kỹ năng (MockExamClock, MockExamProgress), lịch tự khóa/tự nộp (MockExamDeadlineScheduler), giới hạn 24h, bắt đầu idempotent theo equestId (mock_attempt_starts), một lượt mở mỗi học viên, kiểm tra trước khi trả tiền (/internal/assessments/mock-attempts/eligibility), chấm Nghe và Đọc thành kết quả nháp (MockExamGradingService), hủy lượt (/internal/assessments/mock-attempts/{id}/void).
- Learning: mock_exam_starts (V81), StartMockExamUseCase (phí 12 điểm Free, Premium miễn, hoàn điểm khi bị từ chối), POST /api/learning/mock-exams/starts.
- Còn cho phase 5: hoàn phí và gọi hủy lượt khi chấm AI lỗi; hoàn tất kết quả khi đủ 4 kỹ năng.
