---
title: "Mock exam: thi thử mô phỏng thi thật 4 kỹ năng, bỏ QUIZ"
status: in-progress
priority: P1
created: 2026-12-07
branch: tách từng phase khỏi `dev` (sau khi nhánh Writing đã vào dev)
---

# Mock exam simulation

Học viên làm một đề thi thử đủ Listening → Reading → Writing → Speaking theo cách IDP thi trên máy: mỗi phần có hạn riêng do
server giữ, hết giờ tự nộp phần đó, không quay lại phần trước. AI chấm Writing và Speaking, ra band từng kỹ năng và band tổng.
Bỏ hẳn loại QUIZ.

## Quyết định đã chốt (2026-12-07)

| Chủ đề | Quyết định |
| --- | --- |
| Mô hình giờ | Từng phần theo thứ tự L (30') → R (60') → W (60') → S. Hạn từng phần do server tính, đồng hồ client chỉ hiển thị. Hết giờ tự nộp phần đó (server, không chờ client). Không quay lại phần đã khóa. Refresh không hồi giờ. |
| Listening | Nghe một lần, không có phút chép đáp án; rà lại sau mỗi phần và 2' kiểm tra cuối. |
| Speaking | Học viên tự thu âm 3 phần của đề (khoảng 11–14'), AI chấm. Là phần cuối. |
| Chấm Writing, Speaking | **AI chấm mọi bài ngay khi nộp** (kể cả bài tự nộp khi hết giờ), ra band từng kỹ năng và band tổng. Sau khi có kết quả, học viên có thể **nhờ examiner chấm Writing hoặc Speaking** (chọn riêng từng kỹ năng, trên trang kết quả). Examiner chấm xong thì thay điểm AI của kỹ năng đó và tính lại band tổng. Đổi quy tắc "essay bài kiểm tra do giám khảo chấm" cho MOCK (xem câu hỏi mở 1). |
| Phí và giới hạn | Lượt thi: Free 1 lượt/24h trừ điểm mỗi lượt, **trừ trước lúc bắt đầu** (tự nộp và chấm không bao giờ cần trừ thêm); Premium 3 lượt/24h, miễn điểm. Hoàn lượt (và điểm) nếu bài không có kết quả. Giới hạn riêng của thi thử, không dùng chung với essay hay Speaking. Mức điểm chốt ở phase 3. |
| Phí examiner | Tính **lúc học viên nhờ examiner** (không tính lúc bắt đầu thi): Free trừ **điểm** (mức chốt ở phase 3); Premium trừ vào **hạn mức credit gọi examiner chấm** như hiện nay (`human-grading consume/refund` của Access, hoàn khi examiner không nhận hoặc bài bị hủy). Dùng AI thì không tốn thêm. |
| Điều kiện nhờ examiner | Chỉ khi AI đã chấm xong kỹ năng đó; không nhờ được với phần trống hoặc quá ngắn (dùng lại kiểm tra độ dài của luồng nhờ Mentor) và phần Speaking chưa có bản ghi; chỉ trong 7 ngày sau khi thi (câu hỏi mở 6). Nhờ examiner không tính vào giới hạn lượt thi trong 24h. |
| Quyền | Đề mock gắn tag premium chỉ học viên Premium mới vào được; đề không gắn tag thì mọi học viên theo giới hạn trên. |
| QUIZ | Bỏ hẳn (Content, Assessment, Learning, frontend, tài liệu). |
| Cách giao | Từng bước: bỏ QUIZ → thi thử L+R → thêm W+S. |

## Phases

| Phase | Tên | Status | Phụ thuộc | Repo |
| --- | --- | --- | --- | --- |
| 1 | [Bỏ QUIZ](./phase-01-remove-quiz.md) | Completed | — | backend + frontend |
| 2 | [Soạn đề mock và quyền Premium (Content)](./phase-02-mock-authoring-and-access.md) | Completed | 1 | backend (content) + frontend admin |
| 3 | [Lượt thi có giờ, tự nộp, giới hạn và phí (Assessment)](./phase-03-timed-sectioned-attempt.md) | Completed | 1, 2 | backend (assessment) |
| 4 | [Màn thi thử Listening + Reading](./phase-04-frontend-mock-player-lr.md) | Completed (còn kiểm tay Listening với audio thật) | 3 | frontend |
| 5 | [Chấm Writing + Speaking bằng AI, band tổng](./phase-05-writing-speaking-ai-grading.md) | Completed (nhờ examiner hoãn) | 3 | backend (assessment, learning) |
| 6 | [Màn thi thử Writing + Speaking và kết quả](./phase-06-frontend-writing-speaking.md) | In progress | 4, 5 | frontend |
| 7 | [Tài liệu và kiểm chứng](./phase-07-docs-and-verification.md) | In progress | 1–6 | backend + frontend |

Mốc dùng được: sau phase 4 học viên thi thử được L+R có giờ và có band hai kỹ năng; sau phase 6 là đủ 4 kỹ năng.

## Trường hợp ngoại lệ

Xem [exception-cases.md](./exception-cases.md): phí và quyền, giờ và tự nộp, Listening, Speaking, chấm, đề và tài khoản. Mỗi
phase phải có test cho các dòng được gán cho phase đó.

## Phụ thuộc và số migration

- Nhánh Writing (`feat/writing-first-attempt-mastery`) đang dùng Assessment V39 và các số Content/Learning kế tiếp sau khi đổi số
  cho khỏi trùng `dev`. Merge nhánh đó vào `dev` trước, rồi mới đánh số migration của kế hoạch này (số kế tiếp trống lúc đó;
  lúc lập kế hoạch `dev` đang ở Content V163, Assessment V38, Learning V77).
- Phase 5 dùng lại khung chấm của đề đầu vào (`PlacementGradingService`). Tổng quát hóa hay nhân bản là việc của phase 5.

## Quyết định bổ sung đã chốt (2026-12-07)

| Chủ đề | Quyết định |
| --- | --- |
| Giờ giữa các phần | Liền mạch: phần trước khóa là đồng hồ phần sau chạy ngay, không có giờ nghỉ. |
| Bỏ ngang cả bài | Vẫn chấm phần đã làm, không hoàn phí. |
| AI chấm lỗi hết số lần thử | Hoàn phí và trả lượt 24h; kết quả hiện band các kỹ năng đã có. |
| Thời hạn nhờ examiner | 7 ngày sau khi thi. |
| Cảnh báo giờ | Ở 10' và 5' còn lại. |
| Mastery từ essay và Speaking của thi thử | Không ghi; thi thử chỉ để đo band. Thêm test cố định hành vi. |
| Package QUIZ có sẵn | Xóa các package QUIZ chưa có ai làm; nếu có lượt làm QUIZ thì migration dừng và báo rõ để xử lý tay, không siết ràng buộc mù. |
| Giao diện | Giống giao diện thi IELTS trên máy của IDP, dùng lại component của phòng luyện đề 4 kỹ năng (chi tiết ở phase 4 và 6). |

## Đã chốt thêm (2026-12-07, sau khảo sát code phase 3)

| Mục | Quyết định |
|---|---|
| Nơi đặt phí và chấm AI | **Learning điều phối**: trừ điểm, hoàn điểm (`RewardGrantService`), ý định `PENDING` và đối soát, chấm AI Writing/Speaking, nhận yêu cầu examiner. **Assessment** giữ lượt thi, đồng hồ từng kỹ năng, giới hạn 24h, chấm Listening/Reading. Lý do: điểm, hoàn điểm và chấm LLM/Azure đã nằm ở Learning; Assessment chưa có client trừ điểm. |
| Điểm lượt thi Free | **12 điểm** (cấu hình được), xấp xỉ chi phí chấm AI một đề (Writing 3 + 3, Speaking 5). |
| Điểm nhờ examiner (Free) | Dùng đúng giá của luồng nhờ examiner hiện có, không đặt giá mới. |
| Đồng hồ | Mỗi kỹ năng một cửa sổ thời gian; hạn = lúc cửa sổ mở + thời gian của phần đầu kỹ năng. Cửa sổ kế tiếp mở đúng lúc cửa sổ trước kết thúc (học viên nộp sớm hoặc hết giờ), nên mọi hạn suy ra từ mốc giờ đã lưu, không thêm cột. Học viên bỏ dở thì job nền khóa lần lượt từng kỹ năng, nộp lượt ở hạn cuối và chấm phần đã làm. |
| Bắt đầu lượt | Chỉ qua đường nội bộ `POST /internal/assessments/mock-attempts` (Learning gọi sau khi trừ điểm); đường công khai từ chối MOCK để không lách phí. |

## Còn mở

1. **Đường nhờ examiner cho bài thi thử** (phase 5): Assessment đã có hàng chờ chấm người (`InternalHumanReviewController`, Learning gọi qua `HumanReviewClient`); cần kiểm Speaking của thi thử đi được đường đó.
2. **Cập nhật band tổng sau khi examiner chấm** (phase 5): cập nhật thẳng điểm lưu trong DB (lịch sử band đọc từ đó); không gửi sự kiện vì thi thử không ghi mastery. Xác nhận lại khi làm.
## Rủi ro chính

- Tự nộp bằng server là việc mới: hiện hết hạn do client gọi và nộp muộn bị chuyển `EXPIRED` mất điểm.
- Speaking trong một lượt có giờ: thu âm lên kho, chấm bất đồng bộ, kết quả đến sau; cần chờ và polling như đề đầu vào.
- Mỗi câu hỏi chỉ dùng cho một package đã publish, nên mỗi đề mock cần bộ câu hỏi `EXAM` riêng, chi phí soạn đề cao.
