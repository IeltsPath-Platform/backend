package com.ieltspath.events.assessment;

import com.ieltspath.events.messaging.RetryTopology;
import org.springframework.amqp.core.Declarables;
import org.springframework.amqp.core.TopicExchange;

/**
 * The queue that carries {@link GradingExpiryV1} from Assessment to Access, which gives the learner's credit back when the
 * review was cancelled. Assessment and Access both declare it from here, with identical attributes, so the broker accepts
 * either start order and no refund is lost.
 */
public final class GradingExpiryRefundTopology {
    public static final String QUEUE = "access.grading-expiry-refund.v1";
    public static final String RETRY_QUEUE = "access.grading-expiry-refund.v1.retry";
    public static final String DLQ = "access.grading-expiry-refund.v1.dlq";
    public static final String DEAD_LETTER_EXCHANGE = "access.grading-expiry-refund.dlx";
    public static final long RETRY_DELAY_MS = 30_000L;
    public static final int MAX_RETRIES = 5;

    private GradingExpiryRefundTopology() { }

    public static Declarables declarables(String exchangeName) {
        TopicExchange exchange = new TopicExchange(exchangeName, true, false);
        return RetryTopology.of(new RetryTopology.Names(QUEUE, RETRY_QUEUE, DLQ, DEAD_LETTER_EXCHANGE),
                RETRY_DELAY_MS, exchange, AssessmentMessaging.GRADING_EXPIRY_ROUTING_KEY);
    }
}
