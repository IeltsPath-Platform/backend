package com.ieltspath.content.infrastructure.persistence.adapter;

import com.ieltspath.content.application.port.LessonSourceStore;
import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.stereotype.Component;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.HashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

@Component
public class JdbcLessonSourceStore implements LessonSourceStore {

    private static final String SOURCES = """
            SELECT b.id AS block_id, b.sort_order, a.id AS asset_id, a.asset_type, a.text_content,
                   ARRAY(SELECT tied.knowledge_point_id FROM lesson_block_knowledge_points tied
                         JOIN lesson_knowledge_points taught ON taught.knowledge_point_id = tied.knowledge_point_id
                              AND taught.lesson_id = b.lesson_id
                         WHERE tied.block_id = b.id ORDER BY tied.knowledge_point_id) AS knowledge_point_ids
            FROM lesson_blocks b
            JOIN content_assets a ON a.id = b.asset_id
            WHERE b.lesson_id = :lesson AND b.block_type = 'ASSET' AND a.asset_type IN ('PASSAGE', 'AUDIO')
              AND a.text_content IS NOT NULL AND btrim(a.text_content) <> ''
            """;

    private final NamedParameterJdbcTemplate jdbc;

    public JdbcLessonSourceStore(NamedParameterJdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    @Override
    public List<Source> eligible(UUID lessonId) {
        return jdbc.query(SOURCES + " ORDER BY b.sort_order", new MapSqlParameterSource("lesson", lessonId),
                JdbcLessonSourceStore::map);
    }

    @Override
    public Optional<Source> find(UUID lessonId, UUID assetId) {
        return jdbc.query(SOURCES + " AND a.id = :asset ORDER BY b.sort_order LIMIT 1",
                new MapSqlParameterSource("lesson", lessonId).addValue("asset", assetId), JdbcLessonSourceStore::map)
                .stream().findFirst();
    }

    @Override
    public Set<UUID> essayBlockIds(UUID lessonId) {
        return new HashSet<>(jdbc.queryForList("""
                SELECT DISTINCT b.id
                FROM lesson_blocks b
                JOIN lesson_block_questions held ON held.block_id = b.id
                JOIN question_versions v ON v.id = held.question_version_id
                JOIN questions q ON q.id = v.question_id
                WHERE b.lesson_id = :lesson AND q.question_type = 'ESSAY'
                """, new MapSqlParameterSource("lesson", lessonId), UUID.class));
    }

    @Override
    public UUID createPassage(String text) {
        UUID id = UUID.randomUUID();
        jdbc.update("""
                INSERT INTO content_assets (id, asset_type, text_content, validation_status)
                VALUES (:id, 'PASSAGE', :text, 'VALID')
                """, new MapSqlParameterSource("id", id).addValue("text", text));
        return id;
    }

    @Override
    public UUID createAudio(String mediaReference, int durationSeconds, String transcript) {
        UUID id = UUID.randomUUID();
        jdbc.update("""
                INSERT INTO content_assets (id, asset_type, text_content, media_reference, duration_seconds,
                                            validation_status)
                VALUES (:id, 'AUDIO', :transcript, :reference, :duration, 'VALID')
                """, new MapSqlParameterSource("id", id).addValue("transcript", transcript)
                .addValue("reference", mediaReference).addValue("duration", durationSeconds));
        return id;
    }

    private static Source map(ResultSet rs, int row) throws SQLException {
        return new Source(rs.getObject("asset_id", UUID.class), rs.getObject("block_id", UUID.class),
                rs.getInt("sort_order"), "AUDIO".equals(rs.getString("asset_type")) ? "TRANSCRIPT" : "PASSAGE",
                rs.getString("text_content"), List.of((UUID[]) rs.getArray("knowledge_point_ids").getArray()));
    }
}
