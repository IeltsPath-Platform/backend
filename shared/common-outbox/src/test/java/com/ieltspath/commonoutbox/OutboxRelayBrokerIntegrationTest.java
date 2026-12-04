package com.ieltspath.commonoutbox;

import com.ieltspath.commonobservability.Correlation;
import io.micrometer.core.instrument.simple.SimpleMeterRegistry;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.amqp.core.BindingBuilder;
import org.springframework.amqp.core.DirectExchange;
import org.springframework.amqp.core.Message;
import org.springframework.amqp.core.Queue;
import org.springframework.amqp.rabbit.connection.CachingConnectionFactory;
import org.springframework.amqp.rabbit.core.RabbitAdmin;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.testcontainers.containers.GenericContainer;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.containers.wait.strategy.Wait;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

import java.nio.charset.StandardCharsets;
import java.sql.Timestamp;
import java.time.Duration;
import java.time.Instant;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

/** The relay against a real PostgreSQL and RabbitMQ: confirmed and routed delivery, unroutable events, unknown types. */
@Testcontainers(disabledWithoutDocker = true)
class OutboxRelayBrokerIntegrationTest {
    private static final String EXCHANGE = "test.events";
    private static final String QUEUE = "test.events.queue";

    @Container
    private static final PostgreSQLContainer<?> POSTGRES = new PostgreSQLContainer<>("postgres:15-alpine");
    @Container
    private static final GenericContainer<?> RABBIT = new GenericContainer<>("rabbitmq:3.13-management-alpine")
            .withExposedPorts(5672).waitingFor(Wait.forLogMessage(".*Server startup complete.*", 1));

    private static CachingConnectionFactory connection;
    private static RabbitTemplate rabbit;

    private OutboxTestTable table;
    private OutboxRelay relay;

    @BeforeAll
    static void broker() {
        connection = new CachingConnectionFactory(RABBIT.getHost(), RABBIT.getMappedPort(5672));
        connection.setPublisherConfirmType(CachingConnectionFactory.ConfirmType.CORRELATED);
        connection.setPublisherReturns(true);
        rabbit = new RabbitTemplate(connection);
        rabbit.setMandatory(true);
        RabbitAdmin admin = new RabbitAdmin(connection);
        DirectExchange exchange = new DirectExchange(EXCHANGE);
        Queue queue = new Queue(QUEUE, false);
        admin.declareExchange(exchange);
        admin.declareQueue(queue);
        admin.declareBinding(BindingBuilder.bind(queue).to(exchange).with("known"));
    }

    @AfterAll
    static void close() {
        connection.destroy();
    }

    @BeforeEach
    void setUp() {
        table = new OutboxTestTable(POSTGRES);
        rabbit.execute(channel -> channel.queuePurge(QUEUE));
        AmqpOutboxPublisher publisher = new AmqpOutboxPublisher(rabbit, record -> switch (record.eventType()) {
            case "Known" -> new AmqpOutboxPublisher.Route(EXCHANGE, "known", "known");
            case "Unroutable" -> new AmqpOutboxPublisher.Route(EXCHANGE, "nobody-listens", "nobody");
            default -> null;
        }, Duration.ofSeconds(5), (builder, record) -> builder.setHeader("aggregate_id", record.extra().get("aggregate_id")));
        relay = new OutboxRelay(new JdbcOutboxStore(table.jdbc(), "test_outbox", java.util.List.of("aggregate_id")),
                publisher, new SimpleMeterRegistry(), null, "test", 50, 3, Duration.ofSeconds(60));
    }

    @Test
    void aConfirmedAndRoutedEventIsMarkedPublishedAndArrivesWithItsIdentityAndHeaders() {
        UUID id = table.insert("Known", Instant.now());

        assertThat(relay.publishPendingBatch()).isEqualTo(1);

        assertThat(table.value(id, "published_at", Timestamp.class)).isNotNull();
        Message message = rabbit.receive(QUEUE, 5_000);
        assertThat(message).isNotNull();
        assertThat(new String(message.getBody(), StandardCharsets.UTF_8)).contains("\"n\"");
        assertThat(message.getMessageProperties().getMessageId()).isEqualTo(id.toString());
        assertThat(message.getMessageProperties().getType()).isEqualTo("known");
        assertThat(message.getMessageProperties().<String>getHeader(Correlation.HEADER)).isEqualTo("corr-1");
        assertThat(message.getMessageProperties().<String>getHeader("aggregate_id")).isNotBlank();
        assertThat(message.getMessageProperties().getReceivedDeliveryMode().name()).isEqualTo("PERSISTENT");
    }

    @Test
    void anEventNoQueueTakesIsNotMarkedPublishedAndIsRetriedLater() {
        UUID id = table.insert("Unroutable", Instant.now());

        assertThat(relay.publishPendingBatch()).isZero();

        assertThat(table.value(id, "published_at", Timestamp.class)).isNull();
        assertThat(table.value(id, "retry_count", Integer.class)).isEqualTo(1);
        assertThat(table.value(id, "failed_at", Timestamp.class)).isNull();
        assertThat(table.value(id, "next_attempt_at", Timestamp.class).toInstant()).isAfter(Instant.now());
    }

    @Test
    void anEventAfterTheLastAllowedAttemptIsKeptAsFailed() {
        UUID id = table.insert("Unroutable", Instant.now());
        table.jdbc().update("UPDATE test_outbox SET retry_count = 2 WHERE id = ?", id);

        relay.publishPendingBatch();

        assertThat(table.value(id, "failed_at", Timestamp.class)).isNotNull();
        assertThat(table.value(id, "published_at", Timestamp.class)).isNull();
    }

    @Test
    void anEventTypeWithoutARouteIsFailedAtOnceAndLaterEventsStillGo() {
        UUID unknown = table.insert("Mystery", Instant.now().minusSeconds(10));
        UUID known = table.insert("Known", Instant.now());

        assertThat(relay.publishPendingBatch()).isEqualTo(1);

        assertThat(table.value(unknown, "failed_at", Timestamp.class)).isNotNull();
        assertThat(table.value(unknown, "retry_count", Integer.class)).isZero();
        assertThat(table.value(known, "published_at", Timestamp.class)).isNotNull();
    }

    @Test
    void publishingTwiceDoesNotSendTheSameRowTwice() {
        table.insert("Known", Instant.now());

        relay.publishPendingBatch();
        relay.publishPendingBatch();

        assertThat(rabbit.receive(QUEUE, 5_000)).isNotNull();
        assertThat(rabbit.receive(QUEUE, 500)).isNull();
    }
}
