package com.ieltspath.commonoutbox;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.DriverManagerDataSource;
import org.testcontainers.containers.PostgreSQLContainer;

import java.sql.Timestamp;
import java.time.Instant;
import java.util.UUID;

/** A throwaway outbox table in a PostgreSQL container, with the shared columns plus an aggregate id. */
final class OutboxTestTable {
    private final JdbcTemplate jdbc;

    OutboxTestTable(PostgreSQLContainer<?> postgres) {
        DriverManagerDataSource dataSource = new DriverManagerDataSource(postgres.getJdbcUrl(), postgres.getUsername(),
                postgres.getPassword());
        this.jdbc = new JdbcTemplate(dataSource);
        jdbc.execute("DROP TABLE IF EXISTS test_outbox");
        jdbc.execute("""
                CREATE TABLE test_outbox (
                    id UUID PRIMARY KEY,
                    aggregate_id UUID,
                    event_type VARCHAR(100) NOT NULL,
                    payload JSONB,
                    created_at TIMESTAMPTZ NOT NULL DEFAULT now(),
                    published_at TIMESTAMPTZ,
                    failed_at TIMESTAMPTZ,
                    next_attempt_at TIMESTAMPTZ,
                    retry_count INT NOT NULL DEFAULT 0,
                    status VARCHAR(20) NOT NULL DEFAULT 'PENDING',
                    last_error VARCHAR(500),
                    correlation_id VARCHAR(100),
                    trace_context TEXT)
                """);
    }

    JdbcTemplate jdbc() {
        return jdbc;
    }

    void clear() {
        jdbc.update("DELETE FROM test_outbox");
    }

    UUID insert(String type, Instant createdAt) {
        UUID id = UUID.randomUUID();
        jdbc.update("INSERT INTO test_outbox(id, aggregate_id, event_type, payload, created_at, correlation_id) "
                        + "VALUES (?, ?, ?, '{\"n\":1}'::jsonb, ?, 'corr-1')",
                id, UUID.randomUUID(), type, Timestamp.from(createdAt));
        return id;
    }

    <T> T value(UUID id, String column, Class<T> type) {
        return jdbc.queryForObject("SELECT " + column + " FROM test_outbox WHERE id = ?", type, id);
    }
}
