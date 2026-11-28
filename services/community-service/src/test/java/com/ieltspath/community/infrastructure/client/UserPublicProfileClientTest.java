package com.ieltspath.community.infrastructure.client;

import com.ieltspath.community.application.port.LearnerStatsLookup;
import com.ieltspath.community.application.port.LearnerStatsLookup.LearnerStats;
import com.ieltspath.community.application.result.PublicProfile;
import com.ieltspath.community.domain.exception.CommunityUnavailableException;
import com.ieltspath.community.infrastructure.persistence.JdbcDeletedUserStore;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestClient;

import java.math.BigDecimal;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicInteger;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

/**
 * Public profiles come from User; the streak and target band beside each one come from Learning, one call for the
 * whole batch.
 */
class UserPublicProfileClientTest {
    private final UUID first = UUID.randomUUID();
    private final UUID second = UUID.randomUUID();
    private final RestClient.Builder builder = RestClient.builder();
    private final MockRestServiceServer user = MockRestServiceServer.bindTo(builder).build();
    private final AtomicInteger learningCalls = new AtomicInteger();

    private UserPublicProfileClient clientWith(LearnerStatsLookup learning) {
        return new UserPublicProfileClient(builder.baseUrl("http://user.test").build(), learning);
    }

    private void userAnswersWithProfilesOfBoth(String path) {
        user.expect(requestTo("http://user.test" + path)).andRespond(withSuccess("""
                {"profiles":[{"id":"%s","displayName":"An","streak":99,"targetBand":9.0},{"id":"%s","displayName":"Binh"}]}
                """.formatted(first, second), MediaType.APPLICATION_JSON));
    }

    @Test
    void takesTheStreakFromLearningAndIgnoresAnyStreakUserStillSends() {
        userAnswersWithProfilesOfBoth("/internal/users/public-profiles");
        var client = clientWith(ids -> {
            learningCalls.incrementAndGet();
            return Map.of(first, new LearnerStats(4, null), second, new LearnerStats(11, null));
        });

        Map<UUID, PublicProfile> result = client.findProfiles(Set.of(first, second));

        assertThat(result.get(first).streak()).isEqualTo(4);
        assertThat(result.get(second).streak()).isEqualTo(11);
        assertThat(learningCalls).hasValue(1);
    }

    @Test
    void takesTheTargetBandFromLearningAndIgnoresAnyTargetBandUserSends() {
        userAnswersWithProfilesOfBoth("/internal/users/public-profiles");
        var client = clientWith(ids -> {
            learningCalls.incrementAndGet();
            return Map.of(first, new LearnerStats(2, new BigDecimal("6.5")), second, new LearnerStats(0, new BigDecimal("7.0")));
        });

        Map<UUID, PublicProfile> result = client.findProfiles(Set.of(first, second));

        assertThat(result.get(first).targetBand()).isEqualByComparingTo("6.5");
        assertThat(result.get(second).targetBand()).isEqualByComparingTo("7.0");
        assertThat(learningCalls).hasValue(1);
    }

    @Test
    void aLearnerLearningKnowsNothingAboutShowsZeroStreakAndNoTargetBand() {
        userAnswersWithProfilesOfBoth("/internal/users/public-profiles");
        var client = clientWith(ids -> Map.of(first, new LearnerStats(3, new BigDecimal("6.0"))));

        PublicProfile unknown = client.findProfiles(Set.of(first, second)).get(second);

        assertThat(unknown.streak()).isZero();
        assertThat(unknown.targetBand()).isNull();
    }

    @Test
    void keepsTheProfilesAndHidesTheStreakAndTargetBandWhenLearningIsUnavailable() {
        userAnswersWithProfilesOfBoth("/internal/users/public-profiles");
        LearnerStatsLookup down = ids -> { throw new CommunityUnavailableException("down"); };

        Map<UUID, PublicProfile> result = clientWith(down).findProfiles(Set.of(first, second));

        assertThat(result).containsOnlyKeys(first, second);
        assertThat(result.get(first).displayName()).isEqualTo("An");
        assertThat(result.get(first).streak()).isNull();
        assertThat(result.get(second).streak()).isNull();
        assertThat(result.get(first).targetBand()).isNull();
        assertThat(result.get(second).targetBand()).isNull();
    }

    @Test
    void asksLearningOnlyAboutProfilesUserShowsToTheViewer() {
        // User leaves out a profile the viewer may not see, so Learning is not asked about that learner either.
        user.expect(requestTo("http://user.test/internal/users/public-profiles")).andRespond(withSuccess(
                "{\"profiles\":[{\"id\":\"%s\",\"displayName\":\"An\"}]}".formatted(first), MediaType.APPLICATION_JSON));
        Set<UUID> asked = new HashSet<>();
        var client = clientWith(ids -> {
            asked.addAll(ids);
            return Map.of(first, new LearnerStats(1, new BigDecimal("5.5")), second, new LearnerStats(9, new BigDecimal("8.0")));
        });

        Map<UUID, PublicProfile> result = client.findProfiles(Set.of(first, second));

        assertThat(asked).containsOnly(first);
        assertThat(result).containsOnlyKeys(first);
    }

    @Test
    void aDeletedAuthorCarriesNoStreakOrTargetBand() {
        UUID deleted = JdbcDeletedUserStore.DELETED_AUTHOR_ID;
        var client = clientWith(ids -> { learningCalls.incrementAndGet(); return Map.of(); });

        PublicProfile profile = client.findProfiles(Set.of(deleted)).get(deleted);

        assertThat(profile.streak()).isNull();
        assertThat(profile.targetBand()).isNull();
        assertThat(learningCalls).hasValue(0);
    }

    @Test
    void searchResultsGetTheirStreakAndTargetBandFromLearningToo() {
        user.expect(requestTo("http://user.test/internal/users/public-profiles/search?q=an&limit=5"))
                .andRespond(withSuccess("{\"profiles\":[{\"id\":\"%s\",\"displayName\":\"An\"}]}".formatted(first),
                        MediaType.APPLICATION_JSON));
        var client = clientWith(ids -> Map.of(first, new LearnerStats(8, new BigDecimal("7.5"))));

        List<PublicProfile> result = client.searchProfiles(UUID.randomUUID(), "an", 5);

        assertThat(result).singleElement().satisfies(profile -> {
            assertThat(profile.streak()).isEqualTo(8);
            assertThat(profile.targetBand()).isEqualByComparingTo("7.5");
        });
    }

    @Test
    void doesNotAskLearningWhenThereAreNoProfiles() {
        user.expect(requestTo("http://user.test/internal/users/public-profiles/search?q=zz&limit=5"))
                .andRespond(withSuccess("{\"profiles\":[]}", MediaType.APPLICATION_JSON));
        var client = clientWith(ids -> { learningCalls.incrementAndGet(); return Map.of(); });

        assertThat(client.searchProfiles(UUID.randomUUID(), "zz", 5)).isEmpty();
        assertThat(learningCalls).hasValue(0);
    }
}
