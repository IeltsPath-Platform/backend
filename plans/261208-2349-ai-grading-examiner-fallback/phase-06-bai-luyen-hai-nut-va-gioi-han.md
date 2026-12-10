---
phase: 6
title: "Bài luyện: hai nút và giới hạn"
status: complete
priority: P2
dependencies: [1, 8]
---

# Phase 6: Bài luyện: hai nút và giới hạn

## Overview

**Lịch sử:** các mô tả miễn phí trong file này được thay bởi [phase 9](./phase-09-phi-diem-va-het-han-hang-chung.md)
từ 2026-12-10: bài luyện gửi giáo viên mất point, được hoàn khi đóng/hủy trước khi chấm; hạn mức ngày vẫn tính.

Writing bài học, bộ luyện, viết tự do và Speaking luyện: AI lỗi thì có "Thử lại" và "Gửi giáo viên chấm" (miễn phí, mỗi
ngày 2 bài, Premium 4, tính chung Writing và Speaking).

`L/` = `services/learning-service/src/main/java/com/ieltspath/learning/`, `FE/` = `../frontend/src/features/`.

## Requirements

- Server quyết bài nào gửi được, không tin web:

| | Gửi được | Không gửi |
| --- | --- | --- |
| Writing `FAILED` | `LLM_UNAVAILABLE`, `AI_BUSY`, `INVALID_GRADE`, `INVALID_PROMPT`, `RUBRIC_UNAVAILABLE`, `PROMPT_VERSION_UNAVAILABLE`, `GRADING_ABANDONED` | `DAILY_LIMIT_REACHED`, bài bị chặn lúc gửi |
| Speaking | trạng thái `NEEDS_EXAMINER` (`TRANSCRIPT_TOO_LONG`, `RUBRIC_UNUSABLE`, `INVALID_GRADE`, `SPEECH_RESULT_INVALID`, `MAX_ATTEMPTS_REACHED`) và đủ bản ghi trên server | `FAILED_RETRYABLE` (còn tự thử), ghi âm không tiếng |

  Đối chiếu danh sách mã với code; mã mới không có trong bảng thì dừng và hỏi.
- Không trừ point, credit. Giới hạn 2 bài/ngày, Premium 4.
- Gửi lại cùng một bài: kết quả cũ, không tính thêm lượt.
- Bài ôn viết ngắn: không gửi được (giữ `409 REVIEW_ESSAY_AI_ONLY`), chỉ "Thử lại".
- AI không ra điểm vì lỗi hệ thống thì trả lại lượt chấm AI trong ngày, mỗi bài đúng một lần.
- Bài viết trong bài học: gửi thành công thì phần viết tính xong ngay; gửi hỏng thì không.
- Bộ luyện của bài học: gửi rồi thì không nhờ AI chấm lại được và chỉ nộp bộ khi chấm xong (luật đang có).
- Speaking: phải đồng ý cho giáo viên nghe bản ghi.

## Bối cảnh trong code

- Trả lượt: `L/.../EssaySubmissionFlow` (38-39 `QUOTA_RELEASE_CODES`). `GRADING_ABANDONED` do SQL
  `failUnfinishedGrading` đặt (`JdbcWritingSubmissionRepository` 175-180), nên **thêm mã vào danh sách không có tác dụng**.
  `SpeakingGradingJob` (~338) trả lượt bằng `finally { if (!graded) ... }`.
- `JdbcWritingSubmissionRepository.update` (186-199) là CAS, không ghi `point_cost`.
- Speaking update SQL (228-232) không ghi `grading_mode`, `point_cost`; ràng buộc ở V73.
- `SpeakingExaminerReviewUseCase`: chỉ nhận `UPLOADING`/`AWAITING_EXAMINER`, bắt `examinerId`, trừ credit (dòng 91), rubric
  `content.getActiveRubric("SPEAKING")` (dòng 79).
- Writing `HumanReviewUseCase`: `request()` chỉ nhận `GRADED`/`AWAITING_EXAMINER`; rubric (138-140); `requestId(id) =
  nameUUID("human-review:" + id)`; `createWithRetry` (203-210); `refused` (213-216).
- `RestHumanReviewClient` dùng bearer của người gọi → không đối soát được bằng job nền.
- `requireGraderAvailable()` chạy trước khi lưu bài: `SubmitFreeWritingUseCase:67`, `SubmitLessonEssayUseCase:123`,
  `SubmitPracticeEssayUseCase:83`. `restart()`: 129, 239, 160 tương ứng.
