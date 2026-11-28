package com.ieltspath.events.user;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.module.SimpleModule;
import com.fasterxml.jackson.databind.ser.std.ToStringSerializer;
import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class UserSessionsRevokedV1JsonTest {
    private final ObjectMapper mapper = new ObjectMapper()
            .registerModule(new SimpleModule().addSerializer(Instant.class, ToStringSerializer.instance));

    @Test
    void serializesTheRevokedSessionsWithoutPii() throws Exception {
        UUID eventId = UUID.randomUUID();
        UUID userId = UUID.randomUUID();
        UUID session = UUID.randomUUID();
        var event = new UserSessionsRevokedV1(eventId, UserSessionsRevokedV1.EVENT_TYPE,
                Instant.parse("2026-11-29T01:00:00Z"), userId, false, List.of(session), null, "LOGOUT");

        var json = mapper.readTree(mapper.writeValueAsBytes(event));

        assertEquals(eventId.toString(), json.get("eventId").asText());
        assertEquals("user.sessions-revoked.v1", json.get("eventType").asText());
        assertEquals("2026-11-29T01:00:00Z", json.get("occurredAt").asText());
        assertEquals(userId.toString(), json.get("userId").asText());
        assertFalse(json.get("allSessions").asBoolean());
        assertEquals(session.toString(), json.get("sessionIds").get(0).asText());
        assertTrue(json.get("exceptSessionId").isNull());
        assertEquals("LOGOUT", json.get("reason").asText());
        assertFalse(json.has("email"));
        assertFalse(json.has("displayName"));
    }

    @Test
    void allSessionsExceptOneKeepsTheKeptSessionAndAnEmptyList() throws Exception {
        UUID kept = UUID.randomUUID();
        var event = new UserSessionsRevokedV1(UUID.randomUUID(), UserSessionsRevokedV1.EVENT_TYPE, Instant.now(),
                UUID.randomUUID(), true, List.of(), kept, "USER_REQUEST");

        var json = mapper.readTree(mapper.writeValueAsBytes(event));

        assertTrue(json.get("allSessions").asBoolean());
        assertEquals(0, json.get("sessionIds").size());
        assertEquals(kept.toString(), json.get("exceptSessionId").asText());
    }
}
