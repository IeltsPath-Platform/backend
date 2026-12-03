package com.ieltspath.access.infrastructure.messaging;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.ieltspath.access.application.command.RefundHumanGradingCreditCommand;
import com.ieltspath.access.application.usecase.ConsumeHumanGradingCreditUseCase;
import com.ieltspath.access.domain.exception.DuplicateIdempotencyException;
import com.ieltspath.events.assessment.GradingExpiryV1;
import com.ieltspath.events.messaging.MessageRetry;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.amqp.AmqpRejectAndDontRequeueException;
import org.springframework.amqp.core.Message;
import org.springframework.amqp.rabbit.annotation.RabbitListener;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.stereotype.Component;

import java.io.IOException;

/**
 * Gives the learner's human-grading credit back when Assessment closed a Mentor review nobody graded. Refunding is idempotent
 * per submission, so handling a message twice never refunds twice. A submission that never spent a credit (nothing to give back) is acknowledged; one recorded for another user is a broken
 * contract and is dead-lettered; any other failure is treated as temporary and retried by the shared {@link MessageRetry}.
 */
@Component
public class GradingExpiryRefundListener {
    private static final Logger log = LoggerFactory.getLogger(GradingExpiryRefundListener.class);

    private final ObjectMapper mapper;
    private final ConsumeHumanGradingCreditUseCase credits;
    private final MessageRetry retry;

    public GradingExpiryRefundListener(ObjectMapper mapper, ConsumeHumanGradingCreditUseCase credits,
                                       @Qualifier("gradingExpiryRefundRetry") MessageRetry retry) {
        this.mapper = mapper;
        this.credits = credits;
        this.retry = retry;
    }

    @RabbitListener(queues = com.ieltspath.events.assessment.GradingExpiryRefundTopology.QUEUE,
            containerFactory = GradingExpiryRefundMessagingConfig.CONTAINER_FACTORY)
    public void onGradingExpiry(Message message) {
        GradingExpiryV1 event;
        try {
            event = mapper.readValue(message.getBody(), GradingExpiryV1.class);
        } catch (IOException | RuntimeException unreadable) {
            throw new AmqpRejectAndDontRequeueException("Unreadable grading expiry event", unreadable);
        }
        if (!GradingExpiryV1.EVENT_TYPE.equals(event.eventType())
                || !event.eventType().equals(message.getMessageProperties().getReceivedRoutingKey())
                || event.eventId() == null || event.learnerId() == null || event.submissionId() == null) {
            throw new AmqpRejectAndDontRequeueException("Grading expiry event breaks the contract");
        }
        try {
            credits.refund(new RefundHumanGradingCreditCommand(event.learnerId(), event.submissionId()));
        } catch (DuplicateIdempotencyException otherUser) {
            throw new AmqpRejectAndDontRequeueException("Grading expiry refund names another learner", otherUser);
        } catch (IllegalArgumentException nothingSpent) {
            log.info("Grading expiry refund skipped, no credit was spent: gradingJobId={}", event.gradingJobId());
        } catch (RuntimeException temporary) {
            log.warn("Grading expiry refund will be retried: errorType={}", temporary.getClass().getSimpleName());
            retry.retryLater(message, temporary);
        }
    }
}
