# User management API v1

Base path: `/api/users`. The administrative endpoints in the table require the `ADMIN` role. Self-service endpoints use
the authenticated user identity and are described under Role and account rules.

## Endpoints

| Method | Path | Purpose |
|---|---|---|
| GET | `/api/users` | List a filtered page of users. |
| GET | `/api/users/admin/stats` | Account counts for the system overview: `{ total, byStatus, byRole }`. |
| POST | `/api/users` | Create a staff account with `email`, `password`, `fullName`, optional `phoneNumber`, and `roles`. |
| GET | `/api/users/{id}` | Get a user. |
| PUT | `/api/users/{id}/roles` | Replace the user's roles with a non-empty `roles` set. |
| PUT | `/api/users/{id}/status` | Lock (`status=LOCKED` with `lockReason`) or unlock (`status=ACTIVE`). |
| PUT | `/api/users/{id}/password` | Set a new password (`newPassword`) for another user. Returns 204. |
| GET | `/api/users/{id}/profile` | Read the learner profile. |
| GET | `/api/users/{id}/oauth` | Read the linked sign-in providers. |

An administrator cannot edit another user's name, phone number or learner profile (display name included):
`PUT /api/users/{id}` and `PUT /api/users/{id}/profile` were removed on 2026-12-07 and now return 405. Every user,
administrators included, edits their own with `PUT /api/users/me` and `PUT /api/users/me/profile`.

Also removed on 2026-12-07, none of them used by a client: `DELETE /api/users/{id}` (it only set `INACTIVE`; lock the
account instead), `DELETE /api/users/{id}/profile`, `DELETE /api/users/{id}/oauth/{provider}`,
`GET` and `DELETE /api/users/{id}/action-tokens`, and `GET /api/users/admin/all`.

User responses contain `id`, `email`, `fullName`, `phoneNumber`, `status`, `roles`, `createdAt`, `updatedAt`, `hasPassword`,
`emailVerified`, and `rootAdmin`. `hasPassword` is `true` when a password hash exists; the hash is never returned.
`rootAdmin` (added 2026-12-05, additive) is `true` only for the root administrator; `GET /api/users/me` returns it too,
so the admin screens know whether the signed-in administrator is the root.
Learners register themselves: `POST /api/users` with `CUSTOMER`, no role, or an empty set returns 409
`details.code=STAFF_ROLE_REQUIRED`.

`lockReason` is one of `SPAM`, `ABUSE`, `SECURITY`, `USER_REQUEST`, `OTHER`; it is required when locking and ignored when
unlocking. A missing reason, or any status other than `LOCKED` and `ACTIVE`, returns 400. `ACTIVE` also brings back an
account left `INACTIVE` by the old delete.

`GET /api/users/admin/stats` counts in the database and leaves self-deleted (`DELETED`) accounts out. A status or role
with no account is absent from its map.

New passwords for registration, administrator-created users, password changes, and password resets must have at least 8 characters and no more than 72 UTF-8 bytes. Common passwords, passwords matching account details, and simple repeated or sequential strings return HTTP 400 with top-level `code=WEAK_PASSWORD` and comma-separated `details.reasons` (`TOO_SHORT`, `TOO_COMMON`, `CONTAINS_ACCOUNT_INFO`, or `TOO_SIMPLE`). The client message is `Mật khẩu chưa đủ mạnh.`. Existing passwords are not checked at sign-in; old BCrypt hashes are upgraded after a successful sign-in when needed.

### User list pagination

Compared with the previous contract, `GET /api/users` returned an array; it now returns `{ "content": [...], "page": 0, "size": 25, "totalElements": 0, "totalPages": 0 }`.
`page` is zero-based. `size` defaults to 25 and must be 1–100. Optional `role`, `status`, and `search` filters are applied in the database; `search` matches email or full name without case sensitivity. Results are ordered by creation time and then `id` for a stable page boundary. Invalid page parameters return HTTP 400 with a Vietnamese message. Any request that cannot be read (a malformed body, an unknown enum value, an id that is not a UUID) also returns 400.

`excludeSelf=true` (added 2026-12-08, default `false`) leaves the caller's own account out of `content` and the totals.

### Learner search for the sales manager

`GET /api/users/learners?page=0&size=10&search=` requires `STAFF_MANAGER`. It lists only `CUSTOMER` accounts, in the
same page shape, and each row has only `id`, `email`, `fullName`, and `status`. `size` defaults to 10 and must be 1–100.

## Password reset by an administrator

`PUT /api/users/{id}/password` with `{"newPassword": "..."}` is for a user who cannot sign in. The new password follows the
rules above. In one transaction it replaces the password, revokes every refresh and access token of the user (reason
`PASSWORD_RESET`), clears the wrong-password counter, cancels unused reset links, queues the `user.password-changed.v1`
e-mail and records a `PASSWORD_RESET` audit event with `method=ADMIN` and `actorId`. Account status and e-mail
verification do not change. A missing or deleted user returns 404, a weak password 400 `WEAK_PASSWORD`.

