# Rà soát API quản trị và thiết kế tìm kiếm, tải thêm

Ngày 2026-12-11. **Đề xuất chờ phê duyệt, không phải hợp đồng đã triển khai.** Kết luận dựa trên source của working tree `feat/admin-navigation-search`, gồm thay đổi chưa commit; không suy ra container đang chạy đã có cùng hành vi.

## 1. Kết luận hiện trạng

Lượt search trước đã có cả backend và frontend: đã bổ sung truy vấn API ở bản nháp AI, hàng việc Learning, một số hàng chấm/QA và danh sách lô key. Tuy nhiên nhiều màn vẫn tải toàn bộ danh mục rồi tìm tại frontend. Một số màn gọi API có search nhưng tiếp tục lọc/sắp xếp trên phần dữ liệu đã tải, nên chưa đáp ứng tìm kiếm và phân trang đầy đủ từ server.

| Nhóm màn hiện có | Hiện trạng đã xác minh | Khoảng thiếu cần xử lý |
|---|---|---|
| Người dùng | `/api/users` đã tìm bằng `search`, role/status, page/size | Chuẩn mới, cuộn tải thêm; lịch sử có phân trang nhưng ít bộ lọc, chưa có q |
| Gói và ngân hàng câu hỏi | API đã có truy vấn và page/size; câu hỏi tìm theo `code` | Chuẩn cursor; mọi nhánh kể cả importRef phải có giới hạn; đồng bộ filter/count |
| Thư viện luyện đề, đề đầu vào, thi thử | Dùng `listAllPackages`, tải nhiều trang rồi lọc ở FE | Chuyển từng màn sang truy vấn từng lô trực tiếp; tổng/tab count từ API |
| Khóa học, chủ đề, bài học, KP | Nhiều endpoint trả toàn bộ danh mục/cây; FE tìm cục bộ | API tìm và mở nhánh có giới hạn; bộ chọn cũng phải chuyển |
| Mã lỗi | API trả mảng đầy đủ; FE lọc nhóm, duyệt và q | API nhận đủ điều kiện rồi phân trang |
| AI drafts | API có q/kind/status/page/size, lọc trong DB | Đang trả mảng một trang; FE đoán còn trang theo số dòng; cần metadata chính xác |
| Rubric | Danh sách bản nháp và phiên bản trả mảng | Search/page cho danh sách phiên bản; nội dung rubric đang xem là chi tiết |
| Độ phủ đề ôn Writing theo KP | FE tải tất cả gói, gọi preview từng gói đã xuất bản rồi tự tổng hợp | API tổng hợp của Content; loại bỏ N+1, tính trên dữ liệu đầy đủ |
| Từ vựng | Danh sách từ có q/page; topic và set quản trị tải toàn bộ rồi lọc FE | Chuẩn read API quản trị cho cả ba; giữ API public |
| Chấm Writing/Speaking | Có q/page nhưng FE ghép QUEUED + PROCESSING, lọc skill/tab/source và sort tiếp | Một truy vấn hàng chấm; bộ lọc và bộ đếm do Assessment sở hữu |
| QA queue/mine, bài đã chấm | Đã có q/page theo quyền người gọi | Chuẩn cursor và bộ lọc đầy đủ |
| Chất lượng giám khảo | Assessment trả toàn bộ, lấy tên từ User; FE tìm tên/ID và sort | Chỉ mục tên để tìm trước phân trang và sort toàn cục; tách HTTP khỏi transaction |
| Hàng việc Learning | Đã q/queue/status/kind/page, filter/count ở DB | Chuẩn cursor, giữ nguyên phạm vi EXAMINER |
| Lô, key trong lô, key đã phát | Đã có q/filter/page | Chuyển giao diện sang cuộn; bộ chọn sales và các bảng tồn kho còn trả toàn bộ |
| DLQ | FE gọi 8 service, gộp metadata queue rồi tìm/sắp xếp/phân trang cục bộ | API giám sát tổng hợp metadata; không đồng nhất peek message với tìm toàn queue |
| Dịch vụ | Gateway trả snapshot health | Search/filter trên snapshot ở server nếu hiển thị search |

`listAllPackages` hiện có giới hạn 20 trang; vì vậy không nên coi cách tải trước này là nền tảng cho danh mục có thể tăng. `useInfiniteList` hiện dùng số trang, chưa hiểu cursor. Chuyển sang cursor cần sửa hook/API adapter, không chỉ đổi placeholder của navbar.

