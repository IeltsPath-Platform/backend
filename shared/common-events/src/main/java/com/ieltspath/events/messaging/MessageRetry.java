package com.ieltspath.events.messaging;

import org.springframework.amqp.AmqpException;
import org.springframework.amqp.AmqpRejectAndDontRequeueException;
import org.springframework.amqp.core.Message;
import org.springframework.amqp.rabbit.connection.CachingConnectionFactory;
import org.springframework.amqp.rabbit.connection.CorrelationData;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.beans.factory.InitializingBean;

import java.time.Duration;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;

/**
 * Parks a message whose handling failed for a reason that may pass (database or broker briefly unavailable) on a delayed
 * retry queue that feeds the original queue again, and refuses it once the retries are used up so the broker
 * dead-letters it. The attempt count travels in a header of our own: the broker's {@code x-death} count is not carried
 * over when a client republishes a message.
 *
 * <p>The retry copy is published with a publisher confirm and {@link #retryLater} returns only after the broker has
 * accepted it. When the broker does not (a connection lost at that moment, a timeout, a refusal) the call throws, the
 * listener fails, and the container gives the original delivery back to its queue instead of acknowledging it, so the
 * message is not lost between the two steps. The consumer then sees it again, which is why consumers are idempotent.
 * The template must have publisher confirms on ({@code spring.rabbitmq.publisher-confirm-type: correlated}).
 */
public class MessageRetry implements InitializingBean {
    /** How long the broker has to confirm the retry copy. */
    public static final Duration DEFAULT_CONFIRM_TIMEOUT = Duration.ofSeconds(5);

    private final RabbitTemplate rabbit;
    private final String retryQueue;
    private final int maxRetries;
    private final Duration confirmTimeout;

    public MessageRetry(RabbitTemplate rabbit, String retryQueue, int maxRetries) {
        this(rabbit, retryQueue, maxRetries, DEFAULT_CONFIRM_TIMEOUT);
    }

    public MessageRetry(RabbitTemplate rabbit, String retryQueue, int maxRetries, Duration confirmTimeout) {
        this.rabbit = rabbit;
        this.retryQueue = retryQueue;
        this.maxRetries = maxRetries;
        this.confirmTimeout = confirmTimeout;
    }

    /** Refuses to start the service when the template cannot receive confirms, instead of failing every retry later. */
    @Override
    public void afterPropertiesSet() {
        if (rabbit.getConnectionFactory() instanceof CachingConnectionFactory caching && !caching.isPublisherConfirms()) {
            // Without confirms the broker's answer never arrives, so every retry would fail after the timeout.
            throw new IllegalStateException(
                    "MessageRetry needs publisher confirms: set spring.rabbitmq.publisher-confirm-type to correlated");
        }
    }

    /**
     * Returns normally once the broker has confirmed the message on the retry queue, so the caller acknowledges the
     * original delivery.
     *
     * @throws AmqpRejectAndDontRequeueException when the message has already been retried the allowed number of times
     * @throws AmqpException when the broker did not confirm the retry copy; the original delivery must not be acknowledged
     */
    public void retryLater(Message message, RuntimeException cause) {
        int retries = retries(message);
        if (retries >= maxRetries) {
            throw new AmqpRejectAndDontRequeueException("Gave up after " + retries + " retries", cause);
        }
        message.getMessageProperties().setHeader(MessageHeaders.RETRY_COUNT, retries + 1);
        CorrelationData correlation = new CorrelationData();
        try {
            rabbit.send("", retryQueue, message, correlation);
            awaitConfirm(correlation);
        } catch (RuntimeException failure) {
            // The original goes back to its queue, so its count stays as it was.
            message.getMessageProperties().setHeader(MessageHeaders.RETRY_COUNT, retries);
            throw failure;
        }
    }

    private void awaitConfirm(CorrelationData correlation) {
        try {
            CorrelationData.Confirm confirm = correlation.getFuture().get(confirmTimeout.toMillis(), TimeUnit.MILLISECONDS);
            if (!confirm.isAck()) throw new AmqpException("The broker refused the retry copy");
            if (correlation.getReturned() != null) throw new AmqpException("The retry copy could not be routed to its queue");
        } catch (TimeoutException timeout) {
            throw new AmqpException("The broker did not confirm the retry copy in time", timeout);
        } catch (ExecutionException failure) {
            throw new AmqpException("The retry copy could not be confirmed", failure.getCause());
        } catch (InterruptedException interrupted) {
            Thread.currentThread().interrupt();
            throw new AmqpException("Interrupted while waiting for the broker to confirm the retry copy", interrupted);
        }
    }

    public static int retries(Message message) {
        Object count = message.getMessageProperties().getHeader(MessageHeaders.RETRY_COUNT);
        return count instanceof Number number ? number.intValue() : 0;
    }
}
