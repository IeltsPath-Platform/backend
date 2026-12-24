package com.ieltspath.apigateway.monitoring;

import com.ieltspath.commonresilience.*;
import org.springframework.cloud.client.discovery.ReactiveDiscoveryClient;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;
import reactor.core.scheduler.Scheduler;
import reactor.core.scheduler.Schedulers;
import jakarta.annotation.PreDestroy;
import java.time.Duration;
import java.util.*;

/** Technical queue metadata only; replay and the bounded message peek stay with each owner. */
@Component
public class DeadLetterMetadataClient {
    public record Owner(String key,String name,String scope,String path) {}
    public static final List<Owner> OWNERS=List.of(
            new Owner("access","Access","Gói, điểm","/api/access/admin/dead-letters"),
            new Owner("assessment","Assessment","Thi và chấm bài","/api/assessments/admin/dead-letters"),
            new Owner("learning","Learning","Học và chấm bài","/api/learning/admin/dead-letters"),
            new Owner("grading","Grading","Chấm bài bằng AI","/api/grading/admin/dead-letters"),
            new Owner("notification","Notification","Thông báo, email","/api/notifications/admin/dead-letters"),
            new Owner("content","Content","Xóa tài khoản","/api/content/admin/dead-letters"),
            new Owner("library","Library","Xóa tài khoản","/api/library/admin/dead-letters"),
            new Owner("community","Community","Xóa tài khoản","/api/community/admin/dead-letters"),
            new Owner("game","Game","Xóa tài khoản","/api/games/admin/dead-letters"));
    public record QueueCount(String deadLetterQueue,String queue,Long messages) {}
    public record QueueMetadata(String id,String service,String serviceName,String scope,String deadLetterQueue,String queue,Long messages) {}
    public record Result(Owner owner,List<QueueMetadata> rows,String unavailable) {}
    private final ReactiveDiscoveryClient discovery;
    private final RestClient client;
    private final ResilientCall resilient;
    // A shared per-instance bound also limits overlapping administrator requests.
    private final Scheduler io=Schedulers.newBoundedElastic(4,32,"monitoring-dlq");
    public DeadLetterMetadataClient(ReactiveDiscoveryClient discovery,ResilientCall resilient) {
        this.discovery=discovery;this.resilient=resilient;
        this.client=RestClient.builder().requestFactory(DownstreamRequestFactory.create(Duration.ofSeconds(3))).build();
    }
    @PreDestroy public void close() { io.dispose(); }
    public Mono<List<Result>> read(String bearer,String correlation) {
        return Flux.fromIterable(OWNERS).flatMap(owner->read(owner,bearer,correlation),4).collectList();
    }
    private Mono<Result> read(Owner owner,String bearer,String correlation) {
        return discovery.getInstances(owner.key()+"-service").next().timeout(Duration.ofSeconds(2))
                .switchIfEmpty(Mono.error(new IllegalStateException("service unavailable")))
                .flatMap(instance->Mono.fromCallable(()->resilient.call(owner.key(),CallKind.READ,()-> {
                    QueueCount[] counts=client.get().uri(instance.getUri().resolve(owner.path()))
                            .header("Authorization",bearer).header("X-Correlation-Id",correlation).retrieve().body(QueueCount[].class);
                    if(counts==null||counts.length>100) throw new IllegalStateException("invalid queue metadata");
                    var seen=new HashSet<String>();
                    List<QueueMetadata> rows=new ArrayList<>();
                    for(var row:counts) {
                        if(row==null||row.deadLetterQueue()==null||row.queue()==null||row.messages()==null||row.messages()<0||!seen.add(row.deadLetterQueue()))
                            throw new IllegalStateException("invalid queue metadata");
                        rows.add(new QueueMetadata(owner.key()+":"+row.deadLetterQueue(),owner.key(),owner.name(),owner.scope(),row.deadLetterQueue(),row.queue(),row.messages()));
                    }
                    return new Result(owner,List.copyOf(rows),null);
                })).subscribeOn(io)).timeout(Duration.ofSeconds(9))
                .onErrorReturn(new Result(owner,List.of(),"Không đọc được hàng đợi của dịch vụ. Vui lòng thử lại."));
    }
}
