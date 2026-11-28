package com.ieltspath.community.infrastructure.client;

import com.ieltspath.community.application.port.LearnerStatsLookup;
import com.ieltspath.community.domain.exception.CommunityUnavailableException;
import com.ieltspath.commonresilience.CallKind;
import com.ieltspath.commonresilience.DownstreamUnavailableException;
import com.ieltspath.commonresilience.ResilientCall;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/** Reads learners' streaks and target bands from the Learning Service, at most one call per hundred learners. */
@Component
public class LearningStatsClient implements LearnerStatsLookup {
    /** The most learners Learning answers for in one call. */
    private static final int BATCH = 100;

    private final RestClient client;
    private final ResilientCall resilientCall;

    @Autowired
    public LearningStatsClient(RestClient.Builder builder,
            @Value("${community.learning-service.base-url:http://localhost:8086}") String baseUrl,
            ResilientCall resilientCall) {
        var factory = new SimpleClientHttpRequestFactory();
        factory.setConnectTimeout(2000);
        factory.setReadTimeout(3000);
        client = builder.baseUrl(baseUrl).requestFactory(factory).build();
        this.resilientCall = resilientCall;
    }

    LearningStatsClient(RestClient client) {
        this(client, defaultResilientCall());
    }

    LearningStatsClient(RestClient client, ResilientCall resilientCall) {
        this.client = client;
        this.resilientCall = resilientCall;
    }

    @Override
    public Map<UUID, LearnerStats> stats(Set<UUID> userIds) {
        Map<UUID, Integer> streaks = new HashMap<>();
        Map<UUID, BigDecimal> targetBands = new HashMap<>();
        List<UUID> ids = new ArrayList<>(userIds);
        for (int from = 0; from < ids.size(); from += BATCH) {
            List<UUID> batch = ids.subList(from, Math.min(from + BATCH, ids.size()));
            try {
                var response = resilientCall.call("learning", CallKind.READ, () -> client.post()
                        .uri("/internal/learning/streaks")
                        .headers(ForwardedRequestHeaders::copy).body(Map.of("userIds", batch))
                        .retrieve().body(Answer.class));
                if (response != null && response.streaks() != null) {
                    response.streaks().forEach(item -> streaks.put(item.userId(), item.currentDays()));
                }
                if (response != null && response.targetBands() != null) {
                    response.targetBands().forEach(item -> targetBands.put(item.userId(), item.targetBand()));
                }
            } catch (DownstreamUnavailableException exception) {
                throw new CommunityUnavailableException("Thông tin học tập tạm thời không tải được. Vui lòng thử lại sau.");
            } catch (RestClientException exception) {
                throw new CommunityUnavailableException("Thông tin học tập tạm thời không tải được. Vui lòng thử lại sau.");
            }
        }
        Map<UUID, LearnerStats> result = new HashMap<>();
        streaks.forEach((id, days) -> result.put(id, new LearnerStats(days, targetBands.get(id))));
        targetBands.forEach((id, band) -> result.putIfAbsent(id, new LearnerStats(0, band)));
        return result;
    }

    record Answer(List<StreakItem> streaks, List<TargetBandItem> targetBands) {}

    record StreakItem(UUID userId, int currentDays) {}

    record TargetBandItem(UUID userId, BigDecimal targetBand) {}

    private static ResilientCall defaultResilientCall() {
        return ResilientCall.isolatedDefault();
    }
}
