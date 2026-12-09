package com.ieltspath.content.infrastructure.persistence;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.ieltspath.content.application.service.ShortWritingSpec;
import com.ieltspath.content.infrastructure.persistence.adapter.JdbcLearningContentReader;
import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.postgresql.ds.PGSimpleDataSource;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Every point the three IELTS 6.0 Writing chặng teach has at least three short review prompts: published practice sets
 * of one short writing question that no lesson, chặng test or other set holds. The grammar codes that Writing learners
 * make have a trap point and at least two trap sets of three or more questions.
 */
@Testcontainers(disabledWithoutDocker = true)
class WritingReviewContentSeedMigrationTest {
    @Container private static final PostgreSQLContainer<?> POSTGRES = new PostgreSQLContainer<>("postgres:15-alpine");
    private static final ObjectMapper JSON = new ObjectMapper();

    private static final List<String> POINTS = List.of("DEMO_WRITING_TOPIC_SENTENCE", "TR_W_OPINION",
            "DEMO_READING_W2_OPINION", "DEMO_READING_W1_CHART", "DEMO_WRITING_TREND_LANGUAGE", "G60_PERFECT_TENSES",
            "W60_T1_KEY_FEATURES", "DEMO_WRITING_LINKING", "W60_PARAGRAPH_COHESION");
    private static final Set<String> CHART_POINTS = Set.of("DEMO_READING_W1_CHART", "DEMO_WRITING_TREND_LANGUAGE",
            "G60_PERFECT_TENSES", "W60_T1_KEY_FEATURES");
    private static final List<String> GRAMMAR_CODES = List.of("ARTICLE", "SUBJECT_VERB_AGREEMENT", "SENTENCE_FRAGMENT",
            "TENSE", "RUN_ON_SENTENCE", "PAST_SIMPLE_TENSE", "COMPARISON", "PASSIVE_VOICE");

    private static NamedParameterJdbcTemplate jdbc;

    @BeforeAll
    static void migrate() {
        var source = new PGSimpleDataSource();
        source.setURL(POSTGRES.getJdbcUrl());
        source.setUser(POSTGRES.getUsername());
        source.setPassword(POSTGRES.getPassword());
        Flyway.configure().dataSource(source).locations("classpath:db/migration").load().migrate();
        jdbc = new NamedParameterJdbcTemplate(source);
    }

    /** Review sets of one point: published, unlinked practice sets of exactly one question that the point maps to. */
    private static List<Map<String, Object>> reviewPrompts(String pointCode) {
        return jdbc.queryForList("""
                SELECT p.code AS package_code, qv.id AS version_id, qv.stem, qv.hint, qv.explanation, qv.status AS version_status,
                       CAST(qv.answer_spec AS text) AS spec
                FROM content_packages p
                JOIN content_sections s ON s.package_version_id = p.current_published_version_id
                JOIN section_questions sq ON sq.section_id = s.id
                JOIN question_versions qv ON qv.id = sq.question_version_id
                JOIN question_knowledge_points qk ON qk.question_version_id = qv.id
                JOIN knowledge_points kp ON kp.id = qk.knowledge_point_id
                WHERE kp.code = :code AND p.code LIKE 'PS-WR-%' AND p.package_type = 'PRACTICE_SET'
                  AND p.status = 'PUBLISHED' AND p.lesson_id IS NULL AND p.topic_id IS NULL
                  AND (SELECT count(*) FROM content_sections cs JOIN section_questions cq ON cq.section_id = cs.id
                       WHERE cs.package_version_id = p.current_published_version_id) = 1
                ORDER BY p.code
                """, Map.of("code", pointCode));
    }

    private static JsonNode parse(String json) {
        try {
            return JSON.readTree(json);
        } catch (Exception e) {
            throw new AssertionError("Not JSON: " + json, e);
        }
    }

    @Test
    void eachWritingPointHasAtLeastThreePublishedShortReviewPrompts() {
        for (String point : POINTS) {
            assertThat(reviewPrompts(point)).as("review prompts of %s", point).hasSizeGreaterThanOrEqualTo(3);
        }
    }

