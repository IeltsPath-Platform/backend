package com.ieltspath.apigateway.security;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.ieltspath.apigateway.error.GatewayErrorResponse;
import com.ieltspath.apigateway.error.GatewayErrorMessages;
import com.ieltspath.commonsecurity.header.SecurityHeaders;
import com.ieltspath.commonsecurity.jwt.InternalJwtAuthorities;
import com.ieltspath.commonsecurity.jwt.InternalJwtClaims;
import com.ieltspath.commonsecurity.role.CanonicalRoles;
import com.nimbusds.jose.jwk.JWKSet;
import com.nimbusds.jose.jwk.OctetSequenceKey;
import com.nimbusds.jose.jwk.source.ImmutableJWKSet;
import com.nimbusds.jose.proc.SecurityContext;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.annotation.Order;
import org.springframework.core.convert.converter.Converter;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.security.authentication.AbstractAuthenticationToken;
import org.springframework.security.config.Customizer;
import org.springframework.security.config.web.server.ServerHttpSecurity;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.oauth2.core.DelegatingOAuth2TokenValidator;
import org.springframework.security.oauth2.core.OAuth2Error;
import org.springframework.security.oauth2.core.OAuth2TokenValidator;
import org.springframework.security.oauth2.core.OAuth2TokenValidatorResult;
import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtEncoder;
import org.springframework.security.oauth2.jwt.JwtValidators;
import org.springframework.security.oauth2.jwt.NimbusJwtEncoder;
import org.springframework.security.oauth2.jwt.NimbusReactiveJwtDecoder;
import org.springframework.security.oauth2.jwt.ReactiveJwtDecoder;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;
import org.springframework.security.web.server.SecurityWebFilterChain;
import org.springframework.security.web.server.context.NoOpServerSecurityContextRepository;
import org.springframework.security.web.server.ServerAuthenticationEntryPoint;
import org.springframework.web.cors.CorsConfiguration;
import org.springframework.web.cors.reactive.CorsWebFilter;
import org.springframework.web.cors.reactive.UrlBasedCorsConfigurationSource;
import org.springframework.web.server.ServerWebExchange;
import reactor.core.publisher.Mono;

import java.time.LocalDateTime;
import java.util.Collection;
import java.util.List;
import java.util.Set;

@Configuration
@EnableConfigurationProperties({PublicEndpointProperties.class, AuthProperties.class, RevocationProperties.class})
public class SecurityConfig {
    private static final List<String> CORS_EXPOSED_HEADERS = List.of(
            HttpHeaders.AUTHORIZATION, HttpHeaders.CONTENT_TYPE, HttpHeaders.DATE, SecurityHeaders.CORRELATION_ID);

    private static final List<HttpMethod> CORS_METHODS = List.of(
            HttpMethod.GET,
            HttpMethod.POST,
            HttpMethod.PUT,
            HttpMethod.PATCH,
            HttpMethod.DELETE,
            HttpMethod.OPTIONS
    );

