# Library Service

`library-service` (Spring Boot, Eureka name `LIBRARY-SERVICE`) runs on port `8081` and owns `library_db`. The root
Compose stack runs Library with the other deployed services; PostgreSQL publishes at host port `5440`.

## Data and routes

Flyway V1 creates the five catalog tables: `vocabulary_items`, `vocabulary_senses`, `learning_videos`,
`video_segments`, `video_segment_lexical_entries`. V2 creates six personal-library tables: `flashcard_decks`,
`flashcards`, `flashcard_deck_items`, `notes`, `video_learning_progress`, `saved_video_segments`. V3 adds the
five-box flashcard review schedule. V4 seeds 300 mock vocabulary items and 302 senses for local demos, using stable
UUIDv5 identifiers and idempotent inserts. V17 adds `image_key` and `example_sentence` to `flashcards`, and `cover_image_key` to `flashcard_decks`. Four V2 foreign keys to catalog tables use `ON DELETE RESTRICT`. V2 has no outbox; V43
adds `outbox_events` for the daily vocabulary review reminder (see
[vocabulary-review-due-v1](../../docs/contracts/vocabulary-review-due-v1.md)). Data is not copied from the former service/database.

Gateway routes `/api/content/videos/**`, `/api/content/vocabulary/**` and `/api/content/admin/vocabulary/**` here.
It also routes `/api/learning-support/{flashcards,decks,notes,video-progress,saved-segments}/**` here; the public
paths and request/response shapes remain the same. Catalog writes require `CONTENT_AUTHOR`; personal
library writes are owner-scoped.

## Flashcard images and review schedule

- Bucket: `flashcards` (configurable via `LIBRARY_FLASHCARD_BUCKET`), **Public**, max 2 MB, MIME `image/png, image/jpeg, image/webp`.
  - **Bucket creation in Supabase**: Create bucket `flashcards` in Supabase Storage with "Public bucket" enabled.
  - **Public access & security**: Public bucket allows direct image delivery via CDN/public URL without presigned overhead. Images are stored with path `images/{userId}/{uuid}.{ext}` where `{uuid}` is a cryptographically strong UUIDv4, making URL enumeration infeasible.
  - **Behavior when Supabase is missing**: When `SUPABASE_URL` is empty or `app.storage.enabled: false`, `UnavailableObjectStorage` is used. `library-service` starts cleanly and all core endpoints (catalog, videos, text flashcards) work normally. Card image URLs resolve to `null`. Only storage write/upload requests fail with 503 Service Unavailable.
- Images are uploaded through `POST /api/learning-support/flashcards/images` (multipart field `file`), returning `{key, url, contentType, size}`.
- Object keys follow `images/{userId}/{uuid}.{ext}`. Database stores only keys; URLs are generated dynamically in responses via `ObjectStorage.publicUrl`.
- Image keys on create/update must belong to the authenticated user, exist in storage, and **not already be in use** by another active flashcard or deck.
- Storage checks (`storage.exists`) run **outside database transactions** to prevent connection holding.
- **PUT semantics**: Omitting `imageKey` / `coverImageKey` in update requests preserves existing images; passing `null` or `""` explicitly deletes the image.
- Deletion of storage objects is reference-counted: an image is deleted after commit **only if no other active flashcard or deck references it**.

`GET /api/learning-support/flashcards/due?deckId=<uuid>&page=0&limit=20` returns the authenticated learner's active
due cards, ordered with never-reviewed cards first and then by their next review time. The query filters to an active
deck owned by that learner when `deckId` is provided. Results are paged in PostgreSQL; `limit` defaults to 20 and
cannot exceed 50. Card responses include the Leitner box and schedule; cards linked to a vocabulary sense also include
the item's `ipa`, `pronunciationAudioReference`, and the sense's `exampleSentence`. Custom card `exampleSentence` takes precedence over sense metadata.

`POST /api/learning-support/flashcards/{id}/reviews` accepts
`{"correct":true,"requestId":"<uuid>"}` and returns the updated card. A correct answer advances one box up to 5;
an incorrect answer resets the card to box 1. Replaying the most recent `requestId` is a no-op. The interval for the
resulting box comes from `library.srs.intervals-days`, defaulting to `[1, 2, 4, 8, 16]`.
See the [flashcard SRS contract](../../docs/contracts/flashcard-srs-v1.md) for request, response, and ownership details.

## Vocabulary notebook and catalog

