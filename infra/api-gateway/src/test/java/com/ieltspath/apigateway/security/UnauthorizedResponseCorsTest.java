package com.ieltspath.apigateway.security;

import com.ieltspath.apigateway.monitoring.ServiceHealthChecker;
import com.ieltspath.commonsecurity.header.SecurityHeaders;
import com.nimbusds.jose.JWSAlgorithm;
import com.nimbusds.jose.JWSHeader;
import com.nimbusds.jose.crypto.MACSigner;
import com.nimbusds.jwt.JWTClaimsSet;
import com.nimbusds.jwt.SignedJWT;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.reactive.server.WebTestClient;
import reactor.core.publisher.Mono;

import java.security.SecureRandom;
import java.time.Instant;
import java.util.Base64;
import java.util.Date;
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;

/**
 * A 401 must reach the browser with CORS headers whatever caused it. Without them the browser hides the response and
 * the web app sees a network error instead of a 401, so it never tries to refresh the access token.
 */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT, properties = {
        "app.auth.external-jwt-issuer=urn:code-base:auth",
        "app.auth.internal-jwt-issuer=urn:code-base:api-gateway",
        "gateway.auth.revocation.fail-closed=true",
        "eureka.client.enabled=false",
        "spring.cloud.config.enabled=false"
})
class UnauthorizedResponseCorsTest {
    private static final byte[] EXTERNAL_KEY = new byte[32];
    private static final byte[] INTERNAL_KEY = new byte[32];
    private static final String WEB_ORIGIN = "http://localhost:5173";
    private static final String PROTECTED_PATH = "/api/content/courses";

    static {
        new SecureRandom().nextBytes(EXTERNAL_KEY);
        new SecureRandom().nextBytes(INTERNAL_KEY);
    }

    @DynamicPropertySource
    static void hmacProperties(DynamicPropertyRegistry registry) {
        registry.add("app.auth.external-jwt-secret", () -> Base64.getEncoder().encodeToString(EXTERNAL_KEY));
        registry.add("app.auth.internal-jwt-secret", () -> Base64.getEncoder().encodeToString(INTERNAL_KEY));
    }

    WebTestClient client;
    @Autowired org.springframework.web.cors.reactive.CorsWebFilter corsWebFilter;
    @MockitoBean ServiceHealthChecker serviceHealthChecker;
    @MockitoBean RevocationChecker revocationChecker;

    @BeforeEach
    void connectToGateway(@LocalServerPort int port) {
        client = WebTestClient.bindToServer().baseUrl("http://localhost:" + port).build();
    }

    @Test
    void theBrowserCanReadTheRevokedSessionResponse() throws Exception {
        when(revocationChecker.isRevoked(any())).thenReturn(Mono.just(true));
        String valid = token(EXTERNAL_KEY, Instant.now().plusSeconds(300));

        client.get().uri("/api/users/me")
                .header("Origin", WEB_ORIGIN)
                .headers(headers -> headers.setBearerAuth(valid))
                .exchange()
                .expectStatus().isUnauthorized()
                .expectHeader().valueEquals("Access-Control-Allow-Origin", WEB_ORIGIN)
                .expectHeader().valueEquals("Access-Control-Allow-Credentials", "true")
                .expectBody().jsonPath("$.code").isEqualTo("SESSION_REVOKED");
    }

    @Test
    void theBrowserCanReadAnUnavailableRevocationCheck() throws Exception {
        when(revocationChecker.isRevoked(any())).thenReturn(Mono.error(new IllegalStateException()));
        String valid = token(EXTERNAL_KEY, Instant.now().plusSeconds(300));

        client.get().uri("/api/users/me")
                .header("Origin", WEB_ORIGIN)
                .headers(headers -> headers.setBearerAuth(valid))
                .exchange()
                .expectStatus().isEqualTo(503)
                .expectHeader().valueEquals("Access-Control-Allow-Origin", WEB_ORIGIN)
                .expectBody().jsonPath("$.code").isEqualTo("AUTH_UNAVAILABLE");
    }

    @Test
    void successfulRequestsExposeTheSameHeadersAsSecurityErrors() {
        var exchange = org.springframework.mock.web.server.MockServerWebExchange.from(
                org.springframework.mock.http.server.reactive.MockServerHttpRequest.get("http://gateway.example/api/content/courses")
                        .header("Origin", WEB_ORIGIN));
        corsWebFilter.filter(exchange, forwarded -> forwarded.getResponse().setComplete()).block();

        assertThat(exchange.getResponse().getHeaders().getAccessControlExposeHeaders())
                .containsExactly("Authorization", "Content-Type", "Date", SecurityHeaders.CORRELATION_ID);
    }

    @Test
    void anExpiredTokenGetsA401WithCorsHeaders() throws Exception {
        String expired = token(EXTERNAL_KEY, Instant.now().minusSeconds(600));

        client.get().uri(PROTECTED_PATH)
                .header("Origin", WEB_ORIGIN)
                .headers(headers -> headers.setBearerAuth(expired))
                .exchange()
                .expectStatus().isUnauthorized()
                .expectHeader().valueEquals("Access-Control-Allow-Origin", WEB_ORIGIN)
                .expectHeader().valueEquals("Access-Control-Allow-Credentials", "true");
    }

