# Staff directory v1

Updated 2026-12-11. User owns staff display names. Assessment stores a local projection solely to search and sort examiner quality before cursor pagination; it does not query the User database or use this projection to authorize grading.

## Event

The shared `StaffDirectoryChangedV1` record is published on the durable `user.events` topic exchange with routing key `user.staff-directory-changed.v1`:

```json
{
  "eventId": "00000000-0000-0000-0000-000000000001",
  "userId": "00000000-0000-0000-0000-000000000002",
  "displayName": "Tên giám khảo",
  "deleted": false,
  "revision": 1,
  "occurredAt": "2026-12-11T00:00:00Z"
}
```

The example contains illustrative identifiers. `revision` is a durable, monotonically increasing per-user version. User retains directory entries after staff roles are removed so historical examiner results remain searchable. Account deletion produces a tombstone with `deleted=true` and `displayName=null`; it does not publish email, credentials or grading content. Revision and outbox entry are persisted in the same transaction as the name/deletion change. The existing common outbox relay publishes after that transaction.

Assessment applies only a newer revision, making duplicate and reordered deliveries harmless. An authoritative deletion tombstone (positive revision or deletion event marker), or Assessment's existing deleted-user marker, prevents a name from reappearing. Revision zero without an event marker is reserved for a lookup result for a missing/nonstaff identity and can be replaced by a later positive revision. The projection does not change historical scores or account permissions.

Assessment owns queue `assessment.staff-directory-changed.v1`, retry queue with suffix `.retry`, DLQ with suffix `.dlq`, and exchange `assessment.staff-directory.dlx`. The listener uses shared `MessageRetry`/`RetryTopology`: a transient failure is acknowledged only after a confirmed retry publication; invalid payloads or exhausted retries go through `DeadLetterParking`. Retry delay defaults to 30,000 ms (`assessment.messaging.retry-delay-ms`), maximum deliveries to five (`assessment.messaging.max-delivery-attempts`); `assessment.messaging.consumer-enabled` controls listener startup. The directory DLQ is registered with Assessment's existing ADMIN replay API.

## Bounded initialization and reconciliation

`POST /internal/users/staff-directory/v1/lookup` accepts `{ "userIds": ["..."] }`, from 1 to 50 UUIDs, deduplicated by User. It requires the internal JWT subject derived from `assessment-service` plus the CUSTOMER role issued by `AssessmentServiceTokenProvider`; a normal CUSTOMER bearer alone is insufficient. Ordinary user bearers and other service identities are denied. Gateway does not expose `/internal/**`.

The response is `{ "items": [{ "userId": "...", "displayName": "...", "deleted": false, "revision": 1 }] }`. A missing/nonstaff identity is represented by a null-name tombstone at revision zero. This endpoint is a bounded ID lookup, not a public staff directory.

Each discovery round adds at most 50 previously unscheduled, nondeleted examiner IDs referenced by QA records, then claims at most 50 due IDs using `FOR UPDATE SKIP LOCKED`, a two-minute lease and fencing token. The User HTTP call runs through `ResilientCall` outside transactions and locks, preserving correlation through the shared HTTP customizer. One local transaction locks the returned claimed IDs with an unexpired matching token, batch-upserts eligible revisions and releases answered IDs; successful entries are checked again after one hour. Crashes, incomplete HTTP results and lookup errors leave work eligible after lease expiry. This bounds discovered IDs and reconciliation writes per round, not total database scan cost.

`assessment.staff-directory.reconcile-enabled` defaults to true; the initial delay and interval default to 30,000 ms through `assessment.staff-directory.reconcile-initial-delay-ms` and `assessment.staff-directory.reconcile-delay-ms`. These settings affect background synchronization, not the authority of User as the source of display names.

All examiner-quality `/search` requests return `503 STAFF_DIRECTORY_UNAVAILABLE` while any QA-referenced identity lacks a local projection; this also applies when q is blank. User migration V30 seeds existing staff locally without publishing a backfill event, so Assessment reconciliation supplies the initial lookup. Assessment's new migration is V50 (`admin_search_and_staff_directory`), following V49. Names are eventually consistent after User changes; neither cursor pagination nor the directory promises a transaction snapshot across services. See [admin search](admin-search-v1.md) for cursor/configuration and rollout semantics.
