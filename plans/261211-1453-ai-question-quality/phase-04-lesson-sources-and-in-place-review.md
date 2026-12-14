---
phase: 4
title: "Lesson sources and in-place review"
status: completed
priority: P1
effort: "3d"
dependencies: [3]
---

# Phase 4: Lesson sources and in-place review

## Overview

Trong bài học, KP Reading/Listening sinh câu từ bài đọc hoặc transcript của bài. Author dán được bài đọc, và duyệt câu ngay tại
bài học.

## Requirements

**KP cần nguồn** khi kỹ năng là `READING` hoặc `LISTENING` và loại không phải `GRAMMAR`, `VOCABULARY`.

| Trường hợp | Xử lý |
| --- | --- |
| KP `READING` | Chọn một block tài nguyên `PASSAGE` của bài học |
| KP `LISTENING` | Chọn một block `AUDIO` có transcript của bài học |
| Thiếu nguồn, hoặc nguồn không thuộc bài học | `422 LESSON_SOURCE_REQUIRED`, không trừ lượt |
| Nguồn dưới 40 từ hoặc trên 20.000 ký tự | `422 LESSON_SOURCE_TOO_SHORT` / `LESSON_SOURCE_TOO_LONG`, không trừ lượt |
| Nguồn 40 đến 79 từ | Xin tối đa 3 câu; nhiều hơn trả `400`, không trừ lượt |
| Nguồn từ 80 từ | Xin tối đa 10 câu |
| TFNG mà không có nguồn | `400` |
| Listening chọn TFNG | `400`, như luồng của đề |
| Block nguồn bị gỡ hoặc văn bản đổi trước khi duyệt | `409 LESSON_SOURCE_CHANGED`, không tạo câu nào |
| Bài học đã có lượt đang mở | Giao diện mở lại đúng lượt đó |
| KP ngữ pháp, từ vựng, Writing, Speaking | Sinh như cũ |

**Dán bài đọc:** 1 đến 50.000 ký tự, bằng giới hạn bài đọc của đề. Dán vào bài đã xuất bản vẫn được, như block văn bản.

<!-- Updated: Validation Session 1 - câu nằm ngay dưới nguồn; nguồn tối thiểu 40 từ -->
**Vị trí câu có nguồn khi duyệt:** phần ôn tập lấy block tài nguyên gần nhất phía trên block bài tập để hiện kèm câu hỏi. Vì vậy câu phải
nằm ở block bài tập mà block tài nguyên gần nhất phía trên chính là nguồn:

1. Block author bấm sinh câu thỏa điều kiện thì thêm vào đó.
2. Không thỏa thì thêm vào block bài tập đầu tiên thỏa điều kiện.
3. Không có block nào thì tạo block bài tập mới ngay sau nguồn.

Bỏ qua block bài viết, vì block đó chỉ nhận đúng một câu. Câu không có nguồn (ngữ pháp, từ vựng) đặt như hiện nay.

## Architecture

- Giữ kind `QUESTIONS`. `QuestionDraftRequest` thêm `sourceAssetId` và `source {type, text, sha256}`; client chỉ gửi
  `sourceAssetId`, server tự chụp văn bản. Yêu cầu cũ không có hai trường này vẫn đọc được. Không cần migration.
- `QuestionDraftGenerator`: có `source` thì đi qua `SourceQuestionPromptBuilder` và `SourceQuestionWriter` của phase 3 (thêm tên, mô tả KP
  vào khối dữ liệu); không có thì giữ luồng cũ. Phiên bản prompt riêng: `LESSON-SOURCE-QUESTIONS-v1`.
- Sửa và duyệt: có `source` thì `EditDraftItemUseCase` và `ApproveQuestionDraftUseCase` dùng `SectionQuestionChecks`.
- `GET /api/content/admin/ai-drafts/questions/{draftId}`: bản nháp kèm `sourceState` (`NONE`, `OK`, `CHANGED`). Chỉ chủ bản nháp xem được.
- `POST /api/content/admin/lessons/{lessonId}/passages` `{ text }`: khóa bài học, tạo tài nguyên `PASSAGE`, thêm block `ASSET` cuối bài
  trong một transaction. Trả về bài học như `POST /blocks`.
- Ngưỡng nằm trong cấu hình `content.ai.lesson-sources`: `min-source-words: 40`, `short-source-words: 80`, `short-source-max-count: 3`,
  `max-count: 10`. Không đổi ngưỡng của đề.
- Chọn chỗ đặt câu là một hàm trong `Lesson` (domain), nhận block được yêu cầu và tài nguyên nguồn. Chèn giữa bài thì đánh lại thứ tự như
  `reorderBlocks`; `saveBlocks` đã tránh trùng thứ tự khi lưu.
- Đọc văn bản nguồn qua một port ở application. `LearningContentReader` hiện chỉ có `publishedLesson`, không dùng được cho bài nháp.

## Related Code Files

Backend:
- Create: `content/application/port/LessonSourceReader.java` và adapter JDBC tương ứng
- Modify: `content/application/command/QuestionDraftRequest.java`, `content/api/dto/request/QuestionDraftRequests.java`
- Modify: `content/application/usecase/RequestQuestionDraftUseCase.java`, `EditDraftItemUseCase.java`, `ApproveQuestionDraftUseCase.java`
- Modify: `content/application/service/QuestionDraftGenerator.java`
- Modify: `content/api/controller/QuestionDraftController.java`, `LessonAuthoringAdminController.java`
- Modify: `content/application/usecase/LessonAuthoringUseCase.java` (thêm bài đọc), `content/domain/aggregate/Lesson.java` (chọn chỗ đặt câu)
- Modify: `content/infrastructure/config/ContentAiProperties.java`, `AiDraftConfiguration.java`, `infra/config-server/config-repo/content-service.yaml`

