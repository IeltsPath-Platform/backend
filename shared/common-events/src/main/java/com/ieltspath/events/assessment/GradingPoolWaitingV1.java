package com.ieltspath.events.assessment;

import java.time.Instant;
import java.util.UUID;

/** Counts of open system reviews, without learner, examiner, essay or recording data. */
public record GradingPoolWaitingV1(UUID eventId, String eventType, Instant occurredAt, String periodKey,
                                   long waitingCount, long newCount, long overdueCount) {
    public static final String EVENT_TYPE = "assessment.grading-pool-waiting.v1";
}
