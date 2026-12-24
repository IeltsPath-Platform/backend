# common-events

Message contracts and broker topology shared by the services. Each contract is a record whose name carries its version
(`GradingCompletedV1`, `AssessmentCompletedV2`, `SpeakingGradingRequestedV1`, `SpeakingGradingCompletedV1`);
the contract document lives in `docs/contracts/`.

## Changing a contract

- **Adding an optional field:** keep the version. Consumers ignore fields they do not know: the JSON mapper must not fail on
  unknown properties, and each contract has a test that reads a sample with an extra field.
- **Renaming, removing, retyping, or changing the meaning of a field:** create the next version (`...V{n+1}`) with a new
  routing key. Publish both versions until every consumer has moved, then stop publishing the old one.
- **Every contract has a golden test:** a sample JSON in the test that must match what the record serializes to. A change
  that is not deliberate fails here first.

## Replaying dead-lettered messages

A message parked on a dead-letter queue is not retried by itself. After the cause is fixed, an administrator can send up to
500 messages per call back to the queue they came from:

```
GET  /api/notifications/admin/dead-letters                       # count per dead-letter queue
POST /api/notifications/admin/dead-letters/{queue}/replay?max=50  # {moved, remaining}
```

Replace `notifications` with the service's prefix (`/api/access/...`, `/api/assessments/...`, `/api/learning/...`, `/api/content/...`, `/api/community/...`,
`/api/games/...`, `/api/library/...`, `/api/grading/...`) for its own
queues. Only queues the
service declares are accepted; any other name returns 404.

- Fix the cause first. A message that fails again returns to its dead-letter queue, so replaying without a fix only repeats
  the failure.
- The replay takes each message without auto-acknowledgement and acknowledges it only after the broker confirms the
  republished copy. A broker failure leaves the message where it was.
- Each call is logged with the administrator's id, the queue name, the batch size and the counts, never the message body.
- When the broker fails part way, the call answers 503 `DEAD_LETTER_REPLAY_STOPPED` with `details.moved` and, when the
  broker can still say, `details.remaining`. An unknown queue is 404 `UNKNOWN_DEAD_LETTER_QUEUE`; a bad `max` is 400
  `INVALID_DEAD_LETTER_BATCH`.
- `GET .../dead-letters/{queue}/messages?limit=20` (at most 50) describes the messages at the head of a queue: message id,
  type, routing key, rejection count, last rejection time and the consumer's failure reason. It never returns bodies or other
  headers. The messages stay in the queue; the broker marks them redelivered.
- Prometheus alerts when a queue stays non-empty, or unreadable, for 10 minutes (`infra/prometheus/rules/dead-letters.yml`).
  The alerts exist only where the `observability` profile runs, and no alert receiver is configured.
- A replay can deliver a message a second time, when the first delivery was processed but its acknowledgement was lost. A
  message that reaches the same queue again must be handled by an idempotent consumer, keyed on the event id.
- A route that sends messages back through a shared exchange (`DeadLetterRoute.byOriginalRoutingKey`) needs the original
  routing key. The consumer records it in the `x-original-routing-key` header when it parks the message. A message parked
  before that header existed fails its replay and stays in the dead-letter queue.
