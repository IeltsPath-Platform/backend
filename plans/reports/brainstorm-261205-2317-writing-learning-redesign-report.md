# Đổi cách học Writing: báo cáo brainstorm

- Ngày: 2026-12-05, cập nhật 2026-12-06
- Trạng thái: **đã chốt toàn bộ, chưa triển khai** — sẵn sàng lên plan
- Phạm vi: learning-service, content-service, assessment-service (giám khảo), frontend, nội dung các khoá

## 1. Vấn đề

1. **Mastery Writing đo sai thứ.** Khoá Foundation, 5.0, 6.0, 7.0, 8.0 dạy Writing chỉ bằng trắc nghiệm/điền từ (bài học và practice). Câu hỏi là *về* cách viết ("Overview nên nêu gì?"), người học không viết. Trắc nghiệm vẫn ghi mastery → điểm Writing "thành thạo" mà chưa từng viết.
2. **Một việc (viết và được chấm) có 3 đường, 3 luật đếm mastery:**

| Đường | Luật hiện tại | Chỗ trong code |
|---|---|---|
| Essay trong bài học, AI | Mỗi bài cho đến khi block đạt lần đầu; sau đó thôi | `SubmitLessonEssayUseCase.finish` (L215-246) |
| Essay trong bộ practice, AI | Không ghi lúc chấm; ghi lúc nộp cả bộ, chỉ lần nộp bộ đầu (`counted`) | `SubmitPracticeAttemptUseCase` (L204, L253-281) |
| Giám khảo (bài học + practice) | Mỗi review ghi `HUMAN_REVIEW`, **không chặn gì** | `ApplyHumanReviewResultUseCase.apply` (L207-226) |

   Lỗ hổng: bài sửa sau khi block đã đạt, hoặc bài trong lượt làm lại bộ, gửi giám khảo vẫn cộng mastery; mỗi lần gửi lại cộng thêm.

3. **Writing 6.0 (khoá 5.5 cũ, đổi tên ở V103) đang chặn bằng essay trả phí mà không ai nói ra.** Practice W1–W5 là essay (V63); cổng `PRACTICE_REQUIRED` đòi practice bài trước đạt → người không Premium phải trả điểm chấm essay mới mở bài sau.

Reading/Listening **không** có vấn đề 1: câu hỏi là đọc/nghe thật rồi trả lời (đúng dạng đề IELTS), nên trắc nghiệm ghi mastery là đúng → giữ nguyên.

## 2. Quyết định đã chốt

| Chủ đề | Quyết định |
|---|---|
| Chặng (topic) Writing | Chia theo **kiến thức / dạng bài**, không theo chủ đề. Chủ đề (giáo dục, môi trường…) xoay vòng trong từng đề |
| Cấu trúc chặng | Các bài "viên gạch" (học → trắc nghiệm → viết ngắn) → bài cuối **"Viết cả bài"** → kiểm tra chặng |
| Practice ở bài Writing | **Bỏ.** Phần viết trong bài học là phần luyện. Luyện thêm: kho Viết tự do (không tính mastery) |
| Trắc nghiệm Writing | Chỉ để **qua bài** và **tạo ôn tập**. **Không ghi mastery** |
| Viết ngắn | Dùng **luồng essay bài học hiện tại**: chọn AI hoặc giám khảo chấm, hạn mức ngày như cũ, có sửa bài. Mọi lần chấm 3 điểm, kể cả sửa bài (Premium miễn phí) — bỏ "sửa miễn phí" ngày 2026-12-07; bài không tính mastery có cảnh báo trước khi nộp |
| Viết cả bài | Như essay hiện tại: mỗi lần chấm (kể cả sửa) 3 điểm |
| Chương trình | **Chỉ IELTS Academic** |
| Cổng qua bài | Trắc nghiệm **đạt** + bài viết **đã nộp và được chấm** (hoặc đã gửi giám khảo). Không bắt buộc đạt |
| Cổng qua chặng | ~~Bài kiểm tra chặng phải đạt band~~ → **giữ như Reading/Listening** (lần thi đầu hoàn thành chặng bất kể điểm, ≥ 70% là đạt) — đổi ở red-team plan 2026-12-06 |
| Mastery Writing | Chỉ từ bài viết. **Mỗi đề chỉ lần chấm đầu**. Giám khảo **thay** AI của chính bài đó |
| Reading / Listening / Speaking | Không đổi |

