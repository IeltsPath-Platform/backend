---
title: "Sửa các điểm của review kiến trúc backend"
description: "Sửa 13 finding (F1–F13) của bản review kiến trúc trên main, giữ nguyên nghiệp vụ: HTTP ra khỏi transaction, persistence ra khỏi application, thu hồi token, gỡ chức năng đánh giá AI đã bỏ, retry consumer và outbox dùng chung, chia module con cho learning. Kèm một phase dọn chức năng đã ẩn của content author."
status: proposed
priority: P2
branch: "main"
tags: [architecture, clean-architecture, transaction, messaging, outbox, redis, refactor, feature-removal]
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

Mục tiêu: sửa cấu trúc, **không đổi nghiệp vụ, không đổi contract HTTP hay event**. Chỗ nào buộc phải đổi hành vi (retry consumer, outbox relay, thu hồi token) được ghi rõ trong phase và cần duyệt trước. Ngoại lệ duy nhất: phase 3 gỡ chức năng đánh giá AI đã bị bỏ cùng các endpoint của nó, và từ đó AI luôn chấm Writing theo rubric "Đang dùng" thay vì theo phiên bản được ghim. Phase 10 và 11 nằm ngoài bản review. Phase 10 gỡ "Việc cần làm" của content author và các số liệu chỉ phục vụ chức năng đó, theo yêu cầu.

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
| 1 | [HTTP ra khỏi transaction và khóa ở learning](./phase-01-learning-http-ngoai-transaction.md) | F1 | High | L | Không | Phần lớn xong: use case đã chuyển ([#316](https://github.com/IeltsPath-Platform/backend/pull/316) đến [#326](https://github.com/IeltsPath-Platform/backend/pull/326) đã merge); còn PR đang mở (#327–#331, #334, #335) |
| 2 | [Thu hồi access token qua Redis](./phase-02-thu-hoi-token-redis.md) | F10 | Medium (bảo mật) | S | Đã quyết: cho qua, sửa phía ghi | Xong ([#268](https://github.com/IeltsPath-Platform/backend/pull/268)) |
| 3 | [Gỡ chức năng đánh giá AI và cơ chế ghim phiên bản prompt](./phase-03-go-danh-gia-ai-va-ghim-phien-ban-prompt.md) | F2, F3 | High | M | Đã quyết: gỡ cả hai | Xong: backend ([#273](https://github.com/IeltsPath-Platform/backend/pull/273), [#274](https://github.com/IeltsPath-Platform/backend/pull/274)) và web ([frontend #142](https://github.com/IeltsPath-Platform/frontend/pull/142)) |
| 4 | [Persistence ra khỏi application, luật ArchUnit mới](./phase-04-persistence-ra-khoi-application.md) | F2 | High | M | Không | Xong ([#278](https://github.com/IeltsPath-Platform/backend/pull/278), [#279](https://github.com/IeltsPath-Platform/backend/pull/279), [#284](https://github.com/IeltsPath-Platform/backend/pull/284)–[#290](https://github.com/IeltsPath-Platform/backend/pull/290), luật ArchUnit [#304](https://github.com/IeltsPath-Platform/backend/pull/304)) |
| 5 | [Các vi phạm layer nhỏ](./phase-05-vi-pham-layer-nho.md) | F8, F9, F11, F12 | Medium/Low | S | Không | Xong ([#281](https://github.com/IeltsPath-Platform/backend/pull/281), [#282](https://github.com/IeltsPath-Platform/backend/pull/282), [#283](https://github.com/IeltsPath-Platform/backend/pull/283)) |
| 6 | [Một cơ chế retry consumer](./phase-06-hop-nhat-retry-consumer.md) | F4, F6 | Medium | M | Đã duyệt | Xong ([#269](https://github.com/IeltsPath-Platform/backend/pull/269), [#293](https://github.com/IeltsPath-Platform/backend/pull/293)–[#303](https://github.com/IeltsPath-Platform/backend/pull/303)) |
| 7 | [Outbox relay dùng chung](./phase-07-outbox-relay-dung-chung.md) | F5 | Medium | L | Đã duyệt; con số retry chốt ở bước 1 của phase | Xong ([#305](https://github.com/IeltsPath-Platform/backend/pull/305), [#306](https://github.com/IeltsPath-Platform/backend/pull/306), [#308](https://github.com/IeltsPath-Platform/backend/pull/308), [#310](https://github.com/IeltsPath-Platform/backend/pull/310)–[#314](https://github.com/IeltsPath-Platform/backend/pull/314)) |
| 8 | [Module con cho learning](./phase-08-learning-module-con.md) | F7 | Medium | L | Đã duyệt: bản đồ 10 module, layer trước | Xong: chia module và luật ArchUnit ([#339](https://github.com/IeltsPath-Platform/backend/pull/339)); tách `LearningContentClient` và `SubmitPracticeAttemptUseCase` (PR tiếp theo); vòng cũ đóng băng theo thiết kế |
| 9 | [Dọn hạ tầng lặp và tài liệu lệch](./phase-09-don-ha-tang-lap.md) | F13 | Low | S | Không (đã bỏ mục jitter) | Xong ([#291](https://github.com/IeltsPath-Platform/backend/pull/291), [#292](https://github.com/IeltsPath-Platform/backend/pull/292), [#293](https://github.com/IeltsPath-Platform/backend/pull/293); factory request chung [#337](https://github.com/IeltsPath-Platform/backend/pull/337) và quy ước khóa Redis [#338](https://github.com/IeltsPath-Platform/backend/pull/338) đã merge) |
| 10 | [Gỡ "Việc cần làm" của content author và các số liệu đi kèm](./phase-10-go-viec-can-lam-cua-content-author.md) | Ngoài review | — | M | Đã quyết | Xong: backend ([#272](https://github.com/IeltsPath-Platform/backend/pull/272), [#275](https://github.com/IeltsPath-Platform/backend/pull/275)) và web ([frontend #142](https://github.com/IeltsPath-Platform/frontend/pull/142)) |
| 11 | [Gỡ bộ chấm essay dự phòng của Assessment](./phase-11-go-bo-cham-essay-du-phong-cua-assessment.md) | Ngoài review | — | M | Đã quyết | Xong ([#276](https://github.com/IeltsPath-Platform/backend/pull/276), [#277](https://github.com/IeltsPath-Platform/backend/pull/277), [#280](https://github.com/IeltsPath-Platform/backend/pull/280)) |

## Tiến độ (05/12/2026)

Chi tiết trong [progress.md](./progress.md). Phase 2–7, 10 và 11 xong; phase 1 phần lớn xong (use case của learning đã chuyển, còn PR đang mở và một lượt chạy toàn bộ test learning sau khi gộp); phase 9 xong (hai PR cuối đang chờ merge); phase 8 chưa bắt đầu. Từ 04/12 PR backend mở vào `dev`.

## Thứ tự và phụ thuộc

Production chạy 1 instance mỗi service trên một VPS (quyết định 02/12/2026). Hệ quả cho thứ tự:

- Phase 6 vẫn làm sớm. Mất message khi retry không phụ thuộc số instance: kết nối tới broker rớt đúng lúc gửi bản retry thì một instance cũng mất. Lỗi hiếm, nhưng phase nhỏ.
- Phase 7 lùi về sau. Phát trùng event do hai relay cùng chạy không xảy ra với 1 instance; phần còn lại của phase là gộp 7 bản relay lặp. Phase này phải xong **trước khi** tăng số instance của bất kỳ service nào có outbox.

Backend PR #263 (báo cáo kết quả AI) đã merge vào `main` (`e8996fd1`), nên phase 6, 7 và mục token service của phase 9 không còn phải chờ. Mọi phase đã có đủ quyết định để bắt đầu. Số phase giữ nguyên để link không đổi; thứ tự làm:

```text
1      trước tiên: rủi ro vận hành lớn nhất (cạn pool 8 kết nối khi Content chậm)
2      song song với 1: nhỏ, liên quan bảo mật, khác service
6      ngay sau 1: nhỏ, sửa lỗi mất message khi retry
3 → 4  song song với 6 (assessment, access, content; không đụng messaging).
       Phase 3 có sửa EssayGrader của learning: không làm cùng lúc với PR nào của phase 1 đụng luồng chấm essay
5      song song, từng mục nhỏ độc lập
7      sau 3–6; bắt buộc xong trước khi chạy quá 1 instance
8      làm cuối: chỉ di chuyển package, đụng nhiều file, dễ xung đột với nhánh đang mở
9      làm khi tiện
10     làm trước 8. PR web của 10 và của 3 cùng sửa AdminRoutes.tsx và adminMenu.ts:
       làm chung một PR hoặc nối tiếp nhau. Phase 10 có sửa DiagnosticFlow và WorkItemSync
       của learning: không làm cùng lúc với PR nào của phase 1 đụng hai lớp đó
11     sau 3 (cùng sửa các lớp chấm của assessment). PR learning (thử lại, hạn mức) trước,
       rồi PR assessment gỡ bộ chấm dự phòng, cuối cùng cấu hình và tài liệu
```

## Acceptance criteria

- Không use case nào của learning trong danh sách phase 1 gọi HTTP khi đang có transaction hoặc advisory lock; có test tự động bắt được vi phạm mới.
- Không lớp nào ở `application` hoặc `domain` import `org.springframework.jdbc`, `jakarta.persistence.EntityManager`; luật ArchUnit mới xanh ở cả 9 service với store rỗng.
- `archunit_store` của learning và content rỗng (hiện 4 và 10 dòng).
- Chức năng đánh giá AI không còn trong code (endpoint, service, cấu hình, màn hình web). Hai bộ chấm Writing luôn dùng rubric "Đang dùng" của Content; Learning không còn gọi Assessment trước mỗi lần chấm.
- Consumer chỉ còn một cơ chế retry; message chỉ được ack sau khi bản retry đã được broker xác nhận.
- Một cài đặt outbox relay, cùng chính sách retry/backoff, cho mọi service có outbox.
- Token đã thu hồi không còn dùng được khi một lần ghi Redis thất bại (theo quyết định ở phase 2).
- Content author không còn "Việc cần làm" và khối "Khó nhất / Dễ nhất" trên web; hai endpoint `work-items` của learning chỉ còn cho giám khảo, và hàng việc của giám khảo chạy như cũ. Các endpoint `question-stats`, `tree-quality`, `work-item-subjects`, `question-labels` không còn; learning thôi ghi `content_gap_signals`.
- Essay bài thi chỉ còn một bộ chấm AI (Learning), có hạn mức ngày 20 bài (Premium 40) đếm riêng với Writing luyện tập; Assessment không còn client AI hay biến `ASSESSMENT_LLM_*`.
- Mọi test hiện có xanh; contract trong `docs/contracts/` không đổi, trừ nơi phase ghi rõ.

## Quyết định đã có (02/12/2026)

- Production chạy 1 instance mỗi service trên một VPS (thay câu trả lời "từ 2 instance" trước đó cùng ngày): phase 6 vẫn làm sớm, phase 7 lùi về sau. Code vẫn phải an toàn khi nhiều instance cùng chạy (`AGENTS.md` §3.9), để tăng instance sau này không phải sửa lại.
- Chức năng "Đánh giá AI chấm Writing" (so sánh lệch điểm giữa giám khảo và AI) đã bị bỏ: phase 3 gỡ code thay vì tách port và dựng job. Câu hỏi hoàn hạn mức ngày không còn cần trả lời.
- Gỡ luôn cơ chế ghim phiên bản prompt của màn hình đó: AI luôn chấm theo rubric "Đang dùng" trên trang "Rubric chấm Writing"; trang này không đổi. Chấp nhận mất bước "đánh giá đạt ngưỡng rồi mới cho AI dùng rubric mới".
- Redis không trả lời khi Gateway kiểm tra thu hồi token: vẫn cho request đi qua; sửa phía ghi (thử lại và job ghi bù) ở phase 2.
- Gỡ cả hai mục đang ẩn trong menu của content author khỏi web và backend: "Đánh giá AI chấm Writing" ở phase 3, "Việc cần làm" ở phase 10. "Việc cần làm" của giám khảo giữ nguyên.
- Phase 10 gỡ luôn những gì chỉ phục vụ bốn loại cảnh báo của content author: thống kê câu "Khó nhất / Dễ nhất" ở trang Tổng quan, API số liệu chất lượng cây, và việc ghi nhận "KP thiếu bài luyện". Không xóa bảng hay dữ liệu.
- Phase 6: duyệt sửa `MessageRetry` (chờ broker xác nhận bản retry rồi mới ack bản gốc) và gộp các cơ chế retry về một helper trong `common-events`.
- Phase 7: duyệt module `shared/common-outbox`. Giữ tên bảng `placement_speaking_outbox`, chỉ ghi chú trong tài liệu rằng bảng chở nhiều loại event. Số lần thử, backoff, thời gian giữ dòng đã phát: người làm đề xuất sau bước so sánh 7 relay, trình duyệt trong PR của module chung.
- Phase 8: duyệt bản đồ 10 module con và cách đóng gói layer trước (`learning.<layer>.<module>`).
- Phase 9: bỏ mục jitter cho `ResilientCall`; với 1 instance gần như không có lợi. Xem lại khi tăng instance.
- Phase 11: gỡ bộ chấm essay dự phòng của Assessment. Learning thử lại tối đa 4 lần (tăng dần), Assessment gửi lại tối đa 2 lần khi Learning im lặng, hết lượt thì theo luật có sẵn (giám khảo; thi đầu vào ra kết quả một phần). Hạn mức essay bài thi chuyển sang Learning: 20 bài mỗi ngày, Premium 40, đếm riêng với Writing luyện tập. Essay có đề thiếu dữ liệu không cần xử lý riêng: Content đã không cho xuất bản.
- Plan này nằm trong PR riêng, tách khỏi PR tính năng báo cáo kết quả AI.

## Việc còn phải chốt trong lúc làm

Không còn câu hỏi nào chặn việc bắt đầu một phase. Hai việc được chốt khi làm tới:

1. Phase 7, bước 1: thứ tự event theo aggregate. Người làm đọc code từng luồng và ghi kết luận vào bảng so sánh; với 1 instance chưa có rủi ro.
2. Phase 7, bước 1: con số chung cho số lần thử, backoff và thời gian giữ dòng đã phát, trình duyệt trong PR của module chung.
