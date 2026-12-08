package com.ieltspath.events.messaging;

import com.rabbitmq.client.AMQP;
import com.rabbitmq.client.Channel;
import com.rabbitmq.client.GetResponse;
import com.rabbitmq.client.ReturnListener;
import org.springframework.amqp.core.AmqpAdmin;
import org.springframework.amqp.core.MessageProperties;
import org.springframework.amqp.rabbit.connection.ConnectionFactory;
import org.springframework.amqp.rabbit.core.RabbitAdmin;
import org.springframework.amqp.rabbit.support.DefaultMessagePropertiesConverter;

import java.time.Instant;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;
import java.util.Map;
import java.util.Properties;
import java.util.concurrent.atomic.AtomicBoolean;

/**
 * Moves messages from a dead-letter queue back to the queue they were parked from, once an operator has fixed the cause.
 * Only the routes a service declares can be replayed. Each replay uses its own channel with publisher confirms, so it does
 * not depend on how the service configures its template. A message is taken without auto-acknowledgement and acknowledged
 * only after the broker confirms the republished copy; any failure puts it back in the dead-letter queue.
 */
public class DeadLetterReplayer {
    public static final int MAX_PER_CALL = 500;
    public static final int MAX_PEEK = 50;
    private static final int MAX_REASON_LENGTH = 300;
    private static final long CONFIRM_TIMEOUT_MILLIS = 5_000;

    private final ConnectionFactory connections;
    private final AmqpAdmin admin;
    private final List<DeadLetterRoute> routes;
    private final DefaultMessagePropertiesConverter converter = new DefaultMessagePropertiesConverter();

    public DeadLetterReplayer(ConnectionFactory connections, AmqpAdmin admin, List<DeadLetterRoute> routes) {
        this.connections = connections;
        this.admin = admin;
        this.routes = List.copyOf(routes);
    }

    public List<DeadLetterRoute> routes() {
        return routes;
    }

    /** The number of messages waiting in each declared dead-letter queue. */
    public List<DeadLetterCount> counts() {
        return routes.stream()
                .map(route -> new DeadLetterCount(route.deadLetterQueue(), route.queue(), messagesIn(route.deadLetterQueue())))
                .toList();
    }

    /**
     * @param deadLetterQueue a dead-letter queue declared by this service
     * @param max             how many messages to move at most, from 1 to {@value #MAX_PER_CALL}
     * @throws IllegalArgumentException when the queue is not a declared dead-letter queue or {@code max} is out of range
     */
    public ReplayResult replay(String deadLetterQueue, int max) {
        if (max < 1 || max > MAX_PER_CALL) {
            throw new IllegalArgumentException("max must be between 1 and " + MAX_PER_CALL);
        }
        DeadLetterRoute route = routes.stream()
                .filter(candidate -> candidate.deadLetterQueue().equals(deadLetterQueue))
                .findFirst()
                .orElseThrow(() -> new IllegalArgumentException("Not a declared dead-letter queue: " + deadLetterQueue));
        // Only the messages waiting now are taken. A message that fails again goes straight back to the dead-letter queue,
        // and taking it again in the same call would replay the same failure over and over.
        int available = (int) Math.min(max, messagesIn(deadLetterQueue));
        int moved = 0;
        try (var connection = connections.createConnection()) {
            Channel channel = connection.createChannel(false);
            try {
                channel.confirmSelect();
                while (moved < available && replayOne(channel, route)) {
                    moved++;
                }
            } finally {
                if (channel.isOpen()) {
                    channel.close();
                }
            }
        } catch (Exception failure) {
            throw new DeadLetterReplayStoppedException(moved, remainingAfterFailure(deadLetterQueue), failure);
        }
        return new ReplayResult(deadLetterQueue, moved, messagesIn(deadLetterQueue));
    }

    /**
     * Describes the messages at the head of a dead-letter queue without consuming them: each is taken unacknowledged and all
     * are handed back at the end, so the queue keeps them in place (the broker marks them redelivered).
     *
     * @param limit how many to describe, kept between 1 and {@value #MAX_PEEK}
     */
    public List<DeadLetterMessage> peek(String deadLetterQueue, int limit) {
        if (routes.stream().noneMatch(route -> route.deadLetterQueue().equals(deadLetterQueue))) {
            throw new UnknownDeadLetterQueueException(deadLetterQueue);
        }
        int wanted = Math.max(1, Math.min(limit, MAX_PEEK));
        List<DeadLetterMessage> messages = new ArrayList<>();
        try (var connection = connections.createConnection()) {
            Channel channel = connection.createChannel(false);
            try {
                long lastTag = 0;
                while (messages.size() < wanted) {
                    GetResponse response = channel.basicGet(deadLetterQueue, false);
                    if (response == null) {
                        break;
                    }
                    lastTag = response.getEnvelope().getDeliveryTag();
                    messages.add(describe(converter.toMessageProperties(response.getProps(), response.getEnvelope(), "UTF-8")));
                }
                if (lastTag > 0) {
                    channel.basicNack(lastTag, true, true);
                }
            } finally {
                // Closing the channel also returns anything still unacknowledged when reading failed.
                if (channel.isOpen()) {
                    channel.close();
                }
            }
        } catch (Exception failure) {
            throw new IllegalStateException("Could not read the dead-letter queue " + deadLetterQueue, failure);
        }
        return messages;
    }

