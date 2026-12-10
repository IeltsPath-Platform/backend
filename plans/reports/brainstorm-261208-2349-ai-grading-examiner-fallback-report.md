# Thiết kế: AI chấm lỗi thì giáo viên chấm

Ngày chốt: 2026-12-08. Phạm vi code: backend và frontend. Chưa sửa code.

## 1. Vấn đề

Khi AI hoặc Azure lỗi, học viên không có điểm cho phần đó. Chỉ bài thi trong khóa có "chuyển giáo viên", và theo code thì
đường này không tới được ai.

## 2. Hiện trạng (đọc code, chưa chạy thử)

| Chỗ AI chấm | Khi lỗi | Tự thử lại |
| --- | --- | --- |
| Thi đầu vào Writing, Speaking | Ra kết quả thiếu kỹ năng đó (`partial`) | Writing 4 lần, Speaking 3 lần |
| Thi chủ đề, practice test (Writing) | `EssayGradingHandOver` tạo việc HUMAN; kết quả cả bài chờ việc đó | 4 lần |
| Thi cuối khóa (Writing) | Giáo viên luôn chấm (`COURSE_GATE_POLICY`) | — |
| Thi thử | Kết quả `partial`, hoàn point, không tính lượt 24 giờ | 4 lần / 3 lần |
| Writing bài học, luyện tập, tự do | `FAILED`, không trừ point, gửi lại tay | Không |
| Speaking luyện tập | `NEEDS_EXAMINER`, chỉ báo lỗi, không gửi ai | 3 lần |
| Bài ôn viết ngắn | `FAILED`, gửi lại tay | Không |

Lỗi có sẵn: việc HUMAN do hệ thống tạo có `requested_examiner_id` null. Từ migration V17 (không có hàng chờ chung) giáo viên
chỉ thấy và claim việc có `requested_examiner_id` là mình, còn web chỉ cho học viên **đổi** giáo viên khi quá hạn, không cho
chọn lần đầu. Vì vậy Writing của thi cuối khóa (kể cả khi AI không lỗi) và essay AI lỗi của thi chủ đề, practice test không
bao giờ được chấm, và bài thi không bao giờ có kết quả.

Thêm: màn giáo viên không chấm được bất kỳ việc nào gắn với một bài thi (chỉ chấm được "bài gửi giáo viên chấm" độc
lập). Vì vậy việc hệ thống gửi phải được đóng gói thành bài độc lập, như thi thử đang làm.

Phía Learning: kết quả chấm sau (version 2) của thi chủ đề và practice test hiện không cập nhật được điểm; bản chấm muộn
của lần thi đầu vào cũ có thể đè band của lần mới.

## 3. Quyết định đã chốt

| Việc | Quyết định |
| --- | --- |
| Phạm vi | Mọi chỗ AI chấm |
| Bài thi AI lỗi (đầu vào, chủ đề, practice test, thi thử) | Tự chuyển giáo viên, không giới hạn |
| Bài luyện AI lỗi (bài học, luyện tập, tự do, Speaking luyện) | Hai nút "Thử lại" và "Gửi giáo viên chấm"; gửi miễn phí tối đa 2 bài mỗi ngày (Premium 4), tính chung Writing và Speaking |
| Bài ôn viết ngắn | Chỉ thử lại, giữ luật chỉ AI chấm |
| Point và credit | Không trừ, vì là lỗi hệ thống |
| Giao việc | Hàng chờ chung cho việc do hệ thống tạo; giáo viên nào rảnh thì nhận |
| Thi cuối khóa | Vào cùng hàng chờ chung (sửa lỗi kẹt); vẫn chờ giáo viên mới có kết quả |
| Thi đầu vào trong lúc chờ | Hiện ngay kết quả phần đã chấm, giáo viên chấm xong thì cập nhật band và gợi ý khóa |
| Thi chủ đề trong lúc chờ | Trả kết quả phần đã chấm, mở chủ đề tiếp theo, cập nhật điểm sau; đề chỉ có bài viết cũng mở |
| Báo giáo viên | Email gộp mỗi giờ khi có bài mới |
| Quá 48 giờ chưa ai nhận | Đánh dấu quá hạn, email nhắc giáo viên, không tự hủy |
| KP của đề ở Writing dài | Giáo viên đánh đạt/chưa đạt từng KP (tối đa 4) |
| KP trượt ở Writing ngắn | Tạo bài ôn như AI |
| Gửi giáo viên ở bộ luyện của bài học | Chờ chấm xong mới nộp bộ; hỏi xác nhận trước khi gửi |

Yêu cầu giáo viên do học viên tự gửi (có credit) giữ cách gửi: học viên chọn giáo viên, không vào hàng chờ chung. Hai
dòng KP áp cho cả loại này.

## 4. Phương án giao việc đã cân nhắc

- **Hàng chờ chung (chọn):** ít việc nhất, gỡ luôn bài đang kẹt. Đổi quy định "không có hàng chờ chung" của V17, chỉ cho việc
  hệ thống tạo. Rủi ro: không ai chủ động nhận; giảm bằng đánh dấu quá hạn và email.
