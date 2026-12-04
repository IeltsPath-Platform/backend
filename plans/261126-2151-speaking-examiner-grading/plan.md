---
title: "Chấm Speaking bằng giám khảo (Luyện tập 4 kỹ năng)"
description: "Học viên Premium gửi bài nói luyện tập cho giám khảo mình chọn; giám khảo nghe, chấm 4 tiêu chí; học viên xem kết quả."
status: pending
priority: P1
branch: "feat/speaking-examiner-grading"
tags: [speaking, examiner, assessment, learning, frontend]
blockedBy: []
blocks: []
created: "2026-11-26T14:53:29.891Z"
createdBy: "ck:plan"
source: skill
---

# Chấm Speaking bằng giám khảo (Luyện tập 4 kỹ năng)

## Mục tiêu

Ở "Luyện tập 4 kỹ năng", bài Speaking có thêm lựa chọn **Giáo viên** bên cạnh AI, giống Writing:
chọn giám khảo → gửi bản ghi → chờ → xem band 4 tiêu chí và nhận xét. Giám khảo có hàng việc và màn chấm Speaking.

## Đã có sẵn (đã đối chiếu code trên `origin/main` 5f9cc670)

| Phần | Hiện trạng |
|---|---|
| Chọn giám khảo, giới hạn bài/ngày, đổi giám khảo, hạn 48h | Xong, dùng chung cho mọi kỹ năng ([plan 261022-1150](../261022-1150-examiner-selection-and-queue/plan.md), [contract](../../docs/contracts/human-review-v1.md)) |
| Yêu cầu chấm độc lập (`human_review_submissions`) | **Chỉ Writing**: `essay_text NOT NULL`, `task TASK_1/2`, job ghi cứng `'WRITING'` |
| Nghe file ghi âm | Chỉ cho bài thi của Assessment (khóa `speaking/{userId}/`) |
| Ghi âm bài luyện | Learning lưu ở bucket `speaking-recordings`, khóa `practice/{userId}/` |
| Quyền Premium | Gửi giám khảo không giới hạn, không trừ lượt ([plan 261124-2210](../261124-2210-premium-grading-benefits/plan.md)) |
| Frontend giám khảo | Hàng việc Writing lọc theo `skill`; trang Speaking là trang trống |

## Phạm vi

**Làm:** bài luyện Speaking trong kho 4 kỹ năng (một part hoặc cả đề).

**Chưa làm:** bài nói trong lesson (`practice_attempt_id`, có luật mastery riêng); thi placement/khóa; gửi giám khảo
bài AI đã chấm; đánh dấu lỗi theo mốc thời gian trong audio; app mobile.

Bài luyện ngoài khóa **không đổi mastery** (đúng contract hiện tại), nên giám khảo chấm xong chỉ là phản hồi.

## Giả định mình chọn, cần bạn xác nhận

| # | Giả định | Nếu khác |
|---|---|---|
| A1 | Giữ quy tắc Premium **không giới hạn** như `main`. PR #215 đang bỏ quy tắc này | Đổi chữ ở UI và test; luồng gọi Access không đổi |
| A2 | Chỉ làm kho 4 kỹ năng, chưa làm bài nói trong lesson | Thêm 1 phase (mastery, nộp attempt) |
| A3 | Mỗi bài chọn **AI hoặc giáo viên** lúc gửi | Thêm nút "nhờ giáo viên" ở trang kết quả AI |
| A4 | Giám khảo cho band FC, LR, GRA, PR + nhận xét từng tiêu chí + nhận xét chung; mã lỗi `SPK_*` tùy chọn | Sửa form và DTO |
| A5 | Gửi giáo viên không phụ thuộc AI (Azure/LLM tắt vẫn gửi được) | |
| A6 | Bản ghi đang chờ chấm không bị xóa bởi dọn dẹp 90 ngày | |

## Phases

| # | Phase | Repo | Phụ thuộc | Status |
|---|---|---|---|---|
| 1 | [Gỡ chặn `main`](./phase-01-go-chan-main.md) | backend | — | Pending |
| 2 | [Assessment: review Speaking](./phase-02-assessment.md) | backend | 1 | Pending |
| 3 | [Learning: gửi, theo dõi, hủy](./phase-03-learning.md) | backend | 2 | Pending |
| 4 | [Frontend học viên](./phase-04-frontend-hoc-vien.md) | frontend | 3 | Pending |
| 5 | [Frontend giám khảo](./phase-05-frontend-giam-khao.md) | frontend | 2 | Pending |
| 6 | [Kiểm thử đầu cuối và tài liệu](./phase-06-kiem-thu-va-tai-lieu.md) | cả hai | 4, 5 | Pending |

## Luồng

```text
Học viên (FE) ── tạo bài (mode=EXAMINER) ──> Learning ── upload ghi âm ──> bucket speaking-recordings
              ── send-to-examiner ──> Learning ── consume credit ──> Access
                                              └─ tạo review (khóa ghi âm) ──> Assessment ──> thông báo giám khảo
Giám khảo (FE) ──> Assessment: hàng việc → nhận → nghe (URL ký) → nháp → hoàn thành ──> thông báo học viên
Học viên (FE) ──> Learning ──> Assessment: đọc kết quả
```

Chiều HTTP vẫn một chiều Learning → Assessment. Assessment không gọi ngược Learning.

## Nhánh

| Repo | Nhánh `feat/speaking-examiner-grading` tách từ | Lưu ý |
|---|---|---|
| backend | `origin/main` | Chưa gồm PR #215 (sửa Docker, V148) |
| frontend | `fix/speaking-result-ui` (67a49a4) | Commit này đã bỏ popup chọn người chấm của Speaking; `main` còn mới hơn 2 commit (#127), merge không xung đột |

## Tiêu chí hoàn thành

- Học viên Premium gửi một bài nói cho giám khảo A; A thấy trong hàng việc, nghe được, chấm; học viên thấy kết quả.
- Giám khảo khác không thấy bài và không lấy được URL ghi âm.
- Hủy/đổi giám khảo hoạt động như Writing, lượt không bị trừ hai lần.
- Luồng AI Speaking và luồng giám khảo Writing không đổi hành vi (test cũ xanh).

## Câu hỏi mở

1. A1: PR #215 bỏ quyền không giới hạn. Giữ hay bỏ?
2. A2, A3: phạm vi như vậy đủ chưa?
3. Ai sửa migration trùng trên `main` (phase 1)? Cần tránh hai người đổi số khác nhau.
