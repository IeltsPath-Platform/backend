-- The last lesson of each IELTS 6.0 Writing chặng, "Viết cả bài": a short theory block on how the parts fit together, then
-- one full essay (Task 1 or Task 2 as the chặng teaches) with a new prompt, the model answer in the explanation, and at most
-- four knowledge points so that every one of them is judged. The prompts are new: they do not repeat the practice essays.
-- A Task 1 prompt is shown with a chart image; the asset follows the same mechanism as the earlier Writing charts
-- (a storage key under writing/charts/) and its description holds the figures. The image file itself is not in the database:
-- an environment uploads writing/charts/<asset id>.webp to the media bucket (ids are listed by the migration test).
-- This is AI-authored content: it requires review by an IELTS-qualified examiner before it is shown to learners as
-- definitive teaching material.

CREATE OR REPLACE FUNCTION pg_temp.wr6_question(question_key TEXT, qtype TEXT, stem_text TEXT, options_json JSONB,
                                                spec JSONB, explanation_text TEXT, hint_text TEXT, point_codes TEXT[])
    RETURNS UUID LANGUAGE plpgsql AS $fn$
DECLARE
    v_question UUID := md5('ielts60-writing:question:' || question_key)::uuid;
    v_version UUID := md5('ielts60-writing:version:' || question_key)::uuid;
    v_number BIGINT;
    v_code TEXT;
    v_point UUID;
BEGIN
    IF EXISTS (SELECT 1 FROM questions WHERE id = v_question) THEN RETURN v_version; END IF;
    UPDATE code_counters SET next_number = next_number + 1
    WHERE code_kind = 'QUESTION' AND scope_key = '' RETURNING next_number - 1 INTO v_number;
    INSERT INTO questions (id, question_type, skill, purpose, status, code, created_at)
    VALUES (v_question, qtype, 'WRITING', 'LEARNING', 'PUBLISHED', 'Q-' || lpad(v_number::text, 6, '0'), clock_timestamp());
    INSERT INTO question_versions (id, question_id, version_number, stem, options, answer_spec, schema_version,
                                   explanation, hint, difficulty, status)
    VALUES (v_version, v_question, 1, stem_text, options_json, spec, 1, explanation_text, hint_text, 'MEDIUM', 'PUBLISHED');
    UPDATE questions SET current_published_version_id = v_version WHERE id = v_question;
    FOREACH v_code IN ARRAY point_codes LOOP
        SELECT id INTO STRICT v_point FROM knowledge_points WHERE code = v_code;
        INSERT INTO question_knowledge_points (question_version_id, knowledge_point_id, weight) VALUES (v_version, v_point, 1.0);
    END LOOP;
    RETURN v_version;
END $fn$;

CREATE OR REPLACE FUNCTION pg_temp.wr6_full_lesson(lesson_code TEXT, topic_code TEXT, lesson_title TEXT, lesson_summary TEXT,
                                                   item_no INT, theory TEXT, point_codes TEXT[], stem_text TEXT, spec JSONB,
                                                   explanation_text TEXT, hint_text TEXT, chart_alt TEXT) RETURNS VOID
    LANGUAGE plpgsql AS $fn$
DECLARE
    v_lesson UUID := md5('ielts60-writing:lesson:' || lesson_code)::uuid;
    v_text_block UUID := md5('ielts60-writing:block:text:' || lesson_code)::uuid;
    v_essay_block UUID := md5('ielts60-writing:block:essay:' || lesson_code)::uuid;
    v_asset UUID := md5('ielts60-writing:chart:' || lesson_code)::uuid;
    v_topic UUID;
    v_version UUID;
    v_code TEXT;
    v_point UUID;
