---
phase: 3
title: "Evidence and type rules"
status: completed
priority: P1
effort: "2d"
dependencies: [2]
---

# Phase 3: Evidence and type rules

## Overview

Câu sinh từ phần của đề có câu trích kiểm chứng được, đúng quy cách từng dạng, không trùng đáp án. Người duyệt thấy đoạn trích
trong nguồn. Phần lõi viết sao cho phase 4 dùng lại cho bài học.

## Requirements

| Quy tắc | Áp lúc AI sinh | Áp khi author sửa và duyệt |
| --- | --- | --- |
| Câu trích có trong nguồn, ít nhất 3 từ; `NOT_GIVEN` không cần | Có | Không |
| Trắc nghiệm: Reading 4 phương án, Listening 3 | Có | Không (giữ 2 đến 6) |
| Đáp án điền tối đa 3 từ, được thêm một số | Có | Có |
| Cùng đáp án và câu hỏi gần giống một câu khác thì loại | Có | Có |
| Câu hỏi tiếng Anh, giải thích tiếng Việt | Yêu cầu trong prompt | Người duyệt xem |

- Bản nháp cũ không có câu trích vẫn đọc, sửa và duyệt được.
- Câu trích chỉ nằm trong bản nháp, không vào câu hỏi chính thức.

## Architecture

```text
SectionQuestionDraftGenerator
   -> SourceQuestionPromptBuilder   dựng prompt từ nguồn, kỹ năng, dạng câu, câu đã có
   -> ContentGenerationPort         gọi mô hình
   -> SourceQuestionWriter          đọc JSON, áp quy tắc, trả câu giữ và câu loại
        -> SectionQuestionChecks    quy tắc dùng chung với bước sửa và duyệt
```

Tách hai lớp mới vì phase 4 cần đúng phần này cho bài học.

- **Câu trích:** thêm `evidence` (chuỗi hoặc `null`) vào câu trong bản nháp. So bằng `QuestionSimilarity.normalize` nên khác dấu câu,
  hoa thường, khoảng trắng vẫn khớp. Không khớp thì loại với mã `EVIDENCE_NOT_IN_SOURCE`.
- **Trùng đáp án:** đổi tham số `List<String>` câu cũ thành danh sách `KnownQuestion(stem, answers)`. `answers` là đáp án chấp nhận
  của câu điền, hoặc nội dung phương án đúng của câu trắc nghiệm (lấy từ `optionsJson`). Đáp án giao nhau và độ giống đạt
  `same-answer-threshold` thì loại, trả mã cũ `DUPLICATE_IN_SECTION:n` hoặc `DUPLICATE_IN_DRAFT`. Không áp cho TFNG.
- **Độ dài đáp án:** `max-answer-words` xuống 3; bỏ qua tối đa một từ là số khi đếm.
- Prompt lên `SECTION-QUESTIONS-v2`. Nguồn và chữ của author vẫn nằm trong khối dữ liệu, không phải chỉ dẫn.

## Related Code Files

Backend:
- Create: `content/application/service/SourceQuestionPromptBuilder.java`
- Create: `content/application/service/SourceQuestionWriter.java`
- Modify: `content/application/service/SectionQuestionDraftGenerator.java`, `SectionQuestionChecks.java`, `QuestionDraftItems.java`
- Modify: `content/application/usecase/SectionQuestionDraftReviewUseCase.java` (truyền đáp án câu cũ, giữ `evidence` khi sửa)
- Modify: `content/infrastructure/config/ContentAiProperties.java`, `infra/config-server/config-repo/content-service.yaml`

Frontend:
- Modify: `src/features/admin/ai-drafts/types.ts`: `evidence` tùy chọn, có thể `null`
- Modify: `src/features/admin/ai-drafts/lib/aiDraftLabels.ts`: nhãn `EVIDENCE_NOT_IN_SOURCE`
- Modify: `src/features/admin/ai-drafts/components/DraftReview.tsx`, `src/features/admin/ai-drafts/drafts.css`, `src/features/admin/packages/packages.css`

## Implementation Steps

**Test trước**

1. Chạy và giữ nguyên `SectionQuestionChecksTest`, `SectionQuestionDraftGeneratorTest`, `SectionQuestionDraftReviewUseCaseTest` làm lưới
   an toàn. Thêm test: nguồn chứa lệnh vẫn nằm trong khối dữ liệu; log không chứa nguồn hay câu trích.
2. Tách hai lớp mới mà chưa đổi hành vi; toàn bộ test cũ phải xanh. Từ bước 3, dữ liệu mẫu của test cũ được thêm `evidence` và đủ số
   phương án, nhưng không bỏ điều kiện kiểm nào.

**Hành vi mới, mỗi dòng một test đỏ rồi mới sửa**

3. Câu trích khớp sau chuẩn hóa thì giữ; bịa, quá ngắn hoặc thiếu thì loại; `NOT_GIVEN` không có câu trích vẫn giữ.
4. Reading 3 phương án bị loại, 4 được giữ; Listening ngược lại. Author sửa còn 3 phương án vẫn lưu được.
5. Đáp án ba từ được giữ, ba từ kèm một số được giữ, bốn từ bị loại.
6. Hai câu điền cùng đáp án và gần giống nhau thì câu sau bị loại; cùng đáp án nhưng hỏi ý khác thì giữ. Hai câu trắc nghiệm cùng
   khóa `A` nhưng khác nội dung thì giữ. Hai câu TFNG cùng `TRUE` thì giữ.
7. Bản nháp không có `evidence` vẫn sửa và duyệt được.
8. Viết lại prompt: ngôn ngữ, quy cách từng dạng, yêu cầu trả `evidence` chép nguyên văn.

**Giao diện**

9. Trong `DraftReview`, bấm một câu thì tô sáng đoạn trích trong khung nguồn và cuộn tới đó. Tìm đoạn theo cách chuẩn hóa tương đương;
   không tìm được thì vẫn hiện câu trích dưới câu hỏi, không báo lỗi.
10. Dùng được bằng bàn phím: câu đang xem là một nút, có trạng thái chọn.
11. Chuyển các lớp `.adm-section-ai-review*` từ `packages.css` sang `drafts.css` và nạp `drafts.css` trong `DraftReview.tsx`. Nhờ vậy màn duyệt
    hiện đúng ở mọi nơi, kể cả bài học ở phase 4. <!-- Updated: Validation Session 1 - CSS đi theo component -->

**Chặn hồi quy**

12. `mvn -q -pl services/content-service -am test`; `npm run typecheck` và `npm run lint`.

## Success Criteria

- [ ] Mọi câu AI mới sinh từ nguồn, trừ đáp án `NOT_GIVEN`, có câu trích nằm trong nguồn.
- [ ] Hai câu gần giống nhau có cùng đáp án không cùng lọt.
- [ ] Bản nháp `READY` tạo trước khi sửa vẫn mở và duyệt được.
- [ ] Bấm câu hỏi thấy đúng đoạn trích trong nguồn.

## Risk Assessment

| Rủi ro | Xử lý |
| --- | --- |
| Mô hình diễn đạt lại câu trích nên câu tốt bị loại | Prompt yêu cầu chép nguyên văn; phase 6 đo số câu bị loại vì lý do này |
| Bản nháp cũ có đáp án bốn từ không duyệt được | Author rút ngắn đáp án; bản nháp tự hết hạn sau 14 ngày |
| Frontend cũ gặp mã loại mới | Giao diện đã có câu thay thế cho mã lạ; vẫn đưa frontend lên trước |
