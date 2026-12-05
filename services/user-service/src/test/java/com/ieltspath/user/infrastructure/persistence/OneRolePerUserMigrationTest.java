package com.ieltspath.user.infrastructure.persistence;

import org.flywaydb.core.Flyway;
import org.flywaydb.core.api.FlywayException;
import org.junit.jupiter.api.Test;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

@Testcontainers(disabledWithoutDocker = true)
class OneRolePerUserMigrationTest {
    @Container
    static final PostgreSQLContainer<?> POSTGRES = new PostgreSQLContainer<>("postgres:15-alpine");

    private static Flyway flyway(String target) {
        var configuration = Flyway.configure().dataSource(POSTGRES.getJdbcUrl(), POSTGRES.getUsername(), POSTGRES.getPassword())
                .locations("classpath:db/migration").cleanDisabled(false);
        if (target != null) {
            configuration.target(target);
        }
        return configuration.load();
    }

    @Test
    void theDatabaseRefusesASecondRoleForTheSameUser() throws Exception {
        Flyway flyway = flyway(null);
        flyway.clean();
        flyway.migrate();
        UUID user = UUID.randomUUID();
        try (Connection connection = connection(); Statement statement = connection.createStatement()) {
            addUser(statement, user);
            grant(statement, user, "CUSTOMER");

            assertThrows(SQLException.class, () -> grant(statement, user, "ADMIN"));
            assertEquals(1, roleCount(statement, user));
        }
    }

    @Test
    void stopsAndNamesTheAccountsThatStillHoldSeveralRoles() throws Exception {
        flyway(null).clean();
        flyway("27").migrate();
        UUID single = UUID.randomUUID();
        UUID several = UUID.randomUUID();
        try (Connection connection = connection(); Statement statement = connection.createStatement()) {
            addUser(statement, single);
            grant(statement, single, "CUSTOMER");
            addUser(statement, several);
            grant(statement, several, "ADMIN");
            grant(statement, several, "SALES_STAFF");
        }

        FlywayException failure = assertThrows(FlywayException.class, () -> flyway(null).migrate());
        assertTrue(failure.getMessage().contains(several + "@example.com"), failure.getMessage());
        assertTrue(failure.getMessage().contains("ADMIN, SALES_STAFF"), failure.getMessage());
        assertTrue(!failure.getMessage().contains(single + "@example.com"), failure.getMessage());

        try (Connection connection = connection(); Statement statement = connection.createStatement()) {
            assertEquals(2, roleCount(statement, several));
            statement.executeUpdate("DELETE FROM user_roles WHERE user_id = '" + several
                    + "' AND role_id = (SELECT id FROM roles WHERE name = 'SALES_STAFF')");
        }

        flyway(null).migrate();
        try (Connection connection = connection(); Statement statement = connection.createStatement()) {
            assertEquals(1, roleCount(statement, several));
            assertEquals(1, roleCount(statement, single));
        }
    }

    private static void addUser(Statement statement, UUID id) throws SQLException {
        statement.executeUpdate("INSERT INTO users (id, email, full_name, password_hash, status) VALUES ('"
                + id + "', '" + id + "@example.com', 'Test User', 'hash', 'ACTIVE')");
    }

    private static void grant(Statement statement, UUID userId, String role) throws SQLException {
        statement.executeUpdate("INSERT INTO user_roles (user_id, role_id) SELECT '" + userId
                + "', id FROM roles WHERE name = '" + role + "'");
    }

    private static int roleCount(Statement statement, UUID userId) throws SQLException {
        try (var rows = statement.executeQuery("SELECT count(*) FROM user_roles WHERE user_id = '" + userId + "'")) {
            rows.next();
            return rows.getInt(1);
        }
    }

    private static Connection connection() throws SQLException {
        return DriverManager.getConnection(POSTGRES.getJdbcUrl(), POSTGRES.getUsername(), POSTGRES.getPassword());
    }
}