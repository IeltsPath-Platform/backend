# Phí point, đóng hàng chung và gửi lại — báo cáo triển khai

Ngày: 2026-12-10. Phạm vi: mục 3.1–3.9 của tài liệu chính; phần phí đã có được giữ và mở rộng khóa theo thế hệ.
Trạng thái: hoàn tất triển khai và kiểm chứng theo phạm vi được giao. Không commit, push hay deploy.

## Quyết định kỹ thuật

- Chỉ đóng/hủy mới với pool HUMAN, không chọn examiner, lý do hệ thống hợp lệ và nguồn **LESSON/PRACTICE**.
  TEST/MOCK có thể có `human_review_submission_id`, nên không dùng mỗi điều kiện có review để nhận diện.
  Assessment giữ luật chọn giáo viên cũ. Job expiry claim bằng `FOR UPDATE OF j SKIP LOCKED`, đóng/bỏ nháp/outbox cùng transaction.
- Learning V85 đổi khóa `examiner_fallback_sends` thành `(submission_id, generation)`, lưu ledger/review/closed/completed.
  Mỗi lần gửi được chấp nhận đều tính hạn mức ngày; đóng/hủy không trả lượt. Refusal dứt khoát đánh `released`, không xóa lịch sử,
  để lần thử sau không tái sử dụng giao dịch đã được hoàn. Khóa debit generation 1 giữ `examiner-fallback:{id}`;
  generation n dùng `examiner-fallback:{id}:{n}`. Refund UUID-v5 giữ namespace cũ, dùng cùng định danh bài + thế hệ.
- Request generation 1 giữ UUID từ UTF-8 `human-review:{id}`; n>=2 thêm `:{n}`. Assessment V49 dùng partial unique index
  cho source chưa đóng, chỉ cho mở lại fallback hợp lệ; các nguồn khác giữ tính duy nhất. Pool mới dùng chung request/review/job id
  để consumer đối chiếu event hiện có mà không gọi HTTP và không đổi hình dạng event. Review cũ giữ id random; chỉ lần gửi
  được chấp nhận đầu tiên được phép dùng job id cũ không liên quan. Các generation bị từ chối trước đó không có expiry event,
  nên vẫn tương thích khi Learning được triển khai trước Assessment.
  Kết quả legacy đến trước phản hồi tạo review cũng được gắn vào lần gửi được chấp nhận đầu tiên; kết quả thế hệ cũ
  không được gắn vào reservation của lần gửi sau.
- Đóng bài dùng chung cho event và API hủy: dưới khóa học viên, kiểm thế hệ/kết quả, enqueue hoàn point, đóng send, xóa mapping,
  trả Writing về FAILED hoặc Speaking về NEEDS_EXAMINER với cost/failure code cũ. Ledger được ghi ngay sau debit, trước dispatch.
  Không hoàn bài đã chấm; event/response trễ không ghi đè thế hệ mới. Writing thu hồi hoàn thành sau commit với kiểm tra lại;
  Speaking không thu hồi vì gửi đi chưa làm Practice hoàn thành. HTTP nằm ngoài transaction/khóa.
- Speaking giữ ghi âm tới max(tạo + 90 ngày, lần đóng gần nhất + 96 giờ); cả hai mốc theo cấu hình hiện có/mới.
  Dọn kiểm lại dưới khóa học viên và row lock, lưu danh sách file bền trước khi bỏ tham chiếu; worker lease 10 phút với SKIP LOCKED,
  xóa ObjectStorage ngoài transaction. Lỗi/crash còn intent để retry. Bài fallback còn metadata sau dọn, cờ gửi lại false, API trả 409.
- Free Writing Task 2 không gửi taskPoints (bỏ field trên HTTP, không gửi mảng rỗng); nhận band/nhận xét, không ghi mastery.
  Lesson/course/Practice giữ KP. Notification nhận examinerId null, lấy learner làm actor; web/push dùng câu hoàn phí chung.
  Frontend dùng dialog Hủy chờ chung, lỗi qua toast, success tải lại bài gốc; LateExaminerNotice giữ riêng luồng chọn giáo viên.

