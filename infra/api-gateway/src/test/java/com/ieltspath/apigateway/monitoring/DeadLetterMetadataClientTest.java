package com.ieltspath.apigateway.monitoring;

import com.ieltspath.commonresilience.ResilientCall;
import com.sun.net.httpserver.HttpServer;
import org.junit.jupiter.api.*;
import org.springframework.cloud.client.DefaultServiceInstance;
import org.springframework.cloud.client.discovery.ReactiveDiscoveryClient;
import reactor.core.publisher.Flux;

import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.concurrent.*;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class DeadLetterMetadataClientTest {
    HttpServer server;
    ExecutorService executor;
    DeadLetterMetadataClient client;
    ReactiveDiscoveryClient discovery;

    @BeforeEach void setup() throws Exception {
        server=HttpServer.create(new InetSocketAddress("127.0.0.1",0),0);
        executor=Executors.newCachedThreadPool();server.setExecutor(executor);
        discovery=mock(ReactiveDiscoveryClient.class);
        for(var owner:DeadLetterMetadataClient.OWNERS)
            when(discovery.getInstances(owner.key()+"-service")).thenReturn(Flux.just(
                    new DefaultServiceInstance(owner.key(),owner.key()+"-service","127.0.0.1",server.getAddress().getPort(),false)));
        client=new DeadLetterMetadataClient(discovery,ResilientCall.isolatedDefault());
    }
    @AfterEach void close() { client.close();server.stop(0);executor.shutdownNow(); }

    @Test void fanoutUsesExactlyEightOwnersAndBoundsOverlappingSnapshots() throws Exception {
        AtomicInteger active=new AtomicInteger(),maximum=new AtomicInteger();
        var paths=new ConcurrentLinkedQueue<String>();
        var auth=new ConcurrentLinkedQueue<String>();
        var correlations=new ConcurrentLinkedQueue<String>();
        CountDownLatch firstWave=new CountDownLatch(4);
        server.createContext("/",exchange->{
            maximum.accumulateAndGet(active.incrementAndGet(),Math::max);
            firstWave.countDown();
            try {
                try { assertTrue(firstWave.await(2,TimeUnit.SECONDS)); }
                catch(InterruptedException e) { Thread.currentThread().interrupt(); }
                paths.add(exchange.getRequestURI().getPath());
                auth.add(exchange.getRequestHeaders().getFirst("Authorization"));
                correlations.add(exchange.getRequestHeaders().getFirst("X-Correlation-Id"));
                byte[] body="[{\"deadLetterQueue\":\"failed\",\"queue\":\"work\",\"messages\":3}]".getBytes(StandardCharsets.UTF_8);
                exchange.getResponseHeaders().add("Content-Type","application/json");
                exchange.sendResponseHeaders(200,body.length);exchange.getResponseBody().write(body);
            } finally { exchange.close();active.decrementAndGet(); }
        });
        server.start();
        var first=client.read("Bearer internal-admin","correlation").toFuture();
        var second=client.read("Bearer internal-admin","correlation").toFuture();
        assertEquals(8,first.get(15,TimeUnit.SECONDS).size());
        assertEquals(8,second.get(15,TimeUnit.SECONDS).size());
        assertEquals(8,paths.stream().distinct().count());assertEquals(16,paths.size());
        assertTrue(maximum.get()<=4);assertTrue(maximum.get()>1);
        assertTrue(auth.stream().allMatch("Bearer internal-admin"::equals));
        assertTrue(correlations.stream().allMatch("correlation"::equals));
        for(var owner:DeadLetterMetadataClient.OWNERS) assertTrue(paths.contains(owner.path()));
    }

    @Test void missingMessageCountIsUnavailableInsteadOfZero() {
        server.createContext("/",exchange->{
            byte[] body="[{\"deadLetterQueue\":\"failed\",\"queue\":\"work\"}]".getBytes(StandardCharsets.UTF_8);
            exchange.getResponseHeaders().add("Content-Type","application/json");
            exchange.sendResponseHeaders(200,body.length);exchange.getResponseBody().write(body);exchange.close();
        });
        server.start();
        var rows=client.read("Bearer internal-admin","correlation").block(Duration.ofSeconds(15));
        assertEquals(8,rows.size());
        assertTrue(rows.stream().allMatch(row->row.unavailable()!=null&&row.rows().isEmpty()));
    }

    @Test void unavailableAndStalledDiscoveryRemainExplicitAndBounded() {
        for(var owner:DeadLetterMetadataClient.OWNERS) when(discovery.getInstances(owner.key()+"-service")).thenReturn(Flux.empty());
        when(discovery.getInstances("assessment-service")).thenReturn(Flux.never());
        var rows=client.read("Bearer internal-admin","correlation").block(Duration.ofSeconds(5));
        assertEquals(8,rows.size());assertTrue(rows.stream().allMatch(row->row.unavailable()!=null));
    }
}
