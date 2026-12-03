package com.ieltspath.access.infrastructure.messaging;

import com.ieltspath.events.assessment.AssessmentMessaging;
import com.ieltspath.events.assessment.GradingExpiryRefundTopology;
import com.ieltspath.events.messaging.MessageRetry;
import org.springframework.amqp.core.Declarables;
import org.springframework.amqp.rabbit.config.SimpleRabbitListenerContainerFactory;
import org.springframework.amqp.rabbit.connection.ConnectionFactory;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * Topology of the queue that tells Access a Mentor review was closed because nobody graded it, so the credit goes back. A message the consumer refuses
 * is dead-lettered to {@link GradingExpiryRefundTopology#DLQ}; a failure that may pass is parked on the retry queue and
 * returns to the queue after {@link GradingExpiryRefundTopology#RETRY_DELAY_MS}.
 */
@Configuration
public class GradingExpiryRefundMessagingConfig {
    public static final String CONTAINER_FACTORY = "gradingExpiryRefundListenerContainerFactory";

    /** Built by the shared helper, so it is identical to the declaration Assessment makes of the same queue. */
    @Bean
    Declarables gradingExpiryRefundTopology() {
        return GradingExpiryRefundTopology.declarables(AssessmentMessaging.EXCHANGE);
    }

    /** A refused message is dead-lettered, never put back on the queue where it would be redelivered at once. */
    @Bean(CONTAINER_FACTORY)
    SimpleRabbitListenerContainerFactory gradingExpiryRefundListenerContainerFactory(ConnectionFactory connectionFactory) {
        SimpleRabbitListenerContainerFactory factory = new SimpleRabbitListenerContainerFactory();
        factory.setConnectionFactory(connectionFactory);
        factory.setDefaultRequeueRejected(false);
        return factory;
    }

    @Bean
    MessageRetry gradingExpiryRefundRetry(RabbitTemplate rabbitTemplate) {
        return new MessageRetry(rabbitTemplate, GradingExpiryRefundTopology.RETRY_QUEUE, GradingExpiryRefundTopology.MAX_RETRIES);
    }
}