Author lesson pickers use authenticated `GET /api/content/admin/vocabulary/suggestions?q=&page=0&size=20`:
bounded exact/prefix/substring ranking, active senses, and `hasMore`. Flyway V36 adds the active-lemma prefix/trigram
indexes and requires `pg_trgm`. Deploy Library before the updated frontend. See the
[author suggestions contract](../../docs/contracts/vocabulary-author-suggestions-v1.md) for limits and migration notes.

`GET /api/content/vocabulary?q=&page=0&size=20` browses active catalog items (maximum page size 50); `GET /api/content/vocabulary/{id}` returns one active item. These two GET routes are public and cacheable for five minutes. `/search`, `/senses`, writes, and `/api/content/admin/vocabulary/**` still require authentication. See the [vocabulary notebook contract](../../docs/contracts/vocabulary-notebook-v1.md).

The public catalog also supports `lang=EN|VI`, CEFR/topic filters, `/suggestions`, `/topics`, `/sets`, set words, and `/mindmap`. V19 adds UK/US pronunciation slots, CEFR and library-owned vocabulary topics, examples/collocations/thesaurus/common-mistake tables, and band/topic sets. IELTS band ranges are derived from CEFR in the domain. V20 adds six demo topics and demo enrichment for existing V4/V15 entries; frequency ranks remain null because no COCA source is loaded. The AWL flag is enabled only for verified Coxhead entries. **Demo content authored by AI; requires review by an IELTS examiner before production.**

Topics and sets are part of the Library dictionary and are independent from Content curriculum topics. Topic/set cover keys reuse the existing `flashcards` storage bucket and `POST /api/learning-support/flashcards/images`; no additional bucket or environment variable is required.

Sense pictures and pronunciation audio are not stored in `flashcards`. They go to the public `media` bucket (`LIBRARY_CATALOG_MEDIA_BUCKET`, default `media`), so authored vocabulary media does not share a bucket with learners' flashcard images:

- `POST /api/content/admin/vocabulary/sense-images` (multipart `file`, JPEG/PNG/WebP, max 2 MB) stores `vocabulary/images/{uuid}.{ext}` and returns `{mediaReference, mediaUrl, contentType, sizeBytes}`; the URL is kept as the sense `imageUrl`.
- `POST /api/content/admin/vocabulary/pronunciation` (multipart `file`, `lemma`, `accent` = `us` or `uk`; MP3/MP4/WAV/OGG, max 2 MB, the multipart limit of the service) stores `vocabulary/pronunciation/{us|uk}/{slug}.{ext}`, where `slug` is the normalized lemma with each run of characters outside a-z0-9 replaced by `-`. It is refused when an active word already has the lemma; an INACTIVE word (a dictation pronunciation row) is allowed and is switched on when the word is created. A file already stored under the key is never overwritten: the new one takes an 8-character suffix. The returned URL is stored in `audio_us_reference` / `audio_uk_reference`.
- `POST /api/content/admin/vocabulary` accepts optional `ipaUs`, `ipaUk`, `audioUsReference` and `audioUkReference` and writes them with the word in the same transaction.

Learners save vocabulary senses with `POST /api/learning-support/flashcards/notebook/entries`, list/filter/sort them at `/entries`, read aggregate counts at `/summary`, and set understanding at `/entries/{flashcardId}/level`. Existing flashcard review and delete routes remain in use. One non-deleted card is allowed per learner and sense; level is derived from Leitner boxes (1 UNKNOWN, 2 FAMILIAR, 3 LEARNING, 4–5 MASTERED). Notes use `sourceType=VOCABULARY_SENSE` and are limited to 300 characters. Migration V18 adds the partial unique index.

Reviews optionally accept `sessionId` and append `flashcard_review_events` in the review transaction only when the request is applied. Notebook progress includes weekly goals (`library.vocabulary.weekly-goal-default`, default 120), the six-band vocabulary map, topic/set progress, recent session result, and read-time achievements. Summary and entry responses only gain fields; entries accept `topicId` and `setId` filters. These authenticated endpoints scope every learner aggregate to the current user, use SQL aggregates, and do not call learning-service or award XP/points. Migration V21 adds review events and per-user weekly goals.

A video keeps its `topicId` as a plain reference: Library does not call Content to check that the topic exists, so the
calls between the two services run one way only (Content calls Library for vocabulary). `POST /internal/game-content/snapshots` serves `VOCABULARY` using the shared
[game snapshot contract](../../docs/contracts/game-content-snapshot-v1.md); Content serves `GRAMMAR`.

## Local setup

