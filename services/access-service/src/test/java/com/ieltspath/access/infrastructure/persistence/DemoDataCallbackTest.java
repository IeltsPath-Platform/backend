package com.ieltspath.access.infrastructure.persistence;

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

/** The access state of the test accounts: verified emails, the 1000-point wallets and the 90-day Premium. */
@Testcontainers(disabledWithoutDocker = true)
class DemoDataCallbackTest {
    private static final String POINTS = "00000000-0000-0000-0000-000000001012";
    private static final String PREMIUM = "00000000-0000-0000-0000-000000001013";

    private static Flyway flyway(PostgreSQLContainer<?> postgres, boolean demoData) {
        return Flyway.configure().dataSource(postgres.getJdbcUrl(), postgres.getUsername(), postgres.getPassword())
                .locations("classpath:db/migration", "classpath:db/callback")
                .placeholders(Map.of("demoData", String.valueOf(demoData))).load();
    }

    @Test
    void theTestAccountsGetTheirAccessStateOnce() throws Exception {
        try (PostgreSQLContainer<?> postgres = new PostgreSQLContainer<>("postgres:15-alpine")) {
            postgres.start();
            flyway(postgres, false).migrate();
            assertEquals(0, count(postgres, "SELECT count(*) FROM user_email_verification_state"));
            assertEquals(0, count(postgres, "SELECT count(*) FROM point_wallets"));
            assertEquals(0, count(postgres, "SELECT count(*) FROM subscriptions"));

            flyway(postgres, true).migrate();
            flyway(postgres, true).migrate();

            assertEquals(12, count(postgres, "SELECT count(*) FROM user_email_verification_state"));
            assertEquals(1, count(postgres, "SELECT count(*) FROM user_email_verification_state WHERE NOT verified"));
            assertEquals(1000, count(postgres, "SELECT balance FROM point_wallets WHERE user_id = '" + POINTS + "'"));
            assertEquals(1000, count(postgres, "SELECT balance FROM point_wallets WHERE user_id = '" + PREMIUM + "'"));
            assertEquals(2, count(postgres, "SELECT count(*) FROM point_ledger_entries"));
            assertEquals(2, count(postgres, "SELECT count(*) FROM point_wallets"));
            assertEquals(1, count(postgres, "SELECT count(*) FROM subscriptions s JOIN plans p ON p.id = s.plan_id "
                    + "WHERE s.user_id = '" + PREMIUM + "' AND p.code = 'PREMIUM' AND s.status = 'ACTIVE' "
                    + "AND s.human_grading_credits_total = 12 AND s.ends_at - s.starts_at = interval '90 days'"));
            assertEquals(1, count(postgres, "SELECT count(*) FROM subscriptions"));
        }
    }

    private static long count(PostgreSQLContainer<?> postgres, String sql) throws SQLException {
        try (Connection connection = DriverManager.getConnection(postgres.getJdbcUrl(), postgres.getUsername(),
                postgres.getPassword());
             Statement statement = connection.createStatement();
             ResultSet row = statement.executeQuery(sql)) {
            row.next();
            return row.getLong(1);
        }
    }
}
