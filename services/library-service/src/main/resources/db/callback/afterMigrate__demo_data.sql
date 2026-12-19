-- A vocabulary notebook for two of the test learners user-service seeds, so the notebook, review and deck screens have
-- data at once. Written after every Flyway migrate while DEMO_DATA_ENABLED is true (the default; production sets it to
-- false). Idempotent: ids come from the learner and the word, so a card or deck the learner deletes stays deleted and a
-- card they reviewed keeps its schedule.
--
--   premium@ielts.demo  ...1013  the 12 words of the Education topic over all five Leitner boxes, 5 of them due now,
--                                one deck of 6 cards, a weekly goal and ten days of review history
--   points@ielts.demo   ...1012  the same
--   free@ielts.demo     ...1011  none, to show an empty notebook
DROP TABLE IF EXISTS pg_temp.demo_cards;
CREATE TEMP TABLE demo_cards AS
SELECT md5('demo-card:' || learner.user_id || ':' || word.sense_id)::uuid AS id, learner.user_id, word.*,
       (ARRAY[1, 1, 1, 2, 2, 3, 3, 3, 4, 4, 5, 5])[word.position] AS box,
       -- The first five are due; the others were reviewed recently enough to wait for their box's interval.
       (ARRAY[1, 2, 3, 3, 4, 1, 2, 3, 2, 5, 4, 9])[word.position] AS reviewed_days_ago
FROM (VALUES ('00000000-0000-0000-0000-000000001012'::uuid), ('00000000-0000-0000-0000-000000001013'::uuid))
     AS learner(user_id)
CROSS JOIN (
    SELECT s.id AS sense_id, i.lemma, s.vietnamese_meaning, s.example_sentence,
           row_number() OVER (ORDER BY si.sort_order, s.id)::int AS position
    FROM vocabulary_set_items si
    JOIN vocabulary_senses s ON s.id = si.sense_id AND s.status = 'ACTIVE'
    JOIN vocabulary_items i ON i.id = s.vocabulary_item_id AND i.status = 'ACTIVE'
    WHERE si.set_id = 'c2000000-0000-4000-8000-000000000101'
    ORDER BY position LIMIT 12
) word
WHERE '${demoData}' = 'true'
  AND NOT EXISTS (SELECT 1 FROM deleted_users gone WHERE gone.user_id = learner.user_id);

-- Boxes wait 1, 2, 4, 8 and 16 days (library.flashcard.srs), as Flashcard.review computes.
INSERT INTO flashcards (id, user_id, source_type, vocabulary_sense_id, source_reference_id, front, back, example_sentence,
                        status, leitner_box, last_reviewed_at, next_review_at, review_count, created_at, updated_at)
SELECT id, user_id, 'VOCABULARY_SENSE', sense_id, sense_id, lemma, vietnamese_meaning, left(example_sentence, 1000),
       'ACTIVE', box, now() - reviewed_days_ago * INTERVAL '1 day',
       now() + ((ARRAY[1, 2, 4, 8, 16])[box] - reviewed_days_ago) * INTERVAL '1 day',
       box, now() - INTERVAL '14 days', now() - reviewed_days_ago * INTERVAL '1 day'
FROM demo_cards
ON CONFLICT DO NOTHING;

-- One review on each of the last ten days (by whole days before the first run), and the last review of every card.
INSERT INTO flashcard_review_events (id, user_id, flashcard_id, vocabulary_sense_id, correct, reviewed_at)
SELECT md5('demo-review:' || c.id || ':' || review.days_ago)::uuid, c.user_id, c.id, c.sense_id, review.correct,
       now() - review.days_ago * INTERVAL '1 day'
FROM demo_cards c
JOIN flashcards f ON f.id = c.id
CROSS JOIN LATERAL (
    SELECT c.reviewed_days_ago AS days_ago, c.box > 1 AS correct
    UNION
    SELECT c.position, TRUE WHERE c.position <= 10 AND c.position > c.reviewed_days_ago
) review
ON CONFLICT DO NOTHING;

INSERT INTO vocabulary_weekly_goals (user_id, target_words)
SELECT DISTINCT user_id, 50 FROM demo_cards
ON CONFLICT DO NOTHING;

INSERT INTO flashcard_decks (id, user_id, name, description, status, created_at, updated_at)
SELECT DISTINCT md5('demo-deck:' || user_id)::uuid, user_id, 'Từ vựng chủ đề Giáo dục', 'Các từ hay gặp trong đề Writing và Speaking',
       'ACTIVE', now() - INTERVAL '10 days', now() - INTERVAL '10 days'
FROM demo_cards
ON CONFLICT DO NOTHING;

-- Only when the deck is first written: a card the learner takes out of the deck is not put back. A deck of the same name made
-- by hand keeps its own cards.
INSERT INTO flashcard_deck_items (deck_id, flashcard_id, sort_order)
SELECT d.id, f.id, c.position
FROM demo_cards c
JOIN flashcard_decks d ON d.id = md5('demo-deck:' || c.user_id)::uuid AND d.status = 'ACTIVE' AND d.created_at = now() - INTERVAL '10 days'
JOIN flashcards f ON f.id = c.id AND f.status = 'ACTIVE'
WHERE c.position <= 6
ON CONFLICT DO NOTHING;

DROP TABLE demo_cards;
