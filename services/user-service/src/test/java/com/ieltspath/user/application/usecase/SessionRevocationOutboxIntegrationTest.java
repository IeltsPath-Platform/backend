package com.ieltspath.user.application.usecase;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.ieltspath.commonobservability.OutboxTraceContext;
import com.ieltspath.events.user.UserSessionsRevokedV1;
import com.ieltspath.user.application.port.AccessTokenRevocationStore;
import com.ieltspath.user.application.port.AuthMetrics;
import com.ieltspath.user.domain.aggregate.RefreshToken;
import com.ieltspath.user.infrastructure.adapter.OutboxEventRepositoryAdapter;
import com.ieltspath.user.infrastructure.adapter.RefreshTokenRepositoryAdapter;
import io.micrometer.tracing.Tracer;
import io.micrometer.tracing.propagation.Propagator;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.autoconfigure.ImportAutoConfiguration;
import org.springframework.boot.autoconfigure.jackson.JacksonAutoConfiguration;
import org.springframework.boot.test.autoconfigure.jdbc.AutoConfigureTestDatabase;
import org.springframework.boot.test.autoconfigure.orm.jpa.DataJpaTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

import java.time.LocalDateTime;
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * Ending sessions writes {@code user.sessions-revoked.v1} to the outbox in the transaction that revokes the refresh
 * tokens, on the real schema: both commit together, and both disappear when the transaction rolls back.
 */
@Testcontainers(disabledWithoutDocker = true)
@DataJpaTest(properties = {"spring.cloud.config.enabled=false", "spring.jpa.hibernate.ddl-auto=validate"})
@AutoConfigureTestDatabase(replace = AutoConfigureTestDatabase.Replace.NONE)
@ImportAutoConfiguration(JacksonAutoConfiguration.class)
@Import({RefreshTokenRepositoryAdapter.class, OutboxEventRepositoryAdapter.class, UserNoticeOutbox.class,
        SessionRevocationOutbox.class, RevokeMySessionUseCase.class, RevokeAllMySessionsUseCase.class,
        SessionRevocationOutboxIntegrationTest.Tracing.class})
@Transactional(propagation = Propagation.NOT_SUPPORTED)
class SessionRevocationOutboxIntegrationTest {
    @Container
    private static final PostgreSQLContainer<?> POSTGRES = new PostgreSQLContainer<>("postgres:15-alpine");

    @DynamicPropertySource
    static void datasource(DynamicPropertyRegistry registry) {
        registry.add("spring.datasource.url", POSTGRES::getJdbcUrl);
        registry.add("spring.datasource.username", POSTGRES::getUsername);
        registry.add("spring.datasource.password", POSTGRES::getPassword);
    }

    @TestConfiguration
    static class Tracing {
        @Bean
        OutboxTraceContext outboxTraceContext(ObjectProvider<Tracer> tracer, ObjectProvider<Propagator> propagator) {
            return new OutboxTraceContext(tracer, propagator);
        }
    }

    @MockitoBean AccessTokenRevocationStore accessTokens;
    @MockitoBean AuthAuditSupport authAudit;
    @MockitoBean AuthMetrics authMetrics;

    @Autowired RefreshTokenRepositoryAdapter tokens;
    @Autowired RevokeMySessionUseCase revokeOne;
    @Autowired RevokeAllMySessionsUseCase revokeAll;
    @Autowired JdbcTemplate jdbc;
    @Autowired ObjectMapper json;
    @Autowired PlatformTransactionManager transactions;

    @Test
    void revokingOneSessionCommitsTheEventWithTheRevocation() throws Exception {
        UUID userId = newUser();
        RefreshToken phone = activeToken(userId);
        RefreshToken laptop = activeToken(userId);

        revokeOne.execute(userId, phone.getFamilyId());

        assertThat(reasonOf(phone)).isEqualTo("SESSION_REVOKED");
        assertThat(reasonOf(laptop)).isNull();
        JsonNode event = onlyEventOf(userId);
        assertThat(event.get("eventType").asText()).isEqualTo(UserSessionsRevokedV1.EVENT_TYPE);
        assertThat(event.get("userId").asText()).isEqualTo(userId.toString());
        assertThat(event.get("allSessions").asBoolean()).isFalse();
        assertThat(event.get("sessionIds")).hasSize(1);
        assertThat(event.get("sessionIds").get(0).asText()).isEqualTo(phone.getFamilyId().toString());
        assertThat(event.get("reason").asText()).isEqualTo("USER_REQUEST");
    }

    @Test
    void revokingEveryOtherSessionKeepsTheCurrentOneInTheEvent() throws Exception {
        UUID userId = newUser();
        RefreshToken current = activeToken(userId);
        RefreshToken other = activeToken(userId);

        revokeAll.execute(userId, current.getFamilyId(), true);

        assertThat(reasonOf(current)).isNull();
        assertThat(reasonOf(other)).isEqualTo("SESSION_REVOKED");
        JsonNode event = onlyEventOf(userId);
        assertThat(event.get("allSessions").asBoolean()).isTrue();
        assertThat(event.get("sessionIds")).isEmpty();
        assertThat(event.get("exceptSessionId").asText()).isEqualTo(current.getFamilyId().toString());
    }

    @Test
    void revokingEverySessionSendsTheAllSessionsEvent() throws Exception {
        UUID userId = newUser();
        RefreshToken current = activeToken(userId);

        revokeAll.execute(userId, current.getFamilyId(), false);

        assertThat(reasonOf(current)).isEqualTo("SESSION_REVOKED");
        JsonNode event = onlyEventOf(userId);
        assertThat(event.get("allSessions").asBoolean()).isTrue();
        assertThat(event.get("exceptSessionId").isNull()).isTrue();
    }

    @Test
    void aRolledBackRevocationLeavesNoEvent() {
        UUID userId = newUser();
        RefreshToken phone = activeToken(userId);

        assertThatThrownBy(() -> new TransactionTemplate(transactions).executeWithoutResult(status -> {
            revokeOne.execute(userId, phone.getFamilyId());
            throw new IllegalStateException("a later step of the same transaction failed");
        })).isInstanceOf(IllegalStateException.class);

        assertThat(reasonOf(phone)).isNull();
        assertThat(eventsOf(userId)).isEmpty();
    }

    private JsonNode onlyEventOf(UUID userId) throws Exception {
        List<String> payloads = eventsOf(userId);
        assertThat(payloads).hasSize(1);
        return json.readTree(payloads.getFirst());
    }

    private List<String> eventsOf(UUID userId) {
        return jdbc.queryForList("SELECT payload FROM outbox_events WHERE aggregate_id = ? AND event_type = ?",
                String.class, userId, UserSessionsRevokedV1.EVENT_TYPE);
    }

    private UUID newUser() {
        UUID id = UUID.randomUUID();
        jdbc.update("INSERT INTO users (id, email, full_name, password_hash, status) VALUES (?, ?, 'Test User', 'hash', 'ACTIVE')",
                id, id + "@example.com");
        return id;
    }

    private RefreshToken activeToken(UUID userId) {
        LocalDateTime now = LocalDateTime.now();
        return tokens.save(RefreshToken.builder()
                .userId(userId)
                .tokenHash(UUID.randomUUID().toString())
                .expiresAt(now.plusDays(30))
                .familyId(UUID.randomUUID())
                .sessionStartedAt(now)
                .lastUsedAt(now)
                .build());
    }

    private String reasonOf(RefreshToken token) {
        return jdbc.queryForObject("SELECT revoked_reason FROM refresh_tokens WHERE id = ?", String.class, token.getId());
    }
}
