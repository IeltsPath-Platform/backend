package com.ieltspath.user.infrastructure.adapter;

import com.ieltspath.user.domain.aggregate.RefreshToken;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.jdbc.AutoConfigureTestDatabase;
import org.springframework.boot.test.autoconfigure.orm.jpa.DataJpaTest;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

import java.time.LocalDateTime;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Revocations run against the real schema: the database only accepts the reasons listed in
 * {@code chk_refresh_tokens_revoked_reason}, so a reason the code writes but the check lacks fails every such request.
 */
@Testcontainers(disabledWithoutDocker = true)
@DataJpaTest(properties = {"spring.cloud.config.enabled=false", "spring.jpa.hibernate.ddl-auto=validate"})
@AutoConfigureTestDatabase(replace = AutoConfigureTestDatabase.Replace.NONE)
@Import(RefreshTokenRepositoryAdapter.class)
class RefreshTokenRevocationIntegrationTest {
    @Container
    private static final PostgreSQLContainer<?> POSTGRES = new PostgreSQLContainer<>("postgres:15-alpine");

    @DynamicPropertySource
    static void datasource(DynamicPropertyRegistry registry) {
        registry.add("spring.datasource.url", POSTGRES::getJdbcUrl);
        registry.add("spring.datasource.username", POSTGRES::getUsername);
        registry.add("spring.datasource.password", POSTGRES::getPassword);
    }

    @Autowired
    RefreshTokenRepositoryAdapter tokens;
    @Autowired
    JdbcTemplate jdbc;

    @Test
    void deletingAnAccountRevokesEverySessionOfTheUser() {
        UUID userId = newUser();
        RefreshToken phone = activeToken(userId);
        RefreshToken laptop = activeToken(userId);

        int revoked = tokens.revokeAllActiveForUser(userId, LocalDateTime.now(), "ACCOUNT_DELETED");

        assertThat(revoked).isEqualTo(2);
        assertThat(reasonOf(phone)).isEqualTo("ACCOUNT_DELETED");
        assertThat(reasonOf(laptop)).isEqualTo("ACCOUNT_DELETED");
    }

    /** Every reason user-service passes to a revocation; add a new one here when the code starts writing it. */
    @ParameterizedTest
    @ValueSource(strings = {"ROTATED", "LOGOUT", "PASSWORD_CHANGE", "PASSWORD_RESET", "GOOGLE_LINK", "SESSION_REVOKED",
            "REUSE_DETECTED", "ADMIN", "ACCOUNT_DELETED"})
    void everyRevocationReasonTheCodeWritesIsAccepted(String reason) {
        RefreshToken token = activeToken(newUser());

        tokens.revokeFamily(token.getFamilyId(), LocalDateTime.now(), reason);

        assertThat(reasonOf(token)).isEqualTo(reason);
    }

    private UUID newUser() {
        UUID id = UUID.randomUUID();
        jdbc.update("INSERT INTO users (id, email, full_name, password_hash, status) VALUES (?, ?, 'Test User', 'hash', 'ACTIVE')",
                id, id + "@example.com");
        return id;
    }

    private RefreshToken activeToken(UUID userId) {
        LocalDateTime now = LocalDateTime.now();
        return tokens.save(RefreshToken.builder()
                .userId(userId)
                .tokenHash(UUID.randomUUID().toString())
                .expiresAt(now.plusDays(30))
                .familyId(UUID.randomUUID())
                .sessionStartedAt(now)
                .lastUsedAt(now)
                .build());
    }

    private String reasonOf(RefreshToken token) {
        return jdbc.queryForObject("SELECT revoked_reason FROM refresh_tokens WHERE id = ?", String.class, token.getId());
    }
}
