package com.ieltspath.content.infrastructure.persistence;

import com.ieltspath.content.application.port.LessonSourceStore;
import com.ieltspath.content.application.port.QuestionPassageReader;
import com.ieltspath.content.infrastructure.persistence.adapter.JdbcLessonSourceStore;
import com.ieltspath.content.infrastructure.persistence.adapter.JdbcQuestionPassageReader;
import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.postgresql.ds.PGSimpleDataSource;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

import java.util.Map;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

/** What a lesson holds as sources, and that a question is shown beside the passage the sources promise it is shown with. */
@Testcontainers(disabledWithoutDocker = true)
class JdbcLessonSourceStoreIntegrationTest {
    private static final String PASSAGE_TEXT = "The garden opens at nine every morning and closes at five in the evening.";
    private static final String SECOND_TEXT = "The library lends books for three weeks and charges a small fee for late returns.";

    @Container
    private static final PostgreSQLContainer<?> POSTGRES = new PostgreSQLContainer<>("postgres:15-alpine");
    private static NamedParameterJdbcTemplate jdbc;
    private static JdbcLessonSourceStore store;
    private static QuestionPassageReader passages;

    private static UUID lesson;
    private static UUID passageAsset;
    private static UUID transcriptAsset;
    private static UUID emptyTranscriptAsset;
    private static UUID imageAsset;
    private static UUID secondPassageAsset;
    private static UUID passageBlock;
    private static UUID firstExercise;
    private static UUID essayExercise;
    private static UUID firstVersion;
    private static UUID essayVersion;
    private static UUID otherLessonPassage;

    @BeforeAll
    static void migrateAndSeed() {
        var source = new PGSimpleDataSource();
        source.setURL(POSTGRES.getJdbcUrl());
        source.setUser(POSTGRES.getUsername());
        source.setPassword(POSTGRES.getPassword());
        Flyway.configure().dataSource(source).locations("classpath:db/migration").load().migrate();
        jdbc = new NamedParameterJdbcTemplate(source);
        store = new JdbcLessonSourceStore(jdbc);
        passages = new JdbcQuestionPassageReader(new JdbcTemplate(source));

        UUID topic = jdbc.queryForObject("SELECT id FROM topics LIMIT 1", Map.of(), UUID.class);
        lesson = lesson(topic, "SRC-1", 98);
        UUID other = lesson(topic, "SRC-2", 99);
        passageAsset = asset("PASSAGE", PASSAGE_TEXT);
        transcriptAsset = asset("AUDIO", "Speaker: Welcome to the garden tour. It starts at ten.");
        emptyTranscriptAsset = asset("AUDIO", "   ");
        imageAsset = asset("IMAGE", "A map of the garden");
        secondPassageAsset = asset("PASSAGE", SECOND_TEXT);
        otherLessonPassage = asset("PASSAGE", "A passage that only the other lesson holds, with enough words to read.");

        block(lesson, 1, "ASSET", passageAsset);
        passageBlock = lastBlock;
        firstExercise = exercise(lesson, 2);
        firstVersion = lastVersion;
        block(lesson, 3, "ASSET", transcriptAsset);
        block(lesson, 4, "ASSET", emptyTranscriptAsset);
        block(lesson, 5, "ASSET", imageAsset);
        block(lesson, 6, "ASSET", secondPassageAsset);
        essayExercise = essayExercise(lesson, 7);
        essayVersion = lastVersion;
        block(other, 1, "ASSET", otherLessonPassage);
    }

    private static UUID lastBlock;
    private static UUID lastVersion;

    private static UUID lesson(UUID topic, String code, int sortOrder) {
        UUID id = UUID.randomUUID();
        jdbc.update("INSERT INTO lessons (id, topic_id, code, title, sort_order, status) VALUES (:id, :topic, :code, 'Lesson', :order, 'DRAFT')",
                Map.of("id", id, "topic", topic, "code", code, "order", sortOrder));
        return id;
    }

    private static UUID asset(String type, String text) {
        UUID id = UUID.randomUUID();
        jdbc.update("INSERT INTO content_assets (id, asset_type, text_content, validation_status) VALUES (:id, :type, :text, 'VALID')",
                Map.of("id", id, "type", type, "text", text));
        return id;
    }

    private static void block(UUID lessonId, int sortOrder, String type, UUID assetId) {
        lastBlock = UUID.randomUUID();
        var parameters = new org.springframework.jdbc.core.namedparam.MapSqlParameterSource().addValue("id", lastBlock)
                .addValue("lesson", lessonId).addValue("order", sortOrder).addValue("type", type).addValue("asset", assetId);
        jdbc.update("INSERT INTO lesson_blocks (id, lesson_id, sort_order, block_type, asset_id) VALUES (:id, :lesson, :order, :type, :asset)", parameters);
    }

