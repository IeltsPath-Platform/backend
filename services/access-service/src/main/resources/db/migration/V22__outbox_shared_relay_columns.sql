-- The shared outbox relay leases a row with next_attempt_at and fails it for good with failed_at.
-- The status column stays and is kept in step by the relay, so the rows read the same to older code.
-- Rows kept as NOT_RELAYED are never claimed.
ALTER TABLE outbox_events
    ADD COLUMN failed_at TIMESTAMPTZ,
    ADD COLUMN next_attempt_at TIMESTAMPTZ;

UPDATE outbox_events SET failed_at = now() WHERE status = 'FAILED' AND failed_at IS NULL;

CREATE INDEX idx_access_outbox_due ON outbox_events (created_at, id)
    WHERE status = 'PENDING' AND published_at IS NULL AND failed_at IS NULL;