## 2. Phạm vi sản phẩm đề nghị chốt

- Bao phủ `/admin/**`, `/content-author/**`, `/examiner/**`, `/point-management/**`, kể cả trang ngoài menu, drawer và bộ chọn dữ liệu có thể tăng.
- Navbar tìm trong **trang/tab hiện tại**. Khi đổi trang/tab đổi nguồn tìm và placeholder. Đây chưa phải ô tìm xuyên mọi service.
- Mọi danh sách động: tìm kiếm + filter + sort + tải thêm ở server. Ví dụ danh mục đang chỉ có 30 mã lỗi vẫn dùng truy vấn có phân trang.
- Cấu hình enum, bốn tiêu chí của rubric đang mở, form tạo/sửa, chi tiết một bản ghi, thẻ thống kê và biểu đồ không ép thành danh sách cuộn. Ẩn search nếu trang không có danh sách phù hợp. Các bảng chi tiết phát sinh bên trong vẫn theo chuẩn danh sách.
- Cây và đồ thị có API tìm kiếm nhưng cách hiển thị giữ quan hệ. Không chia một đồ thị thành các mảnh rời rồi kết luận quan hệ không tồn tại.
- Phạm vi này thay quyết định cũ tại [frontend admin-ui.md §3](../../../../frontend/.sdd/constraints/admin-ui.md): “danh sách người dùng, nhật ký tài khoản và hàng đợi lỗi phân trang bằng ... AdminPager.tsx, không cuộn vô hạn.” Đề nghị chuyển cả ba sang cuộn tải thêm theo yêu cầu mới; chỉ sửa tài liệu quy ước sau khi người dùng chốt.

## 3. Hợp đồng đọc đề xuất

### Lựa chọn phân trang

Đề nghị **cursor cho API quản trị mới**. Page/size hiện có vẫn có thể phục vụ cuộn, và chi phí chuyển thấp hơn. Cursor được chọn ở thiết kế này vì hàng chấm, lịch sử và key liên tục tăng/thay đổi; lấy lô sau theo khóa cuối tránh phụ thuộc offset của các dòng phía trước. Chi phí thêm là truy vấn keyset, kiểm tra cursor và đổi hook FE.

Giữ các endpoint cũ để không buộc ứng dụng học viên hoặc client khác đổi response cùng lúc. Thêm các endpoint đọc riêng có hậu tố `/search` như bảng dưới; đường dẫn trong bảng là **đề xuất**, chưa tồn tại nếu không nêu ở phần hiện trạng. Đường dẫn có chữ `admin` không tự cấp quyền ADMIN: mỗi API giữ đúng vai trò nghiệp vụ.

```http
GET /api/content/admin/error-types/search?q=mao%20tu&category=GRAMMAR&reviewStatus=APPROVED&size=20&sort=CODE_ASC
GET /api/content/admin/error-types/search?q=mao%20tu&category=GRAMMAR&reviewStatus=APPROVED&size=20&sort=CODE_ASC&cursor=<nextCursor>
```

```json
{
  "content": [{ "id": "...", "code": "ARTICLE", "name": "Sai mạo từ" }],
  "size": 20,
  "hasMore": true,
  "nextCursor": "opaque-cursor",
  "totalElements": 143
}
```

Ví dụ minh họa hình dạng, không phải dữ liệu đo được. Lô cuối có `hasMore=false`, `nextCursor=null`; không có kết quả trả `200` với `content=[]`. `size` là kích thước được yêu cầu; `totalElements=null` khi không yêu cầu/tính tổng. Không tạo `totalPages` giả cho cursor.

### Quy tắc chung

