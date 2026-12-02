-- Every revocation of an access token (one session, or a whole account) is recorded in the transaction that caused it.
-- The Redis keys the Gateway reads are written after the commit and can fail; a job writes again the rows that are still
-- inside the life of an access token, so a revocation is not lost when Redis was not reachable at that moment.
CREATE TABLE access_token_revocations (
    id UUID PRIMARY KEY,
    subject_type VARCHAR(10) NOT NULL CHECK (subject_type IN ('SESSION', 'USER')),
    subject_id UUID NOT NULL,
    revoked_at TIMESTAMPTZ NOT NULL
);

CREATE INDEX idx_access_token_revocations_revoked_at ON access_token_revocations (revoked_at);
