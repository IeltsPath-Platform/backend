-- Terminal compensation fences only the keys registered by the mock examiner workflow.
CREATE TABLE mock_examiner_credit_keys (
    credit_key UUID PRIMARY KEY,
    user_id UUID NOT NULL,
    closed_at TIMESTAMPTZ
);
