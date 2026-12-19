package com.ieltspath.content.infrastructure.persistence;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.ieltspath.content.application.result.LessonContentResult;
import com.ieltspath.content.application.result.LessonPracticeSetResult;
import com.ieltspath.content.application.result.LessonPracticeSetsResult;
import com.ieltspath.content.application.result.LessonSummaryResult;
import com.ieltspath.content.application.result.PackageVersionContentResult;
import com.ieltspath.content.application.result.PracticeSetResult;
import com.ieltspath.content.application.result.TopicSequenceResult;
import com.ieltspath.content.application.usecase.GetLessonContentUseCase;
import com.ieltspath.content.application.usecase.GetPackageVersionContentUseCase;
import com.ieltspath.content.domain.vo.AssetType;
import com.ieltspath.content.domain.vo.BlockType;
import com.ieltspath.content.domain.vo.LessonBlockKind;
import com.ieltspath.content.domain.vo.MediaReferencePolicy;
import com.ieltspath.content.domain.vo.PackageType;
import com.ieltspath.content.domain.vo.QuestionUsageConflict;
import com.ieltspath.content.domain.vo.QuestionPurpose;
import com.ieltspath.content.domain.vo.Skill;
import com.ieltspath.content.infrastructure.persistence.adapter.JdbcLearningContentReader;
import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.postgresql.ds.PGSimpleDataSource;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.jdbc.datasource.SingleConnectionDataSource;
import org.springframework.dao.DataAccessException;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

import java.io.InputStream;
import java.sql.Connection;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.tuple;
import static org.junit.jupiter.api.Assertions.assertThrows;

/** Lesson schema, demo seed and the learning-content queries against a real PostgreSQL migrated to the latest. */
@Testcontainers(disabledWithoutDocker = true)
class LessonPipelineSeedTest {
    private static final UUID DEMO_READING = UUID.fromString("10000000-0000-4000-8000-000000000001");
    private static final ObjectMapper JSON = new ObjectMapper();
    private static final MediaReferencePolicy MEDIA = new MediaReferencePolicy("https://media.example.test/ieltspath");

    @Container
    private static final PostgreSQLContainer<?> POSTGRES = new PostgreSQLContainer<>("postgres:15-alpine");

    private static PGSimpleDataSource dataSource;
    private static NamedParameterJdbcTemplate jdbc;
    private static JdbcLearningContentReader reader;

    @BeforeAll
    static void migrate() {
        dataSource = new PGSimpleDataSource();
        dataSource.setUrl(POSTGRES.getJdbcUrl());
        dataSource.setUser(POSTGRES.getUsername());
        dataSource.setPassword(POSTGRES.getPassword());
        Flyway.configure().dataSource(dataSource).locations("classpath:db/migration").load().migrate();
        jdbc = new NamedParameterJdbcTemplate(dataSource);
        reader = new JdbcLearningContentReader(jdbc);
    }

    // ---- schema ----

    @Test
    void topicTestPackagesMustBelongToATopic() {
        assertThrows(SQLException.class, () -> execute(
                "INSERT INTO content_packages (code, title, package_type) VALUES ('X-NO-TOPIC', 'x', 'TOPIC_TEST')"));
        int topicTest = rollbackAfter(c -> update(c, "INSERT INTO content_packages (code, title, package_type, "
                + "topic_id) VALUES ('X-TOPIC', 'x', 'TOPIC_TEST', '" + DEMO_READING + "')"));
        int lessonPackage = rollbackAfter(c -> update(c,
                "INSERT INTO content_packages (code, title, package_type) VALUES ('LESSON-PKG', 'x', 'LESSON')"));
        assertThat(topicTest).isEqualTo(1);
        assertThat(lessonPackage).isEqualTo(1);
    }

    @Test
    void sharedListeningRecordingIsPremiumForLessonsAndPublicForPlacement() {
        UUID lessonId = UUID.fromString("23000000-0000-4000-8000-030000000001");
        UUID originalAssetId = UUID.fromString("23000000-0000-4000-8000-050000000001");
        UUID placementAssetId = UUID.fromString("2b000000-0000-4000-8000-050000000001");

        var lesson = reader.publishedLesson(lessonId).orElseThrow();
        var lessonAudio = lesson.blocks().stream().filter(block -> block.asset() != null)
                .map(LessonContentResult.Block::asset).filter(asset -> asset.assetType() == AssetType.AUDIO)
                .findFirst().orElseThrow();
        Map<String, Object> lessonAsset = jdbc.getJdbcTemplate().queryForMap(
                "SELECT id, media_reference, access_tier FROM content_assets WHERE id = ?", originalAssetId);
        Map<String, Object> placementAsset = jdbc.getJdbcTemplate().queryForMap("""
                SELECT a.id, a.media_reference, a.access_tier
                FROM content_asset_links al
                JOIN content_assets a ON a.id = al.asset_id
                WHERE al.id = '2b000000-0000-4000-8000-0c0000000001'
                  AND al.section_id = '2b000000-0000-4000-8000-0a0000000001'
                """);
        var placement = new GetPackageVersionContentUseCase(reader, MEDIA).execute(
                UUID.fromString("2b000000-0000-4000-8000-090000000001"));
        String placementAudioUrl = placement.sections().stream().map(PackageVersionContentResult.Section::audio)
                .filter(java.util.Objects::nonNull).map(PackageVersionContentResult.SectionAudio::mediaUrl)
                .findFirst().orElseThrow();

        assertThat(lessonAudio.accessTier().name()).isEqualTo("PREMIUM");
        assertThat(lessonAsset.get("media_reference")).isEqualTo("listening/demo/ls1.mp3");
        assertThat(lessonAsset.get("access_tier")).isEqualTo("PREMIUM");
        assertThat(placementAsset.get("id")).isEqualTo(placementAssetId);
        assertThat(placementAsset.get("media_reference")).isEqualTo("listening/placement/placement-ls1.mp3");
        assertThat(placementAsset.get("access_tier")).isEqualTo("PUBLIC");
        assertThat(placementAudioUrl)
                .isEqualTo("https://media.example.test/ieltspath/listening/placement/placement-ls1.mp3");
    }

    @Test
    void lessonOrderIsUniqueWithinATopic() {
        assertThrows(SQLException.class, () -> execute("INSERT INTO lessons (topic_id, code, title, sort_order) "
                + "VALUES ('" + DEMO_READING + "', 'L1-DUP', 'Duplicate', 1)"));
    }

    // ---- seed ----

    @Test
    void seedMatchesTheMvpSeedContent() throws Exception {
        JsonNode expected;
        try (InputStream in = getClass().getResourceAsStream("/seed/lesson-pipeline-demo-expected.json")) {
            expected = JSON.readTree(in);
        }
        assertThat(expected).hasSize(43);
        for (JsonNode item : expected) {
            UUID versionId = UUID.fromString(item.get("questionVersionId").asText());
            Map<String, Object> row = jdbc.queryForMap("""
                    SELECT qv.stem, qv.options IS NULL AS fill, qv.answer_spec::text AS spec, kp.code AS kp
                    FROM question_versions qv
                    JOIN questions q ON q.current_published_version_id = qv.id AND q.status = 'PUBLISHED'
                    JOIN question_knowledge_points qkp ON qkp.question_version_id = qv.id
                    JOIN knowledge_points kp ON kp.id = qkp.knowledge_point_id
                    WHERE qv.id = :id AND qv.status = 'PUBLISHED'
                    """, Map.of("id", versionId));
            String code = item.get("code").asText();
            assertThat(row.get("stem")).as(code).isEqualTo(item.get("stem").asText());
            assertThat(row.get("kp")).as(code).isEqualTo(item.get("knowledgePointCode").asText());
            assertThat(row.get("fill")).as(code).isEqualTo(item.get("fill").asBoolean());
            JsonNode spec = JSON.readTree((String) row.get("spec"));
            assertThat(grade(spec, item.get("correctResponse").asText())).as(code + " correct answer").isTrue();
            assertThat(grade(spec, "certainly wrong")).as(code + " wrong answer").isFalse();
            assertThat(containerOf(versionId)).as(code).contains(item.get("container").asText());
        }
    }

    @Test
    void everySeedAnswerSpecIsAValidV1Spec() throws Exception {
        assertValidV1Specs("20000000-%", 43);
    }

    @Test
    void premiumTopicSeedAnswerSpecsAreValidV1Specs() throws Exception {
        assertValidV1Specs("24000000-%", 10);
    }

    private static void assertValidV1Specs(String idPattern, int expectedCount) throws Exception {
        List<Map<String, Object>> rows = jdbc.queryForList("""
                SELECT qv.options::text AS options, qv.answer_spec::text AS spec FROM question_versions qv
                WHERE qv.id::text LIKE :idPattern
                """, Map.of("idPattern", idPattern));
        assertThat(rows).hasSize(expectedCount);
        for (Map<String, Object> row : rows) {
            JsonNode spec = JSON.readTree((String) row.get("spec"));
            String type = spec.path("type").asText();
            if (row.get("options") == null) {
                assertThat(type).isEqualTo("FILL");
                assertThat(spec.path("accepted").size()).isPositive();
            } else {
                assertThat(type).isEqualTo("CHOICE");
                List<String> keys = new ArrayList<>();
                JSON.readTree((String) row.get("options")).forEach(o -> keys.add(o.get("optionKey").asText()));
                assertThat(keys).contains(spec.get("correct").asText());
            }
        }
    }

