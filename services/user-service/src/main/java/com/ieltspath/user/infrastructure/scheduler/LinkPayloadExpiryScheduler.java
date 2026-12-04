package com.ieltspath.user.infrastructure.scheduler;

import com.ieltspath.user.domain.repository.OutboxEventRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.time.Instant;

/**
 * A raw link token must not outlive its link: 15 minutes for a reset link, 60 for a verification link. Drops the token from
 * any such event not yet delivered (failed, stuck, or never accepted by the broker) and fails the event. The cleanup is one
 * statement and safe to repeat on several instances.
 */
@Component
public class LinkPayloadExpiryScheduler {
    private static final Logger log = LoggerFactory.getLogger(LinkPayloadExpiryScheduler.class);

    private final OutboxEventRepository outbox;

    public LinkPayloadExpiryScheduler(OutboxEventRepository outbox) {
        this.outbox = outbox;
    }

    @Scheduled(fixedDelayString = "${user.outbox.link-expiry.interval:PT30S}")
    public void expire() {
        try {
            Instant now = Instant.now();
            outbox.expireLinkPayloads(now.minusSeconds(15 * 60L), now.minusSeconds(60 * 60L));
        } catch (RuntimeException failure) {
            log.warn("Link payload expiry failed errorType={}", failure.getClass().getSimpleName());
        }
    }
}
