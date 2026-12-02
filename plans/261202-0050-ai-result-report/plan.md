# AI result report

Status: in progress (02/12/2026). Branch `feat/ai-result-report` in backend and frontend. Mobile is out of scope (user, 02/12/2026); the mobile work done on its local branch is not committed.

Learner reports an AI grading result from the result screen (Google Play AI-content policy). Examiner accepts or
dismisses. Accept: refund the points of that grading, drop its evidence from mastery. Contract:
`docs/contracts/ai-result-report-v1.md`. Swimlane: workspace `docs/ai-result-report/bf-05-ai-result-report.png`.

## Decisions (user, 02/12/2026)

- Reasons: offensive, wrong score, wrong feedback, other. One report per graded result.
- Examiner handles reports through the learning work queue.
- Accept refunds the debited points; Premium (`point_cost = 0`) gets nothing.
- Accept drops that grading's evidence; XP, streak, quests, badges, Practice pass, topic completion, course score and
  placement band stay as they are. Test essays (placement, topic, course, official practice) are reportable too.
- Examiner re-grading the score is a later version.
- Learner sees the outcome on the result screen, in a "my reports" list, as a web notification and by email.
- Accept carries a fault: `SCORE` (refund + evidence + reviews) or `FEEDBACK` (refund only).
- Limits: 5 reports per learner per rolling 24 h; only results graded within 30 days.
- Not doing: statistics of AI faults for content authors (user, 02/12/2026).
- The old web "Báo cáo chấm AI" feature (dead `/api/learning/ai-grading-reports`) is deleted.
- Reviews from the reported grading: pending optional ones become `CANCELLED`; blocking Practice ones of the reported
  question stop blocking and stay in the review basket.

## Phases

| Phase | Repo / area | Owner | Depends on |
| --- | --- | --- | --- |
| 1 Access: accept `AI_GRADING_REFUND` grants | backend `access-service`, `docs/contracts/access-points-v1.md` | controller | contract |
| 2 Learning: reports, work item, resolution, evidence drop, refund grant | backend `learning-service` | agent | contract |
| 3 Web: report button + examiner review in work queue | frontend | agent | contract |
| 4 Notification: consume `AiResultReportResolved.v1` → inbox item + email | backend `notification-service` | agent (after 2) | 2 |
| 6 Examiner alerts and 72 h deadline ([phase-06](phase-06-examiner-alerts-and-deadline.md)) | learning, user, common-events, notification, frontend | done | 2, 4 |
| 5 Docs: AGENTS.md §3.8 (reports; Mentor review does replace writing evidence), system-architecture | backend | controller | 1, 2 |

## Acceptance

- Learner reports from web (free Writing/Speaking, Practice essay/Speaking, topic test, placement); second report of the same result is refused; status shows on the screen.
- Examiner sees the report in the work queue, reads the essay/transcript and AI result, accepts or dismisses with a note.
- Accepted charged grading: learner wallet credited once with `AI_GRADING_REFUND` (idempotent on redelivery).
- Accepted evidence-bearing grading: only that grading's evidence is removed, mastery rebuilt; nothing else reverts.
- All client-visible errors in Vietnamese; tests per service green (`mvn -pl services/<svc> -am test`, web test/lint/typecheck).

## Risks

- Practice evidence is keyed by the attempt submit request, not the AI submission: delete by question version inside
  that attempt only.
- Assessment essays graded by Assessment's own fallback grader are not in Learning; not reportable in v1 (no Learning
  detail is shown for them either).
