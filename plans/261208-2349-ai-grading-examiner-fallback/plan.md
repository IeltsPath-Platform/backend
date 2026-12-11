---
title: "AI chấm lỗi thì giáo viên chấm"
description: "Mọi chỗ AI chấm: khi lỗi kỹ thuật thì giáo viên chấm miễn phí qua hàng chờ chung; gỡ bài thi đang kẹt."
status: completed
priority: P1
branch: "feat/examiner-grading-fallback"
tags: [grading, examiner, assessment, learning, notification, frontend]
blockedBy: []
blocks: []
created: "2026-12-08T16:56:25.110Z"
createdBy: "ck:plan"
source: skill
---

# AI chấm lỗi thì giáo viên chấm

## Overview

**Cập nhật 2026-12-10:** mô tả "miễn phí" ban đầu và luật "không tự hủy" được giữ làm lịch sử; riêng bài luyện nguồn
LESSON/PRACTICE áp dụng [phase 9](./phase-09-phi-diem-va-het-han-hang-chung.md): phí point, thế hệ gửi, tự hủy/hết hạn 96 giờ,
hoàn point và trả bài về lỗi. Bài thi/thi thử và bài tự chọn giáo viên giữ hành vi đã có.

Khi AI hoặc Azure lỗi, học viên vẫn được chấm: giáo viên chấm thay. Thiết kế:
[brainstorm report](../reports/brainstorm-261208-2349-ai-grading-examiner-fallback-report.md). Đã hoàn tất cả tám phase và
nghiệm thu tự động trong [acceptance-final.md](./reports/acceptance-final.md); các bước E2E/Mailpit vẫn cần thử tay.

Sửa bốn lỗi sau review ngày 2026-12-09: [fix-review.md](./reports/fix-review.md). Kiểm tra liên quan:
backend 117 pass, frontend 694 pass, không fail/skip; lint/typecheck/build pass. Không đổi trạng thái tám phase.

Ý chính: việc chấm do hệ thống gửi đi dùng lại đúng loại "bài gửi giáo viên chấm" (`human_review_submissions` +
`grading_jobs`) mà màn giáo viên đã chấm được, chỉ khác là không chỉ định giáo viên, ai rảnh thì nhận.

## Đọc trước khi làm (người thực hiện không có ngữ cảnh trước đó)

1. Hai repo cạnh nhau: backend (thư mục chứa plan này) và frontend `../frontend`. Đọc `AGENTS.md` của **cả hai**; luật
   trong đó thắng plan này khi mâu thuẫn, trừ các thay đổi hợp đồng liệt kê ở dưới.
2. Có `graphify-out/graph.json` thì hỏi `graphify` trước khi grep. Sau khi sửa code chạy `graphify update .`.
3. Số dòng trong plan lấy ở backend `dev` commit `4669771a` (2026-12-09). Frontend đang có người khác sửa. Đọc lại code
   trước khi sửa; số dòng chỉ để tìm chỗ.
4. Làm theo thứ tự **1 → 2 → 3 → 4 → 5 → 8 → 6 → 7**. Mỗi phase: chạy test hiện có để lấy mốc xanh, viết test mới (đỏ), sửa
   code, chạy lại. Phase sau chỉ bắt đầu khi phase trước xanh.
5. Test Testcontainers **tự bỏ qua** khi không có Docker. Phải bật Docker; test bị bỏ qua thì báo là bỏ qua, không báo xanh.
6. Test không gọi LLM hay Azure thật.
7. Chưa được dặn thì không commit, không push, không mở PR, không merge, không deploy. Khi commit: conventional commit,
   không nhắc AI, không ghi số phase hay mã plan (cả trong comment, tên test, tên migration).
8. Migration chỉ thêm mới; kiểm version mới nhất trước khi đặt số (lúc lập plan: assessment V43, learning V81,
   notification V20).
