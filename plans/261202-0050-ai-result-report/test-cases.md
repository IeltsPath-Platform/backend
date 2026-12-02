# AI result report: test cases

Every case must map to at least one automated test (file + test name) before the PR. Status is filled in at the audit.
Contract: `docs/contracts/ai-result-report-v1.md`.

## Learning: create a report (`POST /api/learning/ai-result-reports`)

| # | Case | Expected |
| --- | --- | --- |
| C1 | Free Writing, `GRADED` by AI | 201, `PENDING`, one `AI_RESULT_REPORT` work item in the EXAMINER queue |
| C2 | Free Speaking, `GRADED` | 201 |
| C3 | Practice essay, `GRADED` | 201 |
| C4 | Practice Speaking, `GRADED` | 201 |
| C5 | Assessment essay graded by Learning (`essay_grading_jobs` done, own user) | 201 |
| C6 | Subject of another learner | 404 `AI_RESULT_NOT_FOUND` |
| C7 | Unknown subject id | 404 `AI_RESULT_NOT_FOUND` |
| C8 | Not graded yet (`GRADING`, `PAYMENT_PENDING`, `FAILED`) | 409 `AI_RESULT_NOT_REPORTABLE` |
| C9 | Graded by an examiner, not AI | 409 `AI_RESULT_NOT_REPORTABLE` |
| C10 | Second report of the same subject | 409 `AI_RESULT_ALREADY_REPORTED`, `details.reportId` |
| C11 | Graded more than 30 days ago | 409 `AI_RESULT_TOO_OLD` |
| C12 | 6th report within 24 h; a report 25 h old does not count | 429 `AI_RESULT_REPORT_LIMIT`; the older one lets a new report pass |
| C13 | Two parallel creates when 4 reports exist | exactly one 201, one 429 |
| C14 | `OTHER` without note; note > 1000; unknown reason or subject type | 400, Vietnamese message |
| C15 | EXAMINER or anonymous calls create | 403 / 401 |
| C16 | Every client error above | `message` in Vietnamese with diacritics, stable `details.code` |

## Learning: read

| # | Case | Expected |
| --- | --- | --- |
| R1 | `GET ?subjectType&subjectId` with no report | 404 `AI_RESULT_REPORT_NOT_FOUND` |
| R2 | Same with a report | report view incl. `status`, `fault`, `refundedPoints` |
| R3 | `GET /mine` | only own reports, newest first, `hasNext` correct across pages, `promptPreview`, no N+1 |
| R4 | Staff detail `GET /admin/ai-result-reports/{id}` | learner text or transcript, AI result as stored; CUSTOMER gets 403 |

## Learning: resolve (`POST /admin/ai-result-reports/{id}/resolution`)

| # | Case | Expected |
| --- | --- | --- |
| S1 | DISMISS | `DISMISSED`, note stored, work item `DONE`, no refund grant, evidence and reviews unchanged, resolved event in outbox |
| S2 | ACCEPT `SCORE`, charged free Writing | refund grant: reason `AI_GRADING_REFUND`, amount = `point_cost`, `referenceId` = debit ledger id, grant id = UUIDv5(report id); `refundedPoints` = 3; nothing to drop |
| S3 | ACCEPT `SCORE`, Premium (`point_cost = 0`) | no grant, `refundedPoints` = 0 |
| S4 | ACCEPT `FEEDBACK`, charged | refund grant only; `kp_evidence`, mastery, `review_items` unchanged |
| S5 | ACCEPT `SCORE`, lesson essay | its `lesson_writing` evidence removed, mastery rebuilt, pending optional `WRITING_CRITERION` reviews from it `CANCELLED`, DONE ones untouched |
| S6 | ACCEPT `SCORE`, Practice essay | only that question's evidence in that attempt removed; other questions and other attempts keep theirs; blocking `PRACTICE` review of that question's KPs becomes non-blocking and stays `PENDING`; a blocking review of another failed question stays blocking |
| S7 | ACCEPT `SCORE`, Practice Speaking | `lesson_speaking` and `error_trap` evidence of that question removed; `SPEAKING_CRITERION` / traceable `ERROR_PATTERN` pending reviews `CANCELLED` |
| S8 | ACCEPT `SCORE`, assessment essay | only that item's `assessment` evidence removed; topic completion, course score, placement band unchanged; no refund |
| S9 | ACCEPT `SCORE` | XP ledger, streak, quests, Practice pass, `question_attempt_events` unchanged |
| S10 | Resolve an already resolved report | 409 `AI_RESULT_REPORT_RESOLVED` |
| S11 | Two parallel resolutions | one succeeds, one 409; exactly one refund grant |
| S12 | ACCEPT without `fault`; missing or long note | 400 |
| S13 | CUSTOMER or CONTENT_AUTHOR resolves | 403 |
| S14 | `CANCELLED` review status | not listed as pending, not counted as done or skipped anywhere (lists, counts, report) |

