---
phase: 9
title: "Phí point, hết hạn 4 ngày, tự hủy, trả bài về lỗi, viết tự do không KP"
status: completed
priority: P1
dependencies: [1, 6, 7, 8]
---

# Phase 9: Phí point khi gửi giáo viên, hết hạn 4 ngày của hàng chung, tự hủy, trả bài về lỗi

Plan tổng cho Codex. Ngày chốt: 2026-12-10. Người đọc không có ngữ cảnh cuộc trò chuyện: mọi quyết định cần thiết nằm
trong file này. Phase này **thay** phần "miễn phí" của phase 6 và câu "Không tự hủy bài" của phase 7 (hai file đó giữ
nguyên làm lịch sử; chỗ nào mâu thuẫn thì phase này đúng).

Quy ước đường dẫn: `L/` = `services/learning-service/src/main/java/com/ieltspath/learning/`,
`A/` = `services/assessment-service/src/main/java/com/ieltspath/assessment/`,
`N/` = `services/notification-service/src/main/java/com/ieltspath/notification/`,
`FE/` = `frontend/src/` (repo frontend ở thư mục anh em của `backend`).

## 1. Quyết định của người dùng (không đảo ngược)

| # | Quyết định |
|---|---|
| D1 | AI chấm lỗi kỹ thuật, học viên bấm **Gửi giáo viên chấm** thì **mất point** bằng đúng số point một lần AI chấm bài đó sẽ trừ (Premium: 0). **Không trừ lượt chấm người** (human-grading credit). |
| D2 | Hạn mức gửi 2 bài/ngày (Premium 4), chung Writing và Speaking, **giữ nguyên**. Hạn mức đếm theo ngày gửi và **không được trả lại** khi bài bị đóng hay hủy (đã hoàn point là đủ). |
| D3 | Bài gửi vào hàng chung mà **không giáo viên nào chấm xong sau 96 giờ (4 ngày) kể từ lúc gửi** thì hệ thống tự đóng, thông báo học viên, **hoàn point**. 96 giờ là cấu hình. |
| D4 | Giáo viên đã chấm xong thì **không hoàn** point. |
| D5 | Bài đang có giáo viên nhận và viết nháp dở mà quá hạn vẫn bị đóng, nháp bị bỏ (giống bài tự chọn giáo viên). |
| D6 | Học viên có **nút tự hủy** trước 4 ngày: hoàn point ngay. Hủy rồi vẫn tính một lượt trong hạn mức ngày. |
| D7 | Sau khi bài bị đóng (hết hạn hoặc tự hủy), bài nộp **quay về trạng thái lỗi** như trước khi gửi giáo viên (Writing `FAILED`, Speaking `NEEDS_EXAMINER`) để học viên **thử lại bằng AI hoặc gửi giáo viên lần nữa** (phương án A). |
| D8 | Bản ghi âm Speaking của bài hàng chung được giữ khi chờ giáo viên; sau khi bài đóng, giữ thêm **96 giờ** (hoặc tới mốc dọn 90 ngày thường nếu muộn hơn) để học viên gửi lại, rồi dọn như bình thường (3.4). |
| D9 | Viết tự do (Luyện tập 4 kỹ năng, không dính mastery) do giáo viên chấm: **không gửi KP của đề** (`taskPoints`). Giáo viên chỉ chấm 4 tiêu chí band + nhận xét. Bài của course, lesson, bộ luyện vẫn đánh từng KP như cũ. |
| D10 | Luật cũ của bài **tự chọn giáo viên** (nhắc 36 giờ, trễ 48 giờ, chờ thêm 48 giờ, hoàn lượt chấm người) **không đổi**. Bài thi, thi thử không đổi. |

