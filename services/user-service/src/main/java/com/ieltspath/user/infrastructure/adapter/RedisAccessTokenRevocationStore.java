package com.ieltspath.user.infrastructure.adapter;

import com.ieltspath.commonsecurity.revocation.RevocationKeys;
import com.ieltspath.user.application.port.AccessTokenRevocationStore;
import com.ieltspath.user.config.AuthTokenProperties;
import io.micrometer.core.instrument.MeterRegistry;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Component;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

import java.time.Duration;
import java.time.Instant;
import java.util.UUID;

/**
 * Tells the Gateway that an access token is revoked. The revocation is recorded in the caller's transaction (see
 * {@link AccessTokenRevocationLog}) and written to Redis after the commit; a write that fails is tried again a few times
 * and, if Redis stays out of reach, written later by {@link com.ieltspath.user.infrastructure.scheduler.RevocationReconcileJob}
 * from the recorded row.
 */
@Component
public class RedisAccessTokenRevocationStore implements AccessTokenRevocationStore {
    private static final Logger LOGGER = LoggerFactory.getLogger(RedisAccessTokenRevocationStore.class);
    static final int ATTEMPTS = 3;
    static final long RETRY_PAUSE_MILLIS = 30;

    private final StringRedisTemplate redis;
    private final AuthTokenProperties properties;
    private final MeterRegistry meters;
    private final AccessTokenRevocationLog revocations;

    public RedisAccessTokenRevocationStore(StringRedisTemplate redis, AuthTokenProperties properties,
                                           MeterRegistry meters, AccessTokenRevocationLog revocations) {
        this.redis = redis;
        this.properties = properties;
        this.meters = meters;
        this.revocations = revocations;
    }

    @Override
    public void revokeSession(UUID sessionId) {
        revocations.recordSession(sessionId, Instant.now());
        afterCommit(() -> write(RevocationKeys.session(sessionId), "1", ttl()));
    }

    @Override
    public void revokeUser(UUID userId, Instant revokedAt) {
        revocations.recordUser(userId, revokedAt);
        afterCommit(() -> write(RevocationKeys.user(userId), Long.toString(revokedAt.getEpochSecond()), ttl()));
    }

    /** How long a revocation matters: as long as an access token issued before it can still be presented. */
    public Duration ttl() {
        return Duration.ofSeconds(properties.accessTokenMaxAgeSeconds() + 60L);
    }

    /** Writes a key, trying a few times; true when Redis took it. Used by the revocation itself and by the reconcile job. */
    public boolean write(String key, String value, Duration ttl) {
        for (int attempt = 1; attempt <= ATTEMPTS; attempt++) {
            try {
                redis.opsForValue().set(key, value, ttl);
                return true;
            } catch (RuntimeException exception) {
                meters.counter("auth.revocation.write.errors").increment();
                if (attempt < ATTEMPTS) pause();
            }
        }
        // The key names a user or a session, so it stays out of the log; the reconcile job writes the revocation again.
        LOGGER.warn("Không ghi được trạng thái thu hồi access token; job đối soát sẽ ghi lại");
        return false;
    }

    private void afterCommit(Runnable operation) {
        if (TransactionSynchronizationManager.isSynchronizationActive()) {
            TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
                @Override public void afterCommit() { operation.run(); }
            });
        } else operation.run();
    }

    private static void pause() {
        try {
            Thread.sleep(RETRY_PAUSE_MILLIS);
        } catch (InterruptedException interrupted) {
            Thread.currentThread().interrupt();
        }
    }
}