    @Bean
    SecurityWebFilterChain securityWebFilterChain(
            ServerHttpSecurity http,
            ObjectMapper objectMapper,
            AuthProperties authProperties,
            PublicEndpointProperties publicEndpointProperties,
            @Value("${springdoc.api-docs.enabled:false}") boolean apiDocsEnabled
    ) {
        // Mot entry point cho moi 401: thieu token, token sai, token het han. Neu de oauth2ResourceServer dung entry
        // point mac dinh thi 401 do token het han khong co header CORS, browser giau response va web khong tu refresh token.
        ServerAuthenticationEntryPoint unauthorized = (exchange, exception) ->
                writeError(exchange, objectMapper, authProperties, HttpStatus.UNAUTHORIZED,
                        "Phiên đăng nhập đã hết hạn hoặc không hợp lệ. Vui lòng đăng nhập lại.");

        return http
                // Tat CSRF vi gateway dung stateless JWT, khong dung session/cookie form.
                .csrf(ServerHttpSecurity.CsrfSpec::disable)

                // Bat CORS theo CorsWebFilter ben duoi.
                .cors(Customizer.withDefaults())

                // Tat Basic Auth vi he thong chi dung Bearer JWT.
                .httpBasic(ServerHttpSecurity.HttpBasicSpec::disable)

                // Tat form login vi gateway khong render trang dang nhap.
                .formLogin(ServerHttpSecurity.FormLoginSpec::disable)

                // Ghi JSON loi thong nhat khi token sai hoac khong du quyen.
                .exceptionHandling(exceptionHandling -> exceptionHandling
                        // Thieu token -> 401.
                        .authenticationEntryPoint(unauthorized)
                        // Token hop le nhung khong du quyen -> 403.
                        .accessDeniedHandler((exchange, exception) ->
                                writeError(exchange, objectMapper, authProperties, HttpStatus.FORBIDDEN,
                                        "Bạn không được phép truy cập trang này.")))

                // Khong luu SecurityContext vao session; moi request tu xac thuc bang JWT.
                .securityContextRepository(NoOpServerSecurityContextRepository.getInstance())

                // Khai bao route nao public, route nao can JWT.
                .authorizeExchange(exchange -> {
                    // Internal service endpoints must never be reachable through the public gateway.
                    exchange.pathMatchers("/internal/**").denyAll();

                    // Cho phep preflight CORS.
                    exchange.pathMatchers(HttpMethod.OPTIONS, "/**").permitAll();

                    // Cho phep doc actuator health/info.
                    exchange.pathMatchers(HttpMethod.GET, "/actuator/**").permitAll();

                    // Public vocabulary catalog reads only; constrain the detail path to UUIDs.
                    exchange.pathMatchers(HttpMethod.GET, "/api/content/vocabulary",
                            "/api/content/vocabulary/{id:[0-9a-fA-F]{8}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{12}}")
                            .permitAll();
                    exchange.pathMatchers(HttpMethod.GET,
                            "/api/content/vocabulary/suggestions", "/api/content/vocabulary/topics",
                            "/api/content/vocabulary/sets", "/api/content/vocabulary/mindmap",
                            "/api/content/vocabulary/topics/{id:[0-9a-fA-F]{8}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{12}}/units",
                            "/api/content/vocabulary/units/{id:[0-9a-fA-F]{8}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{12}}",
                            "/api/content/vocabulary/sets/{id:[0-9a-fA-F]{8}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{12}}",
                            "/api/content/vocabulary/sets/{id:[0-9a-fA-F]{8}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{12}}/words")
                            .permitAll();

                    // System monitoring is reserved for administrators.
                    exchange.pathMatchers("/api/admin/system/**").hasRole("ADMIN");

                    // Cho phep cac endpoint public lay tu config, vi du login/register.
                    publicEndpointProperties.publicEndpoints().forEach(path ->
                            exchange.pathMatchers(path).permitAll());

                    // OpenAPI endpoints are public only when local/developer documentation is enabled.
                    if (apiDocsEnabled) {
                        exchange.pathMatchers("/swagger-ui.html", "/swagger-ui/**", "/v3/api-docs/**",
                                "/api-docs/**", "/webjars/**").permitAll();
                    }

                    // Cac route con lai bat buoc co JWT hop le.
                    exchange.anyExchange().authenticated();
                })

                // Bat OAuth2 Resource Server de Spring parse/verify Bearer JWT.
                .oauth2ResourceServer(oauth2 -> oauth2
                        // Token sai hoac het han -> cung 401 va cung header CORS nhu tren.
                        .authenticationEntryPoint(unauthorized)
                        // Convert claim roles thanh GrantedAuthority cua Spring Security.
                        .jwt(jwt -> jwt.jwtAuthenticationConverter(jwtAuthenticationConverter())))

                // Build SecurityWebFilterChain cho WebFlux.
                .build();
    }

    @Bean
    ReactiveJwtDecoder jwtDecoder(AuthProperties authProperties) {
        // Verify external JWT do user-service phat cho client bang external secret.
        NimbusReactiveJwtDecoder decoder = NimbusReactiveJwtDecoder.withSecretKey(
                        HmacKeyFactory.secretKey(authProperties.externalJwtSecret(), "app.auth.external-jwt-secret"))
                .macAlgorithm(MacAlgorithm.HS256)
                .build();
        // Chi chap nhan dung issuer, subject UUID, va role nam trong danh sach he thong.
        decoder.setJwtValidator(new DelegatingOAuth2TokenValidator<>(
                JwtValidators.createDefaultWithIssuer(authProperties.externalJwtIssuer()),
                subjectValidator(),
                canonicalRolesValidator()
        ));
        return decoder;
    }

    @Bean
    JwtEncoder internalJwtEncoder(AuthProperties authProperties) {
        // Ky internal JWT ngan han gui xuong service bang internal secret cua gateway.
        OctetSequenceKey key = new OctetSequenceKey.Builder(
                HmacKeyFactory.secretKey(authProperties.internalJwtSecret(), "app.auth.internal-jwt-secret"))
                .build();
        return new NimbusJwtEncoder(new ImmutableJWKSet<SecurityContext>(new JWKSet(key)));
    }

    @Bean
    @Order(0) // Apply CORS after Spring Security and before the revocation filter can end the request.
    CorsWebFilter corsWebFilter(AuthProperties authProperties) {
        // Cau hinh CORS cho frontend va localhost dev goi qua gateway.
        CorsConfiguration config = new CorsConfiguration();
        config.setAllowCredentials(true);
        config.setAllowedOriginPatterns(allowedOriginPatterns(authProperties));
        config.setAllowedMethods(CORS_METHODS.stream().map(HttpMethod::name).toList());
        config.setAllowedHeaders(List.of("*"));
        config.setExposedHeaders(CORS_EXPOSED_HEADERS);
        config.setMaxAge(3600L);

        UrlBasedCorsConfigurationSource source = new UrlBasedCorsConfigurationSource();
        source.registerCorsConfiguration("/**", config);
        return new CorsWebFilter(source);
    }

