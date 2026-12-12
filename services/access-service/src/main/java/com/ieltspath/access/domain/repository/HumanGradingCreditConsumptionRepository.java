package com.ieltspath.access.domain.repository;

import com.ieltspath.access.domain.entity.HumanGradingCreditConsumption;
import com.ieltspath.access.domain.vo.HumanGradingCreditSource;

import java.time.Instant;
import java.util.Optional;
import java.util.UUID;

public interface HumanGradingCreditConsumptionRepository {
    void lockSubmission(UUID submissionId);
    Optional<HumanGradingCreditConsumption> findBySubmissionId(UUID submissionId);
    /** When the credit of this submission was last charged; decides which day's allowance a refund returns to. */
    Optional<Instant> consumedAt(UUID submissionId);
    void save(HumanGradingCreditConsumption consumption);
    void markRefunded(UUID submissionId, int remainingCredits);
    /** Charges a submission whose earlier credit was refunded: clears the refund and records the new debit. */
    void markReconsumed(UUID submissionId, UUID subscriptionId, int remainingCredits, boolean creditSpent,
                        HumanGradingCreditSource creditSource);

    Optional<UUID> closedMockKeyOwner(UUID creditKey);
    /** Registers the owner, preserving a terminal close recorded by a concurrent request. */
    void registerMockKey(UUID creditKey, UUID userId);
    Optional<UUID> mockKeyOwner(UUID creditKey);
    void closeMockKey(UUID creditKey);
}
