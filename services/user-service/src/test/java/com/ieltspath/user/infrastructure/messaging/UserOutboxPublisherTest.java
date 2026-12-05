package com.ieltspath.user.infrastructure.messaging;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.SerializationFeature;
import com.fasterxml.jackson.datatype.jsr310.JavaTimeModule;
import com.ieltspath.commonoutbox.OutboxPublisher;
import com.ieltspath.commonoutbox.OutboxRecord;
import com.ieltspath.commonoutbox.UnpublishableEventException;
import com.ieltspath.events.user.PasswordChangedV1;
import com.ieltspath.events.user.UserMessaging;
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

class UserOutboxPublisherTest {
    private final RabbitTemplate rabbit = mock(RabbitTemplate.class);
    private final ObjectMapper mapper = new ObjectMapper().registerModule(new JavaTimeModule())
            .disable(SerializationFeature.WRITE_DATES_AS_TIMESTAMPS);
    private final OutboxPublisher publisher = new UserOutboxConfig().userOutboxPublisher(rabbit, mapper, Duration.ofSeconds(1));

    private void brokerConfirms() {
        doAnswer(call -> {
            call.<CorrelationData>getArgument(3).getFuture().complete(new CorrelationData.Confirm(true, null));
            return null;
        }).when(rabbit).send(any(String.class), any(String.class), any(Message.class), any(CorrelationData.class));
    }

    private static OutboxRecord record(String type, String payload) {
        return new OutboxRecord(UUID.randomUUID(), type, payload, Instant.now(), 0, "corr-9", null, Map.of());
    }

    @Test
    void anEventGoesToTheUserExchangeWithItsTypeAsRoutingKey() {
        brokerConfirms();
        OutboxRecord event = record(PasswordChangedV1.EVENT_TYPE, "{}");

        publisher.publish(event);

        ArgumentCaptor<Message> message = ArgumentCaptor.forClass(Message.class);
        verify(rabbit).send(eq(UserMessaging.EXCHANGE), eq(PasswordChangedV1.EVENT_TYPE), message.capture(), any(CorrelationData.class));
        assertThat(message.getValue().getMessageProperties().getMessageId()).isEqualTo(event.id().toString());
        assertThat(message.getValue().getMessageProperties().getType()).isEqualTo(PasswordChangedV1.EVENT_TYPE);
        assertThat(message.getValue().getMessageProperties().getExpiration()).isNull();
    }

    @Test
    void aResetLinkEventExpiresInTheBrokerWhenItsLinkDoes() {
        brokerConfirms();
        String expiresAt = Instant.now().plusSeconds(600).toString();
        OutboxRecord event = record("user.password-reset-requested.v1", """
                {"eventId":"%s","eventType":"user.password-reset-requested.v1","occurredAt":"%s","userId":"%s",
                 "email":"a@example.com","displayName":"A","resetToken":"raw-token","expiresAt":"%s"}
                """.formatted(UUID.randomUUID(), Instant.now(), UUID.randomUUID(), expiresAt));

        publisher.publish(event);

        ArgumentCaptor<Message> message = ArgumentCaptor.forClass(Message.class);
        verify(rabbit).send(eq(UserMessaging.EXCHANGE), eq("user.password-reset-requested.v1"), message.capture(), any(CorrelationData.class));
        long ttl = Long.parseLong(message.getValue().getMessageProperties().getExpiration());
        assertThat(ttl).isBetween(500_000L, 600_000L);
    }

    @Test
    void anEventTypeNoQueueIsBoundForIsFailedAtOnce() {
        assertThatThrownBy(() -> publisher.publish(record("user.unknown.v1", "{}")))
                .isInstanceOf(UnpublishableEventException.class);
        verify(rabbit, never()).send(any(String.class), any(String.class), any(Message.class), any(CorrelationData.class));
    }
}
