package com.ieltspath.events.messaging;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.ieltspath.events.user.UserDeletedV1;
import com.rabbitmq.client.Channel;
import org.apache.commons.logging.Log;
import org.apache.commons.logging.LogFactory;
import org.springframework.amqp.core.Message;

import java.io.IOException;
import java.time.Instant;
import java.util.UUID;

/**
 * Handles one {@code user.deleted.v1} delivery for a service that erases or anonymises a user's data: reads the message,
 * checks the contract, hands the event to the service, and acknowledges. A message that breaks the contract is parked at
 * once; a failure to apply it goes back through the retry queue (a rejection without requeue) until
 * {@code maxAttempts} deliveries have failed, then it is parked. The service keeps its own queue, dead-letter names,
 * {@code @RabbitListener} and the deletion itself, which must be idempotent by event id.
 */
public final class UserDeletedMessageHandler {
    private static final Log log = LogFactory.getLog(UserDeletedMessageHandler.class);

    /** What a service does with a valid event. */
    @FunctionalInterface
    public interface Deletion {
        void record(UUID eventId, UUID userId, Instant occurredAt);
    }

    private final ObjectMapper json;
    private final Deletion deletion;
    private final DeadLetterParking parking;
    private final int maxAttempts;

    public UserDeletedMessageHandler(ObjectMapper json, Deletion deletion, DeadLetterParking parking, int maxAttempts) {
        this.json = json;
        this.deletion = deletion;
        this.parking = parking;
        this.maxAttempts = maxAttempts;
    }

    public void handle(Message message, Channel channel) throws IOException {
        long tag = message.getMessageProperties().getDeliveryTag();
        UserDeletedV1 event;
        try {
            event = json.readValue(message.getBody(), UserDeletedV1.class);
            if (event.eventId() == null || !UserDeletedV1.EVENT_TYPE.equals(event.eventType())
                    || event.userId() == null || event.occurredAt() == null) {
                throw new IllegalArgumentException("invalid user.deleted.v1 event");
            }
        } catch (Exception invalid) {
            parking.park(message, channel, "contract violation");
            return;
        }
        try {
            deletion.record(event.eventId(), event.userId(), event.occurredAt());
            channel.basicAck(tag, false);
        } catch (RuntimeException failure) {
            int attempt = parking.previousFailures(message) + 1;
            log.warn("User deletion event failed: eventId=" + event.eventId() + ", attempt=" + attempt
                    + ", errorType=" + failure.getClass().getSimpleName());
            if (attempt >= maxAttempts) {
                parking.park(message, channel, "exhausted after " + attempt + " attempts: "
                        + failure.getClass().getSimpleName());
            } else {
                channel.basicNack(tag, false, false);
            }
        }
    }
}
