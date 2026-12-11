# Bài luyện: gửi giáo viên miễn phí sau lỗi chấm

Ngày 2026-12-09. Đã hoàn tất implementation và kiểm chứng tự động; các bước thử toàn hệ thống bên dưới chưa chạy thật.

Commit backend `bf7d0ad6` (`feat(learning): add free examiner fallback for failed practice`), frontend `334287e`
(`feat(practice): let learners send failed answers to examiners`). Không commit plans, không push/PR/merge/deploy.

## Thay đổi

- Learning: endpoint gửi Writing/Speaking, hạn mức chung Free 2/Premium 4 theo ngày Writing; giữ lượt dưới khóa học viên, HTTP ngoài transaction, requestId ổn định; từ chối rõ ràng hoàn trạng thái/lượt, timeout giữ lượt để gửi lại. `V84__examiner_fallback_sends.sql` là migration mới sau V83.
- `EssaySubmissionFlow`, ba use case nộp Writing: lưu bài lỗi khi bộ chấm chưa cấu hình, trả id cùng 503; trả lượt chấm khi không lưu điểm. Không trừ point/credit khi gửi miễn phí. Kết quả về sớm nối với lượt gửi đang giữ.
- Các response bài nộp và latest thêm `examinerFallbackAvailable`; khối viết bài học chỉ tính xong sau gửi thành công; bộ luyện chặn chấm lại khi đang chờ; giữ ghi âm hệ thống còn chờ. Cập nhật route Gateway và config hạn mức.
- Frontend: `ExaminerFallbackActions`, Writing/Speaking kết quả, bài học/bộ luyện và luồng viết tự do; hai nút theo cờ server, hộp xác nhận, đồng ý nghe ghi âm, toast số lượt còn, giữ nháp khi thử lại; NEEDS_EXAMINER hiện “Chưa chấm được”.
- Contract: `human-review-v1.md`, `lesson-writing-v1.md`, `speaking-practice-grading-v1.md`; AGENTS §3.8 ghi luật trả lượt/hạn mức.

## Kiểm chứng

- Mốc cũ: `mvn -B -ntp -pl services/learning-service -am -Dtest=EssaySubmissionFlowTest,HumanReviewIntegrationTest,SpeakingExaminer*Test,SpeakingGradingJobTest,SubmitFreeWritingUseCaseTest,SubmitLessonEssayUseCaseTest,SubmitPracticeEssayUseCaseTest -Dsurefire.failIfNoSpecifiedTests=false test` — exit 0, xem `practice-baseline.log`.
- Test đỏ trước sửa: endpoint chưa có, quota INVALID_GRADE chưa trả; frontend thiếu nút và nhãn trạng thái sai. `practice-red.log` có lỗi fixture riêng, không tính những lỗi fixture là bằng chứng hành vi. Test bộ chấm chưa cấu hình đỏ vì không lưu submission (`practice-unconfigured-red.log`). Test kết quả Speaking đến sớm đỏ (`practice-early-result-red.log`). Test giữ nháp/đi tới bài đã lưu đỏ rồi xanh (`practice-draft-red.log`, `practice-draft-green.log`).
- `npx vitest run src/features/practice src/features/learning-path --maxWorkers=4 --reporter=dot` — 1.205 pass, 0 fail/skip; `practice-frontend-suite.log`. Sau sửa editor chạy lại nhóm editor, xem `practice-editors-final.log`.
- `npm run lint`, `npm run typecheck`, `npm run build` — exit 0. Build có cảnh báo chunk/plugin timing; không phải lỗi.
- Mốc backend cũ: 98 pass, 0 fail/skip. `mvn -B -ntp -pl services/learning-service -am test`: 2.887 pass, 4 fail, 5 skip; bốn fail gồm hai danh sách trường response cũ, số bảng schema cũ và thiếu đăng ký bảng mới trong luồng xóa tài khoản. Đã sửa kiểm tra hợp đồng/schema và bổ sung purge theo batch, không bỏ test.
- Chạy lại `mvn -B -ntp -pl services/learning-service -am -Dtest=ExaminerFallbackIntegrationTest,LessonWritingIntegrationTest,WritingWebMvcTest,SubmitPracticeEssayExaminerGuardTest,CreateLessonSpeakingSubmissionUseCaseTest,EssaySubmissionFlowTest,PracticeAttemptViewAssemblerTest,RestHumanReviewClientTest,UserDeletionPurgeIntegrationTest -Dsurefire.failIfNoSpecifiedTests=false test`: **116 pass, 0 fail/skip**, exit 0 (`practice-backend-final.log`). `-Dtest=LearningServiceApplicationTests` cùng các cờ trên: **2 pass, 0 fail/skip**, exit 0 (`practice-schema-final.log`). Hồi quy toàn backend sẽ chạy lại sau phần email.
- 5 skip của lần full là 3 `SupabaseStorageContractTest` và 2 `AzureSpeechClientLiveTest`; không tính pass. Docker hoạt động; test PostgreSQL/RabbitMQ Testcontainers thực sự chạy. Frontend nhóm editor sau chỉnh cuối: 65 pass, 0 fail/skip.
- Graphify đã cập nhật hai repo; cảnh báo parser SQL tùy chọn, không cài dependency hay commit graph.
- Trong lượt toàn backend `mvn -B -ntp -fae test` (`final-backend-all.log`), Learning đã hoàn tất:
  **2.670 pass, 0 fail/error, 2 skip** (Azure live). Bốn lỗi của lượt full cũ không còn. Các lớp
  `ExaminerFallbackIntegrationTest` (30), `UserDeletionPurgeIntegrationTest` (3), `LearningServiceApplicationTests` (2)
  đều pass. Cả reactor đã kết thúc **BUILD SUCCESS, exit 0: 7.278 pass, 0 fail/error, 6 skip**; xem `acceptance-final.md`.