    @Test
    void seededQuestionsHaveOneOwnerAndMockTestsDetectLessonQuestions() {
        List<Map<String, Object>> conflicts = jdbc.queryForList("""
                WITH owners AS (
                    SELECT qv.question_id, 'LESSON' AS owner_type, l.id AS owner_id, l.code AS owner_code
                    FROM lesson_block_questions bq
                    JOIN question_versions qv ON qv.id = bq.question_version_id
                    JOIN lesson_blocks b ON b.id = bq.block_id
                    JOIN lessons l ON l.id = b.lesson_id
                    UNION
                    SELECT qv.question_id, 'PACKAGE' AS owner_type, p.id AS owner_id, p.code AS owner_code
                    FROM section_questions sq
                    JOIN question_versions qv ON qv.id = sq.question_version_id
                    JOIN content_sections s ON s.id = sq.section_id
                    JOIN content_package_versions v ON v.id = s.package_version_id
                    JOIN content_packages p ON p.id = v.package_id
                    WHERE v.status = 'PUBLISHED'
                      AND p.package_type IN ('PRACTICE_SET', 'TOPIC_TEST', 'MOCK_TEST', 'PLACEMENT_TEST')
                )
                SELECT question_id, string_agg(owner_type || ' ' || owner_code, ', '
                                               ORDER BY owner_type, owner_code) AS owners
                FROM owners
                GROUP BY question_id HAVING count(*) > 1
                ORDER BY question_id
                """, Map.of());
        assertThat(conflicts).as("Seed questions with multiple owners").isEmpty();

        List<QuestionUsageConflict> mockConflicts = rollbackAfter(connection -> {
            update(connection, """
                    INSERT INTO content_packages (id, code, title, package_type, status)
                    VALUES ('90000000-0000-4000-8000-000000000001', 'MOCK-LESSON', 'Mock', 'MOCK_TEST', 'PUBLISHED');
                    INSERT INTO content_package_versions (id, package_id, version_number, status)
                    VALUES ('90000000-0000-4000-8000-000000000002', '90000000-0000-4000-8000-000000000001', 1, 'PUBLISHED');
                    UPDATE content_packages SET current_published_version_id = '90000000-0000-4000-8000-000000000002'
                    WHERE id = '90000000-0000-4000-8000-000000000001';
                    INSERT INTO content_sections (id, package_version_id, title, skill, sort_order)
                    VALUES ('90000000-0000-4000-8000-000000000003', '90000000-0000-4000-8000-000000000002', 'S', 'READING', 1);
                    INSERT INTO section_questions (section_id, question_version_id, sort_order)
                    SELECT '90000000-0000-4000-8000-000000000003', bq.question_version_id, 1
                    FROM lesson_block_questions bq
                    JOIN lesson_blocks b ON b.id = bq.block_id
                    JOIN lessons l ON l.id = b.lesson_id
                    WHERE l.code = 'L1' ORDER BY b.sort_order, bq.sort_order LIMIT 1;
                    """);
            UUID mockVersion = UUID.fromString("90000000-0000-4000-8000-000000000002");
            JdbcLearningContentReader sameTransaction = readerOn(connection);
            List<QuestionUsageConflict> lessonConflicts = sameTransaction.questionsUsedElsewhere(mockVersion);
            assertThat(sameTransaction.questionsWithWrongPurpose(mockVersion, QuestionPurpose.EXAM)).hasSize(1);
            update(connection, """
                    UPDATE section_questions SET question_version_id = (
                        SELECT sq.question_version_id FROM section_questions sq
                        JOIN content_sections s ON s.id = sq.section_id
                        JOIN content_package_versions v ON v.id = s.package_version_id
                        JOIN content_packages p ON p.id = v.package_id
                        WHERE p.code = 'PS-KP1-A' ORDER BY sq.sort_order LIMIT 1)
                    WHERE section_id = '90000000-0000-4000-8000-000000000003';
                    """);
            assertThat(sameTransaction.questionsUsedElsewhere(mockVersion)).singleElement().satisfies(conflict -> {
                assertThat(conflict.ownerType()).isEqualTo(QuestionUsageConflict.OwnerType.PACKAGE);
                assertThat(conflict.ownerCode()).isEqualTo("PS-KP1-A");
            });
            UUID kp1 = kpId("DEMO_READING_MAIN_IDEA");
            for (String type : List.of("MOCK_TEST", "PLACEMENT_TEST")) {
                update(connection, "UPDATE content_packages SET package_type = '" + type + "' WHERE code = 'MOCK-LESSON'");
                assertThat(sameTransaction.searchPracticeSets(kp1, List.of(), 3, 10, null))
                        .extracting(PracticeSetResult::code).doesNotContain("PS-KP1-A");
                assertThat(sameTransaction.countEligiblePracticeSets(List.of(kp1), List.of(), 3).get(kp1)).isEqualTo(6);
            }
            update(connection, """
                    INSERT INTO questions (id, code, question_type, skill, purpose)
                    VALUES ('90000000-0000-4000-8000-000000000004', 'Q-PIPELINE-1', 'MULTIPLE_CHOICE', 'READING', 'EXAM');
                    INSERT INTO question_versions (id, question_id, version_number, stem, answer_spec)
                    VALUES ('90000000-0000-4000-8000-000000000005', '90000000-0000-4000-8000-000000000004', 1,
                            'New exam question', '{"type":"CHOICE","correct":"A"}');
                    UPDATE section_questions SET question_version_id = '90000000-0000-4000-8000-000000000005'
                    WHERE section_id = '90000000-0000-4000-8000-000000000003';
                    INSERT INTO content_package_versions (id, package_id, version_number)
                    VALUES ('90000000-0000-4000-8000-000000000006', '90000000-0000-4000-8000-000000000001', 2);
                    INSERT INTO content_sections (id, package_version_id, title, sort_order)
                    VALUES ('90000000-0000-4000-8000-000000000007', '90000000-0000-4000-8000-000000000006', 'S2', 1);
                    INSERT INTO question_versions (id, question_id, version_number, stem, answer_spec)
                    VALUES ('90000000-0000-4000-8000-000000000008', '90000000-0000-4000-8000-000000000004', 2,
                            'Revised exam question', '{"type":"CHOICE","correct":"A"}');
                    INSERT INTO section_questions (section_id, question_version_id, sort_order)
                    VALUES ('90000000-0000-4000-8000-000000000007', '90000000-0000-4000-8000-000000000008', 1);
                    """);
            UUID newQuestion = UUID.fromString("90000000-0000-4000-8000-000000000004");
            UUID newVersion = UUID.fromString("90000000-0000-4000-8000-000000000005");
            UUID samePackageVersion = UUID.fromString("90000000-0000-4000-8000-000000000006");
            assertThat(sameTransaction.questionsUsedElsewhere(mockVersion)).isEmpty();
            assertThat(sameTransaction.questionsUsedElsewhere(samePackageVersion)).isEmpty();
            assertThat(sameTransaction.questionsWithWrongPurpose(mockVersion, QuestionPurpose.EXAM)).isEmpty();
            assertThat(sameTransaction.questionsWithWrongPurpose(mockVersion, QuestionPurpose.LEARNING))
                    .hasSize(1);
            assertThat(sameTransaction.questionVersionsReservedForLearning(List.of(newVersion)))
                    .containsExactly(newVersion);
            update(connection, """
                    INSERT INTO content_packages (id, code, title, package_type)
                    VALUES ('90000000-0000-4000-8000-000000000009', 'MOCK-OTHER', 'Other', 'MOCK_TEST');
                    UPDATE content_package_versions SET package_id = '90000000-0000-4000-8000-000000000009'
                    WHERE id = '90000000-0000-4000-8000-000000000006';
                    """);
            assertThat(sameTransaction.questionsUsedElsewhere(mockVersion)).isEmpty();
            update(connection, "UPDATE content_package_versions SET status = 'PUBLISHED' WHERE id = '" + samePackageVersion + "'");
            assertThat(sameTransaction.questionsUsedElsewhere(mockVersion))
                    .singleElement().satisfies(conflict -> {
                        assertThat(conflict.questionId()).isEqualTo(newQuestion);
                        assertThat(conflict.ownerType()).isEqualTo(QuestionUsageConflict.OwnerType.PACKAGE);
                        assertThat(conflict.ownerCode()).isEqualTo("MOCK-OTHER");
                        assertThat(conflict.questionCode()).isNotBlank();
                    });
            return lessonConflicts;
        });
        assertThat(mockConflicts).singleElement().satisfies(conflict -> {
            assertThat(conflict.questionId()).isNotNull();
            assertThat(conflict.ownerType()).isEqualTo(QuestionUsageConflict.OwnerType.LESSON);
            assertThat(conflict.ownerCode()).isEqualTo("L1");
        });
    }

    @Test
    void seedQuestionsMatchTheirOwnersPurposeAndPublishingLocksHoldUntilRollback() {
        List<UUID> wrongPurpose = jdbc.queryForList("""
                SELECT q.id FROM lesson_block_questions bq
                JOIN question_versions qv ON qv.id = bq.question_version_id
                JOIN questions q ON q.id = qv.question_id WHERE q.purpose <> 'LEARNING'
                UNION
                SELECT q.id FROM section_questions sq
                JOIN question_versions qv ON qv.id = sq.question_version_id
                JOIN questions q ON q.id = qv.question_id
                JOIN content_sections s ON s.id = sq.section_id
                JOIN content_package_versions v ON v.id = s.package_version_id
                JOIN content_packages p ON p.id = v.package_id
                WHERE v.status = 'PUBLISHED'
                  AND p.package_type IN ('PRACTICE_SET', 'TOPIC_TEST', 'MOCK_TEST', 'PLACEMENT_TEST')
                  AND q.purpose <> CASE p.package_type WHEN 'MOCK_TEST' THEN 'EXAM'
                                                       WHEN 'PLACEMENT_TEST' THEN 'PLACEMENT'
                                                       ELSE 'LEARNING' END
                """, Map.of(), UUID.class);
        assertThat(wrongPurpose).as("Seed questions with incorrect purpose").isEmpty();
        UUID versionId = reader.publishedTestPackages(DEMO_READING).get(0).packageVersionId();
        rollbackAfter(first -> {
            readerOn(first).lockQuestionsForPublishing(versionId);
            rollbackAfter(second -> {
                update(second, "SET LOCAL lock_timeout = '100ms'");
                DataAccessException lockFailure = assertThrows(DataAccessException.class,
                        () -> readerOn(second).lockQuestionsForPublishing(versionId));
                assertThat(lockFailure.getMostSpecificCause()).isInstanceOf(SQLException.class);
                assertThat(((SQLException) lockFailure.getMostSpecificCause()).getSQLState()).isEqualTo("55P03");
                return null;
            });
            return null;
        });
        rollbackAfter(connection -> {
            readerOn(connection).lockQuestionsForPublishing(versionId);
            return null;
        });
    }

