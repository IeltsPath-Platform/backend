# Admin search and cursor response v1

Approved 2026-12-11. [Implementation plan](../../plans/261211-0109-admin-api-search-and-scroll/plan.md). Runtime owners are **Content, Library, User, Access, Assessment, Learning and API Gateway**. Existing learner/public reads, numbered-page APIs and business writes retain their contracts; the additive vocabulary partial-reorder operation is described below.

## Shared request and response

New list routes use `GET .../search`. Parameters and enum values are case-sensitive unless stated otherwise.

| Parameter | Contract |
|---|---|
| `q` | Optional literal substring; trim surrounding whitespace, at most 100 Unicode code points, reject NUL. Blank browses the permitted dataset. Case/accent folding applies to supported text fields; `%`, `_` and backslash are literal. Searchable fields are resource-specific. |
| `size` | Default 20; 1–50. |
| `cursor` | Omit for the first batch; send `nextCursor` unchanged for continuation. Maximum encoded length 8,192 characters. |
| `sort` | Resource allowlist below; every order has a deterministic unique tie-breaker. |
| `includeTotal` | Default false; request the exact filtered total, normally on the first batch. |

```json
{
  "content": [{"id": "item-1"}, {"id": "item-2"}],
  "size": 20,
  "hasMore": false,
  "nextCursor": null,
  "totalElements": 2
}
```

Rows above are illustrative. `size` is the requested limit, not the number returned. The server applies visibility and supported filters before the keyset predicate, probes at most `size + 1` rows, and creates continuation from the last **returned** row. The final batch always has `hasMore=false`, `nextCursor=null`; an empty match returns `200` and `content=[]`. `totalElements` excludes the continuation predicate; it is zero for an empty counted result and null when not requested. Monitoring also returns null when its snapshot is partial. Nullable fields always serialize. Summary and lookup endpoints below have separate shapes.

Invalid supported filter values, sort, query, size or cursor return `400` with a Vietnamese message in the owner's error envelope. Shared errors include `INVALID_QUERY`, `INVALID_SIZE`, `INVALID_SORT`, `INVALID_CURSOR`, `CURSOR_EXPIRED`; resource validators also use codes such as `INVALID_FILTER`/`INVALID_RANGE`. Do not assume every controller rejects unknown parameters: only the filters documented for that route are supported.

## Continuation and consistency

`shared/common-search` supplies `CursorPage`, `SearchRequest`, `SearchText`, `SearchScope` and `CursorCodec`; it has no Spring/JDBC dependency or business authorization. Services own their SQL and projections. Signed cursors bind resource, caller, effective visibility, keyword, filters and sort. They do not authenticate a request or bypass current access checks.

Default cursor lifetime is **30 minutes**. A database cursor holds no transaction across requests: changing a sort/filter field can change live membership. Refresh after writes or external changes; this is not a frozen database snapshot. Monitoring instead uses an immutable Redis snapshot whose separate lifetime is **60 seconds from creation**, not renewed by paging. A still-valid signed cursor can therefore fail with `CURSOR_EXPIRED` when its monitoring snapshot has expired.

## Content

All paths in this table are relative to `/api/content/admin`. CONTENT_AUTHOR can read all rows listed here. EXAMINER can read only courses, knowledge points, relations, context, health and error types; ADMIN alone is not sufficient. Examiner KP/context reads are active-only, health always checks active KPs, and examiner error search forces ACTIVE without forcing APPROVED. Course search itself does not force ACTIVE.

All Content resources accept the base sorts `code`, `codeDesc`, `name`, `nameDesc`, `createdAt`, `createdAtDesc`; the table gives defaults and additional sorts. Uppercase aliases map to these names (`CODE_ASC`, `CODE_DESC`, `NAME_ASC`, `NAME_DESC`, `CREATED_AT_ASC`, `CREATED_AT_DESC`, `UPDATED_AT_DESC`, `ORDER_ASC`, `ORDER_DESC`, `BAND_ASC`, `COVERAGE_ASC`, `VERSION_DESC`) only where the resulting sort is allowed.

