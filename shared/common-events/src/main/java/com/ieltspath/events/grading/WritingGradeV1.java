package com.ieltspath.events.grading;

import com.fasterxml.jackson.databind.PropertyNamingStrategies;
import com.fasterxml.jackson.databind.annotation.JsonNaming;

import java.math.BigDecimal;
import java.util.List;
import java.util.UUID;

/**
 * The full detail of an AI Writing grade. TASK_1 and TASK_2 carry four criteria and an overall band; SHORT carries a
 * checklist and a rewrite instead, with no criteria and no band. Every excerpt is an exact part of the essay.
 */
@JsonNaming(PropertyNamingStrategies.SnakeCaseStrategy.class)
public record WritingGradeV1(List<Criterion> criteria, List<Correction> corrections, String summary,
                             BigDecimal overallBand, List<StudyPoint> studyPoints, String judgmentVersion, String model,
                             List<BandLimit> bandLimits, List<Priority> priorities, List<ErrorExample> errorExamples,
                             Task1Checks task1Checks, Task2Checks task2Checks,
                             List<KnowledgeJudgment> taskKnowledgePointJudgments, List<ChecklistJudgment> checklist,
                             String rewrite) {

    @JsonNaming(PropertyNamingStrategies.SnakeCaseStrategy.class)
    public record Criterion(String code, BigDecimal band, List<String> strengths, List<String> improvements,
                            UUID knowledgePointId, List<KnowledgeJudgment> knowledgePointJudgments,
                            List<String> evidence, String descriptor, NextBand nextBand) { }

    /** The next band the rubric describes above the one given, and what it asks for. */
    @JsonNaming(PropertyNamingStrategies.SnakeCaseStrategy.class)
    public record NextBand(BigDecimal band, String descriptor) { }

    /** {@code certainty} is ERROR or SUGGESTION; a suggestion is acceptable text with a better wording. */
    @JsonNaming(PropertyNamingStrategies.SnakeCaseStrategy.class)
    public record Correction(String excerpt, String suggestion, String category, String errorCode, String errorName,
                             String fixHint, Integer severity, UUID practiceKnowledgePointId,
                             String practiceKnowledgePointCode, String reason, String certainty,
                             Boolean impedesMeaning) { }

    /** {@code kind} is CRITERION, KNOWLEDGE_POINT or AI. */
    @JsonNaming(PropertyNamingStrategies.SnakeCaseStrategy.class)
    public record StudyPoint(String kind, String criterionCode, BigDecimal band, UUID knowledgePointId, String code,
                             String name, String title, String reason, String excerpt, UUID practiceKnowledgePointId) { }

    /** A rule of the centre that lowered a criterion from {@code bandBeforeLimit} to {@code cap}. */
    @JsonNaming(PropertyNamingStrategies.SnakeCaseStrategy.class)
    public record BandLimit(String reason, String criterion, BigDecimal cap, BigDecimal bandBeforeLimit,
                            String message) { }

    @JsonNaming(PropertyNamingStrategies.SnakeCaseStrategy.class)
    public record Priority(String title, String explanation, List<String> excerpts, String action,
                           List<String> errorCodes) { }

    @JsonNaming(PropertyNamingStrategies.SnakeCaseStrategy.class)
    public record ErrorExample(String errorCode, String wrong, String right) { }

    /** A null flag means the model did not say. */
    @JsonNaming(PropertyNamingStrategies.SnakeCaseStrategy.class)
    public record Task1Checks(List<DataCheck> dataChecks, int correctCount, Boolean hasOverview,
                              Boolean overviewAccurate, Boolean hasPersonalOpinion, String personalOpinionExcerpt) { }

    /** {@code verdict} is CORRECT, WRONG or UNVERIFIABLE. */
    @JsonNaming(PropertyNamingStrategies.SnakeCaseStrategy.class)
    public record DataCheck(String excerpt, String verdict, String expected) { }

    @JsonNaming(PropertyNamingStrategies.SnakeCaseStrategy.class)
    public record Task2Checks(List<QuestionPart> questionParts, Position position, List<OutlineItem> outline) { }

    /** {@code addressed} is FULL, PARTIAL or NONE. */
    @JsonNaming(PropertyNamingStrategies.SnakeCaseStrategy.class)
    public record QuestionPart(String part, String addressed, String excerpt) { }

    @JsonNaming(PropertyNamingStrategies.SnakeCaseStrategy.class)
    public record Position(boolean required, boolean stated, String excerpt, Boolean consistent,
                           String conflictExcerpt) { }

    /** {@code role} is INTRODUCTION, BODY or CONCLUSION. */
    @JsonNaming(PropertyNamingStrategies.SnakeCaseStrategy.class)
    public record OutlineItem(String role, String mainIdea, boolean developed, String excerpt) { }

    /** {@code judgment} is PASS, FAIL or NOT_ASSESSED. */
    @JsonNaming(PropertyNamingStrategies.SnakeCaseStrategy.class)
    public record KnowledgeJudgment(UUID knowledgePointId, String code, String name, String judgment, String excerpt,
                                    String reason) { }

    /** {@code judgment} is PASS, FAIL or NOT_ASSESSED. */
    @JsonNaming(PropertyNamingStrategies.SnakeCaseStrategy.class)
    public record ChecklistJudgment(String code, UUID knowledgePointId, String judgment, String excerpt, String reason,
                                    String fix, boolean required) { }
}
