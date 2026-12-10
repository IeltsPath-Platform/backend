---
title: "Trắc nghiệm KP Writing tính mastery (trừ bài tập trong lesson)"
description: "Bỏ luật lọc: câu trắc nghiệm của KP Writing ở luyện tự do, bài ôn giỏ, Practice, thi, probe chẩn đoán ghi bằng chứng mastery; bài tập trong lesson vẫn không."
status: completed
priority: P2
branch: "feat/examiner-grading-fallback"
tags: [learning, mastery, writing]
blockedBy: []
blocks: []
created: "2026-12-10T02:15:00.000Z"
createdBy: "ck:plan"
source: manual
---

# Trắc nghiệm KP Writing tính mastery

Plan cho Codex. Không có ngữ cảnh cuộc trò chuyện: mọi quyết định cần thiết nằm ở đây và ở phase 1.

## Quyết định của người dùng (2026-12-10)

| # | Quyết định |
|---|---|
| Q1 | Bài ôn Writing do hệ thống giao khi yếu tiêu chí (`WRITING_CRITERION`) **vẫn là bài viết ngắn**, chỉ AI chấm. Không đổi. |
| Q2 | Câu trắc nghiệm / điền chỗ trống của KP kỹ năng Writing **tính mastery** ở mọi nơi **trừ bài tập trong lesson**. |
| Q3 | Bài tập trong lesson (khối bài tập của lesson) giữ nguyên: câu của KP Writing **không** ghi bằng chứng. |
| Q4 | Bài viết (essay) tính mastery như cũ, kể cả luật "mỗi đề chỉ lần chấm thành công đầu tiên được tính". Không đổi. |

| Q5 | Sai trắc nghiệm KP Writing chỉ làm mastery giảm, **không sinh bài ôn**. Bài ôn Writing chỉ đến từ bài viết yếu. (xác nhận) |
| Q6 | **Không backfill**: bằng chứng cũ giữ nguyên, mastery chỉ đổi từ lúc triển khai. (xác nhận) |
| Q7 | Chấp nhận `estimatedBand` Writing có thể cao hơn vì trắc nghiệm; không thêm giới hạn riêng. Theo dõi số liệu sau triển khai. (xác nhận) |

Trước đây (plan `261206-2315-writing-learning-redesign`, Overview điểm 1; `AGENTS.md` §3.8; `free-practice-v1.md`): "Mastery của
KP Writing chỉ đến từ bài viết". Plan này **đảo luật đó**, trừ lesson.

## Phases

| Phase | Name | Status |
|-------|------|--------|
| 1 | [Lọc trắc nghiệm Writing theo nguồn](./phase-01-loc-trac-nghiem-writing-theo-nguon.md) | Completed |

Kiểm chứng 2026-12-10: [báo cáo triển khai, file sửa và kết quả test](./reports/writing-objective-verification.md).
Learning: 2.707 xanh, 2 skip; ArchitectureTest riêng: 3 xanh; frontend typecheck/eslint xanh, không chạy test frontend.
Chưa commit, chưa push.

## Acceptance

- Trả lời trắc nghiệm KP Writing ở luyện tự do, bài ôn giỏ, Practice, thi, probe chẩn đoán: có dòng `kp_evidence`, mastery đổi.
- Cùng loại câu trong bài tập lesson: không ghi bằng chứng (như hiện nay).
- Không có bài ôn thường (trắc nghiệm) nào mới sinh cho KP Writing chỉ vì sai trắc nghiệm.
- Bài ôn tiêu chí Writing, bài viết, luật đếm bài viết, bẫy lỗi: hành vi không đổi.
