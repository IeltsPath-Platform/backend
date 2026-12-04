package com.ieltspath.community.infrastructure.client;

import com.ieltspath.community.application.port.ShareableLookup;
import com.ieltspath.community.domain.exception.CommunityException;
import com.ieltspath.community.domain.exception.CommunityUnavailableException;
import com.ieltspath.community.domain.vo.ShareCard;
import com.ieltspath.commonresilience.CallKind;
import com.ieltspath.commonresilience.DownstreamUnavailableException;
import com.ieltspath.commonresilience.ResilientCall;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;

import java.time.Instant;
import java.util.List;
import java.util.Objects;
import java.util.UUID;

/** Asks the Learning Service which achievements a learner may share, forwarding the caller's bearer. */
@Component
public class LearningShareablesClient implements ShareableLookup {
    private static final Logger LOG = LoggerFactory.getLogger(LearningShareablesClient.class);
    private static final String UNAVAILABLE = "Chưa chia sẻ được lúc này vì không kiểm tra được thành tích. Vui lòng thử lại sau.";

    private final RestClient client;
    private final ResilientCall resilientCall;

    @Autowired
    public LearningShareablesClient(RestClient.Builder builder,
            @Value("${community.learning-service.base-url:http://localhost:8086}") String baseUrl,
            ResilientCall resilientCall) {
        var factory = new SimpleClientHttpRequestFactory();
        factory.setConnectTimeout(2000);
        factory.setReadTimeout(3000);
        client = builder.baseUrl(baseUrl).requestFactory(factory).build();
        this.resilientCall = resilientCall;
    }

    LearningShareablesClient(RestClient client, ResilientCall resilientCall) {
        this.client = client;
        this.resilientCall = resilientCall;
    }

    @Override
    public List<ShareCard> shareables(UUID userId) {
        Answer answer;
        try {
            answer = resilientCall.call("learning", CallKind.READ, () -> client.get()
                    .uri("/internal/learning/users/{userId}/shareables", userId)
                    .headers(ForwardedRequestHeaders::copy)
                    .retrieve().body(Answer.class));
        } catch (DownstreamUnavailableException | RestClientException exception) {
            throw new CommunityUnavailableException(UNAVAILABLE);
        }
        if (answer == null || answer.items() == null) return List.of();
        return answer.items().stream().map(LearningShareablesClient::card).filter(Objects::nonNull).toList();
    }

    /** An item Learning sends in a shape this service cannot store is skipped, so one bad row does not block sharing. */
    private static ShareCard card(Item item) {
        try {
            return new ShareCard(item.type(), item.code(), item.value(), item.achievedAt());
        } catch (CommunityException invalid) {
            LOG.warn("Skipping a shareable Learning sent in an unexpected shape type={} code={}", item.type(), item.code());
            return null;
        }
    }

    record Answer(List<Item> items) {}

    record Item(String type, String code, Integer value, Instant achievedAt) {}
}