BEGIN
    IF EXISTS (SELECT 1 FROM lessons WHERE code = lesson_code) THEN RETURN; END IF;
    SELECT id INTO STRICT v_topic FROM topics WHERE code = topic_code;
    INSERT INTO lessons (id, topic_id, code, title, summary, sort_order, status, estimated_minutes)
    VALUES (v_lesson, v_topic, lesson_code, lesson_title, lesson_summary, item_no, 'PUBLISHED', 40);
    INSERT INTO lesson_blocks (id, lesson_id, sort_order, block_type, text_content)
    VALUES (v_text_block, v_lesson, 1, 'TEXT', theory);
    FOREACH v_code IN ARRAY point_codes LOOP
        SELECT id INTO STRICT v_point FROM knowledge_points WHERE code = v_code;
        INSERT INTO lesson_knowledge_points (lesson_id, knowledge_point_id) VALUES (v_lesson, v_point);
        INSERT INTO lesson_block_knowledge_points (block_id, knowledge_point_id) VALUES (v_text_block, v_point);
    END LOOP;
    INSERT INTO lesson_blocks (id, lesson_id, sort_order, block_type) VALUES (v_essay_block, v_lesson, 2, 'EXERCISE');
    v_version := pg_temp.wr6_question('full:' || lesson_code, 'ESSAY', stem_text, NULL, spec, explanation_text, hint_text, point_codes);
    INSERT INTO lesson_block_questions (block_id, question_version_id, sort_order) VALUES (v_essay_block, v_version, 1);
    IF chart_alt IS NOT NULL THEN
        INSERT INTO content_assets (id, asset_type, text_content, media_reference, validation_status)
        VALUES (v_asset, 'IMAGE', chart_alt, 'writing/charts/' || v_asset::text || '.webp', 'VALID');
        INSERT INTO content_asset_links (id, asset_id, question_version_id, sort_order)
        VALUES (md5('ielts60-writing:chart-link:' || lesson_code)::uuid, v_asset, v_version, 0);
    END IF;
END $fn$;