1. `q` tùy chọn, trim, tối đa 100 ký tự; rỗng nghĩa là browse. Tên tiếng Việt tìm không phân biệt hoa/thường và dấu. Mã/ID dùng chuẩn hóa tương ứng; chỉ các trường công khai trong bảng được tìm. `%`, `_`, dấu gạch chéo là ký tự thường của từ khóa, không cho người dùng tự chèn wildcard SQL. Một ký tự vẫn được tìm; kiểm tra hiệu năng riêng cho truy vấn ngắn.
2. `size` mặc định 20, từ 1 đến 50. Sai enum, khoảng ngày, size, q hoặc cursor trả `400` với thông báo tiếng Việt; không âm thầm clamp hoặc bỏ qua tham số sai.
3. Filter dạng enum/ID có allowlist. Nhiều giá trị trong một filter là OR; các filter khác nhau và q kết hợp AND. Khoảng thời gian dùng UTC `[from,to)`; FE đổi ngày theo múi giờ đang dùng.
4. `sort` chỉ nhận tên sort có trong hợp đồng của tài nguyên. Luôn có khóa phụ duy nhất, quy định rõ nulls và thứ tự tăng/giảm. Ví dụ mặc định code/id cho catalog, createdAt/id cho lịch sử, deadline/createdAt/id cho hàng chấm. Không nhận tên cột SQL từ client.
5. DB áp quyền + q + filter trước sort/keyset. Lấy `size+1` để xác định `hasMore`, trả tối đa size dòng và tạo cursor từ dòng cuối **được trả**. Join nhiều-nhiều không làm trùng dòng hay đếm đôi.
6. Cursor được version hóa, kiểm tra toàn vẹn, gắn resource, người gọi/phạm vi quyền, q/filter/sort và khóa tiếp tục. Đề xuất thời hạn 30 phút, cấu hình được; sai/hết hạn trả mã lỗi để FE cho tải lại từ đầu. Không dùng cursor làm bằng chứng cấp quyền: request nào cũng kiểm tra quyền hiện tại. Nếu ký HMAC, dùng khóa/purpose riêng, không dùng cursor như JWT đăng nhập.
7. Dữ liệu cố định không lặp/mất dòng khi tải hết. Với sort theo khóa bất biến, thêm/xóa dòng trước vị trí hiện tại không gây dịch offset. Cursor **không phải snapshot bất biến của DB**: sửa tên, deadline, trạng thái hoặc quyền trong lúc cuộn vẫn có thể đổi tập kết quả. Không giữ transaction/khóa giữa các request. Sau hành động của người dùng tải lại truy vấn; danh sách live có nút làm mới, không cam kết mọi trang có trạng thái cùng một thời điểm.
8. `includeTotal=true` chỉ cần ở lô đầu. Tổng và badge/tab count tính trên toàn bộ tập được phép xem, dùng cùng q/filter; không dùng số dòng đã tải làm tổng. Facet một chiều (ví dụ số đề theo skill) áp mọi filter còn lại và bỏ riêng filter skill; ghi rõ trong từng contract. Aggregate/count/content cùng request đọc nhất quán trong transaction DB ngắn khi cần, không gọi HTTP trong transaction đó.
9. Response danh sách chỉ có trường dùng để vẽ dòng. Essay, recording, đáp án chi tiết, key đầy đủ chỉ đi qua endpoint chi tiết có quyền tương ứng; không đưa vào chỉ mục chung hoặc log truy vấn. Không log q nguyên văn khi có thể chứa email/IP hoặc nội dung riêng tư.

### Hiệu năng và dữ liệu

- Dùng PostgreSQL hiện có; chưa cần Elasticsearch hay dịch vụ tìm kiếm riêng.
- Index theo scope/filter phổ biến + khóa sort; tìm tên có thể dùng cột/hàm chuẩn hóa và trigram theo truy vấn thực tế. Library đã có tiền lệ `pg_trgm`, `unaccent`, `vocabulary_fold` trong migration V36–V38; không sửa các migration đó.
- Các service khác cần migration mới cho index/hàm hoặc bảng chỉ mục. Không chốt trước một số migration dùng chung cho mọi service.
- Đo `EXPLAIN (ANALYZE, BUFFERS)` trên dữ liệu đại diện, gồm q ngắn và lô sâu; không tuyên bố cursor/index tự động đảm bảo mọi query nhanh. Aggregate Writing/QA phải kiểm tra riêng.

## 4. Ma trận trang và API đích

Mọi endpoint `/search` bên dưới dùng contract cursor ở trên, trừ phần context/chi tiết được ghi rõ. Tham số liệt kê là trường nghiệp vụ ngoài `q,size,cursor,sort,includeTotal`; các filter cũ hợp lệ vẫn được giữ. Hành động ghi hiện tại không đổi.

### Content

