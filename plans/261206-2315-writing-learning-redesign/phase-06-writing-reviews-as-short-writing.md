---
phase: 6
title: "Writing reviews as short writing"
status: completed
priority: P2
dependencies: [3, 4]
---

# Phase 6: Writing reviews as short writing
<!-- Updated: Red Team Session 1 - dùng đường practice set + WRITING_CRITERION có sẵn (bộ 1 câu SHORT); chỉ đóng khi lần viết đầu đạt; hết đề → tuỳ chọn; kho đề thuộc phase này; spike trước phase 7 -->
<!-- Updated: 2026-12-07 - nhắc lại trước khi viết kèm câu sai của người học; trượt 2 đề → tuỳ chọn; trắc nghiệm Writing sai không sinh ôn tập -->

## Overview
Ôn tập cho KP Writing yếu là **một bài viết ngắn mới** (đề khác, cùng KP), có bước **nhắc lại cá nhân hoá** trước khi viết. Bộ ôn trắc nghiệm không còn dùng cho KP Writing (chúng không kéo được mastery Writing sau phase 2). **Không** xây loại review hay source mới: đóng gói mỗi đề ôn thành **practice set 1 câu SHORT không gắn bài học**, đi qua đường ôn tập `WRITING_CRITERION` hiện có (chọn set chưa làm, `WritingCriterionReviews.java:74-92`) và luồng practice essay hiện có (chấm, `counted`, luật đếm phase 1).

## Requirements
Khác với ôn tập Reading/Listening (giữ nguyên):

| | Reading / Listening | Writing |
|---|---|---|
| Nội dung | Bộ ≥ 3 câu trắc nghiệm | 1 đề viết ngắn mới, checklist chỉ gồm KP đang ôn |
| Thứ tự | Làm bộ; trượt lần 1, 3 → lý thuyết | **Nhắc lại trước** (lý thuyết + bài mẫu + câu sai của người học), rồi viết |
| Xong | Bộ đạt | Lần viết đầu trên đề ôn đạt mọi mục của KP |
| Bắt buộc → tuỳ chọn | Theo giới hạn trượt chung | **Trượt 2 đề** hoặc hết đề |

- **Nguồn sinh ôn tập Writing:** chỉ từ **bài viết được tính** có KP chưa đạt (checklist SHORT, judgment KP của essay, tiêu chí dưới pass band; AI hoặc giám khảo). Ôn tập **tuỳ chọn**; yếu lại ở bài được tính khác khi còn chờ → **bắt buộc** (`promoteCriterionReviewsToBlocking` hiện có).
- **Trắc nghiệm sai trên KP Writing không sinh ôn tập** (bài học, practice, bài kiểm tra) — đã chốt. Ngoại lệ: ôn bẫy lỗi `ERROR_PATTERN` từ đáp án nhiễu giữ như cũ (điểm bẫy được miễn lọc ở phase 2).
- **Bước nhắc lại (đã chốt):** trước khi viết, hiện lý thuyết ngắn của KP, bài mẫu của đề ôn, và **trích dẫn câu sai + lý do** lấy từ bài viết đã sinh ra ôn tập (review item đã nhớ bài nguồn qua `FailedWritingCriterion.fromSubmission`; lấy mục FAIL của KP đó trong grade của bài nguồn). Không có trích dẫn (vd. tiêu chí band) → bỏ phần câu sai.
- Bộ ôn essay-only được phép **1 câu** (hiện `MIN_SET_QUESTIONS = 3`, `WritingCriterionReviews.java:27, 79-80`).
- **Xong** khi lần viết đầu trên một đề ôn **đạt** KP được ôn. Sửa bài để luyện được (mất phí như mọi lần chấm) nhưng **không** đóng ôn tập. Trượt → đề ôn chưa làm tiếp theo (bước nhắc lại hiện câu sai mới nhất).
- **Trượt 2 đề (đã chốt)** hoặc **hết đề** → ôn tập chuyển từ bắt buộc sang **tuỳ chọn**, vẫn nằm trong danh sách ôn.
- Bài viết ôn lần đầu được tính mastery (đề mới, luật phase 1); phí như mọi lần chấm (3 điểm, Premium miễn phí).
- Quyền: dùng kiểm tra sở hữu / trạng thái chờ của review item hiện có (`findOwned`); đề lấy từ review item phía server.
- Ngoài phạm vi (đã chốt): ôn bẫy lỗi dạng "sửa lỗi" sinh từ câu sai của người học.