Khái niệm "hàng chung" (pool) trong code: `SystemReviewSql.belongsToPool("j")` =
`grading_mode='HUMAN' AND human_review_submission_id IS NOT NULL AND requested_examiner_id IS NULL AND reason IN
('LLM_FAILED','LLM_QUOTA','LLM_NOT_CONFIGURED','COURSE_GATE_POLICY')`. **Đính chính (Codex kiểm 2026-12-10):** điều kiện này
**không** loại được bài thi và thi thử: `SystemExaminerReviews` cũng tạo review nguồn `TEST`/`MOCK` có
`human_review_submission_id`. Vì vậy mọi điều kiện đóng/hủy mới phải **thêm giới hạn nguồn `LESSON`/`PRACTICE`**
(`human_review_submissions.source`), để bài thi và thi thử không bao giờ bị đóng hay hoàn point bởi phase này.

## 2. Đã làm sẵn trong working tree (chưa commit): chỉ giữ và rà lại

Phí point khi gửi (D1, D2), Learning:

- `L/application/shared/service/ExaminerFallbackFee.java` (mới): `charge(user, submissionId, cost)` trừ qua
  `AccessClient.debit(user, cost, "EXAMINER_FALLBACK", submissionId, "examiner-fallback:" + submissionId, ...)` ngoài transaction
  và khóa, trả mã giao dịch (null khi cost <= 0). Thiếu point: `402 INSUFFICIENT_POINTS`; Access không phản hồi:
  `503 PAYMENT_UNAVAILABLE` và giữ chỗ (gọi lại thì trừ idempotent). `refund(user, submissionId, ledgerEntryId, cost)` xếp một
  `reward_grants` lý do `AI_GRADING_REFUND`, khóa theo bài nộp, đúng cách `RefundMockExamFeeUseCase` làm.
- `WritingExaminerFallbackUseCase`, `SpeakingExaminerFallbackUseCase`: giữ chỗ → trừ point → gọi Assessment tạo yêu cầu.
  Assessment **từ chối hẳn** thì trả bài về trạng thái cũ, nhả chỗ, hoàn point (`release`). Không đủ point thì trả bài về
  trạng thái cũ và nhả chỗ.
- `ExaminerFallbackQuota`, `WritingSubmission`, `SpeakingSubmission`: câu lỗi bỏ chữ "miễn phí".
- Test `ExaminerFallbackIntegrationTest` (33 test cùng lớp kiểm kiến trúc xanh).
- Tài liệu: `docs/contracts/human-review-v1.md` (mục "Examiner fallback after an AI failure"), `lesson-writing-v1.md`,
  `speaking-practice-grading-v1.md`.
- Frontend: `FE/features/practice/ExaminerFallbackActions.tsx`, `FE/features/practice/writing/GradeFailedDialog.tsx` và test.

Chưa làm gì ở Assessment, Notification, Access cho phase này.

## 3. Việc cần làm

### 3.1 Assessment: đóng bài hàng chung quá 96 giờ (D3, D5, D10)

- `A/application/port/GradingExpiryStore`: thêm `claimPoolToCancel(Instant sentBefore, int limit)`.
- `A/infrastructure/persistence/adapter/JdbcGradingExpiryStore`: lấy job thỏa `SystemReviewSql.belongsToPool("j")` và
  `j.status IN ('QUEUED','PROCESSING') AND j.created_at <= :before`, join `human_review_submissions h` để lấy
  `h.source_submission_id`, `FOR UPDATE OF j SKIP LOCKED`, sắp theo `created_at`. `cancel(...)` hiện lọc theo điều kiện "đang có
  giáo viên được chọn" (`requested_examiner_id IS NOT NULL`): nới để đóng được job hàng chung (id đã khóa ở bước claim; chỉ
  còn lọc trạng thái, `grading_mode='HUMAN'`, không phải `QA_SAMPLE`).
- `A/application/usecase/ExpireUngradedReviewsUseCase`: gom `claimToCancel` (cũ) và `claimPoolToCancel(now - 96h)`, đóng, bỏ
  nháp, ghi outbox `GradingExpiryV1` cho từng job trong cùng transaction như hiện tại. Cấu hình
  `assessment.grading-pool.expiry-hours` mặc định 96 trong `infra/config-server/config-repo/assessment-service.yaml`.
