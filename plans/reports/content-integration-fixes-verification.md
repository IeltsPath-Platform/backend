# Kiểm chứng sửa lỗi Content Service

Ngày: 2026-12-10. Nhánh `fix/gateway-integration-defects`. Chưa commit hoặc push.

Nguồn yêu cầu: [danh sách lỗi Content Service](https://docs.google.com/spreadsheets/d/1p2lu1Y4qQfjSeEM3SW4Ixmc8rwsYBtfAwBvfckBvDwY/edit?gid=1282224393#gid=1282224393), gồm năm lỗi đã được đối chiếu và người dùng đồng ý sửa.

## Thay đổi và hành vi được kiểm chứng

| Lỗi | Kết quả sửa |
| --- | --- |
| Tạo trùng phiên bản câu hỏi trả 500 | Aggregate từ chối số phiên bản trùng; trả `409`, `details.code=QUESTION_VERSION_CONFLICT`. Ràng buộc DB `uq_question_versions` tiếp tục chặn cạnh tranh; handler nhận diện đúng tên ràng buộc, không đổi lỗi DB khác thành 409. Test PostgreSQL kiểm cả từ chối tuần tự và lỗi ràng buộc tại commit, chỉ còn một dòng phiên bản. |
| Học viên thấy khóa học/chủ đề INACTIVE | Lọc tại DB. Người không có vai trò `CONTENT_AUTHOR` chỉ đọc khóa học ACTIVE và chủ đề ACTIVE có khóa học/chuỗi tổ tiên hợp lệ. ID chủ đề bị ẩn trả 404. Áp dụng cả hai alias của topic tree/detail. Tài khoản đồng thời có CUSTOMER và CONTENT_AUTHOR vẫn giữ quyền soạn thảo. Query nội bộ hiện có giữ nguyên. |
| Thông báo import Excel bằng tiếng Anh | Dịch lỗi/cảnh báo tại validator, reader và use case sang tiếng Việt có dấu. Giữ mã lỗi, sheet, dòng, cột và nội dung câu hỏi; không đưa giá trị ô vào thông báo. |
| UUID xuất hiện trong câu lỗi câu hỏi đã được dùng | Câu thông báo tiếng Việt không chứa ID/mã chủ sở hữu. Giữ status 422 và `QUESTION_ALREADY_USED`; tối đa 10 xung đột nằm trong `details.conflicts` với `questionId`, `ownerType`, `ownerCode`. |
| Bộ luyện tập rỗng xuất bản được | `PRACTICE_SET` cần ít nhất một câu hỏi. Phiên bản không có section hoặc chỉ có section rỗng trả 400 `EMPTY_PRACTICE_SET`, vẫn ở DRAFT; kiểm cả xuất bản ngay và validation cho lịch xuất bản. Quy tắc của các loại gói khác giữ nguyên. |

Không sửa migration, frontend, module shared, cấu hình hạ tầng, dependency hay ArchUnit store. Những thay đổi có sẵn của Gateway/User/Library/Community và phần Knowledge Tree được giữ nguyên.

## Kiểm chứng

Chạy Java 21, Maven và Docker/Testcontainers PostgreSQL. Không gọi LLM hoặc Supabase thật.

| Lượt | Tổng | Xanh | Failure | Error | Skip | Exit |
| --- | ---: | ---: | ---: | ---: | ---: | ---: |
| Test hẹp ban đầu | 139 | 133 | 3 | 3 | 0 | 1 |
| Test hẹp sau sửa | 153 | 153 | 0 | 0 | 0 | 0 |
| Toàn bộ Content Service và dependency (`-am`) | 1811 | 1807 | 0 | 0 | 4 | 0 |
| ArchitectureTest chạy riêng | 1 | 1 | 0 | 0 | 0 | 0 |

Lượt đầy đủ chạy từ 17:10:47 đến 17:28:08 (UTC+7), gồm 327 lớp: Content Service 1.605 test (1.604 xanh, 1 skip), dependency shared 206 test (203 xanh, 3 skip). Các con số là theo từng lượt; không cộng dồn các lượt vì có test chạy lặp.

Bốn test skip theo điều kiện sẵn có, không phải do thiếu Docker:

- `SupabaseStorageContractTest`: `wrongKeyIsRejectedWithoutLeakingIt`, `writesReadsSignsAndDeletesOnlyInsideTheTestBucket`, `keyIsServerSecretNotJwt`; thiếu cấu hình `STORAGE_CONTRACT_URL`, `STORAGE_CONTRACT_KEY_FILE`, `STORAGE_CONTRACT_BUCKET` cho dịch vụ thật.
- `ImportTemplateFileTest.writeTheTemplateFile`: không bật system property `writeImportTemplate`; đây là thao tác sinh tệp mẫu tùy chọn. Ba test còn lại của lớp này đã chạy và xanh.

`ContentPublicationValidationIntegrationTest` chạy đủ năm trường hợp với PostgreSQL thật, không skip. Lượt kiến trúc riêng có một test JUnit kiểm các luật của service, không sửa store đóng băng.

Lượt đầu phát hiện expectation tiếng Anh/UUID cũ và fixture xuất bản hợp lệ còn rỗng. Đã cập nhật theo contract mới. Hai lỗi integration còn lại do IDE ghi đè bytecode bằng lớp chứa lỗi biên dịch; Maven đã biên dịch lại và lượt cuối xanh, không bỏ test hay nới assertion để che lỗi.

Test hẹp cuối gồm:

| Lớp | Số test |
| --- | ---: |
| ContentAuthorizationWebMvcTest | 21 |
| ContentPackageControllerTest | 10 |
| CourseControllerTest | 16 |
| LearnerContentVisibilityTest | 6 |
| TopicControllerTest | 9 |
| ContentBusinessMessagesTest | 3 |
| CourseImportIntegrationTest | 8 |
| PublishContentPackageUseCaseTest | 42 |
| CourseImportValidatorTest | 19 |
| PoiCourseWorkbookReaderTest | 14 |
| ContentPublicationValidationIntegrationTest | 5 |

Lệnh test hẹp:

```powershell
mvn -q -pl services/content-service -am test '-Dtest=ContentAuthorizationWebMvcTest,ContentPackageControllerTest,CourseControllerTest,LearnerContentVisibilityTest,TopicControllerTest,ContentBusinessMessagesTest,CourseImportIntegrationTest,PublishContentPackageUseCaseTest,CourseImportValidatorTest,PoiCourseWorkbookReaderTest,ContentPublicationValidationIntegrationTest' -Dsurefire.failIfNoSpecifiedTests=false
```

Lệnh bộ đầy đủ và lượt kiểm tra kiến trúc riêng (đều exit 0):

```powershell
mvn -q -pl services/content-service -am test
mvn -q -pl services/content-service -am test -Dtest=ArchitectureTest -Dsurefire.failIfNoSpecifiedTests=false
```

Log/JSON của từng lượt nằm trong `target/gateway-verification/content-fixes-*.{log,json}` (gitignored). Chưa chạy frontend, CI hay triển khai.

`git diff --check` đã xanh. `graphify update .` đã hoàn thành (exit 0): 35.350 node, 137.898 cạnh, 709 cộng đồng. Thiếu `tree_sitter_sql` nên SQL không được lập chỉ mục; nhãn cộng đồng dùng tên hub, không gọi LLM.

## File thay đổi

Các đường dẫn Java dưới đây tương đối với `services/content-service/src/main/java/com/ieltspath/content/`:

- `api/controller/CourseController.java`, `TopicController.java`.
- `api/exception/GlobalExceptionHandler.java`.
- `application/usecase/ListCoursesUseCase.java`, `GetTopicTreeUseCase.java`, `GetTopicUseCase.java`, `PublishContentPackageUseCase.java`, `CourseImportUseCases.java`.
- `domain/aggregate/Question.java`.
- `domain/exception/QuestionVersionConflictException.java` (mới), `QuestionAlreadyUsedException.java`, `InvalidContentStateException.java`.
- `domain/repository/CourseRepository.java`, `TopicRepository.java`.
- `domain/service/CourseImportValidator.java`.
- `infrastructure/excel/PoiCourseWorkbookReader.java`.
- `infrastructure/persistence/adapter/CourseRepositoryAdapter.java`, `TopicRepositoryAdapter.java`.
- `infrastructure/persistence/repository/CourseJpaRepository.java`, `TopicJpaRepository.java`.

Các test dưới `services/content-service/src/test/java/com/ieltspath/content/`:

- Mới: `api/controller/LearnerContentVisibilityTest.java`, `api/exception/ContentBusinessMessagesTest.java`, `infrastructure/persistence/ContentPublicationValidationIntegrationTest.java`.
- Cập nhật: `api/controller/ContentAuthorizationWebMvcTest.java`, `ContentPackageControllerTest.java`, `CourseControllerTest.java`, `TopicControllerTest.java`.
- Cập nhật: `application/usecase/CourseImportIntegrationTest.java`, `PublishContentPackageUseCaseTest.java`.
- Cập nhật: `infrastructure/excel/PoiCourseWorkbookReaderTest.java`.
- Cập nhật: `infrastructure/persistence/KnowledgeTreeIntegrationTest.java` (fixture bổ sung phương thức repository mới, giữ cách báo phương thức không sử dụng của fixture cũ).

Tài liệu:

- `services/content-service/README.md`.
- `docs/contracts/content-package-authoring-v1.md`.
- `docs/contracts/course-import-v1.md`.
- `docs/contracts/question-publication-v1.md`.
- Báo cáo này.

Không sửa các thay đổi Knowledge Tree có sẵn trong `KnowledgeTreeController.java`, `KnowledgeTreeControllerTest.java`, `docs/contracts/knowledge-tree-v1.md`; cũng không sửa `docs/rubric-trung-tam-chot/` hoặc `test-cases/`.

Không còn câu hỏi nghiệp vụ đang mở trong phạm vi năm lỗi đã chốt. Chưa kiểm chứng bằng triển khai hoặc thao tác trên UI thật.
