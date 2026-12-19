package com.ieltspath.library.infrastructure.persistence;

import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.DriverManagerDataSource;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;

/** The vocabulary notebook the demo-data callback writes for two test learners. */
@Testcontainers(disabledWithoutDocker = true)
class DemoDataCallbackTest {
    private static final String PREMIUM = "'00000000-0000-0000-0000-000000001013'";

    @Container
    static final PostgreSQLContainer<?> POSTGRES = new PostgreSQLContainer<>("postgres:15-alpine");

    private final DriverManagerDataSource dataSource = new DriverManagerDataSource(
            POSTGRES.getJdbcUrl(), POSTGRES.getUsername(), POSTGRES.getPassword());
    private final JdbcTemplate jdbc = new JdbcTemplate(dataSource);

    @Test
    void notebookIsWrittenOnceAndKeepsWhatTheLearnerChanged() {
        migrate(false);
        assertEquals(0, count("SELECT count(*) FROM flashcards"));

        migrate(true);
        assertNotebook();
        migrate(true);
        assertNotebook();

        jdbc.update("UPDATE flashcards SET status = 'DELETED' WHERE leitner_box = 5 AND user_id = " + PREMIUM);
        jdbc.update("DELETE FROM flashcard_deck_items WHERE sort_order = 1");
        migrate(true);
        assertEquals(10, count("SELECT count(*) FROM flashcards WHERE status = 'ACTIVE' AND user_id = " + PREMIUM));
        assertEquals(10, count("SELECT count(*) FROM flashcard_deck_items"));

        jdbc.update("INSERT INTO deleted_users (user_id) VALUES (" + PREMIUM + "::uuid)");
        jdbc.update("DELETE FROM flashcards WHERE user_id = " + PREMIUM);
        migrate(true);
        assertEquals(0, count("SELECT count(*) FROM flashcards WHERE user_id = " + PREMIUM));
    }

    private void assertNotebook() {
        assertEquals(24, count("SELECT count(*) FROM flashcards"));
        assertEquals(12, count("SELECT count(*) FROM flashcards WHERE user_id = " + PREMIUM));
        assertEquals(5, count("SELECT count(DISTINCT leitner_box) FROM flashcards WHERE user_id = " + PREMIUM));
        assertEquals(5, count("SELECT count(*) FROM flashcards WHERE next_review_at <= now() AND user_id = " + PREMIUM));
        assertEquals(10, count("SELECT count(DISTINCT reviewed_at::date) FROM flashcard_review_events WHERE user_id = " + PREMIUM));
        assertEquals(2, count("SELECT count(*) FROM flashcard_decks"));
        assertEquals(12, count("SELECT count(*) FROM flashcard_deck_items"));
        assertEquals(2, count("SELECT count(*) FROM vocabulary_weekly_goals WHERE target_words = 50"));
    }

    private void migrate(boolean demoData) {
        Flyway.configure().dataSource(dataSource).locations("classpath:db/migration", "classpath:db/callback")
                .placeholders(Map.of("demoData", String.valueOf(demoData))).load().migrate();
    }

    private long count(String sql) {
        return jdbc.queryForObject(sql, Long.class);
    }
}
