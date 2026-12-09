---
phase: 2
title: "Soạn đề mock và quyền Premium (Content)"
status: completed
priority: P1
dependencies: [1]
---

# Phase 2: Soạn đề mock và quyền Premium

## Cơ sở lúc lập kế hoạch (đã thay đổi bởi implementation)
`MOCK_TEST` tạo được qua form package chung; publish chỉ kiểm câu hỏi có mục đích `EXAM` và không dùng chỗ khác. Không có luật riêng: không bắt đủ 4 kỹ năng, không bắt thời lượng mỗi section, không kiểm Speaking; không lưu trữ (archive) được (`requireArchivable` chỉ cho `PRACTICE_TEST` và `PLACEMENT_TEST`); admin không có trang thư viện đề thi thử.

## Việc cần làm
- **Luật publish MOCK_TEST** (`MockTestPublishRules`): đủ bốn kỹ năng Listening, Reading, Writing, Speaking theo thứ tự, các part cùng kỹ năng liền nhau. Section đầu mỗi kỹ năng có `timeLimitSeconds` > 0, section sau dùng chung đồng hồ và không đặt thời gian riêng. Listening có audio; Reading có passage; Writing/Speaking có spec chấm được. Lỗi tiếng Việt nêu phần thiếu/sai.
- **Lưu trữ**: cho archive `MOCK_TEST` (sửa `requireArchivable`).
- **Quyền Premium**: package dùng `required_feature_key`; catalog trả `premiumOnly`, Assessment kiểm quyền khi bắt đầu lượt.
- **Admin**: trang "Thư viện đề thi thử" (route `/content-author/mock-tests`, menu `adminMenu.ts`), danh sách, tạo, sửa, publish, archive, tag premium; editor section hiện giờ và cảnh báo thiếu kỹ năng.
- **Giờ của đề**: giá trị mặc định L 30', R 60', W 60' điền sẵn khi tạo đề nhưng sửa được; Speaking có thời lượng ước tính cho cả bài.

## Kiểm chứng
Test publish cho từng lỗi (thiếu kỹ năng, thiếu giờ, sai thứ tự, thiếu audio, không có Speaking); đề hợp lệ publish được và lưu trữ được; test trang admin.

## Rủi ro
Mỗi câu hỏi chỉ dùng được trong một package đã publish, nên mỗi đề mock cần câu hỏi `EXAM` riêng. Content V171 đã thêm năm đề demo đủ bốn kỹ năng, đề thứ năm Premium. Câu hỏi clone từ practice, passage/audio/chart dùng chung; không phải năm bộ nội dung mới độc lập. Xem [reports/verification.md](./reports/verification.md) cho kiểm chứng seed.
