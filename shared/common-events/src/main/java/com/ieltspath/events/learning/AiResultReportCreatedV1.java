package com.ieltspath.events.learning;

import com.fasterxml.jackson.annotation.JsonFormat;

import java.time.Instant;
import java.util.UUID;

/**
 * A learner sent a report of an AI grading result, so the examiners can be told; see docs/contracts/ai-result-report-v1.md.
 * {@code subjectType} is {@code WRITING_SUBMISSION}, {@code SPEAKING_SUBMISSION}, {@code ASSESSMENT_ESSAY} or {@code PLACEMENT_SPEAKING}; {@code reason}
 * is {@code OFFENSIVE}, {@code WRONG_SCORE}, {@code WRONG_FEEDBACK} or {@code OTHER}. {@code dueAt} is when an examiner
 * should have answered. The learner's note is not carried. The event id is derived from the report, so a repeat is
 * dropped by the outbox and by the consumer. Both times are always ISO-8601 strings.
 */
public record AiResultReportCreatedV1(UUID eventId, UUID reportId, UUID userId, String subjectType, String reason,
                                      @JsonFormat(shape = JsonFormat.Shape.STRING) Instant createdAt,
                                      @JsonFormat(shape = JsonFormat.Shape.STRING) Instant dueAt) {
    public static final String EVENT_TYPE = "AiResultReportCreated.v1";
}