DO $seed$
BEGIN
    -- Task 2 opinion essay (urban life and transport)
    PERFORM pg_temp.wr6_full_lesson('W60-4', 'TREES_WRITING', 'Viết cả bài: Task 2 nêu quan điểm',
        'Ghép mở bài, hai đoạn thân bài và kết bài thành một bài Task 2 nêu quan điểm hoàn chỉnh.', 4,
        E'Một bài Task 2 nêu quan điểm gồm bốn đoạn.\n\n- Mở bài: diễn đạt lại đề bằng từ ngữ của bạn và nêu rõ mức độ đồng ý.\n- Thân bài 1 và 2: mỗi đoạn mở bằng một câu chủ đề nêu một lý do, rồi giải thích và đưa một ví dụ cụ thể.\n- Kết bài: nhắc lại quan điểm bằng từ ngữ khác, không thêm ý mới.\n\nGiữ một quan điểm từ đầu đến cuối và viết ít nhất 250 từ. Dành 5 phút lập dàn ý trước khi viết và 3 phút đọc lại để sửa lỗi.',
        ARRAY['DEMO_WRITING_TOPIC_SENTENCE', 'TR_W_OPINION', 'DEMO_READING_W2_OPINION'],
        'Task 2: Some people believe that governments should spend more money on public transport rather than on building new roads. To what extent do you agree or disagree? Give reasons for your answer and include any relevant examples from your own knowledge or experience. Write at least 250 words.',
        '{"type":"ESSAY","task":"TASK_2","minWords":250,"passBand":6}'::jsonb,
        E'Model answer:\n\nIn many cities, traffic jams are a daily problem, and some people argue that public money should be used for buses and trains instead of new roads. I strongly agree with this view, because public transport is cheaper, cleaner and fairer than a road network built for private cars.\n\nThe main reason is that investment in public transport benefits far more people. A single metro line can carry tens of thousands of passengers every hour, whereas a new motorway mainly serves drivers who can already afford a car. Moreover, cheap and frequent services give young people, elderly residents and low-income families the freedom to reach jobs and hospitals. For example, many cities that built tram networks have seen fewer households needing a second car.\n\nAnother important advantage is the effect on the environment and on public health. Cars are a major source of air pollution and carbon emissions, and new roads usually attract even more traffic. By contrast, a full train replaces dozens of vehicles, so the same journeys cause much less pollution. As a result, cities with good public transport tend to have cleaner air and fewer cases of breathing problems.\n\nAdmittedly, roads are still necessary for emergency vehicles and deliveries. However, existing roads can be maintained, and most of the extra budget should go to improving buses, trains and cycle routes.\n\nIn conclusion, I believe that governments should give priority to public transport because it serves more people, protects the environment and makes cities easier to live in.',
        'Lập dàn ý 5 phút: quan điểm, lý do 1 kèm ví dụ, lý do 2 kèm ví dụ. Mỗi đoạn thân bài mở bằng câu chủ đề; mở bài không chép đề; kết bài nhắc lại đúng quan điểm.',
        NULL);

    -- Task 1 bar chart (urban life)
    PERFORM pg_temp.wr6_full_lesson('W60-5', 'DEMO_WRITING', 'Viết cả bài: Task 1 mô tả biểu đồ',
        'Ghép mở bài, overview và hai đoạn số liệu thành một bài Task 1 hoàn chỉnh.', 5,
        E'Một bài Task 1 gồm ba phần.\n\n- Mở bài: một câu diễn đạt lại đề (The chart shows ...).\n- Overview: hai đến ba câu nêu xu hướng chung và đặc điểm nổi bật, không có số liệu chi tiết.\n- Thân bài: một hoặc hai đoạn nhóm các số liệu giống nhau, so sánh và dùng số liệu làm bằng chứng.\n\nDùng từ chỉ xu hướng và thì phù hợp: quá khứ đơn cho mốc đã qua, hiện tại hoàn thành hoặc quá khứ hoàn thành khi nối hai mốc thời gian. Không đưa ý kiến cá nhân và viết ít nhất 150 từ.',
        ARRAY['DEMO_READING_W1_CHART', 'DEMO_WRITING_TREND_LANGUAGE', 'G60_PERFECT_TENSES', 'W60_T1_KEY_FEATURES'],
        'Task 1: The bar chart shows the average number of people, in thousands, who travelled to work each day by four types of transport in one city in 1995 and 2015. Car: 420 in 1995 and 380 in 2015. Bus: 310 and 240. Train: 150 and 330. Bicycle: 40 and 120. Summarise the information by selecting and reporting the main features, and make comparisons where relevant. Write at least 150 words.',
        '{"type":"ESSAY","task":"TASK_1","minWords":150,"passBand":6,"chartFacts":"Daily commuters in thousands, 1995 and 2015. Car: 420 to 380. Bus: 310 to 240. Train: 150 to 330. Bicycle: 40 to 120. Key features: train use more than doubled (up 180 thousand) and overtook the bus; car use fell slightly but the car was still the most used mode in both years; bus use fell by 70 thousand; bicycle use tripled from 40 to 120 thousand but remained the least used."}'::jsonb,
        E'Model answer:\n\nThe bar chart compares the number of daily commuters, in thousands, using four modes of transport in one city in 1995 and 2015.\n\nOverall, rail travel grew dramatically while the bus lost passengers, and the car remained the most popular way to get to work. Cycling also became far more common, although it was still the least used mode.\n\nIn 1995, the car was clearly the favourite choice at 420 thousand commuters, followed by the bus at 310 thousand. The train attracted only 150 thousand people and the bicycle just 40 thousand. By 2015, car use had fallen slightly to 380 thousand, but it was still the highest figure. Bus use declined more noticeably, dropping by 70 thousand to 240 thousand.\n\nBy contrast, the number of train passengers more than doubled to 330 thousand, so the train overtook the bus and came close to the car. The number of cyclists tripled from 40 to 120 thousand.',
        'Viết theo thứ tự: mở bài một câu, overview hai câu không số liệu, một đoạn nói về ô tô và xe buýt (giảm), một đoạn nói về tàu và xe đạp (tăng). Kiểm tra lại đơn vị là nghìn người.',
        'Bar chart: average number of daily commuters in thousands, 1995 and 2015. Car 420 and 380; Bus 310 and 240; Train 150 and 330; Bicycle 40 and 120.');

    -- Task 2 discussion essay (education)
    PERFORM pg_temp.wr6_full_lesson('W60-6', 'IELTS_6_0_WRITING', 'Viết cả bài: Task 2 thảo luận hai quan điểm',
        'Ghép mở bài, hai đoạn thân bài cho hai phía và kết bài thành một bài Task 2 thảo luận.', 4,
        E'Một bài Task 2 thảo luận hai quan điểm gồm bốn đoạn.\n\n- Mở bài: diễn đạt lại đề, nói rằng bạn sẽ bàn cả hai phía và nêu ý kiến của mình.\n- Thân bài 1: quan điểm thứ nhất với lý do và ví dụ.\n- Thân bài 2: quan điểm thứ hai theo cấu trúc tương tự, mở bằng từ nối đối lập như On the other hand.\n- Kết bài: tóm tắt hai phía và nhắc lại ý kiến.\n\nDùng từ nối và đại từ tham chiếu (this, these, they) để các câu và các đoạn liền mạch mà không lặp từ. Viết ít nhất 250 từ.',
        ARRAY['DEMO_WRITING_LINKING', 'W60_PARAGRAPH_COHESION', 'TR_W_OPINION'],
        'Task 2: Some people think that children should start learning a foreign language at primary school. Others believe that primary school time should be spent on core subjects such as mathematics and science. Discuss both views and give your own opinion. Give reasons for your answer and include any relevant examples from your own knowledge or experience. Write at least 250 words.',
        '{"type":"ESSAY","task":"TASK_2","minWords":250,"passBand":6}'::jsonb,
        E'Model answer:\n\nOpinions differ on whether primary schools should teach a foreign language or concentrate on core subjects. While some people see early language lessons as a valuable investment, others fear that they take time away from essential skills. I believe that both aims can be met, and that language learning should begin early.\n\nOn the one hand, supporters of core subjects argue that young children must first master reading, writing and arithmetic. These skills are the basis of all later study, and a crowded timetable could leave weaker pupils behind. For instance, a child who struggles with basic mathematics may find it hard to cope if extra lessons are added. This is a reasonable concern, especially in schools with large classes.\n\nOn the other hand, many experts claim that children learn pronunciation and vocabulary more naturally when they are young. Early lessons also build confidence and make it easier to study further languages later. Moreover, a second language can improve concentration and memory, which helps pupils in other subjects. In a global economy, this advantage is likely to be useful throughout their careers.\n\nIn my opinion, schools should introduce a foreign language in short, playful lessons, such as songs and games, while protecting enough time for core subjects. In this way, children gain a useful skill without losing the basics.\n\nIn conclusion, although the pressure on the timetable is real, the benefits of early language learning are greater, provided that the lessons are well planned.',
        'Mỗi quan điểm một đoạn, đoạn thứ hai mở bằng On the other hand. Nêu ý kiến của bạn ở mở bài và kết bài. Dùng this, these, they để tránh lặp lại cụm danh từ.',
        NULL);
