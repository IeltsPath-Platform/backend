package com.ieltspath.content.infrastructure.persistence;

import com.ieltspath.content.api.exception.GlobalExceptionHandler;
import com.ieltspath.content.application.command.*;
import com.ieltspath.content.application.port.QuestionImageWriter;
import com.ieltspath.content.application.usecase.AddQuestionVersionUseCase;
import com.ieltspath.content.application.usecase.PublishContentPackageUseCase;
import com.ieltspath.content.domain.aggregate.*;
import com.ieltspath.content.domain.entity.ContentPackageVersion;
import com.ieltspath.content.domain.repository.*;
import com.ieltspath.content.domain.vo.*;
import com.ieltspath.content.infrastructure.persistence.adapter.*;
import com.ieltspath.content.infrastructure.persistence.mapper.*;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.jdbc.AutoConfigureTestDatabase;
import org.springframework.boot.test.autoconfigure.orm.jpa.DataJpaTest;
import org.springframework.context.annotation.Import;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import java.util.*;
import static org.assertj.core.api.Assertions.*;

@DataJpaTest(properties={"spring.cloud.config.enabled=false", "spring.jpa.hibernate.ddl-auto=none",
    "spring.jpa.show-sql=false"})
@AutoConfigureTestDatabase(replace=AutoConfigureTestDatabase.Replace.NONE)
@Import({AddQuestionVersionUseCase.class, QuestionRepositoryAdapter.class, QuestionPersistenceMapper.class,
    PublishContentPackageUseCase.class, ContentPackageRepositoryAdapter.class, ContentPackagePersistenceMapper.class,
    JdbcLearningContentReader.class, TopicRepositoryAdapter.class, TopicPersistenceMapper.class,
    CourseRepositoryAdapter.class, CoursePersistenceMapperImpl.class, ContentPublicationValidationIntegrationTest.Beans.class})
@Transactional(propagation=Propagation.NOT_SUPPORTED)
@Testcontainers
class ContentPublicationValidationIntegrationTest {
    @org.springframework.boot.test.context.TestConfiguration
    static class Beans {
        @org.springframework.context.annotation.Bean
        com.fasterxml.jackson.databind.ObjectMapper objectMapper() {
            return new com.fasterxml.jackson.databind.ObjectMapper();
        }
    }
    @Container static final PostgreSQLContainer<?> DB = new PostgreSQLContainer<>("postgres:15-alpine");
    @DynamicPropertySource static void database(DynamicPropertyRegistry properties) {
        properties.add("spring.datasource.url", DB::getJdbcUrl);
        properties.add("spring.datasource.username", DB::getUsername);
        properties.add("spring.datasource.password", DB::getPassword);
        properties.add("spring.datasource.driver-class-name", () -> "org.postgresql.Driver");
    }
    @Autowired AddQuestionVersionUseCase addVersion;
    @Autowired QuestionRepository questions;
    @Autowired ContentPackageRepository packages;
    @Autowired PublishContentPackageUseCase publish;
    @Autowired JdbcLearningContentReader reader;
    @Autowired PlatformTransactionManager tx;
    @Autowired JdbcTemplate jdbc;
    @Autowired TopicRepository topics;
    @Autowired CourseRepository courses;
    @MockitoBean ErrorTypeRepository errorTypes;
    @MockitoBean QuestionImageWriter images;

    @Test void repeatedQuestionVersionReturnsConflictWithoutAnotherRow() {
        var question = Question.create(QuestionType.FILL_IN_BLANK, Skill.READING, null);
        question.assignCode("CHECK_" + UUID.randomUUID().toString().replace("-", ""));
        new TransactionTemplate(tx).execute(status -> questions.save(question));
        var command = new AddQuestionVersionCommand(question.getId(), 1, "A sample question", List.of(),
            "{\"type\":\"FILL\",\"accepted\":[\"answer\"]}", null, null, QuestionDifficulty.EASY, List.of());
        addVersion.execute(command);
        var failure = catchThrowable(() -> addVersion.execute(command));
        assertThat(failure).isInstanceOf(com.ieltspath.content.domain.exception.QuestionVersionConflictException.class);
        var response = new GlobalExceptionHandler().handleQuestionVersionConflict(
            (com.ieltspath.content.domain.exception.QuestionVersionConflictException) failure, new MockHttpServletRequest("POST", "/api/content/questions/versions"));
        assertThat(response.getStatusCode().value()).isEqualTo(409);
        assertThat(jdbc.queryForObject("SELECT count(*) FROM question_versions WHERE question_id = ?",
            Integer.class, question.getId())).isEqualTo(1);
    }

    @org.junit.jupiter.params.ParameterizedTest
    @org.junit.jupiter.params.provider.ValueSource(booleans = {false, true})
    void emptyPracticePackageCannotPublishOrPassScheduledValidation(boolean withSection) {
        var pkg = ContentPackage.create("CHECK_" + UUID.randomUUID().toString().replace("-", ""),
            "Bộ luyện tập trống", PackageType.PRACTICE_SET, null);
        var version = ContentPackageVersion.create(pkg.getId(), 1, "{}");
        if (withSection) {
            version.addSection(com.ieltspath.content.domain.entity.ContentSection.create(version.getId(),
                    "Phần chưa có câu hỏi", Skill.READING, 1, null, null));
        }
        pkg.addVersion(version);
        new TransactionTemplate(tx).execute(status -> packages.save(pkg));
        assertThatThrownBy(() -> publish.execute(new PublishContentPackageCommand(pkg.getId(), version.getId(), UUID.randomUUID())))
            .hasFieldOrPropertyWithValue("code", "EMPTY_PRACTICE_SET");
        assertThatThrownBy(() -> publish.validateForPublish(pkg.getId(), version.getId()))
            .hasFieldOrPropertyWithValue("code", "EMPTY_PRACTICE_SET");
        var response = new GlobalExceptionHandler().handleBadRequestException(
                com.ieltspath.content.domain.exception.InvalidContentStateException.emptyPracticeSet(),
                new MockHttpServletRequest("POST", "/api/content/packages/publish"));
        assertThat(response.getStatusCode().value()).isEqualTo(400);
        assertThat(response.getBody().details()).containsEntry("code", "EMPTY_PRACTICE_SET");
        assertThat(jdbc.queryForObject("SELECT status FROM content_package_versions WHERE id = ?",
            String.class, version.getId())).isEqualTo("DRAFT");
        assertThat(reader.publishedPackageVersion(version.getId())).isEmpty();
    }

