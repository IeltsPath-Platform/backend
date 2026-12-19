package com.ieltspath.user.infrastructure.scheduler;

import com.ieltspath.commonobservability.OutboxTraceContext;
import com.ieltspath.user.infrastructure.adapter.OutboxEventRepositoryAdapter;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.jdbc.AutoConfigureTestDatabase;
import org.springframework.boot.test.autoconfigure.orm.jpa.DataJpaTest;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

import java.sql.Timestamp;
import java.time.Instant;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

/** A reset or verification link's raw token is erased once the link has expired and the event never went out. */
@Testcontainers(disabledWithoutDocker = true)
@DataJpaTest(properties = {"spring.cloud.config.enabled=false", "spring.jpa.hibernate.ddl-auto=validate"})
@AutoConfigureTestDatabase(replace = AutoConfigureTestDatabase.Replace.NONE)
@Import({OutboxEventRepositoryAdapter.class, LinkPayloadExpiryScheduler.class})
class LinkPayloadExpiryIntegrationTest {
    @Container
    private static final PostgreSQLContainer<?> POSTGRES = new PostgreSQLContainer<>("postgres:15-alpine");

    @DynamicPropertySource
    static void datasource(DynamicPropertyRegistry registry) {
        registry.add("spring.datasource.url", POSTGRES::getJdbcUrl);
        registry.add("spring.datasource.username", POSTGRES::getUsername);
        registry.add("spring.datasource.password", POSTGRES::getPassword);
        registry.add("spring.datasource.driver-class-name", () -> "org.postgresql.Driver");
    }

    @MockitoBean OutboxTraceContext traceContext;
    @Autowired LinkPayloadExpiryScheduler scheduler;
    @Autowired JdbcTemplate jdbc;

    private UUID event(String type, long ageSeconds) {
        UUID id = UUID.randomUUID();
        jdbc.update("INSERT INTO outbox_events (id, aggregate_type, aggregate_id, event_type, payload, created_at) "
                        + "VALUES (?, 'User', ?, ?, '{\"token\":\"raw\"}', ?)", id, UUID.randomUUID(), type,
                Timestamp.from(Instant.now().minusSeconds(ageSeconds)));
        return id;
    }

    private boolean payloadErased(UUID id) {
        return jdbc.queryForObject("SELECT payload IS NULL FROM outbox_events WHERE id = ?", Boolean.class, id);
    }

    @Test
    @Transactional(propagation = Propagation.NOT_SUPPORTED)
    void anExpiredLinkLosesItsTokenAndIsFailedButARecentOrDeliveredOneIsLeftAlone() {
        UUID oldReset = event("user.password-reset-requested.v1", 16 * 60);
        UUID freshReset = event("user.password-reset-requested.v1", 5 * 60);
        UUID oldVerification = event("user.email-verification-requested.v1", 61 * 60);
        UUID youngVerification = event("user.email-verification-requested.v1", 30 * 60);
        UUID delivered = event("user.password-reset-requested.v1", 3600);
        jdbc.update("UPDATE outbox_events SET published_at = now(), status = 'PUBLISHED' WHERE id = ?", delivered);
        UUID otherNotice = event("user.password-changed.v1", 24 * 3600);

        scheduler.expire();

        assertThat(payloadErased(oldReset)).isTrue();
        assertThat(payloadErased(oldVerification)).isTrue();
        assertThat(payloadErased(freshReset)).isFalse();
        assertThat(payloadErased(youngVerification)).isFalse();
        assertThat(payloadErased(delivered)).isFalse();
        assertThat(payloadErased(otherNotice)).isFalse();
        assertThat(jdbc.queryForObject("SELECT status || ' ' || (failed_at IS NOT NULL) FROM outbox_events WHERE id = ?",
                String.class, oldReset)).isEqualTo("FAILED true");
        assertThat(jdbc.queryForObject("SELECT failed_at IS NULL FROM outbox_events WHERE id = ?", Boolean.class, freshReset))
                .isTrue();
    }
}
