# Rà soát hàng chờ chung

Ngày: 2026-12-09. Hoàn tất, backend commit `827f1376`; frontend commit ghi trong git log cùng tiêu đề `feat: show system examiner review status`.

- Định nghĩa hàng chờ dùng đủ bốn điều kiện của kế hoạch, dùng chung trong danh sách, số đếm, nhận việc, dashboard và trạng thái học viên.
- CTE và UPDATE nhận việc đều kiểm quyền; không đưa việc gắn attempt cũ vào hàng chờ. QA giữ 24 giờ, hàng chung 48 giờ.
- Người giữ cũ không lưu nháp, hoàn tất hoặc gửi lại yêu cầu hoàn tất sau khi bị nhận thay. URL ghi âm kiểm người giữ hiện tại và chủ sở hữu.
- Job nhắc hạn/hủy/hoàn credit giữ điều kiện giáo viên được chỉ định, không tác động hàng chung. Xóa tài khoản giáo viên đã giải phóng việc và nháp đúng nên không cần sửa adapter đó.
- Learning dùng Jackson đọc trực tiếp record Review; thêm systemSent vào record và response là đủ, không sửa RestHumanReviewClient.
- Frontend dùng systemSent từ backend để phân biệt bài hệ thống với bài MOCK trả credit. Nhãn TEST nằm ở reviewLabels.ts dùng chung.
- Lỗi thao tác chọn/hủy/tiếp tục chờ trả 400 qua InvalidAssessmentStateException để giữ đúng câu tiếng Việt. Kế hoạch không quy định HTTP status cho trường hợp này.
- Frontend lint, typecheck, build đã pass; 85 test trong ba file liên quan đã pass. Build có cảnh báo kích thước chunk hiện có.
- `mvn -q -pl services/assessment-service,services/learning-service -am test`: exit 0. Assessment 654 pass, 0 fail/error/skip; Learning 2.605 pass, 0 fail/error, 2 skip; shared 231 pass, 0 fail/error, 3 skip. Log: `../review-full-tests.log`.
- Hai test AzureSpeechClientLiveTest bị skip do thiếu LEARNING_SPEECH_KEY; ba test SupabaseStorageContractTest skip theo điều kiện môi trường. Không tính pass, không cấu hình khóa hoặc gọi dịch vụ thật.
- TDD: baseline Assessment 55 pass, 0 skip; test mới ban đầu đỏ (7 failure do API chưa hỗ trợ), sau sửa 8 test tích hợp hàng chung pass. Test roundtrip systemSent Learning đỏ trước khi thêm trường, xanh sau sửa.

Phase 2 bắt đầu sau khi cả hai repo đã commit phase 1; phase 3–8 chưa được sửa code ở thời điểm ghi nhận này.