## 3. Trải nghiệm người học

### 3.1 Khung chặng theo cấp độ

| Khoá | Chặng Writing |
|---|---|
| Foundation | Câu đúng ngữ pháp → câu ghép, câu phức → đoạn ngắn (tin nhắn) |
| 5.0 | Đoạn văn: câu chủ đề, ý hỗ trợ + ví dụ, đoạn nêu ý kiến · làm quen Task 1 |
| 6.0 | Task 1 hoàn chỉnh (biểu đồ, xu hướng, đặc điểm chính) · Task 2 hoàn chỉnh (mở bài, lập luận, mạch lạc, opinion, discussion) |
| 7.0 | Theo tiêu chí: CC (liên kết, chia đoạn), LR (paraphrase, collocation), GRA (câu phức chính xác), TR (phát triển ý) |
| 8.0 | Văn phong học thuật, lập luận cân bằng / nhượng bộ, độ chính xác cao |

Thang khoá theo V103: Foundation 4.0 → 5.0 → 6.0 → 7.0 → 8.0 (không còn 5.5, 6.5).

### 3.2 Cấu trúc một chặng

```
Chặng "Task 1 – biểu đồ"
├─ Bài 1 Mở bài      : Học → Trắc nghiệm → Viết ngắn
├─ Bài 2 Overview    : Học → Trắc nghiệm → Viết ngắn
├─ Bài 3 Thân bài    : Học → Trắc nghiệm → Viết ngắn
├─ Bài 4 Viết cả bài : Học (cách ghép) → Viết cả bài Task 1 (AI chấm band)
└─ Kiểm tra chặng    : 1 bài Task 1 mới, phải đạt band
```

Chủ đề của đề đổi ở mỗi bài (vd. Task 2 Opinion: thesis – Giáo dục, câu chủ đề – Công nghệ, thân bài – Sức khoẻ, kết luận – Đô thị, viết cả bài – Môi trường, kiểm tra – chủ đề chưa gặp).

### 3.3 Một bài học (10–15 phút)

| Bước | Nội dung | Cổng qua bài | Ghi mastery |
|---|---|---|---|
| ① Học | Lý thuyết ngắn + ví dụ đúng/sai | — | — |
| ② Nhận diện | 2–3 câu trắc nghiệm, chấm ngay, miễn phí | Phải đạt | **Không** |
| ③ Viết ngắn | Bài viết nhỏ đúng trọng tâm bài; chọn AI hoặc giám khảo | Phải nộp và được chấm (gửi giám khảo = đã nộp) | **Có**, lần chấm đầu |
| ④ Nhận xét & sửa | Checklist + gợi ý viết lại; sửa, xem so sánh bản trước | — | Không |

Viết chưa đạt không chặn bài sau, nhưng tạo **ôn tập tuỳ chọn** cho điểm yếu; yếu lại ở bài khác → ôn tập thành **bắt buộc** (cơ chế có sẵn).

### 3.4 Các dạng viết ngắn

| Dạng | Ví dụ | Hợp với |
|---|---|---|
| Viết lại câu | Nối 2 câu bằng *although*; paraphrase đề | Ngữ pháp, paraphrase |
| Sửa lỗi | Đoạn có 4 lỗi → viết lại bản đúng | GRA, bẫy lỗi |
| Hoàn thành đoạn | Có câu chủ đề → viết 2 câu giải thích + ví dụ | Phát triển ý |
| Lập dàn ý | Điền quan điểm, lý do 1, lý do 2, ví dụ | Lập luận Task 2 |
| Viết đoạn theo yêu cầu | Overview, thesis, mở bài, kết luận | Task 1, Task 2 |

