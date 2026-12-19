package com.ieltspath.content.infrastructure.persistence;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.ieltspath.content.application.result.LessonContentResult;
import com.ieltspath.content.application.service.ShortWritingSpec;
import com.ieltspath.content.domain.vo.LessonBlockKind;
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
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * IELTS 6.0 Writing is three chặng by task type. Each brick lesson has a multiple-choice block of two or three
 * questions and exactly one short writing block; each chặng ends with a full-essay lesson and a final test that holds
 * one essay; no Practice hangs off a Writing lesson; every point taught by these lessons is judged in at least three
 * essay-type prompts of its chặng; and every lesson still reads through the learning content reader.
 */
@Testcontainers(disabledWithoutDocker = true)
class Ielts60WritingSeedMigrationTest {
    @Container private static final PostgreSQLContainer<?> POSTGRES = new PostgreSQLContainer<>("postgres:15-alpine");
    private static final ObjectMapper JSON = new ObjectMapper();

    private static final List<String> TOPICS = List.of("TREES_WRITING", "DEMO_WRITING", "IELTS_6_0_WRITING");
    private static final List<String> BRICKS = List.of("W3", "T1_W", "W2", "W1", "W5", "W60-1", "W60-2", "W4", "W60-3", "T2_W");
    private static final List<String> FULL_ESSAYS = List.of("W60-4", "W60-5", "W60-6");
    private static final List<String> ALL_LESSONS = List.of("W3", "T1_W", "W2", "W60-4", "W1", "W5", "W60-1", "W60-2", "W60-5",
            "W4", "W60-3", "T2_W", "W60-6");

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

    @Test
    void theThreeChangRunByTaskTypeInTeachingOrder() {
        assertThat(jdbc.queryForList("SELECT code FROM topics WHERE code IN (:codes) ORDER BY sort_order",
                Map.of("codes", TOPICS), String.class)).containsExactlyElementsOf(TOPICS);
        assertThat(jdbc.queryForList("SELECT name FROM topics WHERE code IN (:codes) ORDER BY sort_order",
                Map.of("codes", TOPICS), String.class))
                .containsExactly("Task 2: mở bài và lập luận", "Task 1: mô tả số liệu", "Task 2: mạch lạc và hai quan điểm");
        assertThat(lessonCodes("TREES_WRITING")).containsExactly("W3", "T1_W", "W2", "W60-4");
        assertThat(lessonCodes("DEMO_WRITING")).containsExactly("W1", "W5", "W60-1", "W60-2", "W60-5");
        assertThat(lessonCodes("IELTS_6_0_WRITING")).containsExactly("W4", "W60-3", "T2_W", "W60-6");
        assertThat(jdbc.queryForList("""
                SELECT l.code FROM lessons l JOIN topics t ON t.id = l.topic_id
                WHERE t.code IN (:topics) AND l.status <> 'PUBLISHED'
                """, Map.of("topics", TOPICS), String.class)).isEmpty();
    }

