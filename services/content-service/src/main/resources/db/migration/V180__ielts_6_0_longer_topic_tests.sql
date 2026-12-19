-- The Reading and Listening topic tests of the IELTS 6.0 course become ten-question tests with a longer passage or a
-- longer recording. Each package gets a new published version (version 2) that keeps the earlier questions, whose
-- answers stay correct for the longer text, adds new questions in IELTS formats, and groups them under IELTS-style
-- instructions. The earlier version stays PUBLISHED, as it does when the app publishes a new version, so attempts and
-- assignments that already point at it keep working; open assignments move to the new version on the next assign.
-- Published question versions and package versions are never changed: every new text and question is a new row.
-- The new recordings are new AUDIO assets whose files listening/c60/<package code>-v2.mp3 must be generated (TTS) from
-- the transcript in text_content and uploaded to each environment's media bucket.
-- This is AI-authored content: it requires review by an IELTS teacher before it is used in production.

CREATE OR REPLACE FUNCTION pg_temp.v180_question(p_question UUID, p_version UUID, p_like UUID, qtype TEXT,
                                                 stem_text TEXT, options_json JSONB, spec JSONB, explanation_text TEXT,
                                                 point_codes TEXT[]) RETURNS VOID LANGUAGE plpgsql AS $fn$
DECLARE
    v_number BIGINT;
    v_code TEXT;
    v_point UUID;
BEGIN
    UPDATE code_counters SET next_number = next_number + 1
    WHERE code_kind = 'QUESTION' AND scope_key = '' RETURNING next_number - 1 INTO STRICT v_number;
    INSERT INTO questions (id, question_type, skill, purpose, status, code, required_feature_key, created_at)
    SELECT p_question, qtype, q.skill, q.purpose, 'PUBLISHED', 'Q-' || lpad(v_number::text, 6, '0'),
           q.required_feature_key, clock_timestamp()
    FROM question_versions qv JOIN questions q ON q.id = qv.question_id WHERE qv.id = p_like;
    IF NOT FOUND THEN RAISE EXCEPTION 'reference question version % is missing', p_like; END IF;
    INSERT INTO question_versions (id, question_id, version_number, stem, options, answer_spec, schema_version,
                                   explanation, difficulty, status)
    VALUES (p_version, p_question, 1, stem_text, options_json, spec, 1, explanation_text, 'MEDIUM', 'PUBLISHED');
    UPDATE questions SET current_published_version_id = p_version WHERE id = p_question;
    FOREACH v_code IN ARRAY point_codes LOOP
        SELECT id INTO STRICT v_point FROM knowledge_points WHERE code = v_code;
        INSERT INTO question_knowledge_points (question_version_id, knowledge_point_id, weight)
        VALUES (p_version, v_point, 1.0);
    END LOOP;
END $fn$;

-- Copies the current published version's section into a new published version, with a new passage or recording.
CREATE OR REPLACE FUNCTION pg_temp.v180_version(package_code TEXT, old_version UUID, old_section UUID,
                                                new_version UUID, new_section UUID, new_asset UUID, new_link UUID,
                                                asset_text TEXT, asset_media TEXT, asset_seconds INTEGER)
    RETURNS VOID LANGUAGE plpgsql AS $fn$
DECLARE
    v_package UUID;
BEGIN
    SELECT p.id INTO v_package FROM content_packages p
    WHERE p.code = package_code AND p.current_published_version_id = old_version;
    IF v_package IS NULL THEN
        RAISE EXCEPTION 'package % is not on its expected published version %', package_code, old_version;
    END IF;
    INSERT INTO content_package_versions (id, package_id, version_number, status, rules, schema_version, published_at)
    SELECT new_version, v.package_id,
           (SELECT max(o.version_number) + 1 FROM content_package_versions o WHERE o.package_id = v.package_id),
           'PUBLISHED', v.rules, v.schema_version, CURRENT_TIMESTAMP
    FROM content_package_versions v WHERE v.id = old_version;
    INSERT INTO content_sections (id, package_version_id, title, skill, sort_order, time_limit_seconds, instructions,
                                  part_no, cover_asset_id)
    SELECT new_section, new_version, c.title, c.skill, c.sort_order, c.time_limit_seconds, c.instructions,
           c.part_no, c.cover_asset_id
    FROM content_sections c WHERE c.id = old_section AND c.package_version_id = old_version;
    IF NOT FOUND THEN RAISE EXCEPTION 'section % of % is missing', old_section, package_code; END IF;
    INSERT INTO content_assets (id, asset_type, text_content, media_reference, duration_seconds, validation_status,
                                access_tier)
    SELECT new_asset, a.asset_type, asset_text, asset_media, asset_seconds, 'VALID', a.access_tier
    FROM content_assets a
    WHERE a.id = (SELECT l.asset_id FROM content_asset_links l WHERE l.section_id = old_section
                  ORDER BY l.sort_order LIMIT 1);
    IF NOT FOUND THEN RAISE EXCEPTION 'section % of % has no asset', old_section, package_code; END IF;
    INSERT INTO content_asset_links (id, asset_id, section_id, sort_order) VALUES (new_link, new_asset, new_section, 0);
    UPDATE content_packages SET current_published_version_id = new_version, status = 'PUBLISHED',
                                updated_at = CURRENT_TIMESTAMP
    WHERE id = v_package;
END $fn$;


-- X1: passage of about 628 words, ten questions.
SELECT pg_temp.v180_version('X1', '20000000-0000-4000-8000-090000000001', '20000000-0000-4000-8000-0a0000000001', 'a1800000-0000-4000-8000-011000000001', 'a1800000-0000-4000-8000-012000000001', 'a1800000-0000-4000-8000-015000000001', 'a1800000-0000-4000-8000-016000000001',
    'A. City trees do more than make streets look pleasant. They are one of the cheapest ways to improve life in a crowded city. In many older cities, trees were removed from streets in the twentieth century to make room for wider roads and car parks. For a long time, planners saw them mainly as decoration, something to add once the roads, pipes and buildings were finished. That view is changing quickly. Researchers in several countries have now measured what trees actually do for the people who live beneath them, and the results suggest that a well-planted street can save a city money as well as make it more attractive.

B. Trees filter the air. Their leaves trap fine dust from traffic, and a single mature oak can remove several kilograms of pollutants a year. The rough surface of the leaves holds the dust until rain washes it down into the soil, where it can no longer be breathed in. Trees planted close to busy junctions, where cars stop and start all day, are particularly useful. In one study in Birmingham, researchers found that a row of trees and hedges along a school playground reduced the amount of dust reaching the children by around a quarter.

C. Trees also calm people. In a 2019 study in Toronto, residents of tree-lined streets reported lower stress than people living just two blocks away. Doctors in other countries have found that hospital patients who can see trees from their windows often recover from operations more quickly than those who look out at a brick wall. Even a short walk under trees appears to lower the heart rate and improve mood.

D. Shade is a further benefit, and it is becoming more important as summers grow hotter. On a sunny afternoon, a street with a full line of trees can be several degrees cooler than a similar street with none. This reduces the need for air conditioning in nearby homes and offices, which in turn cuts electricity bills. The shade also protects road surfaces from the sun, so they crack less often and need repairing less frequently. In Paris, where summer heatwaves have become more common, the city has promised to plant tens of thousands of new trees, partly to provide shade in school playgrounds and public squares.

E. Trees help to manage water. During heavy storms, their leaves catch part of the rain and their roots open up the soil, so that water soaks into the ground instead of rushing across roads into the drains. Engineers in Melbourne estimate that the city''s street trees hold back millions of litres of storm water every year, which lowers the risk of flooding in low-lying neighbourhoods.

F. However, street trees are not free of problems. Their roots can lift and break pavements, and in autumn their falling leaves block drains. Falling branches can also damage parked cars during storms, and councils must pay for regular pruning to keep streets safe. Young trees also need regular watering during their first three years, and many of them die simply because nobody is responsible for looking after them. For this reason, some councils now invite residents to "adopt" the tree outside their home and to water it during dry weeks.

G. Choosing the right tree is therefore essential. Species with deep roots do less damage to pavements, and planting a mix of different species means that a single disease cannot destroy every tree on a street. Some cities now keep a computer record of every street tree, showing its species, age and condition, so that sick or dangerous trees can be replaced before they cause problems. Planners who think carefully about these choices can create streets that stay green and healthy for a hundred years or more.',
    NULL, NULL);
