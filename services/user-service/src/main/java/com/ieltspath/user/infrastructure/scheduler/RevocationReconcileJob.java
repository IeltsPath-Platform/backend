package com.ieltspath.user.infrastructure.scheduler;

import com.ieltspath.commonsecurity.revocation.RevocationKeys;
import com.ieltspath.user.infrastructure.adapter.AccessTokenRevocationLog;
import com.ieltspath.user.infrastructure.adapter.RedisAccessTokenRevocationStore;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.List;

/**
 * Writes to Redis again the revocations that are still inside the life of an access token, so one whose first write
 * failed (Redis out of reach right after the commit) reaches the Gateway within a minute. Setting a key again with the
 * same value is harmless, so any number of instances may run it, and rows older than the life of a token are removed.
 */
@Component
public class RevocationReconcileJob {
    private static final Logger log = LoggerFactory.getLogger(RevocationReconcileJob.class);

    private final AccessTokenRevocationLog revocations;
    private final RedisAccessTokenRevocationStore store;
    private final int batchSize;
    private final Clock clock;

    @org.springframework.beans.factory.annotation.Autowired
    public RevocationReconcileJob(AccessTokenRevocationLog revocations, RedisAccessTokenRevocationStore store,
                                  @Value("${app.auth.revocation.reconcile-batch-size:1000}") int batchSize) {
        this(revocations, store, batchSize, Clock.systemUTC());
    }

    RevocationReconcileJob(AccessTokenRevocationLog revocations, RedisAccessTokenRevocationStore store, int batchSize,
                           Clock clock) {
        this.revocations = revocations;
        this.store = store;
        this.batchSize = batchSize;
        this.clock = clock;
    }

    @Scheduled(initialDelayString = "${app.auth.revocation.reconcile-initial-delay:PT30S}",
            fixedDelayString = "${app.auth.revocation.reconcile-interval:PT1M}")
    public void run() {
        try {
            reconcile();
        } catch (RuntimeException failure) {
            log.warn("Đối soát thu hồi access token lỗi errorType={}", failure.getClass().getSimpleName());
        }
    }

    /** @return how many revocations were written to Redis */
    public int reconcile() {
        Instant now = clock.instant();
        Duration life = store.ttl();
        revocations.deleteBefore(now.minus(life));
        List<AccessTokenRevocationLog.Revocation> due = revocations.since(now.minus(life), batchSize);
        int written = 0;
        for (var revocation : due) {
            Duration remaining = life.minus(Duration.between(revocation.revokedAt(), now));
            if (remaining.isNegative() || remaining.isZero()) continue;
            boolean session = "SESSION".equals(revocation.type());
            String key = session ? RevocationKeys.session(revocation.subjectId()) : RevocationKeys.user(revocation.subjectId());
            String value = session ? "1" : Long.toString(revocation.revokedAt().getEpochSecond());
            if (store.write(key, value, remaining)) written++;
        }
        return written;
    }
}
