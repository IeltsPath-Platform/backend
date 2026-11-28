package com.ieltspath.apigateway.ratelimit;

import org.junit.jupiter.api.Test;
import org.yaml.snakeyaml.Yaml;

import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

import static org.assertj.core.api.Assertions.assertThat;

class AuthRouteConsistencyTest {
    private static final Set<String> AUTH_ENDPOINTS = Set.of(
            "/auth/forgot-password",
            "/auth/reset-password",
            "/auth/verify-email",
            "/auth/resend-verification",
            "/api/users/register");
    private static final Set<String> LOGIN_ENDPOINTS = Set.of(
            "/auth/login",
            "/auth/google",
            "/auth/google/nonce");

    @Test
    void rateLimitedRouteContainsExactlyThePublicAuthEndpoints() throws IOException {
        Map<String, Object> config = loadConfig();
        List<Map<String, Object>> routes = nested(config, "spring", "cloud", "gateway", "server", "webflux", "routes");
        Map<String, Object> authRoute = routes.stream()
                .filter(route -> "user-auth-limited".equals(route.get("id")))
                .findFirst()
                .orElseThrow();
        Set<String> configuredPaths = routePaths(authRoute);

        assertThat(configuredPaths).containsExactlyInAnyOrderElementsOf(AUTH_ENDPOINTS);
        assertThat(clientRateLimitTier(authRoute)).isEqualTo("auth");
    }

    @Test
    void signInEndpointsUseTheLoginTier() throws IOException {
        Map<String, Object> config = loadConfig();
        List<Map<String, Object>> routes = nested(config, "spring", "cloud", "gateway", "server", "webflux", "routes");
        Map<String, Object> loginRoute = routes.stream()
                .filter(route -> "user-login-limited".equals(route.get("id")))
                .findFirst()
                .orElseThrow();

        assertThat(routePaths(loginRoute)).containsExactlyInAnyOrderElementsOf(LOGIN_ENDPOINTS);
        assertThat(clientRateLimitTier(loginRoute)).isEqualTo("login");
        Map<String, Object> tiers = nested(config, "gateway", "rate-limit", "tiers");
        assertThat(tiers.get("login")).isEqualTo(Map.of("replenish-rate", 2, "burst-capacity", 20));
    }

    @Test
    void signInRouteComesBeforeTheCatchAllUserServiceRoute() throws IOException {
        Map<String, Object> config = loadConfig();
        List<Map<String, Object>> routes = nested(config, "spring", "cloud", "gateway", "server", "webflux", "routes");
        List<Object> ids = routes.stream().map(route -> route.get("id")).toList();
        int login = ids.indexOf("user-login-limited");
        int auth = ids.indexOf("user-auth-limited");
        int catchAll = ids.indexOf(routes.stream()
                .filter(route -> routePaths(route).contains("/auth/**"))
                .findFirst().orElseThrow().get("id"));

        assertThat(login).isNotNegative().isLessThan(catchAll);
        assertThat(auth).isNotNegative().isLessThan(catchAll);
    }

    @Test
    void everyPublicAuthEndpointExceptLogoutHasAnAuthLimitedRoute() throws IOException {
        Map<String, Object> config = loadConfig();
        Map<String, Object> gatewaySecurity = nested(config, "gateway", "security");
        List<String> publicEndpoints = castList(gatewaySecurity.get("public-endpoints"));
        Set<String> expected = publicEndpoints.stream()
                .filter(path -> path.startsWith("/auth/") && !path.equals("/auth/logout"))
                .filter(path -> !path.endsWith("/**"))
                .collect(Collectors.toSet());
        expected.add("/api/users/register");
        expected.remove("/auth/refresh");
        List<Map<String, Object>> routes = nested(config, "spring", "cloud", "gateway", "server", "webflux", "routes");
        Set<String> actual = routes.stream()
                .filter(route -> "user-auth-limited".equals(route.get("id")) || "user-login-limited".equals(route.get("id")))
                .flatMap(route -> routePaths(route).stream())
                .collect(Collectors.toSet());

        assertThat(actual).containsAll(expected);
    }

    @Test
    void authenticatedReauthEndpointUsesTheAuthRateLimitTier() throws IOException {
        Map<String, Object> config = loadConfig();
        List<Map<String, Object>> routes = nested(config, "spring", "cloud", "gateway", "server", "webflux", "routes");
        Map<String, Object> route = routes.stream().filter(item -> "user-reauth-limited".equals(item.get("id")))
                .findFirst().orElseThrow();
        assertThat(routePaths(route)).containsExactly("/api/users/me/reauth");
        assertThat(route.toString()).contains("tier=auth");
    }

