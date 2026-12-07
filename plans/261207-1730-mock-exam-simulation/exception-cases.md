# Trường hợp ngoại lệ của thi thử

Mỗi dòng: tình huống → hành vi yêu cầu → phase làm. Đây không phải danh sách đã kiểm chứng xong; xem [reports/verification.md](./reports/verification.md) cho bằng chứng và khoảng cách triển khai.

## Nguyên tắc chung

- **Trả trước**: phí lượt thi (Free) trừ lúc bắt đầu, trước khi tạo lượt. Tự nộp, chấm AI, tính band không bao giờ cần trừ điểm thêm.
- **Server quyết định giờ**: mọi request tới sau hạn đều khóa phần đó trước rồi mới xử lý, nên kết quả đúng kể cả khi lịch tự nộp chạy trễ.
- **Mọi lệnh gọi Access idempotent** theo khoá của lượt (trừ, hoàn) hoặc của lượt và kỹ năng (nhờ examiner); không gọi Access trong transaction.
- **Bài đã làm không bị mất vì lỗi của hệ thống**: lỗi chấm thì hoàn phí, không bắt học viên chịu.

## A. Phí, điểm, quyền

| # | Tình huống | Xử lý | Phase |
| --- | --- | --- | --- |
| A1 | Free không đủ điểm lúc bắt đầu | Từ chối bắt đầu, báo thiếu bao nhiêu điểm; không tạo lượt, không tính vào giới hạn 24h. | 3 |
| A2 | Đủ điểm lúc bắt đầu, tiêu hết điểm ở chỗ khác trong lúc thi | Không ảnh hưởng: phí đã trả trước. Tự nộp và chấm bình thường. | 3 |
| A3 | Trừ điểm thành công nhưng tạo lượt lỗi | Ghi ý định `PENDING` trước khi gọi Access (như mở khoá khoá học), job đối soát hoàn điểm hoặc hoàn tất lượt. | 3 |
| A4 | Access không trả lời lúc bắt đầu | Không cho bắt đầu, báo thử lại; thử lại dùng cùng khoá nên không trừ hai lần. | 3 |
| A5 | Bấm "Bắt đầu" hai lần, hai tab | Một học viên chỉ có một lượt thi thử đang mở; lần bấm sau trả lại lượt đang mở, không trừ thêm. | 3 |
| A6 | Premium hết hạn trong lúc thi | Lượt tiếp tục với quyền lúc bắt đầu (đề premium vẫn làm xong, không trừ điểm). | 3 |
| A7 | Premium hết hạn trước khi nhờ examiner | Theo quyền lúc nhờ: chỉ dùng credit Premium; không chuyển sang thu point Free. | 5 |
| A8 | Free nhờ examiner | Từ chối theo luồng credit Premium hiện có, không trừ point. | 5 |
| A9 | Premium hết credit giám khảo | Từ chối, báo hết hạn mức; vẫn giữ điểm AI. | 5 |
| A10 | Bấm nhờ examiner hai lần | Idempotent theo lượt và kỹ năng; một yêu cầu, một lần trừ. | 5 |
| A11 | Giới hạn 24h đếm thế nào | Đếm lượt đã bắt đầu trong 24h gần nhất; lượt được hoàn thì trả lại lượt. | 3 |

## B. Giờ và tự nộp

| # | Tình huống | Xử lý | Phase |
| --- | --- | --- | --- |
| B1 | Phần sau bắt đầu tính giờ lúc nào | Đã chốt: liền mạch, phần trước khóa là đồng hồ phần sau chạy ngay, kể cả Speaking sau Writing. | 3 |
| B2 | Đóng trình duyệt giữa chừng | Server tự khóa và nộp từng phần theo hạn (theo B1, các phần sau cũng hết giờ lần lượt). | 3 |
| B3 | Bỏ ngang cả bài | Đã chốt: chấm phần đã làm, **không hoàn phí** chỉ vì tự bỏ; phần trống không gọi AI (E3). Lỗi chấm hệ thống vẫn theo E1. | 3, 5 |
| B4 | Mất mạng giữa chừng | Câu trả lời lưu liên tục; khi có mạng lại, tải lượt, lấy giờ server, khôi phục câu trả lời. Phần gõ khi mất mạng gửi lại nếu còn trong hạn cộng grace. | 3, 4 |
| B5 | Lưu tới sau hạn | Trong grace (cấu hình): nhận. Sau grace: từ chối, client báo "đã hết giờ" và chuyển phần sau. | 3 |
| B6 | Đồng hồ máy học viên sai | Client tính lệch theo giờ server lúc tải và định kỳ; không dùng giờ máy. | 4 |
| B7 | Hai thiết bị cùng làm một lượt | Yêu cầu một phiên độc quyền chưa có bằng chứng triển khai. Server kiểm kỹ năng đang mở và deadline; cần xác nhận/triển khai trước khi đóng mục này. | 3, 4 |
| B8 | Lịch tự nộp chạy trễ hoặc server khởi động lại | Lần chạy sau xử lý mọi lượt quá hạn; request của học viên cũng khóa phần quá hạn trước khi xử lý. | 3 |
| B9 | Nhiều bản Assessment cùng chạy lịch | Khóa dòng (`FOR UPDATE SKIP LOCKED`), một lượt chỉ được nộp một lần. | 3 |
| B10 | Nộp sớm một phần | Khóa phần đó, phần sau chạy ngay (theo B1). | 3 |

