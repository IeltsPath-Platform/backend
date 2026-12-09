package com.ieltspath.content.infrastructure.persistence;

import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.jdbc.datasource.DriverManagerDataSource;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * The Speaking grader and an examiner report only SPK_ codes, so each mistake they list needs one, and each code is evidence
 * against its own trap point.
 */
@Testcontainers(disabledWithoutDocker = true)
class SpeakingErrorCodeMigrationTest {
    private static final List<String> GRAMMAR_CODES = List.of("SPK_TENSE_ERROR", "SPK_VERB_FORM",
            "SPK_SUBJECT_VERB_AGREEMENT", "SPK_PLURAL_ENDING", "SPK_ARTICLE_ERROR", "SPK_PREPOSITION_ERROR", "SPK_WORD_ORDER",
            "SPK_MISSING_SUBJECT_VERB", "SPK_RUN_ON_SENTENCE", "SPK_COMPLEX_STRUCTURE_ERROR");
    private static final List<String> VOCABULARY_CODES = List.of("SPK_WORD_CHOICE", "SPK_WORD_FORM", "SPK_L1_TRANSLATION",
            "SPK_REPETITIVE_WORD", "SPK_MISUSED_IDIOM", "SPK_WRONG_REGISTER");

    private static final List<String> COHERENCE_CODES = List.of("SPK_OFF_TOPIC_DIGRESSION", "SPK_REPEATED_IDEA",
            "SPK_UNDEVELOPED_IDEA");
    private static final List<String> PRONUNCIATION_CODES = List.of("SPK_ENDING_SOUNDS", "SPK_SOUND_SUBSTITUTION",
            "SPK_WORD_STRESS", "SPK_SENTENCE_STRESS", "SPK_FLAT_INTONATION", "SPK_CONNECTED_SPEECH");

    @Container
    private static final PostgreSQLContainer<?> POSTGRES = new PostgreSQLContainer<>("postgres:15-alpine");

    private static NamedParameterJdbcTemplate jdbc;

    @BeforeAll
    static void migrate() {
        Flyway.configure()
                .dataSource(POSTGRES.getJdbcUrl(), POSTGRES.getUsername(), POSTGRES.getPassword())
                .locations("classpath:db/migration")
                .load()
                .migrate();
        jdbc = new NamedParameterJdbcTemplate(new DriverManagerDataSource(
                POSTGRES.getJdbcUrl(), POSTGRES.getUsername(), POSTGRES.getPassword()));
    }

    @Test
    void grammarVocabularyAndCoherenceMistakesEachHaveAnApprovedActiveSpeakingCode() {
        for (String code : GRAMMAR_CODES) assertCode(code, "GRAMMAR");
        for (String code : VOCABULARY_CODES) assertCode(code, "VOCABULARY");
        for (String code : COHERENCE_CODES) assertCode(code, "COHERENCE");
    }

    @Test
    void everySpeakingCodeIsEvidenceAgainstAnActiveTrapPointBesideItsParent() {
        List<Map<String, Object>> rows = jdbc.queryForList("""
                SELECT et.code, trap.code AS trap_code, trap.status AS trap_status, trap.topic_id AS trap_topic,
                       trap.kind AS trap_kind, trap.skill AS trap_skill, trap.learning_type AS trap_learning_type,
                       parent.topic_id AS parent_topic, parent.kind AS parent_kind, parent.skill AS parent_skill,
                       parent.learning_type AS parent_learning_type
                FROM error_types et
                JOIN knowledge_points parent ON parent.id = et.knowledge_point_id
                LEFT JOIN knowledge_points trap ON trap.id = et.trap_knowledge_point_id
                WHERE et.code LIKE 'SPK\\_%' AND et.status = 'ACTIVE'
                """, Map.of());

        // 9 codes of the learning track, 16 of grammar and vocabulary, 3 of coherence, 6 of pronunciation.
        assertEquals(34, rows.size());
        for (Map<String, Object> row : rows) {
            String code = row.get("code").toString();
            assertEquals("TRAP_" + code, row.get("trap_code"), code);
            assertEquals("ACTIVE", row.get("trap_status"), code);
            assertEquals(row.get("parent_topic"), row.get("trap_topic"), code);
            assertEquals(row.get("parent_kind"), row.get("trap_kind"), code);
            assertEquals(row.get("parent_skill"), row.get("trap_skill"), code);
            assertEquals(row.get("parent_learning_type"), row.get("trap_learning_type"), code);
        }
    }

