package com.ieltspath.events.assessment;

import com.ieltspath.events.messaging.RetryTopology;
import org.springframework.amqp.core.Declarables;
import org.springframework.amqp.core.TopicExchange;

/**
 * The queue that carries {@link GradingExpiryV1} from Assessment to Learning, which takes back the lesson block a closed
 * Writing review had finished. Assessment and Learning both declare it from here, with identical attributes, so the broker
 * accepts either start order and no closure is lost.
 */
public final class GradingExpiryLearningTopology {
    public static final String QUEUE = "learning.grading-expiry.v1";
    public static final String RETRY_QUEUE = "learning.grading-expiry.v1.retry";
    public static final String DLQ = "learning.grading-expiry.v1.dlq";
    public static final String DEAD_LETTER_EXCHANGE = "learning.grading-expiry.dlx";
    public static final long RETRY_DELAY_MS = 30_000L;
    public static final int MAX_RETRIES = 5;

    private GradingExpiryLearningTopology() { }

    public static Declarables declarables(String exchangeName) {
        TopicExchange exchange = new TopicExchange(exchangeName, true, false);
        return RetryTopology.of(new RetryTopology.Names(QUEUE, RETRY_QUEUE, DLQ, DEAD_LETTER_EXCHANGE),
                RETRY_DELAY_MS, exchange, AssessmentMessaging.GRADING_EXPIRY_ROUTING_KEY);
    }
}
