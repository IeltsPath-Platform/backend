package com.ieltspath.apigateway.filter;

import com.ieltspath.commonsecurity.header.SecurityHeaders;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.NullAndEmptySource;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.core.Ordered;
import org.springframework.mock.http.server.reactive.MockServerHttpRequest;
import org.springframework.mock.web.server.MockServerWebExchange;

import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

class CorrelationIdFilterTest {
    private final CorrelationIdFilter filter = new CorrelationIdFilter();

    @Test
    void runsBeforeSecurity() {
        assertThat(filter.getOrder()).isEqualTo(Ordered.HIGHEST_PRECEDENCE);
    }

    @ParameterizedTest
    @ValueSource(strings = {"valid.ID_123-a", "a"})
    void preservesSafeIdsAndKeepsOnlyOneResponseValue(String id) {
        verifyRoundTrip(id, false);
    }

    @Test
    void acceptsOneHundredCharacters() {
        verifyRoundTrip("a".repeat(100), false);
    }

    @ParameterizedTest
    @NullAndEmptySource
    @ValueSource(strings = {"bad id with spaces <script>", "mã-không-hợp-lệ"})
    void replacesMissingOrUnsafeIdsBeforeForwarding(String id) {
        verifyRoundTrip(id, true);
    }

    @Test
    void replacesAnIdLongerThanOneHundredCharacters() {
        verifyRoundTrip("a".repeat(101), true);
    }

    private void verifyRoundTrip(String incoming, boolean replaced) {
        var request = MockServerHttpRequest.get("/api/content/courses");
        if (incoming != null) request.header(SecurityHeaders.CORRELATION_ID, incoming);
        var exchange = MockServerWebExchange.from(request);
        filter.filter(exchange, forwarded -> {
            String id = forwarded.getRequest().getHeaders().getFirst(SecurityHeaders.CORRELATION_ID);
            if (replaced) assertThat(UUID.fromString(id).toString()).isEqualTo(id);
            else assertThat(id).isEqualTo(incoming);
            assertThat(forwarded.<String>getAttribute(CorrelationIdFilter.CORRELATION_ID_ATTRIBUTE)).isEqualTo(id);
            assertThat(forwarded.getRequest().getHeaders().get(SecurityHeaders.CORRELATION_ID)).containsExactly(id);
            forwarded.getResponse().getHeaders().add(SecurityHeaders.CORRELATION_ID, id);
            return forwarded.getResponse().setComplete();
        }).block();
        assertThat(exchange.getResponse().getHeaders().get(SecurityHeaders.CORRELATION_ID))
                .containsExactly(exchange.<String>getAttribute(CorrelationIdFilter.CORRELATION_ID_ATTRIBUTE));
    }
}
