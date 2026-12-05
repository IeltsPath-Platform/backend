package com.ieltspath.commonoutbox;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

import java.sql.Timestamp;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

@Testcontainers(disabledWithoutDocker = true)
class JdbcOutboxStoreTest {
    @Container
    private static final PostgreSQLContainer<?> POSTGRES = new PostgreSQLContainer<>("postgres:15-alpine");
    private static final Duration LEASE = Duration.ofSeconds(60);
    private static final Instant BASE = Instant.parse("2026-01-01T00:00:00Z");

    private OutboxTestTable table;
    private JdbcOutboxStore store;

    @BeforeEach
    void setUp() {
        table = new OutboxTestTable(POSTGRES);
        store = new JdbcOutboxStore(table.jdbc(), "test_outbox", List.of("aggregate_id"));
    }

    @Test
    void claimsDueRowsOldestFirstAndCarriesTheirTraceAndExtraColumns() {
        UUID second = table.insert("B", BASE.plusSeconds(10));
        UUID first = table.insert("A", BASE);

        List<OutboxRecord> claimed = store.claim(10, LEASE);

        assertThat(claimed).extracting(OutboxRecord::id).containsExactly(first, second);
        OutboxRecord row = claimed.get(0);
        assertThat(row.eventType()).isEqualTo("A");
        assertThat(row.payload()).contains("\"n\"");
        assertThat(row.correlationId()).isEqualTo("corr-1");
        assertThat(row.extra()).containsKey("aggregate_id");
    }

    @Test
    void aClaimedRowIsNotHandedOutAgainUntilItsLeaseEnds() {
        UUID id = table.insert("A", BASE);

        assertThat(store.claim(10, LEASE)).hasSize(1);
        assertThat(store.claim(10, LEASE)).isEmpty();

        table.jdbc().update("UPDATE test_outbox SET next_attempt_at = now() - interval '1 second' WHERE id = ?", id);
        assertThat(store.claim(10, LEASE)).extracting(OutboxRecord::id).containsExactly(id);
    }

    @Test
    void twoRelaysClaimingAtTheSameTimeNeverTakeTheSameRow() throws Exception {
        for (int i = 0; i < 60; i++) table.insert("A", BASE.plusSeconds(i));
        ExecutorService pool = Executors.newFixedThreadPool(4);
        try {
            List<Callable<List<OutboxRecord>>> claims = new ArrayList<>();
            for (int i = 0; i < 4; i++) claims.add(() -> store.claim(20, LEASE));
            Set<UUID> seen = new HashSet<>();
            int total = 0;
            for (Future<List<OutboxRecord>> result : pool.invokeAll(claims)) {
                for (OutboxRecord row : result.get()) {
                    total++;
                    seen.add(row.id());
                }
            }
            assertThat(seen).hasSize(total).hasSize(60);
        } finally {
            pool.shutdownNow();
        }
    }

    @Test
    void aPublishedRowIsNotClaimedAgain() {
        UUID id = table.insert("A", BASE);
        store.claim(10, LEASE);

        store.markPublished(id, Instant.now());

        assertThat(table.value(id, "published_at", Timestamp.class)).isNotNull();
        table.jdbc().update("UPDATE test_outbox SET next_attempt_at = now() - interval '1 second'");
        assertThat(store.claim(10, LEASE)).isEmpty();
    }

    @Test
    void aFailureCountsTheAttemptAndPushesTheNextOneBack() {
        UUID id = table.insert("A", BASE);
        store.claim(10, LEASE);

        boolean gaveUp = store.recordFailure(id, "TimeoutException", 12);

        assertThat(gaveUp).isFalse();
        assertThat(table.value(id, "retry_count", Integer.class)).isEqualTo(1);
        assertThat(table.value(id, "last_error", String.class)).isEqualTo("TimeoutException");
        assertThat(table.value(id, "failed_at", Timestamp.class)).isNull();
        assertThat(store.claim(10, LEASE)).isEmpty();
        // The first backoff is one second: due again shortly.
        Instant next = table.value(id, "next_attempt_at", Timestamp.class).toInstant();
        assertThat(next).isBefore(Instant.now().plusSeconds(5));
    }

