package com.ieltspath.apigateway.monitoring;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.ieltspath.search.InvalidSearchException;
import org.springframework.data.redis.core.ReactiveStringRedisTemplate;
import org.springframework.stereotype.Component;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.http.HttpStatus;
import reactor.core.publisher.Mono;
import java.time.Duration;
import java.time.Instant;
import java.util.*;

@Component
public class MonitoringSnapshots {
    public record Snapshot(String id,Instant checkedAt,List<ServiceHealth> services,
                           List<DeadLetterMetadataClient.QueueMetadata> queues,Map<String,String> unavailable,
                           Map<String,Long> messageCounts) {}
    private final ReactiveStringRedisTemplate redis;
    private final ObjectMapper json;
    public MonitoringSnapshots(ReactiveStringRedisTemplate redis,ObjectMapper json) { this.redis=redis;this.json=json; }
    public Mono<Snapshot> save(Snapshot snapshot) {
        return Mono.fromCallable(()->json.writeValueAsString(snapshot))
                .flatMap(body->redis.opsForValue().set("monitoring:search:v1:"+snapshot.id(),body,Duration.ofSeconds(60)))
                .flatMap(saved->Boolean.TRUE.equals(saved)?Mono.just(snapshot):Mono.error(unavailable()))
                .onErrorMap(error->unavailable());
    }
    public Mono<Snapshot> get(String id) {
        return redis.opsForValue().get("monitoring:search:v1:"+id)
                .onErrorMap(error->unavailable())
                .switchIfEmpty(Mono.error(new InvalidSearchException("CURSOR_EXPIRED","Bản chụp đã hết hạn. Vui lòng tải lại danh sách.")))
                .flatMap(body->Mono.fromCallable(()->json.readValue(body,Snapshot.class)));
    }
    private static ResponseStatusException unavailable() {
        return new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE,"Chưa lưu được bản chụp giám sát. Vui lòng thử lại sau.");
    }
}
