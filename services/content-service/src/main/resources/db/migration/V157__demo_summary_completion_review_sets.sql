-- Demo review material for R60_SUMMARY_COMPLETION: four free-standing practice sets of three questions. The lesson's
-- own Practice was the point's only set, so a failed point had no unseen set for its review, the prerequisite check
-- that follows a second failed set, and the third set after it.
-- This is AI-authored demo content: it requires review by an IELTS-qualified examiner before it is shown to learners as
-- definitive teaching material.
CREATE TEMP TABLE demo_summary_items (
    pkg_code TEXT, pkg_title TEXT, q_no INT, qtype TEXT, stem TEXT,
    opt_a TEXT, opt_b TEXT, opt_c TEXT, correct TEXT, accepted TEXT[], explanation TEXT
) ON COMMIT DROP;

INSERT INTO demo_summary_items VALUES
('DEMO-PS-R60_SUMMARY_COMPLETION-2', 'Luyện thêm: Urban bees', 1, 'MULTIPLE_CHOICE',
 'Text: "City rooftops are becoming home to honeybees. Because cities use fewer pesticides than farms, urban hives often produce more honey. However, beekeepers must check that enough flowers grow nearby." Complete the summary: Urban hives can be more productive because cities use fewer ______.',
 'pesticides', 'flowers', 'rooftops', 'A', NULL, 'The text says cities use fewer pesticides than farms, so hives produce more honey.'),
('DEMO-PS-R60_SUMMARY_COMPLETION-2', 'Luyện thêm: Urban bees', 2, 'FILL_IN_BLANK',
 'Text: "City rooftops are becoming home to honeybees..." Complete the summary with ONE WORD from the text: In cities, bees are often kept on ______.',
 NULL, NULL, NULL, NULL, ARRAY['rooftops'], 'The first sentence: city rooftops are becoming home to honeybees.'),
('DEMO-PS-R60_SUMMARY_COMPLETION-2', 'Luyện thêm: Urban bees', 3, 'FILL_IN_BLANK',
 'Text: "...However, beekeepers must check that enough flowers grow nearby." Complete the summary with ONE WORD from the text: Beekeepers need to make sure there are enough ______ close to the hive.',
 NULL, NULL, NULL, NULL, ARRAY['flowers'], 'Nearby flowers are what the beekeepers must check.'),

('DEMO-PS-R60_SUMMARY_COMPLETION-3', 'Luyện thêm: Night trains', 1, 'MULTIPLE_CHOICE',
 'Text: "Night trains are returning to Europe. Travellers like them because they save the cost of a hotel and produce far less carbon than flights. The main problem is that tickets often sell out months in advance." Complete the summary: Night trains let passengers avoid paying for a ______.',
 'ticket', 'hotel', 'flight', 'B', NULL, 'Travellers save the cost of a hotel because they sleep on the train.'),
('DEMO-PS-R60_SUMMARY_COMPLETION-3', 'Luyện thêm: Night trains', 2, 'FILL_IN_BLANK',
 'Text: "...they save the cost of a hotel and produce far less carbon than flights." Complete the summary with ONE WORD from the text: Compared with flights, night trains produce much less ______.',
 NULL, NULL, NULL, NULL, ARRAY['carbon'], 'Far less carbon than flights is a paraphrase of much less carbon.'),
('DEMO-PS-R60_SUMMARY_COMPLETION-3', 'Luyện thêm: Night trains', 3, 'FILL_IN_BLANK',
 'Text: "...The main problem is that tickets often sell out months in advance." Complete the summary with ONE WORD from the text: Tickets are often sold out ______ before the journey.',
 NULL, NULL, NULL, NULL, ARRAY['months'], 'Sell out months in advance: the tickets are gone months before the journey.'),

