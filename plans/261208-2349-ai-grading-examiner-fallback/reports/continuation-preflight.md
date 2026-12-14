# Kiểm tra trước khi tiếp tục

Ngày: 2026-12-09. Phạm vi yêu cầu: 4 → 5 → 8 → 6 → 7; không dừng giữa 4 và 5.

- Đã đọc plan, AGENTS hai repo, năm phase theo thứ tự yêu cầu; xem log và diff nhánh so với origin/dev.
- Đã fetch origin/dev ở cả hai repo để xác minh: mỗi nhánh đi trước origin/dev đúng ba commit, không đi sau; HEAD chưa thuộc origin/dev. Cả hai giữ nhánh feat/examiner-grading-fallback.
- Backend HEAD abd2e68d; frontend HEAD 26a58f2. Ba phase trước có đủ ba commit mỗi repo. Chỉ plans chưa commit; frontend sạch. Chưa sửa code.
- Graphify đã query các symbol placement, mock và dịch vụ review trước khi đọc source liên quan.
- Docker server 29.1.3 chạy được.
- Backend baseline: `mvn -q -pl services/assessment-service,services/learning-service -am test` exit 0; log continuation-baseline.log. Assessment 669, Learning 2617, shared 231 pass; 5 skip (2 Azure live, 3 Supabase contract), không tính skip là pass. Chỉ bắt đầu triển khai sau kết quả này.
- Frontend baseline: `npx.cmd vitest run src/features/learning-path/placement src/features/mock-exam --reporter=dot` pass 77 test/18 file, không fail/skip. Lint, typecheck, build đều exit 0; cảnh báo chunk trên 500 kB hiện có.

## Các điểm code thực tế dùng tiếp

- SystemExaminerReviews hiện chỉ nhận ba loại bài trong khóa và Writing; V45 đã có skill và item nullable để mở rộng Speaking. HumanReviewService kiểm bản ghi nguồn TEST như bản ghi thi.
- PlacementGradingService đã có một công thức ghép band, trọng số task và ceiling; cần dùng cùng hàm cho version sau. AssessmentResultCompleter có overload giữ completedAt và chuẩn hóa microsecond.
- TestExaminerResultService hiện chỉ gọi GateResultAssembler và QA Writing; cần định tuyến placement và không ghi essay comparison cho Speaking.
- GateEssayJobStore.JobState có hasContent, nhưng chưa mang submissionId của job; tạo fallback phải lấy bài đã đóng băng trong job, tránh lấy lần nộp mới hơn.
- Placement và mock cùng dùng PlacementResult/PlacementResultResponse, PlacementReportAssembler và SpeakingGradingJob. Phải giữ tương thích trong commit đầu, xử lý NO_SPEECH của mock trong commit kế tiếp trước bàn giao.
- Learning đã có test delayed placement không ghi đè lần thi mới hơn trong DelayedAssessmentResultIntegrationTest.
- Mock dùng partial cho cả phí và lượt 24 giờ; phase 5 phải đổi đủ entity, mapper, hai query đếm lượt và event, giữ quy tắc Learning hiện có.
- Frontend trả PlacementResult trực tiếp ở HTTP client. Các panel hiện bỏ qua cả kỹ năng không band; khi Writing đang chờ phải vẫn dựng các task để đọc phần đã chấm.

## Kiểm chứng dự kiến cho thi đầu vào

- Writing lỗi tạo hàng chung, giữ nội dung/snapshot; kết quả tạm không band Writing; giáo viên chấm ghép trọng số và ceiling đúng, completedAt giữ nguyên.
- Từng mã lỗi Speaking được chuyển; NO_SPEECH/RECORDING_UNAVAILABLE/không bản ghi không chuyển; quyền URL và giữ bản ghi chờ.
- Hai kỹ năng chấm xong lần lượt có version mới cho từng kỹ năng, không mất kỹ năng trước; đồng thời và lặp không tạo trùng.
- Báo cáo ưu tiên nhận xét giáo viên, pendingExaminerSkills đúng; Learning giữ band lần thi mới nhất.
- Job Learning nhận tất cả bản ghi im lặng thì không gọi LLM, trả NO_SPEECH.
- UI: nhãn chờ, phần Writing đã chấm vẫn đọc được, nhận xét giáo viên, lời báo trước khi ghi âm; không thêm polling.
