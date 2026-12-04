package com.ieltspath.library.infrastructure.messaging;

import com.ieltspath.commonoutbox.OutboxRelay;
import com.ieltspath.commonoutbox.OutboxStore;
import io.micrometer.core.instrument.simple.SimpleMeterRegistry;
import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.DriverManagerDataSource;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

/** Library's outbox table under the shared relay on the real schema, and the migration that prepared it. */
@Testcontainers(disabledWithoutDocker = true)
class LibraryOutboxFlowIntegrationTest {
    @Container
    static final PostgreSQLContainer<?> POSTGRES = new PostgreSQLContainer<>("postgres:15-alpine");

    private static UUID insert(JdbcTemplate jdbc, String status) {
        UUID id = UUID.randomUUID();
        jdbc.update("INSERT INTO outbox_events (id, aggregate_type, aggregate_id, event_type, payload, status) "
                + "VALUES (?, 'Learner', ?, 'VocabularyReviewDue', '{\"userId\":\"x\"}'::jsonb, ?)", id, UUID.randomUUID(), status);
        return id;
    }

    @Test
    void migrationKeepsExistingRowsAndGivesFailedOnesAFailureTimeThenTheRelayDeliversWhatIsWaiting() {
        var dataSource = new DriverManagerDataSource(POSTGRES.getJdbcUrl(), POSTGRES.getUsername(), POSTGRES.getPassword());
        Flyway.configure().dataSource(dataSource).locations("classpath:db/migration").target("47").load().migrate();
        JdbcTemplate jdbc = new JdbcTemplate(dataSource);
        UUID waiting = insert(jdbc, "PENDING");
        UUID failed = insert(jdbc, "FAILED");

        Flyway.configure().dataSource(dataSource).locations("classpath:db/migration").load().migrate();

        assertThat(jdbc.queryForObject("SELECT failed_at IS NOT NULL FROM outbox_events WHERE id = ?", Boolean.class, failed))
                .isTrue();
        assertThat(jdbc.queryForObject("SELECT failed_at IS NULL AND next_attempt_at IS NULL FROM outbox_events WHERE id = ?",
                Boolean.class, waiting)).isTrue();

        List<UUID> sent = new ArrayList<>();
        OutboxStore store = new LibraryOutboxConfig().libraryOutboxStore(jdbc);
        OutboxRelay relay = new OutboxRelay(store, record -> {
            sent.add(record.id());
            assertThat(record.extra()).containsKey("aggregate_id");
        }, new SimpleMeterRegistry(), null, "library", 50, 12, Duration.ofSeconds(60));

        assertThat(relay.publishPendingBatch()).isEqualTo(1);

        assertThat(sent).containsExactly(waiting);
        Map<String, Object> row = jdbc.queryForMap("SELECT status, published_at FROM outbox_events WHERE id = ?", waiting);
        assertThat(row.get("status")).isEqualTo("PUBLISHED");
        assertThat(row.get("published_at")).isNotNull();
        assertThat(jdbc.queryForObject("SELECT status FROM outbox_events WHERE id = ?", String.class, failed)).isEqualTo("FAILED");
    }
}