    @Test
    void everyReviewPromptIsAValidShortPromptNamingOnlyItsOwnPoint() {
        for (String point : POINTS) {
            for (Map<String, Object> prompt : reviewPrompts(point)) {
                String code = (String) prompt.get("package_code");
                JsonNode spec = parse((String) prompt.get("spec"));
                assertThat(prompt.get("version_status")).as("status of %s", code).isEqualTo("PUBLISHED");
                assertThat(spec.path("type").asText()).as("type of %s", code).isEqualTo("ESSAY");
                assertThat(ShortWritingSpec.valid(spec, Set.of(point))).as("short spec of %s", code).isTrue();
                assertThat(spec.has("passBand")).as("a short prompt has no band (%s)", code).isFalse();
                assertThat(spec.path("checklist").size()).as("checklist of %s", code).isBetween(2, 3);
                Set<String> checklistPoints = new HashSet<>();
                spec.path("checklist").forEach(item -> checklistPoints.add(item.path("knowledgePointCode").asText()));
                assertThat(checklistPoints).as("points of the checklist of %s", code).containsExactly(point);
                assertThat((String) prompt.get("explanation")).as("model answer of %s", code).startsWith("Model answer:");
                assertThat((String) prompt.get("hint")).as("hint of %s", code).isNotBlank();
                assertThat(distinctPoints(prompt.get("version_id"))).as("points of the question %s", code).containsExactly(point);
                if (CHART_POINTS.contains(point)) {
                    assertThat(spec.path("chartFacts").asText()).as("chart facts of %s", code).isNotBlank();
                }
            }
        }
    }

    @Test
    void reviewPromptsAreOwnedOnlyByTheirOwnSetAndNeverByALessonOrATest() {
        assertThat(jdbc.queryForObject("""
                SELECT count(*) FROM content_packages WHERE code LIKE 'PS-WR-%'
                """, Map.of(), Integer.class)).isEqualTo(27);
        // A question has one home: a review question sits in one set and in no lesson block or other package.
        assertThat(jdbc.queryForList("""
                SELECT qv.id::text FROM question_versions qv
                JOIN section_questions sq ON sq.question_version_id = qv.id
                JOIN content_sections s ON s.id = sq.section_id
                JOIN content_package_versions v ON v.id = s.package_version_id
                JOIN content_packages p ON p.id = v.package_id
                WHERE p.code LIKE 'PS-WR-%'
                  AND (qv.id IN (SELECT question_version_id FROM lesson_block_questions)
                       OR qv.id IN (SELECT sq2.question_version_id FROM section_questions sq2
                                    JOIN content_sections s2 ON s2.id = sq2.section_id
                                    JOIN content_package_versions v2 ON v2.id = s2.package_version_id
                                    JOIN content_packages p2 ON p2.id = v2.package_id
                                    WHERE p2.code NOT LIKE 'PS-WR-%'))
                """, Map.of(), String.class)).isEmpty();
        assertThat(jdbc.queryForList("""
                SELECT p.code FROM content_packages p
                JOIN content_sections s ON s.package_version_id = p.current_published_version_id
                JOIN section_questions sq ON sq.section_id = s.id
                WHERE p.code LIKE 'PS-WR-%'
                GROUP BY p.code HAVING count(*) <> 1
                """, Map.of(), String.class)).isEmpty();
    }

    @Test
    void reviewStemsDifferFromEveryLessonAndTestStemAndFromEachOther() {
        assertThat(jdbc.queryForList("""
                SELECT review.stem FROM question_versions review
                JOIN section_questions rsq ON rsq.question_version_id = review.id
                JOIN content_sections rs ON rs.id = rsq.section_id
                JOIN content_package_versions rv ON rv.id = rs.package_version_id
                JOIN content_packages rp ON rp.id = rv.package_id AND rp.code LIKE 'PS-WR-%'
                WHERE EXISTS (
                    SELECT 1 FROM question_versions other
                    WHERE other.stem = review.stem AND other.id <> review.id)
                """, Map.of(), String.class)).isEmpty();
    }

    @Test
    void everyPointHasARecapSourceInVietnameseAndATaughtLessonSummary() {
        for (String point : POINTS) {
            String description = jdbc.queryForObject("SELECT description FROM knowledge_points WHERE code = :code",
                    Map.of("code", point), String.class);
            assertThat(description).as("description of %s", point).isNotBlank();
            assertThat(description.chars().anyMatch(character -> character > 127))
                    .as("description of %s is written in Vietnamese", point).isTrue();
            Integer summaries = jdbc.queryForObject("""
                    SELECT count(*) FROM lessons l
                    JOIN lesson_knowledge_points lk ON lk.lesson_id = l.id
                    JOIN knowledge_points kp ON kp.id = lk.knowledge_point_id
                    WHERE kp.code = :code AND l.status = 'PUBLISHED'
                      AND (btrim(COALESCE(l.summary, '')) <> '' OR btrim(COALESCE(l.summary_markdown, '')) <> '')
                    """, Map.of("code", point), Integer.class);
            assertThat(summaries).as("lessons with a summary that teach %s", point).isPositive();
        }
    }

