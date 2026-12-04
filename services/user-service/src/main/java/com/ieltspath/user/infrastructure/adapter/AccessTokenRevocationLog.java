package com.ieltspath.user.infrastructure.adapter;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

import java.sql.Timestamp;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

/**
 * The revocations of access tokens as rows in {@code access_token_revocations}. A row is written in the transaction that
 * caused the revocation, so it exists exactly when the revocation does; the reconcile job reads the rows that are still
 * inside the life of an access token and writes them to Redis again.
 */
@Component
public class AccessTokenRevocationLog {
    /** A revocation still worth writing to Redis: {@code type} is SESSION or USER, {@code revokedAt} the latest for the subject. */
    public record Revocation(String type, UUID subjectId, Instant revokedAt) { }

    private final JdbcTemplate jdbc;

    public AccessTokenRevocationLog(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    public void recordSession(UUID sessionId, Instant revokedAt) {
        record("SESSION", sessionId, revokedAt);
    }

    public void recordUser(UUID userId, Instant revokedAt) {
        record("USER", userId, revokedAt);
    }

    private void record(String type, UUID subjectId, Instant revokedAt) {
        jdbc.update("INSERT INTO access_token_revocations (id, subject_type, subject_id, revoked_at) VALUES (?, ?, ?, ?)",
                UUID.randomUUID(), type, subjectId, Timestamp.from(revokedAt));
    }

    /** One entry per session or account, the latest revocation of each, newest first, at most {@code limit}. */
    public List<Revocation> since(Instant from, int limit) {
        return jdbc.query("""
                SELECT subject_type, subject_id, max(revoked_at) AS revoked_at
                FROM access_token_revocations WHERE revoked_at >= ?
                GROUP BY subject_type, subject_id ORDER BY max(revoked_at) DESC LIMIT ?
                """, (rs, row) -> new Revocation(rs.getString("subject_type"), rs.getObject("subject_id", UUID.class),
                rs.getTimestamp("revoked_at").toInstant()), Timestamp.from(from), limit);
    }

    /** Removes the rows no access token can be older than; returns how many. */
    public int deleteBefore(Instant before) {
        return jdbc.update("DELETE FROM access_token_revocations WHERE revoked_at < ?", Timestamp.from(before));
    }
}
