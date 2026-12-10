---
phase: 1
title: "Lọc trắc nghiệm Writing theo nguồn"
status: completed
priority: P2
dependencies: []
---

# Phase 1: Lọc trắc nghiệm Writing theo nguồn

## Overview

Hiện `WritingObjectiveFilter` (và hàm thuần `WritingObjectiveEvidence`) bỏ **mọi** câu trắc nghiệm của KP có kỹ năng `WRITING`
(trừ KP bẫy lỗi: có `parent_kp_id`) ở sáu chỗ, và cũng loại KP đó khỏi việc sinh bài ôn thường. Đổi thành: chỉ **bài tập trong
lesson** còn bị lọc bằng chứng; các nguồn khác ghi bằng chứng bình thường. Việc **không sinh bài ôn thường** từ trắc nghiệm
Writing giữ nguyên (xem "Mặc định").

Đường dẫn: `L/` = `services/learning-service/src/main/java/com/ieltspath/learning/`.

## Hiện trạng theo từng chỗ gọi (Codex đã có thể kiểm lại bằng grep `writingFilter`)

| Nguồn | File | Hiện nay | Sau thay đổi |
|---|---|---|---|
| Bài tập lesson | `L/application/curriculum/usecase/SubmitLessonExerciseUseCase.java` (~dòng 272, `writingFilter.keep(firstAnswers)`) | lọc | **giữ lọc** (Q3) |
| Luyện tự do theo KP | `L/application/practice/service/FreePracticeSubmission.java` (~152, `keep`) | lọc | **không lọc** |
| Practice (có cả luyện tự do mở qua practice attempt, bộ luyện) | `L/application/practice/usecase/SubmitPracticeAttemptUseCase.java` (~245 `scope`, ~253 `reviewable`, ~331 `keep`) | lọc bằng chứng và loại khỏi bài ôn | bằng chứng **không lọc**; `reviewable` **giữ** (xem Mặc định) |
| Bài ôn (mọi set, gồm giỏ ôn) | `L/application/review/usecase/SubmitReviewUseCase.java` (~224, `keep`) | lọc | **không lọc** |
| Probe chẩn đoán | `L/application/review/usecase/SubmitDiagnosticProbeUseCase.java` (~229, `keep`) | lọc | **không lọc** |
| Kết quả thi | `L/application/assessment/usecase/ApplyAssessmentResultUseCase.java` (~179 `scope`, ~188 và ~201 `dropsEvidenceOf`) | lọc câu không phải essay | **không lọc** bằng chứng |

Cách làm gợi ý (Codex chọn nếu có cách nhỏ hơn): thay `keep`/`scope.keep` ở các nguồn "không lọc" bằng việc không gọi bộ lọc, hoặc
thêm tham số nguồn (`LESSON_EXERCISE` hay không) vào `WritingObjectiveFilter` để **một nơi** quyết định. Hàm `reviewable`
(chặn việc sinh bài ôn thường) tách khỏi `keep` để hai việc không dính nhau.

## Mặc định đã được người dùng xác nhận (2026-12-10): mục 1 và 3 dưới đây là Q5 và Q6 của plan.md; mục 2 và 4 là việc Codex tự kiểm

1. **Sai trắc nghiệm KP Writing không sinh bài ôn thường.** Giữ `Scope.reviewable(...)`/`dropsEvidenceOf` ở `SubmitPracticeAttemptUseCase` (và
   bất kỳ chỗ nào khác sinh bài ôn từ câu sai) như hiện nay. Lý do: bài ôn của Writing là bài viết ngắn (Q1), nên không sinh bài
   ôn trắc nghiệm cho Writing. Bằng chứng ghi, bài ôn không sinh.
2. **Probe chẩn đoán tính bằng chứng** như các nguồn khác. Còn nghi vấn cũ: chẩn đoán có thể mở cho KP tiên quyết của KP Writing
   (`DiagnosticFlow.afterAnswer`); Codex đọc và **giữ nguyên hành vi mở chẩn đoán**, chỉ đổi phần ghi bằng chứng.
3. **Không backfill, không rebuild hàng loạt.** Bằng chứng cũ giữ nguyên; mastery đổi dần từ lúc triển khai. Cần dựng lại hồ sơ
   mastery chỉ khi code hiện có tự làm vậy khi ghi bằng chứng mới.
4. **XP mốc:** code hiện thêm KP Writing bị loại vào `itemKps` và bỏ khỏi `criterionOnly` ở `SubmitPracticeAttemptUseCase` (~266, ~343):
   Codex kiểm sau thay đổi KP Writing có bằng chứng thật thì XP mốc tính đúng một lần, không đếm đôi với bằng chứng tiêu chí
   của essay.

## Không đổi (viết test khẳng định)

- Bài viết (lesson, Practice, viết tự do không ghi mastery như cũ): bằng chứng, luật `writing_counted_prompts`, thay thế bằng
  chứng khi giáo viên chấm, báo cáo AI sai (`AiResultEvidenceDrop`).