    @Test
    void theBackoffDoublesWithEachAttemptUpToAnHour() {
        UUID id = table.insert("A", BASE);
        table.jdbc().update("UPDATE test_outbox SET retry_count = 5 WHERE id = ?", id);

        store.recordFailure(id, "x", 50);
        Instant after = table.value(id, "next_attempt_at", Timestamp.class).toInstant();
        assertThat(Duration.between(Instant.now(), after).toSeconds()).isBetween(30L, 33L);

        table.jdbc().update("UPDATE test_outbox SET retry_count = 30 WHERE id = ?", id);
        store.recordFailure(id, "x", 50);
        after = table.value(id, "next_attempt_at", Timestamp.class).toInstant();
        assertThat(Duration.between(Instant.now(), after).toMinutes()).isBetween(59L, 60L);
    }

    @Test
    void theLastAllowedAttemptFailsTheRowForGoodAndKeepsIt() {
        UUID id = table.insert("A", BASE);
        table.jdbc().update("UPDATE test_outbox SET retry_count = 11 WHERE id = ?", id);

        boolean gaveUp = store.recordFailure(id, "IllegalStateException", 12);

        assertThat(gaveUp).isTrue();
        assertThat(table.value(id, "failed_at", Timestamp.class)).isNotNull();
        table.jdbc().update("UPDATE test_outbox SET next_attempt_at = now() - interval '1 second'");
        assertThat(store.claim(10, LEASE)).isEmpty();
    }

    @Test
    void aRowThatCanNeverBePublishedIsFailedAtOnce() {
        UUID id = table.insert("A", BASE);

        store.giveUp(id, "UnpublishableEventException: no route");

        assertThat(table.value(id, "failed_at", Timestamp.class)).isNotNull();
        assertThat(table.value(id, "retry_count", Integer.class)).isZero();
        assertThat(store.claim(10, LEASE)).isEmpty();
    }

    @Test
    void anErrorLongerThanTheColumnIsShortened() {
        UUID id = table.insert("A", BASE);

        store.giveUp(id, "x".repeat(2_000));

        assertThat(table.value(id, "last_error", String.class)).hasSize(500);
    }

    @Test
    void purgeDeletesOnlyOldPublishedRowsAndKeepsWaitingAndFailedOnes() {
        UUID oldPublished = table.insert("A", BASE);
        UUID recentPublished = table.insert("A", BASE);
        UUID failed = table.insert("A", BASE);
        UUID waiting = table.insert("A", BASE);
        table.jdbc().update("UPDATE test_outbox SET published_at = ? WHERE id = ?",
                Timestamp.from(Instant.now().minus(Duration.ofDays(40))), oldPublished);
        table.jdbc().update("UPDATE test_outbox SET published_at = ? WHERE id = ?",
                Timestamp.from(Instant.now().minus(Duration.ofDays(1))), recentPublished);
        store.giveUp(failed, "x");

        int deleted = store.purgePublishedBefore(Instant.now().minus(Duration.ofDays(30)), 100);

        assertThat(deleted).isEqualTo(1);
        Integer left = table.jdbc().queryForObject("SELECT count(*) FROM test_outbox", Integer.class);
        assertThat(left).isEqualTo(3);
        assertThat(table.jdbc().queryForObject("SELECT count(*) FROM test_outbox WHERE id = ?", Integer.class, oldPublished))
                .isZero();
        assertThat(table.jdbc().queryForObject("SELECT count(*) FROM test_outbox WHERE id IN (?, ?)", Integer.class,
                failed, waiting)).isEqualTo(2);
    }

    @Test
    void purgeStopsAtTheBatchSize() {
        for (int i = 0; i < 5; i++) {
            UUID id = table.insert("A", BASE);
            table.jdbc().update("UPDATE test_outbox SET published_at = ? WHERE id = ?",
                    Timestamp.from(Instant.now().minus(Duration.ofDays(40))), id);
        }

        assertThat(store.purgePublishedBefore(Instant.now().minus(Duration.ofDays(30)), 3)).isEqualTo(3);
    }

