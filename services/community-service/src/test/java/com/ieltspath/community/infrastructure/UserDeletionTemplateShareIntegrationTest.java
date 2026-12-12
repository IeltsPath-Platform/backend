package com.ieltspath.community.infrastructure;

import com.ieltspath.community.infrastructure.persistence.JdbcDeletedUserStore;
import com.ieltspath.community.infrastructure.scheduler.UserDeletionJobWorker;
import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.DataSourceTransactionManager;
import org.springframework.jdbc.datasource.DriverManagerDataSource;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

import java.sql.Timestamp;
import java.time.Instant;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;

@Testcontainers(disabledWithoutDocker = true)
class UserDeletionTemplateShareIntegrationTest {
    @Container
    static final PostgreSQLContainer<?> POSTGRES = new PostgreSQLContainer<>("postgres:15-alpine");

    static JdbcTemplate jdbc;
    static JdbcDeletedUserStore store;
    static UserDeletionJobWorker worker;

    static final Instant NOW = Instant.parse("2026-12-10T08:00:00Z");

    @BeforeAll
    static void initDb() {
        Flyway.configure()
                .dataSource(POSTGRES.getJdbcUrl(), POSTGRES.getUsername(), POSTGRES.getPassword())
                .load()
                .migrate();
        var ds = new DriverManagerDataSource(POSTGRES.getJdbcUrl(), POSTGRES.getUsername(), POSTGRES.getPassword());
        jdbc = new JdbcTemplate(ds);
        store = new JdbcDeletedUserStore(jdbc);
        worker = new UserDeletionJobWorker(store, new DataSourceTransactionManager(ds), 300L, 10);
    }

    @BeforeEach
    void resetData() {
        jdbc.execute("TRUNCATE TABLE user_deletion_jobs, deleted_users, posts CASCADE");
    }

    @Test
    void deletingTwoUsersWithSameTemplateAchievementCompletesAndRemainsIdempotent() {
        UUID userOne = UUID.randomUUID();
        UUID userTwo = UUID.randomUUID();
        UUID templateOne = UUID.randomUUID();
        UUID templateTwo = UUID.randomUUID();
        UUID freeOne = UUID.randomUUID();
        UUID freeTwo = UUID.randomUUID();

        insertTemplateSharePost(templateOne, userOne, "STREAK", "STREAK_7", 7);
        insertTemplateSharePost(templateTwo, userTwo, "STREAK", "STREAK_7", 7);
        insertFreePost(freeOne, userOne, "First learner free post");
        insertFreePost(freeTwo, userTwo, "Second learner free post");

        UUID eventOne = UUID.randomUUID();
        store.recordDeletion(eventOne, userOne, NOW);
        worker.processPending();

        assertEquals("DONE", jobStatus(eventOne));
        assertEquals(0, countPostsByAuthor(userOne));
        assertEquals("DELETED", postStatus(templateOne));
        assertEquals(JdbcDeletedUserStore.DELETED_AUTHOR_ID, postAuthor(templateOne));
        assertEquals("ACTIVE", postStatus(freeOne));
        assertEquals(JdbcDeletedUserStore.DELETED_AUTHOR_ID, postAuthor(freeOne));

        UUID eventTwo = UUID.randomUUID();
        store.recordDeletion(eventTwo, userTwo, NOW.plusSeconds(10));
        worker.processPending();

        assertEquals("DONE", jobStatus(eventTwo));
        assertEquals(0, countPostsByAuthor(userTwo));
        assertEquals("DELETED", postStatus(templateTwo));
        assertEquals(JdbcDeletedUserStore.DELETED_AUTHOR_ID, postAuthor(templateTwo));
        assertEquals("ACTIVE", postStatus(freeTwo));
        assertEquals(JdbcDeletedUserStore.DELETED_AUTHOR_ID, postAuthor(freeTwo));

        // Re-running deletion for an already anonymized user must succeed without errors.
        UUID retryEvent = UUID.randomUUID();
        store.recordDeletion(retryEvent, userTwo, NOW.plusSeconds(20));
        worker.processPending();

        assertEquals("DONE", jobStatus(retryEvent));
        assertEquals(0, countPostsByAuthor(userOne));
        assertEquals(0, countPostsByAuthor(userTwo));
    }

    private void insertTemplateSharePost(UUID id, UUID authorId, String shareType, String shareCode, int shareValue) {
        Timestamp ts = Timestamp.from(NOW);
        jdbc.update("""
                INSERT INTO posts (id, author_id, category, title, body, status, kind, share_type, share_code, share_value, achieved_at, created_at, updated_at, version)
                VALUES (?, ?, 'GENERAL', NULL, '', 'ACTIVE', 'TEMPLATE', ?, ?, ?, ?, ?, ?, 0)
                """, id, authorId, shareType, shareCode, shareValue, ts, ts, ts);
    }

    private void insertFreePost(UUID id, UUID authorId, String body) {
        Timestamp ts = Timestamp.from(NOW);
        jdbc.update("""
                INSERT INTO posts (id, author_id, category, title, body, status, kind, created_at, updated_at, version)
                VALUES (?, ?, 'GENERAL', 'Title', ?, 'ACTIVE', 'FREE', ?, ?, 0)
                """, id, authorId, body, ts, ts);
    }

    private String jobStatus(UUID eventId) {
        return jdbc.queryForObject("SELECT status FROM user_deletion_jobs WHERE event_id = ?", String.class, eventId);
    }

    private int countPostsByAuthor(UUID authorId) {
        Integer count = jdbc.queryForObject("SELECT COUNT(*) FROM posts WHERE author_id = ?", Integer.class, authorId);
        return count == null ? 0 : count;
    }

    private String postStatus(UUID postId) {
        return jdbc.queryForObject("SELECT status FROM posts WHERE id = ?", String.class, postId);
    }

    private UUID postAuthor(UUID postId) {
        return jdbc.queryForObject("SELECT author_id FROM posts WHERE id = ?", UUID.class, postId);
    }
}