### 3.5 Cách chấm

- **Viết ngắn:** không band. AI trả checklist: mỗi điểm kiến thức của đề → đạt / chưa đạt + trích câu + lý do + gợi ý. Đạt = mọi điểm trong checklist đạt.
- **Viết cả bài** (bài 4) và **kiểm tra chặng:** giữ như hiện nay — band 4 tiêu chí, lỗi cụ thể, ưu tiên sửa; bài 4 có khung Mở bài / Overview / Thân 1 / Thân 2 (frontend đã có) và bước lập dàn ý tuỳ chọn.

### 3.6 Ôn tập

> Cập nhật 2026-12-07: bước nhắc lại trước khi viết kèm câu sai của chính người học; đóng khi lần viết đầu trên đề ôn đạt; trượt 2 đề hoặc hết đề → tuỳ chọn; ôn tập Writing chỉ sinh từ bài viết (trắc nghiệm Writing sai không sinh ôn tập, trừ ôn bẫy lỗi). Dạng "sửa lỗi" từ câu sai đã cắt khỏi vòng này.

- Tiêu chí / điểm yếu → **một bài viết ngắn mới** cùng điểm kiến thức (đề khác), thay bộ trắc nghiệm.
- Lỗi lặp lại → dạng **sửa lỗi**.

## 4. Luật mastery Writing

1. Điểm kiến thức skill = WRITING chỉ nhận evidence từ **bài viết**: viết ngắn, viết cả bài, viết trong bài kiểm tra, giám khảo, và lỗi ngữ pháp do chấm bài viết đánh dấu (`error_trap` từ essay).
2. Trắc nghiệm/điền từ trên điểm WRITING (bài học, ôn tập, câu dò chẩn đoán, luyện tự do, bẫy lỗi từ đáp án nhiễu) → **không ghi evidence**. Vẫn log `QuestionAttemptEvent` và vẫn tạo ôn tập khi sai.
3. **Mỗi đề chỉ tính lần chấm thành công đầu tiên** của người học (theo câu hỏi, không theo version — rủi ro 8.4).
4. Bài sau trên cùng đề (sửa bài, viết lại) → chấm và nhận xét bình thường, **không ghi mastery**. Lý do: AI đã đưa câu viết lại mẫu, bài sửa đo khả năng làm theo gợi ý, không phải tự viết.
5. Gỡ mastery sau lần đầu dở bằng **đề mới** (ôn tập, bài sau có cùng điểm, bài viết cả bài). MP-1 lấy 8 dòng mới nhất và giảm trọng số theo tuổi (nửa đời 30 ngày), nên các lần đạt sau kéo điểm lên (chi tiết mục 4.1).
6. Giám khảo:

| Trường hợp | Mastery |
|---|---|
| Chấm chính bài đầu tiên (đã có AI chấm) | Thay kết quả AI của bài đó |
| Bài đầu tiên gửi thẳng giám khảo | Kết quả giám khảo là lần đầu |
| Chấm bài sửa / bài sau | Chỉ nhận xét, không ghi |

7. Lần chấm lỗi (`FAILED`) không tính là lần đầu.
8. Ghi evidence **lúc bài chấm xong**.
9. Áp cho mọi điểm skill WRITING, kể cả điểm ngữ pháp trong track Writing (vd. "Quá khứ đơn" ở Foundation) — chúng lấy mastery qua viết lại câu / sửa lỗi.

Ví dụ:

```
Bài 1: lần đầu chưa đạt "Paraphrase"          → ✘
       sửa 2 lần, đạt                          → không đổi
Ôn tập "Paraphrase" (đề mới), đạt              → ✘ ✔
Bài 3: đề có checklist Paraphrase, đạt         → ✘ ✔ ✔
Bài 4: tiêu chí LR đạt                         → ✘ ✔ ✔ ✔ → thành thạo
```

