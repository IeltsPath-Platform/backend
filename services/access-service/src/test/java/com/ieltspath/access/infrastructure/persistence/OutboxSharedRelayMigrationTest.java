package com.ieltspath.access.infrastructure.persistence;

import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.DriverManagerDataSource;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

/** The columns the shared relay needs are added to an outbox that already holds rows; only FAILED rows get a failure time. */
@Testcontainers(disabledWithoutDocker = true)
class OutboxSharedRelayMigrationTest {
    @Container
    private static final PostgreSQLContainer<?> POSTGRES = new PostgreSQLContainer<>("postgres:15-alpine");

    @Test
    void existingRowsKeepTheirStateAndOnlyFailedOnesGetAFailureTime() {
        var dataSource = new DriverManagerDataSource(POSTGRES.getJdbcUrl(), POSTGRES.getUsername(), POSTGRES.getPassword());
        Flyway.configure().dataSource(dataSource).locations("classpath:db/migration").target("21").load().migrate();
        JdbcTemplate jdbc = new JdbcTemplate(dataSource);
        UUID pending = row(jdbc, "PENDING");
        UUID notRelayed = row(jdbc, "NOT_RELAYED");
        UUID failed = row(jdbc, "FAILED");

        Flyway.configure().dataSource(dataSource).locations("classpath:db/migration").load().migrate();

        assertThat(failedAt(jdbc, failed)).isTrue();
        assertThat(failedAt(jdbc, pending)).isFalse();
        assertThat(failedAt(jdbc, notRelayed)).isFalse();
        assertThat(jdbc.queryForObject("SELECT status FROM outbox_events WHERE id = ?", String.class, notRelayed))
                .isEqualTo("NOT_RELAYED");
    }

    private static UUID row(JdbcTemplate jdbc, String status) {
        UUID id = UUID.randomUUID();
        jdbc.update("INSERT INTO outbox_events (id, aggregate_type, aggregate_id, event_type, payload, status) "
                + "VALUES (?, 'Subscription', ?, 'SubscriptionGranted', '{}'::jsonb, ?)", id, UUID.randomUUID(), status);
        return id;
    }

    private static boolean failedAt(JdbcTemplate jdbc, UUID id) {
        return jdbc.queryForObject("SELECT failed_at IS NOT NULL FROM outbox_events WHERE id = ?", Boolean.class, id);
    }
}
