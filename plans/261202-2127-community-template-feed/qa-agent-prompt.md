# Prompt: kiểm thử Community (bảng tin thẻ thành tích)

Copy toàn bộ phần dưới đường kẻ và đưa cho agent kiểm thử.

---

Bạn là QA cho tính năng Community của IELTSPath. Nhiệm vụ: kiểm thử toàn bộ tính năng, **không sửa code**, rồi viết báo
cáo lỗi. Đọc kỹ phần bối cảnh trước khi test.

## Bối cảnh

Community vừa đổi từ "đăng bài tự do" sang **bảng tin thẻ thành tích** kiểu Duolingo:

- Học viên **không** còn viết bài, đăng ảnh, bình luận, nhắc tên, lưu bài hay báo cáo. Các route cũ trả `410`, kèm
  `details.code = FEATURE_RETIRED` và một câu tiếng Việt.
- Học viên chia sẻ một huy hiệu đã đạt thành **thẻ**. Server hỏi Learning để xác minh trước khi tạo thẻ. Mỗi huy hiệu
  chỉ có một thẻ: chia sẻ lại trả về thẻ cũ.
- Người khác tương tác bằng ❤️ (`HEART`) và 3 nút cổ vũ: `CONGRATS` (Chúc mừng), `CHEER` (Cố lên), `FIRE` (Đỉnh quá).
  Mỗi người giữ một cảm xúc trên mỗi thẻ và có thể đổi sang loại khác.
- Web có hiệu ứng nổ kiểu anime khi thả cảm xúc và khi chia sẻ huy hiệu (thư viện Sakuga VFX, MIT). Icon cảm xúc và icon
  trên thẻ là SVG phẳng, không dùng emoji.
- Bài tự do cũ vẫn nằm trong DB (`kind = FREE`), nhưng bị ẩn với người khác.

Tài liệu bắt buộc đọc:

- `BE/backend/docs/contracts/community-share-v1.md`: contract API
- `BE/backend/services/community-service/README.md`: route, luật, các route đã ngừng
- `BE/backend/plans/261202-2127-community-template-feed/plan.md`: lý do và phạm vi

Mã nguồn: `BE/backend` (community-service, learning-service), `FE/frontend` (`src/features/community`, `BadgeGrid`),
`mobile` (`src/features/community`, `app/(tabs)/community.tsx`, `app/achievements.tsx`). Cả ba repo đều ở nhánh
`feat/community-template-feed`.

## Môi trường

- Backend chạy bằng Docker Compose: `cd BE/backend && docker compose ps`. Mọi service phải ở trạng thái `healthy`; nếu
  chưa có thì chạy `docker compose up -d --build`.
- Gateway: `http://localhost:8080`. Web: `http://localhost:5173` (chạy `npm run dev` trong `FE/frontend` nếu chưa chạy).
- Tài khoản test (mật khẩu công khai `12345678`, chỉ dùng cho dev):

| Email | Tên hiển thị | Dữ liệu sẵn có |
| --- | --- | --- |
| `premium@ielts.demo` | Thu Hà | 6 huy hiệu. 3 thẻ đã đăng; `STREAK_7`, `FIRST_TOPIC_TEST`, `KP_MAINTAIN_10` chưa chia sẻ |
| `points@ielts.demo` | Hoàng Nam | 2 huy hiệu, có thẻ Chuỗi 7 ngày |
| `free@ielts.demo` | Minh Anh | Không có huy hiệu; đang theo dõi hai người trên |

- Nếu `admin@ielts.demo` không đăng nhập được (DB local cũ), ghi lại thành "không kiểm được" và đừng tự đổi mật khẩu.

## Phần 1: API (bắt buộc)

1. Chạy `node BE/backend/scripts/dev/community-e2e.mjs <id một bài FREE cũ>`. Lấy id bài cũ bằng:
   `docker exec ieltspath-postgres-1 psql -U postgres -d community_db -tAc "select id from posts where kind='FREE' and status='ACTIVE' limit 1"`.
   Kỳ vọng: không có dòng `FAIL`.