For the full container stack, run `docker compose up -d --build`. To run Library from the host, start PostgreSQL with
`docker compose up -d postgres` and set `LIBRARY_DB_URL=jdbc:postgresql://localhost:5440/library_db` and
`LIBRARY_DB_PASSWORD` to the same local value as `POSTGRES_PASSWORD`. Runtime config is in
`infra/config-server/config-repo/library-service.yaml`:

| Variable | Default or purpose |
| --- | --- |
| `LIBRARY_DB_URL` | `jdbc:postgresql://localhost:5440/library_db` |
| `LIBRARY_DB_USERNAME` | `postgres` |
| `LIBRARY_DB_PASSWORD` | Required database password; no fallback in service config |
| `GATEWAY_INTERNAL_JWT_SECRET` | Verifies Gateway's internal JWT; use the same value as Gateway |
| `SUPABASE_URL` | Supabase API URL for object storage |
| `SUPABASE_SECRET_KEY` | Supabase secret key for storage access |
| `LIBRARY_FLASHCARD_BUCKET` | Bucket name for flashcard illustrations (`flashcards` by default) |
| `LIBRARY_CATALOG_MEDIA_BUCKET` | Public bucket for vocabulary sense pictures and pronunciation audio (`media` by default) |

Key-backed vocabulary `pronunciationAudioReference` values resolve from the public `media` bucket and require `SUPABASE_URL`; without it, these values return `null` (existing HTTPS references are preserved).

Verify with `mvn -q -pl services/library-service -am test`. Migration tests use Testcontainers and require Docker.

## Wordly random vocabulary

POST `/internal/game-content/wordly/random` accepts `{"count":10}` (integer 1-100) and
returns `{"words":[{"sourceWordId":"<sense UUID>","answer":"AIR","meaning":"..."}]}`.
This is a service-to-service endpoint protected by the existing internal JWT mechanism,
not a Gateway/browser route. It returns up to count unique uppercase alphabetic answers
(1–100 letters), using ACTIVE items/senses with a nonblank Vietnamese meaning. Senses are
selected deterministically by sort_order/id before randomizing the distinct words.
The caller decides whether fewer than count words are sufficient for its game mode.
`data/wordly-starter-vocabulary.json` contains the 100-word starter dataset imported through
the ADMIN vocabulary API for local testing. It is not an automatic production seed.


