package com.ieltspath.apigateway.monitoring;

import com.ieltspath.search.*;
import org.springframework.stereotype.Service;
import reactor.core.publisher.Mono;
import java.time.Duration;
import java.time.Instant;
import java.util.*;
import java.util.function.Function;

@Service
public class MonitoringSearchService {
    private final ServiceHealthChecker health;
    private final DeadLetterMetadataClient dlq;
    private final MonitoringSnapshots snapshots;
    private final MonitoringProperties properties;
    private final CursorCodec cursors;
    public MonitoringSearchService(ServiceHealthChecker health,DeadLetterMetadataClient dlq,MonitoringSnapshots snapshots,
                                    MonitoringProperties properties,CursorCodec cursors) {
        this.health=health;this.dlq=dlq;this.snapshots=snapshots;this.properties=properties;this.cursors=cursors;
    }
    @com.fasterxml.jackson.annotation.JsonInclude(com.fasterxml.jackson.annotation.JsonInclude.Include.ALWAYS)
    public record Page<T>(List<T> content,int size,boolean hasMore,String nextCursor,Long totalElements,
                          Instant checkedAt,boolean partial,Map<String,String> unavailableServices,Map<String,Long> messageCounts) {}

    public Mono<Page<ServiceHealth>> services(String principal,SearchRequest raw,String status) {
        SearchRequest request=raw.withSort("NAME_ASC",Set.of("NAME_ASC","STATUS_ASC","INSTANCES_DESC"));
        if(!Set.of("","UP","DOWN","UNKNOWN","OUT_OF_SERVICE").contains(status)) throw invalid();
        String scope=SearchScope.of("system-services",principal,request,Map.of("permission","ADMIN","status",status));
        var keys=cursors.decode(request.cursor(),scope);
        Mono<MonitoringSnapshots.Snapshot> snapshot=keys.isEmpty()?health.checkServices().timeout(Duration.ofSeconds(12))
                .map(result->{
                    Map<String,String> unavailable=new LinkedHashMap<>();
                    for(var service:result.services()) {
                        if(service.status()==HealthStatus.UNKNOWN || service.instances().stream().anyMatch(instance->instance.status()==HealthStatus.UNKNOWN))
                            unavailable.put(service.serviceId(),"Chưa xác định được trạng thái của một hoặc nhiều bản chạy.");
                        // Without the registry the list comes from the gateway's own copy, which may be out of date.
                        if("EUREKA-SERVER".equals(service.serviceId()) && service.status()!=HealthStatus.UP)
                            unavailable.put(service.serviceId(),"Không tải được trạng thái dịch vụ. Danh sách đang hiện có thể đã cũ.");
                    }
                    return new MonitoringSnapshots.Snapshot(UUID.randomUUID().toString(),result.checkedAt(),result.services(),List.of(),unavailable,Map.of());
                })
                .onErrorResume(error->Mono.just(new MonitoringSnapshots.Snapshot(UUID.randomUUID().toString(),Instant.now(),
                        properties.getExpectedServices().stream().map(id->new ServiceHealth(id.toUpperCase(Locale.ROOT),HealthStatus.UNKNOWN,List.of())).toList(),List.of(),
                        Map.of("discovery","Không đọc được trạng thái dịch vụ. Vui lòng thử lại."),Map.of())))
                .flatMap(snapshots::save):load(keys);
        Comparator<ServiceHealth> order=switch(request.sort()) {
            case "STATUS_ASC" -> Comparator.comparing((ServiceHealth row)->row.status().name()).thenComparing(ServiceHealth::serviceId);
            case "INSTANCES_DESC" -> Comparator.comparingInt((ServiceHealth row)->row.instances().size()).reversed().thenComparing(ServiceHealth::serviceId);
            default -> Comparator.comparing(ServiceHealth::serviceId);
        };
        return snapshot.map(data->page(data,data.services().stream().filter(row->status.isEmpty()||row.status().name().equals(status))
                .filter(row->SearchText.fold(row.serviceId()+" "+row.serviceId().replaceFirst("-SERVICE$","").replace('-', ' '))
                        .contains(SearchText.fold(request.q()))).toList(),order,ServiceHealth::serviceId,request,scope,keys));
    }

