# Thi thử — kiểm chứng 2026-12-09

## Thay đổi

- `MockExamAiGrading`, `SystemExaminerReviews`: failed essay không trống và Speaking lỗi kỹ thuật tạo review nguồn MOCK cùng transaction kết quả. Key `mock-fallback` ổn định, source submission thật, không credit intent. NO_SPEECH bằng 0; mất ghi âm không gửi.
- V46, `AssessmentResult`, entity/mapper, hai truy vấn lượt và `AssessmentCompletedEventFactory`: tách partial khỏi refundable. Chỉ hoàn khi còn kỹ năng không chấm và không gửi giáo viên được. Dữ liệu partial cũ giữ quyền hoàn/lượt. Phiên bản giáo viên giữ refundable, không phát lại Learning.
- `MockExaminerUseCase`, store/result service: systemSent, 0 credit, không hủy; gửi lại khi đang chờ trả 409 đúng câu tiếng Việt; bỏ qua creditKey null khi hoàn. Trả giáo viên đang giữ bài, không chỉ người được yêu cầu ban đầu.
- `PlacementReportAssembler`, `GetMockResultUseCase`, result/response: ưu tiên band/tiêu chí/nhận xét giáo viên; pendingExaminerSkills chỉ liệt kê kỹ năng còn thiếu band để không đổi đường trả credit. Trường refundable chỉ xuất hiện trên response Mock, không mở rộng hợp đồng Placement.
- Web `MockExamResultPage`, `MockExaminerPanel`, `MockExamLibraryPage`, types: lời giải thích hoàn phí, giữ task đã chấm trong Writing còn chờ, nhãn hệ thống gửi miễn phí, không nút gửi/hủy/đổi cho bài hệ thống. Dùng lại polling hiện có.

## TDD và kiểm chứng

- Baseline Mock backend `mvn -q -pl services/assessment-service -am '-Dtest=Mock*Test,GetMockResultUseCaseTest,StartMockAttemptUseCaseTest' '-Dsurefire.failIfNoSpecifiedTests=false' test`: exit 0 (`mock-baseline.log`). Frontend `npx.cmd vitest run src/features/mock-exam --reporter=dot`: 32 pass/5 file, không skip.
- Test migration mới đỏ vì chưa có refundable. Fixture tích hợp ban đầu sai `is_correct`, thiếu skill và point_cost_snapshot; đã sửa theo schema, không tính các lỗi setup là bằng chứng hành vi. Test hợp lệ tiếp theo bắt mapper thiếu refundable và HTTP 400 thay 409; đã sửa. Ba test frontend mới đỏ rồi xanh. Test paid regrade riêng đỏ vì pendingExaminerSkills làm mất nghĩa band đang có, sau đó xanh.
- Focused cuối: `mvn -q -pl services/assessment-service -am '-Dtest=Mock*Test,GetMockResultUseCaseTest,StartMockAttemptUseCaseTest' '-Dsurefire.failIfNoSpecifiedTests=false' test` → **73 pass, 0 fail/error/skip**. XML snapshot `mock-focused-summary.json`, log `mock-final-focused.log`. Bao gồm 7 fallback integration, 1 migration, 2 null/paid credit closure, 2 paid examiner integration, 5 credit recovery và các test Mock hiện có.
- `npx.cmd vitest run src/features/mock-exam src/features/learning-path/placement --reporter=dot` → **84 pass/18 file, 0 fail/skip** (`mock-frontend-final-tests.log`). Trước đó 83 pass; ca bổ sung tương thích response cũ đã đỏ rồi xanh.
- `npm.cmd run lint`, `npm.cmd run typecheck`, `npm.cmd run build`: exit 0, cả sau chỉnh màu band cuối. Build vẫn cảnh báo chunk/plugin timing hiện có (`mock-frontend-final-checks.log`).
- Chrome CDP dùng component thật và API fixture: pending mobile 390×900, mixed refund và teacher done 1280×900 đều pass DOM checks, không tràn ngang. Đã xem ảnh và sửa class chứa biến màu để band trên panel đọc được. Script `browser-mock.mjs`, ảnh `mock-*.png`. Đây là UI smoke, không phải E2E đăng nhập toàn hệ thống.
- Full cuối `mvn -q -pl services/assessment-service,services/learning-service -am test`: **exit 0; 3545 pass, 0 fail/error, 5 skip**. Assessment 696 pass/0 skip, Learning 2618 pass/2 skip, shared 231 pass/3 skip. Bao gồm ArchitectureTest. Hai skip là AzureSpeechClientLiveTest, ba skip là SupabaseStorageContractTest; không tính pass. Log `mock-full-regression.log`, XML tổng hợp theo thời điểm chạy trong `mock-full-summary.json`. Docker 29.1.3 hoạt động, không gọi LLM/Azure thật.
- Graphify update cả hai repo thành công, gồm lần cập nhật frontend sau test tương thích response cũ; backend vẫn cảnh báo thiếu parser SQL tùy chọn, không cài thêm. Diff check sạch. Chrome/Vite kiểm thử đã dừng; Docker giữ chạy.

