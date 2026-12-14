package com.ieltspath.events.assessment;

import com.fasterxml.jackson.annotation.JsonInclude;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

/**
 * Assessment tells Learning what an examiner graded in a standalone Writing review: the band of each criterion and the
 * error codes the examiner recorded, with how often each appeared. A review of a short writing answer has no bands: its
 * {@code criteria} is empty and its {@code checklist} carries the examiner's judgment of every checklist item instead; the
 * field is absent for every other review. The event carries no essay, comment, feedback, excerpt or suggestion, and no
 * examiner identity; Learning reads the essay's own task and source from its stored submission.
 * Written once, in the transaction that stores the review (see docs/contracts/human-review-completed-v1.md).
 */
public record HumanReviewCompletedV1(UUID eventId, String eventType, Instant occurredAt, UUID learnerId,
                                     UUID reviewSubmissionId, UUID sourceSubmissionId, List<Criterion> criteria,
                                     List<ErrorCodeCount> errorCodes,
                                     @JsonInclude(JsonInclude.Include.NON_NULL) List<ChecklistItem> checklist,
                                     @JsonInclude(JsonInclude.Include.NON_NULL) List<ChecklistItem> taskPoints) {
    public static final String EVENT_TYPE = "assessment.human-review-completed.v1";

    public HumanReviewCompletedV1(UUID eventId, String eventType, Instant occurredAt, UUID learnerId,
                                  UUID reviewSubmissionId, UUID sourceSubmissionId, List<Criterion> criteria,
                                  List<ErrorCodeCount> errorCodes, List<ChecklistItem> checklist) {
        this(eventId, eventType, occurredAt, learnerId, reviewSubmissionId, sourceSubmissionId, criteria, errorCodes,
                checklist, null);
    }

    /** The event of a review that has no checklist: the field is left out of the payload. */
    public HumanReviewCompletedV1(UUID eventId, String eventType, Instant occurredAt, UUID learnerId,
                                  UUID reviewSubmissionId, UUID sourceSubmissionId, List<Criterion> criteria,
                                  List<ErrorCodeCount> errorCodes) {
        this(eventId, eventType, occurredAt, learnerId, reviewSubmissionId, sourceSubmissionId, criteria, errorCodes,
                null);
    }

    /** One criterion as the examiner named it ({@code taskResponse}, {@code coherence}, {@code lexical}, {@code grammar}). */
    public record Criterion(String criterion, BigDecimal band) { }

    /** An error code and how many times the examiner marked it; at least 1. */
    public record ErrorCodeCount(String code, int count) { }

    /** The examiner's judgment of one checklist item of a short writing answer: {@code PASS} or {@code FAIL}. */
    public record ChecklistItem(String code, String judgment) { }
}
