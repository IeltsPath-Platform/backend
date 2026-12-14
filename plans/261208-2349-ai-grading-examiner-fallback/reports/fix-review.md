# Sửa lỗi sau review — 2026-12-09

Đầu lượt: cả hai repo ở `feat/examiner-grading-fallback`, code sạch; backend chỉ có `plans/` chưa theo dõi.
Tất cả tám phase trong kế hoạch đã Complete. Không đổi migration, event, dependency hay `useApiResource`.

## Thay đổi và commit

| Lỗi | Đã sửa, file chính | Commit |
| --- | --- | --- |
| Dòng nhắc nguồn chấm | `PlacementResult`, `PlacementResultResponse`, `PlacementReportAssembler`, hai use case đọc kết quả trả `gradedBy` cho từng essay/SpeakingFeedback. Phân biệt hệ thống gửi, Premium nhờ chấm lại, bài tự động, bài chưa điểm/bỏ trống. `learningPath.ts` nhận trường tùy chọn; `ReportSkillPanels.tsx` hiện một dòng nhắc trên bài tự động, không hiện trên bài giáo viên, kể cả task trộn nguồn. | Backend `a17647b4`; frontend `24d5429` |
| Mất chi tiết nhận xét | `PlacementResultView.tsx` bỏ so câu tóm tắt, dùng nguồn chấm và trạng thái chờ. Không hiện chi tiết/nút báo cáo tự động cho bài giáo viên hoặc đang chờ, kể cả dữ liệu đến muộn. Giữ kiểm tra band của Writing để tránh ghép nhầm phiên bản. | Frontend `3187e0e` |
| Nháy màn chờ | `TopicTestResultPage.tsx` chuyển riêng mã chờ giáo viên thành trạng thái dữ liệu của trang: giữ màn chờ trong lúc tải lại, chuyển sang kết quả khi có điểm; lỗi khác vẫn qua `ApiErrorState`. | Frontend `1abb594` |
| Rollback cả lô cứu bài | `TestExaminerRecovery`, `TestExaminerReviewStore`, `JdbcTestExaminerReviewStore`: lấy tối đa 100 ID, mỗi ID kiểm lại điều kiện và khóa `FOR UPDATE OF j SKIP LOCKED` trong transaction `REQUIRES_NEW`. Bài lỗi rollback riêng, chỉ log ID/loại lỗi rồi tiếp tục. | Backend `69863c53` |

Đã cập nhật hai contract placement/mock, dòng phê duyệt bổ sung trong `plan.md`, và bảng scheduler trong
`docs/system-architecture.md`. Các phase giữ trạng thái Complete. Không có thay đổi ngoài bốn lỗi được giao.

## Test đỏ → xanh

Mỗi lỗi đều thêm test trước khi sửa code. Log nằm cùng thư mục với báo cáo, tên `fix-*.log`.

| Bộ test | Trước sửa | Sau sửa |
| --- | --- | --- |
| `PlacementReportAssemblerTest,ResultGradingSourceTest` | 3 pass, 5 fail, 0 error/skip | Mở rộng thêm hai use case và DTO: **15 pass**, 0 fail/error/skip |
| `ReportSkillPanels.source.test.tsx` | 3 pass, 6 fail | Toàn bộ `ReportSkillPanels*`: **17 pass**, 0 fail/skip |
| `PlacementResultView.test.tsx` | 14 pass, 4 fail | **18 pass**, 0 fail/skip |
| `TopicTestResultPage.test.tsx` | 9 pass, 3 fail do màn chờ biến mất khi refresh | **12 pass**, 0 fail/skip |
| `TestExaminerRecoveryIntegrationTest` | 2 fail, 1 error, 0 skip trên PostgreSQL thật | Cùng `TestExaminerFallbackIntegrationTest`: **17 pass**, 0 fail/error/skip |

Lượt đầu sau sửa màn chờ còn 2 lỗi trong test mới: spy bắt cả timer 50 ms của Testing Library và assertion dùng
nguyên câu lỗi thay vì thông báo `SERVER_ERROR` chung hiện có. Đã giới hạn assertion vào timer 15 giây và thông báo
thật; không đổi hành vi lỗi chung. Sau đó 12/12 xanh.

Các lệnh tập trung đã chạy (tại repo tương ứng):

