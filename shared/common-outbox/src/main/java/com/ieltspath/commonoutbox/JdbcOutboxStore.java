package com.ieltspath.commonoutbox;

import org.springframework.jdbc.core.JdbcTemplate;

import java.sql.Timestamp;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.regex.Pattern;

/**
 * PostgreSQL outbox table with the shared columns {@code id, event_type, payload, created_at, retry_count, last_error,
 * correlation_id, trace_context, published_at, failed_at, next_attempt_at}. Waiting means neither published nor failed.
 * Table and column names come from the service's own configuration, never from a request, and are checked against a
 * plain identifier pattern.
 *
 * <p>Two options exist for tables that predate this store. {@code clearPayloadWhenPublished} erases the payload once the
 * broker has the event, for tables whose payload holds a secret that must not outlive its delivery. {@code syncStatus} also
 * writes the old {@code status} column ({@code PUBLISHED} or {@code FAILED}), so the rows stay correct for the code that
 * read it before and a rollback to that code does not publish them again. {@code claimOnly} keeps rows out of the relay's
 * reach unless a column has a given value, for tables that hold events a service never sends.
 */
public class JdbcOutboxStore implements OutboxStore {
    private static final Pattern IDENTIFIER = Pattern.compile("[a-z_][a-z0-9_]*");
    /** Longest error text kept; the narrowest {@code last_error} column among the services is 500. */
    private static final int MAX_ERROR_LENGTH = 500;
    /** Backoff is 2^retries seconds, at most an hour (2^12 is already above it). */
    private static final String BACKOFF = "LEAST(3600, power(2, LEAST(retry_count, 12))::integer)";

    /** @param extraColumns more columns to read into {@link OutboxRecord#extra()} */
    public record Options(List<String> extraColumns, boolean clearPayloadWhenPublished, boolean syncStatus,
                          String claimColumn, String claimValue) {
        public static Options none() {
            return new Options(List.of(), false, false, null, null);
        }

        public Options withExtraColumns(String... columns) {
            return new Options(List.of(columns), clearPayloadWhenPublished, syncStatus, claimColumn, claimValue);
        }

        public Options clearingPayloadWhenPublished() {
            return new Options(extraColumns, true, syncStatus, claimColumn, claimValue);
        }

        public Options syncingStatus() {
            return new Options(extraColumns, clearPayloadWhenPublished, true, claimColumn, claimValue);
        }

        /** Only rows whose {@code column} equals {@code value} are ever claimed. */
        public Options claimingOnly(String column, String value) {
            return new Options(extraColumns, clearPayloadWhenPublished, syncStatus, column, value);
        }
    }

    private final JdbcTemplate jdbc;
    private final String table;
    private final List<String> extraColumns;
    private final boolean clearPayloadWhenPublished;
    private final boolean syncStatus;
    private final String claimColumn;
    private final String claimValue;

    public JdbcOutboxStore(JdbcTemplate jdbc, String table) {
        this(jdbc, table, Options.none());
    }

    public JdbcOutboxStore(JdbcTemplate jdbc, String table, List<String> extraColumns) {
        this(jdbc, table, Options.none().withExtraColumns(extraColumns.toArray(String[]::new)));
    }

    public JdbcOutboxStore(JdbcTemplate jdbc, String table, Options options) {
        this.jdbc = jdbc;
        this.table = identifier(table);
        this.extraColumns = options.extraColumns().stream().map(JdbcOutboxStore::identifier).toList();
        this.clearPayloadWhenPublished = options.clearPayloadWhenPublished();
        this.syncStatus = options.syncStatus();
        this.claimColumn = options.claimColumn() == null ? null : identifier(options.claimColumn());
        this.claimValue = options.claimValue();
    }

    private static String identifier(String name) {
        if (name == null || !IDENTIFIER.matcher(name).matches()) {
            throw new IllegalArgumentException("Not a plain SQL identifier: " + name);
        }
        return name;
    }