    @Test
    void namesThatAreNotPlainIdentifiersAreRefused() {
        assertThatThrownBy(() -> new JdbcOutboxStore(table.jdbc(), "outbox; DROP TABLE x"))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new JdbcOutboxStore(table.jdbc(), "test_outbox", List.of("a,b")))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void aStoreForALegacyTableKeepsTheOldStatusColumnInStep() {
        JdbcOutboxStore legacy = new JdbcOutboxStore(table.jdbc(), "test_outbox",
                JdbcOutboxStore.Options.none().syncingStatus());
        UUID published = table.insert("A", BASE);
        UUID retried = table.insert("A", BASE.plusSeconds(1));
        UUID exhausted = table.insert("A", BASE.plusSeconds(2));
        UUID unpublishable = table.insert("A", BASE.plusSeconds(3));
        table.jdbc().update("UPDATE test_outbox SET retry_count = 11 WHERE id = ?", exhausted);

        legacy.markPublished(published, Instant.now());
        legacy.recordFailure(retried, "x", 12);
        legacy.recordFailure(exhausted, "x", 12);
        legacy.giveUp(unpublishable, "x");

        assertThat(table.value(published, "status", String.class)).isEqualTo("PUBLISHED");
        assertThat(table.value(retried, "status", String.class)).isEqualTo("PENDING");
        assertThat(table.value(exhausted, "status", String.class)).isEqualTo("FAILED");
        assertThat(table.value(unpublishable, "status", String.class)).isEqualTo("FAILED");
    }

    @Test
    void aStoreWithoutTheOptionLeavesTheStatusColumnAlone() {
        UUID id = table.insert("A", BASE);

        store.markPublished(id, Instant.now());

        assertThat(table.value(id, "status", String.class)).isEqualTo("PENDING");
    }

    @Test
    void thePayloadIsErasedOnceThePublishedEventIsMarkedWhenTheServiceAsksForIt() {
        table.jdbc().execute("ALTER TABLE test_outbox ALTER COLUMN payload DROP NOT NULL");
        JdbcOutboxStore erasing = new JdbcOutboxStore(table.jdbc(), "test_outbox",
                JdbcOutboxStore.Options.none().clearingPayloadWhenPublished());
        UUID erased = table.insert("A", BASE);
        UUID kept = table.insert("A", BASE.plusSeconds(1));

        erasing.markPublished(erased, Instant.now());
        store.markPublished(kept, Instant.now());

        assertThat(table.jdbc().queryForObject("SELECT payload IS NULL FROM test_outbox WHERE id = ?", Boolean.class, erased))
                .isTrue();
        assertThat(table.jdbc().queryForObject("SELECT payload IS NULL FROM test_outbox WHERE id = ?", Boolean.class, kept))
                .isFalse();
    }

    @Test
    void aStoreThatClaimsOnlyOneColumnValueNeverTouchesTheOtherRows() {
        table.jdbc().execute("ALTER TABLE test_outbox DROP CONSTRAINT IF EXISTS test_outbox_status_check");
        JdbcOutboxStore selective = new JdbcOutboxStore(table.jdbc(), "test_outbox",
                JdbcOutboxStore.Options.none().claimingOnly("status", "PENDING"));
        UUID sent = table.insert("Relayed", BASE);
        UUID kept = table.insert("NeverSent", BASE.plusSeconds(1));
        table.jdbc().update("UPDATE test_outbox SET status = 'NOT_RELAYED' WHERE id = ?", kept);

        assertThat(selective.claim(10, LEASE)).extracting(OutboxRecord::id).containsExactly(sent);

        assertThat(table.value(kept, "next_attempt_at", Timestamp.class)).isNull();
        assertThat(table.value(kept, "failed_at", Timestamp.class)).isNull();
    }
}
