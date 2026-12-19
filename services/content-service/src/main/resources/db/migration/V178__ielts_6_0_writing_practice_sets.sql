-- Every IELTS 6.0 Writing lesson gets two published Practice sets of its own (content_packages.lesson_id): a language set
-- of six objective questions (multiple choice and gap-fill) on the lesson's point, and a writing set of one prompt. A
-- skill lesson's prompt is a short task judged against a checklist; a "Viết cả bài" lesson (W60-4, W60-5, W60-6) gets a
-- full Task 1 or Task 2 essay with a new topic. The sets follow the IELTS 5.0 lesson Practice sets: no topic or course,
-- empty rules, one WRITING section. Every question is mapped to knowledge points of its lesson; an essay names at most
-- four, and a short task's checklist names exactly the points its question is mapped to. Topics differ from the lesson,
-- review and test prompts. The Task 1 essay states its figures in the prompt and in chartFacts and has no chart image.
-- This is AI-authored content: it requires review by an IELTS-qualified teacher before production use.
-- A set or question that already exists is skipped, so running the script again changes nothing.

-- Ids live in the a1780000-0000-4000-8000-xxxxxxxxxxxx namespace. Lesson n, set s: package n*1000+s*100, version +1,
-- section +2; item k: question +10+k, question version +40+k, section question +70+k.
CREATE OR REPLACE FUNCTION pg_temp.c60w_id(n INT) RETURNS UUID LANGUAGE sql IMMUTABLE AS $fn$
    SELECT ('a1780000-0000-4000-8000-' || lpad(to_hex(n), 12, '0'))::uuid
$fn$;

CREATE OR REPLACE FUNCTION pg_temp.c60w_set(lesson_no INT, set_no INT, lesson_code TEXT, set_code TEXT, set_title TEXT)
    RETURNS VOID LANGUAGE plpgsql AS $fn$
DECLARE
    v_base INT := lesson_no * 1000 + set_no * 100;
    v_lesson UUID;
BEGIN
    IF EXISTS (SELECT 1 FROM content_packages WHERE code = set_code) THEN RETURN; END IF;
    SELECT id INTO STRICT v_lesson FROM lessons WHERE code = lesson_code;
    INSERT INTO content_packages (id, code, title, package_type, topic_id, lesson_id, course_id, status)
    VALUES (pg_temp.c60w_id(v_base), set_code, set_title, 'PRACTICE_SET', NULL, v_lesson, NULL, 'PUBLISHED');
    INSERT INTO content_package_versions (id, package_id, version_number, status, rules, schema_version, published_at)
    VALUES (pg_temp.c60w_id(v_base + 1), pg_temp.c60w_id(v_base), 1, 'PUBLISHED', '{}', 1, CURRENT_TIMESTAMP);
    UPDATE content_packages SET current_published_version_id = pg_temp.c60w_id(v_base + 1) WHERE id = pg_temp.c60w_id(v_base);
    INSERT INTO content_sections (id, package_version_id, title, skill, sort_order)
    VALUES (pg_temp.c60w_id(v_base + 2), pg_temp.c60w_id(v_base + 1), set_title, 'WRITING', 1);
END $fn$;

-- One published question with its knowledge points, placed as item k of the set's section.
CREATE OR REPLACE FUNCTION pg_temp.c60w_item(lesson_no INT, set_no INT, item_no INT, qtype TEXT, stem_text TEXT,
                                             options_json JSONB, spec JSONB, explanation_text TEXT, hint_text TEXT,
                                             point_codes TEXT[]) RETURNS VOID LANGUAGE plpgsql AS $fn$
DECLARE
    v_base INT := lesson_no * 1000 + set_no * 100;
    v_question UUID := pg_temp.c60w_id(v_base + 10 + item_no);
    v_version UUID := pg_temp.c60w_id(v_base + 40 + item_no);
    v_number BIGINT;
    v_code TEXT;
    v_point UUID;
BEGIN
    IF EXISTS (SELECT 1 FROM questions WHERE id = v_question) THEN RETURN; END IF;
    IF cardinality(point_codes) NOT BETWEEN 1 AND 4 THEN
        RAISE EXCEPTION 'a question names one to four knowledge points: lesson %, set %, item %', lesson_no, set_no, item_no;
    END IF;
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
    INSERT INTO section_questions (id, section_id, question_version_id, sort_order, max_score)
    VALUES (pg_temp.c60w_id(v_base + 70 + item_no), pg_temp.c60w_id(v_base + 2), v_version, item_no, 1.0);
END $fn$;

CREATE OR REPLACE FUNCTION pg_temp.c60w_choice(lesson_no INT, item_no INT, point_code TEXT, stem_text TEXT,
                                               option_a TEXT, option_b TEXT, option_c TEXT, correct TEXT,
                                               explanation_text TEXT, hint_text TEXT) RETURNS VOID LANGUAGE sql AS $fn$
    SELECT pg_temp.c60w_item(lesson_no, 1, item_no, 'MULTIPLE_CHOICE', stem_text,
        jsonb_build_array(jsonb_build_object('optionKey', 'A', 'content', option_a, 'sortOrder', 1),
                          jsonb_build_object('optionKey', 'B', 'content', option_b, 'sortOrder', 2),
                          jsonb_build_object('optionKey', 'C', 'content', option_c, 'sortOrder', 3)),
        jsonb_build_object('type', 'CHOICE', 'correct', correct), explanation_text, hint_text, ARRAY[point_code])
$fn$;

CREATE OR REPLACE FUNCTION pg_temp.c60w_fill(lesson_no INT, item_no INT, point_code TEXT, stem_text TEXT,
                                             accepted TEXT[], explanation_text TEXT, hint_text TEXT) RETURNS VOID
    LANGUAGE sql AS $fn$
    SELECT pg_temp.c60w_item(lesson_no, 1, item_no, 'FILL_IN_BLANK', stem_text, NULL,
        jsonb_build_object('type', 'FILL', 'accepted', to_jsonb(accepted)), explanation_text, hint_text, ARRAY[point_code])
$fn$;

-- The writing set's only question. A short task is mapped to the points its checklist names; a full essay to the
-- points given, those of its lesson.
CREATE OR REPLACE FUNCTION pg_temp.c60w_essay(lesson_no INT, stem_text TEXT, spec JSONB, explanation_text TEXT,
                                              hint_text TEXT, point_codes TEXT[]) RETURNS VOID LANGUAGE plpgsql AS $fn$
DECLARE
    v_codes TEXT[] := point_codes;
BEGIN
    IF spec ->> 'task' = 'SHORT' THEN
        SELECT array_agg(DISTINCT item ->> 'knowledgePointCode') INTO v_codes FROM jsonb_array_elements(spec -> 'checklist') AS item;
    END IF;
    PERFORM pg_temp.c60w_item(lesson_no, 2, 1, 'ESSAY', stem_text, NULL, spec, explanation_text, hint_text, v_codes);
END $fn$;

