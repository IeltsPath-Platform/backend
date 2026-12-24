package com.ieltspath.events;

import com.ieltspath.events.assessment.AssessmentMessaging;
import com.ieltspath.events.community.CommunityEventTypes;
import com.ieltspath.events.community.CommunityMessaging;
import com.ieltspath.events.messaging.MessageHeaders;
import com.ieltspath.events.points.PointsGrantMessaging;
import org.junit.jupiter.api.Test;
import java.util.List;
import java.util.Set;
import static org.junit.jupiter.api.Assertions.assertEquals;

class EventNamesContractTest {
    @Test
    void preservesTheNamesAndRetryPolicyUsedByProducersAndConsumers() {
        assertEquals("learning.points", PointsGrantMessaging.EXCHANGE);
        assertEquals("points.grant.requested", PointsGrantMessaging.REQUESTED_ROUTING_KEY);
        assertEquals("points.grant.settled", PointsGrantMessaging.SETTLED_ROUTING_KEY);
        assertEquals("assessment.events", AssessmentMessaging.EXCHANGE);
        assertEquals("assessment.completed.v2", AssessmentMessaging.COMPLETED_ROUTING_KEY);
        assertEquals("SpeakingGradingRequested.v1", AssessmentMessaging.SPEAKING_GRADING_REQUESTED_ROUTING_KEY);
        assertEquals("SpeakingGradingCompleted.v1", AssessmentMessaging.SPEAKING_GRADING_COMPLETED_ROUTING_KEY);
        assertEquals("assessment.grading-overdue.v1", AssessmentMessaging.GRADING_OVERDUE_ROUTING_KEY);
        assertEquals("assessment.grading-overdue.v1", com.ieltspath.events.assessment.GradingOverdueV1.EVENT_TYPE);
        assertEquals("assessment.grading-expiry.v1", AssessmentMessaging.GRADING_EXPIRY_ROUTING_KEY);
        assertEquals("assessment.grading-expiry.v1", com.ieltspath.events.assessment.GradingExpiryV1.EVENT_TYPE);
        assertEquals("assessment.grading-due-soon.v1", AssessmentMessaging.GRADING_DUE_SOON_ROUTING_KEY);
        assertEquals("assessment.grading-due-soon.v1", com.ieltspath.events.assessment.GradingDueSoonV1.EVENT_TYPE);
        assertEquals("assessment.grading-requested.v1", AssessmentMessaging.GRADING_REQUESTED_ROUTING_KEY);
        assertEquals("assessment.grading-requested.v1", com.ieltspath.events.assessment.GradingRequestedV1.EVENT_TYPE);
        assertEquals("assessment.grading-completed.v1", AssessmentMessaging.GRADING_COMPLETED_ROUTING_KEY);
        assertEquals("assessment.grading-completed.v1", com.ieltspath.events.assessment.GradingCompletedV1.EVENT_TYPE);
        assertEquals("learning.events", com.ieltspath.events.learning.LearningMessaging.EXCHANGE);
        assertEquals("AiResultReportResolved.v1",
                com.ieltspath.events.learning.LearningMessaging.AI_RESULT_REPORT_RESOLVED_ROUTING_KEY);
        assertEquals("grading.events", com.ieltspath.events.grading.GradingMessaging.EXCHANGE);
        assertEquals("grading.writing-requested.v1",
                com.ieltspath.events.grading.GradingMessaging.WRITING_REQUESTED_ROUTING_KEY);
        assertEquals("grading.writing-completed.v1.learning",
                com.ieltspath.events.grading.GradingMessaging.writingCompletedRoutingKey("learning"));
        assertEquals("community.events", CommunityMessaging.EXCHANGE);
        assertEquals("user.events", com.ieltspath.events.user.UserMessaging.EXCHANGE);
        assertEquals("user.deleted.v1", com.ieltspath.events.user.UserMessaging.USER_DELETED_ROUTING_KEY);
        assertEquals("user.deleted.v1", com.ieltspath.events.user.UserDeletedV1.EVENT_TYPE);
        assertEquals("x-retry-count", MessageHeaders.RETRY_COUNT);
        assertEquals(30_000L, PointsGrantMessaging.RETRY_DELAY_MS);
        assertEquals(5, PointsGrantMessaging.MAX_RETRIES);
        assertEquals(List.of("community.post-commented.v1", "community.comment-replied.v1",
                "community.comment-mentioned.v1", "community.post-reacted.v1", "community.user-followed.v1"),
                CommunityEventTypes.ORDERED);
        assertEquals(Set.copyOf(CommunityEventTypes.ORDERED), CommunityEventTypes.ALL);
    }
}