    @Test void databaseUniquenessConflictAtCommitAlsoReturnsConflict() {
        var question = Question.create(QuestionType.FILL_IN_BLANK, Skill.READING, null);
        question.assignCode("CHECK_" + UUID.randomUUID().toString().replace("-", ""));
        new TransactionTemplate(tx).execute(status -> questions.save(question));
        addVersion.execute(new AddQuestionVersionCommand(question.getId(), 1, "Câu hỏi mẫu", List.of(),
                "{\"type\":\"FILL\",\"accepted\":[\"answer\"]}", null, null, QuestionDifficulty.EASY, List.of()));
        var failure = catchThrowable(() -> new TransactionTemplate(tx).execute(status -> {
            var entity = new com.ieltspath.content.infrastructure.persistence.entity.QuestionVersionJpaEntity();
            entity.setId(UUID.randomUUID());
            entity.setQuestionId(question.getId());
            entity.setVersionNumber(1);
            entity.setStem("Câu hỏi mẫu");
            entity.setAnswerSpec("{}");
            entity.setSchemaVersion(1);
            entity.setStatus(PublicationStatus.DRAFT);
            entityManager.persist(entity);
            return null;
        }));
        assertThat(failure).isInstanceOf(DataIntegrityViolationException.class).hasStackTraceContaining("uq_question_versions");
        var response = new GlobalExceptionHandler().handleDataIntegrityViolation((DataIntegrityViolationException) failure,
                new MockHttpServletRequest("POST", "/api/content/questions/versions"));
        assertThat(response.getStatusCode().value()).isEqualTo(409);
        assertThat(response.getBody().details()).containsEntry("code", "QUESTION_VERSION_CONFLICT");
        assertThat(jdbc.queryForObject("SELECT count(*) FROM question_versions WHERE question_id = ?",
                Integer.class, question.getId())).isEqualTo(1);
    }

    @Autowired jakarta.persistence.EntityManager entityManager;

    @Test void learnerQueriesExcludeInactiveCoursesAndTopicsWithHiddenAncestors() {
        UUID openCourse = course("ACTIVE");
        UUID closedCourse = course("INACTIVE");
        UUID open = topic(null, openCourse, "ACTIVE");
        UUID visibleChild = topic(open, openCourse, "ACTIVE");
        UUID closed = topic(null, openCourse, "INACTIVE");
        UUID hiddenChild = topic(closed, openCourse, "ACTIVE");
        UUID closedCourseTopic = topic(null, closedCourse, "ACTIVE");
        UUID hiddenGrandchild = topic(closedCourseTopic, openCourse, "ACTIVE");
        UUID standalone = topic(null, null, "ACTIVE");
        assertThat(courses.findActiveOrderByBandLevel()).extracting(Course::getId).contains(openCourse).doesNotContain(closedCourse);
        assertThat(courses.findAllOrderByBandLevel()).extracting(Course::getId).contains(openCourse, closedCourse);
        assertThat(topics.findAllVisibleToLearners()).extracting(com.ieltspath.content.domain.aggregate.Topic::getId)
                .contains(open, visibleChild, standalone).doesNotContain(closed, hiddenChild, closedCourseTopic, hiddenGrandchild);
        for (UUID id : List.of(closed, hiddenChild, closedCourseTopic, hiddenGrandchild)) {
            assertThat(topics.findVisibleToLearnersById(id)).isEmpty();
            assertThat(topics.findById(id)).isPresent();
        }
        assertThat(topics.findVisibleToLearnersById(visibleChild)).isPresent();
        assertThat(topics.findVisibleToLearnersById(standalone)).isPresent();
    }

    private UUID course(String status) {
        UUID id = UUID.randomUUID();
        var band = jdbc.queryForObject("SELECT n / 2.0 FROM generate_series(0,18) n "
                + "WHERE NOT EXISTS (SELECT 1 FROM courses WHERE band_level = n / 2.0) ORDER BY n LIMIT 1", java.math.BigDecimal.class);
        jdbc.update("INSERT INTO courses(id,code,name,band_level,status) VALUES(?,?,?,?,?)", id, "C_" + id,
                "Khóa học", band, status);
        return id;
    }

    private UUID topic(UUID parent, UUID course, String status) {
        UUID id = UUID.randomUUID();
        int position = jdbc.queryForObject("SELECT COALESCE(MAX(sort_order),0)+1 FROM topics", Integer.class);
        jdbc.update("INSERT INTO topics(id,parent_topic_id,course_id,code,name,sort_order,status,skill) VALUES(?,?,?,?,?,?,?,'READING')",
                id, parent, course, "T_" + id, "Chủ đề", position, status);
        return id;
    }
}
