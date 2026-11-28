package com.ieltspath.events.user;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

/**
 * Sign-in sessions of a user were ended (sign-out, session revoked from another device, password changed or reset,
 * administrator action, refresh-token reuse, session lifetime over). A session id is the {@code sid} claim of the
 * access tokens issued for that session. Carries no PII.
 *
 * <p>Exactly one shape is used:
 * <ul>
 *   <li>{@code allSessions = false}: the sessions in {@code sessionIds} (not empty) ended; {@code exceptSessionId} is null.</li>
 *   <li>{@code allSessions = true}, {@code exceptSessionId = null}: every session of the user that existed at
 *       {@code occurredAt} ended; {@code sessionIds} is empty.</li>
 *   <li>{@code allSessions = true}, {@code exceptSessionId} set: every session except that one ended; {@code sessionIds}
 *       is empty.</li>
 * </ul>
 * {@code reason} is informational; consumers must accept values they do not know.
 */
public record UserSessionsRevokedV1(UUID eventId, String eventType, Instant occurredAt, UUID userId,
                                    boolean allSessions, List<UUID> sessionIds, UUID exceptSessionId, String reason) {
    public static final String EVENT_TYPE = UserMessaging.USER_SESSIONS_REVOKED_ROUTING_KEY;
}