- `SubmitPracticeEssayUseCase` (135-137) từ chối AI khi bài đang `AWAITING_EXAMINER`.
- `SubmitLessonEssayToExaminerUseCase.markDone` (120-125).
- Dọn ghi âm Learning: `JdbcSpeakingSubmissionRepository.findExpiredBefore` (152-157, gia hạn 30 ngày cho examiner, dòng 39).
- `ApplyHumanReviewResultUseCase` (dòng 174) đọc rubric ACTIVE lúc áp kết quả.

## Architecture

- Config: `learning.examiner-fallback.daily-limit: 2`, `premium-daily-limit: 4` (config-repo). Ngày tính theo múi giờ hạn mức
  Writing đang dùng. Hỏi Premium ngoài transaction; hỏi lỗi thì tính như Free.
- Migration: bảng `examiner_fallback_sends(user_id, submission_id UNIQUE, skill, sent_day, created_at)`.
- Một use case cho mỗi loại:
  1. Transaction 1 (mở bằng khóa user): kiểm quyền sở hữu và mã; đếm giới hạn; thêm dòng giữ lượt; chuyển trạng thái
     (Writing `FAILED → AWAITING_EXAMINER`, `point_cost = 0`; Speaking `NEEDS_EXAMINER → AWAITING_EXAMINER`,
     `grading_mode = EXAMINER`, `point_cost = 0`). Sửa cả câu SQL update để ghi các cột này.
  2. Ngoài transaction: gọi Assessment với `systemReason = LLM_FAILED`, cùng `requestId` ổn định như đường trả credit.
  3. Transaction 2: lưu dòng yêu cầu review, bài viết bài học thì `markDone`.
  - Assessment **từ chối** rõ ràng: trả trạng thái, xóa dòng giữ lượt.
  - **Không biết** kết quả (timeout, 5xx): giữ nguyên; gọi lại cùng endpoint làm tiếp (requestId giống nên không trùng).
  - `examinerFallbackAvailable` cũng true cho bài `AWAITING_EXAMINER` có dòng giữ lượt mà chưa có review.
- Rubric: đọc rubric đang dùng; đọc lỗi (đúng nguyên nhân `RUBRIC_UNAVAILABLE`) thì gửi rubric thay thế
  `{"code":"IELTS_<task>","version":1,"criteria":[]}`.
- Dùng chung phần dựng bài gửi với đường trả credit (nên bài dài có sẵn `taskPoints` của phase 8, bài ngắn có checklist).
- Route (tier rate limit `ai` trong `config-repo/api-gateway.yaml`):
  - `POST /api/learning/writing-submissions/{id}/examiner-fallback` (không body)
  - `POST /api/learning/speaking-practice/submissions/{submissionId}/examiner-fallback` body `{"consent": true}`
  - Response: trạng thái bài + `remainingToday`.
  - Lỗi: 429 `EXAMINER_FALLBACK_LIMIT` "Hôm nay bạn đã gửi hết {n} bài miễn phí cho giáo viên. Bạn thử chấm lại bằng AI hoặc
    gửi vào ngày mai."; 409 `EXAMINER_FALLBACK_NOT_ALLOWED` "Bài này không gửi giáo viên chấm miễn phí được."; 422
    `CONSENT_REQUIRED`; 503 "Chưa gửi được bài cho giáo viên. Bạn thử lại sau."
- Mọi response đọc bài nộp Writing/Speaking (trang kết quả, `latest` của khối viết, essay trong bộ luyện, viết tự do) thêm
  `examinerFallbackAvailable` (tính từ DB, **không** hỏi Premium khi đọc).
- AI chưa cấu hình: lưu bài `FAILED` mã `LLM_UNAVAILABLE` trước, rồi trả 503 kèm `details.submissionId`.
- Trả lượt AI: trong `EssaySubmissionFlow.grade` dùng `finally { if (!graded) releaseQuota }`; không trả riêng cho
  `GRADING_ABANDONED`. Test không trả hai lần.
- Dọn ghi âm Learning không xóa bản ghi của bài hệ thống gửi còn `AWAITING_EXAMINER`.
- Kết quả giáo viên về đi qua `ApplyHumanReviewResultUseCase` như bài trả credit; phải chạy được cả khi Learning chưa kịp lưu
  dòng yêu cầu review.

