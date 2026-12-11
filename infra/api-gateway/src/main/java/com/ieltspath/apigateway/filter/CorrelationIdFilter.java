package com.ieltspath.apigateway.filter;

import com.ieltspath.commonsecurity.header.SecurityHeaders;
import org.springframework.core.Ordered;
import org.springframework.http.server.reactive.ServerHttpRequest;
import org.springframework.stereotype.Component;
import org.springframework.web.server.ServerWebExchange;
import org.springframework.web.server.WebFilter;
import org.springframework.web.server.WebFilterChain;
import reactor.core.publisher.Mono;

import java.util.UUID;
import java.util.regex.Pattern;

@Component
public class CorrelationIdFilter implements WebFilter, Ordered {
    public static final String CORRELATION_ID_ATTRIBUTE = "correlationId";
    // Keep this pattern synchronized with common-observability's servlet CorrelationIdFilter.
    private static final Pattern SAFE_ID = Pattern.compile("[A-Za-z0-9._-]{1,100}");

    @Override
    public Mono<Void> filter(ServerWebExchange exchange, WebFilterChain chain) {
        String correlationId = resolveCorrelationId(exchange);
        exchange.getAttributes().put(CORRELATION_ID_ATTRIBUTE, correlationId);
        exchange.getResponse().getHeaders().set(SecurityHeaders.CORRELATION_ID, correlationId);
        exchange.getResponse().beforeCommit(() -> {
            exchange.getResponse().getHeaders().set(SecurityHeaders.CORRELATION_ID, correlationId);
            return Mono.empty();
        });

        ServerHttpRequest request = exchange.getRequest()
                .mutate()
                .headers(headers -> headers.set(SecurityHeaders.CORRELATION_ID, correlationId))
                .build();

        return chain.filter(exchange.mutate().request(request).build());
    }

    @Override
    public int getOrder() {
        return Ordered.HIGHEST_PRECEDENCE;
    }

    private String resolveCorrelationId(ServerWebExchange exchange) {
        String existingCorrelationId = exchange.getRequest().getHeaders().getFirst(SecurityHeaders.CORRELATION_ID);
        if (existingCorrelationId != null && SAFE_ID.matcher(existingCorrelationId).matches()) {
            return existingCorrelationId;
        }
        return UUID.randomUUID().toString();
    }
}
