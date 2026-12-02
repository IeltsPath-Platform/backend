# Phase 08: Module con cho learning

Finding: F7 (Medium). Effort: L. **Cần duyệt bản đồ module** trước khi di chuyển file. Làm cuối cùng: chỉ di chuyển package, đụng rất nhiều file, dễ xung đột với nhánh đang mở.

## Context

- `learning/application/usecase/` khoảng 90 file, `application/service/` khoảng 80 file, đóng gói phẳng theo layer; không ranh giới nội bộ nào được kiểm tra.
- `SubmitPracticeAttemptUseCase` có 25 dependency.
- `application/port/LearningContentClient.java`: 538 dòng, khoảng 17 method, 40 record; mọi use case phụ thuộc cả port dù chỉ dùng vài method.

## Requirements

1. Package của learning chia theo module con; mỗi module vẫn giữ đủ các layer `api`/`application`/`domain`/`infrastructure` theo quy ước hiện có của service (chọn một trong hai cách ở bước 2 và áp dụng nhất quán).
2. Luật ArchUnit kiểm phụ thuộc giữa các module con: không vòng; vi phạm hiện có được đóng băng, vi phạm mới làm đỏ.
3. `LearningContentClient` tách thành các port theo nhóm người dùng; một adapter cài đặt tất cả.
4. Không đổi hành vi, route, bean name mà config tham chiếu, hay tên bảng.

## Bản đồ module đề xuất (cần duyệt)

| Module | Nội dung chính |
| --- | --- |
| `curriculum` | thứ tự topic, lesson, cổng mở bài (`LessonAccessGate`), tiến độ lesson |
| `practice` | practice attempt, luyện tự do, practice test |
| `review` | bài ôn, set ôn, chẩn đoán dò ngược, giỏ ôn |
| `mastery` | bằng chứng KP, hồ sơ mastery, decay, error trap |
| `writing` | nộp và chấm essay, revision, tín dụng Mentor |
| `speaking` | nộp và chấm Speaking |
| `assessment` | giao đề, áp kết quả thi, placement, điểm khóa |
| `gamification` | XP, tim, streak, nhiệm vụ, league, huy hiệu, grant thưởng |
| `staff` | cờ bất thường, hàng việc, thống kê câu, chất lượng cây, báo cáo kết quả AI |
| `study` | mục tiêu học, activity, thời gian học, báo cáo tiến độ, snapshot |

## Implementation steps

1. **Phân loại, chưa sửa code.** Bảng trong `reports/`: mỗi use case, service, port, repository thuộc module nào; các lớp dùng chung (khóa learner, idempotency, hạn mức LLM) vào một package `shared` nội bộ. Dùng `graphify` để lấy đồ thị phụ thuộc hiện tại giữa các nhóm và đánh dấu các cạnh ngược. Trình bảng để duyệt.
2. **Chốt cách đóng gói:** `learning.<module>.<layer>` (module trước) hoặc `learning.<layer>.<module>` (layer trước). Layer trước ít xáo trộn hơn và giữ nguyên các luật ArchUnit hiện có; module trước cho ranh giới rõ hơn. Đề xuất: layer trước.
3. **Thêm luật ArchUnit slices** với freeze, trước khi di chuyển, để mọi cạnh mới bị bắt:

   ```java
   slices().matching("..learning.application.(*)..").should().beFreeOfCycles()
   ```

4. **Di chuyển từng module một**, mỗi module một PR, chỉ dùng refactor "move" của IDE, không sửa logic trong cùng PR. Thứ tự: module ít phụ thuộc nhất trước (`study`, `gamification`), `practice` và `curriculum` sau cùng.
5. **Tách `LearningContentClient`** thành các interface theo người dùng (ví dụ nội dung lesson, bộ luyện tập, đề thi, catalog, chủ thể của hàng việc); `RestLearningContentClient` implement tất cả. Use case chỉ nhận interface nó cần. Làm sau khi các module đã ổn định.
6. Giảm dependency của `SubmitPracticeAttemptUseCase` chỉ khi việc tách module làm lộ ra nhóm cộng tác viên rõ ràng (ghi bằng chứng, ghi bài ôn, thưởng); không tách cho đủ số.
7. Cập nhật `AGENTS.md` §3.1/§4, `docs/system-architecture.md`, chạy `graphify update . --force`.

## Tests

- Toàn bộ test learning sau mỗi PR (di chuyển package phải không đổi một dòng assertion nào).
- `ArchitectureTest`: sáu (hoặc bảy) luật cũ và luật slices mới xanh.
- Khởi động context (`LearningServiceApplicationTests`) để bắt bean bị trùng tên hoặc thiếu sau khi đổi package.

## Risks và rollback

- Xung đột merge với mọi nhánh đang sửa learning: thông báo trước, làm trong khoảng ít PR mở, mỗi module merge trong ngày.
- `archunit_store` và các chuỗi tên lớp trong cấu hình, log, tài liệu có thể trỏ đường dẫn cũ: tìm bằng grep tên package trước khi merge.
- Rollback: từng PR di chuyển revert riêng; luật slices có freeze nên không chặn build khi chưa di chuyển xong.