    @Override
    public List<OutboxRecord> claim(int limit, Duration lease) {
        String extra = extraColumns.stream().map(column -> ", " + column + "::text AS " + column)
                .reduce("", String::concat);
        String onlyWhere = claimColumn == null ? "" : "\n                      AND " + claimColumn + " = ?";
        List<Object> arguments = new ArrayList<>();
        arguments.add(lease.toSeconds());
        if (claimColumn != null) arguments.add(claimValue);
        arguments.add(limit);
        List<OutboxRecord> rows = jdbc.query("""
                UPDATE %1$s
                SET next_attempt_at = now() + make_interval(secs => ?)
                WHERE id IN (
                    SELECT id FROM %1$s
                    WHERE published_at IS NULL AND failed_at IS NULL
                      AND (next_attempt_at IS NULL OR next_attempt_at <= now())%3$s
                    ORDER BY created_at, id
                    LIMIT ? FOR UPDATE SKIP LOCKED)
                RETURNING id, event_type, payload::text AS payload, created_at, retry_count, correlation_id,
                          trace_context%2$s
                """.formatted(table, extra, onlyWhere), (rs, row) -> {
            Map<String, String> more = new LinkedHashMap<>();
            for (String column : extraColumns) more.put(column, rs.getString(column));
            return new OutboxRecord(rs.getObject("id", UUID.class), rs.getString("event_type"), rs.getString("payload"),
                    rs.getTimestamp("created_at").toInstant(), rs.getInt("retry_count"),
                    rs.getString("correlation_id"), rs.getString("trace_context"), more);
        }, arguments.toArray());
        // UPDATE ... RETURNING does not promise an order.
        return rows.stream().sorted(Comparator.comparing(OutboxRecord::createdAt).thenComparing(OutboxRecord::id)).toList();
    }

    @Override
    public void markPublished(UUID id, Instant at) {
        jdbc.update("UPDATE " + table + " SET published_at = ?, last_error = NULL"
                + (clearPayloadWhenPublished ? ", payload = NULL" : "")
                + (syncStatus ? ", status = 'PUBLISHED'" : "") + " WHERE id = ?", Timestamp.from(at), id);
    }

    @Override
    public boolean recordFailure(UUID id, String error, int maxAttempts) {
        String status = syncStatus
                ? ", status = CASE WHEN retry_count + 1 >= ? THEN 'FAILED' ELSE status END" : "";
        List<Object> arguments = new ArrayList<>(List.of(maxAttempts, shorten(error)));
        if (syncStatus) arguments.add(maxAttempts);
        arguments.add(id);
        Boolean failed = jdbc.queryForObject("""
                UPDATE %s
                SET retry_count = retry_count + 1,
                    next_attempt_at = now() + make_interval(secs => %s),
                    failed_at = CASE WHEN retry_count + 1 >= ? THEN now() END,
                    last_error = ?%s
                WHERE id = ?
                RETURNING failed_at IS NOT NULL
                """.formatted(table, BACKOFF, status), Boolean.class, arguments.toArray());
        return Boolean.TRUE.equals(failed);
    }

    @Override
    public void giveUp(UUID id, String error) {
        jdbc.update("UPDATE " + table + " SET failed_at = now(), last_error = ?" + (syncStatus ? ", status = 'FAILED'" : "")
                + " WHERE id = ?", shorten(error), id);
    }

    @Override
    public int purgePublishedBefore(Instant cutoff, int limit) {
        return jdbc.update("""
                DELETE FROM %1$s WHERE id IN (
                    SELECT id FROM %1$s
                    WHERE published_at IS NOT NULL AND failed_at IS NULL AND published_at < ?
                    ORDER BY published_at
                    LIMIT ? FOR UPDATE SKIP LOCKED)
                """.formatted(table), Timestamp.from(cutoff), limit);
    }

    private static String shorten(String error) {
        String text = error == null ? "" : error;
        return text.length() > MAX_ERROR_LENGTH ? text.substring(0, MAX_ERROR_LENGTH) : text;
    }
}
