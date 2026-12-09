# Đối chiếu nghiệm thu cuối

Ngày 2026-12-09. Phạm vi lượt này: phase 6 rồi phase 7; các phase 1–5 và 8 giữ code đã commit.
Không gọi LLM/Azure/SMTP thật. Test tích hợp dùng PostgreSQL/RabbitMQ Docker và stub các dịch vụ ngoài.

## Trạng thái kiểm chứng

Backend và frontend đã xanh ở lượt cuối. Nghiệm thu tự động đạt; chưa chạy E2E đăng nhập toàn hệ thống/Mailpit.

- **B — Toàn backend:** `mvn -B -ntp -fae test` — **7.278 pass, 0 fail/error, 6 skip**, BUILD SUCCESS, exit 0.
  Log `final-backend-all.log`, 65 phút, kết thúc 14:22:37 +07 ngày 09/12/2026. Cả 20 module đều SUCCESS.
  Trong đó Learning 2.670 pass/2 skip, Assessment 707 pass, Notification 239 pass, common-events 52 pass.
  Sáu skip là 3 `SupabaseStorageContractTest`, 2 `AzureSpeechClientLiveTest`, 1
  `ImportTemplateFileTest.writeTheTemplateFile` (chỉ chạy khi bật `writeImportTemplate=true` để ghi lại asset mẫu).
  Test PostgreSQL/RabbitMQ Docker thực sự chạy; không có test bị skip vì thiếu Docker.

- Lượt toàn frontend đầu: `npx.cmd vitest run --maxWorkers=4 --reporter=dot` — **3.223 pass, 8 fail, 0 skip**,
  394/398 file pass, 895,34 giây (`final-frontend-tests.log`). Sáu timeout, hai lỗi tìm phần tử ở VocabularyNotebookPage,
  KnowledgePointDrawer, RubricsPage, ExaminerGradingPages. Lúc chạy cùng Maven máy chỉ còn khoảng 500 MB RAM khả dụng;
  đã ngắt lượt Maven song song và chuyển kiểm chứng sang tuần tự. Chưa coi nguyên nhân môi trường là kết luận cho tới
  khi chạy riêng các test thất bại.
- `npm.cmd run lint`, `npm.cmd run typecheck`, `npm.cmd run build`: **exit 0** ở cả ba lệnh (`final-frontend-lint.log`,
  `final-frontend-types.log`, `final-frontend-build.log`). Shell tổng ghi `TESTS=1 LINT=0 TYPES=0 BUILD=0`; không tính
  build xanh là test xanh. Build vẫn có cảnh báo chunk/plugin timing.
- Chạy lại bốn file frontend lỗi với `--maxWorkers=2`: **84 pass, 4 fail, 0 skip**, exit 1
  (`final-frontend-recheck.log`). Vocabulary đã pass; còn timeout Speaking ở ExaminerGradingPages, hai timeout RubricsPage
  và lỗi chưa thấy radio band ở KnowledgePointDrawer. Test thất bại thay đổi giữa hai lượt, chưa kết luận chỉ do tài nguyên.
  `git diff 60cf62e..HEAD -- src/features/admin src/features/examiner src/features/vocabulary src/test` không có thay đổi.
  Không nới timeout/assertion hoặc sửa các màn ngoài phạm vi để làm xanh báo cáo.
- Chạy lại đúng bốn file trên bằng `npx.cmd vitest run src/features/vocabulary/pages/VocabularyNotebookPage.test.tsx src/features/admin/knowledge-graph/components/KnowledgePointDrawer.test.tsx src/features/admin/rubrics/pages/RubricsPage.test.tsx src/features/examiner/grading/pages/ExaminerGradingPages.test.tsx --maxWorkers=1 --reporter=dot`:
  **88 pass, 0 fail/skip**, exit 0 (`final-frontend-serial-recheck.log`, 60,26 giây).
- **F — Toàn frontend lượt cuối:** `npx.cmd vitest run --maxWorkers=1 --reporter=dot` — **3.231 pass, 0 fail/skip**,
  **398/398 file pass**, exit 0 (`final-frontend-serial-all.log`, 657,32 giây; bắt đầu 14:25:54 +07 ngày 09/12/2026).
  Không sửa code, assertion hoặc tăng timeout giữa các lượt kiểm lại. Các lỗi trước không tái hiện khi chạy một worker;
  đây là bằng chứng của lượt cuối, chưa chứng minh RAM là nguyên nhân duy nhất của các lượt lỗi trước.

Commit phase 6: backend `bf7d0ad6`, frontend `334287e`. Commit phase 7: backend `82dfaadc`; không có phần frontend mới.
Hai repo giữ nhánh `feat/examiner-grading-fallback`; không commit plans hoặc graph.

## Tất cả tiêu chí trong plan