| Trang / danh sách | API đề xuất | Tìm và lọc |
|---|---|---|
| `/content-author/courses`, danh sách khóa | `/api/content/admin/courses/search` | Mã/tên; status, band |
| Navbar khóa/chủ đề/bài học | `/api/content/admin/curriculum/search` | Mã/tên course, topic, lesson; courseId, kind, status; kết quả có đường dẫn ngữ cảnh |
| Topic và lesson khi mở nhánh | `/api/content/admin/topics/search`; `/api/content/admin/topics/{id}/lessons/search` | Mã/tên; courseId, parentId và bộ lọc hợp lệ; thứ tự chương trình |
| `/content-author/knowledge-graph`, `/examiner/knowledge-graph`; bộ chọn KP | `/api/content/admin/knowledge-points/search` | Mã/tên; courseId, topicId, skill, kind, cefrLevel, status; inactive chỉ CONTENT_AUTHOR |
| Quan hệ và vấn đề cây tri thức | `/api/content/admin/knowledge-points/{id}/relations/search`; `/api/content/admin/knowledge-tree/health/search` | direction, loại vấn đề; kiểm tra vấn đề trên đồ thị đầy đủ ở DB |
| `/content-author/error-types` | `/api/content/admin/error-types/search` | Mã/tên; category, reviewStatus, active, knowledgePointId |
| `/content-author/questions`, các bộ chọn câu hỏi | `/api/content/admin/questions/search` | Mã câu hỏi như hành vi hiện tại; skill, purpose, status, importRef, onlyFree, exceptBlockId, knowledgePointIds; nhánh importRef cũng phân trang |
| `/content-author/packages` | `/api/content/admin/packages/search` | Mã/tiêu đề; type, status, skill, accessLevel, standalone, courseId, topicId, lessonId, knowledgePointId, placementPool, excludeType |
| `/content-author/practice-tests`, `/placement-tests`, `/mock-tests` | Cùng `/api/content/admin/packages/search` với đúng type/scope | Mọi filter và badge số đề theo kỹ năng/truy cập/trạng thái từ API; không `listAllPackages` |
| `/content-author/ai-drafts` | `/api/content/admin/ai-drafts/search` | q theo metadata bản nháp hiện được phép tìm; kind/status; bắt buộc scope người tạo |
| `/content-author/rubrics` — nháp và phiên bản | `/api/content/admin/rubrics/search`; `/api/content/admin/rubrics/versions/search` | Mã/tên; task, status, code của dòng rubric; nội dung đang mở là detail |
| `/content-author/writing-review-sets` | `/api/content/admin/writing-review-coverage/search` | Mã/tên KP hoặc mã gói đóng góp; cefrLevel, coverage=ALL/SUFFICIENT/SHORTAGE |
| Các gói đóng góp cho một KP | `/api/content/admin/writing-review-coverage/{knowledgePointCode}/packages/search` | Mã/tiêu đề gói; chỉ gói đủ điều kiện đóng góp |

Các API dùng chung như `/api/content/courses`, `/topics`, `/knowledge-points`, `/error-types/approved` và các API luyện tập giữ hợp đồng. Không thay trả mảng thành page trên endpoint đang dùng bởi học viên.

**Độ phủ Writing:** chuyển cách đếm hiện có vào truy vấn Content: PRACTICE_SET, WRITING, standalone, phiên bản đang published, câu ESSAY dạng SHORT hợp lệ, đọc KP từ checklist. Đếm DISTINCT questionVersionId theo KP, ngưỡng đủ vẫn là **3**. Giữ các KP Writing active chưa có câu và các mã checklist cũ đang được thống kê; q theo mã gói quyết định KP có khớp tìm kiếm nhưng không làm số phủ của KP chỉ còn các câu trong gói khớp. Lọc shortage sau tổng hợp rồi mới phân trang. Dòng trả số gói/số câu, chỉ lấy chi tiết gói khi mở, không chứa mảng gói vô hạn. Không đổi bài ôn, mastery hoặc chấm bài.

**Cây/đồ thị:** curriculum có kết quả khớp kèm breadcrumb khóa/chủ đề/bài học. Browse tải từng nhóm anh em/nhánh. Knowledge graph là quan hệ tiên quyết nhiều-nhiều, không giả định mỗi node chỉ có một cha: trả trang node khớp; context là các quan hệ lân cận có giới hạn và có cursor để mở tiếp. Trả cờ còn quan hệ, không đánh dấu node cô lập chỉ vì hàng xóm chưa được tải. Chi tiết/nhãn các ID đã chọn lấy theo batch có giới hạn 50; quan hệ nhiều lấy tiếp theo trang. Chọn tất cả nghĩa là các mục đã hiển thị, không mặc nhiên mọi kết quả. Reorder cần đủ nhóm anh em và điều kiện phiên bản hiện tại; không gửi thứ tự thiếu từ một trang lọc.

### Library

