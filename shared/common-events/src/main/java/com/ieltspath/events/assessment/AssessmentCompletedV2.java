package com.ieltspath.events.assessment;

import com.fasterxml.jackson.annotation.JsonInclude;
import com.fasterxml.jackson.databind.PropertyNamingStrategies;
import com.fasterxml.jackson.databind.annotation.JsonNaming;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

/**
 * Self-contained announcement that one formal result version is final. Consumers must not call back into
 * Assessment or Content to interpret it: correctness, scores and the knowledge-point snapshot travel with it.
 */
@JsonNaming(PropertyNamingStrategies.SnakeCaseStrategy.class)
public record AssessmentCompletedV2(UUID eventId, String eventType, Instant occurredAt, String source, Data data) {
    public static final String EVENT_TYPE = "AssessmentCompleted.v2";
    public static final String SOURCE = "assessment-service";

    /**
     * {@code learningGoalId} is always null: goals no longer scope learning. {@code packageVersionId} is the Content
     * version the attempt was created from. {@code overallBand} is the grader's band, or null when none was recorded.
     * {@code partial} is present, and true, only when a skill could not be graded, so the result has no overall band
     * (a mock exam whose Writing or Speaking the AI could not grade); it was added after v2 shipped and is optional.
     * {@code submittedAt} is when the learner handed the attempt in, which orders attempts however long grading took;
     * it is optional and was added after v2 shipped. {@code packageTitle} is the title of the test the learner took,
     * kept when the attempt started, so a notice can name it; it is optional, added after v2 shipped, and absent for
     * attempts started before titles were kept.
     */
    @JsonNaming(PropertyNamingStrategies.SnakeCaseStrategy.class)
    @JsonInclude(JsonInclude.Include.ALWAYS)
    public record Data(UUID userId, UUID learningGoalId, UUID packageVersionId, UUID attemptId, UUID resultId,
                       int resultVersion, String assessmentType, String status, Instant completedAt, BigDecimal overallBand,
                       List<ItemResult> itemResults, @JsonInclude(JsonInclude.Include.NON_NULL) Boolean partial,
                       @JsonInclude(JsonInclude.Include.NON_NULL) Instant submittedAt,
                       @JsonInclude(JsonInclude.Include.NON_NULL) String packageTitle) {

        /** The v2 shape before {@code package_title} was added. */
        public Data(UUID userId, UUID learningGoalId, UUID packageVersionId, UUID attemptId, UUID resultId,
                    int resultVersion, String assessmentType, String status, Instant completedAt,
                    BigDecimal overallBand, List<ItemResult> itemResults, Boolean partial, Instant submittedAt) {
            this(userId, learningGoalId, packageVersionId, attemptId, resultId, resultVersion, assessmentType, status,
                    completedAt, overallBand, itemResults, partial, submittedAt, null);
        }

        /** The v2 shape before {@code submitted_at} was added. */
        public Data(UUID userId, UUID learningGoalId, UUID packageVersionId, UUID attemptId, UUID resultId,
                    int resultVersion, String assessmentType, String status, Instant completedAt,
                    BigDecimal overallBand, List<ItemResult> itemResults, Boolean partial) {
            this(userId, learningGoalId, packageVersionId, attemptId, resultId, resultVersion, assessmentType, status,
                    completedAt, overallBand, itemResults, partial, null, null);
        }

        public Data(UUID userId, UUID learningGoalId, UUID packageVersionId, UUID attemptId, UUID resultId,
                    int resultVersion, String assessmentType, String status, Instant completedAt,
                    BigDecimal overallBand, List<ItemResult> itemResults) {
            this(userId, learningGoalId, packageVersionId, attemptId, resultId, resultVersion, assessmentType, status,
                    completedAt, overallBand, itemResults, null, null, null);
        }
    }

    /**
     * {@code isCorrect} is null when the item was not graded as right/wrong (for example an essay). {@code durationMs}
     * is the learner's time on the item, or null when none was reported. {@code errorCode} is the error type of a wrong
     * answer that has one, or null. Both were added after v2 shipped and are optional for consumers.
     * {@code essaySentToAi} is present, and true, only for an essay that was sent to AI grading, whether or not it got a
     * grade; it was added after v2 shipped and is optional.
     */
    @JsonNaming(PropertyNamingStrategies.SnakeCaseStrategy.class)
    public record ItemResult(UUID itemResultId, UUID questionVersionId, Boolean isCorrect, BigDecimal score,
                             BigDecimal maxScore, List<KnowledgePointMapping> knowledgePointMappings,
                             Long durationMs, String errorCode,
                             @JsonInclude(JsonInclude.Include.NON_NULL) Boolean essaySentToAi) {

        /** The v2 shape before {@code essay_sent_to_ai} was added. */
        public ItemResult(UUID itemResultId, UUID questionVersionId, Boolean isCorrect, BigDecimal score,
                          BigDecimal maxScore, List<KnowledgePointMapping> knowledgePointMappings,
                          Long durationMs, String errorCode) {
            this(itemResultId, questionVersionId, isCorrect, score, maxScore, knowledgePointMappings, durationMs,
                    errorCode, null);
        }

        public ItemResult(UUID itemResultId, UUID questionVersionId, Boolean isCorrect, BigDecimal score,
                          BigDecimal maxScore, List<KnowledgePointMapping> knowledgePointMappings) {
            this(itemResultId, questionVersionId, isCorrect, score, maxScore, knowledgePointMappings, null, null, null);
        }
    }

    /** Weight is attribution metadata only. Judgment and error type are present only when a grader recorded them. */
    @JsonNaming(PropertyNamingStrategies.SnakeCaseStrategy.class)
    public record KnowledgePointMapping(UUID knowledgePointId, BigDecimal weight, String qualitativeJudgment,
                                        String errorType) {}
}
