package com.ieltspath.content.infrastructure.persistence.adapter;

import com.ieltspath.content.application.port.AuthorPackageReader;
import com.ieltspath.content.application.result.AuthorPackageExtras;
import com.ieltspath.content.application.result.AuthorPackageSummary;
import com.ieltspath.content.domain.vo.PackageType;
import com.ieltspath.content.domain.vo.PlacementPool;
import com.ieltspath.content.domain.vo.PublicationStatus;
import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.stereotype.Component;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

@Component
public class JdbcAuthorPackageReader implements AuthorPackageReader {

    private static final int STEM_PREVIEW_LENGTH = 200;

    /** The version shown for a package and the shape of its sections: its single skill, part numbers and counts. */
    private static final String SHAPE_JOINS = """
            LEFT JOIN LATERAL (SELECT v.id FROM content_package_versions v WHERE v.package_id = p.id
                               ORDER BY (v.id = p.current_published_version_id) DESC, v.version_number DESC
                               LIMIT 1) shown ON TRUE
            LEFT JOIN LATERAL (SELECT COUNT(s.id)::int AS section_count,
                                      CASE WHEN COUNT(DISTINCT s.skill) = 1 THEN MIN(s.skill) END AS skill,
                                      array_remove(array_agg(DISTINCT s.part_no ORDER BY s.part_no), NULL) AS part_nos,
                                      (SELECT COUNT(*)::int FROM section_questions sq
                                       JOIN content_sections qs ON qs.id = sq.section_id
                                       WHERE qs.package_version_id = shown.id) AS question_count
                               FROM content_sections s WHERE s.package_version_id = shown.id) shape ON TRUE
            """;

    private final NamedParameterJdbcTemplate jdbc;

