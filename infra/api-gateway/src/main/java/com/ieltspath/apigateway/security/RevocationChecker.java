package com.ieltspath.apigateway.security;

import com.ieltspath.commonsecurity.revocation.RevocationKeys;
import io.micrometer.core.instrument.MeterRegistry;
import lombok.RequiredArgsConstructor;
import org.springframework.data.redis.core.ReactiveStringRedisTemplate;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.stereotype.Component;
import reactor.core.publisher.Mono;

import java.time.Duration;
import java.util.List;

/**
 * Asks Redis whether the session of a token, or the whole account, was revoked after the token was issued. User Service
 * writes the keys (see {@link RevocationKeys}); when Redis does not answer in time the request is let through and the
 * miss is counted, because an access token is short-lived and refusing every request while Redis is down would be worse.
 */
@Component
@RequiredArgsConstructor
public class RevocationChecker {
    private final ReactiveStringRedisTemplate redis;
    private final MeterRegistry meters;

    public Mono<Boolean> isRevoked(Jwt jwt) {
        String sessionId = jwt.getClaimAsString("sid");
        String userId = jwt.getSubject();
        if (sessionId == null || jwt.getId() == null || jwt.getIssuedAt() == null || userId == null) {
            return Mono.just(false);
        }
        return redis.opsForValue().multiGet(List.of(RevocationKeys.session(sessionId), RevocationKeys.user(userId)))
                .timeout(Duration.ofMillis(100))
                .map(values -> values != null && values.size() == 2
                        && (values.get(0) != null
                        || (values.get(1) != null && jwt.getIssuedAt().getEpochSecond()
                        < Long.parseLong(values.get(1)))))
                .doOnError(error -> meters.counter("gateway.auth.revocation.errors").increment());
    }
}
