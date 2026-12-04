package com.ieltspath.library.infrastructure.messaging;

import com.ieltspath.commonoutbox.AmqpOutboxPublisher;
import com.ieltspath.commonoutbox.JdbcOutboxStore;
import com.ieltspath.commonoutbox.OutboxPublisher;
import com.ieltspath.commonoutbox.OutboxStore;
import com.ieltspath.events.library.LibraryMessaging;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.jdbc.core.JdbcTemplate;

import java.time.Duration;

/** What library-service tells the shared outbox relay: its table, and where its one event type goes. */
@Configuration
class LibraryOutboxConfig {
    @Bean
    OutboxStore libraryOutboxStore(JdbcTemplate jdbc) {
        return new JdbcOutboxStore(jdbc, "outbox_events",
                JdbcOutboxStore.Options.none().withExtraColumns("aggregate_id").syncingStatus());
    }

    /** Each outbox type has its own routing key, so consumers bind only to what they handle. */
    @Bean
    OutboxPublisher libraryOutboxPublisher(RabbitTemplate rabbitTemplate,
                                           @Value("${app.outbox.relay.confirm-timeout:PT5S}") Duration confirmTimeout) {
        return new AmqpOutboxPublisher(rabbitTemplate,
                event -> "VocabularyReviewDue".equals(event.eventType())
                        ? new AmqpOutboxPublisher.Route(LibraryMessaging.EXCHANGE,
                                LibraryMessaging.VOCABULARY_REVIEW_DUE_ROUTING_KEY,
                                LibraryMessaging.VOCABULARY_REVIEW_DUE_ROUTING_KEY)
                        : null,
                confirmTimeout,
                (builder, event) -> builder.setHeader("aggregate_id", event.extra().get("aggregate_id")));
    }
}