Triển khai Learning và Notification hỗ trợ event mới trước khi Assessment bật hết hạn pool. Không sửa migration V84 trở xuống.

## File đã sửa theo service

Đường dẫn Java dưới đây tương đối với `services/<service>/src/main/java/com/ieltspath/<module>/`.

**Assessment** (`assessment-service`, module `assessment`):

- `application/port/ExaminerAssignmentStore.java`, `application/port/GradingExpiryStore.java`
- `application/service/ExaminerAssignmentService.java`, `application/usecase/ExpireUngradedReviewsUseCase.java`
- `infrastructure/persistence/adapter/JdbcExaminerAssignmentStore.java`, `JdbcGradingExpiryStore.java`, `JdbcHumanReviewStore.java`, `SystemReviewSql.java`
- `src/main/resources/db/migration/V49__closed_fallback_reviews.sql`
- `src/test/java/com/ieltspath/assessment/application/usecase/SystemHumanReviewIntegrationTest.java`
- `infra/config-server/config-repo/assessment-service.yaml`

**Learning** (`learning-service`, module `learning`):

- `application/shared/service/ExaminerFallbackFee.java`, `ExaminerFallbackIdentity.java`, `ExaminerFallbackQuota.java`
- `application/writing/usecase/CloseExaminerFallbackUseCase.java`, `WritingExaminerFallbackUseCase.java`, `HumanReviewUseCase.java`, `ApplyHumanReviewResultUseCase.java`, `RevokeExaminerReviewUseCase.java`
- `application/speaking/usecase/SpeakingExaminerFallbackUseCase.java`, `SpeakingExaminerReviewUseCase.java`
- `application/practice/usecase/ApplySpeakingExaminerResultUseCase.java`
- `domain/shared/repository/ExaminerFallbackRepository.java`
- `domain/writing/aggregate/WritingSubmission.java`, `domain/writing/repository/HumanReviewRequestRepository.java`
- `domain/speaking/aggregate/SpeakingSubmission.java`, `domain/speaking/repository/SpeakingHumanReviewRequestRepository.java`, `SpeakingSubmissionRepository.java`
- `infrastructure/messaging/GradingExpiryListener.java`
- `infrastructure/persistence/JdbcExaminerFallbackRepository.java`, `JdbcHumanReviewRequestRepository.java`, `JdbcSpeakingHumanReviewRequestRepository.java`, `JdbcSpeakingSubmissionRepository.java`
- `infrastructure/scheduler/SpeakingRecordingRetentionJob.java`
- `src/main/resources/db/migration/V85__examiner_fallback_ledger.sql`
- Test `LearningServiceApplicationTests.java`, `infrastructure/persistence/ExaminerFallbackIntegrationTest.java`, `HumanReviewIntegrationTest.java`, `infrastructure/messaging/GradingExpiryListenerTest.java`, `infrastructure/scheduler/SpeakingRecordingRetentionJobTest.java`, `application/speaking/usecase/SpeakingPracticeUseCasesTest.java`
- `infra/config-server/config-repo/learning-service.yaml`

**Notification** (`notification-service`, module `notification`):

- `application/RecordGradingExpiryUseCase.java`, `infrastructure/push/PushCopy.java`
- `src/test/java/com/ieltspath/notification/application/RecordGradingExpiryUseCaseTest.java`

**Access:** chỉ sửa `services/access-service/src/test/java/com/ieltspath/access/infrastructure/messaging/GradingExpiryRefundListenerTest.java`; không đổi production code.

**Frontend**, tương đối với `frontend/src/`:

- `features/practice/ExaminerFallbackWaiting.tsx` (mới), `ExaminerFallbackActions.tsx`
- `features/practice/writing/ExaminerResult.tsx`, `WritingResultPage.tsx`, `GradingJobPage.tsx`, `gradingJobApi.ts`
- `features/practice/speaking/SpeakingExaminerResult.tsx`, `SpeakingSubmissionResultPage.tsx`
- `features/learning-path/components/PracticeSpeaking.tsx`
- `features/community/lib/notificationView.ts`, `notificationView.test.ts`

