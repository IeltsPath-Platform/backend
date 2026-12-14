---
title: "Sửa lỗi và nâng chất lượng sinh câu hỏi bằng AI"
description: "Câu AI xuất bản được trong mọi loại đề, có câu trích bằng chứng, bài học Reading/Listening sinh câu từ bài đọc hoặc transcript thật."
status: in-progress
priority: P1
branch: "feat/ai-question-quality"
tags: [feature, bugfix, backend, frontend]
blockedBy: []
blocks: []
created: "2026-12-11T08:06:27.097Z"
createdBy: "ck:plan"
source: skill
---

# Sửa lỗi và nâng chất lượng sinh câu hỏi bằng AI

## Overview

Căn cứ: [báo cáo đánh giá](../reports/brainstorm-261211-1453-ai-question-generation-review-report.md), chủ dự án duyệt ngày
2026-12-11. Repo: `backend/` (content-service) và `frontend/` (khu admin). Đường dẫn trong các phase tính từ gốc từng repo;
`content/` là `services/content-service/src/main/java/com/ieltspath/content/`.

Kết quả cần có:

1. Đề chủ đề và đề cuối khóa có câu AI xuất bản được.
2. Mỗi câu AI sinh từ nguồn có câu trích, trừ đáp án Not Given. Người duyệt thấy đoạn trích được tô sáng.
3. KP Reading/Listening trong bài học sinh câu từ bài đọc hoặc transcript của bài; author dán được bài đọc.
4. AI gợi ý KP cho câu trong đề; author sửa hoặc để trống.
5. Có số liệu chất lượng với LLM thật, trước và sau khi sửa.

## Phases

| Phase | Name | Status |
|-------|------|--------|
| 1 | [Fix question purpose](./phase-01-fix-question-purpose.md) | Pending |
| 2 | [Measure baseline](./phase-02-measure-baseline.md) | Pending |
| 3 | [Evidence and type rules](./phase-03-evidence-and-type-rules.md) | Pending |
| 4 | [Lesson sources and in-place review](./phase-04-lesson-sources-and-in-place-review.md) | Pending |
| 5 | [Knowledge point suggestions](./phase-05-knowledge-point-suggestions.md) | Pending |
| 6 | [Measure again and docs](./phase-06-measure-again-and-docs.md) | Pending |

Phase 1 lên riêng được, không chờ phần còn lại. Phase 2 phải xong trước khi đổi prompt ở phase 3. Phase 4 và 5 đều dựa trên
phase 3 và sửa chung file, nên làm lần lượt.

## Quyết định

| # | Quyết định | Nguồn |
| --- | --- | --- |
| 1 | KP Reading/Listening bắt buộc có nguồn trong bài học; KP ngữ pháp, từ vựng sinh như cũ | Chủ dự án, 11/12 |
| 2 | Author dán bài đọc vào bài học. Không làm tải audio | Chủ dự án, 11/12 |
| 3 | KP cho câu trong đề do AI gợi ý, không bắt buộc | Chủ dự án, 25/11 và 11/12 |
| 4 | Mỗi câu tối đa một KP được gợi ý | Kế hoạch này, để màn duyệt đơn giản |
| 5 | Câu trích và số phương án chỉ kiểm lúc AI sinh, không kiểm khi author sửa | Kế hoạch này, để author sửa được đáp án và duyệt được bản nháp cũ |
| 6 | Câu sinh từ nguồn trong bài học nằm ngay dưới nguồn đó | Chủ dự án, 11/12 |
| 7 | Nguồn trong bài học tối thiểu 40 từ; dưới 80 từ xin tối đa 3 câu. Đề giữ 80 từ | Chủ dự án, 11/12 |
| 8 | KP gợi ý được chọn sẵn, author đổi hoặc bỏ | Chủ dự án, 11/12 |
| 9 | Nhóm tự chấm chất lượng, hai người độc lập, khoảng 45 câu mỗi lần đo | Chủ dự án, 11/12 |
| 10 | Bỏ chấm bằng người: tác giả đã duyệt từng câu trước khi duyệt; chỉ đo tự động (9 nguồn, bản gốc và bản mới) | Chủ dự án, 11/12 |

## Dependencies