| Trang / danh sách | API đề xuất | Tìm và lọc |
|---|---|---|
| `/content-author/vocabulary` — từ | `/api/content/admin/vocabulary/items/search` | Từ, nghĩa theo lang; cefr, topicId, setId và trạng thái có hỗ trợ |
| Tab chủ đề | `/api/content/admin/vocabulary/topics/search` | Mã/tên; các bộ lọc hiện có |
| Tab bộ từ | `/api/content/admin/vocabulary/sets/search` | Mã/tên; kind, topicId và các bộ lọc hiện có |
| Từ trong topic/set và bộ chọn | Endpoint search tương ứng có topicId/setId | Search toàn bộ phạm vi trước phân trang; selection đã chọn lấy batch riêng |

API từ hiện tại trả `items/total`, trong khi nhiều service trả `content/totalElements`; API mới thống nhất shape, public catalog giữ nguyên. Library vẫn sở hữu từ vựng dù path bắt đầu bằng `/api/content/`. Giữ hướng gọi Content → Library, không tạo vòng phụ thuộc ngược.

### Assessment và Learning

| Trang / danh sách | API đề xuất | Tìm và lọc |
|---|---|---|
| `/examiner/grading/writing`, `/speaking` | `/api/assessments/grading-jobs/search` | ID hợp lệ; skill, status nhiều giá trị, source, trạng thái hạn chấm, mode; sort theo hạn/tạo đúng nghiệp vụ |
| Tab đã chấm | `/api/assessments/examiners/me/completed/search` | ID; skill, source, ngày hoàn tất; luôn là giám khảo hiện tại |
| `/content-author/examiner-review` — queue/mine | `/api/assessments/qa-reviews/queue/search`; `/mine/search` cùng prefix | ID, task, source, overdue; giữ scope chấm mù và không tự review bài mình |
| Tab chất lượng giám khảo | `/api/assessments/admin/examiner-quality/search` | Tên/ID giám khảo; tổng hợp và sort chênh lệch/số bài trước keyset |
| `/examiner/work-items` | `/api/learning/admin/work-items/search` | ID/subjectRef; queue, status, kind; giữ quyền và trường q hiện có |

Một truy vấn hàng chấm phải lấy toàn bộ trạng thái yêu cầu và trả đúng lô sau filter; bỏ ghép hai request lớn QUEUED/PROCESSING rồi `.filter()` ở FE. Badge theo tab lấy aggregate từ cùng predicate quyền, skill, source, q và cùng mốc giờ; định nghĩa due-soon/overdue dùng luật hiện có, không tạo thời hạn mới. Tìm kiếm không thay quyền nhận/chấm, nguồn bài hoặc phí point.

**Tên giám khảo thuộc User:** không thể phân trang QA trước rồi mới tìm tên do User trả về, vì bỏ sót người khớp ở lô khác. Cũng không tải toàn bộ user/QA để join trong RAM. Đề nghị bảng chỉ mục nhỏ ở Assessment: userId, displayName đã chuẩn hóa, phiên bản cập nhật/trạng thái xóa, chỉ phục vụ join với các giám khảo có số liệu QA. User phát sự kiện đồng bộ qua outbox/RabbitMQ hiện có; consumer idempotent, chống event cũ ghi đè. Cần contract event mới, migration mới và bước khởi tạo theo lô cho dữ liệu QA hiện có; không tính lại điểm hay lịch sử chấm. Seed/reconcile gọi User ngoài transaction, upsert trong transaction ngắn theo version. Tên cập nhật có độ trễ đồng bộ; chưa khởi tạo xong thì không trả danh sách tìm tên giả vờ đầy đủ. Xóa/ẩn tài khoản xử lý trường tên theo chính sách User, giữ số liệu lịch sử đã được phép xem. Đồng thời sửa luồng `qualityWithNames` cũ nếu còn dùng: nó đang gọi `users.displayNames` bên trong `@Transactional(readOnly=true)`.

### User và Access