Tất cả chín tiêu chí dưới đây **đạt qua test tự động** ở B/F: B là lệnh toàn backend, F là lệnh toàn frontend được ghi
ở trên. Với tiêu chí chỉ có backend, dùng B. Tên test trong từng dòng là bằng chứng cụ thể; tất cả đều thuộc các suite
đã pass. Chưa chạy E2E đăng nhập toàn hệ thống; cột thử tay là phần còn cần xác minh trên môi trường tích hợp.

| Tiêu chí | Trạng thái | Test chứng minh (B/F) | Cách thử tay |
|---|---|---|---|
| Tắt AI, thi chủ đề có Writing: thấy phần đã chấm, mở chủ đề sau, giáo viên chấm được, điểm/nhận xét cập nhật | Đạt qua test; chưa E2E | Assessment `TestExaminerFallbackIntegrationTest.failedEssayCreatesSharedReviewAndPartialResultWithoutScoringThePendingItem`, `twoEssaysWaitForAllReviewsAndKeepTheOriginalCompletionTime`; Learning `DelayedAssessmentResultIntegrationTest.partialFinishesTheTopicAndFinalScoreUpdatesBothStoredPercentagesOnce`; frontend `TopicTestResultPage.test.tsx` | Tắt bộ chấm ở local, nộp thi chủ đề có trắc nghiệm + Writing. Xem phần đã chấm và chủ đề kế tiếp. Giáo viên nhận/chấm; quay lại kết quả học viên kiểm điểm/nhận xét. |
| Bộ chấm bình thường, thi cuối khóa Writing vẫn chờ giáo viên rồi có kết quả | Đạt qua test; chưa E2E | `TestExaminerFallbackIntegrationTest.courseWaitsForTeacherBlocksDuplicateAndAllowsNewAttemptAfterCompletion`, `CourseGatePolicyIntegrationTest`; `TopicTestResultPage.test.tsx` | Bật bộ chấm, nộp thi cuối khóa có Writing. Thấy màn chờ; thi lại cùng đề bị chặn. Giáo viên chấm đủ các bài, màn kết quả cập nhật. |
| Tắt AI, đầu vào có kết quả tạm; giáo viên chấm xong đổi band/khóa gợi ý | Đạt qua test; chưa E2E | `PlacementExaminerFallbackIntegrationTest`; Learning `DelayedAssessmentResultIntegrationTest.delayedPlacementKeepsANewerAttemptAndUpdatesOnlyTheLatestOne`; `PlacementResultView.test.tsx` | Làm đầu vào khi bộ chấm lỗi. Chấm từng kỹ năng bằng giáo viên, tải lại báo cáo và lộ trình để kiểm band/khóa gợi ý; thử có một lượt đầu vào mới hơn. |
| Tắt AI, thi thử giữ point/lượt 24h; giáo viên chấm xong thấy band | Đạt qua test; chưa E2E | `MockExamFallbackIntegrationTest.recoverableEssayKeepsFeeAndSlotAndTeacherUpdatesTheResultWithoutAnotherLearningEvent`, `technicalSpeakingFailureCreatesOneReviewAndReturnsTeacherCriteria`; `MockExamResultPage.test.tsx` | Ghi số dư/lượt trước khi thi. Nộp bài có lỗi bộ chấm, kiểm không hoàn phí/lượt. Giáo viên chấm Writing/Speaking, xem band và tiêu chí ở học viên. |
| Bài luyện Free tối đa 2, Premium 4/ngày, lỗi tiếng Việt, không đổi point/credit | Đạt qua test; chưa E2E | `ExaminerFallbackIntegrationTest.freeLimitIsSharedBetweenWritingAndSpeaking`, `premiumHasFourPlacesAndTheNextDayStartsFresh`, `concurrentRequestsCannotExceedTheSharedDailyLimit`, `technicalWritingFailuresCanBeSentWithoutSpendingCredits`, `technicalSpeakingFailuresCanBeSentWithConsent`; test frontend hành động gửi và hộp xác nhận | Dùng Free gửi trộn hai bài Writing/Speaking lỗi rồi gửi bài thứ ba; Premium gửi bốn rồi bài thứ năm. Kiểm câu từ chối, số lượt còn, ví điểm/credit. Speaking chưa đồng ý nghe ghi âm không gửi được. Gửi lại cùng bài không trừ thêm lượt. |
| Đề chặng chỉ một bài viết vẫn mở chủ đề sau, chờ chấm, không 0% | Đạt qua test; chưa E2E | `TestExaminerFallbackIntegrationTest.essayOnlyPartialHasAnEmptyValidEventAndCanBeRead`; `DelayedAssessmentResultIntegrationTest.essayOnlyPartialOpensNextTopicWithoutReviewsEvidenceOrContentCalls`, `milestoneFinalResultUpdatesDatabaseAndHidesInterimScoreInBothViews`; test kết quả/lịch sử frontend | Nộp đề chặng chỉ có essay khi bộ chấm lỗi. Kiểm chủ đề tiếp theo mở và lịch sử/mốc luyện ghi đang chờ. Chấm xong xem điểm thật. |
| Hai giáo viên cùng nhận chỉ một người được | Đạt qua test; chưa E2E | `SystemHumanReviewIntegrationTest.concurrentClaimsHaveExactlyOneWinner` với PostgreSQL thật | Mở cùng một việc bằng hai tài khoản giáo viên và bấm nhận gần đồng thời; chỉ một người vào chấm. |
| Yêu cầu chấm trả credit giữ cách gửi/trừ lượt | Đạt qua test; chưa E2E | `HumanReviewIntegrationTest`, `MockExaminerIntegrationTest`, `MockExaminerCreditRecoveryIntegrationTest`, `ExaminerSelectionIntegrationTest`; test frontend chọn giáo viên | Gửi yêu cầu trả credit trên bài đã có điểm; ghi ví trước/sau. Bấm lại/reload không trừ thêm; chọn giáo viên và nhận bài như trước. |
| Writing dài đánh từng KP; Writing ngắn trượt KP tạo ôn | Đạt qua test; chưa E2E | `HumanReviewFlowIntegrationTest.longReviewRequiresEveryTaskPointAndKeepsJudgmentsInThePromptOrder`; Learning `HumanReviewIntegrationTest.judgedPointsCreateReviewsRepeatFailuresBlockAndPassingClosesOnlyOptionalReviews`, `ApplyHumanReviewResultUseCaseTest.longTaskJudgmentsReplacePromptEvidenceAndTheFifthPointUsesTheOverallPass`, `PracticeEssayToExaminerIntegrationTest`; frontend `ExaminerGradingPages.test.tsx`, `ExaminerResult.test.tsx` | Writing dài: bỏ một KP để thấy validation, chọn Đạt/Chưa đạt, lưu nháp/tải lại/chấm xong. Writing ngắn: đánh trượt KP có bộ ôn phù hợp, kiểm bài ôn xuất hiện. Nộp bộ sau giáo viên không ghi đôi tiến độ. |

