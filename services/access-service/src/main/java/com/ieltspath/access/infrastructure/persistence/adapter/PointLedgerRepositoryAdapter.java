package com.ieltspath.access.infrastructure.persistence.adapter;

import com.ieltspath.access.domain.entity.PointLedgerEntry;
import com.ieltspath.access.domain.repository.PointLedgerRepository;
import com.ieltspath.access.domain.vo.PointDirection;
import com.ieltspath.access.domain.vo.PointTransactionType;
import com.ieltspath.access.infrastructure.persistence.entity.PointLedgerEntryJpaEntity;
import com.ieltspath.access.infrastructure.persistence.mapper.AccessPersistenceMapper;
import com.ieltspath.access.infrastructure.persistence.repository.PointLedgerJpaRepository;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Component;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

@Component
public class PointLedgerRepositoryAdapter implements PointLedgerRepository {

    private final PointLedgerJpaRepository pointLedgerJpaRepository;
    private final AccessPersistenceMapper mapper;

    public PointLedgerRepositoryAdapter(PointLedgerJpaRepository pointLedgerJpaRepository, AccessPersistenceMapper mapper) {
        this.pointLedgerJpaRepository = pointLedgerJpaRepository;
        this.mapper = mapper;
    }

    @Override
    public Optional<PointLedgerEntry> findByIdempotencyKey(String idempotencyKey) {
        return pointLedgerJpaRepository.findByIdempotencyKey(idempotencyKey).map(mapper::toDomain);
    }

    @Override
    public Optional<PointLedgerEntry> findById(UUID id) {
        return pointLedgerJpaRepository.findById(id).map(mapper::toDomain);
    }

    @Override
    public List<PointLedgerEntry> findByUserId(UUID userId, PointTransactionType type, PointDirection direction,
                                               int offset, int limit) {
        int page = offset / Math.max(limit, 1);
        Pageable pageable = PageRequest.of(page, limit);
        List<PointTransactionType> types = type == null ? List.of(PointTransactionType.values()) : List.of(type);
        long minDelta = direction == PointDirection.IN ? 1 : Long.MIN_VALUE;
        long maxDelta = direction == PointDirection.OUT ? -1 : Long.MAX_VALUE;
        return pointLedgerJpaRepository
                .findByUserIdAndTransactionTypeInAndDeltaBetweenOrderByCreatedAtDesc(userId, types, minDelta, maxDelta, pageable).stream()
                .map(mapper::toDomain)
                .toList();
    }

    @Override
    public long countByUserId(UUID userId) {
        return pointLedgerJpaRepository.countByUserId(userId);
    }

    @Override
    public PointLedgerEntry save(PointLedgerEntry entry) {
        PointLedgerEntryJpaEntity entity = mapper.toEntity(entry);
        PointLedgerEntryJpaEntity saved = pointLedgerJpaRepository.save(entity);
        return mapper.toDomain(saved);
    }

    @Override
    public PointLedgerEntry saveAndFlush(PointLedgerEntry entry) {
        PointLedgerEntryJpaEntity entity = mapper.toEntity(entry);
        PointLedgerEntryJpaEntity saved = pointLedgerJpaRepository.saveAndFlush(entity);
        return mapper.toDomain(saved);
    }
}