    @Test
    void questionPurposeMigrationBackfillsExistingExamQuestionsAndDefaultsNewQuestions() throws Exception {
        try {
            Flyway.configure().dataSource(dataSource).schemas("purpose_backfill").defaultSchema("purpose_backfill")
                    .locations("classpath:db/migration").target("16").load().migrate();
            try (Connection connection = dataSource.getConnection()) {
                update(connection, """
                        SET search_path TO purpose_backfill;
                        INSERT INTO content_packages (id, code, title, package_type)
                        VALUES ('90000000-0000-4000-8000-000000000001', 'OLD-MOCK', 'Mock', 'MOCK_TEST');
                        INSERT INTO content_package_versions (id, package_id, version_number)
                        VALUES ('90000000-0000-4000-8000-000000000002', '90000000-0000-4000-8000-000000000001', 1);
                        INSERT INTO content_sections (id, package_version_id, title, sort_order)
                        VALUES ('90000000-0000-4000-8000-000000000003', '90000000-0000-4000-8000-000000000002', 'S', 1);
                        INSERT INTO questions (id, question_type)
                        VALUES ('90000000-0000-4000-8000-000000000004', 'MULTIPLE_CHOICE');
                        INSERT INTO question_versions (id, question_id, version_number, stem, answer_spec)
                        VALUES ('90000000-0000-4000-8000-000000000005', '90000000-0000-4000-8000-000000000004', 1,
                                'Legacy exam question', '{"type":"CHOICE","correct":"A"}');
                        INSERT INTO section_questions (section_id, question_version_id, sort_order)
                        VALUES ('90000000-0000-4000-8000-000000000003', '90000000-0000-4000-8000-000000000005', 1);
                        """);
            }
            Flyway.configure().dataSource(dataSource).schemas("purpose_backfill").defaultSchema("purpose_backfill")
                    .locations("classpath:db/migration").load().migrate();
            assertThat(jdbc.queryForObject("SELECT purpose FROM purpose_backfill.questions WHERE id = :id",
                    Map.of("id", UUID.fromString("90000000-0000-4000-8000-000000000004")), String.class)).isEqualTo("EXAM");
            execute("INSERT INTO purpose_backfill.questions (id, code, question_type) "
                    + "VALUES ('90000000-0000-4000-8000-000000000006', 'Q-PURPOSE-NEW', 'MULTIPLE_CHOICE')");
            assertThat(jdbc.queryForObject("SELECT purpose FROM purpose_backfill.questions WHERE id = :id",
                    Map.of("id", UUID.fromString("90000000-0000-4000-8000-000000000006")), String.class)).isEqualTo("LEARNING");
            assertThrows(SQLException.class, () -> execute("UPDATE purpose_backfill.questions SET purpose = 'INVALID'"));
        } finally {
            execute("DROP SCHEMA IF EXISTS purpose_backfill CASCADE");
        }
    }

    @Test
    void practiceSetQuestionsAreNeverLessonOrTestQuestions() {
        Integer overlap = jdbc.queryForObject("""
                SELECT count(*) FROM section_questions sq
                JOIN content_sections s ON s.id = sq.section_id
                JOIN content_package_versions v ON v.id = s.package_version_id
                JOIN content_packages p ON p.id = v.package_id
                WHERE p.package_type = 'PRACTICE_SET'
                  AND (sq.question_version_id IN (SELECT question_version_id FROM lesson_block_questions)
                       OR sq.question_version_id IN (
                           SELECT tsq.question_version_id FROM section_questions tsq
                           JOIN content_sections ts ON ts.id = tsq.section_id
                           JOIN content_package_versions tv ON tv.id = ts.package_version_id
                           JOIN content_packages tp ON tp.id = tv.package_id
                           WHERE tp.package_type = 'TOPIC_TEST'))
                """, Map.of(), Integer.class);
        assertThat(overlap).isZero();
    }

    // ---- reads ----

    @Test
    void topicSequenceListsEachSkillsTopicsWithLessonsAndTheirActiveKnowledgePoints() {
        List<TopicSequenceResult> sequence = reader.topicSequence(3);

        // Each skill runs through the courses by band, and each course's chặng in teaching order.
        List<String> listening = List.of("FOUNDATION_LISTENING", "FOUNDATION_LISTENING_PLACES",
                "FOUNDATION_LISTENING_ROUTINES", "IELTS_5_0_LISTENING_EVERYDAY", "IELTS_5_0_LISTENING_PREDICT",
                "IELTS_5_0_LISTENING_FORMS", "IELTS_5_0_LISTENING_CHOICE", "IELTS_5_0_LISTENING_TALKS",
                "DEMO_LISTENING", "TREES_LISTENING", "IELTS_6_0_LISTENING", "LISTENING_6_5_DETAIL",
                "IELTS_7_0_LISTENING", "IELTS_8_0_LISTENING_IMPLIED", "IELTS_8_0_LISTENING_LECTURE");
        List<String> readingTopics = List.of("FOUNDATION_READING_BASICS", "FOUNDATION_READING",
                "FOUNDATION_READING_MESSAGES", "IELTS_5_0_READING_SKIM", "IELTS_5_0_READING_SHORT_ANSWER",
                "IELTS_5_0_READING_FORMATS", "IELTS_5_0_READING_COMPLETION", "IELTS_5_0_READING_LONGER",
                "DEMO_READING", "TREES_READING", "TFNG_SKILLS", "PREMIUM_MATCHING_INFO",
                "PREMIUM_SENTENCE_COMPLETION", "IELTS_6_0_READING", "READING_6_5_INFERENCE", "IELTS_7_0_READING",
                "IELTS_8_0_READING_INFERENCE", "IELTS_8_0_READING_TIMED");
        List<String> writing = List.of("FOUNDATION_WRITING", "FOUNDATION_WRITING_GRAMMAR",
                "FOUNDATION_WRITING_MESSAGES", "IELTS_5_0_GRAMMAR", "IELTS_5_0_VOCABULARY", "IELTS_5_0_WRITING",
                "IELTS_5_0_WRITING_DATA", "TREES_WRITING", "DEMO_WRITING", "IELTS_6_0_WRITING",
                "WRITING_6_5_DISCUSSION", "IELTS_7_0_WRITING", "IELTS_8_0_WRITING_STYLE", "IELTS_8_0_WRITING_ARGUMENT");
        // Speaking has five chặng in the 6.0 course and one in the 7.0 course, between Reading and Writing.
        List<String> speaking = List.of("IELTS_6_0_SPEAKING", "IELTS_6_0_SPEAKING_PART1", "IELTS_6_0_SPEAKING_PART2",
                "IELTS_6_0_SPEAKING_PART3", "IELTS_6_0_SPEAKING_LANGUAGE", "SPEAKING_FRAMEWORK");
        List<String> expected = new ArrayList<>(listening);
        expected.addAll(readingTopics);
        expected.addAll(speaking);
        expected.addAll(writing);
        assertThat(sequence).extracting(TopicSequenceResult::code).containsExactlyElementsOf(expected);
        int readingEnd = listening.size() + readingTopics.size();
        assertThat(sequence.subList(0, listening.size())).allMatch(entry -> entry.skill() == Skill.LISTENING);
        assertThat(sequence.subList(listening.size(), readingEnd)).allMatch(entry -> entry.skill() == Skill.READING);
        assertThat(sequence.subList(readingEnd, readingEnd + speaking.size()))
                .allMatch(entry -> entry.skill() == Skill.SPEAKING);
        assertThat(sequence.subList(readingEnd + speaking.size(), sequence.size()))
                .allMatch(entry -> entry.skill() == Skill.WRITING);
        // Every chặng, Speaking's included, ends with a final test.
        assertThat(sequence).allMatch(TopicSequenceResult::hasTopicTest);
        // The lower-band Reading course keeps its paid topics after its free topics.
        assertThat(sequence).extracting(TopicSequenceResult::requiredFeatureKey)
                .containsOnlyNulls();
        assertThat(sequence).allMatch(entry -> entry.course().hasCourseTest());
        assertThat(topic(sequence, "READING_6_5_INFERENCE").course().bandLevel()).isEqualByComparingTo("7.0");
        assertThat(topic(sequence, "DEMO_READING").course().bandLevel()).isEqualByComparingTo("6.0");
        assertThat(topic(sequence, "IELTS_6_0_SPEAKING").course().bandLevel()).isEqualByComparingTo("6.0");
        TopicSequenceResult reading = topic(sequence, "DEMO_READING");
        assertThat(reading.knowledgePoints()).extracting(TopicSequenceResult.KnowledgePointEntry::code)
                .containsExactly("DEMO_READING_MAIN_IDEA", "DR_IDEA_OR_DETAIL", "DR_TOPIC_SENTENCE",
                        "DR_MATCHING_HEADINGS");
        assertThat(reading.knowledgePoints()).allMatch(TopicSequenceResult.KnowledgePointEntry::hasPracticeSet);
        // IELTS 6.0 Writing is three chặng by task type; each point lives in the chặng that teaches it first and the
        // five rubric-criterion points sit in the last chặng. Every one of them has a practice set.
        assertThat(topic(sequence, "TREES_WRITING").knowledgePoints())
                .extracting(TopicSequenceResult.KnowledgePointEntry::code, TopicSequenceResult.KnowledgePointEntry::hasPracticeSet)
                .contains(tuple("DEMO_WRITING_TOPIC_SENTENCE", true), tuple("TR_W_OPINION", true),
                        tuple("DEMO_READING_W2_OPINION", true));
        assertThat(topic(sequence, "DEMO_WRITING").knowledgePoints())
                .extracting(TopicSequenceResult.KnowledgePointEntry::code, TopicSequenceResult.KnowledgePointEntry::hasPracticeSet)
                .containsExactly(tuple("DEMO_READING_W1_CHART", true), tuple("W60_T1_KEY_FEATURES", true),
                        tuple("G60_PERFECT_TENSES", true), tuple("DEMO_WRITING_TREND_LANGUAGE", true));
        assertThat(topic(sequence, "IELTS_6_0_WRITING").knowledgePoints())
                .extracting(TopicSequenceResult.KnowledgePointEntry::code, TopicSequenceResult.KnowledgePointEntry::hasPracticeSet)
                .contains(tuple("DEMO_WRITING_LINKING", true), tuple("W60_PARAGRAPH_COHESION", true),
                        tuple("DEMO_WRITING_CRITERION_TA", true), tuple("DEMO_WRITING_CRITERION_TR", true),
                        tuple("DEMO_WRITING_CRITERION_CC", true), tuple("DEMO_WRITING_CRITERION_LR", true),
                        tuple("DEMO_WRITING_CRITERION_GRA", true));
        assertThat(topic(sequence, "TFNG_SKILLS").knowledgePoints()).singleElement()
                .satisfies(kp -> {
                    assertThat(kp.code()).isEqualTo("TFNG_FALSE_VS_NOT_GIVEN");
                    // V16 gave TF1 its first practice set.
                    assertThat(kp.hasPracticeSet()).isTrue();
                });
    }

    @Test
    void writingEssaysMovedToTheirOwnTopicKeepingTheirBlockIds() {
        UUID w1 = lessonId("W1");
        UUID w2 = lessonId("W2");
        // The essay blocks keep their ids; each lesson later gained an auto-graded exercise block after its essay,
        // and then a vocabulary block.
        assertThat(blockIds(w1)).containsExactly(UUID.fromString("22000000-0000-4000-8000-040000000001"),
                UUID.fromString("22000000-0000-4000-8000-040000000002"),
                UUID.fromString("35000000-0000-4000-8000-040000000001"),
                UUID.fromString("bfd1e280-012d-57db-83e8-6f20915fdff1"));
        assertThat(blockIds(w2)).containsExactly(UUID.fromString("21000000-0000-4000-8000-040000000001"),
                UUID.fromString("21000000-0000-4000-8000-040000000002"),
                UUID.fromString("35000000-0000-4000-8000-040000000002"),
                UUID.fromString("bd306828-3823-582a-9732-f4823b42e847"));
        assertThat(reader.publishedLesson(w1).orElseThrow().knowledgePointIds())
                .containsExactly(kpId("DEMO_READING_W1_CHART"));
        assertThat(reader.publishedLesson(w2).orElseThrow().knowledgePointIds())
                .containsExactly(kpId("DEMO_READING_W2_OPINION"));

        // Reading lessons keep their three original blocks plus the supplemental vocabulary block.
        for (String code : List.of("L3", "L4")) {
            UUID lessonId = lessonId(code);
            assertThat(blockIds(lessonId)).as(code).hasSize(4);
            assertThat(reader.publishedLesson(lessonId).orElseThrow().knowledgePointIds()).as(code)
                    .doesNotContain(kpId("DEMO_READING_W1_CHART"), kpId("DEMO_READING_W2_OPINION"));
        }
        assertThat(reader.topicSequence(3)).allSatisfy(topic -> assertThat(topic.skill()).as(topic.code()).isNotNull());
        assertThat(jdbc.queryForList("SELECT code FROM topics WHERE skill IS NULL AND id IN "
                + "(SELECT topic_id FROM lessons WHERE status = 'PUBLISHED')", Map.of(), String.class)).isEmpty();
    }

