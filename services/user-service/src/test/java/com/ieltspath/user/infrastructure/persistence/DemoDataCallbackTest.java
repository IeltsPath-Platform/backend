package com.ieltspath.user.infrastructure.persistence;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.datatype.jsr310.JavaTimeModule;
import com.ieltspath.events.user.UserEmailVerificationStateV1;
import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.Test;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Testcontainers;

import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;

/** The test accounts the demo-data callback writes: one per role and one per learner state. */
@Testcontainers(disabledWithoutDocker = true)
class DemoDataCallbackTest {

    private static Flyway flyway(PostgreSQLContainer<?> postgres, boolean demoData) {
        return Flyway.configure().dataSource(postgres.getJdbcUrl(), postgres.getUsername(), postgres.getPassword())
                .locations("classpath:db/migration", "classpath:db/callback").outOfOrder(true)
                .placeholders(Map.of("demoData", String.valueOf(demoData))).load();
    }

    @Test
    void everyRoleAndLearnerStateGetsOneAccountOnce() throws Exception {
        try (PostgreSQLContainer<?> postgres = new PostgreSQLContainer<>("postgres:15-alpine")) {
            postgres.start();
            flyway(postgres, false).migrate();
            assertEquals(0, count(postgres, "SELECT count(*) FROM users"));

            flyway(postgres, true).migrate();
            flyway(postgres, true).migrate();

            // Eighteen accounts to sign in with, and forty learners without a password that only fill the administrator's lists.
            assertEquals(18, count(postgres, "SELECT count(*) FROM users WHERE email LIKE '%@ielts.demo' AND password_hash IS NOT NULL"));
            assertEquals(40, count(postgres, "SELECT count(*) FROM users WHERE email LIKE 'hocvien%@ielts.demo' AND password_hash IS NULL"));
            assertEquals(58, count(postgres, "SELECT count(*) FROM user_roles"));
            assertEquals(1, roleHolders(postgres, "ADMIN"));
            assertEquals(1, roleHolders(postgres, "CONTENT_AUTHOR"));
            assertEquals(8, roleHolders(postgres, "EXAMINER"));
            assertEquals(1, roleHolders(postgres, "STAFF_MANAGER"));
            assertEquals(2, roleHolders(postgres, "SALES_STAFF"));
            assertEquals(45, roleHolders(postgres, "CUSTOMER"));
            assertEquals(8, count(postgres, "SELECT count(*) FROM examiner_profiles"));
            // The center's six lecturers carry their own photo, and every examiner has a band.
            assertEquals(6, count(postgres, "SELECT count(*) FROM learner_profiles WHERE avatar_reference LIKE '%/avatars/lecturers/%'"));
            assertEquals(0, count(postgres, "SELECT count(*) FROM examiner_profiles WHERE ielts_band IS NULL"));
            // Only those six are listed to learners, not the two test examiners.
            assertEquals(6, count(postgres, "SELECT count(*) FROM examiner_profiles WHERE accepting_submissions"));
            // Every account is verified and active except the two that test those states.
            assertEquals(1, count(postgres, "SELECT count(*) FROM users WHERE email_verified_at IS NULL "
                    + "AND email = 'unverified@ielts.demo'"));
            assertEquals(57, count(postgres, "SELECT count(*) FROM users WHERE email_verified_at IS NOT NULL"));
            assertEquals(1, count(postgres, "SELECT count(*) FROM users WHERE status = 'LOCKED' AND email = 'locked@ielts.demo'"));
            // The demo administrator is the one root administrator.
            assertEquals(1, count(postgres, "SELECT count(*) FROM users WHERE root_admin"));
            assertEquals(1, count(postgres, "SELECT count(*) FROM users WHERE root_admin AND email = 'admin@ielts.demo'"));

            // Every account to sign in with (including examiners) gets one contact outbox event, idempotently.
            assertEquals(18, count(postgres, "SELECT count(*) FROM outbox_events WHERE event_type = 'user.email-verification-state.v1' AND status = 'PENDING'"));
            String examinerPayload = queryString(postgres,
                    "SELECT payload FROM outbox_events WHERE aggregate_id = '00000000-0000-0000-0000-000000001003' AND event_type = 'user.email-verification-state.v1'");
            ObjectMapper mapper = new ObjectMapper().registerModule(new JavaTimeModule());
            UserEmailVerificationStateV1 event = mapper.readValue(examinerPayload, UserEmailVerificationStateV1.class);
            assertEquals("examiner1@ielts.demo", event.email());
            assertEquals("Giám khảo Lan Phương", event.displayName());
            assertEquals(true, event.verified());

            // The user screen has a sign-in history to show, with the refusal that follows the lock.
            assertEquals(8, count(postgres, "SELECT count(*) FROM login_history"));
            assertEquals(1, count(postgres, "SELECT count(*) FROM login_history h JOIN users u ON u.id = h.user_id "
                    + "WHERE u.email = 'locked@ielts.demo' AND h.failure_reason = 'ACCOUNT_LOCKED'"));
        }
    }

