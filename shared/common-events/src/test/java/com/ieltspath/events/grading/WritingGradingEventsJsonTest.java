package com.ieltspath.events.grading;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.SerializationFeature;
import com.fasterxml.jackson.datatype.jsr310.JavaTimeModule;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

class WritingGradingEventsJsonTest {
    private final ObjectMapper json = new ObjectMapper().registerModule(new JavaTimeModule())
            .disable(SerializationFeature.WRITE_DATES_AS_TIMESTAMPS);

    @Test
    void theRequestKeepsItsPublishedFieldNames() throws Exception {
        var event = new WritingGradingRequestedV1(id(1), WritingGradingRequestedV1.EVENT_TYPE,
                Instant.parse("2026-12-24T09:00:00Z"), "learning-service", new WritingGradingRequestedV1.Data(
                "learning", id(2), id(3), id(4), true, new WritingGradingRequestedV1.Prompt(id(5), "Write an email.",
                "SHORT", 40, 80, new BigDecimal("6.0"), "facts", List.of(id(6)), "EMAIL",
                List.of(new WritingGradingRequestedV1.ChecklistItem("GREETING", id(6), "Starts with a greeting", true))),
                "Dear Anna"));

        byte[] body = json.writeValueAsBytes(event);

        assertEquals(json.readTree("""
                {"event_id":"30000000-0000-4000-8000-000000000001","event_type":"grading.writing-requested.v1",
                 "occurred_at":"2026-12-24T09:00:00Z","source":"learning-service","data":{
                   "requester":"learning","subject_id":"30000000-0000-4000-8000-000000000002",
                   "group_id":"30000000-0000-4000-8000-000000000003","user_id":"30000000-0000-4000-8000-000000000004",
                   "counts_against_daily_limit":true,"prompt":{
                     "question_version_id":"30000000-0000-4000-8000-000000000005","stem":"Write an email.",
                     "task":"SHORT","min_words":40,"max_words":80,"pass_band":6.0,"chart_facts":"facts",
                     "knowledge_point_ids":["30000000-0000-4000-8000-000000000006"],"format":"EMAIL",
                     "checklist":[{"code":"GREETING","knowledge_point_id":"30000000-0000-4000-8000-000000000006",
                                   "criterion":"Starts with a greeting","required":true}]},
                   "essay_text":"Dear Anna"}}
                """), json.readTree(body));
        assertEquals(event, json.readValue(body, WritingGradingRequestedV1.class));
    }