| Trang / danh sách | API đề xuất | Tìm và lọc |
|---|---|---|
| `/admin/users` | `/api/users/admin/users/search` | Tên/email/ID được ADMIN xem; role, status, excludeSelf |
| Nhật ký tài khoản | `/api/users/admin/users/{id}/auth-events/search` | Loại sự kiện, correlationId, IP theo quyền; eventType, from/to; không tìm tự do toàn JSON detail |
| Lịch sử đăng nhập | `/api/users/admin/users/{id}/login-history/search` | IP/userAgent; success, from/to; không bổ sung dữ liệu nhạy cảm mới |
| Bộ chọn học viên phát key/điểm | `/api/users/learners/search` | Tên/email/ID trong các trường role hiện được phép nhận; giữ field projection giới hạn |
| `/point-management/sale-manager/batches` | `/api/access/manager/batches/search` | Mã lô; productId, month |
| `/point-management/sale-manager/batches/:code` | `/api/access/manager/batches/{code}/keys/search` | Phần đuôi key cho phép hiển thị; state, saleId, pool, held |
| `/point-management/sale/issued` | `/api/access/sale/issued/search` | Phần đuôi key; productId, state; owner từ token |
| Bộ chọn nhân viên sales | `/api/access/manager/sales/search` | Tên/email trong phạm vi directory hiện có; User search/page trước, Access bổ sung số liệu cho lô ID đó |
| Catalog sản phẩm key và các bộ chọn | `/api/access/key-products/search` | Mã/tên sản phẩm và điều kiện đang hỗ trợ; catalog có thể tạo thêm, không coi là enum cố định |
| Tổng quan manager: bảng lô/sản phẩm | `/api/access/manager/overview/batches/search`; `/products/search` cùng prefix | Mã/tên; tháng và điều kiện hiện có; aggregate DB trước phân trang |
| Sale issue: danh sách tồn theo lô/sản phẩm | `/api/access/sale/stock/batches/search`; `/products/search` cùng prefix | Mã/tên; productId và số còn có thể phát; luôn scope sales hiện tại |

User nội bộ bổ sung search/page cho sales directory; Access không lấy toàn directory rồi cắt. Bộ chọn sales chỉ sort theo trường directory mà User sở hữu; nếu sau này cần lọc/sort toàn cục theo tồn key thì cần read query khác ở Access, không sort riêng từng lô sau enrich. Key được tìm bằng phần đuôi đang cho phép, không tạo endpoint tìm khóa đầy đủ. Màn xem key vừa tạo/xuất file và các hành động cấp phát giữ luồng bảo mật hiện tại. Thống kê tổng không tính từ các dòng chi tiết đang cuộn.

### Giám sát hệ thống và trang không phải danh sách

| Trang | Thiết kế đề xuất |
|---|---|
| `/admin/services` | `/api/admin/system/services/search`: q theo serviceId/tên hiển thị, status; trả từng lô từ snapshot giám sát |
| `/admin/dead-letters` | `/api/admin/system/dead-letter-queues/search`: q theo service/queue/scope, service, includeEmpty, sort tên/số message; trả từng lô từ snapshot metadata |
| `/admin/system`, `/admin/activity`, `/content-author`, `/examiner` | Giữ API aggregate phù hợp; không có search chung nếu chỉ có KPI/biểu đồ. Bảng con có thể tăng thì dùng endpoint danh sách tương ứng |
| Settings, profile, form tạo lô, issue/điều chỉnh điểm, chi tiết đề/câu hỏi/chấm | Không search toàn trang; bộ chọn/catalog bên trong vẫn gọi API. Các phần/câu của một phiên bản đề đang soạn là detail có phạm vi của bản ghi đó |

Đề nghị mở rộng **module giám sát kỹ thuật hiện có** của Gateway cho metadata DLQ, không đặt query nghiệp vụ vào gateway filter. Fan-out tới đúng 8 owner đã khai báo, song song có giới hạn/timeout, giữ kiểm tra ADMIN và internal JWT. Không có transaction DB xuyên lời gọi. Metadata bị giới hạn bởi cấu hình route/queue, nên có thể lọc/sort trong snapshot có giới hạn ở server; ngoại lệ này không áp dụng cho bảng nghiệp vụ không giới hạn.

Để sort theo số message không đổi giữa từng lô của một lần xem, snapshot metadata có TTL ngắn, đề xuất 60 giây trong Redis hiện có, cursor trỏ snapshot. Đây là snapshot giám sát thật; khác với cursor DB ở trên. Hết TTL tải lại; service lỗi hiển thị trạng thái không xác định, `partial`/`unavailableServices`, không đổi lỗi kết nối thành số message bằng 0. Các endpoint replay giữ ở service sở hữu và giữ luật/idempotency hiện hành.

`DeadLetterReplayer.peek` chỉ basicGet tối đa 50 message đầu, không ACK và trả lại queue. Nó không cung cấp offset/cursor/search toàn message. Đề nghị giữ chức năng xem đầu queue; nếu muốn tìm từng message xuyên toàn queue cần một kho metadata bền vững và thiết kế đồng bộ/replay riêng. Phần đó **không được ngầm coi là đã có hoặc đã nằm trong phạm vi được duyệt**.

