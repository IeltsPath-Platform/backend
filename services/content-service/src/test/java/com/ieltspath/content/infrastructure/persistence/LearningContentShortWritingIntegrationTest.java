package com.ieltspath.content.infrastructure.persistence;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.ieltspath.content.application.result.LessonContentResult;
import com.ieltspath.content.application.result.PackageVersionContentResult;
import com.ieltspath.content.domain.vo.LessonBlockKind;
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
 * A lesson block or package item that holds a short writing prompt reads like any other essay, and its checklist
 * carries the id of each item's knowledge point so Learning never has to look a code up.
 */
@Testcontainers(disabledWithoutDocker = true)
class LearningContentShortWritingIntegrationTest {
    @Container
    private static final PostgreSQLContainer<?> POSTGRES = new PostgreSQLContainer<>("postgres:15-alpine");
    private static final ObjectMapper JSON = new ObjectMapper();
    private static PGSimpleDataSource dataSource;

    private Connection connection;
    private JdbcTemplate sql;
    private JdbcLearningContentReader reader;
    private UUID lesson;
    private UUID topic;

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
        topic = UUID.randomUUID();
        lesson = UUID.randomUUID();
        sql.update("INSERT INTO topics(id,code,name,sort_order,course_id) SELECT ?, 'SHORT_TEST', 'Short writing', 9998, id "
                + "FROM courses WHERE code='IELTS_6_0'", topic);
        sql.update("INSERT INTO lessons(id,topic_id,code,title,sort_order,status) "
                + "VALUES (?,?,'SHORT_LESSON','Short writing',1,'PUBLISHED')", lesson, topic);
    }

    @AfterEach
    void rollback() throws Exception {
        connection.rollback();
        connection.close();
    }

    @Test
    void aLessonBlockWithAShortWritingPromptReadsAsAnEssayBlockWithResolvedChecklistIds() throws Exception {
        UUID overview = knowledgePoint("SHORT_OVERVIEW");
        UUID data = knowledgePoint("SHORT_DATA");
        UUID version = shortQuestion(overview, data);
        UUID block = UUID.randomUUID();
        sql.update("INSERT INTO lesson_blocks(id,lesson_id,sort_order,block_type) VALUES (?,?,1,'EXERCISE')", block, lesson);
        sql.update("INSERT INTO lesson_block_questions(block_id,question_version_id,sort_order) VALUES (?,?,1)",
                block, version);

        LessonContentResult.Block found = reader.publishedLesson(lesson).orElseThrow().blocks().getFirst();

        assertThat(found.blockKind()).as("the block is classified on read").isNull();
        LessonContentResult.Question question = found.questions().getFirst();
        assertThat(LessonBlockKind.classify(java.util.List.of(question.spec()))).isEqualTo(LessonBlockKind.ESSAY);
        JsonNode spec = JSON.readTree(question.answerSpecJson());
        assertThat(spec.path("task").asText()).isEqualTo("SHORT");
        assertThat(spec.path("maxWords").asInt()).isEqualTo(80);
        assertThat(spec.path("checklist").get(0).path("knowledgePointId").asText()).isEqualTo(overview.toString());
        assertThat(spec.path("checklist").get(1).path("knowledgePointId").asText()).isEqualTo(data.toString());
        assertThat(spec.path("checklist").get(2).has("knowledgePointId"))
                .as("a code that is not one of the question's own points gets no id").isFalse();
    }

    @Test
    void aPackageItemWithAShortWritingPromptCarriesResolvedChecklistIds() throws Exception {
        UUID overview = knowledgePoint("SHORT_PKG_OVERVIEW");
        UUID data = knowledgePoint("SHORT_PKG_DATA");
        UUID version = shortQuestion(overview, data);
        UUID packageVersion = publishedPackageWith(version);

        PackageVersionContentResult.Item item = reader.publishedPackageVersion(packageVersion).orElseThrow()
                .sections().getFirst().items().getFirst();

        JsonNode checklist = JSON.readTree(item.answerSpecJson()).path("checklist");
        assertThat(checklist.get(0).path("knowledgePointId").asText()).isEqualTo(overview.toString());
        assertThat(checklist.get(1).path("knowledgePointId").asText()).isEqualTo(data.toString());
    }

    @Test
    void anOrdinaryEssaySpecIsReturnedAsStored() throws Exception {
        UUID question = UUID.randomUUID();
        UUID version = UUID.randomUUID();
        sql.update("INSERT INTO questions(id,code,question_type,skill,status,purpose) "
                + "VALUES (?,'Q-' || replace(?::text,'-',''),'ESSAY','WRITING','PUBLISHED','LEARNING')", question, question);
        sql.update("INSERT INTO question_versions(id,question_id,version_number,stem,answer_spec,status) "
                        + "VALUES (?,?,1,'Write an essay',?::jsonb,'PUBLISHED')", version, question,
                "{\"type\":\"ESSAY\",\"task\":\"TASK_2\",\"passBand\":5.5}");
        UUID block = UUID.randomUUID();
        sql.update("INSERT INTO lesson_blocks(id,lesson_id,sort_order,block_type) VALUES (?,?,1,'EXERCISE')", block, lesson);
        sql.update("INSERT INTO lesson_block_questions(block_id,question_version_id,sort_order) VALUES (?,?,1)",
                block, version);

        var found = reader.publishedLesson(lesson).orElseThrow().blocks().getFirst().questions().getFirst();

        JsonNode spec = JSON.readTree(found.answerSpecJson());
        assertThat(spec.path("task").asText()).isEqualTo("TASK_2");
        assertThat(spec.has("checklist")).isFalse();
    }

    private UUID knowledgePoint(String code) {
        UUID id = UUID.randomUUID();
        sql.update("INSERT INTO knowledge_points(id,topic_id,code,name,kind,learning_type,skill) "
                + "VALUES (?,?,?,?,'STRATEGY','PROCEDURE','WRITING')", id, topic, code, code);
        return id;
    }

    /** A published short writing prompt mapped to both points; its third checklist item names a foreign code. */
    private UUID shortQuestion(UUID overview, UUID data) {
        UUID question = UUID.randomUUID();
        UUID version = UUID.randomUUID();
        sql.update("INSERT INTO questions(id,code,question_type,skill,status,purpose) "
                + "VALUES (?,'Q-' || replace(?::text,'-',''),'ESSAY','WRITING','PUBLISHED','LEARNING')", question, question);
        String overviewCode = sql.queryForObject("SELECT code FROM knowledge_points WHERE id = ?", String.class, overview);
        String dataCode = sql.queryForObject("SELECT code FROM knowledge_points WHERE id = ?", String.class, data);
        String spec = "{\"type\":\"ESSAY\",\"task\":\"SHORT\",\"format\":\"PARAGRAPH\",\"minWords\":20,\"maxWords\":80,"
                + "\"checklist\":[{\"code\":\"OV\",\"knowledgePointCode\":\"" + overviewCode + "\",\"criterion\":\"Overview\"},"
                + "{\"code\":\"DT\",\"knowledgePointCode\":\"" + dataCode + "\",\"criterion\":\"Data\"},"
                + "{\"code\":\"XX\",\"knowledgePointCode\":\"NOT_ON_THIS_QUESTION\",\"criterion\":\"Foreign\"}]}";
        sql.update("INSERT INTO question_versions(id,question_id,version_number,stem,answer_spec,status) "
                + "VALUES (?,?,1,'Describe the chart',?::jsonb,'PUBLISHED')", version, question, spec);
        sql.update("INSERT INTO question_knowledge_points(question_version_id,knowledge_point_id) VALUES (?,?)",
                version, overview);
        sql.update("INSERT INTO question_knowledge_points(question_version_id,knowledge_point_id) VALUES (?,?)",
                version, data);
        return version;
    }

    private UUID publishedPackageWith(UUID questionVersion) {
        UUID packageId = UUID.randomUUID();
        UUID versionId = UUID.randomUUID();
        UUID sectionId = UUID.randomUUID();
        sql.update("INSERT INTO content_packages(id,code,title,package_type,status,lesson_id) "
                + "VALUES (?,?,?,'PRACTICE_SET','PUBLISHED',?)", packageId, "SHORT-" + packageId, "Short writing", lesson);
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
