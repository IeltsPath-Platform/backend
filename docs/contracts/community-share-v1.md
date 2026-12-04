# Community share cards v1

Approved 2026-12-02 (plan `plans/261202-2127-community-template-feed/`). The community feed holds only cards for
achievements Learning has verified. No text on a card is written by a learner.

## Learning → Community (internal)

`GET /internal/learning/users/{userId}/shareables`, internal JWT (the caller forwards the learner's bearer). Not routed
by the Gateway.

```json
{ "items": [ { "type": "BADGE", "code": "STREAK_30", "value": 30, "achievedAt": "2026-11-30T08:00:00Z" } ] }
```

- `type`: `BADGE` in v1. Later types (`BAND_UP`, `LEAGUE_PROMOTED`, `WEEKLY_RECAP`) are added to this list without
  changing its shape.
- `code`: badge code from Learning's `BadgeRules`: `STREAK_7`, `STREAK_30`, `STREAK_100`, `KP_MAINTAIN_10`,
  `KP_MAINTAIN_50`, `LEVEL_10`, `QUESTS_30`, `FIRST_TOPIC_TEST`, `COURSE_PASSED`.
- `value`: the count the badge asks for, or `null` for a badge that counts nothing.
- Only badges the learner holds and that are switched on are listed. A badge switched off afterwards keeps cards
  already posted.
- Community skips an item whose `type`/`code` is not `[A-Z][A-Z0-9_]*` and logs only its type and code.

## Client → Community

`POST /api/community/shares` body `{ "type": "BADGE", "code": "STREAK_30" }`.

| Status | When | Body |
| --- | --- | --- |
| 201 | New card | `PostResponse` |
| 200 | This learner already has a non-deleted card for this achievement | The existing `PostResponse` |
| 400 | `type` or `code` missing or malformed | `ErrorResponse`, Vietnamese message |
| 403 | Learning does not list the achievement | `details.code = ACHIEVEMENT_NOT_EARNED` |
| 503 | Learning cannot answer | Vietnamese message; nothing written |

`PostResponse` adds three fields to the existing post shape:

- `kind`: `TEMPLATE` for a card (`FREE` only for an old free post read by its author or an admin).
- `share`: `{ type, code, value, achievedAt }`, copied from Learning. Clients render the card from `code` and `value`.
- `recentReactors`: up to three public profiles of the latest people who reacted, newest first, without anyone the
  viewer blocks or who blocks the viewer.

On a card `title` is `null`, `body` is `""`, media fields are empty, `commentCount` is 0 and `bookmarkedByMe` false.

## Reactions

`PUT|DELETE /api/community/posts/{postId}/reactions/{type}` with `type` one of `HEART`, `CONGRATS`, `CHEER`, `FIRE`.
`reactionCounts` always lists all four. Another type, or any reaction on a free post, is a `400`. The
`community.post-reacted.v1` event is unchanged (`docs/contracts/community-events-v1.md`).

## Feed

`GET /api/community/posts?scope=ALL|FOLLOWING&cursor=&size=` returns `{ content, nextCursor, hasNext, size }` with
cards only. `pagination`, `page`, `category` and `q` are accepted and ignored.

## Retired routes

Writing or editing posts, image upload, comments, mentions, bookmarks and reports answer `410 Gone` with
`details.code = FEATURE_RETIRED`. List in `services/community-service/README.md`.
