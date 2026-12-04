package com.ieltspath.commonoutbox;

import com.ieltspath.commonobservability.Correlation;
import org.springframework.amqp.core.Message;
import org.springframework.amqp.core.MessageBuilder;
import org.springframework.amqp.core.MessageDeliveryMode;
import org.springframework.amqp.core.MessageBuilderSupport;
import org.springframework.amqp.core.MessageProperties;
import org.springframework.amqp.rabbit.connection.CorrelationData;
import org.springframework.amqp.rabbit.core.RabbitTemplate;

import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import java.util.function.BiConsumer;
import java.util.function.Function;

/**
 * Publishes a row as a persistent JSON message with a publisher confirm and mandatory routing: the row counts as published
 * only when the broker confirmed it and routed it to at least one queue. The service decides where each event type goes and
 * may add headers; the payload is sent as stored. The template must have publisher confirms and returns on.
 */
public class AmqpOutboxPublisher implements OutboxPublisher {
    /** Where an event goes. {@code messageType} becomes the AMQP {@code type} property. */
    public record Route(String exchange, String routingKey, String messageType) { }

    private final RabbitTemplate rabbit;
    private final Function<OutboxRecord, Route> routes;
    private final Duration confirmTimeout;
    private final BiConsumer<MessageBuilderSupport<Message>, OutboxRecord> headers;

    public AmqpOutboxPublisher(RabbitTemplate rabbit, Function<OutboxRecord, Route> routes, Duration confirmTimeout) {
        this(rabbit, routes, confirmTimeout, (builder, record) -> { });
    }

    public AmqpOutboxPublisher(RabbitTemplate rabbit, Function<OutboxRecord, Route> routes, Duration confirmTimeout,
                               BiConsumer<MessageBuilderSupport<Message>, OutboxRecord> headers) {
        this.rabbit = rabbit;
        this.routes = routes;
        this.confirmTimeout = confirmTimeout;
        this.headers = headers;
    }

    @Override
    public void publish(OutboxRecord record) {
        Route route = routes.apply(record);
        if (route == null) {
            throw new UnpublishableEventException("No route for event type " + record.eventType());
        }
        MessageBuilderSupport<Message> builder = MessageBuilder.withBody(record.payload().getBytes(StandardCharsets.UTF_8))
                .setContentType(MessageProperties.CONTENT_TYPE_JSON)
                .setContentEncoding(StandardCharsets.UTF_8.name())
                .setMessageId(record.id().toString())
                .setType(route.messageType())
                .setTimestamp(java.util.Date.from(record.createdAt()))
                .setDeliveryMode(MessageDeliveryMode.PERSISTENT);
        if (record.correlationId() != null) builder.setHeader(Correlation.HEADER, record.correlationId());
        headers.accept(builder, record);
        CorrelationData correlation = new CorrelationData(record.id().toString());
        rabbit.send(route.exchange(), route.routingKey(), builder.build(), correlation);
        CorrelationData.Confirm confirm;
        try {
            confirm = correlation.getFuture().get(confirmTimeout.toMillis(), TimeUnit.MILLISECONDS);
        } catch (InterruptedException interrupted) {
            Thread.currentThread().interrupt();
            throw new IllegalStateException("Interrupted while waiting for the broker to confirm the event", interrupted);
        } catch (ExecutionException | TimeoutException failure) {
            throw new IllegalStateException("The broker did not confirm the event", failure);
        }
        if (!confirm.isAck()) throw new IllegalStateException("The broker refused the event");
        if (correlation.getReturned() != null) throw new IllegalStateException("The event was not routed to any queue");
    }
}
