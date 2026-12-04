package com.ieltspath.community.infrastructure.client;

import com.ieltspath.commonresilience.ResilientCall;
import com.ieltspath.community.domain.exception.CommunityUnavailableException;
import com.ieltspath.community.domain.vo.ShareCard;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestClient;

import java.time.Instant;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.test.web.client.ExpectedCount.manyTimes;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.method;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withServerError;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

class LearningShareablesClientTest {
    private final RestClient.Builder builder = RestClient.builder();
    private final MockRestServiceServer server = MockRestServiceServer.bindTo(builder).build();
    private final LearningShareablesClient client = new LearningShareablesClient(
            builder.baseUrl("http://learning.test").build(), ResilientCall.isolatedDefault());

    @Test
    void readsTheLearnersShareablesAndSkipsAnItemInAnUnexpectedShape() {
        UUID learner = UUID.randomUUID();
        server.expect(requestTo("http://learning.test/internal/learning/users/" + learner + "/shareables"))
                .andExpect(method(HttpMethod.GET))
                .andRespond(withSuccess("""
                        {"items":[
                          {"type":"BADGE","code":"STREAK_30","value":30,"achievedAt":"2026-11-30T08:00:00Z"},
                          {"type":"BADGE","code":"COURSE_PASSED","value":null,"achievedAt":"2026-11-29T08:00:00Z"},
                          {"type":"BADGE","code":"bad code","value":1,"achievedAt":"2026-11-29T08:00:00Z"}
                        ]}
                        """, MediaType.APPLICATION_JSON));

        assertThat(client.shareables(learner)).containsExactly(
                new ShareCard("BADGE", "STREAK_30", 30, Instant.parse("2026-11-30T08:00:00Z")),
                new ShareCard("BADGE", "COURSE_PASSED", null, Instant.parse("2026-11-29T08:00:00Z")));
        server.verify();
    }

    @Test
    void learningFailingIsReportedAsUnavailableInVietnamese() {
        UUID learner = UUID.randomUUID();
        server.expect(manyTimes(), requestTo("http://learning.test/internal/learning/users/" + learner + "/shareables"))
                .andRespond(withServerError());

        assertThatThrownBy(() -> client.shareables(learner))
                .isInstanceOf(CommunityUnavailableException.class)
                .hasMessageContaining("Vui lòng thử lại sau");
    }
}
