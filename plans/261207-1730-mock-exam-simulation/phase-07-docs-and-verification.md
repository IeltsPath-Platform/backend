---
phase: 7
title: "Tài liệu và kiểm chứng"
status: in-progress
priority: P1
dependencies: [1, 2, 3, 4, 5, 6]
---

# Phase 7: Tài liệu và kiểm chứng

## Tài liệu và dữ liệu demo

- [x] `docs/contracts/mock-exam-v1.md` mô tả route, giờ server/grace, phí 12 point Free, giới hạn 1/3 lượt 24h, partial/refund, examiner Premium credits và cập nhật band.
- [x] Đối chiếu plan/phase với implementation: bỏ mô tả examiner bị hoãn và đề xuất Free trả point; giữ kiểm chứng chưa làm ở trạng thái mở.
- [x] Content V171 tạo `MOCK-01`–`MOCK-05`, đề thứ năm Premium. Clone câu hỏi `EXAM` từ thư viện luyện đề, dùng chung passage/audio/chart; đây không phải năm đề độc lập mới.
- [x] Contract mock/human-review, architecture và deployment đã thêm intent V43, terminal key V23, service-only consume/close, recovery 30000 ms/batch100 và `refundPending`.
- [x] Đối chiếu README Assessment/Access, AGENTS, event và authoring docs: cập nhật durable credit, ngoại lệ event của MOCK examiner, partial AI và luật publish/archive MOCK; không sửa migration đã áp dụng.
- [x] Tạo [reports/verification.md](./reports/verification.md) với nguồn log và giới hạn kiểm chứng.

## Kiểm chứng

- [ ] Chốt Assessment full suite sau sửa fixture và credit/reconcile.
- [ ] Chốt Content rerun có V171; suite trước sửa không thay cho suite sau sửa mới.
- [x] Focused actual PostgreSQL compensation/recovery: Assessment 5 và Access 11 (6 mới + 5 legacy) pass.
- [ ] Chốt full Access/Assessment sau source freeze; phase 5 giữ mở tới khi kiểm chứng còn lại xong.
- [x] Frontend affected suite 85 file/530 test, production build/typecheck và full lint pass sau thay đổi cuối; xem log ở báo cáo.
- [ ] Chạy tay đủ bốn kỹ năng với AI/audio/micro thật, hết giờ tự nộp, refresh, Free/Premium limit, Premium-only exam, lỗi mạng khi upload.
- [ ] Chạy tay nhờ/hủy examiner và cập nhật band, hoàn credit khi lỗi hoặc đồng thời.
- [ ] Xác nhận hoặc triển khai preflight micro/audio trước thu phí; xác nhận hai thiết bị và blob chưa upload sau refresh.

## Tích hợp và deploy

Làm trên `feat/mock-exam` ở cả hai repo, tích hợp vào `dev` theo quy tắc repo. Không tuyên bố deploy/merge khi mới test local.

Thứ tự **Access → Assessment → Content → Learning → frontend** khi triển khai phần credit compensation mới. Access phải hỗ trợ internal contract trước Assessment consumer mới. Assessment V40 kiểm dữ liệu QUIZ trước Content V170 xóa package. Content V171 cần nguồn practice/asset có sẵn. Build artifact `common-events` cùng service dùng trường `partial`. Chốt số migration/config tài chính theo implementation cuối; xem báo cáo kiểm chứng.
