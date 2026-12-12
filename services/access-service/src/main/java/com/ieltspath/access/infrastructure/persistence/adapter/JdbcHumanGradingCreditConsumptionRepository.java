package com.ieltspath.access.infrastructure.persistence.adapter;

import com.ieltspath.access.domain.entity.HumanGradingCreditConsumption;
import com.ieltspath.access.domain.repository.HumanGradingCreditConsumptionRepository;
import com.ieltspath.access.domain.vo.HumanGradingCreditSource;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

import java.time.Instant;
import java.util.Optional;
import java.util.UUID;

@Repository
public class JdbcHumanGradingCreditConsumptionRepository implements HumanGradingCreditConsumptionRepository {
    private final JdbcTemplate jdbc;

    public JdbcHumanGradingCreditConsumptionRepository(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    @Override
    public void lockSubmission(UUID submissionId) {
        jdbc.query("SELECT pg_advisory_xact_lock(hashtextextended(?, 0))", rs -> null, "human-grading:" + submissionId);
    }

    @Override
    public Optional<UUID> closedMockKeyOwner(UUID creditKey) {
        return jdbc.query("SELECT user_id FROM mock_examiner_credit_keys WHERE credit_key=? AND closed_at IS NOT NULL",
                (row, index) -> row.getObject(1, UUID.class), creditKey).stream().findFirst();
    }

    @Override
    public Optional<UUID> mockKeyOwner(UUID creditKey) {
        return jdbc.query("SELECT user_id FROM mock_examiner_credit_keys WHERE credit_key=?",
                (row, index) -> row.getObject(1, UUID.class), creditKey).stream().findFirst();
    }

    @Override
    public void registerMockKey(UUID creditKey, UUID userId) {
        jdbc.update("INSERT INTO mock_examiner_credit_keys(credit_key,user_id) VALUES (?,?) ON CONFLICT DO NOTHING",
                creditKey, userId);
    }

    @Override
    public void closeMockKey(UUID creditKey) {
        jdbc.update("UPDATE mock_examiner_credit_keys SET closed_at=COALESCE(closed_at,CURRENT_TIMESTAMP) WHERE credit_key=?",
                creditKey);
    }

    @Override
    public Optional<HumanGradingCreditConsumption> findBySubmissionId(UUID submissionId) {
        return jdbc.query("""
                SELECT submission_id, user_id, subscription_id, remaining_credits, refunded_at, credit_spent, credit_source
                FROM human_grading_credit_consumptions WHERE submission_id = ?
                """, (rs, row) -> new HumanGradingCreditConsumption(
                rs.getObject("submission_id", UUID.class), rs.getObject("user_id", UUID.class),
                rs.getObject("subscription_id", UUID.class), rs.getInt("remaining_credits"),
                rs.getTimestamp("refunded_at") == null ? null : rs.getTimestamp("refunded_at").toInstant(),
                rs.getBoolean("credit_spent"),
                HumanGradingCreditSource.valueOf(rs.getString("credit_source"))), submissionId)
                .stream().findFirst();
    }

    @Override
    public Optional<Instant> consumedAt(UUID submissionId) {
        return jdbc.query("SELECT consumed_at FROM human_grading_credit_consumptions WHERE submission_id = ?",
                (rs, row) -> rs.getTimestamp("consumed_at").toInstant(), submissionId).stream().findFirst();
    }

    @Override
    public void save(HumanGradingCreditConsumption consumption) {
        jdbc.update("""
                INSERT INTO human_grading_credit_consumptions(submission_id,user_id,subscription_id,remaining_credits,credit_spent,credit_source)
                VALUES (?,?,?,?,?,?)
                """, consumption.submissionId(), consumption.userId(), consumption.subscriptionId(),
                consumption.remainingCredits(), consumption.creditSpent(), consumption.creditSource().name());
    }

    @Override
    public void markRefunded(UUID submissionId, int remainingCredits) {
        jdbc.update("""
                UPDATE human_grading_credit_consumptions
                SET refunded_at = CURRENT_TIMESTAMP, remaining_credits = ?
                WHERE submission_id = ? AND refunded_at IS NULL
                """, remainingCredits, submissionId);
    }

    @Override
    public void markReconsumed(UUID submissionId, UUID subscriptionId, int remainingCredits, boolean creditSpent,
                               HumanGradingCreditSource creditSource) {
        jdbc.update("""
                UPDATE human_grading_credit_consumptions
                SET refunded_at = NULL, consumed_at = CURRENT_TIMESTAMP, subscription_id = ?, remaining_credits = ?, credit_spent = ?,
                    credit_source = ?
                WHERE submission_id = ? AND refunded_at IS NOT NULL
                """, subscriptionId, remainingCredits, creditSpent, creditSource.name(), submissionId);
    }
}
