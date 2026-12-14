---
title: Tìm kiếm qua API và cuộn tải thêm trong khu quản trị
status: implemented
priority: P1
effort: large
branch: feat/admin-navigation-search
tags: [admin, search, pagination]
created: 2026-12-11
---

# Tìm kiếm qua API và cuộn tải thêm trong khu quản trị

- Ngày: 2026-12-11.
- Trạng thái: **ĐÃ TRIỂN KHAI SOURCE — người dùng đã duyệt toàn bộ phạm vi và JSON chung ngày 2026-12-11; còn lỗi test Redis và chưa nghiệm thu runtime**.
- Nhánh đang rà soát: `feat/admin-navigation-search` ở backend và frontend.
- Phạm vi: các trang và bộ chọn của ADMIN, CONTENT_AUTHOR, EXAMINER, STAFF_MANAGER, SALES_STAFF.
- Báo cáo chính: [hiện trạng, hợp đồng đề xuất và ma trận API](reports/api-review.md).

## Mục tiêu

Tìm kiếm, lọc, sắp xếp và đếm trên toàn bộ tập dữ liệu được phép xem ở server; frontend tải từng lô khi cuộn. Thanh tìm kiếm trên navigation tìm trong trang/tab hiện tại. Các danh sách trong drawer và bộ chọn cũng dùng API khi dữ liệu có thể tăng.

## Phương án đã được duyệt

1. Bổ sung các endpoint đọc `/search` riêng cho khu quản trị, dùng `q`, bộ lọc nghiệp vụ, `sort`, `size`, `cursor`. Chuẩn phản hồi: `content`, `size`, `hasMore`, `nextCursor`, `totalElements` có thể null. API cũ giữ hợp đồng trong lúc chuyển giao.
2. Chuyển cả người dùng, nhật ký tài khoản, hàng đợi lỗi từ phân trang số sang cuộn tải thêm. Đây là thay đổi quyết định ngày 2026-12-08 tại [quy ước frontend §3](../../../frontend/.sdd/constraints/admin-ui.md).
3. Bao gồm API thống kê độ phủ bài ôn Writing, truy vấn hàng chấm thống nhất, chỉ mục tên giám khảo trong Assessment, tìm cây có ngữ cảnh và tìm metadata queue ở phần giám sát kỹ thuật của Gateway. Giữ API học viên và các hành động nghiệp vụ hiện tại.
4. Dashboard, cấu hình cố định và chi tiết một bản ghi không có tìm kiếm chung; ẩn thanh search tại các trang không có nguồn kết quả phù hợp. Tìm toàn bộ message trong RabbitMQ chưa thuộc phạm vi: chỉ tìm danh sách queue và giữ chức năng xem tối đa 50 message đầu queue.

## Thứ tự thực hiện

| Đợt | Kết quả cần bàn giao | Phụ thuộc |
|---|---|---|
| Hợp đồng | Chốt trường tìm, bộ lọc, sort, cursor, tổng số, quyền; cập nhật tài liệu và quy ước frontend | Phê duyệt của người dùng |
| Content + Library | Catalog, ba thư viện đề, mã lỗi, curriculum/KP, rubric, bản nháp, độ phủ Writing, từ vựng và các bộ chọn | Hợp đồng |
| User + Access | Người dùng, nhật ký, bộ chọn học viên/sales, lô/key, chi tiết tồn kho; nguồn đồng bộ tên giám khảo | Hợp đồng |
| Assessment + Learning | Hàng chấm, bài đã chấm, QA, chất lượng giám khảo, hàng việc; bộ lọc/count thống nhất | User cho chỉ mục tên giám khảo |
| Giám sát kỹ thuật | Tìm dịch vụ và danh sách DLQ qua snapshot có giới hạn ở Gateway | Hợp đồng giám sát |
| Frontend theo từng nhóm | Navbar và bộ lọc gọi API, cuộn tải thêm, bỏ tải toàn bộ/ghép rồi lọc cục bộ | API tương ứng đã sẵn sàng |
| Nghiệm thu | Kiểm tra truy vấn DB, phân quyền, cursor, bộ đếm, tình huống thay đổi dữ liệu; ghi rõ check đã chạy | Các nhóm hoàn tất |