## Access (refund)

| # | Case | Expected |
| --- | --- | --- |
| A1 | Refund grant for an own `AI_GRADING_DEBIT` | credited, ledger `AI_GRADING_REFUND`, not capped by the daily limit, not counted in it |
| A2 | Same grant redelivered | same result, credited once |
| A3 | Second grant for the same debit | refused (`FAILED INVALID_PAYLOAD`) |
| A4 | Unknown debit, another user's debit, amount above the debit | refused |

## Notification

| # | Case | Expected |
| --- | --- | --- |
| N1 | Resolved event: DISMISS, ACCEPT `SCORE` with refund, ACCEPT `FEEDBACK` without refund | inbox item `AI_RESULT_REPORT_RESOLVED` with the exact text per outcome and `subjectType/subjectId/attemptId` in data |
| N2 | Same events | one email with outcome, examiner note and link |
| N3 | Learner switched learning mail off | inbox item yes, email no |
| N4 | Same event twice | one inbox item, one email |
| N5 | Unreadable payload | DLQ after retries, nothing written |

## End to end (isolated Compose stack, seeded accounts)

| # | Case | Expected |
| --- | --- | --- |
| E1 | `points@` submits free Writing (3 points), reports `WRONG_SCORE`; `examiner1@` accepts `SCORE` | wallet back +3 through RabbitMQ, inbox item for `points@`, report `ACCEPTED`, work item `DONE` |
| E2 | `premium@` reports, examiner accepts `FEEDBACK` | no refund, inbox item with the FEEDBACK text |
| E3 | `free@` sends a 6th report in 24 h | 429 with the Vietnamese message |

## Web

| # | Case | Expected |
| --- | --- | --- |
| W1 | Result screens | button only when graded by AI; hidden when older than 30 days (where the date is known) |
| W2 | Modal validation | no reason, `OTHER` without note, > 1000 chars: red text under the field, no toast |
| W3 | Submit | success shows status; 409 already reported refetches; 429 / too old show the backend message as toast and keep the input |
| W4 | Status texts | pending (+ `dueAt` line when present), ACCEPTED `SCORE`, ACCEPTED `FEEDBACK`, DISMISSED; refund line only when > 0 |
| W5 | Examiner modal | accept needs `fault` + note, dismiss needs note; resolved report read-only; 409 resolved shows message |
| W6 | Examiner queue | open and "Đã xử lý" filters |
| W7 | My reports page | list, pagination, row links to the right result screen |
| W8 | Notification `AI_RESULT_REPORT_RESOLVED` | text, link per subject type, fallback to my reports |
| W9 | `CANCELLED` review | shown as "Đã hủy", never as pending |
| W10 | Old "Báo cáo chấm AI" | no route, menu entry or code left |

## Examiner alerts and deadline (phase 6)

