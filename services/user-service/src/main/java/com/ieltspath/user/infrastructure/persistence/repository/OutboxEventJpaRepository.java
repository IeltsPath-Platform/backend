package com.ieltspath.user.infrastructure.persistence.repository;

import com.ieltspath.user.infrastructure.persistence.entity.OutboxEventJpaEntity;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.UUID;

public interface OutboxEventJpaRepository extends JpaRepository<OutboxEventJpaEntity, UUID> {
    @Transactional
    @Modifying
    @Query(value = "UPDATE outbox_events SET payload = NULL, status = 'FAILED', failed_at = COALESCE(failed_at, now()) " +
            "WHERE payload IS NOT NULL AND published_at IS NULL AND (" +
            "(event_type = 'user.password-reset-requested.v1' AND created_at < :resetBefore) OR " +
            "(event_type = 'user.email-verification-requested.v1' AND created_at < :verificationBefore))",
            nativeQuery = true)
    int expireLinkPayloads(@Param("resetBefore") Instant resetBefore, @Param("verificationBefore") Instant verificationBefore);
}