**Tài liệu:** `docs/contracts/{human-review-v1,grading-expiry-v1,lesson-writing-v1,speaking-practice-grading-v1}.md`,
`AGENTS.md` §3.8/ngày cập nhật, `docs/system-architecture.md`, `plan.md`, hai file lịch sử mục 6/7, tài liệu chính mục 9 và báo cáo này.
Các thay đổi Content/knowledge-tree, admin, styling/trang giám khảo và các thay đổi khác có sẵn của người khác được giữ nguyên.

## Kiểm chứng

Số test dưới đây chỉ đếm module đích để không cộng trùng các module shared chạy bởi `-am`. Docker/Testcontainers đã chạy thực tế.

| Kiểm tra | Kết quả đã xác minh |
|---|---|
| Hẹp Assessment: SystemHumanReviewIntegrationTest + GradingExpiryIntegrationTest | 18 test xanh; 0 fail/error/skip |
| `mvn -q -pl services/assessment-service -am test` | 721 test xanh; 0 fail/error/skip |
| ArchitectureTest riêng Assessment | 1 test xanh; 0 fail/error/skip |
| Hẹp Learning: fallback, human review, HTTP serialization, listener, recording repository/job, architecture | 131 test xanh; 0 fail/error/skip trước bổ sung trường hợp rolling upgrade |
| Hẹp Learning cuối: LearningServiceApplicationTests + ExaminerFallbackIntegrationTest | 49 test xanh; 0 fail/error/skip, gồm schema, rolling upgrade và kết quả legacy đến trước phản hồi |
| `mvn -q -pl services/learning-service -am test` | Exit 0; 2.694 test: 2.692 xanh, 0 fail/error, 2 skip Azure |
| ArchitectureTest riêng Learning trên bản cuối | Exit 0; 3 test xanh, 0 fail/error/skip |
| Hẹp Notification/Access: RecordGradingExpiryUseCaseTest, GradingExpiryRefundListenerTest | 4 + 4 test xanh; 0 fail/error/skip |
| `mvn -q -pl services/notification-service -am test` | 240 test xanh; 0 fail/error/skip |
| Sau sửa nội dung push: PushCopyTest + RecordGradingExpiryUseCaseTest | 2 + 4 test xanh; 0 fail/error/skip |
| ArchitectureTest riêng Notification | 1 test xanh; 0 fail/error/skip |
| Frontend `npm.cmd run typecheck` + `npm.cmd run lint` | Lượt kiểm chứng cuối đều exit 0 |
| Frontend tests / build | Không chạy theo yêu cầu |
| `graphify update .` backend/frontend | Đều exit 0; backend 35.209 node/137.228 cạnh, frontend 10.710 node/29.127 cạnh. Backend thiếu parser SQL nên 475 file SQL không được phân tích bởi graph (migration đã chạy trong Testcontainers) |
| `git diff --check` hai repo | Xanh; chỉ cảnh báo chuyển LF/CRLF của Git |