    @Test
    void aGradedResultKeepsItsPublishedFieldNames() throws Exception {
        var judgment = new WritingGradeV1.KnowledgeJudgment(id(6), "KP", "Point", "PASS", "quote", "reason");
        var grade = new WritingGradeV1(
                List.of(new WritingGradeV1.Criterion("TA", new BigDecimal("6.0"), List.of("s"), List.of("i"), id(6),
                        List.of(judgment), List.of("quote"), "descriptor",
                        new WritingGradeV1.NextBand(new BigDecimal("7.0"), "next"))),
                List.of(new WritingGradeV1.Correction("goed", "went", "GRAMMAR", "TENSE", "Tense", "hint", 2, id(7),
                        "KP7", "reason", "ERROR", true)),
                "summary", new BigDecimal("6.0"),
                List.of(new WritingGradeV1.StudyPoint("AI", "TA", new BigDecimal("6.0"), id(6), "KP", "Point", "title",
                        "reason", "quote", id(7))), "v3", "model",
                List.of(new WritingGradeV1.BandLimit("TOO_SHORT", "TA", new BigDecimal("5.0"), new BigDecimal("6.0"),
                        "message")),
                List.of(new WritingGradeV1.Priority("title", "why", List.of("quote"), "do", List.of("TENSE"))),
                List.of(new WritingGradeV1.ErrorExample("TENSE", "wrong", "right")),
                new WritingGradeV1.Task1Checks(List.of(new WritingGradeV1.DataCheck("quote", "WRONG", "5")), 1, true,
                        false, false, "opinion"),
                new WritingGradeV1.Task2Checks(List.of(new WritingGradeV1.QuestionPart("part", "FULL", "quote")),
                        new WritingGradeV1.Position(true, true, "quote", false, "conflict"),
                        List.of(new WritingGradeV1.OutlineItem("BODY", "idea", true, "quote"))),
                List.of(judgment),
                List.of(new WritingGradeV1.ChecklistJudgment("GREETING", id(6), "FAIL", "quote", "reason", "fix", true)),
                "rewrite");
        var event = completed(WritingGradingCompletedV1.GRADED, null, "IELTS@2+tplv3", grade);

        byte[] body = json.writeValueAsBytes(event);

        assertEquals(json.readTree("""
                {"event_id":"30000000-0000-4000-8000-000000000009","event_type":"grading.writing-completed.v1",
                 "occurred_at":"2026-12-24T09:01:00Z","source":"grading-service","data":{
                   "request_id":"30000000-0000-4000-8000-000000000001","requester":"assessment",
                   "subject_id":"30000000-0000-4000-8000-000000000002",
                   "group_id":"30000000-0000-4000-8000-000000000003","user_id":"30000000-0000-4000-8000-000000000004",
                   "status":"GRADED","failure_code":null,"prompt_version":"IELTS@2+tplv3","grade":{
                     "criteria":[{"code":"TA","band":6.0,"strengths":["s"],"improvements":["i"],
                       "knowledge_point_id":"30000000-0000-4000-8000-000000000006",
                       "knowledge_point_judgments":[{"knowledge_point_id":"30000000-0000-4000-8000-000000000006",
                         "code":"KP","name":"Point","judgment":"PASS","excerpt":"quote","reason":"reason"}],
                       "evidence":["quote"],"descriptor":"descriptor","next_band":{"band":7.0,"descriptor":"next"}}],
                     "corrections":[{"excerpt":"goed","suggestion":"went","category":"GRAMMAR","error_code":"TENSE",
                       "error_name":"Tense","fix_hint":"hint","severity":2,
                       "practice_knowledge_point_id":"30000000-0000-4000-8000-000000000007",
                       "practice_knowledge_point_code":"KP7","reason":"reason","certainty":"ERROR",
                       "impedes_meaning":true}],
                     "summary":"summary","overall_band":6.0,
                     "study_points":[{"kind":"AI","criterion_code":"TA","band":6.0,
                       "knowledge_point_id":"30000000-0000-4000-8000-000000000006","code":"KP","name":"Point",
                       "title":"title","reason":"reason","excerpt":"quote",
                       "practice_knowledge_point_id":"30000000-0000-4000-8000-000000000007"}],
                     "judgment_version":"v3","model":"model",
                     "band_limits":[{"reason":"TOO_SHORT","criterion":"TA","cap":5.0,"band_before_limit":6.0,
                       "message":"message"}],
                     "priorities":[{"title":"title","explanation":"why","excerpts":["quote"],"action":"do",
                       "error_codes":["TENSE"]}],
                     "error_examples":[{"error_code":"TENSE","wrong":"wrong","right":"right"}],
                     "task1_checks":{"data_checks":[{"excerpt":"quote","verdict":"WRONG","expected":"5"}],
                       "correct_count":1,"has_overview":true,"overview_accurate":false,"has_personal_opinion":false,
                       "personal_opinion_excerpt":"opinion"},
                     "task2_checks":{"question_parts":[{"part":"part","addressed":"FULL","excerpt":"quote"}],
                       "position":{"required":true,"stated":true,"excerpt":"quote","consistent":false,
                         "conflict_excerpt":"conflict"},
                       "outline":[{"role":"BODY","main_idea":"idea","developed":true,"excerpt":"quote"}]},
                     "task_knowledge_point_judgments":[{"knowledge_point_id":"30000000-0000-4000-8000-000000000006",
                       "code":"KP","name":"Point","judgment":"PASS","excerpt":"quote","reason":"reason"}],
                     "checklist":[{"code":"GREETING","knowledge_point_id":"30000000-0000-4000-8000-000000000006",
                       "judgment":"FAIL","excerpt":"quote","reason":"reason","fix":"fix","required":true}],
                     "rewrite":"rewrite"}}}
                """), json.readTree(body));
        assertEquals(event, json.readValue(body, WritingGradingCompletedV1.class));
    }

    @Test
    void aFailedResultCarriesItsReasonAndNoGrade() throws Exception {
        var event = completed(WritingGradingCompletedV1.FAILED, "DAILY_LIMIT_REACHED", null, null);

        var read = json.readValue(json.writeValueAsBytes(event), WritingGradingCompletedV1.class);

        assertEquals("DAILY_LIMIT_REACHED", read.data().failureCode());
        assertNull(read.data().grade());
        assertEquals(event, read);
    }

    private static WritingGradingCompletedV1 completed(String status, String failure, String version,
                                                       WritingGradeV1 grade) {
        return new WritingGradingCompletedV1(id(9), WritingGradingCompletedV1.EVENT_TYPE,
                Instant.parse("2026-12-24T09:01:00Z"), WritingGradingCompletedV1.SOURCE,
                new WritingGradingCompletedV1.Data(id(1), "assessment", id(2), id(3), id(4), status, failure, version,
                        grade));
    }

    private static UUID id(int suffix) {
        return UUID.fromString("30000000-0000-4000-8000-" + String.format("%012d", suffix));
    }
}