9. Lỗi trả về client: tiếng Việt có dấu; trường hợp web cần xử lý riêng thì có `details.code`.
10. Contract trong `docs/contracts/` sửa cùng lượt với code.

**Dừng lại và hỏi người giao việc khi:**

- Làm đúng plan thì trái một quyết định ở bảng "Quyết định đã chốt".
- Cần đổi hợp đồng (route, event, response) ngoài danh sách "Thay đổi hợp đồng".
- Cần xóa hoặc sửa phá hủy dữ liệu.
- Code thật khác đáng kể với mô tả trong phase (ví dụ đề thi trong khóa có câu Speaking, hoặc một đường chấm không được
  nhắc tới).

## Quyết định đã chốt

Người dùng đã chốt, không đổi nếu chưa hỏi lại.

| Việc | Quyết định |
| --- | --- |
| Phạm vi | Mọi chỗ AI chấm, trừ bài ôn viết ngắn (giữ chỉ AI chấm, chỉ có "Thử lại") |
| Ai chấm bài hệ thống gửi | Hàng chờ chung, giáo viên nào cũng nhận được. Yêu cầu trả bằng credit giữ nguyên |
| Bài thi (đầu vào, chủ đề, đề luyện, thi thử) AI lỗi kỹ thuật | Tự chuyển giáo viên, không giới hạn |
| Bài luyện (bài học, bộ luyện, viết tự do, Speaking luyện) AI lỗi | Nút "Thử lại" và "Gửi giáo viên chấm"; tối đa 2 bài mỗi ngày, Premium 4, tính chung Writing và Speaking. **Từ 2026-12-10 gửi giáo viên mất point, xem [phase 9](./phase-09-phi-diem-va-het-han-hang-chung.md)** |
| Point, credit | Bài thi tự chuyển giáo viên: không trừ. Bài luyện gửi giáo viên sau lỗi AI: **mất point bằng một lần AI chấm (Premium 0), không trừ credit**; hoàn point nếu 96 giờ không ai chấm hoặc học viên hủy (phase 9) |
| AI không ra điểm vì lỗi hệ thống | Trả lại lượt chấm AI trong ngày, mọi chỗ; không thêm giới hạn "Thử lại" |
| Thi đầu vào trong lúc chờ | Hiện ngay phần đã chấm; band và khóa gợi ý cập nhật sau |
| Thi cuối khóa | Writing vẫn do giáo viên chấm; kết quả chờ chấm xong; gỡ bài đang kẹt |
| Thi chủ đề còn phần chờ | Trả phần đã chấm, tính "Hoàn thành", mở chủ đề tiếp (cả đề chỉ có bài viết, không hiện 0%) |
| "Đạt" chủ đề, cờ cần ôn giữa khóa | Chỉ quyết khi đủ điểm |
| Kết quả khóa khi còn chủ đề chờ điểm | Chưa quyết |
| Điểm chấm sau | Chỉ nâng (khóa thành Đạt), không bao giờ hạ kết quả đã đạt |
| Thi thử bị lỗi AI | Đã gửi giáo viên thì **không** hoàn point, lượt 24 giờ vẫn tính. Chỉ hoàn khi phần đó không gửi giáo viên được |
| Báo cáo kết quả AI sai | Luật hoàn point hiện có giữ nguyên |
| Giáo viên nhận rồi bỏ quá 48 giờ | Giáo viên khác được nhận lại |
| Chưa ai nhận quá 48 giờ | Đánh dấu quá hạn, nhắc giáo viên. Riêng bài hàng chung nguồn LESSON/PRACTICE: tự đóng sau 96 giờ và hoàn point (phase 9); TEST/MOCK không đổi |
| Báo giáo viên | Email gộp mỗi giờ khi có bài mới |
| Ghi âm đang chờ chấm | Không dọn theo hạn 90 ngày |
| KP của đề ở Writing dài | Giáo viên đánh Đạt/Chưa đạt **từng** KP (tối đa 4), thay đánh giá KP của AI |
| KP trượt ở Writing ngắn | Tạo bài ôn như AI |
| Gửi giáo viên ở bộ luyện của bài học | Chờ chấm xong mới nộp bộ; hỏi xác nhận trước khi gửi |