    @Test
    void everyLessonPracticeSetStaysWithinTheSkillsItsLessonTeaches() {
        // A lesson may teach several skills; its Practice may only measure skills the lesson teaches.
        List<Map<String, Object>> practiceSets = jdbc.queryForList("""
                SELECT p.code, p.current_published_version_id AS version_id, p.lesson_id
                FROM content_packages p
                WHERE p.package_type = 'PRACTICE_SET' AND p.status = 'PUBLISHED' AND p.lesson_id IS NOT NULL
                """, Map.of());

        assertThat(practiceSets).isNotEmpty();
        assertThat(practiceSets).filteredOn(row -> reader.packageVersionLeavesLessonSkills(
                        (UUID) row.get("version_id"), (UUID) row.get("lesson_id")))
                .extracting(row -> row.get("code")).isEmpty();
    }

    @Test
    void topicSkillAcceptsOnlyOneOfTheFourSkills() {
        assertThrows(SQLException.class, () -> execute(
                "UPDATE topics SET skill = 'ALL' WHERE id = '" + DEMO_READING + "'"));
    }

    @Test
    void aPracticeSetBelowTheMinimumIsNeverFound() {
        // KP5 gets one extra one-question practice set; it stays below the default minimum of three questions.
        List<String> found = rollbackAfter(connection -> {
            update(connection, """
                    INSERT INTO content_packages (id, code, title, package_type, status)
                    VALUES ('90000000-0000-4000-8000-000000000001', 'PS-TINY', 'Tiny', 'PRACTICE_SET', 'PUBLISHED');
                    INSERT INTO content_package_versions (id, package_id, version_number, status)
                    VALUES ('90000000-0000-4000-8000-000000000002', '90000000-0000-4000-8000-000000000001', 1, 'PUBLISHED');
                    UPDATE content_packages SET current_published_version_id = '90000000-0000-4000-8000-000000000002'
                    WHERE id = '90000000-0000-4000-8000-000000000001';
                    INSERT INTO content_sections (id, package_version_id, title, skill, sort_order)
                    VALUES ('90000000-0000-4000-8000-000000000003', '90000000-0000-4000-8000-000000000002', 'S', 'READING', 1);
                    INSERT INTO questions (id, code, question_type, skill, status)
                    VALUES ('90000000-0000-4000-8000-000000000004', 'Q-PIPELINE-3', 'MULTIPLE_CHOICE', 'READING', 'PUBLISHED');
                    INSERT INTO question_versions (id, question_id, version_number, stem, answer_spec, status)
                    VALUES ('90000000-0000-4000-8000-000000000005', '90000000-0000-4000-8000-000000000004', 1, 'S',
                            '{"type":"CHOICE","correct":"A"}', 'PUBLISHED');
                    INSERT INTO question_knowledge_points (question_version_id, knowledge_point_id)
                    SELECT '90000000-0000-4000-8000-000000000005', id FROM knowledge_points
                    WHERE code = 'TFNG_FALSE_VS_NOT_GIVEN';
                    INSERT INTO section_questions (section_id, question_version_id, sort_order)
                    VALUES ('90000000-0000-4000-8000-000000000003', '90000000-0000-4000-8000-000000000005', 1);
                    """);
            JdbcLearningContentReader sameTransaction = readerOn(connection);
            return sameTransaction.searchPracticeSets(kpId("TFNG_FALSE_VS_NOT_GIVEN"), List.of(), 3, 10, null).stream()
                    .map(PracticeSetResult::code).toList();
        });
        assertThat(found).doesNotContain("PS-TINY");
    }

    @Test
    void practiceSetSearchHonoursExclusionsAndSkipsTheOneQuestionDemoPackage() {
        UUID kp2 = kpId("DR_IDEA_OR_DETAIL");
        List<PracticeSetResult> availableKp2 = reader.searchPracticeSets(kp2, List.of(), 3, 10, null);
        assertThat(availableKp2).extracting(PracticeSetResult::code)
                .containsExactly("PS-KP2-A", "PS-KP2-B", "PS-TRAP-DETAIL_AS_MAIN_IDEA-1",
                        "PS-TRAP-DETAIL_AS_MAIN_IDEA-2", "PS-TRAP-DETAIL_AS_MAIN_IDEA-3",
                        "PS-TRAP-DETAIL_AS_MAIN_IDEA-4", "PS-TRAP-DETAIL_AS_MAIN_IDEA-5",
                        "PS-TRAP-DETAIL_AS_MAIN_IDEA-6", "PS-TRAP-MAIN_IDEA_TOO_BROAD-1",
                        "PS-TRAP-MAIN_IDEA_TOO_BROAD-2");
        assertThat(availableKp2.subList(0, 2)).extracting(PracticeSetResult::questionCount)
                .containsExactly(4, 4);
        assertThat(availableKp2.subList(2, 10)).allSatisfy(set -> assertThat(set.questionCount()).isGreaterThanOrEqualTo(3));
        assertThat(availableKp2).filteredOn(set -> set.band() != null)
                .allSatisfy(set -> assertThat(set.band()).isEqualByComparingTo("6.0"));
        assertThat(availableKp2).extracting(PracticeSetResult::requiredFeatureKey).containsOnlyNulls();

        List<UUID> excluded = new ArrayList<>();
        List<String> selectedWithExclusions = new ArrayList<>();
        for (int i = 0; i < availableKp2.size(); i++) {
            PracticeSetResult next = reader.searchPracticeSets(kp2, excluded, 3, 1, null).get(0);
            selectedWithExclusions.add(next.code());
            excluded.add(next.packageId());
        }
        assertThat(selectedWithExclusions).containsExactlyElementsOf(availableKp2.stream()
                .map(PracticeSetResult::code).toList());
        // The four-question sets that do not fit the first page come next, and the three-question sets last.
        assertThat(reader.searchPracticeSets(kp2, excluded, 3, 10, null)).extracting(PracticeSetResult::code)
                .containsExactly("PS-TRAP-MAIN_IDEA_TOO_BROAD-3", "PS-TRAP-MAIN_IDEA_TOO_BROAD-4",
                        "PS-TRAP-WRONG_DETAIL_SELECTED-1", "PS-TRAP-WRONG_DETAIL_SELECTED-2",
                        "PS-TRAP-WRONG_DETAIL_SELECTED-3", "PS-TRAP-WRONG_DETAIL_SELECTED-4",
                        "PS-KP2-C", "PS-KP2-D");

        PracticeSetResult first = availableKp2.get(0);
        assertThat(first.questionCount()).isEqualTo(4);
        assertThat(first.matchedQuestionCount()).isEqualTo(4);

        List<PracticeSetResult> kp1 = reader.searchPracticeSets(kpId("DEMO_READING_MAIN_IDEA"), List.of(), 3, 10, null);
        // Four-question sets come first; the three-question sets retain package-id ordering.
        assertThat(kp1).extracting(PracticeSetResult::code)
                .containsExactly("PS-KP1-A", "PS-KP1-B", "PS-KP1-E", "PS-KP1-C", "PS-KP1-D",
                        "DEMO-PS-MAIN_IDEA-6", "DEMO-PS-MAIN_IDEA-7");
    }

    @Test
    void aPreferredLessonsPracticeSetsComeFirstAndTheRestKeepTheirOrder() {
        List<String> codes = rollbackAfter(connection -> {
            update(connection, "UPDATE content_packages SET lesson_id = '" + lessonId("L4") + "' WHERE code = 'PS-KP1-D'");
            // A set without a lesson keeps its place by matching questions, ahead of smaller sets of other lessons.
            update(connection, "UPDATE content_packages SET lesson_id = NULL WHERE code = 'PS-KP1-A'");
            return readerOn(connection).searchPracticeSets(kpId("DEMO_READING_MAIN_IDEA"), List.of(), 3, 10,
                    lessonId("L4")).stream().map(PracticeSetResult::code).toList();
        });
        assertThat(codes).containsExactly("PS-KP1-D", "PS-KP1-A", "PS-KP1-B", "PS-KP1-E", "PS-KP1-C",
                "DEMO-PS-MAIN_IDEA-6", "DEMO-PS-MAIN_IDEA-7");
    }

