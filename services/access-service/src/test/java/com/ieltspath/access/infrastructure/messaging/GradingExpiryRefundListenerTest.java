package com.ieltspath.access.infrastructure.messaging;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.SerializationFeature;
import com.fasterxml.jackson.datatype.jsr310.JavaTimeModule;
import com.ieltspath.access.application.command.RefundHumanGradingCreditCommand;
import com.ieltspath.access.application.usecase.ConsumeHumanGradingCreditUseCase;
import com.ieltspath.access.domain.exception.DuplicateIdempotencyException;
import com.ieltspath.events.assessment.AssessmentMessaging;
import com.ieltspath.events.assessment.GradingExpiryV1;
import com.ieltspath.events.messaging.MessageRetry;
import org.junit.jupiter.api.Test;
import org.springframework.amqp.AmqpRejectAndDontRequeueException;
import org.springframework.amqp.core.Message;
import org.springframework.amqp.core.MessageBuilder;
import org.springframework.amqp.core.MessageProperties;

import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;

class GradingExpiryRefundListenerTest {
    private final ObjectMapper mapper = new ObjectMapper().registerModule(new JavaTimeModule())
            .disable(SerializationFeature.WRITE_DATES_AS_TIMESTAMPS);
    private final ConsumeHumanGradingCreditUseCase credits = mock(ConsumeHumanGradingCreditUseCase.class);
    private final MessageRetry retry = mock(MessageRetry.class);
    private final GradingExpiryRefundListener listener = new GradingExpiryRefundListener(mapper, credits, retry);

    private GradingExpiryV1 event() {
        return new GradingExpiryV1(UUID.randomUUID(), GradingExpiryV1.EVENT_TYPE, Instant.parse("2026-10-31T09:10:00Z"),
                UUID.randomUUID(), UUID.randomUUID(), UUID.randomUUID(), UUID.randomUUID(), "SPEAKING");
    }

    private Message message(GradingExpiryV1 event, String routingKey) throws Exception {
        MessageProperties properties = new MessageProperties();
        properties.setReceivedRoutingKey(routingKey);
        return MessageBuilder.withBody(mapper.writeValueAsString(event).getBytes(StandardCharsets.UTF_8))
                .andProperties(properties).build();
    }

    @Test
    void aClosedReviewGivesTheCreditSpentForItsSubmissionBackToTheLearner() throws Exception {
        var event = event();

        listener.onGradingExpiry(message(event, AssessmentMessaging.GRADING_EXPIRY_ROUTING_KEY));

        verify(credits).refund(new RefundHumanGradingCreditCommand(event.learnerId(), event.submissionId()));
    }

    @Test
    void aSubmissionThatNeverSpentACreditIsAcknowledged() throws Exception {
        doThrow(new IllegalArgumentException("No human grading credit was consumed for this submission"))
                .when(credits).refund(any());

        var pool = event();
        pool = new GradingExpiryV1(pool.eventId(), pool.eventType(), pool.occurredAt(), pool.learnerId(), null,
                pool.gradingJobId(), pool.submissionId(), pool.skill());
        listener.onGradingExpiry(message(pool, AssessmentMessaging.GRADING_EXPIRY_ROUTING_KEY));

        verify(retry, never()).retryLater(any(), any());
    }

    @Test
    void aCreditOfAnotherLearnerIsDeadLetteredAndATemporaryFailureIsRetried() throws Exception {
        doThrow(new DuplicateIdempotencyException("other user")).when(credits).refund(any());
        var message = message(event(), AssessmentMessaging.GRADING_EXPIRY_ROUTING_KEY);
        assertThrows(AmqpRejectAndDontRequeueException.class, () -> listener.onGradingExpiry(message));

        var failure = new IllegalStateException("database down");
        doThrow(failure).when(credits).refund(any());
        listener.onGradingExpiry(message);
        verify(retry).retryLater(message, failure);
    }

    @Test
    void anEventThatBreaksTheContractIsDeadLettered() throws Exception {
        var wrongKey = message(event(), "assessment.completed.v2");
        assertThrows(AmqpRejectAndDontRequeueException.class, () -> listener.onGradingExpiry(wrongKey));
        var unreadable = MessageBuilder.withBody("not json".getBytes(StandardCharsets.UTF_8)).build();
        assertThrows(AmqpRejectAndDontRequeueException.class, () -> listener.onGradingExpiry(unreadable));
        verifyNoInteractions(credits);
    }
}
