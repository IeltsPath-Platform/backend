package com.ieltspath.community.infrastructure;

import com.ieltspath.events.community.CommunityEventTypes;
import com.ieltspath.community.infrastructure.messaging.CommunityOutboxConfig;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

class CommunityEventRoutingContractTest {
    @Test
    void everyOutboxEventTypeHasExactlyOneRelayRoutingKey() {
        assertEquals(CommunityEventTypes.ALL, CommunityOutboxConfig.routingKeys().keySet());
        CommunityOutboxConfig.routingKeys().forEach((eventType, routingKey) -> assertEquals(eventType, routingKey));
    }
}
