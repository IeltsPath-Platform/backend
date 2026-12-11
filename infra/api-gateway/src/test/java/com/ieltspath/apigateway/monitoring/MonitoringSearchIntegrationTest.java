package com.ieltspath.apigateway.monitoring;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.ieltspath.search.*;
import org.junit.jupiter.api.*;
import org.springframework.data.redis.connection.lettuce.LettuceConnectionFactory;
import org.springframework.data.redis.core.ReactiveStringRedisTemplate;
import org.testcontainers.containers.GenericContainer;
import org.testcontainers.junit.jupiter.*;
import reactor.core.publisher.Mono;
import java.time.*;
import java.util.*;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

@Testcontainers(disabledWithoutDocker=true)
class MonitoringSearchIntegrationTest {
    @Container static final GenericContainer<?> REDIS=new GenericContainer<>("redis:7-alpine").withExposedPorts(6379);
    static LettuceConnectionFactory factory;static ReactiveStringRedisTemplate redis;static MonitoringSnapshots snapshots;
    static final String SECRET=UUID.randomUUID().toString();
    final ServiceHealthChecker health=mock(ServiceHealthChecker.class);
    final DeadLetterMetadataClient dlq=mock(DeadLetterMetadataClient.class);
    MonitoringSearchService search;
    @BeforeAll static void setup() {
        factory=new LettuceConnectionFactory(REDIS.getHost(),REDIS.getMappedPort(6379));factory.afterPropertiesSet();factory.start();
        redis=new ReactiveStringRedisTemplate(factory);snapshots=new MonitoringSnapshots(redis,new ObjectMapper().findAndRegisterModules());
    }
    @AfterAll static void close() { factory.destroy(); }
    @BeforeEach void service() { search=new MonitoringSearchService(health,dlq,snapshots,new MonitoringProperties(),CursorCodec.fromSecret(SECRET,"gateway")); }
    SearchRequest request(String q,String cursor,String sort) { return new SearchRequest(q,1,cursor,cursor==null,sort); }
    DeadLetterMetadataClient.Result queues(String owner,long... counts) {
        var service=DeadLetterMetadataClient.OWNERS.stream().filter(it->it.key().equals(owner)).findFirst().orElseThrow();
        var rows=new ArrayList<DeadLetterMetadataClient.QueueMetadata>();
        for(int i=0;i<counts.length;i++) rows.add(new DeadLetterMetadataClient.QueueMetadata(owner+":"+i,owner,service.name(),service.scope(),"dead-"+i,"queue-"+i,counts[i]));
        return new DeadLetterMetadataClient.Result(service,rows,null);
    }
    @Test void countSortAndCursorRemainStableAcrossGatewayInstances() {
        when(dlq.read(anyString(),anyString())).thenReturn(Mono.just(List.of(queues("assessment",2,12),queues("access",7))));
        var first=search.queues("admin","Bearer token","correlation",request("",null,"MESSAGES_DESC"),"",true).block();
        assertEquals("assessment:1",first.content().getFirst().id());assertEquals(3,first.totalElements());assertTrue(first.hasMore());
        var secondInstance=new MonitoringSearchService(health,dlq,new MonitoringSnapshots(redis,new ObjectMapper().findAndRegisterModules()),new MonitoringProperties(),CursorCodec.fromSecret(SECRET,"gateway"));
        when(dlq.read(anyString(),anyString())).thenReturn(Mono.error(new IllegalStateException("must not refresh")));
        var second=secondInstance.queues("admin","Bearer token","correlation",request("",first.nextCursor(),"MESSAGES_DESC"),"",true).block();
        assertEquals("access:0",second.content().getFirst().id());assertEquals(first.checkedAt(),second.checkedAt());assertNull(second.totalElements());
        var third=secondInstance.queues("admin","Bearer token","correlation",request("",second.nextCursor(),"MESSAGES_DESC"),"",true).block();
        assertEquals("assessment:0",third.content().getFirst().id());assertFalse(third.hasMore());verify(dlq,times(1)).read(anyString(),anyString());
        assertThrows(InvalidSearchException.class,()->search.queues("other","token","c",request("",first.nextCursor(),"MESSAGES_DESC"),"",true));
    }
    @Test void failuresRemainExplicitAndNeverBecomeZeroMessageCounts() {
        var failed=new DeadLetterMetadataClient.Result(DeadLetterMetadataClient.OWNERS.getFirst(),List.of(),"Không đọc được dịch vụ.");
        when(dlq.read(anyString(),anyString())).thenReturn(Mono.just(List.of(failed,queues("assessment",4,0))));
        var page=search.queues("admin","token","c",request("",null,"MESSAGES_DESC"),"",false).block();
        assertTrue(page.partial());assertNull(page.totalElements());assertNull(page.messageCounts().get("access"));
        assertEquals(4,page.messageCounts().get("assessment"));assertTrue(page.unavailableServices().containsKey("access"));assertFalse(page.hasMore());
    }
    @Test void filtersAndAccentFoldApplyBeforeMetadataPaging() {
        when(dlq.read(anyString(),anyString())).thenReturn(Mono.just(List.of(queues("assessment",3,8),queues("learning",5))));
        var page=search.queues("admin","token","c",request("thi va cham bai",null,"MESSAGES_DESC"),"assessment",false).block();
        assertEquals(2,page.totalElements());assertEquals(8,page.content().getFirst().messages());
        assertEquals(11,page.messageCounts().get("assessment"));assertEquals(0,page.messageCounts().get("learning"));
        assertEquals(0,search.queues("admin","token","c",request("%_",null,"MESSAGES_DESC"),"",false).block().totalElements());
    }
    @Test void redisSnapshotsExpireAfterSixtySecondsAndExpiredCursorsAreRejected() {
        when(dlq.read(anyString(),anyString())).thenReturn(Mono.just(List.of(queues("assessment",3,8))));
        var page=search.queues("admin","token","c",request("",null,"NAME_ASC"),"",true).block();
        var keys=redis.keys("monitoring:search:v1:*").collectList().block();
        for(String key:keys) { Duration ttl=redis.getExpire(key).block();assertTrue(ttl.toSeconds()<=60); }
        redis.delete(keys.toArray(String[]::new)).block();
        var failure=assertThrows(InvalidSearchException.class,()->search.queues("admin","token","c",request("",page.nextCursor(),"NAME_ASC"),"",true).block());
        assertEquals("CURSOR_EXPIRED",failure.code());
    }
    @Test void servicesFilterBeforePagingAndKeepLegacyHealthShape() {
        when(health.checkServices()).thenReturn(Mono.just(new SystemServicesResponse(Instant.now(),List.of(
                new ServiceHealth("B-SERVICE",HealthStatus.UP,List.of()),new ServiceHealth("A-SERVICE",HealthStatus.DOWN,List.of()),new ServiceHealth("C-SERVICE",HealthStatus.DOWN,List.of())))));
        var first=search.services("admin",request("",null,"NAME_ASC"),"DOWN").block();
        assertEquals(2,first.totalElements());assertEquals("A-SERVICE",first.content().getFirst().serviceId());
        var next=search.services("admin",request("",first.nextCursor(),"NAME_ASC"),"DOWN").block();
        assertEquals("C-SERVICE",next.content().getFirst().serviceId());assertFalse(next.hasMore());
        verify(health,times(1)).checkServices();
    }
    @Test void unknownInstanceStatusMakesTheSnapshotExplicitlyPartial() {
        when(health.checkServices()).thenReturn(Mono.just(new SystemServicesResponse(Instant.now(),List.of(
                new ServiceHealth("ASSESSMENT-SERVICE",HealthStatus.DOWN,List.of(new ServiceHealthInstance("a","http://service",HealthStatus.UNKNOWN,0)))))));
        var page=search.services("admin",request("",null,"NAME_ASC"),"").block();
        assertTrue(page.partial());assertNull(page.totalElements());
        assertTrue(page.unavailableServices().containsKey("ASSESSMENT-SERVICE"));
        assertEquals(HealthStatus.UNKNOWN,page.content().getFirst().instances().getFirst().status());
    }
    @Test void serviceSearchMatchesTheDisplayedNameWithSpaces() {
        when(health.checkServices()).thenReturn(Mono.just(new SystemServicesResponse(Instant.now(),List.of(
                new ServiceHealth("API-GATEWAY",HealthStatus.UP,List.of())))));
        var page=search.services("admin",request("api gateway",null,"NAME_ASC"),"").block();
        assertEquals(1,page.totalElements());assertEquals("API-GATEWAY",page.content().getFirst().serviceId());
    }
}
