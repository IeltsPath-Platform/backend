package com.ieltspath.events.assessment;

import java.time.Instant;
import java.util.UUID;

/**
 * Assessment tells the learner, and Access, that a Mentor review was closed because the examiner never graded it and the
 * learner did nothing for 48 hours after being told it was late; see docs/contracts/grading-expiry-v1.md. Access gives the
 * credit back. {@code submissionId} is the learner's essay or Speaking answer the credit was spent for. The event carries no
 * essay text, band or learner name.
 */
public record GradingExpiryV1(UUID eventId, String eventType, Instant occurredAt, UUID learnerId, UUID examinerId,
                              UUID gradingJobId, UUID submissionId, String skill) {
    public static final String EVENT_TYPE = "assessment.grading-expiry.v1";
}
