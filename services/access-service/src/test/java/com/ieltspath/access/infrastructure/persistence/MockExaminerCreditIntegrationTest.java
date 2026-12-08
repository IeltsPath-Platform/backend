package com.ieltspath.access.infrastructure.persistence;

import com.ieltspath.access.application.command.ConsumeHumanGradingCreditCommand;
import com.ieltspath.access.application.command.RefundHumanGradingCreditCommand;
import com.ieltspath.access.application.usecase.ConsumeHumanGradingCreditUseCase;
import com.ieltspath.access.domain.exception.DuplicateIdempotencyException;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.dao.DataAccessException;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import java.nio.charset.StandardCharsets;
import java.security.SecureRandom;
import java.time.Instant;
import java.util.Base64;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** Terminal compensation uses real PostgreSQL transactions and only Assessment's service identity. */
@Testcontainers
@AutoConfigureMockMvc
@SpringBootTest(properties = {"spring.cloud.config.enabled=false", "eureka.client.enabled=false",
        "spring.rabbitmq.listener.simple.auto-startup=false", "app.outbox.relay.enabled=false",
        "app.auth.internal-jwt-issuer=urn:test:gateway"})
class MockExaminerCreditIntegrationTest {
    @Container static final PostgreSQLContainer<?> POSTGRES = new PostgreSQLContainer<>("postgres:15-alpine");
    private static final byte[] KEY = new byte[32];
    private static final UUID ASSESSMENT = UUID.nameUUIDFromBytes("assessment-service".getBytes(StandardCharsets.UTF_8));
    static { new SecureRandom().nextBytes(KEY); }

    @DynamicPropertySource
    static void properties(DynamicPropertyRegistry registry) {
        registry.add("spring.datasource.url", POSTGRES::getJdbcUrl);
        registry.add("spring.datasource.username", POSTGRES::getUsername);
        registry.add("spring.datasource.password", POSTGRES::getPassword);
        registry.add("app.auth.internal-jwt-secret", () -> Base64.getEncoder().encodeToString(KEY));
    }

    @Autowired ConsumeHumanGradingCreditUseCase credits;
    @Autowired JdbcTemplate jdbc;
    @Autowired PlatformTransactionManager transactions;
    @Autowired MockMvc mvc;

    @Test
    void closingBeforeADelayedDebitPreventsBothMockAndOrdinaryConsumption() {
        UUID user = UUID.randomUUID(), key = UUID.randomUUID();
        UUID subscription = subscription(user);
        credits.closeMock(new RefundHumanGradingCreditCommand(user, key));
        credits.closeMock(new RefundHumanGradingCreditCommand(user, key));

        assertThrows(DuplicateIdempotencyException.class,
                () -> credits.consumeMock(new ConsumeHumanGradingCreditCommand(user, key)));
        assertThrows(DuplicateIdempotencyException.class,
                () -> credits.consume(new ConsumeHumanGradingCreditCommand(user, key)));
        assertEquals(0, used(subscription));
        assertEquals(0, count("SELECT count(*) FROM human_grading_credit_consumptions WHERE submission_id=?", key));
        assertEquals(0, events(key, "HumanGradingCreditConsumed"));
    }

    @Test
    void closingAnAlreadyConsumedKeyRefundsExactlyOnceAndNeverReopensIt() {
        UUID user = UUID.randomUUID(), key = UUID.randomUUID();
        UUID subscription = subscription(user);
        assertTrue(credits.consumeMock(new ConsumeHumanGradingCreditCommand(user, key)).charged());
        assertFalse(credits.consumeMock(new ConsumeHumanGradingCreditCommand(user, key)).charged());
        assertEquals(1, used(subscription));

        assertEquals(2, credits.closeMock(new RefundHumanGradingCreditCommand(user, key)));
        assertEquals(2, credits.closeMock(new RefundHumanGradingCreditCommand(user, key)));
        assertThrows(DuplicateIdempotencyException.class,
                () -> credits.consumeMock(new ConsumeHumanGradingCreditCommand(user, key)));
        assertEquals(0, used(subscription));
        assertEquals(1, events(key, "HumanGradingCreditConsumed"));
        assertEquals(1, events(key, "HumanGradingCreditRefunded"));
    }

    @Test
    void anotherLearnerCannotConsumeOrCloseTheOwnersKey() {
        UUID user = UUID.randomUUID(), other = UUID.randomUUID(), key = UUID.randomUUID();
        UUID subscription = subscription(user);
        UUID otherSubscription = subscription(other);
        credits.consumeMock(new ConsumeHumanGradingCreditCommand(user, key));

        assertThrows(DuplicateIdempotencyException.class,
                () -> credits.consumeMock(new ConsumeHumanGradingCreditCommand(other, key)));
        assertThrows(DuplicateIdempotencyException.class,
                () -> credits.closeMock(new RefundHumanGradingCreditCommand(other, key)));
        assertEquals(user, jdbc.queryForObject("SELECT user_id FROM mock_examiner_credit_keys WHERE credit_key=?", UUID.class, key));
        assertNull(jdbc.queryForObject("SELECT closed_at FROM mock_examiner_credit_keys WHERE credit_key=?", Instant.class, key));
        assertEquals(1, used(subscription));
        assertEquals(0, used(otherSubscription));
    }