Các lượt Learning trung gian từng đỏ: 3 assertion cũ về xóa reservation/id random; thiếu method/import trong repository giả;
lỗi serializer nhận Map thay vì danh sách file và một stub Mockito gọi lại answer với null. Các lỗi này đã sửa và lượt hẹp 131 test sau đó xanh.
Lượt đầy đủ Learning đầu có 2.690 test, 1 fail, 0 error, 2 skip; đỏ ở `LearningServiceApplicationTests.contextStartsWithMigratedSchemaAndPublicHealth`: V85 thêm
`speaking_recording_purges` nên số bảng đúng là 75, test còn kỳ vọng 74. Đã sửa đúng số bảng và xác minh lại trong lượt hẹp 45 test.
Hai test live Azure bị skip vì thiếu biến `LEARNING_SPEECH_KEY`; không coi là đã kiểm chứng Azure thật.
Các module shared chạy qua `-am` còn có 3 test `SupabaseStorageContractTest` bị skip vì thiếu cấu hình
`STORAGE_CONTRACT_URL`, `STORAGE_CONTRACT_KEY_FILE`, `STORAGE_CONTRACT_BUCKET`; không tính ba test này vào số của từng service.
Lệnh hẹp cuối gọi lần đầu chưa chạy test do PowerShell tách tham số `-Dsurefire.failIfNoSpecifiedTests=false`; bọc nguyên tham số
trong dấu nháy rồi chạy lại thành công.
Lượt đầy đủ Learning tiếp theo đã chủ động dừng để bổ sung ca kết quả legacy đến sớm (không tính là xanh).
Kiểm thử hồi quy trước sửa: 4 test, 2 fail, 0 error/skip; Writing và Speaking đều xác nhận kết quả legacy đến trước phản hồi
chưa được ghi nhận. Hai ca kiểm event thế hệ cũ trong reservation mới xanh. Đã sửa điều kiện nhận kết quả cho lần gửi được
chấp nhận đầu tiên; lượt hẹp cuối 49 test sau sửa đã xanh.
`npm run ...` ban đầu không khởi chạy được do PowerShell chặn npm.ps1; dùng `npm.cmd` để chạy cùng script, không đổi execution policy.
Không gọi LLM/Azure/Supabase thật. Không kiểm thử giao diện bằng browser và không tuyên bố E2E xuyên các service thực.

Lệnh kiến trúc đã chạy riêng cho từng service:
`mvn -q -pl services/<service>-service -am test '-Dtest=ArchitectureTest' '-Dsurefire.failIfNoSpecifiedTests=false'`.
Kết quả cuối Learning lưu trong `learning-full-verified.log`, `learning-final-focused.log`, `learning-architecture-final.log`
(log local, không đưa vào Git). Các test cũ của bài chọn giáo viên, thi và thi thử trong ba module đích đều không có failure/error.

Đã rà đường AI retry: `SubmitPracticeEssayUseCase` chặn AWAITING_EXAMINER có mapping hoặc reservation; sau closure bài FAILED
và mapping bị gỡ nên dùng lại đường retry. `PracticeAnswerSources` vẫn đòi bài đã chấm mới cho nộp bộ;
`PracticeAttemptViewAssembler` phản ánh FAILED/cờ fallback hiện tại. `SubmitFreeWritingUseCase` restart bài FAILED như trước.

## Câu hỏi còn mở

Không còn câu hỏi mở. Các lượt kiểm chứng cuối đã hoàn tất; giới hạn kiểm chứng và các test bị bỏ qua được ghi rõ ở trên.

## Sửa sau review

Ngày 2026-12-10. Các kết quả phía trên là lịch sử của lượt triển khai trước. Phần này ghi riêng đợt sửa diff chưa commit;
đặc biệt thay quyết định giữ metadata Speaking bằng xóa cả dòng khi hết hạn giữ và không còn chờ giáo viên.
Không commit, push hoặc deploy. Giữ nguyên Learning V85, mọi migration Learning V84 trở xuống và Assessment V48 trở xuống.
Các thay đổi Content/knowledge-tree, mastery Writing, admin, styling và toast có sẵn được giữ nguyên.

### Kết quả theo lỗi

Đã sửa đủ B1–B6 và F1–F5; không bỏ qua hạng mục nào.

Đường dẫn Java bắt đầu bằng `learning/` hoặc `assessment/` được tính từ `services/<service>-service/src/main/java/com/ieltspath/`;
đường dẫn frontend tương đối với `frontend/src/`.

