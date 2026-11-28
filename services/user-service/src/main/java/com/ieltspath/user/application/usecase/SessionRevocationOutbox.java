package com.ieltspath.user.application.usecase;

import com.ieltspath.events.user.UserSessionsRevokedV1;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.time.Instant;
import java.util.Collection;
import java.util.List;
import java.util.Objects;
import java.util.UUID;

/**
 * Writes {@link UserSessionsRevokedV1} to the outbox, so services that keep state per session (push devices) learn
 * that a session ended. Call it inside the transaction that revokes the refresh tokens: a rolled-back revocation sends
 * nothing, a committed one is always sent.
 */
@Component
@RequiredArgsConstructor
public class SessionRevocationOutbox {
    public static final String LOGOUT = "LOGOUT";
    public static final String USER_REQUEST = "USER_REQUEST";
    public static final String REUSE_DETECTED = "REUSE_DETECTED";
    public static final String SESSION_EXPIRED = "SESSION_EXPIRED";
    public static final String PASSWORD_CHANGE = "PASSWORD_CHANGE";
    public static final String PASSWORD_RESET = "PASSWORD_RESET";
    public static final String ADMIN = "ADMIN";
    public static final String GOOGLE_LINK = "GOOGLE_LINK";

    private final UserNoticeOutbox outbox;

    /** The given sessions ended; nothing is written when there is none. */
    public void sessions(UUID userId, Collection<UUID> sessionIds, String reason) {
        List<UUID> ids = sessionIds.stream().filter(Objects::nonNull).distinct().toList();
        if (ids.isEmpty()) return;
        enqueue(userId, false, ids, null, reason);
    }

    /** Every session the user had ended. */
    public void allSessions(UUID userId, String reason) {
        enqueue(userId, true, List.of(), null, reason);
    }

    /** Every session ended except {@code keptSessionId}, the one the request came from. */
    public void allSessionsExcept(UUID userId, UUID keptSessionId, String reason) {
        enqueue(userId, true, List.of(), Objects.requireNonNull(keptSessionId, "keptSessionId"), reason);
    }

    private void enqueue(UUID userId, boolean allSessions, List<UUID> sessionIds, UUID keptSessionId, String reason) {
        UUID eventId = UUID.randomUUID();
        outbox.enqueue(eventId, userId, UserSessionsRevokedV1.EVENT_TYPE, new UserSessionsRevokedV1(eventId,
                UserSessionsRevokedV1.EVENT_TYPE, Instant.now(), userId, allSessions, sessionIds, keptSessionId, reason));
    }
}
