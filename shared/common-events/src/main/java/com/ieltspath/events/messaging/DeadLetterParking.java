package com.ieltspath.events.messaging;

import com.rabbitmq.client.AMQP;
import com.rabbitmq.client.Channel;
import org.apache.commons.logging.Log;
import org.apache.commons.logging.LogFactory;
import org.springframework.amqp.core.Message;
import org.springframework.amqp.core.MessageProperties;

import java.io.IOException;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.TimeoutException;

/**
 * What a manually acknowledged consumer needs when a message cannot be handled: how many times the broker has already
 * rejected it from the consumer's queue, and a way to move it to the dead-letter queue and acknowledge it only after the
 * broker has confirmed that copy. When the copy is not confirmed the original is rejected without requeue, so the broker
 * dead-letters it itself and it is not lost. The consumer service owns the names of its queue, dead-letter exchange and
 * dead-letter queue; this class only knows what it is given.
 */
public final class DeadLetterParking {
    private static final Log log = LogFactory.getLog(DeadLetterParking.class);
    static final long CONFIRM_TIMEOUT_MS = 5_000;

    private final String queue;
    private final String deadLetterExchange;
    private final String deadLetterQueue;
    private final String failureHeader;

    /**
     * @param queue the consumer's queue, whose rejections are counted
     * @param failureHeader header that receives the reason the message was parked
     */
    public DeadLetterParking(String queue, String deadLetterExchange, String deadLetterQueue, String failureHeader) {
        this.queue = queue;
        this.deadLetterExchange = deadLetterExchange;
        this.deadLetterQueue = deadLetterQueue;
        this.failureHeader = failureHeader;
    }

    /** Rejections the broker counted for the consumer's queue; each one went through the retry queue. */
    public int previousFailures(Message message) {
        List<Map<String, ?>> deaths = message.getMessageProperties().getXDeathHeader();
        if (deaths == null) return 0;
        return deaths.stream()
                .filter(death -> queue.equals(death.get("queue")) && "rejected".equals(death.get("reason")))
                .mapToInt(death -> death.get("count") instanceof Number count ? count.intValue() : 0)
                .sum();
    }

    /** Copies the message to the dead-letter queue with a publisher confirm, then acknowledges the original. */
    public void park(Message message, Channel channel, String reason) throws IOException {
        MessageProperties source = message.getMessageProperties();
        Map<String, Object> headers = new HashMap<>(source.getHeaders());
        headers.put(failureHeader, reason);
        AMQP.BasicProperties properties = new AMQP.BasicProperties.Builder()
                .messageId(source.getMessageId())
                .type(source.getType())
                .contentType(source.getContentType())
                .contentEncoding(source.getContentEncoding())
                .deliveryMode(2)
                .headers(headers)
                .build();
        try {
            channel.confirmSelect();
            channel.basicPublish(deadLetterExchange, deadLetterQueue, true, properties, message.getBody());
            channel.waitForConfirmsOrDie(CONFIRM_TIMEOUT_MS);
            channel.basicAck(source.getDeliveryTag(), false);
        } catch (IOException | TimeoutException | InterruptedException failure) {
            if (failure instanceof InterruptedException) Thread.currentThread().interrupt();
            log.error("Could not park message: queue=" + queue + ", messageId=" + source.getMessageId()
                    + ", errorType=" + failure.getClass().getSimpleName());
            channel.basicNack(source.getDeliveryTag(), false, false);
        }
    }
}
