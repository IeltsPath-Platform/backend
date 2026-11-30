-- Demo learning material so that every lesson of IELTS 6.0 shows all of its tabs: a summary, a slide PDF, two document
-- PDFs, vocabulary and practice, for Reading, Listening, Writing and Speaking. Speaking gets its own topic.
-- This is AI-authored demo content: it requires review by an IELTS-qualified examiner before it is shown to learners as
-- definitive teaching material.
-- The PDF files are not in the database. They sit in the private media bucket under lesson-document/demo-seed-261201/;
-- an environment with its own storage project uploads them with scripts/demo-lesson-files/upload_demo_lesson_files.py.
-- Vocabulary sense ids are the fixed ids of the Library seeds (V4, V15).
-- Every step skips what is already there, so a database that was filled by hand ends up the same as an empty one.

CREATE FUNCTION pg_temp.demo_question(question UUID, version UUID, qtype TEXT, qskill TEXT, stem TEXT, options JSONB,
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

CREATE FUNCTION pg_temp.demo_practice_set(package UUID, version UUID, section UUID, set_code TEXT, set_title TEXT,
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

-- Speaking had no topic in IELTS 6.0. Three lessons on the existing speaking knowledge points.
DO $$
DECLARE
    course UUID;
    point UUID;
BEGIN
    SELECT id INTO course FROM courses WHERE code = 'IELTS_6_0';
    IF course IS NULL OR EXISTS (SELECT 1 FROM topics WHERE code = 'IELTS_6_0_SPEAKING') THEN RETURN; END IF;
    INSERT INTO topics (id, code, name, sort_order, status, skill, course_id, description)
    VALUES ('be8b753a-17af-5460-8c3b-088dd008ddaf', 'IELTS_6_0_SPEAKING', 'Speaking: Part 1, 2 và 3', 612, 'ACTIVE', 'SPEAKING', course,
            'Luyện nói ba phần của bài thi Speaking.');

    -- S6-1
    SELECT id INTO STRICT point FROM knowledge_points WHERE code = 'S55_PART1_FAMILIAR_ANSWERS';
    INSERT INTO lessons (id, topic_id, code, title, summary, sort_order, status, estimated_minutes)
    VALUES ('fa5e2222-810a-5488-8c50-a9a519e93cc5', 'be8b753a-17af-5460-8c3b-088dd008ddaf', 'S6-1', 'Part 1: trả lời mở rộng', 'Trả lời thẳng câu hỏi trước.', 1, 'PUBLISHED', 10);
    INSERT INTO lesson_knowledge_points (lesson_id, knowledge_point_id) VALUES ('fa5e2222-810a-5488-8c50-a9a519e93cc5', point);
    INSERT INTO lesson_blocks (lesson_id, sort_order, block_type, text_content) VALUES ('fa5e2222-810a-5488-8c50-a9a519e93cc5', 1, 'TEXT', E'Trả lời thẳng câu hỏi trước. Thêm một lý do. Thêm ví dụ ngắn.\n\nVí dụ: Yes, I love cooking, because it relaxes me. For example, I make soup at weekends.');
    INSERT INTO lesson_blocks (id, lesson_id, sort_order, block_type) VALUES ('78e76f50-06c3-59f5-b713-d572ddcd01d5', 'fa5e2222-810a-5488-8c50-a9a519e93cc5', 2, 'EXERCISE');
    PERFORM pg_temp.demo_question('55f65e43-4adf-54f7-bce6-8d435a82aa19', '967ffe43-2717-533b-84de-49839ec17229', 'MULTIPLE_CHOICE', 'SPEAKING', 'The examiner asks: ''Do you enjoy music?'' Which answer is best?',
        '[{"optionKey": "A", "content": "Yes.", "sortOrder": 1}, {"optionKey": "B", "content": "Yes, I do, because it helps me concentrate when I study.", "sortOrder": 2}, {"optionKey": "C", "content": "Music is popular in many countries.", "sortOrder": 3}]'::jsonb, '{"type": "CHOICE", "correct": "B"}'::jsonb, point, NULL);
    PERFORM pg_temp.demo_question('c8dcf6dc-bd9a-5fb2-a74e-31ecaab5524b', '86372ffe-e9bf-5b26-b438-a758c0cdf1a2', 'MULTIPLE_CHOICE', 'SPEAKING', 'What should you do first in a Part 1 answer?',
        '[{"optionKey": "A", "content": "Answer the question directly.", "sortOrder": 1}, {"optionKey": "B", "content": "Tell a long story.", "sortOrder": 2}, {"optionKey": "C", "content": "Repeat the question twice.", "sortOrder": 3}]'::jsonb, '{"type": "CHOICE", "correct": "A"}'::jsonb, point, NULL);
    PERFORM pg_temp.demo_question('7c26d8a3-b17e-5647-94f7-df40c60d4beb', '13d64052-18b5-5ee3-942a-f79dcdbb4636', 'MULTIPLE_CHOICE', 'SPEAKING', 'Which phrase introduces an example?',
        '[{"optionKey": "A", "content": "In contrast,", "sortOrder": 1}, {"optionKey": "B", "content": "For instance,", "sortOrder": 2}, {"optionKey": "C", "content": "Even so,", "sortOrder": 3}]'::jsonb, '{"type": "CHOICE", "correct": "B"}'::jsonb, point, NULL);
    INSERT INTO lesson_block_questions (block_id, question_version_id, sort_order) VALUES ('78e76f50-06c3-59f5-b713-d572ddcd01d5', '967ffe43-2717-533b-84de-49839ec17229', 1);
    INSERT INTO lesson_block_questions (block_id, question_version_id, sort_order) VALUES ('78e76f50-06c3-59f5-b713-d572ddcd01d5', '86372ffe-e9bf-5b26-b438-a758c0cdf1a2', 2);
    PERFORM pg_temp.demo_question('9642145e-9672-5d45-b081-4657a8819e33', '6fa4d4f4-7aa6-5785-8352-1d656131507d', 'MULTIPLE_CHOICE', 'SPEAKING', 'Do you like reading? Answer in two sentences.',
        '[{"optionKey": "A", "content": "I have no idea.", "sortOrder": 1}, {"optionKey": "B", "content": "e.g. Yes, I do. It helps me relax.", "sortOrder": 2}, {"optionKey": "C", "content": "It is not important.", "sortOrder": 3}]'::jsonb, '{"type": "CHOICE", "correct": "B"}'::jsonb, point, NULL);
    PERFORM pg_temp.demo_question('a7e5e2d2-87b4-5dd1-8263-1afb3d1c3717', 'dd07d871-e89f-528b-a413-3d2a7bb75b87', 'MULTIPLE_CHOICE', 'SPEAKING', 'What do you add after the direct answer?',
        '[{"optionKey": "A", "content": "I have no idea.", "sortOrder": 1}, {"optionKey": "B", "content": "It is not important.", "sortOrder": 2}, {"optionKey": "C", "content": "A reason.", "sortOrder": 3}]'::jsonb, '{"type": "CHOICE", "correct": "C"}'::jsonb, point, NULL);
    PERFORM pg_temp.demo_practice_set('17e5db95-4180-5f73-a507-c87ed5fd24de', '5f0a02a6-a02b-5091-9d72-2ce76fa76769', '44c05c3f-508f-5df1-9487-0a83bf318328',
        'S6-1-PS', 'Luyện tập: Part 1: trả lời mở rộng', 'fa5e2222-810a-5488-8c50-a9a519e93cc5', 'SPEAKING', ARRAY['13d64052-18b5-5ee3-942a-f79dcdbb4636', '6fa4d4f4-7aa6-5785-8352-1d656131507d', 'dd07d871-e89f-528b-a413-3d2a7bb75b87']::uuid[]);
    PERFORM pg_temp.demo_question('3cd0846f-b93b-58b4-b0b5-2317009e14fd', 'b38fd4e6-e998-5d4b-9760-54dcc2d798a4', 'SPEAKING', 'SPEAKING', 'Describe a hobby you enjoy. Answer directly, then give a reason and an example.',
        NULL, '{"type": "SPEAKING", "passBand": 5.5, "durationSeconds": 60}'::jsonb, point, NULL);
    PERFORM pg_temp.demo_practice_set('caed8a93-4bd3-51a2-91d7-2552188332bb', '4b57c55a-af6d-586a-b95a-0687d54d5139', 'a21e37bd-e436-5408-bdaa-5012b1585377',
        'S6-1-REC', 'Ghi âm: Part 1: trả lời mở rộng', 'fa5e2222-810a-5488-8c50-a9a519e93cc5', 'SPEAKING', ARRAY['b38fd4e6-e998-5d4b-9760-54dcc2d798a4']::uuid[]);

    -- S6-2
    SELECT id INTO STRICT point FROM knowledge_points WHERE code = 'S60_FLUENCY_COHERENCE';
    INSERT INTO lessons (id, topic_id, code, title, summary, sort_order, status, estimated_minutes)
    VALUES ('8b445d2c-134e-5108-963f-598cffbc3b4b', 'be8b753a-17af-5460-8c3b-088dd008ddaf', 'S6-2', 'Part 2: nói 2 phút theo cue card', 'Dùng 1 phút ghi 3-4 từ khóa.', 2, 'PUBLISHED', 10);
    INSERT INTO lesson_knowledge_points (lesson_id, knowledge_point_id) VALUES ('8b445d2c-134e-5108-963f-598cffbc3b4b', point);
    INSERT INTO lesson_blocks (lesson_id, sort_order, block_type, text_content) VALUES ('8b445d2c-134e-5108-963f-598cffbc3b4b', 1, 'TEXT', E'Dùng 1 phút ghi 3-4 từ khóa. Nói theo thứ tự các gạch đầu dòng. Mở rộng bằng cảm xúc và ví dụ.\n\nVí dụ: I''d like to talk about a park near my house, which I visit every Sunday.');
    INSERT INTO lesson_blocks (id, lesson_id, sort_order, block_type) VALUES ('ad0426d9-533a-5d00-9f03-d022237a0125', '8b445d2c-134e-5108-963f-598cffbc3b4b', 2, 'EXERCISE');
    PERFORM pg_temp.demo_question('2e925b0a-d8a3-5f3a-bc1a-6cff73566ada', '4e52846e-367a-555a-a227-9917280b57c4', 'MULTIPLE_CHOICE', 'SPEAKING', 'What is the best use of the preparation minute?',
        '[{"optionKey": "A", "content": "Write a full script.", "sortOrder": 1}, {"optionKey": "B", "content": "Note a few keywords.", "sortOrder": 2}, {"optionKey": "C", "content": "Stay silent and relax only.", "sortOrder": 3}]'::jsonb, '{"type": "CHOICE", "correct": "B"}'::jsonb, point, NULL);
    PERFORM pg_temp.demo_question('2ced71c6-d674-522e-9a9f-31e737c392e7', '02fd38b0-4173-5f05-adca-d9ad363d003e', 'MULTIPLE_CHOICE', 'SPEAKING', 'Which opening is clearest?',
        '[{"optionKey": "A", "content": "I''d like to talk about a lake near my town.", "sortOrder": 1}, {"optionKey": "B", "content": "Well, um, places.", "sortOrder": 2}, {"optionKey": "C", "content": "The question is long.", "sortOrder": 3}]'::jsonb, '{"type": "CHOICE", "correct": "A"}'::jsonb, point, NULL);
    PERFORM pg_temp.demo_question('e7f4cd2b-51b2-5e61-b585-20e8ab3e3b7d', '6071ddbb-7695-555a-a42f-6c4245a3dfd7', 'MULTIPLE_CHOICE', 'SPEAKING', 'How should you order your talk?',
        '[{"optionKey": "A", "content": "At random.", "sortOrder": 1}, {"optionKey": "B", "content": "Following the cue card points.", "sortOrder": 2}, {"optionKey": "C", "content": "Ending first.", "sortOrder": 3}]'::jsonb, '{"type": "CHOICE", "correct": "B"}'::jsonb, point, NULL);
    INSERT INTO lesson_block_questions (block_id, question_version_id, sort_order) VALUES ('ad0426d9-533a-5d00-9f03-d022237a0125', '4e52846e-367a-555a-a227-9917280b57c4', 1);
    INSERT INTO lesson_block_questions (block_id, question_version_id, sort_order) VALUES ('ad0426d9-533a-5d00-9f03-d022237a0125', '02fd38b0-4173-5f05-adca-d9ad363d003e', 2);
    PERFORM pg_temp.demo_question('1c218510-b839-5a97-9f2a-c028714e7fa9', '8422f63a-44ec-53e2-829e-49814c74c10e', 'MULTIPLE_CHOICE', 'SPEAKING', 'Note 4 keywords for ''a memorable trip''.',
        '[{"optionKey": "A", "content": "I have no idea.", "sortOrder": 1}, {"optionKey": "B", "content": "It is not important.", "sortOrder": 2}, {"optionKey": "C", "content": "e.g. where, who, what, feeling", "sortOrder": 3}]'::jsonb, '{"type": "CHOICE", "correct": "C"}'::jsonb, point, NULL);
    PERFORM pg_temp.demo_question('15cede5d-b74d-5fca-96af-8632e32b2c1e', 'a3201f8e-bd03-5b25-b581-f649dfc9cf58', 'MULTIPLE_CHOICE', 'SPEAKING', 'How long should you speak in Part 2?',
        '[{"optionKey": "A", "content": "1 to 2 minutes.", "sortOrder": 1}, {"optionKey": "B", "content": "I have no idea.", "sortOrder": 2}, {"optionKey": "C", "content": "It is not important.", "sortOrder": 3}]'::jsonb, '{"type": "CHOICE", "correct": "A"}'::jsonb, point, NULL);
    PERFORM pg_temp.demo_practice_set('79091a88-4fd0-5f86-ae7c-1cc8d069ea7b', '428a8047-5757-5999-9449-c8ce9b5a4b8a', '2689b90e-efa8-50f4-8c37-065067f641fe',
        'S6-2-PS', 'Luyện tập: Part 2: nói 2 phút theo cue card', '8b445d2c-134e-5108-963f-598cffbc3b4b', 'SPEAKING', ARRAY['6071ddbb-7695-555a-a42f-6c4245a3dfd7', '8422f63a-44ec-53e2-829e-49814c74c10e', 'a3201f8e-bd03-5b25-b581-f649dfc9cf58']::uuid[]);
    PERFORM pg_temp.demo_question('0ce04733-e341-514b-aae8-5365c6133ce9', '84b30819-7eec-588e-9519-c0c6617ffc88', 'SPEAKING', 'SPEAKING', 'Describe a place you like to visit. Say where it is, what you do there, and why you like it.',
        NULL, '{"type": "SPEAKING", "passBand": 5.5, "durationSeconds": 120}'::jsonb, point, NULL);
    PERFORM pg_temp.demo_practice_set('f17c178f-3475-5f39-a912-75f1ab3e3bbd', '7cd2bcf2-e1b1-511c-9e04-0d85c2f0b610', '9eda97af-5bcd-5bf9-adc9-6bd56cf8d547',
        'S6-2-REC', 'Ghi âm: Part 2: nói 2 phút theo cue card', '8b445d2c-134e-5108-963f-598cffbc3b4b', 'SPEAKING', ARRAY['84b30819-7eec-588e-9519-c0c6617ffc88']::uuid[]);

    -- S6-3
    SELECT id INTO STRICT point FROM knowledge_points WHERE code = 'S60_SPEAKING_VOCABULARY';
    INSERT INTO lessons (id, topic_id, code, title, summary, sort_order, status, estimated_minutes)
    VALUES ('3717b5d2-d549-57d6-a16c-91256c335244', 'be8b753a-17af-5460-8c3b-088dd008ddaf', 'S6-3', 'Part 3: thảo luận và nêu ý kiến', 'Nêu ý kiến rồi giải thích.', 3, 'PUBLISHED', 10);
    INSERT INTO lesson_knowledge_points (lesson_id, knowledge_point_id) VALUES ('3717b5d2-d549-57d6-a16c-91256c335244', point);
    INSERT INTO lesson_blocks (lesson_id, sort_order, block_type, text_content) VALUES ('3717b5d2-d549-57d6-a16c-91256c335244', 1, 'TEXT', E'Nêu ý kiến rồi giải thích. So sánh quá khứ và hiện tại. Đưa ví dụ từ xã hội.\n\nVí dụ: I think cities need more parks, mainly because people have little space to exercise.');
    INSERT INTO lesson_blocks (id, lesson_id, sort_order, block_type) VALUES ('430016d1-b6b3-59b1-939b-10c7552db414', '3717b5d2-d549-57d6-a16c-91256c335244', 2, 'EXERCISE');
    PERFORM pg_temp.demo_question('f241adb3-fca1-5b3e-a3d7-9652ee424e09', '5c0b7fe0-78c7-569b-bfba-89e6e9a15fe4', 'MULTIPLE_CHOICE', 'SPEAKING', 'Which sentence gives an opinion with a reason?',
        '[{"optionKey": "A", "content": "Parks are green.", "sortOrder": 1}, {"optionKey": "B", "content": "I believe parks matter because they improve health.", "sortOrder": 2}, {"optionKey": "C", "content": "There is a park.", "sortOrder": 3}]'::jsonb, '{"type": "CHOICE", "correct": "B"}'::jsonb, point, NULL);
    PERFORM pg_temp.demo_question('ae0556f3-5566-5634-83a9-44d6d10216f2', '4454c650-9862-5920-a232-0b22d52ece09', 'MULTIPLE_CHOICE', 'SPEAKING', 'Which phrase helps when you forget a word?',
        '[{"optionKey": "A", "content": "It''s a kind of thing used to...", "sortOrder": 1}, {"optionKey": "B", "content": "Nothing.", "sortOrder": 2}, {"optionKey": "C", "content": "Next question.", "sortOrder": 3}]'::jsonb, '{"type": "CHOICE", "correct": "A"}'::jsonb, point, NULL);
    PERFORM pg_temp.demo_question('83bae594-af28-5183-8ee1-ee9400321ad2', 'bdd3bc19-2244-59fd-a9f4-0f294761fd5f', 'MULTIPLE_CHOICE', 'SPEAKING', 'Which is a good comparison?',
        '[{"optionKey": "A", "content": "Now people travel more than in the past.", "sortOrder": 1}, {"optionKey": "B", "content": "Travel travel.", "sortOrder": 2}, {"optionKey": "C", "content": "Past is past.", "sortOrder": 3}]'::jsonb, '{"type": "CHOICE", "correct": "A"}'::jsonb, point, NULL);
    INSERT INTO lesson_block_questions (block_id, question_version_id, sort_order) VALUES ('430016d1-b6b3-59b1-939b-10c7552db414', '5c0b7fe0-78c7-569b-bfba-89e6e9a15fe4', 1);
    INSERT INTO lesson_block_questions (block_id, question_version_id, sort_order) VALUES ('430016d1-b6b3-59b1-939b-10c7552db414', '4454c650-9862-5920-a232-0b22d52ece09', 2);
    PERFORM pg_temp.demo_question('8b633f3e-be64-5ef0-a23e-f2639faa601a', '267eb2ab-5804-5ca2-8d79-fa02423e914e', 'MULTIPLE_CHOICE', 'SPEAKING', 'Why are parks important to a city?',
        '[{"optionKey": "A", "content": "e.g. They give people space to exercise.", "sortOrder": 1}, {"optionKey": "B", "content": "I have no idea.", "sortOrder": 2}, {"optionKey": "C", "content": "It is not important.", "sortOrder": 3}]'::jsonb, '{"type": "CHOICE", "correct": "A"}'::jsonb, point, NULL);
    PERFORM pg_temp.demo_question('092a7b48-e8c9-5a39-9a05-ab6125e6a154', '0eee8804-9f48-5be6-b029-3c585be56e58', 'MULTIPLE_CHOICE', 'SPEAKING', 'What tense compares past and now?',
        '[{"optionKey": "A", "content": "I have no idea.", "sortOrder": 1}, {"optionKey": "B", "content": "Past simple with present simple.", "sortOrder": 2}, {"optionKey": "C", "content": "It is not important.", "sortOrder": 3}]'::jsonb, '{"type": "CHOICE", "correct": "B"}'::jsonb, point, NULL);
    PERFORM pg_temp.demo_practice_set('726744c4-56ce-55f0-b9c7-eed8eaf7ea83', '27ea0626-817f-5151-95cf-c637f01bb8c2', 'd4d107e8-f15f-5409-a6a9-e7f7db8fee1a',
        'S6-3-PS', 'Luyện tập: Part 3: thảo luận và nêu ý kiến', '3717b5d2-d549-57d6-a16c-91256c335244', 'SPEAKING', ARRAY['bdd3bc19-2244-59fd-a9f4-0f294761fd5f', '267eb2ab-5804-5ca2-8d79-fa02423e914e', '0eee8804-9f48-5be6-b029-3c585be56e58']::uuid[]);
    PERFORM pg_temp.demo_question('412ba44b-fcb6-5210-8698-67cc64884eaa', 'c839b4be-30f7-5bea-a1cc-0e5c7bf756a2', 'SPEAKING', 'SPEAKING', 'Do you think cities should have more public parks? Give your opinion with reasons.',
        NULL, '{"type": "SPEAKING", "passBand": 5.5, "durationSeconds": 60}'::jsonb, point, NULL);
    PERFORM pg_temp.demo_practice_set('bd2573f3-9973-59f8-a4bd-66a0f7ddecc5', 'a1feab12-1115-5c86-a2a6-296a455f2d7f', 'd6b3d843-83a3-5d39-a887-3a65b64450c7',
        'S6-3-REC', 'Ghi âm: Part 3: thảo luận và nêu ý kiến', '3717b5d2-d549-57d6-a16c-91256c335244', 'SPEAKING', ARRAY['c839b4be-30f7-5bea-a1cc-0e5c7bf756a2']::uuid[]);
END $$;

CREATE TEMP TABLE demo_lesson_content (topic_code TEXT, lesson_code TEXT, summary TEXT, file_stem TEXT) ON COMMIT DROP;
INSERT INTO demo_lesson_content VALUES
('DEMO_READING', 'L1', E'## Câu chủ đề nằm ở đâu\n\n- Câu chủ đề nêu ý mà cả đoạn triển khai.\n- Thường là câu đầu, đôi khi là câu thứ hai sau câu dẫn.\n- Phép thử: bỏ câu đó đi, đoạn mất ý chung thì đó là câu chủ đề.\n\n**Ví dụ:** Cities are planting more trees to fight heat. Shaded streets can be several degrees cooler.\n\nCâu 1 là câu chủ đề; câu 2 chỉ chứng minh.\n\n**Lỗi thường gặp:** Chọn câu chứa con số làm câu chủ đề.', 'l1'),
('DEMO_READING', 'L2', E'## Ý chính của cả bài\n\n- Ý chính là điều mọi đoạn cùng góp vào.\n- Đọc câu chủ đề của từng đoạn rồi tìm điểm chung.\n- Đáp án đúng khái quát; đáp án bẫy chỉ đúng với một đoạn.\n\n**Ví dụ:** Paragraphs on cost, health and traffic all support cycling to work.\n\nÝ chính: benefits of cycling to work.\n\n**Lỗi thường gặp:** Chọn đáp án chỉ khớp đoạn đầu.', 'l2'),
('DEMO_READING', 'L3', E'## Ý chính hay chi tiết?\n\n- Ý chính là nhận định chung.\n- Chi tiết là số liệu, ví dụ, tên riêng, kết quả nghiên cứu.\n- Hỏi: câu này trả lời ''điều gì'' hay ''bằng chứng nào''?\n\n**Ví dụ:** Green roofs help cities manage rain. One roof in Toronto holds 60% of rainfall.\n\nCâu 1: ý chính. Câu 2: chi tiết.\n\n**Lỗi thường gặp:** Lấy chi tiết làm ý chính.', 'l3'),
('DEMO_READING', 'L4', E'## Dạng Matching Headings\n\n- Tiêu đề khớp ý chính của cả đoạn.\n- Tìm câu chủ đề trước, rồi chọn tiêu đề diễn đạt lại nó.\n- Loại tiêu đề chỉ khớp một chi tiết.\n\n**Ví dụ:** Paragraph on rising costs of building roofs. Headings: (i) Financial barriers (ii) A German example.\n\nChọn (i) vì bao cả đoạn.\n\n**Lỗi thường gặp:** Chọn tiêu đề vì trùng một từ trong đoạn.', 'l4'),
('TREES_WRITING', 'T1_W', E'## Cây trong thành phố — Writing\n\n- Mở bài nói rõ bạn đồng ý đến mức nào.\n- Mỗi đoạn thân bài: một lý do và một ví dụ.\n- Kết bài nhắc lại quan điểm bằng từ khác.\n\n**Ví dụ:** I strongly agree that cities should plant more trees, mainly because they reduce heat.\n\nCâu có mức độ đồng ý và lý do chính.\n\n**Lỗi thường gặp:** Mở bài không nêu quan điểm.', 't1_w'),
('TREES_WRITING', 'T2_W', E'## Rừng và mùa lá đổi màu — Writing\n\n- Mỗi quan điểm một đoạn riêng.\n- Nêu rõ ý kiến của bạn.\n- Dùng on the one hand / on the other hand.\n\n**Ví dụ:** On the one hand, forests attract tourists. On the other hand, visitors can damage them.\n\nHai quan điểm được tách rõ.\n\n**Lỗi thường gặp:** Chỉ bàn một phía.', 't2_w'),
('TREES_READING', 'T1', E'## Cây trong thành phố\n\n- Đọc lướt tìm đoạn chứa con số hoặc chi tiết được hỏi.\n- Đọc kỹ câu chứa đáp án.\n- Đoán từ lạ bằng câu xung quanh.\n\n**Ví dụ:** The city planted 2,000 trees in 2019, mostly along busy roads.\n\nCâu hỏi ''how many'' -> 2,000.\n\n**Lỗi thường gặp:** Đọc từng chữ từ đầu bài.', 't1'),
('TREES_READING', 'T2', E'## Rừng và mùa lá đổi màu\n\n- Câu hỏi thời điểm: tìm từ chỉ thời gian.\n- Từ chuyên môn thường được giải thích ngay sau.\n- Chú ý before/after/until.\n\n**Ví dụ:** Leaves change colour in autumn, when chlorophyll, the green pigment, breaks down.\n\nWhen -> in autumn.\n\n**Lỗi thường gặp:** Nhầm tháng với mùa.', 't2'),
('DEMO_LISTENING', 'LS1', E'## Điền form khi nghe gọi điện\n\n- Đọc trước chỗ trống, đoán loại thông tin.\n- Tên riêng thường được đánh vần.\n- Sai một chữ là sai cả câu.\n\n**Ví dụ:** My name is Carter, C-A-R-T-E-R. The fee is fifteen pounds.\n\nName: Carter. Fee: 15.\n\n**Lỗi thường gặp:** Nhầm fifteen và fifty.', 'ls1'),
('DEMO_LISTENING', 'LS2', E'## Bắt ý chính khi nghe nói\n\n- Đáp án đúng thường được diễn đạt lại.\n- Lựa chọn trùng từ hay là bẫy.\n- Ý chính nằm sau ''but''.\n\n**Ví dụ:** We opened the garden not to make money, but to bring neighbours together.\n\nMục đích: bring neighbours together.\n\n**Lỗi thường gặp:** Chọn ''make money'' vì nghe thấy.', 'ls2'),
('DEMO_WRITING', 'W1', E'## Mô tả biểu đồ (Task 1)\n\n- Mở bằng overview nêu đặc điểm nổi bật.\n- Sau đó đưa số liệu chứng minh và so sánh.\n- Không đưa ý kiến cá nhân.\n\n**Ví dụ:** Overall, car use rose steadily while bus use fell.\n\nOverview không có số liệu chi tiết.\n\n**Lỗi thường gặp:** Liệt kê mọi con số.', 'w1'),
('DEMO_WRITING', 'W2', E'## Luận quan điểm (Task 2)\n\n- Mở bài nói rõ mức độ đồng ý.\n- Mỗi đoạn thân bài mở bằng câu chủ đề.\n- Chứng minh bằng lý do và ví dụ.\n\n**Ví dụ:** I partly agree that university should be free.\n\nQuan điểm rõ ràng ngay mở bài.\n\n**Lỗi thường gặp:** Đổi quan điểm ở kết bài.', 'w2'),
('DEMO_WRITING', 'W3', E'## Mở bài và câu chủ đề (Task 2)\n\n- Mở bài: paraphrase đề.\n- Nêu rõ quan điểm.\n- Câu chủ đề nói ý chính cả đoạn.\n\n**Ví dụ:** Task: ''Children should start school early.'' -> Some argue that formal education ought to begin sooner.\n\nDùng từ khác cho ''start school early''.\n\n**Lỗi thường gặp:** Chép nguyên văn đề.', 'w3'),
('DEMO_WRITING', 'W4', E'## Từ nối và mạch lạc\n\n- Đối lập: however, whereas.\n- Nguyên nhân: because, since, due to.\n- Kết quả: therefore, consequently.\n\n**Ví dụ:** Rents are high; therefore, many students live far from campus.\n\ntherefore chỉ kết quả.\n\n**Lỗi thường gặp:** Dùng quá nhiều từ nối.', 'w4'),
('DEMO_WRITING', 'W5', E'## Mô tả xu hướng (Task 1)\n\n- Tăng: rise, grow, climb.\n- Giảm: fall, decline, drop.\n- Đỉnh: peak at. Giữ nguyên: remain stable.\n\n**Ví dụ:** Visitor numbers peaked at 5 million before levelling off.\n\npeaked at + số.\n\n**Lỗi thường gặp:** Nhầm ''rise by'' và ''rise to''.', 'w5'),
('TFNG_SKILLS', 'TF1', E'## False hay Not Given?\n\n- TRUE: bài nói giống.\n- FALSE: bài nói ngược lại.\n- NOT GIVEN: bài không nói tới.\n\n**Ví dụ:** Passage: ''The museum opens daily.'' Statement: ''The museum is closed on Mondays.''\n\nFALSE vì mâu thuẫn ''daily''.\n\n**Lỗi thường gặp:** Chọn FALSE khi thông tin chỉ không có.', 'tf1'),
('TREES_LISTENING', 'T1_L', E'## Cây trong thành phố — Listening\n\n- Đọc câu hỏi trước.\n- Biết cần nghe giờ, ngày hay tên.\n- Người nói sửa lại: ghi thông tin sau cùng.\n\n**Ví dụ:** The tour starts at nine, sorry, at half past nine.\n\nĐáp án: 9:30.\n\n**Lỗi thường gặp:** Ghi thông tin đầu tiên nghe được.', 't1_l'),
('TREES_LISTENING', 'T2_L', E'## Rừng và mùa lá đổi màu — Listening\n\n- Số và ngày đi kèm thứ tự hoặc đơn vị.\n- Ghi đúng dạng câu hỏi yêu cầu.\n- Phân biệt -teen và -ty.\n\n**Ví dụ:** The festival is on the fifteenth of October and costs fifty pence.\n\n15 October; 50p.\n\n**Lỗi thường gặp:** Nhầm 15 và 50.', 't2_l'),
('PREMIUM_MATCHING_INFO', 'PM1', E'## Quét đoạn tìm chi tiết\n\n- Hỏi đoạn nào chứa một chi tiết.\n- Gạch chân từ khóa rồi quét tìm cách diễn đạt khác.\n- Một đoạn có thể chứa nhiều đáp án.\n\n**Ví dụ:** Question: ''a mention of cost'' -> paragraph with ''cheaper than rail''.\n\ncheaper = cost.\n\n**Lỗi thường gặp:** Đi tìm ý chính thay vì chi tiết.', 'pm1'),
('PREMIUM_MATCHING_INFO', 'PM2', E'## Bẫy từ đồng nghĩa\n\n- Câu hỏi ít dùng lại từ của bài.\n- Từ giống hệt thường là bẫy.\n- So nghĩa, không so chữ.\n\n**Ví dụ:** ''People stopped paying to enter'' = ''entry became free''.\n\nHai cách nói cùng nghĩa.\n\n**Lỗi thường gặp:** Chọn theo từ trùng.', 'pm2'),
('PREMIUM_SENTENCE_COMPLETION', 'PS1', E'## Tìm từ cần điền\n\n- Đọc câu cần hoàn thành trước.\n- Đoán loại từ còn thiếu.\n- Chép đúng từ trong bài, không đổi dạng.\n\n**Ví dụ:** ''The castle was rebuilt in stone.'' -> The castle was rebuilt in ___.\n\nstone (danh từ).\n\n**Lỗi thường gặp:** Tự đổi dạng từ.', 'ps1'),
('PREMIUM_SENTENCE_COMPLETION', 'PS2', E'## Giới hạn số từ và dạng từ\n\n- Tuân thủ giới hạn số từ.\n- Kiểm tra số ít, số nhiều.\n- Đọc lại câu sau khi điền.\n\n**Ví dụ:** ONE WORD ONLY: ''a red brick wall'' -> The wall is made of ___.\n\nbrick.\n\n**Lỗi thường gặp:** Điền ''red brick'' (hai từ).', 'ps2'),
('IELTS_6_0_READING', 'R60-1', E'## Skim cấu trúc bài đọc\n\n- Đoạn mở nêu vấn đề, đoạn giữa nêu yếu tố, đoạn cuối kết luận.\n- Từ ''The first factor'', ''Finally'' là bản đồ bài.\n- Skim câu đầu mỗi đoạn.\n\n**Ví dụ:** The first factor is distance... Another reason is safety... Finally...\n\nCấu trúc: liệt kê yếu tố.\n\n**Lỗi thường gặp:** Đọc kỹ mọi câu ngay từ đầu.', 'r60-1'),
('IELTS_6_0_READING', 'R60-2', E'## Hoàn thành đoạn tóm tắt\n\n- Đọc cả đoạn tóm tắt trước.\n- Đoán từ loại cần điền.\n- Tìm phần bài đọc tương ứng nhờ từ đồng nghĩa.\n\n**Ví dụ:** Passage: ''Mangroves protect coasts.'' Summary: Mangroves shield the ___.\n\ncoast(s).\n\n**Lỗi thường gặp:** Điền từ không có trong bài.', 'r60-2'),
('IELTS_6_0_LISTENING', 'L60-1', E'## Điền form và ghi chú\n\n- Viết đúng từ nghe được.\n- Tiêu đề ghi chú cho biết thứ tự bài nói.\n- Chú ý thông tin bị loại.\n\n**Ví dụ:** The roof was repaired, but the biggest cost was the windows.\n\nBiggest cost: windows.\n\n**Lỗi thường gặp:** Ghi ''roof'' vì nghe trước.', 'l60-1'),
('IELTS_6_0_LISTENING', 'L60-2', E'## Từ dẫn ý trong bài nói\n\n- First, Later: thời gian.\n- But, on the other hand: đối lập.\n- The main drawback is: nhược điểm.\n\n**Ví dụ:** The main drawback is the noise.\n\nNhược điểm: noise.\n\n**Lỗi thường gặp:** Bỏ lỡ từ dẫn ý.', 'l60-2'),
('IELTS_6_0_WRITING', 'W60-1', E'## Thì hoàn thành và từ mô tả xu hướng\n\n- Hiện tại hoàn thành nối quá khứ với hiện tại.\n- Quá khứ hoàn thành: trước một mốc quá khứ.\n- Tương lai hoàn thành: trước một mốc tương lai.\n\n**Ví dụ:** By 2010, sales had reached 5 million.\n\nhad reached vì trước mốc quá khứ.\n\n**Lỗi thường gặp:** Dùng quá khứ đơn với ''since''.', 'w60-1'),
('IELTS_6_0_WRITING', 'W60-2', E'## Chọn đặc điểm chính trong Task 1\n\n- Chọn xu hướng chung, cao nhất, thấp nhất.\n- Overview nêu 2-3 đặc điểm, không cần số.\n- Nhóm số liệu tương tự.\n\n**Ví dụ:** Overall, coal fell while solar rose fastest.\n\nHai đặc điểm chính.\n\n**Lỗi thường gặp:** Mô tả từng con số.', 'w60-2'),
('IELTS_6_0_WRITING', 'W60-3', E'## Liên kết trong đoạn văn\n\n- Dùng this/these để tránh lặp.\n- Đại từ they, it nối câu.\n- Từ đồng nghĩa và từ nối vừa đủ.\n\n**Ví dụ:** Many students work part-time. This helps them gain experience.\n\n''This'' chỉ việc đi làm thêm.\n\n**Lỗi thường gặp:** Đại từ không rõ chỉ cái gì.', 'w60-3'),
('IELTS_6_0_SPEAKING', 'S6-1', E'## Part 1: trả lời mở rộng\n\n- Trả lời thẳng câu hỏi trước.\n- Thêm một lý do.\n- Thêm ví dụ ngắn.\n\n**Ví dụ:** Yes, I love cooking, because it relaxes me. For example, I make soup at weekends.\n\nThẳng, lý do, ví dụ.\n\n**Lỗi thường gặp:** Trả lời chỉ một từ.', 's6-1'),
('IELTS_6_0_SPEAKING', 'S6-2', E'## Part 2: nói 2 phút theo cue card\n\n- Dùng 1 phút ghi 3-4 từ khóa.\n- Nói theo thứ tự các gạch đầu dòng.\n- Mở rộng bằng cảm xúc và ví dụ.\n\n**Ví dụ:** I''d like to talk about a park near my house, which I visit every Sunday.\n\nCâu mở rõ chủ đề.\n\n**Lỗi thường gặp:** Dừng sau 40 giây.', 's6-2'),
('IELTS_6_0_SPEAKING', 'S6-3', E'## Part 3: thảo luận và nêu ý kiến\n\n- Nêu ý kiến rồi giải thích.\n- So sánh quá khứ và hiện tại.\n- Đưa ví dụ từ xã hội.\n\n**Ví dụ:** I think cities need more parks, mainly because people have little space to exercise.\n\nÝ kiến kèm lý do.\n\n**Lỗi thường gặp:** Chỉ kể chuyện cá nhân.', 's6-3');

CREATE TEMP TABLE demo_lesson_vocabulary (lesson_code TEXT, block_id UUID, sense_id UUID, sort_order INT) ON COMMIT DROP;
INSERT INTO demo_lesson_vocabulary VALUES
('T1_W', '5281be52-2988-56e1-bbad-d6adcca66979', 'fd0989d6-c1cc-5770-9278-afe48bc40197', 1),
('T1_W', '5281be52-2988-56e1-bbad-d6adcca66979', '29140e0f-fd88-5896-9fad-c2c3177d699f', 2),
('T1_W', '5281be52-2988-56e1-bbad-d6adcca66979', '7a000000-0000-4000-8000-000000000009', 3),
('T1_W', '5281be52-2988-56e1-bbad-d6adcca66979', '34064f6f-2afa-5c25-bbe0-93898feca0a3', 4),
('T1_W', '5281be52-2988-56e1-bbad-d6adcca66979', 'dfab25b8-72be-5918-aab4-32afb5c288c7', 5),
('T1_W', '5281be52-2988-56e1-bbad-d6adcca66979', '698eeec0-6f90-59a2-b85c-15d25face9dc', 6),
('T2_W', '6149c180-6447-5cf8-ae9b-77591b3fd168', '3377619e-f2e9-5ad5-972a-342a2220030f', 1),
('T2_W', '6149c180-6447-5cf8-ae9b-77591b3fd168', 'fbf045e1-700a-5013-8c84-24613b7f07b0', 2),
('T2_W', '6149c180-6447-5cf8-ae9b-77591b3fd168', 'd5580270-892d-5a9c-abf7-58862e380ebe', 3),
('T2_W', '6149c180-6447-5cf8-ae9b-77591b3fd168', '698eeec0-6f90-59a2-b85c-15d25face9dc', 4),
('T2_W', '6149c180-6447-5cf8-ae9b-77591b3fd168', 'd251900d-cb83-5e03-b3c8-7637149970cb', 5),
('T2_W', '6149c180-6447-5cf8-ae9b-77591b3fd168', '988587b3-fed9-584d-bc48-188fa6bf3f52', 6),
('T1', '24937a0a-9d0b-51c9-bb5f-72aebc2f150b', 'fd0989d6-c1cc-5770-9278-afe48bc40197', 1),
('T1', '24937a0a-9d0b-51c9-bb5f-72aebc2f150b', '7a000000-0000-4000-8000-000000000007', 2),
('T1', '24937a0a-9d0b-51c9-bb5f-72aebc2f150b', '29140e0f-fd88-5896-9fad-c2c3177d699f', 3),
('T1', '24937a0a-9d0b-51c9-bb5f-72aebc2f150b', '48e5e439-6163-5fc3-9c99-71223d5fe02e', 4),
('T1', '24937a0a-9d0b-51c9-bb5f-72aebc2f150b', '51e82010-8a82-51d9-9f2d-3730acf3f272', 5),
('T1', '24937a0a-9d0b-51c9-bb5f-72aebc2f150b', '51f8d154-a269-5a6e-a66d-e0e88cb3d436', 6),
('T2', '777ad2fa-9882-590f-9efa-4f4a232f75ab', 'eeecf134-1d07-52f3-950d-821f694a752a', 1),
('T2', '777ad2fa-9882-590f-9efa-4f4a232f75ab', '41aaf5d4-d2da-534c-8df9-4fc7378d9aa4', 2),
('T2', '777ad2fa-9882-590f-9efa-4f4a232f75ab', '5c73146d-0840-5f30-a7a2-e04ed0611b17', 3),
('T2', '777ad2fa-9882-590f-9efa-4f4a232f75ab', 'c36d9ceb-bde0-52c2-8938-8ac6da3b05d1', 4),
('T2', '777ad2fa-9882-590f-9efa-4f4a232f75ab', 'ca7c43b3-9e7f-5906-8f22-e11dee71c43f', 5),
('T2', '777ad2fa-9882-590f-9efa-4f4a232f75ab', '7a000000-0000-4000-8000-000000000006', 6),
('LS1', '17b80cd7-f579-501d-a264-88764467d46b', '79db302e-cd0e-5598-a037-0659601c70f8', 1),
('LS1', '17b80cd7-f579-501d-a264-88764467d46b', 'd20b5f05-ce63-566a-ad31-3c54746ac2ef', 2),
('LS1', '17b80cd7-f579-501d-a264-88764467d46b', 'b0dd7fcf-b67a-5b9e-8b45-491c886abb3d', 3),
('LS1', '17b80cd7-f579-501d-a264-88764467d46b', 'ffde1090-2413-5dd7-8106-1183ec9862f3', 4),
('LS1', '17b80cd7-f579-501d-a264-88764467d46b', '4e4aca86-65a6-5250-a31a-9b4e5648b92a', 5),
('LS1', '17b80cd7-f579-501d-a264-88764467d46b', '7a000000-0000-4000-8000-000000000015', 6),
('LS2', 'cd5a3e1b-48cc-5211-a825-8ccac9845073', '89e7b128-afd9-5e7a-b100-c884206712e3', 1),
('LS2', 'cd5a3e1b-48cc-5211-a825-8ccac9845073', '2d350db2-af9b-59eb-affe-1bb687b5af85', 2),
('LS2', 'cd5a3e1b-48cc-5211-a825-8ccac9845073', '8d8a6d14-ab35-54cf-b7a1-0a1850b467dc', 3),
('LS2', 'cd5a3e1b-48cc-5211-a825-8ccac9845073', 'cd26f0e8-1848-5e6e-a3f8-5ddba274c279', 4),
('LS2', 'cd5a3e1b-48cc-5211-a825-8ccac9845073', 'fd21f7f0-8dcf-5a3a-a0e1-5eb19317ff63', 5),
('LS2', 'cd5a3e1b-48cc-5211-a825-8ccac9845073', '444b1b45-97d0-5071-9926-4078d71daa57', 6),
('W1', 'bfd1e280-012d-57db-83e8-6f20915fdff1', '727d567f-e8db-5101-b0bc-620ea8c288f4', 1),
('W1', 'bfd1e280-012d-57db-83e8-6f20915fdff1', 'defbb5cf-0cad-5fb1-9b1e-eea9d318a0bd', 2),
('W1', 'bfd1e280-012d-57db-83e8-6f20915fdff1', 'f9331d05-12dc-5a3e-b882-d440e06399ab', 3),
('W1', 'bfd1e280-012d-57db-83e8-6f20915fdff1', '715c7849-b23b-5e5b-9615-ae789efc4264', 4),
('W1', 'bfd1e280-012d-57db-83e8-6f20915fdff1', 'd18cd8e5-a37f-5202-a36f-50f5ae31ccc6', 5),
('W1', 'bfd1e280-012d-57db-83e8-6f20915fdff1', '2095f749-5133-50e5-8bbb-64e777683af0', 6),
('W2', 'bd306828-3823-582a-9732-f4823b42e847', '34064f6f-2afa-5c25-bbe0-93898feca0a3', 1),
('W2', 'bd306828-3823-582a-9732-f4823b42e847', 'dfab25b8-72be-5918-aab4-32afb5c288c7', 2),
('W2', 'bd306828-3823-582a-9732-f4823b42e847', 'd251900d-cb83-5e03-b3c8-7637149970cb', 3),
('W2', 'bd306828-3823-582a-9732-f4823b42e847', '7a000000-0000-4000-8000-000000000032', 4),
('W2', 'bd306828-3823-582a-9732-f4823b42e847', 'a9413359-f9e6-54e1-8a05-25f1123af5e5', 5),
('W2', 'bd306828-3823-582a-9732-f4823b42e847', '71ca79dd-91f4-5402-bff9-526193215182', 6),
('W3', '999d3ad5-e3a4-54a9-91a9-a927000a8f19', 'b552fd74-dbcc-5d5b-bea4-8dd040a4aad1', 1),
('W3', '999d3ad5-e3a4-54a9-91a9-a927000a8f19', '34064f6f-2afa-5c25-bbe0-93898feca0a3', 2),
('W3', '999d3ad5-e3a4-54a9-91a9-a927000a8f19', 'ee92bf37-7f91-5303-8972-595fd5801cee', 3),
('W3', '999d3ad5-e3a4-54a9-91a9-a927000a8f19', 'f2b2eb30-0131-5f40-9f04-0b15bc2ef915', 4),
('W3', '999d3ad5-e3a4-54a9-91a9-a927000a8f19', '2db56b74-f88f-54fc-891e-03b708cd1fd1', 5),
('W3', '999d3ad5-e3a4-54a9-91a9-a927000a8f19', 'ee26881d-1b9f-5ac1-9b97-355d6554ab98', 6),
('W4', '8ea85f3a-feb9-5ee3-b634-373891ddb0fb', '77388697-56ac-510b-a922-2f000b836bf3', 1),
('W4', '8ea85f3a-feb9-5ee3-b634-373891ddb0fb', '501230a4-7a93-5e18-aac3-461dbbf3486b', 2),
('W4', '8ea85f3a-feb9-5ee3-b634-373891ddb0fb', 'a9413359-f9e6-54e1-8a05-25f1123af5e5', 3),
('W4', '8ea85f3a-feb9-5ee3-b634-373891ddb0fb', '1438495a-0c0b-5254-931d-4b4617c9fabe', 4),
('W4', '8ea85f3a-feb9-5ee3-b634-373891ddb0fb', '911e35b0-32c4-50a7-9d4e-10e4bebe6ad0', 5),
('W4', '8ea85f3a-feb9-5ee3-b634-373891ddb0fb', '1a572b4a-eeb7-5c36-b2b5-51140c5fbde1', 6),
('W5', '16e5e276-481e-5266-8538-cabd347b4e83', '9063431e-5ec1-55b2-ae07-b04393a0bd44', 1),
('W5', '16e5e276-481e-5266-8538-cabd347b4e83', 'd18cd8e5-a37f-5202-a36f-50f5ae31ccc6', 2),
('W5', '16e5e276-481e-5266-8538-cabd347b4e83', 'ce08746e-7525-5a10-9605-f4c8d873ef95', 3),
('W5', '16e5e276-481e-5266-8538-cabd347b4e83', '5967953b-873c-5a42-95cf-e20f6f73a2aa', 4),
('W5', '16e5e276-481e-5266-8538-cabd347b4e83', '452d6524-b4d3-5f32-9adb-0387c32c422f', 5),
('W5', '16e5e276-481e-5266-8538-cabd347b4e83', 'd245378b-868d-5ec4-915b-b463ca803e44', 6),
('TF1', '08f4a46d-a6c3-512e-b638-b0e1b812bff2', 'b552fd74-dbcc-5d5b-bea4-8dd040a4aad1', 1),
('TF1', '08f4a46d-a6c3-512e-b638-b0e1b812bff2', 'ee92bf37-7f91-5303-8972-595fd5801cee', 2),
('TF1', '08f4a46d-a6c3-512e-b638-b0e1b812bff2', '86b90e27-355d-56ef-b84d-72c01ef6f610', 3),
('TF1', '08f4a46d-a6c3-512e-b638-b0e1b812bff2', 'ad5f00d5-2ba9-5582-859d-f3c4e446fe2b', 4),
('TF1', '08f4a46d-a6c3-512e-b638-b0e1b812bff2', 'f78aff29-3712-53ff-9540-9c79667a3113', 5),
('TF1', '08f4a46d-a6c3-512e-b638-b0e1b812bff2', '7e90bc1c-025a-5707-afd2-366bd89df8eb', 6),
('T1_L', 'd8a5fd1a-6002-5b2e-83f7-8138afa36c98', 'c6f53c59-dfc3-5df9-9229-3d7dc0d809ae', 1),
('T1_L', 'd8a5fd1a-6002-5b2e-83f7-8138afa36c98', 'e2709d16-16a4-51f8-810b-bad12b1a4ca5', 2),
('T1_L', 'd8a5fd1a-6002-5b2e-83f7-8138afa36c98', '52dd29d1-4e83-5216-828a-58fbaa6baaf2', 3),
('T1_L', 'd8a5fd1a-6002-5b2e-83f7-8138afa36c98', 'b283c704-29ce-5330-98c3-af1b253c409c', 4),
('T1_L', 'd8a5fd1a-6002-5b2e-83f7-8138afa36c98', 'c4ec2aeb-bb3e-5338-a532-f27f508b64e1', 5),
('T1_L', 'd8a5fd1a-6002-5b2e-83f7-8138afa36c98', '21a65b28-fb55-5366-bc0c-2d48a88e6960', 6),
('T2_L', '5740a7d2-58f1-5baa-a871-5bf8972dccea', '444b1b45-97d0-5071-9926-4078d71daa57', 1),
('T2_L', '5740a7d2-58f1-5baa-a871-5bf8972dccea', 'c2a8a97b-4ae8-5b1b-82fe-49516746677f', 2),
('T2_L', '5740a7d2-58f1-5baa-a871-5bf8972dccea', '7cfb65eb-7b10-5e99-9a67-9bc6a24c3e05', 3),
('T2_L', '5740a7d2-58f1-5baa-a871-5bf8972dccea', '3e013cde-ebbf-5a0c-8fea-a24a02243aff', 4),
('T2_L', '5740a7d2-58f1-5baa-a871-5bf8972dccea', '617c728e-5aef-5ab1-bd5e-f5f5bcd0be64', 5),
('T2_L', '5740a7d2-58f1-5baa-a871-5bf8972dccea', 'e2709d16-16a4-51f8-810b-bad12b1a4ca5', 6),
('PM1', 'ece6285c-9729-553f-8c77-7bddf177a543', '7420eed9-ba80-5bbf-a62e-d90123c24d99', 1),
('PM1', 'ece6285c-9729-553f-8c77-7bddf177a543', '7e90bc1c-025a-5707-afd2-366bd89df8eb', 2),
('PM1', 'ece6285c-9729-553f-8c77-7bddf177a543', 'e57ffd4c-f4ac-57fd-a63c-c09bb9a2b27f', 3),
('PM1', 'ece6285c-9729-553f-8c77-7bddf177a543', '2b067fc2-5feb-5206-98c9-744f1caa821f', 4),
('PM1', 'ece6285c-9729-553f-8c77-7bddf177a543', '86b90e27-355d-56ef-b84d-72c01ef6f610', 5),
('PM1', 'ece6285c-9729-553f-8c77-7bddf177a543', '3b2708ef-fd8a-5b18-b988-9ce05d684cb7', 6),
('PM2', 'dc6e58ab-14bc-5645-a6ec-3ec5b3539212', '8f7679be-c2c4-5f1c-8fb3-b4a97c62516d', 1),
('PM2', 'dc6e58ab-14bc-5645-a6ec-3ec5b3539212', '0e69227c-3883-54eb-b26f-909e1f4787ab', 2),
('PM2', 'dc6e58ab-14bc-5645-a6ec-3ec5b3539212', '7a000000-0000-4000-8000-000000000032', 3),
('PM2', 'dc6e58ab-14bc-5645-a6ec-3ec5b3539212', '55b23d2b-2271-5c6a-9ad5-a6c14b21e11d', 4),
('PM2', 'dc6e58ab-14bc-5645-a6ec-3ec5b3539212', 'e5b78704-ca93-5ffe-bba0-c00b485c6070', 5),
('PM2', 'dc6e58ab-14bc-5645-a6ec-3ec5b3539212', '0265d7dd-02d5-5072-8406-1ce8f1d8e65c', 6),
('PS1', 'a032a740-b461-5853-a73d-d125eccc8ed7', 'c2a8a97b-4ae8-5b1b-82fe-49516746677f', 1),
('PS1', 'a032a740-b461-5853-a73d-d125eccc8ed7', 'c4ec2aeb-bb3e-5338-a532-f27f508b64e1', 2),
('PS1', 'a032a740-b461-5853-a73d-d125eccc8ed7', '698eeec0-6f90-59a2-b85c-15d25face9dc', 3),
('PS1', 'a032a740-b461-5853-a73d-d125eccc8ed7', '3308e16b-813d-58c6-88c8-f28005e23b08', 4),
('PS1', 'a032a740-b461-5853-a73d-d125eccc8ed7', 'dddb0e94-ab4a-5468-bef9-5d5751d74a3f', 5),
('PS1', 'a032a740-b461-5853-a73d-d125eccc8ed7', '7a000000-0000-4000-8000-000000000005', 6),
('PS2', '2fddf607-eafc-5b92-bd29-a973a37c232d', '682f2042-fd88-5b2a-abf0-3c1382632df8', 1),
('PS2', '2fddf607-eafc-5b92-bd29-a973a37c232d', '03abdb22-d6b8-5652-96ce-1a65099cbec7', 2),
('PS2', '2fddf607-eafc-5b92-bd29-a973a37c232d', 'e1bfc743-d351-54e1-b3d8-f5ad24f5cfaa', 3),
('PS2', '2fddf607-eafc-5b92-bd29-a973a37c232d', 'd20b5f05-ce63-566a-ad31-3c54746ac2ef', 4),
('PS2', '2fddf607-eafc-5b92-bd29-a973a37c232d', '727d567f-e8db-5101-b0bc-620ea8c288f4', 5),
('PS2', '2fddf607-eafc-5b92-bd29-a973a37c232d', '55b23d2b-2271-5c6a-9ad5-a6c14b21e11d', 6),
('R60-1', 'c19bcc3d-4ec0-5cee-91f8-3bc7ccdb571b', '3ff89741-da1c-5c92-9a43-42ed832a4448', 1),
('R60-1', 'c19bcc3d-4ec0-5cee-91f8-3bc7ccdb571b', 'ee26881d-1b9f-5ac1-9b97-355d6554ab98', 2),
('R60-1', 'c19bcc3d-4ec0-5cee-91f8-3bc7ccdb571b', 'f46884b1-305c-5610-a9d2-1539e5ca76fc', 3),
('R60-1', 'c19bcc3d-4ec0-5cee-91f8-3bc7ccdb571b', 'e47d56e0-7ac7-54b5-91b1-9fe5a0632f3f', 4),
('R60-1', 'c19bcc3d-4ec0-5cee-91f8-3bc7ccdb571b', '2095f749-5133-50e5-8bbb-64e777683af0', 5),
('R60-1', 'c19bcc3d-4ec0-5cee-91f8-3bc7ccdb571b', '4a14cb2b-f677-519c-be25-5d1630f5c608', 6),
('R60-2', 'e96db249-8e70-5fe8-9d71-e247ed5c1440', '5c73146d-0840-5f30-a7a2-e04ed0611b17', 1),
('R60-2', 'e96db249-8e70-5fe8-9d71-e247ed5c1440', '64078d5a-7826-5f79-ac4b-becd19b70503', 2),
('R60-2', 'e96db249-8e70-5fe8-9d71-e247ed5c1440', 'd5580270-892d-5a9c-abf7-58862e380ebe', 3),
('R60-2', 'e96db249-8e70-5fe8-9d71-e247ed5c1440', '7c6e9623-5103-541e-8457-bee99c96452c', 4),
('R60-2', 'e96db249-8e70-5fe8-9d71-e247ed5c1440', '41aaf5d4-d2da-534c-8df9-4fc7378d9aa4', 5),
('R60-2', 'e96db249-8e70-5fe8-9d71-e247ed5c1440', 'a9651eed-2937-5935-8db7-a1ddf8bde859', 6),
('L60-1', '9976a001-2a6d-5617-907e-7ba1364dc311', 'fb3743f6-98c5-53d6-8465-a307bc02b56f', 1),
('L60-1', '9976a001-2a6d-5617-907e-7ba1364dc311', '7a000000-0000-4000-8000-000000000027', 2),
('L60-1', '9976a001-2a6d-5617-907e-7ba1364dc311', '48b8baa7-105d-5d92-b08d-cdcc97f8b521', 3),
('L60-1', '9976a001-2a6d-5617-907e-7ba1364dc311', 'f8163e92-21be-5cc1-ab44-8446391af84f', 4),
('L60-1', '9976a001-2a6d-5617-907e-7ba1364dc311', 'b0042e6d-d0d4-59de-be5f-8fb8d1eae839', 5),
('L60-1', '9976a001-2a6d-5617-907e-7ba1364dc311', 'fb90e74a-e646-5659-a772-361222367a90', 6),
('L60-2', 'b3907a3c-5f7a-541a-b090-b41b0ef0b5ad', '7a000000-0000-4000-8000-000000000032', 1),
('L60-2', 'b3907a3c-5f7a-541a-b090-b41b0ef0b5ad', 'd251900d-cb83-5e03-b3c8-7637149970cb', 2),
('L60-2', 'b3907a3c-5f7a-541a-b090-b41b0ef0b5ad', '7a000000-0000-4000-8000-000000000009', 3),
('L60-2', 'b3907a3c-5f7a-541a-b090-b41b0ef0b5ad', '988587b3-fed9-584d-bc48-188fa6bf3f52', 4),
('L60-2', 'b3907a3c-5f7a-541a-b090-b41b0ef0b5ad', 'ad5f00d5-2ba9-5582-859d-f3c4e446fe2b', 5),
('L60-2', 'b3907a3c-5f7a-541a-b090-b41b0ef0b5ad', 'ee0fcad1-f811-59bd-bbf9-32a21f7afbd7', 6),
('W60-1', 'fd91792a-f34f-5d0f-bd93-14167387a484', '47920b5a-f68d-5cd5-a83b-b2d35f054af0', 1),
('W60-1', 'fd91792a-f34f-5d0f-bd93-14167387a484', '50788bb6-8ebb-5a95-8b5e-8e3608eb8f1a', 2),
('W60-1', 'fd91792a-f34f-5d0f-bd93-14167387a484', '715c7849-b23b-5e5b-9615-ae789efc4264', 3),
('W60-1', 'fd91792a-f34f-5d0f-bd93-14167387a484', 'b4eb2c19-ae22-57ef-835b-666c2574daf2', 4),
('W60-1', 'fd91792a-f34f-5d0f-bd93-14167387a484', 'f44c1640-1dba-5f00-9584-2af13c2ff67d', 5),
('W60-1', 'fd91792a-f34f-5d0f-bd93-14167387a484', '4b5c7b4c-7e3a-5254-9bea-c66900cd30a5', 6),
('W60-2', '93320fc5-28dc-543d-b860-225f69e39146', '8f2c42b5-3114-5972-8c31-d765e6e0d15a', 1),
('W60-2', '93320fc5-28dc-543d-b860-225f69e39146', 'b6ffdca5-9e07-51c4-9515-1a6b9ea239c4', 2),
('W60-2', '93320fc5-28dc-543d-b860-225f69e39146', 'defbb5cf-0cad-5fb1-9b1e-eea9d318a0bd', 3),
('W60-2', '93320fc5-28dc-543d-b860-225f69e39146', 'ea95aa0a-00a8-5c23-963c-4041d936901f', 4),
('W60-2', '93320fc5-28dc-543d-b860-225f69e39146', 'ce08746e-7525-5a10-9605-f4c8d873ef95', 5),
('W60-2', '93320fc5-28dc-543d-b860-225f69e39146', '22dd0928-02de-53cd-bc5b-1031e37b0be1', 6),
('W60-3', 'e3c93472-8167-5955-b93c-77be43368aa5', '77388697-56ac-510b-a922-2f000b836bf3', 1),
('W60-3', 'e3c93472-8167-5955-b93c-77be43368aa5', 'a9413359-f9e6-54e1-8a05-25f1123af5e5', 2),
('W60-3', 'e3c93472-8167-5955-b93c-77be43368aa5', '911e35b0-32c4-50a7-9d4e-10e4bebe6ad0', 3),
('W60-3', 'e3c93472-8167-5955-b93c-77be43368aa5', '1438495a-0c0b-5254-931d-4b4617c9fabe', 4),
('W60-3', 'e3c93472-8167-5955-b93c-77be43368aa5', '501230a4-7a93-5e18-aac3-461dbbf3486b', 5),
('W60-3', 'e3c93472-8167-5955-b93c-77be43368aa5', 'ee0fcad1-f811-59bd-bbf9-32a21f7afbd7', 6),
('S6-1', '89f375d3-837c-52fc-aee2-64a5a252f710', '5246665a-1caa-5f0a-b897-05c925c0d4fc', 1),
('S6-1', '89f375d3-837c-52fc-aee2-64a5a252f710', 'f5956f17-46df-5cea-bc74-5d3d94361ac3', 2),
('S6-1', '89f375d3-837c-52fc-aee2-64a5a252f710', '3e013cde-ebbf-5a0c-8fea-a24a02243aff', 3),
('S6-1', '89f375d3-837c-52fc-aee2-64a5a252f710', '89e7b128-afd9-5e7a-b100-c884206712e3', 4),
('S6-1', '89f375d3-837c-52fc-aee2-64a5a252f710', 'ce65074d-bd2a-52bf-99a2-37f85b60e294', 5),
('S6-1', '89f375d3-837c-52fc-aee2-64a5a252f710', '03d3f19e-55a4-5600-88f6-50736bafa28e', 6),
('S6-2', '409d169a-be48-5c4f-a446-7d98d05368dd', 'e2709d16-16a4-51f8-810b-bad12b1a4ca5', 1),
('S6-2', '409d169a-be48-5c4f-a446-7d98d05368dd', 'b283c704-29ce-5330-98c3-af1b253c409c', 2),
('S6-2', '409d169a-be48-5c4f-a446-7d98d05368dd', '52dd29d1-4e83-5216-828a-58fbaa6baaf2', 3),
('S6-2', '409d169a-be48-5c4f-a446-7d98d05368dd', 'c4ec2aeb-bb3e-5338-a532-f27f508b64e1', 4),
('S6-2', '409d169a-be48-5c4f-a446-7d98d05368dd', 'c2a8a97b-4ae8-5b1b-82fe-49516746677f', 5),
('S6-2', '409d169a-be48-5c4f-a446-7d98d05368dd', '51f8d154-a269-5a6e-a66d-e0e88cb3d436', 6),
('S6-3', 'aca4e061-2913-569c-b3a4-54298af62847', 'dfab25b8-72be-5918-aab4-32afb5c288c7', 1),
('S6-3', 'aca4e061-2913-569c-b3a4-54298af62847', '71ca79dd-91f4-5402-bff9-526193215182', 2),
('S6-3', 'aca4e061-2913-569c-b3a4-54298af62847', '29140e0f-fd88-5896-9fad-c2c3177d699f', 3),
('S6-3', 'aca4e061-2913-569c-b3a4-54298af62847', '51e82010-8a82-51d9-9f2d-3730acf3f272', 4),
('S6-3', 'aca4e061-2913-569c-b3a4-54298af62847', '4f8c8cd7-d34b-5368-b5b4-e7a4538989bc', 5),
('S6-3', 'aca4e061-2913-569c-b3a4-54298af62847', 'f1b5462c-f64b-50f8-a47c-6d69339082c4', 6);

CREATE TEMP TABLE demo_targets ON COMMIT DROP AS
SELECT l.id AS lesson_id, d.lesson_code, d.summary, d.file_stem
FROM demo_lesson_content d
JOIN courses c ON c.code = 'IELTS_6_0'
JOIN topics t ON t.course_id = c.id AND t.code = d.topic_code
JOIN lessons l ON l.topic_id = t.id AND l.code = d.lesson_code;

UPDATE lessons l SET summary_markdown = d.summary
FROM demo_targets d WHERE l.id = d.lesson_id AND coalesce(l.summary_markdown, '') = '';

-- The placeholder links never opened; the real files below take their place.
DELETE FROM lesson_resources r USING demo_targets d
WHERE r.lesson_id = d.lesson_id AND r.url LIKE 'https://example.com/%';

INSERT INTO lesson_resources (lesson_id, resource_type, title, file_key, sort_order)
SELECT d.lesson_id, f.resource_type, f.title, 'lesson-document/demo-seed-261201/' || d.file_stem || f.suffix,
       f.position + (SELECT coalesce(max(r.sort_order), 0) FROM lesson_resources r
                     WHERE r.lesson_id = d.lesson_id AND r.resource_type = f.resource_type)
FROM demo_targets d
CROSS JOIN (VALUES ('SLIDE', 'Slide bài giảng', '-slide.pdf', 1),
                   ('DOCUMENT', 'Tài liệu 1: Giáo trình', '-handout.pdf', 1),
                   ('DOCUMENT', 'Tài liệu 2: Bài tập luyện thêm', '-practice.pdf', 2)) AS f(resource_type, title, suffix, position)
WHERE NOT EXISTS (SELECT 1 FROM lesson_resources r
                  WHERE r.lesson_id = d.lesson_id AND r.file_key = 'lesson-document/demo-seed-261201/' || d.file_stem || f.suffix);

INSERT INTO lesson_blocks (id, lesson_id, sort_order, block_type)
SELECT DISTINCT v.block_id, d.lesson_id,
       (SELECT coalesce(max(b.sort_order), 0) + 1 FROM lesson_blocks b WHERE b.lesson_id = d.lesson_id), 'VOCABULARY'
FROM demo_lesson_vocabulary v JOIN demo_targets d ON d.lesson_code = v.lesson_code
WHERE NOT EXISTS (SELECT 1 FROM lesson_blocks b WHERE b.lesson_id = d.lesson_id AND b.block_type = 'VOCABULARY');

-- Only the blocks created by this seed are refilled; a vocabulary block an author made is left alone.
DELETE FROM lesson_block_vocabulary WHERE block_id IN (SELECT block_id FROM demo_lesson_vocabulary);
INSERT INTO lesson_block_vocabulary (block_id, vocabulary_sense_id, sort_order)
SELECT v.block_id, v.sense_id, v.sort_order
FROM demo_lesson_vocabulary v JOIN lesson_blocks b ON b.id = v.block_id;

-- A topic in a course needs a topic test (V115). Guarded on its own, as the topic may exist already.
DO $$
DECLARE
    topic UUID;
    point UUID;
BEGIN
    SELECT id INTO topic FROM topics WHERE code = 'IELTS_6_0_SPEAKING';
    IF topic IS NULL OR EXISTS (SELECT 1 FROM content_packages WHERE code = 'SPK-TT-IELTS60') THEN RETURN; END IF;
    SELECT id INTO STRICT point FROM knowledge_points WHERE code = 'S55_PART1_FAMILIAR_ANSWERS';
    PERFORM pg_temp.demo_question('85fafd42-37a3-5fb5-9103-ef92edad26dd', 'dd7248cd-09cc-54cc-8972-93b5964b2a90', 'MULTIPLE_CHOICE', 'SPEAKING',
        'The examiner asks: "What do you do in your free time?" Which answer is the most complete?', '[{"optionKey": "A", "content": "Reading.", "sortOrder": 1}, {"optionKey": "B", "content": "I usually read, because it helps me relax after work.", "sortOrder": 2}, {"optionKey": "C", "content": "Free time is important.", "sortOrder": 3}]'::jsonb, '{"type": "CHOICE", "correct": "B"}'::jsonb, point, NULL);
    SELECT id INTO STRICT point FROM knowledge_points WHERE code = 'S60_FLUENCY_COHERENCE';
    PERFORM pg_temp.demo_question('4a8ea165-f43d-5063-a14b-7fc22b3dae88', '2f56892c-f3aa-5391-a82a-7575cdabc699', 'MULTIPLE_CHOICE', 'SPEAKING',
        'In Part 2, you have not finished and there is time left. What is the best thing to do?', '[{"optionKey": "A", "content": "Add an example or say how you felt.", "sortOrder": 1}, {"optionKey": "B", "content": "Stop and wait in silence.", "sortOrder": 2}, {"optionKey": "C", "content": "Repeat the question on the card.", "sortOrder": 3}]'::jsonb, '{"type": "CHOICE", "correct": "A"}'::jsonb, point, NULL);
    SELECT id INTO STRICT point FROM knowledge_points WHERE code = 'S60_SPEAKING_VOCABULARY';
    PERFORM pg_temp.demo_question('3ce6fd50-3ce8-5cd0-8afd-588a48eb70ee', 'dbff559c-8186-593e-87ac-369dd3a53e89', 'MULTIPLE_CHOICE', 'SPEAKING',
        'Which sentence compares the past with the present?', '[{"optionKey": "A", "content": "I like parks.", "sortOrder": 1}, {"optionKey": "B", "content": "Parks are near my house.", "sortOrder": 2}, {"optionKey": "C", "content": "People used to walk more than they do today.", "sortOrder": 3}]'::jsonb, '{"type": "CHOICE", "correct": "C"}'::jsonb, point, NULL);
    SELECT id INTO STRICT point FROM knowledge_points WHERE code = 'S60_SPEAKING_VOCABULARY';
    PERFORM pg_temp.demo_question('e5e4b3f1-ceb1-534f-b092-463d299c4789', '0992fa66-4571-5c99-9456-913ed1e054ef', 'MULTIPLE_CHOICE', 'SPEAKING',
        'You cannot remember the word "umbrella". What should you say?', '[{"optionKey": "A", "content": "Nothing, and wait for help.", "sortOrder": 1}, {"optionKey": "B", "content": "It is the thing you hold over your head when it rains.", "sortOrder": 2}, {"optionKey": "C", "content": "Next question, please.", "sortOrder": 3}]'::jsonb, '{"type": "CHOICE", "correct": "B"}'::jsonb, point, NULL);
    INSERT INTO content_packages (id, code, title, package_type, topic_id, status)
    VALUES ('500a84bf-6607-54a4-ab88-1512b25a6b46', 'SPK-TT-IELTS60', 'Bài kiểm tra cuối chặng Speaking: Part 1, 2 và 3', 'TOPIC_TEST', topic, 'PUBLISHED');
    INSERT INTO content_package_versions (id, package_id, version_number, status, rules, schema_version, published_at)
    VALUES ('72334c6a-3c89-570f-9ffa-9343b1dc0378', '500a84bf-6607-54a4-ab88-1512b25a6b46', 1, 'PUBLISHED', '{}', 1, CURRENT_TIMESTAMP);
    UPDATE content_packages SET current_published_version_id = '72334c6a-3c89-570f-9ffa-9343b1dc0378' WHERE id = '500a84bf-6607-54a4-ab88-1512b25a6b46';
    INSERT INTO content_sections (id, package_version_id, title, skill, sort_order) VALUES ('048f396e-e653-55e9-9126-70f7f7a30435', '72334c6a-3c89-570f-9ffa-9343b1dc0378', 'Bài kiểm tra cuối chặng Speaking: Part 1, 2 và 3', 'SPEAKING', 1);
    INSERT INTO section_questions (id, section_id, question_version_id, sort_order, max_score)
    SELECT gen_random_uuid(), '048f396e-e653-55e9-9126-70f7f7a30435', item.id, item.position, 1.0
    FROM unnest(ARRAY['dd7248cd-09cc-54cc-8972-93b5964b2a90', '2f56892c-f3aa-5391-a82a-7575cdabc699', 'dbff559c-8186-593e-87ac-369dd3a53e89', '0992fa66-4571-5c99-9456-913ed1e054ef']::uuid[]) WITH ORDINALITY AS item(id, position);
END $$;

-- Two lessons had no practice set.
DO $$
DECLARE
    lesson UUID;
    point UUID;
BEGIN
    SELECT l.id INTO lesson FROM lessons l JOIN topics t ON t.id = l.topic_id WHERE t.code = 'TREES_WRITING' AND l.code = 'T2_W';
    IF lesson IS NULL OR EXISTS (SELECT 1 FROM content_packages WHERE code = 'DEMO-LESSON-PS-T2_W') THEN RETURN; END IF;
    SELECT knowledge_point_id INTO point FROM lesson_knowledge_points WHERE lesson_id = lesson ORDER BY knowledge_point_id LIMIT 1;
    IF point IS NULL THEN RETURN; END IF;
    PERFORM pg_temp.demo_question('58fe6449-406d-530b-9c71-8fe4d69fe1dd', '03947e4c-4049-50b4-a03e-563302b759bf', 'MULTIPLE_CHOICE', 'WRITING', 'Give one argument for and one against tourism in forests.',
        '[{"optionKey": "A", "content": "Chỉ bàn một phía.", "sortOrder": 1}, {"optionKey": "B", "content": "For: income. Against: damage to plants.", "sortOrder": 2}, {"optionKey": "C", "content": "None of these.", "sortOrder": 3}]'::jsonb, '{"type": "CHOICE", "correct": "B"}'::jsonb, point, NULL);
    PERFORM pg_temp.demo_question('b94ffc7e-8432-5f1a-ab6d-e11faeb70a1f', '07874243-f966-5020-b3dc-1c6b4556bb37', 'MULTIPLE_CHOICE', 'WRITING', 'Write one sentence giving your own opinion.',
        '[{"optionKey": "A", "content": "Chỉ bàn một phía.", "sortOrder": 1}, {"optionKey": "B", "content": "None of these.", "sortOrder": 2}, {"optionKey": "C", "content": "e.g. In my view, tourism is positive if it is limited.", "sortOrder": 3}]'::jsonb, '{"type": "CHOICE", "correct": "C"}'::jsonb, point, NULL);
    PERFORM pg_temp.demo_question('90786e53-c857-5ebc-8a3e-6893f4667e00', '346e5f4f-37c6-5442-afec-82f62c9036a0', 'MULTIPLE_CHOICE', 'WRITING', 'Which statement is right for this lesson?',
        '[{"optionKey": "A", "content": "Mỗi quan điểm một đoạn riêng.", "sortOrder": 1}, {"optionKey": "B", "content": "Chỉ bàn một phía.", "sortOrder": 2}, {"optionKey": "C", "content": "None of these.", "sortOrder": 3}]'::jsonb, '{"type": "CHOICE", "correct": "A"}'::jsonb, point, NULL);
    PERFORM pg_temp.demo_practice_set('aa6b8069-35ea-5eac-9ddd-001cf46e4576', '2740c114-35b0-52e9-a41d-86716ff11168', '21bb8633-a37b-5c7b-b5c1-ea4d99c702b7',
        'DEMO-LESSON-PS-T2_W', 'Luyện tập: Rừng và mùa lá đổi màu — Writing', lesson, 'WRITING', ARRAY['03947e4c-4049-50b4-a03e-563302b759bf', '07874243-f966-5020-b3dc-1c6b4556bb37', '346e5f4f-37c6-5442-afec-82f62c9036a0']::uuid[]);
END $$;

DO $$
DECLARE
    lesson UUID;
    point UUID;
BEGIN
    SELECT l.id INTO lesson FROM lessons l JOIN topics t ON t.id = l.topic_id WHERE t.code = 'TREES_LISTENING' AND l.code = 'T2_L';
    IF lesson IS NULL OR EXISTS (SELECT 1 FROM content_packages WHERE code = 'DEMO-LESSON-PS-T2_L') THEN RETURN; END IF;
    SELECT knowledge_point_id INTO point FROM lesson_knowledge_points WHERE lesson_id = lesson ORDER BY knowledge_point_id LIMIT 1;
    IF point IS NULL THEN RETURN; END IF;
    PERFORM pg_temp.demo_question('090076e0-7cc7-5cfb-b7ef-af88f1723b58', '97e843b6-e5ed-5765-84c8-71bf35f93f04', 'MULTIPLE_CHOICE', 'LISTENING', '''the thirtieth of June'' - write the date.',
        '[{"optionKey": "A", "content": "Nhầm 15 và 50.", "sortOrder": 1}, {"optionKey": "B", "content": "30 June.", "sortOrder": 2}, {"optionKey": "C", "content": "None of these.", "sortOrder": 3}]'::jsonb, '{"type": "CHOICE", "correct": "B"}'::jsonb, point, NULL);
    PERFORM pg_temp.demo_question('80db1a0f-a4f1-5fa4-85e6-9c90579d517e', 'bdf3c60a-7d76-5918-b6cd-ba9be85a4598', 'MULTIPLE_CHOICE', 'LISTENING', '''thirteen pounds'' - write the price.',
        '[{"optionKey": "A", "content": "Nhầm 15 và 50.", "sortOrder": 1}, {"optionKey": "B", "content": "None of these.", "sortOrder": 2}, {"optionKey": "C", "content": "13 pounds.", "sortOrder": 3}]'::jsonb, '{"type": "CHOICE", "correct": "C"}'::jsonb, point, NULL);
    PERFORM pg_temp.demo_question('a08820f3-3e46-5f02-b53b-35c20bd5630d', '5da73b79-cd01-5e94-8dd1-93644d96a279', 'MULTIPLE_CHOICE', 'LISTENING', 'Which statement is right for this lesson?',
        '[{"optionKey": "A", "content": "Số và ngày đi kèm thứ tự hoặc đơn vị.", "sortOrder": 1}, {"optionKey": "B", "content": "Nhầm 15 và 50.", "sortOrder": 2}, {"optionKey": "C", "content": "None of these.", "sortOrder": 3}]'::jsonb, '{"type": "CHOICE", "correct": "A"}'::jsonb, point, NULL);
    PERFORM pg_temp.demo_practice_set('64ce7f95-d412-5efe-b2a3-8aadecb41527', '4867a92b-aba7-5a78-9317-d304329420f6', '1b366ba3-22dd-5532-a104-868c405be995',
        'DEMO-LESSON-PS-T2_L', 'Luyện tập: Rừng và mùa lá đổi màu — Listening', lesson, 'LISTENING', ARRAY['97e843b6-e5ed-5765-84c8-71bf35f93f04', 'bdf3c60a-7d76-5918-b6cd-ba9be85a4598', '5da73b79-cd01-5e94-8dd1-93644d96a279']::uuid[]);
END $$;