Không sửa migration đã áp dụng. Index và bảng chỉ mục mới dùng migration mới theo số tiếp theo của từng service tại lúc triển khai. Không commit, push hoặc deploy trong lượt triển khai này.

## Tiêu chí chấp nhận

- Bản ghi chỉ xuất hiện ở lô sau vẫn được tìm thấy ngay từ lô đầu của truy vấn mới.
- Mọi filter/sort ở giao diện áp trước phân trang trong server; đếm theo cùng phạm vi quyền và điều kiện.
- Cuộn gửi cursor do server cấp; không tải trước tất cả các trang; lỗi tải thêm giữ danh sách và cho thử lại.
- Không mở rộng quyền truy cập; giữ chấm mù, phạm vi công việc của giám khảo và phạm vi key của sales.
- Không thay hợp đồng học viên, hành vi chấm/claim, phát key, trừ/hoàn point hoặc mastery.
- Backend chạy test hẹp, test service và ArchitectureTest thích hợp. Frontend chỉ typecheck, ESLint, rồi `graphify update .`; không chạy bộ test/build frontend theo yêu cầu hiện tại.
- Kiểm tra tương tác và Network trên trình duyệt bằng tài khoản các vai trò trước bàn giao; báo riêng phần chưa kiểm chứng.

## Tiến độ triển khai và kiểm chứng

| Hạng mục | Trạng thái và bằng chứng |
|---|---|
| Hợp đồng chung, shared backend/frontend | Đã triển khai; 16 test common-search xanh; ESLint hẹp shared xanh. |
| Content và các trang/bộ chọn tương ứng | Đã triển khai; full service xanh 1.540 test, 0 fail/error/skip. [Bàn giao](reports/content-implementation.md). |
| User / Access / Library | Đã triển khai; User full xanh 496, Access full xanh 257, Library full xanh 505; đều 0 failure/error/skip. [Bàn giao](reports/directory-commerce-implementation.md). |
| Assessment / Learning / Gateway | Đã triển khai và sửa tích hợp; Assessment full xanh 767, Gateway full xanh 96; đều 0 failure/error/skip. Learning focused xanh 17; full 2.723 test có 2 lỗi Redis và 2 skip Azure Speech. Redis chạy riêng: 5 pass, 1 error; lỗi khởi tạo kết nối 200 ms trong file test không bị sửa bởi đợt này. |
| Frontend toàn repo | Typecheck và ESLint cuối đều xanh, không warning; Graphify frontend exit0. Không chạy test/build frontend. |
| Kiến trúc và graph | ArchitectureTest cuối xanh 8 kiểm tra trên sáu service. Graphify backend/frontend đều exit0; backend thiếu parser SQL nên 484 file SQL không đóng góp vào graph. |
| Review tích hợp | Đã xử lý ba lỗi được xác nhận trong [review độc lập](reports/integration-review.md): vùng cuộn picker, input tìm kiếm ở quản lý key và metadata giám sát theo danh tính. |
| Runtime / Network / hiệu năng | Chưa kiểm chứng API mới trên stack ứng dụng; Gateway local chưa chạy. Chưa đo EXPLAIN/độ trễ trên dữ liệu lớn. |

Kết quả và giới hạn nghiệm thu nằm tại [báo cáo kiểm chứng](reports/final-verification.md). Trạng thái implemented xác nhận source đã triển khai, không đồng nghĩa toàn bộ test xanh hoặc runtime đã nghiệm thu. Chi tiết các lệnh đã chạy, kết quả ban đầu và retest được lưu tại [báo cáo điều phối](reports/implementation-progress.md). Không commit/push/deploy. Thư mục này chưa tách thành phase files; trạng thái được quản lý bằng bảng trên và ma trận API đã duyệt.
