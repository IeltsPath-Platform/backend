package com.ieltspath.content.api.exception;

import com.ieltspath.content.api.exception.GlobalExceptionHandler;
import com.ieltspath.content.domain.exception.QuestionAlreadyUsedException;
import com.ieltspath.content.domain.vo.*;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletRequest;
import java.util.*;
import static org.assertj.core.api.Assertions.*;

class ContentBusinessMessagesTest {
    @Test void otherDatabaseConstraintsAreNotReportedAsDuplicateQuestionVersions() {
        var constraint = new org.hibernate.exception.ConstraintViolationException("Không thể lưu dữ liệu",
                new java.sql.SQLException("constraint failure", "23505"), "another_constraint");
        var response = new GlobalExceptionHandler().handleDataIntegrityViolation(
                new org.springframework.dao.DataIntegrityViolationException("Không thể lưu dữ liệu", constraint),
                new MockHttpServletRequest("POST", "/api/content/questions/versions"));
        assertThat(response.getStatusCode().value()).isEqualTo(500);
        assertThat(response.getBody().message()).isEqualTo("Hệ thống gặp lỗi, vui lòng thử lại sau");
    }

    @Test void ownershipConflictPlacesIdentifiersOnlyInDetails() {
        var id = UUID.randomUUID();
        var exception = new QuestionAlreadyUsedException(List.of(new QuestionUsageConflict(
            id, QuestionUsageConflict.OwnerType.LESSON, "L1")));
        var response = new GlobalExceptionHandler().handleQuestionAlreadyUsed(exception,
            new MockHttpServletRequest("POST", "/api/content/packages/publish"));
        assertThat(response.getStatusCode().value()).isEqualTo(422);
        assertThat(response.getBody().message()).doesNotContain(id.toString(), "LESSON L1").contains("Vui lòng chọn câu hỏi khác");
        assertThat(response.getBody().details()).containsEntry("code", "QUESTION_ALREADY_USED").containsEntry("conflicts", exception.getConflicts());
    }
}