### 4.1 Cơ chế tính mastery cho một bài viết ngắn

Công thức đang chạy: **MP-1** (`learning.mastery.policy: MP1`, config-repo `learning-service.yaml`).

Từ bài viết ra evidence:

1. Đề có checklist; mỗi mục gắn một KP (nhiều mục có thể cùng một KP).
2. AI / giám khảo chấm từng mục: đạt / chưa đạt / không đánh giá được.
3. Gộp theo KP: đạt khi mọi mục của KP đạt; một mục chưa đạt → KP chưa đạt; mục không đánh giá được bị bỏ; KP không còn mục nào → không ghi.
4. Chỉ ghi nếu là lần chấm thành công đầu tiên của người học trên đề (luật 3–7 ở trên).
5. Mỗi KP một dòng `kp_evidence` (đúng/sai, nguồn, thời điểm, **id đề** — hiện essay bài học chưa gắn id đề, phải thêm).

| Ai chấm | Nguồn | Trọng số |
|---|---|---|
| AI | `lesson_writing` | 0.5 |
| Giám khảo | `human_review` | 0.75 (thay dòng AI của chính bài) |
| Essay trong bài kiểm tra | `assessment` | 1.0 |

MP-1 với một KP:

| Quy tắc | Giá trị |
|---|---|
| Xét 8 dòng mới nhất | `window: 8` |
| Trọng số = nguồn × 0.5^(tuổi ngày / 30) | `half-life-days: 30` |
| Cùng đề trong 7 ngày tính một lần | `same-item-days: 7` |
| Điểm = Σ trọng số dòng đúng ÷ Σ trọng số | |
| Đủ dữ liệu: ≥ 3 dòng, ≥ 2 ngày, Σ trọng số ≥ 1.0 | `min-evidence`, `min-distinct-days`, `min-confidence` |
| Mức: < 0.6 ưu tiên · 0.6–0.8 củng cố · ≥ 0.8 duy trì | `priority-below`, `maintain-from` |
| Đổi mức phải vượt ngưỡng thêm 0.03 | `hysteresis: 0.03` |

Ví dụ KP "Overview":

| Ngày | Việc | Ghi | Điểm | Mức |
|---|---|---|---|---|
| 1 | Viết ngắn (AI), có số liệu chi tiết | ✘ 0.5 | — | Chưa đủ dữ liệu |
| 1 | Sửa 2 lần, đạt | không ghi | — | Chưa đủ |
| 3 | Ôn tập, đề mới (AI), đạt | ✔ 0.5 | — | Chưa đủ (Σ 0.98 < 1.0) |
| 5 | Viết cả bài (AI), overview đạt | ✔ 0.5 | 0.98 / 1.43 = 0.68 | Củng cố |
| 7 | Kiểm tra chặng, đạt | ✔ 1.0 | 1.93 / 2.37 = 0.82 | Củng cố (cần ≥ 0.83 để lên) |
| 9+ | Thêm một bài đạt | ✔ | > 0.83 | Duy trì |

Hệ quả:

- KP Writing cần ≥ 3 bài viết trải ≥ 2 ngày mới có mức → **quy tắc nội dung: mỗi KP xuất hiện trong ≥ 3 đề viết mỗi chặng** (bài của nó, Viết cả bài, kiểm tra chặng).
- Không viết thêm → tụt về "chưa đủ dữ liệu" (3 bài AI sau 30 ngày: Σ 0.75 < 1.0). Dashboard hiện "cần viết lại", không hiện như mất điểm.
- Chưa kiểm tra: mức "ưu tiên" có tự tạo ôn tập bắt buộc không — xem khi lên plan.

## 5. Thay đổi kỹ thuật

### 5.1 learning-service

