package com.ieltspath.apigateway.monitoring;

import io.micrometer.prometheusmetrics.PrometheusMeterRegistry;
import io.netty.handler.codec.http.HttpHeaderNames;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.SmartLifecycle;
import org.springframework.stereotype.Component;
import reactor.core.publisher.Mono;
import reactor.netty.DisposableServer;
import reactor.netty.http.server.HttpServer;

/**
 * Serves the metrics on a port of its own. The gateway port is public, so metrics must not be read there; this
 * port is not published outside the service network. It exists only when {@code gateway.metrics.port} is set.
 */
@Component
@ConditionalOnProperty("gateway.metrics.port")
public class MetricsServer implements SmartLifecycle {

    private static final String PATH = "/actuator/prometheus";
    private static final String TEXT_FORMAT = "text/plain; version=0.0.4; charset=utf-8";

    private final PrometheusMeterRegistry registry;
    private final int configuredPort;
    private volatile DisposableServer server;

    public MetricsServer(PrometheusMeterRegistry registry, @Value("${gateway.metrics.port}") int configuredPort) {
        this.registry = registry;
        this.configuredPort = configuredPort;
    }

    @Override
    public void start() {
        server = HttpServer.create()
                .port(configuredPort)
                .route(routes -> routes.get(PATH, (request, response) -> response
                        .header(HttpHeaderNames.CONTENT_TYPE, TEXT_FORMAT)
                        .sendString(Mono.fromSupplier(registry::scrape))))
                .bindNow();
    }

    @Override
    public void stop() {
        DisposableServer running = server;
        server = null;
        if (running != null) {
            running.disposeNow();
        }
    }

    @Override
    public boolean isRunning() {
        return server != null;
    }

    /** The bound port, which differs from the configured one when that is 0. */
    int port() {
        return server.port();
    }
}
