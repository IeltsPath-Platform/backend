package com.ieltspath.apigateway.ratelimit;

import com.ieltspath.apigateway.monitoring.ServiceHealthChecker;
import com.ieltspath.commonsecurity.header.SecurityHeaders;
import io.micrometer.core.instrument.MeterRegistry;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.cloud.gateway.filter.ratelimit.RedisRateLimiter;
import org.springframework.cloud.gateway.route.RouteLocator;
import org.springframework.cloud.gateway.route.builder.RouteLocatorBuilder;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.reactive.server.WebTestClient;
import org.testcontainers.containers.GenericContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import reactor.core.publisher.Mono;
import reactor.netty.DisposableServer;
import reactor.netty.http.server.HttpServer;

import java.time.Duration;

import static org.assertj.core.api.Assertions.assertThat;

@Testcontainers(disabledWithoutDocker = true)
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT, properties = {
        "spring.cloud.config.enabled=false", "eureka.client.enabled=false",
        "app.auth.external-jwt-secret=MDEyMzQ1Njc4OWFiY2RlZjAxMjM0NTY3ODlhYmNkZWY=",
        "app.auth.internal-jwt-secret=ZmVkY2JhOTg3NjU0MzIxMGZlZGNiYTk4NzY1NDMyMTA=",
        "spring.data.redis.timeout=500ms", "spring.data.redis.connect-timeout=500ms",
        "spring.data.redis.password=",
        "gateway.security.public-endpoints[0]=/redis-probe",
        "gateway.rate-limit.tiers.default.replenish-rate=1",
        "gateway.rate-limit.tiers.default.burst-capacity=60"
})
@Import(RedisRateLimitOutageTest.ProbeRoute.class)
class RedisRateLimitOutageTest {
    @Container
    static final GenericContainer<?> REDIS = new GenericContainer<>("redis:7-alpine").withExposedPorts(6379);

    @DynamicPropertySource
    static void redisProperties(DynamicPropertyRegistry registry) {
        registry.add("spring.data.redis.host", REDIS::getHost);
        registry.add("spring.data.redis.port", () -> REDIS.getMappedPort(6379));
    }

    @LocalServerPort int port;
    @Autowired RedisRateLimiter limiter;
    @Autowired MeterRegistry meters;
    @MockBean ServiceHealthChecker serviceHealthChecker;

    @Test
    void aRedisOutageAllowsTheRoutePromptlyAndCountsOnlyBackendFailures() {
        limiter.getConfig().get("default").setRequestedTokens(60);
        var failures = meters.counter("rate_limit_backend_errors_total", "route", "redis-probe", "tier", "default");
        var rejected = meters.counter("rate_limit_rejected_total", "route", "redis-probe", "tier", "default");
        var requests = WebTestClient.bindToServer().baseUrl("http://localhost:" + port)
                .responseTimeout(Duration.ofSeconds(5)).build();

        requests.get().uri("/redis-probe").header(SecurityHeaders.CORRELATION_ID, "valid.route_123")
                .header("Origin", "http://localhost:5173")
                .exchange().expectStatus().isOk()
                .expectHeader().valueEquals(SecurityHeaders.CORRELATION_ID, "valid.route_123")
                .expectHeader().value("Access-Control-Expose-Headers",
                        exposed -> assertThat(exposed).contains("Authorization", "Content-Type", "Date", SecurityHeaders.CORRELATION_ID))
                .expectBody(String.class).isEqualTo("ok");
        requests.get().uri("/redis-probe").exchange().expectStatus().isEqualTo(429);
        assertThat(failures.count()).isZero();
        assertThat(rejected.count()).isEqualTo(1);

        REDIS.stop();
        long started = System.nanoTime();
        requests.get().uri("/redis-probe").exchange().expectStatus().isOk().expectBody(String.class).isEqualTo("ok");
        Duration elapsed = Duration.ofNanos(System.nanoTime() - started);
        System.out.println("Redis outage gateway GET duration_ms=" + elapsed.toMillis());

        assertThat(elapsed).isLessThan(Duration.ofSeconds(2));
        assertThat(failures.count()).isEqualTo(1);
        assertThat(rejected.count()).isEqualTo(1);
    }

    @TestConfiguration(proxyBeanMethods = false)
    static class ProbeRoute {
        @Bean(destroyMethod = "disposeNow")
        DisposableServer probeBackend() {
            return HttpServer.create().host("127.0.0.1").port(0)
                    .handle((request, response) -> response
                            .header(SecurityHeaders.CORRELATION_ID, request.requestHeaders().get(SecurityHeaders.CORRELATION_ID))
                            .sendString(Mono.just("ok"))).bindNow();
        }

        @Bean
        RouteLocator probeRoutes(RouteLocatorBuilder builder, DisposableServer probeBackend,
                                  ClientRateLimitGatewayFilterFactory rateLimit) {
            var config = new ClientRateLimitGatewayFilterFactory.Config();
            config.setTier("default");
            return builder.routes().route("redis-probe", route -> route.path("/redis-probe")
                    .filters(filters -> filters.filter(rateLimit.apply(config)))
                    .uri("http://127.0.0.1:" + probeBackend.port())).build();
        }
    }
}
