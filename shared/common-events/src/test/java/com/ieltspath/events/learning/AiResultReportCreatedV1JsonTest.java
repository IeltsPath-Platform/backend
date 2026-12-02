package com.ieltspath.events.learning;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.SerializationFeature;
import com.fasterxml.jackson.datatype.jsr310.JavaTimeModule;
import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;

class AiResultReportCreatedV1JsonTest {
    @Test
    void keepsTheContractFieldsWithIsoTimesEvenWhenTheMapperWritesDatesAsNumbers() throws Exception {
        ObjectMapper numeric = new ObjectMapper().registerModule(new JavaTimeModule())
                .enable(SerializationFeature.WRITE_DATES_AS_TIMESTAMPS);
        var event = new AiResultReportCreatedV1(id(1), id(2), id(3), "SPEAKING_SUBMISSION", "WRONG_SCORE",
                Instant.parse("2026-12-02T08:00:00Z"), Instant.parse("2026-12-05T08:00:00Z"));

        byte[] body = numeric.writeValueAsBytes(event);

        assertEquals(numeric.readTree("""
                {"eventId":"40000000-0000-4000-8000-000000000001","reportId":"40000000-0000-4000-8000-000000000002",
                 "userId":"40000000-0000-4000-8000-000000000003","subjectType":"SPEAKING_SUBMISSION",
                 "reason":"WRONG_SCORE","createdAt":"2026-12-02T08:00:00Z","dueAt":"2026-12-05T08:00:00Z"}
                """), numeric.readTree(body));
        assertEquals(event, numeric.readValue(body, AiResultReportCreatedV1.class));
        assertEquals("AiResultReportCreated.v1", LearningMessaging.AI_RESULT_REPORT_CREATED_ROUTING_KEY);
    }

    private static UUID id(int n) {
        return UUID.fromString("40000000-0000-4000-8000-00000000000" + n);
    }
}
