# KP khi giáo viên chấm — kiểm chứng 2026-12-09

## Phạm vi và thay đổi

- Learning `HumanReviewUseCase` chọn tối đa bốn KP qua `EssayKnowledgeJudge.taskPoints`, giữ thứ tự đề, bỏ mã trùng/không có trong danh mục. Tên và mô tả được đọc trước khi trừ credit, ngoài transaction.
- Assessment `HumanReviewService`, `JdbcHumanReviewStore`, `JdbcExaminerQueueStore`, migration V47: giữ danh sách KP trong snapshot; chấm đủ và đúng mã, lưu theo thứ tự snapshot, retry đảo thứ tự không tạo kết quả/event mới. Chỉ dùng cho Writing dài nguồn LESSON/PRACTICE. Kết quả học viên kèm đúng nội dung KP đã gửi.
- `HumanReviewCompletedV1`, parser và hai contract HTTP/event thêm `taskPoints` tùy chọn, giữ constructor/hình dạng cũ. Event không chứa tên/mô tả KP, nội dung bài hay nhận xét. Từ chối mã ngoài đề, UUID viết tắt, mã trùng, judgment sai, quá bốn và checklist đi cùng taskPoints.
- `ApplyHumanReviewResultUseCase`: KP giáo viên thay bằng chứng cũ; KP ngoài danh sách được đánh lấy pass của cả bài khi có passBand; band tiêu chí thắng nếu trùng KP. KP bị đánh trượt ở bài dài/ngắn tham gia tạo bài ôn; trượt lặp nâng bài ôn thành bắt buộc; đạt đóng bài ôn tùy chọn. Viết tự do và bài không được tính chỉ giữ phản hồi.
- `SubmitPracticeAttemptUseCase`, `HumanReviewOutcomeRepository`, V83: đánh dấu kết quả mới đã xử lý KP để nộp bộ sau đó không ghi đôi hoặc lấy đánh giá cũ đè giáo viên. Kết quả đã áp từ trước giữ cách cũ.
- Frontend `WritingGradingPage.tsx`, `ChecklistJudging.tsx`, `types.ts`: khối “KP của đề”, validation Zod, lỗi ngay dưới khối, focus radio chưa chọn, nháp lưu/khôi phục mã còn hợp lệ. `ExaminerResult.tsx`, `ExaminerChecklistResult.tsx`, `examinerApi.ts`: danh sách Đạt/Chưa đạt cùng điểm band, không dùng banner kết quả SHORT.

## Kiểm chứng

- Preflight: cả hai repo ở `feat/examiner-grading-fallback`, đã fetch origin/dev, mỗi repo 0 behind/5 ahead, HEAD chưa nằm trong dev. Ban đầu không có thay đổi ngoài plans. Docker 29.1.3 hoạt động.
- Baseline `mvn -q -pl services/assessment-service,services/learning-service,services/notification-service -am test`: **3775 pass, 0 fail/error, 5 skip**. Assessment 696; Learning 2618 pass/2 skip; Notification 230; shared 231 pass/3 skip. Log `final-work-baseline.log`, tổng hợp `final-work-baseline-summary.json`.
- TDD: test mới bắt thiếu mapping/áp KP, không chặn completion thiếu KP và nộp bộ ghi đè kết quả giáo viên trước khi sửa. Parser test bổ sung bắt UUID viết tắt trước khi siết định dạng. Các log `kp-*-red.log` giữ bằng chứng. Có lỗi fixture FREE_PRACTICE (đúng là FREE_WRITING), thiếu import assertion và assertion quá chặt với thông báo Bean Validation; đã sửa, không coi lỗi fixture/compile là bằng chứng nghiệp vụ.
- Focused cuối gồm `HumanReview*Test`, `ApplyHumanReviewResultUseCaseTest`, `PracticeEssayToExaminerIntegrationTest`, `RestHumanReviewClientTest`, `ArchitectureTest`. Hai suite vừa chỉnh chạy lại có **28 pass, 0 fail/error/skip** theo Surefire XML (`kp-last-focused-summary.json`). Shell của lượt đó trả 1 dù XML xanh và không có Maven ERROR; lượt đầy đủ bên dưới ghi riêng `$LASTEXITCODE` của Maven để xác nhận exit thực.
- Full `mvn -q -pl services/assessment-service,services/learning-service -am test`: **MAVEN_EXIT_CODE=0; 3565 pass, 0 fail/error, 5 skip**. Assessment 699 pass/0 skip; Learning 2634 pass/2 skip; shared 232 pass/3 skip. Bao gồm ArchitectureTest. Năm skip là hai `AzureSpeechClientLiveTest` và ba `SupabaseStorageContractTest`, không tính pass. Log `kp-full-backend.log`, XML tổng hợp `kp-full-backend-summary.json`.
- Frontend `npx.cmd vitest run src/features/examiner/grading src/features/practice/writing --reporter=dot`: baseline 285 pass; cuối **288 pass/25 file, 0 fail/skip** (`kp-frontend-final-tests.log`). `npm.cmd run lint`, `npm.cmd run typecheck`, `npm.cmd run build`: **exit 0** (`kp-frontend-final-checks.log`); cảnh báo chunk/plugin timing hiện có.
- Toàn bộ frontend `npx.cmd vitest run --reporter=dot`: **3224 pass/396 file, 0 fail/skip; VITEST_EXIT_CODE=0**, 203,83 giây (`kp-frontend-all-tests.log`).
- Chrome dùng component thật và API fixture tại 390×900 và 1280×900: cả màn giáo viên/học viên không tràn ngang. Thiếu KP báo đỏ và focus radio, lưu nháp chứa taskPoints, hoàn tất chứa band và đủ judgments. Đã xem ảnh `kp-*.png`; script `browser-kp.mjs`. Đây là UI smoke, chưa phải E2E đăng nhập toàn hệ thống. Lỗi ban đầu của script là encoding tiếng Việt và thiếu lớp theme của layout kiểm thử; đã sửa fixture rồi chạy lại.
- `graphify update .` cả hai repo: exit 0; backend còn cảnh báo thiếu parser SQL tùy chọn, không cài thêm. Không commit output Graphify.

