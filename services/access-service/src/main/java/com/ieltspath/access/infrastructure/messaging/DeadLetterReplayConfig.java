package com.ieltspath.access.infrastructure.messaging;

import com.ieltspath.events.assessment.AssessmentMessaging;
import com.ieltspath.events.assessment.GradingExpiryRefundTopology;
import com.ieltspath.events.messaging.DeadLetterReplayer;
import com.ieltspath.events.messaging.DeadLetterRoute;
import com.ieltspath.events.user.UserEmailVerificationStateTopology;
import com.ieltspath.commonobservability.DeadLetterMeterBinder;
import io.micrometer.core.instrument.binder.MeterBinder;
import org.springframework.amqp.core.AmqpAdmin;
import org.springframework.amqp.rabbit.connection.ConnectionFactory;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import java.util.List;
import java.util.stream.Collectors;

/** The dead-letter queues Access consumes from, and where their messages go back to when an operator replays them. */
@Configuration
public class DeadLetterReplayConfig {

    @Bean
    DeadLetterReplayer accessDeadLetterReplayer(ConnectionFactory connectionFactory, AmqpAdmin amqpAdmin) {
        return new DeadLetterReplayer(connectionFactory, amqpAdmin, List.of(
                DeadLetterRoute.toQueue(LearningPointsMessagingConfig.GRANT_DLQ, LearningPointsMessagingConfig.GRANT_QUEUE),
                // The listener checks the routing key, so a replay goes through Assessment's exchange; Notification receives
                // it too and is idempotent on the event id.
                new DeadLetterRoute(GradingExpiryRefundTopology.DLQ, GradingExpiryRefundTopology.QUEUE,
                        AssessmentMessaging.EXCHANGE, AssessmentMessaging.GRADING_EXPIRY_ROUTING_KEY),
                DeadLetterRoute.toQueue(UserEmailVerificationStateTopology.DLQ, UserEmailVerificationStateTopology.QUEUE),
                DeadLetterRoute.toQueue(UserDeletionMessagingConfig.DEAD_LETTER_QUEUE, UserDeletionMessagingConfig.QUEUE)));
    }

    @Bean
    MeterBinder accessDeadLetterMetrics(DeadLetterReplayer replayer) {
        return new DeadLetterMeterBinder(replayer.routes().stream().map(DeadLetterRoute::deadLetterQueue).toList(),
                () -> replayer.counts().stream().collect(Collectors.toMap(
                        count -> count.deadLetterQueue(), count -> count.messages(), (left, right) -> right)));
    }
}
