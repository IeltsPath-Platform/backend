# Kiểm chứng trắc nghiệm Writing tính mastery

Ngày: 2026-12-10. Trạng thái: hoàn tất triển khai và kiểm chứng; chưa commit, chưa push.

## Quyết định triển khai

- Giữ một bộ lọc theo nguồn trong `WritingObjectiveEvidence.keep`: chỉ loại KP Writing cha khi nguồn là
  `LESSON_EXERCISE`. Câu đúng và sai ở free practice, Practice, review và probe đi qua các caller hiện có.
- Đổi tên điều kiện chặn bài ôn thành `excludesOrdinaryReview`, độc lập với việc cho phép ghi evidence. Practice giữ
  `Scope.reviewable`; Assessment loại KP Writing trắc nghiệm khỏi cả `considered` và `wrong`, kể cả tập bổ sung của
  kết quả tạm. Như vậy cổng chủ đề/cuối khóa cũng không nhận Writing objective làm ứng viên ôn thường.
- Kết quả thi chỉ nới cho câu có `isCorrect` rõ ràng. Essay chỉ giám khảo chấm mà Learning không có essay job vẫn
  giữ luật không ghi evidence; essay đã có job vẫn theo `writing_counted_prompts`. Placement, MOCK và
  `OFFICIAL_PRACTICE` không có mốc khóa học giữ các nhánh loại trừ cũ.
- Không thêm migration, backfill, rebuild hàng loạt, HTTP, log dữ liệu bài làm hoặc thay đổi giao dịch.
- `DiagnosticFlow.afterAnswer` và luồng mở chẩn đoán không đổi.
- XP mốc: `itemKps` loại KP có câu khách quan khỏi `criterionOnly`; `MasteryProfileUpdater` gom KP bằng `Set` rồi
  cập nhật một hồ sơ và một `Rise` cho mỗi KP. Sổ XP chống trùng theo loại mốc + KP + học viên. Có test mixed
  objective/essay cùng KP và test một Rise; test PostgreSQL gamification hiện có kiểm tra gọi lại vẫn chỉ được
  25 XP consolidate + 50 XP maintain, mỗi mốc một lần. Không phát hiện XP tính đôi.
- Kiểm tra toàn bộ source Java xác nhận sáu business caller đúng bảng, không có caller ngoài bảng.

## Trọng số và hệ quả

Giá trị thật trong `infra/config-server/config-repo/learning-service.yaml`, `MasteryFormulaSettings` và `Mp1Params`:

| Nguồn | Trọng số | Giới hạn 3 câu luyện trong cửa sổ 8 |
|---|---:|---|
| `ASSESSMENT` | 1,0 | Không |
| `REVIEW_SET` | 1,0 | Không |
| `DIAGNOSTIC_PROBE` | 1,0 | Không |
| `FREE_PRACTICE`, `PRACTICE_SET`, `LESSON_EXERCISE` | 0,6 | Có |
| `ERROR_TRAP` | 0,3 | Không; giữ nguyên |

Thi/bài ôn/probe có trọng số bằng 5/3 (khoảng 1,67 lần) luyện tập cùng tuổi. Half-life 30 ngày, luật cùng câu trong
7 ngày và mọi tham số MP-1.0 giữ nguyên. Writing `estimatedBand` có thể tăng nhờ trắc nghiệm; đây là quyết định
đã chấp nhận, cần theo dõi sau triển khai. Không thêm giới hạn Writing riêng.

## File thuộc thay đổi này

Đường dẫn Java dưới `services/learning-service/src/main/java/com/ieltspath/learning/`:

- `domain/mastery/service/WritingObjectiveEvidence.java`
- `application/mastery/service/WritingObjectiveFilter.java`
- `application/assessment/usecase/ApplyAssessmentResultUseCase.java`
- `application/practice/service/FreePracticeSubmission.java` — chỉ cập nhật comment.
- `application/practice/usecase/SubmitPracticeAttemptUseCase.java` — chỉ cập nhật comment.
- `application/review/usecase/SubmitReviewUseCase.java` — chỉ cập nhật comment.
- `application/review/usecase/SubmitDiagnosticProbeUseCase.java` — chỉ cập nhật comment.

Test dưới `services/learning-service/src/test/java/com/ieltspath/learning/`:

- `domain/mastery/service/WritingObjectiveEvidenceTest.java`
- `application/mastery/service/WritingObjectiveFilterTest.java`
- `application/mastery/service/MasteryProfileUpdaterTest.java`
- `application/curriculum/usecase/SubmitLessonExerciseWritingEvidenceTest.java`
- `application/practice/service/FreePracticeSubmissionWritingTest.java`
- `application/practice/usecase/SubmitPracticeAttemptUseCaseTest.java`
- `application/review/usecase/SubmitReviewUseCaseTest.java`
- `application/review/usecase/SubmitDiagnosticProbeUseCaseTest.java`
- `application/assessment/usecase/ApplyAssessmentEssayCountingTest.java`
- `infrastructure/persistence/WritingObjectiveMasteryIntegrationTest.java` — mới.

Tài liệu backend:

- `AGENTS.md` — ngày cập nhật và §3.8; giữ phần thay đổi hàng chấm chung đã có.
- `docs/contracts/free-practice-v1.md`
- `docs/contracts/lesson-learning-v1.md`
- `plans/261206-2315-writing-learning-redesign/plan.md` — thêm dòng đính chính, giữ lịch sử.
- `plan.md`, `phase-01-loc-trac-nghiem-writing-theo-nguon.md` và báo cáo này trong thư mục plan hiện tại.

Frontend, chỉ chữ và expected text tương ứng; không đổi logic, không chạy test frontend:

- `src/features/learning-path/lib/treeMeta.ts`
- `src/features/learning-path/lib/treeMeta.test.ts`
- `src/features/learning-path/pages/KnowledgeTreePage.test.tsx`

## Kiểm chứng

| Lệnh/nhóm | Kết quả |
|---|---|
| Nhóm unit hẹp trước sửa | Xanh khi chạy ngoài sandbox; lần trong sandbox dừng trước test vì Maven không truy cập dependency |
| Nhóm hẹp sau sửa lần đầu | Đỏ: một test dùng sai factory ASSESSMENT; một hồi quy essay chỉ giám khảo chấm; đã sửa |
| Test PostgreSQL mới lần đầu | Đỏ do fixture chưa đồng bộ catalog; đã bổ sung bước refresh catalog thật |
| Nhóm hẹp cuối gồm 10 lớp nêu trên | 86 test xanh, 0 failure/error/skip; `writing-objective-focused-verified.log`, exit 0 |
| `mvn -q -pl services/learning-service -am test` | Xanh, exit 0; Learning: 2.709 test = 2.707 xanh + 2 skip; module shared: 236 = 233 xanh + 3 skip; toàn reactor: 2.945 = 2.940 xanh + 5 skip, 0 failure/error. Log `writing-objective-full.log` |
| `mvn -q -pl services/learning-service -am '-Dtest=ArchitectureTest' '-Dsurefire.failIfNoSpecifiedTests=false' test` | 3 xanh, 0 failure/error/skip, exit 0; `writing-objective-architecture.log` |
| Frontend `npm.cmd run typecheck` | Xanh, exit 0, chạy lại sau khi sửa expected text |
| Frontend `npm.cmd run lint` | Xanh, exit 0; `writing-objective-eslint-final.log` |
| Frontend `graphify update .` | Xanh, exit 0; không thay đổi topology |
| Backend `graphify update .` | Xanh, exit 0; thiếu `tree_sitter_sql` nên 475 file SQL không được phân tích; không chạy LLM labeling |
| `git diff --check` hai repo | Xanh; chỉ cảnh báo LF/CRLF ở các file khác đã có trong working tree |

Test tích hợp mới lưu 4 câu đúng CHOICE/FILL: mastery = 1,0, confidence ≈ 1,8; thêm 2 câu sai: tổng 6 dòng evidence,
mastery ≈ 1/3, confidence ≈ 1,8. Submit lại cùng request không thêm evidence. Không có review mới.

Skip: `AzureSpeechClientLiveTest` bỏ qua 2 test vì thiếu `LEARNING_SPEECH_KEY`; `SupabaseStorageContractTest`
bỏ qua 3 test khi chưa cấu hình `STORAGE_CONTRACT_URL`, `STORAGE_CONTRACT_KEY_FILE`, `STORAGE_CONTRACT_BUCKET`.
Không coi các test này là xanh. Các lỗi của những lượt chạy đầu đã được xử lý; lần chạy đầy đủ không còn failure/error.

Không chạy frontend test suite, build hoặc browser test. Không commit, push hay sửa migration. Các thay đổi chưa commit
của hàng chấm chung và thay đổi của người khác được giữ nguyên. Không có câu hỏi sản phẩm còn mở.
