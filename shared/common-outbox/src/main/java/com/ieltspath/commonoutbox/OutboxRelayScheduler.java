package com.ieltspath.commonoutbox;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Scheduled;

/**
 * Runs the relay on a timer. Safe on several instances at once: rows are leased. A service that wants delivery right after
 * a commit can also call {@link #relayPendingEvents()}; it is the timer that delivers anything that run misses.
 */
public class OutboxRelayScheduler {
    private static final Logger log = LoggerFactory.getLogger(OutboxRelayScheduler.class);

    private final OutboxRelay relay;

    public OutboxRelayScheduler(OutboxRelay relay) {
        this.relay = relay;
    }

    @Scheduled(fixedDelayString = "${app.outbox.relay.poll-interval:PT2S}")
    public void relayPendingEvents() {
        try {
            relay.publishPendingBatch();
        } catch (RuntimeException failure) {
            log.warn("Outbox relay batch failed errorType={}", failure.getClass().getSimpleName());
        }
    }
}