    @Test
    void aTokenThatIsNotAJwtGetsA401WithCorsHeaders() {
        client.get().uri(PROTECTED_PATH)
                .header("Origin", WEB_ORIGIN)
                .headers(headers -> headers.setBearerAuth("not.a.token"))
                .exchange()
                .expectStatus().isUnauthorized()
                .expectHeader().valueEquals("Access-Control-Allow-Origin", WEB_ORIGIN);
    }

    @Test
    void aTokenSignedWithAnotherKeyGetsA401WithCorsHeaders() throws Exception {
        byte[] otherKey = new byte[32];
        new SecureRandom().nextBytes(otherKey);
        String forged = token(otherKey, Instant.now().plusSeconds(300));

        client.get().uri(PROTECTED_PATH)
                .header("Origin", WEB_ORIGIN)
                .headers(headers -> headers.setBearerAuth(forged))
                .exchange()
                .expectStatus().isUnauthorized()
                .expectHeader().valueEquals("Access-Control-Allow-Origin", WEB_ORIGIN);
    }

    @Test
    void aRequestWithoutATokenStillGetsA401WithCorsHeaders() {
        client.get().uri(PROTECTED_PATH)
                .header("Origin", WEB_ORIGIN)
                .exchange()
                .expectStatus().isUnauthorized()
                .expectHeader().valueEquals("Access-Control-Allow-Origin", WEB_ORIGIN)
                .expectHeader().value(SecurityHeaders.CORRELATION_ID,
                        id -> assertThat(UUID.fromString(id).toString()).isEqualTo(id))
                .expectHeader().value("Access-Control-Expose-Headers",
                        exposed -> assertThat(exposed).contains("Authorization", "Content-Type", "Date", SecurityHeaders.CORRELATION_ID))
                .expectBody()
                .jsonPath("$.error").isEqualTo("Chưa xác thực")
                .jsonPath("$.message").isEqualTo("Phiên đăng nhập đã hết hạn hoặc không hợp lệ. Vui lòng đăng nhập lại.");
    }

    @Test
    void aForbiddenRequestKeepsItsCorrelationIdAndExposesItToTheBrowser() throws Exception {
        String validToken = token(EXTERNAL_KEY, Instant.now().plusSeconds(300));
        client.get().uri("/api/admin/system/services")
                .header("Origin", WEB_ORIGIN)
                .header(SecurityHeaders.CORRELATION_ID, "valid.request_123")
                .headers(headers -> headers.setBearerAuth(validToken))
                .exchange()
                .expectStatus().isForbidden()
                .expectHeader().valueEquals(SecurityHeaders.CORRELATION_ID, "valid.request_123")
                .expectHeader().valueEquals("Access-Control-Allow-Origin", WEB_ORIGIN)
                .expectHeader().value("Access-Control-Expose-Headers",
                        exposed -> assertThat(exposed).contains("Authorization", "Content-Type", "Date", SecurityHeaders.CORRELATION_ID))
                .expectBody()
                .jsonPath("$.error").isEqualTo("Không có quyền truy cập")
                .jsonPath("$.message").isEqualTo("Bạn không được phép truy cập trang này.");
    }

    @Test
    void anUnauthorizedRequestReplacesUnsafeCorrelationIds() {
        client.get().uri(PROTECTED_PATH)
                .header(SecurityHeaders.CORRELATION_ID, "bad id with spaces <script>")
                .exchange().expectStatus().isUnauthorized()
                .expectHeader().value(SecurityHeaders.CORRELATION_ID,
                        id -> assertThat(UUID.fromString(id).toString()).isEqualTo(id));
    }

    @Test
    void anOriginThatIsNotAllowedGetsNoCorsHeadersEvenOnA401() throws Exception {
        String expired = token(EXTERNAL_KEY, Instant.now().minusSeconds(600));

        client.get().uri(PROTECTED_PATH)
                .header("Origin", "https://untrusted.example")
                .headers(headers -> headers.setBearerAuth(expired))
                .exchange()
                .expectStatus().isUnauthorized()
                .expectHeader().doesNotExist("Access-Control-Allow-Origin");
    }

    @Test
    void theErrorBodyIsTheGatewaysJsonShapeForAnExpiredToken() throws Exception {
        String expired = token(EXTERNAL_KEY, Instant.now().minusSeconds(600));

        client.get().uri(PROTECTED_PATH)
                .header("Origin", WEB_ORIGIN)
                .headers(headers -> headers.setBearerAuth(expired))
                .exchange()
                .expectStatus().isUnauthorized()
                .expectBody()
                .jsonPath("$.status").isEqualTo(401)
                .jsonPath("$.path").isEqualTo(PROTECTED_PATH);
    }

    private static String token(byte[] key, Instant expiresAt) throws Exception {
        var claims = new JWTClaimsSet.Builder()
                .issuer("urn:code-base:auth")
                .subject(UUID.randomUUID().toString())
                .jwtID(UUID.randomUUID().toString())
                .issueTime(Date.from(expiresAt.minusSeconds(900)))
                .claim("sid", UUID.randomUUID().toString())
                .expirationTime(Date.from(expiresAt))
                .claim("roles", List.of("CONTENT_AUTHOR"))
                .build();
        var jwt = new SignedJWT(new JWSHeader(JWSAlgorithm.HS256), claims);
        jwt.sign(new MACSigner(key));
        return jwt.serialize();
    }
}
