package com.ieltspath.commonsecurity.revocation;

import java.util.UUID;

/**
 * Names of the Redis keys that tell the Gateway an access token is no longer good. User Service writes them when a
 * session or a whole account is revoked and the Gateway reads them for every request, so both use these builders and
 * a renamed key cannot leave one side reading what the other no longer writes.
 *
 * <p>A session key holds {@code "1"}; a user key holds the epoch second of the revocation, and rejects every token of
 * that user issued before it.
 */
public final class RevocationKeys {
    private static final String SESSION_PREFIX = "auth:revoked:sid:";
    private static final String USER_PREFIX = "auth:revoked:user:";

    private RevocationKeys() { }

    /** The key of one session (the {@code sid} claim of its access tokens). */
    public static String session(UUID sessionId) {
        return SESSION_PREFIX + sessionId;
    }

    /** The key of an account: every token issued to the user before the stored time is revoked. */
    public static String user(UUID userId) {
        return USER_PREFIX + userId;
    }

    /** The key of one session, from the {@code sid} claim as it arrives (text). */
    public static String session(String sessionId) {
        return SESSION_PREFIX + sessionId;
    }

    /** The key of an account, from the {@code sub} claim as it arrives (text). */
    public static String user(String userId) {
        return USER_PREFIX + userId;
    }
}
