package com.ieltspath.events.messaging;

import com.rabbitmq.client.AMQP;
import com.rabbitmq.client.Channel;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.amqp.core.Message;
import org.springframework.amqp.core.MessageBuilder;
import org.springframework.amqp.core.MessageBuilderSupport;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;
import java.util.concurrent.TimeoutException;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyBoolean;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;

class DeadLetterParkingTest {
    private final DeadLetterParking parking = new DeadLetterParking("jobs", "jobs.dlx", "jobs.dlq", "x-jobs-failure");
    private final Channel channel = mock(Channel.class);

    private static Message message(Map<String, Object> headers) {
        MessageBuilderSupport<Message> builder = MessageBuilder.withBody("{\"a\":1}".getBytes(StandardCharsets.UTF_8))
                .setMessageId("m-1").setType("job.v1").setContentType("application/json").setDeliveryTag(7L);
        headers.forEach(builder::setHeader);
        return builder.build();
    }

    private static Message deadLettered(List<Map<String, Object>> deaths) {
        Message message = message(Map.of());
        message.getMessageProperties().setHeader("x-death", deaths);
        return message;
    }

    @Test
    void countsOnlyRejectionsFromItsOwnQueue() {
        Message message = deadLettered(List.of(
                Map.of("queue", "jobs", "reason", "rejected", "count", 2L),
                Map.of("queue", "jobs", "reason", "expired", "count", 9L),
                Map.of("queue", "other", "reason", "rejected", "count", 4L)));

        assertEquals(2, parking.previousFailures(message));
    }

    @Test
    void aMessageThatNeverDiedHasNoPreviousFailures() {
        assertEquals(0, parking.previousFailures(message(Map.of())));
    }

    @Test
    void parksTheCopyWithTheReasonAndAcknowledgesOnlyAfterTheConfirm() throws Exception {
        parking.park(message(Map.of("kept", "yes")), channel, "contract violation");

        ArgumentCaptor<AMQP.BasicProperties> properties = ArgumentCaptor.forClass(AMQP.BasicProperties.class);
        ArgumentCaptor<byte[]> body = ArgumentCaptor.forClass(byte[].class);
        var order = inOrder(channel);
        order.verify(channel).confirmSelect();
        order.verify(channel).basicPublish(eq("jobs.dlx"), eq("jobs.dlq"), eq(true), properties.capture(), body.capture());
        order.verify(channel).waitForConfirmsOrDie(DeadLetterParking.CONFIRM_TIMEOUT_MS);
        order.verify(channel).basicAck(7L, false);
        assertArrayEquals("{\"a\":1}".getBytes(StandardCharsets.UTF_8), body.getValue());
        assertEquals("m-1", properties.getValue().getMessageId());
        assertEquals("job.v1", properties.getValue().getType());
        assertEquals(2, properties.getValue().getDeliveryMode());
        assertEquals("contract violation", properties.getValue().getHeaders().get("x-jobs-failure"));
        assertEquals("yes", properties.getValue().getHeaders().get("kept"));
        verify(channel, never()).basicNack(anyLong(), anyBoolean(), anyBoolean());
    }

    @Test
    void anUnconfirmedCopyIsNotAcknowledgedAndTheOriginalIsRejectedWithoutRequeue() throws Exception {
        doThrow(new TimeoutException("no confirm")).when(channel).waitForConfirmsOrDie(anyLong());

        parking.park(message(Map.of()), channel, "reason");

        verify(channel, never()).basicAck(anyLong(), anyBoolean());
        verify(channel).basicNack(7L, false, false);
    }

    @Test
    void aBrokenChannelRejectsTheOriginalWithoutRequeue() throws Exception {
        doThrow(new IOException("closed")).when(channel).basicPublish(any(), any(), anyBoolean(), any(), any());

        parking.park(message(Map.of()), channel, "reason");

        verify(channel, never()).basicAck(anyLong(), anyBoolean());
        verify(channel).basicNack(7L, false, false);
    }
}
