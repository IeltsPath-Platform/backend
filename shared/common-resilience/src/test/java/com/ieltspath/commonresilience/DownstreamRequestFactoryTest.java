package com.ieltspath.commonresilience;

import org.junit.jupiter.api.Test;
import org.springframework.http.HttpMethod;
import org.springframework.web.client.ResourceAccessException;
import org.springframework.web.client.RestClient;

import java.net.ServerSocket;
import java.time.Duration;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class DownstreamRequestFactoryTest {

    @Test
    void keepsTheTimeoutsTheServicesAlreadyUsed() {
        assertThat(DownstreamRequestFactory.CONNECT_TIMEOUT).isEqualTo(Duration.ofSeconds(2));
        assertThat(DownstreamRequestFactory.DEFAULT_READ_TIMEOUT).isEqualTo(Duration.ofSeconds(5));
    }

    @Test
    void givesUpOnAnAnswerThatTakesLongerThanTheReadTimeout() throws Exception {
        try (ServerSocket silent = new ServerSocket(0)) {
            RestClient client = RestClient.builder()
                    .requestFactory(DownstreamRequestFactory.create(Duration.ofMillis(300)))
                    .baseUrl("http://localhost:" + silent.getLocalPort())
                    .build();

            long started = System.nanoTime();
            assertThatThrownBy(() -> client.method(HttpMethod.GET).uri("/slow").retrieve().body(String.class))
                    .isInstanceOf(ResourceAccessException.class);
            long waitedMillis = Duration.ofNanos(System.nanoTime() - started).toMillis();

            assertThat(waitedMillis).isBetween(250L, 4_000L);
        }
    }
}
