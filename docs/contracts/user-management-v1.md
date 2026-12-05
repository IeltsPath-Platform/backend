# User management API v1

Base path: `/api/users`. The administrative endpoints in the table require the `ADMIN` role. Self-service endpoints use
the authenticated user identity and are described under Role and account rules.

## Endpoints

| Method | Path | Purpose |
|---|---|---|
| GET | `/api/users` | List a filtered page of users. |
| GET | `/api/users/admin/all` | Read the complete user list for the bounded system overview aggregate. |
| POST | `/api/users` | Create a user with `email`, `password`, `fullName`, optional `phoneNumber`, and optional `roles`. |
| GET | `/api/users/{id}` | Get a user. |
| PUT | `/api/users/{id}` | Update `fullName` and optional `phoneNumber`. |
| PUT | `/api/users/{id}/roles` | Replace the user's roles with a non-empty `roles` set. |
| PUT | `/api/users/{id}/status` | Change status to `ACTIVE`, `INACTIVE`, `LOCKED`, or `PENDING_VERIFY`. |
| PUT | `/api/users/{id}/password` | Set a new password (`newPassword`) for another user. Returns 204. |
| DELETE | `/api/users/{id}` | Deactivate the user by setting status to `INACTIVE`. |
| GET | `/api/users/{id}/profile` | Read the learner profile. |
| PUT | `/api/users/{id}/profile` | Update the learner profile. |

User responses contain `id`, `email`, `fullName`, `phoneNumber`, `status`, `roles`, `createdAt`, `updatedAt`, and `hasPassword`.
`hasPassword` is `true` when a password hash exists; the hash is never returned.
The create request defaults an omitted or empty role set to `CUSTOMER`.

New passwords for registration, administrator-created users, password changes, and password resets must have at least 8 characters and no more than 72 UTF-8 bytes. Common passwords, passwords matching account details, and simple repeated or sequential strings return HTTP 400 with top-level `code=WEAK_PASSWORD` and comma-separated `details.reasons` (`TOO_SHORT`, `TOO_COMMON`, `CONTAINS_ACCOUNT_INFO`, or `TOO_SIMPLE`). The client message is `Mật khẩu chưa đủ mạnh.`. Existing passwords are not checked at sign-in; old BCrypt hashes are upgraded after a successful sign-in when needed.

### User list pagination

Compared with the previous contract, `GET /api/users` returned an array; it now returns `{ "content": [...], "page": 0, "size": 25, "totalElements": 0, "totalPages": 0 }`.
`page` is zero-based. `size` defaults to 25 and must be 1–100. Optional `role`, `status`, and `search` filters are applied in the database; `search` matches email or full name without case sensitivity. Results are ordered by creation time and then `id` for a stable page boundary. Invalid page parameters return HTTP 400 with a Vietnamese message.

The system overview uses `GET /api/users/admin/all` to calculate totals across all accounts. This endpoint retains the existing user response fields and is restricted by the same `ADMIN` role.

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
- An account holds exactly one role. The request bodies still carry a `roles` set, which must contain exactly one value (creating a user without roles defaults to `CUSTOMER`). Replacing roles swaps the account's role, it never adds to it. This is validated when creating a user or replacing roles, and the database enforces it with `UNIQUE (user_id)` on `user_roles` (migration V29). V29 does not delete anything: if an account still holds several roles it stops and names the accounts, and an administrator keeps one role for each before migrating again.
- An administrator cannot remove their own `ADMIN` role, change their own status away from `ACTIVE`, or deactivate their own account.
- The last active administrator cannot lose `ADMIN`, be changed to `LOCKED` or `INACTIVE`, or be deactivated. Other status transitions remain subject to the self-protection rule.
- Other role sets and statuses remain available to administrators subject to the endpoint validation rules.

Rule failures use the standard user-service error envelope and include `details.code`:

| HTTP | `details.code` | Meaning |
|---|---|---|
| 422 | `ROLE_CONFLICT` | The request carried more than one role (or none) for the account. The message lists the roles received. |
| 409 | `SELF_ADMIN_REMOVAL` | The caller attempted to remove their own `ADMIN` role. |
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
