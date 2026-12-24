package com.ieltspath.events.grading;

import com.fasterxml.jackson.databind.PropertyNamingStrategies;
import com.fasterxml.jackson.databind.annotation.JsonNaming;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

/**
 * One essay to be graded by the AI. {@code eventId} identifies the grading: sending the same event again never grades the
 * essay twice, it only makes grading-service send the result again. A new grading of the same essay needs a new event id.
 */
@JsonNaming(PropertyNamingStrategies.SnakeCaseStrategy.class)
public record WritingGradingRequestedV1(UUID eventId, String eventType, Instant occurredAt, String source, Data data) {
    public static final String EVENT_TYPE = "grading.writing-requested.v1";
    /** grading-service refuses a longer essay without an answer, so a requester must not send one. */
    public static final int MAX_ESSAY_CHARS = 20_000;

    /**
     * @param requester              short name of the asking service ({@code learning}, {@code assessment}); it ends the
     *                               routing key of the result
     * @param subjectId              what the requester graded, echoed in the result (a submission or an attempt item)
     * @param groupId                what the subject belongs to, echoed in the result (an attempt); may be null
     * @param countsAgainstDailyLimit true when grading-service must count this essay against the learner's daily
     *                               allowance; false when the requester counts it itself, or the learner already paid
     */
    @JsonNaming(PropertyNamingStrategies.SnakeCaseStrategy.class)
    public record Data(String requester, UUID subjectId, UUID groupId, UUID userId, boolean countsAgainstDailyLimit,
                       Prompt prompt, String essayText) { }

    /**
     * What the essay is graded against. {@code task} is TASK_1, TASK_2 or SHORT. {@code chartFacts} is required for
     * TASK_1; {@code maxWords}, {@code format} and {@code checklist} are for SHORT only.
     */
    @JsonNaming(PropertyNamingStrategies.SnakeCaseStrategy.class)
    public record Prompt(UUID questionVersionId, String stem, String task, Integer minWords, Integer maxWords,
                         BigDecimal passBand, String chartFacts, List<UUID> knowledgePointIds, String format,
                         List<ChecklistItem> checklist) {
        public Prompt {
            knowledgePointIds = knowledgePointIds == null ? List.of() : List.copyOf(knowledgePointIds);
            checklist = checklist == null ? List.of() : List.copyOf(checklist);
        }
    }

    /** One thing a short answer must do; {@code knowledgePointId} may be null. */
    @JsonNaming(PropertyNamingStrategies.SnakeCaseStrategy.class)
    public record ChecklistItem(String code, UUID knowledgePointId, String criterion, boolean required) { }
}
