package com.ieltspath.events.grading;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.SerializationFeature;
import com.fasterxml.jackson.datatype.jsr310.JavaTimeModule;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

class SpeakingGradeEventsJsonTest {
    private final ObjectMapper json = new ObjectMapper().registerModule(new JavaTimeModule())
            .disable(SerializationFeature.WRITE_DATES_AS_TIMESTAMPS);

    @Test
    void theRequestKeepsItsPublishedFieldNames() throws Exception {
        var event = new SpeakingGradeRequestedV1(id(1), SpeakingGradeRequestedV1.EVENT_TYPE,
                Instant.parse("2026-12-24T09:00:00Z"), "learning-service", new SpeakingGradeRequestedV1.Data(
                "learning", id(2), id(3), id(4), SpeakingGradeRequestedV1.FULL, true,
                List.of(new SpeakingGradeRequestedV1.Recording(1, 2, "Do you like music?", "practice/u/s/q.wav")),
                new SpeakingGradeRequestedV1.Learner(
                        List.of(new SpeakingGradeRequestedV1.KnowledgePoint(id(5), "SPK_TENSE", "Can tell a story")),
                        List.of(new SpeakingGradeRequestedV1.History(id(5), "SPK_TENSE", "speaking",
                                SpeakingGradeRequestedV1.PRIORITY, "steady",
                                List.of(new SpeakingGradeRequestedV1.ErrorCount("SPK_VERB", 3)), true))),
                List.of(new SpeakingGradeRequestedV1.ErrorType("SPK_VERB", "Verb form"))));

        byte[] body = json.writeValueAsBytes(event);

        assertEquals(json.readTree("""
                {"event_id":"30000000-0000-4000-8000-000000000001","event_type":"grading.speaking-requested.v1",
                 "occurred_at":"2026-12-24T09:00:00Z","source":"learning-service","data":{
                   "requester":"learning","subject_id":"30000000-0000-4000-8000-000000000002",
                   "group_id":"30000000-0000-4000-8000-000000000003","user_id":"30000000-0000-4000-8000-000000000004",
                   "scope":"FULL","overall_band_required":true,
                   "recordings":[{"part_no":1,"question_no":2,"question":"Do you like music?",
                                  "object_key":"practice/u/s/q.wav"}],
                   "learner":{
                     "catalog":[{"id":"30000000-0000-4000-8000-000000000005","code":"SPK_TENSE",
                                 "can_do":"Can tell a story"}],
                     "history":[{"knowledge_point_id":"30000000-0000-4000-8000-000000000005","code":"SPK_TENSE",
                                 "source":"speaking","level":"PRIORITY","trend":"steady",
                                 "recent_errors":[{"code":"SPK_VERB","count":3}],"review_pending":true}]},
                   "error_types":[{"code":"SPK_VERB","name":"Verb form"}]}}
                """), json.readTree(body));
        assertEquals(event, json.readValue(body, SpeakingGradeRequestedV1.class));
    }

    @Test
    void aRequestWithoutLearnerOrErrorCodesIsReadable() throws Exception {
        var event = json.readValue("""
                {"event_id":"30000000-0000-4000-8000-000000000001","event_type":"grading.speaking-requested.v1",
                 "occurred_at":"2026-12-24T09:00:00Z","source":"assessment-service","data":{
                   "requester":"assessment","subject_id":"30000000-0000-4000-8000-000000000002","scope":"PART",
                   "user_id":"30000000-0000-4000-8000-000000000004","overall_band_required":true,"recordings":[]}}
                """, SpeakingGradeRequestedV1.class);

        assertNull(event.data().learner());
        assertEquals(List.of(), event.data().errorTypes());
    }

    @Test
    void aGradedResultKeepsItsPublishedFieldNamesAndTheKeysOfTheDisplayedGrade() throws Exception {
        var grade = new SpeakingGradeCompletedV1.Grade(new BigDecimal("6.5"),
                List.of(new SpeakingGradeCompletedV1.Criterion("FC", new BigDecimal("6.0"), "comment")), "summary",
                "IELTS_SPEAKING", 2, "spk8", "abc", Map.of("overallBand", 6.5), Map.of("usableAsEvidence", true));
        var event = completed(SpeakingGradeCompletedV1.GRADED, null, grade);

        byte[] body = json.writeValueAsBytes(event);

        assertEquals(json.readTree("""
                {"event_id":"30000000-0000-4000-8000-000000000001","event_type":"grading.speaking-completed.v1",
                 "occurred_at":"2026-12-24T09:00:00Z","source":"grading-service","data":{
                   "request_id":"30000000-0000-4000-8000-000000000002","requester":"assessment",
                   "subject_id":"30000000-0000-4000-8000-000000000003","group_id":"30000000-0000-4000-8000-000000000003",
                   "user_id":"30000000-0000-4000-8000-000000000004","status":"GRADED","failure_code":null,
                   "grade":{"overall_band":6.5,"criteria":[{"code":"FC","band":6.0,"comment":"comment"}],
                     "summary":"summary","rubric_code":"IELTS_SPEAKING","rubric_version":2,"prompt_version":"spk8",
                     "prompt_checksum":"abc","display":{"overallBand":6.5},"signals":{"usableAsEvidence":true}}}}
                """), json.readTree(body));
        assertEquals(event, json.readValue(body, SpeakingGradeCompletedV1.class));
    }

    @Test
    void aFailedResultCarriesItsCodeAndNoGrade() throws Exception {
        var event = completed(SpeakingGradeCompletedV1.FAILED, SpeakingGradeCompletedV1.NO_SPEECH, null);

        var read = json.readValue(json.writeValueAsBytes(event), SpeakingGradeCompletedV1.class);

        assertEquals("NO_SPEECH", read.data().failureCode());
        assertNull(read.data().grade());
    }

    @Test
    void theResultGoesBackUnderTheNameOfTheServiceThatAsked() {
        assertEquals("grading.speaking-requested.v1", GradingMessaging.SPEAKING_REQUESTED_ROUTING_KEY);
        assertEquals("grading.speaking-completed.v1.assessment",
                GradingMessaging.speakingCompletedRoutingKey("assessment"));
    }

    private static SpeakingGradeCompletedV1 completed(String status, String failureCode,
                                                      SpeakingGradeCompletedV1.Grade grade) {
        return new SpeakingGradeCompletedV1(id(1), SpeakingGradeCompletedV1.EVENT_TYPE,
                Instant.parse("2026-12-24T09:00:00Z"), SpeakingGradeCompletedV1.SOURCE,
                new SpeakingGradeCompletedV1.Data(id(2), "assessment", id(3), id(3), id(4), status, failureCode, grade));
    }

    private static UUID id(int last) {
        return UUID.fromString("30000000-0000-4000-8000-00000000000" + last);
    }
}