| # | Case | Expected | Test |
| --- | --- | --- | --- |
| D1 | New report | `dueAt` = sent + 72 h in the view, the work item detail and the event; `AiResultReportCreated.v1` in the outbox without the note | `CreateAiResultReportUseCaseTest#theReportIsDueAfter…` |
| D2 | Refused report | no event | `CreateAiResultReportUseCaseTest#aRefusedReportWritesNoEvent` |
| D3 | `due_at` stored, missing or not after `created_at` refused by the database | | `AiResultReportIntegrationTest#theDeadlineIsStoredWithTheReportAndMustFollowItsCreation` |
| D4 | Work item subject carries `dueAt`; an old item has none | | `WorkItemSubjectResolverTest` |
| D5 | Relay routes the created event to `learning.events` | | `PlacementSpeakingOutboxRelayTest`, `AiResultReportCreatedV1JsonTest` |
| D6 | User-service lists every active examiner, accepting or not; no token 401 | | `JdbcExaminerDirectoryReaderTest`, `ExaminerControllerSecurityTest` |
| D7 | Created event kept once; decision closes it, in either order; contract breaks dead-lettered | | `AiReportDigestBrokerIntegrationTest` |
| D8 | Digest: one mail per examiner per hour, new reports oldest first, decided report not listed, next run nothing new | | `AiReportDigestBrokerIntegrationTest` |
| D9 | Only overdue reports: one reminder a day; new reports that day still go out with the overdue count | | `AiReportDigestBrokerIntegrationTest` |
| D10 | User-service down: no mail, nothing marked, next run sends | | `AiReportDigestBrokerIntegrationTest`, `UserExaminerRosterClientTest` |
| D11 | Examiner with learning mail off gets none | | `AiReportDigestBrokerIntegrationTest` |
| D12 | > 10 new reports: 10 lines and "Và N báo cáo khác"; another instance claimed first: no mail; one examiner's mail fails, the others still go | | `AiReportDigestUseCaseTest` |
| D13 | Notification → user edge has no cycle | | `ServiceDependencyGraphTest` |
| W11 | Queue loads report items in Learning's real shape (`subject.type = AI_RESULT_REPORT`); "Quá hạn" / "Còn X giờ"; none far off, decided or without deadline | | `WorkQueuePage.reports.test.tsx` |
| W12 | Badge on "Việc cần làm": count of open reports, none at 0 or on error, refreshed after a decision, no request for other staff | | `AdminSidebar.test.tsx` |
| W13 | Learner status "Giám khảo sẽ phản hồi trước …" while pending | | `ReportAiResult.test.tsx` (already there) |

Not covered: an end-to-end run of the digest on the Compose stack (the E2E run above was before phase 6).

## Audit (02/12/2026, 03:55)

Commands: `mvn -B -pl services/access-service,services/learning-service,services/notification-service,shared/common-events,infra/api-gateway -am test`
→ BUILD SUCCESS (access 221, learning 2225, notification 198, api-gateway 84, common-events 32; 0 failures; skipped only the
live contract tests `SupabaseStorageContractTest` and `AzureSpeechClientLiveTest`, which need real credentials).
Web: `npm run typecheck`, `npm run lint` clean; `npx vitest run` 2899/2900, the one failure is `mediaHostPolicy.test.ts`
(reads `VITE_SUPABASE_MEDIA_HOST` from the local `.env`; not touched by this branch).

| Group | Status |
| --- | --- |
| C1–C16, R1–R4, S1–S13 | covered, pass (case → test table in the learning report) |
| S14 | partly: repository and use-case tests; no end-to-end test of `GET /api/learning/report` with a cancelled review |
| A1–A4 | covered, pass (`PointCreditIntegrationTest#aiGradingRefundGivesBackOneDebitOnceOutsideTheDailyLimit`) |
| N1–N5 | covered, pass (`AiResultReportResolvedBrokerIntegrationTest`, `AiResultReportResolvedInboxIntegrationTest`, `AiResultReportMailTest`) |
| W1–W10 | covered, pass; W1 cannot hide the button after 30 days on the topic-test and Writing result screens (no date in their data), the server refuses with 409 instead |
| Practice set submitted after an accepted SCORE report | covered, pass (`SubmitPracticeAttemptUseCaseTest#anEssayWhoseScoreAnExaminerFoundWrongBeforeTheSetWasSubmittedIsNoEvidenceAndRaisesNoReview`) |
| E1–E3 | run 02/12/2026 14:17–14:28, see below |

