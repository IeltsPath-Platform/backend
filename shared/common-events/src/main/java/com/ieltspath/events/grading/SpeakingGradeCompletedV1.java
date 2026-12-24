package com.ieltspath.events.grading;

import com.fasterxml.jackson.databind.PropertyNamingStrategies;
import com.fasterxml.jackson.databind.annotation.JsonNaming;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * The end of one Speaking grading, published exactly once per result but possibly delivered more than once: consumers
 * must apply each {@code requestId} once. Every accepted request ends with this event, graded or failed.
 */
@JsonNaming(PropertyNamingStrategies.SnakeCaseStrategy.class)
public record SpeakingGradeCompletedV1(UUID eventId, String eventType, Instant occurredAt, String source, Data data) {
    public static final String EVENT_TYPE = "grading.speaking-completed.v1";
    public static final String SOURCE = "grading-service";
    public static final String GRADED = "GRADED";
    public static final String FAILED = "FAILED";

    /** Nothing was heard in any recording. */
    public static final String NO_SPEECH = "NO_SPEECH";
    /** A recording is not in the bucket any more. */
    public static final String RECORDING_UNAVAILABLE = "RECORDING_UNAVAILABLE";
    /** The speech service or the model is not set up. */
    public static final String NOT_CONFIGURED = "NOT_CONFIGURED";
    /** The speech service did not answer, or not usably. */
    public static final String SPEECH_FAILED = "SPEECH_FAILED";
    public static final String RUBRIC_UNAVAILABLE = "RUBRIC_UNAVAILABLE";
    public static final String TRANSCRIPT_TOO_LONG = "TRANSCRIPT_TOO_LONG";
    /** The model did not answer. */
    public static final String LLM_FAILED = "LLM_FAILED";
    /** The model answered, but no grade could be made of it. */
    public static final String INVALID_RESULT = "INVALID_RESULT";
    /** Anything else. */
    public static final String GRADING_FAILED = "GRADING_FAILED";

    /**
     * {@code requestId} is the event id of the request. {@code grade} is set only when {@code status} is {@code GRADED},
     * {@code failureCode} (one of the codes above) only when it is {@code FAILED}.
     */
    @JsonNaming(PropertyNamingStrategies.SnakeCaseStrategy.class)
    public record Data(UUID requestId, String requester, UUID subjectId, UUID groupId, UUID userId, String status,
                       String failureCode, Grade grade) { }

    /**
     * @param overallBand null when the request did not require one and the answers do not cover a whole test
     * @param criteria    FC, LR, GRA and, when it could be measured, PR
     * @param display     the grade as the learner reads it, passed on to the clients unchanged; its keys keep the names
     *                    the clients use, whatever the naming of this event
     * @param signals     what the learning path may use as evidence; never shown
     */
    @JsonNaming(PropertyNamingStrategies.SnakeCaseStrategy.class)
    public record Grade(BigDecimal overallBand, List<Criterion> criteria, String summary, String rubricCode,
                        int rubricVersion, String promptVersion, String promptChecksum, Map<String, Object> display,
                        Map<String, Object> signals) {
        public Grade {
            criteria = criteria == null ? List.of() : List.copyOf(criteria);
        }
    }

    @JsonNaming(PropertyNamingStrategies.SnakeCaseStrategy.class)
    public record Criterion(String code, BigDecimal band, String comment) { }
}