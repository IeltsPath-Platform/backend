package com.ieltspath.community.infrastructure.messaging;

import com.ieltspath.commonobservability.DeadLetterMeterBinder;
import com.ieltspath.events.messaging.DeadLetterReplayer;
import com.ieltspath.events.messaging.DeadLetterRoute;
import io.micrometer.core.instrument.binder.MeterBinder;
import org.springframework.amqp.core.AmqpAdmin;
import org.springframework.amqp.rabbit.connection.ConnectionFactory;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import java.util.List;
import java.util.stream.Collectors;

/**
 * The dead-letter queues Community consumes from. A stuck account deletion means this service never learns the account is
 * gone, so its queue is listed, measured and replayable like the others.
 */
@Configuration
public class DeadLetterReplayConfig {

    @Bean
    DeadLetterReplayer communityDeadLetterReplayer(ConnectionFactory connectionFactory, AmqpAdmin amqpAdmin) {
        return new DeadLetterReplayer(connectionFactory, amqpAdmin, List.of(
                DeadLetterRoute.toQueue(UserDeletionMessagingConfig.DEAD_LETTER_QUEUE, UserDeletionMessagingConfig.QUEUE)));
    }

    @Bean
    MeterBinder communityDeadLetterMetrics(DeadLetterReplayer replayer) {
        return new DeadLetterMeterBinder(replayer.routes().stream().map(DeadLetterRoute::deadLetterQueue).toList(),
                () -> replayer.counts().stream().collect(Collectors.toMap(
                        count -> count.deadLetterQueue(), count -> count.messages(), (left, right) -> right)));
    }
}