END $seed$;

-- Like every other IELTS 6.0 lesson, each new lesson shows a summary, a slide, two documents and six words. The files
-- are named like those of V156 (lesson-document/demo-seed-261201/<stem>-slide.pdf, -handout.pdf, -practice.pdf) and
-- are not in the database: an environment uploads them to its private media bucket. The words are existing Library senses.
UPDATE lessons SET summary_markdown = material.summary, updated_at = CURRENT_TIMESTAMP
FROM (VALUES
    ('W60-4', E'## Ghép bài Task 2 nêu quan điểm\n\n- Mở bài: diễn đạt lại đề và nêu rõ mức độ đồng ý.\n- Hai đoạn thân bài: câu chủ đề, lý do, ví dụ.\n- Kết bài: nhắc lại quan điểm bằng từ khác.\n\n**Ví dụ:** I strongly agree that governments should invest more in public transport.\n\nQuan điểm rõ ràng ngay mở bài.\n\n**Lỗi thường gặp:** Đổi quan điểm giữa bài.'),
    ('W60-5', E'## Ghép bài Task 1 mô tả biểu đồ\n\n- Mở bài một câu diễn đạt lại đề.\n- Overview nêu xu hướng chung, không số liệu.\n- Thân bài nhóm và so sánh số liệu.\n\n**Ví dụ:** Overall, rail travel grew dramatically while the bus lost passengers.\n\nOverview không có số liệu chi tiết.\n\n**Lỗi thường gặp:** Đưa ý kiến cá nhân vào bài Task 1.'),
    ('W60-6', E'## Ghép bài Task 2 thảo luận hai quan điểm\n\n- Mỗi quan điểm một đoạn thân bài.\n- Đoạn thứ hai mở bằng từ nối đối lập.\n- Nêu ý kiến riêng ở mở bài và kết bài.\n\n**Ví dụ:** On the other hand, many experts claim that young children learn languages more naturally.\n\nTừ nối đối lập mở đoạn thứ hai.\n\n**Lỗi thường gặp:** Chỉ bàn một phía.')
) AS material(code, summary)
WHERE lessons.code = material.code AND coalesce(lessons.summary_markdown, '') = '';