    private static DeadLetterMessage describe(MessageProperties properties) {
        Map<String, Object> headers = properties.getHeaders();
        int attempts = headers.get(MessageHeaders.RETRY_COUNT) instanceof Number count ? count.intValue() : 0;
        int rejections = 0;
        Instant lastFailedAt = null;
        Object routingKey = headers.get(MessageHeaders.ORIGINAL_ROUTING_KEY);
        List<Map<String, ?>> deaths = properties.getXDeathHeader();
        for (Map<String, ?> death : deaths == null ? List.<Map<String, ?>>of() : deaths) {
            if (!"rejected".equals(String.valueOf(death.get("reason")))) {
                continue;
            }
            if (death.get("count") instanceof Number count) {
                rejections += count.intValue();
            }
            if (death.get("time") instanceof Date time && (lastFailedAt == null || time.toInstant().isAfter(lastFailedAt))) {
                lastFailedAt = time.toInstant();
            }
            if (routingKey == null && death.get("routing-keys") instanceof List<?> keys && !keys.isEmpty()) {
                routingKey = keys.get(0);
            }
        }
        // Consumers name their reason header after their own service: x-<service>-failure.
        String failure = headers.entrySet().stream()
                .filter(header -> header.getKey().startsWith("x-") && header.getKey().endsWith("-failure"))
                .map(header -> String.valueOf(header.getValue()))
                .findFirst()
                .map(reason -> reason.length() > MAX_REASON_LENGTH ? reason.substring(0, MAX_REASON_LENGTH) : reason)
                .orElse(null);
        return new DeadLetterMessage(properties.getMessageId(), properties.getType(),
                routingKey == null ? null : routingKey.toString(), Math.max(attempts, rejections), lastFailedAt, failure);
    }

    private Long remainingAfterFailure(String deadLetterQueue) {
        try {
            return messagesIn(deadLetterQueue);
        } catch (RuntimeException brokerUnavailable) {
            return null;
        }
    }

    /** @return true when one message was moved, false when the dead-letter queue was empty. */
    private boolean replayOne(Channel channel, DeadLetterRoute route) throws Exception {
        GetResponse response = channel.basicGet(route.deadLetterQueue(), false);
        if (response == null) {
            return false;
        }
        long deliveryTag = response.getEnvelope().getDeliveryTag();
        try {
            MessageProperties properties = converter.toMessageProperties(response.getProps(), response.getEnvelope(), "UTF-8");
            properties.getHeaders().remove(MessageHeaders.RETRY_COUNT);
            // RabbitMQ counts dead-letter deaths in x-death; a replay starts a fresh count for both retry styles.
            properties.getHeaders().keySet().removeIf(key -> key.equals("x-death") || key.startsWith("x-first-death-") || key.startsWith("x-last-death-"));
            AMQP.BasicProperties basic = converter.fromMessageProperties(properties, "UTF-8");
            String routingKey = routingKeyOf(route, properties);
            AtomicBoolean returned = new AtomicBoolean(false);
            ReturnListener onReturn = (replyCode, replyText, exchange, unusedKey, unused, body) -> returned.set(true);
            channel.addReturnListener(onReturn);
            try {
                channel.basicPublish(route.exchange(), routingKey, true, basic, response.getBody());
                if (!channel.waitForConfirms(CONFIRM_TIMEOUT_MILLIS) || returned.get()) {
                    throw new IllegalStateException("Broker did not accept the replayed message");
                }
            } finally {
                channel.removeReturnListener(onReturn);
            }
            channel.basicAck(deliveryTag, false);
            return true;
        } catch (Exception failure) {
            channel.basicNack(deliveryTag, false, true);
            throw failure;
        }
    }

    private static String routingKeyOf(DeadLetterRoute route, MessageProperties properties) {
        if (route.routingKey() != null) {
            return route.routingKey();
        }
        Object original = properties.getHeaders().get(MessageHeaders.ORIGINAL_ROUTING_KEY);
        if (original == null || original.toString().isBlank()) {
            throw new IllegalStateException("Dead-letter message has no " + MessageHeaders.ORIGINAL_ROUTING_KEY + " header");
        }
        return original.toString();
    }

    private long messagesIn(String queue) {
        Properties properties = admin.getQueueProperties(queue);
        if (properties == null) {
            return 0;
        }
        Object count = properties.get(RabbitAdmin.QUEUE_MESSAGE_COUNT);
        return count instanceof Number number ? number.longValue() : 0;
    }
}