| GET path | Filters beyond the shared parameters | Default / additional sorts |
|---|---|---|
| `/courses/search` | `status,band,ids` | `band` |
| `/curriculum/search` | `courseId,kind,status` | `code` |
| `/topics/search` | `courseId,parentId,status,skill,ids,excludeTreeId` | `order`; `orderDesc` |
| `/topics/{id}/lessons/search` | `courseId,status,ids`; path supplies `topicId` | `order`; `orderDesc` |
| `/knowledge-points/search` | `courseId,topicId,skill,kind,cefrLevel,status,includeInactive,ids,codes,excludeId,flagged,issue` | `code`; `cefrDesc` |
| `/knowledge-points/{id}/relations/search` | `direction,status,includeInactive`; path supplies `knowledgePointId` | `code` |
| `/knowledge-points/context/search` | `knowledgePointIds,includeInactive` | `code` |
| `/knowledge-tree/health/search` | `issue,skill,courseId` | `code` |
| `/error-types/search` | `category,reviewStatus,active,status,knowledgePointId,ids,skill,codes` | `code` |
| `/questions/search` | `skill,purpose,status,importRef,onlyFree,exceptBlockId,knowledgePointIds,ids` | `code` |
| `/packages/search` | `type,status,skill,accessLevel,standalone,courseId,topicId,lessonId,knowledgePointId,placementPool,excludeType,scope,sourceCode,partNo,ids` | `code`; `updatedAtDesc` |
| `/ai-drafts/search` | `kind,status`; creator is always the caller | `createdAtDesc` |
| `/rubrics/search` | `task,status,code`; default status DRAFT | `code` |
| `/rubrics/versions/search` | `task,status,code`; no default status restriction | `versionDesc` |
| `/writing-review-coverage/search` | `cefrLevel,coverage` | `coverage` |
| `/writing-review-coverage/{code}/packages/search` | Path supplies `knowledgePointCode` | `code` |

Content filters accept repeated or comma-separated values, deduplicated, at most 50 values per filter (150 characters each). Booleans and `direction` are scalar. IDs are UUIDs except topic `parentId=root` and topic `courseId=unassigned`; the latter must stand alone. `band` is 0–9 in half steps. Supported enums:

- `skill`: READING, LISTENING, WRITING, SPEAKING, ALL. On KP search ALL also matches null skill. `cefrLevel`: A1, A2, B1, B2, C1, C2, NONE (null level).
- `status`: ACTIVE/INACTIVE for course/topic/KP/error; DRAFT/PUBLISHED/ARCHIVED for lesson/question/package; curriculum accepts both groups. Drafts: QUEUED, GENERATING, READY, FAILED, APPROVED, REJECTED, EXPIRED. Rubrics: DRAFT, ACTIVE, RETIRED.
- `kind`: curriculum COURSE/TOPIC/LESSON; KP GRAMMAR/VOCABULARY/STRATEGY/PRONUNCIATION; AI draft QUESTIONS/COURSE/PRACTICE_SET/SECTION_QUESTIONS.
- `direction`: BOTH, PREREQUISITES, DEPENDENTS. `issue`: ISOLATED, MISSING_METADATA, LEVEL_VIOLATION; KP search also accepts NO_QUESTION (no published question). Several issues match a point that has any of them; `flagged=true` is the first three together. `purpose`: LEARNING, EXAM, PLACEMENT.
- Package `type`/`excludeType`: MOCK_TEST, PLACEMENT_TEST, PRACTICE_SET, PRACTICE_TEST, LESSON, TOPIC_TEST, COURSE_TEST. `accessLevel`: FREE/PREMIUM; `placementPool`: BAND_0_3/BAND_3_5/BAND_5_9; `scope`: FULL/PART/LIBRARY/CHECKPOINT; `partNo`: 1–4.
- Error `category`: GRAMMAR, VOCABULARY, COHERENCE, TASK, READING_STRATEGY, LISTENING_STRATEGY, SPELLING_NUMBER, PRONUNCIATION; `reviewStatus`: DRAFT/APPROVED. `task`: TASK_1/TASK_2/SPEAKING for rubrics. `coverage`: ALL/SUFFICIENT/SHORTAGE.

`q` searches code and name/title, except questions and rubrics use code; question `importRef` is a separate exact filter. Draft search covers ID and origin/KP/package labels, not source text or generated content. Error skill WRITING uses non-`SPK_` codes in GRAMMAR/VOCABULARY/COHERENCE/TASK/SPELLING_NUMBER; SPEAKING uses `SPK_` codes. `codes` is an exact code filter, not keyword expansion.

Curriculum matches include breadcrumbs, bounded to 50 topic ancestors. Context returns edges with `from`, `to`, `fromNode`, `toNode`; relations return KP rows with `isPrerequisite`/`isDependent`; health returns one row per KP/issue. `courseId` on KP search follows the KP's topic/course ownership, not lesson use. Omitted context IDs return no edges. Bounded embedded references expose their count/has-more metadata where available; absence from a loaded batch is not proof a relation is absent.