    @Test
    void everyBrickLessonHasOneChoiceBlockOfTwoOrThreeQuestionsAndExactlyOneShortBlock() {
        for (String lesson : BRICKS) {
            Integer shortBlocks = jdbc.queryForObject("""
                    SELECT count(DISTINCT b.id) FROM lesson_blocks b JOIN lessons l ON l.id = b.lesson_id
                    JOIN lesson_block_questions bq ON bq.block_id = b.id
                    JOIN question_versions qv ON qv.id = bq.question_version_id
                    WHERE l.code = :lesson AND qv.answer_spec ->> 'task' = 'SHORT'
                    """, Map.of("lesson", lesson), Integer.class);
            assertThat(shortBlocks).as("short blocks of %s", lesson).isEqualTo(1);

            Integer fullEssayBlocks = jdbc.queryForObject("""
                    SELECT count(DISTINCT b.id) FROM lesson_blocks b JOIN lessons l ON l.id = b.lesson_id
                    JOIN lesson_block_questions bq ON bq.block_id = b.id
                    JOIN question_versions qv ON qv.id = bq.question_version_id
                    WHERE l.code = :lesson AND qv.answer_spec ->> 'task' IN ('TASK_1', 'TASK_2')
                    """, Map.of("lesson", lesson), Integer.class);
            assertThat(fullEssayBlocks).as("full essay blocks of %s", lesson).isZero();

            List<Map<String, Object>> choiceBlocks = jdbc.queryForList("""
                    SELECT b.id, count(*) AS questions FROM lesson_blocks b JOIN lessons l ON l.id = b.lesson_id
                    JOIN lesson_block_questions bq ON bq.block_id = b.id
                    JOIN question_versions qv ON qv.id = bq.question_version_id
                    WHERE l.code = :lesson AND b.block_type = 'EXERCISE'
                    GROUP BY b.id HAVING bool_and(qv.answer_spec ->> 'type' <> 'ESSAY')
                    """, Map.of("lesson", lesson));
            assertThat(choiceBlocks).as("multiple-choice blocks of %s", lesson).hasSize(1);
            assertThat(((Number) choiceBlocks.getFirst().get("questions")).intValue())
                    .as("questions in the choice block of %s", lesson).isBetween(2, 3);

            Integer shortBlockQuestions = jdbc.queryForObject("""
                    SELECT count(*) FROM lesson_block_questions bq
                    WHERE bq.block_id IN (
                      SELECT bq2.block_id FROM lesson_block_questions bq2
                      JOIN lesson_blocks b2 ON b2.id = bq2.block_id JOIN lessons l2 ON l2.id = b2.lesson_id
                      JOIN question_versions qv2 ON qv2.id = bq2.question_version_id
                      WHERE l2.code = :lesson AND qv2.answer_spec ->> 'task' = 'SHORT')
                    """, Map.of("lesson", lesson), Integer.class);
            assertThat(shortBlockQuestions).as("questions in the short block of %s", lesson).isEqualTo(1);
        }
        assertThat(jdbc.queryForList("""
                SELECT l.code FROM lesson_blocks b JOIN lessons l ON l.id = b.lesson_id
                WHERE l.code IN (:lessons) AND b.block_type = 'EXERCISE'
                  AND NOT EXISTS (SELECT 1 FROM lesson_block_questions bq WHERE bq.block_id = b.id)
                """, Map.of("lessons", ALL_LESSONS), String.class)).as("exercise blocks left empty").isEmpty();
    }

