package com.ieltspath.commonsecurity.jwt;

import com.ieltspath.commonsecurity.config.InternalJwtProperties;
import org.junit.jupiter.api.Test;
import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.NimbusJwtDecoder;

import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.Base64;
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

class ServiceTokenIssuerTest {
    private static final Instant NOW = Instant.parse("2026-12-10T03:05:00Z");
    private static final String ISSUER = "urn:test:gateway";
    private static final String SECRET = Base64.getEncoder()
            .encodeToString("test-only-internal-jwt-signing-key-32b".getBytes(StandardCharsets.UTF_8));
    private final InternalJwtProperties properties = new InternalJwtProperties(ISSUER, SECRET);
    private final ServiceTokenIssuer issuer = new ServiceTokenIssuer(properties, Clock.fixed(NOW, ZoneOffset.UTC));

    private Jwt decode(String token) {
        NimbusJwtDecoder decoder = NimbusJwtDecoder.withSecretKey(HmacKeyFactory.secretKey(SECRET, "test"))
                .macAlgorithm(MacAlgorithm.HS256).build();
        decoder.setJwtValidator(InternalJwtValidators.internalJwtValidator(ISSUER));
        return decoder.decode(token);
    }

    @Test
    void theTokenIsAcceptedByTheValidatorOfEveryService() {
        Jwt jwt = decode(issuer.token("assessment-service"));

        assertThat(jwt.<String>getClaim("iss")).isEqualTo(ISSUER);
        assertThat(jwt.<List<String>>getClaim("roles")).containsExactly("CUSTOMER");
    }

    @Test
    void theSubjectIsDerivedFromTheServiceNameAndThePeriodIsFiveMinutes() {
        Jwt jwt = decode(issuer.token("notification-service"));

        assertThat(jwt.getSubject()).isEqualTo(
                UUID.nameUUIDFromBytes("notification-service".getBytes(StandardCharsets.UTF_8)).toString());
        assertThat(jwt.getIssuedAt()).isEqualTo(NOW);
        assertThat(jwt.getExpiresAt()).isEqualTo(NOW.plusSeconds(300));
    }

    @Test
    void differentServicesGetDifferentSubjects() {
        assertThat(decode(issuer.token("learning-service")).getSubject())
                .isNotEqualTo(decode(issuer.token("assessment-service")).getSubject());
    }

    @Test
    void theAuthorizationHeaderIsABearerToken() {
        assertThat(issuer.authorizationHeader("learning-service")).startsWith("Bearer ")
                .endsWith(issuer.token("learning-service"));
    }
}
