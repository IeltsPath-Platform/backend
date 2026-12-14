---
phase: 1
title: "Fix question purpose"
status: completed
priority: P1
effort: "0.5d"
dependencies: []
---

# Phase 1: Fix question purpose

## Overview

Câu AI duyệt vào `TOPIC_TEST`, `COURSE_TEST` đang mang mục đích `EXAM`, trong khi xuất bản đòi `LEARNING`. Đưa quy tắc về một
chỗ và sửa dữ liệu đã lỡ tạo.

## Requirements

- Mục đích câu AI khớp với mục đích mà bước xuất bản đòi, cho cả năm loại đề được hỗ trợ.
- Bản nháp đã sinh trước khi sửa cũng duyệt ra đúng mục đích.
- Câu AI cũ sai mục đích được sửa, kể cả câu author đã gỡ khỏi đề.

## Architecture

- Thêm `PackageType.questionPurpose()`: `MOCK_TEST`, `PRACTICE_TEST` → `EXAM`; `PLACEMENT_TEST` → `PLACEMENT`; còn lại → `LEARNING`.
- `PublishContentPackageUseCase` và `SectionQuestionDraftReviewUseCase` cùng gọi hàm này. Bước duyệt lấy theo
  `pkg.getPackageType()`, không theo chuỗi `purpose` trong yêu cầu đã lưu, nên bản nháp cũ cũng đúng.
- Giữ trường `purpose` trong `StoredRequest` để đọc được yêu cầu cũ.

## Related Code Files

- Modify: `content/domain/vo/PackageType.java`
- Modify: `content/application/usecase/PublishContentPackageUseCase.java`
- Modify: `content/application/usecase/SectionQuestionDraftReviewUseCase.java`
- Create: `services/content-service/src/main/resources/db/migration/V{số kế tiếp}__ai_question_purpose_follows_package_type.sql`
- Test: `PublishContentPackageUseCaseTest`, `SectionQuestionDraftReviewUseCaseTest`, một test migration chạy Testcontainers

## Implementation Steps

**Test trước**

1. Giữ hành vi cũ: thêm test cho `MOCK_TEST` → `EXAM`, `PLACEMENT_TEST` → `PLACEMENT`, `PRACTICE_SET` → `LEARNING` ở bước duyệt.
   Test hiện có chỉ kiểm các nhánh từ chối, chưa có lượt duyệt thành công nào; cần dựng đề có phần và câu nháp.
2. Test `TOPIC_TEST`, `COURSE_TEST` → `LEARNING`. Hai test này phải đỏ trước khi sửa.
3. Test chốt: với mọi loại đề được hỗ trợ, mục đích lúc duyệt bằng mục đích lúc xuất bản.

**Sửa**

4. Thêm `questionPurpose()` và thay hai chỗ đang tự viết quy tắc.
5. Viết migration. Dò câu theo bản nháp đã tạo ra nó:

```sql
UPDATE questions q
SET purpose = 'LEARNING'
FROM ai_drafts d
WHERE q.import_ref LIKE 'ai-%'
  AND d.id::text = substring(q.import_ref FROM 4 FOR 36)
  AND d.kind = 'SECTION_QUESTIONS'
  AND d.request ->> 'purpose' IN ('TOPIC_TEST', 'COURSE_TEST')
  AND q.purpose = 'EXAM'
  AND NOT EXISTS (
      SELECT 1
      FROM question_versions v
      JOIN section_questions sq ON sq.question_version_id = v.id
      JOIN content_sections s ON s.id = sq.section_id
      JOIN content_package_versions pv ON pv.id = s.package_version_id
      JOIN content_packages p ON p.id = pv.package_id
      WHERE v.question_id = q.id AND p.package_type IN ('MOCK_TEST', 'PRACTICE_TEST'));
```

6. Test migration: câu sai được sửa; câu của đề thi thử, câu viết tay, câu đã chuyển sang đề thi thử giữ nguyên; chạy khi không có
   dòng nào cũng không lỗi.

**Chặn hồi quy**

7. `mvn -q -pl services/content-service -am test`

## Success Criteria

- [ ] Duyệt câu AI vào đề chủ đề và đề cuối khóa, xuất bản câu, rồi xuất bản đề thành công.
- [ ] Không còn chỗ thứ hai tự viết quy tắc loại đề → mục đích ở backend.
- [ ] Migration chỉ đổi đúng nhóm câu trên.
- [ ] Toàn bộ test content-service đạt.

## Risk Assessment

| Rủi ro | Xử lý |
| --- | --- |
| Trùng số migration với nhánh đang làm dở | Lấy số ngay trước khi merge |
| Câu đã được author đưa sang đề thi thử | Migration bỏ qua |

Hoàn tác: code quay lại commit trước; dữ liệu không cần hoàn tác vì `LEARNING` mới là giá trị đúng.