    @Test
    void v32BackfillEnqueuesExistingExaminerAccountsIntoOutbox() throws Exception {
        try (PostgreSQLContainer<?> postgres = new PostgreSQLContainer<>("postgres:15-alpine")) {
            postgres.start();
            Flyway.configure().dataSource(postgres.getJdbcUrl(), postgres.getUsername(), postgres.getPassword())
                    .locations("classpath:db/migration").target("31").load().migrate();
            try (Connection connection = connection(postgres); Statement statement = connection.createStatement()) {
                statement.executeUpdate("INSERT INTO users (id, email, full_name, password_hash, status, email_verified_at) VALUES "
                        + "('00000000-0000-0000-0000-000000009999', 'st-examiner2@ielts.demo', 'Examiner Two', 'x', 'ACTIVE', now())");
            }

            Flyway.configure().dataSource(postgres.getJdbcUrl(), postgres.getUsername(), postgres.getPassword())
                    .locations("classpath:db/migration").load().migrate();

            assertEquals(1, count(postgres,
                    "SELECT count(*) FROM outbox_events WHERE aggregate_id = '00000000-0000-0000-0000-000000009999' AND event_type = 'user.email-verification-state.v1'"));
            String payload = queryString(postgres,
                    "SELECT payload FROM outbox_events WHERE aggregate_id = '00000000-0000-0000-0000-000000009999' AND event_type = 'user.email-verification-state.v1'");
            ObjectMapper mapper = new ObjectMapper().registerModule(new JavaTimeModule());
            UserEmailVerificationStateV1 event = mapper.readValue(payload, UserEmailVerificationStateV1.class);
            assertEquals("st-examiner2@ielts.demo", event.email());
            assertEquals("Examiner Two", event.displayName());
        }
    }

    @Test
    void anOlderAccountHoldingASeededIdOrEmailGetsNoRole() throws Exception {
        try (PostgreSQLContainer<?> postgres = new PostgreSQLContainer<>("postgres:15-alpine")) {
            postgres.start();
            flyway(postgres, false).migrate();
            try (Connection connection = connection(postgres); Statement statement = connection.createStatement()) {
                statement.executeUpdate("INSERT INTO users (id, email, full_name, password_hash, status) VALUES "
                        + "('00000000-0000-0000-0000-000000001001', 'someone@example.com', 'Someone', 'x', 'ACTIVE'), "
                        + "('00000000-0000-0000-0000-00000000aaaa', 'author@ielts.demo', 'Author', 'x', 'ACTIVE')");
            }

            flyway(postgres, true).migrate();

            assertEquals(0, roleHolders(postgres, "ADMIN"));
            assertEquals(0, roleHolders(postgres, "CONTENT_AUTHOR"));
            assertEquals(0, count(postgres, "SELECT count(*) FROM users WHERE root_admin"));
            assertEquals(56, count(postgres, "SELECT count(*) FROM user_roles"));
        }
    }

    private static long roleHolders(PostgreSQLContainer<?> postgres, String role) throws SQLException {
        return count(postgres, "SELECT count(*) FROM user_roles ur JOIN roles r ON r.id = ur.role_id WHERE r.name = '" + role + "'");
    }

    private static long count(PostgreSQLContainer<?> postgres, String sql) throws SQLException {
        try (Connection connection = connection(postgres);
             Statement statement = connection.createStatement();
             ResultSet row = statement.executeQuery(sql)) {
            row.next();
            return row.getLong(1);
        }
    }

    private static String queryString(PostgreSQLContainer<?> postgres, String sql) throws SQLException {
        try (Connection connection = connection(postgres);
             Statement statement = connection.createStatement();
             ResultSet row = statement.executeQuery(sql)) {
            row.next();
            return row.getString(1);
        }
    }

    private static Connection connection(PostgreSQLContainer<?> postgres) throws SQLException {
        return DriverManager.getConnection(postgres.getJdbcUrl(), postgres.getUsername(), postgres.getPassword());
    }
}
