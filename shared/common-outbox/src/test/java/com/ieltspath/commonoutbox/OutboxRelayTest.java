package com.ieltspath.commonoutbox;

import io.micrometer.core.instrument.simple.SimpleMeterRegistry;
import org.junit.jupiter.api.Test;

import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class OutboxRelayTest {
    private final OutboxStore store = mock(OutboxStore.class);
    private final OutboxPublisher publisher = mock(OutboxPublisher.class);
    private final SimpleMeterRegistry meters = new SimpleMeterRegistry();
    private final OutboxRelay relay = new OutboxRelay(store, publisher, meters, null, "test", 50, 12, Duration.ofSeconds(60));

    private static OutboxRecord row(String payload) {
        return new OutboxRecord(UUID.randomUUID(), "Type", payload, Instant.now(), 0, null, null, Map.of());
    }

    @Test
    void publishesEveryClaimedRowAndMarksThem() {
        OutboxRecord a = row("{}"), b = row("{}");
        when(store.claim(50, Duration.ofSeconds(60))).thenReturn(List.of(a, b));

        assertThat(relay.publishPendingBatch()).isEqualTo(2);

        verify(store).markPublished(eq(a.id()), any());
        verify(store).markPublished(eq(b.id()), any());
    }

    @Test
    void aBrokerFailureIsRecordedAndStopsTheBatchSoOneOutageCostsOneTimeout() {
        OutboxRecord a = row("{}"), b = row("{}");
        when(store.claim(50, Duration.ofSeconds(60))).thenReturn(List.of(a, b));
        doThrow(new IllegalStateException("no confirm")).when(publisher).publish(a);

        assertThat(relay.publishPendingBatch()).isZero();

        verify(store).recordFailure(a.id(), "IllegalStateException", 12);
        verify(publisher, never()).publish(b);
        verify(store, never()).markPublished(any(), any());
        assertThat(meters.counter("outbox.relay.failures", "service", "test", "eventType", "Type").count()).isEqualTo(1);
    }

    @Test
    void aRowThatCanNeverBePublishedIsFailedAndTheBatchGoesOn() {
        OutboxRecord bad = row("{}"), good = row("{}");
        when(store.claim(50, Duration.ofSeconds(60))).thenReturn(List.of(bad, good));
        doThrow(new UnpublishableEventException("no route")).when(publisher).publish(bad);

        assertThat(relay.publishPendingBatch()).isEqualTo(1);

        verify(store).giveUp(eq(bad.id()), anyString());
        verify(store, never()).recordFailure(any(), anyString(), anyInt());
        verify(store).markPublished(eq(good.id()), any());
    }

    @Test
    void aRowWithoutPayloadIsFailedWithoutCallingTheBroker() {
        OutboxRecord erased = row(null);
        when(store.claim(50, Duration.ofSeconds(60))).thenReturn(List.of(erased));

        assertThat(relay.publishPendingBatch()).isZero();

        verify(store).giveUp(eq(erased.id()), anyString());
        verify(publisher, never()).publish(any());
    }
}
