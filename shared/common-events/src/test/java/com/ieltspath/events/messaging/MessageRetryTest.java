package com.ieltspath.events.messaging;

import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.amqp.AmqpException;
import org.springframework.amqp.AmqpRejectAndDontRequeueException;
import org.springframework.amqp.core.Message;
import org.springframework.amqp.core.MessageBuilder;
import org.springframework.amqp.rabbit.connection.CorrelationData;
import org.springframework.amqp.rabbit.core.RabbitTemplate;

import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.function.Consumer;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;

class MessageRetryTest {
    private final RabbitTemplate rabbit = mock(RabbitTemplate.class);
    private final MessageRetry retry = new MessageRetry(rabbit, "grant.retry", 2, Duration.ofMillis(200));

    private static Message message() {
        return MessageBuilder.withBody("{}".getBytes(StandardCharsets.UTF_8)).build();
    }

    /** What the broker does with the next retry copy: the confirmation is delivered to the correlation data. */
    private void brokerAnswers(Consumer<CorrelationData> answer) {
        doAnswer(call -> {
            answer.accept(call.getArgument(3));
            return null;
        }).when(rabbit).send(any(String.class), any(String.class), any(Message.class), any(CorrelationData.class));
    }

    private void brokerAccepts() {
        brokerAnswers(correlation -> correlation.getFuture().complete(new CorrelationData.Confirm(true, null)));
    }

    @Test
    void aFirstFailureGoesToTheRetryQueueWithTheCountRaised() {
        brokerAccepts();
        Message message = message();

        retry.retryLater(message, new IllegalStateException("database down"));

        ArgumentCaptor<Message> sent = ArgumentCaptor.forClass(Message.class);
        verify(rabbit).send(eq(""), eq("grant.retry"), sent.capture(), any(CorrelationData.class));
        assertSame(message, sent.getValue());
        assertEquals(1, MessageRetry.retries(sent.getValue()));
        assertEquals(1, (Integer) sent.getValue().getMessageProperties().getHeader("x-retry-count"));
    }

    @Test
    void aRetriedMessageKeepsItsIdentityAndBodySoTheConsumerStaysIdempotent() {
        brokerAccepts();
        Message message = MessageBuilder.withBody("{\"grantId\":\"g-1\"}".getBytes(StandardCharsets.UTF_8))
                .setMessageId("message-1").build();

        retry.retryLater(message, new IllegalStateException());
        retry.retryLater(message, new IllegalStateException());

        ArgumentCaptor<Message> sent = ArgumentCaptor.forClass(Message.class);
        verify(rabbit, times(2)).send(eq(""), eq("grant.retry"), sent.capture(), any(CorrelationData.class));
        for (Message resent : sent.getAllValues()) {
            assertEquals("message-1", resent.getMessageProperties().getMessageId());
            assertEquals("{\"grantId\":\"g-1\"}", new String(resent.getBody(), StandardCharsets.UTF_8));
        }
    }

    @Test
    void theCountKeepsGrowingUntilTheRetriesAreUsedUp() {
        brokerAccepts();
        Message message = message();
        retry.retryLater(message, new IllegalStateException());
        retry.retryLater(message, new IllegalStateException());
        assertEquals(2, MessageRetry.retries(message));

        assertThrows(AmqpRejectAndDontRequeueException.class,
                () -> retry.retryLater(message, new IllegalStateException()));
        verify(rabbit, times(2)).send(any(String.class), any(String.class), any(Message.class), any(CorrelationData.class));
    }

    @Test
    void aMessageWithNoCountIsAtItsFirstAttempt() {
        assertEquals(0, MessageRetry.retries(message()));
        verify(rabbit, never()).send(any(String.class), any(String.class), any(Message.class), any(CorrelationData.class));
    }

    @Test
    void aRetryCopyTheBrokerRefusesIsAnErrorSoTheOriginalIsNotAcknowledged() {
        brokerAnswers(correlation -> correlation.getFuture().complete(new CorrelationData.Confirm(false, "no space")));
        Message message = message();

        AmqpException failure = assertThrows(AmqpException.class,
                () -> retry.retryLater(message, new IllegalStateException()));

        assertTrue(failure.getMessage().contains("refused"));
        assertEquals(0, MessageRetry.retries(message), "the original keeps the count it arrived with");
    }

    @Test
    void aRetryCopyTheBrokerNeverConfirmsIsAnErrorAfterTheTimeout() {
        brokerAnswers(correlation -> { });
        Message message = message();

        AmqpException failure = assertThrows(AmqpException.class,
                () -> retry.retryLater(message, new IllegalStateException()));

        assertTrue(failure.getMessage().contains("in time"));
        assertEquals(0, MessageRetry.retries(message));
    }

    @Test
    void aRetryCopyThatCouldNotBeRoutedIsAnError() {
        brokerAnswers(correlation -> {
            correlation.setReturned(new org.springframework.amqp.core.ReturnedMessage(message(), 312, "NO_ROUTE", "", "grant.retry"));
            correlation.getFuture().complete(new CorrelationData.Confirm(true, null));
        });

        AmqpException failure = assertThrows(AmqpException.class,
                () -> retry.retryLater(message(), new IllegalStateException()));

        assertTrue(failure.getMessage().contains("routed"));
    }

    @Test
    void aConnectionThatBreaksWhileSendingIsAnError() {
        doAnswer(call -> { throw new org.springframework.amqp.AmqpIOException(new java.io.IOException("reset")); })
                .when(rabbit).send(any(String.class), any(String.class), any(Message.class), any(CorrelationData.class));
        Message message = message();

        assertThrows(AmqpException.class, () -> retry.retryLater(message, new IllegalStateException()));
        assertEquals(0, MessageRetry.retries(message));
    }

    @Test
    void theFailureCarriesNoMessageBodyOrHeaderOfTheCause() {
        brokerAnswers(correlation -> correlation.getFuture().complete(new CorrelationData.Confirm(false, "secret reason")));

        AmqpException failure = assertThrows(AmqpException.class,
                () -> retry.retryLater(message(), new IllegalStateException("payload with a name")));

        assertNotNull(failure.getMessage());
        assertTrue(!failure.getMessage().contains("payload with a name"));
    }
}