## 5. Frontend sau chuyển đổi

- Mỗi trang đăng ký nguồn search đang hoạt động, placeholder đúng trường tìm; debounce 300 ms, Enter gửi ngay. Navbar và ô search trong trang dùng chung state, tránh hai từ khóa khác nhau.
- Query key gồm người dùng/phạm vi quyền + tab + q + toàn bộ filter/sort. Đổi bất kỳ điều kiện nào hủy request cũ, xóa cursor cũ và lấy lại lô đầu. Phản hồi muộn không được đè kết quả mới.
- Nâng cấp hook danh sách hỗ trợ cursor; không bọc offset bằng chuỗi rồi gọi đó là keyset. Trong thời gian chuyển giao, các trang cũ có adapter page rõ ràng.
- Cuộn gần cuối gửi đúng `nextCursor`, một request tải thêm tại một thời điểm. Có nút tải thêm bằng bàn phím; cuối danh sách ghi trạng thái hết, tải lỗi giữ dòng và nút Thử lại theo quy ước hiện có.
- STT tiếp tục qua các lô; bộ đếm dùng tổng API khi có, còn lại hiển thị số đã tải. Tránh render DOM tăng vô hạn khi người dùng cuộn rất lâu; chỉ bổ sung virtualization nếu đo thực tế cần.
- Sau lưu/ẩn/claim/hoàn thành: refresh truy vấn; cập nhật tổng/facet theo server. Dữ liệu được chọn trong picker vẫn giữ qua việc tìm/tải thêm, lấy nhãn bằng lookup ID có giới hạn.
- Không tự lặp request để tải hết trước khi người dùng cuộn. Không lọc/sort lại toàn cục ở FE sau khi backend đã phân trang; FE chỉ định dạng, nhóm trực quan và loại trùng phòng vệ.
- Tuân thủ luật lỗi hiện tại: validation của form ở ô, lỗi thao tác backend/thành công qua toast; lỗi tải trang/tải thêm có trạng thái và Thử lại tại danh sách. Không thêm đoạn giải thích cơ chế dưới ô tìm kiếm.

## 6. Kiểm chứng khi triển khai

| Hạng mục | Điều kiện đạt |
|---|---|
| Tìm kiếm | Bản ghi nằm ngoài 20/50/100 dòng đầu vẫn tìm được; có/không dấu, hoa/thường, q rỗng, ký tự `%_`, q quá dài, ID và scope đúng |
| Filter/sort/count | Kết hợp nhiều filter, nhiều trạng thái, mọi sort; content và tổng cùng predicate; count tab không phụ thuộc số dòng FE đã tải |
| Cursor | Dataset cố định tải hết không trùng/thiếu; khóa sort trùng và null; cuối lô; cursor sai/hết hạn/đổi filter/đổi người dùng; mutation và refresh theo semantics đã ghi |
| Quyền | 401/403, role chéo, sales khác, giám khảo khác, QA mù; không lộ tên/essay/key đầy đủ hoặc bản inactive qua context lookup |
| Aggregate | Writing distinct phiên bản câu, KP không có câu, checklist legacy, ngưỡng 3; QA tên có dấu, seed/event cũ, sort/count toàn bộ |
| Cây/picker | Khớp ở nhánh chưa mở, nhiều tiên quyết, context chưa tải, chọn ngoài lô hiện tại; reorder không gửi tập thiếu |
| Giám sát | Một service down/timeout, snapshot hết hạn, nhiều Gateway instance, quyền replay; peek vẫn là bounded preview |
| Hiệu năng | Query có giới hạn, không N+1/findAll; EXPLAIN trên dữ liệu đại diện; HTTP không nằm trong transaction/khóa |

Chạy test backend hẹp trước, sau đó cho từng service thực sự thay đổi: `mvn -q -pl services/<service> -am test` và `mvn -q -pl services/<service> -am -Dtest=ArchitectureTest -Dsurefire.failIfNoSpecifiedTests=false test`. Gateway/shared chạy các test phù hợp với contract đã chạm. Báo số chạy/xanh/đỏ/skip từ kết quả thật; không tái dùng kết quả của lượt cũ làm bằng chứng cho code mới.

