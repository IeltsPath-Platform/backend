package com.ieltspath.events.learning;

import com.fasterxml.jackson.annotation.JsonFormat;

import java.time.Instant;
import java.util.UUID;

/**
 * An examiner accepted or dismissed a learner's report of an AI grading result, so the learner can be told; see
 * docs/contracts/ai-result-report-v1.md. {@code subjectType} is {@code WRITING_SUBMISSION}, {@code SPEAKING_SUBMISSION},
 * {@code ASSESSMENT_ESSAY} or {@code PLACEMENT_SPEAKING}; {@code attemptId} is the Assessment attempt of an
 * {@code ASSESSMENT_ESSAY} or the placement attempt of a {@code PLACEMENT_SPEAKING}, and null otherwise.
 * {@code status} is {@code ACCEPTED} or {@code DISMISSED}; {@code fault} is {@code SCORE} or {@code FEEDBACK} when accepted
 * and null when dismissed. {@code refundedPoints} is what was queued for refund, 0 when nothing was charged. The event id
 * is derived from the report, so a repeat is dropped by the outbox and by the consumer.
 *
 * <p>{@code resolutionNote} is the note the examiner wrote for the learner. It is personal data: store it as sent and never
 * log it. {@code resolvedAt} is always an ISO-8601 string, whatever the mapper's date settings.
 */
public record AiResultReportResolvedV1(UUID eventId, UUID reportId, UUID userId, String subjectType, UUID subjectId,
                                       UUID attemptId, String status, String fault, int refundedPoints,
                                       String resolutionNote,
                                       @JsonFormat(shape = JsonFormat.Shape.STRING) Instant resolvedAt) {
    public static final String EVENT_TYPE = "AiResultReportResolved.v1";
}
