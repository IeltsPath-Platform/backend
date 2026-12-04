package com.ieltspath.user.infrastructure.persistence;

import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.DriverManagerDataSource;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

/** The columns the shared relay needs are added to an outbox that already holds rows, and failed rows stay failed. */
@Testcontainers(disabledWithoutDocker = true)
class OutboxSharedRelayMigrationTest {
    @Container
    private static final PostgreSQLContainer<?> POSTGRES = new PostgreSQLContainer<>("postgres:15-alpine");

    @Test
    void existingRowsKeepTheirStateAndFailedOnesGetAFailureTime() {
        var dataSource = new DriverManagerDataSource(POSTGRES.getJdbcUrl(), POSTGRES.getUsername(), POSTGRES.getPassword());
        Flyway.configure().dataSource(dataSource).locations("classpath:db/migration").target("26").load().migrate();
        JdbcTemplate jdbc = new JdbcTemplate(dataSource);
        UUID pending = row(jdbc, "PENDING");
        UUID published = row(jdbc, "PUBLISHED");
        UUID failed = row(jdbc, "FAILED");
        jdbc.update("UPDATE outbox_events SET published_at = now() WHERE id = ?", published);

        Flyway.configure().dataSource(dataSource).locations("classpath:db/migration").load().migrate();

        assertThat(failedAt(jdbc, pending)).isFalse();
        assertThat(failedAt(jdbc, published)).isFalse();
        assertThat(failedAt(jdbc, failed)).isTrue();
        assertThat(jdbc.queryForObject("SELECT next_attempt_at IS NULL FROM outbox_events WHERE id = ?", Boolean.class, pending))
                .isTrue();
    }

    private static UUID row(JdbcTemplate jdbc, String status) {
        UUID id = UUID.randomUUID();
        jdbc.update("INSERT INTO outbox_events (id, aggregate_type, aggregate_id, event_type, payload, status) "
                + "VALUES (?, 'User', ?, 'user.password-changed.v1', '{}', ?)", id, UUID.randomUUID(), status);
        return id;
    }

    private static boolean failedAt(JdbcTemplate jdbc, UUID id) {
        return jdbc.queryForObject("SELECT failed_at IS NOT NULL FROM outbox_events WHERE id = ?", Boolean.class, id);
    }
}
