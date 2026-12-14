-- A refunded credit that was spent on an earlier day cannot go back into that day's allowance, so it becomes a
-- bonus credit that lasts as long as the subscription. credit_source records which of the two each debit used.
ALTER TABLE subscriptions
    ADD COLUMN human_grading_bonus_credits INT NOT NULL DEFAULT 0 CHECK (human_grading_bonus_credits >= 0);
ALTER TABLE human_grading_credit_consumptions
    ADD COLUMN credit_source VARCHAR(10) NOT NULL DEFAULT 'DAILY' CHECK (credit_source IN ('DAILY', 'BONUS'));
