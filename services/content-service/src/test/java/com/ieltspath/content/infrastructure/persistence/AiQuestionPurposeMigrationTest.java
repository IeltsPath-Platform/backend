package com.ieltspath.content.infrastructure.persistence;

import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.postgresql.ds.PGSimpleDataSource;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

import java.util.Map;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

@Testcontainers(disabledWithoutDocker = true)
class AiQuestionPurposeMigrationTest {
    @Container
    private static final PostgreSQLContainer<?> POSTGRES = new PostgreSQLContainer<>("postgres:15-alpine");
    private static NamedParameterJdbcTemplate jdbc;

    private static UUID topicTestQuestion;
    private static UUID courseTestQuestion;
    private static UUID detachedTopicTestQuestion;
    private static UUID mockTestQuestion;
    private static UUID handWrittenQuestion;
    private static UUID movedToMockTestQuestion;
    private static UUID alreadyCorrectQuestion;

    @BeforeAll
    static void migrate() {
        var source = new PGSimpleDataSource();
        source.setURL(POSTGRES.getJdbcUrl());
        source.setUser(POSTGRES.getUsername());
        source.setPassword(POSTGRES.getPassword());
        Flyway.configure().dataSource(source).locations("classpath:db/migration").target("172").load().migrate();
        jdbc = new NamedParameterJdbcTemplate(source);

        UUID topicDraft = draft("TOPIC_TEST");
        UUID courseDraft = draft("COURSE_TEST");
        UUID mockDraft = draft("EXAM");
        UUID practiceDraft = draft("PRACTICE");
        UUID mockSection = mockTestSection();

        topicTestQuestion = question("EXAM", "ai-" + topicDraft + "-" + UUID.randomUUID());
        courseTestQuestion = question("EXAM", "ai-" + courseDraft + "-" + UUID.randomUUID());
        detachedTopicTestQuestion = question("EXAM", "ai-" + topicDraft + "-" + UUID.randomUUID());
        mockTestQuestion = question("EXAM", "ai-" + mockDraft + "-" + UUID.randomUUID());
        handWrittenQuestion = question("EXAM", null);
        movedToMockTestQuestion = question("EXAM", "ai-" + topicDraft + "-" + UUID.randomUUID());
        alreadyCorrectQuestion = question("LEARNING", "ai-" + practiceDraft + "-" + UUID.randomUUID());
        place(mockTestQuestion, mockSection);
        place(movedToMockTestQuestion, mockSection);

        Flyway.configure().dataSource(source).locations("classpath:db/migration").target("176").load().migrate();
    }

    @Test
    void questionsAiMadeForTopicAndCourseTestsBecomeLearningQuestions() {
        assertThat(purposeOf(topicTestQuestion)).isEqualTo("LEARNING");
        assertThat(purposeOf(courseTestQuestion)).isEqualTo("LEARNING");
    }

    @Test
    void aQuestionTheAuthorAlreadyRemovedFromTheTestIsFixedToo() {
        assertThat(purposeOf(detachedTopicTestQuestion)).isEqualTo("LEARNING");
    }

    @Test
    void leavesMockTestQuestionsAndHandWrittenQuestionsAlone() {
        assertThat(purposeOf(mockTestQuestion)).isEqualTo("EXAM");
        assertThat(purposeOf(handWrittenQuestion)).isEqualTo("EXAM");
        assertThat(purposeOf(alreadyCorrectQuestion)).isEqualTo("LEARNING");
    }

    @Test
    void leavesAQuestionAloneOnceAnAuthorPlacedItInAMockTest() {
        assertThat(purposeOf(movedToMockTestQuestion)).isEqualTo("EXAM");
    }

    private static String purposeOf(UUID questionId) {
        return jdbc.queryForObject("SELECT purpose FROM questions WHERE id = :id", Map.of("id", questionId), String.class);
    }

    private static UUID draft(String purpose) {
        UUID id = UUID.randomUUID();
        jdbc.update("INSERT INTO ai_drafts (id, kind, status, requested_by, request) VALUES (:id, 'SECTION_QUESTIONS', "
                + "'APPROVED', :author, CAST(:request AS JSONB))", Map.of("id", id, "author", UUID.randomUUID(),
                "request", "{\"purpose\":\"" + purpose + "\"}"));
        return id;
    }

    private static UUID question(String purpose, String importRef) {
        UUID id = UUID.randomUUID();
        jdbc.update("INSERT INTO questions (id, code, question_type, skill, purpose, import_ref) VALUES (:id, :code, "
                + "'MULTIPLE_CHOICE', 'READING', :purpose, :ref)", new org.springframework.jdbc.core.namedparam.MapSqlParameterSource()
                .addValue("id", id).addValue("code", "Q-" + id).addValue("purpose", purpose).addValue("ref", importRef));
        jdbc.update("INSERT INTO question_versions (id, question_id, version_number, stem) VALUES (:version, :id, 1, 'Stem')",
                Map.of("version", UUID.randomUUID(), "id", id));
        return id;
    }

    private static UUID mockTestSection() {
        UUID packageId = UUID.randomUUID();
        UUID versionId = UUID.randomUUID();
        UUID sectionId = UUID.randomUUID();
        jdbc.update("INSERT INTO content_packages (id, code, title, package_type) VALUES (:id, 'MOCK-MIGRATION', 'Mock', 'MOCK_TEST')",
                Map.of("id", packageId));
        jdbc.update("INSERT INTO content_package_versions (id, package_id, version_number) VALUES (:id, :package, 1)",
                Map.of("id", versionId, "package", packageId));
        jdbc.update("INSERT INTO content_sections (id, package_version_id, title, skill, sort_order) "
                + "VALUES (:id, :version, 'Reading', 'READING', 1)", Map.of("id", sectionId, "version", versionId));
        return sectionId;
    }

    private static void place(UUID questionId, UUID sectionId) {
        jdbc.update("INSERT INTO section_questions (id, section_id, question_version_id, sort_order) "
                + "SELECT :id, :section, v.id, (SELECT COALESCE(MAX(sort_order), 0) + 1 FROM section_questions "
                + "WHERE section_id = :section) FROM question_versions v WHERE v.question_id = :question",
                Map.of("id", UUID.randomUUID(), "section", sectionId, "question", questionId));
    }
}