    public JdbcAuthorPackageReader(NamedParameterJdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    @Override
    public Page list(Filter filter, int page, int size) {
        MapSqlParameterSource params = new MapSqlParameterSource();
        StringBuilder where = new StringBuilder(" WHERE TRUE");
        if (filter.type() != null) {
            where.append(" AND p.package_type = :type");
            params.addValue("type", filter.type().name());
        }
        if (!filter.excludeTypes().isEmpty()) {
            where.append(" AND p.package_type NOT IN (:excludeTypes)");
            params.addValue("excludeTypes", filter.excludeTypes().stream().map(PackageType::name).toList());
        }
        if (filter.placementPool() != null) {
            where.append(" AND p.placement_pool = :placementPool");
            params.addValue("placementPool", filter.placementPool().name());
        }
        if (filter.status() != null) {
            where.append(" AND p.status = :status");
            params.addValue("status", filter.status().name());
        }
        if (filter.lessonId() != null) {
            where.append(" AND p.lesson_id = :lessonId");
            params.addValue("lessonId", filter.lessonId());
        }
        if (filter.topicId() != null) {
            where.append(" AND p.topic_id = :topicId");
            params.addValue("topicId", filter.topicId());
        }
        if (filter.courseId() != null) {
            where.append(" AND p.course_id = :courseId");
            params.addValue("courseId", filter.courseId());
        }
        if (filter.premium() != null) {
            where.append(filter.premium() ? " AND p.required_feature_key IS NOT NULL" : " AND p.required_feature_key IS NULL");
        }
        if (filter.skill() != null) {
            where.append(" AND shape.skill = :skill");
            params.addValue("skill", filter.skill());
        }
        if (Boolean.TRUE.equals(filter.standalone())) {
            where.append(" AND p.lesson_id IS NULL AND p.topic_id IS NULL AND p.course_id IS NULL");
        }
        if (filter.knowledgePointId() != null) {
            where.append(" AND EXISTS (SELECT 1 FROM content_sections ks")
                    .append(" JOIN section_questions ksq ON ksq.section_id = ks.id")
                    .append(" JOIN question_knowledge_points kqp ON kqp.question_version_id = ksq.question_version_id")
                    .append(" WHERE ks.package_version_id = shown.id AND kqp.knowledge_point_id = :knowledgePointId)");
            params.addValue("knowledgePointId", filter.knowledgePointId());
        }
        if (filter.q() != null && !filter.q().isBlank()) {
            where.append(" AND (p.code ILIKE :q ESCAPE '\\' OR p.title ILIKE :q ESCAPE '\\')");
            params.addValue("q", "%" + escapeLike(filter.q().strip()) + "%");
        }
        // The skill and knowledge point filters read the shown version, so the count needs the same joins as the page.
        boolean readsShownVersion = filter.skill() != null || filter.knowledgePointId() != null;
        String countFrom = "SELECT COUNT(*) FROM content_packages p " + (readsShownVersion ? SHAPE_JOINS : "");
        Long total = jdbc.queryForObject(countFrom + where, params, Long.class);
        params.addValue("limit", size).addValue("offset", (long) page * size);
        List<AuthorPackageSummary> items = jdbc.query("""
                SELECT p.id, p.code, p.title, p.package_type, p.required_feature_key, p.status,
                       p.current_published_version_id, p.lesson_id, p.topic_id, p.course_id, p.source_code,
                       p.created_at, p.updated_at, p.placement_pool,
                       (SELECT MAX(v.version_number) FROM content_package_versions v
                        WHERE v.package_id = p.id) AS latest_version_number,
                       EXISTS (SELECT 1 FROM content_package_versions v
                               WHERE v.package_id = p.id AND v.status = 'DRAFT') AS has_draft,
                       shape.skill, shape.part_nos, shape.section_count, shape.question_count
                FROM content_packages p
                """ + SHAPE_JOINS + where + """

                ORDER BY p.updated_at DESC, p.id
                LIMIT :limit OFFSET :offset
                """, params, (rs, i) -> new AuthorPackageSummary(uuid(rs, "id"), rs.getString("code"),
                rs.getString("title"), PackageType.valueOf(rs.getString("package_type")),
                rs.getString("required_feature_key"), PublicationStatus.valueOf(rs.getString("status")),
                uuid(rs, "current_published_version_id"), uuid(rs, "lesson_id"), uuid(rs, "topic_id"),
                uuid(rs, "course_id"), rs.getString("source_code"), instant(rs, "created_at"),
                instant(rs, "updated_at"), (Integer) rs.getObject("latest_version_number"),
                rs.getBoolean("has_draft"), rs.getString("placement_pool") == null ? null
                        : PlacementPool.valueOf(rs.getString("placement_pool")),
                rs.getString("skill"), partNos(rs), rs.getInt("section_count"), rs.getInt("question_count")));
        return new Page(total == null ? 0 : total, items);
    }

    @Override
    public AuthorPackageExtras extras(UUID packageId) {
        Map<String, Object> byPackage = Map.of("packageId", packageId);

        Map<UUID, AuthorPackageExtras.SectionMedia> sections = new LinkedHashMap<>();
        jdbc.query("""
                SELECT s.id AS section_id,
                       (SELECT a.text_content FROM content_asset_links al
                        JOIN content_assets a ON a.id = al.asset_id
                        WHERE al.section_id = s.id AND a.asset_type = 'PASSAGE'
                        ORDER BY al.sort_order, a.id LIMIT 1) AS passage,
                       audio.id AS audio_id, audio.media_reference, audio.duration_seconds,
                       audio.text_content AS transcript, audio.access_tier
                FROM content_sections s
                JOIN content_package_versions v ON v.id = s.package_version_id
                LEFT JOIN LATERAL (SELECT a.id, a.media_reference, a.duration_seconds, a.text_content, a.access_tier
                                   FROM content_asset_links al JOIN content_assets a ON a.id = al.asset_id
                                   WHERE al.section_id = s.id AND a.asset_type = 'AUDIO'
                                   ORDER BY al.sort_order, a.id LIMIT 1) audio ON TRUE
                WHERE v.package_id = :packageId
                """, byPackage, rs -> {
            UUID audioId = uuid(rs, "audio_id");
            AuthorPackageExtras.Audio audio = audioId == null ? null : new AuthorPackageExtras.Audio(audioId,
                    rs.getString("media_reference"), null, (Integer) rs.getObject("duration_seconds"),
                    rs.getString("transcript"),
                    com.ieltspath.content.domain.vo.AccessTier.valueOf(rs.getString("access_tier")));
            sections.put(uuid(rs, "section_id"), new AuthorPackageExtras.SectionMedia(rs.getString("passage"), audio));
        });

        Map<UUID, AuthorPackageExtras.QuestionInfo> questions = new LinkedHashMap<>();
        jdbc.query("""
                SELECT sq.id AS section_question_id, q.id AS question_id, left(qv.stem, %d) AS stem,
                       qv.status, q.purpose,
                       (SELECT max(newer.version_number) FROM question_versions newer
                        WHERE newer.question_id = qv.question_id AND newer.status = 'PUBLISHED'
                          AND newer.version_number > qv.version_number) AS newer_version_number
                FROM section_questions sq
                JOIN content_sections s ON s.id = sq.section_id
                JOIN content_package_versions v ON v.id = s.package_version_id
                JOIN question_versions qv ON qv.id = sq.question_version_id
                JOIN questions q ON q.id = qv.question_id
                WHERE v.package_id = :packageId
                """.formatted(STEM_PREVIEW_LENGTH), byPackage, rs -> {
            questions.put(uuid(rs, "section_question_id"), new AuthorPackageExtras.QuestionInfo(
                    uuid(rs, "question_id"), rs.getString("stem"), rs.getString("status"), rs.getString("purpose"),
                    (Integer) rs.getObject("newer_version_number")));
        });
        return new AuthorPackageExtras(sections, questions);
    }

    private static List<Integer> partNos(ResultSet rs) throws SQLException {
        java.sql.Array array = rs.getArray("part_nos");
        if (array == null) return List.of();
        Object[] values = (Object[]) array.getArray();
        return java.util.Arrays.stream(values).map(value -> ((Number) value).intValue()).toList();
    }

    private static String escapeLike(String text) {
        return text.replace("\\", "\\\\").replace("%", "\\%").replace("_", "\\_");
    }

    private static UUID uuid(ResultSet rs, String column) throws SQLException {
        return rs.getObject(column, UUID.class);
    }

    private static Instant instant(ResultSet rs, String column) throws SQLException {
        Timestamp timestamp = rs.getTimestamp(column);
        return timestamp == null ? null : timestamp.toInstant();
    }
}