INSERT INTO lesson_resources (lesson_id, resource_type, title, file_key, sort_order)
SELECT l.id, f.resource_type, f.title, 'lesson-document/demo-seed-261201/' || m.stem || f.suffix, f.position
FROM (VALUES ('W60-4', 'w60-4'), ('W60-5', 'w60-5'), ('W60-6', 'w60-6')) AS m(code, stem)
JOIN lessons l ON l.code = m.code
CROSS JOIN (VALUES ('SLIDE', 'Slide bài giảng', '-slide.pdf', 1),
                   ('DOCUMENT', 'Tài liệu 1: Giáo trình', '-handout.pdf', 1),
                   ('DOCUMENT', 'Tài liệu 2: Bài tập luyện thêm', '-practice.pdf', 2)) AS f(resource_type, title, suffix, position)
WHERE NOT EXISTS (SELECT 1 FROM lesson_resources r
                  WHERE r.lesson_id = l.id AND r.file_key = 'lesson-document/demo-seed-261201/' || m.stem || f.suffix);

INSERT INTO lesson_blocks (id, lesson_id, sort_order, block_type)
SELECT md5('ielts60-writing:block:vocabulary:' || m.code)::uuid, l.id,
       (SELECT coalesce(max(b.sort_order), 0) + 1 FROM lesson_blocks b WHERE b.lesson_id = l.id), 'VOCABULARY'
FROM (VALUES ('W60-4'), ('W60-5'), ('W60-6')) AS m(code)
JOIN lessons l ON l.code = m.code
WHERE NOT EXISTS (SELECT 1 FROM lesson_blocks b WHERE b.lesson_id = l.id AND b.block_type = 'VOCABULARY');

INSERT INTO lesson_block_vocabulary (block_id, vocabulary_sense_id, sort_order)
SELECT b.id, v.sense_id::uuid, v.position
FROM (VALUES
    ('W60-4', '34064f6f-2afa-5c25-bbe0-93898feca0a3', 1), ('W60-4', 'dfab25b8-72be-5918-aab4-32afb5c288c7', 2),
    ('W60-4', 'd251900d-cb83-5e03-b3c8-7637149970cb', 3), ('W60-4', '7a000000-0000-4000-8000-000000000032', 4),
    ('W60-4', 'a9413359-f9e6-54e1-8a05-25f1123af5e5', 5), ('W60-4', '71ca79dd-91f4-5402-bff9-526193215182', 6),
    ('W60-5', '727d567f-e8db-5101-b0bc-620ea8c288f4', 1), ('W60-5', 'defbb5cf-0cad-5fb1-9b1e-eea9d318a0bd', 2),
    ('W60-5', 'f9331d05-12dc-5a3e-b882-d440e06399ab', 3), ('W60-5', '715c7849-b23b-5e5b-9615-ae789efc4264', 4),
    ('W60-5', 'd18cd8e5-a37f-5202-a36f-50f5ae31ccc6', 5), ('W60-5', '2095f749-5133-50e5-8bbb-64e777683af0', 6),
    ('W60-6', '3377619e-f2e9-5ad5-972a-342a2220030f', 1), ('W60-6', 'fbf045e1-700a-5013-8c84-24613b7f07b0', 2),
    ('W60-6', 'd5580270-892d-5a9c-abf7-58862e380ebe', 3), ('W60-6', '698eeec0-6f90-59a2-b85c-15d25face9dc', 4),
    ('W60-6', 'd251900d-cb83-5e03-b3c8-7637149970cb', 5), ('W60-6', '988587b3-fed9-584d-bc48-188fa6bf3f52', 6)
) AS v(code, sense_id, position)
JOIN lessons l ON l.code = v.code
JOIN lesson_blocks b ON b.lesson_id = l.id AND b.block_type = 'VOCABULARY'
ON CONFLICT (block_id, vocabulary_sense_id) DO NOTHING;
