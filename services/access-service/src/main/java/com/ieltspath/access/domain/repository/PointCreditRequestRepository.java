package com.ieltspath.access.domain.repository;

import com.ieltspath.access.domain.entity.PointCreditRequest;
import com.ieltspath.access.domain.vo.LearningRewardReason;

import java.time.Instant;
import java.util.Optional;
import java.util.UUID;

public interface PointCreditRequestRepository {
    void lock(String idempotencyKey, UUID userId);

    Optional<PointCreditRequest> findByIdempotencyKey(String idempotencyKey);

    long sumGrantedSince(UUID userId, Instant startInclusive);

    boolean existsForReference(LearningRewardReason reason, String referenceId);

    PointCreditRequest save(PointCreditRequest request);
}
