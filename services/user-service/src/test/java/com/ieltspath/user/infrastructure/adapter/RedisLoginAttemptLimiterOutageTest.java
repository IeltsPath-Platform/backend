package com.ieltspath.user.infrastructure.adapter;

import com.ieltspath.user.application.exception.LoginLimiterUnavailableException;
import org.junit.jupiter.api.Test;
import org.springframework.boot.autoconfigure.AutoConfigurations;
import org.springframework.boot.autoconfigure.data.redis.RedisAutoConfiguration;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.testcontainers.containers.GenericContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

import java.time.Duration;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

@Testcontainers(disabledWithoutDocker = true)
class RedisLoginAttemptLimiterOutageTest {
    @Container
    static final GenericContainer<?> REDIS = new GenericContainer<>("redis:7-alpine").withExposedPorts(6379);

    @Test
    void refusesLoginPromptlyAfterRedisStops() {
        new ApplicationContextRunner().withConfiguration(AutoConfigurations.of(RedisAutoConfiguration.class))
                .withPropertyValues("spring.data.redis.host=" + REDIS.getHost(),
                        "spring.data.redis.port=" + REDIS.getMappedPort(6379),
                        "spring.data.redis.timeout=500ms", "spring.data.redis.connect-timeout=500ms")
                .run(context -> {
                    var limiter = new RedisLoginAttemptLimiter(context.getBean(StringRedisTemplate.class));
                    limiter.checkAllowed("learner@example.com", "203.0.113.9");
                    REDIS.stop();
                    long started = System.nanoTime();
                    assertThatThrownBy(() -> limiter.checkAllowed("learner@example.com", "203.0.113.9"))
                            .isInstanceOf(LoginLimiterUnavailableException.class);
                    Duration elapsed = Duration.ofNanos(System.nanoTime() - started);
                    System.out.println("Redis outage login limiter duration_ms=" + elapsed.toMillis());
                    assertThat(elapsed).isLessThan(Duration.ofSeconds(2));
                });
    }
}
