-- Question 2 of PS-TRAP-KEYWORD_MATCH_ONLY-2 ("the northern path 'runs' beside the canal") marked "Moves quickly" as
-- correct and "Extends along the canal" as the keyword trap, the opposite of its own explanation: on a map a path
-- that runs beside a canal extends along it, and "moves quickly" is the everyday sense of the word, the answer a
-- learner who matches the keyword alone would choose. The fix is a new published version (2) of the question with
-- "Extends along the canal" correct and "Moves quickly" as the keyword-match trap; the right meaning moves to option A
-- so that the set keeps no answer letter on more than half of its questions (the other keys are B, A, B). A new
-- published version of the package serves it in place of
-- version 1. Published question versions and package versions are never changed: the earlier ones stay PUBLISHED, as
-- they do when the app publishes a new version, so attempts that already answered them keep their results.

DO $$
DECLARE
    v_package CONSTANT UUID := '81000000-0000-4000-8000-000000000107';
    v_old_version CONSTANT UUID := '82000000-0000-4000-8000-000000000107';
    v_old_section CONSTANT UUID := '83000000-0000-4000-8000-000000000107';
    v_question CONSTANT UUID := '84000000-0000-4000-8000-000000001072';
    v_old_question_version CONSTANT UUID := '85000000-0000-4000-8000-000000001072';
    v_new_question_version CONSTANT UUID := 'a1820000-0000-4000-8000-000000001072';
    v_new_version CONSTANT UUID := 'a1820000-0000-4000-8000-000000000107';
    v_new_section CONSTANT UUID := 'a1820000-0000-4000-8000-000000010107';
BEGIN
    IF NOT EXISTS (SELECT 1 FROM content_packages WHERE id = v_package AND code = 'PS-TRAP-KEYWORD_MATCH_ONLY-2'
                   AND current_published_version_id = v_old_version) THEN
        RAISE EXCEPTION 'PS-TRAP-KEYWORD_MATCH_ONLY-2 is not on its expected published version %', v_old_version;
    END IF;
    IF NOT EXISTS (SELECT 1 FROM question_versions WHERE id = v_old_question_version
                   AND answer_spec ->> 'correct' = 'C' AND answer_spec -> 'distractors' ->> 'B' = 'KEYWORD_MATCH_ONLY') THEN
        RAISE EXCEPTION 'question version % no longer has the reversed answer', v_old_question_version;
    END IF;

    INSERT INTO question_versions (id, question_id, version_number, stem, options, answer_spec, schema_version,
                                   explanation, difficulty, hint, guide, guide_steps, status)
    SELECT v_new_question_version, qv.question_id, qv.version_number + 1, qv.stem,
           '[{"content": "Extends along the canal.", "optionKey": "A", "sortOrder": 1},
             {"content": "Operates on a timetable.", "optionKey": "B", "sortOrder": 2},
             {"content": "Moves quickly.", "optionKey": "C", "sortOrder": 3}]'::jsonb,
           '{"type": "CHOICE", "correct": "A", "distractors": {"C": "KEYWORD_MATCH_ONLY"}}'::jsonb, qv.schema_version,
           'On a map, a path that "runs" beside the canal extends along it. "Moves quickly" is the everyday meaning of '
               || 'the word and does not fit a path; "operates on a timetable" fits buses and trains, not paths.',
           qv.difficulty, qv.hint, qv.guide, qv.guide_steps, 'PUBLISHED'
    FROM question_versions qv WHERE qv.id = v_old_question_version;
    INSERT INTO question_knowledge_points (question_version_id, knowledge_point_id, weight)
    SELECT v_new_question_version, knowledge_point_id, weight
    FROM question_knowledge_points WHERE question_version_id = v_old_question_version;
    UPDATE questions SET current_published_version_id = v_new_question_version WHERE id = v_question;

    INSERT INTO content_package_versions (id, package_id, version_number, status, rules, schema_version, published_at)
    SELECT v_new_version, v.package_id,
           (SELECT max(o.version_number) + 1 FROM content_package_versions o WHERE o.package_id = v.package_id),
           'PUBLISHED', v.rules, v.schema_version, CURRENT_TIMESTAMP
    FROM content_package_versions v WHERE v.id = v_old_version;
    INSERT INTO content_sections (id, package_version_id, title, skill, sort_order, time_limit_seconds, instructions,
                                  part_no, cover_asset_id)
    SELECT v_new_section, v_new_version, c.title, c.skill, c.sort_order, c.time_limit_seconds, c.instructions,
           c.part_no, c.cover_asset_id
    FROM content_sections c WHERE c.id = v_old_section;
    INSERT INTO section_questions (id, section_id, question_version_id, sort_order, max_score, group_id)
    SELECT gen_random_uuid(), v_new_section,
           CASE WHEN sq.question_version_id = v_old_question_version THEN v_new_question_version
                ELSE sq.question_version_id END,
           sq.sort_order, sq.max_score, sq.group_id
    FROM section_questions sq WHERE sq.section_id = v_old_section;
    INSERT INTO content_asset_links (id, asset_id, section_id, question_version_id, sort_order)
    SELECT gen_random_uuid(), l.asset_id, v_new_section, l.question_version_id, l.sort_order
    FROM content_asset_links l WHERE l.section_id = v_old_section;

    UPDATE content_packages SET current_published_version_id = v_new_version, updated_at = CURRENT_TIMESTAMP
    WHERE id = v_package;
END $$;