## Architecture
- Content: kho đề ôn = gói `PRACTICE_SET` 1 câu SHORT, không `lesson_id`, gắn KP, có đáp án mẫu (`explanation`) (publish được nhờ phase 3). **Nội dung seed ở phase 10** (phase này chỉ chốt cách đóng gói qua spike và làm code).
- Learning:
  - `WritingCriterionReviews` chọn set essay-only cho KP Writing; nới min câu cho set essay-only.
  - Review KP Writing bắt đầu ở bước nhắc lại (tái dùng stage `THEORY` của `ReviewItem` làm bước đầu cho Writing, thay vì sau lần trượt) — API trả thêm phần "câu sai lần trước" từ bài nguồn.
  - Giới hạn trượt riêng cho Writing = 2 đề (cơ chế "quá giới hạn → tuỳ chọn" đã có trong `ReviewItem`).
  - Planner ôn tập từ trắc nghiệm (`PracticeReviewPlanner`, ôn từ bài kiểm tra, bài tập bài học) bỏ qua KP skill WRITING (trừ điểm bẫy).
- **Spike (bắt buộc, trước phase 7, ≤ ½ ngày):** xác nhận luồng review → practice attempt chạy được với set chỉ 1 câu SHORT, và stage THEORY dùng được làm bước đầu. Ghi kết quả vào `reports/`. Không chạy được với chi phí hợp lý → hỏi người dùng trước khi cắt.

## Related Code Files
- Modify (learning): `application/writing/service/WritingCriterionReviews.java`, `application/review/service/CriterionReviewCompletion.java`, `domain/review/aggregate/ReviewItem.java` (bước đầu THEORY + giới hạn trượt 2 cho Writing), `ReviewItemRepository` + JDBC, `PracticeReviewPlanner` và các planner ôn từ trắc nghiệm (bỏ KP Writing), API xem ôn tập (phần nhắc lại + câu sai)
- Content seed (kho đề ôn, nhắc lại, bộ bẫy lỗi bổ sung): **phase 10**. Test của phase này dùng gói ôn dựng trong test.

## Tests first (viết trước, phải đỏ)
- Bài viết được tính, KP FAIL → ôn tập tuỳ chọn trỏ set SHORT chưa làm *(đỏ: hiện cần ≥ 3 câu)*.
- Mở ôn tập Writing → bước đầu là nhắc lại, có trích dẫn câu sai + lý do từ bài nguồn.
- Yếu lại → bắt buộc; bài học tiếp theo `REVIEW_REQUIRED`.
- Lần viết đầu trên đề ôn đạt → đóng, evidence ghi; bản sửa đạt → không đóng.
- Trượt đề 1 → đề 2 (nhắc lại hiện câu sai mới); trượt đề 2 → tuỳ chọn, không chặn.
- Hết đề → tuỳ chọn.
- Trắc nghiệm Writing sai (bài học, practice, bài kiểm tra) → không sinh ôn tập cho KP Writing; đáp án nhiễu bẫy → vẫn sinh `ERROR_PATTERN`; Reading sai → như cũ.
- Review của user khác / đề do client gửi lệch → từ chối.

## Implementation Steps
1. Spike (trước phase 7), ghi report.
2. Viết tests, thấy đỏ.
3. Learning: chọn set essay-only, nới min câu, bước nhắc lại, đóng khi đạt lần đầu, giới hạn trượt 2, hết đề → tuỳ chọn, planner trắc nghiệm bỏ KP Writing.
4. (Nội dung kho đề ôn: phase 10.)
5. Frontend: màn hình ôn tập Writing (nhắc lại + câu sai → viết ngắn → checklist) — phase 8 nếu chưa làm.
6. Chạy suite learning-service + content-service.

## Success Criteria
- [ ] Tests xanh; ôn tập R/L không đổi.
- [ ] End-to-end local (sau khi phase 10 có nội dung): KP Writing yếu → ôn tập (nhắc lại có câu sai) → viết đạt → đóng, mastery cập nhật.

## Risk Assessment
- Spike thất bại → hỏi người dùng, không tự cắt.
- Người không Premium tốn điểm khi ôn → giới hạn trượt 2 đề rồi thành tuỳ chọn.
