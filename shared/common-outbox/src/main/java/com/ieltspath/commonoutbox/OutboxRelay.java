package com.ieltspath.commonoutbox;

import com.ieltspath.commonobservability.OutboxTraceContext;
import io.micrometer.core.instrument.MeterRegistry;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.time.Duration;
import java.time.Instant;

/**
 * Moves committed outbox rows to the broker: leases a batch in one short statement, publishes each row with no transaction
 * and no row lock held, then marks it. Delivery is at-least-once: a relay that stops after the broker confirmed a row but
 * before it marked it publishes that row again once its lease ends, so consumers must be idempotent by event id.
 * A failed row is retried with a backoff until {@code maxAttempts}, then kept as failed. When the broker fails, the batch
 * stops there, so one outage costs one confirm timeout instead of one per row; the rows left in the batch become due
 * again when their lease ends.
 */
public class OutboxRelay {
    private static final Logger log = LoggerFactory.getLogger(OutboxRelay.class);

    private final OutboxStore store;
    private final OutboxPublisher publisher;
    private final MeterRegistry meters;
    private final OutboxTraceContext traceContext;
    private final String service;
    private final int batchSize;
    private final int maxAttempts;
    private final Duration lease;

    public OutboxRelay(OutboxStore store, OutboxPublisher publisher, MeterRegistry meters, OutboxTraceContext traceContext,
                       String service, int batchSize, int maxAttempts, Duration lease) {
        this.store = store;
        this.publisher = publisher;
        this.meters = meters;
        this.traceContext = traceContext;
        this.service = service;
        this.batchSize = batchSize;
        this.maxAttempts = maxAttempts;
        this.lease = lease;
    }

    /** @return the number of events the broker confirmed in this batch. */
    public int publishPendingBatch() {
        int published = 0;
        for (OutboxRecord row : store.claim(batchSize, lease)) {
            OutboxTraceContext.Scope scope = traceContext == null ? null : traceContext.openRelay(row.traceContext());
            try {
                if (row.payload() == null) throw new UnpublishableEventException("The row carries no payload");
                publisher.publish(row);
                store.markPublished(row.id(), Instant.now());
                published++;
            } catch (UnpublishableEventException unpublishable) {
                store.giveUp(row.id(), unpublishable.getClass().getSimpleName() + ": " + unpublishable.getMessage());
                countFailure(row);
                log.error("Outbox event can never be published: service={}, eventId={}, type={}", service, row.id(),
                        row.eventType());
            } catch (RuntimeException failure) {
                boolean gaveUp = store.recordFailure(row.id(), failure.getClass().getSimpleName(), maxAttempts);
                countFailure(row);
                log.warn("Outbox event was not published: service={}, eventId={}, type={}, attempt={}, gaveUp={}, errorType={}",
                        service, row.id(), row.eventType(), row.retryCount() + 1, gaveUp, failure.getClass().getSimpleName());
                break;
            } finally {
                if (scope != null) scope.close();
            }
        }
        return published;
    }

    private void countFailure(OutboxRecord row) {
        meters.counter("outbox.relay.failures", "service", service, "eventType", row.eventType()).increment();
    }
}