| Lỗi | Sửa và file | Test mới / kiểm chứng |
|---|---|---|
| B1 | `learning/infrastructure/persistence/JdbcSpeakingSubmissionRepository.java`: không đặt result của GRADED thành null. Sau sửa B4, bản cuối lưu intent rồi xóa cả dòng đã hết hạn. | `ExaminerFallbackIntegrationTest.closedFallbackGradedByAiCanPurgeItsExpiredRecording`: gửi, đóng qua event, AI chấm GRADED, chạy job; xác nhận file và intent được dọn. |
| B2 | `learning/infrastructure/scheduler/SpeakingRecordingRetentionJob.java`: bắt RuntimeException từng bài, log id và tên exception; tiếp tục bài sau, dừng khi cả lô không tiến triển. | `SpeakingRecordingRetentionJobTest.aBrokenRowDoesNotBlockLaterRowsOrKeepTheRunAlive`: bài đầu lỗi lặp, bài sau vẫn xóa file, hai lượt đọc rồi dừng. |
| B3 | `assessment/infrastructure/persistence/adapter/JdbcHumanReviewStore.java`: chỉ dòng chưa fallback_closed chặn yêu cầu mới. `learning/application/writing/usecase/HumanReviewUseCase.java` và `ApplyHumanReviewResultUseCase.java`: khóa chọn giáo viên sau fallback riêng và nhận kết quả theo mapping mới. | Hai test `SystemHumanReviewIntegrationTest` cho bài đã đóng/chưa đóng; `ExaminerFallbackIntegrationTest.chosenTeacherAfterClosedFallbackUsesANewStableRequest` kiểm gửi lặp, kết quả mới, kết quả cũ và kết quả đến trước response. |
| B4 | Cùng repository B1: xóa submission, recordings, analyses, context qua cascade sau hạn; vẫn giữ bài fallback đang chờ. Bài giáo viên đã chấm dùng mốc 90 ngày, bài đóng có thêm grace cấu hình. | `finishedFallbackSubmissionIsDeletedAfterRetention` chạy cả nhánh đóng và đã chấm. Test hạn 95/97 giờ, bài trẻ, thế hệ sau, cấu hình và hai cleaner giữ nguyên mục tiêu; sau xóa kiểm 404 thay vì giữ metadata/409. |
| B5 | Đổi migration Assessment chưa triển khai thành `src/main/resources/db/migration/V49__closed_fallback_reviews.sql`; DROP CONSTRAINT IF EXISTS. Cập nhật tham chiếu trong contract và báo cáo này. | `ClosedFallbackReviewsMigrationTest`: nâng từ 48 lên 49, khi ràng buộc cũ còn hoặc đã mất; kiểm partial unique index. |
| B6 | `learning/domain/speaking/aggregate/SpeakingSubmission.java`, `application/speaking/usecase/{CompleteSpeakingSubmissionUseCase,SpeakingExaminerReviewUseCase}.java`: danh sách rỗng không báo thiếu 0; lỗi tiếng Việt yêu cầu tạo bài mới/ghi âm đủ. | `SpeakingSubmissionTest.restoredEmptyRecordingsCannotReportNothingMissing`, `SpeakingPracticeUseCasesTest.completingWithoutAnyRecordingAsksForANewSubmission`. |
| F1 | `features/examiner/grading/pages/{WritingGradingPage,SpeakingGradingPage}.tsx`, `components/{ShortGradingForm,GradingActionBar}.tsx`: lỗi validate dùng state riêng và chữ đỏ dưới thanh thao tác; sửa dữ liệu xóa lỗi cũ; backend/thành công vẫn toast. | Typecheck và eslint; không chạy test frontend. |
| F2 | `features/practice/ExaminerFallbackWaiting.tsx`, `writing/{ExaminerResult,GradingJobPage}.tsx`, `speaking/SpeakingExaminerResult.tsx`: “Phí chấm (nếu có) đã được hoàn lại”; trước thao tác dùng thì tương lai. | Rà các câu hoàn điểm và toast liên quan; typecheck/eslint, không test frontend. |
| F3 | `writing/ExaminerResult.tsx`: chỉ thêm bước đã nhận khi claimedAt có giá trị; giữ luồng cũ khi chỉ mới chọn giáo viên. | API Testcontainers kiểm claimedAt trước/sau claim; typecheck/eslint. |
| F4 | `features/practice/writing/GradingJobPage.tsx`, `gradingJobApi.ts`: dùng systemSent và nguồn LESSON/PRACTICE, không suy từ examinerId. Assessment bổ sung systemSent/claimedAt trong MyJobView qua `application/port/ExaminerAssignmentStore.java`, `infrastructure/persistence/adapter/JdbcExaminerAssignmentStore.java`, `application/service/ExaminerAssignmentService.java`. | `SystemHumanReviewIntegrationTest.learnerJobKeepsItsPoolIdentityWhenAnExaminerClaimsIt`; kiểm hồi quy `ExaminerSelectionIntegrationTest`, `GradingExpiryIntegrationTest`. |
| F5 | `features/practice/examinerFallbackApi.ts`: chú thích “sends left today”. | Rà source, typecheck/eslint. |

