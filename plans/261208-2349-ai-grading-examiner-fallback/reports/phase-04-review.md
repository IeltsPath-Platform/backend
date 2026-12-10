# Thi đầu vào — kiểm chứng 2026-12-09

## Thay đổi

- `PlacementGradingService`, `SystemExaminerReviews`: essay đã nộp không có band và tám mã lỗi Speaking được chuyển hàng chung trong transaction tạo kết quả đầu. Mỗi kỹ năng đủ bài giáo viên mới công bố version tiếp; dùng lại công thức band/trọng số/trần và giữ completedAt.
- `TestExaminerResultService`: định tuyến bằng AttemptGradingRouter, chỉ ghi so sánh essay/QA cho Writing.
- `PlacementReportAssembler`, result/response: pendingExaminerSkills, band/tiêu chí/nhận xét giáo viên; bản ghi có source submission thật, essay lấy submission đã đóng băng trong job.
- Learning trả NO_SPEECH mà không gọi LLM hay retry khi mọi bản ghi im lặng.
- Web hiện phần chờ, giữ task đã chấm, nhận xét giáo viên và lời báo trước ghi âm; kết quả tự chấm đến muộn cùng band không che nhận xét khác của giáo viên. Không thêm polling.

## Kiểm chứng

- Baseline toàn Assessment/Learning/shared: 3517 pass, 5 skip (2 Azure live, 3 Supabase contract); Docker 29.1.3 hoạt động. Assessment 669, Learning 2617, shared 231 pass. Hai repo đi trước origin/dev ba commit, đúng nhánh, sạch ngoài plans trước khi sửa.
- Test mới đỏ: 11 lỗi assertion/14 ca fallback ở dữ liệu đề hợp lệ; test Learning im lặng đỏ; hai test web trạng thái/lời báo đỏ. Các lỗi setup trước đó (tham số PowerShell, khóa ghi âm, đề chỉ có kỹ năng không ra band) được sửa trong fixture, không đổi quy tắc sản phẩm.
- `mvn -q -pl services/assessment-service -am test`: 685 Assessment + 231 shared pass, 3 Supabase skip, 0 fail/error. Bao gồm ArchitectureTest.
- `mvn -q -pl services/learning-service -am '-Dtest=PlacementSpeakingGradingJobTest,DelayedAssessmentResultIntegrationTest' '-Dsurefire.failIfNoSpecifiedTests=false' test`: 15 pass, 0 fail/skip.
- `PlacementExaminerFallbackIntegrationTest`: kiểm tra cuối 17 pass, 0 fail/skip; Writing một task tự chấm + task giáo viên, hai kho trần, hai kỹ năng/version, tám mã Speaking, bỏ qua mất ghi âm/im lặng, bỏ trống và chỉ khoảng trắng, source bài đóng băng, giữ ghi âm, quyền URL, hoàn tất đồng thời/idempotent. 16 ca trùng với bộ full Assessment phía trên, không cộng như test mới độc lập.
- `npx.cmd vitest run src/features/learning-path/placement src/features/mock-exam --reporter=dot`: 80 pass/18 file, 0 fail/skip. Test cùng band nhưng nhận xét đến muộn đã đỏ trước khi sửa rồi xanh.
- `npm.cmd run lint`, `npm.cmd run typecheck`, `npm.cmd run build`: exit 0. Cảnh báo chunk lớn/plugin timing hiện có.
- Chrome headless với dữ liệu API kiểm thử: 390×900 chờ và 1280×900 giáo viên xong, không tràn ngang; đã mở ảnh kiểm tra. Script `browser-placement.mjs`, ảnh `placement-pending-mobile.png`, `placement-teacher-done.png`. Không gọi AI/Azure thật.
- Graphify update hai repo thành công, gồm lần cập nhật sau ca test cuối; backend báo thiếu parser SQL có sẵn, không cài thêm. `git diff --check` sạch.

## Review theo spec và chất lượng

- Không mở route/event shape ngoài danh sách đã duyệt; pendingExaminerSkills là trường thêm. NO_SPEECH là giá trị đã duyệt.
- Lock theo attempt, link unique, key ổn định; test đồng thời không tạo version trùng. Review xong không phát sự kiện Learning bài luyện cho bài thi.
- Chỉ query DB cục bộ khi tạo/ghép; không giữ transaction khi gọi dịch vụ bên ngoài. URL ghi âm chỉ được cấp cho giáo viên nhận bài.
- Không đổi hành vi paid review. Hồi quy thi thử frontend xanh; xử lý NO_SPEECH ở thi thử sẽ đi trong commit kế tiếp, không bàn giao/deploy riêng commit này.
- Điều chỉnh triển khai so với mô tả: dùng router sẵn có để tránh vòng phụ thuộc; mã lý do hàng chờ giữ enum đã có, mã Speaking chỉ dùng quyết định chuyển bài. Không thay quyết định sản phẩm.

## Thử tay còn cần môi trường đầy đủ

1. Bật worker Speaking, tắt cấu hình AI ở môi trường thử; làm đầu vào có essay và ghi âm, đọc lời báo trước ghi âm.
2. Nộp: kết quả có phần đã chấm và nhãn chờ Writing/Speaking. Vào tài khoản giáo viên, nhận bài hệ thống và nghe/chấm.
3. Chấm đủ Writing rồi tải lại báo cáo: band kỹ năng/tổng cập nhật, còn Speaking chờ. Chấm Speaking rồi tải lại: thấy tiêu chí/nhận xét, hết chờ.
4. Tải lại lộ trình: khóa gợi ý theo band mới. Nếu đã thi đầu vào lần mới hơn thì chấm muộn lần cũ không đổi band hiện tại (đã có integration test).

Đưa lên server cùng thi thử: Learning → web → Assessment; không deploy riêng NO_SPEECH trước consumer thi thử tương ứng. Đã commit riêng mỗi repo; chưa push/deploy.

Commit: backend `3fc41fe9` — `feat(assessment): route placement failures to examiner pool`; frontend `34b4511` — `feat(placement): show examiner grading progress`.