## Mặc định do người lập plan chọn

Người dùng đã được báo; làm theo, trừ khi người dùng đổi.

| Việc | Mặc định |
| --- | --- |
| Ghi âm không có tiếng ở thi thử | Band 0 như bỏ trống; không gửi giáo viên, không hoàn point |
| Ghi âm không có tiếng ở thi đầu vào | Không gửi giáo viên, không có band Speaking |
| Gửi bài viết trong bài học cho giáo viên | Phần viết tính xong ngay |
| Thi cuối khóa đang chờ giáo viên mà bấm thi lại cùng đề | Từ chối, để không nhân đôi việc chấm |
| Gửi ghi âm cho giáo viên ở bài luyện | Bắt tích đồng ý |
| Ghi âm thi đầu vào, thi thử có thể tới giáo viên | Thêm một câu báo trước khi ghi |
| Nhận xét giáo viên ở bài thi trong khóa | Hiện band, band từng tiêu chí, nhận xét chung; không hiện đánh dấu lỗi trong bài |

## Hai lỗi có sẵn quyết định cách làm

1. Màn giáo viên **không chấm được** việc gắn với một bài thi (`canGradeHere = !entry.attemptId`), và học viên không chọn
   được giáo viên cho việc đó. Vì vậy Writing thi cuối khóa và essay thi bị AI lỗi đang kẹt vĩnh viễn.
2. Learning bỏ qua điểm đến sau: version 2 của thi chủ đề và đề luyện không cập nhật được gì.

## Phases

| Phase | Name | Status |
|-------|------|--------|
| 1 | [Hàng chờ chung cho bài hệ thống gửi](./phase-01-hang-cho-chung-cho-bai-he-thong-gui.md) | Complete |
| 2 | [Learning nhận điểm chấm sau](./phase-02-learning-nhan-diem-cham-sau.md) | Complete |
| 3 | [Bài thi trong khóa](./phase-03-bai-thi-trong-khoa.md) | Complete |
| 4 | [Thi đầu vào](./phase-04-thi-dau-vao.md) | Complete |
| 5 | [Thi thử](./phase-05-thi-thu.md) | Complete |
| 6 | [Bài luyện: hai nút và giới hạn](./phase-06-bai-luyen-hai-nut-va-gioi-han.md) | Complete |
| 7 | [Báo giáo viên: bài mới và quá hạn](./phase-07-nhac-qua-han.md) | Complete |
| 8 | [KP khi giáo viên chấm](./phase-08-kp-khi-giao-vien-cham.md) | Complete |
| 9 | [Phí point, hết hạn 4 ngày, tự hủy, trả bài về lỗi, viết tự do không KP](./phase-09-phi-diem-va-het-han-hang-chung.md) | Complete — [báo cáo kiểm chứng](./reports/pool-expiry-verification.md) |

## Dependencies

Mốc bổ sung 2026-12-10: [phí point, đóng/hủy và gửi lại hàng chung](./reports/pool-expiry-verification.md).
Full Assessment 721 xanh, Learning 2.692 xanh/2 skip Azure, Notification 240 xanh; 0 failure/error ở lượt cuối.
ArchitectureTest riêng cả ba service xanh; shared có 3 skip Supabase. Frontend chỉ typecheck/eslint, không chạy test/build.

Mốc cuối sau phase 6–7 (2026-12-09): [bài luyện](./reports/phase-06-review.md),
[email hàng chung](./reports/phase-07-review.md), [nghiệm thu cuối](./reports/acceptance-final.md).
Toàn backend: **7.278 pass, 0 fail/error, 6 skip**; toàn frontend lượt cuối một worker: **3.231 pass, 0 fail/skip**;
lint/typecheck/build pass. Các lượt frontend nhiều worker trước bị lỗi được ghi nguyên trạng trong báo cáo.

