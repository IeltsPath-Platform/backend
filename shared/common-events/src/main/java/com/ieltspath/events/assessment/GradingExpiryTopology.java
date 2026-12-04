package com.ieltspath.events.assessment;

import com.ieltspath.events.messaging.RetryTopology;
import org.springframework.amqp.core.Declarables;
import org.springframework.amqp.core.TopicExchange;

/**
 * The queue that carries {@link GradingExpiryV1} from Assessment to Notification. Assessment declares it too, from here, so
 * the two declarations are identical and a notice is not lost when Notification has never started.
 */
public final class GradingExpiryTopology {
    public static final String QUEUE = "notification.grading-expiry.v1";
    public static final String RETRY_QUEUE = "notification.grading-expiry.v1.retry";
    public static final String DLQ = "notification.grading-expiry.v1.dlq";
    public static final String DEAD_LETTER_EXCHANGE = "notification.grading-expiry.dlx";
    public static final long RETRY_DELAY_MS = 30_000L;
    public static final int MAX_RETRIES = 5;

    private GradingExpiryTopology() { }

    public static Declarables declarables(String exchangeName) {
        TopicExchange exchange = new TopicExchange(exchangeName, true, false);
        return RetryTopology.of(new RetryTopology.Names(QUEUE, RETRY_QUEUE, DLQ, DEAD_LETTER_EXCHANGE),
                RETRY_DELAY_MS, exchange, AssessmentMessaging.GRADING_EXPIRY_ROUTING_KEY);
    }
}
