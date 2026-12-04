package com.ieltspath.commonoutbox;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;

import java.time.Duration;

/**
 * {@code app.outbox.*}. {@code service} labels the metrics; it defaults to the application name without a trailing
 * {@code -service}.
 */
@ConfigurationProperties(prefix = "app.outbox")
public record OutboxProperties(String service, @DefaultValue Relay relay, @DefaultValue Purge purge) {

    public record Relay(
            @DefaultValue("true") boolean enabled,
            @DefaultValue("PT2S") Duration pollInterval,
            @DefaultValue("50") int batchSize,
            /** Attempts before a row is failed for good. With the backoff of the store, 12 attempts span about 34 minutes. */
            @DefaultValue("12") int maxAttempts,
            /** How long a claimed row stays out of other relays' reach if this one stops before finishing it. */
            @DefaultValue("PT60S") Duration lease,
            @DefaultValue("PT5S") Duration confirmTimeout) {
        public Relay {
            if (batchSize < 1) throw new IllegalArgumentException("app.outbox.relay.batch-size must be positive");
            if (maxAttempts < 1) throw new IllegalArgumentException("app.outbox.relay.max-attempts must be positive");
        }
    }

    public record Purge(
            @DefaultValue("true") boolean enabled,
            @DefaultValue("30") int retentionDays,
            @DefaultValue("1000") int batchSize,
            @DefaultValue("20") int maxBatchesPerRun,
            @DefaultValue("0 47 3 * * *") String cron) {
        public Purge {
            if (retentionDays < 2) throw new IllegalArgumentException("app.outbox.purge.retention-days must be at least 2");
            if (batchSize < 1) throw new IllegalArgumentException("app.outbox.purge.batch-size must be positive");
            if (maxBatchesPerRun < 1) throw new IllegalArgumentException("app.outbox.purge.max-batches-per-run must be positive");
        }
    }
}
