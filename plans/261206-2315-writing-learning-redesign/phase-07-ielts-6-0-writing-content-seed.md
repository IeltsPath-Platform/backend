---
phase: 7
title: "IELTS 6.0 Writing content seed"
status: completed
priority: P1
dependencies: [3, 4]
---

# Phase 7: IELTS 6.0 Writing content seed
<!-- Updated: Validation Session 1 - nội dung viết thẳng vào migration, người dùng duyệt trên app -->
<!-- Updated: Red Team Session 1 - cổng kiểm tra chặng giữ như R/L; ≤ 4 KP/đề, gộp KP trùng; đề mới cho "Viết cả bài"; kho đề ôn chuyển sang phase 6; thứ tự deploy -->

## Overview
Seed đủ Writing của **IELTS 6.0** (khoá 5.5 cũ, đổi tên ở V103), chỉ Academic: sắp lại 3 chặng theo dạng bài, mỗi bài có viết ngắn + checklist, mỗi chặng có bài "Viết cả bài" và bài kiểm tra chặng bằng essay, gỡ mọi Practice khỏi bài Writing.

## Requirements
Hiện trạng (3 chặng, 10 bài):

| Chặng hiện tại | Bài | Hiện có |
|---|---|---|
| `TREES_WRITING` (sort 601) | T1_W (Task 2 opinion), T2_W (Task 2 discussion) | Lý thuyết, essay block (V23/V89), tài liệu V156 |
| `DEMO_WRITING` (604) | W1 biểu đồ, W2 Task 2 opinion, W3 mở bài & câu chủ đề, W4 từ nối & mạch lạc, W5 xu hướng | Lý thuyết, trắc nghiệm (V59–V62), 11 đề essay practice (V63, V67), kiểm tra chặng 10 câu trắc nghiệm (V61) |
| `IELTS_6_0_WRITING` (611) | W60-1 thì hoàn thành & từ xu hướng, W60-2 đặc điểm chính, W60-3 liên kết trong đoạn | Lý thuyết, trắc nghiệm, practice trắc nghiệm (V106) |

Đích:

| Chặng mới (dùng lại 3 dòng `topics`) | Bài theo thứ tự | Bài cuối "Viết cả bài" | Kiểm tra chặng |
|---|---|---|---|
| Task 2: mở bài & lập luận | W3 · W2 · T1_W | Task 2 opinion (đề mới) | 1 essay Task 2 |
| Task 1: mô tả số liệu | W1 · W60-2 · W5 · W60-1 | Task 1 (đề mới + ảnh có sẵn) | 1 essay Task 1 |
| Task 2: mạch lạc & hai quan điểm | W4 · W60-3 · T2_W | Task 2 discussion (đề mới) | 1 essay Task 2 |

Thứ tự chặng trên là đề xuất; **chốt bằng prerequisites** ở bước 1.

Mỗi bài "viên gạch": lý thuyết giữ nguyên; block trắc nghiệm 2–3 câu (T1_W, T2_W thêm mới); block viết **SHORT** (1 đề) với định dạng hợp bài, `minWords`/`maxWords`, checklist 2–4 mục, đáp án mẫu, `chartFacts` cho đề kiểu Task 1. Chủ đề xoay vòng giữa các đề.

Bài "Viết cả bài" (3 bài mới): lý thuyết "cách ghép" + block essay TASK_1/TASK_2 với **đề mới** (không dùng lại đề practice V63/V67 — tránh trùng đề người học có thể đã được tính). 11 đề V63/V67 chuyển vào kho Viết tự do.

Kiểm tra chặng (3 gói `TOPIC_TEST`, mỗi gói 1 câu essay, chủ đề chưa gặp): **cổng giữ như Reading/Listening** (đã chốt) — lần thi đầu hoàn thành chặng bất kể điểm, ≥ 70% là "đạt" (`ApplyAssessmentResultUseCase.java:217-241`). Bước 1 kiểm cách điểm essay (band) quy ra % trong bài kiểm tra (`GateResultAssembler`) để điểm "đạt" hợp lý; ghi lại. Thay bài kiểm tra trắc nghiệm V61 của `DEMO_WRITING`.

Kho đề ôn và bộ bẫy lỗi bổ sung: **phase 10** (không seed ở đây).

Gỡ Practice: mọi `PRACTICE_SET` gắn bài Writing 6.0 → `lesson_id = NULL, topic_id = NULL` (V63, V67, V106, V156) — giữ câu hỏi.

