package com.ieltspath.community.infrastructure.messaging;

import org.junit.jupiter.api.Test;
import org.springframework.amqp.core.AmqpAdmin;
import org.springframework.amqp.core.Queue;
import org.springframework.amqp.rabbit.connection.ConnectionFactory;

import java.util.Set;
import java.util.stream.Collectors;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;

/** A queue added without a route would fill up unseen: not listed, not measured, not replayable. */
class DeadLetterReplayConfigTest {

    @Test
    void everyDeadLetterQueueThisServiceDeclaresHasARoute() {
        Set<String> declared = new UserDeletionMessagingConfig().communityUserDeletedTopology(1)
                .getDeclarablesByType(Queue.class).stream()
                .map(Queue::getName)
                .filter(name -> name.endsWith(".dlq"))
                .collect(Collectors.toSet());

        var replayer = new DeadLetterReplayConfig()
                .communityDeadLetterReplayer(mock(ConnectionFactory.class), mock(AmqpAdmin.class));

        assertThat(replayer.routes()).extracting(route -> route.deadLetterQueue())
                .containsExactlyInAnyOrderElementsOf(declared);
    }
}
