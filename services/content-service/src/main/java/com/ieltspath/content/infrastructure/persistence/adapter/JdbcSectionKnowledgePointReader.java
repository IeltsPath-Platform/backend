package com.ieltspath.content.infrastructure.persistence.adapter;

import com.ieltspath.content.application.port.SectionKnowledgePointReader;
import com.ieltspath.content.domain.vo.Skill;
import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.stereotype.Component;

import java.util.List;
import java.util.Map;
import java.util.UUID;

@Component
public class JdbcSectionKnowledgePointReader implements SectionKnowledgePointReader {

    private final NamedParameterJdbcTemplate jdbc;

    public JdbcSectionKnowledgePointReader(NamedParameterJdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    @Override
    public List<Point> eligible(UUID packageId, Skill skill) {
        List<Map<String, Object>> scope = jdbc.queryForList(
                "SELECT package_type, topic_id, course_id, lesson_id FROM content_packages WHERE id = :id",
                new MapSqlParameterSource("id", packageId));
        if (scope.isEmpty()) return List.of();
        Map<String, Object> pkg = scope.getFirst();
        String type = (String) pkg.get("package_type");
        String restriction = "";
        var parameters = new MapSqlParameterSource("skill", skill.name());
        if ("TOPIC_TEST".equals(type) && pkg.get("topic_id") != null) {
            restriction = " AND kp.topic_id = :topic";
            parameters.addValue("topic", pkg.get("topic_id"));
        } else if ("COURSE_TEST".equals(type) && pkg.get("course_id") != null) {
            restriction = " AND kp.topic_id IN (SELECT t.id FROM topics t WHERE t.course_id = :course)";
            parameters.addValue("course", pkg.get("course_id"));
        } else if ("PRACTICE_SET".equals(type) && pkg.get("lesson_id") != null) {
            restriction = " AND kp.id IN (SELECT lk.knowledge_point_id FROM lesson_knowledge_points lk WHERE lk.lesson_id = :lesson)";
            parameters.addValue("lesson", pkg.get("lesson_id"));
        }
        return jdbc.query("""
                SELECT kp.id, kp.code, kp.name, kp.description
                FROM knowledge_points kp
                WHERE kp.status = 'ACTIVE' AND (kp.skill = :skill OR kp.skill = 'ALL')
                  AND NOT EXISTS (SELECT 1 FROM error_types et WHERE et.trap_knowledge_point_id = kp.id)
                """ + restriction + " ORDER BY kp.code",
                parameters, (rs, row) -> new Point(rs.getObject("id", UUID.class), rs.getString("code"),
                        rs.getString("name"), rs.getString("description")));
    }
}