## Review theo spec và chất lượng

- Khóa attempt bao trùm tạo review/kết quả, callback trùng không nhân bản việc; nguồn submission là nội dung thực của học viên. Giới hạn 24h kiểm cả count và earliest.
- Review trong transaction chỉ gọi DB; đường paid consume/refund qua cơ chế bền sẵn có không đổi. Null creditKey không tới refundPending.
- Mixed recoverable/unrecoverable giữ refund qua version giáo viên. NO_SPEECH bằng 0 nhưng RECORDING_UNAVAILABLE vẫn thiếu band; bỏ trống không tạo việc thừa.
- Hợp đồng 409 được thêm bằng exception riêng, không đổi InvalidAssessmentState chung đang trả 400. System cancel bị chặn trước thao tác bên trong.
- Bộ báo cáo dùng view nội bộ chung cho hai store, số truy vấn cố định theo báo cáo, không query theo từng essay. Criteria teacher chuyển criterion sang code.
- Chưa sửa hoặc bắt đầu phase 8, 6, 7. Không push/PR/merge/deploy.

## Điều chỉnh so với mô tả

- Khi Writing chờ giáo viên nhưng Speaking mất ghi âm: vẫn báo hoàn phí và chờ Writing, bỏ mệnh đề “Điểm đã trả không được hoàn” để không trái quyết định refund đã chốt.
- Khi chấm lại trả credit, band cũ còn dùng được nên không đưa vào pendingExaminerSkills; có test paid regrade. Không đổi đường gửi/trừ credit.
- Thêm class `pl-page` vào trang Mock để nhận bộ màu của panel dùng chung, sau khi Chrome cho thấy band chữ trắng thiếu nền.
- Dùng DTO chung có Boolean nullable và JsonInclude cho refundable để chỉ Mock thêm trường như hợp đồng đã duyệt.
- Vì web triển khai trước Assessment, chỉ khi server cũ chưa trả refundable mới đọc partial theo nghĩa cũ; server mới luôn quyết hoàn bằng refundable. Có regression test cho cả hai kiểu response.

## Tự thử trên màn hình

1. Ở môi trường thử đầy đủ, bật worker Speaking nhưng tắt cấu hình LLM; vào thư viện thi thử, đọc giải thích phí và bắt đầu lượt Free còn đủ điểm.
2. Làm đủ bốn kỹ năng, nộp bài viết và ghi âm có tiếng. Kết quả hiển thị Listening/Reading, Writing/Speaking chờ giáo viên; điểm không hoàn và lượt 24h vẫn đã dùng. Mỗi phần có nhãn hệ thống gửi miễn phí, không nút gửi/hủy/đổi.
3. Đăng nhập giáo viên, nhận hai bài Writing hoặc phần Speaking ở hàng chung; chấm lần lượt. Quay lại trang kết quả học viên: polling hiện có cập nhật khi kỹ năng chấm xong, hiện band/tiêu chí/nhận xét, đủ bốn kỹ năng mới có overall.
4. Với tài khoản Premium và một lượt được tự chấm thành công, nhờ chấm lại trả credit: vẫn chọn giáo viên, trừ đúng lượt, giữ band cũ trong lúc đợi; band thay khi xong.
5. Ca mất ghi âm cần fixture/lỗi storage trong môi trường thử: bài vẫn có phần chờ Writing nhưng báo hoàn phí và trả lượt. Bản ghi im lặng cho Speaking 0, không gửi/hoàn.

Triển khai bộ commit tới đây: **Learning → frontend → Assessment (Flyway đến V46)**; không triển khai riêng thay đổi NO_SPEECH của Learning mà bỏ consumer Mock tương ứng. Notification chưa đổi; chưa áp dụng triển khai cho phần 8/6/7 chưa thực hiện.

## Commit và điểm tiếp tục

- Backend `6aa5e069` — `feat(assessment): keep mock fees while awaiting examiner reviews`.
- Frontend `3552a5a` — `feat(mock-exam): show examiner fallback and refund status`.
- Cả hai giữ `feat/examiner-grading-fallback`. Plans/Graphify không nằm trong commit; không push, PR, merge hay deploy.
- Dừng sau khi hoàn tất trọn phase 4 và 5 theo mốc được người dùng cho phép. Lượt tiếp tục bắt đầu **phase 8 → 6 → 7**, chạy baseline mới; Assessment migration hiện tới V46. Không coi bảng acceptance tạm là hoàn tất kế hoạch.
