package com.ieltspath.access.infrastructure.messaging;

import com.ieltspath.commonoutbox.AmqpOutboxPublisher;
import com.ieltspath.commonoutbox.JdbcOutboxStore;
import com.ieltspath.commonoutbox.OutboxPublisher;
import com.ieltspath.commonoutbox.OutboxStore;
import com.ieltspath.events.access.AccessMessaging;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.jdbc.core.JdbcTemplate;

import java.time.Duration;

/**
 * What access-service tells the shared outbox relay: its table, which rows it may send, and where each type goes. Events
 * of other types are written as {@code NOT_RELAYED} and stay in the table, so the store only claims {@code PENDING} rows.
 */
@Configuration
class AccessOutboxConfig {
    @Bean
    OutboxStore accessOutboxStore(JdbcTemplate jdbc) {
        return new JdbcOutboxStore(jdbc, "outbox_events", JdbcOutboxStore.Options.none()
                .withExtraColumns("aggregate_id").syncingStatus().claimingOnly("status", "PENDING"));
    }

    /** Each relayed outbox type has its own routing key, so consumers bind only to what they handle. */
    @Bean
    OutboxPublisher accessOutboxPublisher(RabbitTemplate rabbitTemplate,
                                          @Value("${app.outbox.relay.confirm-timeout:PT5S}") Duration confirmTimeout) {
        return new AmqpOutboxPublisher(rabbitTemplate, event -> switch (event.eventType()) {
            case "SubscriptionGranted" -> route(AccessMessaging.SUBSCRIPTION_GRANTED_ROUTING_KEY);
            case "SubscriptionExpiryNotice" -> route(AccessMessaging.SUBSCRIPTION_EXPIRY_NOTICE_ROUTING_KEY);
            default -> null;
        }, confirmTimeout, (builder, event) -> builder.setHeader("aggregate_id", event.extra().get("aggregate_id")));
    }

    private static AmqpOutboxPublisher.Route route(String routingKey) {
        return new AmqpOutboxPublisher.Route(AccessMessaging.EXCHANGE, routingKey, routingKey);
    }
}