| # | Thay đổi | Chỗ chính |
|---|---|---|
| L1 | Policy chung "bài này có được tính không": đã có bài chấm thành công trước trên cùng câu hỏi → không tính | mới: `WritingCountPolicy` (domain/writing); repo: bài được tính đầu tiên theo user + câu hỏi |
| L2 | Essay bài học: thay `firstAttempt = !blockPassed` bằng L1 | `SubmitLessonEssayUseCase.finish`, `seeded` |
| L3 | Giám khảo: chỉ ghi mastery khi bài được tính theo L1 | `ApplyHumanReviewResultUseCase.apply` |
| L4 | Hoàn thành bài học: block viết phải **đã nộp và được chấm** (hoặc đã gửi giám khảo) — hiện essay block không tính | logic hoàn thành bài (`LessonProgress`, `GetLessonUseCase`, `SubmitLessonEssayUseCase`, `HumanReviewUseCase.request`) |
| L5 | Lọc evidence trắc nghiệm cho điểm skill WRITING ở mọi nguồn objective | điểm chặn chung trước `evidence.append` / `MasteryProfileUpdater.recordEvidence` (dựa `knowledge_point_catalog.skill`); assessment: chỉ item essay |
| L6 | Số từ tối thiểu/tối đa **theo đề** thay vì toàn cục 50 | `EssaySubmissionFlow.validate`, `EssayPrompts`, `WritingSettings.minWords` |
| L7 | Grader chế độ **checklist** cho viết ngắn: chỉ phán đạt/chưa đạt từng điểm, không band; `passed` = mọi điểm đạt | `EssayGrader`, `EssayKnowledgeJudge`, `WritingGrade`, `WritingEvidenceRule` |
| L8 | Ôn tập Writing: tạo bài viết ngắn thay bộ trắc nghiệm | `WritingCriterionReviews`, `CriterionReviewCompletion`, `ErrorTrapReviews` |
| L9 | Dọn dữ liệu: xoá evidence trắc nghiệm của điểm WRITING, tính lại profile | migration learning-service (chưa deploy → chủ yếu dữ liệu demo) |
| L10 | Practice essay (`SubmitPracticeEssayUseCase`, phần essay trong `SubmitPracticeAttemptUseCase`): không còn dùng cho Writing trong khoá. Giữ code cho đề cũ hoặc gỡ sau khi chuyển nội dung | quyết khi lên plan |

### 5.2 content-service

- Dạng đề viết ngắn: `ESSAY` với `answer_spec` mới, vd. `{"type":"ESSAY","task":"SHORT","format":"PARAGRAPH|REWRITE|CORRECT|OUTLINE","minWords":20,"maxWords":80,"checklist":["<kp code>", …]}`.
- Bài học Writing: block trắc nghiệm 2–3 câu + block viết (EXERCISE chứa 1 câu ESSAY → `blockKind = ESSAY`, đã có).
- Bài cuối mỗi chặng "Viết cả bài": block viết với đề Task 1/Task 2 đầy đủ.
- Gỡ bộ practice khỏi bài Writing (giữ câu trắc nghiệm trong kho ôn tập/dò như V63 đã làm). 10 đề essay W1–W5 (V63) → chuyển thành bài "Viết cả bài" hoặc vào kho Viết tự do.
- Gắn nhãn chủ đề cho đề (tuỳ chọn, để lọc ở Viết tự do).
- Sắp lại chặng Writing theo khung 3.1. Tách "Mô tả số liệu và viết thư" nếu chỉ làm Academic.

### 5.3 assessment-service + giám khảo

- Form chấm **checklist** cho bài viết ngắn (đạt/chưa đạt từng điểm + ghi chú), bên cạnh form band hiện tại.
- Sự kiện hoàn tất review mang thêm judgments theo điểm → `human-review-completed` v2; `HumanReviewEvidenceRule` đọc judgments.

### 5.4 frontend

