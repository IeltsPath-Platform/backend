# Rà soát bài thi trong khóa

Ngày: 2026-12-09. Phạm vi hoàn tất: phase 3, cả Assessment và frontend. Không triển khai phase 4–8.

## Kết quả và bằng chứng

- `SystemExaminerReviews`, `TestExaminerReviewStore` và migration V45 tạo bài Writing nguồn TEST độc lập từ nội dung đã lưu, có khóa chống trùng. Topic/practice chỉ chuyển khi lỗi; course luôn gửi giáo viên; bỏ trống được 0 và không tạo review.
- `GateResultAssembler` khóa theo attempt, phát kết quả partial đúng phần đã chấm (có thể rỗng); khi mọi review xong mới phát một version đầy đủ, giữ thời điểm hoàn thành ban đầu. Course đợi đủ điểm. Không ghi skill_scores tạm.
- `TestExaminerResultService` ghi so sánh, lấy mẫu QA và ráp kết quả trong transaction; TEST không phát `assessment.human-review-completed.v1` sang Learning. Bản xem trước đến muộn giữ nguyên điểm giáo viên.
- Response có awaitingExaminer và examinerReview; kiểm chủ sở hữu trước khi trả trạng thái. Course đang chờ dùng mã 404 RESULT_PENDING_EXAMINER; thi lại cùng đề bị chặn 409 COURSE_TEST_PENDING. Đáp án tuân theo quy tắc practice hoặc kết quả đầy đủ đạt 70%.
- `TestExaminerRecovery` dùng SKIP LOCKED, chạy lặp an toàn, hủy việc cũ bằng UPDATE không phát event và không xóa dữ liệu. Loại attempt ngoài phạm vi được giữ nguyên và ghi log. Scheduler mặc định một phút, mỗi lượt 100 việc.
- Rà các nơi đọc điểm: lịch sử practice không hiển thị phần trăm tạm; thống kê band không nhận skill_scores tạm; thống kê package dùng overall null; lịch sử placement có lọc loại. Xóa attempt đi qua cascade của review link.
- Frontend `TopicTestResultPage.tsx`, adapters/types và xử lý lỗi: màn chờ trung tính, không phần trăm/đạt-trượt; đề chỉ có essay không hiện 0%; mở chủ đề tiếp; hiển thị band, tiêu chí và nhận xét giáo viên. Poll 15 giây, dừng khi đủ điểm hoặc unmount. Course pending có màn chờ và message thi lại đúng backend.

## Kiểm thử

