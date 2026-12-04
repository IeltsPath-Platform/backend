package com.ieltspath.user.infrastructure.adapter;

import com.ieltspath.commonobservability.Correlation;
import com.ieltspath.commonobservability.OutboxTraceContext;
import com.ieltspath.user.domain.aggregate.OutboxEvent;
import com.ieltspath.user.domain.repository.OutboxEventRepository;
import com.ieltspath.user.infrastructure.persistence.entity.OutboxEventJpaEntity;
import com.ieltspath.user.infrastructure.persistence.repository.OutboxEventJpaRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Repository;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

@Repository
@RequiredArgsConstructor
public class OutboxEventRepositoryAdapter implements OutboxEventRepository {
    private final OutboxEventJpaRepository jpa;
    private final OutboxTraceContext traceContext;

    @Override public OutboxEvent save(OutboxEvent event) {
        OutboxEventJpaEntity row = new OutboxEventJpaEntity();
        row.setId(event.id()); row.setAggregateType(event.aggregateType()); row.setAggregateId(event.aggregateId());
        row.setEventType(event.eventType()); row.setPayload(event.payload()); row.setStatus(event.status());
        row.setRetryCount(event.retryCount()); row.setCreatedAt(event.createdAt());
        row.setCorrelationId(Correlation.current()); row.setTraceContext(traceContext.capture());
        return toDomain(jpa.save(row));
    }

    @Override public int expireLinkPayloads(Instant resetBefore, Instant verificationBefore) {
        return jpa.expireLinkPayloads(resetBefore, verificationBefore);
    }

    private OutboxEvent toDomain(OutboxEventJpaEntity row) {
        return new OutboxEvent(row.getId(), row.getAggregateType(), row.getAggregateId(), row.getEventType(),
                row.getPayload(), row.getStatus(), row.getRetryCount(), row.getCreatedAt(), row.getPublishedAt(),
                row.getCorrelationId(), row.getTraceContext());
    }
}
