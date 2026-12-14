-- Human grading credits become a daily allowance: human_grading_credits_total is the number of credits
-- available per day and human_grading_credits_used counts those spent on human_grading_credits_day.
ALTER TABLE subscriptions ADD COLUMN human_grading_credits_day DATE;

-- Active subscriptions: the 90-day package (12 credits) becomes 8 per day, anything else with credits becomes 4 per day.
UPDATE subscriptions
SET human_grading_credits_total = CASE
        WHEN human_grading_credits_total >= 12 THEN 8
        WHEN human_grading_credits_total > 0 THEN 4
        ELSE 0
    END,
    human_grading_credits_used = 0,
    human_grading_credits_day = NULL,
    row_version = row_version + 1,
    updated_at = CURRENT_TIMESTAMP
WHERE status = 'ACTIVE';

UPDATE key_products SET human_grading_credits = 8 WHERE code = 'PREMIUM_90D';