    @Test
    void authenticatedDeleteAccountEndpointUsesTheAuthRateLimitTier() throws IOException {
        Map<String, Object> config = loadConfig();
        List<Map<String, Object>> routes = nested(config, "spring", "cloud", "gateway", "server", "webflux", "routes");
        Map<String, Object> route = routes.stream().filter(item -> "user-delete-account-limited".equals(item.get("id")))
                .findFirst().orElseThrow();
        assertThat(routePaths(route)).containsExactly("/api/users/me");
        assertThat(castList(route.get("predicates"))).contains("Method=DELETE");
        assertThat(route.toString()).contains("tier=auth");
    }

    @Test
    void refreshUsesTheSeparateLargerBurstTier() throws IOException {
        Map<String, Object> config = loadConfig();
        List<Map<String, Object>> routes = nested(config, "spring", "cloud", "gateway", "server", "webflux", "routes");
        Map<String, Object> route = routes.stream().filter(item -> "user-refresh-limited".equals(item.get("id")))
                .findFirst().orElseThrow();
        assertThat(routePaths(route)).containsExactly("/auth/refresh");
        assertThat(route.toString()).contains("auth-refresh");
    }

    @Test
    void sectionQuestionGenerationUsesTheAiTierOnlyForPost() throws IOException {
        Map<String, Object> config = loadConfig();
        List<Map<String, Object>> routes = nested(config, "spring", "cloud", "gateway", "server", "webflux", "routes");
        Map<String, Object> route = routes.stream().filter(item -> "content-ai-drafts-limited".equals(item.get("id")))
                .findFirst().orElseThrow();
        Set<String> paths = routePaths(route);
        assertThat(paths).contains("/api/content/admin/ai-drafts/section-questions");
        assertThat(paths).doesNotContain("/api/content/admin/ai-drafts/section-questions/open");
        assertThat(castList(route.get("predicates"))).contains("Method=POST");
        Object filter = ((List<?>) route.get("filters")).get(0);
        assertThat(castMap(filter).get("args").toString()).contains("ai");
    }

    @Test
    void apiDocumentationIsNotConfiguredAsPublicByDefault() throws IOException {
        Map<String, Object> config = loadConfig();
        Map<String, Object> gatewaySecurity = nested(config, "gateway", "security");
        List<String> publicEndpoints = castList(gatewaySecurity.get("public-endpoints"));

        assertThat(publicEndpoints).noneMatch(path -> path.startsWith("/swagger-ui")
                || path.startsWith("/v3/api-docs") || path.startsWith("/api-docs") || path.startsWith("/webjars"));
        String apiDocs = nested(config, "springdoc", "api-docs", "enabled");
        String swaggerUi = nested(config, "springdoc", "swagger-ui", "enabled");
        assertThat(apiDocs).isEqualTo("${API_DOCS_ENABLED:false}");
        assertThat(swaggerUi).isEqualTo("${API_DOCS_ENABLED:false}");
    }

    private Map<String, Object> loadConfig() throws IOException {
        Path configPath = Path.of("..", "config-server", "config-repo", "api-gateway.yaml");
        try (InputStream input = Files.newInputStream(configPath)) {
            return new Yaml().load(input);
        }
    }

    private String clientRateLimitTier(Map<String, Object> route) {
        List<Object> filters = castObjectList(route.get("filters"));
        return filters.stream()
                .map(this::castMap)
                .filter(filter -> "ClientRateLimit".equals(filter.get("name")))
                .map(filter -> String.valueOf(castMap(filter.get("args")).get("tier")))
                .findFirst()
                .orElseThrow();
    }

    @SuppressWarnings("unchecked")
    private List<Object> castObjectList(Object value) {
        return (List<Object>) value;
    }

    private Set<String> routePaths(Map<String, Object> route) {
        List<String> predicates = castList(route.get("predicates"));
        return predicates.stream()
                .filter(predicate -> predicate.startsWith("Path="))
                .flatMap(predicate -> Arrays.stream(predicate.substring("Path=".length()).split(",")))
                .collect(Collectors.toSet());
    }

    @SuppressWarnings("unchecked")
    private <T> T nested(Map<String, Object> map, String... path) {
        Object value = map;
        for (String key : path) value = ((Map<String, Object>) value).get(key);
        return (T) value;
    }

    @SuppressWarnings("unchecked")
    private Map<String, Object> castMap(Object value) {
        return (Map<String, Object>) value;
    }

    @SuppressWarnings("unchecked")
    private List<String> castList(Object value) {
        if (value instanceof String string) return List.of(string);
        return (List<String>) value;
    }
}
