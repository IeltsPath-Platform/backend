-- The description said "để hỏi và không phủ định" (to ask and not to negate), the opposite of what the point teaches.
-- It is shown to authors and sent to the model. A description an author has already changed is left alone.
UPDATE knowledge_points
SET description = 'Dùng do/does/did để hỏi và phủ định.', updated_at = CURRENT_TIMESTAMP
WHERE code = 'G40_QUESTIONS_NEGATIVES' AND description = 'Dùng do/does/did để hỏi và không phủ định.';
