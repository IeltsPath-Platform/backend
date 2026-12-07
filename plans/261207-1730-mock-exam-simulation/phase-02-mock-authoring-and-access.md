---
phase: 2
title: "Soạn đề mock và quyền Premium (Content)"
status: completed
priority: P1
dependencies: [1]
---

# Phase 2: Soạn đề mock và quyền Premium

## Hiện trạng
`MOCK_TEST` tạo được qua form package chung; publish chỉ kiểm câu hỏi có mục đích `EXAM` và không dùng chỗ khác. Không có luật riêng: không bắt đủ 4 kỹ năng, không bắt thời lượng mỗi section, không kiểm Speaking; không lưu trữ (archive) được (`requireArchivable` chỉ cho `PRACTICE_TEST` và `PLACEMENT_TEST`); admin không có trang thư viện đề thi thử.

## Việc cần làm
- **Luật publish MOCK_TEST** (`PublishContentPackageUseCase`): đủ 4 section Listening, Reading, Writing, Speaking theo đúng thứ tự thi; mỗi section có `timeLimitSeconds` > 0; Listening có audio; Writing có đúng các task chấm được; Speaking có các phần đề theo `answer_spec` Speaking. Thông báo lỗi tiếng Việt, mỗi lỗi nêu section thiếu.
- **Lưu trữ**: cho archive `MOCK_TEST` (sửa `requireArchivable`).
- **Quyền Premium**: dùng trường quyền/visibility sẵn có của package (xem V2, V14) để gắn tag premium cho đề mock; Content trả cờ này cho Assessment khi bắt đầu lượt. Chốt tên trường trong phase này sau khi đọc code.
- **Admin**: trang "Thư viện đề thi thử" (route `/content-author/mock-tests`, menu `adminMenu.ts`), danh sách, tạo, sửa, publish, archive, tag premium; editor section hiện giờ và cảnh báo thiếu kỹ năng.
- **Giờ của đề**: giá trị mặc định L 30', R 60', W 60' điền sẵn khi tạo đề nhưng sửa được; Speaking có thời lượng ước tính cho cả bài.

## Kiểm chứng
Test publish cho từng lỗi (thiếu kỹ năng, thiếu giờ, sai thứ tự, thiếu audio, không có Speaking); đề hợp lệ publish được và lưu trữ được; test trang admin.

## Rủi ro
Mỗi câu hỏi chỉ dùng được trong một package đã publish, nên mỗi đề mock cần bộ câu hỏi `EXAM` riêng. Seed demo một đề mock cần soạn 4 section; làm ở phase 7 hoặc để người soạn đề tự làm.
