package com.ieltspath.commonoutbox;

import java.time.Instant;
import java.util.Map;
import java.util.UUID;

/**
 * One claimed outbox row. {@code extra} holds the additional columns a service asked its store to read (for example an
 * aggregate id it sends as a header); {@code payload} is null when the row no longer carries one.
 */
public record OutboxRecord(UUID id, String eventType, String payload, Instant createdAt, int retryCount,
                           String correlationId, String traceContext, Map<String, String> extra) {
    public OutboxRecord {
        extra = extra == null ? Map.of() : Map.copyOf(extra);
    }
}
