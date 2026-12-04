package com.ieltspath.commonoutbox;

import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

/**
 * The outbox table of one service. Every method is one short statement, so none of them holds a row lock while the relay
 * talks to the broker. A claimed row is leased: it is not handed out again until its lease or backoff has passed, which is
 * what lets several instances run the relay without publishing the same row at the same time.
 */
public interface OutboxStore {
    /** Leases up to {@code limit} rows that are due and returns them oldest first. */
    List<OutboxRecord> claim(int limit, Duration lease);

    void markPublished(UUID id, Instant at);

    /**
     * Counts a failed attempt and schedules the next one with an exponential backoff.
     *
     * @return true when this was the last allowed attempt and the row is now failed for good
     */
    boolean recordFailure(UUID id, String error, int maxAttempts);

    /** Fails a row at once because it can never be published (an unknown event type, an erased payload). */
    void giveUp(UUID id, String error);

    /** Deletes up to {@code limit} rows published before {@code cutoff}; failed and waiting rows are kept. */
    int purgePublishedBefore(Instant cutoff, int limit);
}
