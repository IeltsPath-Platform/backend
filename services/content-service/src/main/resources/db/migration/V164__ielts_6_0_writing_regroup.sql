-- IELTS 6.0 Writing is regrouped into three chặng, each about one task type, and its lessons stop hanging a Practice off
-- themselves. The three existing Writing topic rows keep their ids and their place in the course (sort order 601, 604
-- and 611), so learners' progress and the position of the practice-test milestones stay attached:
--   TREES_WRITING      -> Task 2: opening and argument        (W3, T1_W, W2)
--   DEMO_WRITING       -> Task 1: describing data             (W1, W5, W60-1, W60-2)
--   IELTS_6_0_WRITING  -> Task 2: coherence and two views     (W4, W60-3, T2_W)
-- Lessons inside a chặng follow the knowledge-point prerequisites: a point is taught before the point that needs it
-- (T1_W states an opinion before W2 develops it; W5 and W60-1 teach trend language and perfect tenses before W60-2 asks
-- for key features). The five rubric-criterion points depend on points of every chặng, so they move to the last one.
-- The point "Describing data trends" (V60_DATA_TREND_WORDS) duplicated DEMO_WRITING_TREND_LANGUAGE; it is merged into it.
-- The new teaching material is AI-authored: it requires review by an IELTS-qualified examiner before it is shown to
-- learners as definitive teaching material.

-- 1. Merge the duplicate trend point into the one that stays: every reference follows, then the duplicate goes.
DO $$
DECLARE
    duplicate UUID;
    survivor UUID;
BEGIN
    SELECT id INTO duplicate FROM knowledge_points WHERE code = 'V60_DATA_TREND_WORDS';
    SELECT id INTO survivor FROM knowledge_points WHERE code = 'DEMO_WRITING_TREND_LANGUAGE';
    IF duplicate IS NULL OR survivor IS NULL THEN RETURN; END IF;

    INSERT INTO question_knowledge_points (question_version_id, knowledge_point_id, weight)
    SELECT question_version_id, survivor, weight FROM question_knowledge_points WHERE knowledge_point_id = duplicate
    ON CONFLICT (question_version_id, knowledge_point_id) DO NOTHING;
    DELETE FROM question_knowledge_points WHERE knowledge_point_id = duplicate;

    INSERT INTO lesson_knowledge_points (lesson_id, knowledge_point_id)
    SELECT lesson_id, survivor FROM lesson_knowledge_points WHERE knowledge_point_id = duplicate
    ON CONFLICT (lesson_id, knowledge_point_id) DO NOTHING;
    DELETE FROM lesson_knowledge_points WHERE knowledge_point_id = duplicate;

    INSERT INTO lesson_block_knowledge_points (block_id, knowledge_point_id)
    SELECT block_id, survivor FROM lesson_block_knowledge_points WHERE knowledge_point_id = duplicate
    ON CONFLICT (block_id, knowledge_point_id) DO NOTHING;
    DELETE FROM lesson_block_knowledge_points WHERE knowledge_point_id = duplicate;

    INSERT INTO knowledge_point_prerequisites (knowledge_point_id, prerequisite_id)
    SELECT survivor, prerequisite_id FROM knowledge_point_prerequisites
    WHERE knowledge_point_id = duplicate AND prerequisite_id <> survivor
    ON CONFLICT (knowledge_point_id, prerequisite_id) DO NOTHING;
    INSERT INTO knowledge_point_prerequisites (knowledge_point_id, prerequisite_id)
    SELECT knowledge_point_id, survivor FROM knowledge_point_prerequisites
    WHERE prerequisite_id = duplicate AND knowledge_point_id <> survivor
    ON CONFLICT (knowledge_point_id, prerequisite_id) DO NOTHING;
    DELETE FROM knowledge_point_prerequisites WHERE knowledge_point_id = duplicate OR prerequisite_id = duplicate;

    UPDATE error_types SET knowledge_point_id = survivor, updated_at = CURRENT_TIMESTAMP
    WHERE knowledge_point_id = duplicate;

    DELETE FROM knowledge_points WHERE id = duplicate;
END $$;

-- 2. Rename the three chặng.
UPDATE topics SET name = 'Task 2: mở bài và lập luận',
    description = 'Mở bài đúng yêu cầu, nêu quan điểm rõ ràng và triển khai lý do kèm ví dụ trong bài Task 2.',
    updated_at = CURRENT_TIMESTAMP
WHERE code = 'TREES_WRITING';
UPDATE topics SET name = 'Task 1: mô tả số liệu',
    description = 'Viết overview, dùng từ chỉ xu hướng và thì hoàn thành, chọn đặc điểm chính để mô tả biểu đồ và bảng số liệu.',
    updated_at = CURRENT_TIMESTAMP
WHERE code = 'DEMO_WRITING';
UPDATE topics SET name = 'Task 2: mạch lạc và hai quan điểm',
    description = 'Nối ý bằng từ nối và đại từ tham chiếu, rồi trình bày cân bằng hai quan điểm kèm ý kiến riêng.',
    updated_at = CURRENT_TIMESTAMP