    @Test
    void practiceSetsBelongToTheEarliestLessonTeachingTheirKnowledgePoint() {
        Map<String, String> lessonOfPackage = new java.util.TreeMap<>();
        // The course ladder seed (Foundation to 8.0) is held to the same rule by CourseLadderSeedTest.
        jdbc.query("""
                SELECT p.code, l.code AS lesson FROM content_packages p JOIN lessons l ON l.id = p.lesson_id
                WHERE p.package_type = 'PRACTICE_SET'
                  AND left(p.id::text, 4) NOT IN ('cf08', 'c508', 'c608', 'c708', 'c808', 'e108', 'e208')
                """, Map.of(), rs -> {
            lessonOfPackage.put(rs.getString("code"), rs.getString("lesson"));
        });
        Map<String, String> expectedLessonOfPackage = new java.util.TreeMap<>(Map.ofEntries(
                Map.entry("PS-KP1-A", "L2"), Map.entry("PS-KP1-B", "L2"), Map.entry("PS-KP1-C", "L2"),
                Map.entry("PS-KP1-D", "L2"), Map.entry("PS-KP1-E", "L2"),
                Map.entry("PS-KP2-A", "L3"), Map.entry("PS-KP2-B", "L3"), Map.entry("PS-KP2-D", "L3"),
                Map.entry("PS-KP3-A", "L1"), Map.entry("PS-KP4-A", "L4"), Map.entry("PS-NUM", "LS1"),
                Map.entry("PS-SPELL", "LS1"), Map.entry("PS-PARA", "LS2"), Map.entry("PS-TRAP", "LS2"),
                Map.entry("PS-TF-A", "TF1"), Map.entry("PS-PM1-A", "PM1"), Map.entry("PS-PM2-A", "PM2"),
                Map.entry("PS-PS1-A", "PS1"), Map.entry("PS-PS2-A", "PS2"),
                Map.entry("PS-KP3-B", "L1"), Map.entry("PS-KP3-C", "L1"), Map.entry("PS-KP3-D", "L1"),
                Map.entry("PS-KP2-C", "L3"), Map.entry("PS-KP4-B", "L4"), Map.entry("PS-KP4-C", "L4"),
                Map.entry("PS-KP4-D", "L4"), Map.entry("PS-TF-B", "TF1"),
                Map.entry("PS-TF-C", "TF1"), Map.entry("PS-PM1-B", "PM1"), Map.entry("PS-PM2-B", "PM2"),
                Map.entry("PS-PS1-B", "PS1"), Map.entry("PS-PS2-B", "PS2"),
                Map.entry("R65-PS-INFERENCE", "R65-I1"), Map.entry("R65-PS-PARAPHRASE", "R65-I1"),
                Map.entry("L65-PS-CORRECTION", "L65-1"), Map.entry("L65-PS-PURPOSE", "L65-1"),
                Map.entry("TR-PS-READING", "T1"), Map.entry("TR-PS-LISTENING", "T1_L"),
                Map.entry("TR-PS-MIXED", "T1"), Map.entry("TR-PS-T2-READING", "T2"),
                Map.entry("SPK-PS-1", "S55-1"), Map.entry("SPK-PS-2", "S60-1"),
                Map.entry("SPK-PS-3", "S60-2"), Map.entry("SPK-PS-4", "S65-1"), Map.entry("SPK-PS-PR", "SPK-PR-1"),
                Map.entry("SPK-REC-1", "S55-1"), Map.entry("SPK-REC-2", "S60-1"),
                Map.entry("SPK-REC-3", "S60-2"), Map.entry("SPK-REC-4", "S65-1"),
                Map.entry("DEMO-LESSON-PS-T2_L", "T2_L"),
                Map.entry("S6-1-PS", "S6-1"), Map.entry("S6-1-REC", "S6-1"),
                Map.entry("S6-2-PS", "S6-2"), Map.entry("S6-2-REC", "S6-2"),
                Map.entry("S6-3-PS", "S6-3"), Map.entry("S6-3-REC", "S6-3"),
                Map.entry("S6-4-PS", "S6-4"), Map.entry("S6-4-REC", "S6-4"),
                Map.entry("S6-5-PS", "S6-5"), Map.entry("S6-5-REC", "S6-5"),
                Map.entry("S6-6-PS", "S6-6"), Map.entry("S6-6-REC", "S6-6"),
                Map.entry("S6-7-PS", "S6-7"), Map.entry("S6-7-REC", "S6-7"),
                Map.entry("S6-8-PS", "S6-8"), Map.entry("S6-8-REC", "S6-8"),
                Map.entry("S6-9-PS", "S6-9"), Map.entry("S6-9-REC", "S6-9"),
                Map.entry("S6-10-PS", "S6-10"), Map.entry("S6-10-REC", "S6-10"),
                Map.entry("S6-11-PS", "S6-11"), Map.entry("S6-11-REC", "S6-11"),
                Map.entry("S6-12-PS", "S6-12"), Map.entry("S6-12-REC", "S6-12"),
                Map.entry("S6-13-PS", "S6-13"), Map.entry("S6-13-REC", "S6-13"),
                Map.entry("S6-14-PS", "S6-14"), Map.entry("S6-14-REC", "S6-14"),
                Map.entry("S6-15-PS", "S6-15"), Map.entry("S6-15-REC", "S6-15"),
                Map.entry("S6-16-PS", "S6-16"), Map.entry("S6-16-REC", "S6-16"),
                Map.entry("S6-17-PS", "S6-17"), Map.entry("S6-17-REC", "S6-17"),
                Map.entry("S6-18-PS", "S6-18"), Map.entry("S6-18-REC", "S6-18"),
                Map.entry("S6-19-PS", "S6-19"), Map.entry("S6-19-REC", "S6-19")));
        // Each IELTS 6.0 Writing lesson owns a language set and a short or full writing set.
        for (String writingLesson : List.of("W3", "T1_W", "W2", "W60-4", "W1", "W5", "W60-1", "W60-2", "W60-5", "W4",
                "W60-3", "T2_W", "W60-6")) {
            expectedLessonOfPackage.put("C60-PS-W-" + writingLesson + "-LANG", writingLesson);
            expectedLessonOfPackage.put("C60-PS-W-" + writingLesson + "-WRITE", writingLesson);
        }
        assertThat(lessonOfPackage).containsExactlyEntriesOf(expectedLessonOfPackage);
        // The one-question V4 demo package is too small to be anyone's Practice.
        assertThat(jdbc.queryForObject("SELECT lesson_id FROM content_packages WHERE code = 'DEMO_MAIN_FLOW_READING'",
                Map.of(), UUID.class)).isNull();
        assertThrows(SQLException.class, () -> execute("UPDATE content_packages SET lesson_id = '" + lessonId("L1")
                + "' WHERE package_type = 'TOPIC_TEST'"));
    }

    @Test
    void everySpeakingLessonHasARecordedAnswerSetOfOneQuestionOnItsOwnKnowledgePoint() {
        for (String lesson : List.of("S55-1", "S60-1", "S60-2", "S65-1")) {
            var sets = reader.lessonPracticeSets(lessonId(lesson)).stream()
                    .filter(set -> set.code().startsWith("SPK-REC-")).toList();
            assertThat(sets).hasSize(1);
            assertThat(sets.getFirst().questionCount()).isEqualTo(1);
            assertThat(sets.getFirst().knowledgePointIds()).hasSize(1);
        }
        // The recorded answer is graded by the AI from its answer spec; a published question of this kind has no options.
        List<String> specs = jdbc.queryForList("""
                SELECT qv.answer_spec::text FROM question_versions qv JOIN questions q ON q.id = qv.question_id
                WHERE q.question_type = 'SPEAKING' AND qv.stem LIKE 'Describe what you usually do at weekends%'
                """, Map.of(), String.class);
        assertThat(specs).singleElement().asString().contains("\"type\": \"SPEAKING\"").contains("\"passBand\": 5.5");
        assertThat(jdbc.queryForObject("SELECT count(*) FROM speaking_criterion_knowledge_points", Map.of(), Integer.class))
                .isEqualTo(4);
    }

    @Test
    void theFourSpeakingCriterionPointsTakeEvidenceAgainAndAreFullyDescribed() {
        var rows = jdbc.queryForList("""
                SELECT code, status, cefr_level, can_do FROM knowledge_points
                WHERE code LIKE 'DEMO_SPEAKING_CRITERION_%' ORDER BY code
                """, Map.of());

        assertThat(rows).extracting(row -> row.get("code")).containsExactly("DEMO_SPEAKING_CRITERION_FC",
                "DEMO_SPEAKING_CRITERION_GRA", "DEMO_SPEAKING_CRITERION_LR", "DEMO_SPEAKING_CRITERION_PR");
        assertThat(rows).allSatisfy(row -> {
            assertThat(row.get("status")).isEqualTo("ACTIVE");
            assertThat(row.get("cefr_level")).isNotNull();
            assertThat((String) row.get("can_do")).isNotBlank();
        });
        // The rubric still maps each criterion code to its point, which is how a grade names the point.
        assertThat(jdbc.queryForList("""
                SELECT s.criterion_code FROM speaking_criterion_knowledge_points s
                JOIN knowledge_points kp ON kp.id = s.knowledge_point_id AND kp.status = 'ACTIVE' ORDER BY 1
                """, Map.of(), String.class)).containsExactly("FC", "GRA", "LR", "PR");
    }

    @Test
    void eachSpeakingCriterionPointHasThreeFreeStandingReviewSetsOfThreePublishedQuestions() {
        var sets = jdbc.queryForList("""
                SELECT kp.code AS kp_code, p.code, p.topic_id, p.lesson_id, p.status, count(sq.id) AS questions,
                       count(sq.id) FILTER (WHERE qv.status = 'PUBLISHED' AND qkp.knowledge_point_id = kp.id
                                              AND qv.explanation IS NOT NULL AND qv.hint IS NOT NULL
                                              AND qv.difficulty IS NOT NULL) AS valid
                FROM content_packages p
                JOIN content_sections s ON s.package_version_id = p.current_published_version_id
                JOIN section_questions sq ON sq.section_id = s.id
                JOIN question_versions qv ON qv.id = sq.question_version_id
                JOIN question_knowledge_points qkp ON qkp.question_version_id = qv.id
                JOIN knowledge_points kp ON kp.code LIKE 'DEMO_SPEAKING_CRITERION_%' AND kp.id = qkp.knowledge_point_id
                WHERE p.code LIKE 'PS-SCR-%' GROUP BY kp.code, p.code, p.topic_id, p.lesson_id, p.status
                """, Map.of());

        assertThat(sets).hasSize(12).allSatisfy(set -> {
            assertThat(set.get("status")).isEqualTo("PUBLISHED");
            assertThat(set.get("topic_id")).as("a free-standing set gates nothing").isNull();
            assertThat(set.get("lesson_id")).isNull();
            assertThat(set.get("questions")).isEqualTo(3L);
            assertThat(set.get("valid")).isEqualTo(3L);
        });
        assertThat(sets.stream().collect(java.util.stream.Collectors.groupingBy(set -> (String) set.get("kp_code"),
                java.util.stream.Collectors.counting())))
                .containsOnlyKeys("DEMO_SPEAKING_CRITERION_FC", "DEMO_SPEAKING_CRITERION_LR",
                        "DEMO_SPEAKING_CRITERION_GRA", "DEMO_SPEAKING_CRITERION_PR")
                .allSatisfy((code, total) -> assertThat(total).isEqualTo(3L));
    }

    @Test
    void theSpeakingReviewQuestionsAreAnswerableOnTheKeyboardAndEveryAnswerIsConsistent() throws Exception {
        var rows = jdbc.queryForList("""
                SELECT q.question_type, q.skill, qv.options::text AS options, qv.answer_spec::text AS spec
                FROM question_versions qv JOIN questions q ON q.id = qv.question_id
                JOIN section_questions sq ON sq.question_version_id = qv.id
                JOIN content_sections s ON s.id = sq.section_id
                JOIN content_package_versions v ON v.id = s.package_version_id
                JOIN content_packages p ON p.id = v.package_id
                WHERE p.code LIKE 'PS-SCR-%'
                """, Map.of());
        var mapper = new com.fasterxml.jackson.databind.ObjectMapper();

        assertThat(rows).hasSize(36);
        for (var row : rows) {
            assertThat(row.get("skill")).isEqualTo("SPEAKING");
            var spec = mapper.readTree((String) row.get("spec"));
            if ("MULTIPLE_CHOICE".equals(row.get("question_type"))) {
                var options = mapper.readTree((String) row.get("options"));
                assertThat(spec.get("type").asText()).isEqualTo("CHOICE");
                assertThat(options).hasSize(3);
                var keys = new java.util.ArrayList<String>();
                options.forEach(option -> keys.add(option.get("optionKey").asText()));
                assertThat(keys).contains(spec.get("correct").asText());
            } else {
                assertThat(row.get("question_type")).isEqualTo("FILL_IN_BLANK");
                assertThat(spec.get("type").asText()).isEqualTo("FILL");
                assertThat(spec.get("accepted")).isNotEmpty();
            }
        }
    }