    @Bean
    Converter<Jwt, Mono<AbstractAuthenticationToken>> jwtAuthenticationConverter() {
        // Bien JWT da verify thanh Authentication de authorizeExchange dung duoc roles.
        return jwt -> Mono.just(new JwtAuthenticationToken(jwt, extractAuthorities(jwt), jwt.getSubject()));
    }

    private Collection<GrantedAuthority> extractAuthorities(Jwt jwt) {
        // Delegate sang InternalJwtAuthorities trong common-security.
        return InternalJwtAuthorities.extractAuthorities(jwt);
    }

    private OAuth2TokenValidator<Jwt> canonicalRolesValidator() {
        // Tu choi token khong co role hoac role khong nam trong CanonicalRoles.ALL.
        return jwt -> {
            Set<String> roles = InternalJwtAuthorities.claimRoles(jwt);
            return !roles.isEmpty() && CanonicalRoles.ALL.containsAll(roles)
                    ? OAuth2TokenValidatorResult.success()
                    : OAuth2TokenValidatorResult.failure(new OAuth2Error(
                    "invalid_token", "The token contains an unsupported role", null));
        };
    }

    private OAuth2TokenValidator<Jwt> subjectValidator() {
        // Subject dai dien userId, bat buoc la UUID de tranh token subject tuy y.
        return jwt -> {
            String subject = jwt.getSubject();
            if (subject == null || subject.isBlank()) {
                return OAuth2TokenValidatorResult.failure(new OAuth2Error(
                        "invalid_token", "The subject must be a UUID", null));
            }
            try {
                java.util.UUID.fromString(subject);
                return OAuth2TokenValidatorResult.success();
            } catch (IllegalArgumentException exception) {
                return OAuth2TokenValidatorResult.failure(new OAuth2Error(
                        "invalid_token", "The subject must be a UUID", null));
            }
        };
    }

    private Mono<Void> writeError(
            ServerWebExchange exchange,
            ObjectMapper objectMapper,
            AuthProperties authProperties,
            HttpStatus status,
            String message
    ) {
        // Tra ve JSON loi thay vi response mac dinh cua Spring Security.
        addCorsHeaders(exchange, authProperties);
        exchange.getResponse().setStatusCode(status);
        exchange.getResponse().getHeaders().setContentType(MediaType.APPLICATION_JSON);

        GatewayErrorResponse body = new GatewayErrorResponse(
                LocalDateTime.now(),
                status.value(),
                GatewayErrorMessages.reasonPhrase(status),
                message,
                exchange.getRequest().getPath().value(),
                null,
                null
        );

        try {
            byte[] bytes = objectMapper.writeValueAsBytes(body);
            return exchange.getResponse().writeWith(Mono.just(exchange.getResponse().bufferFactory().wrap(bytes)));
        } catch (JsonProcessingException exception) {
            return Mono.error(exception);
        }
    }

    private void addCorsHeaders(ServerWebExchange exchange, AuthProperties authProperties) {
        // Them CORS vao response loi, neu khong browser co the chan body loi.
        String origin = exchange.getRequest().getHeaders().getOrigin();
        if (origin == null || origin.isBlank() || !isAllowedOrigin(origin, authProperties)) {
            return;
        }

        HttpHeaders headers = exchange.getResponse().getHeaders();
        headers.setAccessControlAllowOrigin(origin);
        headers.setAccessControlAllowCredentials(true);
        headers.setAccessControlAllowMethods(CORS_METHODS);
        headers.setAccessControlAllowHeaders(List.of("*"));
        headers.setAccessControlExposeHeaders(CORS_EXPOSED_HEADERS);
        headers.setAccessControlMaxAge(3600L);
        headers.setVary(List.of(
                HttpHeaders.ORIGIN,
                HttpHeaders.ACCESS_CONTROL_REQUEST_METHOD,
                HttpHeaders.ACCESS_CONTROL_REQUEST_HEADERS
        ));
    }

    private boolean isAllowedOrigin(String origin, AuthProperties authProperties) {
        // Production dung frontendOrigin; localhost/127.0.0.1 danh cho dev frontend.
        return origin.equals(authProperties.frontendOrigin())
                || origin.startsWith("http://localhost:")
                || origin.startsWith("http://127.0.0.1:");
    }

    private List<String> allowedOriginPatterns(AuthProperties authProperties) {
        // Pattern nay duoc CorsWebFilter dung cho request binh thuong.
        return List.of(authProperties.frontendOrigin(), "http://localhost:*", "http://127.0.0.1:*");
    }
}