- Hệ thống tự giao cho giáo viên ít việc nhất: có người chịu trách nhiệm, nhưng thêm tác vụ nền và trạng thái "không ai còn nhận".
- Học viên tự chọn: giữ quy định cũ, nhưng không tự động.

## 5. "Lỗi kỹ thuật"

Chuyển giáo viên (sau khi hết lượt tự thử lại ở nơi có thử lại):

- AI không phản hồi, quá thời gian, quá tải: `LLM_UNAVAILABLE`, `AI_BUSY`
- AI trả kết quả hỏng: `INVALID_GRADE`, `INVALID_RESULT`
- Chưa cấu hình: `NOT_CONFIGURED`
- Azure lỗi hoặc trả kết quả hỏng: `SPEECH_UNAVAILABLE`, `SPEECH_RESULT_INVALID`, `SPEECH_FAILED`
- Không đọc được thang chấm, prompt; tiến trình bỏ dở (mất ghi âm `RECORDING_UNAVAILABLE` thì không gửi được): `INTERNAL_FAILURE`,
  `RUBRIC_UNAVAILABLE`, `RUBRIC_UNUSABLE`, `PROMPT_VERSION_UNAVAILABLE`, `GRADING_ABANDONED`, `MAX_ATTEMPTS_REACHED`
- Gửi lại vẫn lỗi: `INVALID_PROMPT`, `TRANSCRIPT_TOO_LONG`

Không chuyển: `DAILY_LIMIT_REACHED` (trừ bài thi, giữ như hiện nay vì không thi lại chỉ để được chấm), ghi âm không có tiếng,
bài bị chặn lúc gửi (trống, quá ngắn, quá dài), `PAYMENT_PENDING` (đã chấm xong), bản ghi gửi dở, `INSTANCE_STOPPED`.

## 6. Thứ tự làm

Chi tiết: [plan](../261208-2349-ai-grading-examiner-fallback/plan.md). Khi lệch về cách làm hoặc có thêm mặc định (đồng ý gửi
ghi âm, chặn thi cuối trùng...), `plan.md` và các phase là bản đúng.

1. Hàng chờ chung trong Assessment và màn giáo viên.
2. Learning nhận điểm chấm sau (triển khai trước Assessment).
3. Bài thi trong khóa, gồm cả việc đang kẹt đã có trong DB.
4. Thi đầu vào Writing và Speaking (giáo viên chấm được bản ghi qua bài độc lập; chỉ cần cho phép bản ghi của bài thi).
5. Thi thử.
6. Bài luyện: hai nút, giới hạn 2 bài mỗi ngày (Premium 4), gửi không tốn credit.
7. Báo giáo viên: bài mới (gộp mỗi giờ) và bài quá hạn.
8. KP khi giáo viên chấm (độc lập, nên làm trước bước 6).

## 7. Tiêu chí nghiệm thu

- Tắt cấu hình AI, nộp bài thi chủ đề có Writing: giáo viên thấy việc trong hàng chờ, nhận và chấm được; học viên thấy điểm
  phần còn lại ngay và chủ đề tiếp theo đã mở.
- Nộp thi cuối khóa có Writing khi AI chạy bình thường: giáo viên nhận được việc; chấm xong thì có kết quả.
- Tắt AI, làm thi đầu vào: có kết quả tạm; giáo viên chấm xong thì band và khóa gợi ý đổi.
- Tắt AI, gửi 3 bài luyện cho giáo viên trong một ngày: bài thứ ba bị từ chối bằng thông báo tiếng Việt; point và credit
  không đổi.
- Hai giáo viên cùng nhận một việc: chỉ một người được.
- Yêu cầu giáo viên có credit giữ nguyên cách gửi và trừ lượt.
- Giáo viên đánh được từng KP của đề; KP trượt ở Writing ngắn sinh bài ôn.

## 8. Rủi ro

- AI sập lâu: bài thi dồn vào hàng chờ không giới hạn. Chấp nhận; theo dõi bằng số việc quá hạn.
- Thi thử: phần lỗi đã gửi giáo viên thì không hoàn point và vẫn tính lượt 24 giờ; học viên đã trả point phụ thuộc vào
  việc có giáo viên chấm. Chỉ hoàn khi không gửi giáo viên được.
- Cập nhật kết quả sau khi đã mở chủ đề tiếp: điểm khóa và mastery phải thay bằng chứng theo `result_version`, không cộng đôi.
- Việc hệ thống tạo không được đi vào tự hủy và hoàn credit của yêu cầu quá hạn (không có credit để hoàn).

## 9. Ngoài phạm vi

Bài ôn gửi giáo viên; tự giao việc; đổi quyền chọn giáo viên của yêu cầu trả phí; đổi thang chấm hay prompt AI.

## Câu hỏi còn mở

Không có câu nào chặn việc lập kế hoạch. Sơ đồ thi đầu vào trong báo cáo cần thêm nhánh "AI lỗi → giáo viên chấm" sau khi làm xong.
