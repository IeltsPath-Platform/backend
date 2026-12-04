package com.ieltspath.user.infrastructure.adapter;

import com.ieltspath.commonsecurity.revocation.RevocationKeys;
import com.ieltspath.user.config.AuthTokenProperties;
import io.micrometer.core.instrument.simple.SimpleMeterRegistry;
import org.junit.jupiter.api.Test;
import org.springframework.dao.QueryTimeoutException;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.ValueOperations;

import java.time.Duration;
import java.time.Instant;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doNothing;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class RedisAccessTokenRevocationStoreTest {
    private final StringRedisTemplate redis = mock(StringRedisTemplate.class);
    @SuppressWarnings("unchecked")
    private final ValueOperations<String, String> values = mock(ValueOperations.class);
    private final AccessTokenRevocationLog log = mock(AccessTokenRevocationLog.class);
    private final SimpleMeterRegistry meters = new SimpleMeterRegistry();
    private final AuthTokenProperties properties = mock(AuthTokenProperties.class);
    private final RedisAccessTokenRevocationStore store;

    RedisAccessTokenRevocationStoreTest() {
        when(redis.opsForValue()).thenReturn(values);
        when(properties.accessTokenMaxAgeSeconds()).thenReturn(900L);
        store = new RedisAccessTokenRevocationStore(redis, properties, meters, log);
    }

    @Test
    void recordsARevokedSessionInTheDatabaseAndWritesItsKey() {
        UUID session = UUID.randomUUID();

        store.revokeSession(session);

        verify(log).recordSession(eq(session), any(Instant.class));
        verify(values).set(RevocationKeys.session(session), "1", Duration.ofSeconds(960));
    }

    @Test
    void recordsARevokedAccountWithItsCutoffTime() {
        UUID user = UUID.randomUUID();
        Instant at = Instant.ofEpochSecond(1_800_000_000L);

        store.revokeUser(user, at);

        verify(log).recordUser(user, at);
        verify(values).set(RevocationKeys.user(user), "1800000000", Duration.ofSeconds(960));
    }

    @Test
    void triesAgainWhenTheFirstWriteFails() {
        UUID session = UUID.randomUUID();
        doThrow(new QueryTimeoutException("slow")).doNothing().when(values)
                .set(eq(RevocationKeys.session(session)), eq("1"), any(Duration.class));

        store.revokeSession(session);

        verify(values, times(2)).set(eq(RevocationKeys.session(session)), eq("1"), any(Duration.class));
        assertThat(meters.get("auth.revocation.write.errors").counter().count()).isEqualTo(1.0);
    }

    @Test
    void givesUpAfterTheAttemptsAndLeavesTheRowForTheReconcileJob() {
        UUID session = UUID.randomUUID();
        doThrow(new QueryTimeoutException("down")).when(values).set(any(), any(), any(Duration.class));

        store.revokeSession(session);

        verify(values, times(RedisAccessTokenRevocationStore.ATTEMPTS)).set(any(), any(), any(Duration.class));
        verify(log).recordSession(eq(session), any(Instant.class));
        assertThat(store.write("k", "v", Duration.ofSeconds(1))).isFalse();
    }
}