Các test Learning nằm trong `services/learning-service/src/test/java/com/ieltspath/learning/`:
`infrastructure/persistence/ExaminerFallbackIntegrationTest.java`, `infrastructure/scheduler/SpeakingRecordingRetentionJobTest.java`,
`domain/speaking/aggregate/SpeakingSubmissionTest.java`, `application/speaking/usecase/SpeakingPracticeUseCasesTest.java`.
`application/writing/usecase/HumanReviewShortWritingTest.java` chỉ cập nhật constructor fixture cho dependency mới, không đổi assertion.
Test Assessment sửa `application/usecase/SystemHumanReviewIntegrationTest.java`, thêm `infrastructure/persistence/ClosedFallbackReviewsMigrationTest.java`.
Tài liệu sửa thêm `docs/contracts/{human-review-v1,speaking-practice-grading-v1}.md`, `docs/system-architecture.md`.

### Quyết định bổ sung đã được người dùng duyệt

Chỉ sửa điều kiện source ở Assessment chưa đủ: Learning vẫn gửi lại request id fallback đầu tiên, bị chặn trước khi kiểm source.
Người dùng đã đồng ý sửa thêm khóa yêu cầu trong Learning. Sau fallback đóng rồi AI chấm xong, yêu cầu chọn giáo viên dùng
UUID ổn định từ UTF-8 `human-review-chosen:{submissionId}`; lần chọn thông thường giữ khóa cũ. Khóa điểm và các thế hệ fallback
giữ nguyên. Mapping mới cho phép nhận kết quả giáo viên mới, kết quả fallback đã đóng bị bỏ qua. Nếu kết quả giáo viên đến
trước response tạo review, ném lỗi tạm để consumer retry thay vì bỏ mất hoặc đưa thẳng vào DLQ. HTTP vẫn ngoài transaction/khóa.

### Tái hiện trước sửa

| Nhóm test hẹp | Xanh | Đỏ (fail + error) | Skip | Bằng chứng |
|---|---:|---:|---:|---|
| B1: purge bài AI GRADED sau đóng | 0 | 1 | 0 | PostgreSQL vi phạm chk_speaking_submission_grade. |
| B2: retention job | 4 | 1 | 0 | IllegalStateException của bài đầu thoát khỏi job. |
| B3: store, fixture đã đúng | 1 | 1 | 0 | Yêu cầu mới sau đóng trả 409 thay vì 202. |
| B3: khóa Learning | 0 | 1 | 0 | Request mới trùng id đã đóng. |
| B3: nhận kết quả sau đổi khóa | 0 | 1 | 0 | Không ghi human_review_outcomes vì còn lịch sử fallback đã đóng. |
| B4: xóa dòng đóng / đã chấm | 0 | 2 | 0 | Dòng đã đóng còn tồn tại; dòng đã chấm vẫn đợi grace của trạng thái chờ. |
| B5 + SystemHumanReviewIntegrationTest | 14 | 2 | 0 | Version 85 thay vì 49; thiếu constraint làm DROP lỗi. |
| B6: aggregate + use case | 40 | 2 | 0 | missingRecordings = 0; câu lỗi “Còn 0 câu hỏi…”. |
| F3/F4: API tín hiệu job | 0 | 1 | 0 | Response chưa có systemSent. |

Lượt B3 đầu có 2 failure do fixture chưa khai báo giáo viên hoạt động (404); chưa dùng lượt đó làm bằng chứng lỗi nghiệp vụ.
Đã bổ sung fixture, giữ nguyên assertion, chạy lại xác nhận đúng 409 trước khi sửa. Không có test frontend nào được chạy;
yêu cầu chỉ typecheck/eslint được ưu tiên cho phần frontend, không tuyên bố chu kỳ đỏ/xanh frontend.

