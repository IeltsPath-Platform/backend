# `user.sessions-revoked.v1`

User Service publishes this event on exchange `user.events` (routing key `user.sessions-revoked.v1`) when sign-in
sessions of a user end. A session id is the `sid` claim of the access tokens issued for that session (the refresh-token
family id); the API Gateway copies it into the internal JWT, where services read it with
`CurrentUserProvider.currentSessionId()`. The event is written to `outbox_events` in the same transaction that revokes the
refresh tokens and published by `UserOutboxRelay` with publisher confirms; the Redis access-token markers
(`auth:revoked:sid:*`, `auth:revoked:user:*`) are still written after commit and are not replaced by this event.

Names and payload record: `UserMessaging.USER_SESSIONS_REVOKED_ROUTING_KEY` and `UserSessionsRevokedV1` in
`shared/common-events`.

## Payload

| Field | Type | Meaning |
|---|---|---|
| `eventId` | UUID | Unique event id; also the AMQP message id. Consumers deduplicate on it. |
| `eventType` | string | `user.sessions-revoked.v1`. |
| `occurredAt` | ISO-8601 instant | When the sessions were revoked. |
| `userId` | UUID | Owner of the sessions. |
| `allSessions` | boolean | `false`: only the sessions in `sessionIds` ended. `true`: every session of the user that existed at `occurredAt` ended, except `exceptSessionId` when set. |
| `sessionIds` | UUID[] | With `allSessions = false`: the ended sessions, at least one. With `allSessions = true`: empty. |
| `exceptSessionId` | UUID or null | With `allSessions = true`: the session that stays signed in (the one the request came from), or null. Always null with `allSessions = false`. |
| `reason` | string | Informational: `LOGOUT`, `USER_REQUEST`, `REUSE_DETECTED`, `SESSION_EXPIRED`, `PASSWORD_CHANGE`, `PASSWORD_RESET`, `ADMIN`, `GOOGLE_LINK`. Consumers must accept values they do not know and must not branch on it. |

No PII, token or token hash is included. Correlation id and trace context are carried in AMQP headers
(`x-correlation-id`, `traceparent`).

A message that breaks these rules (for example `allSessions = false` with no session) is a contract violation: the
consumer dead-letters it without changing state.

## When it is published

| Trigger (user-service use case) | Shape | `reason` |
|---|---|---|
| Sign-out with a refresh token (`LogoutUseCase`) | that session | `LOGOUT` |
| Revoke one session from the session list (`RevokeMySessionUseCase`) | that session | `USER_REQUEST` |
| Revoke all sessions (`RevokeAllMySessionsUseCase`) | all sessions | `USER_REQUEST` |
| Revoke all other sessions (`RevokeAllMySessionsUseCase`, `exceptCurrent`) | all except the current session | `USER_REQUEST` |
| Refresh-token reuse after the grace period (`RefreshTokenUseCase`) | that session | `REUSE_DETECTED` |
| Absolute session lifetime over, seen on refresh (`RefreshTokenUseCase`) | that session | `SESSION_EXPIRED` |
| Password changed or first password set (`ChangePasswordUseCase`, `SetInitialPasswordUseCase`) | all sessions | `PASSWORD_CHANGE` |
| Password reset by link or by an administrator (`ResetPasswordUseCase`, `AdminResetPasswordUseCase`) | all sessions | `PASSWORD_RESET` |
| Administrator changes roles, locks/deactivates or deletes the account (`AssignRoleUseCase`, `ChangeUserStatusUseCase` to a non-active status, `DeleteUserUseCase`) | all sessions | `ADMIN` |
| Google linked to an unverified account that had a password (`LinkGoogleAccountUseCase`) | all sessions | `GOOGLE_LINK` |

Not published when a user deletes their own account: `user.deleted.v1` already makes every consumer drop the user's
data. A session that simply ages out without a refresh attempt publishes nothing.

## Consumers

| Service | Queue / retry / DLQ | Effect |
|---|---|---|
| notification | `notification.user-sessions-revoked.v1`; retry `notification.user-sessions-revoked.v1.retry` (TTL `notification.messaging.retry-delay-ms`, default 30 s, via `notification.user-sessions-revoked.retry`); DLQ `notification.user-sessions-revoked.v1.dlq` (via `notification.user-sessions-revoked.dlx`) | Disables push devices (`notification_devices.active = false`, `disabled_at`, `registration_version + 1`) of the user: devices registered with a listed session; for all sessions, devices last registered at or before `occurredAt`; for all except one, the same but keeping that session's devices and devices whose session is unknown. Records `eventId` in `processed_session_revocations` in the same transaction and acks after commit; a redelivery changes nothing. Temporary failures are retried up to `notification.messaging.max-delivery-attempts` (default 5) and then parked. |

Notification learns a device's session from the `sid` claim when the device registers
(`PUT /api/notifications/devices/{installationId}`, see [notification-push-v1](notification-push-v1.md)). Devices
registered before that was stored have no session; only an all-sessions event disables them, until the app registers
again.
