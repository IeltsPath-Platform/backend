# Đánh giá lại tính năng sinh câu hỏi bằng AI (Content Author)

- Ngày: 2026-12-11
- Trạng thái: thiết kế đã được chủ dự án duyệt, chưa sửa code
- Repo: `backend/` (content-service), `frontend/` (khu admin)
- Căn cứ: đọc code. Chưa chạy với LLM thật, chưa tái hiện lỗi bằng cách chạy ứng dụng.

## 1. Kết luận

Quy trình quanh AI (hàng chờ, hạn mức, duyệt, chống ghi đè) làm chắc, giữ nguyên. Cần sửa một lỗi chặn xuất bản đề và
nâng chất lượng câu hỏi: AI đang thiếu nguồn, người duyệt đang thiếu bằng chứng.

## 2. Hiện trạng

| Nơi dùng | Nguồn AI nhận | Kind |
| --- | --- | --- |
| Phần Reading/Listening của đề | Đoạn văn hoặc transcript của phần, câu đã có | `SECTION_QUESTIONS` |
| Block bài tập của bài học | Tên và mô tả một điểm kiến thức (KP), câu đã có của KP | `QUESTIONS` |
| Bộ luyện tập | Tên, mô tả KP, từ vựng | `PRACTICE_SET` (còn API, không màn hình nào gọi) |

## 3. Vấn đề

| # | Vấn đề | Bằng chứng |
| --- | --- | --- |
| 1 | Câu AI duyệt vào `TOPIC_TEST`, `COURSE_TEST` mang mục đích `EXAM`, còn xuất bản đề đòi `LEARNING`. Đề không xuất bản được; mục đích không đổi được sau khi tạo câu. | `SectionQuestionDraftReviewUseCase.purpose()`, `PublishContentPackageUseCase.validate()`, `Question.purpose` là `final`; `SectionQuestionsEditor.tsx` cũng đòi `LEARNING` |
| 2 | Sinh câu cho KP Reading/Listening không có bài đọc hay transcript. Vẫn cho chọn True/False/Not Given dù không có nguồn để đối chiếu. | `QuestionDraftPromptBuilder`, `LessonQuestionRequestModal.tsx` |
| 3 | Câu AI trong đề không gắn KP nên bài làm không cho biết học viên yếu phần nào. Câu trắc nghiệm cũng không có mã lỗi; câu TFNG thì server tự gắn. | `approve()` truyền `knowledgePoints = null`; `AddQuestionVersionUseCase.addTfngDistractorsIfAvailable` |
| 4 | AI không trả câu trích trong nguồn; người duyệt phải tự dò cả bài. | Prompt `SECTION-QUESTIONS-v1`, `DraftReview.tsx` |
| 5 | Prompt không nêu ngôn ngữ câu hỏi và giải thích, số phương án. Validator nhận 2 đến 6 phương án. | `SectionQuestionDraftGenerator`, `QuestionDraftValidator` |
| 6 | `same-answer-threshold` có trong cấu hình và contract nhưng code không dùng: hai câu cùng đáp án vẫn lọt. | `SectionQuestionChecks.similar()` |
| 7 | Sinh câu trong bài học chuyển author sang trang khác. Gặp `LESSON_DRAFT_OPEN` chỉ báo lỗi, không mở lại lượt đang dở. | `LessonQuestionRequestModal.tsx` |
| 8 | Author không thêm được bài đọc vào bài học (nút tạo block tài nguyên đã bị bỏ vì phải dán UUID). | `LessonEditorPanel.tsx`, dòng 204 |

## 4. Các hướng đã cân nhắc

| Hướng | Ưu | Nhược | Kết quả |
| --- | --- | --- | --- |
| A. Chỉ sửa lỗi 1 và 6 | Nhanh | Câu hỏi vẫn yếu | Không chọn |
| B. Sửa lỗi và nâng chất lượng | Đúng chỗ yếu, dùng lại phần đã có | Nhiều câu bị loại hơn | **Chọn** |
| C. B và dạng câu mới (nối tiêu đề, `PRACTICE_TEST`) | Gần đề thật hơn | Phải có màn hình soạn nhóm câu trước | Để sau |