## Đối chiếu spec và chất lượng

| Yêu cầu | Test chứng minh |
|---|---|
| Chọn tối đa bốn KP đúng thứ tự, bỏ thiếu/trùng | `HumanReviewIntegrationTest.sendsTheFirstFourKnownPromptPointsInPromptOrderWithoutRepeats` |
| KP explicit thắng overall, KP thứ năm fallback, tiêu chí thắng KP đề | `ApplyHumanReviewResultUseCaseTest.longTaskJudgmentsReplacePromptEvidenceAndTheFifthPointUsesTheOverallPass` |
| Thay evidence cũ, event trùng không ghi đôi | `HumanReviewIntegrationTest.taskJudgmentsReplacePersistedQuestionEvidenceAndOldEventsStillUseTheOverallBand` và test thay evidence tiêu chí hiện có |
| Nộp bộ sau giáo viên, cả đường đã có điểm tự chấm | `PracticeEssayToExaminerIntegrationTest.submittingAfterTheTeacherKeepsOnlyTheTeachersPromptEvidence` (hai trường hợp, có evidence cũ thật) |
| Kết quả áp trước triển khai vẫn ghi KP khi nộp bộ | `PracticeEssayToExaminerIntegrationTest.submittingAfterAnOutcomeAppliedBeforeQuestionJudgmentsStillAddsTheQuestionEvidence` |
| Viết tự do/bài không được tính không ghi tiến độ hay tạo ôn | `HumanReviewIntegrationTest.taskJudgmentsOnFreeOrNoncountedEssaysKeepFeedbackWithoutProgress` (hai trường hợp) |
| Trượt KP dài/ngắn tạo ôn, trượt lặp thành bắt buộc, đạt chỉ đóng tùy chọn | `HumanReviewIntegrationTest.judgedPointsCreateReviewsRepeatFailuresBlockAndPassingClosesOnlyOptionalReviews` (hai loại bài) |
| Không có bộ ôn phù hợp thì chỉ giữ phản hồi | `HumanReviewIntegrationTest.aShortJudgedFailureWithoutAvailablePracticeKeepsStudyFeedbackButCreatesNoReview` |
| Từ chối thiếu/thừa/trùng/sai judgment bằng tiếng Việt; retry đảo thứ tự | `HumanReviewFlowIntegrationTest.longReviewRequiresEveryTaskPointAndKeepsJudgmentsInThePromptOrder` |
| Không nhận KP trên bài cũ/SHORT/Speaking/TEST/MOCK hoặc snapshot sai | `HumanReviewFlowIntegrationTest.aReviewWithoutTaskPointsRefusesExtraJudgments`, `taskPointSnapshotsRejectUnsupportedSourcesAndMalformedPoints` |
| HTTP giữ rubric và truyền wording; event cũ vẫn đọc được | `RestHumanReviewClientTest.longQuestionPointsTravelWithTheRubricAndReturnWithTheirFrozenWording`, `HumanReviewResponseTest`, `HumanReviewCompletedParserTest`, `HumanReviewCompletedV1JsonTest` |
| UI validation, nháp và kết quả band + KP | `ExaminerGradingPages.test.tsx`, `ExaminerResult.test.tsx`, Chrome smoke |

