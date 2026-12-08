---
title: "Mock exam: thi thử mô phỏng thi thật 4 kỹ năng, bỏ QUIZ"
status: in-progress
priority: P1
created: 2026-12-07
branch: feat/mock-exam (backend và frontend)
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
| Chấm Writing, Speaking | **AI chấm khi nộp** (kể cả tự nộp khi hết giờ), ra band từng kỹ năng và band tổng. Sau kết quả, học viên có thể **nhờ examiner chấm Writing hoặc Speaking** riêng. Điểm examiner thay điểm AI và tính lại band tổng; essay và Speaking của MOCK không ghi mastery. |
| Phí và giới hạn | Free 1 lượt/24h, **12 điểm trước lúc bắt đầu** (cấu hình được); tự nộp và chấm không thu thêm. Premium 3 lượt/24h, miễn điểm. Partial do lỗi chấm được hoàn phí/trả lượt. Giới hạn thi thử riêng với essay/Speaking. |
| Phí examiner | Theo luồng examiner hiện có: **chỉ Premium, 1 credit mỗi essay đủ điều kiện, 1 credit cho cả Speaking**; Writing đủ hai task dùng 2 credit. Không có phí point cho Free. Tính lúc nhờ, không tính lúc bắt đầu thi. Credit hoàn theo luật hủy/quá hạn của human review. |
| Điều kiện nhờ examiner | AI đã chấm bài thực tế; essay tối thiểu 50 từ (cấu hình được), Speaking có bản ghi; trong 7 ngày sau nộp. Không tính vào giới hạn lượt thi 24h. |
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
| 5 | [Chấm Writing + Speaking bằng AI, band tổng](./phase-05-writing-speaking-ai-grading.md) | In progress (AI và examiner đã có; đang sửa/kiểm chứng đồng thời và hoàn credit) | 3 | backend (assessment, learning, access) |
| 6 | [Màn thi thử Writing + Speaking và kết quả](./phase-06-frontend-writing-speaking.md) | In progress (đã triển khai; còn kiểm chứng và kiểm tay) | 4, 5 | frontend |
| 7 | [Tài liệu và kiểm chứng](./phase-07-docs-and-verification.md) | In progress | 1–6 | backend + frontend |

Mốc dùng được: sau phase 4 học viên thi thử được L+R có giờ và có band hai kỹ năng; sau phase 6 là đủ 4 kỹ năng.

## Trường hợp ngoại lệ

Xem [exception-cases.md](./exception-cases.md): phí và quyền, giờ và tự nộp, Listening, Speaking, chấm, đề và tài khoản. Mỗi
phase phải có test cho các dòng được gán cho phase đó.

## Phụ thuộc và migration

- Thực hiện trên `feat/mock-exam` của cả hai repo. Kiểm tra số migration trống lúc tích hợp; không sửa migration đã áp dụng.
- Content V170 bỏ QUIZ; V171 thêm 5 đề demo `MOCK-01`–`MOCK-05`, đề thứ năm Premium. Câu hỏi clone từ thư viện luyện đề, dùng chung passage/audio/chart; đây không phải năm bộ đề mới độc lập.
- Assessment và Learning đã có luồng AI riêng cho MOCK. Thứ tự deploy và bằng chứng kiểm thử ở [reports/verification.md](./reports/verification.md).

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
| Phí examiner hiện hành | Dùng credit Premium của luồng examiner hiện có; Free không có giá point. Thay đề xuất thu point Free lúc lập kế hoạch. |
| Đồng hồ | Mỗi kỹ năng một cửa sổ thời gian; hạn = lúc cửa sổ mở + thời gian của phần đầu kỹ năng. Cửa sổ kế tiếp mở đúng lúc cửa sổ trước kết thúc (học viên nộp sớm hoặc hết giờ), nên mọi hạn suy ra từ mốc giờ đã lưu, không thêm cột. Học viên bỏ dở thì job nền khóa lần lượt từng kỹ năng, nộp lượt ở hạn cuối và chấm phần đã làm. |
| Bắt đầu lượt | Chỉ qua đường nội bộ `POST /internal/assessments/mock-attempts` (Learning gọi sau khi trừ điểm); đường công khai từ chối MOCK để không lách phí. |

## Còn phải kiểm chứng (2026-12-08)

- Examiner Writing/Speaking đã dùng source `MOCK`, ghi version kết quả mới và tính lại overall, không gửi mastery. Chưa đóng kiểm chứng tài chính: đang sửa race giữa request và hoàn credit bị gián đoạn.
- Giao diện Writing, Speaking, report, examiner và lịch sử band đã có. Còn kiểm tay audio thật, micro, mất mạng, hết giờ và toàn bộ luồng với AI thật.
- Micro hiện được kiểm tra trong màn Speaking; preflight micro/audio trước khi trừ phí chưa được xác nhận triển khai. Chi tiết ở phase 6 và báo cáo kiểm chứng.
## Rủi ro chính

- Tự nộp bằng server là việc mới: hiện hết hạn do client gọi và nộp muộn bị chuyển `EXPIRED` mất điểm.
- Speaking trong một lượt có giờ: thu âm lên kho, chấm bất đồng bộ, kết quả đến sau; cần chờ và polling như đề đầu vào.
- Mỗi câu hỏi chỉ dùng cho một package đã publish, nên mỗi đề mock cần bộ câu hỏi `EXAM` riêng, chi phí soạn đề cao.
