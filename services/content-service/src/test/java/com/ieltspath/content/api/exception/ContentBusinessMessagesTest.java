package com.ieltspath.content.api.exception;

import com.ieltspath.content.api.dto.response.CourseImportResponses;
import com.ieltspath.content.api.exception.GlobalExceptionHandler;
import com.ieltspath.content.application.usecase.CourseImportUseCases;
import com.ieltspath.content.domain.exception.QuestionAlreadyUsedException;
import com.ieltspath.content.domain.service.CourseImportValidator;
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

    @Test void importResponseUsesVietnameseCellAndReferenceErrors() {
        var model = new CourseImportModel("1", Map.of(
            "Course", List.of(new CourseImportModel.Row(3, Map.of("code", "C1", "bandLevel", "6.5"))),
            "Lessons", List.of(new CourseImportModel.Row(3, Map.of("code", "L1", "topicCode", "ABSENT",
                "title", "Bài học", "sortOrder", "1")))));
        var validation = CourseImportValidator.validate(model, new ImportCatalogFacts(Map.of(), Set.of(), Set.of(), Set.of()));
        var response = CourseImportResponses.Report.from(new CourseImportUseCases.Report(validation.errors(),
            List.of(), validation.summary(), null));
        assertThat(response.errors()).anySatisfy(issue -> {
            assertThat(issue.code()).isEqualTo("REQUIRED");
            assertThat(issue.message()).isEqualTo("Ô này không được để trống.");
        });
        assertThat(response.errors()).anySatisfy(issue -> {
            assertThat(issue.code()).isEqualTo("UNKNOWN_REFERENCE");
            assertThat(issue.message()).contains("Mã chủ đề");
            assertThat(issue.message().chars().anyMatch(c -> c > 127)).isTrue();
        });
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
