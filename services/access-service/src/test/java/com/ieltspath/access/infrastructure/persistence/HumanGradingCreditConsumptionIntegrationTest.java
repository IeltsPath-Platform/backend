package com.ieltspath.access.infrastructure.persistence;

import com.ieltspath.access.application.command.ConsumeHumanGradingCreditCommand;
import com.ieltspath.access.application.command.RefundHumanGradingCreditCommand;
import com.ieltspath.access.application.usecase.ConsumeHumanGradingCreditUseCase;
import com.ieltspath.access.domain.exception.DuplicateIdempotencyException;
import com.ieltspath.access.domain.exception.InsufficientCreditsException;
import com.ieltspath.access.infrastructure.persistence.adapter.JdbcHumanGradingCreditConsumptionRepository;
import com.ieltspath.access.infrastructure.persistence.adapter.PlanRepositoryAdapter;
import com.ieltspath.access.infrastructure.persistence.adapter.OutboxEventRepositoryAdapter;
import com.ieltspath.access.infrastructure.persistence.adapter.SubscriptionRepositoryAdapter;
import com.ieltspath.access.infrastructure.persistence.mapper.AccessPersistenceMapper;
import com.ieltspath.commonobservability.CorrelationRabbitAutoConfiguration;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.jdbc.AutoConfigureTestDatabase;
import org.springframework.boot.test.autoconfigure.orm.jpa.DataJpaTest;
import org.springframework.boot.test.autoconfigure.orm.jpa.TestEntityManager;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;

@Testcontainers
@DataJpaTest(properties = {"spring.cloud.config.enabled=false", "spring.jpa.hibernate.ddl-auto=validate"})
@AutoConfigureTestDatabase(replace = AutoConfigureTestDatabase.Replace.NONE)
@Import({ConsumeHumanGradingCreditUseCase.class, SubscriptionRepositoryAdapter.class,
        OutboxEventRepositoryAdapter.class, JdbcHumanGradingCreditConsumptionRepository.class,
        PlanRepositoryAdapter.class, AccessPersistenceMapper.class, CorrelationRabbitAutoConfiguration.class})
class HumanGradingCreditConsumptionIntegrationTest {
    @Container static final PostgreSQLContainer<?> POSTGRES = new PostgreSQLContainer<>("postgres:15-alpine");

    @DynamicPropertySource
    static void datasource(DynamicPropertyRegistry registry) {
        registry.add("spring.datasource.url", POSTGRES::getJdbcUrl);
        registry.add("spring.datasource.username", POSTGRES::getUsername);
        registry.add("spring.datasource.password", POSTGRES::getPassword);
    }

    @Autowired ConsumeHumanGradingCreditUseCase credits;
    @Autowired JdbcTemplate jdbc;
    @Autowired TestEntityManager entityManager;

    @Test
    void consumingTwiceForOneSubmissionDebitsOnceAndRefundIsIdempotent() {
        UUID user = UUID.randomUUID();
        UUID subscription = activeSubscription(user, 2);
        UUID submission = UUID.randomUUID();

        assertTrue(credits.consume(new ConsumeHumanGradingCreditCommand(user, submission)).charged());
        assertFalse(credits.consume(new ConsumeHumanGradingCreditCommand(user, submission)).charged(),
                "a repeat finds the credit already spent");
        entityManager.flush();
        assertEquals(1, usedCredits(subscription));
        assertEquals(1, count("SELECT count(*) FROM outbox_events WHERE event_type='HumanGradingCreditConsumed'"));

        assertEquals(2, credits.refund(new RefundHumanGradingCreditCommand(user, submission)));
        assertEquals(2, credits.refund(new RefundHumanGradingCreditCommand(user, submission)));
        entityManager.flush();
        assertEquals(0, usedCredits(subscription));
        assertEquals(1, count("SELECT count(*) FROM outbox_events WHERE event_type='HumanGradingCreditRefunded'"));
    }

