package com.ieltspath.events.grading;

/**
 * Exchange and routing keys of AI grading. Any service may ask for a grading; the result goes back under a key that ends
 * with the name of the service that asked, so each requester binds only its own results.
 */
public final class GradingMessaging {
    public static final String EXCHANGE = "grading.events";
    public static final String WRITING_REQUESTED_ROUTING_KEY = WritingGradingRequestedV1.EVENT_TYPE;
    public static final String SPEAKING_REQUESTED_ROUTING_KEY = SpeakingGradeRequestedV1.EVENT_TYPE;

    private GradingMessaging() { }

    /** The key of the results a requester asked for, for example {@code grading.writing-completed.v1.learning}. */
    public static String writingCompletedRoutingKey(String requester) {
        return WritingGradingCompletedV1.EVENT_TYPE + "." + requester;
    }

    /** The key of the Speaking results a requester asked for. */
    public static String speakingCompletedRoutingKey(String requester) {
        return SpeakingGradeCompletedV1.EVENT_TYPE + "." + requester;
    }
}