Mốc sau phase 8 (2026-12-09): [KP khi giáo viên chấm](./reports/phase-08-review.md).
Full Assessment/Learning/shared: 3565 pass, 0 fail/error, 5 skip (live Azure/Supabase); toàn bộ frontend 3224 pass,
lint/typecheck/build pass. Dừng ở mốc trọn phase được phép; tiếp tục 6 → 7, chưa nghiệm thu toàn bộ kế hoạch.

Mốc bàn giao 2026-12-09 sau phase 5: [thi đầu vào](./reports/phase-04-review.md),
[thi thử](./reports/phase-05-review.md), [đối chiếu acceptance tạm](./reports/acceptance-through-mock.md).
Full Assessment/Learning/shared: 3545 pass, 0 fail/error, 5 skip (live Azure/Supabase). Dừng tại mốc được phép sau phase 5.

- 1 trước 3, 4, 5, 6, 7. 2 trước 3, 4. 3 trước 4, 5 (dùng chung service tạo bài). 4 trước 5 (mã ghi âm im lặng và khối báo
  cáo dùng chung). 8 trước 6.
- Thứ tự triển khai: **Learning trước Assessment** (Assessment mới phát kết quả tạm mà Learning cũ xử lý sai); web có trạng
  thái `IN_POOL` trước khi Assessment mới chạy. Triển khai gộp một lần: Learning → web → Assessment → Notification.
  Phase 8 có thứ tự riêng ghi trong phase.
  Bổ sung cho phase 9: Learning và Notification phải hỗ trợ event pool trước khi Assessment bật tự đóng 96 giờ;
  xem [contract triển khai](../../docs/contracts/grading-expiry-v1.md#queue-infrastructure).
- Plan cũ cùng vùng, chỉ tham khảo: `261022-0835-examiner-grading-db`, `261022-1150-examiner-selection-and-queue`,
  `261126-2151-speaking-examiner-grading`, `261207-1730-mock-exam-simulation`.

## Thay đổi hợp đồng

`AGENTS.md` §5 yêu cầu duyệt các thay đổi này. Giao plan này cho người thực hiện là duyệt đúng danh sách dưới đây.

| # | Thay đổi | Phase |
| --- | --- | --- |
| 1 | Bỏ luật "không có hàng chờ chung" (V17) cho việc do hệ thống tạo | 1 |
| 2 | `POST /internal/assessments/human-reviews` nhận `systemReason` thay cho `examinerId` | 1 |
| 3 | Nguồn bài gửi thêm `TEST`; trạng thái việc của học viên thêm `IN_POOL`; response review thêm `systemSent` | 1 |
| 4 | `AssessmentCompleted.v2`: `partial` cho `TOPIC_GATE`, `OFFICIAL_PRACTICE`; `item_results` có thể rỗng; nhiều version | 2, 3 |
| 5 | Response kết quả bài thi thêm `awaitingExaminer`, `items[].examinerReview`; mã `RESULT_PENDING_EXAMINER`, `COURSE_TEST_PENDING` | 3 |
| 6 | Response lịch sử, đề luyện theo mốc, điểm khóa thêm `awaitingExaminer` | 2 |
| 7 | Response kết quả đầu vào và thi thử thêm `pendingExaminerSkills`; thi thử thêm `refundable`, `systemSent` | 4, 5 |
| 8 | Hai route Learning mới `.../examiner-fallback`; response bài nộp thêm `examinerFallbackAvailable` | 6 |
| 9 | Event mới `assessment.grading-pool-waiting.v1` và mẫu mail `examiner-pool-waiting` | 7 |
| 10 | `HumanReviewCompletedV1` thêm `taskPoints` tùy chọn; request chấm xong thêm `taskPoints` | 8 |
| 11 | Response kết quả đầu vào và thi thử thêm `gradedBy: AI \| EXAMINER \| null` trên từng Essay và SpeakingFeedback; chỉ bổ sung trường, người dùng duyệt ngày 2026-12-09 | Sửa sau review |

## Màn hình frontend

Mỗi phase có mục "Frontend" ghi chi tiết. Gốc: `../frontend/src/features/`.

| Màn hình | Đổi gì | Phase |
| --- | --- | --- |
| Hàng chờ và màn chấm của giáo viên (`examiner/grading/`) | Nhãn "Hệ thống gửi" | 1 |
| Trang yêu cầu chấm của học viên (`practice/writing/GradingJobPage.tsx`) | Trạng thái "chờ giáo viên nhận" | 1 |
| Kết quả Speaking giáo viên chấm | Không nói "giáo viên bạn đã chọn" khi hệ thống gửi | 1 |
| Lịch sử làm bài, đề luyện theo mốc | "Đang chờ chấm" thay cho phần trăm tạm | 2 |
| Kết quả thi chủ đề, đề luyện, thi cuối khóa | Phần đã chấm, phần đang chờ, nhận xét giáo viên, màn chờ | 3 |
| Báo cáo thi đầu vào | Kỹ năng đang chờ, nhận xét giáo viên; câu báo trước khi ghi âm | 4 |
| Kết quả và thư viện thi thử | Câu về hoàn phí, phần đang chờ | 5 |
| Bài viết/nói: bài học, bộ luyện, tự do, trang kết quả, lịch sử | Hai nút, hộp xác nhận | 6 |
| Màn chấm Writing của giáo viên, kết quả giáo viên chấm | Ô Đạt/Chưa đạt từng KP | 8 |

Frontend kiểm bằng `npm run lint`, `npm run typecheck`, `npm run build`. Không cần chạy bộ test (người dùng xem trên màn
hình), nhưng test cũ khẳng định câu chữ hay hành vi bị đổi thì sửa cho khớp. Không thêm dependency; dùng shadcn/ui và
`lucide-react`; đủ trạng thái đang tải, lỗi, rỗng.

## Acceptance criteria

- Tắt AI, nộp thi chủ đề có Writing: thấy phần đã chấm ngay, chủ đề tiếp theo mở; giáo viên nhận và chấm được; điểm tự cập
  nhật; học viên đọc được nhận xét.
- AI chạy bình thường, nộp thi cuối khóa có Writing: màn kết quả báo đang chờ giáo viên (không báo lỗi); giáo viên nhận
  được việc; chấm xong thì có kết quả.
- Tắt AI, thi đầu vào: có kết quả tạm; giáo viên chấm xong thì band và khóa gợi ý đổi.
- Tắt AI, thi thử: không hoàn point, lượt 24 giờ vẫn tính, giáo viên chấm xong thấy band.
- Tắt AI, gửi bài luyện cho giáo viên trong một ngày: Free bị từ chối ở bài thứ ba, Premium ở bài thứ năm, bằng tiếng Việt;
  point và credit không đổi.
- Tắt AI, nộp đề chặng chỉ có một bài viết: chủ đề sau mở, màn hình ghi đang chờ chấm, không hiện 0%.
- Hai giáo viên cùng nhận một việc: chỉ một người được.
- Yêu cầu giáo viên trả bằng credit giữ nguyên cách gửi và trừ lượt.
- Giáo viên chấm Writing dài đánh được từng KP của đề; đánh trượt KP ở Writing ngắn thì học viên có bài ôn.

## Giới hạn đã biết, không làm trong plan này

- Thông báo "giáo viên đã chấm xong" dẫn tới `/writing-reviews`; trang này không liệt kê bài thi hệ thống gửi.
- Email giáo viên chịu trần chung 3 mail không phải bảo mật mỗi người mỗi ngày.
- Thi thử Writing có một bài AI chấm và một bài hệ thống gửi thì không trả credit chấm lại được.
- AI sập lâu làm dồn việc không giới hạn ở hàng chờ.
- API chấm theo attempt cũ (`/grading/attempts/{id}/results`) không còn việc mới nhưng giữ nguyên.
- Sơ đồ thi đầu vào trong báo cáo đồ án cần thêm nhánh này sau khi làm xong.

## Validation Log

### Session 1 — 2026-12-09

Bốn câu hỏi, người dùng trả lời: đề chỉ có bài viết vẫn mở chủ đề sau; email gộp mỗi giờ; giữ ghi âm tới khi chấm; Premium
4 bài. Sau phiên, người dùng đổi quyết định thi thử: đã gửi giáo viên thì không hoàn point.

## Red Team Review

### Session — 2026-12-09

Tự rà bốn góc (bảo mật, lỗi khi chạy, giả định, làm thừa).

| # | Finding | Severity | Disposition | Applied To |
|---|---------|----------|-------------|------------|
| 1 | Kết quả tạm thiếu essay làm nơi phát event ném lỗi | Critical | Accept | Phase 3 |
| 2 | Học viên chọn được giáo viên cho việc hàng chung, rồi việc bị tự hủy | High | Accept | Phase 1 |
| 3 | Đường gửi giáo viên của Speaking không nhận bài `NEEDS_EXAMINER` và luôn trừ credit | High | Accept | Phase 6 |
| 4 | Essay `SHORT` cần checklist | Medium | **Rút lại**: bài thi không thể có essay `SHORT` (không có `passBand`) | — |
| 5 | Rủi ro cộng đôi streak, nhiệm vụ không có thật | Medium | Accept | Phase 2 |

## Rà lại trước khi giao thực hiện — 2026-12-09

Đối chiếu lại từng phase với code. Những chỗ bản trước sai hoặc thiếu, đã sửa:

| # | Bản trước | Thực tế trong code | Phase |
|---|-----------|--------------------|-------|
| 1 | Chỉ thêm domain method để sửa điểm | Ba câu SQL lặng lẽ bỏ qua lần ghi thứ hai | 2 |
| 2 | Chạy lại bài ôn khi có version 2 | Bài ôn đã làm xong sẽ bị tạo lại và khóa bài | 2 |
| 3 | Chỉ nói trả điểm | Học viên không đọc được nhận xét giáo viên của bài thi; thi cuối khóa chờ chấm hiện trang lỗi và cho thi lại | 3 |
| 4 | Thiếu mã `TIMEOUT` của Speaking đầu vào; không phát hiện ghi âm im lặng | Có cả hai | 4 |
| 5 | Chỉ dựa vào cờ `partial` | `partial` quyết cả hoàn phí lẫn lượt 24 giờ; cần cột `refundable` riêng | 5 |
| 6 | Thêm `GRADING_ABANDONED` vào danh sách mã được trả lượt | Mã này do SQL đặt, thêm vào danh sách không có tác dụng | 6 |
| 7 | Thêm bảng ở Notification | Không cần | 7 |
| 8 | Không nói về đồng ý gửi ghi âm cho người chấm | Đồng ý hiện có chỉ nói gửi cho AI | 4, 5, 6 |
| 9 | Frontend chỉ liệt kê tên file, thiếu màn "đang chờ chấm" | Mỗi phase có mục Frontend | tất cả |

### Whole-Plan Consistency Sweep

Đã viết lại `plan.md` và cả 8 phase cùng một lượt, đối chiếu với bản thiết kế: không còn mâu thuẫn đã biết.

## Kiểm chứng chung

```powershell
mvn -q -pl services/<name>-service -am test
mvn -q -pl services/<name>-service -am -Dtest=ArchitectureTest -Dsurefire.failIfNoSpecifiedTests=false test
mvn -q -pl shared/common-events test          # khi đụng common-events
mvn -q -pl infra/api-gateway test             # khi đụng config route
```

Frontend (`../frontend`): `npm run lint; npm run typecheck; npm run build`.