Quyết định của chủ dự án (2026-12-11):

1. Làm hướng B.
2. Câu Reading/Listening trong bài học dựa vào bài đọc hoặc transcript có trong bài học.
3. AI gợi ý KP cho câu trong đề, author xác nhận hoặc để trống. Giữ quyết định ngày 25/11: KP không bắt buộc.
4. Thêm nút dán bài đọc vào bài học. Listening chỉ dùng audio đã có sẵn transcript.

## 5. Thiết kế

### 5.1 Sửa mục đích câu hỏi
- `PRACTICE_SET`, `TOPIC_TEST`, `COURSE_TEST` nhận `LEARNING`; `MOCK_TEST` nhận `EXAM`; `PLACEMENT_TEST` nhận `PLACEMENT`.
- Nên dùng chung một quy tắc loại đề → mục đích cho bước duyệt và bước xuất bản, để không lệch lại.
- Đếm câu có `import_ref` dạng `ai-%`, mục đích `EXAM`, đang nằm trong đề chủ đề hoặc đề cuối khóa. Có thì sửa bằng migration
  mới; không sửa migration cũ.

### 5.2 Nguồn cho bài học
- KP Reading/Listening: bắt buộc chọn một tài nguyên `PASSAGE` hoặc `AUDIO` có transcript thuộc bài học. Thiếu thì không cho gửi
  và không trừ lượt.
- Server tự đọc nguồn, chụp văn bản và SHA-256 vào yêu cầu như luồng của đề. Dùng lại `SectionQuestionChecks` và giới hạn độ dài
  nguồn tối đa 20.000 ký tự. Tối thiểu 40 từ, dưới 80 từ xin tối đa 3 câu (chốt khi rà kế hoạch; đề vẫn giữ 80 từ).
- Câu được đặt ngay dưới nguồn của nó, vì phần ôn tập lấy bài đọc gần nhất phía trên block bài tập.
- Nguồn đổi hoặc bị gỡ trước khi duyệt: cảnh báo và xử lý giống luồng của đề.
- KP ngữ pháp, từ vựng: sinh như hiện tại, bỏ lựa chọn True/False/Not Given ở cả giao diện và server.

### 5.3 Thêm bài đọc vào bài học
- Nút "Thêm bài đọc" mở ô dán văn bản, tạo tài nguyên `PASSAGE` rồi thêm block `ASSET`.
- Backend đã có `POST /api/content/assets` cho `CONTENT_AUTHOR`. Hai bước nên nằm trong một transaction ở server, tránh tài nguyên
  mồ côi khi bước hai lỗi.

### 5.4 Câu trích bằng chứng
- Thêm trường `evidence` vào mỗi câu trong bản nháp. Server chuẩn hóa văn bản rồi kiểm tra trích đoạn có trong nguồn; không có thì loại.
- Đáp án `NOT_GIVEN` không cần trích, chỉ cần giải thích nguồn thiếu thông tin gì.
- Chỉ lưu trong bản nháp, không đưa vào câu hỏi chính thức.
- Màn duyệt: chọn câu thì đoạn trích được tô sáng và cuộn tới trong khung nguồn.
- Bản nháp cũ không có `evidence` vẫn đọc và duyệt được.

### 5.5 Gợi ý điểm kiến thức
- Danh sách đưa cho AI: KP của topic, của course, hoặc của bài học gắn với đề. `MOCK_TEST`, `PLACEMENT_TEST` dùng KP theo kỹ năng.
- Chỉ lấy KP `ACTIVE`, loại KP bẫy lỗi vì `AddQuestionVersionUseCase` từ chối gán chúng.
- AI trả nhãn ngắn (K1, K2) như `PracticeSetDraftGenerator` đang làm. Nhãn lạ thì bỏ, không loại câu.
- Author sửa hoặc để trống lúc duyệt; duyệt thì KP được gắn vào phiên bản câu hỏi.

