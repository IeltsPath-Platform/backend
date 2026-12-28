package com.ieltspath.events.grading;

import com.fasterxml.jackson.databind.PropertyNamingStrategies;
import com.fasterxml.jackson.databind.annotation.JsonNaming;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

/**
 * The recordings of one Speaking test or practice to be graded by the AI. {@code eventId} identifies the grading: sending
 * the same event again never grades the recordings twice, it only makes grading-service send the result again. A new
 * grading of the same recordings needs a new event id.
 */
@JsonNaming(PropertyNamingStrategies.SnakeCaseStrategy.class)
public record SpeakingGradeRequestedV1(UUID eventId, String eventType, Instant occurredAt, String source, Data data) {
    public static final String EVENT_TYPE = "grading.speaking-requested.v1";
    /** The answers cover a whole test; it has an overall band when all three parts were answered. */
    public static final String FULL = "FULL";
    /** The answers cover a part of a test. */
    public static final String PART = "PART";
    /** The learner's Speaking level at a knowledge point: weak enough to come first. */
    public static final String PRIORITY = "PRIORITY";
    /** The learner's Speaking level at a knowledge point: known, but not firmly. */
    public static final String CONSOLIDATE = "CONSOLIDATE";

    /**
     * @param requester           short name of the asking service ({@code learning}, {@code assessment}); it ends the
     *                            routing key of the result
     * @param subjectId           what the requester graded, echoed in the result (a submission or an attempt)
     * @param groupId             what the subject belongs to, echoed in the result (an attempt); may be null
     * @param scope               {@link #FULL} or {@link #PART}
     * @param overallBandRequired true when the requester cannot use a grade without an overall band, whatever parts were
     *                            answered; false leaves the band out unless the whole test was answered
     * @param learner             what the advice may refer to; null when the requester knows nothing of the learner
     * @param errorTypes          the only error codes the grade may name; empty for a grade without error codes
     */
    @JsonNaming(PropertyNamingStrategies.SnakeCaseStrategy.class)
    public record Data(String requester, UUID subjectId, UUID groupId, UUID userId, String scope,
                       boolean overallBandRequired, List<Recording> recordings, Learner learner,
                       List<ErrorType> errorTypes) {
        public Data {
            recordings = recordings == null ? List.of() : List.copyOf(recordings);
            errorTypes = errorTypes == null ? List.of() : List.copyOf(errorTypes);
        }
    }

    /**
     * One answered question. {@code objectKey} names a 16 kHz mono WAV in the shared recordings bucket, under a folder of
     * the learner: {@code <kind>/<user id>/...}.
     */
    @JsonNaming(PropertyNamingStrategies.SnakeCaseStrategy.class)
    public record Recording(int partNo, int questionNo, String question, String objectKey) { }

    /** {@code catalog} holds the knowledge points the advice may name, {@code history} the weak ones of this learner. */
    @JsonNaming(PropertyNamingStrategies.SnakeCaseStrategy.class)
    public record Learner(List<KnowledgePoint> catalog, List<History> history) {
        public Learner {
            catalog = catalog == null ? List.of() : List.copyOf(catalog);
            history = history == null ? List.of() : List.copyOf(history);
        }
    }

    @JsonNaming(PropertyNamingStrategies.SnakeCaseStrategy.class)
    public record KnowledgePoint(UUID id, String code, String canDo) { }

    /**
     * Words only: a mastery figure or an earlier band would pull the new band towards the past.
     *
     * @param source {@code speaking} or {@code from writing}
     * @param level  {@link #PRIORITY} or {@link #CONSOLIDATE}
     * @param trend  {@code improving}, {@code steady} or {@code declining}; null when there are too few answers to tell
     */
    @JsonNaming(PropertyNamingStrategies.SnakeCaseStrategy.class)
    public record History(UUID knowledgePointId, String code, String source, String level, String trend,
                          List<ErrorCount> recentErrors, boolean reviewPending) {
        public History {
            recentErrors = recentErrors == null ? List.of() : List.copyOf(recentErrors);
        }
    }

    @JsonNaming(PropertyNamingStrategies.SnakeCaseStrategy.class)
    public record ErrorCount(String code, int count) { }

    @JsonNaming(PropertyNamingStrategies.SnakeCaseStrategy.class)
    public record ErrorType(String code, String name) { }
}