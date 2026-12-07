package com.ieltspath.access.infrastructure.persistence.repository;

import com.ieltspath.access.domain.vo.PointTransactionType;
import com.ieltspath.access.infrastructure.persistence.entity.PointLedgerEntryJpaEntity;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

@Repository
public interface PointLedgerJpaRepository extends JpaRepository<PointLedgerEntryJpaEntity, UUID> {

    Optional<PointLedgerEntryJpaEntity> findByIdempotencyKey(String idempotencyKey);

    List<PointLedgerEntryJpaEntity> findByUserIdAndTransactionTypeInAndDeltaBetweenOrderByCreatedAtDesc(
            UUID userId, Collection<PointTransactionType> types, long minDelta, long maxDelta, Pageable pageable);

    long countByUserId(UUID userId);
}