Frontend:
- Create: `src/features/admin/lessons/components/LessonPassageModal.tsx`, `LessonAiReviewModal.tsx`
- Modify: `src/features/admin/lessons/components/LessonQuestionRequestModal.tsx`, `LessonEditorPanel.tsx`, `src/features/admin/lessons/types.ts`
- Modify: `src/features/admin/lessons/api/lessonApi.ts`, `src/features/admin/ai-drafts/api/aiDraftApi.ts`, `types.ts`, `lib/aiDraftLabels.ts`
- Modify: `src/features/admin/ai-drafts/components/DraftReview.tsx` (nhận nguồn và trạng thái qua props, dùng cho cả đề và bài học)
- Modify: `src/features/admin/ai-drafts/pages/AiDraftDetailPage.tsx`

## Implementation Steps

**Test trước**

1. Giữ hành vi cũ: KP ngữ pháp sinh, sửa, duyệt như trước; yêu cầu đã lưu không có `source` vẫn đọc được. Dựa trên
   `QuestionDraftGeneratorTest`, `EditDraftItemUseCaseTest`, `ApproveLessonQuestionDraftUseCaseTest`.

**Dán bài đọc**

2. Test rồi viết `addPassage`: tạo đúng một tài nguyên và một block; thêm block lỗi thì không còn tài nguyên mồ côi; văn bản rỗng hoặc
   quá dài trả `400`; chỉ `CONTENT_AUTHOR` gọi được.

**Nguồn cho yêu cầu**

3. Test từng dòng của bảng yêu cầu ở trên, mỗi test xác nhận cả việc không trừ lượt.
4. Test tích hợp `LessonSourceReader`: đọc được nguồn của bài nháp; không đọc được tài nguyên của bài khác; audio không có transcript
   không tính là nguồn.
5. Viết phần chụp nguồn và sinh câu. Kiểm danh sách bản nháp không trả `source.text` cho kind `QUESTIONS`.

**Sửa và duyệt**

6. Test rồi viết: sửa đáp án ra ngoài nguồn trả `422 INVALID_DRAFT_ITEM`; nguồn đổi trả `409` và không tạo câu; duyệt lại cùng danh sách
   trả kết quả cũ. Giữ thứ tự khóa: bài học trước, bản nháp sau.
7. Test rồi viết phần đặt câu: ba nhánh ở mục "Vị trí câu có nguồn"; bài có hai bài đọc thì câu đi đúng bài; block bài viết bị bỏ qua.
   Test tích hợp gọi `JdbcQuestionPassageReader.passagesOf` và xác nhận trả đúng nguồn.

**Giao diện**

8. Nút "Thêm bài đọc" cạnh các nút thêm block, mở modal có một ô dán văn bản.
9. Form sinh câu: KP cần nguồn thì hiện ô "Nguồn" bắt buộc, liệt kê bài đọc hoặc audio của bài học; bài chưa có nguồn thì báo lỗi đỏ dưới
   ô. Ẩn TFNG khi không có nguồn. Hiện số lượt còn lại như form của đề. Số câu
   vượt giới hạn của nguồn ngắn thì báo lỗi đỏ dưới ô số câu.
10. Gửi xong thì mở modal duyệt tại chỗ, dùng chung `DraftReview`. Gặp `LESSON_DRAFT_OPEN` thì mở `details.draftId`. Mở lại bài học có
   lượt đang dở thì nút đổi thành "Duyệt câu AI (n)" hoặc "Đang sinh…", như ở đề.
11. Câu không có nguồn: giữ lựa chọn "Thêm vào khối bài tập mới" khi khối đích đã bị xóa. Câu có nguồn không cần lựa chọn này.
12. Duyệt xong thì tải lại bài học. Trang "Duyệt câu hỏi AI" mở được cả bản nháp có nguồn.

**Chặn hồi quy**

13. `mvn -q -pl services/content-service -am test` (gồm `ArchitectureTest`); `mvn -q -pl infra/api-gateway test`; `npm run typecheck`,
    `npm run lint`.

## Success Criteria

- [ ] KP Reading/Listening không có nguồn thì không sinh được và không mất lượt.
- [ ] Author dán bài đọc, sinh câu, duyệt, thấy câu trong block bài tập mà không rời bài học.
- [ ] Học viên thấy bài đọc trong bài học cùng các câu đã xuất bản; khi ôn lại, câu hiện kèm đúng bài đọc nguồn.
- [ ] KP ngữ pháp, từ vựng chạy như trước.

## Risk Assessment

| Rủi ro | Xử lý |
| --- | --- |
| Author đổi thứ tự block sau khi duyệt làm câu tách khỏi nguồn | Hành vi sẵn có với mọi câu trong bài học; không xử lý đợt này |
| `GET /questions/{draftId}` nuốt đường dẫn `/questions/open` | Test controller cho cả hai đường dẫn |
| Giới hạn tần suất `ai` ở Gateway áp nhầm cho GET mới | Giữ test `AuthRouteConsistencyTest`, thêm đường dẫn mới |
| Transcript lộ cho học viên | Chỉ trả trong API của author; không đổi API học viên |