- `GradingExpiryV1.examinerId` là null với job hàng chung (record cho phép null; không đổi hình dạng event).
- Cả `claimPoolToCancel` lẫn nhánh `cancel` mới (3.2) **phải lọc `h.source IN ('LESSON','PRACTICE')`**, vì `belongsToPool` một mình
  vẫn gồm review nguồn `TEST`/`MOCK` (xem mục 1).
- Test mới (giữ nguyên test cũ `SystemHumanReviewIntegrationTest.reminderAndExpiryJobsIgnoreThePoolAndDashboardCountsItsHolder`
  vì nó chỉ gọi `claimToCancel` cũ): 95 giờ không đóng, 97 giờ đóng và có đúng một event; job đang được giáo viên giữ kèm nháp
  vẫn đóng và nháp bị xóa; hai instance chạy cùng lúc không đóng đôi; `QA_SAMPLE` không đụng; review nguồn `TEST` và `MOCK`
  (kể cả loại có `human_review_submission_id`) và job của bài thi quá hạn không đụng.

### 3.2 Assessment: học viên tự hủy bài hàng chung (D6)

Hiện `ExaminerAssignmentService.cancel(learnerId, jobId)` (`A/application/service/ExaminerAssignmentService.java`) chỉ cho hủy
job **có giáo viên được chọn, đã trễ và hết lượt đổi**; `ExaminerAssignmentPolicy.canCancel(state, changes)` tính cờ `canCancel`
của `MyJobView` theo luật đó. Việc cần làm:

- Job thuộc pool (không có giáo viên được chọn, `systemSent`), còn mở (`QUEUED`/`PROCESSING`), của đúng học viên: **được hủy bất
  cứ lúc nào**, không đòi trễ hay hết lượt đổi. Đã `COMPLETED`: `409` "Bài nộp này đã được chấm xong." (như hiện tại). Đã
  `CANCELLED`: trả thành công không làm gì (idempotent, như hiện tại).
- `MyJobView.canCancel` trả true cho job pool đang mở để frontend hiện nút.
- Hủy đóng job qua `store.cancel(...)` (đã bỏ nháp). **Không phát `GradingExpiryV1`**: sự kiện đó báo "tự hủy do quá hạn"
  và Notification sẽ gửi sai nội dung. Việc hoàn point do Learning làm đồng bộ (3.4).
- Test: hủy job pool khi chưa ai nhận; khi giáo viên đang giữ nháp (nháp mất); sau khi chấm xong (409); hủy lặp (idempotent);
  học viên khác không hủy được (404 như hiện tại); không đổi hành vi bài tự chọn giáo viên.

### 3.3 Learning: nhận event hết hạn, hoàn point, trả bài về lỗi (D3, D4, D7)

Dữ liệu cần thêm. Migration mới `V85__examiner_fallback_ledger.sql` (không sửa `V84`; mới nhất hiện là V84). Bảng hiện tại:
`examiner_fallback_sends(submission_id PK, user_id, skill, sent_day, original_point_cost, created_at)`. Mỗi **lần gửi** phải là
một dòng riêng để hạn mức ngày đếm đúng cả khi gửi lại cùng một bài (D7 cho gửi lại). Đề xuất (Codex được chọn cách nhỏ hơn nếu
vẫn thỏa các ràng buộc ở cuối mục):

- Thêm cột `generation int NOT NULL DEFAULT 1`, `ledger_entry_id uuid` (mã giao dịch trừ point, null nếu cost 0),
  `closed_at timestamptz`; đổi khóa chính thành `(submission_id, generation)`; `find(submissionId)` trả **thế hệ mới nhất**;
  `count(user, sent_day)` đếm mọi dòng (mọi thế hệ).
- `ExaminerFallbackRepository`/`JdbcExaminerFallbackRepository`: thêm `recordLedger`, `close`, lấy thế hệ mới nhất, chèn thế hệ
  kế tiếp.

Ràng buộc bắt buộc bất kể cách cài:

