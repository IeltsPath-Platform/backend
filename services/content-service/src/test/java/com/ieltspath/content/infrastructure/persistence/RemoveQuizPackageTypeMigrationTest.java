package com.ieltspath.content.infrastructure.persistence;

import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.Test;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.DriverManagerDataSource;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/** Packages of the removed QUIZ type are deleted with their versions; every other type is kept and QUIZ can no longer be stored. */
@Testcontainers(disabledWithoutDocker = true)
class RemoveQuizPackageTypeMigrationTest {
    @Container
    private static final PostgreSQLContainer<?> POSTGRES = new PostgreSQLContainer<>("postgres:15-alpine");

    @Test
    void quizPackagesAreDeletedWithTheirVersionsAndTheTypeIsClosed() {
        var dataSource = new DriverManagerDataSource(POSTGRES.getJdbcUrl(), POSTGRES.getUsername(), POSTGRES.getPassword());
        Flyway.configure().dataSource(dataSource).locations("classpath:db/migration").target("163").load().migrate();
        JdbcTemplate jdbc = new JdbcTemplate(dataSource);
        UUID quiz = insertPackage(jdbc, "QUIZ");
        UUID mock = insertPackage(jdbc, "MOCK_TEST");

        Flyway.configure().dataSource(dataSource).locations("classpath:db/migration").load().migrate();

        assertThat(exists(jdbc, "content_packages", quiz)).isFalse();
        assertThat(jdbc.queryForObject("SELECT count(*) FROM content_package_versions WHERE package_id = ?",
                Integer.class, quiz)).isZero();
        assertThat(exists(jdbc, "content_packages", mock)).isTrue();
        assertThat(jdbc.queryForObject("SELECT count(*) FROM content_package_versions WHERE package_id = ?",
                Integer.class, mock)).isEqualTo(1);
        assertThatThrownBy(() -> insertPackage(jdbc, "QUIZ")).isInstanceOf(DataIntegrityViolationException.class);
    }

    private static UUID insertPackage(JdbcTemplate jdbc, String type) {
        UUID id = UUID.randomUUID();
        jdbc.update("INSERT INTO content_packages(id, code, title, package_type, status) VALUES (?, ?, 'Package', ?, 'DRAFT')",
                id, "RQ-" + id, type);
        jdbc.update("INSERT INTO content_package_versions(id, package_id, version_number) VALUES (?, ?, 1)",
                UUID.randomUUID(), id);
        return id;
    }

    private static boolean exists(JdbcTemplate jdbc, String table, UUID id) {
        return jdbc.queryForObject("SELECT count(*) FROM " + table + " WHERE id = ?", Integer.class, id) > 0;
    }
}
