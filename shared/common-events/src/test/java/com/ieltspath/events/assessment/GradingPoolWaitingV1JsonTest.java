package com.ieltspath.events.assessment;

import com.fasterxml.jackson.databind.DeserializationFeature;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.SerializationFeature;
import com.fasterxml.jackson.datatype.jsr310.JavaTimeModule;
import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;

class GradingPoolWaitingV1JsonTest {
    @Test
    void preservesCountsAndPeriodAndAllowsFutureOptionalFields() throws Exception {
        var json = new ObjectMapper().registerModule(new JavaTimeModule())
                .disable(SerializationFeature.WRITE_DATES_AS_TIMESTAMPS)
                .disable(DeserializationFeature.FAIL_ON_UNKNOWN_PROPERTIES);
        String body = """
                {"eventId":"30000000-0000-4000-8000-000000000001",
                 "eventType":"assessment.grading-pool-waiting.v1","occurredAt":"2026-12-09T02:00:00Z",
                 "periodKey":"hour:2026-12-09T02:00:00Z","waitingCount":5,"newCount":2,"overdueCount":1}
                """;
        var event = new GradingPoolWaitingV1(UUID.fromString("30000000-0000-4000-8000-000000000001"),
                GradingPoolWaitingV1.EVENT_TYPE, Instant.parse("2026-12-09T02:00:00Z"),
                "hour:2026-12-09T02:00:00Z", 5, 2, 1);
        assertEquals(json.readTree(body), json.readTree(json.writeValueAsBytes(event)));
        assertEquals(event, json.readValue(body.replace("\"waitingCount\"", "\"future\":true,\"waitingCount\""),
                GradingPoolWaitingV1.class));
    }
}
