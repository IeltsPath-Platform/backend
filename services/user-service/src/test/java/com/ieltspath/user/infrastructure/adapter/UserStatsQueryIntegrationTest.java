package com.ieltspath.user.infrastructure.adapter;

import com.ieltspath.user.infrastructure.persistence.repository.UserJpaRepository;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.jdbc.AutoConfigureTestDatabase;
import org.springframework.boot.test.autoconfigure.orm.jpa.DataJpaTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.stream.Collectors;

import static org.assertj.core.api.Assertions.assertThat;

@Testcontainers(disabledWithoutDocker = true)
@DataJpaTest(properties = {"spring.cloud.config.enabled=false", "spring.jpa.hibernate.ddl-auto=validate"})
@AutoConfigureTestDatabase(replace = AutoConfigureTestDatabase.Replace.NONE)
class UserStatsQueryIntegrationTest {
    @Container
    private static final PostgreSQLContainer<?> POSTGRES = new PostgreSQLContainer<>("postgres:15-alpine");

    @DynamicPropertySource
    static void datasource(DynamicPropertyRegistry registry) {
        registry.add("spring.datasource.url", POSTGRES::getJdbcUrl);
        registry.add("spring.datasource.username", POSTGRES::getUsername);
        registry.add("spring.datasource.password", POSTGRES::getPassword);
    }

    @Autowired
    UserJpaRepository users;
    @Autowired
    JdbcTemplate jdbc;

    @Test
    void countsAccountsByStatusAndRoleWithoutDeletedOnes() {
        Map<String, Long> statusBefore = counts(users.countGroupedByStatus());
        Map<String, Long> roleBefore = counts(users.countGroupedByRole());
        account("ACTIVE", "EXAMINER");
        account("LOCKED", "EXAMINER");
        account("DELETED", "EXAMINER");

        Map<String, Long> status = counts(users.countGroupedByStatus());
        Map<String, Long> role = counts(users.countGroupedByRole());

        assertThat(status.get("ACTIVE") - statusBefore.getOrDefault("ACTIVE", 0L)).isEqualTo(1);
        assertThat(status.get("LOCKED") - statusBefore.getOrDefault("LOCKED", 0L)).isEqualTo(1);
        assertThat(status).doesNotContainKey("DELETED");
        assertThat(role.get("EXAMINER") - roleBefore.getOrDefault("EXAMINER", 0L)).isEqualTo(2);
    }

    private void account(String status, String role) {
        UUID id = UUID.randomUUID();
        jdbc.update("INSERT INTO users (id, email, full_name, password_hash, status) VALUES (?, ?, 'Test User', 'hash', ?)",
                id, id + "@example.com", status);
        jdbc.update("INSERT INTO user_roles (user_id, role_id) SELECT ?, id FROM roles WHERE name = ?", id, role);
    }

    private static Map<String, Long> counts(List<Object[]> rows) {
        return rows.stream().collect(Collectors.toMap(row -> (String) row[0], row -> ((Number) row[1]).longValue()));
    }
}