    @Test
    void everyFullEssayLessonHasOneTheoryBlockAndOneEssayBlockAndNoChoiceBlock() {
        Map<String, String> task = Map.of("W60-4", "TASK_2", "W60-5", "TASK_1", "W60-6", "TASK_2");
        Map<String, Integer> minWords = Map.of("W60-4", 250, "W60-5", 150, "W60-6", 250);
        for (String lesson : FULL_ESSAYS) {
            assertThat(jdbc.queryForObject("""
                    SELECT count(*) FROM lesson_blocks b JOIN lessons l ON l.id = b.lesson_id
                    WHERE l.code = :lesson AND b.block_type = 'TEXT' AND length(trim(b.text_content)) > 100
                    """, Map.of("lesson", lesson), Integer.class)).as("theory blocks of %s", lesson).isEqualTo(1);
            assertThat(jdbc.queryForObject("""
                    SELECT count(*) FROM lesson_blocks b JOIN lessons l ON l.id = b.lesson_id
                    WHERE l.code = :lesson AND b.block_type NOT IN ('TEXT', 'EXERCISE', 'VOCABULARY')
                    """, Map.of("lesson", lesson), Integer.class)).as("other blocks of %s", lesson).isZero();

            List<Map<String, Object>> exercises = jdbc.queryForList("""
                    SELECT b.id AS block_id, count(*) AS questions, bool_and(qv.answer_spec ->> 'type' = 'ESSAY') AS essays_only,
                           max(CAST(qv.id AS text)) AS version_id, max(CAST(qv.answer_spec AS text)) AS spec,
                           max(qv.explanation) AS explanation
                    FROM lesson_blocks b JOIN lessons l ON l.id = b.lesson_id
                    JOIN lesson_block_questions bq ON bq.block_id = b.id
                    JOIN question_versions qv ON qv.id = bq.question_version_id
                    WHERE l.code = :lesson AND b.block_type = 'EXERCISE' GROUP BY b.id
                    """, Map.of("lesson", lesson));
            assertThat(exercises).as("exercise blocks of %s", lesson).hasSize(1);
            Map<String, Object> exercise = exercises.getFirst();
            assertThat(((Number) exercise.get("questions")).intValue()).isEqualTo(1);
            assertThat(exercise.get("essays_only")).isEqualTo(true);
            JsonNode spec = parse((String) exercise.get("spec"));
            assertThat(spec.path("task").asText()).isEqualTo(task.get(lesson));
            assertThat(spec.path("minWords").asInt()).isEqualTo(minWords.get(lesson));
            assertThat(spec.path("passBand").asInt()).isEqualTo(6);
            assertThat((String) exercise.get("explanation")).as("model answer of %s", lesson).isNotBlank();
            assertThat(distinctPoints(UUID.fromString((String) exercise.get("version_id")))).hasSizeBetween(1, 4);

            Integer images = jdbc.queryForObject("""
                    SELECT count(*) FROM content_asset_links link JOIN content_assets asset ON asset.id = link.asset_id
                    WHERE link.question_version_id = :version AND asset.asset_type = 'IMAGE'
                    """, Map.of("version", UUID.fromString((String) exercise.get("version_id"))), Integer.class);
            if ("TASK_1".equals(task.get(lesson))) {
                assertThat(spec.path("chartFacts").asText()).isNotBlank();
                assertThat(images).as("chart images of %s", lesson).isEqualTo(1);
            } else {
                assertThat(spec.has("chartFacts")).isFalse();
                assertThat(images).isZero();
            }
        }
    }

    @Test
    void everyShortPromptIsAValidSpecWithAtMostFourPointsAModelAnswerAndAHint() {
        List<Map<String, Object>> prompts = jdbc.queryForList("""
                SELECT qv.id AS version_id, l.code AS lesson_code, CAST(qv.answer_spec AS text) AS spec, qv.explanation, qv.hint
                FROM lessons l JOIN lesson_blocks b ON b.lesson_id = l.id
                JOIN lesson_block_questions bq ON bq.block_id = b.id
                JOIN question_versions qv ON qv.id = bq.question_version_id
                JOIN questions q ON q.id = qv.question_id
                WHERE l.code IN (:lessons) AND qv.answer_spec ->> 'task' = 'SHORT'
                  AND q.current_published_version_id = qv.id AND qv.status = 'PUBLISHED'
                """, Map.of("lessons", BRICKS));
        assertThat(prompts).extracting(row -> row.get("lesson_code")).containsExactlyInAnyOrderElementsOf(BRICKS);
        for (Map<String, Object> prompt : prompts) {
            String lesson = (String) prompt.get("lesson_code");
            JsonNode spec = parse((String) prompt.get("spec"));
            Set<String> questionPoints = distinctPoints((UUID) prompt.get("version_id"));
            assertThat(ShortWritingSpec.valid(spec, questionPoints)).as("short spec of %s", lesson).isTrue();
            assertThat(spec.path("checklist").size()).as("checklist of %s", lesson).isBetween(2, 4);
            assertThat(spec.has("passBand")).as("a short prompt has no band (%s)", lesson).isFalse();
            Set<String> checklistPoints = new HashSet<>();
            spec.path("checklist").forEach(item -> checklistPoints.add(item.path("knowledgePointCode").asText()));
            assertThat(questionPoints).as("points of %s", lesson).isEqualTo(checklistPoints).hasSizeBetween(1, 4);
            assertThat((String) prompt.get("explanation")).as("model answer of %s", lesson).startsWith("Model answer:");
            assertThat((String) prompt.get("hint")).as("hint of %s", lesson).isNotBlank();
        }
    }

