package com.ieltspath.content.infrastructure.persistence.adapter;

import com.ieltspath.content.application.port.ExamQuarterStore;
import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.stereotype.Repository;

import java.sql.Types;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

@Repository
public class JdbcExamQuarterStore implements ExamQuarterStore {
    private final NamedParameterJdbcTemplate jdbc;

    public JdbcExamQuarterStore(NamedParameterJdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    @Override
    public Optional<Entry> find(UUID packageId) {
        return jdbc.query("SELECT package_type, exam_quarter FROM content_packages WHERE id = :id",
                Map.of("id", packageId),
                (rs, row) -> new Entry(rs.getString("package_type"), rs.getString("exam_quarter"))).stream().findFirst();
    }

    @Override
    public void save(UUID packageId, String examQuarter) {
        jdbc.update("UPDATE content_packages SET exam_quarter = :quarter, updated_at = CURRENT_TIMESTAMP WHERE id = :id",
                new MapSqlParameterSource("id", packageId).addValue("quarter", examQuarter, Types.VARCHAR));
    }
}