- Docker chạy, phiên bản server 29.1.3. PostgreSQL/Testcontainers thực sự chạy; không gọi LLM/Azure thật.
- Baseline: 25 test backend hiện có trong nhóm gate/hand-over/result pass; nhóm hợp đồng bổ sung pass. Test mới ban đầu đỏ: 2 fail, 5 error. Các case bổ sung tái hiện sai độ chính xác thời gian, DRAFT cũ kẹt, lịch sử partial hiện 0 và essay cũ trống nhưng AI thất bại.
- Focused cuối: `mvn -q -pl services/assessment-service -am '-Dtest=TestExaminerFallbackIntegrationTest,DropGradingPointCostsMigrationTest,GateResultAssemblerTest,JdbcPracticeAttemptReaderTest,FinalizeAssessmentResultUseCaseTest,ArchitectureTest' '-Dsurefire.failIfNoSpecifiedTests=false' test` → 28 pass, 0 fail/error/skip. Riêng TestExaminerFallbackIntegrationTest có 14 case, gồm cạnh tranh hoàn tất/khôi phục, quyền sở hữu, duplicate event và QA.
- Full cuối: `mvn -q -pl services/assessment-service -am test` → exit 0; Assessment 669 pass, shared 231 pass; tổng **900 pass, 0 fail/error, 3 skip**. Ba skip thuộc SupabaseStorageContractTest cần môi trường live opt-in, không tính pass. Log: `course-full-green.log`; Surefire XML xác nhận lại số lượng. Lần full trước có một lỗi kỳ vọng số bảng; đã cập nhật test để kiểm thêm bảng V45 và chạy lại xanh.
- Frontend: `npx.cmd vitest run src/features/learning-path --reporter=dot` → 634 pass. Sau đó thêm hai case polling và review đã chấm trong bài còn pending; chạy `npx.cmd vitest run src/features/learning-path/api/attemptResultAdapter.test.ts src/features/learning-path/api/examinerPendingError.test.ts src/features/learning-path/pages/TopicTestResultPage.test.tsx` → 12 pass, 0 fail/skip (có giao nhau với bộ trước, không cộng tổng).
- `npm.cmd run lint`, `npm.cmd run typecheck`, `npm.cmd run build` → pass, exit 0 sau sửa CSS cuối. Log: `course-frontend-final-checks.log`. Build còn cảnh báo chunk trên 500 kB có sẵn.
- Chrome thực, script `browser-smoke.mjs`: 4/4 pass (partial hỗn hợp, chỉ essay ở 390px, course chờ, nhận xét giáo viên). Đã xem ảnh mobile sau sửa màu: không tràn ngang, không hiện 0%, trạng thái chờ trung tính. Đây là UI smoke bằng dữ liệu tiêm trong bộ kiểm thử, không phải E2E toàn hệ thống. API/DB được kiểm riêng bằng integration tests.
- Graphify update chạy ở cả hai repo; frontend lần cuối báo không đổi topology. SQL extractor thiếu dependency tùy chọn tree_sitter_sql; không cài thêm dependency. Diff check không có lỗi.

## Điều chỉnh triển khai

- Chuẩn hóa completedAt về microsecond trước event đầu để khớp PostgreSQL, giữ timestamp giữa các version chính xác.
- Giữ DRAFT cũ và tạo version mới khi khôi phục, không xóa lịch sử; essay cũ trống được 0 dù job AI đã fail.
- Dùng trường percent nullable hiện có cho lịch sử practice đang chờ; không thêm hợp đồng ngoài danh sách đã duyệt.
- Bổ sung COMPLETED vào TopicStatus và statusMeta vì backend đã có trạng thái này; cần để adapter không dùng trạng thái sai.
- Fixture test API chấm gắn attempt cũ chủ động seed job legacy để tiếp tục kiểm hợp đồng cũ; test mới kiểm luồng standalone.
- Chrome CDP được dùng thay agent-browser CLI bị lỗi kết nối. Lần smoke sau HMR bị lỗi do module fixture không cùng instance; khởi động lại đúng Vite kiểm thử và chạy đủ bốn case pass. Không thay code sản phẩm để xử lý lỗi harness.

## Tự thử trên màn hình

1. Chạy Learning, frontend rồi Assessment với migration mới; dùng học viên và giáo viên ở môi trường thử. Với topic/practice, làm cho dịch vụ chấm không sẵn sàng ở cấu hình test, nộp đề có Writing.
2. Mở kết quả: thấy phần đã chấm, essay chờ, không phần trăm. Thi chủ đề có nút sang chủ đề tiếp; thử cả đề chỉ có essay. Lịch sử/mốc luyện ghi đang chờ chấm.
3. Đăng nhập giáo viên, mở hàng chờ, nhận bài nhãn “Hệ thống gửi”, chấm mọi essay. Kết quả học viên tự cập nhật trong khoảng 15 giây, hiển thị band/tiêu chí/nhận xét; lịch sử thay bằng điểm đầy đủ.
4. Với thi cuối khóa có Writing, kể cả dịch vụ chấm hoạt động, nộp xong thấy màn chờ; bắt đầu lại cùng đề nhận thông báo đang chờ. Giáo viên chấm hết thì có kết quả và thi lại được. Bỏ trống essay cho 0 và không sinh việc chấm.

## Commit

- Backend: `abd2e68d` — `feat: route course test essays to examiner reviews`.
- Frontend: `26a58f2` — `feat: display examiner test results`.
- Không commit thư mục plans hoặc graphify-out; không push, PR, merge hay deploy.
