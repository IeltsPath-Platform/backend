package com.ieltspath.commonsecurity.jwt;

import com.ieltspath.commonsecurity.config.InternalJwtProperties;
import org.junit.jupiter.api.Test;
import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtIssuerValidator;
import org.springframework.security.oauth2.jwt.JwtTimestampValidator;
import org.springframework.security.oauth2.jwt.JwtValidationException;
import org.springframework.security.oauth2.jwt.JwtValidators;
import org.springframework.security.oauth2.jwt.NimbusJwtDecoder;

import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.Base64;
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class ServiceTokenIssuerTest {
    private static final Instant NOW = Instant.parse("2026-12-10T03:05:00Z");
    private static final String ISSUER = "urn:test:gateway";
    private static final String SECRET = Base64.getEncoder()
            .encodeToString("test-only-internal-jwt-signing-key-32b".getBytes(StandardCharsets.UTF_8));
    private final InternalJwtProperties properties = new InternalJwtProperties(ISSUER, SECRET);
    private final Clock clock = Clock.fixed(NOW, ZoneOffset.UTC);
    private final ServiceTokenIssuer issuer = new ServiceTokenIssuer(properties, clock);

    private Jwt decode(String token) {
        return decode(token, clock);
    }

    private Jwt decode(String token, Clock validationClock) {
        NimbusJwtDecoder decoder = NimbusJwtDecoder.withSecretKey(HmacKeyFactory.secretKey(SECRET, "test"))
                .macAlgorithm(MacAlgorithm.HS256).build();
        JwtTimestampValidator timestamps = new JwtTimestampValidator();
        timestamps.setClock(validationClock);
        // Keep the internal validator's rules, with the timestamp clock controlled by this test.
        decoder.setJwtValidator(JwtValidators.createDefaultWithValidators(timestamps, new JwtIssuerValidator(ISSUER),
                InternalJwtValidators.subjectValidator(), InternalJwtValidators.canonicalRolesValidator()));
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
    void anExpiredTokenIsRejectedAfterTheAllowedClockSkew() {
        String token = issuer.token("assessment-service");

        assertThatThrownBy(() -> decode(token, Clock.offset(clock, Duration.ofMinutes(7))))
                .isInstanceOf(JwtValidationException.class)
                .hasMessageContaining("Jwt expired");
    }

    @Test
    void theAuthorizationHeaderIsABearerToken() {
        assertThat(issuer.authorizationHeader("learning-service")).startsWith("Bearer ")
                .endsWith(issuer.token("learning-service"));
    }
}
