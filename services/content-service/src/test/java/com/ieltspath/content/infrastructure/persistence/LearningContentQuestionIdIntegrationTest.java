package com.ieltspath.content.infrastructure.persistence;

import com.ieltspath.content.application.result.LessonContentResult;
import com.ieltspath.content.application.result.PackageVersionContentResult;
import com.ieltspath.content.infrastructure.persistence.adapter.JdbcLearningContentReader;
import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.postgresql.ds.PGSimpleDataSource;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.jdbc.datasource.SingleConnectionDataSource;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

import java.sql.Connection;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * The reader tells a consumer which question an essay prompt belongs to, so that a later version of the same question
 * is recognised as the same prompt.
 */
@Testcontainers(disabledWithoutDocker = true)
class LearningContentQuestionIdIntegrationTest {
    @Container
    private static final PostgreSQLContainer<?> POSTGRES = new PostgreSQLContainer<>("postgres:15-alpine");
    private static PGSimpleDataSource dataSource;

    private Connection connection;
    private JdbcTemplate sql;
    private JdbcLearningContentReader reader;
    private UUID lesson;

    @BeforeAll
    static void migrate() {
        dataSource = new PGSimpleDataSource();
        dataSource.setURL(POSTGRES.getJdbcUrl());
        dataSource.setUser(POSTGRES.getUsername());
        dataSource.setPassword(POSTGRES.getPassword());
        Flyway.configure().dataSource(dataSource).locations("classpath:db/migration").load().migrate();
    }

    @BeforeEach
    void begin() throws Exception {
        connection = dataSource.getConnection();
        connection.setAutoCommit(false);
        var isolated = new SingleConnectionDataSource(connection, true);
        sql = new JdbcTemplate(isolated);
        reader = new JdbcLearningContentReader(new NamedParameterJdbcTemplate(isolated));
        UUID topic = UUID.randomUUID();
        lesson = UUID.randomUUID();
        sql.update("INSERT INTO topics(id,code,name,sort_order,course_id) SELECT ?, 'QID_TEST', 'Question ids', 9999, id "
                + "FROM courses WHERE code='IELTS_6_0'", topic);
        sql.update("INSERT INTO lessons(id,topic_id,code,title,sort_order,status) "
                + "VALUES (?,?,'QID_LESSON','Question ids',1,'PUBLISHED')", lesson, topic);
    }

    @AfterEach
    void rollback() throws Exception {
        connection.rollback();
        connection.close();
    }

    @Test
    void anEssayQuestionOfALessonBlockCarriesTheQuestionIdAndNotJustItsVersion() {
        UUID question = UUID.randomUUID();
        UUID version = UUID.randomUUID();
        UUID block = UUID.randomUUID();
        essayQuestion(question, version);
        sql.update("INSERT INTO lesson_blocks(id,lesson_id,sort_order,block_type) VALUES (?,?,1,'EXERCISE')", block, lesson);
        sql.update("INSERT INTO lesson_block_questions(block_id,question_version_id,sort_order) VALUES (?,?,1)",
                block, version);

        LessonContentResult.Question found = reader.publishedLesson(lesson).orElseThrow().blocks().getFirst()
                .questions().getFirst();

        assertThat(found.questionVersionId()).isEqualTo(version);
        assertThat(found.questionId()).isEqualTo(question);
    }

    @Test
    void anEssayItemOfAPackageCarriesTheQuestionId() {
        UUID question = UUID.randomUUID();
        UUID version = UUID.randomUUID();
        essayQuestion(question, version);
        UUID packageVersion = publishedPackageWith(version);

        PackageVersionContentResult.Item found = reader.publishedPackageVersion(packageVersion).orElseThrow()
                .sections().getFirst().items().getFirst();

        assertThat(found.questionVersionId()).isEqualTo(version);
        assertThat(found.questionId()).isEqualTo(question);
    }

    @Test
    void twoVersionsOfOneQuestionShareTheQuestionId() {
        UUID question = UUID.randomUUID();
        UUID first = UUID.randomUUID();
        UUID second = UUID.randomUUID();
        essayQuestion(question, first);
        sql.update("INSERT INTO question_versions(id,question_id,version_number,stem,answer_spec,status) "
                        + "VALUES (?,?,2,'Rewritten prompt',?::jsonb,'PUBLISHED')", second, question,
                "{\"type\":\"ESSAY\",\"task\":\"TASK_2\",\"passBand\":5.5}");

        var items = reader.publishedPackageVersion(publishedPackageWith(first)).orElseThrow().sections().getFirst().items();
        var rewritten = reader.publishedPackageVersion(publishedPackageWith(second)).orElseThrow().sections().getFirst()
                .items();

        assertThat(items.getFirst().questionId()).isEqualTo(rewritten.getFirst().questionId()).isEqualTo(question);
        assertThat(items.getFirst().questionVersionId()).isNotEqualTo(rewritten.getFirst().questionVersionId());
    }

    private void essayQuestion(UUID question, UUID version) {
        sql.update("INSERT INTO questions(id,code,question_type,skill,status,purpose) "
                + "VALUES (?,'Q-' || replace(?::text,'-',''),'ESSAY','WRITING','PUBLISHED','LEARNING')", question, question);
        sql.update("INSERT INTO question_versions(id,question_id,version_number,stem,answer_spec,status) "
                        + "VALUES (?,?,1,'Write an essay',?::jsonb,'PUBLISHED')", version, question,
                "{\"type\":\"ESSAY\",\"task\":\"TASK_2\",\"passBand\":5.5}");
    }

    private UUID publishedPackageWith(UUID questionVersion) {
        UUID packageId = UUID.randomUUID();
        UUID versionId = UUID.randomUUID();
        UUID sectionId = UUID.randomUUID();
        sql.update("INSERT INTO content_packages(id,code,title,package_type,status,lesson_id) "
                        + "VALUES (?,?,?,'PRACTICE_SET','PUBLISHED',?)", packageId, "QID-" + packageId, "Question ids", lesson);
        sql.update("INSERT INTO content_package_versions(id,package_id,version_number,status) VALUES (?,?,1,'PUBLISHED')",
                versionId, packageId);
        sql.update("UPDATE content_packages SET current_published_version_id=? WHERE id=?", versionId, packageId);
        sql.update("INSERT INTO content_sections(id,package_version_id,title,sort_order) VALUES (?,?,'Practice',1)",
                sectionId, versionId);
        sql.update("INSERT INTO section_questions(section_id,question_version_id,sort_order) VALUES (?,?,1)",
                sectionId, questionVersion);
        return versionId;
    }
}
