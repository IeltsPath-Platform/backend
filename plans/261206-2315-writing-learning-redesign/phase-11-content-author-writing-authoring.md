---
phase: 11
title: "Content Author writing authoring"
status: completed
priority: P2
dependencies: [3, 6]
---

# Phase 11: Content Author soạn nội dung Writing mới
<!-- Created: 2026-12-07 theo yêu cầu người dùng; mức "tối thiểu" -->

Repo: chủ yếu `frontend` (workspace Content Author `/content-author`; code ở `src/features/admin/*`) + ít API soạn bài của content-service.

## Overview
Content Author tự soạn, sửa, bổ sung được nội dung Writing kiểu mới trên workspace của mình — không phụ thuộc migration: đề viết ngắn (SHORT) + checklist, block viết ngắn trong bài học, gói ôn Writing đứng riêng. Nhân viên duyệt báo cáo "AI chấm sai" xem được checklist của bài viết ngắn.

## Requirements
- **Trình soạn câu hỏi** (`questions/lib/versionForm.ts`, `components/VersionForm.tsx`): ESSAY thêm task **SHORT** cạnh TASK_1/TASK_2. Với SHORT:
  - dạng bài (`PARAGRAPH | REWRITE | CORRECT | OUTLINE | COMPLETE`), `minWords`, `maxWords`, `chartFacts` (tuỳ chọn);
  - **checklist**: thêm / xoá / sắp xếp mục; mỗi mục có mã, mô tả tiêu chí, KP (chọn trong các KP đã gắn với câu);
  - không có band đạt;
  - validate phía client khớp luật phase 3 (checklist không rỗng, mã không trùng, KP thuộc câu, ≤ 4 KP, `1 ≤ minWords ≤ maxWords`); lỗi từ server hiện đúng tiếng Việt.
- **Kiểm block bài học** (`LessonAuthoringRepositoryAdapter.java:219` báo `ESSAY_TASK_INVALID` khi thiếu TASK_1/TASK_2 hoặc band) → nhận block SHORT hợp lệ; `lessonErrors.ts` thêm thông điệp cho lỗi SHORT.
- **Tạo gói** (`packages/components/PackageCreateForm.tsx` L83 bắt buộc chọn bài học cho PRACTICE_SET) → thêm lựa chọn **"Gói ôn (không gắn bài học)"** cho PRACTICE_SET; API tạo gói chấp nhận PRACTICE_SET không `lessonId` (kiểm content-service hiện có cho phép chưa — seed V70/V80 đã tạo gói như vậy bằng SQL).
- **Xem trước** (`PackagePreview.tsx`, `questions/lib/labels.ts`, `describeAnswerSpec`): SHORT hiện "Viết ngắn · dạng · X–Y từ · N mục checklist" và danh sách mục; không hiện band.
- **Danh sách đề ôn Writing theo KP**: trang / bộ lọc liệt kê gói ôn SHORT không gắn bài theo KP Writing, hiện số đề mỗi KP và cảnh báo KP có < 3 đề (con số của phase 10). Lọc theo khoá / chặng.
- **Duyệt báo cáo "AI chấm sai"** (work queue, `WorkQueuePage` reports): bài SHORT hiện checklist (mục, đạt / chưa đạt / chưa xác định, trích dẫn, lý do) thay cho band + tiêu chí.
- Quyền: giữ như các trang soạn nội dung hiện tại (Content Author); không mở cho ADMIN (ADMIN chỉ quản trị hệ thống).
- Ngoài phạm vi (đã chốt mức tối thiểu): gắn mã lỗi cho đáp án nhiễu trong trình soạn (bẫy lỗi bằng tay), course import và AI sinh đề SHORT.

## Architecture
- content-service: `LessonAuthoringRepositoryAdapter` (kiểm block) nhận SHORT bằng cùng validator SHORT của phase 3 (không viết luật thứ hai); API tạo / lọc gói hỗ trợ PRACTICE_SET không bài học + lọc theo KP (nếu API danh sách gói chưa lọc được theo KP: thêm tham số `knowledgePointId`, chỉ đọc).
- frontend: mở rộng type `AnswerShape`/form state cho SHORT; component soạn checklist; preview; trang danh sách đề ôn theo KP dùng API danh sách gói có sẵn + tham số KP; work queue dùng `checklist` trong response kết quả bài viết (phase 3).

## Related Code Files
- Modify (frontend): `src/features/admin/questions/lib/versionForm.ts`, `components/VersionForm.tsx`, `lib/labels.ts`, `types.ts`; `src/features/admin/lessons/lib/lessonErrors.ts`; `src/features/admin/packages/components/PackageCreateForm.tsx`, `PackagePreview.tsx`, API gói; `src/features/admin/work-queue/...` (reports)
- Create (frontend): component soạn checklist SHORT; trang / view "Đề ôn Writing theo KP" + test
- Modify (content-service): `infrastructure/persistence/adapter/LessonAuthoringRepositoryAdapter.java`; use case / controller tạo & lọc gói (PRACTICE_SET không bài học, lọc theo KP)

## Tests first (viết trước, phải đỏ)
- `versionForm.test.ts`: SHORT hợp lệ tạo đúng `answer_spec`; từng lỗi validate bị chặn; đọc lại spec SHORT đúng; TASK_1/TASK_2 không đổi.
- `VersionForm` component: thêm / xoá mục checklist, chọn KP chỉ trong KP của câu.
- content-service: bài học có block SHORT hợp lệ không còn `ESSAY_TASK_INVALID`; block SHORT sai checklist → lỗi SHORT riêng.
- `PackageCreateForm.test.tsx`: tạo PRACTICE_SET "gói ôn không gắn bài" gửi `lessonId: null`; PRACTICE_SET thường vẫn bắt chọn bài.
- `PackagePreview`: SHORT hiện checklist, không band.
- Trang đề ôn theo KP: hiện số đề, cảnh báo KP < 3 đề.
- Work queue: báo cáo bài SHORT hiện checklist.

## Implementation Steps
1. Viết tests (frontend + content-service), thấy đỏ.
2. content-service: kiểm block nhận SHORT; tạo / lọc gói không bài học theo KP.
3. frontend: form SHORT + checklist → preview → tạo gói ôn → trang đề ôn theo KP → work queue.
4. `npm run test`, `npx tsc --noEmit`, `npm run build`; suite content-service.
5. Đi tay local bằng tài khoản Content Author: tạo một đề SHORT, gắn vào bài học, tạo gói ôn, thấy nó trong danh sách đề ôn theo KP.

## Success Criteria
- [ ] Tests xanh; tsc, build sạch.
- [ ] Content Author tạo / sửa / publish được đề SHORT, block SHORT, gói ôn Writing mà không cần migration.
- [ ] Nhân viên duyệt báo cáo AI thấy checklist của bài SHORT.

## Risk Assessment
- **Luật validate lệch giữa client và server** → server là nguồn sự thật (phase 3); client chỉ báo sớm, test cùng bộ ca.
- Nội dung seed ở phase 7, 10 phải mở / sửa được trên trình soạn này → đi tay bước 5 trên một đề đã seed.