INSERT INTO section_question_groups (id, section_id, sort_order, format_code, instructions) VALUES ('a1800000-0000-4000-8000-013000000001', 'a1800000-0000-4000-8000-012000000001', 1, 'MULTIPLE_CHOICE_ONE', 'Questions 1-5
Choose the correct answer.
Chọn đáp án đúng.');
INSERT INTO section_question_groups (id, section_id, sort_order, format_code, instructions) VALUES ('a1800000-0000-4000-8000-013000000002', 'a1800000-0000-4000-8000-012000000001', 2, 'MULTIPLE_CHOICE_ONE', 'Questions 6-7
Is each statement from the passage a main idea or a supporting detail?
Câu trích trong bài là ý chính (main idea) hay chi tiết bổ trợ (supporting detail)?');
INSERT INTO section_question_groups (id, section_id, sort_order, format_code, instructions) VALUES ('a1800000-0000-4000-8000-013000000003', 'a1800000-0000-4000-8000-012000000001', 3, 'MATCHING_HEADINGS', 'Questions 8-10
The passage has paragraphs D-F. Choose the correct heading for each paragraph from the list of headings, i-vii. There are more headings than paragraphs.
Chọn tiêu đề đúng cho mỗi đoạn; danh sách có nhiều tiêu đề hơn số đoạn.');
INSERT INTO section_questions (id, section_id, question_version_id, sort_order, max_score, group_id) VALUES ('a1800000-0000-4000-8000-014000000001', 'a1800000-0000-4000-8000-012000000001', '20000000-0000-4000-8000-070000000009', 1, 1.00, 'a1800000-0000-4000-8000-013000000001');
INSERT INTO section_questions (id, section_id, question_version_id, sort_order, max_score, group_id) VALUES ('a1800000-0000-4000-8000-014000000002', 'a1800000-0000-4000-8000-012000000001', '20000000-0000-4000-8000-070000000010', 2, 1.00, 'a1800000-0000-4000-8000-013000000001');
INSERT INTO section_questions (id, section_id, question_version_id, sort_order, max_score, group_id) VALUES ('a1800000-0000-4000-8000-014000000003', 'a1800000-0000-4000-8000-012000000001', '20000000-0000-4000-8000-070000000012', 3, 1.00, 'a1800000-0000-4000-8000-013000000001');
SELECT pg_temp.v180_question('a1800000-0000-4000-8000-017000000001', 'a1800000-0000-4000-8000-018000000001', '20000000-0000-4000-8000-070000000009', 'MULTIPLE_CHOICE',
    'Which sentence is the topic sentence of paragraph E?',
    '[{"content": "Trees help to manage water.", "optionKey": "A", "sortOrder": 1}, {"content": "During heavy storms, their leaves catch part of the rain…", "optionKey": "B", "sortOrder": 2}, {"content": "Engineers in Melbourne estimate that the city''s street trees hold back millions of litres of storm water…", "optionKey": "C", "sortOrder": 3}]'::jsonb,
    '{"type": "CHOICE", "correct": "A", "distractors": {"C": "DETAIL_AS_MAIN_IDEA"}}'::jsonb,
    '"Trees help to manage water." là ý khái quát của cả đoạn; câu B giải thích cách cây giữ nước, câu C là số liệu minh họa.',
    ARRAY['DR_TOPIC_SENTENCE']);
INSERT INTO section_questions (id, section_id, question_version_id, sort_order, max_score, group_id) VALUES ('a1800000-0000-4000-8000-014000000004', 'a1800000-0000-4000-8000-012000000001', 'a1800000-0000-4000-8000-018000000001', 4, 1.00, 'a1800000-0000-4000-8000-013000000001');
SELECT pg_temp.v180_question('a1800000-0000-4000-8000-017000000002', 'a1800000-0000-4000-8000-018000000002', '20000000-0000-4000-8000-070000000009', 'MULTIPLE_CHOICE',
    'What is the writer''s main point in paragraph G?',
    '[{"content": "Careful choice of species helps street trees survive and cause fewer problems", "optionKey": "A", "sortOrder": 1}, {"content": "Trees with deep roots are the cheapest to plant", "optionKey": "B", "sortOrder": 2}, {"content": "Most street trees are killed by a single disease", "optionKey": "C", "sortOrder": 3}]'::jsonb,
    '{"type": "CHOICE", "correct": "A"}'::jsonb,
    'Đoạn G nói chọn đúng loài cây (rễ sâu, trồng nhiều loài) giúp hàng cây khỏe và bền; B không được nhắc, C hiểu sai câu về bệnh cây.',
    ARRAY['DEMO_READING_MAIN_IDEA']);
INSERT INTO section_questions (id, section_id, question_version_id, sort_order, max_score, group_id) VALUES ('a1800000-0000-4000-8000-014000000005', 'a1800000-0000-4000-8000-012000000001', 'a1800000-0000-4000-8000-018000000002', 5, 1.00, 'a1800000-0000-4000-8000-013000000001');
INSERT INTO section_questions (id, section_id, question_version_id, sort_order, max_score, group_id) VALUES ('a1800000-0000-4000-8000-014000000006', 'a1800000-0000-4000-8000-012000000001', '20000000-0000-4000-8000-070000000011', 6, 1.00, 'a1800000-0000-4000-8000-013000000002');
SELECT pg_temp.v180_question('a1800000-0000-4000-8000-017000000003', 'a1800000-0000-4000-8000-018000000003', '20000000-0000-4000-8000-070000000009', 'MULTIPLE_CHOICE',
    'In paragraph F, "However, street trees are not free of problems." is…',
    '[{"content": "a main idea", "optionKey": "MAIN_IDEA", "sortOrder": 1}, {"content": "a supporting detail", "optionKey": "DETAIL", "sortOrder": 2}]'::jsonb,
    '{"type": "CHOICE", "correct": "MAIN_IDEA"}'::jsonb,
    'Câu mở đầu đoạn F nêu ý khái quát (cây cũng gây rắc rối); rễ làm vỡ vỉa hè, lá làm tắc cống là các chi tiết minh họa.',
    ARRAY['DR_IDEA_OR_DETAIL']);
INSERT INTO section_questions (id, section_id, question_version_id, sort_order, max_score, group_id) VALUES ('a1800000-0000-4000-8000-014000000007', 'a1800000-0000-4000-8000-012000000001', 'a1800000-0000-4000-8000-018000000003', 7, 1.00, 'a1800000-0000-4000-8000-013000000002');
SELECT pg_temp.v180_question('a1800000-0000-4000-8000-017000000004', 'a1800000-0000-4000-8000-018000000004', '20000000-0000-4000-8000-070000000009', 'MATCHING',
    'Paragraph D',
    '[{"content": "Keeping streets cool", "optionKey": "i", "sortOrder": 1}, {"content": "Holding back the rain", "optionKey": "ii", "sortOrder": 2}, {"content": "Trees that produce fruit", "optionKey": "iii", "sortOrder": 3}, {"content": "Not without difficulties", "optionKey": "iv", "sortOrder": 4}, {"content": "Planning for the long term", "optionKey": "v", "sortOrder": 5}, {"content": "A cleaner breath", "optionKey": "vi", "sortOrder": 6}, {"content": "Why city trees grow slowly", "optionKey": "vii", "sortOrder": 7}]'::jsonb,
    '{"type": "CHOICE", "correct": "i"}'::jsonb,
    'Đoạn D nói bóng mát làm phố mát hơn vài độ và giảm điều hòa: "Keeping streets cool".',
    ARRAY['DR_MATCHING_HEADINGS']);
INSERT INTO section_questions (id, section_id, question_version_id, sort_order, max_score, group_id) VALUES ('a1800000-0000-4000-8000-014000000008', 'a1800000-0000-4000-8000-012000000001', 'a1800000-0000-4000-8000-018000000004', 8, 1.00, 'a1800000-0000-4000-8000-013000000003');
SELECT pg_temp.v180_question('a1800000-0000-4000-8000-017000000005', 'a1800000-0000-4000-8000-018000000005', '20000000-0000-4000-8000-070000000009', 'MATCHING',
    'Paragraph E',
    '[{"content": "Keeping streets cool", "optionKey": "i", "sortOrder": 1}, {"content": "Holding back the rain", "optionKey": "ii", "sortOrder": 2}, {"content": "Trees that produce fruit", "optionKey": "iii", "sortOrder": 3}, {"content": "Not without difficulties", "optionKey": "iv", "sortOrder": 4}, {"content": "Planning for the long term", "optionKey": "v", "sortOrder": 5}, {"content": "A cleaner breath", "optionKey": "vi", "sortOrder": 6}, {"content": "Why city trees grow slowly", "optionKey": "vii", "sortOrder": 7}]'::jsonb,
    '{"type": "CHOICE", "correct": "ii"}'::jsonb,
    'Đoạn E nói lá và rễ giữ nước mưa, giảm ngập: "Holding back the rain".',
    ARRAY['DR_MATCHING_HEADINGS']);
INSERT INTO section_questions (id, section_id, question_version_id, sort_order, max_score, group_id) VALUES ('a1800000-0000-4000-8000-014000000009', 'a1800000-0000-4000-8000-012000000001', 'a1800000-0000-4000-8000-018000000005', 9, 1.00, 'a1800000-0000-4000-8000-013000000003');
SELECT pg_temp.v180_question('a1800000-0000-4000-8000-017000000006', 'a1800000-0000-4000-8000-018000000006', '20000000-0000-4000-8000-070000000009', 'MATCHING',
    'Paragraph F',
    '[{"content": "Keeping streets cool", "optionKey": "i", "sortOrder": 1}, {"content": "Holding back the rain", "optionKey": "ii", "sortOrder": 2}, {"content": "Trees that produce fruit", "optionKey": "iii", "sortOrder": 3}, {"content": "Not without difficulties", "optionKey": "iv", "sortOrder": 4}, {"content": "Planning for the long term", "optionKey": "v", "sortOrder": 5}, {"content": "A cleaner breath", "optionKey": "vi", "sortOrder": 6}, {"content": "Why city trees grow slowly", "optionKey": "vii", "sortOrder": 7}]'::jsonb,
    '{"type": "CHOICE", "correct": "iv"}'::jsonb,
    'Đoạn F mở bằng "not free of problems" rồi kể các khó khăn: "Not without difficulties". Tiêu đề vi hợp với đoạn B, không có trong câu hỏi.',
    ARRAY['DR_MATCHING_HEADINGS']);
INSERT INTO section_questions (id, section_id, question_version_id, sort_order, max_score, group_id) VALUES ('a1800000-0000-4000-8000-014000000010', 'a1800000-0000-4000-8000-012000000001', 'a1800000-0000-4000-8000-018000000006', 10, 1.00, 'a1800000-0000-4000-8000-013000000003');

-- X2: passage of about 640 words, ten questions.
SELECT pg_temp.v180_version('X2', '20000000-0000-4000-8000-090000000002', '20000000-0000-4000-8000-0a0000000002', 'a1800000-0000-4000-8000-021000000001', 'a1800000-0000-4000-8000-022000000001', 'a1800000-0000-4000-8000-025000000001', 'a1800000-0000-4000-8000-026000000001',
    'A. Recycling plastic is harder than most people think. Only about 9% of all plastic ever made has been recycled. Most of the rest has been burned, buried in landfill sites or left in the natural environment, where it can take hundreds of years to break down. Plastic packaging is a particular problem, because it is often used only once, for a few minutes, before it is thrown away. Many people who carefully sort their rubbish at home are surprised to learn how little of it actually becomes something new.

B. One reason is that there are many types of plastic, and most recycling plants can process only a few. Yoghurt pots and drink bottles, for example, often need different machines. Black plastic trays, which are widely used for ready meals, are a further difficulty, because the sorting machines in many plants cannot detect them. Labels, lids and food left inside containers cause further problems, because they must be removed before the plastic can be melted down. Even when plastic is collected, much of it is too dirty or too mixed to be useful. For years, a large share of the plastic collected in Europe and North America was shipped to Asia, until China stopped accepting most of these imports in 2018.

C. New chemical methods may help. They break plastic down into its basic building blocks, which can then be made into new plastic of high quality. Unlike ordinary melting, which weakens the material a little each time, this process can in theory be repeated again and again. Supporters say that it could allow food packaging to be recycled into new food packaging, which is rarely possible at present. The first large plants of this kind opened in Europe in the early 2020s, although they still use a great deal of energy.

D. Cost is another obstacle. New plastic is made from oil, and when oil prices are low it is often cheaper for manufacturers to buy new material than recycled material. As a result, recycling companies sometimes struggle to sell what they produce, and several have closed during periods of cheap oil. Recycled plastic also tends to be grey or slightly coloured, and some brands prefer the clear, bright look of new material.

E. Some governments have tried to change this balance. In 2022 the United Kingdom introduced a tax on plastic packaging that contains less than 30% recycled material. Manufacturers who want to avoid paying the tax must therefore buy more recycled plastic, which gives recycling firms a more reliable market for their product. Similar rules have since been introduced in other European countries, and the European Union has set targets for the amount of recycled material that drinks bottles must contain.

F. Consumers also have a part to play. Deposit schemes, in which shoppers pay a small extra charge for a drink bottle and get the money back when they return it, have proved very effective. In Germany, where such a scheme has existed since 2003, more than 95% of plastic bottles with a deposit are returned. Shops that sell drinks must accept the empty bottles, and machines in supermarkets count them and print a receipt.

G. Yet many experts argue that recycling alone will never solve the problem. They believe that the most effective step is simply to use less plastic in the first place, for example by refilling containers or choosing products with less packaging. Some supermarkets have already started selling rice, pasta and cleaning products from large containers, so that customers can bring their own bags and bottles. Others have replaced plastic wrapping on fruit and vegetables with paper bags or with no packaging at all. In their view, recycling should be the last option rather than the first, because even the best recycling plant cannot deal with plastic that was never collected.',
    NULL, NULL);
INSERT INTO section_question_groups (id, section_id, sort_order, format_code, instructions) VALUES ('a1800000-0000-4000-8000-023000000001', 'a1800000-0000-4000-8000-022000000001', 1, 'MULTIPLE_CHOICE_ONE', 'Questions 1-4
Choose the correct answer.
Chọn đáp án đúng.');
INSERT INTO section_question_groups (id, section_id, sort_order, format_code, instructions) VALUES ('a1800000-0000-4000-8000-023000000002', 'a1800000-0000-4000-8000-022000000001', 2, 'MULTIPLE_CHOICE_ONE', 'Questions 5-6
Is each statement from the passage a main idea or a supporting detail?
Câu trích trong bài là ý chính (main idea) hay chi tiết bổ trợ (supporting detail)?');
INSERT INTO section_question_groups (id, section_id, sort_order, format_code, instructions) VALUES ('a1800000-0000-4000-8000-023000000003', 'a1800000-0000-4000-8000-022000000001', 3, 'MATCHING_HEADINGS', 'Questions 7-10
The passage has paragraphs D-G. Choose the correct heading for each paragraph from the list of headings, i-vii. There are more headings than paragraphs.
Chọn tiêu đề đúng cho mỗi đoạn; danh sách có nhiều tiêu đề hơn số đoạn.');
INSERT INTO section_questions (id, section_id, question_version_id, sort_order, max_score, group_id) VALUES ('a1800000-0000-4000-8000-024000000001', 'a1800000-0000-4000-8000-022000000001', '20000000-0000-4000-8000-070000000013', 1, 1.00, 'a1800000-0000-4000-8000-023000000001');
INSERT INTO section_questions (id, section_id, question_version_id, sort_order, max_score, group_id) VALUES ('a1800000-0000-4000-8000-024000000002', 'a1800000-0000-4000-8000-022000000001', '20000000-0000-4000-8000-070000000014', 2, 1.00, 'a1800000-0000-4000-8000-023000000001');
INSERT INTO section_questions (id, section_id, question_version_id, sort_order, max_score, group_id) VALUES ('a1800000-0000-4000-8000-024000000003', 'a1800000-0000-4000-8000-022000000001', '20000000-0000-4000-8000-070000000016', 3, 1.00, 'a1800000-0000-4000-8000-023000000001');
SELECT pg_temp.v180_question('a1800000-0000-4000-8000-027000000001', 'a1800000-0000-4000-8000-028000000001', '20000000-0000-4000-8000-070000000013', 'MULTIPLE_CHOICE',
    'Which sentence is the topic sentence of paragraph F?',
    '[{"content": "Consumers also have a part to play.", "optionKey": "A", "sortOrder": 1}, {"content": "Deposit schemes, in which shoppers pay a small extra charge for a drink bottle… have proved very effective.", "optionKey": "B", "sortOrder": 2}, {"content": "In Germany… more than 95% of plastic bottles with a deposit are returned.", "optionKey": "C", "sortOrder": 3}]'::jsonb,
    '{"type": "CHOICE", "correct": "A", "distractors": {"C": "DETAIL_AS_MAIN_IDEA"}}'::jsonb,
    'Câu A nêu ý chung (người tiêu dùng cũng góp phần); B là ví dụ về cách góp phần, C là số liệu chứng minh.',
    ARRAY['DR_TOPIC_SENTENCE']);
INSERT INTO section_questions (id, section_id, question_version_id, sort_order, max_score, group_id) VALUES ('a1800000-0000-4000-8000-024000000004', 'a1800000-0000-4000-8000-022000000001', 'a1800000-0000-4000-8000-028000000001', 4, 1.00, 'a1800000-0000-4000-8000-023000000001');
INSERT INTO section_questions (id, section_id, question_version_id, sort_order, max_score, group_id) VALUES ('a1800000-0000-4000-8000-024000000005', 'a1800000-0000-4000-8000-022000000001', '20000000-0000-4000-8000-070000000015', 5, 1.00, 'a1800000-0000-4000-8000-023000000002');
SELECT pg_temp.v180_question('a1800000-0000-4000-8000-027000000002', 'a1800000-0000-4000-8000-028000000002', '20000000-0000-4000-8000-070000000013', 'MULTIPLE_CHOICE',
    'In paragraph G, "Yet many experts argue that recycling alone will never solve the problem." is…',
    '[{"content": "a main idea", "optionKey": "MAIN_IDEA", "sortOrder": 1}, {"content": "a supporting detail", "optionKey": "DETAIL", "sortOrder": 2}]'::jsonb,
    '{"type": "CHOICE", "correct": "MAIN_IDEA"}'::jsonb,
    'Câu mở đầu đoạn G nêu quan điểm chung của các chuyên gia; ví dụ đổ đầy lại bình chứa là chi tiết.',
    ARRAY['DR_IDEA_OR_DETAIL']);
INSERT INTO section_questions (id, section_id, question_version_id, sort_order, max_score, group_id) VALUES ('a1800000-0000-4000-8000-024000000006', 'a1800000-0000-4000-8000-022000000001', 'a1800000-0000-4000-8000-028000000002', 6, 1.00, 'a1800000-0000-4000-8000-023000000002');
SELECT pg_temp.v180_question('a1800000-0000-4000-8000-027000000003', 'a1800000-0000-4000-8000-028000000003', '20000000-0000-4000-8000-070000000013', 'MATCHING',
    'Paragraph D',
    '[{"content": "When new plastic costs less", "optionKey": "i", "sortOrder": 1}, {"content": "Making manufacturers pay", "optionKey": "ii", "sortOrder": 2}, {"content": "Money back for bottles", "optionKey": "iii", "sortOrder": 3}, {"content": "Reducing rather than recycling", "optionKey": "iv", "sortOrder": 4}, {"content": "The history of plastic bags", "optionKey": "v", "sortOrder": 5}, {"content": "Cleaning plastic before it is melted", "optionKey": "vi", "sortOrder": 6}, {"content": "Plastic waste in rivers", "optionKey": "vii", "sortOrder": 7}]'::jsonb,
    '{"type": "CHOICE", "correct": "i"}'::jsonb,
    'Đoạn D: khi giá dầu thấp, nhựa mới rẻ hơn nhựa tái chế: "When new plastic costs less".',
    ARRAY['DR_MATCHING_HEADINGS']);
INSERT INTO section_questions (id, section_id, question_version_id, sort_order, max_score, group_id) VALUES ('a1800000-0000-4000-8000-024000000007', 'a1800000-0000-4000-8000-022000000001', 'a1800000-0000-4000-8000-028000000003', 7, 1.00, 'a1800000-0000-4000-8000-023000000003');
SELECT pg_temp.v180_question('a1800000-0000-4000-8000-027000000004', 'a1800000-0000-4000-8000-028000000004', '20000000-0000-4000-8000-070000000013', 'MATCHING',
    'Paragraph E',
    '[{"content": "When new plastic costs less", "optionKey": "i", "sortOrder": 1}, {"content": "Making manufacturers pay", "optionKey": "ii", "sortOrder": 2}, {"content": "Money back for bottles", "optionKey": "iii", "sortOrder": 3}, {"content": "Reducing rather than recycling", "optionKey": "iv", "sortOrder": 4}, {"content": "The history of plastic bags", "optionKey": "v", "sortOrder": 5}, {"content": "Cleaning plastic before it is melted", "optionKey": "vi", "sortOrder": 6}, {"content": "Plastic waste in rivers", "optionKey": "vii", "sortOrder": 7}]'::jsonb,
    '{"type": "CHOICE", "correct": "ii"}'::jsonb,
    'Đoạn E: thuế đánh vào bao bì ít nhựa tái chế buộc nhà sản xuất trả tiền: "Making manufacturers pay".',
    ARRAY['DR_MATCHING_HEADINGS']);
INSERT INTO section_questions (id, section_id, question_version_id, sort_order, max_score, group_id) VALUES ('a1800000-0000-4000-8000-024000000008', 'a1800000-0000-4000-8000-022000000001', 'a1800000-0000-4000-8000-028000000004', 8, 1.00, 'a1800000-0000-4000-8000-023000000003');
SELECT pg_temp.v180_question('a1800000-0000-4000-8000-027000000005', 'a1800000-0000-4000-8000-028000000005', '20000000-0000-4000-8000-070000000013', 'MATCHING',
    'Paragraph F',
    '[{"content": "When new plastic costs less", "optionKey": "i", "sortOrder": 1}, {"content": "Making manufacturers pay", "optionKey": "ii", "sortOrder": 2}, {"content": "Money back for bottles", "optionKey": "iii", "sortOrder": 3}, {"content": "Reducing rather than recycling", "optionKey": "iv", "sortOrder": 4}, {"content": "The history of plastic bags", "optionKey": "v", "sortOrder": 5}, {"content": "Cleaning plastic before it is melted", "optionKey": "vi", "sortOrder": 6}, {"content": "Plastic waste in rivers", "optionKey": "vii", "sortOrder": 7}]'::jsonb,
    '{"type": "CHOICE", "correct": "iii"}'::jsonb,
    'Đoạn F: trả thêm tiền cọc và nhận lại khi trả chai: "Money back for bottles".',
    ARRAY['DR_MATCHING_HEADINGS']);
INSERT INTO section_questions (id, section_id, question_version_id, sort_order, max_score, group_id) VALUES ('a1800000-0000-4000-8000-024000000009', 'a1800000-0000-4000-8000-022000000001', 'a1800000-0000-4000-8000-028000000005', 9, 1.00, 'a1800000-0000-4000-8000-023000000003');
SELECT pg_temp.v180_question('a1800000-0000-4000-8000-027000000006', 'a1800000-0000-4000-8000-028000000006', '20000000-0000-4000-8000-070000000013', 'MATCHING',
    'Paragraph G',
    '[{"content": "When new plastic costs less", "optionKey": "i", "sortOrder": 1}, {"content": "Making manufacturers pay", "optionKey": "ii", "sortOrder": 2}, {"content": "Money back for bottles", "optionKey": "iii", "sortOrder": 3}, {"content": "Reducing rather than recycling", "optionKey": "iv", "sortOrder": 4}, {"content": "The history of plastic bags", "optionKey": "v", "sortOrder": 5}, {"content": "Cleaning plastic before it is melted", "optionKey": "vi", "sortOrder": 6}, {"content": "Plastic waste in rivers", "optionKey": "vii", "sortOrder": 7}]'::jsonb,
    '{"type": "CHOICE", "correct": "iv"}'::jsonb,
    'Đoạn G: dùng ít nhựa hơn mới là bước hiệu quả nhất, tái chế là lựa chọn cuối: "Reducing rather than recycling". Tiêu đề vi hợp với đoạn B, không có trong câu hỏi.',
    ARRAY['DR_MATCHING_HEADINGS']);
INSERT INTO section_questions (id, section_id, question_version_id, sort_order, max_score, group_id) VALUES ('a1800000-0000-4000-8000-024000000010', 'a1800000-0000-4000-8000-022000000001', 'a1800000-0000-4000-8000-028000000006', 10, 1.00, 'a1800000-0000-4000-8000-023000000003');

-- TR-TOPIC-TEST: passage of about 603 words, ten questions.
SELECT pg_temp.v180_version('TR-TOPIC-TEST', '2a000000-0000-4000-8000-090000000006', '2a000000-0000-4000-8000-0a0000000007', 'a1800000-0000-4000-8000-031000000001', 'a1800000-0000-4000-8000-032000000001', 'a1800000-0000-4000-8000-035000000001', 'a1800000-0000-4000-8000-036000000001',
    'A. Some of the oldest living trees on Earth are bristlecone pines that grow high in the mountains of the western United States. Several are more than four thousand years old. They grow at heights of up to 3,400 metres, where winters are long and the soil is thin and rocky. The most famous of them, known as Methuselah, was already growing when the pyramids of Egypt were being built. Its exact location is kept secret to protect it from visitors who might damage it, perhaps by taking a piece of bark as a souvenir.

B. They survive in dry, cold places where few other plants can grow. Because they grow very slowly, their wood is dense and resists insects and disease. In fact, the wood is so hard that dead trees can stand for centuries, and fallen trunks may lie on the ground for thousands of years without rotting. In a very dry year a tree may add almost no new wood at all. Much of an old trunk may be dead, with only a narrow strip of living bark carrying water from the roots to a few green branches at the top.

C. Scientists study the rings inside these trees to learn about past climates: a thin ring usually means a dry, difficult year. To collect a sample without harming the tree, they use a hollow drill to remove a core about the width of a pencil. By matching patterns of wide and narrow rings in living trees and in dead wood lying nearby, researchers have built a continuous record that goes back almost nine thousand years.

D. Other very old trees survive in quite different ways. In the state of Utah, a group of aspen trees called Pando looks like a forest of separate trunks, but all of the trunks are joined by a single root system. As old trunks die, new ones grow up from the roots, so the organism as a whole may be many thousands of years old, even though no single trunk is more than about one hundred and fifty years old. Scientists estimate that the whole organism weighs about six thousand tonnes. However, Pando is also in trouble, because deer and cattle eat the young shoots before they can grow into new trunks.

E. Ancient trees now face growing threats. Rising temperatures are allowing other plants and insects to move higher up the mountains, where they compete with the bristlecones for water and space. Fires, which were once rare at such heights, have also become more frequent, and a single fire can destroy trees that have survived for thousands of years. In addition, a disease called white pine blister rust, which arrived from Europe early in the twentieth century, has already killed many related pine trees at lower levels.

F. Conservation groups are responding in several ways. They collect seeds from the oldest trees and store them in seed banks, and they limit the number of walkers on the paths that lead to the groves. In some parks, rangers now patrol the area during the summer, when visitor numbers are highest. Visitors are also asked to stay on marked paths, because the shallow roots of the trees are easily damaged by people walking over them.

G. For scientists, the value of these trees goes far beyond their age. Each one is a living archive, and the information stored in its rings may help us to predict how forests will respond to the climate of the coming century. Some of the oldest trees may also hold clues about how plants can survive long periods of drought.',
    NULL, NULL);
INSERT INTO section_question_groups (id, section_id, sort_order, format_code, instructions) VALUES ('a1800000-0000-4000-8000-033000000001', 'a1800000-0000-4000-8000-032000000001', 1, 'MULTIPLE_CHOICE_ONE', 'Questions 1-5
Choose the correct letter, A, B or C.
Chọn đáp án đúng: A, B hoặc C.');
INSERT INTO section_question_groups (id, section_id, sort_order, format_code, instructions) VALUES ('a1800000-0000-4000-8000-033000000002', 'a1800000-0000-4000-8000-032000000001', 2, 'TRUE_FALSE_NOT_GIVEN', 'Questions 6-8
Do the following statements agree with the information given in the passage?
TRUE if the statement agrees with the information, FALSE if the statement contradicts the information, NOT GIVEN if there is no information on this.
Chọn TRUE nếu câu khớp với bài, FALSE nếu câu trái với bài, NOT GIVEN nếu bài không nói tới.');
INSERT INTO section_question_groups (id, section_id, sort_order, format_code, instructions) VALUES ('a1800000-0000-4000-8000-033000000003', 'a1800000-0000-4000-8000-032000000001', 3, 'SENTENCE_COMPLETION', 'Questions 9-10
Complete the sentences below. Choose NO MORE THAN TWO WORDS AND/OR A NUMBER from the passage for each answer.
Điền vào chỗ trống, dùng không quá hai từ và/hoặc một số lấy từ bài đọc.');
INSERT INTO section_questions (id, section_id, question_version_id, sort_order, max_score, group_id) VALUES ('a1800000-0000-4000-8000-034000000001', 'a1800000-0000-4000-8000-032000000001', '2a000000-0000-4000-8000-070000000027', 1, 1.00, 'a1800000-0000-4000-8000-033000000001');
INSERT INTO section_questions (id, section_id, question_version_id, sort_order, max_score, group_id) VALUES ('a1800000-0000-4000-8000-034000000002', 'a1800000-0000-4000-8000-032000000001', '2a000000-0000-4000-8000-070000000028', 2, 1.00, 'a1800000-0000-4000-8000-033000000001');
INSERT INTO section_questions (id, section_id, question_version_id, sort_order, max_score, group_id) VALUES ('a1800000-0000-4000-8000-034000000003', 'a1800000-0000-4000-8000-032000000001', '2a000000-0000-4000-8000-070000000029', 3, 1.00, 'a1800000-0000-4000-8000-033000000001');
SELECT pg_temp.v180_question('a1800000-0000-4000-8000-037000000001', 'a1800000-0000-4000-8000-038000000001', '2a000000-0000-4000-8000-070000000027', 'MULTIPLE_CHOICE',
    'In paragraph E, "compete with" the bristlecones means…',
    '[{"content": "try to get the same things as", "optionKey": "A", "sortOrder": 1}, {"content": "grow close to and protect", "optionKey": "B", "sortOrder": 2}, {"content": "feed on", "optionKey": "C", "sortOrder": 3}]'::jsonb,
    '{"type": "CHOICE", "correct": "A"}'::jsonb,
    'Cây và côn trùng khác "compete with the bristlecones for water and space": cùng tranh giành nước và chỗ, tức là cố lấy cùng một thứ.',
    ARRAY['TR_R_WORD_IN_CONTEXT']);
INSERT INTO section_questions (id, section_id, question_version_id, sort_order, max_score, group_id) VALUES ('a1800000-0000-4000-8000-034000000004', 'a1800000-0000-4000-8000-032000000001', 'a1800000-0000-4000-8000-038000000001', 4, 1.00, 'a1800000-0000-4000-8000-033000000001');
SELECT pg_temp.v180_question('a1800000-0000-4000-8000-037000000002', 'a1800000-0000-4000-8000-038000000002', '2a000000-0000-4000-8000-070000000027', 'MULTIPLE_CHOICE',
    'In paragraph G, the word "archive" is closest in meaning to…',
    '[{"content": "a store of records", "optionKey": "A", "sortOrder": 1}, {"content": "a protected park", "optionKey": "B", "sortOrder": 2}, {"content": "a type of disease", "optionKey": "C", "sortOrder": 3}]'::jsonb,
    '{"type": "CHOICE", "correct": "A"}'::jsonb,
    'Vế sau giải thích: thông tin được lưu trong vòng gỗ, nên "archive" là nơi lưu giữ hồ sơ, dữ liệu.',
    ARRAY['TR_R_WORD_IN_CONTEXT']);
INSERT INTO section_questions (id, section_id, question_version_id, sort_order, max_score, group_id) VALUES ('a1800000-0000-4000-8000-034000000005', 'a1800000-0000-4000-8000-032000000001', 'a1800000-0000-4000-8000-038000000002', 5, 1.00, 'a1800000-0000-4000-8000-033000000001');
SELECT pg_temp.v180_question('a1800000-0000-4000-8000-037000000003', 'a1800000-0000-4000-8000-038000000003', '2a000000-0000-4000-8000-070000000027', 'TRUE_FALSE_NOT_GIVEN',
    'Statement: "The location of Methuselah is not made public."',
    '[{"content": "TRUE", "optionKey": "TRUE", "sortOrder": 1}, {"content": "FALSE", "optionKey": "FALSE", "sortOrder": 2}, {"content": "NOT GIVEN", "optionKey": "NOT_GIVEN", "sortOrder": 3}]'::jsonb,
    '{"type": "CHOICE", "correct": "TRUE"}'::jsonb,
    'Đoạn A: "Its exact location is kept secret" (vị trí được giữ bí mật): TRUE.',
    ARRAY['TR_R_SCANNING']);
INSERT INTO section_questions (id, section_id, question_version_id, sort_order, max_score, group_id) VALUES ('a1800000-0000-4000-8000-034000000006', 'a1800000-0000-4000-8000-032000000001', 'a1800000-0000-4000-8000-038000000003', 6, 1.00, 'a1800000-0000-4000-8000-033000000002');
SELECT pg_temp.v180_question('a1800000-0000-4000-8000-037000000004', 'a1800000-0000-4000-8000-038000000004', '2a000000-0000-4000-8000-070000000027', 'TRUE_FALSE_NOT_GIVEN',
    'Statement: "Scientists cut down old trees in order to count their rings."',
    '[{"content": "TRUE", "optionKey": "TRUE", "sortOrder": 1}, {"content": "FALSE", "optionKey": "FALSE", "sortOrder": 2}, {"content": "NOT GIVEN", "optionKey": "NOT_GIVEN", "sortOrder": 3}]'::jsonb,
    '{"type": "CHOICE", "correct": "FALSE", "distractors": {"NOT_GIVEN": "TFNG_FALSE_AS_NG"}}'::jsonb,
    'Đoạn C: các nhà khoa học dùng mũi khoan rỗng lấy mẫu "without harming the tree", tức là không chặt cây: FALSE.',
    ARRAY['TR_R_SCANNING']);
INSERT INTO section_questions (id, section_id, question_version_id, sort_order, max_score, group_id) VALUES ('a1800000-0000-4000-8000-034000000007', 'a1800000-0000-4000-8000-032000000001', 'a1800000-0000-4000-8000-038000000004', 7, 1.00, 'a1800000-0000-4000-8000-033000000002');
SELECT pg_temp.v180_question('a1800000-0000-4000-8000-037000000005', 'a1800000-0000-4000-8000-038000000005', '2a000000-0000-4000-8000-070000000027', 'TRUE_FALSE_NOT_GIVEN',
    'Statement: "Pando is the largest living organism in the world."',
    '[{"content": "TRUE", "optionKey": "TRUE", "sortOrder": 1}, {"content": "FALSE", "optionKey": "FALSE", "sortOrder": 2}, {"content": "NOT GIVEN", "optionKey": "NOT_GIVEN", "sortOrder": 3}]'::jsonb,
    '{"type": "CHOICE", "correct": "NOT_GIVEN", "distractors": {"FALSE": "TFNG_NG_AS_FALSE"}}'::jsonb,
    'Đoạn D chỉ nói các thân cây Pando nối chung một hệ rễ và rất già; bài không so sánh kích thước với sinh vật khác: NOT GIVEN.',
    ARRAY['TR_R_SCANNING']);
INSERT INTO section_questions (id, section_id, question_version_id, sort_order, max_score, group_id) VALUES ('a1800000-0000-4000-8000-034000000008', 'a1800000-0000-4000-8000-032000000001', 'a1800000-0000-4000-8000-038000000005', 8, 1.00, 'a1800000-0000-4000-8000-033000000002');
SELECT pg_temp.v180_question('a1800000-0000-4000-8000-037000000006', 'a1800000-0000-4000-8000-038000000006', '2a000000-0000-4000-8000-070000000027', 'FILL_IN_BLANK',
    'Researchers have built a continuous tree-ring record that goes back almost ______ years.',
    NULL,
    '{"type": "FILL", "accepted": ["nine thousand", "9000", "9,000", "9 000"], "maxWords": 2}'::jsonb,
    'Đoạn C: "a continuous record that goes back almost nine thousand years".',
    ARRAY['TR_R_SCANNING']);
INSERT INTO section_questions (id, section_id, question_version_id, sort_order, max_score, group_id) VALUES ('a1800000-0000-4000-8000-034000000009', 'a1800000-0000-4000-8000-032000000001', 'a1800000-0000-4000-8000-038000000006', 9, 1.00, 'a1800000-0000-4000-8000-033000000003');
SELECT pg_temp.v180_question('a1800000-0000-4000-8000-037000000007', 'a1800000-0000-4000-8000-038000000007', '2a000000-0000-4000-8000-070000000027', 'FILL_IN_BLANK',
    'Conservation groups store seeds from the oldest trees in seed ______.',
    NULL,
    '{"type": "FILL", "accepted": ["banks"], "maxWords": 2}'::jsonb,
    'Đoạn F: "store them in seed banks". Chú ý dạng số nhiều "banks".',
    ARRAY['TR_R_SCANNING']);
INSERT INTO section_questions (id, section_id, question_version_id, sort_order, max_score, group_id) VALUES ('a1800000-0000-4000-8000-034000000010', 'a1800000-0000-4000-8000-032000000001', 'a1800000-0000-4000-8000-038000000007', 10, 1.00, 'a1800000-0000-4000-8000-033000000003');

-- X5: passage of about 617 words, ten questions.
SELECT pg_temp.v180_version('X5', '20000000-0000-4000-8000-090000000003', '20000000-0000-4000-8000-0a0000000003', 'a1800000-0000-4000-8000-041000000001', 'a1800000-0000-4000-8000-042000000001', 'a1800000-0000-4000-8000-045000000001', 'a1800000-0000-4000-8000-046000000001',
    'A. The Hillside community garden opened in 2015 on land that had been an empty car park. For years the site had been covered in broken concrete and was used mainly for dumping rubbish. A small group of volunteers persuaded the local council to lend them the land for ten years, and they spent most of the first summer breaking up the concrete and bringing in fresh soil. At first, many neighbours were doubtful, because the site had been empty for so long that few people believed anything could grow there.

B. Members pay a small yearly fee and can borrow the tools that are kept in the shed. Each member is given a raised bed of about four square metres, and they may grow whatever they like, as long as they do not use chemical sprays. The larger machines, such as the lawnmower, may only be used after a short safety session run by the garden''s coordinator. Members are also expected to help with shared tasks, such as cutting the grass along the paths and turning the compost, for at least two hours a month. Anyone who cannot attend may help in other ways, for example by baking for the harvest festival.

C. The garden is open from 7 a.m. to 8 p.m. between April and September. In the colder months the gates close at 4 p.m., and the garden is closed completely during the last two weeks of December. Members receive a code for the gate lock, and visitors are welcome whenever a member is present. During the summer, a short guided walk around the garden is held on the first Sunday of each month for anyone who is interested in joining.

D. Demand for places has grown steadily. When the garden opened there were thirty beds and not all of them were taken; today there are seventy-five, and more than a hundred people are on the waiting list. To be fair to those who are waiting, any member who leaves a bed empty for more than two months loses it. Families and groups of friends are allowed to share a bed, which has helped to shorten the waiting list a little.

E. The garden is more than a place to grow vegetables. Every Saturday morning a class from a nearby primary school comes to learn about insects and plants, and in August the members hold a harvest festival at which surplus fruit and vegetables are sold. The money raised pays for seeds and repairs. Older members often give advice to beginners, and a monthly newsletter lists the jobs that need doing in each season. In winter, members meet once a month in the shed to plan the next year''s planting and to repair tools.

F. Water was a serious problem in the early years, because the nearest tap belonged to a private house across the road. Before the tank was built, members had to carry water across the road in buckets, which took up much of their time. In 2018 the members built a large tank that collects rain from the shed roof, and this now provides most of the water that the garden needs in summer. Members are asked to water in the early morning or evening, when less water is lost in the heat of the day.

G. The council has recently agreed to extend the lease for a further fifteen years. The coordinator, Maria Okafor, says that the decision has given members the confidence to plant fruit trees, which take several years to produce a crop. She hopes that the first apples will be picked before the end of the decade. Several local businesses have also offered to donate young trees.',
    NULL, NULL);
INSERT INTO section_question_groups (id, section_id, sort_order, format_code, instructions) VALUES ('a1800000-0000-4000-8000-043000000001', 'a1800000-0000-4000-8000-042000000001', 1, 'TRUE_FALSE_NOT_GIVEN', 'Questions 1-10
Do the following statements agree with the information given in the passage?
TRUE if the statement agrees with the information, FALSE if the statement contradicts the information, NOT GIVEN if there is no information on this.
Chọn TRUE nếu câu khớp với bài, FALSE nếu câu trái với bài, NOT GIVEN nếu bài không nói tới.');
INSERT INTO section_questions (id, section_id, question_version_id, sort_order, max_score, group_id) VALUES ('a1800000-0000-4000-8000-044000000001', 'a1800000-0000-4000-8000-042000000001', '20000000-0000-4000-8000-070000000017', 1, 1.00, 'a1800000-0000-4000-8000-043000000001');
INSERT INTO section_questions (id, section_id, question_version_id, sort_order, max_score, group_id) VALUES ('a1800000-0000-4000-8000-044000000002', 'a1800000-0000-4000-8000-042000000001', '20000000-0000-4000-8000-070000000018', 2, 1.00, 'a1800000-0000-4000-8000-043000000001');
INSERT INTO section_questions (id, section_id, question_version_id, sort_order, max_score, group_id) VALUES ('a1800000-0000-4000-8000-044000000003', 'a1800000-0000-4000-8000-042000000001', '20000000-0000-4000-8000-070000000019', 3, 1.00, 'a1800000-0000-4000-8000-043000000001');
SELECT pg_temp.v180_question('a1800000-0000-4000-8000-047000000001', 'a1800000-0000-4000-8000-048000000001', '20000000-0000-4000-8000-070000000017', 'TRUE_FALSE_NOT_GIVEN',
    'Statement: "Volunteers had to remove concrete from the site before anything could be planted."',
    '[{"content": "TRUE", "optionKey": "TRUE", "sortOrder": 1}, {"content": "FALSE", "optionKey": "FALSE", "sortOrder": 2}, {"content": "NOT GIVEN", "optionKey": "NOT_GIVEN", "sortOrder": 3}]'::jsonb,
    '{"type": "CHOICE", "correct": "TRUE"}'::jsonb,
    'Đoạn A: tình nguyện viên "spent most of the first summer breaking up the concrete and bringing in fresh soil": TRUE.',
    ARRAY['TFNG_FALSE_VS_NOT_GIVEN']);
INSERT INTO section_questions (id, section_id, question_version_id, sort_order, max_score, group_id) VALUES ('a1800000-0000-4000-8000-044000000004', 'a1800000-0000-4000-8000-042000000001', 'a1800000-0000-4000-8000-048000000001', 4, 1.00, 'a1800000-0000-4000-8000-043000000001');
SELECT pg_temp.v180_question('a1800000-0000-4000-8000-047000000002', 'a1800000-0000-4000-8000-048000000002', '20000000-0000-4000-8000-070000000017', 'TRUE_FALSE_NOT_GIVEN',
    'Statement: "Members are allowed to use chemical sprays on their beds."',
    '[{"content": "TRUE", "optionKey": "TRUE", "sortOrder": 1}, {"content": "FALSE", "optionKey": "FALSE", "sortOrder": 2}, {"content": "NOT GIVEN", "optionKey": "NOT_GIVEN", "sortOrder": 3}]'::jsonb,
    '{"type": "CHOICE", "correct": "FALSE", "distractors": {"NOT_GIVEN": "TFNG_FALSE_AS_NG"}}'::jsonb,
    'Đoạn B: được trồng bất cứ gì "as long as they do not use chemical sprays", tức là cấm thuốc hóa học: FALSE.',
    ARRAY['TFNG_FALSE_VS_NOT_GIVEN']);
INSERT INTO section_questions (id, section_id, question_version_id, sort_order, max_score, group_id) VALUES ('a1800000-0000-4000-8000-044000000005', 'a1800000-0000-4000-8000-042000000001', 'a1800000-0000-4000-8000-048000000002', 5, 1.00, 'a1800000-0000-4000-8000-043000000001');
SELECT pg_temp.v180_question('a1800000-0000-4000-8000-047000000003', 'a1800000-0000-4000-8000-048000000003', '20000000-0000-4000-8000-070000000017', 'TRUE_FALSE_NOT_GIVEN',
    'Statement: "Every bed was taken in the garden''s first year."',
    '[{"content": "TRUE", "optionKey": "TRUE", "sortOrder": 1}, {"content": "FALSE", "optionKey": "FALSE", "sortOrder": 2}, {"content": "NOT GIVEN", "optionKey": "NOT_GIVEN", "sortOrder": 3}]'::jsonb,
    '{"type": "CHOICE", "correct": "FALSE", "distractors": {"NOT_GIVEN": "TFNG_FALSE_AS_NG"}}'::jsonb,
    'Đoạn D: khi mới mở có ba mươi luống "and not all of them were taken": FALSE.',
    ARRAY['TFNG_FALSE_VS_NOT_GIVEN']);
INSERT INTO section_questions (id, section_id, question_version_id, sort_order, max_score, group_id) VALUES ('a1800000-0000-4000-8000-044000000006', 'a1800000-0000-4000-8000-042000000001', 'a1800000-0000-4000-8000-048000000003', 6, 1.00, 'a1800000-0000-4000-8000-043000000001');
SELECT pg_temp.v180_question('a1800000-0000-4000-8000-047000000004', 'a1800000-0000-4000-8000-048000000004', '20000000-0000-4000-8000-070000000017', 'TRUE_FALSE_NOT_GIVEN',
    'Statement: "Money from the harvest festival is used to buy seeds."',
    '[{"content": "TRUE", "optionKey": "TRUE", "sortOrder": 1}, {"content": "FALSE", "optionKey": "FALSE", "sortOrder": 2}, {"content": "NOT GIVEN", "optionKey": "NOT_GIVEN", "sortOrder": 3}]'::jsonb,
    '{"type": "CHOICE", "correct": "TRUE"}'::jsonb,
    'Đoạn E: tiền bán nông sản ở lễ hội "pays for seeds and repairs": TRUE.',
    ARRAY['TFNG_FALSE_VS_NOT_GIVEN']);
INSERT INTO section_questions (id, section_id, question_version_id, sort_order, max_score, group_id) VALUES ('a1800000-0000-4000-8000-044000000007', 'a1800000-0000-4000-8000-042000000001', 'a1800000-0000-4000-8000-048000000004', 7, 1.00, 'a1800000-0000-4000-8000-043000000001');
SELECT pg_temp.v180_question('a1800000-0000-4000-8000-047000000005', 'a1800000-0000-4000-8000-048000000005', '20000000-0000-4000-8000-070000000017', 'TRUE_FALSE_NOT_GIVEN',
    'Statement: "The rainwater tank cost more than the members had expected."',
    '[{"content": "TRUE", "optionKey": "TRUE", "sortOrder": 1}, {"content": "FALSE", "optionKey": "FALSE", "sortOrder": 2}, {"content": "NOT GIVEN", "optionKey": "NOT_GIVEN", "sortOrder": 3}]'::jsonb,
    '{"type": "CHOICE", "correct": "NOT_GIVEN", "distractors": {"FALSE": "TFNG_NG_AS_FALSE"}}'::jsonb,
    'Đoạn F chỉ nói năm 2018 các thành viên xây bể chứa nước mưa; bài không nhắc chi phí của bể: NOT GIVEN.',
    ARRAY['TFNG_FALSE_VS_NOT_GIVEN']);
INSERT INTO section_questions (id, section_id, question_version_id, sort_order, max_score, group_id) VALUES ('a1800000-0000-4000-8000-044000000008', 'a1800000-0000-4000-8000-042000000001', 'a1800000-0000-4000-8000-048000000005', 8, 1.00, 'a1800000-0000-4000-8000-043000000001');
SELECT pg_temp.v180_question('a1800000-0000-4000-8000-047000000006', 'a1800000-0000-4000-8000-048000000006', '20000000-0000-4000-8000-070000000017', 'TRUE_FALSE_NOT_GIVEN',
    'Statement: "Maria Okafor was one of the people who started the garden."',
    '[{"content": "TRUE", "optionKey": "TRUE", "sortOrder": 1}, {"content": "FALSE", "optionKey": "FALSE", "sortOrder": 2}, {"content": "NOT GIVEN", "optionKey": "NOT_GIVEN", "sortOrder": 3}]'::jsonb,
    '{"type": "CHOICE", "correct": "NOT_GIVEN", "distractors": {"FALSE": "TFNG_NG_AS_FALSE"}}'::jsonb,
    'Đoạn G chỉ cho biết Maria Okafor là điều phối viên hiện nay; bài không nói ai là người lập vườn: NOT GIVEN.',
    ARRAY['TFNG_FALSE_VS_NOT_GIVEN']);
INSERT INTO section_questions (id, section_id, question_version_id, sort_order, max_score, group_id) VALUES ('a1800000-0000-4000-8000-044000000009', 'a1800000-0000-4000-8000-042000000001', 'a1800000-0000-4000-8000-048000000006', 9, 1.00, 'a1800000-0000-4000-8000-043000000001');
SELECT pg_temp.v180_question('a1800000-0000-4000-8000-047000000007', 'a1800000-0000-4000-8000-048000000007', '20000000-0000-4000-8000-070000000017', 'TRUE_FALSE_NOT_GIVEN',
    'Statement: "Members will be able to use the land for longer than originally agreed."',
    '[{"content": "TRUE", "optionKey": "TRUE", "sortOrder": 1}, {"content": "FALSE", "optionKey": "FALSE", "sortOrder": 2}, {"content": "NOT GIVEN", "optionKey": "NOT_GIVEN", "sortOrder": 3}]'::jsonb,
    '{"type": "CHOICE", "correct": "TRUE"}'::jsonb,
    'Đoạn A: ban đầu mượn đất mười năm; đoạn G: hội đồng đồng ý gia hạn thêm mười lăm năm: TRUE.',
    ARRAY['TFNG_FALSE_VS_NOT_GIVEN']);
INSERT INTO section_questions (id, section_id, question_version_id, sort_order, max_score, group_id) VALUES ('a1800000-0000-4000-8000-044000000010', 'a1800000-0000-4000-8000-042000000001', 'a1800000-0000-4000-8000-048000000007', 10, 1.00, 'a1800000-0000-4000-8000-043000000001');

-- X8: passage of about 597 words, ten questions.
SELECT pg_temp.v180_version('X8', '27000000-0000-4000-8000-090000000012', '27000000-0000-4000-8000-0a0000000012', 'a1800000-0000-4000-8000-051000000001', 'a1800000-0000-4000-8000-052000000001', 'a1800000-0000-4000-8000-055000000001', 'a1800000-0000-4000-8000-056000000001',
    'Rooftop farms are spreading across New York. The largest, in Brooklyn, covers about one hectare and produces over 20,000 kilograms of vegetables a year. Most of the food is sold to local restaurants. Restaurants value the produce because it can be picked in the morning and served the same evening. The farm was started in 2010 by a small group of friends who had grown vegetables in their own back gardens, and it now keeps bees and chickens on the roof as well. The farm also runs classes for school groups, although these are only offered in the summer months.

Building a farm on a roof is far from simple. Soil is heavy, especially when it is wet, so engineers must first check that a building can carry the extra weight. For this reason, most rooftop farms use a light mixture of compost and small stones that weighs much less than ordinary earth. Water is supplied through thin pipes that deliver drops directly to the roots of each plant, so very little is wasted. Farmers also need to think about wind, which can damage young plants, so many of them build low fences around the edges of the roof.

The farms also bring benefits to the buildings below them. The layer of soil and plants acts as insulation, keeping the top floors cooler in summer and warmer in winter. It also absorbs rain during storms, which reduces the pressure on the city''s old drainage system. In addition, some studies suggest that green roofs last longer than ordinary roofs, because the plants protect the waterproof layer underneath from sunlight. City officials have started to encourage green roofs by offering tax reductions to building owners who install them. Some building owners now charge farmers a lower rent in return for these advantages.

The growing season on a New York roof is short, however. Strong winds and freezing temperatures make it difficult to grow anything outdoors between December and March, so several farms have built greenhouses to extend the season. Farmers who use greenhouses can grow herbs and salad leaves through the coldest months, although heating them adds to their costs. A few have even experimented with growing mushrooms indoors during the winter months. Others close for the winter and spend those months repairing equipment and planning the next year''s crops.

Not everyone is convinced that rooftop farming is worth the effort. Critics point out that the farms produce only a tiny fraction of the food that New York eats, and that their vegetables are often too expensive for ordinary families. They also argue that the money spent on strengthening buildings and installing equipment could feed far more people if it were given to food banks. Some also question whether the extra weight on old roofs is safe in the long term. Supporters reply that the farms were never intended to feed the whole city. In their view, the farms exist to change how people think about food.

In my opinion, the critics miss the point. The real value of rooftop farms lies in what they teach. A child who has pulled a carrot out of the soil on a city roof is far more likely to understand where food comes from, and that lesson is worth more than any harvest. Many of the teachers who bring classes to the roof say that their pupils become more willing to try vegetables they have never eaten before. Even so, I believe that city governments should do more to make rooftop produce affordable, perhaps by buying some of it for school meals.',
    NULL, NULL);
INSERT INTO section_question_groups (id, section_id, sort_order, format_code, instructions) VALUES ('a1800000-0000-4000-8000-053000000001', 'a1800000-0000-4000-8000-052000000001', 1, 'TRUE_FALSE_NOT_GIVEN', 'Questions 1-7
Do the following statements agree with the information given in the passage?
TRUE if the statement agrees with the information, FALSE if the statement contradicts the information, NOT GIVEN if there is no information on this.
Chọn TRUE nếu câu khớp với bài, FALSE nếu câu trái với bài, NOT GIVEN nếu bài không nói tới.');
INSERT INTO section_question_groups (id, section_id, sort_order, format_code, instructions) VALUES ('a1800000-0000-4000-8000-053000000002', 'a1800000-0000-4000-8000-052000000001', 2, 'YES_NO_NOT_GIVEN', 'Questions 8-10
Do the following statements agree with the views of the writer?
YES if the statement agrees with the views of the writer, NO if the statement contradicts the views of the writer, NOT GIVEN if it is impossible to say what the writer thinks about this.
Chọn YES nếu câu khớp với quan điểm tác giả, NO nếu trái với quan điểm đó, NOT GIVEN nếu không biết tác giả nghĩ gì.');
INSERT INTO section_questions (id, section_id, question_version_id, sort_order, max_score, group_id) VALUES ('a1800000-0000-4000-8000-054000000001', 'a1800000-0000-4000-8000-052000000001', '27000000-0000-4000-8000-070000000034', 1, 1.00, 'a1800000-0000-4000-8000-053000000001');
INSERT INTO section_questions (id, section_id, question_version_id, sort_order, max_score, group_id) VALUES ('a1800000-0000-4000-8000-054000000002', 'a1800000-0000-4000-8000-052000000001', '27000000-0000-4000-8000-070000000035', 2, 1.00, 'a1800000-0000-4000-8000-053000000001');
INSERT INTO section_questions (id, section_id, question_version_id, sort_order, max_score, group_id) VALUES ('a1800000-0000-4000-8000-054000000003', 'a1800000-0000-4000-8000-052000000001', '27000000-0000-4000-8000-070000000036', 3, 1.00, 'a1800000-0000-4000-8000-053000000001');
INSERT INTO section_questions (id, section_id, question_version_id, sort_order, max_score, group_id) VALUES ('a1800000-0000-4000-8000-054000000004', 'a1800000-0000-4000-8000-052000000001', '27000000-0000-4000-8000-070000000037', 4, 1.00, 'a1800000-0000-4000-8000-053000000001');
SELECT pg_temp.v180_question('a1800000-0000-4000-8000-057000000001', 'a1800000-0000-4000-8000-058000000001', '27000000-0000-4000-8000-070000000034', 'TRUE_FALSE_NOT_GIVEN',
    'Statement: "Most rooftop farms grow their crops in ordinary soil."',
    '[{"content": "TRUE", "optionKey": "TRUE", "sortOrder": 1}, {"content": "FALSE", "optionKey": "FALSE", "sortOrder": 2}, {"content": "NOT GIVEN", "optionKey": "NOT_GIVEN", "sortOrder": 3}]'::jsonb,
    '{"type": "CHOICE", "correct": "FALSE", "distractors": {"NOT_GIVEN": "TFNG_FALSE_AS_NG"}}'::jsonb,
    'Đoạn 2: phần lớn trang trại dùng hỗn hợp phân compost và sỏi nhỏ "that weighs much less than ordinary earth", không dùng đất thường: FALSE.',
    ARRAY['TFNG_FALSE_VS_NOT_GIVEN']);
INSERT INTO section_questions (id, section_id, question_version_id, sort_order, max_score, group_id) VALUES ('a1800000-0000-4000-8000-054000000005', 'a1800000-0000-4000-8000-052000000001', 'a1800000-0000-4000-8000-058000000001', 5, 1.00, 'a1800000-0000-4000-8000-053000000001');
SELECT pg_temp.v180_question('a1800000-0000-4000-8000-057000000002', 'a1800000-0000-4000-8000-058000000002', '27000000-0000-4000-8000-070000000034', 'TRUE_FALSE_NOT_GIVEN',
    'Statement: "The plants on a roof can help to keep the top floors of a building cool in summer."',
    '[{"content": "TRUE", "optionKey": "TRUE", "sortOrder": 1}, {"content": "FALSE", "optionKey": "FALSE", "sortOrder": 2}, {"content": "NOT GIVEN", "optionKey": "NOT_GIVEN", "sortOrder": 3}]'::jsonb,
    '{"type": "CHOICE", "correct": "TRUE"}'::jsonb,
    'Đoạn 3: lớp đất và cây "acts as insulation, keeping the top floors cooler in summer": TRUE.',
    ARRAY['TFNG_FALSE_VS_NOT_GIVEN']);
INSERT INTO section_questions (id, section_id, question_version_id, sort_order, max_score, group_id) VALUES ('a1800000-0000-4000-8000-054000000006', 'a1800000-0000-4000-8000-052000000001', 'a1800000-0000-4000-8000-058000000002', 6, 1.00, 'a1800000-0000-4000-8000-053000000001');
SELECT pg_temp.v180_question('a1800000-0000-4000-8000-057000000003', 'a1800000-0000-4000-8000-058000000003', '27000000-0000-4000-8000-070000000034', 'TRUE_FALSE_NOT_GIVEN',
    'Statement: "The Brooklyn farm stays open during the winter."',
    '[{"content": "TRUE", "optionKey": "TRUE", "sortOrder": 1}, {"content": "FALSE", "optionKey": "FALSE", "sortOrder": 2}, {"content": "NOT GIVEN", "optionKey": "NOT_GIVEN", "sortOrder": 3}]'::jsonb,
    '{"type": "CHOICE", "correct": "NOT_GIVEN", "distractors": {"FALSE": "TFNG_NG_AS_FALSE"}}'::jsonb,
    'Đoạn 4 chỉ nói "several farms" xây nhà kính và "others" đóng cửa mùa đông; bài không nói trang trại ở Brooklyn thuộc nhóm nào: NOT GIVEN.',
    ARRAY['TFNG_FALSE_VS_NOT_GIVEN']);
INSERT INTO section_questions (id, section_id, question_version_id, sort_order, max_score, group_id) VALUES ('a1800000-0000-4000-8000-054000000007', 'a1800000-0000-4000-8000-052000000001', 'a1800000-0000-4000-8000-058000000003', 7, 1.00, 'a1800000-0000-4000-8000-053000000001');
SELECT pg_temp.v180_question('a1800000-0000-4000-8000-057000000004', 'a1800000-0000-4000-8000-058000000004', '27000000-0000-4000-8000-070000000034', 'TRUE_FALSE_NOT_GIVEN',
    'Statement: "The educational value of rooftop farms matters more than the amount of food they produce."',
    '[{"content": "YES", "optionKey": "YES", "sortOrder": 1}, {"content": "NO", "optionKey": "NO", "sortOrder": 2}, {"content": "NOT GIVEN", "optionKey": "NOT_GIVEN", "sortOrder": 3}]'::jsonb,
    '{"type": "CHOICE", "correct": "YES"}'::jsonb,
    'Đoạn cuối: "The real value of rooftop farms lies in what they teach… that lesson is worth more than any harvest": tác giả đồng ý, YES.',
    ARRAY['TFNG_FALSE_VS_NOT_GIVEN']);
INSERT INTO section_questions (id, section_id, question_version_id, sort_order, max_score, group_id) VALUES ('a1800000-0000-4000-8000-054000000008', 'a1800000-0000-4000-8000-052000000001', 'a1800000-0000-4000-8000-058000000004', 8, 1.00, 'a1800000-0000-4000-8000-053000000002');
SELECT pg_temp.v180_question('a1800000-0000-4000-8000-057000000005', 'a1800000-0000-4000-8000-058000000005', '27000000-0000-4000-8000-070000000034', 'TRUE_FALSE_NOT_GIVEN',
    'Statement: "The critics have correctly understood what rooftop farms are for."',
    '[{"content": "YES", "optionKey": "YES", "sortOrder": 1}, {"content": "NO", "optionKey": "NO", "sortOrder": 2}, {"content": "NOT GIVEN", "optionKey": "NOT_GIVEN", "sortOrder": 3}]'::jsonb,
    '{"type": "CHOICE", "correct": "NO", "distractors": {"NOT_GIVEN": "TFNG_FALSE_AS_NG"}}'::jsonb,
    'Tác giả viết "the critics miss the point" (người phê bình hiểu sai vấn đề), trái với câu này: NO.',
    ARRAY['TFNG_FALSE_VS_NOT_GIVEN']);
INSERT INTO section_questions (id, section_id, question_version_id, sort_order, max_score, group_id) VALUES ('a1800000-0000-4000-8000-054000000009', 'a1800000-0000-4000-8000-052000000001', 'a1800000-0000-4000-8000-058000000005', 9, 1.00, 'a1800000-0000-4000-8000-053000000002');
SELECT pg_temp.v180_question('a1800000-0000-4000-8000-057000000006', 'a1800000-0000-4000-8000-058000000006', '27000000-0000-4000-8000-070000000034', 'TRUE_FALSE_NOT_GIVEN',
    'Statement: "Vegetables from rooftop farms taste better than those from ordinary farms."',
    '[{"content": "YES", "optionKey": "YES", "sortOrder": 1}, {"content": "NO", "optionKey": "NO", "sortOrder": 2}, {"content": "NOT GIVEN", "optionKey": "NOT_GIVEN", "sortOrder": 3}]'::jsonb,
    '{"type": "CHOICE", "correct": "NOT_GIVEN", "distractors": {"NO": "TFNG_NG_AS_FALSE"}}'::jsonb,
    'Tác giả bàn về giá trị giáo dục và giá cả, không nêu ý kiến nào về mùi vị rau: NOT GIVEN.',
    ARRAY['TFNG_FALSE_VS_NOT_GIVEN']);
INSERT INTO section_questions (id, section_id, question_version_id, sort_order, max_score, group_id) VALUES ('a1800000-0000-4000-8000-054000000010', 'a1800000-0000-4000-8000-052000000001', 'a1800000-0000-4000-8000-058000000006', 10, 1.00, 'a1800000-0000-4000-8000-053000000002');

-- X6: passage of about 625 words, ten questions.
SELECT pg_temp.v180_version('X6', '24000000-0000-4000-8000-090000000001', '24000000-0000-4000-8000-0a0000000001', 'a1800000-0000-4000-8000-061000000001', 'a1800000-0000-4000-8000-062000000001', 'a1800000-0000-4000-8000-065000000001', 'a1800000-0000-4000-8000-066000000001',
    'A. The first public libraries in Britain opened in the 1850s, funded by local taxes rather than private donors. Before then, most collections of books belonged to universities, churches or wealthy families, and ordinary workers could only borrow books by joining a private subscription library, which few of them could afford. The Public Libraries Act of 1850 gave town councils the right to open free libraries, although at first only the larger towns chose to do so. Many wealthy industrialists later gave money for new library buildings, but the day-to-day costs were still paid from local taxes.

B. By 1900 most large towns had one, although opening hours were often limited to the evenings. The reading rooms were usually crowded with men studying the job advertisements in the newspapers. In many libraries readers were not allowed to take books from the shelves themselves; instead, they had to look up a title in a printed catalogue and ask a librarian to fetch it. Silence was strictly enforced, and readers could be asked to leave for talking. Women were often given a separate reading room of their own.

C. Today many libraries lend tools, musical instruments and even seeds, alongside books. Gardeners who borrow seeds are asked to bring back some seeds from their own plants at the end of the season, so that the collection keeps growing. One library in Wales even lends fishing rods, and another in Scotland lends warm coats to families in winter. Some libraries also offer board games, cameras and even telescopes, which members can take home for a week. Librarians say that these services attract people who might never have entered the building to borrow a novel.

D. A recent survey found that teenagers visit libraries mainly for quiet study space rather than to borrow books. Many of them share small flats with their families and have no desk of their own at home. Many of them also use the free wi-fi to complete homework that their schools set online. During exam periods, some city libraries now open early and close late to meet this demand, and a few have introduced booking systems for the most popular study tables.

E. Libraries have also faced serious financial pressure. Between 2010 and 2020, around eight hundred libraries in the United Kingdom closed or were handed over to volunteers, as councils tried to reduce their spending. Campaigners argued that the closures hit the poorest areas hardest, since people there were least able to buy books or pay for internet access at home. In some rural areas, mobile libraries in converted buses now visit villages once a fortnight instead.

F. The work of librarians has changed as a result. They spend less time stamping books and more time helping visitors to fill in online forms, apply for jobs and judge whether a website can be trusted. Librarians have also become a source of advice on health and on dealing with government offices. Some libraries now run weekly sessions in which older people learn to use smartphones and make video calls to their families.

G. Some designers believe that the library of the future will look very different. Oodi, the central library in Helsinki that opened in 2018, contains recording studios, sewing machines and 3D printers that visitors can use free of charge, as well as a cinema and a café. Its designers wanted to create a "living room" for the whole city: a place where people could spend time without being expected to buy anything. The ground floor has no books at all; it is an open space where people can meet, eat or simply sit. In its first year, Oodi received more than three million visitors, in a city of only about 650,000 people.',
    NULL, NULL);
INSERT INTO section_question_groups (id, section_id, sort_order, format_code, instructions) VALUES ('a1800000-0000-4000-8000-063000000001', 'a1800000-0000-4000-8000-062000000001', 1, 'MATCHING_INFORMATION', 'Questions 1-3
Look at paragraphs A-D. Which paragraph contains the following information? You may use any letter more than once.
Xét các đoạn A-D: thông tin sau nằm ở đoạn nào? Có thể dùng một chữ cái nhiều lần.');
INSERT INTO section_question_groups (id, section_id, sort_order, format_code, instructions) VALUES ('a1800000-0000-4000-8000-063000000002', 'a1800000-0000-4000-8000-062000000001', 2, 'MATCHING_INFORMATION', 'Questions 4-10
The passage has seven paragraphs, A-G. Which paragraph contains the following information? You may use any letter more than once.
Thông tin sau nằm ở đoạn nào (A-G)? Có thể dùng một chữ cái nhiều lần.');
INSERT INTO section_questions (id, section_id, question_version_id, sort_order, max_score, group_id) VALUES ('a1800000-0000-4000-8000-064000000001', 'a1800000-0000-4000-8000-062000000001', '24000000-0000-4000-8000-070000000005', 1, 1.00, 'a1800000-0000-4000-8000-063000000001');
INSERT INTO section_questions (id, section_id, question_version_id, sort_order, max_score, group_id) VALUES ('a1800000-0000-4000-8000-064000000002', 'a1800000-0000-4000-8000-062000000001', '24000000-0000-4000-8000-070000000006', 2, 1.00, 'a1800000-0000-4000-8000-063000000001');
INSERT INTO section_questions (id, section_id, question_version_id, sort_order, max_score, group_id) VALUES ('a1800000-0000-4000-8000-064000000003', 'a1800000-0000-4000-8000-062000000001', '24000000-0000-4000-8000-070000000007', 3, 1.00, 'a1800000-0000-4000-8000-063000000001');
SELECT pg_temp.v180_question('a1800000-0000-4000-8000-067000000001', 'a1800000-0000-4000-8000-068000000001', '24000000-0000-4000-8000-070000000005', 'MATCHING',
    'a fall in the number of libraries',
    '[{"content": "Paragraph A", "optionKey": "A", "sortOrder": 1}, {"content": "Paragraph B", "optionKey": "B", "sortOrder": 2}, {"content": "Paragraph C", "optionKey": "C", "sortOrder": 3}, {"content": "Paragraph D", "optionKey": "D", "sortOrder": 4}, {"content": "Paragraph E", "optionKey": "E", "sortOrder": 5}, {"content": "Paragraph F", "optionKey": "F", "sortOrder": 6}, {"content": "Paragraph G", "optionKey": "G", "sortOrder": 7}]'::jsonb,
    '{"type": "CHOICE", "correct": "E"}'::jsonb,
    'Đoạn E: khoảng tám trăm thư viện đã đóng cửa hoặc giao cho tình nguyện viên trong giai đoạn 2010-2020.',
    ARRAY['PR_MATCHING_INFORMATION']);
INSERT INTO section_questions (id, section_id, question_version_id, sort_order, max_score, group_id) VALUES ('a1800000-0000-4000-8000-064000000004', 'a1800000-0000-4000-8000-062000000001', 'a1800000-0000-4000-8000-068000000001', 4, 1.00, 'a1800000-0000-4000-8000-063000000002');
SELECT pg_temp.v180_question('a1800000-0000-4000-8000-067000000002', 'a1800000-0000-4000-8000-068000000002', '24000000-0000-4000-8000-070000000005', 'MATCHING',
    'a way in which a lending collection is renewed by its users',
    '[{"content": "Paragraph A", "optionKey": "A", "sortOrder": 1}, {"content": "Paragraph B", "optionKey": "B", "sortOrder": 2}, {"content": "Paragraph C", "optionKey": "C", "sortOrder": 3}, {"content": "Paragraph D", "optionKey": "D", "sortOrder": 4}, {"content": "Paragraph E", "optionKey": "E", "sortOrder": 5}, {"content": "Paragraph F", "optionKey": "F", "sortOrder": 6}, {"content": "Paragraph G", "optionKey": "G", "sortOrder": 7}]'::jsonb,
    '{"type": "CHOICE", "correct": "C"}'::jsonb,
    'Đoạn C: người mượn hạt giống phải mang trả lại hạt từ cây của mình "so that the collection keeps growing".',
    ARRAY['PR_MATCHING_INFORMATION']);
INSERT INTO section_questions (id, section_id, question_version_id, sort_order, max_score, group_id) VALUES ('a1800000-0000-4000-8000-064000000005', 'a1800000-0000-4000-8000-062000000001', 'a1800000-0000-4000-8000-068000000002', 5, 1.00, 'a1800000-0000-4000-8000-063000000002');
SELECT pg_temp.v180_question('a1800000-0000-4000-8000-067000000003', 'a1800000-0000-4000-8000-068000000003', '24000000-0000-4000-8000-070000000005', 'MATCHING',
    'a rule that stopped readers from choosing books for themselves',
    '[{"content": "Paragraph A", "optionKey": "A", "sortOrder": 1}, {"content": "Paragraph B", "optionKey": "B", "sortOrder": 2}, {"content": "Paragraph C", "optionKey": "C", "sortOrder": 3}, {"content": "Paragraph D", "optionKey": "D", "sortOrder": 4}, {"content": "Paragraph E", "optionKey": "E", "sortOrder": 5}, {"content": "Paragraph F", "optionKey": "F", "sortOrder": 6}, {"content": "Paragraph G", "optionKey": "G", "sortOrder": 7}]'::jsonb,
    '{"type": "CHOICE", "correct": "B"}'::jsonb,
    'Đoạn B: người đọc không được tự lấy sách trên kệ mà phải nhờ thủ thư lấy giúp.',
    ARRAY['PR_MATCHING_INFORMATION']);
INSERT INTO section_questions (id, section_id, question_version_id, sort_order, max_score, group_id) VALUES ('a1800000-0000-4000-8000-064000000006', 'a1800000-0000-4000-8000-062000000001', 'a1800000-0000-4000-8000-068000000003', 6, 1.00, 'a1800000-0000-4000-8000-063000000002');
SELECT pg_temp.v180_question('a1800000-0000-4000-8000-067000000004', 'a1800000-0000-4000-8000-068000000004', '24000000-0000-4000-8000-070000000005', 'MATCHING',
    'a reason why some young people cannot study at home',
    '[{"content": "Paragraph A", "optionKey": "A", "sortOrder": 1}, {"content": "Paragraph B", "optionKey": "B", "sortOrder": 2}, {"content": "Paragraph C", "optionKey": "C", "sortOrder": 3}, {"content": "Paragraph D", "optionKey": "D", "sortOrder": 4}, {"content": "Paragraph E", "optionKey": "E", "sortOrder": 5}, {"content": "Paragraph F", "optionKey": "F", "sortOrder": 6}, {"content": "Paragraph G", "optionKey": "G", "sortOrder": 7}]'::jsonb,
    '{"type": "CHOICE", "correct": "D", "distractors": {"F": "WRONG_PARAGRAPH"}}'::jsonb,
    'Đoạn D: nhiều thiếu niên sống trong căn hộ nhỏ "and have no desk of their own at home".',
    ARRAY['PR_MATCHING_INFORMATION']);
INSERT INTO section_questions (id, section_id, question_version_id, sort_order, max_score, group_id) VALUES ('a1800000-0000-4000-8000-064000000007', 'a1800000-0000-4000-8000-062000000001', 'a1800000-0000-4000-8000-068000000004', 7, 1.00, 'a1800000-0000-4000-8000-063000000002');
SELECT pg_temp.v180_question('a1800000-0000-4000-8000-067000000005', 'a1800000-0000-4000-8000-068000000005', '24000000-0000-4000-8000-070000000005', 'MATCHING',
    'an example of a library designed as a public meeting place',
    '[{"content": "Paragraph A", "optionKey": "A", "sortOrder": 1}, {"content": "Paragraph B", "optionKey": "B", "sortOrder": 2}, {"content": "Paragraph C", "optionKey": "C", "sortOrder": 3}, {"content": "Paragraph D", "optionKey": "D", "sortOrder": 4}, {"content": "Paragraph E", "optionKey": "E", "sortOrder": 5}, {"content": "Paragraph F", "optionKey": "F", "sortOrder": 6}, {"content": "Paragraph G", "optionKey": "G", "sortOrder": 7}]'::jsonb,
    '{"type": "CHOICE", "correct": "G"}'::jsonb,
    'Đoạn G: thư viện Oodi được thiết kế như "a living room for the whole city".',
    ARRAY['PR_MATCHING_INFORMATION']);
INSERT INTO section_questions (id, section_id, question_version_id, sort_order, max_score, group_id) VALUES ('a1800000-0000-4000-8000-064000000008', 'a1800000-0000-4000-8000-062000000001', 'a1800000-0000-4000-8000-068000000005', 8, 1.00, 'a1800000-0000-4000-8000-063000000002');
SELECT pg_temp.v180_question('a1800000-0000-4000-8000-067000000006', 'a1800000-0000-4000-8000-068000000006', '24000000-0000-4000-8000-070000000005', 'MATCHING',
    'help with technology for one particular age group',
    '[{"content": "Paragraph A", "optionKey": "A", "sortOrder": 1}, {"content": "Paragraph B", "optionKey": "B", "sortOrder": 2}, {"content": "Paragraph C", "optionKey": "C", "sortOrder": 3}, {"content": "Paragraph D", "optionKey": "D", "sortOrder": 4}, {"content": "Paragraph E", "optionKey": "E", "sortOrder": 5}, {"content": "Paragraph F", "optionKey": "F", "sortOrder": 6}, {"content": "Paragraph G", "optionKey": "G", "sortOrder": 7}]'::jsonb,
    '{"type": "CHOICE", "correct": "F", "distractors": {"D": "WRONG_PARAGRAPH"}}'::jsonb,
    'Đoạn F: các buổi học hằng tuần giúp người lớn tuổi dùng điện thoại thông minh và gọi video.',
    ARRAY['PR_MATCHING_INFORMATION']);
INSERT INTO section_questions (id, section_id, question_version_id, sort_order, max_score, group_id) VALUES ('a1800000-0000-4000-8000-064000000009', 'a1800000-0000-4000-8000-062000000001', 'a1800000-0000-4000-8000-068000000006', 9, 1.00, 'a1800000-0000-4000-8000-063000000002');
SELECT pg_temp.v180_question('a1800000-0000-4000-8000-067000000007', 'a1800000-0000-4000-8000-068000000007', '24000000-0000-4000-8000-070000000005', 'MATCHING',
    'the law that allowed free libraries to be opened',
    '[{"content": "Paragraph A", "optionKey": "A", "sortOrder": 1}, {"content": "Paragraph B", "optionKey": "B", "sortOrder": 2}, {"content": "Paragraph C", "optionKey": "C", "sortOrder": 3}, {"content": "Paragraph D", "optionKey": "D", "sortOrder": 4}, {"content": "Paragraph E", "optionKey": "E", "sortOrder": 5}, {"content": "Paragraph F", "optionKey": "F", "sortOrder": 6}, {"content": "Paragraph G", "optionKey": "G", "sortOrder": 7}]'::jsonb,
    '{"type": "CHOICE", "correct": "A"}'::jsonb,
    'Đoạn A: "The Public Libraries Act of 1850" cho phép hội đồng thành phố mở thư viện miễn phí.',
    ARRAY['PR_MATCHING_INFORMATION']);
INSERT INTO section_questions (id, section_id, question_version_id, sort_order, max_score, group_id) VALUES ('a1800000-0000-4000-8000-064000000010', 'a1800000-0000-4000-8000-062000000001', 'a1800000-0000-4000-8000-068000000007', 10, 1.00, 'a1800000-0000-4000-8000-063000000002');

-- X9: passage of about 627 words, ten questions.
SELECT pg_temp.v180_version('X9', '27000000-0000-4000-8000-090000000013', '27000000-0000-4000-8000-0a0000000013', 'a1800000-0000-4000-8000-071000000001', 'a1800000-0000-4000-8000-072000000001', 'a1800000-0000-4000-8000-075000000001', 'a1800000-0000-4000-8000-076000000001',
    'A. Street food has a long history. In ancient Rome, many city flats had no kitchen, so residents bought hot meals from street sellers. In the ruins of Pompeii, archaeologists have found the remains of more than one hundred and fifty small food counters, some still containing traces of duck, snails and fish. Food was often sold through a window or from a counter facing the street, so that customers could eat as they walked. In medieval London, too, sellers of hot pies and roasted meat were a familiar sight on the busiest streets.

B. Today, street food is a major source of income. In Bangkok alone, tens of thousands of vendors sell food on the pavements. For many families a single stall provides the main income, and very little money is needed to start one: a cart, a gas burner and a few pots may be enough. Many vendors work very long hours, starting before dawn to buy fresh ingredients at the market, and the money they earn often pays for their children''s education. In many Asian and African cities, women make up a large share of the vendors.

C. Food safety is a common concern. Some cities now train vendors in hygiene and inspect stalls regularly. In Singapore, each stall must display a letter grade from A to D, so that customers can see at once how clean it is. In other cities, vendors have been given gloves, covered containers and simple hand-washing stations. Clean water is often the biggest challenge, because many vendors have no tap nearby and have to carry water from elsewhere.

D. Tourists are increasingly drawn to street food. Guided food walks have become one of the most popular activities for visitors to Asian cities. Television programmes and social media have even made some vendors famous: in 2016 a small stall in Singapore selling chicken and rice became the first street stall in the world to receive a Michelin star. Some cities now publish maps of their best stalls, and a few vendors have opened restaurants of their own after becoming well known.

E. In some places, however, street food is under threat. In 2017 the authorities in Bangkok announced that vendors would be removed from several major roads in order to clear the pavements for pedestrians. Although the plan was later softened, thousands of sellers were forced to move to quieter streets, and many reported that their income fell sharply. Similar campaigns to clear pavements have taken place in Jakarta, Delhi and Ho Chi Minh City, often leading to conflict between vendors and the police. Officials usually argue that stalls block the way for pedestrians and leave rubbish behind.

F. Supporters argue that street food benefits the whole city. It provides cheap, filling meals for office workers, students and labourers who have little time or money for lunch. In addition, the lights and crowds around the stalls keep streets busy in the evenings, which makes them feel safer for everyone. Street food also keeps traditional recipes alive, since many dishes are cooked in exactly the same way as they were by the vendors'' parents and grandparents.

G. Several cities have tried to find a middle way by building covered markets, often called hawker centres, where vendors rent permanent stalls with running water and electricity. Singapore moved almost all of its street sellers into such centres during the 1970s and 1980s, and in 2020 its hawker culture was added to UNESCO''s list of the world''s cultural heritage. Critics, however, say that the centres can feel less lively than the streets, and that rents have risen in recent years, forcing some older vendors to retire. Many younger people are also unwilling to take over their parents'' stalls, preferring jobs with shorter hours.',
    NULL, NULL);
INSERT INTO section_question_groups (id, section_id, sort_order, format_code, instructions) VALUES ('a1800000-0000-4000-8000-073000000001', 'a1800000-0000-4000-8000-072000000001', 1, 'MATCHING_INFORMATION', 'Questions 1-3
Look at paragraphs A-D. Which paragraph contains the following information? You may use any letter more than once.
Xét các đoạn A-D: thông tin sau nằm ở đoạn nào? Có thể dùng một chữ cái nhiều lần.');
INSERT INTO section_question_groups (id, section_id, sort_order, format_code, instructions) VALUES ('a1800000-0000-4000-8000-073000000002', 'a1800000-0000-4000-8000-072000000001', 2, 'MATCHING_INFORMATION', 'Questions 4-10
The passage has seven paragraphs, A-G. Which paragraph contains the following information? You may use any letter more than once.
Thông tin sau nằm ở đoạn nào (A-G)? Có thể dùng một chữ cái nhiều lần.');
INSERT INTO section_questions (id, section_id, question_version_id, sort_order, max_score, group_id) VALUES ('a1800000-0000-4000-8000-074000000001', 'a1800000-0000-4000-8000-072000000001', '27000000-0000-4000-8000-070000000038', 1, 1.00, 'a1800000-0000-4000-8000-073000000001');
INSERT INTO section_questions (id, section_id, question_version_id, sort_order, max_score, group_id) VALUES ('a1800000-0000-4000-8000-074000000002', 'a1800000-0000-4000-8000-072000000001', '27000000-0000-4000-8000-070000000039', 2, 1.00, 'a1800000-0000-4000-8000-073000000001');
INSERT INTO section_questions (id, section_id, question_version_id, sort_order, max_score, group_id) VALUES ('a1800000-0000-4000-8000-074000000003', 'a1800000-0000-4000-8000-072000000001', '27000000-0000-4000-8000-070000000040', 3, 1.00, 'a1800000-0000-4000-8000-073000000001');
SELECT pg_temp.v180_question('a1800000-0000-4000-8000-077000000001', 'a1800000-0000-4000-8000-078000000001', '27000000-0000-4000-8000-070000000038', 'MATCHING',
    'a government decision that reduced vendors'' earnings',
    '[{"content": "Paragraph A", "optionKey": "A", "sortOrder": 1}, {"content": "Paragraph B", "optionKey": "B", "sortOrder": 2}, {"content": "Paragraph C", "optionKey": "C", "sortOrder": 3}, {"content": "Paragraph D", "optionKey": "D", "sortOrder": 4}, {"content": "Paragraph E", "optionKey": "E", "sortOrder": 5}, {"content": "Paragraph F", "optionKey": "F", "sortOrder": 6}, {"content": "Paragraph G", "optionKey": "G", "sortOrder": 7}]'::jsonb,
    '{"type": "CHOICE", "correct": "E"}'::jsonb,
    'Đoạn E: chính quyền Bangkok dời người bán khỏi các đường lớn và nhiều người "reported that their income fell sharply".',
    ARRAY['PR_MATCHING_INFORMATION']);
INSERT INTO section_questions (id, section_id, question_version_id, sort_order, max_score, group_id) VALUES ('a1800000-0000-4000-8000-074000000004', 'a1800000-0000-4000-8000-072000000001', 'a1800000-0000-4000-8000-078000000001', 4, 1.00, 'a1800000-0000-4000-8000-073000000002');
SELECT pg_temp.v180_question('a1800000-0000-4000-8000-077000000002', 'a1800000-0000-4000-8000-078000000002', '27000000-0000-4000-8000-070000000038', 'MATCHING',
    'evidence from the ancient world of where food was sold',
    '[{"content": "Paragraph A", "optionKey": "A", "sortOrder": 1}, {"content": "Paragraph B", "optionKey": "B", "sortOrder": 2}, {"content": "Paragraph C", "optionKey": "C", "sortOrder": 3}, {"content": "Paragraph D", "optionKey": "D", "sortOrder": 4}, {"content": "Paragraph E", "optionKey": "E", "sortOrder": 5}, {"content": "Paragraph F", "optionKey": "F", "sortOrder": 6}, {"content": "Paragraph G", "optionKey": "G", "sortOrder": 7}]'::jsonb,
    '{"type": "CHOICE", "correct": "A"}'::jsonb,
    'Đoạn A: ở Pompeii các nhà khảo cổ tìm thấy hơn một trăm năm mươi quầy bán đồ ăn.',
    ARRAY['PR_MATCHING_INFORMATION']);
INSERT INTO section_questions (id, section_id, question_version_id, sort_order, max_score, group_id) VALUES ('a1800000-0000-4000-8000-074000000005', 'a1800000-0000-4000-8000-072000000001', 'a1800000-0000-4000-8000-078000000002', 5, 1.00, 'a1800000-0000-4000-8000-073000000002');
SELECT pg_temp.v180_question('a1800000-0000-4000-8000-077000000003', 'a1800000-0000-4000-8000-078000000003', '27000000-0000-4000-8000-070000000038', 'MATCHING',
    'a system that shows customers how clean a stall is',
    '[{"content": "Paragraph A", "optionKey": "A", "sortOrder": 1}, {"content": "Paragraph B", "optionKey": "B", "sortOrder": 2}, {"content": "Paragraph C", "optionKey": "C", "sortOrder": 3}, {"content": "Paragraph D", "optionKey": "D", "sortOrder": 4}, {"content": "Paragraph E", "optionKey": "E", "sortOrder": 5}, {"content": "Paragraph F", "optionKey": "F", "sortOrder": 6}, {"content": "Paragraph G", "optionKey": "G", "sortOrder": 7}]'::jsonb,
    '{"type": "CHOICE", "correct": "C"}'::jsonb,
    'Đoạn C: ở Singapore mỗi quầy phải treo điểm xếp loại từ A đến D để khách thấy ngay quầy sạch đến đâu.',
    ARRAY['PR_MATCHING_INFORMATION']);
INSERT INTO section_questions (id, section_id, question_version_id, sort_order, max_score, group_id) VALUES ('a1800000-0000-4000-8000-074000000006', 'a1800000-0000-4000-8000-072000000001', 'a1800000-0000-4000-8000-078000000003', 6, 1.00, 'a1800000-0000-4000-8000-073000000002');
SELECT pg_temp.v180_question('a1800000-0000-4000-8000-077000000004', 'a1800000-0000-4000-8000-078000000004', '27000000-0000-4000-8000-070000000038', 'MATCHING',
    'the low cost of starting a food business',
    '[{"content": "Paragraph A", "optionKey": "A", "sortOrder": 1}, {"content": "Paragraph B", "optionKey": "B", "sortOrder": 2}, {"content": "Paragraph C", "optionKey": "C", "sortOrder": 3}, {"content": "Paragraph D", "optionKey": "D", "sortOrder": 4}, {"content": "Paragraph E", "optionKey": "E", "sortOrder": 5}, {"content": "Paragraph F", "optionKey": "F", "sortOrder": 6}, {"content": "Paragraph G", "optionKey": "G", "sortOrder": 7}]'::jsonb,
    '{"type": "CHOICE", "correct": "B"}'::jsonb,
    'Đoạn B: "very little money is needed to start one": một xe đẩy, bếp ga và vài cái nồi là đủ.',
    ARRAY['PR_MATCHING_INFORMATION']);
INSERT INTO section_questions (id, section_id, question_version_id, sort_order, max_score, group_id) VALUES ('a1800000-0000-4000-8000-074000000007', 'a1800000-0000-4000-8000-072000000001', 'a1800000-0000-4000-8000-078000000004', 7, 1.00, 'a1800000-0000-4000-8000-073000000002');
SELECT pg_temp.v180_question('a1800000-0000-4000-8000-077000000005', 'a1800000-0000-4000-8000-078000000005', '27000000-0000-4000-8000-070000000038', 'MATCHING',
    'a place where vendors have access to basic services',
    '[{"content": "Paragraph A", "optionKey": "A", "sortOrder": 1}, {"content": "Paragraph B", "optionKey": "B", "sortOrder": 2}, {"content": "Paragraph C", "optionKey": "C", "sortOrder": 3}, {"content": "Paragraph D", "optionKey": "D", "sortOrder": 4}, {"content": "Paragraph E", "optionKey": "E", "sortOrder": 5}, {"content": "Paragraph F", "optionKey": "F", "sortOrder": 6}, {"content": "Paragraph G", "optionKey": "G", "sortOrder": 7}]'::jsonb,
    '{"type": "CHOICE", "correct": "G", "distractors": {"C": "KEYWORD_MATCH_ONLY"}}'::jsonb,
    'Đoạn G: hawker centres cho người bán thuê quầy cố định "with running water and electricity".',
    ARRAY['PR_MATCHING_INFORMATION']);
INSERT INTO section_questions (id, section_id, question_version_id, sort_order, max_score, group_id) VALUES ('a1800000-0000-4000-8000-074000000008', 'a1800000-0000-4000-8000-072000000001', 'a1800000-0000-4000-8000-078000000005', 8, 1.00, 'a1800000-0000-4000-8000-073000000002');
SELECT pg_temp.v180_question('a1800000-0000-4000-8000-077000000006', 'a1800000-0000-4000-8000-078000000006', '27000000-0000-4000-8000-070000000038', 'MATCHING',
    'the claim that food stalls make streets safer',
    '[{"content": "Paragraph A", "optionKey": "A", "sortOrder": 1}, {"content": "Paragraph B", "optionKey": "B", "sortOrder": 2}, {"content": "Paragraph C", "optionKey": "C", "sortOrder": 3}, {"content": "Paragraph D", "optionKey": "D", "sortOrder": 4}, {"content": "Paragraph E", "optionKey": "E", "sortOrder": 5}, {"content": "Paragraph F", "optionKey": "F", "sortOrder": 6}, {"content": "Paragraph G", "optionKey": "G", "sortOrder": 7}]'::jsonb,
    '{"type": "CHOICE", "correct": "F"}'::jsonb,
    'Đoạn F: ánh đèn và đám đông quanh quầy giữ cho phố đông người buổi tối "which makes them feel safer".',
    ARRAY['PR_MATCHING_INFORMATION']);
INSERT INTO section_questions (id, section_id, question_version_id, sort_order, max_score, group_id) VALUES ('a1800000-0000-4000-8000-074000000009', 'a1800000-0000-4000-8000-072000000001', 'a1800000-0000-4000-8000-078000000006', 9, 1.00, 'a1800000-0000-4000-8000-073000000002');
SELECT pg_temp.v180_question('a1800000-0000-4000-8000-077000000007', 'a1800000-0000-4000-8000-078000000007', '27000000-0000-4000-8000-070000000038', 'MATCHING',
    'an award given to a single seller',
    '[{"content": "Paragraph A", "optionKey": "A", "sortOrder": 1}, {"content": "Paragraph B", "optionKey": "B", "sortOrder": 2}, {"content": "Paragraph C", "optionKey": "C", "sortOrder": 3}, {"content": "Paragraph D", "optionKey": "D", "sortOrder": 4}, {"content": "Paragraph E", "optionKey": "E", "sortOrder": 5}, {"content": "Paragraph F", "optionKey": "F", "sortOrder": 6}, {"content": "Paragraph G", "optionKey": "G", "sortOrder": 7}]'::jsonb,
    '{"type": "CHOICE", "correct": "D", "distractors": {"G": "WRONG_PARAGRAPH"}}'::jsonb,
    'Đoạn D: năm 2016 một quầy cơm gà ở Singapore được trao sao Michelin. Đoạn G nói về cả nền văn hóa hàng rong, không phải một người bán.',
    ARRAY['PR_MATCHING_INFORMATION']);
INSERT INTO section_questions (id, section_id, question_version_id, sort_order, max_score, group_id) VALUES ('a1800000-0000-4000-8000-074000000010', 'a1800000-0000-4000-8000-072000000001', 'a1800000-0000-4000-8000-078000000007', 10, 1.00, 'a1800000-0000-4000-8000-073000000002');

-- X10: passage of about 623 words, ten questions.
SELECT pg_temp.v180_version('X10', '27000000-0000-4000-8000-090000000014', '27000000-0000-4000-8000-0a0000000014', 'a1800000-0000-4000-8000-081000000001', 'a1800000-0000-4000-8000-082000000001', 'a1800000-0000-4000-8000-085000000001', 'a1800000-0000-4000-8000-086000000001',
    'Glass is made by heating sand to about 1,700 degrees Celsius. To lower this temperature, makers add soda ash, which saves a great deal of fuel. The liquid glass is then shaped by blowing air into it through a long metal pipe. Finally, it is cooled slowly in a special oven so that it does not crack.

This basic method has changed surprisingly little in two thousand years. Glassblowing was probably invented in the eastern Mediterranean in the first century BC, and it quickly spread across the Roman Empire. Before then, glass objects were made by pouring the hot liquid into moulds, which was slow work, and glass was a luxury that only the rich could afford. Blowing made it possible to produce cups and bottles quickly and cheaply, and for the first time glass became part of everyday life. The Romans also learned to make the first clear glass, and by the first century AD glass windows had appeared in some of the wealthiest homes in Rome. Later, in the Middle Ages, Venice became the most famous centre of glassmaking in Europe, and its glassmakers were forbidden to leave the city in case they shared their secrets. Their mirrors and decorated glasses were sold to wealthy customers across Europe.

However, glass made only from sand and soda ash slowly dissolves in water. To prevent this, makers also add a small amount of limestone, which makes the finished glass harder and more stable. Other substances are added to change its colour: iron gives a green tint, cobalt produces a deep blue, and tiny amounts of gold were once used to create a rich red. Lead was later added to produce crystal glass, which is heavier and sparkles more brightly when it is cut. Glassmakers often kept their recipes for colours secret and passed them only to their own children.

The windows in most modern buildings are made by a quite different method, developed in Britain in the 1950s by Alastair Pilkington. In this method, known as the float process, the liquid glass is poured onto a bath of melted tin. Because the glass floats on the perfectly flat surface of the metal, it spreads out into a smooth sheet of even thickness that needs no polishing. Before this invention, window glass had to be ground and polished by machines, which was expensive and wasted a large amount of material. Pilkington spent seven years and a large amount of money developing the process before it worked reliably, but today almost all flat glass in the world is made in this way.

Glass can be recycled again and again without losing its quality. Broken glass, known as cullet, melts at a lower temperature than the raw materials, so adding it to the furnace reduces energy use and the amount of sand that has to be dug from the ground. In some European countries, more than 90% of glass bottles are now collected for recycling. Different colours of glass are usually collected separately, because a small amount of coloured glass can spoil a batch of clear glass. Glass that is thrown away does not break down for thousands of years, so recycling also keeps it out of landfill sites. Some recycled glass is also crushed and used in road surfaces or in filters for cleaning water.

Despite its long history, glass is still being developed. Scientists have produced glass that cleans itself when it rains, glass that darkens in bright sunlight, and glass so thin that it can be bent, which is used in the screens of folding phones. Researchers are also developing windows that produce electricity from sunlight. Others are testing glass that is strong enough to replace some of the steel used in buildings.',
    NULL, NULL);
INSERT INTO section_question_groups (id, section_id, sort_order, format_code, instructions) VALUES ('a1800000-0000-4000-8000-083000000001', 'a1800000-0000-4000-8000-082000000001', 1, 'SENTENCE_COMPLETION', 'Questions 1-3
Complete the sentences below. Choose ONE WORD ONLY from the passage for each answer.
Điền vào chỗ trống, dùng đúng một từ lấy từ bài đọc.');
INSERT INTO section_question_groups (id, section_id, sort_order, format_code, instructions) VALUES ('a1800000-0000-4000-8000-083000000002', 'a1800000-0000-4000-8000-082000000001', 2, 'SUMMARY_COMPLETION', 'Questions 4-7
Complete the summary below. Choose ONE WORD ONLY from the passage for each answer.
Điền vào chỗ trống, dùng đúng một từ lấy từ bài đọc.');
INSERT INTO section_question_groups (id, section_id, sort_order, format_code, instructions) VALUES ('a1800000-0000-4000-8000-083000000003', 'a1800000-0000-4000-8000-082000000001', 3, 'MATCHING', 'Questions 8-10
Complete each sentence with the correct ending, A-F.
Nối mỗi đầu câu với phần kết đúng (A-F); có những phần kết không dùng tới.');
INSERT INTO section_questions (id, section_id, question_version_id, sort_order, max_score, group_id) VALUES ('a1800000-0000-4000-8000-084000000001', 'a1800000-0000-4000-8000-082000000001', '27000000-0000-4000-8000-070000000041', 1, 1.00, 'a1800000-0000-4000-8000-083000000001');
INSERT INTO section_questions (id, section_id, question_version_id, sort_order, max_score, group_id) VALUES ('a1800000-0000-4000-8000-084000000002', 'a1800000-0000-4000-8000-082000000001', '27000000-0000-4000-8000-070000000042', 2, 1.00, 'a1800000-0000-4000-8000-083000000001');
INSERT INTO section_questions (id, section_id, question_version_id, sort_order, max_score, group_id) VALUES ('a1800000-0000-4000-8000-084000000003', 'a1800000-0000-4000-8000-082000000001', '27000000-0000-4000-8000-070000000043', 3, 1.00, 'a1800000-0000-4000-8000-083000000001');
SELECT pg_temp.v180_question('a1800000-0000-4000-8000-087000000001', 'a1800000-0000-4000-8000-088000000001', '27000000-0000-4000-8000-070000000041', 'FILL_IN_BLANK',
    'Summary: Before glassblowing was invented, glass objects were made by pouring the hot liquid into ______.',
    NULL,
    '{"type": "FILL", "accepted": ["moulds", "molds"], "maxWords": 1}'::jsonb,
    'Đoạn 2: "glass objects were made by pouring the hot liquid into moulds".',
    ARRAY['PR_SENTENCE_COMPLETION']);
INSERT INTO section_questions (id, section_id, question_version_id, sort_order, max_score, group_id) VALUES ('a1800000-0000-4000-8000-084000000004', 'a1800000-0000-4000-8000-082000000001', 'a1800000-0000-4000-8000-088000000001', 4, 1.00, 'a1800000-0000-4000-8000-083000000002');
SELECT pg_temp.v180_question('a1800000-0000-4000-8000-087000000002', 'a1800000-0000-4000-8000-088000000002', '27000000-0000-4000-8000-070000000041', 'FILL_IN_BLANK',
    'Summary: Limestone is added to make the finished glass harder and more ______.',
    NULL,
    '{"type": "FILL", "accepted": ["stable"], "maxWords": 1}'::jsonb,
    'Đoạn 3: đá vôi "makes the finished glass harder and more stable".',
    ARRAY['PR_SENTENCE_COMPLETION']);
INSERT INTO section_questions (id, section_id, question_version_id, sort_order, max_score, group_id) VALUES ('a1800000-0000-4000-8000-084000000005', 'a1800000-0000-4000-8000-082000000001', 'a1800000-0000-4000-8000-088000000002', 5, 1.00, 'a1800000-0000-4000-8000-083000000002');
SELECT pg_temp.v180_question('a1800000-0000-4000-8000-087000000003', 'a1800000-0000-4000-8000-088000000003', '27000000-0000-4000-8000-070000000041', 'FILL_IN_BLANK',
    'Summary: In the float process, the liquid glass is poured onto a bath of melted ______.',
    NULL,
    '{"type": "FILL", "accepted": ["tin"], "maxWords": 1}'::jsonb,
    'Đoạn 4: "the liquid glass is poured onto a bath of melted tin".',
    ARRAY['PR_SENTENCE_COMPLETION']);
INSERT INTO section_questions (id, section_id, question_version_id, sort_order, max_score, group_id) VALUES ('a1800000-0000-4000-8000-084000000006', 'a1800000-0000-4000-8000-082000000001', 'a1800000-0000-4000-8000-088000000003', 6, 1.00, 'a1800000-0000-4000-8000-083000000002');
SELECT pg_temp.v180_question('a1800000-0000-4000-8000-087000000004', 'a1800000-0000-4000-8000-088000000004', '27000000-0000-4000-8000-070000000041', 'FILL_IN_BLANK',
    'Summary: Broken glass, which is called ______, melts at a lower temperature than the raw materials.',
    NULL,
    '{"type": "FILL", "accepted": ["cullet"], "maxWords": 1}'::jsonb,
    'Đoạn 5: "Broken glass, known as cullet, melts at a lower temperature". "Known as" được diễn đạt lại thành "called".',
    ARRAY['PR_SENTENCE_COMPLETION']);
INSERT INTO section_questions (id, section_id, question_version_id, sort_order, max_score, group_id) VALUES ('a1800000-0000-4000-8000-084000000007', 'a1800000-0000-4000-8000-082000000001', 'a1800000-0000-4000-8000-088000000004', 7, 1.00, 'a1800000-0000-4000-8000-083000000002');
SELECT pg_temp.v180_question('a1800000-0000-4000-8000-087000000005', 'a1800000-0000-4000-8000-088000000005', '27000000-0000-4000-8000-070000000041', 'MATCHING',
    'Iron in the mixture',
    '[{"content": "gives the glass a green colour.", "optionKey": "A", "sortOrder": 1}, {"content": "does not need to be polished.", "optionKey": "B", "sortOrder": 2}, {"content": "made glass cheap enough for ordinary people.", "optionKey": "C", "sortOrder": 3}, {"content": "melts at a higher temperature than sand.", "optionKey": "D", "sortOrder": 4}, {"content": "was first used in the screens of folding phones.", "optionKey": "E", "sortOrder": 5}, {"content": "is added to lower the temperature of the furnace.", "optionKey": "F", "sortOrder": 6}]'::jsonb,
    '{"type": "CHOICE", "correct": "A"}'::jsonb,
    'Đoạn 3: "iron gives a green tint" (sắc xanh lá).',
    ARRAY['PR_SENTENCE_COMPLETION']);
INSERT INTO section_questions (id, section_id, question_version_id, sort_order, max_score, group_id) VALUES ('a1800000-0000-4000-8000-084000000008', 'a1800000-0000-4000-8000-082000000001', 'a1800000-0000-4000-8000-088000000005', 8, 1.00, 'a1800000-0000-4000-8000-083000000003');
SELECT pg_temp.v180_question('a1800000-0000-4000-8000-087000000006', 'a1800000-0000-4000-8000-088000000006', '27000000-0000-4000-8000-070000000041', 'MATCHING',
    'Glass made by the float process',
    '[{"content": "gives the glass a green colour.", "optionKey": "A", "sortOrder": 1}, {"content": "does not need to be polished.", "optionKey": "B", "sortOrder": 2}, {"content": "made glass cheap enough for ordinary people.", "optionKey": "C", "sortOrder": 3}, {"content": "melts at a higher temperature than sand.", "optionKey": "D", "sortOrder": 4}, {"content": "was first used in the screens of folding phones.", "optionKey": "E", "sortOrder": 5}, {"content": "is added to lower the temperature of the furnace.", "optionKey": "F", "sortOrder": 6}]'::jsonb,
    '{"type": "CHOICE", "correct": "B"}'::jsonb,
    'Đoạn 4: kính nổi trên thiếc tạo tấm phẳng đều "that needs no polishing".',
    ARRAY['PR_SENTENCE_COMPLETION']);
INSERT INTO section_questions (id, section_id, question_version_id, sort_order, max_score, group_id) VALUES ('a1800000-0000-4000-8000-084000000009', 'a1800000-0000-4000-8000-082000000001', 'a1800000-0000-4000-8000-088000000006', 9, 1.00, 'a1800000-0000-4000-8000-083000000003');
SELECT pg_temp.v180_question('a1800000-0000-4000-8000-087000000007', 'a1800000-0000-4000-8000-088000000007', '27000000-0000-4000-8000-070000000041', 'MATCHING',
    'The invention of glassblowing',
    '[{"content": "gives the glass a green colour.", "optionKey": "A", "sortOrder": 1}, {"content": "does not need to be polished.", "optionKey": "B", "sortOrder": 2}, {"content": "made glass cheap enough for ordinary people.", "optionKey": "C", "sortOrder": 3}, {"content": "melts at a higher temperature than sand.", "optionKey": "D", "sortOrder": 4}, {"content": "was first used in the screens of folding phones.", "optionKey": "E", "sortOrder": 5}, {"content": "is added to lower the temperature of the furnace.", "optionKey": "F", "sortOrder": 6}]'::jsonb,
    '{"type": "CHOICE", "correct": "C", "distractors": {"F": "KEYWORD_MATCH_ONLY"}}'::jsonb,
    'Đoạn 2: thổi thủy tinh giúp làm cốc, chai nhanh và rẻ, nên lần đầu tiên thủy tinh đi vào đời sống hằng ngày.',
    ARRAY['PR_SENTENCE_COMPLETION']);
INSERT INTO section_questions (id, section_id, question_version_id, sort_order, max_score, group_id) VALUES ('a1800000-0000-4000-8000-084000000010', 'a1800000-0000-4000-8000-082000000001', 'a1800000-0000-4000-8000-088000000007', 10, 1.00, 'a1800000-0000-4000-8000-083000000003');

-- X7: passage of about 601 words, ten questions.
SELECT pg_temp.v180_version('X7', '24000000-0000-4000-8000-090000000002', '24000000-0000-4000-8000-0a0000000002', 'a1800000-0000-4000-8000-091000000001', 'a1800000-0000-4000-8000-092000000001', 'a1800000-0000-4000-8000-095000000001', 'a1800000-0000-4000-8000-096000000001',
    'Honeybees communicate the location of food through a movement known as the waggle dance. The angle of the dance shows the direction of the food relative to the sun, while its duration indicates the distance. Researchers have found that bees which have never seen a dance can still learn the route, but they take roughly twice as long to find the food. A single colony may contain tens of thousands of bees, but only a small proportion of them, the foragers, leave the hive to collect food.

The dance was first explained by the Austrian scientist Karl von Frisch, who spent more than twenty years watching bees in hives with glass walls. He trained bees to visit dishes of sugar water placed at different distances from the hive, and then recorded how the dances changed. In 1973 he shared the Nobel Prize for this work. At first, however, many scientists were doubtful, because they found it hard to believe that an insect could pass on such precise information. Some critics argued that the bees simply followed the smell of the food rather than the dance, and the debate continued for several decades.

The dance takes place on the vertical surface of the honeycomb, inside the dark hive. A returning forager runs in a straight line while shaking her body from side to side, then circles back to her starting point and repeats the run, sometimes dozens of times. Because the comb is vertical, straight up stands for the direction of the sun. A run pointing forty degrees to the right of vertical therefore tells the other bees to fly forty degrees to the right of the sun. The longer each straight run lasts, the further away the food is: a run of about one second means a distance of roughly one kilometre. Other studies have shown that bees adjust the angle of their dance during the day to allow for the movement of the sun across the sky.

Other bees follow the dancer closely and touch her with their antennae. Because the hive is completely dark, they cannot see the dance clearly and must rely mainly on touch and on the vibrations of the dancer''s body. As well as reading her movements, they pick up the smell of the flowers she has visited, which helps them to recognise the right flowers when they arrive. The dancer may also stop to share small samples of nectar.

The dance carries information about quality as well. When a forager has found a particularly rich source of nectar, she dances with more energy and repeats the run more times, so that more helpers are recruited. Poor sources produce short, weak dances or none at all. In this way the colony sends its workers to the best flowers, even though no single bee has compared them. When a source begins to run out, foragers stop dancing for it, and the colony gradually moves its workers to other flowers. Bees that have found water or a possible new home for the colony also dance, using the same code.

For flowers very close to the hive, usually within about fifty metres, bees perform a simpler "round dance", which tells the others that food is nearby but gives no direction. In recent years, researchers have fixed tiny radar tags to the backs of bees in order to follow their flights, and these studies have confirmed that bees really do use the information contained in the dance. Scientists hope that understanding the dance will help farmers to place hives near the crops that most need bees to carry their pollen.',
    NULL, NULL);
INSERT INTO section_question_groups (id, section_id, sort_order, format_code, instructions) VALUES ('a1800000-0000-4000-8000-093000000001', 'a1800000-0000-4000-8000-092000000001', 1, 'SENTENCE_COMPLETION', 'Questions 1-6
Complete the sentences below. Choose ONE WORD ONLY from the passage for each answer.
Điền vào chỗ trống, dùng đúng một từ lấy từ bài đọc.');
INSERT INTO section_question_groups (id, section_id, sort_order, format_code, instructions) VALUES ('a1800000-0000-4000-8000-093000000002', 'a1800000-0000-4000-8000-092000000001', 2, 'SUMMARY_COMPLETION', 'Questions 7-8
Complete the summary below. Choose ONE WORD ONLY from the passage for each answer.
Điền vào chỗ trống, dùng đúng một từ lấy từ bài đọc.');
INSERT INTO section_question_groups (id, section_id, sort_order, format_code, instructions) VALUES ('a1800000-0000-4000-8000-093000000003', 'a1800000-0000-4000-8000-092000000001', 3, 'MATCHING', 'Questions 9-10
Complete each sentence with the correct ending, A-E.
Nối mỗi đầu câu với phần kết đúng (A-E); có những phần kết không dùng tới.');
INSERT INTO section_questions (id, section_id, question_version_id, sort_order, max_score, group_id) VALUES ('a1800000-0000-4000-8000-094000000001', 'a1800000-0000-4000-8000-092000000001', '24000000-0000-4000-8000-070000000008', 1, 1.00, 'a1800000-0000-4000-8000-093000000001');
INSERT INTO section_questions (id, section_id, question_version_id, sort_order, max_score, group_id) VALUES ('a1800000-0000-4000-8000-094000000002', 'a1800000-0000-4000-8000-092000000001', '24000000-0000-4000-8000-070000000009', 2, 1.00, 'a1800000-0000-4000-8000-093000000001');
INSERT INTO section_questions (id, section_id, question_version_id, sort_order, max_score, group_id) VALUES ('a1800000-0000-4000-8000-094000000003', 'a1800000-0000-4000-8000-092000000001', '24000000-0000-4000-8000-070000000010', 3, 1.00, 'a1800000-0000-4000-8000-093000000001');
SELECT pg_temp.v180_question('a1800000-0000-4000-8000-097000000001', 'a1800000-0000-4000-8000-098000000001', '24000000-0000-4000-8000-070000000008', 'FILL_IN_BLANK',
    'Complete with ONE WORD from the passage: Karl von Frisch watched bees in hives that had walls made of ______.',
    NULL,
    '{"type": "FILL", "accepted": ["glass"], "maxWords": 1}'::jsonb,
    'Đoạn 2: "watching bees in hives with glass walls".',
    ARRAY['PR_SENTENCE_COMPLETION']);
INSERT INTO section_questions (id, section_id, question_version_id, sort_order, max_score, group_id) VALUES ('a1800000-0000-4000-8000-094000000004', 'a1800000-0000-4000-8000-092000000001', 'a1800000-0000-4000-8000-098000000001', 4, 1.00, 'a1800000-0000-4000-8000-093000000001');
SELECT pg_temp.v180_question('a1800000-0000-4000-8000-097000000002', 'a1800000-0000-4000-8000-098000000002', '24000000-0000-4000-8000-070000000008', 'FILL_IN_BLANK',
    'Complete with ONE WORD from the passage: Bees that follow the dancer touch her with their ______.',
    NULL,
    '{"type": "FILL", "accepted": ["antennae", "antennas"], "maxWords": 1}'::jsonb,
    'Đoạn 4: "touch her with their antennae".',
    ARRAY['PR_SENTENCE_COMPLETION']);
INSERT INTO section_questions (id, section_id, question_version_id, sort_order, max_score, group_id) VALUES ('a1800000-0000-4000-8000-094000000005', 'a1800000-0000-4000-8000-092000000001', 'a1800000-0000-4000-8000-098000000002', 5, 1.00, 'a1800000-0000-4000-8000-093000000001');
SELECT pg_temp.v180_question('a1800000-0000-4000-8000-097000000003', 'a1800000-0000-4000-8000-098000000003', '24000000-0000-4000-8000-070000000008', 'FILL_IN_BLANK',
    'Complete with ONE WORD from the passage: When food is within about fifty metres of the hive, bees perform a ______ dance.',
    NULL,
    '{"type": "FILL", "accepted": ["round"], "maxWords": 1}'::jsonb,
    'Đoạn cuối: hoa ở gần (khoảng năm mươi mét) thì ong múa "round dance".',
    ARRAY['PR_SENTENCE_COMPLETION']);
INSERT INTO section_questions (id, section_id, question_version_id, sort_order, max_score, group_id) VALUES ('a1800000-0000-4000-8000-094000000006', 'a1800000-0000-4000-8000-092000000001', 'a1800000-0000-4000-8000-098000000003', 6, 1.00, 'a1800000-0000-4000-8000-093000000001');
SELECT pg_temp.v180_question('a1800000-0000-4000-8000-097000000004', 'a1800000-0000-4000-8000-098000000004', '24000000-0000-4000-8000-070000000008', 'FILL_IN_BLANK',
    'Summary: A forager that has found a very rich source of nectar dances with more ______ and repeats the run more often.',
    NULL,
    '{"type": "FILL", "accepted": ["energy"], "maxWords": 1}'::jsonb,
    'Đoạn 5: "she dances with more energy and repeats the run more times".',
    ARRAY['PR_SENTENCE_COMPLETION']);
INSERT INTO section_questions (id, section_id, question_version_id, sort_order, max_score, group_id) VALUES ('a1800000-0000-4000-8000-094000000007', 'a1800000-0000-4000-8000-092000000001', 'a1800000-0000-4000-8000-098000000004', 7, 1.00, 'a1800000-0000-4000-8000-093000000002');
SELECT pg_temp.v180_question('a1800000-0000-4000-8000-097000000005', 'a1800000-0000-4000-8000-098000000005', '24000000-0000-4000-8000-070000000008', 'FILL_IN_BLANK',
    'Summary: Scientists have followed the flights of bees by fixing tiny ______ tags to their backs.',
    NULL,
    '{"type": "FILL", "accepted": ["radar"], "maxWords": 1}'::jsonb,
    'Đoạn cuối: "fixed tiny radar tags to the backs of bees".',
    ARRAY['PR_SENTENCE_COMPLETION']);
INSERT INTO section_questions (id, section_id, question_version_id, sort_order, max_score, group_id) VALUES ('a1800000-0000-4000-8000-094000000008', 'a1800000-0000-4000-8000-092000000001', 'a1800000-0000-4000-8000-098000000005', 8, 1.00, 'a1800000-0000-4000-8000-093000000002');
SELECT pg_temp.v180_question('a1800000-0000-4000-8000-097000000006', 'a1800000-0000-4000-8000-098000000006', '24000000-0000-4000-8000-070000000008', 'MATCHING',
    'The smell that the dancer carries',
    '[{"content": "helps other bees to recognise the correct flowers.", "optionKey": "A", "sortOrder": 1}, {"content": "doubted that an insect could share exact information.", "optionKey": "B", "sortOrder": 2}, {"content": "shows how far away the hive is.", "optionKey": "C", "sortOrder": 3}, {"content": "is performed only by young bees.", "optionKey": "D", "sortOrder": 4}, {"content": "makes the dance last longer.", "optionKey": "E", "sortOrder": 5}]'::jsonb,
    '{"type": "CHOICE", "correct": "A"}'::jsonb,
    'Đoạn 4: mùi hoa trên con ong múa "helps them to recognise the right flowers".',
    ARRAY['PR_SENTENCE_COMPLETION']);
INSERT INTO section_questions (id, section_id, question_version_id, sort_order, max_score, group_id) VALUES ('a1800000-0000-4000-8000-094000000009', 'a1800000-0000-4000-8000-092000000001', 'a1800000-0000-4000-8000-098000000006', 9, 1.00, 'a1800000-0000-4000-8000-093000000003');
SELECT pg_temp.v180_question('a1800000-0000-4000-8000-097000000007', 'a1800000-0000-4000-8000-098000000007', '24000000-0000-4000-8000-070000000008', 'MATCHING',
    'At first, many scientists',
    '[{"content": "helps other bees to recognise the correct flowers.", "optionKey": "A", "sortOrder": 1}, {"content": "doubted that an insect could share exact information.", "optionKey": "B", "sortOrder": 2}, {"content": "shows how far away the hive is.", "optionKey": "C", "sortOrder": 3}, {"content": "is performed only by young bees.", "optionKey": "D", "sortOrder": 4}, {"content": "makes the dance last longer.", "optionKey": "E", "sortOrder": 5}]'::jsonb,
    '{"type": "CHOICE", "correct": "B"}'::jsonb,
    'Đoạn 2: lúc đầu nhiều nhà khoa học nghi ngờ vì khó tin một loài côn trùng truyền được thông tin chính xác như vậy.',
    ARRAY['PR_SENTENCE_COMPLETION']);
INSERT INTO section_questions (id, section_id, question_version_id, sort_order, max_score, group_id) VALUES ('a1800000-0000-4000-8000-094000000010', 'a1800000-0000-4000-8000-092000000001', 'a1800000-0000-4000-8000-098000000007', 10, 1.00, 'a1800000-0000-4000-8000-093000000003');

-- C60-TT-READING: passage of about 623 words, ten questions.
SELECT pg_temp.v180_version('C60-TT-READING', 'c6090000-0000-4000-8000-000000000003', 'c60a0000-0000-4000-8000-000000000003', 'a1800000-0000-4000-8000-101000000001', 'a1800000-0000-4000-8000-102000000001', 'a1800000-0000-4000-8000-105000000001', 'a1800000-0000-4000-8000-106000000001',
    'The changing library

A. Twenty years ago many experts predicted that the internet would make public libraries unnecessary. Instead, visits in many towns have stayed steady, although the reasons people come have changed. In some places the number of visitors has even risen, particularly among families with young children and people over the age of sixty-five. In one national survey, more than half of adults said they had visited a library in the previous year.

B. Fewer visitors now borrow printed books. Instead, they use free computers, attend language classes or simply find a quiet place to study. For people without fast internet at home, the library is often the only place to apply for jobs online. Many also come for company: for an elderly person who lives alone, a weekly reading group may be the main social contact of the week. Students also use libraries to print documents and to borrow laptops for a few hours. Parents bring babies and toddlers to weekly song and story sessions, which are often fully booked.

C. Libraries have had to adapt. Some have replaced shelves with study rooms, and many now lend tools, musical instruments and even cooking equipment. Opening hours have also changed in many places, with longer hours at weekends, when families are free. Librarians say their main job is no longer looking after books but helping people find reliable information.

D. These changes have not been cheap. Computers must be replaced every few years, and staff need training in new skills. At the same time, many local governments have reduced library budgets, so managers have had to look for other sources of money. Some libraries rent out meeting rooms to local businesses, while others run cafés or apply for grants from charities. In a few towns, libraries now share their buildings with health centres or council offices, which helps to reduce the cost of heating and repairs. Volunteers now help to run many smaller branches, although librarians warn that they cannot replace trained staff.

E. Technology has also changed the way books themselves are borrowed. In most libraries, members can now download e-books and audiobooks to their phones without visiting the building at all. Self-service machines allow people to return books at any time, and in some towns a single member of staff can now look after a branch that is open for twelve hours a day. Users can also reserve books online and collect them from a locker at a time that suits them, and some libraries lend e-readers to older members who are unfamiliar with the technology.

F. Not everyone welcomes these developments. Some regular users complain that libraries have become noisy, and that space once used for books has been given to activities that have little to do with reading. Writers'' organisations also worry that cuts to book budgets mean fewer new titles reach the shelves. Others argue that, if libraries try to do everything, they may end up doing nothing particularly well. Some staff also say that they were trained to manage book collections, not to give advice on computers.

G. Most librarians, however, see the changes as a return to the library''s original purpose. The first public libraries were created to give ordinary people access to knowledge they could not otherwise afford. In the nineteenth century, many factory workers had no books at home, and the library was the only place where they could read. In the twenty-first century, that knowledge is as likely to be found on a screen as in a book, and the library''s task is to make sure that nobody is left behind. Despite all the changes, librarians also point out that printed books are still borrowed in their millions every year.',
    NULL, NULL);
INSERT INTO section_question_groups (id, section_id, sort_order, format_code, instructions) VALUES ('a1800000-0000-4000-8000-103000000001', 'a1800000-0000-4000-8000-102000000001', 1, 'MULTIPLE_CHOICE_ONE', 'Questions 1-2
Choose the correct letter, A, B or C.
Chọn đáp án đúng: A, B hoặc C.');
INSERT INTO section_question_groups (id, section_id, sort_order, format_code, instructions) VALUES ('a1800000-0000-4000-8000-103000000002', 'a1800000-0000-4000-8000-102000000001', 2, 'MATCHING_HEADINGS', 'Questions 3-6
The passage has paragraphs D-G. Choose the correct heading for each paragraph from the list of headings, i-vii. There are more headings than paragraphs.
Chọn tiêu đề đúng cho mỗi đoạn; danh sách có nhiều tiêu đề hơn số đoạn.');
INSERT INTO section_question_groups (id, section_id, sort_order, format_code, instructions) VALUES ('a1800000-0000-4000-8000-103000000003', 'a1800000-0000-4000-8000-102000000001', 3, 'SUMMARY_COMPLETION', 'Questions 7-10
Complete the summary below. Use words from the passage; the number of words for each answer is given in the question.
Điền vào chỗ trống bằng từ lấy trong bài; số từ được ghi trong từng câu.');
INSERT INTO section_questions (id, section_id, question_version_id, sort_order, max_score, group_id) VALUES ('a1800000-0000-4000-8000-104000000001', 'a1800000-0000-4000-8000-102000000001', 'c6070000-0000-4000-8000-000000000013', 1, 1.00, 'a1800000-0000-4000-8000-103000000001');
INSERT INTO section_questions (id, section_id, question_version_id, sort_order, max_score, group_id) VALUES ('a1800000-0000-4000-8000-104000000002', 'a1800000-0000-4000-8000-102000000001', 'c6070000-0000-4000-8000-000000000014', 2, 1.00, 'a1800000-0000-4000-8000-103000000001');
SELECT pg_temp.v180_question('a1800000-0000-4000-8000-107000000001', 'a1800000-0000-4000-8000-108000000001', 'c6070000-0000-4000-8000-000000000013', 'MATCHING',
    'Paragraph D',
    '[{"content": "Paying for change", "optionKey": "i", "sortOrder": 1}, {"content": "Borrowing without visiting", "optionKey": "ii", "sortOrder": 2}, {"content": "Voices of disagreement", "optionKey": "iii", "sortOrder": 3}, {"content": "Back to the beginning", "optionKey": "iv", "sortOrder": 4}, {"content": "A building designed by famous architects", "optionKey": "v", "sortOrder": 5}, {"content": "Why children read less", "optionKey": "vi", "sortOrder": 6}, {"content": "A place to meet other people", "optionKey": "vii", "sortOrder": 7}]'::jsonb,
    '{"type": "CHOICE", "correct": "i"}'::jsonb,
    'Đoạn D nói chi phí đổi mới và các cách tìm thêm tiền (cho thuê phòng, mở quán cà phê): "Paying for change".',
    ARRAY['R60_SKIM_STRUCTURE']);
INSERT INTO section_questions (id, section_id, question_version_id, sort_order, max_score, group_id) VALUES ('a1800000-0000-4000-8000-104000000003', 'a1800000-0000-4000-8000-102000000001', 'a1800000-0000-4000-8000-108000000001', 3, 1.00, 'a1800000-0000-4000-8000-103000000002');
SELECT pg_temp.v180_question('a1800000-0000-4000-8000-107000000002', 'a1800000-0000-4000-8000-108000000002', 'c6070000-0000-4000-8000-000000000013', 'MATCHING',
    'Paragraph E',
    '[{"content": "Paying for change", "optionKey": "i", "sortOrder": 1}, {"content": "Borrowing without visiting", "optionKey": "ii", "sortOrder": 2}, {"content": "Voices of disagreement", "optionKey": "iii", "sortOrder": 3}, {"content": "Back to the beginning", "optionKey": "iv", "sortOrder": 4}, {"content": "A building designed by famous architects", "optionKey": "v", "sortOrder": 5}, {"content": "Why children read less", "optionKey": "vi", "sortOrder": 6}, {"content": "A place to meet other people", "optionKey": "vii", "sortOrder": 7}]'::jsonb,
    '{"type": "CHOICE", "correct": "ii"}'::jsonb,
    'Đoạn E: tải sách điện tử về điện thoại "without visiting the building at all": "Borrowing without visiting".',
    ARRAY['R60_SKIM_STRUCTURE']);
INSERT INTO section_questions (id, section_id, question_version_id, sort_order, max_score, group_id) VALUES ('a1800000-0000-4000-8000-104000000004', 'a1800000-0000-4000-8000-102000000001', 'a1800000-0000-4000-8000-108000000002', 4, 1.00, 'a1800000-0000-4000-8000-103000000002');
SELECT pg_temp.v180_question('a1800000-0000-4000-8000-107000000003', 'a1800000-0000-4000-8000-108000000003', 'c6070000-0000-4000-8000-000000000013', 'MATCHING',
    'Paragraph F',
    '[{"content": "Paying for change", "optionKey": "i", "sortOrder": 1}, {"content": "Borrowing without visiting", "optionKey": "ii", "sortOrder": 2}, {"content": "Voices of disagreement", "optionKey": "iii", "sortOrder": 3}, {"content": "Back to the beginning", "optionKey": "iv", "sortOrder": 4}, {"content": "A building designed by famous architects", "optionKey": "v", "sortOrder": 5}, {"content": "Why children read less", "optionKey": "vi", "sortOrder": 6}, {"content": "A place to meet other people", "optionKey": "vii", "sortOrder": 7}]'::jsonb,
    '{"type": "CHOICE", "correct": "iii"}'::jsonb,
    'Đoạn F mở bằng "Not everyone welcomes these developments" rồi nêu ý kiến phản đối: "Voices of disagreement".',
    ARRAY['R60_SKIM_STRUCTURE']);
INSERT INTO section_questions (id, section_id, question_version_id, sort_order, max_score, group_id) VALUES ('a1800000-0000-4000-8000-104000000005', 'a1800000-0000-4000-8000-102000000001', 'a1800000-0000-4000-8000-108000000003', 5, 1.00, 'a1800000-0000-4000-8000-103000000002');
SELECT pg_temp.v180_question('a1800000-0000-4000-8000-107000000004', 'a1800000-0000-4000-8000-108000000004', 'c6070000-0000-4000-8000-000000000013', 'MATCHING',
    'Paragraph G',
    '[{"content": "Paying for change", "optionKey": "i", "sortOrder": 1}, {"content": "Borrowing without visiting", "optionKey": "ii", "sortOrder": 2}, {"content": "Voices of disagreement", "optionKey": "iii", "sortOrder": 3}, {"content": "Back to the beginning", "optionKey": "iv", "sortOrder": 4}, {"content": "A building designed by famous architects", "optionKey": "v", "sortOrder": 5}, {"content": "Why children read less", "optionKey": "vi", "sortOrder": 6}, {"content": "A place to meet other people", "optionKey": "vii", "sortOrder": 7}]'::jsonb,
    '{"type": "CHOICE", "correct": "iv"}'::jsonb,
    'Đoạn G: thủ thư xem thay đổi là "a return to the library''s original purpose": "Back to the beginning". Tiêu đề vii hợp với một ý trong đoạn B, không có trong câu hỏi.',
    ARRAY['R60_SKIM_STRUCTURE']);
INSERT INTO section_questions (id, section_id, question_version_id, sort_order, max_score, group_id) VALUES ('a1800000-0000-4000-8000-104000000006', 'a1800000-0000-4000-8000-102000000001', 'a1800000-0000-4000-8000-108000000004', 6, 1.00, 'a1800000-0000-4000-8000-103000000002');
INSERT INTO section_questions (id, section_id, question_version_id, sort_order, max_score, group_id) VALUES ('a1800000-0000-4000-8000-104000000007', 'a1800000-0000-4000-8000-102000000001', 'c6070000-0000-4000-8000-000000000015', 7, 1.00, 'a1800000-0000-4000-8000-103000000003');
INSERT INTO section_questions (id, section_id, question_version_id, sort_order, max_score, group_id) VALUES ('a1800000-0000-4000-8000-104000000008', 'a1800000-0000-4000-8000-102000000001', 'c6070000-0000-4000-8000-000000000016', 8, 1.00, 'a1800000-0000-4000-8000-103000000003');
SELECT pg_temp.v180_question('a1800000-0000-4000-8000-107000000005', 'a1800000-0000-4000-8000-108000000005', 'c6070000-0000-4000-8000-000000000013', 'FILL_IN_BLANK',
    'Complete with ONE WORD: To raise money, some libraries rent out meeting rooms, while others run ______.',
    NULL,
    '{"type": "FILL", "accepted": ["cafés", "cafes"], "maxWords": 1}'::jsonb,
    'Đoạn D: "Some libraries rent out meeting rooms to local businesses, while others run cafés".',
    ARRAY['R60_SUMMARY_COMPLETION']);
INSERT INTO section_questions (id, section_id, question_version_id, sort_order, max_score, group_id) VALUES ('a1800000-0000-4000-8000-104000000009', 'a1800000-0000-4000-8000-102000000001', 'a1800000-0000-4000-8000-108000000005', 9, 1.00, 'a1800000-0000-4000-8000-103000000003');
SELECT pg_temp.v180_question('a1800000-0000-4000-8000-107000000006', 'a1800000-0000-4000-8000-108000000006', 'c6070000-0000-4000-8000-000000000013', 'FILL_IN_BLANK',
    'Complete with ONE WORD: Writers'' organisations fear that fewer new ______ reach the shelves.',
    NULL,
    '{"type": "FILL", "accepted": ["titles"], "maxWords": 1}'::jsonb,
    'Đoạn F: "cuts to book budgets mean fewer new titles reach the shelves".',
    ARRAY['R60_SUMMARY_COMPLETION']);
INSERT INTO section_questions (id, section_id, question_version_id, sort_order, max_score, group_id) VALUES ('a1800000-0000-4000-8000-104000000010', 'a1800000-0000-4000-8000-102000000001', 'a1800000-0000-4000-8000-108000000006', 10, 1.00, 'a1800000-0000-4000-8000-103000000003');

-- X3: recording of about 328 words, ten questions.
SELECT pg_temp.v180_version('X3', '23000000-0000-4000-8000-090000000001', '23000000-0000-4000-8000-0a0000000001', 'a1800000-0000-4000-8000-111000000001', 'a1800000-0000-4000-8000-112000000001', 'a1800000-0000-4000-8000-115000000001', 'a1800000-0000-4000-8000-116000000001',
    'Receptionist: Good evening, Harbour View Hotel.
Guest: Hello. I would like to book a room. My name is Delaney. D, E, L, A, N, E, Y.
Receptionist: Thank you, Ms Delaney. How many nights?
Guest: Four nights, from the twelfth of July.
Receptionist: And what kind of room would you like?
Guest: I was going to ask for a single, but my sister may join me at the weekend, so I''d better have a double.
Receptionist: No problem. A standard double is one hundred and twenty pounds a night, and a double with a sea view is one hundred and forty-five.
Guest: I''ll take the standard one, thanks. The view doesn''t really matter to me.
Receptionist: Certainly. Can I ask how you heard about us?
Guest: A colleague stayed here last year. She said the rooms were quiet even though the hotel is near the station.
Receptionist: That is good to hear. Breakfast is included, but parking is charged separately.
Guest: That''s fine. I''m coming by train, so I won''t need it.
Receptionist: Could I have a contact phone number, please?
Guest: Yes, it''s oh seven nine one two, four four six, three oh eight.
Receptionist: Let me read that back: oh seven nine one two, four four six, three oh eight.
Guest: That''s right.
Receptionist: And what time do you expect to arrive?
Guest: My train gets in at about four, but I''m meeting a client first, so I won''t get to the hotel until about seven in the evening.
Receptionist: That''s no problem. Reception is open until midnight.
Guest: Good. Is there a gym in the hotel?
Receptionist: I''m afraid we don''t have a gym. However, guests can use the swimming pool at the sports centre next door free of charge. You just need to show your room key.
Guest: That sounds perfect. One more thing: I have a nut allergy.
Receptionist: I''ll add a note for the kitchen. Your booking reference is H, R, seven, two, five.
Guest: H, R, seven, two, five. Thank you very much.
Receptionist: You''re welcome, Ms Delaney. We look forward to seeing you in July.',
    'listening/c60/x3-v2.mp3', 126);
INSERT INTO section_question_groups (id, section_id, sort_order, format_code, instructions) VALUES ('a1800000-0000-4000-8000-113000000001', 'a1800000-0000-4000-8000-112000000001', 1, 'GAP_FILLING', 'Questions 1-7
Complete the form below. Write ONE WORD AND/OR A NUMBER for each answer.
Hoàn thành phiếu đặt phòng, mỗi chỗ trống điền không quá một từ và/hoặc một số.');
INSERT INTO section_question_groups (id, section_id, sort_order, format_code, instructions) VALUES ('a1800000-0000-4000-8000-113000000002', 'a1800000-0000-4000-8000-112000000001', 2, 'MULTIPLE_CHOICE_ONE', 'Questions 8-10
Choose the correct letter, A, B or C.
Chọn đáp án đúng: A, B hoặc C.');
INSERT INTO section_questions (id, section_id, question_version_id, sort_order, max_score, group_id) VALUES ('a1800000-0000-4000-8000-114000000001', 'a1800000-0000-4000-8000-112000000001', '23000000-0000-4000-8000-070000000008', 1, 1.00, 'a1800000-0000-4000-8000-113000000001');
INSERT INTO section_questions (id, section_id, question_version_id, sort_order, max_score, group_id) VALUES ('a1800000-0000-4000-8000-114000000002', 'a1800000-0000-4000-8000-112000000001', '23000000-0000-4000-8000-070000000009', 2, 1.00, 'a1800000-0000-4000-8000-113000000001');
SELECT pg_temp.v180_question('a1800000-0000-4000-8000-117000000001', 'a1800000-0000-4000-8000-118000000001', '23000000-0000-4000-8000-070000000008', 'FILL_IN_BLANK',
    'Room type: ______',
    NULL,
    '{"type": "FILL", "accepted": ["double"], "maxWords": 1}'::jsonb,
    'Khách định đặt phòng đơn (single) nhưng đổi ý: "I''d better have a double". Đây là bẫy đáp án bị sửa lại.',
    ARRAY['LS_TRAP']);
INSERT INTO section_questions (id, section_id, question_version_id, sort_order, max_score, group_id) VALUES ('a1800000-0000-4000-8000-114000000003', 'a1800000-0000-4000-8000-112000000001', 'a1800000-0000-4000-8000-118000000001', 3, 1.00, 'a1800000-0000-4000-8000-113000000001');
SELECT pg_temp.v180_question('a1800000-0000-4000-8000-117000000002', 'a1800000-0000-4000-8000-118000000002', '23000000-0000-4000-8000-070000000008', 'FILL_IN_BLANK',
    'Price per night: £______',
    NULL,
    '{"type": "FILL", "accepted": ["120", "one hundred and twenty", "one hundred twenty"], "maxWords": 1}'::jsonb,
    'Phòng đôi tiêu chuẩn "one hundred and twenty pounds a night"; 145 là giá phòng nhìn ra biển mà khách không chọn.',
    ARRAY['LS_NUM']);
INSERT INTO section_questions (id, section_id, question_version_id, sort_order, max_score, group_id) VALUES ('a1800000-0000-4000-8000-114000000004', 'a1800000-0000-4000-8000-112000000001', 'a1800000-0000-4000-8000-118000000002', 4, 1.00, 'a1800000-0000-4000-8000-113000000001');
SELECT pg_temp.v180_question('a1800000-0000-4000-8000-117000000003', 'a1800000-0000-4000-8000-118000000003', '23000000-0000-4000-8000-070000000008', 'FILL_IN_BLANK',
    'Phone number: ______',
    NULL,
    '{"type": "FILL", "accepted": ["07912446308", "07912 446308", "07912 446 308", "0791 244 6308"], "maxWords": 1}'::jsonb,
    '"oh seven nine one two, four four six, three oh eight": "oh" là số 0, nên số điện thoại là 07912 446308.',
    ARRAY['LS_NUM']);
INSERT INTO section_questions (id, section_id, question_version_id, sort_order, max_score, group_id) VALUES ('a1800000-0000-4000-8000-114000000005', 'a1800000-0000-4000-8000-112000000001', 'a1800000-0000-4000-8000-118000000003', 5, 1.00, 'a1800000-0000-4000-8000-113000000001');
SELECT pg_temp.v180_question('a1800000-0000-4000-8000-117000000004', 'a1800000-0000-4000-8000-118000000004', '23000000-0000-4000-8000-070000000008', 'FILL_IN_BLANK',
    'Expected arrival time: about ______ in the evening',
    NULL,
    '{"type": "FILL", "accepted": ["7", "seven", "7.00", "7:00", "7 pm", "7pm", "7 p.m."], "maxWords": 1}'::jsonb,
    'Tàu đến lúc khoảng bốn giờ nhưng khách gặp khách hàng trước nên "won''t get to the hotel until about seven in the evening".',
    ARRAY['LS_TRAP']);
INSERT INTO section_questions (id, section_id, question_version_id, sort_order, max_score, group_id) VALUES ('a1800000-0000-4000-8000-114000000006', 'a1800000-0000-4000-8000-112000000001', 'a1800000-0000-4000-8000-118000000004', 6, 1.00, 'a1800000-0000-4000-8000-113000000001');
SELECT pg_temp.v180_question('a1800000-0000-4000-8000-117000000005', 'a1800000-0000-4000-8000-118000000005', '23000000-0000-4000-8000-070000000008', 'FILL_IN_BLANK',
    'Booking reference: ______',
    NULL,
    '{"type": "FILL", "accepted": ["HR725", "HR 725", "HR-725"], "maxWords": 1}'::jsonb,
    'Lễ tân đánh vần "H, R, seven, two, five" và khách đọc lại để xác nhận: HR725.',
    ARRAY['LS_SPELL']);
INSERT INTO section_questions (id, section_id, question_version_id, sort_order, max_score, group_id) VALUES ('a1800000-0000-4000-8000-114000000007', 'a1800000-0000-4000-8000-112000000001', 'a1800000-0000-4000-8000-118000000005', 7, 1.00, 'a1800000-0000-4000-8000-113000000001');
INSERT INTO section_questions (id, section_id, question_version_id, sort_order, max_score, group_id) VALUES ('a1800000-0000-4000-8000-114000000008', 'a1800000-0000-4000-8000-112000000001', '23000000-0000-4000-8000-070000000010', 8, 1.00, 'a1800000-0000-4000-8000-113000000002');
INSERT INTO section_questions (id, section_id, question_version_id, sort_order, max_score, group_id) VALUES ('a1800000-0000-4000-8000-114000000009', 'a1800000-0000-4000-8000-112000000001', '23000000-0000-4000-8000-070000000011', 9, 1.00, 'a1800000-0000-4000-8000-113000000002');
SELECT pg_temp.v180_question('a1800000-0000-4000-8000-117000000006', 'a1800000-0000-4000-8000-118000000006', '23000000-0000-4000-8000-070000000008', 'MULTIPLE_CHOICE',
    'What does the hotel offer guests instead of a gym?',
    '[{"content": "Free use of a nearby swimming pool", "optionKey": "A", "sortOrder": 1}, {"content": "A discount at a sports shop", "optionKey": "B", "sortOrder": 2}, {"content": "An exercise room on the top floor", "optionKey": "C", "sortOrder": 3}]'::jsonb,
    '{"type": "CHOICE", "correct": "A"}'::jsonb,
    'Khách sạn không có phòng gym, nhưng khách được bơi miễn phí ở trung tâm thể thao bên cạnh: "use the swimming pool at the sports centre next door free of charge".',
    ARRAY['LS_PARA']);
INSERT INTO section_questions (id, section_id, question_version_id, sort_order, max_score, group_id) VALUES ('a1800000-0000-4000-8000-114000000010', 'a1800000-0000-4000-8000-112000000001', 'a1800000-0000-4000-8000-118000000006', 10, 1.00, 'a1800000-0000-4000-8000-113000000002');

-- X4: recording of about 300 words, ten questions.
SELECT pg_temp.v180_version('X4', '23000000-0000-4000-8000-090000000002', '23000000-0000-4000-8000-0a0000000002', 'a1800000-0000-4000-8000-121000000001', 'a1800000-0000-4000-8000-122000000001', 'a1800000-0000-4000-8000-125000000001', 'a1800000-0000-4000-8000-126000000001',
    'Guide: Hello and welcome. The walking tour used to start at ten, but it now leaves at ten thirty from the fountain in Market Square.
Guide: My name is Ms Fenn, that is F, E, N, N, and I will be your guide for about two hours.
Guide: We focus on the history of the old wool trade rather than on famous buildings, so you will visit several workshops that most tourists never see.
Guide: Please do not bring large bags. A small backpack is fine.
Guide: Tickets cost twelve pounds for adults and eight pounds for students. The price used to include a free hot drink at the end, but I''m afraid that is no longer the case.
Guide: Our first stop is the Weavers'' Hall, which was built in fourteen eighty. Merchants met here every week to buy and sell cloth, and you can still see the huge scales they used to weigh the wool.
Guide: From there we walk down Mill Lane to the river. The river was the reason the town grew rich: it was used to wash the wool, and later it provided the power for the machines in the mills.
Guide: After that, we visit a dye workshop run by Mr Ashby. That''s A, S, H, B, Y. He still makes colours the traditional way, using plants such as onion skins and nettles.
Guide: Mr Ashby is happy to answer questions, but please remember that photographs are not allowed inside his workshop.
Guide: The tour finishes at the Wool Museum. Your ticket gives you twenty per cent off in the museum gift shop. There is also a café there, although it is closed on Mondays.
Guide: Finally, if there is heavy rain, the tour still goes ahead, but we spend more of the time indoors in the museum and less time walking by the river.',
    'listening/c60/x4-v2.mp3', 115);
INSERT INTO section_question_groups (id, section_id, sort_order, format_code, instructions) VALUES ('a1800000-0000-4000-8000-123000000001', 'a1800000-0000-4000-8000-122000000001', 1, 'GAP_FILLING', 'Questions 1-5
Complete the notes below. Write ONE WORD AND/OR A NUMBER for each answer.
Hoàn thành phần ghi chú, mỗi chỗ trống điền không quá một từ và/hoặc một số.');
INSERT INTO section_question_groups (id, section_id, sort_order, format_code, instructions) VALUES ('a1800000-0000-4000-8000-123000000002', 'a1800000-0000-4000-8000-122000000001', 2, 'MULTIPLE_CHOICE_ONE', 'Questions 6-10
Choose the correct letter, A, B or C.
Chọn đáp án đúng: A, B hoặc C.');
INSERT INTO section_questions (id, section_id, question_version_id, sort_order, max_score, group_id) VALUES ('a1800000-0000-4000-8000-124000000001', 'a1800000-0000-4000-8000-122000000001', '23000000-0000-4000-8000-070000000012', 1, 1.00, 'a1800000-0000-4000-8000-123000000001');
INSERT INTO section_questions (id, section_id, question_version_id, sort_order, max_score, group_id) VALUES ('a1800000-0000-4000-8000-124000000002', 'a1800000-0000-4000-8000-122000000001', '23000000-0000-4000-8000-070000000013', 2, 1.00, 'a1800000-0000-4000-8000-123000000001');
SELECT pg_temp.v180_question('a1800000-0000-4000-8000-127000000001', 'a1800000-0000-4000-8000-128000000001', '23000000-0000-4000-8000-070000000012', 'FILL_IN_BLANK',
    'Adult ticket: £______',
    NULL,
    '{"type": "FILL", "accepted": ["12", "twelve"], "maxWords": 1}'::jsonb,
    '"twelve pounds for adults and eight pounds for students": vé người lớn là 12 bảng; 8 bảng là vé sinh viên.',
    ARRAY['LS_NUM']);
INSERT INTO section_questions (id, section_id, question_version_id, sort_order, max_score, group_id) VALUES ('a1800000-0000-4000-8000-124000000003', 'a1800000-0000-4000-8000-122000000001', 'a1800000-0000-4000-8000-128000000001', 3, 1.00, 'a1800000-0000-4000-8000-123000000001');
SELECT pg_temp.v180_question('a1800000-0000-4000-8000-127000000002', 'a1800000-0000-4000-8000-128000000002', '23000000-0000-4000-8000-070000000012', 'FILL_IN_BLANK',
    'The Weavers'' Hall was built in ______',
    NULL,
    '{"type": "FILL", "accepted": ["1480", "fourteen eighty"], "maxWords": 1}'::jsonb,
    '"the Weavers'' Hall, which was built in fourteen eighty": năm được đọc theo cặp số, tức 1480.',
    ARRAY['LS_NUM']);
INSERT INTO section_questions (id, section_id, question_version_id, sort_order, max_score, group_id) VALUES ('a1800000-0000-4000-8000-124000000004', 'a1800000-0000-4000-8000-122000000001', 'a1800000-0000-4000-8000-128000000002', 4, 1.00, 'a1800000-0000-4000-8000-123000000001');
SELECT pg_temp.v180_question('a1800000-0000-4000-8000-127000000003', 'a1800000-0000-4000-8000-128000000003', '23000000-0000-4000-8000-070000000012', 'FILL_IN_BLANK',
    'The dye workshop is run by Mr ______',
    NULL,
    '{"type": "FILL", "accepted": ["ashby"], "maxWords": 1}'::jsonb,
    'Hướng dẫn viên đánh vần "A, S, H, B, Y": Ashby.',
    ARRAY['LS_SPELL']);
INSERT INTO section_questions (id, section_id, question_version_id, sort_order, max_score, group_id) VALUES ('a1800000-0000-4000-8000-124000000005', 'a1800000-0000-4000-8000-122000000001', 'a1800000-0000-4000-8000-128000000003', 5, 1.00, 'a1800000-0000-4000-8000-123000000001');
INSERT INTO section_questions (id, section_id, question_version_id, sort_order, max_score, group_id) VALUES ('a1800000-0000-4000-8000-124000000006', 'a1800000-0000-4000-8000-122000000001', '23000000-0000-4000-8000-070000000014', 6, 1.00, 'a1800000-0000-4000-8000-123000000002');
INSERT INTO section_questions (id, section_id, question_version_id, sort_order, max_score, group_id) VALUES ('a1800000-0000-4000-8000-124000000007', 'a1800000-0000-4000-8000-122000000001', '23000000-0000-4000-8000-070000000015', 7, 1.00, 'a1800000-0000-4000-8000-123000000002');
SELECT pg_temp.v180_question('a1800000-0000-4000-8000-127000000004', 'a1800000-0000-4000-8000-128000000004', '23000000-0000-4000-8000-070000000012', 'MULTIPLE_CHOICE',
    'Why was the river important to the town?',
    '[{"content": "Boats carried wool to other countries", "optionKey": "A", "sortOrder": 1}, {"content": "It was used for washing wool and powering machines", "optionKey": "B", "sortOrder": 2}, {"content": "Merchants met beside it to sell cloth", "optionKey": "C", "sortOrder": 3}]'::jsonb,
    '{"type": "CHOICE", "correct": "B", "distractors": {"C": "KEYWORD_MATCH_ONLY"}}'::jsonb,
    '"it was used to wash the wool, and later it provided the power for the machines". Việc thương nhân họp mua bán vải diễn ra ở Weavers'' Hall, không phải bên sông.',
    ARRAY['LS_PARA']);
INSERT INTO section_questions (id, section_id, question_version_id, sort_order, max_score, group_id) VALUES ('a1800000-0000-4000-8000-124000000008', 'a1800000-0000-4000-8000-122000000001', 'a1800000-0000-4000-8000-128000000004', 8, 1.00, 'a1800000-0000-4000-8000-123000000002');
SELECT pg_temp.v180_question('a1800000-0000-4000-8000-127000000005', 'a1800000-0000-4000-8000-128000000005', '23000000-0000-4000-8000-070000000012', 'MULTIPLE_CHOICE',
    'What are visitors told about the dye workshop?',
    '[{"content": "Photographs cannot be taken inside", "optionKey": "A", "sortOrder": 1}, {"content": "It is closed on Mondays", "optionKey": "B", "sortOrder": 2}, {"content": "Visitors can buy dyed wool there", "optionKey": "C", "sortOrder": 3}]'::jsonb,
    '{"type": "CHOICE", "correct": "A", "distractors": {"B": "KEYWORD_MATCH_ONLY"}}'::jsonb,
    '"photographs are not allowed inside his workshop". Đóng cửa thứ Hai là quán cà phê ở bảo tàng, không phải xưởng nhuộm.',
    ARRAY['LS_TRAP']);
INSERT INTO section_questions (id, section_id, question_version_id, sort_order, max_score, group_id) VALUES ('a1800000-0000-4000-8000-124000000009', 'a1800000-0000-4000-8000-122000000001', 'a1800000-0000-4000-8000-128000000005', 9, 1.00, 'a1800000-0000-4000-8000-123000000002');
SELECT pg_temp.v180_question('a1800000-0000-4000-8000-127000000006', 'a1800000-0000-4000-8000-128000000006', '23000000-0000-4000-8000-070000000012', 'MULTIPLE_CHOICE',
    'What happens if there is heavy rain?',
    '[{"content": "The tour is cancelled", "optionKey": "A", "sortOrder": 1}, {"content": "Visitors get part of their money back", "optionKey": "B", "sortOrder": 2}, {"content": "More of the tour takes place indoors", "optionKey": "C", "sortOrder": 3}]'::jsonb,
    '{"type": "CHOICE", "correct": "C"}'::jsonb,
    '"the tour still goes ahead, but we spend more of the time indoors in the museum": tour vẫn diễn ra, chỉ ở trong nhà nhiều hơn.',
    ARRAY['LS_PARA']);
INSERT INTO section_questions (id, section_id, question_version_id, sort_order, max_score, group_id) VALUES ('a1800000-0000-4000-8000-124000000010', 'a1800000-0000-4000-8000-122000000001', 'a1800000-0000-4000-8000-128000000006', 10, 1.00, 'a1800000-0000-4000-8000-123000000002');

-- TR-TOPIC-TEST-LISTENING: recording of about 255 words, ten questions.
SELECT pg_temp.v180_version('TR-TOPIC-TEST-LISTENING', '2a000000-0000-4000-8000-090000000007', '2a000000-0000-4000-8000-0a0000000008', 'a1800000-0000-4000-8000-131000000001', 'a1800000-0000-4000-8000-132000000001', 'a1800000-0000-4000-8000-135000000001', 'a1800000-0000-4000-8000-136000000001',
    'Officer: Good evening, everyone. Tonight I want to explain the new bike-sharing scheme, which starts next month.
Officer: The council is not trying to make money from it. The main aim is to cut the number of short car journeys in the city centre, because almost half of all car trips here are under three kilometres.
Officer: Bikes will be available at forty stations, and the first thirty minutes of every ride will be free.
Officer: After that, each extra half hour costs one pound fifty. If you plan to cycle every day, a yearly membership is better value. It costs sixty pounds, and new members receive a free helmet.
Officer: To unlock a bike, you scan the code on the handlebars with the scheme''s app. If you don''t have a smartphone, you can collect a membership card from any public library.
Officer: There will be four hundred bikes in total, and one hundred of them will be electric, which should help people who live on the hills to the north of the city.
Officer: Please return your bike to a station before midnight. Bikes that are kept overnight will be charged a late fee of twenty pounds.
Officer: Some residents are worried about safety, so we are also building protected cycle lanes along the river.
Officer: For adults who haven''t ridden a bike for many years, there will be free lessons on Saturday mornings in Victoria Park, starting on the fifth of May.
Officer: Finally, the scheme will be reviewed after one year. If it works well, it will be extended to the suburbs.',
    'listening/c60/tr-topic-test-listening-v2.mp3', 98);
INSERT INTO section_question_groups (id, section_id, sort_order, format_code, instructions) VALUES ('a1800000-0000-4000-8000-133000000001', 'a1800000-0000-4000-8000-132000000001', 1, 'GAP_FILLING', 'Questions 1-7
Complete the notes below. Write ONE WORD AND/OR A NUMBER for each answer.
Hoàn thành phần ghi chú, mỗi chỗ trống điền không quá một từ và/hoặc một số.');
INSERT INTO section_question_groups (id, section_id, sort_order, format_code, instructions) VALUES ('a1800000-0000-4000-8000-133000000002', 'a1800000-0000-4000-8000-132000000001', 2, 'MULTIPLE_CHOICE_ONE', 'Questions 8-10
Choose the correct letter, A, B or C.
Chọn đáp án đúng: A, B hoặc C.');
INSERT INTO section_questions (id, section_id, question_version_id, sort_order, max_score, group_id) VALUES ('a1800000-0000-4000-8000-134000000001', 'a1800000-0000-4000-8000-132000000001', '2a000000-0000-4000-8000-070000000030', 1, 1.00, 'a1800000-0000-4000-8000-133000000001');
INSERT INTO section_questions (id, section_id, question_version_id, sort_order, max_score, group_id) VALUES ('a1800000-0000-4000-8000-134000000002', 'a1800000-0000-4000-8000-132000000001', '2a000000-0000-4000-8000-070000000031', 2, 1.00, 'a1800000-0000-4000-8000-133000000001');
SELECT pg_temp.v180_question('a1800000-0000-4000-8000-137000000001', 'a1800000-0000-4000-8000-138000000001', '2a000000-0000-4000-8000-070000000030', 'FILL_IN_BLANK',
    'Cost of each extra half hour: £______',
    NULL,
    '{"type": "FILL", "accepted": ["1.50", "1.5", "one pound fifty", "one fifty"], "maxWords": 1}'::jsonb,
    '"each extra half hour costs one pound fifty" = £1.50.',
    ARRAY['TR_L_DETAIL']);
INSERT INTO section_questions (id, section_id, question_version_id, sort_order, max_score, group_id) VALUES ('a1800000-0000-4000-8000-134000000003', 'a1800000-0000-4000-8000-132000000001', 'a1800000-0000-4000-8000-138000000001', 3, 1.00, 'a1800000-0000-4000-8000-133000000001');
SELECT pg_temp.v180_question('a1800000-0000-4000-8000-137000000002', 'a1800000-0000-4000-8000-138000000002', '2a000000-0000-4000-8000-070000000030', 'FILL_IN_BLANK',
    'Yearly membership: £______',
    NULL,
    '{"type": "FILL", "accepted": ["60", "sixty"], "maxWords": 1}'::jsonb,
    '"a yearly membership… costs sixty pounds".',
    ARRAY['TR_L_DETAIL']);
INSERT INTO section_questions (id, section_id, question_version_id, sort_order, max_score, group_id) VALUES ('a1800000-0000-4000-8000-134000000004', 'a1800000-0000-4000-8000-132000000001', 'a1800000-0000-4000-8000-138000000002', 4, 1.00, 'a1800000-0000-4000-8000-133000000001');
SELECT pg_temp.v180_question('a1800000-0000-4000-8000-137000000003', 'a1800000-0000-4000-8000-138000000003', '2a000000-0000-4000-8000-070000000030', 'FILL_IN_BLANK',
    'People without a smartphone can collect a card from any public ______',
    NULL,
    '{"type": "FILL", "accepted": ["library"], "maxWords": 1}'::jsonb,
    '"you can collect a membership card from any public library".',
    ARRAY['TR_L_DETAIL']);
INSERT INTO section_questions (id, section_id, question_version_id, sort_order, max_score, group_id) VALUES ('a1800000-0000-4000-8000-134000000005', 'a1800000-0000-4000-8000-132000000001', 'a1800000-0000-4000-8000-138000000003', 5, 1.00, 'a1800000-0000-4000-8000-133000000001');
SELECT pg_temp.v180_question('a1800000-0000-4000-8000-137000000004', 'a1800000-0000-4000-8000-138000000004', '2a000000-0000-4000-8000-070000000030', 'FILL_IN_BLANK',
    'Number of electric bikes: ______',
    NULL,
    '{"type": "FILL", "accepted": ["100", "one hundred", "a hundred"], "maxWords": 1}'::jsonb,
    'Tổng cộng 400 xe, trong đó "one hundred of them will be electric"; 400 là tổng số xe, không phải xe điện.',
    ARRAY['TR_L_DETAIL']);
INSERT INTO section_questions (id, section_id, question_version_id, sort_order, max_score, group_id) VALUES ('a1800000-0000-4000-8000-134000000006', 'a1800000-0000-4000-8000-132000000001', 'a1800000-0000-4000-8000-138000000004', 6, 1.00, 'a1800000-0000-4000-8000-133000000001');
SELECT pg_temp.v180_question('a1800000-0000-4000-8000-137000000005', 'a1800000-0000-4000-8000-138000000005', '2a000000-0000-4000-8000-070000000030', 'FILL_IN_BLANK',
    'Late fee for keeping a bike overnight: £______',
    NULL,
    '{"type": "FILL", "accepted": ["20", "twenty"], "maxWords": 1}'::jsonb,
    '"Bikes that are kept overnight will be charged a late fee of twenty pounds."',
    ARRAY['TR_L_DETAIL']);
INSERT INTO section_questions (id, section_id, question_version_id, sort_order, max_score, group_id) VALUES ('a1800000-0000-4000-8000-134000000007', 'a1800000-0000-4000-8000-132000000001', 'a1800000-0000-4000-8000-138000000005', 7, 1.00, 'a1800000-0000-4000-8000-133000000001');
SELECT pg_temp.v180_question('a1800000-0000-4000-8000-137000000006', 'a1800000-0000-4000-8000-138000000006', '2a000000-0000-4000-8000-070000000030', 'MULTIPLE_CHOICE',
    'What is the main aim of the scheme?',
    '[{"content": "To make money for the council", "optionKey": "A", "sortOrder": 1}, {"content": "To reduce short car journeys in the city centre", "optionKey": "B", "sortOrder": 2}, {"content": "To attract more tourists to the city", "optionKey": "C", "sortOrder": 3}]'::jsonb,
    '{"type": "CHOICE", "correct": "B", "distractors": {"A": "DISTRACTOR_CORRECTED"}}'::jsonb,
    '"The council is not trying to make money from it. The main aim is to cut the number of short car journeys": A bị phủ định ngay trong bài.',
    ARRAY['TR_L_DETAIL']);
INSERT INTO section_questions (id, section_id, question_version_id, sort_order, max_score, group_id) VALUES ('a1800000-0000-4000-8000-134000000008', 'a1800000-0000-4000-8000-132000000001', 'a1800000-0000-4000-8000-138000000006', 8, 1.00, 'a1800000-0000-4000-8000-133000000002');
INSERT INTO section_questions (id, section_id, question_version_id, sort_order, max_score, group_id) VALUES ('a1800000-0000-4000-8000-134000000009', 'a1800000-0000-4000-8000-132000000001', '2a000000-0000-4000-8000-070000000032', 9, 1.00, 'a1800000-0000-4000-8000-133000000002');
SELECT pg_temp.v180_question('a1800000-0000-4000-8000-137000000007', 'a1800000-0000-4000-8000-138000000007', '2a000000-0000-4000-8000-070000000030', 'MULTIPLE_CHOICE',
    'When will the free cycling lessons for adults take place?',
    '[{"content": "On weekday evenings", "optionKey": "A", "sortOrder": 1}, {"content": "On Saturday mornings", "optionKey": "B", "sortOrder": 2}, {"content": "On Sunday afternoons", "optionKey": "C", "sortOrder": 3}]'::jsonb,
    '{"type": "CHOICE", "correct": "B"}'::jsonb,
    '"free lessons on Saturday mornings in Victoria Park".',
    ARRAY['TR_L_DETAIL']);
INSERT INTO section_questions (id, section_id, question_version_id, sort_order, max_score, group_id) VALUES ('a1800000-0000-4000-8000-134000000010', 'a1800000-0000-4000-8000-132000000001', 'a1800000-0000-4000-8000-138000000007', 10, 1.00, 'a1800000-0000-4000-8000-133000000002');

-- C60-TT-LISTENING: recording of about 306 words, ten questions.
SELECT pg_temp.v180_version('C60-TT-LISTENING', 'c6090000-0000-4000-8000-000000000006', 'c60a0000-0000-4000-8000-000000000006', 'a1800000-0000-4000-8000-141000000001', 'a1800000-0000-4000-8000-142000000001', 'a1800000-0000-4000-8000-145000000001', 'a1800000-0000-4000-8000-146000000001',
    'Lecturer: Good morning. Today''s lecture is about how people have measured time, and I''m going to divide it into three parts: early methods, mechanical clocks, and modern clocks.
Lecturer: Early people told the time by the position of the sun, and the first sundials appeared about five thousand years ago. The obvious problem with a sundial, of course, is that it is useless on cloudy days.
Lecturer: Later, water clocks measured time by the flow of water, and they worked at night as well. In ancient Greece, they were even used in law courts, to limit how long each speaker could talk.
Lecturer: Some cultures also used candles with marks along the side. As the candle burned down, each mark showed that an hour had passed.
Lecturer: Now, moving on to mechanical clocks. Mechanical clocks appeared in Europe in the fourteenth century, and they used a weight to drive the hands. Most of these early clocks had only an hour hand, because they were not accurate enough to show minutes.
Lecturer: In 1656 a scientist invented the pendulum clock, which was far more accurate. Earlier clocks could be wrong by a quarter of an hour a day, but a good pendulum clock lost less than a minute.
Lecturer: Accurate clocks were also vital at sea. In 1761, John Harrison''s sea clock allowed sailors to calculate their ship''s position, and this saved many lives.
Lecturer: Finally, let''s turn to modern clocks. In the twentieth century, quartz clocks used a small crystal that vibrates at a steady rate when electricity passes through it.
Lecturer: Today, atomic clocks lose less than one second in millions of years. They are used in satellites, and without them the maps on our phones would not work.
Lecturer: To sum up, each new type of clock was more accurate than the last. Next week, we''ll look at how standard time zones were introduced.',
    'listening/c60/c60-tt-listening-v2.mp3', 118);
INSERT INTO section_question_groups (id, section_id, sort_order, format_code, instructions) VALUES ('a1800000-0000-4000-8000-143000000001', 'a1800000-0000-4000-8000-142000000001', 1, 'GAP_FILLING', 'Questions 1-7
Complete the notes below. Write ONE WORD AND/OR A NUMBER for each answer.
Hoàn thành phần ghi chú, mỗi chỗ trống điền không quá một từ và/hoặc một số.');
INSERT INTO section_question_groups (id, section_id, sort_order, format_code, instructions) VALUES ('a1800000-0000-4000-8000-143000000002', 'a1800000-0000-4000-8000-142000000001', 2, 'MULTIPLE_CHOICE_ONE', 'Questions 8-10
Choose the correct letter, A, B or C.
Chọn đáp án đúng: A, B hoặc C.');
INSERT INTO section_questions (id, section_id, question_version_id, sort_order, max_score, group_id) VALUES ('a1800000-0000-4000-8000-144000000001', 'a1800000-0000-4000-8000-142000000001', 'c6070000-0000-4000-8000-000000000029', 1, 1.00, 'a1800000-0000-4000-8000-143000000001');
SELECT pg_temp.v180_question('a1800000-0000-4000-8000-147000000001', 'a1800000-0000-4000-8000-148000000001', 'c6070000-0000-4000-8000-000000000029', 'FILL_IN_BLANK',
    'Sundials could not be used on ______ days. Write ONE WORD.',
    NULL,
    '{"type": "FILL", "accepted": ["cloudy"], "maxWords": 1}'::jsonb,
    '"it is useless on cloudy days": useless được diễn đạt lại thành could not be used.',
    ARRAY['L60_FORM_NOTE_COMPLETION']);
INSERT INTO section_questions (id, section_id, question_version_id, sort_order, max_score, group_id) VALUES ('a1800000-0000-4000-8000-144000000002', 'a1800000-0000-4000-8000-142000000001', 'a1800000-0000-4000-8000-148000000001', 2, 1.00, 'a1800000-0000-4000-8000-143000000001');
SELECT pg_temp.v180_question('a1800000-0000-4000-8000-147000000002', 'a1800000-0000-4000-8000-148000000002', 'c6070000-0000-4000-8000-000000000029', 'FILL_IN_BLANK',
    'In ancient Greece, water clocks were used in law ______. Write ONE WORD.',
    NULL,
    '{"type": "FILL", "accepted": ["courts"], "maxWords": 1}'::jsonb,
    '"they were even used in law courts". Chú ý dạng số nhiều "courts".',
    ARRAY['L60_FORM_NOTE_COMPLETION']);
INSERT INTO section_questions (id, section_id, question_version_id, sort_order, max_score, group_id) VALUES ('a1800000-0000-4000-8000-144000000003', 'a1800000-0000-4000-8000-142000000001', 'a1800000-0000-4000-8000-148000000002', 3, 1.00, 'a1800000-0000-4000-8000-143000000001');
INSERT INTO section_questions (id, section_id, question_version_id, sort_order, max_score, group_id) VALUES ('a1800000-0000-4000-8000-144000000004', 'a1800000-0000-4000-8000-142000000001', 'c6070000-0000-4000-8000-000000000031', 4, 1.00, 'a1800000-0000-4000-8000-143000000001');
SELECT pg_temp.v180_question('a1800000-0000-4000-8000-147000000003', 'a1800000-0000-4000-8000-148000000003', 'c6070000-0000-4000-8000-000000000029', 'FILL_IN_BLANK',
    'Most early mechanical clocks had only an ______ hand. Write ONE WORD.',
    NULL,
    '{"type": "FILL", "accepted": ["hour"], "maxWords": 1}'::jsonb,
    '"Most of these early clocks had only an hour hand", vì chưa đủ chính xác để hiện phút.',
    ARRAY['L60_FORM_NOTE_COMPLETION']);
INSERT INTO section_questions (id, section_id, question_version_id, sort_order, max_score, group_id) VALUES ('a1800000-0000-4000-8000-144000000005', 'a1800000-0000-4000-8000-142000000001', 'a1800000-0000-4000-8000-148000000003', 5, 1.00, 'a1800000-0000-4000-8000-143000000001');
SELECT pg_temp.v180_question('a1800000-0000-4000-8000-147000000004', 'a1800000-0000-4000-8000-148000000004', 'c6070000-0000-4000-8000-000000000029', 'FILL_IN_BLANK',
    'Harrison''s sea clock helped sailors to calculate their ship''s ______. Write ONE WORD.',
    NULL,
    '{"type": "FILL", "accepted": ["position"], "maxWords": 1}'::jsonb,
    '"allowed sailors to calculate their ship''s position".',
    ARRAY['L60_FORM_NOTE_COMPLETION']);
INSERT INTO section_questions (id, section_id, question_version_id, sort_order, max_score, group_id) VALUES ('a1800000-0000-4000-8000-144000000006', 'a1800000-0000-4000-8000-142000000001', 'a1800000-0000-4000-8000-148000000004', 6, 1.00, 'a1800000-0000-4000-8000-143000000001');
SELECT pg_temp.v180_question('a1800000-0000-4000-8000-147000000005', 'a1800000-0000-4000-8000-148000000005', 'c6070000-0000-4000-8000-000000000029', 'FILL_IN_BLANK',
    'Quartz clocks use a small ______ that vibrates at a steady rate. Write ONE WORD.',
    NULL,
    '{"type": "FILL", "accepted": ["crystal"], "maxWords": 1}'::jsonb,
    '"quartz clocks used a small crystal that vibrates at a steady rate".',
    ARRAY['L60_FORM_NOTE_COMPLETION']);
INSERT INTO section_questions (id, section_id, question_version_id, sort_order, max_score, group_id) VALUES ('a1800000-0000-4000-8000-144000000007', 'a1800000-0000-4000-8000-142000000001', 'a1800000-0000-4000-8000-148000000005', 7, 1.00, 'a1800000-0000-4000-8000-143000000001');
INSERT INTO section_questions (id, section_id, question_version_id, sort_order, max_score, group_id) VALUES ('a1800000-0000-4000-8000-144000000008', 'a1800000-0000-4000-8000-142000000001', 'c6070000-0000-4000-8000-000000000030', 8, 1.00, 'a1800000-0000-4000-8000-143000000002');
INSERT INTO section_questions (id, section_id, question_version_id, sort_order, max_score, group_id) VALUES ('a1800000-0000-4000-8000-144000000009', 'a1800000-0000-4000-8000-142000000001', 'c6070000-0000-4000-8000-000000000032', 9, 1.00, 'a1800000-0000-4000-8000-143000000002');
SELECT pg_temp.v180_question('a1800000-0000-4000-8000-147000000006', 'a1800000-0000-4000-8000-148000000006', 'c6070000-0000-4000-8000-000000000029', 'MULTIPLE_CHOICE',
    'What will the next lecture be about?',
    '[{"content": "Atomic clocks in satellites", "optionKey": "A", "sortOrder": 1}, {"content": "The history of sea travel", "optionKey": "B", "sortOrder": 2}, {"content": "The introduction of standard time zones", "optionKey": "C", "sortOrder": 3}]'::jsonb,
    '{"type": "CHOICE", "correct": "C", "distractors": {"A": "KEYWORD_MATCH_ONLY"}}'::jsonb,
    'Câu báo hiệu cuối bài "Next week, we''ll look at how standard time zones were introduced". Đồng hồ nguyên tử và đi biển là nội dung của bài hôm nay.',
    ARRAY['L60_SIGNPOSTING']);
INSERT INTO section_questions (id, section_id, question_version_id, sort_order, max_score, group_id) VALUES ('a1800000-0000-4000-8000-144000000010', 'a1800000-0000-4000-8000-142000000001', 'a1800000-0000-4000-8000-148000000006', 10, 1.00, 'a1800000-0000-4000-8000-143000000002');