    @Test
    void everyEssayPromptOfTheChangNamesAtMostFourPointsAndEachTaughtPointIsJudgedInAtLeastThree() {
        List<String> overloaded = jdbc.queryForList("""
                SELECT CAST(e.version_id AS text) FROM (%s) e
                JOIN question_knowledge_points qk ON qk.question_version_id = e.version_id
                GROUP BY e.version_id HAVING count(*) > 4 OR count(*) < 1
                """.formatted(ESSAY_PROMPTS), Map.of("topics", TOPICS), String.class);
        assertThat(overloaded).isEmpty();

        List<String> thin = jdbc.queryForList("""
                SELECT kp.code || ' x' || count(DISTINCT e.version_id)
                FROM knowledge_points kp
                JOIN lesson_knowledge_points lk ON lk.knowledge_point_id = kp.id
                JOIN lessons l ON l.id = lk.lesson_id
                JOIN topics lesson_topic ON lesson_topic.id = l.topic_id
                LEFT JOIN (%s) e ON e.topic_id = kp.topic_id
                     AND EXISTS (SELECT 1 FROM question_knowledge_points qk
                                 WHERE qk.question_version_id = e.version_id AND qk.knowledge_point_id = kp.id)
                WHERE lesson_topic.code IN (:topics)
                GROUP BY kp.code HAVING count(DISTINCT e.version_id) < 3
                ORDER BY kp.code
                """.formatted(ESSAY_PROMPTS), Map.of("topics", TOPICS), String.class);
        assertThat(thin).as("points judged in fewer than three essay prompts of their chặng").isEmpty();

        // The points the lessons teach live in the chặng that teaches them first.
        assertThat(jdbc.queryForList("""
                SELECT kp.code || '@' || t.code FROM knowledge_points kp JOIN topics t ON t.id = kp.topic_id
                WHERE kp.code IN ('DEMO_WRITING_TOPIC_SENTENCE', 'TR_W_OPINION', 'DEMO_READING_W2_OPINION',
                                  'DEMO_READING_W1_CHART', 'DEMO_WRITING_TREND_LANGUAGE', 'G60_PERFECT_TENSES',
                                  'W60_T1_KEY_FEATURES', 'DEMO_WRITING_LINKING', 'W60_PARAGRAPH_COHESION')
                ORDER BY 1
                """, Map.of(), String.class)).containsExactly(
                "DEMO_READING_W1_CHART@DEMO_WRITING", "DEMO_READING_W2_OPINION@TREES_WRITING",
                "DEMO_WRITING_LINKING@IELTS_6_0_WRITING", "DEMO_WRITING_TOPIC_SENTENCE@TREES_WRITING",
                "DEMO_WRITING_TREND_LANGUAGE@DEMO_WRITING", "G60_PERFECT_TENSES@DEMO_WRITING",
                "TR_W_OPINION@TREES_WRITING", "W60_PARAGRAPH_COHESION@IELTS_6_0_WRITING",
                "W60_T1_KEY_FEATURES@DEMO_WRITING");
    }

