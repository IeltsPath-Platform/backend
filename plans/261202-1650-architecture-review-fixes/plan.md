---
title: "Sửa các điểm của review kiến trúc backend"
description: "Sửa 13 finding (F1–F13) của bản review kiến trúc trên main, giữ nguyên nghiệp vụ: HTTP ra khỏi transaction, persistence ra khỏi application, thu hồi token, retry consumer và outbox dùng chung, chia module con cho learning."
status: proposed
priority: P2
branch: "main"
tags: [architecture, clean-architecture, transaction, messaging, outbox, redis, refactor]
blockedBy: []
blocks: []
related: [261031-2145-backend-reliability-patterns, 261202-0050-ai-result-report]
created: "2026-12-02T09:50:00.000Z"
---

# Sửa các điểm của review kiến trúc backend

## Overview

Đầu vào:

- Bản review `Review_Kien_Truc_Backend_IELTSPath_main_bf217e05.md` (13 finding, không có Critical).
- Kết quả đối chiếu lại trên `main` @ `56627495`: [reports/architecture-review-recheck-261202-1650-main-56627495-report.md](reports/architecture-review-recheck-261202-1650-main-56627495-report.md). Cả 13 finding còn đúng, chưa cái nào được sửa.

Mục tiêu: sửa cấu trúc, **không đổi nghiệp vụ, không đổi contract HTTP hay event**. Chỗ nào buộc phải đổi hành vi (retry consumer, outbox relay, thu hồi token) được ghi rõ trong phase và cần duyệt trước.

## Nguyên tắc chung

- Mỗi phase là một chuỗi PR nhỏ, độc lập, merge được riêng. Không gộp hai phase vào một PR.
- Viết test khóa hành vi hiện có trước, rồi mới di chuyển code. Bộ test hiện có phải giữ xanh sau từng PR.
- Sửa xong một vi phạm đang đóng băng thì xóa dòng tương ứng trong `src/test/resources/archunit_store` cùng PR, để luật có hiệu lực trở lại. Không tự cập nhật store theo chiều thêm vi phạm.
- Thay đổi ở `shared/common-*`, Gateway, config tập trung là PR riêng và cần duyệt (`AGENTS.md` §5: không đổi hành vi pattern dùng chung như tác dụng phụ).
- Không đưa mã finding (F1…), số phase hay tên plan vào code, comment, tên test, migration hoặc commit.
- Tài liệu (`AGENTS.md`, `docs/system-architecture.md`, `README.md` bảng pattern, contract) cập nhật trong cùng PR với thay đổi hành vi.

## Phases

| Phase | Nội dung | Finding | Mức | Effort | Cần duyệt trước | Status |
| --- | --- | --- | --- | --- | --- | --- |
| 1 | [HTTP ra khỏi transaction và khóa ở learning](./phase-01-learning-http-ngoai-transaction.md) | F1 | High | L | Không | Chưa làm |
| 2 | [Thu hồi access token qua Redis](./phase-02-thu-hoi-token-redis.md) | F10 | Medium (bảo mật) | S | Đã quyết: cho qua, sửa phía ghi | Chưa làm |
| 3 | [Đánh giá AI của assessment: port và job bền](./phase-03-assessment-danh-gia-ai-port-va-job.md) | F2, F3 | High | M | Không | Chưa làm |
| 4 | [Persistence ra khỏi application, luật ArchUnit mới](./phase-04-persistence-ra-khoi-application.md) | F2 | High | M | Không | Chưa làm |
| 5 | [Các vi phạm layer nhỏ](./phase-05-vi-pham-layer-nho.md) | F8, F9, F11, F12 | Medium/Low | S | Không | Chưa làm |
| 6 | [Một cơ chế retry consumer](./phase-06-hop-nhat-retry-consumer.md) | F4, F6 | Medium | M | Có: đổi hành vi `MessageRetry` | Chưa làm |
| 7 | [Outbox relay dùng chung](./phase-07-outbox-relay-dung-chung.md) | F5 | Medium | L | Có: module shared mới, chính sách retry | Chưa làm |
| 8 | [Module con cho learning](./phase-08-learning-module-con.md) | F7 | Medium | L | Có: bản đồ module | Chưa làm |
| 9 | [Dọn hạ tầng lặp và tài liệu lệch](./phase-09-don-ha-tang-lap.md) | F13 | Low | S | Phần jitter của `ResilientCall` | Chưa làm |

## Thứ tự và phụ thuộc

Production chạy từ 2 instance mỗi service (quyết định 02/12/2026), nên mất message khi retry và phát trùng event xảy ra được thật: phase 6 và 7 được đẩy lên ngay sau phase 1. Số phase giữ nguyên để link không đổi; thứ tự làm:

```text
1      trước tiên: rủi ro vận hành lớn nhất (cạn pool 8 kết nối khi Content chậm)
2      song song với 1: nhỏ, liên quan bảo mật, khác service
6 → 7  ngay sau 1, và sau khi backend PR #263 (feat/ai-result-report) đã merge
       (cùng sửa listener của notification và relay của learning)
3 → 4  song song với 6 và 7 (assessment, access, content; không đụng messaging)
5      song song, từng mục nhỏ độc lập
8      làm cuối: chỉ di chuyển package, đụng nhiều file, dễ xung đột với nhánh đang mở
9      làm khi tiện; mục token service làm sau khi PR #263 đã merge
```

## Acceptance criteria

- Không use case nào của learning trong danh sách phase 1 gọi HTTP khi đang có transaction hoặc advisory lock; có test tự động bắt được vi phạm mới.
- Không lớp nào ở `application` hoặc `domain` import `org.springframework.jdbc`, `jakarta.persistence.EntityManager`; luật ArchUnit mới xanh ở cả 9 service với store rỗng.
- `archunit_store` của learning và content rỗng (hiện 4 và 10 dòng).
- Run đánh giá AI bị bỏ dở được job nhận lại hoặc đóng `FAILED`; không còn run kẹt `RUNNING`.
- Consumer chỉ còn một cơ chế retry; message chỉ được ack sau khi bản retry đã được broker xác nhận.
- Một cài đặt outbox relay, cùng chính sách retry/backoff, cho mọi service có outbox.
- Token đã thu hồi không còn dùng được khi một lần ghi Redis thất bại (theo quyết định ở phase 2).
- Mọi test hiện có xanh; contract trong `docs/contracts/` không đổi, trừ nơi phase ghi rõ.

## Quyết định đã có (02/12/2026)

- Production chạy từ 2 instance mỗi service: phase 6 và 7 làm ngay sau phase 1.
- Redis không trả lời khi Gateway kiểm tra thu hồi token: vẫn cho request đi qua; sửa phía ghi (thử lại và job ghi bù) ở phase 2.
- Plan này nằm trong PR riêng, tách khỏi PR tính năng báo cáo kết quả AI.

## Câu hỏi mở (cần trả lời trước khi làm phase tương ứng)

1. Có luồng nào cần giữ thứ tự event theo aggregate không? Relay nhiều instance với `SKIP LOCKED` không bảo đảm thứ tự (phase 7).
2. Run đánh giá AI thất bại giữa chừng có hoàn hạn mức ngày đã trừ không? (phase 3)
3. Có đổi tên bảng `placement_speaking_outbox` của learning (đang chở 4 loại event) khi chuyển sang relay chung không? (phase 7)
4. Duyệt hai thay đổi ở code dùng chung: `MessageRetry` chờ broker xác nhận (phase 6) và module `shared/common-outbox` (phase 7).
