package com.ieltspath.community.infrastructure.messaging;

import com.ieltspath.commonoutbox.AmqpOutboxPublisher;
import com.ieltspath.commonoutbox.JdbcOutboxStore;
import com.ieltspath.commonoutbox.OutboxPublisher;
import com.ieltspath.commonoutbox.OutboxStore;
import com.ieltspath.events.community.CommunityEventTypes;
import com.ieltspath.events.community.CommunityMessaging;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.jdbc.core.JdbcTemplate;

import java.time.Duration;
import java.util.Map;

/** What community-service tells the shared outbox relay: its table, and the routing key of each event type. */
@Configuration
public class CommunityOutboxConfig {
    private static final Map<String, String> ROUTING_KEYS = Map.ofEntries(
            Map.entry(CommunityEventTypes.POST_COMMENTED, CommunityEventTypes.POST_COMMENTED),
            Map.entry(CommunityEventTypes.COMMENT_REPLIED, CommunityEventTypes.COMMENT_REPLIED),
            Map.entry(CommunityEventTypes.COMMENT_MENTIONED, CommunityEventTypes.COMMENT_MENTIONED),
            Map.entry(CommunityEventTypes.POST_REACTED, CommunityEventTypes.POST_REACTED),
            Map.entry(CommunityEventTypes.USER_FOLLOWED, CommunityEventTypes.USER_FOLLOWED));

    public static Map<String, String> routingKeys() { return ROUTING_KEYS; }

    @Bean
    public OutboxStore communityOutboxStore(JdbcTemplate jdbc) {
        return new JdbcOutboxStore(jdbc, "outbox_events");
    }

    @Bean
    public OutboxPublisher communityOutboxPublisher(RabbitTemplate rabbit,
                                             @Value("${community.messaging.exchange:" + CommunityMessaging.EXCHANGE + "}") String exchange,
                                             @Value("${app.outbox.relay.confirm-timeout:PT5S}") Duration confirmTimeout) {
        return new AmqpOutboxPublisher(rabbit, event -> {
            String routingKey = ROUTING_KEYS.get(event.eventType());
            return routingKey == null ? null : new AmqpOutboxPublisher.Route(exchange, routingKey, event.eventType());
        }, confirmTimeout, (builder, event) -> builder.setHeader("event_type", event.eventType()));
    }
}
