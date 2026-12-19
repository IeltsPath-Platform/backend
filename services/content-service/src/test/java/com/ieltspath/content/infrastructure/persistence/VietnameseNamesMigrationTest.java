package com.ieltspath.content.infrastructure.persistence;

import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.ArrayList;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

/** Learners read these names on screen, so the seeded catalog must not bring an English one back. */
@Testcontainers
class VietnameseNamesMigrationTest {
    private static final String NO_VIETNAMESE_LETTER =
            " !~* '[àáảãạăằắẳẵặâầấẩẫậèéẻẽẹêềếểễệìíỉĩịòóỏõọôồốổỗộơờớởỡợùúủũụưừứửữựỳýỷỹỵđ]'";

    @Container
    private static final PostgreSQLContainer<?> POSTGRES = new PostgreSQLContainer<>("postgres:15-alpine");

    @BeforeAll
    static void migrate() {
        Flyway.configure()
                .dataSource(POSTGRES.getJdbcUrl(), POSTGRES.getUsername(), POSTGRES.getPassword())
                .locations("classpath:db/migration")
                .load()
                .migrate();
    }

    @Test
    void everyKnowledgePointHasAVietnameseName() throws Exception {
        // "False hay Not Given" is Vietnamese without any accented letter.
        assertThat(texts("SELECT code FROM knowledge_points WHERE name" + NO_VIETNAMESE_LETTER))
                .containsOnly("TFNG_FALSE_VS_NOT_GIVEN");
    }

    @Test
    void everyCanDoStatementIsVietnamese() throws Exception {
        assertThat(texts("SELECT code FROM knowledge_points WHERE can_do" + NO_VIETNAMESE_LETTER)).isEmpty();
    }

    @Test
    void everyTopicHasAVietnameseNameExceptTheExamTermTrueFalseNotGiven() throws Exception {
        assertThat(texts("SELECT code FROM topics WHERE name" + NO_VIETNAMESE_LETTER)).containsOnly("TFNG_SKILLS");
    }

    @Test
    void noTwoActiveKnowledgePointsOfOneSkillShareAName() throws Exception {
        assertThat(texts("""
                SELECT name FROM knowledge_points WHERE status = 'ACTIVE' AND code NOT LIKE 'TRAP%'
                GROUP BY skill, name HAVING count(*) > 1
                """)).isEmpty();
    }

    private static List<String> texts(String sql) throws SQLException {
        try (Connection connection = DriverManager.getConnection(
                     POSTGRES.getJdbcUrl(), POSTGRES.getUsername(), POSTGRES.getPassword());
             Statement statement = connection.createStatement();
             ResultSet result = statement.executeQuery(sql)) {
            List<String> values = new ArrayList<>();
            while (result.next()) {
                values.add(result.getString(1));
            }
            return values;
        }
    }
}