## Email hàng chung

`GradingPoolNoticeIntegrationTest` kiểm kỳ giờ/ngày Việt Nam, bài đến sau, hàng trống, loại bài trả phí/QA/đã đóng,
hai instance và rollback. `AssessmentOutboxIntegrationTest` kiểm queue được producer tạo trước Notification.
`GradingPoolWaitingBrokerIntegrationTest` kiểm mỗi giáo viên một mail, retry phần chưa gửi, roster trống/lỗi, DLQ/replay,
trần ba mail. `GradingPoolWaitingListenerTest` kiểm tắt mail/template và contract sai. `MailTemplatePreviewTest` dựng HTML/text.

Thử tay local: bật mail vào Mailpit, có contact của hai giáo viên active, tạo bài hệ thống mới rồi chờ lịch đầu giờ.
Kiểm mỗi người một mail, đúng số chờ/mới/quá hạn, link mở hàng chấm. Với dữ liệu local đã báo, lùi created_at hơn 48h và
chờ kỳ sau: một lời nhắc/ngày VN; hàng rỗng không gửi. Trần chung ba mail/ngày và tùy chọn tắt mail vẫn áp dụng.
Chưa chạy kịch bản Mailpit với toàn bộ hệ thống trong lượt này.

## Thứ tự triển khai cả kế hoạch

1. Build các shared module cùng service; chúng không deploy riêng. Chuẩn bị cấu hình mới, giữ producer chưa hoạt động
   trong cửa sổ chuyển đổi nếu cần.
2. Learning trước Assessment: migration V82–V84, consumer nhận kết quả đến muộn/KP và endpoint gửi miễn phí; cập nhật
   cấu hình quota và hai route Gateway cùng Learning.
3. Web hỗ trợ IN_POOL, kết quả tạm/chờ, đồng ý ghi âm, gửi miễn phí và chấm KP. Phối hợp màn giáo viên với bước Assessment:
   tránh để web cũ hoàn tất bài mới đã bắt buộc đánh đủ KP.
4. Assessment: migration V44–V48, producer/hàng chung, gate/đầu vào/thi thử/KP và scheduler digest. Queue Notification đã
   được khai báo ngay bởi producer nên event chờ được khi consumer chưa lên.
5. Notification: cùng bản common-events, listener/template/config mới. Giữ migration V20 đã có; phase 7 không thêm migration
   Notification. Kiểm mail gate, roster/contact, DLQ và health; chỉ bật mail SMTP thật theo cấu hình vận hành được duyệt.

Đây là hướng dẫn triển khai; không có thao tác push, PR, merge hay deploy trong lượt làm việc này.
