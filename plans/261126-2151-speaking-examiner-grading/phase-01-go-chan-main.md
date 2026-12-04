---
phase: 1
title: "Gỡ chặn main"
status: pending
priority: P1
dependencies: []
---

# Phase 1: Gỡ chặn `main`

## Overview

`origin/main` (5f9cc670) có hai cặp migration trùng số, Flyway từ chối chạy. Không sửa thì không chạy thử được gì.

| Service | File trùng | Vào `main` |
|---|---|---|
| assessment | `V25__placement_speaking_grading.sql` | 26/11 10:59 (#208) |
| assessment | `V25__drop_unused_grading_point_costs.sql` | 26/11 11:10 (#209), vào sau |
| content | `V148__course_import_drafts.sql`, `V148__lesson_slide_files.sql` | 25/11; PR #215 đã có bản đổi sang V152 |

## Implementation Steps

1. Hỏi team: đã có ai đang sửa chưa. Nếu có thì chờ rồi merge `main` vào nhánh, bỏ phase này.
2. Content: chờ PR #215, hoặc đổi `V148__lesson_slide_files.sql` → `V152__…` đúng như PR #215.
3. Assessment: đổi file vào sau `V25__drop_unused_grading_point_costs.sql` → `V27__…` (V26 đã dùng).
4. Sửa test và tài liệu nhắc số cũ.
5. PR riêng, nhỏ, merge trước tính năng.
6. Database máy dev đã chạy số cũ: ghi cách chỉnh `flyway_schema_history` vào mô tả PR. Sao lưu trước.

## Success Criteria

- [ ] `assessment-service` và `content-service` khởi động trên database mới.
- [ ] `mvn -B -ntp verify` xanh.

## Risk Assessment

- Máy đã chạy migration dưới số cũ sẽ báo checksum mismatch → có hướng dẫn kèm PR.
- PR #215 còn trùng `V15` của access với `main`; phải xử lý trong PR #215, không thuộc plan này.
