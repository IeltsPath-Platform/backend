---
phase: 5
title: "Knowledge point suggestions"
status: completed
priority: P2
effort: "1.5d"
dependencies: [4]
---

# Phase 5: Knowledge point suggestions

## Overview

Câu AI trong đề được gợi ý một KP. Author đổi hoặc để trống khi duyệt. KP đã chọn gắn vào câu hỏi, nhờ đó bài làm cho biết học viên
yếu phần nào.

## Requirements

| Loại đề | KP được chọn |
| --- | --- |
| `TOPIC_TEST` | KP của chủ đề |
| `COURSE_TEST` | KP của các chủ đề trong khóa |
| `PRACTICE_SET` gắn bài học | KP của bài học |
| `PRACTICE_SET` không gắn bài học, `MOCK_TEST`, `PLACEMENT_TEST` | KP theo kỹ năng của phần |

- Mọi trường hợp: KP `ACTIVE`, cùng kỹ năng với phần hoặc `ALL`, không phải KP bẫy lỗi.
- AI trả nhãn lạ hoặc không trả thì để trống, không loại câu.
- KP ngừng dùng trước khi duyệt: `422 INVALID_DRAFT_ITEM` với lý do `KNOWLEDGE_POINT_UNAVAILABLE`, không tạo câu nào.

## Architecture

- Port `SectionKnowledgePointReader.eligible(packageId, skill)` trả `{id, code, name, description}`, sắp theo mã, tối đa 60.
- Prompt nhận danh sách có nhãn `K1..Kn`; mỗi câu trả `"knowledge": "K3"`. Cách làm như `PracticeSetDraftGenerator`. Prompt lên
  `SECTION-QUESTIONS-v3`.
- Câu trong bản nháp có thêm `knowledgePointId`, có thể `null`.
- `GET /section-questions/{draftId}` trả thêm `knowledgePointOptions`. `PATCH` nhận `knowledgePointId`; `null` là bỏ KP, không gửi trường này
  là giữ nguyên.
- Duyệt: truyền `KnowledgePointInput` với trọng số 1 vào `AddQuestionVersionCommand`; để trống thì truyền `null` như hiện nay.
- Câu cho bài học không đổi: KP là KP author đã chọn lúc yêu cầu.

## Related Code Files

Backend:
- Create: `content/application/port/SectionKnowledgePointReader.java` và adapter JDBC
- Modify: `SourceQuestionPromptBuilder.java`, `SourceQuestionWriter.java`, `SectionQuestionDraftGenerator.java`, `QuestionDraftItems.java`
- Modify: `SectionQuestionDraftReviewUseCase.java`, `SectionQuestionDraftDetail.java`
- Modify: `SectionQuestionDraftReviewController.java`, `SectionQuestionReviewRequests.java`

Frontend:
- Modify: `src/features/admin/ai-drafts/types.ts`, `components/DraftReview.tsx`, `components/QuestionDraftItemEditor.tsx`, `lib/aiDraftLabels.ts`

## Implementation Steps

**Test trước**

1. Giữ hành vi cũ: câu không có KP vẫn sinh, sửa, duyệt và không gắn KP.
2. Test tích hợp `SectionKnowledgePointReader` cho từng dòng của bảng: loại KP ngừng dùng, KP khác kỹ năng, KP bẫy lỗi.

**Viết**

3. Test rồi viết: nhãn đúng thành KP; nhãn lạ, thiếu nhãn thành trống.
4. Test rồi viết: `PATCH` với KP ngoài danh sách bị từ chối; gửi `null` thì bỏ KP; không gửi thì giữ nguyên. DTO phải phân biệt được
   "không gửi" và `null`.
5. Test rồi viết: duyệt gắn đúng KP; KP ngừng dùng thì không tạo câu nào.
6. Giao diện: mỗi câu trong màn duyệt có ô chọn "Điểm kiến thức", chọn sẵn gợi ý của AI, kèm lựa chọn "Không gắn".
   <!-- Updated: Validation Session 1 - KP gợi ý được chọn sẵn --> Đổi là lưu ngay bằng `PATCH`, dùng `revision`.

**Chặn hồi quy**

7. `mvn -q -pl services/content-service -am test`; `npm run typecheck`, `npm run lint`.

## Success Criteria

- [ ] Câu AI trong đề chủ đề được gợi ý KP thuộc chủ đề đó.
- [ ] Để trống KP vẫn duyệt và xuất bản được.
- [ ] Làm sai câu có KP trong đề chủ đề thì Learning ghi bằng chứng và tạo bài ôn cho đúng KP đó.

## Risk Assessment

| Rủi ro | Xử lý |
| --- | --- |
| KP sai làm học viên phải ôn nhầm phần. `ApplyAssessmentResultUseCase` ghi bằng chứng thành thạo và tạo bài ôn cho KP của câu sai trong `TOPIC_GATE`, `COURSE_GATE`, `MOCK`; `PLACEMENT` thì không | Đây là thiết kế sẵn có, không đổi Learning. Màn duyệt hiện rõ KP ở từng câu để author xác nhận; phase 6 đo tỉ lệ author phải đổi |
| Danh sách theo kỹ năng dài, tốn token | Giới hạn 60 KP, mô tả rút còn một dòng |