### Kiểm chứng cuối đợt sửa

Ba lệnh đầy đủ mặc định đều **đỏ**, dừng tại `common-security`; service đích chưa được chạy trong các lượt này.
Số ở bảng đầu chỉ tính `common-security`: 21 test, 18 xanh và 3 error. `ServiceTokenIssuerTest` dùng Clock.fixed tạo JWT hết hạn
lúc `2026-12-10T03:10:00Z` nhưng validator dùng giờ thật. Không sửa hoặc bỏ qua test này.

| Lệnh mặc định đã chạy | Xanh trong common-security | Đỏ (error) | Skip trong common-security |
|---|---:|---:|---:|
| `mvn -q -pl services/learning-service -am test` | 18 | 3 | 0 |
| `mvn -q -pl services/assessment-service -am test` | 18 | 3 | 0 |
| `mvn -q -pl services/notification-service -am test` | 18 | 3 | 0 |

Đã chạy tiếp cả ba lệnh với `'-Dmaven.test.failure.ignore=true'` để kiểm hết service đích. Cờ này cho reactor tiếp tục sau lỗi test,
**không skip test**. Mỗi lượt vẫn có 3 error shared nêu trên; exit 0 của Maven không có nghĩa toàn reactor xanh.
Các số dưới đây chỉ tính module đích, lấy từ XML Surefire được ghi trong đúng lượt chạy, không cộng báo cáo cũ hoặc shared.
Docker/Testcontainers đã chạy thật.

| Lệnh bổ sung đã chạy | Xanh tại service đích | Fail/error tại service đích | Skip tại service đích |
|---|---:|---:|---:|
| `mvn -q -pl services/learning-service -am test '-Dmaven.test.failure.ignore=true'` | 2.714 | 0 | 2 |
| `mvn -q -pl services/assessment-service -am test '-Dmaven.test.failure.ignore=true'` | 726 | 0 | 0 |
| `mvn -q -pl services/notification-service -am test '-Dmaven.test.failure.ignore=true'` | 240 | 0 | 0 |

| Kiểm chứng hẹp / kiến trúc | Xanh | Fail/error | Skip |
|---|---:|---:|---:|
| Learning: năm lớp trong lệnh hẹp bên dưới, trước bổ sung ca kết quả đến sớm | 106 | 0 | 0 |
| Learning trên mã cuối: cùng năm lớp, gồm cả hai ca kết quả đến trước/sau response | 107 | 0 | 0 |
| Assessment: SystemHumanReviewIntegrationTest + ExaminerSelectionIntegrationTest + GradingExpiryIntegrationTest | 43 | 0 | 0 |
| Assessment: ClosedFallbackReviewsMigrationTest + SystemHumanReviewIntegrationTest + GradingExpiryIntegrationTest, lượt trước thêm ca tín hiệu API | 22 | 0 | 0 |
| ArchitectureTest riêng Learning | 3 | 0 | 0 |
| ArchitectureTest riêng Assessment | 1 | 0 | 0 |
| ArchitectureTest riêng Notification | 1 | 0 | 0 |

Lượt đầy đủ Learning có 2.716 test, gồm phiên bản một ca của `chosenTeacherAfterClosedFallbackUsesANewStableRequest`.
Lượt hẹp cuối chạy lại sau khi bổ sung nhánh kết quả đến sớm: `ExaminerFallbackIntegrationTest` 52,
`SpeakingRecordingRetentionJobTest` 5, `SpeakingSubmissionTest` 11, `SpeakingPracticeUseCasesTest` 31,
`HumanReviewShortWritingTest` 8; tất cả 107 xanh. Hai ca migration nâng từ V48 lên V49 đều xanh trong lượt hẹp và lượt đầy đủ Assessment.
Không cộng các lượt chạy lặp thành số test phân biệt.

Lệnh kiến trúc chạy riêng cho từng `learning`, `assessment`, `notification`:

