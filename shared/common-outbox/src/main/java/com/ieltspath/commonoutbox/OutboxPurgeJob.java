package com.ieltspath.commonoutbox;

import io.micrometer.core.instrument.MeterRegistry;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Scheduled;

import java.time.Instant;

/** Deletes rows published longer ago than the retention; waiting and failed rows are never deleted. Safe to repeat. */
public class OutboxPurgeJob {
    private static final Logger log = LoggerFactory.getLogger(OutboxPurgeJob.class);

    private final OutboxStore store;
    private final MeterRegistry meters;
    private final String service;
    private final OutboxProperties.Purge settings;

    public OutboxPurgeJob(OutboxStore store, MeterRegistry meters, String service, OutboxProperties.Purge settings) {
        this.store = store;
        this.meters = meters;
        this.service = service;
        this.settings = settings;
    }

    @Scheduled(cron = "${app.outbox.purge.cron:0 47 3 * * *}")
    public void purge() {
        if (!settings.enabled()) return;
        Instant cutoff = Instant.now().minusSeconds(settings.retentionDays() * 86_400L);
        int totalDeleted = 0;
        try {
            for (int batch = 0; batch < settings.maxBatchesPerRun(); batch++) {
                int deleted = store.purgePublishedBefore(cutoff, settings.batchSize());
                totalDeleted += deleted;
                if (deleted < settings.batchSize()) break;
            }
            log.info("Outbox purge completed service={} deleted={} retentionDays={}", service, totalDeleted,
                    settings.retentionDays());
        } catch (RuntimeException failure) {
            log.warn("Outbox purge failed service={} deleted={} errorType={}", service, totalDeleted,
                    failure.getClass().getSimpleName());
        }
        meters.counter("outbox.purge.deleted", "service", service).increment(totalDeleted);
    }
}
