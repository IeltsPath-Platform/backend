package com.ieltspath.library.infrastructure.messaging;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.ieltspath.events.messaging.DeadLetterParking;
import com.ieltspath.events.messaging.UserDeletedMessageHandler;
import com.ieltspath.library.application.usecase.RecordUserDeletionUseCase;
import com.rabbitmq.client.Channel;
import org.springframework.amqp.core.Message;
import org.springframework.amqp.rabbit.annotation.RabbitListener;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import java.io.IOException;

@Component
public class UserDeletedListener {
    private static final String FAILURE_HEADER = "x-library-failure";

    private final UserDeletedMessageHandler handler;

    public UserDeletedListener(ObjectMapper json, RecordUserDeletionUseCase recordDeletion,
                               @Value("${library.messaging.max-delivery-attempts:5}") int maxAttempts) {
        this.handler = new UserDeletedMessageHandler(json, recordDeletion::execute, new DeadLetterParking(
                UserDeletionMessagingConfig.QUEUE, UserDeletionMessagingConfig.DEAD_LETTER_EXCHANGE,
                UserDeletionMessagingConfig.DEAD_LETTER_QUEUE, FAILURE_HEADER), maxAttempts);
    }

    @RabbitListener(queues = UserDeletionMessagingConfig.QUEUE, ackMode = "MANUAL",
            autoStartup = "${library.messaging.consumer-enabled:true}")
    public void onMessage(Message message, Channel channel) throws IOException {
        handler.handle(message, channel);
    }
}