1. Khóa trừ point theo `(bài, thế hệ)`: thế hệ 1 giữ `examiner-fallback:{submissionId}` (đã có), thế hệ n>=2 dùng
   `examiner-fallback:{submissionId}:{n}`. Khóa grant hoàn point cũng theo `(bài, thế hệ)` (hiện `ExaminerFallbackFee.refund` khóa
   theo bài: đổi để hai thế hệ không dùng chung khóa).
2. Mã yêu cầu tạo review ở Assessment theo thế hệ: thế hệ 1 giữ `HumanReviewUseCase.requestId(submissionId)`
   (`nameUUIDFromBytes("human-review:" + id)`); thế hệ n>=2 thêm `":" + n` vào chuỗi. Nếu không, Assessment trả lại yêu cầu **đã
   đóng** của lần gửi trước (hiện tượng đã quan sát: `requestId` ổn định).
3. Bảng ánh xạ bài nộp → yêu cầu (`human_review_requests` cho Writing, khóa chính `submission_id`, đã có `closed_at` từ V80;
   `speaking_human_review_requests` cho Speaking, khóa chính `submission_id`, `review_submission_id` UNIQUE): khi bài hàng chung
   bị đóng thì **xóa dòng ánh xạ** (hoặc thay dòng khi gửi lại) để lần gửi sau chèn được dòng mới. Đây chỉ áp dụng cho yêu cầu
   sinh từ gửi-sau-lỗi (có dòng trong `examiner_fallback_sends`); bài tự chọn giáo viên giữ nguyên (đóng thì
   `REVIEW_CANCELLED`, viết lại như bài mới).
4. Lỗi thế hệ cũ không được ghi đè kết quả thế hệ mới: event hết hạn mang `gradingJobId`/`submissionId`; use case phải so
   `review_submission_id` của event với dòng ánh xạ hiện tại (nếu event của thế hệ cũ đến muộn thì bỏ qua, không hoàn đôi, không
   đổi trạng thái bài).

Use case đóng bài (một use case dùng chung cho hết hạn và tự hủy; ví dụ `CloseExaminerFallbackUseCase`, cạnh
`RevokeExaminerReviewUseCase`), chạy trong **một transaction dưới khóa học viên**, **không gọi HTTP bên trong**:

1. Tìm dòng gửi mới nhất của bài; không có (bài tự chọn giáo viên) thì **không làm gì** ngoài đường cũ.
2. Idempotent: dòng đã `closed_at` thì thoát.
3. Hoàn point: `ledger_entry_id != null` và `original_point_cost > 0` thì `ExaminerFallbackFee.refund(...)`. `ledger_entry_id` null
   (Premium, hoặc cửa sổ hẹp giữa trừ và ghi): không hoàn, log `submissionId` mức warn.
4. Đánh dấu `closed_at`, xóa dòng ánh xạ yêu cầu.
5. Trả bài về trạng thái lỗi bằng method sẵn có của aggregate: Writing `WritingSubmission.refuseExaminerFallback(originalPointCost)`
   (về `FAILED`, giữ `failureCode`, khôi phục `pointCost`); Speaking `SpeakingSubmission.refuseExaminerFallback(cost, Instant)` (về
   `NEEDS_EXAMINER`). Nếu bài đã `COMPLETED` (giáo viên chấm xong trước khi đóng) thì **không** đổi trạng thái và không hoàn (D4).
6. Với Writing: sau khi các bước trên commit, gọi `RevokeExaminerReviewUseCase.execute` như hiện tại để thu hồi khối viết của bài
   học. Speaking **không cần thu hồi**: Codex đã kiểm, Speaking trong bài học không được tính xong chỉ vì gửi giáo viên (Practice
   vẫn đòi có kết quả chấm).

Chỗ gọi:

- `L/infrastructure/messaging/GradingExpiryListener` hiện bỏ qua mọi event không phải `WRITING`. Đổi: với **mọi** skill (Writing,
  Speaking) gọi use case đóng bài ở trên; với bài tự chọn giáo viên đi đường cũ.
