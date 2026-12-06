package com.ieltspath.library.infrastructure.messaging;

import com.ieltspath.commonoutbox.OutboxPublisher;
import com.ieltspath.commonoutbox.OutboxRecord;
import com.ieltspath.commonoutbox.UnpublishableEventException;
import com.ieltspath.events.library.LibraryMessaging;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.amqp.core.Message;
import org.springframework.amqp.rabbit.connection.CorrelationData;
import org.springframework.amqp.rabbit.core.RabbitTemplate;

import java.time.Duration;
import java.time.Instant;
import java.util.Map;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;

class LibraryOutboxPublisherTest {
    private final RabbitTemplate rabbit = mock(RabbitTemplate.class);
    private final OutboxPublisher publisher = new LibraryOutboxConfig().libraryOutboxPublisher(rabbit, Duration.ofSeconds(1));

    private void brokerConfirms() {
        doAnswer(call -> {
            call.<CorrelationData>getArgument(3).getFuture().complete(new CorrelationData.Confirm(true, null));
            return null;
        }).when(rabbit).send(any(String.class), any(String.class), any(Message.class), any(CorrelationData.class));
    }

    private static OutboxRecord record(String type, UUID aggregateId) {
        return new OutboxRecord(UUID.randomUUID(), type, "{}", Instant.now(), 0, "corr-1", null,
                Map.of("aggregate_id", aggregateId.toString()));
    }

    @Test
    void aReviewReminderGoesToTheLibraryExchangeWithItsOwnRoutingKeyAndTheLearnerAsAggregateHeader() {
        brokerConfirms();
        UUID learner = UUID.randomUUID();
        OutboxRecord event = record("VocabularyReviewDue", learner);

        publisher.publish(event);

        ArgumentCaptor<Message> message = ArgumentCaptor.forClass(Message.class);
        verify(rabbit).send(eq(LibraryMessaging.EXCHANGE), eq(LibraryMessaging.VOCABULARY_REVIEW_DUE_ROUTING_KEY),
                message.capture(), any(CorrelationData.class));
        assertThat(message.getValue().getMessageProperties().getMessageId()).isEqualTo(event.id().toString());
        assertThat(message.getValue().getMessageProperties().getType())
                .isEqualTo(LibraryMessaging.VOCABULARY_REVIEW_DUE_ROUTING_KEY);
        assertThat(message.getValue().getMessageProperties().<String>getHeader("aggregate_id")).isEqualTo(learner.toString());
    }

    @Test
    void anotherEventTypeIsFailedAtOnceInsteadOfBeingRetried() {
        assertThatThrownBy(() -> publisher.publish(record("Mystery", UUID.randomUUID())))
                .isInstanceOf(UnpublishableEventException.class);
        verify(rabbit, never()).send(any(String.class), any(String.class), any(Message.class), any(CorrelationData.class));
    }
}