    @Test
    void theDuplicateTrendPointIsMergedAndItsReferencesFollowTheSurvivor() {
        assertThat(jdbc.queryForObject("SELECT count(*) FROM knowledge_points WHERE code = 'V60_DATA_TREND_WORDS'",
                Map.of(), Integer.class)).isZero();
        assertThat(jdbc.queryForList("""
                SELECT kp.code FROM lesson_knowledge_points lk JOIN lessons l ON l.id = lk.lesson_id
                JOIN knowledge_points kp ON kp.id = lk.knowledge_point_id
                WHERE l.code = 'W60-1' ORDER BY kp.code
                """, Map.of(), String.class)).containsExactly("DEMO_WRITING_TREND_LANGUAGE", "G60_PERFECT_TENSES");
        // The lesson and its blocks teach the survivor, and the old practice questions of W60-1 are tagged with it.
        assertThat(jdbc.queryForObject("""
                SELECT count(*) FROM lesson_block_knowledge_points lb JOIN lesson_blocks b ON b.id = lb.block_id
                JOIN lessons l ON l.id = b.lesson_id JOIN knowledge_points kp ON kp.id = lb.knowledge_point_id
                WHERE l.code = 'W60-1' AND kp.code = 'DEMO_WRITING_TREND_LANGUAGE'
                """, Map.of(), Integer.class)).isPositive();
        assertThat(jdbc.queryForObject("""
                SELECT count(*) FROM content_packages p JOIN content_package_versions v ON v.id = p.current_published_version_id
                JOIN content_sections s ON s.package_version_id = v.id JOIN section_questions sq ON sq.section_id = s.id
                JOIN question_knowledge_points qk ON qk.question_version_id = sq.question_version_id
                JOIN knowledge_points kp ON kp.id = qk.knowledge_point_id
                WHERE p.code = 'C60-PS-V60-TRENDS' AND kp.code = 'DEMO_WRITING_TREND_LANGUAGE'
                """, Map.of(), Integer.class)).isPositive();
        assertThat(jdbc.queryForList("""
                SELECT name FROM (SELECT DISTINCT kp.id, kp.name FROM knowledge_points kp
                                  JOIN lesson_knowledge_points lk ON lk.knowledge_point_id = kp.id
                                  JOIN lessons l ON l.id = lk.lesson_id WHERE l.code IN (:lessons)) taught
                GROUP BY name HAVING count(*) > 1
                """, Map.of("lessons", ALL_LESSONS), String.class)).isEmpty();
    }

    @Test
    void everyWritingLessonOwnsALanguageSetAndAWritingSetAndTheUnlinkedSetsStay() {
        // Each of the 13 lessons owns exactly two published lesson-linked sets and nothing else hangs off it.
        List<String> expected = ALL_LESSONS.stream()
                .flatMap(code -> java.util.stream.Stream.of("C60-PS-W-" + code + "-LANG", "C60-PS-W-" + code + "-WRITE"))
                .toList();
        assertThat(jdbc.queryForList("""
                SELECT p.code FROM content_packages p JOIN lessons l ON l.id = p.lesson_id
                WHERE l.code IN (:lessons) OR l.topic_id IN (SELECT id FROM topics WHERE code IN (:topics))
                """, Map.of("lessons", ALL_LESSONS, "topics", TOPICS), String.class))
                .hasSize(26).containsExactlyInAnyOrderElementsOf(expected);
        assertThat(jdbc.queryForList("""
                SELECT l.code FROM lessons l WHERE l.code IN (:lessons) AND (
                    SELECT count(*) FROM content_packages p WHERE p.lesson_id = l.id
                      AND p.package_type = 'PRACTICE_SET' AND p.status = 'PUBLISHED'
                      AND p.current_published_version_id IS NOT NULL) <> 2
                """, Map.of("lessons", ALL_LESSONS), String.class)).isEmpty();
        assertThat(jdbc.queryForList("""
                SELECT p.code FROM content_packages p
                WHERE p.code IN ('C60-PS-W60-T1', 'C60-PS-V60-TRENDS', 'C60-PS-TR-W-OPINION', 'TR-PS-WRITING', 'DEMO-LESSON-PS-T2_W')
                  AND p.package_type = 'PRACTICE_SET' AND p.status = 'PUBLISHED' AND p.lesson_id IS NULL AND p.topic_id IS NULL
                  AND (SELECT count(*) FROM content_sections s JOIN section_questions sq ON sq.section_id = s.id
                       WHERE s.package_version_id = p.current_published_version_id) >= 1
                """, Map.of(), String.class)).hasSize(5);
    }

