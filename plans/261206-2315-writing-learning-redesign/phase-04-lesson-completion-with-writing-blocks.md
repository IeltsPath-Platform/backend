---
phase: 4
title: "Lesson completion with writing blocks"
status: completed
priority: P1
dependencies: [3]
---

# Phase 4: Lesson completion with writing blocks
<!-- Updated: Red Team Session 1 - đọc Content trước transaction; chặn /complete; gửi thẳng giám khảo dùng chung, "xong" sau khi review được tạo; thu hồi khi huỷ/hết hạn -->

## Overview
Bài học có block viết chỉ xong khi trắc nghiệm đạt **và** block viết đã nộp & được chấm (hoặc đã gửi giám khảo thành công). Thêm đường gửi thẳng giám khảo cho bài viết trong bài học. Cổng `LESSON_LOCKED` giữ nguyên cơ chế.

## Requirements
- Block viết (`blockKind = ESSAY`, mọi task) **xong** khi có bài non-free trên block:
  - `GRADED` (đạt hay không), hoặc
  - `AWAITING_EXAMINER` mà **yêu cầu giám khảo đã được lưu** (`human_review_requests` có dòng).
- Không tính: `GRADING`, `PAYMENT_PENDING`, `FAILED`, bài chờ giám khảo chưa có yêu cầu.
- Bài học xong = mọi block trắc nghiệm đạt + mọi block viết xong. Bài chỉ có block viết ("Viết cả bài") xong khi block viết xong.
- **`POST /lessons/{id}/complete`** (`CompleteLessonUseCase` L57-59 hiện chỉ chặn bài có trắc nghiệm) → từ chối 409 `LESSON_HAS_WRITING` khi còn block viết chưa xong.
- **Gửi thẳng giám khảo** cho block viết trong bài học. Dùng **một** service chung gửi giám khảo cho bài học / practice / viết tự do (thay vì bản sao thứ ba của `SubmitPracticeEssayToExaminerUseCase`):
  1. lưu bài `AWAITING_EXAMINER` (transaction 1);
  2. trừ credit + tạo review ở Assessment (ngoài transaction, như hiện nay);
  3. lưu yêu cầu rồi đánh dấu block xong + chạy hoàn thành bài (transaction 2, dưới learner lock, idempotent khi gửi lại).
  Gửi lại cùng `requestId`: kiểm đúng user + bài học + block trước khi trả kết quả.
  Với SHORT: mở ở phase 5 (phase 3–4 trả 409).
- **Thu hồi "xong" (đã chốt):** review bị huỷ (`HumanReviewUseCase.cancel`) hoặc **hết hạn** (Assessment tự đóng review chưa chấm và hoàn credit, `ExpireUngradedReviewsUseCase`) mà block không còn bài nào khác thoả điều kiện → bỏ "xong" của block; nếu bài học đã hoàn thành chỉ nhờ block đó → bỏ hoàn thành bài (và cập nhật tiến độ chặng). Người học viết lại bằng AI hoặc gửi giám khảo lần nữa.
- Bài đã hoàn thành **trước thay đổi** (dữ liệu demo) giữ nguyên (sẽ reseed).
- Reading/Listening/Speaking: không đổi.
- **Không gọi Content trong transaction / learner lock:** hoàn thành bài cần bài học (block), danh sách bài của chặng (summaries), practice sets của bài — đọc **trước** transaction:
  - essay AI: `SubmitLessonEssayUseCase.seeded()` đọc thêm 3 thứ này (cũng chạy trên đường job Premium, ngoài transaction);
  - gửi giám khảo: đọc trước transaction 2;
  - thu hồi: đọc trước khi mở transaction.
- **Tự sửa:** khi mở bài học (`GetLessonUseCase`, đã đọc sẵn dữ liệu Content), nếu block viết thoả "xong" mà tiến độ chưa ghi → ghi bù (phòng lần hoàn thành bị lỡ do lỗi giữa chừng).

