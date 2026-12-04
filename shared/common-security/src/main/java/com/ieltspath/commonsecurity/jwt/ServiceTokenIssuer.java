package com.ieltspath.commonsecurity.jwt;

import com.ieltspath.commonsecurity.config.InternalJwtProperties;
import com.nimbusds.jose.JWSAlgorithm;
import com.nimbusds.jose.jwk.JWKSet;
import com.nimbusds.jose.jwk.OctetSequenceKey;
import com.nimbusds.jose.jwk.source.ImmutableJWKSet;
import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import org.springframework.security.oauth2.jwt.JwsHeader;
import org.springframework.security.oauth2.jwt.JwtClaimsSet;
import org.springframework.security.oauth2.jwt.JwtEncoder;
import org.springframework.security.oauth2.jwt.JwtEncoderParameters;
import org.springframework.security.oauth2.jwt.NimbusJwtEncoder;

import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

/**
 * Signs a short-lived, least-privilege internal token for the calls a service makes when no user's request is running
 * (a scheduled job, a message consumer). The token names the calling service, through a subject derived from its name,
 * and carries only the {@code CUSTOMER} role; it holds no user identity, so only reads that need none may use it.
 */
public class ServiceTokenIssuer {
    static final Duration LIFETIME = Duration.ofMinutes(5);
    private static final String BEARER = "Bearer ";

    private final InternalJwtProperties properties;
    private final JwtEncoder encoder;
    private final Clock clock;

    public ServiceTokenIssuer(InternalJwtProperties properties, Clock clock) {
        this.properties = properties;
        this.clock = clock;
        OctetSequenceKey key = new OctetSequenceKey.Builder(
                HmacKeyFactory.secretKey(properties.internalJwtSecret(), "app.auth.internal-jwt-secret"))
                .algorithm(JWSAlgorithm.HS256).build();
        this.encoder = new NimbusJwtEncoder(new ImmutableJWKSet<>(new JWKSet(key)));
    }

    /** The compact token for the named service, for example {@code assessment-service}. */
    public String token(String serviceName) {
        Instant now = clock.instant();
        JwtClaimsSet claims = JwtClaimsSet.builder().issuer(properties.internalJwtIssuer())
                .subject(UUID.nameUUIDFromBytes(serviceName.getBytes(StandardCharsets.UTF_8)).toString())
                .issuedAt(now).expiresAt(now.plus(LIFETIME)).claim("roles", List.of("CUSTOMER")).build();
        return encoder.encode(JwtEncoderParameters.from(JwsHeader.with(MacAlgorithm.HS256).build(), claims))
                .getTokenValue();
    }

    /** The value of an {@code Authorization} header carrying {@link #token}. */
    public String authorizationHeader(String serviceName) {
        return BEARER + token(serviceName);
    }
}