- Tự hủy (D6): đường `POST /api/learning/examiner-reviews/{reviewSubmissionId}/cancel` (`ExaminerReviewController`) vào
  `HumanReviewUseCase.cancel` làm `client.cancelReview`, `client.refundCredit(submissionId)` (hoàn **lượt chấm người**),
  `revocation.execute`. Thêm nhánh: nếu bài có dòng gửi-sau-lỗi và review khớp thế hệ hiện tại thì (a) `client.cancelReview`
  (Assessment đóng job pool, mục 3.2), (b) **không** `refundCredit`, (c) chạy use case đóng bài ở trên (hoàn point, về lỗi).
  Thứ tự và lặp lại phải an toàn: sau lỗi giữa chừng, học viên bấm lại thì mỗi bước đã làm không lặp (Assessment hủy idempotent,
  hoàn point idempotent theo khóa grant, trả trạng thái idempotent). Speaking: tìm controller/use case hủy tương ứng
  (`SpeakingExaminerReviewUseCase`); nếu chưa có đường hủy cho Speaking thì thêm đường tương đương, cùng contract.
- Gửi lại sau khi đóng: `WritingExaminerFallbackUseCase`/`SpeakingExaminerFallbackUseCase` chèn thế hệ n+1, trừ point theo khóa
  thế hệ, tạo review với mã yêu cầu thế hệ, đếm hạn mức ngày như một lượt gửi mới. `canRequestExaminerFallback` (các mã lỗi
  `LLM_UNAVAILABLE`, `AI_BUSY`, `INVALID_GRADE`, `INVALID_PROMPT`, `RUBRIC_UNAVAILABLE`, `PROMPT_VERSION_UNAVAILABLE`, `ABANDONED`)
  đã đúng nhờ `failureCode` được giữ.
- Thử lại bằng AI sau khi đóng: bài ở `FAILED` đi đường "Thử lại" hiện có; **kiểm** bộ luyện (Practice) không còn bị khóa bởi
  `AWAITING_EXAMINER` (`SubmitPracticeEssayUseCase`, `PracticeAnswerSources`, `PracticeAttemptViewAssembler`) và viết tự do
  (`SubmitFreeWritingUseCase`) cũng dùng được.

### 3.4 Speaking: dọn bản ghi âm sau khi đóng (D8)

Hiện trạng (Codex kiểm, `JdbcSpeakingSubmissionRepository` quanh dòng 152): ghi âm bị dọn sau **90 ngày kể từ lúc tạo bài**;
việc giữ ghi âm chỉ áp dụng khi bài ở `AWAITING_EXAMINER`. Bài về `NEEDS_EXAMINER` mà đã quá 90 ngày thì bị xóa ở lượt dọn kế
tiếp (ví dụ gửi lúc bài 88 ngày, hết hạn ở ngày 92: học viên không còn gửi lại được).

**Quyết định (2026-12-10):** sau mỗi lần đóng (hết hạn hoặc hủy), ghi âm được giữ tới
`GREATEST(created_at + 90 ngày, closed_at + 96 giờ)`; bài không sát mốc 90 ngày không bị ảnh hưởng. Cần lưu mốc đóng
(`closed_at` của dòng gửi ở V85, mục 3.3) và điều kiện dọn đọc mốc đó; mỗi lần đóng thế hệ sau lại kéo hạn theo thế hệ mới nhất.
Trong lúc chờ giáo viên (`AWAITING_EXAMINER`) vẫn giữ như hiện nay. Khi bài hết hạn giữ mà ghi âm đã mất thì
`canRequestExaminerFallback` phải trả false (Speaking yêu cầu mọi ghi âm đã tải lên), học viên thấy bài như bài lỗi thường
(chỉ ghi âm lại). Hạn 96 giờ là cấu hình. Test: bài 88 ngày gửi rồi đóng ở ngày 92 vẫn còn ghi âm tới `closed_at + 96 giờ`
rồi mới bị dọn; bài 10 ngày không đổi hạn 90 ngày; bài đang `AWAITING_EXAMINER` không bị dọn; ghi âm đã dọn thì không gửi lại
được và không lỗi 500.

### 3.5 Access