## Architecture
- Tách `LessonCompletion` (application/curriculum/service) từ logic hoàn thành hiện có (`SubmitLessonExerciseUseCase` L230-291, `CompleteLessonUseCase`), nhận dữ liệu Content đã đọc trước; dùng cho: nộp trắc nghiệm, essay chấm xong, gửi giám khảo, thu hồi, tự sửa khi mở bài, `/complete`.
- Đánh dấu block viết bằng `LessonProgress.passBlock(blockId)` hiện có; thêm thao tác bỏ đánh dấu / bỏ hoàn thành cho thu hồi.
- Tín hiệu huỷ / hết hạn: huỷ đi qua `HumanReviewUseCase.cancel` (Learning). Hết hạn xảy ra ở Assessment — **bước 1 kiểm tra** Assessment có phát sự kiện khi đóng review hết hạn không; nếu không, thêm sự kiện outbox (vd. `assessment.human-review-closed`) và listener ở Learning để thu hồi.

## Related Code Files
- Create: `application/curriculum/service/LessonCompletion.java`
- Create: service chung gửi giám khảo (application/writing/service) + `SubmitLessonEssayToExaminerUseCase` mỏng + endpoint
- Modify: `SubmitLessonExerciseUseCase.java`, `CompleteLessonUseCase.java`, `GetLessonUseCase.java`, `LessonAccess.java` (nếu tính completion), `LessonProgress` (bỏ đánh dấu / bỏ hoàn thành)
- Modify: `SubmitLessonEssayUseCase.java` (`seeded` đọc trước, `finish` → completion), `SubmitPracticeEssayToExaminerUseCase.java`, `SubmitFreeWritingToExaminerUseCase.java` (dùng service chung), `HumanReviewUseCase.java` (cancel → thu hồi)
- Possibly create (assessment + learning): sự kiện + listener review hết hạn

## Tests first (viết trước, phải đỏ)
- Bài Writing: trắc nghiệm đạt, chưa viết → chưa xong, bài sau `LESSON_LOCKED` *(đỏ)*.
- AI chấm chưa đạt → xong; `FAILED` → chưa; `PAYMENT_PENDING` → chưa, trả điểm xong → xong.
- `/complete` bài "Viết cả bài" chưa viết → 409 *(đỏ)*.
- Gửi thẳng giám khảo (TASK_2): credit thiếu / Assessment từ chối → **không** xong; yêu cầu lưu xong → xong; gửi lại cùng `requestId` của user khác → 409.
- Huỷ review khi block không có bài khác → bỏ xong + bỏ hoàn thành bài; có bài AI `GRADED` khác → vẫn xong.
- Hết hạn review (sự kiện) → như huỷ.
- Content stub ném lỗi nếu bị gọi khi transaction đang mở → không có lời gọi nào trong transaction (essay finish, gửi giám khảo, thu hồi).
- Mở bài học khi block viết thoả mà tiến độ chưa ghi → ghi bù.
- Bài Reading không đổi.

## Implementation Steps
1. Đọc luồng hoàn thành hiện tại; kiểm Assessment có sự kiện review hết hạn chưa.
2. Viết tests, thấy đỏ.
3. `LessonCompletion` + đọc trước + `/complete` + tự sửa khi mở bài.
4. Service gửi giám khảo chung + endpoint bài học + thu hồi (huỷ, hết hạn).
5. Chạy test curriculum + writing + toàn suite learning-service (và assessment nếu thêm sự kiện).

## Success Criteria
- [ ] Tests xanh; suite learning-service xanh.
- [ ] Không lời gọi Content nào trong transaction trên các đường mới (test stub).

## Implementation status
Code and tests written, not yet compiled or run (see `reports/phase-04-implementation-report.md`). Success criteria stay open until the controller's build and test run is green.

## Risk Assessment
- **Thu hồi làm khoá lại bài đã mở** (đã chấp nhận) → thông báo rõ ở frontend (phase 8).
- **Người hết điểm bị kẹt** ở bài Writing (đã chấp nhận) → lỗi 402 rõ ở frontend.