('DEMO-PS-R60_SUMMARY_COMPLETION-4', 'Luyện thêm: Desert solar farms', 1, 'MULTIPLE_CHOICE',
 'Text: "Solar farms in deserts receive strong sunlight almost every day. Yet sand and dust cover the panels and reduce the power they make, so many farms now use robots to clean the panels at night." Complete the summary: Desert solar farms benefit from strong ______ on most days.',
 'wind', 'sunlight', 'rain', 'B', NULL, 'They receive strong sunlight almost every day.'),
('DEMO-PS-R60_SUMMARY_COMPLETION-4', 'Luyện thêm: Desert solar farms', 2, 'FILL_IN_BLANK',
 'Text: "...Yet sand and dust cover the panels and reduce the power they make..." Complete the summary with ONE WORD from the text: Sand and ______ on the panels lower the amount of power produced.',
 NULL, NULL, NULL, NULL, ARRAY['dust'], 'Sand and dust cover the panels and reduce the power.'),
('DEMO-PS-R60_SUMMARY_COMPLETION-4', 'Luyện thêm: Desert solar farms', 3, 'FILL_IN_BLANK',
 'Text: "...so many farms now use robots to clean the panels at night." Complete the summary with ONE WORD from the text: Many farms now clean the panels with ______.',
 NULL, NULL, NULL, NULL, ARRAY['robots'], 'The farms use robots to clean the panels.'),

('DEMO-PS-R60_SUMMARY_COMPLETION-5', 'Luyện thêm: School gardens', 1, 'MULTIPLE_CHOICE',
 'Text: "Some primary schools now have their own vegetable gardens. Pupils who grow food are more willing to taste vegetables, and teachers use the gardens to teach science. Parents look after the gardens during the summer holidays." Complete the summary: Children who grow food become more willing to ______ vegetables.',
 'sell', 'taste', 'buy', 'B', NULL, 'Pupils who grow food are more willing to taste vegetables.'),
('DEMO-PS-R60_SUMMARY_COMPLETION-5', 'Luyện thêm: School gardens', 2, 'FILL_IN_BLANK',
 'Text: "...teachers use the gardens to teach science..." Complete the summary with ONE WORD from the text: Teachers use the gardens in ______ lessons.',
 NULL, NULL, NULL, NULL, ARRAY['science'], 'Teachers use the gardens to teach science.'),
('DEMO-PS-R60_SUMMARY_COMPLETION-5', 'Luyện thêm: School gardens', 3, 'FILL_IN_BLANK',
 'Text: "...Parents look after the gardens during the summer holidays." Complete the summary with ONE WORD from the text: In the summer holidays, ______ look after the gardens.',
 NULL, NULL, NULL, NULL, ARRAY['parents'], 'Parents look after the gardens in the summer holidays.');

CREATE FUNCTION pg_temp.summary_question(question UUID, version UUID, qtype TEXT, qskill TEXT, stem TEXT, options JSONB,
                                  spec JSONB, point_id UUID, explanation TEXT) RETURNS VOID LANGUAGE plpgsql AS $fn$
DECLARE
    question_no BIGINT;
BEGIN
    UPDATE code_counters SET next_number = next_number + 1
    WHERE code_kind = 'QUESTION' AND scope_key = '' RETURNING next_number - 1 INTO question_no;
    -- Codes follow creation order, so each question records its own creation time, not the transaction's.
    INSERT INTO questions (id, question_type, skill, purpose, status, code, created_at)
    VALUES (question, qtype, qskill, 'LEARNING', 'PUBLISHED', 'Q-' || lpad(question_no::text, 6, '0'), clock_timestamp());
    INSERT INTO question_versions (id, question_id, version_number, stem, options, answer_spec, schema_version,
                                   explanation, difficulty, status)
    VALUES (version, question, 1, stem, options, spec, 1, explanation, 'MEDIUM', 'PUBLISHED');
    UPDATE questions SET current_published_version_id = version WHERE id = question;
    INSERT INTO question_knowledge_points (question_version_id, knowledge_point_id, weight) VALUES (version, point_id, 1.0);
END $fn$;

