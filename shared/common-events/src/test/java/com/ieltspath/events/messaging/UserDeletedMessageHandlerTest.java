package com.ieltspath.events.messaging;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.SerializationFeature;
import com.fasterxml.jackson.datatype.jsr310.JavaTimeModule;
import com.ieltspath.events.user.UserDeletedV1;
import com.rabbitmq.client.Channel;
import org.junit.jupiter.api.Test;
import org.springframework.amqp.core.Message;
import org.springframework.amqp.core.MessageBuilder;

import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyBoolean;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;

class UserDeletedMessageHandlerTest {
    private static final Instant AT = Instant.parse("2026-12-01T00:00:00Z");
    private final ObjectMapper json = new ObjectMapper().registerModule(new JavaTimeModule())
            .disable(SerializationFeature.WRITE_DATES_AS_TIMESTAMPS);
    private final Channel channel = mock(Channel.class);
    private final List<UUID> recorded = new ArrayList<>();
    private final DeadLetterParking parking = new DeadLetterParking("users.deleted", "dlx", "dlq", "x-failure");

    private UserDeletedMessageHandler handler(UserDeletedMessageHandler.Deletion deletion) {
        return new UserDeletedMessageHandler(json, deletion, parking, 3);
    }

    private Message message(Object body) throws Exception {
        return MessageBuilder.withBody(json.writeValueAsString(body).getBytes(StandardCharsets.UTF_8))
                .setDeliveryTag(5L).build();
    }

    private Message failedTwice(Object body) throws Exception {
        Message message = message(body);
        message.getMessageProperties().setHeader("x-death",
                List.of(Map.of("queue", "users.deleted", "reason", "rejected", "count", 2L)));
        return message;
    }

    private static UserDeletedV1 event(UUID user) {
        return new UserDeletedV1(UUID.randomUUID(), UserDeletedV1.EVENT_TYPE, AT, user);
    }

    @Test
    void aValidEventIsHandedOverAndAcknowledged() throws Exception {
        UUID user = UUID.randomUUID();
        UserDeletedV1 event = event(user);

        handler((eventId, userId, at) -> recorded.add(userId)).handle(message(event), channel);

        assertEquals(List.of(user), recorded);
        verify(channel).basicAck(5, false);
        verify(channel, never()).basicNack(anyLong(), anyBoolean(), anyBoolean());
    }

    @Test
    void anEventThatBreaksTheContractIsParkedWithoutBeingHandled() throws Exception {
        UserDeletedV1 wrongType = new UserDeletedV1(UUID.randomUUID(), "other.v1", AT, UUID.randomUUID());

        handler((eventId, userId, at) -> recorded.add(userId)).handle(message(wrongType), channel);

        assertEquals(List.of(), recorded);
        verify(channel).basicPublish(eq("dlx"), eq("dlq"), eq(true), any(), any());
        verify(channel).basicAck(5, false);
    }

    @Test
    void aFailureBeforeTheLimitIsRejectedSoItGoesThroughTheRetryQueue() throws Exception {
        handler((eventId, userId, at) -> { throw new IllegalStateException("database down"); })
                .handle(message(event(UUID.randomUUID())), channel);

        verify(channel).basicNack(5, false, false);
        verify(channel, never()).basicPublish(any(), any(), anyBoolean(), any(), any());
    }

    @Test
    void theFailureThatUsesUpTheAttemptsParksTheMessage() throws Exception {
        handler((eventId, userId, at) -> { throw new IllegalStateException("database down"); })
                .handle(failedTwice(event(UUID.randomUUID())), channel);

        verify(channel).basicPublish(eq("dlx"), eq("dlq"), eq(true), any(), any());
        verify(channel).basicAck(5, false);
        verify(channel, never()).basicNack(anyLong(), anyBoolean(), anyBoolean());
    }
}
