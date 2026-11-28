package com.ieltspath.community.infrastructure.client;

import com.ieltspath.community.application.port.LearnerStatsLookup.LearnerStats;
import com.ieltspath.community.domain.exception.CommunityUnavailableException;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestClient;

import java.math.BigDecimal;
import java.util.LinkedHashSet;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.stream.IntStream;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.test.web.client.ExpectedCount.times;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.jsonPath;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.method;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withServerError;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

class LearningStatsClientTest {
    private final RestClient.Builder builder = RestClient.builder();
    private final MockRestServiceServer server = MockRestServiceServer.bindTo(builder).build();
    private final LearningStatsClient client = new LearningStatsClient(builder.baseUrl("http://learning.test").build());

    @Test
    void asksLearningOnceForTheWholeBatchAndMapsTheAnswerByLearner() {
        UUID first = UUID.randomUUID();
        UUID second = UUID.randomUUID();
        server.expect(requestTo("http://learning.test/internal/learning/streaks"))
                .andExpect(method(HttpMethod.POST))
                .andExpect(jsonPath("$.userIds.length()").value(2))
                .andRespond(withSuccess("{\"streaks\":[{\"userId\":\"" + first + "\",\"currentDays\":7}]}",
                        MediaType.APPLICATION_JSON));

        Map<UUID, LearnerStats> result = client.stats(Set.of(first, second));

        assertThat(result).containsOnly(Map.entry(first, new LearnerStats(7, null)));
        server.verify();
    }

    @Test
    void takesTheTargetBandFromTheSameAnswerIncludingLearnersWithoutAStreak() {
        UUID both = UUID.randomUUID();
        UUID goalOnly = UUID.randomUUID();
        server.expect(requestTo("http://learning.test/internal/learning/streaks"))
                .andRespond(withSuccess("""
                        {"streaks":[{"userId":"%s","currentDays":4}],
                         "targetBands":[{"userId":"%s","targetBand":7.0},{"userId":"%s","targetBand":6.5}]}
                        """.formatted(both, both, goalOnly), MediaType.APPLICATION_JSON));

        Map<UUID, LearnerStats> result = client.stats(Set.of(both, goalOnly));

        assertThat(result.get(both).streakDays()).isEqualTo(4);
        assertThat(result.get(both).targetBand()).isEqualByComparingTo("7.0");
        assertThat(result.get(goalOnly).streakDays()).isZero();
        assertThat(result.get(goalOnly).targetBand()).isEqualByComparingTo(new BigDecimal("6.5"));
        server.verify();
    }

    @Test
    void asksAgainOnlyForEachFurtherHundredLearners() {
        Set<UUID> learners = new LinkedHashSet<>();
        IntStream.range(0, 150).forEach(i -> learners.add(UUID.randomUUID()));
        server.expect(times(2), requestTo("http://learning.test/internal/learning/streaks"))
                .andRespond(withSuccess("{\"streaks\":[],\"targetBands\":[]}", MediaType.APPLICATION_JSON));

        assertThat(client.stats(learners)).isEmpty();
        server.verify();
    }

    @Test
    void doesNotCallLearningForNoLearners() {
        assertThat(client.stats(Set.of())).isEmpty();
        server.verify();
    }

    @Test
    void reportsLearningAsUnavailableWhenItFails() {
        server.expect(times(2), requestTo("http://learning.test/internal/learning/streaks"))
                .andRespond(withServerError());

        assertThatThrownBy(() -> client.stats(Set.of(UUID.randomUUID())))
                .isInstanceOf(CommunityUnavailableException.class);
    }
}
