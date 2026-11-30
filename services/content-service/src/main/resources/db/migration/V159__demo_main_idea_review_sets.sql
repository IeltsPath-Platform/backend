-- Two more practice sets for DEMO_READING_MAIN_IDEA. The review basket keeps two unseen sets of a point in reserve and
-- offers a weak point only while more than two are left, so after a prerequisite check and its gap review the point the
-- check had just found disappeared from the basket.
-- The package ids sort after the existing sets, so reviews and checks still hand those out first.
-- This is AI-authored demo content: it requires review by an IELTS-qualified examiner before it is shown to learners as
-- definitive teaching material.
CREATE TEMP TABLE demo_main_idea_sets (package_id UUID, pkg_code TEXT, title TEXT, passage TEXT) ON COMMIT DROP;
INSERT INTO demo_main_idea_sets VALUES
('ee000000-0000-4000-8000-000000000001', 'DEMO-PS-MAIN_IDEA-6', 'Luyện thêm: Rooftop beekeeping',
 E'A. Beekeeping has moved to an unexpected place: the roofs of city buildings. Hotels, offices and schools in many countries now keep hives above their top floors.\nB. City bees often do well because parks, balconies and gardens offer flowers for much of the year, and fewer chemicals are sprayed than on large farms.\nC. Keeping bees still needs care. Hives must be checked regularly, and too many of them in one area can leave each colony without enough food.'),
('ee000000-0000-4000-8000-000000000002', 'DEMO-PS-MAIN_IDEA-7', 'Luyện thêm: Repair cafés',
 E'A. In a repair café, people bring broken things such as lamps, bicycles or clothes, and volunteers help them to mend these items instead of throwing them away.\nB. Visitors gain more than a working object. Many learn a simple skill and meet neighbours they would not otherwise talk to.\nC. Repair cafés cannot fix everything. Some products are sealed shut, and spare parts for older models may be impossible to find.');

CREATE TEMP TABLE demo_main_idea_items (pkg_code TEXT, q_no INT, stem TEXT, opt_a TEXT, opt_b TEXT, opt_c TEXT, correct TEXT)
    ON COMMIT DROP;
INSERT INTO demo_main_idea_items VALUES
('DEMO-PS-MAIN_IDEA-6', 1, 'What is the passage mainly about?', 'Why hotels have gardens.', 'Keeping bees on city roofs and what it involves.', 'The chemicals used on large farms.', 'B'),
('DEMO-PS-MAIN_IDEA-6', 2, 'What is the main idea of paragraph B?', 'Cities can be good places for bees.', 'Balconies are small.', 'Farms are larger than parks.', 'A'),
('DEMO-PS-MAIN_IDEA-6', 3, 'What is the main idea of paragraph C?', 'Hives are heavy to carry.', 'Bees dislike tall buildings.', 'Urban beekeeping has to be managed carefully.', 'C'),
('DEMO-PS-MAIN_IDEA-7', 1, 'What is the passage mainly about?', 'Places where people mend things together.', 'The price of spare parts.', 'How to ride a bicycle.', 'A'),
('DEMO-PS-MAIN_IDEA-7', 2, 'What is the main idea of paragraph B?', 'Volunteers are paid well.', 'Neighbours rarely have broken lamps.', 'Visitors also benefit in other ways.', 'C'),
('DEMO-PS-MAIN_IDEA-7', 3, 'What is the main idea of paragraph C?', 'Older models are cheaper.', 'There are limits to what can be repaired.', 'Sealed products are safer.', 'B');

DO $$
DECLARE
    pack RECORD;
    item RECORD;
    point UUID;
    question_no BIGINT;
    question UUID;
    version UUID;
    package_version UUID;
    section UUID;
    asset UUID;
BEGIN
    SELECT id INTO point FROM knowledge_points WHERE code = 'DEMO_READING_MAIN_IDEA';
    IF point IS NULL THEN RETURN; END IF;
    FOR pack IN SELECT * FROM demo_main_idea_sets ORDER BY pkg_code LOOP
        CONTINUE WHEN EXISTS (SELECT 1 FROM content_packages WHERE code = pack.pkg_code);
        package_version := gen_random_uuid();
        section := gen_random_uuid();
        asset := gen_random_uuid();
        INSERT INTO content_packages (id, code, title, package_type, status)
        VALUES (pack.package_id, pack.pkg_code, pack.title, 'PRACTICE_SET', 'PUBLISHED');
        INSERT INTO content_package_versions (id, package_id, version_number, status, rules, schema_version, published_at)
        VALUES (package_version, pack.package_id, 1, 'PUBLISHED', '{}', 1, CURRENT_TIMESTAMP);
        UPDATE content_packages SET current_published_version_id = package_version WHERE id = pack.package_id;
        INSERT INTO content_sections (id, package_version_id, title, skill, sort_order)
        VALUES (section, package_version, pack.title, 'READING', 1);
        INSERT INTO content_assets (id, asset_type, text_content, validation_status, access_tier)
        VALUES (asset, 'PASSAGE', pack.passage, 'VALID', 'PUBLIC');
        INSERT INTO content_asset_links (asset_id, section_id, sort_order) VALUES (asset, section, 0);
        FOR item IN SELECT * FROM demo_main_idea_items WHERE pkg_code = pack.pkg_code ORDER BY q_no LOOP
            question := gen_random_uuid();
            version := gen_random_uuid();
            UPDATE code_counters SET next_number = next_number + 1
            WHERE code_kind = 'QUESTION' AND scope_key = '' RETURNING next_number - 1 INTO question_no;
            -- Codes follow creation order, so each question records its own creation time, not the transaction's.
            INSERT INTO questions (id, question_type, skill, purpose, status, code, created_at)
            VALUES (question, 'MULTIPLE_CHOICE', 'READING', 'LEARNING', 'PUBLISHED', 'Q-' || lpad(question_no::text, 6, '0'),
                    clock_timestamp());
            INSERT INTO question_versions (id, question_id, version_number, stem, options, answer_spec, schema_version,
                                           difficulty, status)
            VALUES (version, question, 1, item.stem,
                    jsonb_build_array(
                        jsonb_build_object('optionKey', 'A', 'content', item.opt_a, 'sortOrder', 1),
                        jsonb_build_object('optionKey', 'B', 'content', item.opt_b, 'sortOrder', 2),
                        jsonb_build_object('optionKey', 'C', 'content', item.opt_c, 'sortOrder', 3)),
                    jsonb_build_object('type', 'CHOICE', 'correct', item.correct), 1, 'MEDIUM', 'PUBLISHED');
            UPDATE questions SET current_published_version_id = version WHERE id = question;
            INSERT INTO question_knowledge_points (question_version_id, knowledge_point_id, weight) VALUES (version, point, 1.0);
            INSERT INTO section_questions (id, section_id, question_version_id, sort_order, max_score)
            VALUES (gen_random_uuid(), section, version, item.q_no, 1.0);
        END LOOP;
    END LOOP;
END $$;