Package `standalone=true` means no course, topic **or** lesson attachment. Writing coverage has its own eligibility: PRACTICE_SET with **no lesson**, current published package version, a single WRITING section skill and ESSAY/SHORT checklist evidence. It counts distinct question-version IDs per trimmed checklist KP code, includes active Writing KPs with zero evidence and legacy checklist codes, and marks SUFFICIENT at three. Searching a contributing package code finds the KP without narrowing its evidence count.

`GET /packages/summary` returns facet maps for `skill,accessLevel,status,placementPool`; `GET /writing-review-coverage/summary` returns a `coverage` map. Each map includes `ALL`, applies the other filters and `q`, and omits only its own facet filter; these are not cursor pages. Detail payloads remain on existing detail reads, including author rubric `GET /rubrics/{code}/{version}`. Search projections and derived row fields are defined by [Content SQL](../../services/content-service/src/main/java/com/ieltspath/content/infrastructure/persistence/adapter/AdminContentSearchSql.java).

## Library

All routes are CONTENT_AUTHOR-only and owned by Library despite the `/api/content/admin/vocabulary` prefix.

| Relative GET path | Filters / keyword fields | Sorts (first is default) |
|---|---|---|
| `/items/search` | `lang` en/vi/all (default all), `cefr,topicId,setId,status,senseStatus`; en matches lemma, vi matches Vietnamese meaning, all also matches English definition | LEMMA_ASC, LEMMA_DESC, CREATED_DESC, CREATED_ASC; SET_ORDER_ASC only with setId |
| `/sets/{setId}/words/search` | `topicId`; path fixes set and language is all | Same item sorts, including SET_ORDER_ASC |
| `/topics/search` | `status`; slug, name, Vietnamese name | ORDER_ASC, NAME_ASC, NAME_DESC, CODE_ASC, CODE_DESC |
| `/sets/search` | `kind` BAND/TOPIC, `topicId,status,cefr`; title or ID | ORDER_ASC, NAME_ASC, NAME_DESC |

`status`/`senseStatus`: ACTIVE/INACTIVE; `cefr`: A1–C2. Item filters use a qualifying sense before count/pagination. `senseStatus=ACTIVE` also removes inactive senses from returned items and recomputes embedded counts; set words return member senses only. The total counts items, not senses. `POST /topics/lookup` and `/items/lookup` accept `{ "ids": [...] }` with 1–50 UUIDs and return arrays for selected labels/details.

Additive write: `PUT /sets/{id}/items/order` accepts an array of 1–50 distinct **sense IDs** already in the set. It locks the set, normalizes existing ranks, and places the supplied senses in their existing slots in the requested order, preserving every omitted member and their relative order. It does not replace set membership. Existing write routes retain their contracts.

## User

| GET route | Permission / filters / keyword fields | Sorts (first is default) |
|---|---|---|
| `/api/users/admin/users/search` | ADMIN; `role,status,excludeSelf=false`; full name, email, ID | CREATED_DESC, CREATED_ASC, NAME_ASC, NAME_DESC |
| `/api/users/learners/search` | STAFF_MANAGER; CUSTOMER-only, `status`; full name, email, ID; restricted learner projection | CREATED_DESC, CREATED_ASC, NAME_ASC, NAME_DESC |
| `/api/users/admin/users/{id}/auth-events/search` | ADMIN; `eventType,from,to`; event type, correlation ID, **masked** IP | CREATED_DESC, CREATED_ASC |
| `/api/users/admin/users/{id}/login-history/search` | ADMIN; `success,from,to`; IP and user-agent as exposed by the existing login-history contract | CREATED_DESC, CREATED_ASC |
| `/internal/users/sales-staff/search` | STAFF_MANAGER bearer forwarded by Access; `active`; display name (profile name, falling back to full name), email | NAME_ASC, NAME_DESC |

Roles: ADMIN, CUSTOMER, CONTENT_AUTHOR, EXAMINER, SALES_STAFF, STAFF_MANAGER. User status: ACTIVE, INACTIVE, LOCKED, PENDING_VERIFY, DELETED. Audit dates are UTC instants `[from,to)` with `from < to`. `eventType`: PASSWORD_CHANGED, PASSWORD_RESET, PASSWORD_SET, GOOGLE_LINKED, GOOGLE_UNLINKED, GOOGLE_PASSWORD_CLEARED, SESSION_REVOKED, SESSIONS_REVOKED_ALL, REFRESH_REUSE_DETECTED, REAUTH_SUCCEEDED, REAUTH_FAILED, ACCOUNT_STATUS_CHANGED, ROLE_CHANGED, ADMIN_USER_CREATED, ACCOUNT_DELETED. Audit JSON details are not keyword-searched. `POST /internal/users/sales-staff/lookup` accepts `{ "ids": [...] }`, 1–50 UUIDs. Assessment's service-only lookup is a different [staff directory contract](staff-directory-v1.md).