| HTTP | `details.code` | Meaning |
|---|---|---|
| 409 | `SELF_PASSWORD_RESET` | The caller's own account; use Change Password, which asks for the current one. |
| 409 | `PASSWORD_NOT_CONFIGURED` | The account has no password (it signs in with Google). |
| 403 | `PEER_ADMIN_PROTECTED` | Another administrator's account, and the caller is not the root administrator. |
| 403 | `ROOT_ADMIN_PROTECTED` | The root administrator's account. |

## Role and account rules

Authenticated users can list up to 50 active sessions with `GET /api/users/me/sessions`, revoke one with
`DELETE /api/users/me/sessions/{sessionId}`, or revoke all with `DELETE /api/users/me/sessions`. Session IDs that are
malformed, absent, or owned by someone else all return 404 with top-level `code=SESSION_NOT_FOUND` and the message
`Không tìm thấy phiên đăng nhập.`. IP addresses in session responses mask the final IPv4 octet. The
`?exceptCurrent=true` preserves the current family when the access token carries a session ID; legacy tokens without that
claim revoke every family.

Authenticated users can create a one-time reauthentication token with `POST /api/users/me/reauth` using exactly one
password or Google ID token. Reauthentication tokens expire after five minutes and bind to the user and current session.
`POST /api/users/me/password/initial` sets a password for a Google-only account and requires a Google reauthentication
token in `X-Reauth-Token`. `DELETE /api/users/me/oauth/{provider}` requires the same header only when
`APP_AUTH_REAUTH_REQUIRED_FOR_UNLINK=true`; the default remains `false` until the web client is deployed.

- The supported roles are `ADMIN`, `CUSTOMER`, `CONTENT_AUTHOR`, `EXAMINER`, and `SALES_STAFF`.
- An account holds exactly one role. The request bodies still carry a `roles` set, which must contain exactly one value (self registration gives `CUSTOMER`). Replacing roles swaps the account's role, it never adds to it. This is validated when creating a user or replacing roles. Existing accounts are not changed automatically, and sign-in is not blocked by this rule.
- An administrator cannot lock their own account.
- The last active administrator cannot lose `ADMIN` or be locked.

### Root administrator (since 2026-12-05)

One account is the root administrator (`users.root_admin`, migration V28, at most one). The application never sets it:
the demo-data callback marks `admin@ielts.demo`; on a database without demo data an operator sets it once with SQL
(`UPDATE users SET root_admin = TRUE WHERE lower(email) = '<email>'` on an active `ADMIN` account). Without a root nobody
can change roles or manage administrators through the API. The rules, checked inside the same locked transaction as the
change, with the actor read from the database:

| Action | Ordinary administrator | Root administrator |
|---|---|---|
| `PUT /{id}/roles` | Refused, any account (`ROLE_CHANGE_ROOT_ONLY`) | Allowed, except on the root's own account |
| `POST /api/users` with `ADMIN` in `roles` | Refused (`ADMIN_GRANT_ROOT_ONLY`) | Allowed |
| Status, delete, password reset of a non-administrator | Allowed | Allowed |
| Status, delete, password reset of another administrator | Refused (`PEER_ADMIN_PROTECTED`) | Allowed |
| Any of the above on the root's account | Refused (`ROOT_ADMIN_PROTECTED`) | Refused (`ROOT_ADMIN_PROTECTED`) |

So two ordinary administrators can no longer remove, lock, delete or take over (by password reset) each other. The self
rules and `LAST_ADMIN` still apply after these checks. `SELF_ADMIN_REMOVAL` is no longer returned: changing one's own
roles is refused by the rules above.

Rule failures use the standard user-service error envelope and include `details.code`:

| HTTP | `details.code` | Meaning |
|---|---|---|
| 422 | `ROLE_CONFLICT` | The request carried more than one role (or none) for the account. |
| 403 | `ROLE_CHANGE_ROOT_ONLY` | Only the root administrator changes roles. |
| 403 | `ADMIN_GRANT_ROOT_ONLY` | Only the root administrator creates an `ADMIN` account. |
| 403 | `PEER_ADMIN_PROTECTED` | The target is another administrator and the caller is not the root. |
| 403 | `ROOT_ADMIN_PROTECTED` | The target is the root administrator. |
| 409 | `SELF_ACCOUNT_CHANGE` | The caller attempted to change their own status away from `ACTIVE` or deactivate their own account. |
| 409 | `LAST_ADMIN` | The operation would leave no active administrator. |

## Existing accounts with several roles

Migration V29 fails while any such account exists. Operators can list them with:

```sql
SELECT u.email, string_agg(r.name, ',')
FROM users u
JOIN user_roles ur ON ur.user_id = u.id
JOIN roles r ON r.id = ur.role_id
GROUP BY u.email
HAVING count(*) > 1;
```

No automatic data cleanup is performed.