- Bài ôn tiêu chí Writing: vẫn bộ `PRACTICE_SET` một câu `ESSAY` `task: SHORT`, chỉ AI chấm (`REVIEW_ESSAY_AI_ONLY`).
- Ôn bẫy lỗi `ERROR_PATTERN` và KP bẫy (có `parent_kp_id`): vẫn tính như cũ (trọng số 0,3, không đổi).
- Bài tập lesson với KP Writing: không ghi bằng chứng; lesson vẫn xong khi trắc nghiệm đạt **và** khối viết xong.
- Gamification: tim, XP, streak không đổi quy tắc.

## Files

- Modify: `L/application/mastery/service/WritingObjectiveFilter.java`, `L/domain/mastery/service/WritingObjectiveEvidence.java`
  (nếu thêm tham số nguồn), và các use case trong bảng trên.
- Modify tests: những test hiện khẳng định "trắc nghiệm Writing không ghi bằng chứng" (tìm bằng `WritingObjectiveFilter`,
  `WritingObjectiveEvidence`, `writing` trong `*Test` của `learning-service`); đổi theo nguồn, **không xóa** test của lesson.
- Docs (đổi cùng PR, bắt buộc theo `AGENTS.md`):
  - `AGENTS.md` §3.8: câu "Sai trắc nghiệm trên KP Writing không tạo bài ôn thường (`WritingObjectiveFilter`)" và mọi chỗ nói
    mastery Writing chỉ từ bài viết; thêm dòng ngày cập nhật.
  - `docs/contracts/free-practice-v1.md` (đoạn "The exception is a point of skill `WRITING`...").
  - `docs/contracts/lesson-learning-v1.md` (nơi nói trắc nghiệm Writing không ghi bằng chứng): nói rõ chỉ bài tập lesson.
  - `plans/261206-2315-writing-learning-redesign/plan.md`: thêm một dòng ghi plan mới thay điểm 1 Overview (không xóa lịch sử).
- Frontend: tìm chỗ hiển thị "chưa có dữ liệu"/ghi chú rằng mastery Writing chỉ từ bài viết (grep `Writing` trong
  `frontend/src/features/learning-path` và báo cáo/cây KP). Chỉ sửa chữ nếu câu đó giờ sai; typecheck và eslint, không chạy bộ
  test frontend; sau đó `graphify update .` trong thư mục frontend.

## Tests

- Mỗi nguồn trong bảng: câu trắc nghiệm đúng và sai của một KP `WRITING` → có/không có dòng bằng chứng đúng như cột "Sau thay đổi".
- Mastery của KP Writing đổi sau luyện tự do; nằm trong giới hạn "tối đa 3 câu luyện trong cửa sổ" của MP-1.0.
- Câu sai trắc nghiệm KP Writing ở Practice vẫn **không** sinh bài ôn thường.
- Bẫy lỗi và KP không phải Writing: không đổi.
- `mvn -q -pl services/learning-service -am test` và `-Dtest=ArchitectureTest -Dsurefire.failIfNoSpecifiedTests=false`; báo test nào chạy, xanh, đỏ, skip.

## Success Criteria

- [x] Sáu nguồn xử lý đúng theo bảng; chỉ bài tập lesson còn lọc.
- [x] Không bài ôn thường mới cho KP Writing từ trắc nghiệm sai.
- [x] Bài viết, bài ôn tiêu chí, bẫy lỗi không đổi.
- [x] `AGENTS.md`, hai contract và plan Writing cũ khớp.

Hoàn tất 2026-12-10. [Báo cáo kiểm chứng](./reports/writing-objective-verification.md) ghi quyết định triển khai,
trọng số thật, danh sách file, các lỗi từng gặp và kết quả cuối: nhóm hẹp 86 xanh; Learning 2.707 xanh + 2 skip;
ArchitectureTest riêng 3 xanh. Frontend chỉ sửa chữ, typecheck/eslint xanh và đã chạy `graphify update .`.

## Risks

- Mastery Writing tăng nhờ trắc nghiệm mà chưa viết. Giới hạn "tối đa 3 câu luyện trong cửa sổ 8" của MP-1.0 chỉ áp cho nguồn
  **luyện tập** (luyện tự do, Practice); câu trắc nghiệm Writing trong **thi** và **bài ôn** có trọng số cao hơn và không bị giới
  hạn đó (Codex đọc `Mp1MasteryCalculator` và cấu hình trọng số để ghi con số thật vào báo cáo cuối). `estimatedBand` Writing
  (≥ 80% KP ở `MAINTAIN`) vì vậy có thể cao hơn thực lực viết. Người dùng chấp nhận (Q7), không thêm giới hạn riêng; Codex ghi
  rủi ro này vào báo cáo để theo dõi sau triển khai.
- Bằng chứng cũ không backfill: học viên đã luyện trước đây không được tính lại. Chấp nhận.
- Lùi: khôi phục bộ lọc ở các nguồn (không cần migration).
