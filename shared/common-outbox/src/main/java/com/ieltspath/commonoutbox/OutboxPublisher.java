package com.ieltspath.commonoutbox;

/** Sends one outbox row to the broker. Returns only when the broker has confirmed it; any failure is thrown. */
public interface OutboxPublisher {
    void publish(OutboxRecord record);
}
