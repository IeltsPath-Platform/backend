# Đo chất lượng sinh câu hỏi bằng AI: bản gốc và bản mới

Mô hình: deepseek-v4-pro. Bản gốc là `origin/dev` chưa sửa; bản mới là nhánh `feat/ai-question-quality`. Cùng 9 nguồn, cùng mô hình, mỗi nguồn một lượt.

| Nguồn | Loại | Dạng câu | Xin | Số từ | Bản gốc | Bản mới |
| --- | --- | --- | --- | --- | --- | --- |
| R1 | READING easy | MULTIPLE_CHOICE | 5 | 172 | giữ 5, loại 0, 8s | giữ 5, loại 0, 10s |
| R2 | READING medium | TRUE_FALSE_NOT_GIVEN | 5 | 280 | giữ 5, loại 0, 6s | giữ 5, loại 0, 8s |
| R3 | READING hard | FILL_IN_BLANK | 5 | 540 | giữ 5, loại 0, 4s | giữ 4, loại 1, 6s |
| L1 | LISTENING easy | FILL_IN_BLANK | 5 | 150 | lỗi NO_USABLE_ITEMS | giữ 5, loại 0, 4s |
| L2 | LISTENING medium | MULTIPLE_CHOICE | 5 | 352 | giữ 5, loại 0, 4s | giữ 5, loại 0, 9s |
| L3 | LISTENING hard | FILL_IN_BLANK | 5 | 324 | giữ 5, loại 0, 5s | giữ 5, loại 0, 6s |
| K1 | READING lesson | MULTIPLE_CHOICE | 3 | 280 | giữ 3, loại 0, 6s | giữ 3, loại 0, 8s |
| K2 | READING lesson | FILL_IN_BLANK | 3 | 490 | giữ 3, loại 0, 2s | giữ 3, loại 0, 3s |
| K3 | LISTENING lesson | MULTIPLE_CHOICE | 3 | 352 | giữ 3, loại 0, 4s | giữ 3, loại 0, 5s |

## Tổng

| | Bản gốc | Bản mới |
| --- | --- | --- |
| Câu xin | 39 | 39 |
| Câu giữ lại | 34 | 38 |
| Câu bị loại | 0 | 1 |
| Lượt lỗi | 1 | 0 |
| Câu giữ lại đạt mọi kiểm tra tự động | 1/34 (2%) | 38/38 (100%) |

Kiểm tra tự động áp cho cả hai bản bằng cùng một cách: đáp án điền có trong nguồn, đáp án tối đa 3 từ, đúng số phương án (Reading 4, Listening 3), có câu trích nằm trong nguồn (trừ đáp án Not Given). Bản gốc không yêu cầu câu trích nên không đạt kiểm tra này; con số cho thấy mức chênh, không phải mức đúng đáp án. Đúng đáp án và độ dùng được chỉ người chấm mới kết luận.

## Lý do bị loại

| Lý do | Bản gốc | Bản mới |
| --- | --- | --- |
| COPIED_FROM_SOURCE | 0 | 1 |

## Câu giữ lại không đạt kiểm tra, theo quy tắc

| Quy tắc | Bản gốc | Bản mới |
| --- | --- | --- |
| answerAtMostThreeWords | 1 | 0 |
| answerInSource | 3 | 0 |
| evidenceInSource | 33 | 0 |