- Bài học: block viết ngắn (editor nhỏ, đếm từ theo đề), màn hình checklist, sửa bài + so sánh bản trước (luồng revision đã có), chọn AI / giám khảo.
- Trạng thái bài học: "đã viết" là một điều kiện hoàn thành.
- Bỏ tab Practice ở bài Writing.
- Dashboard / mastery: điểm Writing chưa có bài viết → **"chưa có dữ liệu"**, không hiện 0%.
- Màn hình giám khảo: form checklist.

### 5.5 Seed đủ khoá 6.0 (yêu cầu bắt buộc)

Hiện trạng Writing 6.0: 3 chặng, 10 bài.

| Chặng hiện tại | Bài | Hiện có |
|---|---|---|
| Cây cối: Writing (`TREES_WRITING`, 601) | T1_W cây trong thành phố (Task 2 opinion), T2_W rừng (Task 2 discussion) | Lý thuyết, essay block |
| `DEMO_WRITING` (604) | W1 biểu đồ, W2 Task 2 opinion, W3 mở bài & câu chủ đề, W4 từ nối & mạch lạc, W5 xu hướng | Lý thuyết, trắc nghiệm, 11 đề essay practice (V63, V67), kiểm tra chặng 10 câu trắc nghiệm (V61) |
| Task 1 đặc điểm chính và liên kết đoạn (`IELTS_6_0_WRITING`, 611) | W60-1 thì hoàn thành & từ xu hướng, W60-2 đặc điểm chính, W60-3 liên kết trong đoạn | Lý thuyết, chỉ trắc nghiệm (V106) |

**Đã chốt (2026-12-06): sắp lại chặng** theo dạng bài (dùng lại 10 bài):

| Chặng mới | Bài | Bài cuối "Viết cả bài" | Kiểm tra chặng |
|---|---|---|---|
| Task 1: mô tả số liệu | W1 · W60-2 · W5 · W60-1 | Task 1 đầy đủ (đề V63/V67) | 1 essay Task 1 |
| Task 2: mở bài & lập luận | W3 · W2 · T1_W | Task 2 opinion | 1 essay Task 2 |
| Task 2: mạch lạc & hai quan điểm | W4 · W60-3 · T2_W | Task 2 discussion | 1 essay Task 2 |

Khối lượng seed:

| Loại | Số lượng | Nguồn |
|---|---|---|
| Đề viết ngắn trong bài (có checklist, số từ, đáp án mẫu) | 10 | Mới |
| Đề viết ngắn cho ôn tập (đề khác, cùng KP) | ~20 (2 / KP) | Mới |
| Đề "Viết cả bài" | 3–6 | Dùng lại 11 đề V63/V67 |
| Essay kiểm tra chặng | 3 | 1 dùng lại, 2 mới |
| Trắc nghiệm nhận diện | 2–3 / bài; bổ sung cho T1_W, T2_W | Phần lớn có sẵn |
| Biểu đồ Task 1 | Cho đề Task 1 mới | 5 ảnh có sẵn; đề mới dùng bảng số liệu dạng chữ |

Ràng buộc: mỗi KP Writing ≥ 3 đề viết trong chặng (bài của nó, Viết cả bài, kiểm tra) để MP-1 đủ dữ liệu. Chủ đề xoay vòng giữa các đề. Gỡ bộ practice khỏi các bài Writing 6.0. Nội dung AI soạn cần người có chuyên môn IELTS duyệt (như ghi chú V156). Chặng sắp lại làm thay đổi tiến độ người học hiện có → chưa deploy nên chỉ ảnh hưởng dữ liệu demo.

### 5.6 Docs / contracts cần sửa

`lesson-writing-v1.md` (viết ngắn, cổng hoàn thành bài, luật đếm), `human-review-completed-v1.md` → v2, `ai-result-report-v1.md`, tài liệu mastery (điểm WRITING chỉ nhận evidence bài viết), `learning-content-internal-v1.md` (answer_spec viết ngắn).

## 6. Lộ trình