    private static UUID exercise(UUID lessonId, int sortOrder) {
        return exerciseOf(lessonId, sortOrder, "MULTIPLE_CHOICE");
    }

    private static UUID essayExercise(UUID lessonId, int sortOrder) {
        return exerciseOf(lessonId, sortOrder, "ESSAY");
    }

    private static UUID exerciseOf(UUID lessonId, int sortOrder, String type) {
        UUID question = UUID.randomUUID();
        lastVersion = UUID.randomUUID();
        jdbc.update("INSERT INTO questions (id, code, question_type, skill, purpose) VALUES (:id, :code, :type, 'READING', 'LEARNING')",
                Map.of("id", question, "code", "Q-" + question, "type", type));
        jdbc.update("INSERT INTO question_versions (id, question_id, version_number, stem) VALUES (:id, :question, 1, 'Stem')",
                Map.of("id", lastVersion, "question", question));
        block(lessonId, sortOrder, "EXERCISE", null);
        jdbc.update("INSERT INTO lesson_block_questions (block_id, question_version_id, sort_order) VALUES (:block, :version, 1)",
                Map.of("block", lastBlock, "version", lastVersion));
        return lastBlock;
    }

    @Test
    void listsPassagesAndTranscriptsInLessonOrderAndLeavesOutWhatCannotBeASource() {
        var found = store.eligible(lesson);

        assertThat(found).extracting(LessonSourceStore.Source::assetId).containsExactly(passageAsset, transcriptAsset, secondPassageAsset);
        assertThat(found).extracting(LessonSourceStore.Source::type).containsExactly("PASSAGE", "TRANSCRIPT", "PASSAGE");
        assertThat(found.get(0).text()).isEqualTo(PASSAGE_TEXT);
        assertThat(found.get(0).blockId()).isEqualTo(passageBlock);
    }

    @Test
    void namesThePointsASourceIsTiedToAsLongAsTheLessonTeachesThem() {
        var points = jdbc.queryForList("SELECT id FROM knowledge_points ORDER BY code LIMIT 2", Map.of(), UUID.class);
        jdbc.update("INSERT INTO lesson_knowledge_points (lesson_id, knowledge_point_id) VALUES (:lesson, :point)",
                Map.of("lesson", lesson, "point", points.getFirst()));
        points.forEach(point -> jdbc.update("INSERT INTO lesson_block_knowledge_points (block_id, knowledge_point_id) VALUES (:block, :point)",
                Map.of("block", passageBlock, "point", point)));

        assertThat(store.eligible(lesson)).extracting(LessonSourceStore.Source::knowledgePointIds)
                .containsExactly(java.util.List.of(points.getFirst()), java.util.List.of(), java.util.List.of());
    }

    @Test
    void findsASourceOnlyInTheLessonThatHoldsIt() {
        assertThat(store.find(lesson, passageAsset)).isPresent();
        assertThat(store.find(lesson, otherLessonPassage)).isEmpty();
        assertThat(store.find(lesson, emptyTranscriptAsset)).isEmpty();
        assertThat(store.find(lesson, imageAsset)).isEmpty();
        assertThat(store.find(lesson, UUID.randomUUID())).isEmpty();
    }

    @Test
    void namesTheExerciseBlocksThatHoldAWritingQuestion() {
        assertThat(store.essayBlockIds(lesson)).containsExactly(essayExercise).doesNotContain(firstExercise);
    }

    @Test
    void aStoredPassageIsInNoBlockUntilTheLessonAddsIt() {
        UUID created = store.createPassage("A pasted passage.");

        assertThat(jdbc.queryForObject("SELECT text_content FROM content_assets WHERE id = :id", Map.of("id", created), String.class))
                .isEqualTo("A pasted passage.");
        assertThat(store.find(lesson, created)).isEmpty();
    }

    @Test
    void aStoredRecordingKeepsItsFileLengthAndTranscript() {
        UUID created = store.createAudio("content-audio/a/b.mp3", 61, "My name is Lan.");

        assertThat(jdbc.queryForMap("SELECT asset_type, media_reference, duration_seconds, text_content FROM content_assets WHERE id = :id",
                Map.of("id", created))).containsEntry("asset_type", "AUDIO").containsEntry("media_reference", "content-audio/a/b.mp3")
                .containsEntry("duration_seconds", 61).containsEntry("text_content", "My name is Lan.");
    }

    @Test
    void aQuestionIsShownBesideTheNearestAssetAboveItsBlockWhichIsWhyAQuestionBelongsRightBelowItsSource() {
        assertThat(passages.passagesOf(firstVersion)).extracting(QuestionPassageReader.Passage::assetId).containsExactly(passageAsset);
        // The writing block comes after the image, the empty transcript and the second passage: its nearest asset is the second passage.
        assertThat(passages.passagesOf(essayVersion)).extracting(QuestionPassageReader.Passage::assetId).containsExactly(secondPassageAsset);
    }
}
