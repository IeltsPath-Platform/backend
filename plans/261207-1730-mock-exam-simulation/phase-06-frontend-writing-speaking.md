---
phase: 6
title: "Màn thi thử Writing + Speaking và kết quả"
status: in-progress
priority: P1
dependencies: [4, 5]
---

# Phase 6: Writing, Speaking và kết quả

## Đã triển khai

- `MockExamPage` dùng lại `WritingSectionRunner` và `SpeakingSectionRunner` cùng đồng hồ server. Writing có hai task, đếm từ, tự lưu draft khi ngừng gõ, nộp và xử lý hết giờ. Task 1 hiển thị chart từ snapshot.
- Speaking có hướng dẫn, kiểm tra micro, Part 2 chuẩn bị 60 giây, thu âm theo câu, tải ngay khi thu xong. Blob và URL playback giữ trong bộ nhớ của lần mở trang; upload lỗi được thử lại lúc nộp.
- `MockExamResultPage` polling AI có giới hạn; hiển thị bốn band, overall, partial/refund, report và đáp án/giải thích phần khách quan.
- `MockExaminerPanel` nhờ examiner riêng Writing/Speaking, hiện credit trước xác nhận, chỉ Premium, cần đồng ý chia sẻ bản ghi Speaking. Hiện trạng thái, band/nhận xét và thao tác khi examiner quá hạn.
- Đã thêm polling khi examiner `PENDING` và tải lại report khi review kết thúc để band không giữ điểm AI cũ, gồm cả lần tải đầu đã `DONE`; test hồi quy đang được chốt.
- Overview đã có lịch sử band MOCK.

## Kiểm chứng còn lại

- [x] Frontend affected suite cuối: 85 file / 530 test pass trong `codex-mock-fe-final-all-tests.log`, gồm hồi quy UI trong lượt tiếp tục.
- [x] Regression pending → DONE/CANCELLED, lần tải đầu DONE và retry refresh khi lỗi tạm thời; production build (tsc/Vite) và full lint pass sau thay đổi cuối. Còn warning chunk size có sẵn.
- [ ] Một lượt thật đủ bốn kỹ năng từ danh sách tới report với audio và AI thật; examiner đổi band trên trang đang mở.
- [ ] Micro thật, quyền bị từ chối/micro mất, upload lỗi và thử lại, hết giờ lúc đang thu/tải lên, refresh giữa các phần.
- [ ] Audio Listening phát một lần, vị trí sau refresh, lỗi tải audio, trình duyệt chặn autoplay.

## Khoảng cách với yêu cầu ban đầu

- Kiểm tra micro hiện ở màn Speaking sau các phần trước. Preflight micro/audio **trước khi trừ phí bắt đầu cả bài** chưa được xác nhận triển khai.
- Blob chưa upload chỉ giữ trong bộ nhớ của lần mở trang; chưa có bằng chứng khôi phục blob sau refresh/đóng tab. Không mô tả là lưu bền.
- Chưa có bằng chứng độc quyền một thiết bị; khóa server theo kỹ năng/thời hạn không phải cơ chế một phiên duy nhất.

Cần kiểm tra hoặc triển khai trước khi đánh dấu yêu cầu tương ứng hoàn thành. Log mới nhất ở [reports/verification.md](./reports/verification.md).
