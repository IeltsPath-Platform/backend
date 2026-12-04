package com.ieltspath.access.infrastructure.messaging;

import com.ieltspath.commonoutbox.OutboxPublisher;
import com.ieltspath.commonoutbox.OutboxRecord;
import com.ieltspath.commonoutbox.UnpublishableEventException;
import com.ieltspath.events.access.AccessMessaging;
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
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;

class AccessOutboxPublisherTest {
    private final RabbitTemplate rabbit = mock(RabbitTemplate.class);
    private final OutboxPublisher publisher = new AccessOutboxConfig().accessOutboxPublisher(rabbit, Duration.ofSeconds(1));

    private void brokerAcknowledges() {
        doAnswer(invocation -> {
            invocation.<CorrelationData>getArgument(3).getFuture().complete(new CorrelationData.Confirm(true, null));
            return null;
        }).when(rabbit).send(anyString(), anyString(), any(Message.class), any(CorrelationData.class));
    }

    private static OutboxRecord event(String type, String correlationId, UUID aggregateId) {
        return new OutboxRecord(UUID.randomUUID(), type, "{}", Instant.now(), 0, correlationId, null,
                Map.of("aggregate_id", aggregateId.toString()));
    }

    @Test
    void sendsTheCorrelationHeaderWhenTheRowHasAnId() {
        brokerAcknowledges();
        ArgumentCaptor<Message> message = ArgumentCaptor.forClass(Message.class);

        publisher.publish(event("SubscriptionGranted", "req-access", UUID.randomUUID()));

        verify(rabbit).send(anyString(), anyString(), message.capture(), any(CorrelationData.class));
        assertThat(message.getValue().getMessageProperties().<String>getHeader("x-correlation-id")).isEqualTo("req-access");
    }

    @Test
    void omitsTheCorrelationHeaderWhenTheRowHasNone() {
        brokerAcknowledges();
        ArgumentCaptor<Message> message = ArgumentCaptor.forClass(Message.class);

        publisher.publish(event("SubscriptionGranted", null, UUID.randomUUID()));

        verify(rabbit).send(anyString(), anyString(), message.capture(), any(CorrelationData.class));
        assertThat(message.getValue().getMessageProperties().<String>getHeader("x-correlation-id")).isNull();
    }

    @Test
    void eachRelayedTypeGoesToItsOwnRoutingKeyWithTheAggregateAsHeader() {
        brokerAcknowledges();
        UUID subscription = UUID.randomUUID();
        ArgumentCaptor<Message> message = ArgumentCaptor.forClass(Message.class);

        publisher.publish(event("SubscriptionGranted", null, subscription));
        publisher.publish(event("SubscriptionExpiryNotice", null, subscription));

        verify(rabbit).send(eq(AccessMessaging.EXCHANGE), eq(AccessMessaging.SUBSCRIPTION_GRANTED_ROUTING_KEY),
                message.capture(), any(CorrelationData.class));
        verify(rabbit).send(eq(AccessMessaging.EXCHANGE), eq(AccessMessaging.SUBSCRIPTION_EXPIRY_NOTICE_ROUTING_KEY),
                any(Message.class), any(CorrelationData.class));
        assertThat(message.getValue().getMessageProperties().<String>getHeader("aggregate_id")).isEqualTo(subscription.toString());
    }

    @Test
    void anotherTypeIsFailedAtOnce() {
        assertThatThrownBy(() -> publisher.publish(event("PointDebited", null, UUID.randomUUID())))
                .isInstanceOf(UnpublishableEventException.class);
        verify(rabbit, never()).send(anyString(), anyString(), any(Message.class), any(CorrelationData.class));
    }
}
