package com.ieltspath.content.infrastructure.persistence;

import com.ieltspath.content.application.port.SectionKnowledgePointReader;
import com.ieltspath.content.domain.vo.Skill;
import com.ieltspath.content.infrastructure.persistence.adapter.JdbcSectionKnowledgePointReader;
import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.postgresql.ds.PGSimpleDataSource;
import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

import java.util.Map;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

/** Which knowledge points a question of a test may be linked to, for each kind of test. */
@Testcontainers(disabledWithoutDocker = true)
class JdbcSectionKnowledgePointReaderIntegrationTest {
    @Container
    private static final PostgreSQLContainer<?> POSTGRES = new PostgreSQLContainer<>("postgres:15-alpine");
    private static NamedParameterJdbcTemplate jdbc;
    private static JdbcSectionKnowledgePointReader reader;

    private static UUID course;
    private static UUID topic;
    private static UUID otherTopic;
    private static UUID outsideTopic;
    private static UUID lesson;
    private static UUID inTopic;
    private static UUID inTopicAndLesson;
    private static UUID inOtherTopicOfCourse;
    private static UUID inOutsideTopic;
    private static UUID everySkill;
    private static UUID inactive;
    private static UUID otherSkill;
    private static UUID trap;

    @BeforeAll
    static void migrateAndSeed() {
        var source = new PGSimpleDataSource();
        source.setURL(POSTGRES.getJdbcUrl());
        source.setUser(POSTGRES.getUsername());
        source.setPassword(POSTGRES.getPassword());
        Flyway.configure().dataSource(source).locations("classpath:db/migration").load().migrate();
        jdbc = new NamedParameterJdbcTemplate(source);
        reader = new JdbcSectionKnowledgePointReader(jdbc);

        course = jdbc.queryForObject("SELECT id FROM courses ORDER BY code LIMIT 1", Map.of(), UUID.class);
        topic = topic("TST-A", course);
        otherTopic = topic("TST-B", course);
        outsideTopic = topic("TST-C", null);
        inTopic = point(topic, "TST_IN_TOPIC", "READING", "ACTIVE");
        inTopicAndLesson = point(topic, "TST_IN_LESSON", "READING", "ACTIVE");
        inOtherTopicOfCourse = point(otherTopic, "TST_IN_COURSE", "READING", "ACTIVE");
        inOutsideTopic = point(outsideTopic, "TST_OUTSIDE", "READING", "ACTIVE");
        everySkill = point(topic, "TST_EVERY_SKILL", "ALL", "ACTIVE");
        inactive = point(topic, "TST_INACTIVE", "READING", "INACTIVE");
        otherSkill = point(topic, "TST_WRITING", "WRITING", "ACTIVE");
        trap = point(topic, "TST_TRAP", "READING", "ACTIVE");
        jdbc.update("INSERT INTO error_types (code, name, category, severity, fix_hint, status, trap_knowledge_point_id) "
                + "VALUES ('TST_TRAP_CODE', 'A trap', 'READING_STRATEGY', 1, 'Hint', 'ACTIVE', :trap)", Map.of("trap", trap));

        lesson = UUID.randomUUID();
        jdbc.update("INSERT INTO lessons (id, topic_id, code, title, sort_order, status) VALUES (:id, :topic, 'TST-LESSON', 'Lesson', 97, 'DRAFT')",
                Map.of("id", lesson, "topic", topic));
        jdbc.update("INSERT INTO lesson_knowledge_points (lesson_id, knowledge_point_id) VALUES (:lesson, :point)",
                Map.of("lesson", lesson, "point", inTopicAndLesson));
    }

    private static UUID topic(String code, UUID courseId) {
        UUID id = UUID.randomUUID();
        jdbc.update("INSERT INTO topics (id, code, name, sort_order, status, skill, course_id) VALUES (:id, :code, :code, 9000, 'ACTIVE', 'READING', :course)",
                new MapSqlParameterSource("id", id).addValue("code", code).addValue("course", courseId));
        return id;
    }

    private static UUID point(UUID topicId, String code, String skill, String status) {
        UUID id = UUID.randomUUID();
        jdbc.update("INSERT INTO knowledge_points (id, topic_id, code, name, kind, learning_type, skill, status) "
                + "VALUES (:id, :topic, :code, :code, 'STRATEGY', 'PROCEDURE', :skill, :status)",
                Map.of("id", id, "topic", topicId, "code", code, "skill", skill, "status", status));
        return id;
    }

    private static UUID pkg(String type, UUID topicId, UUID courseId, UUID lessonId) {
        UUID id = UUID.randomUUID();
        jdbc.update("INSERT INTO content_packages (id, code, title, package_type, topic_id, course_id, lesson_id) "
                + "VALUES (:id, :code, 'Test', :type, :topic, :course, :lesson)", new MapSqlParameterSource("id", id)
                .addValue("code", "P-" + id).addValue("type", type).addValue("topic", topicId).addValue("course", courseId).addValue("lesson", lessonId));
        return id;
    }

    private static java.util.List<UUID> idsFor(UUID packageId) {
        return reader.eligible(packageId, Skill.READING).stream().map(SectionKnowledgePointReader.Point::id).toList();
    }

    @Test
    void aTopicTestOffersTheReadingPointsOfItsTopicAndThoseThatServeEverySkill() {
        assertThat(idsFor(pkg("TOPIC_TEST", topic, null, null)))
                .containsExactlyInAnyOrder(inTopic, inTopicAndLesson, everySkill);
    }

    @Test
    void aCourseTestOffersThePointsOfEveryTopicOfTheCourse() {
        assertThat(idsFor(pkg("COURSE_TEST", null, course, null))).contains(inTopic, inTopicAndLesson, inOtherTopicOfCourse, everySkill)
                .doesNotContain(inOutsideTopic);
    }

    @Test
    void aPracticeSetOfALessonOffersThePointsOfThatLesson() {
        assertThat(idsFor(pkg("PRACTICE_SET", null, null, lesson))).containsExactly(inTopicAndLesson);
    }

    @Test
    void anyOtherTestOffersTheWholeSkill() {
        assertThat(idsFor(pkg("MOCK_TEST", null, null, null))).contains(inTopic, inOtherTopicOfCourse, inOutsideTopic, everySkill);
        assertThat(idsFor(pkg("PRACTICE_SET", null, null, null))).contains(inTopic, inOutsideTopic);
    }

    @Test
    void neverOffersAnInactivePointAPointOfAnotherSkillOrAnErrorTrap() {
        assertThat(idsFor(pkg("MOCK_TEST", null, null, null))).doesNotContain(inactive, otherSkill, trap);
        assertThat(reader.eligible(pkg("MOCK_TEST", null, null, null), Skill.WRITING)).extracting(SectionKnowledgePointReader.Point::id)
                .contains(otherSkill).doesNotContain(inTopic);
    }

    @Test
    void offersPointsInCodeOrderAndNothingForAPackageThatDoesNotExist() {
        var codes = reader.eligible(pkg("MOCK_TEST", null, null, null), Skill.READING).stream().map(SectionKnowledgePointReader.Point::code).toList();

        assertThat(codes).isSorted();
        assertThat(reader.eligible(UUID.randomUUID(), Skill.READING)).isEmpty();
    }
}