    @Test
    void eachChangHasOnePublishedFinalTestHoldingOneEssayAndTheOldTestsAreArchived() {
        Map<String, String> task = Map.of("TREES_WRITING", "TASK_2", "DEMO_WRITING", "TASK_1", "IELTS_6_0_WRITING", "TASK_2");
        for (String topic : TOPICS) {
            List<Map<String, Object>> tests = jdbc.queryForList("""
                    SELECT p.id AS package_id, p.current_published_version_id AS package_version
                    FROM content_packages p JOIN topics t ON t.id = p.topic_id
                    WHERE t.code = :topic AND p.package_type = 'TOPIC_TEST' AND p.status = 'PUBLISHED'
                    """, Map.of("topic", topic));
            assertThat(tests).as("published final tests of %s", topic).hasSize(1);

            List<Map<String, Object>> questions = jdbc.queryForList("""
                    SELECT qv.id AS version_id, CAST(qv.answer_spec AS text) AS spec, qv.explanation
                    FROM content_sections s JOIN section_questions sq ON sq.section_id = s.id
                    JOIN question_versions qv ON qv.id = sq.question_version_id
                    WHERE s.package_version_id = :version
                    """, Map.of("version", tests.getFirst().get("package_version")));
            assertThat(questions).as("questions of the final test of %s", topic).hasSize(1);
            JsonNode spec = parse((String) questions.getFirst().get("spec"));
            assertThat(spec.path("type").asText()).isEqualTo("ESSAY");
            assertThat(spec.path("task").asText()).isEqualTo(task.get(topic));
            assertThat(spec.path("passBand").asInt()).isEqualTo(6);
            assertThat(spec.path("minWords").asInt()).isEqualTo("TASK_1".equals(task.get(topic)) ? 150 : 250);
            assertThat((String) questions.getFirst().get("explanation")).isNotBlank();
            UUID version = (UUID) questions.getFirst().get("version_id");
            assertThat(distinctPoints(version)).hasSizeBetween(1, 4);
            Integer images = jdbc.queryForObject("""
                    SELECT count(*) FROM content_asset_links link JOIN content_assets asset ON asset.id = link.asset_id
                    WHERE link.question_version_id = :version AND asset.asset_type = 'IMAGE'
                    """, Map.of("version", version), Integer.class);
            if ("TASK_1".equals(task.get(topic))) {
                assertThat(spec.path("chartFacts").asText()).isNotBlank();
                assertThat(images).isEqualTo(1);
            } else {
                assertThat(images).isZero();
            }
            assertThat(jdbc.queryForObject("""
                    SELECT count(*) FROM content_packages p JOIN topics t ON t.id = p.topic_id
                    WHERE t.code = :topic AND p.package_type = 'TOPIC_TEST' AND p.status = 'ARCHIVED'
                    """, Map.of("topic", topic), Integer.class)).as("retired final tests of %s", topic).isPositive();
        }
    }

    @Test
    void everyPrerequisiteBetweenTheChangPointsToAnEarlierChangOrAnEarlierLesson() {
        List<String> broken = jdbc.queryForList("""
                WITH placed AS (
                  SELECT kp.id, kp.code, t.sort_order AS chang_order,
                         (SELECT min(l.sort_order) FROM lesson_knowledge_points lk JOIN lessons l ON l.id = lk.lesson_id
                          WHERE lk.knowledge_point_id = kp.id AND l.topic_id = kp.topic_id) AS lesson_order
                  FROM knowledge_points kp JOIN topics t ON t.id = kp.topic_id WHERE t.code IN (:topics))
                SELECT d.code || ' needs ' || p.code
                FROM knowledge_point_prerequisites link
                JOIN placed d ON d.id = link.knowledge_point_id
                JOIN placed p ON p.id = link.prerequisite_id
                WHERE p.chang_order > d.chang_order OR (p.chang_order = d.chang_order AND p.lesson_order > d.lesson_order)
                ORDER BY 1
                """, Map.of("topics", TOPICS), String.class);
        assertThat(broken).isEmpty();

        assertThat(jdbc.queryForList("""
                SELECT d.code || '<-' || p.code FROM knowledge_point_prerequisites link
                JOIN knowledge_points d ON d.id = link.knowledge_point_id
                JOIN knowledge_points p ON p.id = link.prerequisite_id
                WHERE d.code IN ('DEMO_READING_W2_OPINION', 'W60_T1_KEY_FEATURES')
                ORDER BY 1
                """, Map.of(), String.class)).contains("DEMO_READING_W2_OPINION<-TR_W_OPINION",
                "W60_T1_KEY_FEATURES<-DEMO_READING_W1_CHART", "W60_T1_KEY_FEATURES<-DEMO_WRITING_TREND_LANGUAGE",
                "W60_T1_KEY_FEATURES<-G60_PERFECT_TENSES");
    }

