package com.ieltspath.events.assessment;

import com.ieltspath.events.messaging.RetryTopology;
import org.springframework.amqp.core.Declarables;
import org.springframework.amqp.core.TopicExchange;

/** Declared by both producer and consumer so digests wait even before Notification first starts. */
public final class GradingPoolWaitingTopology {
    public static final String QUEUE = "notification.grading-pool-waiting.v1";
    public static final String RETRY_QUEUE = QUEUE + ".retry";
    public static final String DLQ = QUEUE + ".dlq";
    public static final String DEAD_LETTER_EXCHANGE = "notification.grading-pool-waiting.dlx";
    public static final long RETRY_DELAY_MS = 30_000L;
    public static final int MAX_RETRIES = 5;

    private GradingPoolWaitingTopology() { }

    public static Declarables declarables(String exchangeName) {
        return RetryTopology.of(new RetryTopology.Names(QUEUE, RETRY_QUEUE, DLQ, DEAD_LETTER_EXCHANGE),
                RETRY_DELAY_MS, new TopicExchange(exchangeName, true, false),
                AssessmentMessaging.GRADING_POOL_WAITING_ROUTING_KEY);
    }
}