## C. Listening

| # | Tình huống | Xử lý | Phase |
| --- | --- | --- | --- |
| C1 | Không tải được audio trước khi thi | Yêu cầu preflight trước trừ phí; chưa xác nhận triển khai, còn mở kiểm chứng. | 4 |
| C2 | Audio lỗi giữa chừng | Cho tải lại và phát tiếp từ vị trí đang nghe, một lần; đồng hồ vẫn chạy. | 4 |
| C3 | Trình duyệt chặn tự phát | Nút "Bắt đầu" là thao tác của người dùng nên mở được audio. | 4 |

## D. Speaking

| # | Tình huống | Xử lý | Phase |
| --- | --- | --- | --- |
| D1 | Micro bị từ chối hoặc không có | Preflight **trước khi trừ phí cả bài** chưa xác nhận triển khai; hiện micro test ở màn Speaking. Còn mở. | 6 |
| D2 | Micro mất giữa lúc thi | Phần đó coi như không trả lời, đi tiếp phần sau. | 6 |
| D3 | Tải bản ghi lên thất bại | Blob giữ trong bộ nhớ lần mở trang, upload sớm và thử lại lúc nộp. Chưa xác nhận retry nền liên tục hoặc blob tồn tại sau refresh; kiểm tay tới hạn cộng grace còn mở. | 6 |
| D4 | Bản ghi quá lớn | Client giới hạn thời lượng từng phần để không vượt `max-recording-bytes` (10 MB). | 6 |
| D5 | Bản ghi im lặng hoặc quá ngắn | AI chấm như có; không cho nhờ examiner phần đó. | 5 |

## E. Chấm

| # | Tình huống | Xử lý | Phase |
| --- | --- | --- | --- |
| E1 | AI chấm lỗi hết số lần thử (Writing hoặc Speaking) | Đã chốt: kết quả partial hiện band đã có, **hoàn phí và trả lượt 24h**. | 5 |
| E2 | Giới hạn chấm AI mỗi ngày của học viên | Chấm thi thử **không tính** vào hạn 20 essay hay 5 Speaking mỗi ngày; nếu tính thì tự nộp có thể bị từ chối chấm. Thi thử có giới hạn lượt riêng. | 5 |
| E3 | Phần Writing trống, Speaking không có bản ghi | Không gọi AI, cho band 0 phần đó theo cách IELTS chấm bài trống. | 5 |
| E4 | Essay dưới số từ tối thiểu | AI vẫn chấm (IELTS trừ điểm bài thiếu chữ). | 5 |
| E5 | Examiner không nhận, quá hạn, bị hủy | Hoàn credit theo luật human review, giữ band AI cho phần chưa được examiner chấm. Đang sửa/kiểm chứng đồng thời và hoàn credit bị gián đoạn. | 5 |
| E6 | Examiner cho điểm thấp hơn AI | Vẫn thay điểm AI, tính lại band tổng. | 5 |
| E7 | Báo cáo kết quả AI sai cho bài thi thử | Không mở; đường sửa điểm là nhờ examiner. | 5 |

## F. Đề và tài khoản

| # | Tình huống | Xử lý | Phase |
| --- | --- | --- | --- |
| F1 | Đề bị lưu trữ hoặc gỡ trong lúc thi | Lượt dùng bản snapshot lúc bắt đầu, làm tiếp bình thường. | 3 |
| F2 | Đề không đủ 4 kỹ năng (đề cũ) | Không cho bắt đầu (Content chặn lúc publish; Assessment kiểm lại lúc bắt đầu). | 2, 3 |
| F3 | Xoá tài khoản giữa lúc thi | Lượt bị hủy theo luồng xoá tài khoản sẵn có; không hoàn. | 3 |
