package com.ieltspath.events.learning;

/** Learning publishes events for other services on this exchange; see docs/contracts/ai-result-report-v1.md. */
public final class LearningMessaging {
    public static final String EXCHANGE = "learning.events";
    /** An examiner decided a learner's report of an AI grading result: the learner is told; consumed by Notification. */
    public static final String AI_RESULT_REPORT_RESOLVED_ROUTING_KEY = AiResultReportResolvedV1.EVENT_TYPE;
    /** A learner reported an AI grading result: the examiners are alerted; consumed by Notification. */
    public static final String AI_RESULT_REPORT_CREATED_ROUTING_KEY = AiResultReportCreatedV1.EVENT_TYPE;

    private LearningMessaging() { }
}
