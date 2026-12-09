# Mock examiner credit recovery

Status: implementing, 2026-12-08.

The current consume/create/refund sequence can refund a debit while another request creates its review. A failed
cancellation refund also has no durable retry. Existing human grading behavior is outside this change.

- Assessment V43 adds a request intent and its immutable review snapshots/credit keys. One active generation per
  attempt and skill fixes the chosen examiner and work. Each new generation derives fresh stable keys.
- Persist PENDING before calling Access. All remote calls happen outside transactions. Opening reviews locks the
  intent and atomically records OPENED plus links; aborting can only change PENDING to REFUND_PENDING. A stale worker
  cannot open an aborted generation or refund an opened generation.
- Access V23 registers mock keys and terminal closure. Consume and close share the existing per-key advisory lock;
  closing also works before a debit exists. A late consume of a closed mock key is refused. Existing human credit
  refund/reconsume behavior stays unchanged for other keys.
- Assessment uses the existing service token issuer for additive Access mock-credit endpoints. Access accepts only
  the assessment service identity for these endpoints; background recovery never stores learner tokens.
- A bounded scheduled reconciler retries pending generations and refunds. Manual cancellation persists refund work
  in the same transaction as closing jobs. Additive `refundPending` tells the client that compensation is still running.
- Recovery preloads examiner metadata before the short local transaction; capacity is checked under its existing lock.

Validation: deterministic concurrent open/abort test, crash replay, failed refund retry, Access close-before-late-debit
and normal human reconsume regression. Migrations are additive; rollback is deployment rollback with intents retained
for the next recovery run. Do not delete pending or closed-key records.