    @Test
    void theGrammarCodesWritingLearnersMakeHaveATrapPointAndTwoTrapSetsOfThreeQuestions() {
        for (String code : GRAMMAR_CODES) {
            Integer trapPoints = jdbc.queryForObject("""
                    SELECT count(*) FROM error_types et
                    JOIN knowledge_points trap ON trap.id = et.trap_knowledge_point_id AND trap.status = 'ACTIVE'
                    JOIN knowledge_points parent ON parent.id = et.knowledge_point_id AND parent.status = 'ACTIVE'
                    WHERE et.code = :code AND trap.topic_id = parent.topic_id
                    """, Map.of("code", code), Integer.class);
            assertThat(trapPoints).as("trap point of %s", code).isEqualTo(1);

            Integer eligibleSets = jdbc.queryForObject("""
                    SELECT count(*) FROM (
                        SELECT p.id
                        FROM content_packages p
                        JOIN content_sections s ON s.package_version_id = p.current_published_version_id
                        JOIN section_questions sq ON sq.section_id = s.id
                        JOIN question_versions qv ON qv.id = sq.question_version_id
                        WHERE p.code LIKE 'PS-TRAP-' || :code || '-%' AND p.status = 'PUBLISHED'
                        GROUP BY p.id
                        HAVING count(DISTINCT qv.id) >= 3
                           AND count(DISTINCT qv.id) FILTER (WHERE EXISTS (
                               SELECT 1 FROM jsonb_each_text(COALESCE(qv.answer_spec -> 'distractors', CAST('{}' AS jsonb))) d
                               WHERE d.value = :code)) >= 2
                    ) eligible
                    """, Map.of("code", code), Integer.class);
            assertThat(eligibleSets).as("trap sets of %s", code).isGreaterThanOrEqualTo(2);
        }
    }

    @Test
    void trapQuestionsStayOnTheGrammarPointAndNeverOnATrapPoint() {
        assertThat(jdbc.queryForList("""
                SELECT p.code FROM content_packages p
                JOIN content_sections s ON s.package_version_id = p.current_published_version_id
                JOIN section_questions sq ON sq.section_id = s.id
                JOIN question_knowledge_points qk ON qk.question_version_id = sq.question_version_id
                JOIN knowledge_points kp ON kp.id = qk.knowledge_point_id
                WHERE p.code IN ('PS-TRAP-RUN_ON_SENTENCE-1', 'PS-TRAP-RUN_ON_SENTENCE-2', 'PS-TRAP-PAST_SIMPLE_TENSE-1',
                                 'PS-TRAP-PAST_SIMPLE_TENSE-2', 'PS-TRAP-COMPARISON-1', 'PS-TRAP-COMPARISON-2',
                                 'PS-TRAP-PASSIVE_VOICE-1', 'PS-TRAP-PASSIVE_VOICE-2')
                  AND kp.code LIKE 'TRAP\\_%'
                """, Map.of(), String.class)).isEmpty();
    }

    @Test
    void theReviewSearchWithTheShortWritingFlagReturnsOnlyTheSeededShortSets() {
        var reader = new JdbcLearningContentReader(jdbc);
        for (String point : POINTS) {
            java.util.UUID id = jdbc.queryForObject("SELECT id FROM knowledge_points WHERE code = :code",
                    Map.of("code", point), java.util.UUID.class);
            var found = reader.searchPracticeSets(id, List.of(), 1, 10, null, null, true);
            assertThat(found).as("short sets found for %s", point).hasSizeGreaterThanOrEqualTo(3)
                    .allSatisfy(set -> {
                        assertThat(set.code()).startsWith("PS-WR-");
                        assertThat(set.questionCount()).isEqualTo(1);
                    });
            assertThat(reader.countEligiblePracticeSets(List.of(id), List.of(), 1, true).get(id))
                    .as("short sets counted for %s", point).isGreaterThanOrEqualTo(3);
            assertThat(reader.searchPracticeSets(id, List.of(found.getFirst().packageId()), 1, 10, null, null, true))
                    .as("an excluded set is not offered again (%s)", point)
                    .extracting(set -> set.packageId()).doesNotContain(found.getFirst().packageId());
        }
    }

    @Test
    void theShortWritingFlagLeavesOutSetsThatAreNotASingleShortPrompt() {
        var reader = new JdbcLearningContentReader(jdbc);
        // A grammar point with ordinary multiple-choice review sets has none that are a short writing prompt.
        java.util.UUID id = jdbc.queryForObject(
                "SELECT id FROM knowledge_points WHERE code = 'TFNG_FALSE_VS_NOT_GIVEN'", Map.of(), java.util.UUID.class);
        assertThat(reader.countEligiblePracticeSets(List.of(id), List.of(), 1, false).get(id)).isPositive();
        assertThat(reader.countEligiblePracticeSets(List.of(id), List.of(), 1, true).get(id)).isZero();
        assertThat(reader.searchPracticeSets(id, List.of(), 1, 10, null, null, true)).isEmpty();
    }

    private static Set<String> distinctPoints(Object versionId) {
        return new HashSet<>(jdbc.queryForList("""
                SELECT kp.code FROM question_knowledge_points qk JOIN knowledge_points kp ON kp.id = qk.knowledge_point_id
                WHERE qk.question_version_id = :version
                """, Map.of("version", versionId), String.class));
    }
}