## End to end run (02/12/2026)

Stack: Compose project `ielts-e2e` (own ports and volumes), jars of this branch, `docker-compose.yml` plus a throwaway
override: an OpenAI-compatible stub returning one fixed valid grade (no real LLM), mailpit for SMTP, no Supabase/Azure.
Services: gateway, config, eureka, user, content, access, assessment, learning, notification, PostgreSQL, RabbitMQ, Redis.
Machine: i5-14400F, 16 GB, with other apps open (about 1 GB of commit left). Prompt: `PT-WRITING-01` Task 2.

| Check | Result |
| --- | --- |
| E1 `points@` free Writing graded by AI, 3 points debited (997 → 994) | pass |
| E1 report `PENDING`, `AI_RESULT_REPORT` work item in the EXAMINER queue, examiner detail has prompt, essay, AI result | pass |
| E1 work item PATCH to `DONE` refused 409 `AI_RESULT_REPORT_NOT_DECIDED` | pass (body is `{detail, code}`, Learning's shape for this endpoint; contract now says so) |
| E1 ACCEPT `SCORE`: `refundedPoints` 3, wallet back to 997 through `learning.points` → Access, one ledger row `AI_GRADING_REFUND` +3 referencing the debit | pass |
| E1 work item `DONE`, inbox item `learning.ai-result-report-resolved.v1` with report id, learner sees ACCEPTED/SCORE/note | pass |
| E1 second resolution 409 `AI_RESULT_REPORT_RESOLVED`, refund still once; second report of the same result 409 | pass |
| E2 `premium@` graded without debit, ACCEPT `FEEDBACK`, `refundedPoints` 0, balance unchanged, inbox item | pass |
| E3 `points@` 5 reports in 24 h accepted, 6th 429 `AI_RESULT_REPORT_LIMIT`, "Bạn đã gửi 5 báo cáo trong 24 giờ qua. Hãy thử lại sau." | pass |
| E3 `GET /mine?size=2`: 2 items, `hasNext` true, `promptPreview` set | pass |
| Mail: `premium@` ACCEPT `SCORE` → one email "Giám khảo đã phản hồi báo cáo kết quả AI của bạn" with the examiner note, link `/practice/writing/submissions/{id}/result` (a web route), unsubscribe link; not sent twice | pass |

Found while running (not caused by this branch, affect every learning mail on a local stack):
- Notification learns a learner's address only from `UserEmailVerificationStateV1`. The seeded accounts are inserted by
  SQL, so none has a contact until user-service runs its backfill (`user.backfill.verification-state.enabled=true`);
  until then no learning mail reaches them. The run turned the backfill on.
- `docker-compose.yml` does not pass `NOTIFICATION_MAIL_UNSUBSCRIBE_SECRET` to notification-service, so `LearningMailGate`
  keeps every learning mail (and its queues) off on the local Compose stack even with `NOTIFICATION_MAIL_ENABLED=true`.
  `scripts/production/render-env.py` does not write it (nor the SMTP and mail settings) into `notification-service.env`
  either, so production mails depend on that file being edited by hand. The run set a test secret. Fixed on this branch:
  Compose passes the secret and `NOTIFICATION_API_BASE_URL`, `render-env.py` writes the mail settings (and refuses mail
  on without SMTP, sender or a 32-character secret), Notification logs which setting is missing at startup. Events resolved while the mail queue did not exist
  (the first E1/E2) got an inbox item but no email, as designed for a switched-off mail.