    @Test
    void consumingAgainAfterARefundChargesTheCreditAgain() {
        UUID user = UUID.randomUUID();
        UUID subscription = activeSubscription(user, 2);
        UUID submission = UUID.randomUUID();

        assertEquals(1, credits.execute(new ConsumeHumanGradingCreditCommand(user, submission)));
        assertEquals(2, credits.refund(new RefundHumanGradingCreditCommand(user, submission)));
        entityManager.flush();
        assertEquals(0, usedCredits(subscription));

        assertTrue(credits.consume(new ConsumeHumanGradingCreditCommand(user, submission)).charged(),
                "after a refund the next request spends a credit again");
        assertFalse(credits.consume(new ConsumeHumanGradingCreditCommand(user, submission)).charged());
        entityManager.flush();
        assertEquals(1, usedCredits(subscription));
        assertEquals(2, count("SELECT count(*) FROM outbox_events WHERE event_type='HumanGradingCreditConsumed'"));

        assertEquals(2, credits.refund(new RefundHumanGradingCreditCommand(user, submission)));
        assertEquals(2, credits.refund(new RefundHumanGradingCreditCommand(user, submission)));
        entityManager.flush();
        assertEquals(0, usedCredits(subscription));
    }

    @Test
    void submissionIdCannotConsumeAnotherUsersCredit() {
        UUID user = UUID.randomUUID();
        UUID subscription = activeSubscription(user, 2);
        UUID submission = UUID.randomUUID();
        credits.execute(new ConsumeHumanGradingCreditCommand(user, submission));

        assertThrows(DuplicateIdempotencyException.class,
                () -> credits.execute(new ConsumeHumanGradingCreditCommand(UUID.randomUUID(), submission)));
        entityManager.flush();
        assertEquals(1, usedCredits(subscription));
    }

    @Test
    void premiumConsumptionSpendsCreditAndRefundRestoresIt() {
        UUID user = UUID.randomUUID();
        UUID subscription = activePremiumSubscription(user, 2);
        UUID submission = UUID.randomUUID();

        var first = credits.consume(new ConsumeHumanGradingCreditCommand(user, submission));
        assertTrue(first.charged());
        assertFalse(credits.consume(new ConsumeHumanGradingCreditCommand(user, submission)).charged());
        entityManager.flush();
        assertEquals(1, usedCredits(subscription));
        assertEquals(2, credits.refund(new RefundHumanGradingCreditCommand(user, submission)));
        entityManager.flush();
        assertEquals(0, usedCredits(subscription));
        assertEquals(1, count("SELECT count(*) FROM outbox_events WHERE event_type='HumanGradingCreditConsumed'"));
        assertEquals(1, count("SELECT count(*) FROM outbox_events WHERE event_type='HumanGradingCreditRefunded'"));
    }

    @Test
    void premiumCannotConsumeMoreThanItsGrantedCredits() {
        UUID user = UUID.randomUUID();
        activePremiumSubscription(user, 1);

        assertTrue(credits.consume(new ConsumeHumanGradingCreditCommand(user, UUID.randomUUID())).charged());
        assertThrows(InsufficientCreditsException.class,
                () -> credits.consume(new ConsumeHumanGradingCreditCommand(user, UUID.randomUUID())));
    }

    @Test
    void refundOfACreditSpentOnAnEarlierDayBecomesABonusCredit() {
        UUID user = UUID.randomUUID();
        UUID subscription = activePremiumSubscription(user, 4);
        UUID submission = UUID.randomUUID();
        credits.consume(new ConsumeHumanGradingCreditCommand(user, submission));
        entityManager.flush();
        spendItTwoDaysAgo(submission);

        assertEquals(4, credits.refund(new RefundHumanGradingCreditCommand(user, submission)));
        assertEquals(4, credits.refund(new RefundHumanGradingCreditCommand(user, submission)));
        entityManager.flush();

        assertEquals(1, bonusCredits(subscription), "the same submission is given back once");
        assertEquals(1, usedCredits(subscription), "today's counter is left alone");
    }

