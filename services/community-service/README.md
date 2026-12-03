# Community Service

Community Service owns the community feed of share cards, reactions, follows and blocks in the isolated PostgreSQL
database `community_db`. It serves `/api/community` through the Gateway.

Since 2026-12-02 the feed carries only **share cards** for achievements Learning has verified (streaks, badges, course
milestones). Learners no longer write text, upload images, comment, mention, bookmark or report. Nothing on a card is
typed by a learner, so there is nothing to moderate. Decision and plan: `plans/261202-2127-community-template-feed/`.

## Share cards

- `POST /api/community/shares` with `{ "type": "BADGE", "code": "STREAK_30" }`. Community asks Learning
  (`GET /internal/learning/users/{userId}/shareables`, through `ResilientCall`, outside any transaction) which
  achievements the learner may share, then writes the card in a short transaction.
  - `201` with the new card; `200` with the card already shared for that achievement (one card per learner and
    achievement, enforced by a unique index; deleting a card frees the slot).
  - `403` with `details.code = ACHIEVEMENT_NOT_EARNED` when Learning does not list it.
  - `503` when Learning cannot answer; nothing is written.
- A card stores `share_type`, `share_code`, `share_value` (the count the achievement asks for, or `null`) and
  `achieved_at`, all copied from Learning. The body is empty. Clients build the title, icon and words from the code.
- Contract: `docs/contracts/community-share-v1.md`.

## Feeds

- `GET /api/community/posts?scope=ALL|FOLLOWING&cursor=&size=` returns cards newest first by `(created_at, id)`
  cursor; default size 10. Older clients may still send `pagination`, `category` and `q`; they are ignored.
- `GET /api/community/users/{userId}/posts` lists one learner's cards.
- Free posts written before share cards stay in the table with `kind = FREE`. They never appear in a feed; only their
  author and administrators can still open one by id, and the author can delete it.
- Public author profiles are fetched from User Service in batches; the streak and target band beside each profile come
  from Learning (`POST /internal/learning/streaks`). If Learning fails, profiles are still returned with both `null`.

## Reactions

- A card takes `HEART` and three cheers: `CONGRATS` (Chúc mừng), `CHEER` (Cố lên), `FIRE` (Đỉnh quá). A learner holds
  one reaction per card and may switch it; adding and removing are idempotent.
- Each card response lists the count of all four (zero when unused), the viewer's reaction, and `recentReactors`: up
  to three people who reacted most recently, newest first, leaving out anyone blocked either way.
- The first reaction of another learner emits `community.post-reacted.v1` (payload carries only `postId`).

## Following and blocking

- Follow/unfollow at `/users/{userId}/follow`; follower and following lists are cursor-paginated.
- Blocking is two-way: neither side sees the other's cards or appears among the other's recent reactors.

## Moderation

- An `ADMIN` can still hide or restore a card with `PUT /api/community/posts/{id}/status`, as a safety valve.
- A display name or avatar that breaks the rules is handled in User Service by locking the account.

## Retired routes

These answer `410 Gone` with `details.code = FEATURE_RETIRED` and a Vietnamese message, so older apps explain what
changed. The tables behind them (comments, reports, bookmarks) are kept; dropping them needs its own approved migration.

`POST /posts`, `PUT /posts/{id}`, `POST /media/images`, `/posts/{postId}/comments`, `/comments/**`,
`/users/mention-suggestions`, `/reports`, `/admin/reports/**`, `/posts/bookmarked`, `/posts/{postId}/bookmark`.

The comment events `post-commented`, `comment-replied` and `comment-mentioned` are no longer emitted
(`docs/contracts/community-events-v1.md`).

## Endpoints

| Method | Path | Purpose |
|---|---|---|
| `POST` | `/api/community/shares` | Share a verified achievement as a card |
| `GET` | `/api/community/posts` | Cursor feed of cards, `scope=ALL` or `FOLLOWING` |
| `GET`, `DELETE` | `/api/community/posts/{id}` | Read or soft-delete a card |
| `PUT` | `/api/community/posts/{id}/status` | Admin hides or restores a card |
| `PUT`, `DELETE` | `/api/community/posts/{postId}/reactions/{type}` | Give or take back a heart or cheer |
| `POST`, `DELETE` | `/api/community/users/{userId}/follow` | Follow or unfollow a user |
| `GET` | `/api/community/users/{userId}/profile` | Public profile with Learning's target band and streak (`docs/contracts/community-public-profile-v1.md`) |
| `GET` | `/api/community/users/{userId}/followers` | Cursor-paginated followers |
| `GET` | `/api/community/users/{userId}/following` | Cursor-paginated following list |
| `GET` | `/api/community/users/{userId}/relationship` | The viewer's relationship to a user |
| `GET` | `/api/community/users/{userId}/posts` | Cursor-paginated cards by a user |
| `POST`, `DELETE`, `GET` | `/api/community/blocks/{userId}`, `/api/community/blocks` | Block, unblock, list blocked users |

## Local runtime and tests

Set the required root Compose variables (`POSTGRES_PASSWORD`, `EXTERNAL_JWT_SECRET`, and `GATEWAY_INTERNAL_JWT_SECRET`),
then run `docker compose up -d --build community-service`. Flyway initializes `community_db` when the service starts.
Sharing needs learning-service running (`LEARNING_SERVICE_URL`).

Run the service tests from the backend root with `mvn -q -pl services/community-service -am test`. PostgreSQL
integration tests use Testcontainers and require Docker.