## Access

Paths are relative to `/api/access`. `manager` routes require STAFF_MANAGER, `sale` routes SALES_STAFF; product search requires authentication. Sales scope always uses the authenticated subject.

| GET path | Filters / keyword fields | Sorts (first is default) |
|---|---|---|
| `/manager/batches/search` | `productId,month`; batch code/label | CREATED_DESC, CREATED_ASC, CODE_ASC, CODE_DESC |
| `/manager/batches/{code}/keys/search` | `state,saleId,pool=false,held=false`; displayed code hint only | SEQUENCE_ASC, SEQUENCE_DESC |
| `/sale/issued/search` | `productId,state`; displayed code hint only, issued keys belonging to caller | ISSUED_DESC, ISSUED_ASC |
| `/manager/sales/search` | `active`; User-owned name/email search, bounded Access holdings enrichment | NAME_ASC, NAME_DESC |
| `/key-products/search` | `status` ACTIVE/INACTIVE, `keyType` POINTS/PREMIUM; product code/name | CODE_ASC, CODE_DESC, NAME_ASC, NAME_DESC |
| `/manager/overview/{batches,products}/search` | `productId,month,availableOnly=false,poolOnly=false`; group code/label | CODE_ASC, CODE_DESC, NAME_ASC, NAME_DESC, AVAILABLE_ASC, AVAILABLE_DESC; default CODE_DESC for batches, NAME_ASC for products |
| `/sale/stock/{batches,products}/search` | `productId,availableOnly=false`; caller holdings, group code/label | Same aggregate sorts/defaults |

Key states: READY, ISSUED, ACTIVATED, REVOKED, EXPIRED. `pool` cannot combine with `held` or `saleId`. `month` is `YYYY-MM`, evaluated on batch creation in Asia/Ho_Chi_Minh. Aggregate totals count matching groups, while each row carries state counts; `availableOnly` retains groups with READY keys. User performs sales pagination first; Access enriches at most 50 IDs without changing order/count/cursor, outside the HTTP transaction. `POST /manager/sales/lookup` accepts `{ "ids": [...] }`, 1–50 UUIDs. No search returns or searches full activation codes, ciphertext or hashes. See [key distribution](key-distribution-v1.md).

## Assessment, Learning and monitoring

| GET route | Permission / supported filters | Sorts (first is default) |
|---|---|---|
| `/api/assessments/grading-jobs/search` | EXAMINER; `mode=HUMAN,status,skill,source,task,deadline,workState,overdue` | DUE_FIRST, DUE_LAST, CREATED_ASC, CREATED_DESC, ATTENTION_FIRST |
| `/api/assessments/qa-reviews/queue/search` | CONTENT_AUTHOR; same filters; exclude self-review, respect claims | Same queue sorts |
| `/api/assessments/qa-reviews/mine/search` | CONTENT_AUTHOR; same filters, assigned to caller and unfinished | CLAIMED_ASC, DUE_FIRST, DUE_LAST, CREATED_ASC, CREATED_DESC |
| `/api/assessments/examiners/me/completed/search` | EXAMINER; `skill,source,from,to`; caller's completed structured human reviews | COMPLETED_DESC, COMPLETED_ASC |
| `/api/assessments/admin/examiner-quality/search` | CONTENT_AUTHOR; `q` matches folded display name or examiner ID, no other resource filter | DIFFERENCE_DESC, COUNT_DESC, RATE_DESC, NAME_ASC |
| `/api/learning/admin/work-items/search` | EXAMINER; `queue=EXAMINER`, `status` ACTIVE/OPEN/IN_PROGRESS/DONE, `kind` | CREATED_ASC, CREATED_DESC |
| `/api/admin/system/services/search` | ADMIN; `status` UP/DOWN/UNKNOWN/OUT_OF_SERVICE; service ID/display label | NAME_ASC, STATUS_ASC, INSTANCES_DESC |
| `/api/admin/system/dead-letter-queues/search` | ADMIN; `service`, `includeEmpty=false`; service, scope, queue and DLQ names | MESSAGES_DESC, MESSAGES_ASC, NAME_ASC |