CREATE FUNCTION pg_temp.summary_practice_set(package UUID, version UUID, section UUID, set_code TEXT, set_title TEXT,
                                          lesson UUID, set_skill TEXT, question_versions_in UUID[]) RETURNS VOID
    LANGUAGE plpgsql AS $fn$
BEGIN
    INSERT INTO content_packages (id, code, title, package_type, lesson_id, status)
    VALUES (package, set_code, set_title, 'PRACTICE_SET', lesson, 'PUBLISHED');
    INSERT INTO content_package_versions (id, package_id, version_number, status, rules, schema_version, published_at)
    VALUES (version, package, 1, 'PUBLISHED', '{}', 1, CURRENT_TIMESTAMP);
    UPDATE content_packages SET current_published_version_id = version WHERE id = package;
    INSERT INTO content_sections (id, package_version_id, title, skill, sort_order) VALUES (section, version, set_title, set_skill, 1);
    INSERT INTO section_questions (id, section_id, question_version_id, sort_order, max_score)
    SELECT gen_random_uuid(), section, item.id, item.position, 1.0
    FROM unnest(question_versions_in) WITH ORDINALITY AS item(id, position);
END $fn$;

-- Fixed package ids: reviews hand out unseen sets in id order, so every database gives them in the same order.
CREATE TEMP TABLE demo_summary_ids (pkg_code TEXT, package_id UUID) ON COMMIT DROP;
INSERT INTO demo_summary_ids VALUES
('DEMO-PS-R60_SUMMARY_COMPLETION-2', '45291a25-b3ba-4c9b-a065-a7f87053fafc'),
('DEMO-PS-R60_SUMMARY_COMPLETION-3', '2d64e39a-e001-478c-ae2e-267e8975cd59'),
('DEMO-PS-R60_SUMMARY_COMPLETION-4', '6d8a7b10-d802-4706-a821-3f5e63858427'),
('DEMO-PS-R60_SUMMARY_COMPLETION-5', '23c5cf18-45b8-43bb-9279-6f77e2d22e01');

DO $$
DECLARE
    pkg RECORD;
    item RECORD;
    versions UUID[];
    version_id UUID;
    point UUID;
BEGIN
    SELECT id INTO point FROM knowledge_points WHERE code = 'R60_SUMMARY_COMPLETION';
    IF point IS NULL THEN RETURN; END IF;
    FOR pkg IN SELECT DISTINCT pkg_code, pkg_title FROM demo_summary_items ORDER BY pkg_code LOOP
        CONTINUE WHEN EXISTS (SELECT 1 FROM content_packages WHERE code = pkg.pkg_code);
        versions := ARRAY[]::UUID[];
        FOR item IN SELECT * FROM demo_summary_items WHERE pkg_code = pkg.pkg_code ORDER BY q_no LOOP
            version_id := gen_random_uuid();
            PERFORM pg_temp.summary_question(gen_random_uuid(), version_id, item.qtype, 'READING', item.stem,
                CASE WHEN item.qtype = 'MULTIPLE_CHOICE' THEN jsonb_build_array(
                    jsonb_build_object('optionKey', 'A', 'content', item.opt_a, 'sortOrder', 1),
                    jsonb_build_object('optionKey', 'B', 'content', item.opt_b, 'sortOrder', 2),
                    jsonb_build_object('optionKey', 'C', 'content', item.opt_c, 'sortOrder', 3)) END,
                CASE WHEN item.qtype = 'MULTIPLE_CHOICE'
                     THEN jsonb_build_object('type', 'CHOICE', 'correct', item.correct)
                     ELSE jsonb_build_object('type', 'FILL', 'accepted', to_jsonb(item.accepted)) END,
                point, item.explanation);
            versions := versions || version_id;
        END LOOP;
        PERFORM pg_temp.summary_practice_set((SELECT package_id FROM demo_summary_ids i WHERE i.pkg_code = pkg.pkg_code),
                                          gen_random_uuid(), gen_random_uuid(), pkg.pkg_code,
                                          pkg.pkg_title, NULL, 'READING', versions);
    END LOOP;
END $$;
