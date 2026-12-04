package com.ieltspath.access.domain.repository;

import com.ieltspath.access.domain.entity.PointLedgerEntry;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface PointLedgerRepository {

    Optional<PointLedgerEntry> findByIdempotencyKey(String idempotencyKey);

    Optional<PointLedgerEntry> findById(UUID id);

    List<PointLedgerEntry> findByUserId(UUID userId, int offset, int limit);

    long countByUserId(UUID userId);

    PointLedgerEntry save(PointLedgerEntry entry);

    /**
     * Saves the entry and writes every pending change of the running transaction to the database now, so statements
     * that follow in the same transaction (a credit request written by SQL, say) see them and a constraint breaks here.
     */
    PointLedgerEntry saveAndFlush(PointLedgerEntry entry);
}
