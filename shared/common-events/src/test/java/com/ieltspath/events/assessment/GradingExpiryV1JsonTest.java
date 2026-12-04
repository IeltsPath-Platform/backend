package com.ieltspath.events.assessment;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.SerializationFeature;
import com.fasterxml.jackson.datatype.jsr310.JavaTimeModule;
import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;

class GradingExpiryV1JsonTest {
    @Test
    void preservesCamelCaseFieldsAndTimestamps() throws Exception {
        ObjectMapper json = new ObjectMapper().registerModule(new JavaTimeModule())
                .disable(SerializationFeature.WRITE_DATES_AS_TIMESTAMPS);
        var event = new GradingExpiryV1(id(1), GradingExpiryV1.EVENT_TYPE, Instant.parse("2026-10-31T09:10:00Z"),
                id(2), id(3), id(4), id(5), "SPEAKING");
        byte[] body = json.writeValueAsBytes(event);
        assertEquals(json.readTree("""
                {"eventId":"30000000-0000-4000-8000-000000000001","eventType":"assessment.grading-expiry.v1",
                 "occurredAt":"2026-10-31T09:10:00Z",
                 "learnerId":"30000000-0000-4000-8000-000000000002","examinerId":"30000000-0000-4000-8000-000000000003",
                 "gradingJobId":"30000000-0000-4000-8000-000000000004","submissionId":"30000000-0000-4000-8000-000000000005",
                 "skill":"SPEAKING"}
                """), json.readTree(body));
        assertEquals(event, json.readValue(body, GradingExpiryV1.class));
    }

    private static UUID id(int suffix) {
        return UUID.fromString("30000000-0000-4000-8000-" + String.format("%012d", suffix));
    }
}