    @Test
    void aDatabaseFailureRollsBackTheTombstoneAndRefundTogether() {
        UUID user = UUID.randomUUID(), key = UUID.randomUUID();
        UUID subscription = subscription(user);
        credits.consumeMock(new ConsumeHumanGradingCreditCommand(user, key));

        assertThrows(DataAccessException.class, () -> new TransactionTemplate(transactions).executeWithoutResult(status -> {
            credits.closeMock(new RefundHumanGradingCreditCommand(user, key));
            jdbc.execute("SELECT 1 / 0");
        }));

        assertNull(jdbc.queryForObject("SELECT closed_at FROM mock_examiner_credit_keys WHERE credit_key=?", Instant.class, key));
        assertEquals(1, used(subscription));
        assertEquals(0, events(key, "HumanGradingCreditRefunded"));
        assertEquals(2, credits.closeMock(new RefundHumanGradingCreditCommand(user, key)));
        assertEquals(0, used(subscription));
        assertEquals(1, events(key, "HumanGradingCreditRefunded"));
    }

    @Test
    void onlyTheAssessmentServiceIdentityMayActForALearner() throws Exception {
        UUID user = UUID.randomUUID(), key = UUID.randomUUID();
        for (String action : new String[]{"consume", "close"}) {
            mvc.perform(post(route(action)).contentType(MediaType.APPLICATION_JSON).content(body(user, key)))
                    .andExpect(status().isUnauthorized());
            for (UUID subject : new UUID[]{user, UUID.randomUUID()}) {
                mvc.perform(post(route(action)).header("Authorization", token(subject, "CUSTOMER"))
                                .contentType(MediaType.APPLICATION_JSON).content(body(user, key)))
                        .andExpect(status().isForbidden());
            }
            mvc.perform(post(route(action)).header("Authorization", token(ASSESSMENT, "ADMIN"))
                            .contentType(MediaType.APPLICATION_JSON).content(body(user, key)))
                    .andExpect(status().isForbidden());
        }
        assertEquals(0, count("SELECT count(*) FROM mock_examiner_credit_keys WHERE credit_key=?", key));
    }

    @Test
    void serviceRequestsConsumeAndRefundOnceAndRejectKeyOwnerConflicts() throws Exception {
        UUID user = UUID.randomUUID(), key = UUID.randomUUID();
        UUID subscription = subscription(user);
        String service = token(ASSESSMENT, "CUSTOMER");
        mvc.perform(post(route("consume")).header("Authorization", service)
                        .contentType(MediaType.APPLICATION_JSON).content(body(user, key)))
                .andExpect(status().isOk()).andExpect(jsonPath("$.charged").value(true))
                .andExpect(jsonPath("$.remainingCredits").value(1));
        mvc.perform(post(route("close")).header("Authorization", service)
                        .contentType(MediaType.APPLICATION_JSON).content(body(UUID.randomUUID(), key)))
                .andExpect(status().isConflict());
        for (int repeat = 0; repeat < 2; repeat++) {
            mvc.perform(post(route("close")).header("Authorization", service)
                            .contentType(MediaType.APPLICATION_JSON).content(body(user, key)))
                    .andExpect(status().isOk()).andExpect(jsonPath("$.remainingCredits").value(2));
        }
        mvc.perform(post(route("consume")).header("Authorization", service)
                        .contentType(MediaType.APPLICATION_JSON).content(body(user, key)))
                .andExpect(status().isConflict());
        assertEquals(0, used(subscription));
        assertEquals(1, events(key, "HumanGradingCreditRefunded"));
    }

    private UUID subscription(UUID user) {
        UUID id = UUID.randomUUID();
        jdbc.update("INSERT INTO subscriptions(id,user_id,plan_id,status,starts_at,source_type,"
                        + "human_grading_credits_total,human_grading_credits_used) "
                        + "VALUES(?,?,'22222222-2222-2222-2222-222222222222','ACTIVE',CURRENT_TIMESTAMP,'ADMIN',2,0)", id, user);
        return id;
    }

    private int used(UUID subscription) {
        return jdbc.queryForObject("SELECT human_grading_credits_used FROM subscriptions WHERE id=?", Integer.class, subscription);
    }

    private int events(UUID key, String type) {
        return count("SELECT count(*) FROM outbox_events WHERE event_type=? AND payload::jsonb->>'submissionId'=?", type, key.toString());
    }

    private int count(String sql, Object... args) { return jdbc.queryForObject(sql, Integer.class, args); }
    private String route(String action) { return "/internal/access/mock-examiner-credits/" + action; }
    private String body(UUID user, UUID key) { return "{\"userId\":\"" + user + "\",\"creditKey\":\"" + key + "\"}"; }

    private String token(UUID subject, String role) throws Exception {
        String header = encode("{\"alg\":\"HS256\",\"typ\":\"JWT\"}");
        String payload = encode("{\"iss\":\"urn:test:gateway\",\"sub\":\"" + subject + "\",\"exp\":"
                + (Instant.now().getEpochSecond() + 300) + ",\"roles\":[\"" + role + "\"]}");
        String input = header + "." + payload;
        Mac mac = Mac.getInstance("HmacSHA256");
        mac.init(new SecretKeySpec(KEY, "HmacSHA256"));
        return "Bearer " + input + "." + Base64.getUrlEncoder().withoutPadding()
                .encodeToString(mac.doFinal(input.getBytes(StandardCharsets.US_ASCII)));
    }

    private String encode(String value) {
        return Base64.getUrlEncoder().withoutPadding().encodeToString(value.getBytes(StandardCharsets.UTF_8));
    }
}