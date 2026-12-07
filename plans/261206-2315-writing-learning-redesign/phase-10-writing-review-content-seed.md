---
phase: 10
title: "Writing review content seed"
status: completed
priority: P1
dependencies: [3, 7]
---

# Phase 10: Writing review content seed
<!-- Created: 2026-12-07 theo yêu cầu người dùng: phase seed riêng cho bài ôn Writing -->

## Overview
Seed nội dung ôn tập **chuyên cho Writing** của IELTS 6.0, tách khỏi phase 6 (phase 6 chỉ còn phần code). Hai loại:
1. **Kho đề ôn viết ngắn** cho từng KP Writing (ôn tập Writing của phase 6).
2. **Bộ bẫy lỗi trắc nghiệm** cho các lỗi ngữ pháp Writing (ôn `ERROR_PATTERN`, giữ nguyên cơ chế — đã chốt giữ ôn bẫy lỗi).

## Requirements
### 1. Kho đề ôn viết ngắn (theo KP Writing của 6.0, sau khi gộp KP trùng ở phase 7)
- **3 đề / KP** (2 đề cho ôn bắt buộc — trượt 2 đề thì thành tuỳ chọn; thêm 1 đề để ôn tuỳ chọn vẫn còn đề làm tiếp).
- Mỗi đề là một gói `PRACTICE_SET` 1 câu SHORT, **không gắn bài học / chặng** (không chặn gì), gắn KP qua `question_knowledge_points`, đóng gói đúng như spike phase 6 chốt.
- Checklist **chỉ gồm KP đang ôn** (2–3 mục), số từ hợp dạng bài, `chartFacts` cho KP kiểu Task 1, **đáp án mẫu** (`explanation`) và gợi ý (`hint`).
- **Không trùng** đề trong bài học / Viết cả bài / kiểm tra chặng (phase 7); chủ đề khác các đề đó và xoay vòng giữa 3 đề của một KP.
- **Phần nhắc lại** của ôn tập (phase 6) cần lý thuyết ngắn cho từng KP: bước 1 kiểm tra nguồn có sẵn (tóm tắt bài học V156, `knowledge_points.description`); KP nào thiếu → seed đoạn nhắc lại ngắn (3–5 câu, tiếng Việt, kèm 1 ví dụ đúng / sai).

### 2. Bộ bẫy lỗi trắc nghiệm cho lỗi ngữ pháp Writing
- Liệt kê mã lỗi WRITING đã duyệt mà AI / giám khảo dùng (`activeErrorTypes("WRITING")`) và điểm bẫy tương ứng (`TRAP_<mã>`, V118/V119).
- Mỗi điểm bẫy có **≥ 2 bộ**, mỗi bộ **≥ 3 câu**, đáp án nhiễu gắn đúng mã lỗi (mẫu V80/V83/V119). Thiếu → seed bổ sung; ưu tiên lỗi hay gặp ở bài 6.0 (vd. nối câu bằng dấu phẩy, chia thì, hoà hợp chủ–vị, mạo từ, so sánh, bị động).
- Bộ bẫy không gắn bài học / chặng (như hiện nay).

### Chung
- Nội dung AI soạn, viết **thẳng vào migration**, người dùng duyệt trên app local (như phase 7); ghi chú như V156: cần người có chuyên môn IELTS duyệt.
- Chỉ deploy sau khi Learning hỗ trợ SHORT và gói SHORT publish được (phase 3) — theo thứ tự deploy ở plan.md.

## Architecture
- Content migrations đánh số **sau phase 7** (dự kiến V164 kho đề ôn + nhắc lại, V165 bộ bẫy lỗi bổ sung; kiểm lại số trống).
- Dùng helper / mẫu của V156 (câu hỏi, gói) và V80/V83/V119 (đáp án nhiễu gắn mã lỗi).

## Related Code Files
- Create: `services/content-service/src/main/resources/db/migration/V164__ielts_6_0_writing_review_prompts.sql`, `V165__writing_error_trap_sets_topup.sql`
- Create: `WritingReviewContentSeedMigrationTest` (content-service, Testcontainers)
- Read: V69–V71, V79–V80, V83, V118–V119, V156; migrations phase 7

## Tests first (viết trước, phải đỏ)
`WritingReviewContentSeedMigrationTest`:
- Mỗi KP Writing 6.0 có ≥ 3 gói ôn SHORT, không gắn bài học, mỗi gói 1 câu, `answer_spec` hợp lệ (validator phase 3), checklist chỉ KP đó, có đáp án mẫu.
- Không đề ôn nào trùng câu hỏi với đề phase 7.
- Mỗi KP Writing 6.0 có phần nhắc lại (tóm tắt / mô tả không rỗng).
- Mỗi mã lỗi WRITING đã duyệt có điểm bẫy với ≥ 2 bộ, mỗi bộ ≥ 3 câu, mỗi câu có ít nhất một đáp án nhiễu gắn đúng mã.
- Publish lại các gói ôn qua `PublishContentPackageUseCase` không lỗi.

## Implementation Steps
1. Inventory (DB local sau phase 7): KP Writing 6.0, nguồn nhắc lại hiện có, mã lỗi WRITING + điểm bẫy + số bộ bẫy hiện có → `reports/writing-review-content-inventory.md`.
2. Viết migration test, thấy đỏ.
3. Soạn V164 (đề ôn + nhắc lại còn thiếu) và V165 (bộ bẫy bổ sung) theo lô; chạy test.
4. Chấm thử LLM trên 3–5 đề ôn (bài đạt / trượt / tấn công).
5. Người dùng duyệt trên app local; sửa migration chưa merge theo góp ý.

## Success Criteria
- [ ] Migration test xanh trên DB trống và DB sau phase 7.
- [ ] Đi tay local: KP yếu → ôn tập Writing có đề, có nhắc lại; chọn đáp án nhiễu bẫy → ôn bẫy lỗi có bộ để làm.
- [ ] Người dùng đã duyệt nội dung.

## Risk Assessment
- **Khối lượng** (~3 đề × số KP Writing 6.0 + bộ bẫy bổ sung) → soạn theo lô, duyệt sau mỗi lô.
- **Phụ thuộc cách đóng gói của spike phase 6** → làm phase này sau spike; nếu spike đổi cách đóng gói, chỉ sửa migration chưa merge.
