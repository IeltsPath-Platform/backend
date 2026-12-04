package com.ieltspath.events.learning;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.SerializationFeature;
import com.fasterxml.jackson.datatype.jsr310.JavaTimeModule;
import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;

class AiResultReportResolvedV1JsonTest {
    private final ObjectMapper json = new ObjectMapper().registerModule(new JavaTimeModule())
            .disable(SerializationFeature.WRITE_DATES_AS_TIMESTAMPS);

    @Test
    void keepsTheCamelCaseFieldsOfTheContractAndTheNoteForTheLearner() throws Exception {
        var event = new AiResultReportResolvedV1(id(1), id(2), id(3), "ASSESSMENT_ESSAY", id(4), id(5), "ACCEPTED",
                "SCORE", 3, "Đã xem lại bài viết", Instant.parse("2026-12-02T09:00:00Z"));

        byte[] body = json.writeValueAsBytes(event);

        assertEquals(json.readTree("""
                {"eventId":"40000000-0000-4000-8000-000000000001","reportId":"40000000-0000-4000-8000-000000000002",
                 "userId":"40000000-0000-4000-8000-000000000003","subjectType":"ASSESSMENT_ESSAY",
                 "subjectId":"40000000-0000-4000-8000-000000000004","attemptId":"40000000-0000-4000-8000-000000000005",
                 "status":"ACCEPTED","fault":"SCORE","refundedPoints":3,"resolutionNote":"Đã xem lại bài viết",
                 "resolvedAt":"2026-12-02T09:00:00Z"}
                """), json.readTree(body));
        assertEquals(event, json.readValue(body, AiResultReportResolvedV1.class));
    }

    @Test
    void aDismissedWritingReportHasNoFaultAndNoAttempt() throws Exception {
        var event = new AiResultReportResolvedV1(id(1), id(2), id(3), "WRITING_SUBMISSION", id(4), null, "DISMISSED",
                null, 0, "Điểm phù hợp", Instant.parse("2026-12-02T09:00:00Z"));

        var tree = json.readTree(json.writeValueAsBytes(event));

        assertEquals(true, tree.get("attemptId").isNull());
        assertEquals(true, tree.get("fault").isNull());
        assertEquals(0, tree.get("refundedPoints").asInt());
        assertEquals(event, json.readValue(tree.toString(), AiResultReportResolvedV1.class));
    }

    @Test
    void theResolutionTimeIsAnIsoStringEvenWhenTheMapperWritesDatesAsNumbers() throws Exception {
        ObjectMapper numeric = new ObjectMapper().registerModule(new JavaTimeModule())
                .enable(SerializationFeature.WRITE_DATES_AS_TIMESTAMPS);
        var event = new AiResultReportResolvedV1(id(1), id(2), id(3), "WRITING_SUBMISSION", id(4), null, "DISMISSED",
                null, 0, "Điểm phù hợp", Instant.parse("2026-12-02T09:00:00Z"));

        var tree = numeric.readTree(numeric.writeValueAsBytes(event));

        assertEquals("2026-12-02T09:00:00Z", tree.get("resolvedAt").asText());
        assertEquals(true, tree.get("resolvedAt").isTextual());
    }

    @Test
    void namesTheExchangeAndTheVersionedRoutingKey() {
        assertEquals("learning.events", LearningMessaging.EXCHANGE);
        assertEquals("AiResultReportResolved.v1", AiResultReportResolvedV1.EVENT_TYPE);
        assertEquals("AiResultReportResolved.v1", LearningMessaging.AI_RESULT_REPORT_RESOLVED_ROUTING_KEY);
    }

    private static UUID id(int suffix) {
        return UUID.fromString("40000000-0000-4000-8000-" + String.format("%012d", suffix));
    }
}