Không đổi code. Consumer `access.grading-expiry-refund.v1` hoàn **lượt chấm người** theo `submissionId` và ack khi bài chưa từng
trừ lượt. Test: event có `examinerId` null và `submissionId` chưa từng trừ lượt được ack (không vào DLQ, không hoàn nhầm).

### 3.6 Notification

- `N/application/RecordGradingExpiryUseCase`: bỏ điều kiện bắt buộc `examinerId`; `actorId` = `examinerId` nếu có, không thì
  `learnerId` (cột `actor_id` NOT NULL; các thông báo hệ thống khác cũng lấy học viên làm actor). Sửa
  `RecordGradingExpiryUseCaseTest`. `N/infrastructure/GradingExpiryListener.push` dùng `Map.of` nên actor phải khác null như trên.

### 3.7 Viết tự do không gửi KP của đề (D9)

Đã kiểm: Assessment (`HumanReviewService.requireTaskPointItems`, `orderedTaskPoints`) và trang chấm của giáo viên
(`FE/features/examiner/grading/pages/WritingGradingPage.tsx`: `taskItems.length > 0 ? ... : null`, payload bỏ `taskPoints` khi
rỗng) **đã chạy đúng khi không có `taskPoints`**; `ApplyHumanReviewResultUseCase.taskPoints(...)` trả `Map.of()` khi `marks == null`
và nhánh `essay.isFree()` chỉ ghi kết quả học, không đụng mastery. Việc còn lại **chỉ ở Learning**:

- `L/application/writing/usecase/HumanReviewUseCase.prepare(...)`: nhánh bài dài đang luôn tính
  `taskPoints = EssayKnowledgeJudge.taskPoints(...)`. Với `essay.isFree()` thì **không tính và không gửi** (danh sách rỗng, được
  serialize thành "không có", **không bao giờ** gửi mảng rỗng vì Assessment từ chối mảng rỗng). Bài course/lesson/bộ luyện giữ
  nguyên.
- `prepare` hiện gán nguồn `"LESSON"` nếu có `blockId`, ngược lại `"PRACTICE"`: không thay đổi gì (Assessment chấp nhận cả hai).
- Kiểm kết quả học viên nhận (`WritingResultPage`, `ExaminerResult`, `ExaminerChecklistResult`): viết tự do do giáo viên chấm
  không hiện khối "KP của đề" khi không có `taskPoints` (đối chiếu ảnh chụp màn hình có hai danh sách "KP của đề" và "Cần ôn" của
  bài tự do do AI chấm: bài giáo viên chấm chỉ còn nhận xét theo 4 tiêu chí; "Cần ôn" suy từ mã lỗi/tiêu chí nếu hiện có thì giữ).
- Test: gửi giáo viên một essay viết tự do dài (Task 2) có `questionId` gắn KP → request tới Assessment **không có**
  `promptSnapshot.taskPoints`; giáo viên hoàn tất chỉ với 4 tiêu chí; `ApplyHumanReviewResultUseCase` ghi `recordOutcome` không
  lỗi, mastery không đổi. Essay lesson cùng đề vẫn gửi `taskPoints` như cũ.

### 3.8 Frontend (chỉ typecheck và eslint; không chạy bộ test, theo quy ước dự án)

- `FE/features/community/lib/notificationView.ts` (`GRADING_CANCELLED`): đổi sang câu chung, ví dụ "Yêu cầu chấm bài đã tự hủy vì
  chưa có giáo viên chấm. Phí chấm bài (điểm hoặc lượt chấm) đã được hoàn lại cho bạn." Sửa test cùng tên.
- `FE/features/practice/writing/GradingJobPage.tsx`: job `CANCELLED` + `autoCancelled` + không có `examinerId` (bài hàng chung) dùng
  câu riêng: "Bài này quá 4 ngày chưa có giáo viên chấm nên đã tự đóng. Điểm bạn đã dùng đã được hoàn lại; bạn có thể chấm lại bằng
  AI hoặc gửi giáo viên lần nữa." (`AUTO_CANCELLED_TEXT` hiện tại nói về 48 giờ sau thông báo trễ, chỉ đúng cho bài tự chọn giáo viên).