```powershell
mvn -q -pl services/<service>-service -am test '-Dtest=ArchitectureTest' '-Dsurefire.failIfNoSpecifiedTests=false'
```

| Kiểm tra khác | Kết quả |
|---|---|
| Frontend `npm.cmd run typecheck` | Exit 0 |
| Frontend `npm.cmd run lint` | Exit 0 |
| Frontend `graphify update .` | Exit 0; 10.710 node, 29.127 cạnh |
| Backend `graphify update .`, lượt cuối | Exit 0; 35.232 node, 137.411 cạnh. Thiếu tree_sitter_sql nên graph không phân tích 475 file SQL; migration đã kiểm bằng Testcontainers. |
| `git diff --check`, backend và frontend | Cả hai exit 0; chỉ cảnh báo LF/CRLF |

Log local của lượt này: `review-{learning,assessment,notification}-full.log` (các lượt mặc định đỏ),
`review-{learning,assessment,notification}-continued.log` (chạy tiếp reactor), `review-learning-final-verification.log`,
`review-{learning,assessment,notification}-architecture.log`. Bản tổng hợp XML theo từng lượt nằm trong `target/review-verification/`.
Frontend lưu `review-typecheck-final.log`, `review-eslint-final.log`, `review-graphify.log`. Các artifact này không đưa vào Git.

Các lượt hẹp đã chạy bằng mẫu lệnh sau (tham số `-D` đều được bọc nháy trong PowerShell):

```powershell
mvn -q -pl services/learning-service -am test '-Dtest=ExaminerFallbackIntegrationTest,SpeakingRecordingRetentionJobTest,SpeakingSubmissionTest,SpeakingPracticeUseCasesTest,HumanReviewShortWritingTest' '-Dsurefire.failIfNoSpecifiedTests=false'
mvn -q -pl services/assessment-service -am test '-Dtest=SystemHumanReviewIntegrationTest,ExaminerSelectionIntegrationTest,GradingExpiryIntegrationTest' '-Dsurefire.failIfNoSpecifiedTests=false'
mvn -q -pl services/assessment-service -am test '-Dtest=ClosedFallbackReviewsMigrationTest,SystemHumanReviewIntegrationTest,GradingExpiryIntegrationTest' '-Dsurefire.failIfNoSpecifiedTests=false'
```

Các test bị bỏ qua:

- Learning: `AzureSpeechClientLiveTest.analysesARealRecordingEndToEnd` và `aRefusedKeyIsAPermanentFailureNotOneToRetry`;
  điều kiện `LEARNING_SPEECH_KEY` chưa có nên cả lớp không chạy. Không kiểm chứng Azure thật.
- Shared: ba test `SupabaseStorageContractTest.wrongKeyIsRejectedWithoutLeakingIt`,
  `writesReadsSignsAndDeletesOnlyInsideTheTestBucket`, `keyIsServerSecretNotJwt` bỏ qua vì thiếu cấu hình
  `STORAGE_CONTRACT_URL`, `STORAGE_CONTRACT_KEY_FILE`, `STORAGE_CONTRACT_BUCKET`. Không kiểm chứng Supabase thật.
- Frontend test/build và browser E2E không chạy theo phạm vi chỉ typecheck/eslint; không tính là test xanh.

Ba test đỏ ngoài phạm vi thuộc `ServiceTokenIssuerTest`: `theTokenIsAcceptedByTheValidatorOfEveryService`,
`theSubjectIsDerivedFromTheServiceNameAndThePeriodIsFiveMinutes`, `differentServicesGetDifferentSubjects`.
Không sửa shared security, không thay đồng hồ hệ thống, không tắt JWT validation hay loại các test này khỏi lượt đầy đủ.

### Câu hỏi còn mở sau review

Không có. Người dùng đã duyệt phần mở rộng khóa yêu cầu trong Learning. Giới hạn kiểm chứng còn lại là ba test JWT shared đang đỏ
và các test live Azure/Supabase bị bỏ qua như ghi trên; không tuyên bố toàn reactor xanh hoặc đã kiểm E2E xuyên service.
