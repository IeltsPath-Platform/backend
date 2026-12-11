# System monitoring API v1

## Endpoint

`GET /api/admin/system/services` requires an authenticated `ADMIN` role.

Responses:

- `200 OK`: monitoring snapshot.
- `401 Unauthorized`: missing or invalid token.
- `403 Forbidden`: authenticated user without `ADMIN`.

```json
{
  "checkedAt": "2026-10-22T08:40:00Z",
  "services": [
    {
      "serviceId": "CONTENT-SERVICE",
      "status": "UP",
      "instances": [
        {
          "instanceId": "content-service:8082",
          "uri": "http://content-service:8082",
          "status": "UP",
          "responseMs": 34
        }
      ]
    },
    { "serviceId": "ACCESS-SERVICE", "status": "DOWN", "instances": [] }
  ]
}
```

## Snapshot rules

- `services` is the sorted union of service IDs registered in Eureka and the configured expected-service list. IDs are returned uppercase. The default expected services are `USER-SERVICE`, `ACCESS-SERVICE`, `ASSESSMENT-SERVICE`, `CONTENT-SERVICE`, `LEARNING-SERVICE`, `LIBRARY-SERVICE`, `COMMUNITY-SERVICE`, `GAME-SERVICE`, and `NOTIFICATION-SERVICE`. An expected service without registered instances is `DOWN` with an empty `instances` array.
- Each discovered instance is checked with `GET {uri}/actuator/health`; checks run concurrently with at most 32 health requests in flight. The request timeout is two seconds. Only the health `status` is returned; component details such as database and disk health are omitted. Connection errors, timeouts, and non-JSON responses are reported as `DOWN`.
- Instance status is one of `UP`, `DOWN`, `OUT_OF_SERVICE`, or `UNKNOWN`. Unknown or absent health status is `UNKNOWN`.
- Service status is `UP` when at least one instance is `UP`; otherwise it is `DOWN`.
- `API-GATEWAY` is included exactly once as `UP` for the request serving this response, even when the gateway is also registered in Eureka. `CONFIG-SERVER` and `EUREKA-SERVER` are included and checked through the gateway's configured service URLs. These entries use the same instance and health fields as discovered services.
- `checkedAt` is the UTC timestamp when the snapshot was created. `responseMs` is the elapsed request time in milliseconds, including failed health checks.
- Health details are not logged at INFO level. This API is read-only and does not start or stop services.

## Cursor search for staff monitoring

The ADMIN-only routes below use [admin-search-v1](admin-search-v1.md): size defaults to 20 (1–50), includeTotal to false. Existing `/services` and owner peek/replay contracts remain unchanged.

| GET path | Keyword/filter scope | Sorts (first is default) |
|---|---|---|
| `/api/admin/system/services/search` | q matches folded service ID/display label; status UP/DOWN/UNKNOWN/OUT_OF_SERVICE | NAME_ASC, STATUS_ASC, INSTANCES_DESC |
| `/api/admin/system/dead-letter-queues/search` | q matches service key/name, scope, queue/DLQ name; service filter; includeEmpty defaults false | MESSAGES_DESC, MESSAGES_ASC, NAME_ASC |

The five common page fields are extended with `checkedAt` (UTC snapshot time), `partial`, `unavailableServices` (owner-to-message map), and `messageCounts` (owner-to-count/null map; empty for service health). Queue rows contain `id,service,serviceName,scope,deadLetterQueue,queue,messages`. `totalElements` counts matching rows only when includeTotal is true and the snapshot is complete; it stays null for any partial snapshot. Unreachable queue owners contribute no invented empty rows: their unavailable message and null count remain explicit. Message-count facets apply q/includeEmpty but omit the service filter, and count messages rather than queues.

Queue owners and service-filter values are exactly `access,assessment,learning,notification,content,library,community,game`. Gateway reads at most 100 queue records per owner with four concurrent owner calls, three-second HTTP timeouts and a nine-second outer owner deadline, using resilient calls and the caller's internal ADMIN bearer/correlation. This is separate from the seven runtime owners of the search implementation. No message-body search is performed; owner-specific peek remains a preview of at most the first 50 messages.

The first request stores an immutable snapshot in shared Redis for **60 seconds from creation**, without sliding renewal. All Gateway instances can continue it with the same signing configuration. This snapshot TTL is independent of the signed cursor's default **30-minute** TTL; expiry of either requires a fresh first batch. A missing/expired snapshot returns `400 CURSOR_EXPIRED`. Redis read/write failure returns 503, without an in-memory fallback. Service-health discovery failure yields an explicit partial UNKNOWN snapshot when Redis remains available.