    @Test
    void everyLessonOfATopicWithAFinalTestOffersPractice() {
        List<String> withoutPractice = jdbc.queryForList("""
                SELECT l.code FROM lessons l
                WHERE l.status = 'PUBLISHED'
                  AND EXISTS (SELECT 1 FROM content_packages tp WHERE tp.topic_id = l.topic_id AND tp.package_type = 'TOPIC_TEST')
                  AND NOT EXISTS (SELECT 1 FROM content_packages p WHERE p.lesson_id = l.id AND p.status = 'PUBLISHED')
                  AND NOT (l.code IN ('T2_L', 'T2_W') AND l.topic_id IN (
                      SELECT id FROM topics WHERE code IN ('TREES_LISTENING')))
                """, Map.of(), String.class);
        assertThat(withoutPractice).isEmpty();
        // The IELTS 6.0 Writing lessons offer practice too: a six-question language set and a one-question writing set.
        assertThat(reader.lessonPracticeSets(lessonId("W1"))).extracting(LessonPracticeSetResult::code,
                LessonPracticeSetResult::questionCount)
                .containsExactlyInAnyOrder(tuple("C60-PS-W-W1-LANG", 6), tuple("C60-PS-W-W1-WRITE", 1));
    }

    @Test
    void courseWritingGuidesHaveVocabularyAndTheNewTablePromptHasAValidChartReference() {
        List<Map<String, Object>> guides = jdbc.queryForList("""
                SELECT p.code, qv.guide
                FROM content_packages p
                JOIN content_sections s ON s.package_version_id = p.current_published_version_id
                JOIN section_questions sq ON sq.section_id = s.id
                JOIN question_versions qv ON qv.id = sq.question_version_id
                WHERE p.code LIKE 'PS-W%-WR-%'
                ORDER BY p.code
                """, Map.of());
        assertThat(guides).hasSize(11).allSatisfy(row -> {
            String guide = (String) row.get("guide");
            assertThat(guide).contains("## 6.", "## 7.");
        });

        String newGuide = (String) guides.stream().filter(row -> row.get("code").equals("PS-W1-WR-3"))
                .findFirst().orElseThrow().get("guide");
        assertThat(newGuide.lines()).allSatisfy(line -> {
            assertThat(line).doesNotStartWith("###");
            assertThat(line.chars().filter(character -> character == '*').count() % 2).isZero();
            assertThat(line.replace("**", "")).doesNotContain("*");
        });
        List<String> taskOneGuides = List.of("PS-W1-WR-1", "PS-W1-WR-2", "PS-W5-WR-1", "PS-W5-WR-2");
        for (String code : taskOneGuides) {
            String guide = (String) guides.stream().filter(row -> row.get("code").equals(code))
                    .findFirst().orElseThrow().get("guide");
            assertThat(guide).contains("- **Body 1, câu 1:**");
        }

        List<Map<String, Object>> chart = jdbc.queryForList("""
                SELECT a.asset_type, a.media_reference
                FROM content_packages p
                JOIN content_sections s ON s.package_version_id = p.current_published_version_id
                JOIN section_questions sq ON sq.section_id = s.id
                JOIN content_asset_links al ON al.question_version_id = sq.question_version_id
                JOIN content_assets a ON a.id = al.asset_id
                WHERE p.code = 'PS-W1-WR-3'
                """, Map.of());
        assertThat(chart).singleElement().satisfies(row -> {
            assertThat(row.get("asset_type")).isEqualTo("IMAGE");
            String mediaReference = (String) row.get("media_reference");
            assertThat(mediaReference).isEqualTo("https://kndrsdqzbzsaiuuruqno.supabase.co/storage/v1/object/public/media/writing/lessons/PS-W1-WR-3/ps-w1-wr-3-marriage-age.png");
            assertThat(MEDIA.resolve(AssetType.IMAGE, mediaReference)).isEqualTo(mediaReference);
        });
    }

    @Test
    void existingCourseWritingChartReferencesRemainOnTheirV65Paths() {
        Map<String, String> chartUrls = new java.util.TreeMap<>();
        jdbc.queryForList("""
                SELECT p.code, a.media_reference
                FROM content_packages p
                JOIN content_sections s ON s.package_version_id = p.current_published_version_id
                JOIN section_questions sq ON sq.section_id = s.id
                JOIN content_asset_links al ON al.question_version_id = sq.question_version_id
                JOIN content_assets a ON a.id = al.asset_id
                WHERE p.code IN ('PS-W1-WR-1', 'PS-W1-WR-2', 'PS-W5-WR-1', 'PS-W5-WR-2')
                """, Map.of()).forEach(row -> chartUrls.put((String) row.get("code"), (String) row.get("media_reference")));
        assertThat(chartUrls).isEqualTo(Map.of(
                "PS-W1-WR-1", "https://kndrsdqzbzsaiuuruqno.supabase.co/storage/v1/object/public/media/writing/lessons/PS-W1-WR-1/ps-w1-wr-1-car-ownership.png",
                "PS-W1-WR-2", "https://kndrsdqzbzsaiuuruqno.supabase.co/storage/v1/object/public/media/writing/lessons/PS-W1-WR-2/ps-w1-wr-2-family-spending.png",
                "PS-W5-WR-1", "https://kndrsdqzbzsaiuuruqno.supabase.co/storage/v1/object/public/media/writing/lessons/PS-W5-WR-1/ps-w5-wr-1-park-visitors.png",
                "PS-W5-WR-2", "https://kndrsdqzbzsaiuuruqno.supabase.co/storage/v1/object/public/media/writing/lessons/PS-W5-WR-2/ps-w5-wr-2-fuel-prices.png"));
    }

    @Test
    void newPracticeQuestionsAreEligibleAndCarryExplanationsAndHints() {
        List<Map<String, Object>> rows = jdbc.queryForList("""
                SELECT qv.explanation, qv.hint, q.skill FROM question_versions qv JOIN questions q ON q.id = qv.question_id
                WHERE qv.id::text LIKE '26000000-%'
                """, Map.of());
        assertThat(rows).hasSize(21).allSatisfy(row -> {
            assertThat((String) row.get("explanation")).isNotBlank();
            assertThat((String) row.get("hint")).isNotBlank();
            assertThat(row.get("skill")).isEqualTo("READING");
        });
        for (String code : List.of("PS-TF-A", "PS-PM1-A", "PS-PM2-A", "PS-PS1-A", "PS-PS2-A", "PS-KP1-C", "PS-KP1-D")) {
            UUID lesson = jdbc.queryForObject("SELECT lesson_id FROM content_packages WHERE code = :code",
                    Map.of("code", code), UUID.class);
            assertThat(reader.lessonPracticeSets(lesson)).as(code)
                    .anySatisfy(set -> {
                        assertThat(set.code()).isEqualTo(code);
                        assertThat(set.questionCount()).isEqualTo(3);
                        assertThat(set.knowledgePointIds()).hasSize(1);
                    });
        }
        assertThat(reader.lessonPracticeSets(lessonId("PM1")))
                .allSatisfy(set -> {
                    assertThat(set.requiredFeatureKey()).isEqualTo("PREMIUM_CONTENT");
                    assertThat(set.band()).isEqualByComparingTo("6.0");
                });
    }

    @Test
    void practiceSetItemsCarryTheirHints() {
        UUID version = jdbc.queryForObject("SELECT current_published_version_id FROM content_packages WHERE code = 'PS-TF-A'",
                Map.of(), UUID.class);
        assertThat(reader.publishedPackageVersion(version).orElseThrow().sections()).singleElement()
                .satisfies(section -> assertThat(section.items()).hasSize(3)
                        .allSatisfy(item -> assertThat(item.hint()).isNotBlank()));
    }

    @Test
    void topicPracticeSetsListEveryLessonInOrderInOneRead() {
        UUID listening = jdbc.queryForObject("SELECT id FROM topics WHERE code = 'DEMO_LISTENING'", Map.of(), UUID.class);
        List<LessonPracticeSetsResult> lessons = reader.topicPracticeSets(listening);

        assertThat(lessons).extracting(LessonPracticeSetsResult::lessonId).containsExactly(lessonId("LS1"), lessonId("LS2"));
        assertThat(lessons.get(0).practiceSets()).extracting(LessonPracticeSetResult::code)
                .containsExactly("PS-NUM", "PS-SPELL");
        assertThat(reader.topicPracticeSets(UUID.randomUUID())).isEmpty();
    }

    @Test
    void availabilityCountsEligibleSetsPerKnowledgePointLeavingOutExcludedOnes() {
        UUID kp1 = kpId("DEMO_READING_MAIN_IDEA");
        UUID kp5 = kpId("TFNG_FALSE_VS_NOT_GIVEN");
        UUID unknown = UUID.randomUUID();
        UUID setA = jdbc.queryForObject("SELECT id FROM content_packages WHERE code = 'PS-KP1-A'", Map.of(), UUID.class);

        assertThat(reader.countEligiblePracticeSets(List.of(kp1, kp5, unknown), List.of(setA), 3))
                .containsExactlyInAnyOrderEntriesOf(Map.of(kp1, 6, kp5, 15, unknown, 0));
    }

    @Test
    void textBlocksTeachTheirLessonsKnowledgePointsAndExerciseBlocksTheirQuestions() {
        LessonContentResult l1 = reader.publishedLesson(lessonId("L1")).orElseThrow();
        assertThat(l1.skill()).isEqualTo(Skill.READING);
        assertThat(l1.blocks()).extracting(LessonContentResult.Block::blockType, LessonContentResult.Block::knowledgePointIds)
                .containsExactly(tuple(BlockType.VOCABULARY, List.of()),
                        tuple(BlockType.TEXT, List.of(kpId("DR_TOPIC_SENTENCE"))),
                        tuple(BlockType.ASSET, List.of()),
                        tuple(BlockType.EXERCISE, List.of(kpId("DR_TOPIC_SENTENCE"))),
                        // "Luyện thêm với đoạn C và D." only leads into the next exercise and teaches nothing.
                        tuple(BlockType.TEXT, List.of()),
                        tuple(BlockType.EXERCISE, List.of(kpId("DR_TOPIC_SENTENCE"))));

        List<String> outsideTheRule = jdbc.queryForList("""
                SELECT b.id::text FROM lesson_block_knowledge_points bk
                JOIN lesson_blocks b ON b.id = bk.block_id
                WHERE b.block_type <> 'TEXT'
                   OR NOT EXISTS (SELECT 1 FROM lesson_knowledge_points lkp
                                  WHERE lkp.lesson_id = b.lesson_id AND lkp.knowledge_point_id = bk.knowledge_point_id)
                """, Map.of(), String.class);
        assertThat(outsideTheRule).isEmpty();
    }

