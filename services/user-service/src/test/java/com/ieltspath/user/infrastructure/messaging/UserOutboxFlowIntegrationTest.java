package com.ieltspath.user.infrastructure.messaging;

import com.ieltspath.commonoutbox.OutboxRelay;
import com.ieltspath.commonoutbox.OutboxStore;
import io.micrometer.core.instrument.simple.SimpleMeterRegistry;
import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.DriverManagerDataSource;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

import javax.sql.DataSource;
import java.sql.Timestamp;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

/** User's outbox table under the shared relay, on the real schema: delivery, the erased payload and the old status. */
@Testcontainers(disabledWithoutDocker = true)
class UserOutboxFlowIntegrationTest {
    @Container
    static final PostgreSQLContainer<?> POSTGRES = new PostgreSQLContainer<>("postgres:15-alpine");
    static DataSource dataSource;
    static JdbcTemplate jdbc;

    @BeforeAll
    static void migrate() {
        dataSource = new DriverManagerDataSource(POSTGRES.getJdbcUrl(), POSTGRES.getUsername(), POSTGRES.getPassword());
        jdbc = new JdbcTemplate(dataSource);
    }

    @BeforeEach
    void migrateAndClean() {
        Flyway.configure().dataSource(dataSource).locations("classpath:db/migration").load().migrate();
        jdbc.update("DELETE FROM outbox_events");
    }

    private UUID event(String type, Instant createdAt, String payload) {
        UUID id = UUID.randomUUID();
        jdbc.update("INSERT INTO outbox_events (id, aggregate_type, aggregate_id, event_type, payload, created_at) "
                + "VALUES (?, 'User', ?, ?, ?, ?)", id, UUID.randomUUID(), type, payload, Timestamp.from(createdAt));
        return id;
    }

    private OutboxRelay relay(List<UUID> sent, boolean brokerUp) {
        OutboxStore store = new UserOutboxConfig().userOutboxStore(jdbc);
        return new OutboxRelay(store, record -> {
            if (!brokerUp) throw new IllegalStateException("no confirm");
            sent.add(record.id());
        }, new SimpleMeterRegistry(), null, "user", 50, 5, Duration.ofSeconds(60));
    }

    @Test
    void aPublishedEventKeepsItsOldStatusInStepAndLosesItsPayload() {
        UUID id = event("user.password-changed.v1", Instant.now(), "{\"token\":\"raw\"}");
        List<UUID> sent = new ArrayList<>();

        assertThat(relay(sent, true).publishPendingBatch()).isEqualTo(1);

        assertThat(sent).containsExactly(id);
        Map<String, Object> row = jdbc.queryForMap("SELECT status, payload, published_at FROM outbox_events WHERE id = ?", id);
        assertThat(row.get("status")).isEqualTo("PUBLISHED");
        assertThat(row.get("payload")).isNull();
        assertThat(row.get("published_at")).isNotNull();
    }

    @Test
    void anEventTheBrokerKeepsRefusingEndsFailedWithStatusFailedAfterTheLastAttempt() {
        UUID id = event("user.password-changed.v1", Instant.now(), "{}");
        jdbc.update("UPDATE outbox_events SET retry_count = 4 WHERE id = ?", id);

        relay(new ArrayList<>(), false).publishPendingBatch();

        Map<String, Object> row = jdbc.queryForMap("SELECT status, failed_at, payload FROM outbox_events WHERE id = ?", id);
        assertThat(row.get("status")).isEqualTo("FAILED");
        assertThat(row.get("failed_at")).isNotNull();
        assertThat(row.get("payload")).isNotNull();
    }

}