WHERE code = 'IELTS_6_0_WRITING';

-- 3. Move the lessons. Sort orders are shifted out of the way first because (topic, sort order) is unique.
UPDATE lessons SET sort_order = sort_order + 1000, updated_at = CURRENT_TIMESTAMP
WHERE topic_id IN (SELECT id FROM topics WHERE code IN ('TREES_WRITING', 'DEMO_WRITING', 'IELTS_6_0_WRITING'));

UPDATE lessons l SET topic_id = t.id, sort_order = plan.position, updated_at = CURRENT_TIMESTAMP
FROM (VALUES ('W3', 'TREES_WRITING', 1), ('T1_W', 'TREES_WRITING', 2), ('W2', 'TREES_WRITING', 3),
             ('W1', 'DEMO_WRITING', 1), ('W5', 'DEMO_WRITING', 2), ('W60-1', 'DEMO_WRITING', 3), ('W60-2', 'DEMO_WRITING', 4),
             ('W4', 'IELTS_6_0_WRITING', 1), ('W60-3', 'IELTS_6_0_WRITING', 2), ('T2_W', 'IELTS_6_0_WRITING', 3))
         AS plan(lesson_code, topic_code, position)
JOIN topics t ON t.code = plan.topic_code
WHERE l.code = plan.lesson_code;

-- 4. A knowledge point lives in the chặng that teaches it first. TR_W_OPINION is also revisited by T2_W.
UPDATE knowledge_points kp SET topic_id = t.id, updated_at = CURRENT_TIMESTAMP
FROM (VALUES ('DEMO_WRITING_TOPIC_SENTENCE', 'TREES_WRITING'), ('TR_W_OPINION', 'TREES_WRITING'),
             ('DEMO_READING_W2_OPINION', 'TREES_WRITING'),
             ('DEMO_READING_W1_CHART', 'DEMO_WRITING'), ('DEMO_WRITING_TREND_LANGUAGE', 'DEMO_WRITING'),
             ('G60_PERFECT_TENSES', 'DEMO_WRITING'), ('W60_T1_KEY_FEATURES', 'DEMO_WRITING'),
             ('DEMO_WRITING_LINKING', 'IELTS_6_0_WRITING'), ('W60_PARAGRAPH_COHESION', 'IELTS_6_0_WRITING'),
             ('DEMO_WRITING_CRITERION_TA', 'IELTS_6_0_WRITING'), ('DEMO_WRITING_CRITERION_TR', 'IELTS_6_0_WRITING'),
             ('DEMO_WRITING_CRITERION_CC', 'IELTS_6_0_WRITING'), ('DEMO_WRITING_CRITERION_LR', 'IELTS_6_0_WRITING'),
             ('DEMO_WRITING_CRITERION_GRA', 'IELTS_6_0_WRITING'))
         AS plan(point_code, topic_code)
JOIN topics t ON t.code = plan.topic_code
WHERE kp.code = plan.point_code;

-- An error-trap point sits under the same topic as the grammar point it hangs off, so it follows its parent.
UPDATE knowledge_points trap SET topic_id = parent.topic_id, updated_at = CURRENT_TIMESTAMP
FROM error_types et
JOIN knowledge_points parent ON parent.id = et.knowledge_point_id
WHERE et.trap_knowledge_point_id = trap.id AND trap.topic_id <> parent.topic_id;

-- 5. Prerequisites that fix the teaching order; a database that lost one gets it back.
INSERT INTO knowledge_point_prerequisites (knowledge_point_id, prerequisite_id)
SELECT dependent.id, prerequisite.id
FROM (VALUES ('DEMO_READING_W2_OPINION', 'TR_W_OPINION'),
             ('W60_T1_KEY_FEATURES', 'DEMO_READING_W1_CHART'),
             ('W60_T1_KEY_FEATURES', 'G60_PERFECT_TENSES'),
             ('W60_T1_KEY_FEATURES', 'DEMO_WRITING_TREND_LANGUAGE')) AS link(dependent_code, prerequisite_code)
JOIN knowledge_points dependent ON dependent.code = link.dependent_code
JOIN knowledge_points prerequisite ON prerequisite.code = link.prerequisite_code
ON CONFLICT (knowledge_point_id, prerequisite_id) DO NOTHING;

-- 6. Writing lessons no longer own a Practice. The practice sets and their questions stay as free-standing sets.
UPDATE content_packages SET lesson_id = NULL, topic_id = NULL, updated_at = CURRENT_TIMESTAMP
WHERE package_type = 'PRACTICE_SET'
  AND lesson_id IN (SELECT id FROM lessons
                    WHERE code IN ('W1', 'W2', 'W3', 'W4', 'W5', 'W60-1', 'W60-2', 'W60-3', 'T1_W', 'T2_W'));
