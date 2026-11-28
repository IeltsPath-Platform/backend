package com.ieltspath.user.infrastructure.persistence;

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

/** The demo accounts the demo-data callback writes are verified, so every demo flow that needs a verified email works. */
@Testcontainers(disabledWithoutDocker = true)
class DemoDataCallbackTest {
    private static final String DEMO_ACCOUNTS = "('00000000-0000-0000-0000-000000000001', '00000000-0000-0000-0000-000000000002', "
            + "'00000000-0000-0000-0000-000000000003', '00000000-0000-0000-0000-000000000004')";

    private static Flyway flyway(PostgreSQLContainer<?> postgres, boolean demoData) {
        return Flyway.configure().dataSource(postgres.getJdbcUrl(), postgres.getUsername(), postgres.getPassword())
                .locations("classpath:db/migration", "classpath:db/callback").outOfOrder(true)
                .placeholders(Map.of("demoData", String.valueOf(demoData))).load();
    }

    @Test
    void aNewDemoDatabaseHasEveryDemoAccountVerified() throws Exception {
        try (PostgreSQLContainer<?> postgres = new PostgreSQLContainer<>("postgres:15-alpine")) {
            postgres.start();
            flyway(postgres, false).migrate();
            assertEquals(0, count(postgres, "SELECT count(*) FROM users"));

            flyway(postgres, true).migrate();
            flyway(postgres, true).migrate();

            assertEquals(4, count(postgres, "SELECT count(*) FROM users WHERE id IN " + DEMO_ACCOUNTS
                    + " AND email_verified_at IS NOT NULL"));
            assertEquals(0, count(postgres, "SELECT count(*) FROM users WHERE email LIKE 'rival%@ielts.demo' "
                    + "AND email_verified_at IS NULL"));
        }
    }

    @Test
    void anUnverifiedDemoLearnerFromAnEarlierSeedIsVerifiedOnlyWhileItKeepsTheDemoAddress() throws Exception {
        try (PostgreSQLContainer<?> postgres = new PostgreSQLContainer<>("postgres:15-alpine")) {
            postgres.start();
            Flyway.configure().dataSource(postgres.getJdbcUrl(), postgres.getUsername(), postgres.getPassword())
                    .locations("classpath:db/migration").load().migrate();
            try (Connection connection = connection(postgres); Statement statement = connection.createStatement()) {
                statement.executeUpdate("INSERT INTO users (id, email, full_name, password_hash, status) VALUES "
                        + "('00000000-0000-0000-0000-000000000001', 'learner@ielts.demo', 'Demo Learner', 'x', 'ACTIVE'), "
                        + "('00000000-0000-0000-0000-000000000002', 'changed@example.com', 'Demo Admin', 'x', 'ACTIVE')");
            }

            flyway(postgres, true).migrate();

            assertEquals(1, count(postgres, "SELECT count(*) FROM users WHERE id = '00000000-0000-0000-0000-000000000001' "
                    + "AND email_verified_at IS NOT NULL"));
            assertEquals(1, count(postgres, "SELECT count(*) FROM users WHERE id = '00000000-0000-0000-0000-000000000002' "
                    + "AND email_verified_at IS NULL"));
        }
    }

    private static long count(PostgreSQLContainer<?> postgres, String sql) throws SQLException {
        try (Connection connection = connection(postgres);
             Statement statement = connection.createStatement();
             ResultSet row = statement.executeQuery(sql)) {
            row.next();
            return row.getLong(1);
        }
    }

    private static Connection connection(PostgreSQLContainer<?> postgres) throws SQLException {
        return DriverManager.getConnection(postgres.getJdbcUrl(), postgres.getUsername(), postgres.getPassword());
    }
}