DO $seed$
BEGIN
    -------------------------------------------------------------------------------------------------------------------
    -- 1. W3: Mở bài và câu chủ đề (Task 2)
    PERFORM pg_temp.c60w_set(1, 1, 'W3', 'C60-PS-W-W3-LANG', 'Luyện tập: Mở bài và câu chủ đề');
    PERFORM pg_temp.c60w_choice(1, 1, 'DEMO_WRITING_TOPIC_SENTENCE',
        'Statement: Some people think that wealthy countries should spend less money on space exploration. Which sentence is the best paraphrase for an introduction?',
        'Some people think that wealthy countries should spend less money on space exploration.',
        'It is sometimes argued that rich nations ought to reduce their spending on space research.',
        'Space is very big and many people find it interesting.', 'B',
        'B đổi cả từ vựng (wealthy countries thành rich nations, space exploration thành space research) và cấu trúc câu mà vẫn giữ nguyên ý. A chép nguyên văn đề, C lạc đề.',
        'Câu diễn đạt lại phải giữ nguyên ý của đề nhưng dùng từ và cấu trúc khác.');
    PERFORM pg_temp.c60w_choice(1, 2, 'DEMO_WRITING_TOPIC_SENTENCE',
        'Which sentence is a clear thesis statement for the essay about spending on space exploration?',
        'This essay will talk about space exploration.',
        'There are many different opinions about this issue.',
        'I largely agree that this money would be better spent on problems such as poverty and climate change.', 'C',
        'C nêu rõ mức độ đồng ý (largely agree) và hướng lập luận của bài. A chỉ giới thiệu chủ đề, B không cho biết người viết nghĩ gì.',
        'Câu luận điểm (thesis) cho biết bạn đồng ý đến mức nào và vì sao.');
    PERFORM pg_temp.c60w_choice(1, 3, 'DEMO_WRITING_TOPIC_SENTENCE',
        'Which is the best topic sentence for a body paragraph arguing that single-use plastic bags should be banned?',
        'For instance, volunteers collect thousands of plastic bags from beaches every year.',
        'The main reason to ban plastic bags is that they cause long-lasting damage to the oceans.',
        'Plastic bags were first sold in shops many decades ago.', 'B',
        'B nêu ý chính của cả đoạn kèm lý do, các câu sau có thể triển khai ý này. A là ví dụ nên đứng sau câu chủ đề, C chỉ là một thông tin không phục vụ lập luận.',
        'Câu chủ đề nêu ý chính của đoạn, ví dụ đứng sau.');
    PERFORM pg_temp.c60w_choice(1, 4, 'DEMO_WRITING_TOPIC_SENTENCE',
        'A body paragraph begins: Firstly, online learning allows students to study at their own pace. Which sentence should come next?',
        'This means that a learner who finds a topic difficult can replay a lecture as many times as necessary.',
        'Secondly, online courses are usually cheaper than classes on campus.',
        'In conclusion, online learning is the future of education.', 'A',
        'A giải thích và phát triển đúng ý của câu chủ đề (tự học theo tốc độ riêng). B chuyển sang ý mới quá sớm, C là câu kết bài.',
        'Câu thứ hai triển khai ý của câu chủ đề, không mở sang ý khác.');
    PERFORM pg_temp.c60w_fill(1, 5, 'DEMO_WRITING_TOPIC_SENTENCE',
        'Complete the paraphrase with the correct form of the word in brackets. Statement: Many people believe that children watch too much television. Paraphrase: It is widely ______ (believe) that children spend too much time in front of the television.',
        ARRAY['believed'],
        'Cấu trúc bị động It is widely believed that ... là cách diễn đạt lại rất phổ biến trong mở bài, nên cần dạng V3: believed.',
        'It is + trạng từ + V3 + that ...');
    PERFORM pg_temp.c60w_fill(1, 6, 'DEMO_WRITING_TOPIC_SENTENCE',
        'Write ONE word to complete the thesis statement so that it matches the reason given: I strongly ______ with the idea that space research is a waste of money, because it has given us satellites and better weather forecasts.',
        ARRAY['disagree'],
        'Lý do phía sau (vệ tinh, dự báo thời tiết tốt hơn) cho thấy nghiên cứu vũ trụ có ích, nên người viết phản đối ý kiến cho rằng đó là lãng phí: disagree.',
        'Quan điểm và lý do trong câu luận điểm phải cùng một hướng.');

    PERFORM pg_temp.c60w_set(1, 2, 'W3', 'C60-PS-W-W3-WRITE', 'Viết ngắn: Mở bài và câu chủ đề');
    PERFORM pg_temp.c60w_essay(1,
        'Task: Some people believe that single-use plastic bags should be banned completely. To what extent do you agree or disagree? Write the introduction of your essay (paraphrase the statement and give your position), then write the topic sentence of each of your two body paragraphs. Write 60 to 110 words.',
        '{"type":"ESSAY","task":"SHORT","format":"PARAGRAPH","minWords":60,"maxWords":110,"checklist":[
            {"code":"PARAPHRASE","knowledgePointCode":"DEMO_WRITING_TOPIC_SENTENCE","criterion":"Mở bài diễn đạt lại đề bằng từ ngữ và cấu trúc khác, không chép nguyên văn."},
            {"code":"POSITION","knowledgePointCode":"DEMO_WRITING_TOPIC_SENTENCE","criterion":"Mở bài nêu rõ mức độ đồng ý với việc cấm hoàn toàn túi nhựa dùng một lần."},
            {"code":"TOPIC_SENTENCES","knowledgePointCode":"DEMO_WRITING_TOPIC_SENTENCE","criterion":"Có hai câu chủ đề, mỗi câu nêu một ý chính khác nhau và đều ủng hộ quan điểm ở mở bài."}]}'::jsonb,
        'Model answer: It is often argued that disposable plastic bags ought to be prohibited altogether. I largely agree with this view, as the environmental damage they cause far outweighs their convenience. Body paragraph 1 - topic sentence: The main reason to ban plastic bags is that they pollute the oceans and harm marine life for hundreds of years. Body paragraph 2 - topic sentence: Moreover, cheap and practical alternatives, such as cloth bags and paper bags, are already widely available.',
        'Mở bài hai câu: câu 1 diễn đạt lại đề (single-use thành disposable, banned thành prohibited), câu 2 nêu quan điểm. Sau đó viết hai câu chủ đề, mỗi câu một lý do riêng, đều cùng hướng với quan điểm.',
        NULL);

    -------------------------------------------------------------------------------------------------------------------
    -- 2. T1_W: Cây trong thành phố — Writing
    PERFORM pg_temp.c60w_set(2, 1, 'T1_W', 'C60-PS-W-T1_W-LANG', 'Luyện tập: Nêu quan điểm về cây xanh đô thị');
    PERFORM pg_temp.c60w_choice(2, 1, 'TR_W_OPINION',
        'Which sentence gives an opinion rather than a fact?',
        'Hanoi has several large parks.',
        'Many cities planted new trees last year.',
        'I firmly believe that every new street should be lined with trees.', 'C',
        'C có cụm I firmly believe và từ should nên đây là ý kiến của người viết. A và B chỉ là thông tin có thể kiểm chứng.',
        'Tìm câu có từ thể hiện ý kiến như believe, should.');
    PERFORM pg_temp.c60w_choice(2, 2, 'TR_W_OPINION',
        'Which reason best supports the opinion that cities should create more green spaces?',
        'Green spaces give residents a place to exercise and relax, which improves their health.',
        'Some parks have a small café near the entrance.',
        'Grass needs to be cut regularly in summer.', 'A',
        'A nêu một lợi ích rõ ràng (sức khoẻ người dân) nên ủng hộ được quan điểm. B là chi tiết không liên quan, C thậm chí nêu một bất lợi.',
        'Lý do tốt phải giải thích vì sao quan điểm đúng.');
    PERFORM pg_temp.c60w_choice(2, 3, 'TR_W_OPINION',
        'Which example best supports the reason that trees help to reduce flooding in cities?',
        'Trees look beautiful in autumn when their leaves change colour.',
        'In streets with many trees, rainwater soaks into the soil instead of running straight into the drains.',
        'Many people like to sit in the shade of a tree.', 'B',
        'B minh hoạ trực tiếp cho lý do giảm ngập: nước mưa thấm xuống đất thay vì đổ dồn vào cống. A và C đúng nhưng không liên quan đến ngập lụt.',
        'Ví dụ phải khớp với đúng lý do vừa nêu.');
    PERFORM pg_temp.c60w_choice(2, 4, 'TR_W_OPINION',
        'Which phrase shows the strongest agreement in an introduction?',
        'I strongly agree that',
        'It is possible that',
        'Some people say that', 'A',
        'I strongly agree that thể hiện quan điểm rõ và mạnh của người viết. It is possible that chỉ là khả năng, Some people say that là ý kiến của người khác.',
        'Cần cụm nói lên ý kiến của chính người viết.');
    PERFORM pg_temp.c60w_fill(2, 5, 'TR_W_OPINION',
        'Write ONE word to complete the sentence that introduces an example: For ______, a street lined with mature trees can be several degrees cooler on a hot afternoon.',
        ARRAY['example', 'instance'],
        'For example hoặc For instance dùng để mở đầu một ví dụ cụ thể minh hoạ cho lý do.',
        'Cụm hai từ bắt đầu bằng For, dùng để đưa ví dụ.');
    PERFORM pg_temp.c60w_fill(2, 6, 'TR_W_OPINION',
        'Complete the sentence with the correct form of the word in brackets: Trees make city streets more ______ (attract) for walkers and cyclists.',
        ARRAY['attractive'],
        'Sau more và trước danh từ cần một tính từ: attract (động từ) thành attractive (hấp dẫn).',
        'more + tính từ.');

    PERFORM pg_temp.c60w_set(2, 2, 'T1_W', 'C60-PS-W-T1_W-WRITE', 'Viết ngắn: Đoạn thân bài nêu quan điểm');
    PERFORM pg_temp.c60w_essay(2,
        'Task: Every new housing development should include a public park. Write ONE body paragraph of four or five sentences (60 to 110 words) that supports this opinion: a topic sentence with your main reason, an explanation, one specific example and a final sentence that links back to your opinion.',
        '{"type":"ESSAY","task":"SHORT","format":"PARAGRAPH","minWords":60,"maxWords":110,"checklist":[
            {"code":"REASON","knowledgePointCode":"TR_W_OPINION","criterion":"Câu chủ đề nêu một lý do rõ ràng vì sao khu nhà ở mới cần có công viên."},
            {"code":"EXAMPLE","knowledgePointCode":"TR_W_OPINION","criterion":"Có một ví dụ cụ thể minh hoạ cho lý do, không nói chung chung."},
            {"code":"LINK_BACK","knowledgePointCode":"TR_W_OPINION","criterion":"Câu cuối nối lại với quan điểm ủng hộ việc xây công viên, không đổi ý."}]}'::jsonb,
        'Model answer: The main reason why every new housing development should include a public park is that green space improves the physical and mental health of residents. A park gives children a safe place to play and adults somewhere to walk, run or simply relax after work. For example, families who live next to a park are more likely to exercise outdoors at weekends instead of staying indoors in front of a screen. For this reason, a park should be seen as an essential part of any new neighbourhood, not as an optional extra.',
        'Câu 1 nêu lý do chính (sức khoẻ). Câu 2 giải thích. Câu 3 mở bằng For example và kể một tình huống cụ thể. Câu cuối mở bằng For this reason để quay lại quan điểm.',
        NULL);

    -------------------------------------------------------------------------------------------------------------------
    -- 3. W2: Luận quan điểm (Task 2)
    PERFORM pg_temp.c60w_set(3, 1, 'W2', 'C60-PS-W-W2-LANG', 'Luyện tập: Triển khai bài nêu quan điểm');
    PERFORM pg_temp.c60w_choice(3, 1, 'DEMO_READING_W2_OPINION',
        'The task asks: To what extent do you agree or disagree? Which approach does NOT answer the question?',
        'Agree completely and support your view with two reasons.',
        'Partly agree and explain which parts of the statement you accept.',
        'Describe what other people think without giving your own position.', 'C',
        'Đề To what extent bắt buộc nêu mức độ đồng ý của bạn. Đồng ý hoàn toàn hay đồng ý một phần đều được, nhưng chỉ kể ý kiến của người khác thì chưa trả lời đề.',
        'Đề hỏi bạn đồng ý đến mức nào.');
    PERFORM pg_temp.c60w_choice(3, 2, 'DEMO_READING_W2_OPINION',
        'What is the usual order of ideas in a body paragraph of an opinion essay?',
        'Example, then topic sentence, then reason.',
        'Topic sentence, then reason or explanation, then example.',
        'Reason, then conclusion, then topic sentence.', 'B',
        'Đoạn thân bài mở bằng câu chủ đề, sau đó giải thích lý do và cuối cùng đưa ví dụ minh hoạ.',
        'Ý chính đứng đầu đoạn.');
    PERFORM pg_temp.c60w_choice(3, 3, 'DEMO_READING_W2_OPINION',
        'A writer agrees that mobile phones should be banned in classrooms. Which topic sentence would contradict this position?',
        'Phones distract students from their lessons.',
        'Phones are an essential learning tool that students need in every lesson.',
        'A ban would make it harder for students to cheat in tests.', 'B',
        'B cho rằng học sinh cần điện thoại trong mọi tiết học, tức là chống lại việc cấm, mâu thuẫn với quan điểm ở mở bài. A và C đều ủng hộ việc cấm.',
        'Mọi đoạn thân bài phải cùng hướng với quan điểm.');
    PERFORM pg_temp.c60w_choice(3, 4, 'DEMO_READING_W2_OPINION',
        'Which sentence best links an example back to the main point of a paragraph about banning phones?',
        'This shows that a ban on phones can help students concentrate.',
        'Phones were invented a long time ago.',
        'Some teachers also have expensive phones.', 'A',
        'A dùng This shows that để nối ví dụ về lại ý chính (giúp học sinh tập trung). B và C không liên quan đến lập luận.',
        'Câu kết đoạn nối ví dụ về ý chính.');
    PERFORM pg_temp.c60w_fill(3, 5, 'DEMO_READING_W2_OPINION',
        'Complete the sentence with the correct form of the word in brackets: Banning phones would improve students'' ______ (concentrate) in class.',
        ARRAY['concentration'],
        'Sau tính từ sở hữu students'' cần một danh từ: concentrate (động từ) thành concentration (sự tập trung).',
        'Sở hữu cách + danh từ.');
    PERFORM pg_temp.c60w_fill(3, 6, 'DEMO_READING_W2_OPINION',
        'Complete the sentence with the correct form of the word in brackets: I partly agree with this statement: a ban is ______ (benefit) during lessons, but students may need their phones in an emergency.',
        ARRAY['beneficial'],
        'Sau động từ to be (is) cần tính từ: benefit (danh từ hoặc động từ) thành beneficial (có lợi).',
        'is + tính từ.');

    PERFORM pg_temp.c60w_set(3, 2, 'W2', 'C60-PS-W-W2-WRITE', 'Viết ngắn: Quan điểm và đoạn thân bài');
    PERFORM pg_temp.c60w_essay(3,
        'Task: Mobile phones should be banned in secondary school classrooms. To what extent do you agree or disagree? Write ONE sentence that states your position, then ONE body paragraph that supports it with a topic sentence, an explanation, a specific example and a concluding sentence. Write 70 to 120 words.',
        '{"type":"ESSAY","task":"SHORT","format":"PARAGRAPH","minWords":70,"maxWords":120,"checklist":[
            {"code":"POSITION","knowledgePointCode":"DEMO_READING_W2_OPINION","criterion":"Câu đầu nêu rõ mức độ đồng ý với việc cấm điện thoại trong lớp học."},
            {"code":"BODY_STRUCTURE","knowledgePointCode":"DEMO_READING_W2_OPINION","criterion":"Đoạn thân bài có đủ câu chủ đề, phần giải thích và một ví dụ cụ thể."},
            {"code":"CONSISTENT","knowledgePointCode":"DEMO_READING_W2_OPINION","criterion":"Đoạn thân bài và câu kết đoạn ủng hộ đúng quan điểm đã nêu, không mâu thuẫn."}]}'::jsonb,
        'Model answer: I largely agree that mobile phones should be banned in secondary school classrooms. The main reason is that phones distract students and reduce their concentration. Even when a phone is silent, a student may check messages or social media instead of listening to the teacher. For instance, a pupil who receives notifications during a maths lesson can easily miss the explanation of a new formula and then struggle with the homework. This shows that removing phones from the classroom would help students to focus on learning.',
        'Câu 1 nêu quan điểm (I largely agree hoặc I disagree). Đoạn thân bài: câu chủ đề nêu lý do, một câu giải thích, một câu For instance có tình huống cụ thể, câu cuối This shows that ... nối về quan điểm.',
        NULL);

    -------------------------------------------------------------------------------------------------------------------
    -- 4. W60-4: Viết cả bài: Task 2 nêu quan điểm
    PERFORM pg_temp.c60w_set(4, 1, 'W60-4', 'C60-PS-W-W60-4-LANG', 'Luyện tập: Cấu trúc bài Task 2 nêu quan điểm');
    PERFORM pg_temp.c60w_choice(4, 1, 'TR_W_OPINION',
        'How is a Task 2 opinion essay usually organised?',
        'In two short paragraphs.',
        'In four or five paragraphs: an introduction, two or three body paragraphs and a conclusion.',
        'In one long paragraph without breaks.', 'B',
        'Bài nêu quan điểm thường có mở bài, hai hoặc ba đoạn thân bài (mỗi đoạn một lý do) và kết bài. Viết một đoạn dài hoặc chỉ hai đoạn làm bài khó theo dõi.',
        'Mỗi lý do một đoạn thân bài riêng.');
    PERFORM pg_temp.c60w_choice(4, 2, 'DEMO_WRITING_TOPIC_SENTENCE',
        'Task: Some people believe that all young people should do a year of community service before they go to university or start work. To what extent do you agree? Which introduction is best?',
        'Community service is a popular topic nowadays.',
        'In this essay I will write about young people and their future.',
        'It is sometimes suggested that school leavers should spend a year helping their community before further study or employment. I agree with this idea, as it builds useful skills and a sense of responsibility.', 'C',
        'B diễn đạt lại đề bằng từ khác (young people thành school leavers, community service thành helping their community) và nêu rõ quan điểm kèm lý do chính. A và C không trả lời đề.',
        'Mở bài tốt = diễn đạt lại đề + quan điểm.');
    PERFORM pg_temp.c60w_choice(4, 3, 'DEMO_READING_W2_OPINION',
        'What should the conclusion of an opinion essay do?',
        'Repeat the introduction word for word.',
        'Summarise the main reasons and restate the position in new words.',
        'Present a new reason that was not mentioned before.', 'B',
        'Kết bài tóm tắt lý do chính và nhắc lại quan điểm bằng từ ngữ khác. Chép lại mở bài là lặp ý, còn thêm lý do mới thuộc về thân bài.',
        'Kết bài không thêm ý mới.');
    PERFORM pg_temp.c60w_choice(4, 4, 'TR_W_OPINION',
        'In an essay that agrees with a year of community service, which sentence admits a weakness but keeps the writer''s position?',
        'Admittedly, a compulsory year may delay some careers; however, the skills gained outweigh this cost.',
        'Therefore, I have now changed my mind and disagree with community service.',
        'Community service is completely useless for everyone.', 'A',
        'A thừa nhận một bất lợi (Admittedly) rồi dùng however để khẳng định lợi ích lớn hơn, nên quan điểm vẫn giữ nguyên. B đổi quan điểm giữa bài, C mâu thuẫn với quan điểm đồng ý.',
        'Nhượng bộ rồi quay lại quan điểm của mình.');
    PERFORM pg_temp.c60w_fill(4, 5, 'DEMO_WRITING_TOPIC_SENTENCE',
        'Complete the topic sentence with the correct form of the word in brackets: Volunteering in the community helps young people to become more ______ (responsibility).',
        ARRAY['responsible'],
        'Sau become more cần tính từ: responsibility (danh từ) thành responsible (có trách nhiệm).',
        'become more + tính từ.');
    PERFORM pg_temp.c60w_fill(4, 6, 'DEMO_READING_W2_OPINION',
        'How many words must a Task 2 essay have at least? Write the number in digits.',
        ARRAY['250'],
        'Task 2 yêu cầu tối thiểu 250 từ; bài ngắn hơn bị trừ điểm Task Response.',
        'Task 1 là 150 từ, Task 2 nhiều hơn.');

    PERFORM pg_temp.c60w_set(4, 2, 'W60-4', 'C60-PS-W-W60-4-WRITE', 'Viết cả bài: Task 2 nêu quan điểm (luyện thêm)');
    PERFORM pg_temp.c60w_essay(4,
        'Task 2: Some people believe that all young people should do a year of unpaid community service before they go to university or start work. To what extent do you agree or disagree? Give reasons for your answer and include any relevant examples from your own knowledge or experience. Write at least 250 words.',
        '{"type":"ESSAY","task":"TASK_2","minWords":250,"passBand":6}'::jsonb,
        E'Model answer:\n\nIt is sometimes suggested that school leavers should spend a year doing unpaid work in their local community before they go to university or start a job. I agree with this idea, because such a year builds practical skills and a stronger sense of responsibility.\n\nThe main benefit is that young people gain experience that classrooms cannot offer. Working in a care home, a food bank or an environmental project teaches them to communicate with people of different ages, to solve real problems and to manage their time. For example, a teenager who organises weekly meals for elderly neighbours learns planning and teamwork, which are exactly the skills that employers look for. As a result, these young people often start their studies or careers with more confidence.\n\nAnother important advantage is the effect on society as a whole. Community service allows young people to understand the difficulties that others face, such as poverty or loneliness, and this experience often encourages them to keep volunteering later in life. In addition, charities and local councils receive valuable help at a time when their budgets are limited, so the whole community benefits.\n\nAdmittedly, a compulsory year could delay the careers of some students, especially those who need to earn money quickly. However, this problem could be solved if governments offered a small allowance, so that nobody was excluded for financial reasons.\n\nIn conclusion, I firmly believe that a year of community service would benefit both young people and the communities they live in, provided that it is properly organised and financially supported.',
        'Lập dàn ý 5 phút: quan điểm, lý do 1 (kỹ năng) kèm ví dụ, lý do 2 (lợi ích cho xã hội) kèm ví dụ, một câu nhượng bộ. Mở bài không chép đề, mỗi đoạn thân bài mở bằng câu chủ đề, kết bài nhắc lại đúng quan điểm.',
        ARRAY['DEMO_READING_W2_OPINION', 'DEMO_WRITING_TOPIC_SENTENCE', 'TR_W_OPINION']);

    -------------------------------------------------------------------------------------------------------------------
    -- 5. W1: Mô tả biểu đồ (Task 1)
    PERFORM pg_temp.c60w_set(5, 1, 'W1', 'C60-PS-W-W1-LANG', 'Luyện tập: Mở bài và overview Task 1');
    PERFORM pg_temp.c60w_choice(5, 1, 'DEMO_READING_W1_CHART',
        'The task says: The chart shows the number of international students at universities in four countries in 2000 and 2020. Which is the best opening sentence?',
        'The chart shows the number of international students at universities in four countries in 2000 and 2020.',
        'The bar chart compares how many overseas students studied at universities in four countries in 2000 and 2020.',
        'International students enjoy studying abroad because it is exciting.', 'B',
        'B diễn đạt lại đề (shows thành compares, international thành overseas, the number of thành how many). A chép nguyên văn đề, C đưa ý kiến không có trong biểu đồ.',
        'Câu mở bài Task 1 diễn đạt lại đề, không chép.');
    PERFORM pg_temp.c60w_choice(5, 2, 'DEMO_READING_W1_CHART',
        'What should the overview of a Task 1 report contain?',
        'Every figure shown in the chart.',
        'Your opinion about the reasons for the changes.',
        'The main trends or the most noticeable features, without detailed figures.', 'C',
        'Overview tóm tắt xu hướng chung và đặc điểm nổi bật nhất, không cần số liệu chi tiết. Số liệu dành cho thân bài, còn ý kiến cá nhân không được có trong Task 1.',
        'Overview = bức tranh tổng thể.');
    PERFORM pg_temp.c60w_choice(5, 3, 'DEMO_READING_W1_CHART',
        'Which sentence should NOT appear in a Task 1 report about international students?',
        'The number of students in Canada increased more than fivefold.',
        'Governments should do more to attract overseas students.',
        'The USA had the highest figure in both years.', 'B',
        'B là ý kiến (should) và không có trong số liệu, nên không được viết trong Task 1. A và C mô tả đúng dữ liệu.',
        'Task 1 chỉ mô tả dữ liệu, không nêu ý kiến.');
    PERFORM pg_temp.c60w_choice(5, 4, 'DEMO_READING_W1_CHART',
        'Which sentence is the best overview?',
        'Overall, the number of international students rose in all four countries, and the USA remained the most popular destination throughout.',
        'In 2000, there were 90 thousand international students in Canada.',
        'I think the USA is the best country for students.', 'A',
        'A mở bằng Overall, nêu xu hướng chung (tăng ở cả bốn nước) và đặc điểm nổi bật (Mỹ luôn cao nhất) mà không có số liệu. B là chi tiết của thân bài, C là ý kiến.',
        'Overview bắt đầu bằng Overall và không có số liệu cụ thể.');
    PERFORM pg_temp.c60w_fill(5, 5, 'DEMO_READING_W1_CHART',
        'Complete the opening sentence with the correct form of the word in brackets: The bar chart ______ (compare) the number of international students in four countries in 2000 and 2020.',
        ARRAY['compares'],
        'Chủ ngữ số ít The bar chart ở thì hiện tại đơn nên động từ thêm -s: compares.',
        'Biểu đồ mô tả ở thì hiện tại đơn.');
    PERFORM pg_temp.c60w_fill(5, 6, 'DEMO_READING_W1_CHART',
        'Complete the sentence with the correct form of the word in brackets: Overall, the number of students in Canada rose ______ (dramatic) between 2000 and 2020.',
        ARRAY['dramatically'],
        'Sau động từ rose cần trạng từ chỉ mức độ: dramatic (tính từ) thành dramatically.',
        'Động từ + trạng từ (-ly).');

    PERFORM pg_temp.c60w_set(5, 2, 'W1', 'C60-PS-W-W1-WRITE', 'Viết ngắn: Mở bài và overview Task 1');
    PERFORM pg_temp.c60w_essay(5,
        'Task: The table shows the number of international students, in thousands, at universities in four countries in 2000 and 2020. USA: 480 in 2000 and 950 in 2020. UK: 220 and 550. Australia: 105 and 460. Canada: 90 and 500. Write the opening sentence of the report (paraphrase the task) and an overview of two sentences. Do not give detailed figures in the overview. Write 50 to 100 words.',
        '{"type":"ESSAY","task":"SHORT","format":"PARAGRAPH","minWords":50,"maxWords":100,"chartFacts":"International students at universities in thousands, 2000 and 2020. USA: 480 to 950. UK: 220 to 550. Australia: 105 to 460. Canada: 90 to 500. Key features: numbers rose in all four countries; the USA had the highest figure in both years; Canada (more than fivefold) and Australia (more than fourfold) grew the fastest, and Canada overtook Australia; the UK rose by about two and a half times.","checklist":[
            {"code":"PARAPHRASE","knowledgePointCode":"DEMO_READING_W1_CHART","criterion":"Câu mở bài diễn đạt lại đề bằng từ ngữ khác, không chép nguyên văn."},
            {"code":"MAIN_TREND","knowledgePointCode":"DEMO_READING_W1_CHART","criterion":"Overview nêu xu hướng chung: số sinh viên quốc tế tăng ở cả bốn nước."},
            {"code":"MAIN_FEATURE","knowledgePointCode":"DEMO_READING_W1_CHART","criterion":"Overview nêu một đặc điểm nổi bật, chẳng hạn Mỹ cao nhất ở cả hai năm hoặc Canada và Úc tăng nhanh nhất."},
            {"code":"NO_DETAIL","knowledgePointCode":"DEMO_READING_W1_CHART","criterion":"Overview không đưa số liệu chi tiết và không có ý kiến cá nhân."}]}'::jsonb,
        'Model answer: The table compares the number of overseas students, in thousands, at universities in four countries in 2000 and 2020. Overall, the number of international students rose considerably in all four countries, and the USA attracted the most students in both years. The most striking growth was in Canada and Australia, where the figures increased more than fourfold.',
        'Câu 1: The table compares ... (đổi shows thành compares, international thành overseas). Overview 2 câu mở bằng Overall: một câu về xu hướng chung, một câu về đặc điểm nổi bật nhất. Không ghi số liệu trong overview.',
        NULL);

    -------------------------------------------------------------------------------------------------------------------
    -- 6. W5: Mô tả xu hướng (Task 1)
    PERFORM pg_temp.c60w_set(6, 1, 'W5', 'C60-PS-W-W5-LANG', 'Luyện tập: Từ vựng mô tả xu hướng');
    PERFORM pg_temp.c60w_choice(6, 1, 'DEMO_WRITING_TREND_LANGUAGE',
        'Which verb describes a sudden and very large increase?',
        'dipped',
        'levelled off',
        'rocketed', 'C',
        'Rocketed nghĩa là tăng vọt rất nhanh. Dipped là giảm nhẹ trong thời gian ngắn, levelled off là chững lại.',
        'Hình ảnh tên lửa bay lên.');
    PERFORM pg_temp.c60w_choice(6, 2, 'DEMO_WRITING_TREND_LANGUAGE',
        'The number of visitors was 500 every year between 2015 and 2018. Which phrase describes this?',
        'fluctuated',
        'remained stable',
        'peaked', 'B',
        'Số liệu giữ nguyên nên dùng remained stable. Fluctuated là lên xuống thất thường, peaked là đạt đỉnh.',
        'Không tăng, không giảm.');
    PERFORM pg_temp.c60w_choice(6, 3, 'DEMO_WRITING_TREND_LANGUAGE',
        'Which sentence is grammatically correct?',
        'There was a sharp rise in sales.',
        'There was a sharply rise in sales.',
        'Sales rose sharp.', 'A',
        'Danh từ rise đi với tính từ sharp (a sharp rise); động từ rose đi với trạng từ sharply (rose sharply). B và C dùng sai loại từ.',
        'Tính từ + danh từ, động từ + trạng từ.');
    PERFORM pg_temp.c60w_choice(6, 4, 'DEMO_WRITING_TREND_LANGUAGE',
        'Monthly sales were 20, 35, 25, 40 and 30 units. Which phrase best describes them?',
        'rose steadily',
        'fluctuated',
        'fell consistently', 'B',
        'Số liệu lúc tăng lúc giảm liên tục nên dùng fluctuated. Không có xu hướng tăng đều hay giảm đều.',
        'Lên xuống xen kẽ.');
    PERFORM pg_temp.c60w_fill(6, 5, 'DEMO_WRITING_TREND_LANGUAGE',
        'Complete the sentence with the correct form of the word in brackets: The number of coffee shops grew ______ (steady) from 2010 to 2015.',
        ARRAY['steadily'],
        'Sau động từ grew cần trạng từ: steady thành steadily (đổi y thành i rồi thêm -ly).',
        'Động từ + trạng từ.');
    PERFORM pg_temp.c60w_fill(6, 6, 'DEMO_WRITING_TREND_LANGUAGE',
        'Complete the sentence with the correct form of the verb in brackets: In 2021, coffee consumption ______ (fall) slightly to 3.2 kg per person.',
        ARRAY['fell'],
        'Mốc thời gian In 2021 đã qua nên dùng quá khứ đơn; fall là động từ bất quy tắc: fall, fell, fallen.',
        'Quá khứ đơn của động từ bất quy tắc.');

    PERFORM pg_temp.c60w_set(6, 2, 'W5', 'C60-PS-W-W5-WRITE', 'Viết ngắn: Đoạn mô tả xu hướng');
    PERFORM pg_temp.c60w_essay(6,
        'Task: The line graph shows the number of coffee shops in one city: 2010: 40; 2012: 55; 2014: 70; 2016: 70; 2018: 110; 2020: 85; 2022: 95. Write ONE body paragraph of 60 to 110 words that describes the changes. Use at least three different trend verbs or nouns, with adverbs or adjectives of degree, and include figures and years.',
        '{"type":"ESSAY","task":"SHORT","format":"PARAGRAPH","minWords":60,"maxWords":110,"chartFacts":"Number of coffee shops in one city: 2010: 40; 2012: 55; 2014: 70; 2016: 70; 2018: 110; 2020: 85; 2022: 95. Key features: a steady rise from 40 to 70 between 2010 and 2014; no change between 2014 and 2016; a sharp rise to the peak of 110 in 2018; a significant fall to 85 in 2020; a partial recovery to 95 in 2022, still well above the 2010 level.","checklist":[
            {"code":"VERBS","knowledgePointCode":"DEMO_WRITING_TREND_LANGUAGE","criterion":"Dùng ít nhất ba từ chỉ xu hướng khác nhau, đúng chiều thay đổi (rose, remained stable, peaked, fell, recovered)."},
            {"code":"DEGREE","knowledgePointCode":"DEMO_WRITING_TREND_LANGUAGE","criterion":"Dùng trạng từ hoặc tính từ chỉ mức độ phù hợp (steadily, sharply, slightly) và đúng loại từ."},
            {"code":"FIGURES","knowledgePointCode":"DEMO_WRITING_TREND_LANGUAGE","criterion":"Số liệu và năm nêu đúng theo dữ liệu, có cả mốc cao nhất là 110 vào năm 2018."}]}'::jsonb,
        'Model answer: The number of coffee shops in the city rose steadily from 40 in 2010 to 70 in 2014, and then remained stable at this level until 2016. After that, the figure climbed sharply to a peak of 110 in 2018. However, it dropped significantly to 85 in 2020, before recovering slightly to 95 in 2022, which was still well above the starting point.',
        'Chia dữ liệu thành các giai đoạn: tăng đều (2010-2014), đi ngang (2014-2016), tăng mạnh đến đỉnh (2018), giảm (2020), hồi phục nhẹ (2022). Mỗi giai đoạn một động từ khác nhau, kèm trạng từ và số liệu.',
        NULL);

    -------------------------------------------------------------------------------------------------------------------
    -- 7. W60-1: Thì hoàn thành và từ mô tả xu hướng
    PERFORM pg_temp.c60w_set(7, 1, 'W60-1', 'C60-PS-W-W60-1-LANG', 'Luyện tập: Thì hoàn thành trong mô tả xu hướng');
    PERFORM pg_temp.c60w_choice(7, 1, 'G60_PERFECT_TENSES',
        'Choose the correct verb: Since 2015, the number of passengers ______ steadily.',
        'rose',
        'has risen',
        'had risen', 'B',
        'Since 2015 nối một mốc quá khứ đến hiện tại nên dùng hiện tại hoàn thành: has risen. Quá khứ đơn rose không đi với since, còn had risen cần một mốc quá khứ khác làm mốc kết thúc.',
        'Since + mốc thời gian đi với has hoặc have + V3.');
    PERFORM pg_temp.c60w_choice(7, 2, 'G60_PERFECT_TENSES',
        'Choose the correct verb: By 2010, the figure ______ 6 million.',
        'has reached',
        'reaches',
        'had reached', 'C',
        'By + một năm trong quá khứ diễn tả việc đã xảy ra trước mốc đó, nên dùng quá khứ hoàn thành: had reached.',
        'By + mốc quá khứ đi với had + V3.');
    PERFORM pg_temp.c60w_choice(7, 3, 'G60_PERFECT_TENSES',
        'Which sentence is WRONG?',
        'In 2020, passenger numbers fell to 3 million.',
        'Passenger numbers have fallen to 3 million in 2020.',
        'Passenger numbers have recovered since 2020.', 'B',
        'Hiện tại hoàn thành không đi với một năm cụ thể đã qua như in 2020; câu đúng là fell to 3 million in 2020. A và C dùng thì đúng.',
        'Năm cụ thể trong quá khứ đi với quá khứ đơn.');
    PERFORM pg_temp.c60w_choice(7, 4, 'DEMO_WRITING_TREND_LANGUAGE',
        'Passenger numbers went from 9 million in 2015 to 3 million in 2020. Which verb fits best?',
        'plunged',
        'edged up',
        'stabilised', 'A',
        'Giảm từ 9 xuống 3 triệu (mất hai phần ba) là giảm rất mạnh nên dùng plunged. Edged up là tăng nhẹ, stabilised là ổn định.',
        'Giảm mạnh và đột ngột.');
    PERFORM pg_temp.c60w_fill(7, 5, 'G60_PERFECT_TENSES',
        'The chart covers 2000 to 2010. Complete the sentence with the correct form of the verb in brackets (two words): By 2010, sales ______ (double) compared with 2000.',
        ARRAY['had doubled'],
        'By 2010 là mốc trong quá khứ của biểu đồ, việc tăng gấp đôi đã hoàn tất trước mốc đó nên dùng quá khứ hoàn thành: had doubled.',
        'had + V3.');
    PERFORM pg_temp.c60w_fill(7, 6, 'DEMO_WRITING_TREND_LANGUAGE',
        'Complete the sentence with the correct form of the word in brackets: Passenger numbers made a strong ______ (recover) after 2020.',
        ARRAY['recovery'],
        'Sau tính từ strong cần danh từ: recover (động từ) thành recovery (sự phục hồi).',
        'a + tính từ + danh từ.');

    PERFORM pg_temp.c60w_set(7, 2, 'W60-1', 'C60-PS-W-W60-1-WRITE', 'Viết ngắn: Mô tả xu hướng với thì hoàn thành');
    PERFORM pg_temp.c60w_essay(7,
        'Task: The graph shows the number of passengers who used one airport, in millions per year: 2005: 4; 2010: 6; 2015: 9; 2020: 3; 2023 (the latest year): 8. Write ONE paragraph of 60 to 110 words that describes the changes. Use at least one past perfect (had + past participle) with by and at least one present perfect (has or have + past participle) with since, and include the figures.',
        '{"type":"ESSAY","task":"SHORT","format":"PARAGRAPH","minWords":60,"maxWords":110,"chartFacts":"Airport passengers in millions per year: 2005: 4; 2010: 6; 2015: 9; 2020: 3; 2023 (latest year): 8. Key features: a steady rise from 4 to a peak of 9 million between 2005 and 2015; a sudden fall to 3 million in 2020; a strong recovery to 8 million by 2023, close to the peak.","checklist":[
            {"code":"PERFECT","knowledgePointCode":"G60_PERFECT_TENSES","criterion":"Có ít nhất một quá khứ hoàn thành đi với by + mốc quá khứ và một hiện tại hoàn thành đi với since, dùng đúng."},
            {"code":"NO_YEAR_PERFECT","knowledgePointCode":"G60_PERFECT_TENSES","criterion":"Không dùng hiện tại hoàn thành với một năm cụ thể đã qua (in 2020)."},
            {"code":"TREND","knowledgePointCode":"DEMO_WRITING_TREND_LANGUAGE","criterion":"Dùng từ chỉ xu hướng đúng chiều và mức độ (rose steadily, plunged, recovered strongly)."},
            {"code":"FIGURES","knowledgePointCode":"DEMO_WRITING_TREND_LANGUAGE","criterion":"Số liệu và năm nêu đúng theo dữ liệu."}]}'::jsonb,
        'Model answer: Passenger numbers at the airport grew steadily in the first decade. By 2010, they had risen from 4 million to 6 million, and by 2015 they had reached a peak of 9 million. In 2020, however, the figure plunged to just 3 million. Since then, passenger numbers have recovered strongly, and in 2023 the airport handled 8 million passengers, almost as many as at its peak.',
        'By 2010 và by 2015 đi với had + V3. In 2020 là năm cụ thể nên dùng quá khứ đơn (plunged). Since then đi với have + V3 vì kéo dài đến năm mới nhất.',
        NULL);

    -------------------------------------------------------------------------------------------------------------------
    -- 8. W60-2: Chọn đặc điểm chính trong Task 1
    PERFORM pg_temp.c60w_set(8, 1, 'W60-2', 'C60-PS-W-W60-2-LANG', 'Luyện tập: Chọn đặc điểm chính');
    PERFORM pg_temp.c60w_choice(8, 1, 'W60_T1_KEY_FEATURES',
        'The table shows daily water use per person, in litres, in five cities in 2000 and 2020. A: 180 and 150. B: 120 and 125. C: 250 and 160. D: 90 and 140. E: 200 and 195. Which is the most important key feature?',
        'City E fell from 200 to 195 litres.',
        'City B rose by 5 litres.',
        'City C had by far the largest fall, from 250 to 160 litres.', 'C',
        'C giảm 90 lít, mức thay đổi lớn nhất bảng, nên là đặc điểm chính. Thay đổi 5 lít ở E và B quá nhỏ, chỉ là chi tiết.',
        'Đặc điểm chính là thay đổi lớn nhất hoặc khác biệt rõ nhất.');
    PERFORM pg_temp.c60w_choice(8, 2, 'W60_T1_KEY_FEATURES',
        'In the same table, most cities used less water in 2020 than in 2000. Which city went most clearly against this trend?',
        'City A',
        'City D',
        'City E', 'B',
        'D tăng từ 90 lên 140 lít (thêm 50 lít), đi ngược hẳn xu hướng giảm chung. A và E đều giảm; B chỉ tăng 5 lít.',
        'Tìm thành phố tăng mạnh trong khi phần lớn giảm.');
    PERFORM pg_temp.c60w_choice(8, 3, 'W60_T1_KEY_FEATURES',
        'Which is the best way to organise the two body paragraphs for this table?',
        'One paragraph for the cities where water use fell and one for the cities where it rose.',
        'One sentence that lists all ten figures, followed by a paragraph about your opinion.',
        'One paragraph for each city in alphabetical order.', 'A',
        'Nhóm các thành phố có cùng xu hướng (giảm, tăng) giúp so sánh và làm nổi bật đặc điểm chính. Liệt kê toàn bộ số liệu hoặc viết từng thành phố riêng lẻ không cho thấy sự so sánh.',
        'Nhóm số liệu giống nhau vào một đoạn.');
    PERFORM pg_temp.c60w_choice(8, 4, 'W60_T1_KEY_FEATURES',
        'Which sentence selects and compares data instead of only listing it?',
        'In 2000, City A used 180 litres, City B 120, City C 250, City D 90 and City E 200.',
        'In 2000, City C used the most water, at 250 litres, more than twice the figure for City B.',
        'The table has five cities and two years.', 'B',
        'B chọn một đặc điểm (C cao nhất) và so sánh với thành phố khác (gấp hơn hai lần B). A chỉ liệt kê, C không nói gì về dữ liệu.',
        'Câu tốt có so sánh: more than, twice, the most.');
    PERFORM pg_temp.c60w_fill(8, 5, 'W60_T1_KEY_FEATURES',
        'Complete the sentence with the correct form of the word in brackets: City D was the only city where water use rose ______ (significant).',
        ARRAY['significantly'],
        'Sau động từ rose cần trạng từ: significant thành significantly (đáng kể).',
        'Động từ + trạng từ (-ly).');
    PERFORM pg_temp.c60w_fill(8, 6, 'W60_T1_KEY_FEATURES',
        'Using the same table, complete the sentence with a number in digits: Water use in City C fell by ______ litres per person.',
        ARRAY['90'],
        'City C giảm từ 250 xuống 160 lít: 250 - 160 = 90 lít, mức giảm lớn nhất bảng.',
        'Lấy số năm 2000 trừ số năm 2020.');

    PERFORM pg_temp.c60w_set(8, 2, 'W60-2', 'C60-PS-W-W60-2-WRITE', 'Viết ngắn: Overview và hai đặc điểm chính');
    PERFORM pg_temp.c60w_essay(8,
        'Task: The table shows the percentage of homes with solar panels in five regions of one country in 2010 and 2020. North: 5 and 22. South: 12 and 48. East: 8 and 15. West: 20 and 18. Central: 3 and 30. Write ONE paragraph of 70 to 120 words: an overview sentence, then TWO key features with figures as evidence. Compare the regions; do not list every number.',
        '{"type":"ESSAY","task":"SHORT","format":"PARAGRAPH","minWords":70,"maxWords":120,"chartFacts":"Percentage of homes with solar panels, 2010 and 2020. North: 5 to 22. South: 12 to 48. East: 8 to 15. West: 20 to 18. Central: 3 to 30. Key features: the share rose in four of the five regions; the South had the largest rise (up 36 points) and the highest share in 2020; Central rose tenfold from the lowest starting point; the West had the highest share in 2010 but was the only region to fall, slightly.","checklist":[
            {"code":"OVERVIEW","knowledgePointCode":"W60_T1_KEY_FEATURES","criterion":"Có câu overview nêu xu hướng chung: tỉ lệ tăng ở bốn trong năm khu vực."},
            {"code":"FEATURES","knowledgePointCode":"W60_T1_KEY_FEATURES","criterion":"Nêu đúng hai đặc điểm chính (South tăng nhiều nhất và cao nhất năm 2020, Central tăng gấp mười, hoặc West là khu vực duy nhất giảm), mỗi đặc điểm có số liệu làm bằng chứng."},
            {"code":"SELECTIVE","knowledgePointCode":"W60_T1_KEY_FEATURES","criterion":"Chọn lọc và so sánh, không liệt kê đủ năm khu vực ở cả hai năm."}]}'::jsonb,
        'Model answer: Overall, the proportion of homes with solar panels increased in four of the five regions, with the South leading by 2020. The most striking change was in the South, where the figure quadrupled from 12% to 48%, the highest rate in 2020. Central also grew rapidly, rising tenfold from just 3% to 30%. By contrast, the West, which had the highest share in 2010 at 20%, was the only region to see a slight fall, to 18%.',
        'Câu 1 là overview, mở bằng Overall. Sau đó chọn hai đặc điểm: khu vực tăng nhiều nhất và khu vực đi ngược xu hướng. Mỗi đặc điểm một câu có so sánh (quadrupled, tenfold, by contrast) và số liệu; bỏ qua North và East.',
        NULL);

    -------------------------------------------------------------------------------------------------------------------
    -- 9. W60-5: Viết cả bài: Task 1 mô tả biểu đồ
    PERFORM pg_temp.c60w_set(9, 1, 'W60-5', 'C60-PS-W-W60-5-LANG', 'Luyện tập: Cấu trúc bài Task 1');
    PERFORM pg_temp.c60w_choice(9, 1, 'DEMO_READING_W1_CHART',
        'In which order should the parts of a Task 1 report be written?',
        'Body paragraphs, introduction, a conclusion with your opinion.',
        'Introduction, overview, body paragraphs with figures.',
        'Overview, conclusion, introduction.', 'B',
        'Bài Task 1 gồm câu mở bài diễn đạt lại đề, overview nêu xu hướng chung, rồi các đoạn thân bài có số liệu. Task 1 không có ý kiến cá nhân.',
        'Đi từ tổng quát đến chi tiết.');
    PERFORM pg_temp.c60w_fill(9, 2, 'DEMO_READING_W1_CHART',
        'How many words must a Task 1 report have at least? Write the number in digits.',
        ARRAY['150'],
        'Task 1 yêu cầu tối thiểu 150 từ; Task 2 là 250 từ.',
        'Ít hơn Task 2.');
    PERFORM pg_temp.c60w_choice(9, 3, 'W60_T1_KEY_FEATURES',
        'The table shows the share of journeys made in one town by car, bus, bicycle and on foot in 2000 and 2020. Car: 60% and 45%. Bus: 20% and 15%. Bicycle: 5% and 25%. On foot: 15% and 15%. Which overview is best?',
        'Overall, cycling grew strongly at the expense of car and bus travel, although the car remained the most common way to travel.',
        'Overall, the car had a share of 60% in 2000.',
        'Overall, people in the town should cycle more often.', 'A',
        'A nêu đặc điểm chính (xe đạp tăng mạnh, ô tô và xe buýt giảm) và điểm nổi bật (ô tô vẫn cao nhất) mà không có số liệu. B là chi tiết, C là ý kiến.',
        'Overview nêu xu hướng lớn nhất, không ghi số.');
    PERFORM pg_temp.c60w_choice(9, 4, 'DEMO_WRITING_TREND_LANGUAGE',
        'In the same table, the share of walking was 15% in both years. Which phrase describes this?',
        'rose slightly',
        'reached a peak',
        'remained unchanged', 'C',
        'Tỉ lệ đi bộ giữ nguyên 15% nên dùng remained unchanged (hoặc remained stable).',
        'Không thay đổi.');
    PERFORM pg_temp.c60w_fill(9, 5, 'G60_PERFECT_TENSES',
        'Complete the sentence with the correct form of the verb in brackets (two words): By 2020, the share of cycling ______ (rise) to 25%.',
        ARRAY['had risen'],
        'By 2020 là mốc quá khứ của bảng, việc tăng đã hoàn tất trước mốc đó nên dùng quá khứ hoàn thành; rise là động từ bất quy tắc: rise, rose, risen.',
        'By + mốc quá khứ đi với had + V3.');
    PERFORM pg_temp.c60w_fill(9, 6, 'DEMO_WRITING_TREND_LANGUAGE',
        'Complete the sentence with the correct form of the word in brackets: The share of car journeys fell ______ (significant), from 60% to 45%.',
        ARRAY['significantly'],
        'Sau động từ fell cần trạng từ chỉ mức độ: significant thành significantly.',
        'Động từ + trạng từ (-ly).');

    PERFORM pg_temp.c60w_set(9, 2, 'W60-5', 'C60-PS-W-W60-5-WRITE', 'Viết cả bài: Task 1 mô tả biểu đồ (luyện thêm)');
    PERFORM pg_temp.c60w_essay(9,
        'Task 1: The bar chart shows the average number of hours per week that people in one country spent on four leisure activities in 2000 and 2020. Watching television: 15 hours in 2000 and 10 hours in 2020. Using the internet: 3 and 18. Playing sport: 4 and 5. Reading: 6 and 3. Summarise the information by selecting and reporting the main features, and make comparisons where relevant. Write at least 150 words.',
        '{"type":"ESSAY","task":"TASK_1","minWords":150,"passBand":6,"chartFacts":"Average hours per week spent on four leisure activities in one country, 2000 and 2020. Watching television: 15 to 10. Using the internet: 3 to 18. Playing sport: 4 to 5. Reading: 6 to 3. Key features: internet use rose sixfold and overtook television to become the most popular activity; television fell by a third but stayed second; reading halved and became the least popular activity; sport rose only slightly."}'::jsonb,
        E'Model answer:\n\nThe bar chart compares the average number of hours per week that people in one country spent on four leisure activities in 2000 and 2020.\n\nOverall, using the internet grew dramatically and became the most popular pastime, while watching television and reading both declined. Time spent on sport changed very little.\n\nIn 2000, television was by far the most common activity, at 15 hours a week, followed by reading at 6 hours. People spent only 4 hours on sport and just 3 hours online. By 2020, however, internet use had risen sixfold to 18 hours, overtaking television, which had fallen by a third to 10 hours.\n\nReading time halved over the period, dropping from 6 to 3 hours, so it became the least popular of the four activities. By contrast, the time spent playing sport rose only slightly, from 4 to 5 hours a week, remaining well below the figures for television and the internet.',
        'Mở bài một câu diễn đạt lại đề, overview hai câu không số liệu (internet tăng vọt và dẫn đầu, TV và đọc sách giảm). Thân bài 1: năm 2000 và hai hoạt động thay đổi lớn nhất; thân bài 2: đọc sách và thể thao. Dùng had risen, had fallen khi nói By 2020.',
        ARRAY['DEMO_READING_W1_CHART', 'DEMO_WRITING_TREND_LANGUAGE', 'G60_PERFECT_TENSES', 'W60_T1_KEY_FEATURES']);

    -------------------------------------------------------------------------------------------------------------------
    -- 10. W4: Từ nối và mạch lạc
    PERFORM pg_temp.c60w_set(10, 1, 'W4', 'C60-PS-W-W4-LANG', 'Luyện tập: Từ nối');
    PERFORM pg_temp.c60w_choice(10, 1, 'DEMO_WRITING_LINKING',
        'Choose the best linking word: Fast food is cheap and convenient. ______, it is often high in salt and fat.',
        'Moreover',
        'However',
        'Therefore', 'B',
        'Câu sau nêu mặt trái, đối lập với ý rẻ và tiện, nên dùng However. Moreover dùng để bổ sung ý cùng chiều, Therefore để nêu kết quả.',
        'Hai ý trái chiều.');
    PERFORM pg_temp.c60w_choice(10, 2, 'DEMO_WRITING_LINKING',
        'Choose the best linking phrase: Many people work long hours. ______, they rarely have time to cook at home.',
        'As a result',
        'In contrast',
        'For example', 'A',
        'Việc ít thời gian nấu ăn là hệ quả của làm việc nhiều giờ, nên dùng As a result. In contrast nêu đối lập, For example đưa ví dụ.',
        'Nguyên nhân và kết quả.');
    PERFORM pg_temp.c60w_choice(10, 3, 'DEMO_WRITING_LINKING',
        'Which sentence uses although correctly?',
        'Although fast food is convenient, but it is unhealthy.',
        'Although fast food is convenient, it is unhealthy.',
        'Fast food is convenient. Although it is unhealthy.', 'B',
        'Although nối hai mệnh đề trong cùng một câu và không dùng kèm but. A thừa but, C tách mệnh đề although thành một câu riêng nên câu bị thiếu.',
        'Although và but không đi cùng nhau.');
    PERFORM pg_temp.c60w_choice(10, 4, 'DEMO_WRITING_LINKING',
        'Which linking phrase adds another point in the same direction?',
        'Nevertheless',
        'Consequently',
        'In addition', 'C',
        'In addition dùng để thêm một ý cùng chiều. Nevertheless nêu ý đối lập, Consequently nêu kết quả.',
        'Bổ sung ý.');
    PERFORM pg_temp.c60w_fill(10, 5, 'DEMO_WRITING_LINKING',
        'Write ONE linking word that gives a reason: Fast food is popular ______ it is quick and cheap.',
        ARRAY['because', 'as', 'since'],
        'Mệnh đề sau giải thích lý do fast food phổ biến nên dùng because (hoặc as, since).',
        'Từ nối chỉ nguyên nhân, đứng giữa câu.');
    PERFORM pg_temp.c60w_fill(10, 6, 'DEMO_WRITING_LINKING',
        'Write ONE word to complete the linking phrase: Eating out saves time. On the ______ hand, cooking at home is usually healthier and cheaper.',
        ARRAY['other'],
        'On the other hand dùng để đưa ra mặt đối lập với ý vừa nêu.',
        'On the ... hand.');

    PERFORM pg_temp.c60w_set(10, 2, 'W4', 'C60-PS-W-W4-WRITE', 'Viết ngắn: Đoạn văn dùng từ nối');
    PERFORM pg_temp.c60w_essay(10,
        'Task: Write ONE paragraph of 60 to 110 words about the advantages and disadvantages of living in a large city. Use at least one linking word of addition (for example moreover, in addition), one of contrast (for example however, although) and one of result (for example as a result, therefore), and punctuate them correctly.',
        '{"type":"ESSAY","task":"SHORT","format":"PARAGRAPH","minWords":60,"maxWords":110,"checklist":[
            {"code":"ADDITION","knowledgePointCode":"DEMO_WRITING_LINKING","criterion":"Có ít nhất một từ nối bổ sung dùng đúng giữa hai ý cùng chiều."},
            {"code":"CONTRAST","knowledgePointCode":"DEMO_WRITING_LINKING","criterion":"Có ít nhất một từ nối đối lập dùng đúng giữa ưu điểm và nhược điểm."},
            {"code":"RESULT","knowledgePointCode":"DEMO_WRITING_LINKING","criterion":"Có ít nhất một từ nối chỉ kết quả, nối đúng nguyên nhân với hệ quả."},
            {"code":"PUNCTUATION","knowledgePointCode":"DEMO_WRITING_LINKING","criterion":"Dấu câu quanh từ nối đúng: dấu chấm hoặc chấm phẩy trước, dấu phẩy sau từ nối đầu câu; although không đi cùng but."}]}'::jsonb,
        'Model answer: Living in a large city has several clear advantages. Firstly, there are more job opportunities, and salaries are often higher. In addition, residents can enjoy a wide range of restaurants, museums and cinemas. However, city life also has serious drawbacks. Housing is expensive; moreover, traffic and noise can make daily life stressful. As a result, some families choose to move to smaller towns, even though they may earn less there.',
        'Viết ưu điểm trước (Firstly, In addition), chuyển sang nhược điểm bằng However, rồi nêu hệ quả bằng As a result. Từ nối đầu câu có dấu phẩy phía sau; nối hai mệnh đề bằng moreover thì dùng dấu chấm phẩy trước.',
        NULL);

    -------------------------------------------------------------------------------------------------------------------
    -- 11. W60-3: Liên kết trong đoạn văn
    PERFORM pg_temp.c60w_set(11, 1, 'W60-3', 'C60-PS-W-W60-3-LANG', 'Luyện tập: Từ tham chiếu và liên kết');
    PERFORM pg_temp.c60w_choice(11, 1, 'W60_PARAGRAPH_COHESION',
        'Choose the best reference word: Shared bicycles are popular in many cities. ______ are cheap and easy to rent.',
        'It',
        'This',
        'They', 'C',
        'They thay cho danh từ số nhiều shared bicycles. It và This chỉ một thứ số ít nên không khớp.',
        'Danh từ số nhiều cần đại từ số nhiều.');
    PERFORM pg_temp.c60w_choice(11, 2, 'W60_PARAGRAPH_COHESION',
        'Choose the best reference word: Many cities have introduced bike-sharing schemes. ______ schemes help to reduce traffic.',
        'These',
        'This',
        'It', 'A',
        'These + danh từ số nhiều (schemes) nhắc lại đúng các chương trình vừa nêu. This đi với danh từ số ít, It không đứng trước danh từ.',
        'These + danh từ số nhiều.');
    PERFORM pg_temp.c60w_choice(11, 3, 'W60_PARAGRAPH_COHESION',
        'Which sentence has an unclear reference word?',
        'The council met the residents, and they agreed to build a new park.',
        'The council built a new park, and residents love it.',
        'Residents asked for a new park. This request was approved quickly.', 'A',
        'Trong A, they có thể chỉ the council hoặc the residents nên người đọc không biết ai đồng ý. Ở B, it chỉ rõ a new park; ở C, this request chỉ rõ yêu cầu vừa nêu.',
        'Từ tham chiếu phải chỉ vào đúng một danh từ.');
    PERFORM pg_temp.c60w_choice(11, 4, 'W60_PARAGRAPH_COHESION',
        'A paragraph says: Air pollution is a growing problem in big cities. Which is the best way to begin the next sentence without repeating the same noun phrase?',
        'Air pollution in big cities causes breathing problems.',
        'This problem causes breathing problems, especially among children.',
        'They cause breathing problems.', 'B',
        'This problem nhắc lại air pollution bằng một cụm khác, tránh lặp từ mà vẫn rõ nghĩa. A lặp nguyên cụm, C dùng they số nhiều không khớp với air pollution.',
        'Dùng this + danh từ khái quát.');
    PERFORM pg_temp.c60w_fill(11, 5, 'W60_PARAGRAPH_COHESION',
        'Write ONE reference word: Some cities charge drivers a fee to enter the centre. ______ a charge can reduce traffic considerably.',
        ARRAY['such'],
        'Such a + danh từ (Such a charge) nhắc lại loại phí vừa nói ở câu trước.',
        'Từ đứng trước a + danh từ để chỉ loại vừa nêu.');
    PERFORM pg_temp.c60w_fill(11, 6, 'W60_PARAGRAPH_COHESION',
        'Write ONE pronoun: Young people often move to big cities. Most of ______ are looking for better jobs.',
        ARRAY['them'],
        'Sau giới từ of cần đại từ tân ngữ số nhiều: them thay cho young people.',
        'Giới từ + đại từ tân ngữ.');

    PERFORM pg_temp.c60w_set(11, 2, 'W60-3', 'C60-PS-W-W60-3-WRITE', 'Viết ngắn: Viết lại đoạn văn liền mạch');
    PERFORM pg_temp.c60w_essay(11,
        'Task: Rewrite these sentences as one short, cohesive paragraph of 50 to 110 words. Use reference words (they, them, this, these, such) and linking words so that you do not repeat the noun phrase electric scooters. You may combine sentences. Sentences: Many cities now allow electric scooters. Electric scooters are cheap to rent. Electric scooters are easy to park. Electric scooters left on pavements block pedestrians. Elderly pedestrians can trip over electric scooters. City councils are introducing parking rules for electric scooters.',
        '{"type":"ESSAY","task":"SHORT","format":"REWRITE","minWords":50,"maxWords":110,"checklist":[
            {"code":"REFERENCE","knowledgePointCode":"W60_PARAGRAPH_COHESION","criterion":"Dùng đại từ hoặc this, these, such để không lặp lại cụm electric scooters ở mọi câu."},
            {"code":"CLEAR_REFERENCE","knowledgePointCode":"W60_PARAGRAPH_COHESION","criterion":"Mỗi từ tham chiếu chỉ rõ vào một danh từ đã nêu, không mơ hồ."},
            {"code":"COMBINE","knowledgePointCode":"W60_PARAGRAPH_COHESION","criterion":"Gộp các câu ngắn bằng từ nối phù hợp (because, however, and) mà vẫn giữ đủ ý của đề."}]}'::jsonb,
        'Model answer: Many cities now allow electric scooters, which are popular because they are cheap to rent and easy to park. However, when these vehicles are left on pavements, they block pedestrians, and elderly people in particular can trip over them. This problem has become so common that city councils are now introducing strict parking rules for such scooters.',
        'Gộp câu 1-3 bằng which và because. Dùng these vehicles, they, them thay cho electric scooters; câu cuối mở bằng This problem để nối với ý trước. Kiểm tra mỗi they hoặc them chỉ đúng vào xe scooter.',
        NULL);

    -------------------------------------------------------------------------------------------------------------------
    -- 12. T2_W: Rừng và mùa lá đổi màu — Writing
    PERFORM pg_temp.c60w_set(12, 1, 'T2_W', 'C60-PS-W-T2_W-LANG', 'Luyện tập: Bài thảo luận hai quan điểm');
    PERFORM pg_temp.c60w_choice(12, 1, 'TR_W_OPINION',
        'The task says: Discuss both views and give your own opinion. What must the essay include?',
        'Only your own opinion.',
        'Both views, without your opinion.',
        'Both views and your own opinion.', 'C',
        'Đề có hai yêu cầu: bàn cả hai quan điểm và nêu ý kiến riêng. Thiếu một trong hai phần là chưa trả lời đủ đề.',
        'Đọc kỹ cả hai vế của đề.');
    PERFORM pg_temp.c60w_choice(12, 2, 'TR_W_OPINION',
        'Which sentence presents the opposing view fairly?',
        'Others argue that some logging is acceptable because it provides jobs in rural areas.',
        'Only foolish people want to cut down trees.',
        'Forests are very large.', 'A',
        'A trình bày quan điểm đối lập một cách khách quan, có lý do. B công kích người khác thay vì lập luận, C không nêu quan điểm nào.',
        'Trình bày khách quan, có lý do.');
    PERFORM pg_temp.c60w_choice(12, 3, 'TR_W_OPINION',
        'Which sentence signals the writer''s own view after both sides have been discussed?',
        'Personally, I believe that strict protection should come first, but limited, well-managed logging can be allowed.',
        'Some people think that forests are important.',
        'On the other hand, others disagree.', 'A',
        'Personally, I believe that ... cho biết đây là ý kiến của người viết và nêu rõ lập trường. B nói ý của người khác, C chỉ giới thiệu phía đối lập.',
        'Tìm cụm nói ý kiến riêng.');
    PERFORM pg_temp.c60w_choice(12, 4, 'TR_W_OPINION',
        'Which phrase best introduces the first of two views in a body paragraph?',
        'On the one hand,',
        'In conclusion,',
        'As a result,', 'A',
        'On the one hand mở đầu quan điểm thứ nhất và thường đi cặp với On the other hand. In conclusion dùng cho kết bài, As a result nêu kết quả.',
        'Cặp On the one hand / On the other hand.');
    PERFORM pg_temp.c60w_fill(12, 5, 'TR_W_OPINION',
        'Complete the sentence with the correct form of the word in brackets: It is often ______ (argue) that forests must be fully protected.',
        ARRAY['argued'],
        'Cấu trúc bị động It is often argued that ... dùng để giới thiệu một quan điểm, cần dạng V3: argued.',
        'It is + trạng từ + V3 + that ...');
    PERFORM pg_temp.c60w_fill(12, 6, 'TR_W_OPINION',
        'Write ONE word: There are strong arguments on both ______ of this debate.',
        ARRAY['sides'],
        'On both sides nghĩa là ở cả hai phía của cuộc tranh luận; both đi với danh từ số nhiều sides.',
        'both + danh từ số nhiều.');

    PERFORM pg_temp.c60w_set(12, 2, 'T2_W', 'C60-PS-W-T2_W-WRITE', 'Viết ngắn: Đoạn trình bày quan điểm đối lập');
    PERFORM pg_temp.c60w_essay(12,
        'Task: Some people believe that forests should be completely protected, while others think that some trees should be cut down to support the economy. Discuss both views and give your own opinion. Write ONLY the body paragraph that presents the SECOND view (using forests for the economy), in 70 to 120 words: begin with a phrase that introduces the other side, give a reason and a specific example, then add one sentence that shows your own opinion.',
        '{"type":"ESSAY","task":"SHORT","format":"PARAGRAPH","minWords":70,"maxWords":120,"checklist":[
            {"code":"VIEW","knowledgePointCode":"TR_W_OPINION","criterion":"Đoạn văn trình bày đúng quan điểm thứ hai (khai thác rừng cho kinh tế), mở bằng cụm chuyển sang phía đối lập."},
            {"code":"REASON_EXAMPLE","knowledgePointCode":"TR_W_OPINION","criterion":"Có một lý do rõ ràng và một ví dụ cụ thể cho quan điểm này."},
            {"code":"OWN_VIEW","knowledgePointCode":"TR_W_OPINION","criterion":"Có một câu nêu rõ ý kiến riêng của người viết (Personally, I believe ...)."}]}'::jsonb,
        'Model answer: On the other hand, others argue that some trees should be cut down to support the economy. In many rural areas, forestry is one of the few sources of employment, and timber is needed for housing and furniture. For example, a well-managed forest in which old trees are regularly replaced by young ones can provide jobs for local families for generations. Personally, I believe that this kind of careful, limited logging is acceptable, provided that the most valuable forests remain fully protected.',
        'Mở bằng On the other hand, others argue that ... Câu 2 nêu lý do (việc làm, gỗ), câu 3 For example với một tình huống cụ thể, câu cuối Personally, I believe that ... nêu ý kiến của bạn.',
        NULL);

    -------------------------------------------------------------------------------------------------------------------
    -- 13. W60-6: Viết cả bài: Task 2 thảo luận hai quan điểm
    PERFORM pg_temp.c60w_set(13, 1, 'W60-6', 'C60-PS-W-W60-6-LANG', 'Luyện tập: Mạch lạc trong bài thảo luận');
    PERFORM pg_temp.c60w_choice(13, 1, 'TR_W_OPINION',
        'Which plan fits a Task 2 essay that asks you to discuss both views and give your opinion?',
        'Introduction with your opinion, one paragraph for each view, conclusion that restates your opinion.',
        'Introduction, one paragraph about the view you prefer, conclusion.',
        'Both views mixed together in one paragraph, with no conclusion.', 'A',
        'Mỗi quan điểm cần một đoạn riêng để được triển khai công bằng, và ý kiến riêng xuất hiện ở mở bài và kết bài. B bỏ qua một phía, C khó theo dõi và thiếu kết bài.',
        'Mỗi quan điểm một đoạn.');
    PERFORM pg_temp.c60w_choice(13, 2, 'DEMO_WRITING_LINKING',
        'Choose the best linking phrase: Longer prison sentences may deter some criminals. ______, they do little to change the behaviour of prisoners.',
        'Similarly',
        'For instance',
        'On the other hand', 'C',
        'Câu sau nêu một điểm yếu, đối lập với lợi ích ở câu trước, nên dùng On the other hand. Similarly nêu ý tương tự, For instance đưa ví dụ.',
        'Hai ý trái chiều.');
    PERFORM pg_temp.c60w_choice(13, 3, 'W60_PARAGRAPH_COHESION',
        'Choose the best reference word: Education programmes in prisons teach inmates useful skills. ______ programmes also help them to find work after release.',
        'These',
        'This',
        'It', 'A',
        'These + danh từ số nhiều (programmes) nhắc lại các chương trình vừa nêu. This đi với danh từ số ít, It không đứng trước danh từ.',
        'These + danh từ số nhiều.');
    PERFORM pg_temp.c60w_choice(13, 4, 'TR_W_OPINION',
        'The introduction says: I believe that education is more effective than longer prison sentences. Which conclusion is consistent with it?',
        'In conclusion, longer sentences are clearly the best way to reduce crime.',
        'In conclusion, there are many different types of crime in the world.',
        'In conclusion, while longer sentences may deter some crime, I remain convinced that education offers a better long-term solution.', 'C',
        'A nhắc lại đúng quan điểm ở mở bài (giáo dục hiệu quả hơn) bằng từ ngữ khác. B đổi quan điểm, C không nhắc lại quan điểm nào.',
        'Kết bài giữ nguyên quan điểm của mở bài.');
    PERFORM pg_temp.c60w_fill(13, 5, 'DEMO_WRITING_LINKING',
        'Write ONE linking word of result: Prisons are very expensive to run. ______, many governments are looking for cheaper alternatives.',
        ARRAY['therefore', 'consequently', 'thus', 'hence'],
        'Việc tìm giải pháp rẻ hơn là kết quả của chi phí cao, nên dùng từ nối chỉ kết quả: Therefore (hoặc Consequently, Thus, Hence).',
        'Từ nối chỉ kết quả, đứng đầu câu.');
    PERFORM pg_temp.c60w_fill(13, 6, 'W60_PARAGRAPH_COHESION',
        'Write ONE reference word: Community service allows offenders to repair the harm they have caused. ______ approach also costs far less than prison.',
        ARRAY['this', 'that'],
        'This approach nhắc lại community service vừa nêu ở câu trước, giúp hai câu liền mạch mà không lặp từ.',
        'Từ chỉ định + danh từ khái quát.');

    PERFORM pg_temp.c60w_set(13, 2, 'W60-6', 'C60-PS-W-W60-6-WRITE', 'Viết cả bài: Task 2 thảo luận hai quan điểm (luyện thêm)');
    PERFORM pg_temp.c60w_essay(13,
        'Task 2: Some people think that the best way to reduce crime is to give longer prison sentences. Others, however, believe that there are better ways to reduce crime. Discuss both views and give your own opinion. Give reasons for your answer and include any relevant examples from your own knowledge or experience. Write at least 250 words.',
        '{"type":"ESSAY","task":"TASK_2","minWords":250,"passBand":6}'::jsonb,
        E'Model answer:\n\nCrime is a serious concern in most societies, and people disagree about the best way to tackle it. While some argue that longer prison sentences are the most effective solution, others believe that alternatives such as education and community programmes work better. In my opinion, these alternatives are more effective in the long term.\n\nOn the one hand, supporters of longer sentences claim that they protect the public and deter crime. When dangerous offenders spend more time in prison, they cannot harm anyone outside. Moreover, the fear of a long sentence may persuade some people not to break the law in the first place. This argument is particularly strong in the case of violent crime.\n\nOn the other hand, many experts point out that prison often fails to change behaviour. Offenders who spend years with other criminals may leave prison with fewer skills and stronger criminal contacts, so they are likely to reoffend. By contrast, education programmes and community service teach offenders useful skills and help them to find work. These approaches are also much cheaper than keeping someone in prison for many years.\n\nPersonally, I find the second view more convincing. Long sentences are necessary for the most dangerous criminals, but for most minor offences, training and community work give people a real chance to change their lives. This, in turn, makes society safer.\n\nIn conclusion, although longer prison sentences may deter some crime, I am convinced that education and community programmes offer a better long-term solution, because they tackle the causes of crime rather than only its consequences.',
        'Mở bài nêu hai quan điểm và ý kiến của bạn. Thân bài 1 (On the one hand) cho án tù dài hơn, thân bài 2 (On the other hand) cho giáo dục và lao động công ích. Dùng these, this, they để nối câu mà không lặp từ; kết bài nhắc lại đúng ý kiến.',
        ARRAY['DEMO_WRITING_LINKING', 'W60_PARAGRAPH_COHESION', 'TR_W_OPINION']);
END $seed$;
