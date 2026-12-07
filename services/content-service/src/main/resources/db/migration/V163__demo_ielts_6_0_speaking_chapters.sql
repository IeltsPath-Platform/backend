-- IELTS 6.0 Speaking: four more chặng after "Speaking: Part 1, 2 và 3". Part 1 topics, the Part 2 long turn, Part 3
-- discussion, then vocabulary and pronunciation. Each chặng has four lessons and a final test. A lesson has a summary, a
-- theory block, an exercise of two questions, a practice set of three questions and a recording practice set.
-- This is AI-authored demo content: it requires review by an IELTS-qualified examiner before it is shown to learners as
-- definitive teaching material.
-- The lessons use the existing speaking knowledge points; no knowledge point is added. Every step is skipped when the
-- first new chặng already exists, so a database that was filled by hand ends up the same as an empty one.

CREATE FUNCTION pg_temp.speaking_question(question UUID, version UUID, qtype TEXT, stem TEXT, options JSONB,
                                          spec JSONB, point_id UUID, explanation TEXT) RETURNS VOID LANGUAGE plpgsql AS $fn$
DECLARE
    question_no BIGINT;
BEGIN
    UPDATE code_counters SET next_number = next_number + 1
    WHERE code_kind = 'QUESTION' AND scope_key = '' RETURNING next_number - 1 INTO question_no;
    -- Codes follow creation order, so each question records its own creation time, not the transaction's.
    INSERT INTO questions (id, question_type, skill, purpose, status, code, created_at)
    VALUES (question, qtype, 'SPEAKING', 'LEARNING', 'PUBLISHED', 'Q-' || lpad(question_no::text, 6, '0'), clock_timestamp());
    INSERT INTO question_versions (id, question_id, version_number, stem, options, answer_spec, schema_version,
                                   explanation, difficulty, status)
    VALUES (version, question, 1, stem, options, spec, 1, explanation, 'MEDIUM', 'PUBLISHED');
    UPDATE questions SET current_published_version_id = version WHERE id = question;
    INSERT INTO question_knowledge_points (question_version_id, knowledge_point_id, weight) VALUES (version, point_id, 1.0);
END $fn$;

CREATE FUNCTION pg_temp.speaking_package(package UUID, version UUID, section UUID, set_code TEXT, set_title TEXT,
                                         set_type TEXT, lesson UUID, topic UUID, question_versions_in UUID[]) RETURNS VOID
    LANGUAGE plpgsql AS $fn$
BEGIN
    INSERT INTO content_packages (id, code, title, package_type, topic_id, lesson_id, status)
    VALUES (package, set_code, set_title, set_type, topic, lesson, 'PUBLISHED');
    INSERT INTO content_package_versions (id, package_id, version_number, status, rules, schema_version, published_at)
    VALUES (version, package, 1, 'PUBLISHED', '{}', 1, CURRENT_TIMESTAMP);
    UPDATE content_packages SET current_published_version_id = version WHERE id = package;
    INSERT INTO content_sections (id, package_version_id, title, skill, sort_order) VALUES (section, version, set_title, 'SPEAKING', 1);
    INSERT INTO section_questions (id, section_id, question_version_id, sort_order, max_score)
    SELECT gen_random_uuid(), section, item.id, item.position, 1.0
    FROM unnest(question_versions_in) WITH ORDINALITY AS item(id, position);
END $fn$;

DO $$
DECLARE
    course UUID;
    point UUID;