### 5.6 Quy tắc từng dạng câu

| Dạng | Quy tắc |
| --- | --- |
| Chung | Câu hỏi tiếng Anh, giải thích tiếng Việt |
| Trắc nghiệm | Reading đúng 4 phương án, Listening đúng 3, một đáp án đúng |
| Điền từ, trả lời ngắn | Tối đa 3 từ (`max-answer-words` từ 4 xuống 3), chép đúng từ trong nguồn |
| True/False/Not Given | Chỉ khi có bài đọc; đúng ba khóa `TRUE`, `FALSE`, `NOT_GIVEN` |
| Trùng | Cùng đáp án và độ giống câu hỏi đạt `same-answer-threshold` thì loại. Không áp cho TFNG vì ở đó đáp án trùng là bình thường; với trắc nghiệm so nội dung phương án đúng, không so chữ cái |

### 5.7 Duyệt trong bài học
- Dùng chung màn `DraftReview` trong modal, không chuyển trang.
- `LESSON_DRAFT_OPEN` thì mở lại đúng lượt đang dở. Trang "Duyệt câu hỏi AI" giữ nguyên.

## 6. Rủi ro

| Rủi ro | Xử lý |
| --- | --- |
| Kiểm tra chặt làm số câu dùng được giảm | Đo theo lý do loại rồi mới chỉnh ngưỡng |
| AI trích sai vài ký tự nên câu tốt bị loại | So sau khi chuẩn hóa khoảng trắng, dấu câu, chữ hoa |
| Frontend cũ gặp trường mới | Trường mới là tùy chọn; triển khai frontend trước |
| AI gợi ý sai KP | Author xác nhận, được để trống |
| Câu trích đúng nhưng đáp án vẫn sai | Người duyệt quyết định; máy không kiểm được nghĩa |

## 7. Nghiệm thu

- Đề chủ đề và đề cuối khóa có câu AI xuất bản được; có test cho cả năm loại đề.
- KP Reading/Listening không có nguồn thì không sinh được và không trừ lượt.
- Mọi câu có đáp án khác `NOT_GIVEN` đều có trích đoạn nằm trong nguồn.
- Chạy LLM thật trên 3 nguồn Reading và 3 nguồn Listening, trước và sau khi sửa. Ghi số câu yêu cầu, dùng được và lý do loại.
  Mục tiêu đề xuất: ít nhất 80% câu dùng được không cần sửa, không câu nào sai đáp án.
- Cập nhật `docs/contracts/ai-drafts-v1.md` và `docs/ai-policy.md`; tăng phiên bản prompt.

## 8. Ngoài phạm vi

- Nối tiêu đề, `PRACTICE_TEST`, soạn nhóm câu.
- Gọi AI lần hai để kiểm tra chéo, so trùng theo nghĩa.
- Tải audio vào bài học.
- Gỡ API bộ luyện tập đang không dùng.

## 9. Thứ tự đề xuất

1. Sửa mục đích câu hỏi (làm riêng được, nên lên trước).
2. Chạy LLM thật lấy số liệu trước khi đổi prompt.
3. Quy tắc dạng câu, trùng đáp án, câu trích bằng chứng.
4. Thêm bài đọc và nguồn cho bài học.
5. Gợi ý KP.
6. Duyệt trong bài học, tô sáng trích đoạn.
7. Đo lại, chỉnh ngưỡng, cập nhật tài liệu.

## 10. Câu hỏi đã giải quyết khi lập kế hoạch

Kế hoạch: [plan.md](../261211-1453-ai-question-quality/plan.md).

- Số câu AI sai mục đích trên production: không cần đếm trước. Migration dò theo bản nháp đã tạo ra câu, không có dòng nào cũng chạy được.
- Cấu hình LLM để đo: `CONTENT_LLM_*`, để trống thì lấy `LEARNING_LLM_*`. Tên mô hình được lưu trong từng bản nháp.
- Bài học đã xuất bản thêm bài đọc được: code chỉ khóa block bài tập.

Không còn câu hỏi mở.
