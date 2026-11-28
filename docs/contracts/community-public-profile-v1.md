# Community public profile v1

- Added: 2026-11-29.
- Owner: Community Service. Sources: User Service (name, avatar, bio, visibility) and Learning Service (streak, target band).

The profile of another learner, as the community screens show it, in one request. It goes through the existing
`/api/community/**` Gateway route (rate-limit tier `default`) and, like every other community read, requires an
authenticated `CUSTOMER` or `ADMIN`. The viewer comes from `CurrentUserProvider`; the request cannot pick another viewer.

User Service owns the profile and must not call Learning (Learning already calls User), so the learner's target band
cannot be added to `GET /api/users/{userId}/public-profile`. Community already calls both services and joins them here.

## `GET /api/community/users/{userId}/profile`

```json
{
  "id": "<uuid>",
  "displayName": "An",
  "avatarUrl": "https://…",
  "bio": "…",
  "targetBand": 6.5,
  "streak": 4
}
```

| Field | Source | When absent |
| --- | --- | --- |
| `id`, `displayName`, `avatarUrl`, `bio` | User Service `POST /internal/users/public-profiles`, same rules as `GET /api/users/{userId}/public-profile` (including the default display name) | `avatarUrl` and `bio` are `null` when not set |
| `targetBand` | Learning `POST /internal/learning/streaks`, `targetBands`: the target band of the learner's `ACTIVE` goal (one decimal, 1.0 to 9.0) | `null` when the learner has no active goal, or Learning could not answer |
| `streak` | Learning `POST /internal/learning/streaks`, `streaks` | `0` when the learner has no streak; `null` when Learning could not answer |

| HTTP | When |
| --- | --- |
| 200 | The profile is visible to the viewer |
| 401 | No valid token |
| 403 | Role is neither `CUSTOMER` nor `ADMIN` |
| 404 | The viewer and the learner have blocked each other (either way), or User does not show the profile to this viewer (private, missing, inactive) |
| 503 | User Service could not answer |

A Learning failure does not fail the request: the profile is returned with `targetBand` and `streak` both `null`.

## Same shape everywhere in Community

Every profile Community returns uses this shape and these rules: post and comment `author`, followers and following lists,
blocked users, mention suggestions, and the admin report queue. Profiles are built in batches of at most 100 learners,
with one User call and one Learning call per batch, never one call per learner.

Privacy: the target band follows the streak's rule. Community asks Learning only about the profiles User returned as
visible to the viewer, so a private profile, a deleted author (`Người dùng đã xóa`) and a fallback author (`Học viên`)
never carry a target band or streak. Values User might send in `targetBand` or `streak` are ignored.