    public Mono<Page<DeadLetterMetadataClient.QueueMetadata>> queues(String principal,String bearer,String correlation,
                                                                     SearchRequest raw,String service,boolean includeEmpty) {
        SearchRequest request=raw.withSort("MESSAGES_DESC",Set.of("NAME_ASC","MESSAGES_DESC","MESSAGES_ASC"));
        if(!service.isEmpty()&&DeadLetterMetadataClient.OWNERS.stream().noneMatch(owner->owner.key().equals(service))) throw invalid();
        String scope=SearchScope.of("dead-letter-queues",principal,request,Map.of("permission","ADMIN","service",service,"includeEmpty",includeEmpty));
        var keys=cursors.decode(request.cursor(),scope);
        Mono<MonitoringSnapshots.Snapshot> snapshot=keys.isEmpty()?dlq.read(bearer,correlation).map(results->{
            Map<String,String> unavailable=new LinkedHashMap<>();Map<String,Long> counts=new LinkedHashMap<>();
            List<DeadLetterMetadataClient.QueueMetadata> rows=new ArrayList<>();
            for(var result:results) {
                rows.addAll(result.rows());
                if(result.unavailable()!=null) { unavailable.put(result.owner().key(),result.unavailable());counts.put(result.owner().key(),null); }
                else counts.put(result.owner().key(),result.rows().stream().mapToLong(DeadLetterMetadataClient.QueueMetadata::messages).sum());
            }
            return new MonitoringSnapshots.Snapshot(UUID.randomUUID().toString(),Instant.now(),List.of(),rows,unavailable,counts);
        }).flatMap(snapshots::save):load(keys);
        Comparator<DeadLetterMetadataClient.QueueMetadata> order=Comparator.comparing(DeadLetterMetadataClient.QueueMetadata::id);
        if(!request.sort().equals("NAME_ASC")) {
            Comparator<DeadLetterMetadataClient.QueueMetadata> counts=Comparator.comparing(DeadLetterMetadataClient.QueueMetadata::messages,Comparator.nullsLast(Long::compareTo));
            order=(request.sort().equals("MESSAGES_DESC")?counts.reversed():counts).thenComparing(order);
        }
        var comparator=order;
        return snapshot.map(data->{
            var matching=data.queues().stream().filter(row->includeEmpty||row.messages()==null||row.messages()>0)
                    .filter(row->SearchText.fold(String.join(" ",row.service(),row.serviceName(),row.scope(),row.queue(),row.deadLetterQueue()))
                            .contains(SearchText.fold(request.q()))).toList();
            // Owner facets apply q/includeEmpty, omitting only their own service filter.
            Map<String,Long> counts=new LinkedHashMap<>();
            data.messageCounts().forEach((owner,count)->counts.put(owner,data.unavailable().containsKey(owner)?null:
                    matching.stream().filter(row->row.service().equals(owner)).mapToLong(DeadLetterMetadataClient.QueueMetadata::messages).sum()));
            var filtered=new MonitoringSnapshots.Snapshot(data.id(),data.checkedAt(),data.services(),data.queues(),data.unavailable(),counts);
            return page(filtered,matching.stream().filter(row->service.isEmpty()||row.service().equals(service)).toList(),
                    comparator,DeadLetterMetadataClient.QueueMetadata::id,request,scope,keys);
        });
    }
    private Mono<MonitoringSnapshots.Snapshot> load(List<String> keys) {
        if(keys.size()!=2) throw new InvalidSearchException("INVALID_CURSOR","Mốc tải thêm không hợp lệ.");
        return snapshots.get(keys.getFirst());
    }
    private <T> Page<T> page(MonitoringSnapshots.Snapshot snapshot,List<T> matches,Comparator<T> order,Function<T,String> id,
                             SearchRequest request,String scope,List<String> keys) {
        T last=keys.isEmpty()?null:matches.stream().filter(row->id.apply(row).equals(keys.get(1))).findFirst()
                .orElseThrow(()->new InvalidSearchException("INVALID_CURSOR","Mốc tải thêm không hợp lệ."));
        var rows=matches.stream().filter(row->last==null||order.compare(row,last)>0).sorted(order).limit(request.size()+1L).toList();
        boolean partial=!snapshot.unavailable().isEmpty();
        var page=CursorPage.from(rows,request.size(),request.includeTotal()&&!partial?(long)matches.size():null,
                row->cursors.encode(scope,List.of(snapshot.id(),id.apply(row))));
        return new Page<>(page.content(),page.size(),page.hasMore(),page.nextCursor(),page.totalElements(),snapshot.checkedAt(),partial,snapshot.unavailable(),snapshot.messageCounts());
    }
    private static InvalidSearchException invalid() { return new InvalidSearchException("INVALID_FILTER","Bộ lọc giám sát không hợp lệ."); }
}
