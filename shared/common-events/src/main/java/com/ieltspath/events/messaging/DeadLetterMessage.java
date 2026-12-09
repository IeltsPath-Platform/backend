package com.ieltspath.events.messaging;

import java.time.Instant;

/**
 * What an operator may see of a parked message: where it came from and why it is there. The body is left out on purpose,
 * because it can hold addresses, one-time tokens or what a learner wrote.
 *
 * @param messageId    the id the publisher gave it, usually the event id
 * @param type         the message type, when the publisher set one
 * @param routingKey   the routing key it was first published with, when the broker or consumer recorded it
 * @param attempts     how many times a consumer rejected it before it was parked
 * @param lastFailedAt when the broker last rejected it
 * @param failure      the reason the consumer wrote when it parked the message
 */
public record DeadLetterMessage(String messageId, String type, String routingKey, int attempts, Instant lastFailedAt,
                                String failure) {
}