| Giai đoạn | Nội dung | Phụ thuộc |
|---|---|---|
| P0 | Luật đếm "lần đầu mỗi đề" + sửa lỗ hổng giám khảo (L1–L3), test | — |
| P1 | Trắc nghiệm Writing không ghi mastery (L5, L9) + empty state dashboard | P0 |
| P2 | Viết ngắn: answer_spec, số từ theo đề, grader checklist, cổng hoàn thành bài (L4, L6, L7), UI bài học; **seed đủ khoá 6.0** (mục 5.5) | P1 |
| P3 | Form checklist cho giám khảo (5.3) | P2 |
| P4 | Ôn tập bằng bài viết (L8); nhân nội dung ra Foundation, 5.0, 6.0, 7.0, 8.0; sắp lại chặng; gỡ practice Writing (L10) | P2 |

P0–P1 nhỏ. P2 trở đi cần nội dung; phần nặng nhất là viết đề + checklist cho mọi bài Writing.

## 7. Tiêu chí nghiệm thu

- Sửa / viết lại / gửi giám khảo bài sửa trên đề đã tính → mastery không đổi.
- Lần chấm thành công đầu tiên của một đề → ghi mastery đúng một lần; lần `FAILED` trước đó không tính.
- Giám khảo chấm chính bài đầu tiên → evidence AI bị thay, không cộng đôi.
- Trắc nghiệm trên điểm WRITING (bài học, ôn tập, dò) → không có dòng `kp_evidence`; vẫn có event và ôn tập khi sai.
- Bài học Writing chưa nộp bài viết → bài sau `LESSON_LOCKED`; đã nộp (kể cả chưa đạt, hoặc đang chờ giám khảo) → mở.
- Reading/Listening/Speaking: mastery và cổng không đổi (test hồi quy).
- Viết ngắn 30 từ hợp lệ khi đề cho `minWords` 20; chấm trả checklist, không band.
- Người học chưa viết bài nào → dashboard Writing hiện "chưa có dữ liệu".

## 8. Rủi ro

1. **Chi phí người học:** viết ngắn tính điểm như essay (3 điểm/lần, Premium miễn phí), mỗi lần sửa cũng tính. Viết là điều kiện qua bài → người không Premium cần điểm để học tiếp (Writing 5.5 hiện đã như vậy qua practice).
2. **Chờ giám khảo:** gửi giám khảo được tính là đã nộp để không kẹt; nhưng mastery của bài đó chỉ có khi giám khảo chấm xong.
3. **Giám khảo cho bài ngắn:** tốn credit cho vài câu; cần form mới.
4. **Định danh "đề":** tính theo câu hỏi, không theo version — đăng lại version mới không được thành "đề mới". Cần lưu question id vào snapshot bài nộp nếu chưa có.
5. **Nội dung:** khối lượng lớn (mọi bài Writing 6 khoá); chất lượng checklist quyết định chất lượng chấm.
6. **Chấm checklist bằng LLM** cho câu rất ngắn có thể dao động; cần bộ chấm thử như đã làm với essay.

## 9. Quyết định cuối (2026-12-06) — không còn câu hỏi mở

- **Phí sửa bài (đổi 2026-12-07):** giữ như hiện nay — mọi lần chấm 3 điểm, kể cả sửa bài và nộp bài mới (Premium miễn phí). Vẫn cho nộp bài mới trên cùng đề, nhưng **cảnh báo trước khi nộp**: "Bài này mất 3 điểm và không tính vào mastery".
- **Mastery:** chỉ lần chấm đầu mỗi đề (nhất quán với R/L và MP-1 `same-item-days`).
- **Sắp lại chặng 6.0:** có (mục 5.5).
- **Chỉ Academic** (Task 1 = biểu đồ/bảng/quy trình/bản đồ; bộ chấm hiện chỉ hỗ trợ Task 1 Academic). Bài email / tin nhắn ở Foundation, 5.0 giữ làm bài luyện viết cơ bản, không gọi là Task 1. General Training để sau.
