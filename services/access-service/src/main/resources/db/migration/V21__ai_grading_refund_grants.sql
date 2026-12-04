-- Learning can send a grant that gives back the points of an AI grading whose report an examiner accepted.
-- The grant references the debit ledger entry; one refund per debit.
ALTER TABLE point_credit_requests
    DROP CONSTRAINT IF EXISTS point_credit_requests_reason_check;

ALTER TABLE point_credit_requests
    ADD CONSTRAINT point_credit_requests_reason_check
        CHECK (reason IN ('STREAK_MILESTONE', 'KP_MASTERED', 'DAILY_QUEST', 'BADGE', 'AI_GRADING_REFUND'));

CREATE UNIQUE INDEX uq_point_credit_requests_ai_grading_refund
    ON point_credit_requests (reference_id)
    WHERE reason = 'AI_GRADING_REFUND';