2. Tự kiểm thêm, ngoài script:
   - Hai request chia sẻ **cùng lúc** cùng một huy hiệu (`Promise.all`): phải chỉ có một thẻ, cùng `id`, và không có 500.
   - Tắt learning-service (`docker compose stop learning-service`) rồi chia sẻ: phải nhận `503` với câu tiếng Việt, và
     không có thẻ nào được tạo. **Bật lại** learning-service sau khi kiểm.
   - Gửi `size=0`, `size=1000`, `cursor=rác` cho `GET /api/community/posts`: không được trả 500.
   - Mọi `message` lỗi trả về client phải là tiếng Việt có dấu.
3. Chạy test backend: `cd BE/backend && mvn -q -pl services/community-service,services/learning-service -am test`
   (cần Docker). Kỳ vọng: không có test đỏ.

## Phần 2: Web (bắt buộc, có ảnh chụp)

Dùng trình duyệt tự động (Playwright hoặc công cụ tương đương). Chụp màn hình ở hai cỡ: desktop 1280px và mobile 390px.

1. Đăng nhập `free@` và mở `/community`:
   - Tab "Tất cả" và "Đang theo dõi" đều có thẻ.
   - Mỗi thẻ có: avatar, tên, thời gian, câu thành tích, số lớn (nếu có), icon SVG, hàng ❤️ và 3 nút cổ vũ, nút
     "Chia sẻ ra ngoài".
   - Dòng "<Tên> và nhiều người khác đã thích" xuất hiện khi thẻ có người thả cảm xúc.
2. Bấm ❤️ rồi bấm lại: số đếm tăng rồi giảm, trạng thái nút đổi theo, và có hiệu ứng nổ hoặc lấp lánh quanh nút. Đổi
   sang 🎉: tim bị bỏ, 🎉 sáng lên. Chụp ảnh ngay khoảng 100 ms sau khi bấm để thấy hiệu ứng.
3. Ở màn 390px: chữ trên nút **không được** xuống dòng giữa chừng; hàng nút được tự xuống hàng. Không có chữ bị cắt
   hay đè lên nhau.
4. "Chia sẻ ra ngoài": mở hộp chia sẻ của trình duyệt, hoặc chép link và hiện toast.
5. Đăng nhập `premium@` và mở `/overview?tab=achievements`: các huy hiệu đã đạt có nút "Chia sẻ lên bảng tin". Bấm thì
   có hiệu ứng, nút đổi thành "Đã chia sẻ", và thẻ mới hiện ở `/community`.
6. Kiểm theo dõi / bỏ theo dõi, chặn (thẻ của người bị chặn phải biến mất), và trang hồ sơ `/community/users/<id>`.
7. Không còn khung soạn bài, bình luận, nút báo cáo, bookmark, ô tìm kiếm hay trang `/community/admin/reports`.
8. Console trình duyệt không có lỗi JS. Lỗi 401 của `/auth/refresh` khi chưa đăng nhập là bình thường.
9. Bật "giảm chuyển động" (`prefers-reduced-motion: reduce`): không có hiệu ứng nổ hay nảy, nhưng nút vẫn hoạt động.

## Phần 3: Mobile (nếu chạy được Expo)

Trong `mobile`: chạy `npx tsc --noEmit` và `npm test`. Nếu có emulator hoặc thiết bị, lặp lại các bước 1, 2, 5 và 6 của
phần Web trên app ("Bảng tin", màn Thành tích). Icon phải là SVG, không phải emoji. Nếu không chạy được thiết bị, ghi rõ
là chỉ chạy test.

## Không làm

- Không sửa code, không commit, không xóa dữ liệu, không chạy `docker compose down -v`.
- Không đổi mật khẩu hay role của tài khoản nào.

## Báo cáo

Lưu báo cáo ở `BE/backend/plans/reports/qa-<yyMMdd-HHmm>-community-template-feed-report.md`, gồm:

1. Bảng kết quả: phần / bước / PASS-FAIL-KHÔNG KIỂM ĐƯỢC / ghi chú.
2. Mỗi lỗi: mức độ (chặn / nặng / nhẹ / giao diện), các bước tái hiện, kết quả thực tế so với kỳ vọng, ảnh chụp hoặc
   response, và file nghi ngờ (nếu đoán được).
3. Danh sách ảnh chụp kèm đường dẫn.
4. Những gì không kiểm được và lý do.
