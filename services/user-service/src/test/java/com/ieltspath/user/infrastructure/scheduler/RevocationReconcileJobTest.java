package com.ieltspath.user.infrastructure.scheduler;

import com.ieltspath.commonsecurity.revocation.RevocationKeys;
import com.ieltspath.user.infrastructure.adapter.AccessTokenRevocationLog;
import com.ieltspath.user.infrastructure.adapter.AccessTokenRevocationLog.Revocation;
import com.ieltspath.user.infrastructure.adapter.RedisAccessTokenRevocationStore;
import org.junit.jupiter.api.Test;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class RevocationReconcileJobTest {
    private static final Instant NOW = Instant.parse("2026-12-02T12:00:00Z");
    private static final Duration LIFE = Duration.ofSeconds(960);

    private final AccessTokenRevocationLog log = mock(AccessTokenRevocationLog.class);
    private final RedisAccessTokenRevocationStore store = mock(RedisAccessTokenRevocationStore.class);
    private final RevocationReconcileJob job = new RevocationReconcileJob(log, store, 100,
            Clock.fixed(NOW, ZoneOffset.UTC));

    RevocationReconcileJobTest() {
        when(store.ttl()).thenReturn(LIFE);
        when(store.write(any(), any(), any())).thenReturn(true);
    }

    @Test
    void writesAgainTheRevocationsStillInsideTheLifeOfAToken() {
        UUID session = UUID.randomUUID();
        UUID user = UUID.randomUUID();
        Instant sessionAt = NOW.minusSeconds(120);
        Instant userAt = NOW.minusSeconds(300);
        when(log.since(eq(NOW.minus(LIFE)), anyInt())).thenReturn(List.of(
                new Revocation("SESSION", session, sessionAt), new Revocation("USER", user, userAt)));

        int written = job.reconcile();

        assertThat(written).isEqualTo(2);
        verify(store).write(RevocationKeys.session(session), "1", Duration.ofSeconds(840));
        verify(store).write(RevocationKeys.user(user), Long.toString(userAt.getEpochSecond()), Duration.ofSeconds(660));
    }

    @Test
    void removesTheRowsNoTokenCanBeOlderThan() {
        when(log.since(any(), anyInt())).thenReturn(List.of());

        job.reconcile();

        verify(log).deleteBefore(NOW.minus(LIFE));
    }

    @Test
    void countsOnlyTheWritesRedisTook() {
        when(log.since(any(), anyInt())).thenReturn(List.of(
                new Revocation("SESSION", UUID.randomUUID(), NOW.minusSeconds(10)),
                new Revocation("SESSION", UUID.randomUUID(), NOW.minusSeconds(20))));
        when(store.write(any(), any(), any())).thenReturn(false, true);

        assertThat(job.reconcile()).isEqualTo(1);
    }

    @Test
    void skipsARevocationWhoseTimeHasRunOut() {
        when(log.since(any(), anyInt())).thenReturn(List.of(
                new Revocation("SESSION", UUID.randomUUID(), NOW.minus(LIFE))));

        assertThat(job.reconcile()).isZero();
        verify(store, never()).write(any(), any(), any());
    }

    @Test
    void aFailureOfTheJobIsNotThrownToTheScheduler() {
        when(log.since(any(), anyInt())).thenThrow(new IllegalStateException("db"));

        job.run();
    }
}