    @Test
    void aBonusCreditIsSpentAfterTheAllowanceAndReturnsAsABonusCredit() {
        UUID user = UUID.randomUUID();
        UUID subscription = activePremiumSubscription(user, 1);
        jdbc.update("UPDATE subscriptions SET human_grading_bonus_credits = 1 WHERE id = ?", subscription);
        UUID daily = UUID.randomUUID();
        UUID bonus = UUID.randomUUID();

        credits.consume(new ConsumeHumanGradingCreditCommand(user, daily));
        assertEquals(0, credits.execute(new ConsumeHumanGradingCreditCommand(user, bonus)));
        entityManager.flush();
        assertEquals("DAILY", creditSource(daily));
        assertEquals("BONUS", creditSource(bonus));
        assertEquals(0, bonusCredits(subscription));

        assertEquals(1, credits.refund(new RefundHumanGradingCreditCommand(user, bonus)));
        entityManager.flush();
        assertEquals(1, bonusCredits(subscription));
        assertEquals(1, usedCredits(subscription));
    }

    @Test
    void chargingARefundedSubmissionAgainRecordsTheNewSource() {
        UUID user = UUID.randomUUID();
        UUID subscription = activePremiumSubscription(user, 1);
        UUID submission = UUID.randomUUID();
        credits.consume(new ConsumeHumanGradingCreditCommand(user, submission));
        entityManager.flush();
        spendItTwoDaysAgo(submission);
        credits.refund(new RefundHumanGradingCreditCommand(user, submission));
        entityManager.flush();

        assertTrue(credits.consume(new ConsumeHumanGradingCreditCommand(user, submission)).charged());
        entityManager.flush();

        assertEquals("BONUS", creditSource(submission), "today's only credit is already used");
        assertEquals(0, bonusCredits(subscription));
        assertEquals(1, count("SELECT count(*) FROM human_grading_credit_consumptions "
                + "WHERE refunded_at IS NULL AND consumed_at > CURRENT_TIMESTAMP - interval '1 day'"));
    }

    private void spendItTwoDaysAgo(UUID submission) {
        jdbc.update("UPDATE human_grading_credit_consumptions SET consumed_at = consumed_at - interval '2 days' WHERE submission_id = ?",
                submission);
    }

    private int bonusCredits(UUID subscription) {
        return jdbc.queryForObject("SELECT human_grading_bonus_credits FROM subscriptions WHERE id=?", Integer.class,
                subscription);
    }

    private String creditSource(UUID submission) {
        return jdbc.queryForObject("SELECT credit_source FROM human_grading_credit_consumptions WHERE submission_id=?",
                String.class, submission);
    }

    private UUID activeSubscription(UUID user, int total) {
        UUID subscription = UUID.randomUUID();
        jdbc.update("""
                INSERT INTO subscriptions(id,user_id,plan_id,status,starts_at,source_type,
                    human_grading_credits_total,human_grading_credits_used)
                VALUES (?,?,'11111111-1111-1111-1111-111111111111','ACTIVE',CURRENT_TIMESTAMP,'ADMIN',?,0)
                """, subscription, user, total);
        return subscription;
    }

    private UUID activePremiumSubscription(UUID user, int total) {
        UUID subscription = UUID.randomUUID();
        jdbc.update("""
                INSERT INTO subscriptions(id,user_id,plan_id,status,starts_at,source_type,
                    human_grading_credits_total,human_grading_credits_used)
                VALUES (?,?,'22222222-2222-2222-2222-222222222222','ACTIVE',CURRENT_TIMESTAMP,'ADMIN',?,0)
                """, subscription, user, total);
        return subscription;
    }

    private int usedCredits(UUID subscription) {
        return jdbc.queryForObject("SELECT human_grading_credits_used FROM subscriptions WHERE id=?", Integer.class,
                subscription);
    }

    private int count(String sql) {
        return jdbc.queryForObject(sql, Integer.class);
    }
}