Frontend: `npm.cmd run typecheck`, `npm.cmd run lint`, `graphify update .`; không chạy bộ test hoặc build frontend theo chỉ đạo hiện tại. Kiểm chứng trực tiếp trình duyệt/Network: gõ gửi q, lọc gửi params, cuộn gửi cursor, đổi từ khóa bỏ kết quả cũ, nhận thêm có lỗi thử lại được. Không coi typecheck/lint là bằng chứng UI/Network đã hoạt động.

## 7. Triển khai, chuyển giao và câu hỏi chốt

- Sau duyệt, cập nhật contract từng service, `AGENTS.md` khi đổi invariant, quy ước frontend và README liên quan cùng code. API cũ chưa bị xóa; tránh response lúc mảng lúc page trên cùng route chỉ tùy tham số.
- Áp dụng migration mới trước khi chuyển FE. Trình tự User/event/chỉ mục QA phải bảo đảm dữ liệu đã sẵn sàng trước khi bật tìm tên. Owner API đọc độc lập, không join DB giữa service.
- Nhóm service dự kiến thay đổi: **Content, Library, User, Access, Assessment, Learning và API Gateway**; shared events/config nếu triển khai đồng bộ tên. Notification/Community/Game vẫn dùng API metadata queue hiện có, không mặc định sửa nghiệp vụ của chúng.
- Backend mới cần build/restart hoặc rebuild container của service bị thay đổi khi triển khai local; FE chạy Vite cập nhật code, bản build triển khai phải phát hành mới. Lượt này chưa làm các thao tác đó.
- Không commit/push/deploy cho đến khi có yêu cầu riêng.

Đề nghị chốt một phương án thống nhất: cursor + tìm/lọc/đếm tại server cho toàn bộ danh sách động và picker, gồm ba nhóm từng dùng phân trang số; chấp nhận xử lý cây có ngữ cảnh, bổ sung chỉ mục tên QA và snapshot metadata DLQ. Dashboard/cấu hình cố định không có search chung; tìm message RabbitMQ toàn queue là công việc riêng nếu người dùng yêu cầu.

## 8. Bằng chứng source tiêu biểu

- [API package và vòng tải tất cả](../../../../frontend/src/features/admin/packages/api/packageApi.ts), [test catalog](../../../../frontend/src/features/admin/packages/lib/useTestCatalog.tsx), [tổng hợp Writing ở FE](../../../../frontend/src/features/admin/packages/lib/writingReviewCoverage.ts).
- [Hàng chấm FE](../../../../frontend/src/features/examiner/grading/pages/WritingQueuePage.tsx), [hai truy vấn trạng thái](../../../../frontend/src/features/examiner/grading/api/examinerGradingApi.ts), [chất lượng QA và HTTP trong transaction](../../../services/assessment-service/src/main/java/com/ieltspath/assessment/application/service/ExaminerQaService.java).
- [Hook phân trang số hiện có](../../../../frontend/src/features/admin/lib/useInfiniteList.ts), [quy ước cuộn và search API](../../../../frontend/.sdd/global/admin-ui-infinite-scroll.md), [ngoại lệ phân trang số](../../../../frontend/.sdd/constraints/admin-ui.md).
- [Controller danh sách câu hỏi](../../../services/content-service/src/main/java/com/ieltspath/content/api/controller/QuestionController.java), [cây tri thức](../../../services/content-service/src/main/java/com/ieltspath/content/api/controller/KnowledgeTreeController.java), [từ vựng public](../../../services/library-service/src/main/java/com/ieltspath/library/api/controller/VocabularyController.java).
- [Nhật ký bảo mật](../../../services/user-service/src/main/java/com/ieltspath/user/api/controller/SecurityEventsController.java), [lịch sử đăng nhập](../../../services/user-service/src/main/java/com/ieltspath/user/api/controller/LoginHistoryController.java), [lô và directory sales](../../../services/access-service/src/main/java/com/ieltspath/access/api/controller/KeyManagerController.java).
- [DLQ peek/replay](../../../shared/common-events/src/main/java/com/ieltspath/events/messaging/DeadLetterReplayer.java), [hợp đồng giám sát](../../../docs/contracts/system-monitoring-v1.md), [hợp đồng QA](../../../docs/contracts/admin-area-v1.md).

Lượt rà soát này chưa chạy test, typecheck, ESLint, trình duyệt hoặc đo query. Thay đổi duy nhất của lượt này là hai tài liệu đề xuất trong thư mục plan; toàn bộ code/diff trước đó được giữ.