    @Test
    void aPackageVersionLeavesTheLessonSkillWhenAQuestionHasAnotherSkill() {
        UUID numVersion = jdbc.queryForObject("SELECT current_published_version_id FROM content_packages WHERE code = 'PS-NUM'",
                Map.of(), UUID.class);
        UUID topicSentenceVersion = jdbc.queryForObject(
                "SELECT current_published_version_id FROM content_packages WHERE code = 'PS-KP3-A'", Map.of(), UUID.class);
        assertThat(reader.packageVersionLeavesLessonSkills(numVersion, lessonId("L1"))).isTrue();
        assertThat(reader.packageVersionLeavesLessonSkills(topicSentenceVersion, lessonId("L1"))).isFalse();
    }

    @Test
    void topicLessonsAreInOrderWithTheirKnowledgePointsAndExerciseBlocks() {
        List<LessonSummaryResult> lessons = reader.publishedLessons(DEMO_READING);

        assertThat(lessons).extracting(LessonSummaryResult::code).containsExactly("L1", "L2", "L3", "L4");
        assertThat(lessons.get(0).exerciseBlockIds()).hasSize(2);
        assertThat(lessons.get(3).knowledgePointIds())
                .containsExactly(kpId("DEMO_READING_MAIN_IDEA"), kpId("DR_MATCHING_HEADINGS"));
    }

    @Test
    void lessonContentHasBlocksInOrderWithFullQuestions() {
        UUID l1 = jdbc.queryForObject("SELECT id FROM lessons WHERE code = 'L1'", Map.of(), UUID.class);
        LessonContentResult lesson = reader.publishedLesson(l1).orElseThrow();

        assertThat(lesson.blocks()).extracting(LessonContentResult.Block::blockType)
                .containsExactly(BlockType.VOCABULARY, BlockType.TEXT, BlockType.ASSET, BlockType.EXERCISE,
                        BlockType.TEXT, BlockType.EXERCISE);
        assertThat(lesson.blocks().get(2).asset().textContent()).startsWith("A. Across Europe and North America");
        LessonContentResult.Block lastExercise = lesson.blocks().get(5);
        assertThat(lastExercise.questions()).extracting(LessonContentResult.Question::sortOrder)
                .containsExactly(1, 2, 3);
        LessonContentResult.Question fill = lastExercise.questions().get(2);
        assertThat(fill.optionsJson()).isNull();
        assertThat(fill.answerSpecJson()).contains("critics");
        assertThat(fill.knowledgePointIds()).containsExactly(kpId("DR_TOPIC_SENTENCE"));
        assertThat(lesson.knowledgePointIds()).containsExactly(kpId("DR_TOPIC_SENTENCE"));
        assertThat(reader.publishedLesson(UUID.randomUUID())).isEmpty();
    }

    @Test
    void everySeededExerciseBlockFollowsTheBlockRuleAndTheWritingLessonsEndWithEssays() {
        GetLessonContentUseCase lessons = new GetLessonContentUseCase(reader, MEDIA);
        List<UUID> lessonIds = jdbc.queryForList("SELECT id FROM lessons", Map.of(), UUID.class);
        List<LessonBlockKind> kinds = new ArrayList<>();
        for (UUID lessonId : lessonIds) {
            lessons.execute(lessonId).blocks().stream()
                    .filter(block -> block.blockType() == BlockType.EXERCISE)
                    .forEach(block -> kinds.add(block.blockKind()));
        }
        assertThat(kinds).doesNotContainNull().filteredOn(LessonBlockKind.ESSAY::equals).hasSize(14);

        // IELTS 6.0 Writing: ten short prompts and three full essays, plus one essay block of another course.
        LessonContentResult.Block essay = lessons.execute(lessonId("W2")).blocks().get(1);
        assertThat(essay.blockKind()).isEqualTo(LessonBlockKind.ESSAY);
        assertThat(essay.questions()).singleElement().satisfies(q -> {
            // The reader may re-serialise the spec (to add the checklist's point ids), so allow either spacing.
            assertThat(q.answerSpecJson()).containsAnyOf("\"task\": \"SHORT\"", "\"task\":\"SHORT\"");
            assertThat(q.explanation()).startsWith("Model answer:");
            assertThat(q.knowledgePointIds()).containsExactlyInAnyOrder(kpId("DEMO_READING_W2_OPINION"),
                    kpId("TR_W_OPINION"));
        });
    }

    @Test
    void task1EssayCarriesItsChartImageWhoseFiguresMatchTheChartFacts() throws Exception {
        // The Task 1 essay of the IELTS 6.0 Writing chặng (the lesson "Viết cả bài" of the data chặng).
        LessonContentResult.Block essay = new GetLessonContentUseCase(reader, MEDIA).execute(lessonId("W60-5")).blocks()
                .get(1);

        assertThat(essay.blockKind()).isEqualTo(LessonBlockKind.ESSAY);
        LessonContentResult.Question question = essay.questions().get(0);
        assertThat(question.knowledgePointIds()).containsExactlyInAnyOrder(kpId("DEMO_READING_W1_CHART"),
                kpId("DEMO_WRITING_TREND_LANGUAGE"), kpId("G60_PERFECT_TENSES"), kpId("W60_T1_KEY_FEATURES"));
        assertThat(question.explanation()).startsWith("Model answer:");
        JsonNode spec = JSON.readTree(question.answerSpecJson());
        assertThat(spec.get("task").asText()).isEqualTo("TASK_1");
        assertThat(spec.get("minWords").asInt()).isEqualTo(150);

        UUID chartId = jdbc.queryForObject("SELECT md5('ielts60-writing:chart:W60-5')::uuid", Map.of(), UUID.class);
        LessonContentResult.QuestionAsset chart = question.assets().get(0);
        assertThat(question.assets()).hasSize(1);
        assertThat(chart.assetType()).isEqualTo(AssetType.IMAGE);
        assertThat(chart.altText()).startsWith("Bar chart: average number of daily commuters");
        assertThat(chart.mediaUrl()).isEqualTo("https://media.example.test/ieltspath/writing/charts/" + chartId + ".webp");
        for (String figure : List.of("420", "380", "310", "240", "150", "330", "40", "120")) {
            assertThat(spec.get("chartFacts").asText()).contains(figure);
        }

        // A short prompt carries its figures in chartFacts and needs no image.
        LessonContentResult.Question shortPrompt = new GetLessonContentUseCase(reader, MEDIA).execute(lessonId("W1"))
                .blocks().get(1).questions().get(0);
        JsonNode shortSpec = JSON.readTree(shortPrompt.answerSpecJson());
        assertThat(shortSpec.get("task").asText()).isEqualTo("SHORT");
        for (String figure : List.of("25", "40", "20", "35", "15", "18")) {
            assertThat(shortSpec.get("chartFacts").asText()).contains(figure);
        }
    }
    @Test
    void listeningTopicHasAudioLessonsOnePracticeSetPerKnowledgePointAndTwoAudioTests() throws Exception {
        TopicSequenceResult listening = topic(reader.topicSequence(3), "DEMO_LISTENING");
        assertThat(listening.knowledgePoints()).extracting(TopicSequenceResult.KnowledgePointEntry::code)
                .containsExactly("LS_NUM", "LS_SPELL", "LS_PARA", "LS_TRAP");
        assertThat(listening.knowledgePoints()).allMatch(TopicSequenceResult.KnowledgePointEntry::hasPracticeSet);

        UUID ls1 = jdbc.queryForObject("SELECT id FROM lessons WHERE code = 'LS1'", Map.of(), UUID.class);
        LessonContentResult lesson = new GetLessonContentUseCase(reader, MEDIA).execute(ls1);
        assertThat(lesson.blocks()).extracting(LessonContentResult.Block::blockType)
                .containsExactly(BlockType.TEXT, BlockType.ASSET, BlockType.EXERCISE, BlockType.VOCABULARY);
        LessonContentResult.Asset audio = lesson.blocks().get(1).asset();
        assertThat(audio.assetType()).isEqualTo(AssetType.AUDIO);
        assertThat(audio.mediaUrl()).isEqualTo("https://media.example.test/ieltspath/listening/demo/ls1.mp3");
        assertThat(audio.durationSeconds()).isEqualTo(45);
        assertThat(audio.textContent()).startsWith("Librarian: Good morning, Riverside Library.")
                .contains("Caller: Yes, it is Thompson. T, H, O, M, P, S, O, N.");
        LessonContentResult.Block exercise = lesson.blocks().get(2);
        assertThat(exercise.blockKind()).isEqualTo(LessonBlockKind.EXERCISE);
        assertThat(exercise.questions()).hasSize(4);
        JsonNode lq2 = JSON.readTree(exercise.questions().get(1).answerSpecJson());
        assertThat(grade(lq2, "  The   Fifteenth  ")).isTrue();

        // Each listening KP has exactly one three-question practice set, and the number-format trap under them has four
        // four-question sets with their own recordings; every set and test has one audio section.
        List<Map<String, Object>> packages = jdbc.queryForList("""
                SELECT p.code, p.package_type, count(DISTINCT sq.question_version_id) AS questions,
                       count(DISTINCT qkp.knowledge_point_id) AS kps, min(a.media_reference) AS audio_key
                FROM content_packages p
                JOIN content_sections s ON s.package_version_id = p.current_published_version_id
                JOIN section_questions sq ON sq.section_id = s.id
                JOIN question_knowledge_points qkp ON qkp.question_version_id = sq.question_version_id
                JOIN content_asset_links al ON al.section_id = s.id
                JOIN content_assets a ON a.id = al.asset_id AND a.asset_type = 'AUDIO'
                JOIN knowledge_points kp ON kp.id = qkp.knowledge_point_id
                JOIN topics t ON t.id = kp.topic_id AND t.code = 'DEMO_LISTENING'
                WHERE s.skill = 'LISTENING' AND p.package_type <> 'COURSE_TEST'
                GROUP BY p.code, p.package_type ORDER BY p.code
                """, Map.of());
        assertThat(packages).extracting(r -> r.get("code"))
                .containsExactly("PS-NUM", "PS-PARA", "PS-SPELL", "PS-TRAP", "PS-TRAP-NUMBER_FORMAT-1",
                        "PS-TRAP-NUMBER_FORMAT-2", "PS-TRAP-NUMBER_FORMAT-3", "PS-TRAP-NUMBER_FORMAT-4", "X3", "X4");
        assertThat(packages).allSatisfy(r -> {
            boolean test = "TOPIC_TEST".equals(r.get("package_type"));
            String code = (String) r.get("code");
            boolean trap = code.startsWith("PS-TRAP-NUMBER_FORMAT-");
            // The two audio tests are published as a longer version 2: ten questions and a new recording.
            assertThat(((Number) r.get("questions")).intValue()).isEqualTo(test ? 10 : trap ? 4 : 3);
            assertThat(((Number) r.get("kps")).intValue()).isEqualTo(test ? 4 : 1);
            if (test) {
                assertThat((String) r.get("audio_key")).matches("listening/c60/x\\d+-v2\\.mp3");
            } else if (trap) {
                assertThat((String) r.get("audio_key")).isEqualTo(
                        "listening/demo/trap-number-format-" + code.substring(code.length() - 1) + ".mp3");
            } else {
                assertThat((String) r.get("audio_key")).matches("listening/demo/\\w+\\.mp3");
            }
        });

        UUID x3Version = reader.publishedTestPackages(listening.topicId()).stream()
                .filter(p -> p.code().equals("X3")).findFirst().orElseThrow().packageVersionId();
        PackageVersionContentResult x3 = new GetPackageVersionContentUseCase(reader, MEDIA).execute(x3Version);
        assertThat(x3.sections()).singleElement().satisfies(section -> {
            assertThat(section.passage()).isNull();
            assertThat(section.audio().mediaUrl())
                    .isEqualTo("https://media.example.test/ieltspath/listening/c60/x3-v2.mp3");
            assertThat(section.audio().transcript()).contains("Delaney. D, E, L, A, N, E, Y.");
            assertThat(section.items()).hasSize(10);
        });
    }
    @Test
    void readingLessonHintsExistOnlyForEligibleQuestionsAndNeverGiveTheAnswer() throws Exception {
        List<Map<String, Object>> rows = jdbc.queryForList("""
                SELECT qv.stem, qv.options::text AS options, qv.answer_spec::text AS spec, qv.hint
                FROM lesson_block_questions bq
                JOIN lesson_blocks b ON b.id = bq.block_id
                JOIN lessons l ON l.id = b.lesson_id
                JOIN topics t ON t.id = l.topic_id
                JOIN question_versions qv ON qv.id = bq.question_version_id
                WHERE t.code IN ('DEMO_READING', 'TFNG_SKILLS')
                """, Map.of());
        int hinted = 0;
        for (Map<String, Object> row : rows) {
            JsonNode spec = JSON.readTree((String) row.get("spec"));
            JsonNode options = row.get("options") == null ? null : JSON.readTree((String) row.get("options"));
            String hint = (String) row.get("hint");
            String type = spec.path("type").asText();
            boolean eligible = type.equals("FILL")
                    || (type.equals("CHOICE") && (options == null || options.isEmpty() || options.size() >= 3));
            String question = (String) row.get("stem");
            if (!eligible) {
                assertThat(hint).as("no hint for " + question).isNull();
                continue;
            }
            assertThat(hint).as("hint for " + question).isNotBlank().hasSizeLessThanOrEqualTo(500);
            hinted++;
            String normalizedHint = " " + normalize(hint).replaceAll("[^\\p{L}\\p{N}_ ]", " ") + " ";
            if (type.equals("FILL")) {
                for (JsonNode accepted : spec.get("accepted")) {
                    assertThat(normalizedHint).as(question).doesNotContain(" " + normalize(accepted.asText()) + " ");
                }
                continue;
            }
            String correct = spec.get("correct").asText();
            for (JsonNode option : options) {
                if (option.get("optionKey").asText().equals(correct)) {
                    assertThat(normalize(hint)).as(question).doesNotContain(normalize(option.get("content").asText()));
                }
            }
            if (correct.length() >= 2) {
                assertThat(normalizedHint).as(question).doesNotContain(" " + normalize(correct) + " ");
            }
            for (String verdict : List.of("true", "false", "not given", "not_given")) {
                assertThat(normalizedHint).as(question).doesNotContain(" " + verdict + " ");
            }
        }
        // Q13, Q1, Q11, Q12, Q5, Q4 and QT1; Q3 offers only two choices. The nine added exercise questions of L2, L4 and
        // TF1 have three choices and a hint; the three of L3 offer two choices and have none.
        assertThat(hinted).isEqualTo(16);
    }