POST `/internal/game-content/wordly/catalog` accepts `{"after":"","limit":500}`.
It returns the same words shape, ordered by uppercase answer, strictly after the cursor
(the previous page's last answer). limit is 1–500; an empty page ends pagination.
It uses the same ACTIVE/meaning/alphabetic filters as random and the same internal JWT.
Game stores these pages as a shared immutable dictionary version for guess validation and endless progression.
This endpoint is internal; it must not be exposed as a browser/Gateway route.

GET `/internal/game-content/wordly/filters` returns the active topics and how many usable words each level and topic
holds. Optional `minLength` and `maxLength` count only words of that many letters (both ends included); Game sends 3 and 7
for Wordly.

## Chưa làm / Known gaps

- **Dọn ảnh mồ côi (Orphaned images cleanup)**: Ảnh đã upload lên bucket nhưng người dùng hủy không tạo thẻ hoặc không lưu deck sẽ tồn tại trong bucket như rác. Cần một background job định kỳ (hoặc lifecycle rule trên bucket) để dọn dẹp các object không được tham chiếu trong DB.
- **Hạn mức tải ảnh theo người dùng (Per-user upload rate limit / quota)**: Hiện tại người dùng có thể tải lên ảnh 2MB mà chưa có hạn mức theo ngày (daily upload count / bandwidth quota). Cần bổ sung rate limit hoặc kiểm tra hạn mức lưu trữ theo tài khoản để tránh lạm dụng dung lượng storage.

## Mobile vocabulary study units

V39 adds author-curated study units and immutable published revisions in Library. CONTENT_AUTHOR alone may create, edit, validate, publish, reorder, and archive units under `/api/content/admin/vocabulary`; ADMIN alone is refused. Public GET reads are `/api/content/vocabulary/topics/{topicId}/units` and `/api/content/vocabulary/units/{unitId}`. Published content and its curriculum version are read from a consistent snapshot; draft edits (including LEARN/REVIEW kind) stay private until publication. Active senses are returned in author order and distinct-word totals count vocabulary items across units.

The implementation contract and delivery status are tracked in [the vocabulary study plan](../../plans/261106-2330-mobile-vocabulary-study/plan.md). Learner attempts and independent rewards use the authenticated vocabulary-study endpoints; live gateway acceptance is tracked with the delivery evidence.

V40 adds authenticated `/api/learning-support/vocabulary-study/progress` and attempt start/get/answer/complete APIs. Attempts keep generated WORD/CHOICE/MATCH/FILL snapshots for 14 days since last activity, enforce prerequisites and ownership, preserve first-try accuracy, and resume across devices. Start/resume and answer request IDs are durably replayed before current-state checks; reusing a key with different payload or path returns IDEMPOTENCY_CONFLICT. Completion is stored and replayed verbatim. Completion also returns the independently persisted vocabulary reward and summary.


V41 adds vocabulary-only XP (20 first completion, +10 perfect bonus, 500 XP per level), streak/freeze, hearts, and durable Points purchases. Replay awards no XP; a real new flashcard review maintains the vocabulary streak without creating a study profile, awarding XP, or affecting hearts. Normal capacity is 5 hearts and Premium capacity is 7, regenerated every 5 hours; a level-up fills the current capacity. Access plan reads run outside transactions and are cached for ten minutes; failure keeps the last stored capacity. This never imports or calls Learning web XP/streak/hearts.

Authenticated settings/summary are `/api/learning-support/vocabulary-study/me/settings` (PUT timezone) and `/me/summary` (GET), with `/me/hearts/refill` and `/me/streak/freeze` POST purchases. Refill costs 5 Points; freeze costs 10 times the consecutive frozen run including the next day, at most five consecutive days and one owned freeze. All prices and reward rules bind under `library.vocabulary-study.*` in Config Server; `ACCESS_SERVICE_URL` configures `library.access.base-url` (host default `http://localhost:8084`, Compose `http://access-service:8084`). No Access startup dependency is added.

Purchase flow is intent transaction -> Access HTTP outside transactions/locks -> effect transaction. Clients retry the same requestId after an uncertain 503; the immutable amount and `vocab-study:` idempotency key are preserved. A confirmed 402 removes the pending purchase without an effect. A PENDING purchase older than 15 minutes needs operator inspection; there is no background reconciliation job in this version. Two different purchase request IDs can both pass validation before either effect and both charge; this is the approved concurrency limit. Never manufacture flashcard reviews to obtain unit rewards.

V42 seeds Education and Environment with three curated eight-word LEARN units and one REVIEW unit each. Review words overlap the preceding lessons; each topic exposes 24 distinct vocabulary items. Seed publication metadata is checked against the real exercise generator. On an existing installation, a topic is skipped if author edits make any selected word, meaning or whole-word example unsuitable; catalog data is never reactivated or overwritten. Available demo lessons append after existing units and increment that topic's curriculum version once. Demo wording needs content-author review before production use.

Operational counters are `vocabulary_study_attempts_started`, `vocabulary_study_attempts_completed`, `vocabulary_study_purchases` (tags `kind`, `status`) and `vocabulary_study_access_failures`. Application counters count committed new transitions, so retries and rolled-back effects do not inflate them. Access failures count one terminal unavailable call after the shared retry policy, excluding 402/409 and recovered retries. Inspect old pending purchases with:

```sql
SELECT request_id, user_id, kind, amount, created_at
FROM vocabulary_study_purchases
WHERE status = 'PENDING' AND created_at < CURRENT_TIMESTAMP - INTERVAL '15 minutes';
```

Study configuration defaults (all keys below begin with `library.vocabulary-study.`):

| Key | Default |
|---|---|
| `xp.first-completion` / `xp.perfect-bonus` / `xp.level-xp` | 20 / 10 / 500 |
| `hearts.max` / `hearts.premium-max` | 5 / 7 |
| `hearts.regen-hours` / `hearts.refill-cost` | 5 hours / 5 Points |
| `hearts.plan-refresh-minutes` | 10 minutes |
| `streak.freeze-price` / `streak.max-consecutive-freezes` | 10 Points / 5 days |
| `default-timezone` | `Asia/Ho_Chi_Minh` |

`library.access.base-url` resolves from `ACCESS_SERVICE_URL`. Rule changes apply to new operations; pending purchases keep their recorded amount and completed results remain saved verbatim.

Keep the same requestId when resuming an uncertain purchase; inspect the Access ledger before any manual recovery. Run `scripts/verify-vocabulary-study.ps1 -BaseUrl http://localhost:18080 -Credential (Get-Credential)` against a fresh learner account. It exercises public reads, authenticated progress, resume, answers, completion replay and XP. Do not place credentials in committed scripts or logs. Required verification uses `mvn -pl services/library-service -o clean test` and `mvn -pl infra/api-gateway -o clean test` with Docker available.
