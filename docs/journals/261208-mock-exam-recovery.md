# Mock exam credit recovery and result refresh

Date: 2026-12-08. Branch: `feat/mock-exam` in backend and frontend. Verification is still in progress; see [the verification report](../../plans/261207-1730-mock-exam-simulation/reports/verification.md).

Examiner review exposed a real compensation gap: a credit could be consumed before a review was created, while a crash or failed refund left no durable retry. Concurrent requests also meant a delayed worker could spend an old key after another worker had refunded it. A catch-and-refund block could not establish a safe final outcome across those boundaries.

Assessment now persists immutable request generations and per-work credit keys before calling Access. Short transactions protect intent transitions; remote calls run outside them. Pending creation/refunds survive restart and are replayed by a bounded scheduler. Access records a terminal close for mock keys: it refunds an existing debit once and rejects a late debit even if close arrived first. Ordinary lesson/practice review behavior stays on its existing contract. Migration compatibility and deployment order matter: Access V23 must precede the new Assessment V43 consumer.

The result page had a separate visible defect: a finished examiner review could leave the AI band on screen. The frontend now polls pending review state and reloads the result when review status changes, including an already-finished review on initial load. If refresh fails temporarily, the existing report remains visible with a retry instead of disappearing. Pending compensation has its own message, so cancellation does not prematurely claim that credit has returned.

The implementation keeps the existing Premium credit policy: one credit per eligible essay, one for Speaking, no Free point fee. Automated concurrency, refund recovery and UI regressions are the immediate evidence needed. Real audio/micro/AI acceptance and the original preflight-before-fee requirements remain open; local unit tests do not settle those.