- Trang chờ giáo viên (`FE/features/practice/writing/ExaminerResult.tsx` phần `Waiting`,
  `FE/features/practice/speaking/SpeakingExaminerResult.tsx`): khi bài ở hàng chung thêm dòng "Nếu sau 4 ngày chưa có giáo viên
  chấm, bài tự đóng và bạn được hoàn điểm." và **nút "Hủy chờ"** (hộp xác nhận: "Hủy chờ giáo viên? Bạn được hoàn điểm và bài
  quay về trạng thái lỗi để chấm lại bằng AI hoặc gửi lại."). Nút gọi API hủy hiện có
  (`FE/features/practice/writing/gradingJobApi.ts`: `POST /api/learning/examiner-reviews/{id}/cancel`); thành công thì toast
  "Đã hủy chờ giáo viên. Điểm đã được hoàn lại." và tải lại bài (đã về `FAILED`, hiện lại hai nút "Thử lại" và "Gửi giáo viên
  chấm" như trước). `LateExaminerNotice.tsx` đang nói "hủy yêu cầu và nhận lại **lượt chấm**": chỉ đúng cho bài tự chọn giáo viên,
  giữ nguyên và không dùng cho bài hàng chung.
- Quy ước giao diện: lỗi backend hiện bằng toast, không thêm chữ giải thích dưới ô/tiêu đề ngoài các câu ở trên; câu tiếng Việt
  có dấu. Sau khi sửa chạy `graphify update .` trong thư mục frontend.

### 3.9 Tài liệu

- `docs/contracts/grading-expiry-v1.md`: thêm mục bài hàng chung (96 giờ, không có thông báo trễ, `examinerId` null, Learning hoàn
  point và trả bài về lỗi, Access không hoàn gì); sửa các câu "Only jobs with a `reviewSubmissionId`" và câu về bài thi cho đúng.
- `docs/contracts/human-review-v1.md`: câu "Once the review exists the points are not refunded, whoever grades it" đổi thành "không
  hoàn khi có giáo viên chấm; hoàn khi hết hạn 96 giờ hoặc học viên tự hủy mà chưa ai chấm"; mô tả nút hủy, thế hệ gửi, bài về
  trạng thái lỗi; ghi viết tự do không gửi `taskPoints`.
- `docs/contracts/speaking-practice-grading-v1.md`, `lesson-writing-v1.md`: cập nhật theo (đóng bài, về lỗi, ghi âm).
- `AGENTS.md` §3.8 câu "Gửi giáo viên miễn phí sau lỗi hệ thống dùng hạn mức chung... không trừ point hay credit" đã lỗi thời: đổi
  thành "mất point bằng một lần AI chấm (Premium không mất), không trừ credit; hoàn point khi hết hạn 96 giờ hoặc học viên hủy
  mà chưa ai chấm"; thêm dòng ngày cập nhật. `infra/config-server`/`docs/system-architecture.md`: ghi cấu hình
  `assessment.grading-pool.expiry-hours` và dòng scheduler mới nếu bảng "Scheduler và nhiều instance" cần.
- `plan.md` dòng 3 và dòng 64, phase 6 dòng 13/76/77/103, phase 7 dòng 14 đang nói "miễn phí" và "không tự hủy": thêm một dòng
  trỏ tới phase này, **không** xóa lịch sử.

## 4. Thứ tự làm và triển khai

1. Assessment trước (3.1, 3.2) vì Learning cần job pool đóng được và `canCancel`.
2. Learning (V85, 3.3, 3.4, 3.7), rồi Notification (3.6), rồi frontend (3.8), cuối cùng tài liệu (3.9).
3. Triển khai Learning **trước** Assessment bật đóng pool (nếu không, event hết hạn của bài hàng chung vào Learning bản cũ sẽ bị
   bỏ qua vì chỉ xử lý `WRITING`: học viên bị đóng bài mà không được hoàn point). Ghi vào contract.

## 5. Kiểm chứng

- `mvn -q -pl services/assessment-service -am test`, `services/learning-service`, `services/notification-service`, và
  `-Dtest=ArchitectureTest -Dsurefire.failIfNoSpecifiedTests=false` cho từng service. Testcontainers cần Docker.
- Test tích hợp xuyên suốt (Learning, Access/Assessment giả): AI lỗi → gửi → mất point → 96 giờ → event → hoàn point một lần,
  bài về `FAILED`, hạn mức hôm nay không đổi → gửi lại (thế hệ 2, mã yêu cầu mới, trừ point mới) → giáo viên chấm → không hoàn.
- Test thế hệ: event hết hạn thế hệ 1 đến muộn khi đã gửi thế hệ 2 không đổi gì.
- Test tự hủy: hủy trước hạn → hoàn point một lần, bấm lại không hoàn đôi, bài về lỗi, không phát `GradingExpiryV1`.
- Bài tự chọn giáo viên, bài thi, thi thử: test hiện có vẫn xanh.

## Success Criteria

- [x] AI lỗi, gửi giáo viên: mất đúng số point, Premium không mất, không đụng lượt chấm người; hạn mức 2/4 bài mỗi ngày không đổi.
- [x] Bài hàng chung 95 giờ chưa đóng, 97 giờ đóng; học viên được hoàn point đúng một lần và nhận thông báo; giao lặp event không
  hoàn đôi; giáo viên đã chấm xong thì không hoàn.
- [x] Học viên bấm "Hủy chờ" trước hạn: hoàn point một lần, bài về trạng thái lỗi, hạn mức ngày không được trả.
- [x] Sau đóng (hết hạn hoặc hủy) học viên chấm lại bằng AI hoặc gửi giáo viên lần nữa được, bộ luyện không bị kẹt.
- [x] Ghi âm Speaking của bài đã đóng không còn bị giữ vô thời hạn.
- [x] Essay viết tự do giáo viên chấm không có khối KP của đề; essay lesson/bộ luyện giữ KP như cũ.
- [x] Bài tự chọn giáo viên, bài thi, thi thử không đổi hành vi.
- [x] Tài liệu hợp đồng, `AGENTS.md` §3.8 và `plan.md` khớp.

## Kết quả triển khai — 2026-12-10

Đã hoàn tất 3.1–3.9 theo thứ tự mục 4. [Báo cáo](./reports/pool-expiry-verification.md) ghi danh sách file theo service,
quyết định thế hệ gửi, các lượt test xanh/đỏ/skip và giới hạn kiểm chứng. Lượt đầy đủ cuối: Assessment 721 xanh,
Learning 2.692 xanh/2 skip Azure, Notification 240 xanh; không failure/error. ArchitectureTest riêng cả ba service xanh.
Frontend typecheck/eslint và `graphify update .` đã xong; không chạy frontend test/build hay browser E2E. Chưa commit/push.

## Rủi ro và cách lùi

- Mất point mà không hoàn (event hết hạn không tới / `ledger_entry_id` null do lỗi giữa trừ và ghi): ghi ledger ngay sau khi trừ,
  trước khi gọi Assessment; log cảnh báo khi không có ledger mà cost > 0.
- Đổi khóa chính `examiner_fallback_sends` là migration mới, không sửa V84; lùi bằng migration mới, không sửa file đã áp.
- Event thế hệ cũ đến muộn: bỏ qua theo `review_submission_id` (ràng buộc 4 ở 3.3).
- Hạn mức ngày bị lách bằng hủy rồi gửi lại: mỗi lần gửi là một dòng đếm nên không lách được.

## Chưa quyết

Không còn câu nào chờ người dùng. Hai câu hỏi trước đã trả lời ngày 2026-12-10: hạn giữ ghi âm là 96 giờ sau mỗi lần đóng
(3.4); Speaking trong bài học không cần thu hồi (3.3 bước 6). Dừng và hỏi lại chỉ khi phải đổi hành vi bài tự chọn giáo viên,
bài thi hoặc thi thử.