```powershell
mvn -B -ntp -pl services/assessment-service -am '-Dtest=PlacementReportAssemblerTest,ResultGradingSourceTest' '-Dsurefire.failIfNoSpecifiedTests=false' test
mvn -B -ntp -pl services/assessment-service -am '-Dtest=PlacementReportAssemblerTest,ResultGradingSourceTest,GetPlacementResultUseCaseTest,GetMockResultUseCaseTest,PlacementResultResponseTest' '-Dsurefire.failIfNoSpecifiedTests=false' test
mvn -B -ntp -pl services/assessment-service -am '-Dtest=TestExaminerRecoveryIntegrationTest' '-Dsurefire.failIfNoSpecifiedTests=false' test
mvn -B -ntp -pl services/assessment-service -am '-Dtest=TestExaminerRecoveryIntegrationTest,TestExaminerFallbackIntegrationTest' '-Dsurefire.failIfNoSpecifiedTests=false' test
npx.cmd vitest run src/features/learning-path/placement/ReportSkillPanels.source.test.tsx --maxWorkers=1
npx.cmd vitest run src/features/learning-path/placement/ReportSkillPanels --maxWorkers=1
npx.cmd vitest run src/features/learning-path/placement/PlacementResultView.test.tsx --maxWorkers=1
npx.cmd vitest run src/features/learning-path/pages/TopicTestResultPage.test.tsx --maxWorkers=1
```

## Kiểm tra cuối

Docker Desktop 29.1.3 đang chạy; Maven chạy ngoài sandbox để truy cập daemon. Các test recovery dùng Testcontainers,
kiểm chứng rollback riêng, worker khác xử lý bài không khóa, không tạo review trùng, và transaction độc lập với caller.

```powershell
mvn -B -ntp -pl services/assessment-service -am '-Dtest=PlacementReportAssemblerTest,ResultGradingSourceTest,PlacementResultResponseTest,GetPlacementResultUseCaseTest,PlacementGradingServiceTest,PlacementExaminerFallbackIntegrationTest,GetMockResultUseCaseTest,MockExamGradingServiceTest,MockExamAiGradingTest,MockExamFallbackIntegrationTest,MockExaminerIntegrationTest,GateResultAssemblerTest,GateEssayGradingIntegrationTest,CourseGatePolicyIntegrationTest,TestExaminerFallbackIntegrationTest,TestExaminerRecoveryIntegrationTest,ArchitectureTest' '-Dsurefire.failIfNoSpecifiedTests=false' test
npx.cmd vitest run src/features/learning-path src/features/mock-exam --maxWorkers=1
npm.cmd run lint
npm.cmd run typecheck
npm.cmd run build
```

- Backend lượt cuối: **117 pass, 0 fail/error/skip**, exit 0, 2 phút 15 giây, gồm `ArchitectureTest` (`fix-backend-related.log`). Không chạy toàn bộ backend; không sửa `common-events` nên không chạy riêng bộ test của module đó.
- Frontend: **694 pass / 100 file, 0 fail/skip**, 171,03 giây (`fix-frontend-related.log`).
- Lint, typecheck, build: **pass**, exit 0. Build có cảnh báo kích thước chunk và thời gian plugin; không đổi cấu hình build.
- `graphify update .`: **pass ở cả hai repo**, exit 0. Backend cảnh báo thiếu parser SQL tùy chọn; cả hai có nhãn community cần cập nhật. Không cài thêm parser hay gọi LLM để đổi nhãn; không commit output graph hoặc thư mục plans.

## Cách thử tay và giới hạn

1. Mở kết quả đầu vào và thi thử đã chấm tự động: Writing/Speaking có một dòng nhắc; Writing có chi tiết không bị lặp. Với một task giáo viên và một task tự động, chỉ task tự động có dòng nhắc.
2. Mở kết quả giáo viên chấm, gồm yêu cầu Premium chấm lại: không có dòng nhắc nguồn tự động. Speaking có mã lỗi trong tóm tắt vẫn mở được nhận xét chi tiết và nút báo cáo nếu `gradedBy=AI`; bài đang chờ/đã chấm bởi giáo viên không hiện chi tiết đến muộn.
3. Nộp thi cuối khóa còn chờ giáo viên; giữ màn hình qua nhiều chu kỳ 15 giây (có thể dùng Network throttling): màn chờ giữ nguyên. Giáo viên chấm xong thì chuyển sang kết quả. Mô phỏng API lỗi khác thì vẫn hiện màn lỗi và nút thử lại.
4. Cơ chế cứu bài đã kiểm bằng PostgreSQL/Testcontainers; khi thử toàn hệ thống, dùng dữ liệu thử riêng và xác nhận một bài lỗi không ngăn các bài khác vào hàng giáo viên, log chỉ có ID/loại lỗi.

Chưa chạy E2E bằng trình duyệt với toàn hệ thống, chưa thử LLM/Azure/SMTP thật và chưa deploy nhiều instance thật.
Frontend được kiểm bằng Vitest/jsdom; cạnh tranh worker đã kiểm trên PostgreSQL thật. Khi phát hành bản sửa, đưa
Assessment có `gradedBy` lên trước frontend để web phân biệt chắc chắn kết quả giáo viên; không cần migration mới.
Không push, mở PR, merge hay deploy. Báo cáo và plan giữ ngoài commit theo yêu cầu.