- Hồi quy toàn frontend lượt cuối `npx.cmd vitest run --maxWorkers=1 --reporter=dot`: **3.231 pass, 0 fail/skip**, exit 0
  (`final-frontend-serial-all.log`). Các lượt chạy nhiều worker trước có lỗi không ổn định, được giữ đầy đủ trong
  `acceptance-final.md`; không sửa assertion hay timeout. Lint/typecheck/build đã pass trên cùng commit frontend.

## Khác chi tiết kế hoạch

- Bảng giữ lượt có thêm `original_point_cost` để hoàn đúng giá trị khi Assessment từ chối; không sửa migration cũ.
- Giữ id ở cả `submissionId` cũ và `details.submissionId` mới để tương thích client hiện tại. Dùng schema response đang có.
- Tách component xác nhận chung và helper đọc bài đã lưu; wrapper/API chỉ sửa khi có chuyển đổi dữ liệu. Không thêm thư viện.
- Có khóa chặn bài mới cả khi gửi timeout chưa lưu review, vì Assessment có thể đã nhận bài.

## Tự thử trên màn hình

1. Đăng nhập Free, làm bài Writing hoặc Speaking khiến server lưu lỗi kỹ thuật. Mở lại bài: thấy “Thử lại” và “Gửi giáo viên chấm”; thử lại vẫn còn nháp/bản ghi trong phiên.
2. Bấm gửi: Writing bài học/viết tự do xác nhận thời gian chờ; bộ luyện cảnh báo không chấm lại và phải chờ trước khi nộp bộ. Speaking chưa tích đồng ý thì “Gửi bài” bị khóa.
3. Gửi hai bài trộn Writing/Speaking; bài thứ ba bị từ chối bằng tiếng Việt. Premium gửi bốn, bài thứ năm bị từ chối. Ví point/credit không đổi. Gửi lại cùng bài không mất thêm lượt.
4. Giả lập Assessment timeout, mở lại trang và gửi lại; chỉ có một việc. Từ chối rõ ràng thì lượt được trả. Khối viết bài học chưa hoàn thành khi gửi hỏng, hoàn thành khi thành công.
5. Giáo viên nhận/chấm; học viên xem kết quả, bộ luyện chỉ nộp được sau khi có điểm. Bài ôn Writing ngắn không có nút gửi miễn phí.

Chưa chạy E2E với tài khoản thật, micro/Azure/LLM thật hoặc toàn bộ hệ thống đang bật. Test dùng stub dịch vụ ngoài.

Triển khai phần này: Learning (V84, code và config) → Gateway route → frontend, sau các producer/consumer và màn IN_POOL đã có từ các phần trước.
