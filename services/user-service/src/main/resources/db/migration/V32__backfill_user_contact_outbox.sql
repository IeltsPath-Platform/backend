-- One-time backfill: enqueue user.email-verification-state.v1 into outbox_events for every existing
-- non-deleted account with an email so notification-service populates user_contacts for staff/examiners
-- and pre-existing users via the shared outbox relay.
INSERT INTO outbox_events (id, aggregate_type, aggregate_id, event_type, payload, status, retry_count, created_at)
SELECT event_id,
       'User',
       u.id,
       'user.email-verification-state.v1',
       jsonb_build_object(
               'eventId', event_id,
               'eventType', 'user.email-verification-state.v1',
               'occurredAt', to_char(now() AT TIME ZONE 'UTC', 'YYYY-MM-DD"T"HH24:MI:SS.US"Z"'),
               'userId', u.id,
               'verified', u.email_verified_at IS NOT NULL,
               'email', u.email,
               'displayName', u.full_name
       )::text,
       'PENDING',
       0,
       now()
FROM (
    SELECT id, email, full_name, email_verified_at, gen_random_uuid() AS event_id
    FROM users
    WHERE deleted_at IS NULL
      AND email IS NOT NULL
      AND btrim(email) <> ''
) u
WHERE NOT EXISTS (
    SELECT 1
    FROM outbox_events oe
    WHERE oe.aggregate_id = u.id
      AND oe.event_type = 'user.email-verification-state.v1'
);