    @Test
    void topicTestPackagesAndTheirVersionContent() {
        assertThat(reader.publishedTestPackages(DEMO_READING)).extracting(p -> p.code())
                .containsExactlyInAnyOrder("X1", "X2");

        UUID x1Version = reader.publishedTestPackages(DEMO_READING).stream()
                .filter(p -> p.code().equals("X1")).findFirst().orElseThrow().packageVersionId();
        PackageVersionContentResult x1 = reader.publishedPackageVersion(x1Version).orElseThrow();

        assertThat(x1.packageType()).isEqualTo(PackageType.TOPIC_TEST);
        assertThat(x1.topicId()).isEqualTo(DEMO_READING);
        assertThat(x1.rulesJson()).isEqualTo("{}");
        assertThat(x1.sections()).singleElement().satisfies(section -> {
            assertThat(section.passage()).startsWith("A. City trees");
            // The published version is the longer one: the four earlier questions plus six new ones.
            assertThat(section.items()).hasSize(10);
            assertThat(section.items()).allSatisfy(item -> {
                assertThat(item.maxScore()).isEqualTo(1.0);
                assertThat(item.knowledgePointMappings()).hasSize(1);
            });
        });
        assertThat(reader.publishedPackageVersion(UUID.randomUUID())).isEmpty();
    }

    @Test
    void lessonPracticeAndTestQuestionsAreReservedForLearning() {
        // A Writing question that the IELTS 6.0 regroup retired (replaced by a short prompt or trimmed from a block) is
        // archived and no longer used by any lesson or package.
        List<UUID> all = jdbc.queryForList("""
                SELECT qv.id FROM question_versions qv JOIN questions q ON q.id = qv.question_id
                WHERE NOT (qv.status = 'ARCHIVED' AND q.skill = 'WRITING')
                """, Map.of(), UUID.class);
        Set<UUID> reserved = reader.questionVersionsReservedForLearning(all);
        // 43 reading questions, the Task 1 and Task 2 essays, 27 listening questions, the V4 practice-set question
        // the 10 questions of the paid topics, the 21 practice questions of V16 and the 43 practice and final-test
        // questions of V18, the 24 course questions of V21 and the 25 lesson, practice and final-test questions of V22.
        // V23 adds 33 lesson, practice and topic-test questions of the multi-skill topic, V25 the 12 placement
        // questions, V26 the placement Writing Task 1 and V27 the 88 new questions of the full-length placement.
        // V30 adds the 31 questions of the three Reading practice tests, which no lesson or review may reuse either.
        // V31 and V32 add the 48 and 153 questions of the further Reading, Listening, Writing and Speaking practice tests.
        // V37 adds the 12 essays of the six further Writing practice tests. V44 adds the 23 questions of the 15 free
        // practice sets for Reading 6.5 and Writing.
        // Every seeded question belongs to learning or an assessment, including the new practice checkpoints.
        assertThat(all).hasSizeGreaterThanOrEqualTo(574);
        assertThat(reserved).containsExactlyInAnyOrderElementsOf(all);
        assertThat(reader.questionVersionsReservedForLearning(List.of(UUID.randomUUID()))).isEmpty();
    }

    // ---- helpers ----

    private static TopicSequenceResult topic(List<TopicSequenceResult> sequence, String code) {
        return sequence.stream().filter(topic -> topic.code().equals(code)).findFirst().orElseThrow();
    }

    private static UUID lessonId(String code) {
        return jdbc.queryForObject("SELECT id FROM lessons WHERE code = :code", Map.of("code", code), UUID.class);
    }

    private static List<UUID> blockIds(UUID lessonId) {
        return jdbc.queryForList("SELECT id FROM lesson_blocks WHERE lesson_id = :id ORDER BY sort_order",
                Map.of("id", lessonId), UUID.class);
    }

    /** Answer spec v1 grading of one response, for checking the seed. */
    private static boolean grade(JsonNode spec, String response) {
        String type = spec.path("type").asText("CHOICE");
        if (type.equals("CHOICE")) {
            return spec.get("correct").asText().equals(response);
        }
        String normalized = normalize(response);
        for (JsonNode accepted : spec.get("accepted")) {
            if (normalize(accepted.asText()).equals(normalized)) {
                return true;
            }
        }
        return false;
    }

    private static String normalize(String value) {
        return value.strip().replaceAll("\\s+", " ").toLowerCase(Locale.ROOT);
    }

    private static List<String> containerOf(UUID questionVersionId) {
        return jdbc.queryForList("""
                SELECT l.code FROM lesson_block_questions bq
                JOIN lesson_blocks b ON b.id = bq.block_id JOIN lessons l ON l.id = b.lesson_id
                WHERE bq.question_version_id = :id
                UNION
                SELECT p.code FROM section_questions sq
                JOIN content_sections s ON s.id = sq.section_id
                JOIN content_package_versions v ON v.id = s.package_version_id
                JOIN content_packages p ON p.id = v.package_id
                WHERE sq.question_version_id = :id
                """, Map.of("id", questionVersionId), String.class);
    }

    private static UUID kpId(String code) {
        return jdbc.queryForObject("SELECT id FROM knowledge_points WHERE code = :code", Map.of("code", code),
                UUID.class);
    }

    private static JdbcLearningContentReader readerOn(Connection connection) {
        return new JdbcLearningContentReader(
                new NamedParameterJdbcTemplate(new SingleConnectionDataSource(connection, true)));
    }

    private static void execute(String sql) throws SQLException {
        try (Connection connection = dataSource.getConnection(); Statement statement = connection.createStatement()) {
            statement.executeUpdate(sql);
        }
    }

    private static int update(Connection connection, String sql) {
        try (Statement statement = connection.createStatement()) {
            statement.execute(sql);
            return Math.max(statement.getUpdateCount(), 0);
        } catch (SQLException e) {
            throw new IllegalStateException(e);
        }
    }

    private interface InTransaction<T> {
        T run(Connection connection) throws Exception;
    }

    /** Runs work on one connection and rolls it back, so the shared seeded database stays unchanged. */
    private static <T> T rollbackAfter(InTransaction<T> work) {
        try (Connection connection = dataSource.getConnection()) {
            connection.setAutoCommit(false);
            try {
                return work.run(connection);
            } finally {
                connection.rollback();
            }
        } catch (Exception e) {
            throw new IllegalStateException(e);
        }
    }
}
