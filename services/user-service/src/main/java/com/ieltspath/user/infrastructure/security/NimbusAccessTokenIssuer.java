package com.ieltspath.user.infrastructure.security;

import com.ieltspath.user.application.port.AccessTokenIssuer;
import com.ieltspath.user.config.AuthTokenProperties;
import com.ieltspath.user.domain.aggregate.User;
import lombok.RequiredArgsConstructor;
import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import org.springframework.security.oauth2.jwt.JwsHeader;
import org.springframework.security.oauth2.jwt.JwtClaimsSet;
import org.springframework.security.oauth2.jwt.JwtEncoder;
import org.springframework.security.oauth2.jwt.JwtEncoderParameters;
import org.springframework.stereotype.Component;

import java.time.Instant;
import java.util.UUID;

/** Signs access tokens with Nimbus (HS256); the claims and the lifetime are the ones the Gateway and services expect. */
@Component
@RequiredArgsConstructor
public class NimbusAccessTokenIssuer implements AccessTokenIssuer {
    private final JwtEncoder jwtEncoder;
    private final AuthTokenProperties properties;

    @Override
    public String createAccessToken(User user, UUID sessionId) {
        Instant issuedAt = Instant.now();
        Instant expiresAt = Instant.now().plusSeconds(properties.accessTokenMaxAgeSeconds());
        JwtClaimsSet claims = JwtClaimsSet.builder()
                .issuer(properties.externalJwtIssuer())
                .issuedAt(issuedAt)
                .expiresAt(expiresAt)
                .subject(user.getId().toString())
                .id(UUID.randomUUID().toString())
                .claim("sid", sessionId.toString())
                .claim("roles", user.getRoles().stream()
                        .map(role -> role.getName().name())
                        .sorted()
                        .toList())
                .build();
        JwsHeader header = JwsHeader.with(MacAlgorithm.HS256).build();
        return jwtEncoder.encode(JwtEncoderParameters.from(header, claims)).getTokenValue();
    }
}