## Frontend

Nút chỉ hiện khi `examinerFallbackAvailable`. "Thử lại" là nút chính, "Gửi giáo viên chấm" là nút phụ.

- `FE/learning-path/components/LessonWritingBlock.tsx`, `lib/lessonWriting.ts`, `api/lessonWritingApi.ts`: hai nút ở bài lỗi;
  gửi xong chuyển sang trạng thái chờ giáo viên đã có.
- `components/PracticeEssays.tsx`, `usePracticeEssayGradeChoice.tsx`, `PracticeSpeaking.tsx`: hai nút; **hộp xác nhận** trước
  khi gửi trong bộ luyện: "Gửi bài này cho giáo viên? Bạn sẽ không nhờ AI chấm lại được và chỉ nộp được bộ luyện khi giáo viên
  chấm xong. Việc chấm có thể mất vài ngày."
- `practice/writing/WritingResultPage.tsx`, `practice/speaking/SpeakingSubmissionResultPage.tsx`: hai nút; ngoài bộ luyện, hộp
  xác nhận: "Gửi bài này cho giáo viên? Việc chấm có thể mất vài ngày."
- Speaking (mọi chỗ): hộp xác nhận có ô tích "Tôi đồng ý để giáo viên nghe bản ghi giọng nói của mình để chấm bài." chưa tích
  thì nút gửi khóa.
- `practice/history/submissionHistoryView.ts` (dòng 57): `NEEDS_EXAMINER` đang hiện "Chờ giáo viên chấm" dù chưa gửi ai →
  "Chưa chấm được"; chỉ `AWAITING_EXAMINER` mới là "Chờ giáo viên chấm".
- Gửi xong báo "Đã gửi giáo viên. Hôm nay còn {remainingToday} lượt miễn phí." Lỗi: hiện message của backend.
- Bài ôn viết ngắn (`WritingReviewFlow.tsx`): không đổi.
- Đủ trạng thái đang gửi (khóa nút), lỗi; hộp thoại dùng shadcn.

## Related Code Files

- Create: use case gửi (Writing, Speaking), endpoint, migration
- Modify: `EssaySubmissionFlow`, ba `Submit*UseCase`, `SpeakingExaminerReviewUseCase` / `HumanReviewUseCase` (tách phần dựng
  bài dùng chung), aggregate và repository của hai loại bài, `HumanReviewClient`, `RestHumanReviewClient`, DTO response
- Modify: `config-repo/{learning-service,api-gateway}.yaml`, `docs/contracts/{human-review-v1,lesson-writing-v1}.md`,
  `AGENTS.md` §3.8 (câu về quota)

## Implementation Steps

1. Chạy test hiện có của writing, speaking, human review để lấy mốc xanh.
2. Viết test:
   - Mỗi mã gửi được thì gửi được; mỗi mã không gửi thì 409 (test tham số).
   - Free: bài thứ 3 trong ngày 429; Premium: bài thứ 5; sang ngày mới gửi được; request đồng thời không vượt giới hạn.
   - Gọi lại cùng bài: kết quả cũ, không thêm lượt.
   - Assessment từ chối: trả lượt, gửi lại được. Timeout: giữ, gọi lại hoàn tất, một bài duy nhất.
   - Bài người khác, bài đã chấm, bài ôn: bị từ chối. Speaking thiếu đồng ý: 422.
   - Bài học: gửi thành công thì phần viết xong; Assessment lỗi thì chưa.
   - AI chưa cấu hình: bài lưu `FAILED`, response có `submissionId`, không trừ gì.
   - Chấm không ra điểm: lượt AI được trả đúng một lần (từng đường, gồm bài bị bỏ dở).
   - Kết quả giáo viên về khi chưa có dòng yêu cầu review: vẫn áp.
3. Migration, use case, API, config.
4. Web, contract.

## Success Criteria

- [ ] Kịch bản gửi bài trong `plan.md` chạy tay đạt; số dư point, credit không đổi.
- [ ] "Thử lại" giữ nguyên bản nháp như hiện nay.

## Risk Assessment

- Hai kết quả cho một đề (thử lại rồi gửi): luật đếm bài viết chỉ tính một; thêm test.
- Bản ghi còn trên trình duyệt khi lỗi trước lúc tải lên: nút chỉ hiện khi server đã có đủ bản ghi.