BEGIN
    SELECT id INTO course FROM courses WHERE code = 'IELTS_6_0';
    IF course IS NULL OR EXISTS (SELECT 1 FROM topics WHERE code = 'IELTS_6_0_SPEAKING_PART1') THEN RETURN; END IF;

    -- Speaking Part 1: chủ đề quen thuộc
    INSERT INTO topics (id, code, name, sort_order, status, skill, course_id, description)
    VALUES ('e3ba39d7-b46d-51a0-809f-0cf6a532c73a', 'IELTS_6_0_SPEAKING_PART1', 'Speaking Part 1: chủ đề quen thuộc', 613, 'ACTIVE', 'SPEAKING', course, 'Trả lời tự nhiên các câu hỏi về bản thân, thói quen và kế hoạch.');

    -- S6-4
    SELECT id INTO STRICT point FROM knowledge_points WHERE code = 'S55_PART1_FAMILIAR_ANSWERS';
    INSERT INTO lessons (id, topic_id, code, title, summary, summary_markdown, sort_order, status, estimated_minutes)
    VALUES ('80ed5a43-7a17-53f3-aff6-3f25a228b389', 'e3ba39d7-b46d-51a0-809f-0cf6a532c73a', 'S6-4', 'Part 1: giới thiệu bản thân và quê hương', 'Trả lời thẳng câu hỏi trước.', E'## Part 1: giới thiệu bản thân và quê hương\n\n- Trả lời thẳng câu hỏi trước.\n- Thêm một chi tiết cụ thể (nơi, ngành, lý do).\n- Dùng "because" để nối lý do.\n\n**Ví dụ:** I''m a second-year student, majoring in marketing at a university in Hanoi.', 1, 'PUBLISHED', 10);
    INSERT INTO lesson_knowledge_points (lesson_id, knowledge_point_id) VALUES ('80ed5a43-7a17-53f3-aff6-3f25a228b389', point);
    INSERT INTO lesson_blocks (lesson_id, sort_order, block_type, text_content) VALUES ('80ed5a43-7a17-53f3-aff6-3f25a228b389', 1, 'TEXT', E'Part 1 mở đầu bằng các câu quen thuộc về việc học, công việc và quê hương. Đừng trả lời một từ: hãy trả lời thẳng câu hỏi rồi thêm một chi tiết cụ thể. Các cụm hữu ích: "I''m currently...", "I come from...", "What I like most about it is...".\n\nVí dụ: I''m a second-year student, majoring in marketing at a university in Hanoi.');
    INSERT INTO lesson_blocks (id, lesson_id, sort_order, block_type) VALUES ('2e12cabd-69f5-50b6-8ce4-00e7a98d37e5', '80ed5a43-7a17-53f3-aff6-3f25a228b389', 2, 'EXERCISE');
    PERFORM pg_temp.speaking_question('8941f9fb-fa84-5ddc-9c88-8c6d2dbad0f0', 'e76bfc3d-0ae9-5fab-a6c1-697bd198b452', 'MULTIPLE_CHOICE', 'The examiner asks: "Do you work or are you a student?" Which answer is best?',
        '[{"optionKey":"A","content":"Student.","sortOrder":1},{"optionKey":"B","content":"I''m a second-year student, majoring in marketing at a university in Hanoi.","sortOrder":2},{"optionKey":"C","content":"I think education is very important for everyone.","sortOrder":3}]'::jsonb, '{"type": "CHOICE", "correct": "B"}'::jsonb, point, 'Câu đúng trả lời thẳng rồi thêm chi tiết cụ thể. "Student." quá cụt, còn câu về giáo dục không trả lời câu hỏi.');
    PERFORM pg_temp.speaking_question('f923bc55-0559-5c14-8e82-888509c4c8d8', '36715cd2-0e0e-56b0-8993-f6e5c7a0456d', 'MULTIPLE_CHOICE', 'Which sentence describes a hometown most naturally?',
        '[{"optionKey":"A","content":"I am coming from Da Nang city since long time.","sortOrder":1},{"optionKey":"B","content":"My hometown, it is Da Nang is.","sortOrder":2},{"optionKey":"C","content":"I''m from Da Nang, a coastal city in central Vietnam.","sortOrder":3}]'::jsonb, '{"type": "CHOICE", "correct": "C"}'::jsonb, point, 'Câu đúng đủ ngữ pháp và có thêm thông tin về vị trí. Hai câu còn lại sai cấu trúc.');
    PERFORM pg_temp.speaking_question('83fd1363-fb9e-5cef-88ed-a89ac20b2108', 'b2968958-1bb6-5c66-9062-399c4db073d1', 'MULTIPLE_CHOICE', 'What do you like about your hometown? Which answer develops the idea best?',
        '[{"optionKey":"A","content":"I like it because the beaches are only ten minutes from my house, so I can swim after work.","sortOrder":1},{"optionKey":"B","content":"It is nice.","sortOrder":2},{"optionKey":"C","content":"Many people like it.","sortOrder":3}]'::jsonb, '{"type": "CHOICE", "correct": "A"}'::jsonb, point, 'Câu đúng có lý do và chi tiết cụ thể; hai câu còn lại chung chung.');
    PERFORM pg_temp.speaking_question('cb9fcb29-b441-5e65-91da-48c288b8dd2f', '4247293a-30df-584b-9efd-556238558436', 'MULTIPLE_CHOICE', 'Which opening for a Part 1 answer sounds natural?',
        '[{"optionKey":"A","content":"Answer: lively.","sortOrder":1},{"optionKey":"B","content":"Hmm hmm hmm hmm.","sortOrder":2},{"optionKey":"C","content":"Well, I''d say it''s a lively place.","sortOrder":3}]'::jsonb, '{"type": "CHOICE", "correct": "C"}'::jsonb, point, '"Well, I''d say..." mở câu tự nhiên rồi vào nội dung. Hai câu kia như đọc đáp án hoặc chỉ là tiếng đệm.');
    PERFORM pg_temp.speaking_question('d1c915b8-c2fa-5d09-b2ce-9cdefa58f584', '806e8ae0-c86d-5457-b114-abd8abd7b8ff', 'MULTIPLE_CHOICE', 'Complete: "I enjoy living in my neighbourhood ____ everything I need is within walking distance."',
        '[{"optionKey":"A","content":"despite","sortOrder":1},{"optionKey":"B","content":"unless","sortOrder":2},{"optionKey":"C","content":"because","sortOrder":3}]'::jsonb, '{"type": "CHOICE", "correct": "C"}'::jsonb, point, '"Because" nối lý do. "Despite" và "unless" không hợp nghĩa ở đây.');
    INSERT INTO lesson_block_questions (block_id, question_version_id, sort_order) VALUES ('2e12cabd-69f5-50b6-8ce4-00e7a98d37e5', 'e76bfc3d-0ae9-5fab-a6c1-697bd198b452', 1);
    INSERT INTO lesson_block_questions (block_id, question_version_id, sort_order) VALUES ('2e12cabd-69f5-50b6-8ce4-00e7a98d37e5', '36715cd2-0e0e-56b0-8993-f6e5c7a0456d', 2);
    PERFORM pg_temp.speaking_package('b3231a90-660c-579a-a902-ed70c7b5b2ff', '65ff608b-ee34-5f73-a209-aecf54f72857', 'a7920a7b-8388-5733-ab4e-d5f4f3589f84',
        'S6-4-PS', 'Luyện tập: Part 1: giới thiệu bản thân và quê hương', 'PRACTICE_SET', '80ed5a43-7a17-53f3-aff6-3f25a228b389', NULL, ARRAY['b2968958-1bb6-5c66-9062-399c4db073d1', '4247293a-30df-584b-9efd-556238558436', '806e8ae0-c86d-5457-b114-abd8abd7b8ff']::uuid[]);
    PERFORM pg_temp.speaking_question('32fbdbe3-42ba-54a3-af94-cc4c82c05d38', '9edaebf5-61b8-5da1-9fbf-447f9d5624ad', 'SPEAKING', 'Tell me about the place where you live. Say where it is, what you like about it, and why.',
        NULL, '{"type": "SPEAKING", "passBand": 5.5, "durationSeconds": 60}'::jsonb, point, NULL);
    PERFORM pg_temp.speaking_package('f9a5cabe-ccb5-5f89-93ff-f596d6e4da2e', '77ceb6d1-6c92-5150-86ec-9408180a3673', '9a1a1860-c825-5bf8-9b7d-9e65d8c415c4',
        'S6-4-REC', 'Ghi âm: Part 1: giới thiệu bản thân và quê hương', 'PRACTICE_SET', '80ed5a43-7a17-53f3-aff6-3f25a228b389', NULL, ARRAY['9edaebf5-61b8-5da1-9fbf-447f9d5624ad']::uuid[]);
    INSERT INTO lesson_resources (lesson_id, resource_type, title, file_key, sort_order) VALUES
        ('80ed5a43-7a17-53f3-aff6-3f25a228b389', 'SLIDE', 'Slide bài giảng', 'lesson-document/demo-seed-261201/s6-4-slide.pdf', 1),
        ('80ed5a43-7a17-53f3-aff6-3f25a228b389', 'DOCUMENT', 'Tài liệu 1: Giáo trình', 'lesson-document/demo-seed-261201/s6-4-handout.pdf', 1),
        ('80ed5a43-7a17-53f3-aff6-3f25a228b389', 'DOCUMENT', 'Tài liệu 2: Bài tập luyện thêm', 'lesson-document/demo-seed-261201/s6-4-practice.pdf', 2);
    INSERT INTO lesson_blocks (id, lesson_id, sort_order, block_type) VALUES ('e82fa360-a5f9-5035-90bc-be5475bb5539', '80ed5a43-7a17-53f3-aff6-3f25a228b389', 3, 'VOCABULARY');
    INSERT INTO lesson_block_vocabulary (block_id, vocabulary_sense_id, sort_order) VALUES ('e82fa360-a5f9-5035-90bc-be5475bb5539', '89e7b128-afd9-5e7a-b100-c884206712e3', 1);
    INSERT INTO lesson_block_vocabulary (block_id, vocabulary_sense_id, sort_order) VALUES ('e82fa360-a5f9-5035-90bc-be5475bb5539', '7a000000-0000-4000-8000-000000000015', 2);
    INSERT INTO lesson_block_vocabulary (block_id, vocabulary_sense_id, sort_order) VALUES ('e82fa360-a5f9-5035-90bc-be5475bb5539', 'fd0989d6-c1cc-5770-9278-afe48bc40197', 3);
    INSERT INTO lesson_block_vocabulary (block_id, vocabulary_sense_id, sort_order) VALUES ('e82fa360-a5f9-5035-90bc-be5475bb5539', '5246665a-1caa-5f0a-b897-05c925c0d4fc', 4);
    INSERT INTO lesson_block_vocabulary (block_id, vocabulary_sense_id, sort_order) VALUES ('e82fa360-a5f9-5035-90bc-be5475bb5539', '51f8d154-a269-5a6e-a66d-e0e88cb3d436', 5);
    INSERT INTO lesson_block_vocabulary (block_id, vocabulary_sense_id, sort_order) VALUES ('e82fa360-a5f9-5035-90bc-be5475bb5539', '79db302e-cd0e-5598-a037-0659601c70f8', 6);

    -- S6-5
    SELECT id INTO STRICT point FROM knowledge_points WHERE code = 'S60_SPEAKING_VOCABULARY';
    INSERT INTO lessons (id, topic_id, code, title, summary, summary_markdown, sort_order, status, estimated_minutes)
    VALUES ('c0354c83-a8a9-5cea-a1ee-287b5127f1c6', 'e3ba39d7-b46d-51a0-809f-0cf6a532c73a', 'S6-5', 'Part 1: thói quen và sở thích', 'Trạng từ tần suất đứng trước động từ chính.', E'## Part 1: thói quen và sở thích\n\n- Trạng từ tần suất đứng trước động từ chính.\n- Dùng "I''m into / keen on" thay cho "I like" lặp lại.\n- Thêm lý do và một ví dụ ngắn.\n\n**Ví dụ:** I usually go jogging before breakfast, about three times a week, because it wakes me up.', 2, 'PUBLISHED', 10);
    INSERT INTO lesson_knowledge_points (lesson_id, knowledge_point_id) VALUES ('c0354c83-a8a9-5cea-a1ee-287b5127f1c6', point);
    INSERT INTO lesson_blocks (lesson_id, sort_order, block_type, text_content) VALUES ('c0354c83-a8a9-5cea-a1ee-287b5127f1c6', 1, 'TEXT', E'Khi nói về thói quen, hãy cho biết tần suất và một chi tiết cụ thể. Dùng trạng từ tần suất (always, usually, sometimes, rarely) trước động từ chính, và các cụm thể hiện sự yêu thích như "I''m really into...", "I''m keen on...".\n\nVí dụ: I usually go jogging before breakfast, about three times a week, because it wakes me up.');
    INSERT INTO lesson_blocks (id, lesson_id, sort_order, block_type) VALUES ('14a594f6-e378-5489-a103-33619867fee3', 'c0354c83-a8a9-5cea-a1ee-287b5127f1c6', 2, 'EXERCISE');
    PERFORM pg_temp.speaking_question('b0a244a4-00f6-5041-b86a-f8fec562985a', 'd7054c30-f8bd-59a6-a54d-2b59e255454b', 'MULTIPLE_CHOICE', 'Which sentence describes a regular habit most clearly?',
        '[{"optionKey":"A","content":"I usually go jogging before breakfast, about three times a week.","sortOrder":1},{"optionKey":"B","content":"I go jogging.","sortOrder":2},{"optionKey":"C","content":"Jogging is a sport.","sortOrder":3}]'::jsonb, '{"type": "CHOICE", "correct": "A"}'::jsonb, point, 'Câu đúng nêu rõ tần suất và thời điểm. Hai câu còn lại không trả lời về thói quen của bạn.');
    PERFORM pg_temp.speaking_question('82eb826e-fcf7-5f7c-9c26-7220e92d892b', '995e96e0-6fbb-5e61-a821-059573e5481b', 'MULTIPLE_CHOICE', 'Which phrase means you really enjoy something?',
        '[{"optionKey":"A","content":"I can''t stand it.","sortOrder":1},{"optionKey":"B","content":"I''m really into it.","sortOrder":2},{"optionKey":"C","content":"It''s not my cup of tea.","sortOrder":3}]'::jsonb, '{"type": "CHOICE", "correct": "B"}'::jsonb, point, '"I''m really into it" nghĩa là rất thích. Hai cụm kia diễn đạt điều ngược lại.');
    PERFORM pg_temp.speaking_question('1273c106-e65f-5894-8185-9ba3d6bac0d9', '643ece3a-a3d8-59d5-bb9a-381595b57ad6', 'MULTIPLE_CHOICE', 'Do you like cooking? Which answer is best?',
        '[{"optionKey":"A","content":"Cooking.","sortOrder":1},{"optionKey":"B","content":"Yes, I do. I cook most evenings because it helps me relax after work.","sortOrder":2},{"optionKey":"C","content":"I don''t know cooking.","sortOrder":3}]'::jsonb, '{"type": "CHOICE", "correct": "B"}'::jsonb, point, 'Câu đúng trả lời thẳng, có tần suất và lý do.');
    PERFORM pg_temp.speaking_question('fd95b3aa-36ef-534a-9ef1-10f9ada56882', '1e67d4ef-cc9c-5df1-9f33-2e4727b4434f', 'MULTIPLE_CHOICE', 'Which sentence uses a frequency adverb correctly?',
        '[{"optionKey":"A","content":"I watch always films at weekends.","sortOrder":1},{"optionKey":"B","content":"I always watch films at weekends.","sortOrder":2},{"optionKey":"C","content":"I watch films always at weekends.","sortOrder":3}]'::jsonb, '{"type": "CHOICE", "correct": "B"}'::jsonb, point, 'Trạng từ tần suất thường đứng trước động từ chính.');
    PERFORM pg_temp.speaking_question('2f8c5a9d-0c4b-575f-9b12-79e07316ccb9', '749040a6-bc39-5f8d-b890-7ed067b138f0', 'MULTIPLE_CHOICE', 'Which answer gives a reason and an example about a hobby?',
        '[{"optionKey":"A","content":"I like photography. Photography is good. I like it.","sortOrder":1},{"optionKey":"B","content":"I like photography because it makes me notice small details. For example, last week I photographed old doors in my street.","sortOrder":2},{"optionKey":"C","content":"Photography is a hobby of many people around the world.","sortOrder":3}]'::jsonb, '{"type": "CHOICE", "correct": "B"}'::jsonb, point, 'Câu đúng có lý do ("because") và ví dụ ("For example"). Hai câu còn lại lặp ý hoặc nói chung chung.');
    INSERT INTO lesson_block_questions (block_id, question_version_id, sort_order) VALUES ('14a594f6-e378-5489-a103-33619867fee3', 'd7054c30-f8bd-59a6-a54d-2b59e255454b', 1);
    INSERT INTO lesson_block_questions (block_id, question_version_id, sort_order) VALUES ('14a594f6-e378-5489-a103-33619867fee3', '995e96e0-6fbb-5e61-a821-059573e5481b', 2);
    PERFORM pg_temp.speaking_package('8590eeef-2b4d-5e2a-957c-e232bfa2c0fa', 'a1912e8e-5ce0-5045-a029-9bc1d360ba9d', '878c890e-1015-554f-94c5-02f04841865f',
        'S6-5-PS', 'Luyện tập: Part 1: thói quen và sở thích', 'PRACTICE_SET', 'c0354c83-a8a9-5cea-a1ee-287b5127f1c6', NULL, ARRAY['643ece3a-a3d8-59d5-bb9a-381595b57ad6', '1e67d4ef-cc9c-5df1-9f33-2e4727b4434f', '749040a6-bc39-5f8d-b890-7ed067b138f0']::uuid[]);
    PERFORM pg_temp.speaking_question('3b4d1208-19db-50cc-9e7d-40469b090cec', '987e97a6-2949-5eed-adf0-69cb73e61a17', 'SPEAKING', 'What do you usually do in your free time? Give reasons and an example.',
        NULL, '{"type": "SPEAKING", "passBand": 5.5, "durationSeconds": 60}'::jsonb, point, NULL);
    PERFORM pg_temp.speaking_package('f5f04a5a-ada5-5c5f-adb8-a355fdbc6166', 'a274b03f-e55f-5a72-87d0-0f3df0beabc6', 'edb33341-50dc-594a-b495-0bfb021b36dc',
        'S6-5-REC', 'Ghi âm: Part 1: thói quen và sở thích', 'PRACTICE_SET', 'c0354c83-a8a9-5cea-a1ee-287b5127f1c6', NULL, ARRAY['987e97a6-2949-5eed-adf0-69cb73e61a17']::uuid[]);
    INSERT INTO lesson_resources (lesson_id, resource_type, title, file_key, sort_order) VALUES
        ('c0354c83-a8a9-5cea-a1ee-287b5127f1c6', 'SLIDE', 'Slide bài giảng', 'lesson-document/demo-seed-261201/s6-5-slide.pdf', 1),
        ('c0354c83-a8a9-5cea-a1ee-287b5127f1c6', 'DOCUMENT', 'Tài liệu 1: Giáo trình', 'lesson-document/demo-seed-261201/s6-5-handout.pdf', 1),
        ('c0354c83-a8a9-5cea-a1ee-287b5127f1c6', 'DOCUMENT', 'Tài liệu 2: Bài tập luyện thêm', 'lesson-document/demo-seed-261201/s6-5-practice.pdf', 2);
    INSERT INTO lesson_blocks (id, lesson_id, sort_order, block_type) VALUES ('7c026cd6-f81f-551e-841b-c83d46111301', 'c0354c83-a8a9-5cea-a1ee-287b5127f1c6', 3, 'VOCABULARY');
    INSERT INTO lesson_block_vocabulary (block_id, vocabulary_sense_id, sort_order) VALUES ('7c026cd6-f81f-551e-841b-c83d46111301', 'f5956f17-46df-5cea-bc74-5d3d94361ac3', 1);
    INSERT INTO lesson_block_vocabulary (block_id, vocabulary_sense_id, sort_order) VALUES ('7c026cd6-f81f-551e-841b-c83d46111301', '444b1b45-97d0-5071-9926-4078d71daa57', 2);
    INSERT INTO lesson_block_vocabulary (block_id, vocabulary_sense_id, sort_order) VALUES ('7c026cd6-f81f-551e-841b-c83d46111301', '5246665a-1caa-5f0a-b897-05c925c0d4fc', 3);
    INSERT INTO lesson_block_vocabulary (block_id, vocabulary_sense_id, sort_order) VALUES ('7c026cd6-f81f-551e-841b-c83d46111301', '03d3f19e-55a4-5600-88f6-50736bafa28e', 4);
    INSERT INTO lesson_block_vocabulary (block_id, vocabulary_sense_id, sort_order) VALUES ('7c026cd6-f81f-551e-841b-c83d46111301', 'ce65074d-bd2a-52bf-99a2-37f85b60e294', 5);
    INSERT INTO lesson_block_vocabulary (block_id, vocabulary_sense_id, sort_order) VALUES ('7c026cd6-f81f-551e-841b-c83d46111301', '2d350db2-af9b-59eb-affe-1bb687b5af85', 6);

    -- S6-6
    SELECT id INTO STRICT point FROM knowledge_points WHERE code = 'S65_GRAMMAR_RANGE';
    INSERT INTO lessons (id, topic_id, code, title, summary, summary_markdown, sort_order, status, estimated_minutes)
    VALUES ('44fdea92-1952-5260-8ed0-a6fac075794b', 'e3ba39d7-b46d-51a0-809f-0cf6a532c73a', 'S6-6', 'Part 1: quá khứ, hiện tại và kế hoạch', 'Câu hỏi ở thì nào thì trả lời cùng thì đó.', E'## Part 1: quá khứ, hiện tại và kế hoạch\n\n- Câu hỏi ở thì nào thì trả lời cùng thì đó.\n- Mốc thời gian xác định (last weekend) đi với quá khứ đơn.\n- Kế hoạch dùng "be going to" hoặc "be planning to".\n\n**Ví dụ:** I''m planning to take the IELTS test in June, so I''m going to practise speaking every day.', 3, 'PUBLISHED', 10);
    INSERT INTO lesson_knowledge_points (lesson_id, knowledge_point_id) VALUES ('44fdea92-1952-5260-8ed0-a6fac075794b', point);
    INSERT INTO lesson_blocks (lesson_id, sort_order, block_type, text_content) VALUES ('44fdea92-1952-5260-8ed0-a6fac075794b', 1, 'TEXT', E'Giám khảo muốn nghe bạn dùng đúng thì theo câu hỏi. Quá khứ đơn cho việc đã kết thúc ("I went..."), hiện tại hoàn thành cho trải nghiệm đến nay ("I have visited..."), "be going to / be planning to" cho kế hoạch.\n\nVí dụ: I''m planning to take the IELTS test in June, so I''m going to practise speaking every day.');
    INSERT INTO lesson_blocks (id, lesson_id, sort_order, block_type) VALUES ('41787b45-0510-5595-9c34-5854ac861770', '44fdea92-1952-5260-8ed0-a6fac075794b', 2, 'EXERCISE');
    PERFORM pg_temp.speaking_question('aea88eec-0bce-5c12-8818-7b55354fb1e2', '90e4f5f0-70c2-50b0-b47f-219ddf72d09c', 'MULTIPLE_CHOICE', 'The examiner asks: "Did you enjoy school?" Which answer matches the tense?',
        '[{"optionKey":"A","content":"Yes, I did. I especially loved my literature classes.","sortOrder":1},{"optionKey":"B","content":"Yes, I enjoy it very much.","sortOrder":2},{"optionKey":"C","content":"Yes, I will enjoy it.","sortOrder":3}]'::jsonb, '{"type": "CHOICE", "correct": "A"}'::jsonb, point, '"Did you...?" hỏi về quá khứ nên trả lời bằng quá khứ đơn.');
    PERFORM pg_temp.speaking_question('aca69d33-a16b-57aa-82ab-346cc07b09f7', '0e43882c-21fb-5d20-9d04-115741e1cfdd', 'MULTIPLE_CHOICE', 'Which sentence talks about a plan for the future correctly?',
        '[{"optionKey":"A","content":"I''m going to start a part-time course next month.","sortOrder":1},{"optionKey":"B","content":"I start going to a part-time course next month ago.","sortOrder":2},{"optionKey":"C","content":"I will started a part-time course next month.","sortOrder":3}]'::jsonb, '{"type": "CHOICE", "correct": "A"}'::jsonb, point, '"Be going to + động từ nguyên mẫu" diễn đạt kế hoạch. Hai câu còn lại sai cấu trúc.');
    PERFORM pg_temp.speaking_question('bc69192f-ec6a-52ff-8c87-79a2cbba4aba', '109f06fd-ef11-5179-b554-1d10acfe8386', 'MULTIPLE_CHOICE', 'Which sentence is correct for something you have done more than once in your life?',
        '[{"optionKey":"A","content":"I visited Hue several times until now.","sortOrder":1},{"optionKey":"B","content":"I have visited Hue several times.","sortOrder":2},{"optionKey":"C","content":"I am visiting Hue several times.","sortOrder":3}]'::jsonb, '{"type": "CHOICE", "correct": "B"}'::jsonb, point, 'Hiện tại hoàn thành dùng cho trải nghiệm kéo dài đến hiện tại.');
    PERFORM pg_temp.speaking_question('429e9134-3210-5aa9-98b0-8abc97a4d112', '246ef4ad-5303-5a4b-84e1-27c32aa02102', 'MULTIPLE_CHOICE', 'Fix the mistake: "Last weekend I go to the cinema with my friends."',
        '[{"optionKey":"A","content":"Last weekend I going to the cinema with my friends.","sortOrder":1},{"optionKey":"B","content":"Last weekend I went to the cinema with my friends.","sortOrder":2},{"optionKey":"C","content":"Last weekend I have gone to the cinema with my friends.","sortOrder":3}]'::jsonb, '{"type": "CHOICE", "correct": "B"}'::jsonb, point, '"Last weekend" là mốc xác định nên dùng quá khứ đơn; hiện tại hoàn thành không đi với mốc này.');
    PERFORM pg_temp.speaking_question('90e51985-f35a-5666-8bad-31d9ce483f16', '90f19c27-1029-58e5-9086-7457446d73bd', 'MULTIPLE_CHOICE', 'What are you planning to do after this course? Which answer is best?',
        '[{"optionKey":"A","content":"Nothing planned.","sortOrder":1},{"optionKey":"B","content":"In future, plan, I will plan.","sortOrder":2},{"optionKey":"C","content":"I''m planning to take the IELTS test in June, so I''m going to practise speaking every day until then.","sortOrder":3}]'::jsonb, '{"type": "CHOICE", "correct": "C"}'::jsonb, point, 'Câu đúng dùng đúng cấu trúc kế hoạch và có lý do.');
    INSERT INTO lesson_block_questions (block_id, question_version_id, sort_order) VALUES ('41787b45-0510-5595-9c34-5854ac861770', '90e4f5f0-70c2-50b0-b47f-219ddf72d09c', 1);
    INSERT INTO lesson_block_questions (block_id, question_version_id, sort_order) VALUES ('41787b45-0510-5595-9c34-5854ac861770', '0e43882c-21fb-5d20-9d04-115741e1cfdd', 2);
    PERFORM pg_temp.speaking_package('82daf754-63bc-531d-b840-b8c8ffd22744', '6b242244-426b-5059-bde4-7f76a277820b', 'b5733bb8-65cb-5769-8cdb-4db822a97add',
        'S6-6-PS', 'Luyện tập: Part 1: quá khứ, hiện tại và kế hoạch', 'PRACTICE_SET', '44fdea92-1952-5260-8ed0-a6fac075794b', NULL, ARRAY['109f06fd-ef11-5179-b554-1d10acfe8386', '246ef4ad-5303-5a4b-84e1-27c32aa02102', '90f19c27-1029-58e5-9086-7457446d73bd']::uuid[]);
    PERFORM pg_temp.speaking_question('649b1a97-b6c1-55e9-801b-c72c900b17e1', 'd81b06d9-2e5c-5793-8372-d5595c418005', 'SPEAKING', 'Tell me about something you did last weekend and something you are planning to do next weekend.',
        NULL, '{"type": "SPEAKING", "passBand": 5.5, "durationSeconds": 60}'::jsonb, point, NULL);
    PERFORM pg_temp.speaking_package('5f1966c9-e470-53e6-bfd7-b9c20b6fa100', '2ca5ab4d-644a-545b-bfa5-812959a1b592', '4cc39064-a79e-584f-9bc6-646027e01d5d',
        'S6-6-REC', 'Ghi âm: Part 1: quá khứ, hiện tại và kế hoạch', 'PRACTICE_SET', '44fdea92-1952-5260-8ed0-a6fac075794b', NULL, ARRAY['d81b06d9-2e5c-5793-8372-d5595c418005']::uuid[]);
    INSERT INTO lesson_resources (lesson_id, resource_type, title, file_key, sort_order) VALUES
        ('44fdea92-1952-5260-8ed0-a6fac075794b', 'SLIDE', 'Slide bài giảng', 'lesson-document/demo-seed-261201/s6-6-slide.pdf', 1),
        ('44fdea92-1952-5260-8ed0-a6fac075794b', 'DOCUMENT', 'Tài liệu 1: Giáo trình', 'lesson-document/demo-seed-261201/s6-6-handout.pdf', 1),
        ('44fdea92-1952-5260-8ed0-a6fac075794b', 'DOCUMENT', 'Tài liệu 2: Bài tập luyện thêm', 'lesson-document/demo-seed-261201/s6-6-practice.pdf', 2);
    INSERT INTO lesson_blocks (id, lesson_id, sort_order, block_type) VALUES ('0f9acc8c-6366-5de7-9426-74ca2b78c090', '44fdea92-1952-5260-8ed0-a6fac075794b', 3, 'VOCABULARY');
    INSERT INTO lesson_block_vocabulary (block_id, vocabulary_sense_id, sort_order) VALUES ('0f9acc8c-6366-5de7-9426-74ca2b78c090', '52dd29d1-4e83-5216-828a-58fbaa6baaf2', 1);
    INSERT INTO lesson_block_vocabulary (block_id, vocabulary_sense_id, sort_order) VALUES ('0f9acc8c-6366-5de7-9426-74ca2b78c090', 'e2709d16-16a4-51f8-810b-bad12b1a4ca5', 2);
    INSERT INTO lesson_block_vocabulary (block_id, vocabulary_sense_id, sort_order) VALUES ('0f9acc8c-6366-5de7-9426-74ca2b78c090', '4e4aca86-65a6-5250-a31a-9b4e5648b92a', 3);
    INSERT INTO lesson_block_vocabulary (block_id, vocabulary_sense_id, sort_order) VALUES ('0f9acc8c-6366-5de7-9426-74ca2b78c090', 'd20b5f05-ce63-566a-ad31-3c54746ac2ef', 4);
    INSERT INTO lesson_block_vocabulary (block_id, vocabulary_sense_id, sort_order) VALUES ('0f9acc8c-6366-5de7-9426-74ca2b78c090', 'b0dd7fcf-b67a-5b9e-8b45-491c886abb3d', 5);
    INSERT INTO lesson_block_vocabulary (block_id, vocabulary_sense_id, sort_order) VALUES ('0f9acc8c-6366-5de7-9426-74ca2b78c090', '2db56b74-f88f-54fc-891e-03b708cd1fd1', 6);

    -- S6-7
    SELECT id INTO STRICT point FROM knowledge_points WHERE code = 'S60_FLUENCY_COHERENCE';
    INSERT INTO lessons (id, topic_id, code, title, summary, summary_markdown, sort_order, status, estimated_minutes)
    VALUES ('8cc0edb7-b253-59e4-bdae-3879db5cf8a6', 'e3ba39d7-b46d-51a0-809f-0cf6a532c73a', 'S6-7', 'Part 1: câu hỏi bất ngờ và kéo dài thời gian', 'Dùng một cụm kéo dài thời gian ngắn rồi trả lời.', E'## Part 1: câu hỏi bất ngờ và kéo dài thời gian\n\n- Dùng một cụm kéo dài thời gian ngắn rồi trả lời.\n- Nếu ít gặp chuyện đó, hãy nói thật và thêm một chi tiết.\n- Không lặp một cụm cho mọi câu hỏi.\n\n**Ví dụ:** That''s an interesting question. Let me think... Actually, I do like looking at clouds on my way home.', 4, 'PUBLISHED', 10);
    INSERT INTO lesson_knowledge_points (lesson_id, knowledge_point_id) VALUES ('8cc0edb7-b253-59e4-bdae-3879db5cf8a6', point);
    INSERT INTO lesson_blocks (lesson_id, sort_order, block_type, text_content) VALUES ('8cc0edb7-b253-59e4-bdae-3879db5cf8a6', 1, 'TEXT', E'Đôi khi giám khảo hỏi một câu lạ. Đừng im lặng và đừng lặp "um" nhiều lần: hãy dùng một cụm kéo dài thời gian tự nhiên ("That''s an interesting question", "Let me think...") rồi trả lời bằng điều bạn thật sự nghĩ. Đổi cụm theo từng câu để không bị máy móc.\n\nVí dụ: That''s an interesting question. Let me think... Actually, I do like looking at clouds on my way home.');
    INSERT INTO lesson_blocks (id, lesson_id, sort_order, block_type) VALUES ('e796a566-a8be-52f1-b1de-eac00784537f', '8cc0edb7-b253-59e4-bdae-3879db5cf8a6', 2, 'EXERCISE');
    PERFORM pg_temp.speaking_question('294a0ff3-0e44-5d29-94b0-a45479746726', '1eb332f2-8ff9-5f74-a535-4c12036d21a2', 'MULTIPLE_CHOICE', 'The examiner asks: "Do you like looking at clouds?" What is the best first reaction?',
        '[{"optionKey":"A","content":"Stay silent for ten seconds.","sortOrder":1},{"optionKey":"B","content":"I don''t understand. Next question.","sortOrder":2},{"optionKey":"C","content":"That''s a question I haven''t been asked before. Let me think... Yes, actually, I do.","sortOrder":3}]'::jsonb, '{"type": "CHOICE", "correct": "C"}'::jsonb, point, 'Cụm kéo dài thời gian rồi trả lời giữ được mạch nói. Im lặng lâu hoặc bỏ qua đều mất điểm trôi chảy.');
    PERFORM pg_temp.speaking_question('614cd4c2-b6e6-5b1d-aae1-3d05eb44bffc', 'bea87ab3-c60d-5b97-baa1-764ba1c71a2b', 'MULTIPLE_CHOICE', 'Which phrase buys thinking time without sounding unnatural?',
        '[{"optionKey":"A","content":"Uh, uh, uh, uh, uh.","sortOrder":1},{"optionKey":"B","content":"I will stop here.","sortOrder":2},{"optionKey":"C","content":"Well, let me think for a moment.","sortOrder":3}]'::jsonb, '{"type": "CHOICE", "correct": "C"}'::jsonb, point, 'Cụm ngắn và tự nhiên giúp bạn nghĩ mà vẫn nói trôi chảy.');
    PERFORM pg_temp.speaking_question('11c7d3a7-655c-5cb3-aa70-b7489754f9f1', '15b3376a-4263-5af4-a528-3277ca4cf564', 'MULTIPLE_CHOICE', 'Which answer shows good fluency?',
        '[{"optionKey":"A","content":"I like music, especially acoustic songs, because they make the evening feel calm.","sortOrder":1},{"optionKey":"B","content":"I... um... like... um... music... um... yes.","sortOrder":2},{"optionKey":"C","content":"Music. Yes. Music.","sortOrder":3}]'::jsonb, '{"type": "CHOICE", "correct": "A"}'::jsonb, point, 'Câu đúng liền mạch và có lý do; các câu còn lại ngắt quãng hoặc quá cụt.');
    PERFORM pg_temp.speaking_question('8ada813e-264f-5537-82bf-10d1c419a716', 'a04cb2fe-58f8-589d-9848-e1bc696efa5e', 'MULTIPLE_CHOICE', 'You rarely use public transport. How can you answer "How often do you use public transport?"',
        '[{"optionKey":"A","content":"I don''t know.","sortOrder":1},{"optionKey":"B","content":"I will not answer.","sortOrder":2},{"optionKey":"C","content":"Honestly, not very often, since I usually ride my motorbike, but when it rains I take the bus.","sortOrder":3}]'::jsonb, '{"type": "CHOICE", "correct": "C"}'::jsonb, point, 'Nói thật nhưng vẫn mở rộng bằng lý do và tình huống cụ thể.');
    PERFORM pg_temp.speaking_question('9d32f17e-19f3-5ed7-b46f-f56c2f61a8b5', '444e649f-f791-50a4-81d2-342d325fefbc', 'MULTIPLE_CHOICE', 'Why should you avoid memorising the same filler for every question?',
        '[{"optionKey":"A","content":"The examiner forbids fillers.","sortOrder":1},{"optionKey":"B","content":"It sounds rehearsed, and the examiner cannot hear your range.","sortOrder":2},{"optionKey":"C","content":"Fillers make you speak faster.","sortOrder":3}]'::jsonb, '{"type": "CHOICE", "correct": "B"}'::jsonb, point, 'Lặp một cụm cho mọi câu nghe như học thuộc và không thể hiện vốn diễn đạt.');
    INSERT INTO lesson_block_questions (block_id, question_version_id, sort_order) VALUES ('e796a566-a8be-52f1-b1de-eac00784537f', '1eb332f2-8ff9-5f74-a535-4c12036d21a2', 1);
    INSERT INTO lesson_block_questions (block_id, question_version_id, sort_order) VALUES ('e796a566-a8be-52f1-b1de-eac00784537f', 'bea87ab3-c60d-5b97-baa1-764ba1c71a2b', 2);
    PERFORM pg_temp.speaking_package('34ebd353-ee89-52b5-a04f-a64cce900824', '041caf1d-a17d-54c3-8315-6a23f826d8cf', '1b1faf7f-6608-5866-90e7-8d13efff6e36',
        'S6-7-PS', 'Luyện tập: Part 1: câu hỏi bất ngờ và kéo dài thời gian', 'PRACTICE_SET', '8cc0edb7-b253-59e4-bdae-3879db5cf8a6', NULL, ARRAY['15b3376a-4263-5af4-a528-3277ca4cf564', 'a04cb2fe-58f8-589d-9848-e1bc696efa5e', '444e649f-f791-50a4-81d2-342d325fefbc']::uuid[]);
    PERFORM pg_temp.speaking_question('7aaa1e63-5b86-5542-93db-be0fe51c7446', '6063836e-c457-56e3-af6d-d1eb4692169c', 'SPEAKING', 'Do you like looking at clouds? Answer naturally, even if you have never thought about it before.',
        NULL, '{"type": "SPEAKING", "passBand": 5.5, "durationSeconds": 60}'::jsonb, point, NULL);
    PERFORM pg_temp.speaking_package('35707c28-7aff-53bf-89ad-55a24703a820', '0e624d9b-02c5-5ed3-b448-f7aab085d452', '4d8d44f4-019a-5375-bb99-c1d88eb63390',
        'S6-7-REC', 'Ghi âm: Part 1: câu hỏi bất ngờ và kéo dài thời gian', 'PRACTICE_SET', '8cc0edb7-b253-59e4-bdae-3879db5cf8a6', NULL, ARRAY['6063836e-c457-56e3-af6d-d1eb4692169c']::uuid[]);
    INSERT INTO lesson_resources (lesson_id, resource_type, title, file_key, sort_order) VALUES
        ('8cc0edb7-b253-59e4-bdae-3879db5cf8a6', 'SLIDE', 'Slide bài giảng', 'lesson-document/demo-seed-261201/s6-7-slide.pdf', 1),
        ('8cc0edb7-b253-59e4-bdae-3879db5cf8a6', 'DOCUMENT', 'Tài liệu 1: Giáo trình', 'lesson-document/demo-seed-261201/s6-7-handout.pdf', 1),
        ('8cc0edb7-b253-59e4-bdae-3879db5cf8a6', 'DOCUMENT', 'Tài liệu 2: Bài tập luyện thêm', 'lesson-document/demo-seed-261201/s6-7-practice.pdf', 2);
    INSERT INTO lesson_blocks (id, lesson_id, sort_order, block_type) VALUES ('72f42e78-b9ae-5963-9acf-8ad3e0bf6b6d', '8cc0edb7-b253-59e4-bdae-3879db5cf8a6', 3, 'VOCABULARY');
    INSERT INTO lesson_block_vocabulary (block_id, vocabulary_sense_id, sort_order) VALUES ('72f42e78-b9ae-5963-9acf-8ad3e0bf6b6d', '8f7679be-c2c4-5f1c-8fb3-b4a97c62516d', 1);
    INSERT INTO lesson_block_vocabulary (block_id, vocabulary_sense_id, sort_order) VALUES ('72f42e78-b9ae-5963-9acf-8ad3e0bf6b6d', 'b0042e6d-d0d4-59de-be5f-8fb8d1eae839', 2);
    INSERT INTO lesson_block_vocabulary (block_id, vocabulary_sense_id, sort_order) VALUES ('72f42e78-b9ae-5963-9acf-8ad3e0bf6b6d', '2095f749-5133-50e5-8bbb-64e777683af0', 3);
    INSERT INTO lesson_block_vocabulary (block_id, vocabulary_sense_id, sort_order) VALUES ('72f42e78-b9ae-5963-9acf-8ad3e0bf6b6d', '55b23d2b-2271-5c6a-9ad5-a6c14b21e11d', 4);
    INSERT INTO lesson_block_vocabulary (block_id, vocabulary_sense_id, sort_order) VALUES ('72f42e78-b9ae-5963-9acf-8ad3e0bf6b6d', '501230a4-7a93-5e18-aac3-461dbbf3486b', 5);
    INSERT INTO lesson_block_vocabulary (block_id, vocabulary_sense_id, sort_order) VALUES ('72f42e78-b9ae-5963-9acf-8ad3e0bf6b6d', '77388697-56ac-510b-a922-2f000b836bf3', 6);

    -- Final test of the chặng
    SELECT id INTO STRICT point FROM knowledge_points WHERE code = 'S55_PART1_FAMILIAR_ANSWERS';
    PERFORM pg_temp.speaking_question('15da638b-d0a1-5c6f-80de-10bb40721a79', '09c35d6b-d1a6-59f7-93ae-8a5aee64992b', 'MULTIPLE_CHOICE', '"Do you enjoy cooking?" Which answer best follows direct answer + reason + example?',
        '[{"optionKey":"A","content":"Yes, I do, because it helps me relax. For example, I usually make soup on Sunday evenings.","sortOrder":1},{"optionKey":"B","content":"Yes.","sortOrder":2},{"optionKey":"C","content":"Cooking is important in every culture.","sortOrder":3}]'::jsonb, '{"type": "CHOICE", "correct": "A"}'::jsonb, point, 'Câu đúng có đủ trả lời thẳng, lý do và ví dụ.');
    PERFORM pg_temp.speaking_question('a84310a5-175b-5129-9360-4088433dea93', '9b14e40b-d49d-536d-8f74-5de23ef26761', 'MULTIPLE_CHOICE', 'Which sentence uses the past simple correctly?',
        '[{"optionKey":"A","content":"Last summer I visited my grandparents in Hue.","sortOrder":1},{"optionKey":"B","content":"Last summer I visit my grandparents in Hue.","sortOrder":2},{"optionKey":"C","content":"Last summer I have visited my grandparents in Hue.","sortOrder":3}]'::jsonb, '{"type": "CHOICE", "correct": "A"}'::jsonb, point, 'Mốc "last summer" đi với quá khứ đơn.');
    PERFORM pg_temp.speaking_question('82347c22-9e08-5f85-be99-f25c07f8711e', 'a27a8b93-249d-5fcb-998a-38273b772787', 'MULTIPLE_CHOICE', 'What is a good reaction to a surprising Part 1 question?',
        '[{"optionKey":"A","content":"Use a short natural phrase, then answer.","sortOrder":1},{"optionKey":"B","content":"Wait in silence.","sortOrder":2},{"optionKey":"C","content":"Say you do not know and stop.","sortOrder":3}]'::jsonb, '{"type": "CHOICE", "correct": "A"}'::jsonb, point, 'Cụm ngắn giúp bạn có thời gian nghĩ mà vẫn nói trôi chảy.');
    PERFORM pg_temp.speaking_question('6f6ecf61-c165-529f-a9ab-230350d1a4db', 'e0270979-93cd-5d36-9467-9e2fb1a8d1c8', 'MULTIPLE_CHOICE', 'Which sentence places the frequency adverb correctly?',
        '[{"optionKey":"A","content":"I eat never breakfast at home.","sortOrder":1},{"optionKey":"B","content":"I never eat breakfast at home.","sortOrder":2},{"optionKey":"C","content":"Never I eat breakfast at home.","sortOrder":3}]'::jsonb, '{"type": "CHOICE", "correct": "B"}'::jsonb, point, 'Trạng từ tần suất đứng trước động từ chính.');
    PERFORM pg_temp.speaking_package('a7d9d5cd-8f97-5104-892d-f27ba4be4ecb', 'c911da3e-001a-5fa3-8516-33001ab66762', '8909df7c-484a-528b-90ba-ae6fe36ad213',
        'C60-TT-SPEAKING_PART1', 'Speaking Part 1: chủ đề quen thuộc: kiểm tra chặng', 'TOPIC_TEST', NULL, 'e3ba39d7-b46d-51a0-809f-0cf6a532c73a', ARRAY['09c35d6b-d1a6-59f7-93ae-8a5aee64992b', '9b14e40b-d49d-536d-8f74-5de23ef26761', 'a27a8b93-249d-5fcb-998a-38273b772787', 'e0270979-93cd-5d36-9467-9e2fb1a8d1c8']::uuid[]);

    -- Speaking Part 2: bài nói 2 phút
    INSERT INTO topics (id, code, name, sort_order, status, skill, course_id, description)
    VALUES ('fcb81da2-c5f5-5b6f-b33e-2188b5cbefef', 'IELTS_6_0_SPEAKING_PART2', 'Speaking Part 2: bài nói 2 phút', 614, 'ACTIVE', 'SPEAKING', course, 'Chọn câu chuyện, mở bài, kể mạch lạc và nói đủ hai phút.');

    -- S6-8
    SELECT id INTO STRICT point FROM knowledge_points WHERE code = 'S60_PART2_LONG_TURN';
    INSERT INTO lessons (id, topic_id, code, title, summary, summary_markdown, sort_order, status, estimated_minutes)
    VALUES ('27e856f8-0251-534c-9954-59d85f44640b', 'fcb81da2-c5f5-5b6f-b33e-2188b5cbefef', 'S6-8', 'Part 2: đọc cue card và chọn câu chuyện', 'Chọn câu chuyện bạn nhớ rõ chi tiết.', E'## Part 2: đọc cue card và chọn câu chuyện\n\n- Chọn câu chuyện bạn nhớ rõ chi tiết.\n- Ghi từ khóa, không viết câu hoàn chỉnh.\n- "Explain" là chỗ nói lý do và cảm xúc.\n\n**Ví dụ:** Notes for a trip: where – Sapa; who – cousin; what – trekking; feeling – proud.', 1, 'PUBLISHED', 10);
    INSERT INTO lesson_knowledge_points (lesson_id, knowledge_point_id) VALUES ('27e856f8-0251-534c-9954-59d85f44640b', point);
    INSERT INTO lesson_blocks (lesson_id, sort_order, block_type, text_content) VALUES ('27e856f8-0251-534c-9954-59d85f44640b', 1, 'TEXT', E'Cue card gồm một chủ đề, ba hoặc bốn gạch đầu dòng và phần "and explain". Hãy chọn câu chuyện bạn nhớ rõ và nói được lâu nhất, không phải câu chuyện "ấn tượng" nhất. Dùng một phút chuẩn bị để ghi từ khóa cho từng gạch đầu dòng.\n\nVí dụ: Notes for a trip: where – Sapa; who – cousin; what – trekking; feeling – proud.');
    INSERT INTO lesson_blocks (id, lesson_id, sort_order, block_type) VALUES ('ae370127-8669-5350-a7dd-33e5bb3751d2', '27e856f8-0251-534c-9954-59d85f44640b', 2, 'EXERCISE');
    PERFORM pg_temp.speaking_question('9191f3c8-67b2-595c-afcd-5d0d81928a9c', 'c311c9b3-93a0-556a-81c9-3cd0f3900d29', 'MULTIPLE_CHOICE', 'Cue card: "Describe a book you enjoyed reading." Which story is best to choose?',
        '[{"optionKey":"A","content":"A book I read years ago but barely remember.","sortOrder":1},{"optionKey":"B","content":"A book I never read but heard about.","sortOrder":2},{"optionKey":"C","content":"A novel I finished last month, because I remember the characters and the ending.","sortOrder":3}]'::jsonb, '{"type": "CHOICE", "correct": "C"}'::jsonb, point, 'Chọn chuyện nhớ rõ chi tiết thì mới nói đủ hai phút.');
    PERFORM pg_temp.speaking_question('469e9474-2a94-5762-ad3d-583c89084f43', '2e606545-e92a-5870-9e34-49810c97574e', 'MULTIPLE_CHOICE', 'What is the last bullet "and explain why..." asking you to do?',
        '[{"optionKey":"A","content":"Stop speaking.","sortOrder":1},{"optionKey":"B","content":"Give reasons and feelings.","sortOrder":2},{"optionKey":"C","content":"List more objects.","sortOrder":3}]'::jsonb, '{"type": "CHOICE", "correct": "B"}'::jsonb, point, 'Phần "explain" yêu cầu bạn nêu lý do và cảm xúc.');
    PERFORM pg_temp.speaking_question('2bd22f55-620d-5a12-86ec-c8b3db54aa35', '60f2f51d-5451-55c1-8c13-22168d00f1c6', 'MULTIPLE_CHOICE', 'During the one-minute preparation, how should you use your notes?',
        '[{"optionKey":"A","content":"Write keywords for each bullet point.","sortOrder":1},{"optionKey":"B","content":"Write complete sentences.","sortOrder":2},{"optionKey":"C","content":"Write only the first bullet point.","sortOrder":3}]'::jsonb, '{"type": "CHOICE", "correct": "A"}'::jsonb, point, 'Từ khóa giúp bạn nói theo thứ tự mà không phải đọc.');
    PERFORM pg_temp.speaking_question('4ec6a26d-2da2-5f17-9610-f378cf796902', 'd04ec3f5-87d8-5d28-a841-11ed63fdf20c', 'MULTIPLE_CHOICE', 'Which notes are most useful for "a memorable trip"?',
        '[{"optionKey":"A","content":"where – Sapa; who – cousin; what – trekking; feeling – proud","sortOrder":1},{"optionKey":"B","content":"Sapa is a very beautiful and famous town in the north of Vietnam where many tourists go every year","sortOrder":2},{"optionKey":"C","content":"trip","sortOrder":3}]'::jsonb, '{"type": "CHOICE", "correct": "A"}'::jsonb, point, 'Từ khóa ngắn bao phủ đủ các gạch đầu dòng; câu dài tốn thời gian, còn một từ thì quá ít.');
    PERFORM pg_temp.speaking_question('aac91981-923b-5614-8c98-daefcce3c8eb', '40cebb43-fb62-5fe4-a6ed-195a45459941', 'MULTIPLE_CHOICE', 'You realise the story you chose has little to say. What should you do?',
        '[{"optionKey":"A","content":"Switch quickly to a story you can develop with details.","sortOrder":1},{"optionKey":"B","content":"Keep it and speak slowly.","sortOrder":2},{"optionKey":"C","content":"Tell the examiner you cannot continue.","sortOrder":3}]'::jsonb, '{"type": "CHOICE", "correct": "A"}'::jsonb, point, 'Đổi sớm sang câu chuyện có nhiều chi tiết sẽ giúp bạn nói đủ thời gian.');
    INSERT INTO lesson_block_questions (block_id, question_version_id, sort_order) VALUES ('ae370127-8669-5350-a7dd-33e5bb3751d2', 'c311c9b3-93a0-556a-81c9-3cd0f3900d29', 1);
    INSERT INTO lesson_block_questions (block_id, question_version_id, sort_order) VALUES ('ae370127-8669-5350-a7dd-33e5bb3751d2', '2e606545-e92a-5870-9e34-49810c97574e', 2);
    PERFORM pg_temp.speaking_package('35f0f9fa-510a-5d50-84f2-bca36fc43dbd', 'a2d35ff4-686d-53f5-b8dd-2a1e1f697de7', '6b006565-e2c5-59da-a6ac-2f0c1ba82412',
        'S6-8-PS', 'Luyện tập: Part 2: đọc cue card và chọn câu chuyện', 'PRACTICE_SET', '27e856f8-0251-534c-9954-59d85f44640b', NULL, ARRAY['60f2f51d-5451-55c1-8c13-22168d00f1c6', 'd04ec3f5-87d8-5d28-a841-11ed63fdf20c', '40cebb43-fb62-5fe4-a6ed-195a45459941']::uuid[]);
    PERFORM pg_temp.speaking_question('51ddffe7-d58a-5368-8960-d6833b113b77', 'b709e873-1931-56e3-9856-b538cbd361a2', 'SPEAKING', 'Describe a book you enjoyed reading. Say what it was, what it was about, and why you enjoyed it.',
        NULL, '{"type": "SPEAKING", "passBand": 5.5, "durationSeconds": 120}'::jsonb, point, NULL);
    PERFORM pg_temp.speaking_package('bbe60fa7-0ab1-5568-94b7-a502460ba1d8', 'ab4c51b7-8a19-5248-861d-6c2f8f6a4c0a', '698675d9-6139-5692-92ce-c559632c2ad3',
        'S6-8-REC', 'Ghi âm: Part 2: đọc cue card và chọn câu chuyện', 'PRACTICE_SET', '27e856f8-0251-534c-9954-59d85f44640b', NULL, ARRAY['b709e873-1931-56e3-9856-b538cbd361a2']::uuid[]);
    INSERT INTO lesson_resources (lesson_id, resource_type, title, file_key, sort_order) VALUES
        ('27e856f8-0251-534c-9954-59d85f44640b', 'SLIDE', 'Slide bài giảng', 'lesson-document/demo-seed-261201/s6-8-slide.pdf', 1),
        ('27e856f8-0251-534c-9954-59d85f44640b', 'DOCUMENT', 'Tài liệu 1: Giáo trình', 'lesson-document/demo-seed-261201/s6-8-handout.pdf', 1),
        ('27e856f8-0251-534c-9954-59d85f44640b', 'DOCUMENT', 'Tài liệu 2: Bài tập luyện thêm', 'lesson-document/demo-seed-261201/s6-8-practice.pdf', 2);
    INSERT INTO lesson_blocks (id, lesson_id, sort_order, block_type) VALUES ('7418ae17-e377-5281-98d3-5d3f23e92d7a', '27e856f8-0251-534c-9954-59d85f44640b', 3, 'VOCABULARY');
    INSERT INTO lesson_block_vocabulary (block_id, vocabulary_sense_id, sort_order) VALUES ('7418ae17-e377-5281-98d3-5d3f23e92d7a', 'b283c704-29ce-5330-98c3-af1b253c409c', 1);
    INSERT INTO lesson_block_vocabulary (block_id, vocabulary_sense_id, sort_order) VALUES ('7418ae17-e377-5281-98d3-5d3f23e92d7a', 'c4ec2aeb-bb3e-5338-a532-f27f508b64e1', 2);
    INSERT INTO lesson_block_vocabulary (block_id, vocabulary_sense_id, sort_order) VALUES ('7418ae17-e377-5281-98d3-5d3f23e92d7a', 'c2a8a97b-4ae8-5b1b-82fe-49516746677f', 3);
    INSERT INTO lesson_block_vocabulary (block_id, vocabulary_sense_id, sort_order) VALUES ('7418ae17-e377-5281-98d3-5d3f23e92d7a', '444b1b45-97d0-5071-9926-4078d71daa57', 4);
    INSERT INTO lesson_block_vocabulary (block_id, vocabulary_sense_id, sort_order) VALUES ('7418ae17-e377-5281-98d3-5d3f23e92d7a', '51f8d154-a269-5a6e-a66d-e0e88cb3d436', 5);
    INSERT INTO lesson_block_vocabulary (block_id, vocabulary_sense_id, sort_order) VALUES ('7418ae17-e377-5281-98d3-5d3f23e92d7a', '3e013cde-ebbf-5a0c-8fea-a24a02243aff', 6);

    -- S6-9
    SELECT id INTO STRICT point FROM knowledge_points WHERE code = 'S60_FLUENCY_COHERENCE';
    INSERT INTO lessons (id, topic_id, code, title, summary, summary_markdown, sort_order, status, estimated_minutes)
    VALUES ('96146a99-79f7-5359-aed5-637574a91b73', 'fcb81da2-c5f5-5b6f-b33e-2188b5cbefef', 'S6-9', 'Part 2: mở bài và triển khai theo từng ý', 'Câu mở nêu rõ chủ đề.', E'## Part 2: mở bài và triển khai theo từng ý\n\n- Câu mở nêu rõ chủ đề.\n- Đi theo thứ tự các gạch đầu dòng.\n- Dùng từ dẫn khi chuyển ý.\n\n**Ví dụ:** I''d like to talk about my English teacher in secondary school, Mrs Lan, who changed how I see learning.', 2, 'PUBLISHED', 10);
    INSERT INTO lesson_knowledge_points (lesson_id, knowledge_point_id) VALUES ('96146a99-79f7-5359-aed5-637574a91b73', point);
    INSERT INTO lesson_blocks (lesson_id, sort_order, block_type, text_content) VALUES ('96146a99-79f7-5359-aed5-637574a91b73', 1, 'TEXT', E'Mở bằng một câu nêu chủ đề ("I''d like to talk about..."), rồi đi lần lượt theo các gạch đầu dòng. Dùng từ dẫn để người nghe biết bạn đang chuyển ý: "To begin with", "Moving on to", "What made it special for me was...".\n\nVí dụ: I''d like to talk about my English teacher in secondary school, Mrs Lan, who changed how I see learning.');
    INSERT INTO lesson_blocks (id, lesson_id, sort_order, block_type) VALUES ('65c4b0fe-e25a-5f4b-bca9-6a88eada5222', '96146a99-79f7-5359-aed5-637574a91b73', 2, 'EXERCISE');
    PERFORM pg_temp.speaking_question('9cfa5713-8aef-586a-8ada-410d3e4139b7', '29f1417f-530b-5a5f-a659-b393e3e9d844', 'MULTIPLE_CHOICE', 'Which opening is clearest for "Describe a teacher who influenced you"?',
        '[{"optionKey":"A","content":"Teacher is a person. Teachers are important.","sortOrder":1},{"optionKey":"B","content":"Well, I have many teachers.","sortOrder":2},{"optionKey":"C","content":"I''d like to talk about my English teacher in secondary school, Mrs Lan, who changed how I see learning.","sortOrder":3}]'::jsonb, '{"type": "CHOICE", "correct": "C"}'::jsonb, point, 'Câu đúng nêu rõ người được nói đến và hướng của bài.');
    PERFORM pg_temp.speaking_question('b7daca55-2667-54e0-a7a9-c6db78136044', '343da2f9-0149-5305-bb5a-8c9ed634d3fe', 'MULTIPLE_CHOICE', 'Which phrase moves smoothly to the next bullet point?',
        '[{"optionKey":"A","content":"Moving on to what she taught me,","sortOrder":1},{"optionKey":"B","content":"And then, and then, and then,","sortOrder":2},{"optionKey":"C","content":"Stop.","sortOrder":3}]'::jsonb, '{"type": "CHOICE", "correct": "A"}'::jsonb, point, 'Từ dẫn rõ ràng giúp người nghe theo kịp.');
    PERFORM pg_temp.speaking_question('4fd2ec98-5fda-57c9-a645-d3210bc76b5b', '7124e528-fb82-5936-bac2-dd9eac420fe5', 'MULTIPLE_CHOICE', 'How should you order the talk?',
        '[{"optionKey":"A","content":"Follow the bullet points on the cue card.","sortOrder":1},{"optionKey":"B","content":"Start from the end.","sortOrder":2},{"optionKey":"C","content":"Choose an order at random.","sortOrder":3}]'::jsonb, '{"type": "CHOICE", "correct": "A"}'::jsonb, point, 'Đi theo gạch đầu dòng giúp bài nói mạch lạc và không bỏ sót ý.');
    PERFORM pg_temp.speaking_question('1a027b42-6848-5264-be39-89b81d940057', '31eac455-6101-5aa7-a418-4bc1bb7007a2', 'MULTIPLE_CHOICE', 'Which phrase introduces your feelings near the end?',
        '[{"optionKey":"A","content":"According to the passage,","sortOrder":1},{"optionKey":"B","content":"What made it special for me was...","sortOrder":2},{"optionKey":"C","content":"In contrast to the table above,","sortOrder":3}]'::jsonb, '{"type": "CHOICE", "correct": "B"}'::jsonb, point, 'Hai cụm còn lại thuộc bài đọc hoặc biểu đồ, không dùng khi kể trải nghiệm.');
    PERFORM pg_temp.speaking_question('7289a3ab-1fa7-5442-96f3-43b3088a71a4', '6fb81579-6b81-5ac7-92ef-ac70a29469d8', 'MULTIPLE_CHOICE', 'You finish all bullet points after 90 seconds. What is the best way to continue?',
        '[{"optionKey":"A","content":"Add a short example or say what you learned from it.","sortOrder":1},{"optionKey":"B","content":"Say thank you and stop.","sortOrder":2},{"optionKey":"C","content":"Repeat the first sentence.","sortOrder":3}]'::jsonb, '{"type": "CHOICE", "correct": "A"}'::jsonb, point, 'Thêm ví dụ hoặc điều học được giúp nói đủ hai phút mà không lặp.');
    INSERT INTO lesson_block_questions (block_id, question_version_id, sort_order) VALUES ('65c4b0fe-e25a-5f4b-bca9-6a88eada5222', '29f1417f-530b-5a5f-a659-b393e3e9d844', 1);
    INSERT INTO lesson_block_questions (block_id, question_version_id, sort_order) VALUES ('65c4b0fe-e25a-5f4b-bca9-6a88eada5222', '343da2f9-0149-5305-bb5a-8c9ed634d3fe', 2);
    PERFORM pg_temp.speaking_package('454cfe62-406f-513a-86cb-43519f61cf3f', '4cb035e4-db87-59b8-8806-96949ecd7ed3', '154293b0-189c-5d21-a16f-b2e9bece2595',
        'S6-9-PS', 'Luyện tập: Part 2: mở bài và triển khai theo từng ý', 'PRACTICE_SET', '96146a99-79f7-5359-aed5-637574a91b73', NULL, ARRAY['7124e528-fb82-5936-bac2-dd9eac420fe5', '31eac455-6101-5aa7-a418-4bc1bb7007a2', '6fb81579-6b81-5ac7-92ef-ac70a29469d8']::uuid[]);
    PERFORM pg_temp.speaking_question('448083e5-6483-5de7-8bd3-f43abe84476b', '3680442c-49ca-53d8-bac6-ec1c2acf02eb', 'SPEAKING', 'Describe a teacher who influenced you. Say who it was, what you studied, and how this person influenced you.',
        NULL, '{"type": "SPEAKING", "passBand": 5.5, "durationSeconds": 120}'::jsonb, point, NULL);
    PERFORM pg_temp.speaking_package('e9afa177-06d5-5a52-868b-6d65bb4d70de', '197f705f-5b5a-5459-8293-21139260d348', '2e1b9a7d-bf2f-5fd8-a716-7d02739b5b22',
        'S6-9-REC', 'Ghi âm: Part 2: mở bài và triển khai theo từng ý', 'PRACTICE_SET', '96146a99-79f7-5359-aed5-637574a91b73', NULL, ARRAY['3680442c-49ca-53d8-bac6-ec1c2acf02eb']::uuid[]);
    INSERT INTO lesson_resources (lesson_id, resource_type, title, file_key, sort_order) VALUES
        ('96146a99-79f7-5359-aed5-637574a91b73', 'SLIDE', 'Slide bài giảng', 'lesson-document/demo-seed-261201/s6-9-slide.pdf', 1),
        ('96146a99-79f7-5359-aed5-637574a91b73', 'DOCUMENT', 'Tài liệu 1: Giáo trình', 'lesson-document/demo-seed-261201/s6-9-handout.pdf', 1),
        ('96146a99-79f7-5359-aed5-637574a91b73', 'DOCUMENT', 'Tài liệu 2: Bài tập luyện thêm', 'lesson-document/demo-seed-261201/s6-9-practice.pdf', 2);
    INSERT INTO lesson_blocks (id, lesson_id, sort_order, block_type) VALUES ('9e60fad5-a1fe-574c-957f-54996d1d4e74', '96146a99-79f7-5359-aed5-637574a91b73', 3, 'VOCABULARY');
    INSERT INTO lesson_block_vocabulary (block_id, vocabulary_sense_id, sort_order) VALUES ('9e60fad5-a1fe-574c-957f-54996d1d4e74', '77388697-56ac-510b-a922-2f000b836bf3', 1);
    INSERT INTO lesson_block_vocabulary (block_id, vocabulary_sense_id, sort_order) VALUES ('9e60fad5-a1fe-574c-957f-54996d1d4e74', '501230a4-7a93-5e18-aac3-461dbbf3486b', 2);
    INSERT INTO lesson_block_vocabulary (block_id, vocabulary_sense_id, sort_order) VALUES ('9e60fad5-a1fe-574c-957f-54996d1d4e74', '1438495a-0c0b-5254-931d-4b4617c9fabe', 3);
    INSERT INTO lesson_block_vocabulary (block_id, vocabulary_sense_id, sort_order) VALUES ('9e60fad5-a1fe-574c-957f-54996d1d4e74', '911e35b0-32c4-50a7-9d4e-10e4bebe6ad0', 4);
    INSERT INTO lesson_block_vocabulary (block_id, vocabulary_sense_id, sort_order) VALUES ('9e60fad5-a1fe-574c-957f-54996d1d4e74', '1a572b4a-eeb7-5c36-b2b5-51140c5fbde1', 5);
    INSERT INTO lesson_block_vocabulary (block_id, vocabulary_sense_id, sort_order) VALUES ('9e60fad5-a1fe-574c-957f-54996d1d4e74', 'a9413359-f9e6-54e1-8a05-25f1123af5e5', 6);

    -- S6-10
    SELECT id INTO STRICT point FROM knowledge_points WHERE code = 'S65_GRAMMAR_RANGE';
    INSERT INTO lessons (id, topic_id, code, title, summary, summary_markdown, sort_order, status, estimated_minutes)
    VALUES ('48bdc6ff-2057-515e-b338-ccb222a877b5', 'fcb81da2-c5f5-5b6f-b33e-2188b5cbefef', 'S6-10', 'Part 2: kể chuyện bằng thì quá khứ và từ nối thời gian', 'Quá khứ đơn cho sự kiện chính.', E'## Part 2: kể chuyện bằng thì quá khứ và từ nối thời gian\n\n- Quá khứ đơn cho sự kiện chính.\n- Quá khứ tiếp diễn cho bối cảnh.\n- Quá khứ hoàn thành cho việc xảy ra trước.\n\n**Ví dụ:** It was raining and we were waiting for the bus when we saw an old friend.', 3, 'PUBLISHED', 10);
    INSERT INTO lesson_knowledge_points (lesson_id, knowledge_point_id) VALUES ('48bdc6ff-2057-515e-b338-ccb222a877b5', point);
    INSERT INTO lesson_blocks (lesson_id, sort_order, block_type, text_content) VALUES ('48bdc6ff-2057-515e-b338-ccb222a877b5', 1, 'TEXT', E'Khi kể chuyện, dùng quá khứ đơn cho các sự kiện chính, quá khứ tiếp diễn cho bối cảnh ("I was walking when..."), quá khứ hoàn thành cho việc xảy ra trước ("By the time we arrived, the film had started"). Nối các sự kiện bằng "First", "After that", "Eventually".\n\nVí dụ: It was raining and we were waiting for the bus when we saw an old friend.');
    INSERT INTO lesson_blocks (id, lesson_id, sort_order, block_type) VALUES ('1590c517-19b2-5196-aedd-46433c21bb62', '48bdc6ff-2057-515e-b338-ccb222a877b5', 2, 'EXERCISE');
    PERFORM pg_temp.speaking_question('fea8fb9c-df01-51ee-bf25-566618436745', 'ae628421-7807-5678-a831-d066bf5c0fa0', 'MULTIPLE_CHOICE', 'Which sentence sets the scene correctly?',
        '[{"optionKey":"A","content":"It was raining and we were waiting for the bus when we saw an old friend.","sortOrder":1},{"optionKey":"B","content":"It rains and we wait for the bus when we saw an old friend.","sortOrder":2},{"optionKey":"C","content":"It was raining and we wait for the bus when we see an old friend.","sortOrder":3}]'::jsonb, '{"type": "CHOICE", "correct": "A"}'::jsonb, point, 'Bối cảnh dùng quá khứ tiếp diễn, sự kiện xen vào dùng quá khứ đơn.');
    PERFORM pg_temp.speaking_question('695e5986-b7bd-5efb-9270-15c845d36e1d', '9beea880-42c7-58a8-b230-229056b3b335', 'MULTIPLE_CHOICE', 'Which linker shows a later event?',
        '[{"optionKey":"A","content":"Previously,","sortOrder":1},{"optionKey":"B","content":"Meanwhile before,","sortOrder":2},{"optionKey":"C","content":"Eventually,","sortOrder":3}]'::jsonb, '{"type": "CHOICE", "correct": "C"}'::jsonb, point, '"Eventually" chỉ điều xảy ra sau cùng; "Previously" chỉ điều xảy ra trước.');
    PERFORM pg_temp.speaking_question('f18ebf29-d57a-5ae2-973d-db4e87a0d5d3', 'a44294b9-9de2-5e71-aca0-496ac7169c56', 'MULTIPLE_CHOICE', 'Choose the correct sentence: one action finished BEFORE another past action.',
        '[{"optionKey":"A","content":"By the time we arrived, the film starts.","sortOrder":1},{"optionKey":"B","content":"By the time we arrived, the film will start.","sortOrder":2},{"optionKey":"C","content":"By the time we arrived, the film had started.","sortOrder":3}]'::jsonb, '{"type": "CHOICE", "correct": "C"}'::jsonb, point, 'Việc xảy ra trước một mốc trong quá khứ dùng quá khứ hoàn thành.');
    PERFORM pg_temp.speaking_question('7a16e177-e646-55c5-9804-bd9b6d695c8a', '8aa3022b-320d-509c-9d55-6667912ac2fa', 'MULTIPLE_CHOICE', 'Fix the mistake: "When I was a child, I am going to the sea every summer."',
        '[{"optionKey":"A","content":"When I was a child, I have gone to the sea every summer.","sortOrder":1},{"optionKey":"B","content":"When I was a child, I will go to the sea every summer.","sortOrder":2},{"optionKey":"C","content":"When I was a child, I went to the sea every summer.","sortOrder":3}]'::jsonb, '{"type": "CHOICE", "correct": "C"}'::jsonb, point, 'Thói quen trong quá khứ dùng quá khứ đơn (hoặc "used to").');
    PERFORM pg_temp.speaking_question('5660e128-1784-5c5d-b4eb-6c0e3cf02ad3', 'fef69a3e-862e-5fd7-9aa7-d5715401879c', 'MULTIPLE_CHOICE', 'Which sequence of linkers is natural when telling a story?',
        '[{"optionKey":"A","content":"First, ... After that, ... In the end,","sortOrder":1},{"optionKey":"B","content":"Because, however, therefore,","sortOrder":2},{"optionKey":"C","content":"In conclusion, firstly, finally, firstly,","sortOrder":3}]'::jsonb, '{"type": "CHOICE", "correct": "A"}'::jsonb, point, 'Dãy từ nối thời gian giúp kể chuyện theo thứ tự rõ ràng.');
    INSERT INTO lesson_block_questions (block_id, question_version_id, sort_order) VALUES ('1590c517-19b2-5196-aedd-46433c21bb62', 'ae628421-7807-5678-a831-d066bf5c0fa0', 1);
    INSERT INTO lesson_block_questions (block_id, question_version_id, sort_order) VALUES ('1590c517-19b2-5196-aedd-46433c21bb62', '9beea880-42c7-58a8-b230-229056b3b335', 2);
    PERFORM pg_temp.speaking_package('596a72a9-9999-5e64-9aa7-202326fe8dbd', '159a5f1d-ef8f-5004-b065-ea8793829e45', '672230d5-e67d-5e21-9aca-dc0333f2f9ff',
        'S6-10-PS', 'Luyện tập: Part 2: kể chuyện bằng thì quá khứ và từ nối thời gian', 'PRACTICE_SET', '48bdc6ff-2057-515e-b338-ccb222a877b5', NULL, ARRAY['a44294b9-9de2-5e71-aca0-496ac7169c56', '8aa3022b-320d-509c-9d55-6667912ac2fa', 'fef69a3e-862e-5fd7-9aa7-d5715401879c']::uuid[]);
    PERFORM pg_temp.speaking_question('006f899b-ac9f-5f83-b861-be9be80f4c70', '3bb65b1a-f7da-5283-b2f3-9a5e50b74fa8', 'SPEAKING', 'Describe a memorable trip you took. Say where you went, who you went with, what happened, and how you felt.',
        NULL, '{"type": "SPEAKING", "passBand": 5.5, "durationSeconds": 120}'::jsonb, point, NULL);
    PERFORM pg_temp.speaking_package('fa743ac5-3bea-58f3-afd8-6265cbe3fd2d', 'c90dcf16-a983-56b1-b8f2-58e91f92945b', 'd3147fa3-b2d9-5b51-8e53-faf71a269084',
        'S6-10-REC', 'Ghi âm: Part 2: kể chuyện bằng thì quá khứ và từ nối thời gian', 'PRACTICE_SET', '48bdc6ff-2057-515e-b338-ccb222a877b5', NULL, ARRAY['3bb65b1a-f7da-5283-b2f3-9a5e50b74fa8']::uuid[]);
    INSERT INTO lesson_resources (lesson_id, resource_type, title, file_key, sort_order) VALUES
        ('48bdc6ff-2057-515e-b338-ccb222a877b5', 'SLIDE', 'Slide bài giảng', 'lesson-document/demo-seed-261201/s6-10-slide.pdf', 1),
        ('48bdc6ff-2057-515e-b338-ccb222a877b5', 'DOCUMENT', 'Tài liệu 1: Giáo trình', 'lesson-document/demo-seed-261201/s6-10-handout.pdf', 1),
        ('48bdc6ff-2057-515e-b338-ccb222a877b5', 'DOCUMENT', 'Tài liệu 2: Bài tập luyện thêm', 'lesson-document/demo-seed-261201/s6-10-practice.pdf', 2);
    INSERT INTO lesson_blocks (id, lesson_id, sort_order, block_type) VALUES ('9d8052f4-981a-55bf-a23e-0c011eabc996', '48bdc6ff-2057-515e-b338-ccb222a877b5', 3, 'VOCABULARY');
    INSERT INTO lesson_block_vocabulary (block_id, vocabulary_sense_id, sort_order) VALUES ('9d8052f4-981a-55bf-a23e-0c011eabc996', '4b5c7b4c-7e3a-5254-9bea-c66900cd30a5', 1);
    INSERT INTO lesson_block_vocabulary (block_id, vocabulary_sense_id, sort_order) VALUES ('9d8052f4-981a-55bf-a23e-0c011eabc996', 'd245378b-868d-5ec4-915b-b463ca803e44', 2);
    INSERT INTO lesson_block_vocabulary (block_id, vocabulary_sense_id, sort_order) VALUES ('9d8052f4-981a-55bf-a23e-0c011eabc996', '452d6524-b4d3-5f32-9adb-0387c32c422f', 3);
    INSERT INTO lesson_block_vocabulary (block_id, vocabulary_sense_id, sort_order) VALUES ('9d8052f4-981a-55bf-a23e-0c011eabc996', 'a9651eed-2937-5935-8db7-a1ddf8bde859', 4);
    INSERT INTO lesson_block_vocabulary (block_id, vocabulary_sense_id, sort_order) VALUES ('9d8052f4-981a-55bf-a23e-0c011eabc996', 'e5b78704-ca93-5ffe-bba0-c00b485c6070', 5);
    INSERT INTO lesson_block_vocabulary (block_id, vocabulary_sense_id, sort_order) VALUES ('9d8052f4-981a-55bf-a23e-0c011eabc996', 'f46884b1-305c-5610-a9d2-1539e5ca76fc', 6);

    -- S6-11
    SELECT id INTO STRICT point FROM knowledge_points WHERE code = 'S60_PART2_LONG_TURN';
    INSERT INTO lessons (id, topic_id, code, title, summary, summary_markdown, sort_order, status, estimated_minutes)
    VALUES ('90441074-eda7-5e52-a4e4-9fff9c00c105', 'fcb81da2-c5f5-5b6f-b33e-2188b5cbefef', 'S6-11', 'Part 2: kết bài và trả lời câu hỏi phụ', 'Kết bằng cảm nhận hoặc điều rút ra.', E'## Part 2: kết bài và trả lời câu hỏi phụ\n\n- Kết bằng cảm nhận hoặc điều rút ra.\n- Câu hỏi phụ trả lời ngắn nhưng có lý do.\n- Dừng khi giám khảo nói "Thank you".\n\n**Ví dụ:** Looking back, it was the trip that taught me to be more independent, and I''d love to go again.', 4, 'PUBLISHED', 10);
    INSERT INTO lesson_knowledge_points (lesson_id, knowledge_point_id) VALUES ('90441074-eda7-5e52-a4e4-9fff9c00c105', point);
    INSERT INTO lesson_blocks (lesson_id, sort_order, block_type, text_content) VALUES ('90441074-eda7-5e52-a4e4-9fff9c00c105', 1, 'TEXT', E'Đừng dừng đột ngột. Hãy kết bằng một cảm nhận hoặc điều rút ra ("Looking back, ..."). Sau bài nói, giám khảo có thể hỏi một hai câu ngắn ("Would you recommend it?"): trả lời trong một hai câu, có lý do, không nói thêm hai phút.\n\nVí dụ: Looking back, it was the trip that taught me to be more independent, and I''d love to go again.');
    INSERT INTO lesson_blocks (id, lesson_id, sort_order, block_type) VALUES ('77020d9d-21de-5f42-8e64-d5677f074a0a', '90441074-eda7-5e52-a4e4-9fff9c00c105', 2, 'EXERCISE');
    PERFORM pg_temp.speaking_question('5dce630a-0d87-56f0-b718-7e775a093e38', '392c3eb2-1e1d-541e-80b2-0d26966b6a54', 'MULTIPLE_CHOICE', 'Which is the best ending for a Part 2 talk about a trip?',
        '[{"optionKey":"A","content":"That''s all. Thank you.","sortOrder":1},{"optionKey":"B","content":"Looking back, it was the trip that taught me to be more independent, and I''d love to go again.","sortOrder":2},{"optionKey":"C","content":"I don''t know what else to say.","sortOrder":3}]'::jsonb, '{"type": "CHOICE", "correct": "B"}'::jsonb, point, 'Câu kết đúng nêu điều rút ra và cảm nhận, thay vì dừng đột ngột.');
    PERFORM pg_temp.speaking_question('354854ca-b7ca-57a7-a6d6-1ed3289ffc80', 'd2912000-abfd-5ef3-bf8c-f4783478ace9', 'MULTIPLE_CHOICE', 'The examiner asks: "Would you recommend this place to others?" Which answer is best?',
        '[{"optionKey":"A","content":"Yes.","sortOrder":1},{"optionKey":"B","content":"Definitely, especially for people who enjoy quiet nature, because the scenery is stunning and prices are reasonable.","sortOrder":2},{"optionKey":"C","content":"That was already said.","sortOrder":3}]'::jsonb, '{"type": "CHOICE", "correct": "B"}'::jsonb, point, 'Câu đúng trả lời thẳng và có lý do, vẫn ngắn gọn.');
    PERFORM pg_temp.speaking_question('6f505196-13d9-544b-a14f-4a893d502234', '2daef8a4-422c-53c0-a095-489f278d05d9', 'MULTIPLE_CHOICE', 'How long should a follow-up answer be?',
        '[{"optionKey":"A","content":"One or two sentences.","sortOrder":1},{"optionKey":"B","content":"Another two-minute talk.","sortOrder":2},{"optionKey":"C","content":"No answer at all.","sortOrder":3}]'::jsonb, '{"type": "CHOICE", "correct": "A"}'::jsonb, point, 'Câu hỏi phụ chỉ cần câu trả lời ngắn có lý do.');
    PERFORM pg_temp.speaking_question('d5d19030-4eec-5c10-b3c5-6038b58c54a4', '810dc2e6-0d22-55ca-9c68-1eee04729cad', 'MULTIPLE_CHOICE', 'Which phrase signals that you are finishing?',
        '[{"optionKey":"A","content":"To begin with,","sortOrder":1},{"optionKey":"B","content":"Meanwhile,","sortOrder":2},{"optionKey":"C","content":"To sum up,","sortOrder":3}]'::jsonb, '{"type": "CHOICE", "correct": "C"}'::jsonb, point, '"To sum up" báo hiệu phần kết.');
    PERFORM pg_temp.speaking_question('4be63e15-8c5f-57f8-9d98-21d12d51c5ef', 'aefdcb0c-d671-5b4e-a51f-dd3846e1374a', 'MULTIPLE_CHOICE', 'The examiner says "Thank you" while you are still speaking. What should you do?',
        '[{"optionKey":"A","content":"Continue for another minute.","sortOrder":1},{"optionKey":"B","content":"Ask the examiner to repeat.","sortOrder":2},{"optionKey":"C","content":"Stop and wait for the next question.","sortOrder":3}]'::jsonb, '{"type": "CHOICE", "correct": "C"}'::jsonb, point, 'Giám khảo ngắt khi đã đủ thời gian, nên dừng lại là đúng.');
    INSERT INTO lesson_block_questions (block_id, question_version_id, sort_order) VALUES ('77020d9d-21de-5f42-8e64-d5677f074a0a', '392c3eb2-1e1d-541e-80b2-0d26966b6a54', 1);
    INSERT INTO lesson_block_questions (block_id, question_version_id, sort_order) VALUES ('77020d9d-21de-5f42-8e64-d5677f074a0a', 'd2912000-abfd-5ef3-bf8c-f4783478ace9', 2);
    PERFORM pg_temp.speaking_package('2a3acc3b-a240-5bab-bd21-5248240cfb74', '96c90797-3cea-5e71-a3b6-f83df14457b4', '5107ad2e-597f-54c9-8983-89414b0eb913',
        'S6-11-PS', 'Luyện tập: Part 2: kết bài và trả lời câu hỏi phụ', 'PRACTICE_SET', '90441074-eda7-5e52-a4e4-9fff9c00c105', NULL, ARRAY['2daef8a4-422c-53c0-a095-489f278d05d9', '810dc2e6-0d22-55ca-9c68-1eee04729cad', 'aefdcb0c-d671-5b4e-a51f-dd3846e1374a']::uuid[]);
    PERFORM pg_temp.speaking_question('926ef484-de13-5081-913d-04fdb5595132', 'c66dd1d0-21c7-5593-aeb9-6b4eb8812d7b', 'SPEAKING', 'Describe a place you would recommend to a friend. Say where it is, what people can do there, and finish with a clear conclusion.',
        NULL, '{"type": "SPEAKING", "passBand": 5.5, "durationSeconds": 120}'::jsonb, point, NULL);
    PERFORM pg_temp.speaking_package('27d558f4-60f6-5973-9614-1074d6d3f3f1', '12dcf358-fe07-534f-8042-672c07b57dc9', 'c74d5a33-572c-5a54-8b02-4da30ee45e81',
        'S6-11-REC', 'Ghi âm: Part 2: kết bài và trả lời câu hỏi phụ', 'PRACTICE_SET', '90441074-eda7-5e52-a4e4-9fff9c00c105', NULL, ARRAY['c66dd1d0-21c7-5593-aeb9-6b4eb8812d7b']::uuid[]);
    INSERT INTO lesson_resources (lesson_id, resource_type, title, file_key, sort_order) VALUES
        ('90441074-eda7-5e52-a4e4-9fff9c00c105', 'SLIDE', 'Slide bài giảng', 'lesson-document/demo-seed-261201/s6-11-slide.pdf', 1),
        ('90441074-eda7-5e52-a4e4-9fff9c00c105', 'DOCUMENT', 'Tài liệu 1: Giáo trình', 'lesson-document/demo-seed-261201/s6-11-handout.pdf', 1),
        ('90441074-eda7-5e52-a4e4-9fff9c00c105', 'DOCUMENT', 'Tài liệu 2: Bài tập luyện thêm', 'lesson-document/demo-seed-261201/s6-11-practice.pdf', 2);
    INSERT INTO lesson_blocks (id, lesson_id, sort_order, block_type) VALUES ('5073d815-89f6-50c3-8447-1d5e9f8076e5', '90441074-eda7-5e52-a4e4-9fff9c00c105', 3, 'VOCABULARY');
    INSERT INTO lesson_block_vocabulary (block_id, vocabulary_sense_id, sort_order) VALUES ('5073d815-89f6-50c3-8447-1d5e9f8076e5', '2095f749-5133-50e5-8bbb-64e777683af0', 1);
    INSERT INTO lesson_block_vocabulary (block_id, vocabulary_sense_id, sort_order) VALUES ('5073d815-89f6-50c3-8447-1d5e9f8076e5', 'e47d56e0-7ac7-54b5-91b1-9fe5a0632f3f', 2);
    INSERT INTO lesson_block_vocabulary (block_id, vocabulary_sense_id, sort_order) VALUES ('5073d815-89f6-50c3-8447-1d5e9f8076e5', 'f46884b1-305c-5610-a9d2-1539e5ca76fc', 3);
    INSERT INTO lesson_block_vocabulary (block_id, vocabulary_sense_id, sort_order) VALUES ('5073d815-89f6-50c3-8447-1d5e9f8076e5', '7a000000-0000-4000-8000-000000000009', 4);
    INSERT INTO lesson_block_vocabulary (block_id, vocabulary_sense_id, sort_order) VALUES ('5073d815-89f6-50c3-8447-1d5e9f8076e5', 'd251900d-cb83-5e03-b3c8-7637149970cb', 5);
    INSERT INTO lesson_block_vocabulary (block_id, vocabulary_sense_id, sort_order) VALUES ('5073d815-89f6-50c3-8447-1d5e9f8076e5', '7a000000-0000-4000-8000-000000000032', 6);

    -- Final test of the chặng
    SELECT id INTO STRICT point FROM knowledge_points WHERE code = 'S60_PART2_LONG_TURN';
    PERFORM pg_temp.speaking_question('544082d0-a80b-5d68-83a1-fc05f0c4dcc6', '0899322e-24c6-5bfe-85fb-cec80ee686fd', 'MULTIPLE_CHOICE', 'What should you write during the one-minute preparation?',
        '[{"optionKey":"A","content":"Keywords for each bullet point.","sortOrder":1},{"optionKey":"B","content":"A full script.","sortOrder":2},{"optionKey":"C","content":"Nothing at all.","sortOrder":3}]'::jsonb, '{"type": "CHOICE", "correct": "A"}'::jsonb, point, 'Từ khóa giúp bạn nói theo thứ tự mà không bị đọc.');
    PERFORM pg_temp.speaking_question('8e6674b1-df71-5e00-a21e-75ff74f1335e', 'a3d1b396-8cd5-5fb9-945c-d93c0a99ec01', 'MULTIPLE_CHOICE', 'Which opening is clearest for "Describe a film you enjoyed"?',
        '[{"optionKey":"A","content":"Film is entertaining.","sortOrder":1},{"optionKey":"B","content":"I''d like to talk about a comedy I watched last year, which made me laugh a lot.","sortOrder":2},{"optionKey":"C","content":"Well, um, films.","sortOrder":3}]'::jsonb, '{"type": "CHOICE", "correct": "B"}'::jsonb, point, 'Câu mở đúng nêu rõ bộ phim và hướng của bài nói.');
    PERFORM pg_temp.speaking_question('a3fa6565-3a0c-504a-b6e1-d5a95041ad77', '2e818cd6-84f7-5683-ac54-47a652266844', 'MULTIPLE_CHOICE', 'Choose the correct sentence.',
        '[{"optionKey":"A","content":"When we got to the station, the train already leaves.","sortOrder":1},{"optionKey":"B","content":"When we got to the station, the train had already left.","sortOrder":2},{"optionKey":"C","content":"When we got to the station, the train will already leave.","sortOrder":3}]'::jsonb, '{"type": "CHOICE", "correct": "B"}'::jsonb, point, 'Việc xảy ra trước một mốc trong quá khứ dùng quá khứ hoàn thành.');
    PERFORM pg_temp.speaking_question('e5ebde17-5829-525b-b99e-306f45b18090', 'd158d163-a300-5bff-8c77-4427e1111a29', 'MULTIPLE_CHOICE', 'Which ending is best for a Part 2 talk?',
        '[{"optionKey":"A","content":"That is all I know.","sortOrder":1},{"optionKey":"B","content":"Looking back, that day taught me to be more patient.","sortOrder":2},{"optionKey":"C","content":"I cannot continue.","sortOrder":3}]'::jsonb, '{"type": "CHOICE", "correct": "B"}'::jsonb, point, 'Câu kết đúng nêu điều rút ra thay vì dừng đột ngột.');
    PERFORM pg_temp.speaking_package('6c8ed2b2-8c67-525f-8a8f-ce33a3ec1a0a', '0009e936-117e-5596-9d7f-e3ac2bed47b2', '4b22ad58-3d0f-5879-b8e7-3e8a80476a14',
        'C60-TT-SPEAKING_PART2', 'Speaking Part 2: bài nói 2 phút: kiểm tra chặng', 'TOPIC_TEST', NULL, 'fcb81da2-c5f5-5b6f-b33e-2188b5cbefef', ARRAY['0899322e-24c6-5bfe-85fb-cec80ee686fd', 'a3d1b396-8cd5-5fb9-945c-d93c0a99ec01', '2e818cd6-84f7-5683-ac54-47a652266844', 'd158d163-a300-5bff-8c77-4427e1111a29']::uuid[]);

    -- Speaking Part 3: thảo luận và lập luận
    INSERT INTO topics (id, code, name, sort_order, status, skill, course_id, description)
    VALUES ('05dc898a-9955-50df-adda-e6d968653ace', 'IELTS_6_0_SPEAKING_PART3', 'Speaking Part 3: thảo luận và lập luận', 615, 'ACTIVE', 'SPEAKING', course, 'Nêu ý kiến, so sánh, dự đoán và phản biện trong phần thảo luận trừu tượng.');

    -- S6-12
    SELECT id INTO STRICT point FROM knowledge_points WHERE code = 'S65_PART3_DISCUSSION';
    INSERT INTO lessons (id, topic_id, code, title, summary, summary_markdown, sort_order, status, estimated_minutes)
    VALUES ('24bf3308-78ee-59fe-a81a-d64df4d91099', '05dc898a-9955-50df-adda-e6d968653ace', 'S6-12', 'Part 3: nêu ý kiến và giải thích', 'Nêu ý kiến của chính bạn.', E'## Part 3: nêu ý kiến và giải thích\n\n- Nêu ý kiến của chính bạn.\n- Giải thích bằng lý do.\n- Đưa ví dụ cụ thể.\n\n**Ví dụ:** I think cities need more parks, mainly because people have little space to exercise. For instance, many people jog on the pavement.', 1, 'PUBLISHED', 10);
    INSERT INTO lesson_knowledge_points (lesson_id, knowledge_point_id) VALUES ('24bf3308-78ee-59fe-a81a-d64df4d91099', point);
    INSERT INTO lesson_blocks (lesson_id, sort_order, block_type, text_content) VALUES ('24bf3308-78ee-59fe-a81a-d64df4d91099', 1, 'TEXT', E'Câu hỏi Part 3 thường trừu tượng hơn Part 1. Hãy trả lời theo khung: ý kiến → lý do → ví dụ → (kết quả). Cụm gợi ý: "From my point of view...", "mainly because...", "For instance...", "which means...".\n\nVí dụ: I think cities need more parks, mainly because people have little space to exercise. For instance, many people jog on the pavement.');
    INSERT INTO lesson_blocks (id, lesson_id, sort_order, block_type) VALUES ('60e9a8eb-5e98-545d-a87e-f41047c6e7d9', '24bf3308-78ee-59fe-a81a-d64df4d91099', 2, 'EXERCISE');
    PERFORM pg_temp.speaking_question('141fd953-8322-59ab-a962-a284fee0b467', '86b46d46-9e6a-5a43-8ff1-e7c344b5842a', 'MULTIPLE_CHOICE', 'Which answer follows the structure opinion + reason + example?',
        '[{"optionKey":"A","content":"Parks are green.","sortOrder":1},{"optionKey":"B","content":"Because.","sortOrder":2},{"optionKey":"C","content":"I think cities need more parks, mainly because people have little space to exercise. For instance, in my city many people jog on the pavement.","sortOrder":3}]'::jsonb, '{"type": "CHOICE", "correct": "C"}'::jsonb, point, 'Câu đúng có ý kiến, lý do và ví dụ.');
    PERFORM pg_temp.speaking_question('f8eeef09-f9c8-5822-baad-eb29bd1be4e6', 'ee9cd15a-303c-53e4-85f8-83e9a34fb190', 'MULTIPLE_CHOICE', 'Which phrase introduces an opinion naturally?',
        '[{"optionKey":"A","content":"As a result,","sortOrder":1},{"optionKey":"B","content":"On the other hand,","sortOrder":2},{"optionKey":"C","content":"From my point of view,","sortOrder":3}]'::jsonb, '{"type": "CHOICE", "correct": "C"}'::jsonb, point, '"From my point of view" mở đầu một ý kiến.');
    PERFORM pg_temp.speaking_question('40420281-6f9c-50ed-abb1-1afe342d46f7', '55a6fdd9-0a29-5f1e-913c-6050cda10ca4', 'MULTIPLE_CHOICE', 'Why is "Some people say so" a weak answer?',
        '[{"optionKey":"A","content":"It is too long.","sortOrder":1},{"optionKey":"B","content":"It gives no personal opinion and no reason.","sortOrder":2},{"optionKey":"C","content":"It uses a polite phrase.","sortOrder":3}]'::jsonb, '{"type": "CHOICE", "correct": "B"}'::jsonb, point, 'Part 3 cần ý kiến của bạn kèm lý do.');
    PERFORM pg_temp.speaking_question('d43f3f52-a938-5ac2-807a-0b93aa85c95f', '09e78db4-f4bb-5092-a305-943c37827b1d', 'MULTIPLE_CHOICE', 'Which phrase introduces an example?',
        '[{"optionKey":"A","content":"In contrast,","sortOrder":1},{"optionKey":"B","content":"Even so,","sortOrder":2},{"optionKey":"C","content":"For instance,","sortOrder":3}]'::jsonb, '{"type": "CHOICE", "correct": "C"}'::jsonb, point, '"For instance" mở đầu một ví dụ.');
    PERFORM pg_temp.speaking_question('8158d9ab-b90f-51a5-962d-c81828ced3f9', '4f45db78-51db-514a-88c8-f87ece0ccf41', 'MULTIPLE_CHOICE', 'Why do people choose to live in big cities? Which answer is the most developed?',
        '[{"optionKey":"A","content":"One reason is job opportunities. For example, most large companies have offices in the city, so graduates find work more easily.","sortOrder":1},{"optionKey":"B","content":"Many reasons.","sortOrder":2},{"optionKey":"C","content":"People like cities.","sortOrder":3}]'::jsonb, '{"type": "CHOICE", "correct": "A"}'::jsonb, point, 'Câu đúng có lý do, ví dụ và kết quả.');
    INSERT INTO lesson_block_questions (block_id, question_version_id, sort_order) VALUES ('60e9a8eb-5e98-545d-a87e-f41047c6e7d9', '86b46d46-9e6a-5a43-8ff1-e7c344b5842a', 1);
    INSERT INTO lesson_block_questions (block_id, question_version_id, sort_order) VALUES ('60e9a8eb-5e98-545d-a87e-f41047c6e7d9', 'ee9cd15a-303c-53e4-85f8-83e9a34fb190', 2);
    PERFORM pg_temp.speaking_package('328f0763-310c-5113-aba2-0e751f21af2e', 'ab224807-87c2-5024-9cc3-79ca831f0e5b', '65a7dbe8-bf52-58d0-9199-1ed7dd8e1758',
        'S6-12-PS', 'Luyện tập: Part 3: nêu ý kiến và giải thích', 'PRACTICE_SET', '24bf3308-78ee-59fe-a81a-d64df4d91099', NULL, ARRAY['55a6fdd9-0a29-5f1e-913c-6050cda10ca4', '09e78db4-f4bb-5092-a305-943c37827b1d', '4f45db78-51db-514a-88c8-f87ece0ccf41']::uuid[]);
    PERFORM pg_temp.speaking_question('1d223b79-5478-54bc-8ee3-5a1d8016d87a', 'd94fed0b-a36c-5d3b-b322-8da935d6dd25', 'SPEAKING', 'Why do some people prefer to live in a big city? Give your opinion with a reason and an example.',
        NULL, '{"type": "SPEAKING", "passBand": 5.5, "durationSeconds": 60}'::jsonb, point, NULL);
    PERFORM pg_temp.speaking_package('2af5838b-ef8f-5345-a01d-4d2b7f4f21ad', '83edf010-7ed3-53bb-b89f-5a25dabdd080', '22ca1586-046d-5dac-a43a-cc6338a252ce',
        'S6-12-REC', 'Ghi âm: Part 3: nêu ý kiến và giải thích', 'PRACTICE_SET', '24bf3308-78ee-59fe-a81a-d64df4d91099', NULL, ARRAY['d94fed0b-a36c-5d3b-b322-8da935d6dd25']::uuid[]);
    INSERT INTO lesson_resources (lesson_id, resource_type, title, file_key, sort_order) VALUES
        ('24bf3308-78ee-59fe-a81a-d64df4d91099', 'SLIDE', 'Slide bài giảng', 'lesson-document/demo-seed-261201/s6-12-slide.pdf', 1),
        ('24bf3308-78ee-59fe-a81a-d64df4d91099', 'DOCUMENT', 'Tài liệu 1: Giáo trình', 'lesson-document/demo-seed-261201/s6-12-handout.pdf', 1),
        ('24bf3308-78ee-59fe-a81a-d64df4d91099', 'DOCUMENT', 'Tài liệu 2: Bài tập luyện thêm', 'lesson-document/demo-seed-261201/s6-12-practice.pdf', 2);
    INSERT INTO lesson_blocks (id, lesson_id, sort_order, block_type) VALUES ('e36f6f11-70b6-5635-8845-537713362081', '24bf3308-78ee-59fe-a81a-d64df4d91099', 3, 'VOCABULARY');
    INSERT INTO lesson_block_vocabulary (block_id, vocabulary_sense_id, sort_order) VALUES ('e36f6f11-70b6-5635-8845-537713362081', '34064f6f-2afa-5c25-bbe0-93898feca0a3', 1);
    INSERT INTO lesson_block_vocabulary (block_id, vocabulary_sense_id, sort_order) VALUES ('e36f6f11-70b6-5635-8845-537713362081', 'b552fd74-dbcc-5d5b-bea4-8dd040a4aad1', 2);
    INSERT INTO lesson_block_vocabulary (block_id, vocabulary_sense_id, sort_order) VALUES ('e36f6f11-70b6-5635-8845-537713362081', 'ee92bf37-7f91-5303-8972-595fd5801cee', 3);
    INSERT INTO lesson_block_vocabulary (block_id, vocabulary_sense_id, sort_order) VALUES ('e36f6f11-70b6-5635-8845-537713362081', '86b90e27-355d-56ef-b84d-72c01ef6f610', 4);
    INSERT INTO lesson_block_vocabulary (block_id, vocabulary_sense_id, sort_order) VALUES ('e36f6f11-70b6-5635-8845-537713362081', 'dfab25b8-72be-5918-aab4-32afb5c288c7', 5);
    INSERT INTO lesson_block_vocabulary (block_id, vocabulary_sense_id, sort_order) VALUES ('e36f6f11-70b6-5635-8845-537713362081', '71ca79dd-91f4-5402-bff9-526193215182', 6);

    -- S6-13
    SELECT id INTO STRICT point FROM knowledge_points WHERE code = 'S65_GRAMMAR_RANGE';
    INSERT INTO lessons (id, topic_id, code, title, summary, summary_markdown, sort_order, status, estimated_minutes)
    VALUES ('26f1a4e7-1f32-55f9-a31f-2efddb55e18d', '05dc898a-9955-50df-adda-e6d968653ace', 'S6-13', 'Part 3: so sánh xưa và nay', '"Used to + động từ" cho thói quen trong quá khứ.', E'## Part 3: so sánh xưa và nay\n\n- "Used to + động từ" cho thói quen trong quá khứ.\n- "Whereas / while" để đối chiếu hai vế.\n- "Far / much / slightly" nhấn mức độ so sánh.\n\n**Ví dụ:** In the past people used to write letters, whereas nowadays they mostly send messages.', 2, 'PUBLISHED', 10);
    INSERT INTO lesson_knowledge_points (lesson_id, knowledge_point_id) VALUES ('26f1a4e7-1f32-55f9-a31f-2efddb55e18d', point);
    INSERT INTO lesson_blocks (lesson_id, sort_order, block_type, text_content) VALUES ('26f1a4e7-1f32-55f9-a31f-2efddb55e18d', 1, 'TEXT', E'Nhiều câu Part 3 hỏi về sự thay đổi theo thời gian. Dùng "used to" và quá khứ đơn cho xưa, hiện tại đơn cho nay, và từ nối đối lập như "whereas", "while", "nowadays". So sánh hơn có thể được nhấn bằng "far", "much", "slightly".\n\nVí dụ: In the past people used to write letters, whereas nowadays they mostly send messages.');
    INSERT INTO lesson_blocks (id, lesson_id, sort_order, block_type) VALUES ('58725bea-7609-5c64-ab67-dcc9dad91d46', '26f1a4e7-1f32-55f9-a31f-2efddb55e18d', 2, 'EXERCISE');
    PERFORM pg_temp.speaking_question('1056324c-6919-5af0-a1c3-61c48270ae75', 'cfdddcec-2ec4-55f0-9e6b-0248ccb39b96', 'MULTIPLE_CHOICE', 'Which sentence compares past and present correctly?',
        '[{"optionKey":"A","content":"In the past people use to writing letters, whereas nowadays they messaging.","sortOrder":1},{"optionKey":"B","content":"In the past people will write letters, whereas nowadays they sent messages.","sortOrder":2},{"optionKey":"C","content":"In the past people used to write letters, whereas nowadays they mostly send messages.","sortOrder":3}]'::jsonb, '{"type": "CHOICE", "correct": "C"}'::jsonb, point, 'Câu đúng dùng "used to" cho quá khứ và hiện tại đơn cho hiện nay.');
    PERFORM pg_temp.speaking_question('c366db7b-7da2-5edd-823e-d4969282f3c3', 'c58982a1-975c-51b4-a304-257f9279829a', 'MULTIPLE_CHOICE', 'Which word shows contrast?',
        '[{"optionKey":"A","content":"Moreover","sortOrder":1},{"optionKey":"B","content":"Whereas","sortOrder":2},{"optionKey":"C","content":"For instance","sortOrder":3}]'::jsonb, '{"type": "CHOICE", "correct": "B"}'::jsonb, point, '"Whereas" đối chiếu hai vế; "moreover" bổ sung ý, "for instance" đưa ví dụ.');
    PERFORM pg_temp.speaking_question('a52877b8-e763-588d-8a13-271e5ab79859', 'e8161a49-9316-5eda-a5f8-29ea58246515', 'MULTIPLE_CHOICE', 'Which comparison is natural?',
        '[{"optionKey":"A","content":"Travelling is far easier than it was fifty years ago.","sortOrder":1},{"optionKey":"B","content":"Travelling is more easy than fifty years ago it was.","sortOrder":2},{"optionKey":"C","content":"Travelling is easier than it will fifty years ago.","sortOrder":3}]'::jsonb, '{"type": "CHOICE", "correct": "A"}'::jsonb, point, 'Câu đúng có so sánh hơn và trật tự từ tự nhiên.');
    PERFORM pg_temp.speaking_question('d594a492-907e-5ddf-96fd-898979ada6c4', '5b45e624-c6c7-5679-b64f-ed9a905c2b38', 'MULTIPLE_CHOICE', 'How has shopping changed in your country? Which answer is best?',
        '[{"optionKey":"A","content":"Nowadays many people shop online, which is much more convenient than visiting crowded markets as people used to.","sortOrder":1},{"optionKey":"B","content":"It is different now.","sortOrder":2},{"optionKey":"C","content":"Shopping shopping.","sortOrder":3}]'::jsonb, '{"type": "CHOICE", "correct": "A"}'::jsonb, point, 'Câu đúng so sánh rõ xưa và nay, kèm lý do.');
    PERFORM pg_temp.speaking_question('d8c7a4d8-d48b-5250-b4e0-33821bc6143d', '40d7b1a0-e65e-5634-b28d-05ec0e58c501', 'MULTIPLE_CHOICE', 'Which tense pair is natural for comparing then and now?',
        '[{"optionKey":"A","content":"\"Used to\" or past simple with present simple","sortOrder":1},{"optionKey":"B","content":"Future simple with past perfect","sortOrder":2},{"optionKey":"C","content":"Present perfect continuous with future simple","sortOrder":3}]'::jsonb, '{"type": "CHOICE", "correct": "A"}'::jsonb, point, 'So sánh xưa và nay thường dùng quá khứ với hiện tại.');
    INSERT INTO lesson_block_questions (block_id, question_version_id, sort_order) VALUES ('58725bea-7609-5c64-ab67-dcc9dad91d46', 'cfdddcec-2ec4-55f0-9e6b-0248ccb39b96', 1);
    INSERT INTO lesson_block_questions (block_id, question_version_id, sort_order) VALUES ('58725bea-7609-5c64-ab67-dcc9dad91d46', 'c58982a1-975c-51b4-a304-257f9279829a', 2);
    PERFORM pg_temp.speaking_package('a9d908f2-204d-56dd-9931-143b756fa227', '0ab6407d-c60d-574d-b364-708421a9d8b0', '865f358b-ab77-5f00-b29c-241507593dde',
        'S6-13-PS', 'Luyện tập: Part 3: so sánh xưa và nay', 'PRACTICE_SET', '26f1a4e7-1f32-55f9-a31f-2efddb55e18d', NULL, ARRAY['e8161a49-9316-5eda-a5f8-29ea58246515', '5b45e624-c6c7-5679-b64f-ed9a905c2b38', '40d7b1a0-e65e-5634-b28d-05ec0e58c501']::uuid[]);
    PERFORM pg_temp.speaking_question('04481a15-63a7-5281-a271-38fcbe29637c', '3a698805-e6a8-578e-b4f1-34f5f320a0fa', 'SPEAKING', 'How has the way people communicate changed in the last twenty years? Compare the past and the present.',
        NULL, '{"type": "SPEAKING", "passBand": 5.5, "durationSeconds": 60}'::jsonb, point, NULL);
    PERFORM pg_temp.speaking_package('e5d53322-0a41-54d1-be85-f5129b6c6c8a', '736c16f9-f7fa-56f7-8783-52bcfbf8e5f9', '86b6796b-9a85-5359-b8fb-6998773f4e78',
        'S6-13-REC', 'Ghi âm: Part 3: so sánh xưa và nay', 'PRACTICE_SET', '26f1a4e7-1f32-55f9-a31f-2efddb55e18d', NULL, ARRAY['3a698805-e6a8-578e-b4f1-34f5f320a0fa']::uuid[]);
    INSERT INTO lesson_resources (lesson_id, resource_type, title, file_key, sort_order) VALUES
        ('26f1a4e7-1f32-55f9-a31f-2efddb55e18d', 'SLIDE', 'Slide bài giảng', 'lesson-document/demo-seed-261201/s6-13-slide.pdf', 1),
        ('26f1a4e7-1f32-55f9-a31f-2efddb55e18d', 'DOCUMENT', 'Tài liệu 1: Giáo trình', 'lesson-document/demo-seed-261201/s6-13-handout.pdf', 1),
        ('26f1a4e7-1f32-55f9-a31f-2efddb55e18d', 'DOCUMENT', 'Tài liệu 2: Bài tập luyện thêm', 'lesson-document/demo-seed-261201/s6-13-practice.pdf', 2);
    INSERT INTO lesson_blocks (id, lesson_id, sort_order, block_type) VALUES ('aa6243d5-a251-51a5-8f02-96e5961de915', '26f1a4e7-1f32-55f9-a31f-2efddb55e18d', 3, 'VOCABULARY');
    INSERT INTO lesson_block_vocabulary (block_id, vocabulary_sense_id, sort_order) VALUES ('aa6243d5-a251-51a5-8f02-96e5961de915', '50788bb6-8ebb-5a95-8b5e-8e3608eb8f1a', 1);
    INSERT INTO lesson_block_vocabulary (block_id, vocabulary_sense_id, sort_order) VALUES ('aa6243d5-a251-51a5-8f02-96e5961de915', '715c7849-b23b-5e5b-9615-ae789efc4264', 2);
    INSERT INTO lesson_block_vocabulary (block_id, vocabulary_sense_id, sort_order) VALUES ('aa6243d5-a251-51a5-8f02-96e5961de915', 'd18cd8e5-a37f-5202-a36f-50f5ae31ccc6', 3);
    INSERT INTO lesson_block_vocabulary (block_id, vocabulary_sense_id, sort_order) VALUES ('aa6243d5-a251-51a5-8f02-96e5961de915', 'ad5f00d5-2ba9-5582-859d-f3c4e446fe2b', 4);
    INSERT INTO lesson_block_vocabulary (block_id, vocabulary_sense_id, sort_order) VALUES ('aa6243d5-a251-51a5-8f02-96e5961de915', 'e5b78704-ca93-5ffe-bba0-c00b485c6070', 5);
    INSERT INTO lesson_block_vocabulary (block_id, vocabulary_sense_id, sort_order) VALUES ('aa6243d5-a251-51a5-8f02-96e5961de915', '4b5c7b4c-7e3a-5254-9bea-c66900cd30a5', 6);

    -- S6-14
    SELECT id INTO STRICT point FROM knowledge_points WHERE code = 'S65_PART3_DISCUSSION';
    INSERT INTO lessons (id, topic_id, code, title, summary, summary_markdown, sort_order, status, estimated_minutes)
    VALUES ('3fc019f2-dddd-5c27-83f7-13bd9b7b5cdf', '05dc898a-9955-50df-adda-e6d968653ace', 'S6-14', 'Part 3: dự đoán tương lai và đề xuất giải pháp', 'Dự đoán thận trọng: likely to, probably, might.', E'## Part 3: dự đoán tương lai và đề xuất giải pháp\n\n- Dự đoán thận trọng: likely to, probably, might.\n- Giải pháp: "One way to tackle this would be to...".\n- Điều kiện loại 2 cho tình huống giả định.\n\n**Ví dụ:** If the government banned cars in the centre, the air would be cleaner and the streets safer.', 3, 'PUBLISHED', 10);
    INSERT INTO lesson_knowledge_points (lesson_id, knowledge_point_id) VALUES ('3fc019f2-dddd-5c27-83f7-13bd9b7b5cdf', point);
    INSERT INTO lesson_blocks (lesson_id, sort_order, block_type, text_content) VALUES ('3fc019f2-dddd-5c27-83f7-13bd9b7b5cdf', 1, 'TEXT', E'Khi được hỏi về tương lai, hãy dự đoán thận trọng với "is likely to", "will probably", "might". Khi bàn về giải pháp, dùng "One way to tackle this would be to...", "Governments could...", và câu điều kiện loại 2 cho tình huống giả định: "If cities banned cars, the air would be cleaner."\n\nVí dụ: If the government banned cars in the centre, the air would be cleaner and the streets safer.');
    INSERT INTO lesson_blocks (id, lesson_id, sort_order, block_type) VALUES ('38354333-7af1-5b89-be3b-a3d2882f3732', '3fc019f2-dddd-5c27-83f7-13bd9b7b5cdf', 2, 'EXERCISE');
    PERFORM pg_temp.speaking_question('2795cf6b-269f-5339-800f-1df7678ae8a0', '2acdb8e0-4605-55a2-9a31-f377f9e12455', 'MULTIPLE_CHOICE', 'Which sentence makes a cautious prediction?',
        '[{"optionKey":"A","content":"Public transport is likely to become more popular.","sortOrder":1},{"optionKey":"B","content":"Public transport will for sure be popular absolutely.","sortOrder":2},{"optionKey":"C","content":"Public transport become more popular.","sortOrder":3}]'::jsonb, '{"type": "CHOICE", "correct": "A"}'::jsonb, point, '"Is likely to" là cách dự đoán thận trọng và đúng ngữ pháp.');
    PERFORM pg_temp.speaking_question('033e28ce-76fd-5ce3-ba77-c0f9a84db1f7', '1c3ae7c6-1c7c-5dd2-a409-735d4880429e', 'MULTIPLE_CHOICE', 'Which sentence offers a solution?',
        '[{"optionKey":"A","content":"This problem is difficult, the end.","sortOrder":1},{"optionKey":"B","content":"Problems happen.","sortOrder":2},{"optionKey":"C","content":"One way to tackle this problem would be to improve bus services.","sortOrder":3}]'::jsonb, '{"type": "CHOICE", "correct": "C"}'::jsonb, point, 'Câu đúng đưa ra một giải pháp cụ thể.');
    PERFORM pg_temp.speaking_question('7970230d-a180-59d7-8c49-08cbc3695caf', '88d3ec34-198f-5a06-937b-a4e4f4856557', 'MULTIPLE_CHOICE', 'Complete: "If the government banned cars in the centre, the air ____ cleaner."',
        '[{"optionKey":"A","content":"will been","sortOrder":1},{"optionKey":"B","content":"was being","sortOrder":2},{"optionKey":"C","content":"would be","sortOrder":3}]'::jsonb, '{"type": "CHOICE", "correct": "C"}'::jsonb, point, 'Điều kiện loại 2: If + quá khứ đơn, would + động từ nguyên mẫu.');
    PERFORM pg_temp.speaking_question('e5167daa-c09c-5873-941a-b79e976395f7', '541fb4f8-34a7-55c2-959c-266865ae7732', 'MULTIPLE_CHOICE', 'What can be done to reduce traffic jams? Which answer is best?',
        '[{"optionKey":"A","content":"Nothing.","sortOrder":1},{"optionKey":"B","content":"It is difficult to say jam.","sortOrder":2},{"optionKey":"C","content":"Cities could build more cycle lanes and make public transport cheaper, so fewer people would need to drive.","sortOrder":3}]'::jsonb, '{"type": "CHOICE", "correct": "C"}'::jsonb, point, 'Câu đúng đưa giải pháp cụ thể kèm kết quả.');
    PERFORM pg_temp.speaking_question('5fabbe1b-d425-5a48-8d41-a2b768447462', 'ff1b089d-b702-5758-a32a-f5f90df73109', 'MULTIPLE_CHOICE', 'Which modal verb is the most cautious?',
        '[{"optionKey":"A","content":"must","sortOrder":1},{"optionKey":"B","content":"will definitely","sortOrder":2},{"optionKey":"C","content":"might","sortOrder":3}]'::jsonb, '{"type": "CHOICE", "correct": "C"}'::jsonb, point, '"Might" diễn đạt khả năng thấp, thận trọng nhất.');
    INSERT INTO lesson_block_questions (block_id, question_version_id, sort_order) VALUES ('38354333-7af1-5b89-be3b-a3d2882f3732', '2acdb8e0-4605-55a2-9a31-f377f9e12455', 1);
    INSERT INTO lesson_block_questions (block_id, question_version_id, sort_order) VALUES ('38354333-7af1-5b89-be3b-a3d2882f3732', '1c3ae7c6-1c7c-5dd2-a409-735d4880429e', 2);
    PERFORM pg_temp.speaking_package('3d6fae14-cb46-5d87-ba8d-ae2baa333383', 'b1af76cb-4e5b-5d17-8330-6e707c27303f', '6696e01a-f49e-597e-91af-3d90fa4af6b5',
        'S6-14-PS', 'Luyện tập: Part 3: dự đoán tương lai và đề xuất giải pháp', 'PRACTICE_SET', '3fc019f2-dddd-5c27-83f7-13bd9b7b5cdf', NULL, ARRAY['88d3ec34-198f-5a06-937b-a4e4f4856557', '541fb4f8-34a7-55c2-959c-266865ae7732', 'ff1b089d-b702-5758-a32a-f5f90df73109']::uuid[]);
    PERFORM pg_temp.speaking_question('096e25d5-ace1-5a47-8a9c-05298b7e1042', '688f9e91-54e2-57bc-ac2e-31b72efab8d3', 'SPEAKING', 'How do you think transport in big cities will change in the future? What can be done to reduce traffic?',
        NULL, '{"type": "SPEAKING", "passBand": 5.5, "durationSeconds": 60}'::jsonb, point, NULL);
    PERFORM pg_temp.speaking_package('2c0fc1c1-5ae8-50f3-bd78-a7211d0818e2', '78ce1432-7017-50bf-b04c-9aa010f78a55', '3b768bda-1db5-5a69-aef3-705528ee3235',
        'S6-14-REC', 'Ghi âm: Part 3: dự đoán tương lai và đề xuất giải pháp', 'PRACTICE_SET', '3fc019f2-dddd-5c27-83f7-13bd9b7b5cdf', NULL, ARRAY['688f9e91-54e2-57bc-ac2e-31b72efab8d3']::uuid[]);
    INSERT INTO lesson_resources (lesson_id, resource_type, title, file_key, sort_order) VALUES
        ('3fc019f2-dddd-5c27-83f7-13bd9b7b5cdf', 'SLIDE', 'Slide bài giảng', 'lesson-document/demo-seed-261201/s6-14-slide.pdf', 1),
        ('3fc019f2-dddd-5c27-83f7-13bd9b7b5cdf', 'DOCUMENT', 'Tài liệu 1: Giáo trình', 'lesson-document/demo-seed-261201/s6-14-handout.pdf', 1),
        ('3fc019f2-dddd-5c27-83f7-13bd9b7b5cdf', 'DOCUMENT', 'Tài liệu 2: Bài tập luyện thêm', 'lesson-document/demo-seed-261201/s6-14-practice.pdf', 2);
    INSERT INTO lesson_blocks (id, lesson_id, sort_order, block_type) VALUES ('7b01e123-2346-5b78-a9b0-512ef551a49d', '3fc019f2-dddd-5c27-83f7-13bd9b7b5cdf', 3, 'VOCABULARY');
    INSERT INTO lesson_block_vocabulary (block_id, vocabulary_sense_id, sort_order) VALUES ('7b01e123-2346-5b78-a9b0-512ef551a49d', '0265d7dd-02d5-5072-8406-1ce8f1d8e65c', 1);
    INSERT INTO lesson_block_vocabulary (block_id, vocabulary_sense_id, sort_order) VALUES ('7b01e123-2346-5b78-a9b0-512ef551a49d', '3308e16b-813d-58c6-88c8-f28005e23b08', 2);
    INSERT INTO lesson_block_vocabulary (block_id, vocabulary_sense_id, sort_order) VALUES ('7b01e123-2346-5b78-a9b0-512ef551a49d', '51e82010-8a82-51d9-9f2d-3730acf3f272', 3);
    INSERT INTO lesson_block_vocabulary (block_id, vocabulary_sense_id, sort_order) VALUES ('7b01e123-2346-5b78-a9b0-512ef551a49d', '4f8c8cd7-d34b-5368-b5b4-e7a4538989bc', 4);
    INSERT INTO lesson_block_vocabulary (block_id, vocabulary_sense_id, sort_order) VALUES ('7b01e123-2346-5b78-a9b0-512ef551a49d', '29140e0f-fd88-5896-9fad-c2c3177d699f', 5);
    INSERT INTO lesson_block_vocabulary (block_id, vocabulary_sense_id, sort_order) VALUES ('7b01e123-2346-5b78-a9b0-512ef551a49d', '48b8baa7-105d-5d92-b08d-cdcc97f8b521', 6);

    -- S6-15
    SELECT id INTO STRICT point FROM knowledge_points WHERE code = 'S65_PART3_DISCUSSION';
    INSERT INTO lessons (id, topic_id, code, title, summary, summary_markdown, sort_order, status, estimated_minutes)
    VALUES ('049a6b2f-8c69-5c8f-aca1-8960212a15a7', '05dc898a-9955-50df-adda-e6d968653ace', 'S6-15', 'Part 3: đồng ý, phản biện và nhượng bộ lịch sự', 'Thừa nhận phần đúng trước khi phản biện.', E'## Part 3: đồng ý, phản biện và nhượng bộ lịch sự\n\n- Thừa nhận phần đúng trước khi phản biện.\n- Dùng cụm lịch sự: "I''m not sure I entirely agree".\n- Trình bày hai mặt rồi đưa kết luận.\n\n**Ví dụ:** On the one hand, phones help children contact parents; on the other hand, they can distract them. Overall, clear rules are the best solution.', 4, 'PUBLISHED', 10);
    INSERT INTO lesson_knowledge_points (lesson_id, knowledge_point_id) VALUES ('049a6b2f-8c69-5c8f-aca1-8960212a15a7', point);
    INSERT INTO lesson_blocks (lesson_id, sort_order, block_type, text_content) VALUES ('049a6b2f-8c69-5c8f-aca1-8960212a15a7', 1, 'TEXT', E'Bạn không cần đồng ý hoàn toàn với giám khảo. Hãy thừa nhận phần đúng rồi nêu quan điểm của mình: "That''s true to some extent, but...", "I partly agree, but...". Tránh nói thẳng "You are wrong". Nếu có hai mặt, trình bày cả hai rồi kết luận.\n\nVí dụ: On the one hand, phones help children contact parents; on the other hand, they can distract them. Overall, clear rules are the best solution.');
    INSERT INTO lesson_blocks (id, lesson_id, sort_order, block_type) VALUES ('84936bd7-44b7-50f9-8b5b-74874444e2f7', '049a6b2f-8c69-5c8f-aca1-8960212a15a7', 2, 'EXERCISE');
    PERFORM pg_temp.speaking_question('fcbe5be5-e81c-5bf1-89c2-a26abe05d9ee', '7fe1d2ec-b273-54aa-8d6a-e3aa4817a08f', 'MULTIPLE_CHOICE', 'The examiner says: "Some people think children should not use phones." Which response shows balanced disagreement?',
        '[{"optionKey":"A","content":"You are wrong.","sortOrder":1},{"optionKey":"B","content":"I see the point, but I think with parental limits phones can actually help children learn.","sortOrder":2},{"optionKey":"C","content":"No.","sortOrder":3}]'::jsonb, '{"type": "CHOICE", "correct": "B"}'::jsonb, point, 'Câu đúng thừa nhận ý kia rồi nêu quan điểm có lý do.');
    PERFORM pg_temp.speaking_question('5cc57524-1c94-57ee-b410-78d9e48125fd', '77543db9-0f69-538f-b8ee-237512108acf', 'MULTIPLE_CHOICE', 'Which phrase concedes a point before disagreeing?',
        '[{"optionKey":"A","content":"Because of this,","sortOrder":1},{"optionKey":"B","content":"To begin with,","sortOrder":2},{"optionKey":"C","content":"That''s true to some extent, but...","sortOrder":3}]'::jsonb, '{"type": "CHOICE", "correct": "C"}'::jsonb, point, '"True to some extent, but..." vừa nhượng bộ vừa dẫn sang phản biện.');
    PERFORM pg_temp.speaking_question('934f2600-9a61-569e-bd6f-08cb3067bada', 'b56033ab-9521-5afb-af26-c499cb7c6928', 'MULTIPLE_CHOICE', 'Which sentence is the most polite way to disagree?',
        '[{"optionKey":"A","content":"I''m not sure I entirely agree, because...","sortOrder":1},{"optionKey":"B","content":"That is stupid.","sortOrder":2},{"optionKey":"C","content":"I refuse to discuss this.","sortOrder":3}]'::jsonb, '{"type": "CHOICE", "correct": "A"}'::jsonb, point, 'Câu đúng lịch sự và đi kèm lý do.');
    PERFORM pg_temp.speaking_question('683ef64e-eb20-5368-967e-e0a938fccfd6', '8557341b-4a3b-502a-bc86-c5a17f1d5b35', 'MULTIPLE_CHOICE', 'Which answer gives both sides before a conclusion?',
        '[{"optionKey":"A","content":"Phones are bad.","sortOrder":1},{"optionKey":"B","content":"Phones are good and bad and good.","sortOrder":2},{"optionKey":"C","content":"On the one hand, phones help children contact parents; on the other hand, they can distract them from study. Overall, I think clear rules are the best solution.","sortOrder":3}]'::jsonb, '{"type": "CHOICE", "correct": "C"}'::jsonb, point, 'Câu đúng nêu hai mặt rồi kết luận rõ ràng.');
    PERFORM pg_temp.speaking_question('dbd2ee7f-74be-57ff-9eec-e5bc579497f5', '4d380f5b-59d3-5dce-9fa7-debc93647071', 'MULTIPLE_CHOICE', 'What should you do if you only partly agree?',
        '[{"optionKey":"A","content":"Say which part you agree with and explain what you would add or change.","sortOrder":1},{"optionKey":"B","content":"Say nothing.","sortOrder":2},{"optionKey":"C","content":"Repeat the examiner''s sentence.","sortOrder":3}]'::jsonb, '{"type": "CHOICE", "correct": "A"}'::jsonb, point, 'Nêu rõ phần đồng ý và phần khác biệt cho thấy bạn lập luận được.');
    INSERT INTO lesson_block_questions (block_id, question_version_id, sort_order) VALUES ('84936bd7-44b7-50f9-8b5b-74874444e2f7', '7fe1d2ec-b273-54aa-8d6a-e3aa4817a08f', 1);
    INSERT INTO lesson_block_questions (block_id, question_version_id, sort_order) VALUES ('84936bd7-44b7-50f9-8b5b-74874444e2f7', '77543db9-0f69-538f-b8ee-237512108acf', 2);
    PERFORM pg_temp.speaking_package('adc03a2f-ce50-50d7-9c16-af114cf4e4d1', 'e3d5bac4-2e1a-55b7-80b2-06846869befd', 'bc6ab634-4dfc-5099-a4d0-086d1fb5820a',
        'S6-15-PS', 'Luyện tập: Part 3: đồng ý, phản biện và nhượng bộ lịch sự', 'PRACTICE_SET', '049a6b2f-8c69-5c8f-aca1-8960212a15a7', NULL, ARRAY['b56033ab-9521-5afb-af26-c499cb7c6928', '8557341b-4a3b-502a-bc86-c5a17f1d5b35', '4d380f5b-59d3-5dce-9fa7-debc93647071']::uuid[]);
    PERFORM pg_temp.speaking_question('944b1a04-9371-5d72-b261-74cecc3241f4', '49a1b874-68cf-5967-8281-236464989dc8', 'SPEAKING', 'Some people think children should not use smartphones until they are teenagers. To what extent do you agree?',
        NULL, '{"type": "SPEAKING", "passBand": 5.5, "durationSeconds": 60}'::jsonb, point, NULL);
    PERFORM pg_temp.speaking_package('65e6cb51-7b7a-5ba6-8661-b65b36f75687', 'f8c51896-9ca2-5e5d-9eb2-10a0a3258238', '797d5519-e08b-5606-9548-6716335909e7',
        'S6-15-REC', 'Ghi âm: Part 3: đồng ý, phản biện và nhượng bộ lịch sự', 'PRACTICE_SET', '049a6b2f-8c69-5c8f-aca1-8960212a15a7', NULL, ARRAY['49a1b874-68cf-5967-8281-236464989dc8']::uuid[]);
    INSERT INTO lesson_resources (lesson_id, resource_type, title, file_key, sort_order) VALUES
        ('049a6b2f-8c69-5c8f-aca1-8960212a15a7', 'SLIDE', 'Slide bài giảng', 'lesson-document/demo-seed-261201/s6-15-slide.pdf', 1),
        ('049a6b2f-8c69-5c8f-aca1-8960212a15a7', 'DOCUMENT', 'Tài liệu 1: Giáo trình', 'lesson-document/demo-seed-261201/s6-15-handout.pdf', 1),
        ('049a6b2f-8c69-5c8f-aca1-8960212a15a7', 'DOCUMENT', 'Tài liệu 2: Bài tập luyện thêm', 'lesson-document/demo-seed-261201/s6-15-practice.pdf', 2);
    INSERT INTO lesson_blocks (id, lesson_id, sort_order, block_type) VALUES ('16a75ea3-b5a6-5abc-bf5e-8f21c6ccfe2b', '049a6b2f-8c69-5c8f-aca1-8960212a15a7', 3, 'VOCABULARY');
    INSERT INTO lesson_block_vocabulary (block_id, vocabulary_sense_id, sort_order) VALUES ('16a75ea3-b5a6-5abc-bf5e-8f21c6ccfe2b', 'ee0fcad1-f811-59bd-bbf9-32a21f7afbd7', 1);
    INSERT INTO lesson_block_vocabulary (block_id, vocabulary_sense_id, sort_order) VALUES ('16a75ea3-b5a6-5abc-bf5e-8f21c6ccfe2b', 'f78aff29-3712-53ff-9540-9c79667a3113', 2);
    INSERT INTO lesson_block_vocabulary (block_id, vocabulary_sense_id, sort_order) VALUES ('16a75ea3-b5a6-5abc-bf5e-8f21c6ccfe2b', '7a000000-0000-4000-8000-000000000032', 3);
    INSERT INTO lesson_block_vocabulary (block_id, vocabulary_sense_id, sort_order) VALUES ('16a75ea3-b5a6-5abc-bf5e-8f21c6ccfe2b', '988587b3-fed9-584d-bc48-188fa6bf3f52', 4);
    INSERT INTO lesson_block_vocabulary (block_id, vocabulary_sense_id, sort_order) VALUES ('16a75ea3-b5a6-5abc-bf5e-8f21c6ccfe2b', 'f2b2eb30-0131-5f40-9f04-0b15bc2ef915', 5);
    INSERT INTO lesson_block_vocabulary (block_id, vocabulary_sense_id, sort_order) VALUES ('16a75ea3-b5a6-5abc-bf5e-8f21c6ccfe2b', 'f1b5462c-f64b-50f8-a47c-6d69339082c4', 6);

    -- Final test of the chặng
    SELECT id INTO STRICT point FROM knowledge_points WHERE code = 'S65_PART3_DISCUSSION';
    PERFORM pg_temp.speaking_question('5b5b5aff-4387-5d51-80e8-c0893182cd8c', '35c73ddf-1b5e-5328-99c1-d3728c26b9e2', 'MULTIPLE_CHOICE', '"Do you think technology makes people lonelier?" Which answer is the most developed?',
        '[{"optionKey":"A","content":"Yes.","sortOrder":1},{"optionKey":"B","content":"To some extent, yes. People often chat online instead of meeting, so friendships can feel less close. For instance, my cousins message every day but rarely visit.","sortOrder":2},{"optionKey":"C","content":"Technology is modern.","sortOrder":3}]'::jsonb, '{"type": "CHOICE", "correct": "B"}'::jsonb, point, 'Câu đúng có ý kiến, lý do và ví dụ.');
    PERFORM pg_temp.speaking_question('18a2b097-37c9-5784-9e63-0818c83804da', '3b21c530-c485-5b7f-8ad2-b505590b7502', 'MULTIPLE_CHOICE', 'Which phrase concedes a point before disagreeing?',
        '[{"optionKey":"A","content":"You are wrong, and...","sortOrder":1},{"optionKey":"B","content":"Obviously not,","sortOrder":2},{"optionKey":"C","content":"That''s partly true, but...","sortOrder":3}]'::jsonb, '{"type": "CHOICE", "correct": "C"}'::jsonb, point, 'Nhượng bộ trước rồi mới phản biện là cách lịch sự.');
    PERFORM pg_temp.speaking_question('cfc070e7-25f2-594b-8d02-f8b4865d32fd', '0e10c4c2-e1c9-53dd-9210-0232b9fbb096', 'MULTIPLE_CHOICE', 'Complete: "If more cities built cycle lanes, fewer people ____ cars."',
        '[{"optionKey":"A","content":"will used","sortOrder":1},{"optionKey":"B","content":"would use","sortOrder":2},{"optionKey":"C","content":"are using","sortOrder":3}]'::jsonb, '{"type": "CHOICE", "correct": "B"}'::jsonb, point, 'Điều kiện loại 2: If + quá khứ đơn, would + động từ nguyên mẫu.');
    PERFORM pg_temp.speaking_question('001731e7-19b3-5e71-9260-9242ff286a88', 'd6e3a9f9-9377-5bcb-a741-869f48abfe09', 'MULTIPLE_CHOICE', 'Which sentence compares past and present?',
        '[{"optionKey":"A","content":"Nowadays people travel far more often than they used to.","sortOrder":1},{"optionKey":"B","content":"Nowadays people travelled far more often than they use to.","sortOrder":2},{"optionKey":"C","content":"Nowadays people will travel far more often than they used.","sortOrder":3}]'::jsonb, '{"type": "CHOICE", "correct": "A"}'::jsonb, point, 'Câu đúng dùng "used to" và so sánh hơn đúng cấu trúc.');
    PERFORM pg_temp.speaking_package('28bd3366-a1e1-5c2d-aaea-658a207b8e02', 'd05a2cc7-f84d-5749-8997-ab2d3265a88f', 'c7b7269d-046d-556e-8b27-60eeca0207b3',
        'C60-TT-SPEAKING_PART3', 'Speaking Part 3: thảo luận và lập luận: kiểm tra chặng', 'TOPIC_TEST', NULL, '05dc898a-9955-50df-adda-e6d968653ace', ARRAY['35c73ddf-1b5e-5328-99c1-d3728c26b9e2', '3b21c530-c485-5b7f-8ad2-b505590b7502', '0e10c4c2-e1c9-53dd-9210-0232b9fbb096', 'd6e3a9f9-9377-5bcb-a741-869f48abfe09']::uuid[]);

    -- Speaking: từ vựng và phát âm
    INSERT INTO topics (id, code, name, sort_order, status, skill, course_id, description)
    VALUES ('a2e5a149-f5ba-5cf0-9ce4-8d87b8173b0c', 'IELTS_6_0_SPEAKING_LANGUAGE', 'Speaking: từ vựng và phát âm', 616, 'ACTIVE', 'SPEAKING', course, 'Dùng từ chính xác, diễn đạt lại khi quên từ và nói rõ ràng với trọng âm, nối âm, ngữ điệu.');

    -- S6-16
    SELECT id INTO STRICT point FROM knowledge_points WHERE code = 'S60_SPEAKING_VOCABULARY';
    INSERT INTO lessons (id, topic_id, code, title, summary, summary_markdown, sort_order, status, estimated_minutes)
    VALUES ('50644861-3b50-5023-af50-9de4753d2a49', 'a2e5a149-f5ba-5cf0-9ce4-8d87b8173b0c', 'S6-16', 'Từ vựng theo chủ đề và collocation', 'Học theo cụm (collocation), không học từ lẻ.', E'## Từ vựng theo chủ đề và collocation\n\n- Học theo cụm (collocation), không học từ lẻ.\n- Chọn đúng động từ: make, do, take.\n- Ưu tiên từ bạn dùng chắc chắn.\n\n**Ví dụ:** I always take a break after an hour of studying, because it helps me concentrate.', 1, 'PUBLISHED', 10);
    INSERT INTO lesson_knowledge_points (lesson_id, knowledge_point_id) VALUES ('50644861-3b50-5023-af50-9de4753d2a49', point);
    INSERT INTO lesson_blocks (lesson_id, sort_order, block_type, text_content) VALUES ('50644861-3b50-5023-af50-9de4753d2a49', 1, 'TEXT', E'Từ đi thành cụm sẽ tự nhiên hơn từ đơn lẻ. Học collocation theo động từ: "make a decision", "take a break", "do research", "heavy traffic". Dùng từ bạn chắc chắn thay vì từ quá trang trọng học thuộc.\n\nVí dụ: I always take a break after an hour of studying, because it helps me concentrate.');
    INSERT INTO lesson_blocks (id, lesson_id, sort_order, block_type) VALUES ('0f94954d-d880-5b6b-acf9-50ec4e8965dc', '50644861-3b50-5023-af50-9de4753d2a49', 2, 'EXERCISE');
    PERFORM pg_temp.speaking_question('2ca201a2-d2cc-5132-af8a-a8178ecdef56', '7980a20f-f1b6-51cc-95d0-935feee263b4', 'MULTIPLE_CHOICE', 'Which collocation is correct?',
        '[{"optionKey":"A","content":"heavy traffic","sortOrder":1},{"optionKey":"B","content":"strong traffic","sortOrder":2},{"optionKey":"C","content":"big traffic","sortOrder":3}]'::jsonb, '{"type": "CHOICE", "correct": "A"}'::jsonb, point, '"Heavy traffic" là collocation chuẩn.');
    PERFORM pg_temp.speaking_question('cf8a4f8e-b69d-5db0-9617-408a949260be', 'e14dbfe6-50ec-5e84-ae68-b344dfd6b6a4', 'MULTIPLE_CHOICE', 'Complete: "I always ____ a break after an hour of studying."',
        '[{"optionKey":"A","content":"take","sortOrder":1},{"optionKey":"B","content":"do","sortOrder":2},{"optionKey":"C","content":"make","sortOrder":3}]'::jsonb, '{"type": "CHOICE", "correct": "A"}'::jsonb, point, 'Collocation đúng là "take a break".');
    PERFORM pg_temp.speaking_question('d4bb1976-2dee-5b12-a440-2be9aa63b4d1', '8310b956-e4c2-5367-b735-bc9489026154', 'MULTIPLE_CHOICE', 'Which word fits best? "It was a ____ experience; I will never forget it."',
        '[{"optionKey":"A","content":"memory","sortOrder":1},{"optionKey":"B","content":"memorable","sortOrder":2},{"optionKey":"C","content":"memorise","sortOrder":3}]'::jsonb, '{"type": "CHOICE", "correct": "B"}'::jsonb, point, '"Memorable" là tính từ, đứng trước danh từ "experience".');
    PERFORM pg_temp.speaking_question('f2d7d109-b387-591c-80c1-dd23fa950dba', 'a20ec2aa-303a-5696-b02f-3d42457b4707', 'MULTIPLE_CHOICE', 'Which phrase sounds more natural in a speaking answer?',
        '[{"optionKey":"A","content":"I am extremely addicted to hiking activity.","sortOrder":1},{"optionKey":"B","content":"I''m quite keen on hiking.","sortOrder":2},{"optionKey":"C","content":"Hiking activity is liked by me.","sortOrder":3}]'::jsonb, '{"type": "CHOICE", "correct": "B"}'::jsonb, point, 'Câu đúng ngắn gọn, tự nhiên; hai câu còn lại gượng gạo.');
    PERFORM pg_temp.speaking_question('25e01b3a-271f-5acd-900a-acf24f36494e', '2007ef7e-acd8-5b82-8d0a-cab3bdbd3370', 'MULTIPLE_CHOICE', 'Complete the collocation: "make a ____ about where to study abroad".',
        '[{"optionKey":"A","content":"decision","sortOrder":1},{"optionKey":"B","content":"homework","sortOrder":2},{"optionKey":"C","content":"research","sortOrder":3}]'::jsonb, '{"type": "CHOICE", "correct": "A"}'::jsonb, point, 'Ta nói "make a decision"; "homework" và "research" đi với "do".');
    INSERT INTO lesson_block_questions (block_id, question_version_id, sort_order) VALUES ('0f94954d-d880-5b6b-acf9-50ec4e8965dc', '7980a20f-f1b6-51cc-95d0-935feee263b4', 1);
    INSERT INTO lesson_block_questions (block_id, question_version_id, sort_order) VALUES ('0f94954d-d880-5b6b-acf9-50ec4e8965dc', 'e14dbfe6-50ec-5e84-ae68-b344dfd6b6a4', 2);
    PERFORM pg_temp.speaking_package('662b83e0-14fb-50df-8d76-8e55252e35bb', 'a6aaa13e-6eca-56d6-9c35-53eb72889089', '3ef9903f-3118-5dd9-8f83-e1ba998642c5',
        'S6-16-PS', 'Luyện tập: Từ vựng theo chủ đề và collocation', 'PRACTICE_SET', '50644861-3b50-5023-af50-9de4753d2a49', NULL, ARRAY['8310b956-e4c2-5367-b735-bc9489026154', 'a20ec2aa-303a-5696-b02f-3d42457b4707', '2007ef7e-acd8-5b82-8d0a-cab3bdbd3370']::uuid[]);
    PERFORM pg_temp.speaking_question('80bb2101-b449-5690-bf34-14a33e87d448', '90b953d5-9ede-53af-8271-324f19b1ab02', 'SPEAKING', 'Describe a busy day you had recently. Try to use natural collocations such as "take a break" or "heavy traffic".',
        NULL, '{"type": "SPEAKING", "passBand": 5.5, "durationSeconds": 60}'::jsonb, point, NULL);
    PERFORM pg_temp.speaking_package('21562a55-79ec-5216-92e6-45c6a31253c3', 'c3fc34d8-4f87-51fe-98fb-3cf176989d98', 'b52a11af-bd1a-5eed-8243-5cf9e0359062',
        'S6-16-REC', 'Ghi âm: Từ vựng theo chủ đề và collocation', 'PRACTICE_SET', '50644861-3b50-5023-af50-9de4753d2a49', NULL, ARRAY['90b953d5-9ede-53af-8271-324f19b1ab02']::uuid[]);
    INSERT INTO lesson_resources (lesson_id, resource_type, title, file_key, sort_order) VALUES
        ('50644861-3b50-5023-af50-9de4753d2a49', 'SLIDE', 'Slide bài giảng', 'lesson-document/demo-seed-261201/s6-16-slide.pdf', 1),
        ('50644861-3b50-5023-af50-9de4753d2a49', 'DOCUMENT', 'Tài liệu 1: Giáo trình', 'lesson-document/demo-seed-261201/s6-16-handout.pdf', 1),
        ('50644861-3b50-5023-af50-9de4753d2a49', 'DOCUMENT', 'Tài liệu 2: Bài tập luyện thêm', 'lesson-document/demo-seed-261201/s6-16-practice.pdf', 2);
    INSERT INTO lesson_blocks (id, lesson_id, sort_order, block_type) VALUES ('ef651298-dce4-5e53-96c5-9adeb69d5d59', '50644861-3b50-5023-af50-9de4753d2a49', 3, 'VOCABULARY');
    INSERT INTO lesson_block_vocabulary (block_id, vocabulary_sense_id, sort_order) VALUES ('ef651298-dce4-5e53-96c5-9adeb69d5d59', '48e5e439-6163-5fc3-9c99-71223d5fe02e', 1);
    INSERT INTO lesson_block_vocabulary (block_id, vocabulary_sense_id, sort_order) VALUES ('ef651298-dce4-5e53-96c5-9adeb69d5d59', '29140e0f-fd88-5896-9fad-c2c3177d699f', 2);
    INSERT INTO lesson_block_vocabulary (block_id, vocabulary_sense_id, sort_order) VALUES ('ef651298-dce4-5e53-96c5-9adeb69d5d59', '4f8c8cd7-d34b-5368-b5b4-e7a4538989bc', 3);
    INSERT INTO lesson_block_vocabulary (block_id, vocabulary_sense_id, sort_order) VALUES ('ef651298-dce4-5e53-96c5-9adeb69d5d59', '51e82010-8a82-51d9-9f2d-3730acf3f272', 4);
    INSERT INTO lesson_block_vocabulary (block_id, vocabulary_sense_id, sort_order) VALUES ('ef651298-dce4-5e53-96c5-9adeb69d5d59', 'fd0989d6-c1cc-5770-9278-afe48bc40197', 5);
    INSERT INTO lesson_block_vocabulary (block_id, vocabulary_sense_id, sort_order) VALUES ('ef651298-dce4-5e53-96c5-9adeb69d5d59', '47920b5a-f68d-5cd5-a83b-b2d35f054af0', 6);

    -- S6-17
    SELECT id INTO STRICT point FROM knowledge_points WHERE code = 'S60_SPEAKING_VOCABULARY';
    INSERT INTO lessons (id, topic_id, code, title, summary, summary_markdown, sort_order, status, estimated_minutes)
    VALUES ('0094d9e0-2a35-53fb-b66f-b097b28a36e7', 'a2e5a149-f5ba-5cf0-9ce4-8d87b8173b0c', 'S6-17', 'Diễn đạt lại khi quên từ', 'Mô tả công dụng, nơi chốn hoặc đặc điểm.', E'## Diễn đạt lại khi quên từ\n\n- Mô tả công dụng, nơi chốn hoặc đặc điểm.\n- Dùng "a kind of", "something you use to".\n- Không im lặng và không đổi sang tiếng Việt.\n\n**Ví dụ:** It''s the shop where you buy medicine.', 2, 'PUBLISHED', 10);
    INSERT INTO lesson_knowledge_points (lesson_id, knowledge_point_id) VALUES ('0094d9e0-2a35-53fb-b66f-b097b28a36e7', point);
    INSERT INTO lesson_blocks (lesson_id, sort_order, block_type, text_content) VALUES ('0094d9e0-2a35-53fb-b66f-b097b28a36e7', 1, 'TEXT', E'Quên từ là chuyện bình thường. Đừng im lặng và đừng chuyển sang tiếng Việt: hãy mô tả điều bạn muốn nói bằng từ đơn giản hơn. Cụm gợi ý: "the place where you...", "a kind of...", "something you use to...", "it''s what you...".\n\nVí dụ: It''s the shop where you buy medicine.');
    INSERT INTO lesson_blocks (id, lesson_id, sort_order, block_type) VALUES ('32cdafe0-b30e-50eb-b945-1c4672333b57', '0094d9e0-2a35-53fb-b66f-b097b28a36e7', 2, 'EXERCISE');
    PERFORM pg_temp.speaking_question('939d1d08-f917-557a-8932-608feb2cf9c0', 'c8d96560-587a-55b4-a01e-d1a42d4c849a', 'MULTIPLE_CHOICE', 'You forget the word "pharmacy". What is the best way to continue?',
        '[{"optionKey":"A","content":"Stay silent until you remember it.","sortOrder":1},{"optionKey":"B","content":"Say the word in Vietnamese.","sortOrder":2},{"optionKey":"C","content":"Say \"the shop where you buy medicine\".","sortOrder":3}]'::jsonb, '{"type": "CHOICE", "correct": "C"}'::jsonb, point, 'Mô tả bằng từ đơn giản giữ được mạch nói và cho thấy vốn diễn đạt.');
    PERFORM pg_temp.speaking_question('ed739255-df50-55f1-b16a-9e6d53e0db67', 'bf139f71-0978-5c61-a740-89fd2092fab0', 'MULTIPLE_CHOICE', 'Which phrase introduces a description of a word you forgot?',
        '[{"optionKey":"A","content":"I forgot it, so next question.","sortOrder":1},{"optionKey":"B","content":"It''s a kind of thing that you use to...","sortOrder":2},{"optionKey":"C","content":"Please stop.","sortOrder":3}]'::jsonb, '{"type": "CHOICE", "correct": "B"}'::jsonb, point, '"A kind of thing that you use to..." mở ra một lời mô tả.');
    PERFORM pg_temp.speaking_question('4b2b8ae6-f8ac-56be-9e11-d8e55ff7b7d3', '51456c4b-ba43-5b7d-871b-62acd391e1ea', 'MULTIPLE_CHOICE', 'You cannot remember "umbrella". Which explanation works?',
        '[{"optionKey":"A","content":"It''s what you hold above your head when it rains.","sortOrder":1},{"optionKey":"B","content":"It rains.","sortOrder":2},{"optionKey":"C","content":"Umbrella in Vietnamese is \"ô\".","sortOrder":3}]'::jsonb, '{"type": "CHOICE", "correct": "A"}'::jsonb, point, 'Lời mô tả công dụng giúp người nghe hiểu ngay.');
    PERFORM pg_temp.speaking_question('2c402abb-570b-5b36-80af-8fab2d076308', '750ecc4f-ced8-5f6e-8000-9d9a5d578607', 'MULTIPLE_CHOICE', 'Which word is a stronger paraphrase of "very tired"?',
        '[{"optionKey":"A","content":"tiring","sortOrder":1},{"optionKey":"B","content":"tiredly","sortOrder":2},{"optionKey":"C","content":"exhausted","sortOrder":3}]'::jsonb, '{"type": "CHOICE", "correct": "C"}'::jsonb, point, '"Exhausted" nghĩa là rất mệt; "tiring" nghĩa là gây mệt; "tiredly" là trạng từ.');
    PERFORM pg_temp.speaking_question('0feae2ca-5969-57e8-b89f-c4ff060fa785', '5666a1a1-1748-5879-8866-74dffed8baac', 'MULTIPLE_CHOICE', 'Why is paraphrasing better than stopping?',
        '[{"optionKey":"A","content":"It makes the answer shorter.","sortOrder":1},{"optionKey":"B","content":"It lets you skip the question.","sortOrder":2},{"optionKey":"C","content":"It keeps you fluent and shows you can handle vocabulary gaps.","sortOrder":3}]'::jsonb, '{"type": "CHOICE", "correct": "C"}'::jsonb, point, 'Diễn đạt lại giữ trôi chảy và thể hiện khả năng xử lý khi thiếu từ.');
    INSERT INTO lesson_block_questions (block_id, question_version_id, sort_order) VALUES ('32cdafe0-b30e-50eb-b945-1c4672333b57', 'c8d96560-587a-55b4-a01e-d1a42d4c849a', 1);
    INSERT INTO lesson_block_questions (block_id, question_version_id, sort_order) VALUES ('32cdafe0-b30e-50eb-b945-1c4672333b57', 'bf139f71-0978-5c61-a740-89fd2092fab0', 2);
    PERFORM pg_temp.speaking_package('95c89263-3b9d-54d8-af09-7582612a651b', 'abada19a-7bdd-55cb-a4f9-46ab67a6d62c', 'f7ae15dc-5a79-5204-8dc8-24f2b8d353a7',
        'S6-17-PS', 'Luyện tập: Diễn đạt lại khi quên từ', 'PRACTICE_SET', '0094d9e0-2a35-53fb-b66f-b097b28a36e7', NULL, ARRAY['51456c4b-ba43-5b7d-871b-62acd391e1ea', '750ecc4f-ced8-5f6e-8000-9d9a5d578607', '5666a1a1-1748-5879-8866-74dffed8baac']::uuid[]);
    PERFORM pg_temp.speaking_question('74ae8897-d427-5b6c-92b8-174699e9449f', '89ec383b-54ea-5f5f-b8ac-d5f32ce356a9', 'SPEAKING', 'Describe an object you use at home without saying its name, so the examiner can guess what it is.',
        NULL, '{"type": "SPEAKING", "passBand": 5.5, "durationSeconds": 60}'::jsonb, point, NULL);
    PERFORM pg_temp.speaking_package('ffc56359-9bc7-507f-9b49-1fa86344de14', 'dc94e7ec-2369-5fbf-beb7-29cf75317261', '93219867-e010-576c-a52b-27b143152f7d',
        'S6-17-REC', 'Ghi âm: Diễn đạt lại khi quên từ', 'PRACTICE_SET', '0094d9e0-2a35-53fb-b66f-b097b28a36e7', NULL, ARRAY['89ec383b-54ea-5f5f-b8ac-d5f32ce356a9']::uuid[]);
    INSERT INTO lesson_resources (lesson_id, resource_type, title, file_key, sort_order) VALUES
        ('0094d9e0-2a35-53fb-b66f-b097b28a36e7', 'SLIDE', 'Slide bài giảng', 'lesson-document/demo-seed-261201/s6-17-slide.pdf', 1),
        ('0094d9e0-2a35-53fb-b66f-b097b28a36e7', 'DOCUMENT', 'Tài liệu 1: Giáo trình', 'lesson-document/demo-seed-261201/s6-17-handout.pdf', 1),
        ('0094d9e0-2a35-53fb-b66f-b097b28a36e7', 'DOCUMENT', 'Tài liệu 2: Bài tập luyện thêm', 'lesson-document/demo-seed-261201/s6-17-practice.pdf', 2);
    INSERT INTO lesson_blocks (id, lesson_id, sort_order, block_type) VALUES ('ef07bf34-8785-54bc-a749-96c91b65d811', '0094d9e0-2a35-53fb-b66f-b097b28a36e7', 3, 'VOCABULARY');
    INSERT INTO lesson_block_vocabulary (block_id, vocabulary_sense_id, sort_order) VALUES ('ef07bf34-8785-54bc-a749-96c91b65d811', 'f78aff29-3712-53ff-9540-9c79667a3113', 1);
    INSERT INTO lesson_block_vocabulary (block_id, vocabulary_sense_id, sort_order) VALUES ('ef07bf34-8785-54bc-a749-96c91b65d811', '8f7679be-c2c4-5f1c-8fb3-b4a97c62516d', 2);
    INSERT INTO lesson_block_vocabulary (block_id, vocabulary_sense_id, sort_order) VALUES ('ef07bf34-8785-54bc-a749-96c91b65d811', '55b23d2b-2271-5c6a-9ad5-a6c14b21e11d', 3);
    INSERT INTO lesson_block_vocabulary (block_id, vocabulary_sense_id, sort_order) VALUES ('ef07bf34-8785-54bc-a749-96c91b65d811', '0e69227c-3883-54eb-b26f-909e1f4787ab', 4);
    INSERT INTO lesson_block_vocabulary (block_id, vocabulary_sense_id, sort_order) VALUES ('ef07bf34-8785-54bc-a749-96c91b65d811', 'b6ffdca5-9e07-51c4-9515-1a6b9ea239c4', 5);
    INSERT INTO lesson_block_vocabulary (block_id, vocabulary_sense_id, sort_order) VALUES ('ef07bf34-8785-54bc-a749-96c91b65d811', '03abdb22-d6b8-5652-96ce-1a65099cbec7', 6);

    -- S6-18
    SELECT id INTO STRICT point FROM knowledge_points WHERE code = 'S55_PRONUNCIATION_BASICS';
    INSERT INTO lessons (id, topic_id, code, title, summary, summary_markdown, sort_order, status, estimated_minutes)
    VALUES ('9c275b22-4877-57be-a6f4-fb3a7dab5927', 'a2e5a149-f5ba-5cf0-9ce4-8d87b8173b0c', 'S6-18', 'Trọng âm từ và trọng âm câu', 'Mỗi từ nhiều âm tiết có một âm tiết nhấn.', E'## Trọng âm từ và trọng âm câu\n\n- Mỗi từ nhiều âm tiết có một âm tiết nhấn.\n- Từ đổi loại có thể đổi trọng âm (REcord / reCORD).\n- Trong câu, nhấn từ mang nghĩa.\n\n**Ví dụ:** I WANT to TRAvel to a QUIet BEACH next SUMmer.', 3, 'PUBLISHED', 10);
    INSERT INTO lesson_knowledge_points (lesson_id, knowledge_point_id) VALUES ('9c275b22-4877-57be-a6f4-fb3a7dab5927', point);
    INSERT INTO lesson_blocks (lesson_id, sort_order, block_type, text_content) VALUES ('9c275b22-4877-57be-a6f4-fb3a7dab5927', 1, 'TEXT', E'Trọng âm từ nằm ở một âm tiết: phoTOgraphy, imPORtant, deCIsion. Một số từ đổi trọng âm theo loại từ: danh từ REcord, động từ reCORD. Trong câu, nhấn vào từ mang nghĩa (danh từ, động từ chính, tính từ) và đọc nhẹ các từ chức năng (the, to, of).\n\nVí dụ: I WANT to TRAvel to a QUIet BEACH next SUMmer.');
    INSERT INTO lesson_blocks (id, lesson_id, sort_order, block_type) VALUES ('6269fdc4-ed9d-5fb3-8917-c5a0c8357f34', '9c275b22-4877-57be-a6f4-fb3a7dab5927', 2, 'EXERCISE');
    PERFORM pg_temp.speaking_question('8904d16d-5460-57a1-a143-db686cbe4450', '3b92cb82-8bd4-5424-8710-5f73db04474a', 'MULTIPLE_CHOICE', 'Which syllable is stressed in "photography"?',
        '[{"optionKey":"A","content":"The second: phoTOgraphy","sortOrder":1},{"optionKey":"B","content":"The first: PHOtography","sortOrder":2},{"optionKey":"C","content":"The last: photograPHY","sortOrder":3}]'::jsonb, '{"type": "CHOICE", "correct": "A"}'::jsonb, point, 'Trọng âm của "photography" rơi vào âm tiết thứ hai.');
    PERFORM pg_temp.speaking_question('5ffa930a-8826-5ba5-9248-32f6082e8fca', 'aca6d4a7-a9d9-5918-8345-2f362c303f8c', 'MULTIPLE_CHOICE', 'In a sentence, which words usually carry the stress?',
        '[{"optionKey":"A","content":"Content words such as nouns, main verbs and adjectives","sortOrder":1},{"optionKey":"B","content":"Every word equally","sortOrder":2},{"optionKey":"C","content":"Only small words such as \"the\" and \"to\"","sortOrder":3}]'::jsonb, '{"type": "CHOICE", "correct": "A"}'::jsonb, point, 'Từ mang nghĩa được nhấn; từ chức năng được đọc nhẹ.');
    PERFORM pg_temp.speaking_question('591351ef-0f24-5f12-9db9-e37a62662a11', 'd496b744-bdba-505a-a606-586651ba06c3', 'MULTIPLE_CHOICE', 'The noun "record" is stressed on the first syllable. What about the verb "to record"?',
        '[{"optionKey":"A","content":"On the second syllable: reCORD","sortOrder":1},{"optionKey":"B","content":"On the first syllable, always","sortOrder":2},{"optionKey":"C","content":"It has no stress","sortOrder":3}]'::jsonb, '{"type": "CHOICE", "correct": "A"}'::jsonb, point, 'Động từ "record" nhấn âm tiết thứ hai.');
    PERFORM pg_temp.speaking_question('aff6adb0-46d3-52f2-bfa0-566eaa5c31c2', 'e6e964e4-48fb-5f12-9bfe-7ee6644ff0df', 'MULTIPLE_CHOICE', 'Why does stress matter in speaking?',
        '[{"optionKey":"A","content":"Stressed syllables help the listener recognise the word and your meaning.","sortOrder":1},{"optionKey":"B","content":"It makes the answer longer.","sortOrder":2},{"optionKey":"C","content":"It is only needed in writing.","sortOrder":3}]'::jsonb, '{"type": "CHOICE", "correct": "A"}'::jsonb, point, 'Trọng âm đúng giúp người nghe nhận ra từ và hiểu ý.');
    PERFORM pg_temp.speaking_question('00ca7bc3-2e90-57dc-9342-ef2627b15831', '21714c37-cd84-51bd-a5a2-6eef75af220e', 'MULTIPLE_CHOICE', 'Where is the stress in "important"?',
        '[{"optionKey":"A","content":"imPORtant","sortOrder":1},{"optionKey":"B","content":"IMportant","sortOrder":2},{"optionKey":"C","content":"importANT","sortOrder":3}]'::jsonb, '{"type": "CHOICE", "correct": "A"}'::jsonb, point, 'Trọng âm của "important" rơi vào âm tiết thứ hai.');
    INSERT INTO lesson_block_questions (block_id, question_version_id, sort_order) VALUES ('6269fdc4-ed9d-5fb3-8917-c5a0c8357f34', '3b92cb82-8bd4-5424-8710-5f73db04474a', 1);
    INSERT INTO lesson_block_questions (block_id, question_version_id, sort_order) VALUES ('6269fdc4-ed9d-5fb3-8917-c5a0c8357f34', 'aca6d4a7-a9d9-5918-8345-2f362c303f8c', 2);
    PERFORM pg_temp.speaking_package('e6fd10fb-ca7a-51d8-a1cf-58bfb8a81e7c', '8e774b76-5f3c-5929-b530-c6d96a466392', '475d8f18-c4b4-5bd1-b545-d0891aaf8f4d',
        'S6-18-PS', 'Luyện tập: Trọng âm từ và trọng âm câu', 'PRACTICE_SET', '9c275b22-4877-57be-a6f4-fb3a7dab5927', NULL, ARRAY['d496b744-bdba-505a-a606-586651ba06c3', 'e6e964e4-48fb-5f12-9bfe-7ee6644ff0df', '21714c37-cd84-51bd-a5a2-6eef75af220e']::uuid[]);
    PERFORM pg_temp.speaking_question('f9c5dae0-0fc8-5dc9-a8c4-4d388ddcb0d5', 'bb3ce135-7146-512f-ad45-c09235438872', 'SPEAKING', 'Read this aloud, stressing the important words: "I would like to travel to a quiet beach next summer because I need a rest." Then add one more sentence about your plans.',
        NULL, '{"type": "SPEAKING", "passBand": 5.5, "durationSeconds": 60}'::jsonb, point, NULL);
    PERFORM pg_temp.speaking_package('bb3ceddb-27e6-52ae-a70d-1335fa679817', 'c5a1ac3a-edca-548a-a4ea-481e4cd5706f', 'da961e61-7ca3-5aa9-81ce-b109db011145',
        'S6-18-REC', 'Ghi âm: Trọng âm từ và trọng âm câu', 'PRACTICE_SET', '9c275b22-4877-57be-a6f4-fb3a7dab5927', NULL, ARRAY['bb3ce135-7146-512f-ad45-c09235438872']::uuid[]);
    INSERT INTO lesson_resources (lesson_id, resource_type, title, file_key, sort_order) VALUES
        ('9c275b22-4877-57be-a6f4-fb3a7dab5927', 'SLIDE', 'Slide bài giảng', 'lesson-document/demo-seed-261201/s6-18-slide.pdf', 1),
        ('9c275b22-4877-57be-a6f4-fb3a7dab5927', 'DOCUMENT', 'Tài liệu 1: Giáo trình', 'lesson-document/demo-seed-261201/s6-18-handout.pdf', 1),
        ('9c275b22-4877-57be-a6f4-fb3a7dab5927', 'DOCUMENT', 'Tài liệu 2: Bài tập luyện thêm', 'lesson-document/demo-seed-261201/s6-18-practice.pdf', 2);
    INSERT INTO lesson_blocks (id, lesson_id, sort_order, block_type) VALUES ('1d719cb8-2252-56a3-896f-e7df13c1fa4b', '9c275b22-4877-57be-a6f4-fb3a7dab5927', 3, 'VOCABULARY');
    INSERT INTO lesson_block_vocabulary (block_id, vocabulary_sense_id, sort_order) VALUES ('1d719cb8-2252-56a3-896f-e7df13c1fa4b', '51f8d154-a269-5a6e-a66d-e0e88cb3d436', 1);
    INSERT INTO lesson_block_vocabulary (block_id, vocabulary_sense_id, sort_order) VALUES ('1d719cb8-2252-56a3-896f-e7df13c1fa4b', '47920b5a-f68d-5cd5-a83b-b2d35f054af0', 2);
    INSERT INTO lesson_block_vocabulary (block_id, vocabulary_sense_id, sort_order) VALUES ('1d719cb8-2252-56a3-896f-e7df13c1fa4b', '51e82010-8a82-51d9-9f2d-3730acf3f272', 3);
    INSERT INTO lesson_block_vocabulary (block_id, vocabulary_sense_id, sort_order) VALUES ('1d719cb8-2252-56a3-896f-e7df13c1fa4b', 'ca7c43b3-9e7f-5906-8f22-e11dee71c43f', 4);
    INSERT INTO lesson_block_vocabulary (block_id, vocabulary_sense_id, sort_order) VALUES ('1d719cb8-2252-56a3-896f-e7df13c1fa4b', '5c73146d-0840-5f30-a7a2-e04ed0611b17', 5);
    INSERT INTO lesson_block_vocabulary (block_id, vocabulary_sense_id, sort_order) VALUES ('1d719cb8-2252-56a3-896f-e7df13c1fa4b', 'f44c1640-1dba-5f00-9584-2af13c2ff67d', 6);

    -- S6-19
    SELECT id INTO STRICT point FROM knowledge_points WHERE code = 'S55_PRONUNCIATION_BASICS';
    INSERT INTO lessons (id, topic_id, code, title, summary, summary_markdown, sort_order, status, estimated_minutes)
    VALUES ('acaafe73-a410-5d33-b197-97a706282199', 'a2e5a149-f5ba-5cf0-9ce4-8d87b8173b0c', 'S6-19', 'Nối âm, ngắt nghỉ và ngữ điệu', 'Nối phụ âm cuối với nguyên âm đầu.', E'## Nối âm, ngắt nghỉ và ngữ điệu\n\n- Nối phụ âm cuối với nguyên âm đầu.\n- Ngắt nghỉ sau mỗi nhóm ý.\n- Xuống giọng ở cuối câu khẳng định; lên giọng khi liệt kê.\n\n**Ví dụ:** I like tea ↗, coffee ↗ and juice ↘.', 4, 'PUBLISHED', 10);
    INSERT INTO lesson_knowledge_points (lesson_id, knowledge_point_id) VALUES ('acaafe73-a410-5d33-b197-97a706282199', point);
    INSERT INTO lesson_blocks (lesson_id, sort_order, block_type, text_content) VALUES ('acaafe73-a410-5d33-b197-97a706282199', 1, 'TEXT', E'Người bản ngữ nối phụ âm cuối với nguyên âm đầu của từ sau ("pick it up" nghe như "pi-ki-tup"), ngắt nghỉ sau mỗi nhóm ý, và lên xuống giọng để báo ý quan trọng. Câu khẳng định thường xuống giọng ở cuối; khi liệt kê thì lên giọng ở các mục đầu và xuống ở mục cuối. Giọng đều đều khiến câu khó theo dõi.\n\nVí dụ: I like tea ↗, coffee ↗ and juice ↘.');
    INSERT INTO lesson_blocks (id, lesson_id, sort_order, block_type) VALUES ('c071b6c6-ed1b-5d39-bd13-f537ef9741ff', 'acaafe73-a410-5d33-b197-97a706282199', 2, 'EXERCISE');
    PERFORM pg_temp.speaking_question('852f582d-7704-5fe3-831d-081cd6e152b7', '9840a8b9-9c9c-5e64-96b7-d01f4cd1986e', 'MULTIPLE_CHOICE', 'Which description shows linking between a consonant and a vowel?',
        '[{"optionKey":"A","content":"\"Pick it up\" with a long pause between each word.","sortOrder":1},{"optionKey":"B","content":"\"Pick it up\" said letter by letter.","sortOrder":2},{"optionKey":"C","content":"\"Pick it up\" sounds like \"pi-ki-tup\".","sortOrder":3}]'::jsonb, '{"type": "CHOICE", "correct": "C"}'::jsonb, point, 'Nối âm là đọc liền phụ âm cuối với nguyên âm đầu của từ sau.');
    PERFORM pg_temp.speaking_question('7fd65ca1-8640-5e74-89d4-915689fc6d22', 'd4f78695-2b58-5a32-899a-a736c0b3902a', 'MULTIPLE_CHOICE', 'Where is the best place to pause in: "When I was young, I lived near the sea"?',
        '[{"optionKey":"A","content":"Between \"I\" and \"was\"","sortOrder":1},{"optionKey":"B","content":"After \"young\"","sortOrder":2},{"optionKey":"C","content":"Between \"near\" and \"the\"","sortOrder":3}]'::jsonb, '{"type": "CHOICE", "correct": "B"}'::jsonb, point, 'Ngắt nghỉ ở ranh giới nhóm ý, tức sau mệnh đề thời gian.');
    PERFORM pg_temp.speaking_question('b6885d60-d1b0-5ce6-b074-fced87b5e1b4', '30af8f31-8376-5a65-b1c2-b1b677f49d98', 'MULTIPLE_CHOICE', 'Which intonation is normal at the end of a statement?',
        '[{"optionKey":"A","content":"Rising on every sentence","sortOrder":1},{"optionKey":"B","content":"Falling","sortOrder":2},{"optionKey":"C","content":"A flat monotone","sortOrder":3}]'::jsonb, '{"type": "CHOICE", "correct": "B"}'::jsonb, point, 'Câu khẳng định thường xuống giọng ở cuối.');
    PERFORM pg_temp.speaking_question('f9b96000-74a0-5498-9774-ec06802af00e', 'db54bf36-d9cf-5686-85c5-f3693df11b8b', 'MULTIPLE_CHOICE', 'Why is a monotone voice a problem?',
        '[{"optionKey":"A","content":"It makes you speak too fast.","sortOrder":1},{"optionKey":"B","content":"It hides which ideas matter and makes the answer hard to follow.","sortOrder":2},{"optionKey":"C","content":"It is only a problem in writing.","sortOrder":3}]'::jsonb, '{"type": "CHOICE", "correct": "B"}'::jsonb, point, 'Giọng đều đều làm người nghe khó nhận ra ý quan trọng.');
    PERFORM pg_temp.speaking_question('e9710792-b084-576b-ae02-fdaf6da62e92', '320cf00a-0d0a-5d62-83a9-5fb2a41b5243', 'MULTIPLE_CHOICE', 'What does a speaker usually do when saying the list "tea, coffee and juice"?',
        '[{"optionKey":"A","content":"Falling on every item","sortOrder":1},{"optionKey":"B","content":"Rising on tea and coffee, falling on juice","sortOrder":2},{"optionKey":"C","content":"Rising on every item, including juice","sortOrder":3}]'::jsonb, '{"type": "CHOICE", "correct": "B"}'::jsonb, point, 'Khi liệt kê, các mục đầu lên giọng và mục cuối xuống giọng báo hiệu kết thúc danh sách.');
    INSERT INTO lesson_block_questions (block_id, question_version_id, sort_order) VALUES ('c071b6c6-ed1b-5d39-bd13-f537ef9741ff', '9840a8b9-9c9c-5e64-96b7-d01f4cd1986e', 1);
    INSERT INTO lesson_block_questions (block_id, question_version_id, sort_order) VALUES ('c071b6c6-ed1b-5d39-bd13-f537ef9741ff', 'd4f78695-2b58-5a32-899a-a736c0b3902a', 2);
    PERFORM pg_temp.speaking_package('84ea841a-92ba-549c-a946-0400bc5fc06c', '0bcd99e3-7000-5385-8f05-c4866792bbac', 'c396a976-a91e-5909-943e-632066676685',
        'S6-19-PS', 'Luyện tập: Nối âm, ngắt nghỉ và ngữ điệu', 'PRACTICE_SET', 'acaafe73-a410-5d33-b197-97a706282199', NULL, ARRAY['30af8f31-8376-5a65-b1c2-b1b677f49d98', 'db54bf36-d9cf-5686-85c5-f3693df11b8b', '320cf00a-0d0a-5d62-83a9-5fb2a41b5243']::uuid[]);
    PERFORM pg_temp.speaking_question('aaeeab09-ec16-507a-9098-9ec81622aa5f', '172da360-b32c-5c44-9038-b463794148b9', 'SPEAKING', 'Tell me about your daily routine in four or five sentences. Pause between ideas and let your voice go down at the end of each statement.',
        NULL, '{"type": "SPEAKING", "passBand": 5.5, "durationSeconds": 60}'::jsonb, point, NULL);
    PERFORM pg_temp.speaking_package('368a467d-79ad-559f-83b6-4492d0139f08', '85cfd477-a810-5e16-961e-7d61dea9ec60', '8ee5163f-1040-52b3-8f53-11f15a566d9f',
        'S6-19-REC', 'Ghi âm: Nối âm, ngắt nghỉ và ngữ điệu', 'PRACTICE_SET', 'acaafe73-a410-5d33-b197-97a706282199', NULL, ARRAY['172da360-b32c-5c44-9038-b463794148b9']::uuid[]);
    INSERT INTO lesson_resources (lesson_id, resource_type, title, file_key, sort_order) VALUES
        ('acaafe73-a410-5d33-b197-97a706282199', 'SLIDE', 'Slide bài giảng', 'lesson-document/demo-seed-261201/s6-19-slide.pdf', 1),
        ('acaafe73-a410-5d33-b197-97a706282199', 'DOCUMENT', 'Tài liệu 1: Giáo trình', 'lesson-document/demo-seed-261201/s6-19-handout.pdf', 1),
        ('acaafe73-a410-5d33-b197-97a706282199', 'DOCUMENT', 'Tài liệu 2: Bài tập luyện thêm', 'lesson-document/demo-seed-261201/s6-19-practice.pdf', 2);
    INSERT INTO lesson_blocks (id, lesson_id, sort_order, block_type) VALUES ('0e700fec-f97c-5a0e-b049-7e798441bfca', 'acaafe73-a410-5d33-b197-97a706282199', 3, 'VOCABULARY');
    INSERT INTO lesson_block_vocabulary (block_id, vocabulary_sense_id, sort_order) VALUES ('0e700fec-f97c-5a0e-b049-7e798441bfca', '89e7b128-afd9-5e7a-b100-c884206712e3', 1);
    INSERT INTO lesson_block_vocabulary (block_id, vocabulary_sense_id, sort_order) VALUES ('0e700fec-f97c-5a0e-b049-7e798441bfca', 'f5956f17-46df-5cea-bc74-5d3d94361ac3', 2);
    INSERT INTO lesson_block_vocabulary (block_id, vocabulary_sense_id, sort_order) VALUES ('0e700fec-f97c-5a0e-b049-7e798441bfca', '2d350db2-af9b-59eb-affe-1bb687b5af85', 3);
    INSERT INTO lesson_block_vocabulary (block_id, vocabulary_sense_id, sort_order) VALUES ('0e700fec-f97c-5a0e-b049-7e798441bfca', '8d8a6d14-ab35-54cf-b7a1-0a1850b467dc', 4);
    INSERT INTO lesson_block_vocabulary (block_id, vocabulary_sense_id, sort_order) VALUES ('0e700fec-f97c-5a0e-b049-7e798441bfca', 'cd26f0e8-1848-5e6e-a3f8-5ddba274c279', 5);
    INSERT INTO lesson_block_vocabulary (block_id, vocabulary_sense_id, sort_order) VALUES ('0e700fec-f97c-5a0e-b049-7e798441bfca', '444b1b45-97d0-5071-9926-4078d71daa57', 6);

    -- Final test of the chặng
    SELECT id INTO STRICT point FROM knowledge_points WHERE code = 'S60_SPEAKING_VOCABULARY';
    PERFORM pg_temp.speaking_question('95a35861-11a4-576c-9341-f9535b7bdd38', 'cfac8ae5-c24d-5449-973a-1e0d71b054b4', 'MULTIPLE_CHOICE', 'Which is the correct collocation?',
        '[{"optionKey":"A","content":"do research","sortOrder":1},{"optionKey":"B","content":"make research","sortOrder":2},{"optionKey":"C","content":"take research","sortOrder":3}]'::jsonb, '{"type": "CHOICE", "correct": "A"}'::jsonb, point, 'Ta nói "do research".');
    PERFORM pg_temp.speaking_question('6f4c6a96-02c2-578a-bd1f-32c65034a85f', 'd6e14e5f-5c1c-5830-bacb-99f58efbff86', 'MULTIPLE_CHOICE', 'You forget the word "microwave". What is the best way to continue?',
        '[{"optionKey":"A","content":"Stop talking.","sortOrder":1},{"optionKey":"B","content":"Say \"the machine that heats food quickly\".","sortOrder":2},{"optionKey":"C","content":"Switch to another language.","sortOrder":3}]'::jsonb, '{"type": "CHOICE", "correct": "B"}'::jsonb, point, 'Mô tả bằng từ đơn giản giữ được mạch nói.');
    PERFORM pg_temp.speaking_question('b24e0e0f-6c7f-5b3e-97f9-55b810c433a0', 'bfea3bfe-4951-51e5-9151-25bf91e4550b', 'MULTIPLE_CHOICE', 'Which syllable is stressed in "decision"?',
        '[{"optionKey":"A","content":"The second: deCIsion","sortOrder":1},{"optionKey":"B","content":"The first: DEcision","sortOrder":2},{"optionKey":"C","content":"The third: deciSION","sortOrder":3}]'::jsonb, '{"type": "CHOICE", "correct": "A"}'::jsonb, point, 'Trọng âm của "decision" rơi vào âm tiết thứ hai.');
    PERFORM pg_temp.speaking_question('9f488ed0-77ad-52d1-a1ac-3fbab0048796', '02ef6884-2039-5ac1-af04-955506687633', 'MULTIPLE_CHOICE', 'Which intonation is natural at the end of a statement?',
        '[{"optionKey":"A","content":"Rising","sortOrder":1},{"optionKey":"B","content":"Flat","sortOrder":2},{"optionKey":"C","content":"Falling","sortOrder":3}]'::jsonb, '{"type": "CHOICE", "correct": "C"}'::jsonb, point, 'Câu khẳng định thường xuống giọng ở cuối.');
    PERFORM pg_temp.speaking_package('d440e4ea-febe-5cc4-bb06-299db6ecc922', 'fe4c3669-b789-5d7a-917c-3ef9b282a6a3', 'ffcf196d-4131-569c-b6c7-7dbd057c4a28',
        'C60-TT-SPEAKING_LANGUAGE', 'Speaking: từ vựng và phát âm: kiểm tra chặng', 'TOPIC_TEST', NULL, 'a2e5a149-f5ba-5cf0-9ce4-8d87b8173b0c', ARRAY['cfac8ae5-c24d-5449-973a-1e0d71b054b4', 'd6e14e5f-5c1c-5830-bacb-99f58efbff86', 'bfea3bfe-4951-51e5-9151-25bf91e4550b', '02ef6884-2039-5ac1-af04-955506687633']::uuid[]);

END $$;
