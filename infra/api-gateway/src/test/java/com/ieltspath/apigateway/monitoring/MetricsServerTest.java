package com.ieltspath.apigateway.monitoring;

import io.micrometer.prometheusmetrics.PrometheusConfig;
import io.micrometer.prometheusmetrics.PrometheusMeterRegistry;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;

import static org.assertj.core.api.Assertions.assertThat;

class MetricsServerTest {

    private final PrometheusMeterRegistry registry = new PrometheusMeterRegistry(PrometheusConfig.DEFAULT);
    private final MetricsServer server = new MetricsServer(registry, 0);

    @AfterEach
    void stop() {
        server.stop();
    }

    @Test
    void servesTheGatewayMetricsUnderTheNamesTheAlertRulesUse() throws Exception {
        registry.counter("rate_limit_backend_errors_total", "route", "auth", "tier", "login").increment();
        registry.counter("gateway.auth.revocation.errors").increment();
        server.start();

        HttpResponse<String> response = get("/actuator/prometheus");

        assertThat(response.statusCode()).isEqualTo(200);
        assertThat(response.headers().firstValue("content-type")).hasValueSatisfying(
                value -> assertThat(value).startsWith("text/plain"));
        assertThat(response.body())
                .contains("rate_limit_backend_errors_total{route=\"auth\",tier=\"login\"} 1.0")
                .contains("gateway_auth_revocation_errors_total 1.0");
    }

    @Test
    void servesNothingElse() throws Exception {
        server.start();

        assertThat(get("/actuator/health").statusCode()).isEqualTo(404);
        assertThat(get("/auth/login").statusCode()).isEqualTo(404);
    }

    private HttpResponse<String> get(String path) throws Exception {
        URI uri = URI.create("http://localhost:" + server.port() + path);
        return HttpClient.newHttpClient().send(HttpRequest.newBuilder(uri).build(),
                HttpResponse.BodyHandlers.ofString());
    }
}
