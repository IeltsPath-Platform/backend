package com.ieltspath.events.messaging;

/**
 * The broker failed part way through a replay. The messages already moved stay moved, the one in hand stays on the
 * dead-letter queue, and the counts tell the operator how far the call got.
 */
public class DeadLetterReplayStoppedException extends IllegalStateException {
    private final int moved;
    private final Long remaining;

    public DeadLetterReplayStoppedException(int moved, Long remaining, Throwable cause) {
        super("Dead-letter replay stopped after " + moved + " messages", cause);
        this.moved = moved;
        this.remaining = remaining;
    }

    public int moved() {
        return moved;
    }

    /** @return the messages still waiting, or null when the broker could not say. */
    public Long remaining() {
        return remaining;
    }
}