Ràng buộc kiểm được:
- Mỗi đề Writing (SHORT, Viết cả bài, kiểm tra) gắn **≤ 4 KP** (để mọi KP đều được AI phán — `EssayKnowledgeJudge` chỉ phán 4 KP đầu, `EssayKnowledgeJudge.java:30-31`), KP của bài đặt trước.
- **Gộp KP trùng** khi gộp chặng (vd. `DEMO_WRITING_TREND_LANGUAGE` và `V60_DATA_TREND_WORDS`): giữ một, chuyển mọi tham chiếu (câu hỏi, bài, prerequisite) sang KP giữ lại.
- Mỗi KP Writing của 6.0 xuất hiện trong ≥ 3 đề viết **trong số KP được phán** của chặng (bài của nó, Viết cả bài, kiểm tra).
- Mọi đề SHORT qua validation phase 3; prerequisites đúng chiều sau khi đổi thứ tự.
- Nội dung AI soạn → ghi chú như V156: cần người có chuyên môn IELTS duyệt.

## Architecture
- Content migrations **V160–V163** (kiểm lại số trống): V160 sắp lại chặng + gộp KP trùng + gỡ practice; V161 đề SHORT + block viết; V162 bài "Viết cả bài"; V163 kiểm tra chặng. Mỗi bước bỏ qua cái đã có (như V156).
- Helper `pg_temp.demo_question` / mẫu V156; mã câu hỏi theo `code_counters`.
- KP đi theo bài (`knowledge_points.topic_id`).
- **Chỉ deploy sau khi Learning hỗ trợ SHORT** (phase 3–4) — xem thứ tự deploy ở plan.md.
- Sau merge: reseed dữ liệu demo Learning + rebuild mastery (đã chốt).

## Related Code Files
- Create: `services/content-service/src/main/resources/db/migration/V160__ielts_6_0_writing_regroup.sql`, `V161__ielts_6_0_writing_short_tasks.sql`, `V162__ielts_6_0_writing_full_essay_lessons.sql`, `V163__ielts_6_0_writing_topic_tests.sql`
- Create: `Ielts60WritingSeedMigrationTest` (content-service, Testcontainers)
- Read: V15, V23, V59–V63, V67, V89, V103, V106, V156

## Tests first (viết trước, phải đỏ)
`Ielts60WritingSeedMigrationTest`:
- 3 chặng Writing đúng thứ tự, đúng tên.
- Mỗi bài viên gạch: 1 block trắc nghiệm (2–3 câu) + đúng 1 block SHORT; mỗi bài Viết cả bài: đúng 1 block essay TASK_1/TASK_2.
- Mọi `answer_spec` SHORT hợp lệ; mọi đề Writing ≤ 4 KP.
- Không còn KP trùng đã liệt kê; mọi tham chiếu trỏ KP giữ lại.
- Mỗi KP Writing 6.0 có ≥ 3 đề viết trong chặng.
- Không còn `PRACTICE_SET` gắn bài Writing 6.0.
- Mỗi chặng có `TOPIC_TEST` chứa câu essay.
- Prerequisites đúng chiều.
- Đọc mọi bài Writing 6.0 qua `JdbcLearningContentReader` không lỗi.

## Implementation Steps
1. Truy vấn DB local: KP, prerequisites, block, câu hỏi, gói của 3 chặng; KP trùng; cách điểm essay quy ra % ở bài kiểm tra. Ghi `reports/ielts-6-0-writing-inventory.md`.
2. Viết migration test, thấy đỏ.
3. Soạn nội dung **thẳng vào SQL** V160–V163, theo lô; chạy test.
4. Chấm thử LLM trên 3–5 đề SHORT vừa seed (bài đạt / trượt / tấn công).
5. Người dùng duyệt trên app local; sửa migration chưa merge theo góp ý.
6. Reseed demo + rebuild mastery; ghi cách làm.

## Success Criteria
- [ ] Migration test xanh trên DB trống và DB ở V159.
- [ ] Đi tay local qua 3 chặng 6.0.
- [ ] Người dùng đã duyệt nội dung.

## Risk Assessment
- **Khối lượng nội dung lớn** → soạn theo lô, duyệt trên app sau mỗi lô.
- **Gộp KP trùng** đụng prerequisite / câu hỏi khoá khác → test kiểm tham chiếu.
- **Đổi thứ tự chặng** → reseed demo.
