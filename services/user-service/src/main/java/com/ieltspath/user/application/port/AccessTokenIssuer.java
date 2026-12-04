package com.ieltspath.user.application.port;

import com.ieltspath.user.domain.aggregate.User;

import java.util.UUID;

/** Signs the short-lived access token a session carries. */
public interface AccessTokenIssuer {
    /** A signed token for the user and session: subject, session id, roles and a unique token id, with the configured lifetime. */
    String createAccessToken(User user, UUID sessionId);
}
