package com.ieltspath.events.grading;

import com.fasterxml.jackson.databind.PropertyNamingStrategies;
import com.fasterxml.jackson.databind.annotation.JsonNaming;

import java.time.Instant;
import java.util.UUID;

/**
 * The end of one Writing grading, published exactly once per result but possibly delivered more than once: consumers
 * must apply each {@code requestId} once. Every accepted request ends with this event, graded or failed.
 */
@JsonNaming(PropertyNamingStrategies.SnakeCaseStrategy.class)
public record WritingGradingCompletedV1(UUID eventId, String eventType, Instant occurredAt, String source, Data data) {
    public static final String EVENT_TYPE = "grading.writing-completed.v1";
    public static final String SOURCE = "grading-service";
    public static final String GRADED = "GRADED";
    public static final String FAILED = "FAILED";

    /**
     * {@code requestId} is the event id of the request. {@code grade} and {@code promptVersion} are set only when
     * {@code status} is {@code GRADED}, {@code failureCode} only when it is {@code FAILED}.
     */
    @JsonNaming(PropertyNamingStrategies.SnakeCaseStrategy.class)
    public record Data(UUID requestId, String requester, UUID subjectId, UUID groupId, UUID userId, String status,
                       String failureCode, String promptVersion, WritingGradeV1 grade) { }
}