Review theo spec trước, rồi rà transaction/lock, hợp đồng cũ, nguồn snapshot, idempotency, chống ghi đôi và phạm vi nguồn. Content/catalog/availability được đọc trước learner lock. Việc ghi evidence/outcome/marker dùng cùng transaction. Kiểm tra marker theo lô, không thêm một truy vấn mỗi KP. Không thêm dependency.

## Điều chỉnh so với kế hoạch

- Thêm **Learning V83** ngoài Assessment V47: cần cờ bền `question_points_applied` để phân biệt kết quả mới với kết quả đã áp trước triển khai. Mặc định false, không sửa migration cũ, không backfill hay xóa dữ liệu.
- API frontend truyền qua các schema dùng chung nên thay `types.ts` thay vì sửa wrapper `examinerGradingApi.ts` không có logic cần đổi.
- KP chỉ nhận fallback theo overall tạo evidence như đường chấm hiện có; chỉ KP được đánh FAIL rõ ràng mới tự đưa vào chọn bài ôn. Luật giới hạn chung, ưu tiên mã lỗi và availability giữ nguyên.

## Tự thử trên màn hình

1. Chọn đề Writing dài trong bài học/bộ luyện có ít nhất hai KP tra được trong Content. Gửi giáo viên bằng luồng credit hiện có. Đăng nhập giáo viên và nhận bài.
2. Chấm đủ band/nhận xét nhưng bỏ một KP. Bấm “Hoàn tất chấm”: thấy lỗi tiếng Việt dưới “KP của đề”, con trỏ về mục chưa chọn.
3. Chọn một Đạt, một Chưa đạt; lưu nháp, tải lại và kiểm tra lựa chọn còn nguyên. Hoàn tất, mở kết quả ở tài khoản học viên: band vẫn có và các KP hiện đúng nội dung/Đạt/Chưa đạt.
4. Nếu KP Chưa đạt có bộ ôn viết ngắn phù hợp, xem danh sách cần học/bài ôn. Chấm trượt KP đó ở đề khác để kiểm tra bài ôn thành bắt buộc; chấm đạt một KP đang có ôn tùy chọn để kiểm tra đóng bài ôn. Bài ôn bắt buộc không tự đóng khi chấm đạt.
5. Làm tương tự với Writing SHORT: màn chấm checklist không đổi, KP trượt tạo ôn. Không có bộ ôn phù hợp thì chỉ có phản hồi cần học.
6. Với bộ luyện: giáo viên chấm xong rồi mới nộp bộ; kiểm tra tiến độ KP không tăng lần nữa. Viết tự do vẫn chỉ có phản hồi. Bài gửi từ trước chưa có taskPoints vẫn hoàn tất như cũ.

## Triển khai và điểm tiếp tục

Phase này: **Learning (V83 + consumer) → Assessment (V47) → web giáo viên**, cùng một cửa sổ triển khai; tránh để giáo viên dùng web cũ trong lúc Assessment đã bắt buộc đánh KP. Frontend đã hỗ trợ IN_POOL từ phase 1 phải có trước Assessment của bộ thay đổi này.

Khi đủ cả tám phase: Learning trước Assessment; web hỗ trợ IN_POOL trước publisher Assessment; phối hợp cập nhật màn giáo viên với Assessment như trên; Notification sau producer/topology. Cấu hình và route Gateway của phase 6 phải đi cùng Learning. Chưa triển khai phase 6/7 nên đây là thứ tự dự kiến theo plan, chưa phải xác nhận sẵn sàng triển khai toàn bộ.

Phase 8 đã hoàn tất; dừng tại mốc trọn phase được người dùng cho phép. Phase 6 và 7 chưa bắt đầu. Chưa tạo `acceptance-final.md`; nghiệm thu đầy đủ và full frontend/backend regression phải làm sau phase 7. Dòng acceptance về KP được chứng minh ở bảng trên; các dòng phase 1–5 giữ bằng chứng trong `acceptance-through-mock.md`; hạn mức miễn phí và email gộp chưa có. Migration tiếp theo: Learning V84, Assessment V48, Notification vẫn V20. Chrome/Vite kiểm thử đã dừng, Docker giữ chạy.

Commit cục bộ trên `feat/examiner-grading-fallback`:

- Backend `46a6f642` — `feat(grading): apply examiner judgments to question knowledge points`.
- Frontend `60cf62e` — `feat(examiner): grade and display writing task knowledge points`.
- Không commit plans/Graphify; không push, PR, merge hay deploy.
