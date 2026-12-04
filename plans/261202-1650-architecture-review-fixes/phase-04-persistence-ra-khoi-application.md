# Phase 04: Persistence ra khỏi application, luật ArchUnit mới

Finding: F2 (phần còn lại sau phase 3). Effort: M. Không cần duyệt trước. Làm sau phase 3.

## Context

Trên `main` @ `56627495` có 5 file ở tầng application import JDBC/JPA. Hai file của phần đánh giá AI (`AiEvaluationService`, `AiEvaluationReadService`) bị xóa ở phase 3 cùng với chức năng. `JdbcPromptActivationProvider` (infrastructure) cũng bị xóa ở đó. Còn 3 file:

| File | Dùng gì |
| --- | --- |
| `assessment/application/usecase/AttemptCreator.java` (dòng 42, 87) | `JdbcTemplate`, SQL |
| `access/application/usecase/CreditPointsWriter.java:28,75` | `EntityManager.flush()` vì service trộn JPA với JDBC |
| `content/application/usecase/SectionQuestionDraftReviewUseCase.java:34,53` | `EntityManager` |

Luật ArchUnit thứ hai hiện chỉ cấm application phụ thuộc `api`/`infrastructure` của dự án, không cấm thư viện persistence, nên các file này lọt.

`CreditPointsWriter` đang được nhánh `feat/ai-result-report` sửa (thêm hoàn point): chỉ động vào file này sau khi nhánh đó merge.

## Requirements

1. Không lớp nào ở `application` hoặc `domain` của 9 service import `org.springframework.jdbc..` hoặc `jakarta.persistence.EntityManager`.
2. Luật ArchUnit mới bắt được vi phạm mới, với store rỗng.
3. Biên transaction và SQL giữ nguyên.

## Implementation steps

1. Liệt kê lại chính xác bằng lệnh: `git grep -lE "import (org.springframework.jdbc|jakarta.persistence.EntityManager)" -- 'services/*/src/main/java'` rồi lọc đường dẫn chứa `/application/` và `/domain/`.
2. Mỗi file một PR:
   - `AttemptCreator`: port ở `assessment/application/port`, adapter JDBC ở `infrastructure/persistence/adapter`, SQL chuyển nguyên văn.
   - `CreditPointsWriter`: thay `entityManager.flush()` bằng một phương thức có tên theo ý nghĩa trên repository contract (ví dụ `ledger.saveAndFlush(entry)` hoặc `wallets.flush()`), adapter gọi `flush` bên trong. Use case không còn biết về bộ đệm JPA.
   - `SectionQuestionDraftReviewUseCase`: xác định `EntityManager` dùng để làm gì (flush, clear, lock) rồi đưa vào repository contract tương ứng.
3. Thêm luật vào `ArchitectureTest` của cả 9 service (cùng nội dung, theo cách các luật hiện có được viết):

   ```java
   noClasses().that().resideInAnyPackage("..application..", "..domain..")
       .should().dependOnClassesThat().resideInAnyPackage("org.springframework.jdbc..")
       .orShould().dependOnClassesThat().areAssignableTo(jakarta.persistence.EntityManager.class)
   ```

   Chỉ thêm khi bước 2 xong, để store không ghi nhận vi phạm nào. Cập nhật câu "sáu luật layer và pattern" trong `AGENTS.md` và `CLAUDE.md` thành bảy.
4. Chạy `ArchitectureTest` của cả 9 service; xác nhận `archunit_store` không có file mới.

## Tests

- Test hiện có của ba use case giữ xanh; `PointCreditIntegrationTest` (access) là lưới chính cho `CreditPointsWriter` vì lỗi `flush` chỉ lộ ở Testcontainers.
- `mvn -q -pl services/<name>-service -am -Dtest=ArchitectureTest -Dsurefire.failIfNoSpecifiedTests=false test` cho cả 9 service.

## Risks và rollback

- Bỏ nhầm một lần `flush` làm đổi thứ tự ghi giữa JPA và JDBC trong cùng transaction (từng gây lỗi ở access): giữ đúng vị trí `flush`, chỉ đổi nơi gọi.
- Rollback: mỗi file một PR; PR luật ArchUnit revert riêng.
