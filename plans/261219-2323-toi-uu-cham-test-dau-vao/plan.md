# Kế hoạch: tối ưu thời gian chấm bài test đầu vào

- Dự án: IELTSPath. Đường dẫn file trong tài liệu tính từ thư mục `backend`.
- Ngày lập: 2026-12-19. Cập nhật: 2026-12-19, sau khi đối chiếu với code `dev`.
- Trạng thái: **đã làm và đo bước 0 đến 3 ở local**. Kết quả ở mục 8. Bước 4 chưa cần.
- Phạm vi: luồng test đầu vào, từ lúc bấm nộp đến lúc thấy band. Không đổi API, event hay frontend.
- Cơ sở: đọc code và cấu hình, xem thông số của learning-service đang chạy ở local. Số đo ở mục 8.
- Azure Speech: đã nâng từ Free (F0) lên Standard (S0) ngày 2026-12-19. F0 chỉ cho 1 phiên nhận dạng cùng lúc, S0 mặc định cho 100 ([giới hạn chính thức](https://learn.microsoft.com/en-us/azure/ai-services/speech-service/speech-services-quotas-and-limits)). Giới hạn mới có thể mất vài giờ mới có hiệu lực.

## 1. Luồng hiện tại

```text
Bấm nộp
  -> assessment xếp 2 yêu cầu chấm (Speaking, Writing) cùng lúc
  -> learning nhận và lưu 2 job
  -> learning quét job mỗi 5 giây, chỉ có MỘT luồng nên hai job chạy nối tiếp
       Speaking: file 1 -> file 2 -> ... (Azure) -> 4 lời gọi LLM song song -> 1 lời tổng hợp
       Writing:  essay 1 -> essay 2 (LLM)
  -> learning gửi kết quả về assessment
  -> assessment đủ cả hai mới tính band
  -> frontend hỏi lại mỗi 2 giây, tối đa 45 lần (khoảng 90 giây), sau đó chuyển sang trạng thái "chậm"
```

Thời gian chờ hiện tại xấp xỉ **Speaking + Writing**. Mục tiêu: xấp xỉ **phần lâu hơn**, và mỗi phần cũng ngắn lại.

Khối lượng chấm khác nhau theo đề:

| Nhóm đề | Essay | File ghi âm | Tổng thời lượng ghi âm tối đa |
|---|---|---|---|
| `BAND_0_3` | 1 | 2 | 105 giây |
| `BAND_3_5` | 1 | 2 | 135 giây |
| `BAND_5_9` | 2 | 8 | 570 giây |

`BAND_5_9` là trường hợp nặng nhất nên được dùng để đo và đặt mục tiêu.

## 2. Điểm nghẽn

Các file job nằm trong `services/learning-service/src/main/java/com/ieltspath/learning/infrastructure/scheduler/`.

| # | Điểm nghẽn | Ở đâu | Xử lý ở |
|---|---|---|---|
| A | Speaking và Writing phải chờ nhau vì learning-service chỉ có 1 luồng chạy job định kỳ. Việc gửi kết quả cũng dùng luồng này | Không cấu hình `spring.task.scheduling.pool.size`; pool đang chạy có 1 luồng | Bước 1 |
| B | File ghi âm được phân tích lần lượt | `PlacementSpeakingGradingJob.java` | Bước 2 |
| C | Essay thứ nhất xong mới chấm essay thứ hai | `EssayGradingJob.java` | Bước 3 |
| D | Job mới phải chờ đến lượt quét, tối đa 5 giây | `poll-ms` của hai job | Bước 1 |
| E | LLM lỗi thì 30 giây sau thử lại và phân tích lại toàn bộ file ghi âm, vì kết quả Azure không được lưu | `PlacementSpeakingGradingJob.java` | Bước 4, nếu cần |

## 3. Các bước thực hiện

Làm theo thứ tự 0 → 1 → 2 → 3, đo lại sau mỗi bước. Bước 4 chỉ làm khi số đo cho thấy cần.

### Bước 0: Đo mốc ban đầu (không sửa code)

Cách đo:

1. Đợi giới hạn S0 có hiệu lực rồi mới đo, để mọi lượt trước và sau khi sửa code đều chạy trên cùng một gói Azure.
2. Chỉ dùng **một đề `BAND_5_9` cố định** (`PLACEMENT-4SKILLS` hoặc `PLACEMENT-B59-B`). Hệ thống giao đề theo lượt, nên phải kiểm tra mã đề và chỉ so các lượt cùng đề.
3. Làm 5 lượt, dùng cùng nội dung essay và cùng bộ file ghi âm. Mỗi học viên chỉ được giao 3 đề trong 24 giờ và đề được giao luân phiên, nên cần chuẩn bị nhiều tài khoản.
4. Làm từng lượt một, không có bài nào khác đang chấm.
5. Ghi lại `attempt_id` và thời gian từ lúc bấm nộp đến lúc thấy kết quả trên màn hình.

Chạy trên `learning_db`:

```sql
WITH jobs AS (
  SELECT attempt_id, 'speaking' AS kind, status, attempts, failure_code, created_at, completed_at
    FROM placement_speaking_jobs
  UNION ALL
  SELECT attempt_id, 'writing', status, attempts, failure_code, created_at, completed_at
    FROM essay_grading_jobs
)
SELECT attempt_id,
       max(completed_at - created_at) FILTER (WHERE kind = 'speaking') AS speaking,
       max(completed_at - created_at) FILTER (WHERE kind = 'writing')  AS writing,
       max(completed_at) - min(created_at)                             AS total,
       string_agg(kind || '=' || status, ', ' ORDER BY kind)           AS statuses,
       max(attempts)                                                   AS max_attempts,
       string_agg(kind || '=' || failure_code, ', ' ORDER BY kind)     AS failures
  FROM jobs
 WHERE attempt_id IN ('<attempt_id 1>', '<attempt_id 2>')
 GROUP BY attempt_id;
```

Cách đọc kết quả:

- Chỉ dùng để so thời gian những lượt có cả hai job `GRADED`, `failures` trống và `max_attempts = 1`. Lượt lỗi có thể kết thúc rất sớm và trông như chấm nhanh.
- `failure_code` bị xoá khi lần thử sau thành công, nên phải nhìn `max_attempts > 1` để biết có thử lại. Đếm riêng số lượt này.
- Thời gian LLM của Speaking nằm ở `totalMs` trong dòng log `Speaking LLM calls done`. Lấy `speaking` trừ đi số này thì ra xấp xỉ thời gian Azure cộng thời gian chờ và tải file.

### Bước 1: Cho Speaking và Writing chạy cùng lúc, nhận job nhanh hơn (A, D)

Chỉ sửa cấu hình.

File `infra/config-server/config-repo/learning-service.yaml`:

```yaml
spring:            # gộp vào khối spring đã có
  task:
    scheduling:
      pool:
        size: ${LEARNING_SCHEDULER_POOL_SIZE:5}

resilience4j:
  bulkhead:
    instances:
      llm: { max-concurrent-calls: 16, max-wait-duration: 0 }

learning:          # gộp vào khối learning đã có
  speaking-grading:
    poll-ms: ${LEARNING_PLACEMENT_SPEAKING_GRADING_POLL_MS:1000}   # đang là 5000
  essay-grading:
    poll-ms: ${LEARNING_ESSAY_GRADING_POLL_MS:1000}                # chưa có trong file, mặc định trong code là 5000
```

File `docker-compose.yml`, phần `environment` của `learning-service`:

```yaml
LEARNING_SCHEDULER_POOL_SIZE: "${LEARNING_SCHEDULER_POOL_SIZE:-5}"
```

File `scripts/production/render-env.py`: thêm `LEARNING_SCHEDULER_POOL_SIZE` vào danh sách `OPTIONAL['learning']`.

Hai file sau là bắt buộc. Hiện biến này không được truyền vào container, nên nếu chỉ sửa YAML thì đặt biến để rollback sẽ không có tác dụng.

Vì sao là 16 lời gọi LLM, so với 12 hiện tại (vượt là bị từ chối ngay):

| Nguồn | Lời gọi cùng lúc, tối đa |
|---|---|
| Luyện Speaking (2 worker × 4) | 8 |
| Speaking của test đầu vào và thi thử | 4 |
| Essay của bài test (2 sau bước 3) | 2 |
| Luyện Writing | 1 |
| **Tổng** | **15** |

- Kiểm tra giới hạn của nhà cung cấp LLM trước khi đặt 16.
- Pool 5 luồng tác động mọi job định kỳ của learning-service, không riêng hai job này.
- Rollback: đặt `LEARNING_SCHEDULER_POOL_SIZE=1` rồi tạo lại container learning-service.

### Bước 2: Phân tích các file ghi âm song song (B)

File: `PlacementSpeakingGradingJob.java`. Làm theo `SpeakingGradingJob.analyze` đã có sẵn:

1. Mỗi file một virtual thread, giới hạn bằng `settings.analysisParallelism()`.
2. Chờ tất cả xong rồi mới ném lỗi đầu tiên.
3. Giữ đúng thứ tự part và question khi ghép kết quả.
4. Ghi log thời gian phân tích của từng file, để biết Azure mất bao lâu so với độ dài ghi âm.

Tăng giới hạn trong `infra/config-server/config-repo/learning-service.yaml`, sau khi S0 có hiệu lực:

| Cấu hình | Hiện tại | Mới | Ý nghĩa |
|---|---|---|---|
| `learning.speaking.analysis-parallelism` | 2 | 8 | Số file cùng lúc của một bài |
| `learning.speech.max-concurrent` | 2 | 16 | Tổng số file cùng lúc của cả learning-service |

- Đề `BAND_5_9` có 8 file sẽ chạy cả 8 file cùng lúc thay vì lần lượt từng file.
- Hai cấu hình này dùng chung với luyện Speaking, nên luyện Speaking cũng nhanh hơn. Khi 2 bài luyện và 1 bài test cùng chạy, nhu cầu tối đa là 24 file, phần vượt 16 sẽ chờ.
- Chi phí mỗi bài không đổi: Azure tính theo độ dài ghi âm, không theo số file chạy cùng lúc.
- Cho `max-concurrent` đọc từ biến `LEARNING_SPEECH_MAX_CONCURRENT`, và truyền biến này cùng `LEARNING_SPEAKING_ANALYSIS_PARALLELISM` qua `docker-compose.yml` và `render-env.py`. Nếu có lúc phải quay về F0 thì đặt cả hai về 1.

File `AzureSpeechClient.java`: yêu cầu bị Azure từ chối với mã `TooManyRequests` được gửi lại tối đa 5 lần (chờ 1, 2, 4, 8, 15 giây, cộng thêm ngẫu nhiên), chỉ cho file đó. Thêm sau khi đo, vì một file bị từ chối làm cả bài phải phân tích lại.

Chỗ dễ hỏng:

- `failureCode()` phân loại lỗi theo tên lớp: phải lấy lỗi gốc ra khỏi `CompletionException`, nếu không mọi lỗi thành `GRADING_FAILED`.
- File chờ quá 180 giây mà chưa tới lượt sẽ lỗi `SPEECH_BUSY`. Theo dõi lỗi này khi nhiều bài chạy cùng lúc.

Test: thứ tự đúng khi file sau xong trước; file mất vẫn ra `RECORDING_UNAVAILABLE`; lỗi Azure vẫn ra `SPEECH_FAILED`; mọi file im lặng vẫn ra `NO_SPEECH`.

### Bước 3: Chấm hai essay song song (C)

File: `EssayGradingJob.java`. Chỉ có tác dụng với đề có 2 essay, tức `BAND_5_9` và thi thử.

1. Tra Premium và trừ quota **tuần tự** trước.
2. Chỉ phần gọi `grader.grade(...)` chạy song song.
3. Mỗi thread trả kết quả riêng, gộp ở thread chính (`HashMap` hiện tại không an toàn khi ghi từ nhiều thread).
4. Essay lỗi vẫn được trả lại quota; thứ tự essay giữ nguyên.
5. **Thử lại riêng essay bị từ chối vì LLM bận (`AI_BUSY`)**, tối đa 3 lần, chờ 2, 5 rồi 10 giây, vẫn dùng lượt quota đã trừ. Hết 3 lần thì xử lý như lỗi hiện nay.

Vì sao cần mục 5: job chỉ được thử lại khi **không** essay nào chấm xong. Nếu một essay thành công còn essay kia bị từ chối, essay đó được chuyển cho giám khảo và học viên phải chờ người chấm. Chấm song song làm tình huống này dễ xảy ra hơn. Không thử lại cả job, vì như vậy sẽ chấm lại essay đã xong.

Test:

- Một essay lỗi và một thành công; hết quota giữa chừng.
- Một essay bị `AI_BUSY` rồi thành công: cả hai có band, chỉ trừ 2 lượt quota, không chấm lại essay đã xong.
- `AI_BUSY` quá 3 lần: quota của essay đó được trả lại, essay còn lại giữ nguyên band.
- `EssayGradingJobTest` cũ vẫn qua.

### Bước 4 (chỉ khi cần): Lưu kết quả Azure của từng file (E)

Làm bước này nếu sau bước 3 vẫn thường có lượt Speaking với `attempts > 1`.

- Thêm migration Flyway mới cho bảng lưu kết quả phân tích theo job và câu hỏi. Không sửa migration cũ.
- Lần thử lại chỉ phân tích những file chưa có kết quả, như luồng luyện Speaking đang làm.
- Dữ liệu này chứa lời nói của học viên, nên phải được xoá cùng tài khoản và theo thời hạn lưu ghi âm.

## 4. Kiểm tra

```powershell
docker compose config --quiet
mvn -q -pl services/learning-service -am test   # cần Docker
```

- Sau bước 1, xem `executor_pool_core_threads{name="taskScheduler"}` ở `/actuator/prometheus` của learning-service: phải là 5. Đặt biến về 1 rồi tạo lại container: phải là 1.
- Chạy lại bước 0 với cùng đề, cùng essay và cùng file ghi âm, so số trước và sau.
- Nộp 3 bài test đầu vào gần cùng lúc, xem log có `AI_BUSY` hay `SPEECH_BUSY` không và có essay nào bị chuyển cho giám khảo không.
- Chạy một lượt thi thử: hai job này dùng chung code với thi thử.

## 5. Giới hạn còn lại

Sau cả 3 bước, **các bài cùng loại của nhiều học viên vẫn xếp hàng**: mỗi job chấm lần lượt từng bài. Kế hoạch này rút ngắn thời gian của một bài, không tăng số bài chấm cùng lúc. Assessment chỉ chờ Speaking 600 giây, nên nếu thường có nhiều người nộp cùng lúc thì cần một kế hoạch riêng.

## 6. Tiêu chí hoàn thành

- [ ] Đề `BAND_5_9`: từ lúc bấm nộp đến lúc thấy kết quả dưới 90 giây, tức trước khi màn chờ chuyển sang "chậm". Đây là mục tiêu tạm, xem lại sau bước 0.
- [ ] `total` gần bằng phần lâu hơn, không còn gần bằng tổng Speaking và Writing.
- [ ] `speaking` và `writing` đều giảm hoặc giữ nguyên so với bước 0.
- [ ] Số lượt có `max_attempts > 1` không tăng; không có essay nào bị chuyển cho giám khảo vì `AI_BUSY`.
- [ ] Rollback bằng `LEARNING_SCHEDULER_POOL_SIZE=1` đã được thử và có tác dụng.
- [ ] Test của learning-service qua.

## 7. Cần xác nhận

- Server production có dùng chung tài nguyên `ieltspath-speech-api` này không? Nếu dùng tài nguyên khác thì phải nâng riêng.
- Nhà cung cấp LLM cho phép bao nhiêu lời gọi cùng lúc?

## 8. Kết quả đo

Đo ngày 2026-12-19 và 2026-12-20 ở máy local, Azure và LLM thật, đề `PLACEMENT-4SKILLS`, cùng 8 ghi âm (385 giây, giọng máy đọc) và 2 essay (192 và 296 từ), mỗi lần một bài.

| Bản | Lượt | Từ lúc nộp đến lúc có kết quả | Azure | LLM của Speaking | Số lần chấm Speaking |
|---|---|---|---|---|---|
| Cũ | 1 | 318 giây | khoảng 215 giây | 41 giây | 1 |
| Cũ | 2 | 309 giây | khoảng 220 giây | 42 giây | 1 |
| Mới, chưa thử lại từng file | 1 | 215 giây | có file bị từ chối | 42 giây | 2 |
| Mới, chưa thử lại từng file | 2 | 303 giây | có file bị từ chối | không ghi lại | 3 |
| Mới, 4 file cùng lúc | 1 | 110 giây | khoảng 65 giây | 37 giây | 1 |
| Mới, 4 file cùng lúc | 2 | 98 giây | khoảng 65 giây | 26 giây | 1 |
| **Mới, 8 file cùng lúc** | 1 | **89,5 giây** | 47 giây | 34 giây | 1 |
| **Mới, 8 file cùng lúc** | 2 | **81 giây** | 47 giây | 24 giây | 1 |

- Trung bình giảm từ 314 xuống 104 giây (4 file) và 85 giây (8 file). Một phần nhỏ là do LLM trả lời nhanh hơn ở các lượt sau.
- 8 file là mức tối đa có ích cho đề này: thời gian Azure đã bằng file dài nhất.
- Azure vẫn thỉnh thoảng trả `TooManyRequests` khi nhiều file bắt đầu cùng lúc, dù đã ở S0. Đã gặp 2 lần ở bản cuối; file bị từ chối tự gửi lại thành công.

Ba học viên nộp cùng một lúc (8 file mỗi bài, tối đa 16 file cho cả service):

| Thứ tự | Từ lúc nộp đến lúc có kết quả | Số lần chấm Speaking |
|---|---|---|
| 1 | 81 giây | 1 |
| 2 | 162 giây | 1 |
| 3 | 240 giây | 1 |

- Đủ 24/24 ghi âm, không bài nào lỗi hoặc bị chuyển cho giám khảo. Mỗi người xếp sau chờ thêm khoảng 80 giây, đúng như giới hạn ở mục 5.
- Ghi âm thử dài 385 giây. Nếu học viên nói hết giờ (570 giây), ước tính 95 đến 115 giây, vượt mốc 90 giây.
- Chưa kiểm tra: thi thử, rollback bằng `LEARNING_SCHEDULER_POOL_SIZE=1`, toàn bộ test của learning-service (chạy trên CI).