    @Test
    void newQuestionsGetCodesFromTheCounterSoLaterQuestionsDoNotCollide() {
        assertThat(jdbc.queryForObject("""
                SELECT (SELECT next_number FROM code_counters WHERE code_kind = 'QUESTION' AND scope_key = '')
                       > (SELECT max(CAST(substr(code, 3) AS bigint)) FROM questions)
                """, Map.of(), Boolean.class)).isTrue();
        assertThat(jdbc.queryForList("""
                SELECT q.code FROM questions q JOIN question_versions qv ON qv.question_id = q.id
                WHERE qv.id IN (SELECT e.version_id FROM (%s) e) AND (q.status <> 'PUBLISHED'
                      OR q.current_published_version_id IS NULL OR qv.status <> 'PUBLISHED' OR q.code !~ '^Q-[0-9]{6,}$')
                """.formatted(ESSAY_PROMPTS), Map.of("topics", TOPICS), String.class)).isEmpty();
    }

    @Test
    void everyWritingLessonReadsThroughTheLearningContentReader() {
        var reader = new JdbcLearningContentReader(jdbc);
        for (String code : ALL_LESSONS) {
            UUID lesson = jdbc.queryForObject("SELECT id FROM lessons WHERE code = :code", Map.of("code", code), UUID.class);
            LessonContentResult content = reader.publishedLesson(lesson).orElseThrow(
                    () -> new AssertionError("Lesson " + code + " is not readable"));
            assertThat(content.blocks()).as("blocks of %s", code).isNotEmpty();
            long essayBlocks = content.blocks().stream()
                    .filter(block -> block.questions() != null && !block.questions().isEmpty()
                            && LessonBlockKind.classify(block.questions().stream().map(LessonContentResult.Question::spec).toList())
                            == LessonBlockKind.ESSAY)
                    .count();
            assertThat(essayBlocks).as("essay blocks of %s", code).isEqualTo(1);
        }
    }

    /** Every essay-type prompt of a chặng: the essay questions of its lessons' blocks and of its final test. */
    private static final String ESSAY_PROMPTS = """
            SELECT t.id AS topic_id, bq.question_version_id AS version_id
            FROM lessons l JOIN topics t ON t.id = l.topic_id
            JOIN lesson_blocks b ON b.lesson_id = l.id
            JOIN lesson_block_questions bq ON bq.block_id = b.id
            JOIN question_versions qv ON qv.id = bq.question_version_id
            WHERE t.code IN (:topics) AND qv.answer_spec ->> 'type' = 'ESSAY'
            UNION
            SELECT p.topic_id, sq.question_version_id
            FROM content_packages p JOIN content_sections s ON s.package_version_id = p.current_published_version_id
            JOIN section_questions sq ON sq.section_id = s.id
            JOIN question_versions qv ON qv.id = sq.question_version_id
            WHERE p.package_type = 'TOPIC_TEST' AND p.status = 'PUBLISHED'
              AND p.topic_id IN (SELECT id FROM topics WHERE code IN (:topics)) AND qv.answer_spec ->> 'type' = 'ESSAY'
            """;

    private static List<String> lessonCodes(String topic) {
        return jdbc.queryForList("""
                SELECT l.code FROM lessons l JOIN topics t ON t.id = l.topic_id WHERE t.code = :topic ORDER BY l.sort_order
                """, Map.of("topic", topic), String.class);
    }

    private static Set<String> distinctPoints(UUID version) {
        return new HashSet<>(jdbc.queryForList("""
                SELECT kp.code FROM question_knowledge_points qk JOIN knowledge_points kp ON kp.id = qk.knowledge_point_id
                WHERE qk.question_version_id = :version
                """, Map.of("version", version), String.class));
    }

    private static JsonNode parse(String json) {
        try {
            return JSON.readTree(json);
        } catch (Exception e) {
            throw new AssertionError("Not JSON: " + json, e);
        }
    }
}