- Nhánh `feat/ai-question-quality` ở cả hai repo, tách từ `origin/dev` ngày 2026-12-11. Worktree: `C:/Users/Admin/wt/backend-ai-question-quality`
  và `C:/Users/Admin/wt/frontend-ai-question-quality`. PR gộp vào `dev`.
- Nhánh `feat/admin-navigation-search` (kế hoạch `261211-0109-admin-api-search-and-scroll`) đang sửa dở, chưa commit. Không cần chờ nhánh đó. Phần
  trùng là `ai-drafts/types.ts`, `ai-drafts/api/aiDraftApi.ts` và `lessons/types.ts` ở frontend; nhánh nào merge sau thì gộp ba file này.
- `dev` đang ở migration V172; nhánh trên đã dùng V174, V175. Lấy số trống kế tiếp ngay trước khi merge.

## Quy tắc chung

- Backend viết test trước. Test không gọi LLM thật (`AGENTS.md`); phase 2 và 6 là lượt chạy tay.
- Frontend: chạy `npm run typecheck` và `npm run lint`, không chạy bộ test; sửa test có sẵn nếu hợp đồng đổi. Chủ dự án xem trên màn hình.
- Không thêm dòng giải thích dưới ô nhập. Lỗi nhập hiện chữ đỏ dưới ô; toast chỉ cho lỗi từ backend.
- Thông báo lỗi trả cho client bằng tiếng Việt. Không log nguồn, prompt hay phản hồi của mô hình.
- Không ghi số phase hay mã vấn đề vào tên test, comment, migration, commit.

## Ngoài phạm vi

Nối tiêu đề, `PRACTICE_TEST`, gọi AI lần hai để kiểm tra chéo, so trùng theo nghĩa, tải audio vào bài học, gỡ API bộ luyện tập
đang không dùng.

## Validation Log

### Session 1 — 2026-12-11

**Trigger:** rà kế hoạch trước khi code. **Questions asked:** 4

#### Verification Results

- Tier: Full. Kiểm 30 đường dẫn file được nêu để sửa và các hành vi chính của từng phase.
- Đường dẫn: 30 đúng, 0 sai.
- Hành vi sai, đã sửa trong kế hoạch:
  1. Bài đọc thêm cuối bài có thể đi kèm nhầm câu. `JdbcQuestionPassageReader.passagesOf` lấy block tài nguyên gần nhất phía trên block bài tập.
  2. Mức 80 từ loại 8/24 bài đọc và 3/20 transcript trong bài học mẫu; ngắn nhất 41 từ.
  3. CSS của `DraftReview` chỉ có trong `packages.css`, trang bài học không nạp file này.
  4. Block bài viết chỉ nhận đúng một câu (`LessonBlockKind.classify`), nên câu AI phải tránh loại block này.
- Đã xác nhận: thêm bài đọc không đổi tiến độ học viên, vì `LessonCompletion` chỉ xét block bài tập và bài viết.

#### Questions & Answers

1. **[Architecture]** Câu sinh từ bài đọc đặt ở đâu? Ngay dưới bài đọc nguồn (chọn) | Author chọn block
2. **[Assumptions]** Độ dài tối thiểu của nguồn trong bài học? 40 từ, giới hạn số câu (chọn) | Giữ 80 từ
3. **[Risks]** KP gợi ý hiện thế nào? Chọn sẵn, sửa được (chọn) | Author phải bấm chọn
4. **[Scope]** Ai chấm chất lượng? Nhóm tự chấm, giảm mẫu (chọn) | Người có chuyên môn IELTS | Bỏ đo trước

#### Impact on Phases

- Phase 2, 6: 9 lượt, hai người chấm. Phase 3: chuyển CSS. Phase 4: vị trí câu, độ dài nguồn. Phase 5: KP chọn sẵn.

### Whole-Plan Consistency Sweep

- Files reread: `plan.md` và 6 file phase; đối chiếu thêm báo cáo đánh giá.
- Decision deltas checked: 5 (vị trí câu, độ dài nguồn, KP chọn sẵn, số lượt đo, nơi đặt CSS)
- Reconciled stale references: 2 (mức 80 từ trong báo cáo, dữ liệu mẫu của test ở phase 3)
- Unresolved contradictions: 0