    @Test
    void pronunciationMistakesHaveSpeakingCodesThatOnlyAnExaminerCanPick() {
        for (String code : PRONUNCIATION_CODES) {
            assertCode(code, "PRONUNCIATION");
            Map<String, Object> row = jdbc.queryForMap("""
                    SELECT et.model_selectable, et.skills::text AS skills, parent.code AS parent_code, parent.skill AS parent_skill
                    FROM error_types et JOIN knowledge_points parent ON parent.id = et.knowledge_point_id
                    WHERE et.code = :code
                    """, Map.of("code", code));

            assertEquals(false, row.get("model_selectable"), code);
            assertEquals("{SPEAKING}", row.get("skills"), code);
            assertEquals("DEMO_SPEAKING_CRITERION_PR", row.get("parent_code"), code);
            assertEquals("SPEAKING", row.get("parent_skill"), code);
        }
    }

    @Test
    void everySpeakingCodeHasAPracticeSetOfQuestionsNamingItAndALessonThatTeachesItsParentPoint() {
        List<Map<String, Object>> rows = jdbc.queryForList("""
                SELECT et.code,
                       (SELECT max(named) FROM (
                            SELECT count(DISTINCT sq.question_version_id) AS named
                            FROM content_packages p
                            JOIN content_sections s ON s.package_version_id = p.current_published_version_id
                            JOIN section_questions sq ON sq.section_id = s.id
                            JOIN question_versions qv ON qv.id = sq.question_version_id
                            JOIN question_knowledge_points qkp ON qkp.question_version_id = qv.id
                            WHERE p.package_type = 'PRACTICE_SET' AND p.status = 'PUBLISHED'
                              AND qkp.knowledge_point_id = et.knowledge_point_id
                              AND jsonb_typeof(qv.answer_spec->'distractors') = 'object'
                              AND EXISTS (SELECT 1 FROM jsonb_each_text(qv.answer_spec->'distractors') d WHERE d.value = et.code)
                            GROUP BY p.id) per_set) AS best_set,
                       (SELECT count(*) FROM lesson_knowledge_points lkp JOIN lessons l ON l.id = lkp.lesson_id
                        WHERE lkp.knowledge_point_id = et.knowledge_point_id AND l.status = 'PUBLISHED') AS lessons
                FROM error_types et WHERE et.code LIKE 'SPK\\_%' AND et.status = 'ACTIVE'
                """, Map.of());

        assertEquals(34, rows.size());
        for (Map<String, Object> row : rows) {
            String code = row.get("code").toString();
            assertTrue(row.get("best_set") != null && ((Number) row.get("best_set")).intValue() >= 2, code + " has no set that names it twice");
            assertTrue(((Number) row.get("lessons")).intValue() >= 1, code + " has no lesson that teaches its parent point");
        }
    }

    @Test
    void noTrapPointIsSharedBetweenTwoCodes() {
        Integer shared = jdbc.queryForObject("""
                SELECT count(*) FROM (
                    SELECT trap_knowledge_point_id FROM error_types
                    WHERE code LIKE 'SPK\\_%' AND trap_knowledge_point_id IS NOT NULL
                    GROUP BY trap_knowledge_point_id HAVING count(*) > 1
                ) duplicates
                """, Map.of(), Integer.class);

        assertEquals(0, shared);
    }

    private static void assertCode(String code, String category) {
        Map<String, Object> row = jdbc.queryForMap(
                "SELECT category, status, review_status, fix_hint FROM error_types WHERE code = :code", Map.of("code", code));

        assertEquals(category, row.get("category"), code);
        assertEquals("ACTIVE", row.get("status"), code);
        assertEquals("APPROVED", row.get("review_status"), code);
        assertTrue(row.get("fix_hint").toString().length() > 20, code);
    }
}
