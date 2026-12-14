---
date: 2026-12-11
session: admin-search-and-scroll
---

# Journal: administration search and cursor scrolling

## Context

The approved change moves dynamic administration lists and pickers to server search and cursor loading across Content, Library, User, Access, Assessment, Learning and API Gateway. [Contract](../contracts/admin-search-v1.md), [plan](../../plans/261211-0109-admin-api-search-and-scroll/plan.md).

## What changed

The implementation adds common cursor primitives while keeping SQL, permissions and projections with each owner. Counts and summaries come from server queries; selected labels use bounded lookups. Existing learner APIs and business writes remain compatible, with an additive Library partial reorder that preserves unseen set members.

Assessment searches examiner quality through a local revisioned name projection. User owns names and deletion events; bounded reconciliation fills historical identities without an HTTP call in search or inside a database transaction. The integration fixes use confirmed retry before ACK, preserve HTTP correlation, fence batched reconciliation by an unexpired lease and name the new Assessment migration V50 after V49.

## Decisions and trade-offs

| Decision | Consequence |
|---|---|
| Keyset pagination with a shared five-field response | Stable continuation avoids offset shifts; changing sort/filter fields can still change live membership. Refresh remains necessary. |
| Exact totals on request, facets with explicit filter scope | The UI need not load every page to count; aggregate query cost still needs representative measurement. |
| Local QA name projection | Name search works before pagination without cross-service database access; eventual consistency and a 503 during incomplete initialization are explicit. |
| Shared Redis monitoring snapshots | Any Gateway instance can continue the same metadata snapshot; its 60-second lifetime is distinct from the signed cursor's default 30 minutes. Missing owners remain partial, never fabricated zero counts. |
| Bounded lookup/reorder and real scroll-container sentinels | Partial lists preserve selected data and unseen membership; static checks alone do not establish browser behavior. |

## Verification and next steps

This documentation pass ran source/link checks only. Previously reported focused/backend checks include passes, but full runs and subsequent fixes have different coverage; no combined all-green result is claimed. Content's full run and Assessment's post-integration focused run remain primary/fixer-owned at this checkpoint. Final frontend static checks must cover subsequent integration edits. No frontend tests/build, live new-API browser/Network check, production EXPLAIN or deployment is claimed here.

The primary owns final verification, plan status and acceptance. Runtime adoption requires new migrations and rebuilding/restarting the seven owners with common-search/current configuration, User directory initialization and Gateway Redis. See the [documentation handoff](../../plans/261211-0109-admin-api-search-and-scroll/reports/documentation-finalization.md) for the dated evidence boundary and remaining discrepancies.
