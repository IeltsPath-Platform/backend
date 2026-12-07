package com.ieltspath.content.infrastructure.persistence;

import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.postgresql.ds.PGSimpleDataSource;
import org.springframework.core.io.ClassPathResource;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.SingleConnectionDataSource;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

import java.sql.Connection;
import java.sql.DriverManager;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

@Testcontainers(disabledWithoutDocker = true)
class DemoLessonMaterialMigrationTest {
    @Container
    private static final PostgreSQLContainer<?> POSTGRES = new PostgreSQLContainer<>("postgres:15-alpine");

    private static JdbcTemplate jdbc;

    @BeforeAll
    static void migrate() {
        var source = new PGSimpleDataSource();
        source.setURL(POSTGRES.getJdbcUrl());
        source.setUser(POSTGRES.getUsername());
        source.setPassword(POSTGRES.getPassword());
        Flyway.configure().dataSource(source).locations("classpath:db/migration").load().migrate();
        jdbc = new JdbcTemplate(source);
    }

    @Test
    void everyIelts60LessonHasMaterialForEveryTab() {
        List<Map<String, Object>> lessons = jdbc.queryForList("""
                SELECT l.code, t.skill, coalesce(l.summary_markdown, '') <> '' AS summary,
                  (SELECT count(*) FROM lesson_resources r WHERE r.lesson_id = l.id AND r.resource_type = 'SLIDE') AS slides,
                  (SELECT count(*) FROM lesson_resources r WHERE r.lesson_id = l.id AND r.resource_type = 'DOCUMENT') AS documents,
                  (SELECT count(*) FROM lesson_blocks b JOIN lesson_block_vocabulary v ON v.block_id = b.id
                     WHERE b.lesson_id = l.id) AS words,
                  (SELECT count(*) FROM lesson_blocks b WHERE b.lesson_id = l.id AND b.block_type = 'EXERCISE') AS exercises,
                  (SELECT count(*) FROM content_packages p WHERE p.lesson_id = l.id AND p.package_type = 'PRACTICE_SET'
                     AND p.status = 'PUBLISHED') AS practice_sets
                FROM courses c JOIN topics t ON t.course_id = c.id JOIN lessons l ON l.topic_id = t.id
                WHERE c.code = 'IELTS_6_0' AND t.status = 'ACTIVE' AND l.status = 'PUBLISHED'
                """);

        // 32 lessons, plus the three Writing lessons "Viết cả bài" (one per Writing chặng).
        assertThat(lessons).hasSize(35);
        assertThat(lessons).extracting(row -> row.get("skill"))
                .contains("READING", "LISTENING", "WRITING", "SPEAKING");
        assertThat(lessons).allSatisfy(row -> {
            String code = (String) row.get("code");
            assertThat(row.get("summary")).as(code).isEqualTo(true);
            assertThat(number(row, "slides")).as(code).isEqualTo(1);
            assertThat(number(row, "documents")).as(code).isGreaterThanOrEqualTo(2);
            assertThat(number(row, "words")).as(code).isGreaterThanOrEqualTo(6);
            assertThat(number(row, "exercises")).as(code).isPositive();
            if ("WRITING".equals(row.get("skill"))) {
                // Writing lessons end with a short or full writing exercise instead of a Practice.
                assertThat(number(row, "practice_sets")).as(code).isZero();
            } else {
                assertThat(number(row, "practice_sets")).as(code).isPositive();
            }
        });
        assertThat(count("SELECT count(*) FROM lesson_resources WHERE url LIKE 'https://example.com/%' AND lesson_id IN "
                + "(SELECT l.id FROM lessons l JOIN topics t ON t.id = l.topic_id JOIN courses c ON c.id = t.course_id "
                + "WHERE c.code = 'IELTS_6_0')")).isZero();
    }

    @Test
    void summaryCompletionHasUnseenSetsForItsReview() {
        assertThat(count("""
                SELECT count(DISTINCT p.id) FROM content_packages p
                JOIN content_sections s ON s.package_version_id = p.current_published_version_id
                JOIN section_questions sq ON sq.section_id = s.id
                JOIN question_knowledge_points q ON q.question_version_id = sq.question_version_id
                JOIN knowledge_points k ON k.id = q.knowledge_point_id
                WHERE k.code = 'R60_SUMMARY_COMPLETION' AND p.code LIKE 'DEMO-PS-R60_SUMMARY_COMPLETION-%'
                """)).isEqualTo(4);
    }

    @Test
    void everyReviewSetShowsAPassageOrARecording() {
        for (String prefix : List.of("PS-TRAP-DETAIL", "PS-TRAP-KEYWORD", "PS-PS", "DEMO-PS-R55", "DEMO-PS-R60",
                "PS-TRAP-NUMBER", "DEMO-PS-MAIN_IDEA")) {
            String published = " FROM content_packages p WHERE p.package_type = 'PRACTICE_SET' AND p.status = 'PUBLISHED'"
                    + " AND p.code LIKE '" + prefix + "%'";
            assertThat(count("SELECT count(*)" + published)).as(prefix).isPositive();
            assertThat(jdbc.queryForList("SELECT p.code" + published
                    + " AND NOT EXISTS (SELECT 1 FROM content_sections s JOIN content_asset_links l ON l.section_id = s.id"
                    + " WHERE s.package_version_id = p.current_published_version_id) ORDER BY p.code", String.class))
                    .as(prefix).isEmpty();
        }
    }

    @Test
    void speakingTopicOfIelts60HasAPublishedFinalTest() {
        assertThat(jdbc.queryForList("""
                SELECT t.code || ':' || p.package_type || ':' || p.status || ':' ||
                       (SELECT count(*) FROM content_sections s JOIN section_questions sq ON sq.section_id = s.id
                        WHERE s.package_version_id = p.current_published_version_id)
                FROM content_packages p JOIN topics t ON t.id = p.topic_id
                WHERE p.code = 'SPK-TT-IELTS60'
                """, String.class)).containsExactly("IELTS_6_0_SPEAKING:TOPIC_TEST:PUBLISHED:4");
    }

    @Test
    void runningTheScriptsAgainChangesNothing() throws Exception {
        List<Long> before = totals();
        try (Connection connection = DriverManager.getConnection(
                POSTGRES.getJdbcUrl(), POSTGRES.getUsername(), POSTGRES.getPassword())) {
            // The scripts keep their temporary tables only until commit, as they do inside Flyway.
            connection.setAutoCommit(false);
            var single = new SingleConnectionDataSource(connection, true);
            for (String script : List.of("V156__demo_ielts_6_0_lesson_materials.sql",
                    "V157__demo_summary_completion_review_sets.sql", "V158__demo_review_set_passages_and_audio.sql",
                    "V159__demo_main_idea_review_sets.sql")) {
                String sql = new ClassPathResource("db/migration/" + script).getContentAsString(java.nio.charset.StandardCharsets.UTF_8);
                new JdbcTemplate(single).execute(sql);
                connection.commit();
            }
        }
        assertThat(totals()).isEqualTo(before);
    }

    private static List<Long> totals() {
        return List.of("topics", "lessons", "lesson_blocks", "lesson_block_vocabulary", "lesson_resources", "questions",
                        "content_packages", "section_questions", "lesson_block_questions", "content_assets",
                        "content_asset_links")
                .stream().map(table -> count("SELECT count(*) FROM " + table)).toList();
    }

    private static long count(String query) {
        return jdbc.queryForObject(query, Long.class);
    }

    private static long number(Map<String, Object> row, String column) {
        return ((Number) row.get(column)).longValue();
    }
}