Assessment queue/history keywords match job IDs only (an optional leading `#` is removed), preserving blind grading. Queue `status` is CSV, default QUEUED,PROCESSING; allowed QUEUED/PROCESSING/COMPLETED/FAILED/CANCELLED, intersected with the view's scope. `skill`: WRITING/SPEAKING; `source`: LESSON/PRACTICE/TEST/MOCK/PLACEMENT/OFFICIAL_PRACTICE/TOPIC_GATE/COURSE_GATE; `task`: TASK_1/TASK_2/SHORT; `workState`: QUEUED/PROCESSING; `deadline`: DUE_SOON/OVERDUE/ON_TIME. `overdue=true` aliases OVERDUE only when deadline is absent. Completed-history dates use UTC `[from,to)`; date filters are not applied to queue searches, and task/status/deadline/workState are not completed-history filters.

Queue responses add `counts`: ALL, QUEUED, PROCESSING, DUE_SOON, OVERDUE when `includeTotal=true`, otherwise `{}`. Counts cover unfinished work with the same caller/q/skill/source/task, omitting status/deadline/workState selection; `totalElements` applies the selected supported filters. Draft presence counts as PROCESSING even while job status is QUEUED. Due soon is 36–48 hours after requested/created time, overdue starts at 48 hours; badges and queue predicates share a cursor-retained clock boundary. Quality search uses the local name projection and returns `503 STAFF_DIRECTORY_UNAVAILABLE` until all referenced identities have a projection. Details: [admin area](admin-area-v1.md), [staff directory](staff-directory-v1.md).

Learning `q` matches work-item ID or subjectRef, never learner identity/content. Omitted status has no status restriction; ACTIVE means unfinished. Kinds: MID_COURSE_REMEDIATION, POST_COURSE_REMEDIATION, LEARNER_FLAG, AI_RESULT_REPORT. Subject metadata is resolved only for returned rows, without remote calls. Existing work synchronization and writes remain in place. See [Learning staff](learning-staff-area-v1.md).

Monitoring responses add `checkedAt`, `partial`, `unavailableServices` (owner-to-message map), `messageCounts` (owner-to-count/null map). Queue `service` accepts access, assessment, learning, notification, content, library, community, game. Unavailable owners remain explicit, with null message counts; `totalElements=null` whenever partial, even if a total was requested. Message-count facets apply q/includeEmpty and omit only service. These are metadata searches; owner peek/replay still previews at most 50 head messages. Redis failure returns 503; there is no process-local snapshot fallback. See [monitoring](system-monitoring-v1.md).

## Frontend and rollout

`useCursorList` isolates results by query/user/roles, cancels stale requests, deduplicates row IDs, preserves the first total when continuation totals are null and prevents concurrent or repeated-cursor loops. Navbar search debounces 300 ms; Enter submits immediately. Load-more errors retain rows; retry after INVALID_CURSOR/CURSOR_EXPIRED or a repeated cursor starts from the first batch, while network retry repeats the failed batch. `InfiniteSentinel` includes keyboard loading and uses the actual scroll container (including horizontal course tabs). Refresh after writes; do not fetch every page or sort/filter a partial list locally.

`app.search.cursor-secret` is configured by `ADMIN_SEARCH_CURSOR_SECRET`, falling back to `GATEWAY_INTERNAL_JWT_SECRET`; service beans fall back to `app.auth.internal-jwt-secret`. `app.search.cursor-ttl` uses `ADMIN_SEARCH_CURSOR_TTL`, default `PT30M` (positive Duration). Service/purpose-specific HMAC derivation separates cursor signing from JWT signing. Instances of each owner must share the seed; rotation invalidates existing cursors. Never put this configuration in frontend env or log raw cursors, keywords containing personal data, grading content or full keys.

Before enabling these frontend reads in a runtime, apply the owners' new Flyway migrations and rebuild/restart **Content, Library, User, Access, Assessment, Learning and API Gateway** with `common-search` and current configuration. Relevant migration additions are Content V174/V175, User V30/V31, Access V24, Library V49, Assessment V50 and Learning V87; do not rewrite applied migrations. User directory/outbox and Assessment initialization must be ready before quality search can succeed. Gateway needs shared Redis for monitoring continuation. Config Server must serve the updated shared settings; cursor beans read configuration at startup, so changing config alone does not update running instances. `common-search` is a library, not an eighth runtime service. This document records requirements, not a deployment or a claim that all tests/browser/performance checks passed.
