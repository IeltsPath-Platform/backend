-- Every brick lesson of IELTS 6.0 Writing ends with one short writing exercise judged against a checklist, next to a
-- multiple-choice block of two or three questions. Content is Academic only: Task 1 describes charts and tables, Task 2
-- is an essay. The checklist of a short prompt names at most four knowledge points and every one of them is mapped to the
-- question. The model answer sits in the question's explanation and the hint is in Vietnamese.
-- This is AI-authored content: it requires review by an IELTS-qualified examiner before it is shown to learners as
-- definitive teaching material.
-- An essay block that a lesson already had (W1, W2, T1_W, T2_W) keeps its id and now holds the short prompt; the old
-- essay question is only unlinked from the lesson. A step that was already done is skipped.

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

-- A question that no lesson block or package uses any more is retired (archived), not deleted.
CREATE OR REPLACE FUNCTION pg_temp.wr6_retire(p_version UUID) RETURNS VOID LANGUAGE plpgsql AS $fn$
BEGIN
    IF EXISTS (SELECT 1 FROM lesson_block_questions WHERE question_version_id = p_version)
       OR EXISTS (SELECT 1 FROM section_questions WHERE question_version_id = p_version) THEN
        RETURN;
    END IF;
    UPDATE questions SET status = 'ARCHIVED', updated_at = CURRENT_TIMESTAMP
    WHERE id = (SELECT question_id FROM question_versions WHERE id = p_version);
    UPDATE question_versions SET status = 'ARCHIVED', updated_at = CURRENT_TIMESTAMP WHERE id = p_version;
END $fn$;

-- The short prompt goes into the lesson's old essay block when there is one, else into a new exercise block at the end.
CREATE OR REPLACE FUNCTION pg_temp.wr6_short(question_key TEXT, lesson_code TEXT, stem_text TEXT, spec JSONB,
                                             explanation_text TEXT, hint_text TEXT) RETURNS VOID LANGUAGE plpgsql AS $fn$
DECLARE
    v_version UUID;
    v_lesson UUID;
    v_block UUID;
    v_codes TEXT[];
    v_old UUID[];
BEGIN
    SELECT array_agg(DISTINCT item ->> 'knowledgePointCode') INTO v_codes FROM jsonb_array_elements(spec -> 'checklist') AS item;
    v_version := pg_temp.wr6_question('short:' || question_key, 'ESSAY', stem_text, NULL, spec, explanation_text, hint_text, v_codes);
    IF EXISTS (SELECT 1 FROM lesson_block_questions WHERE question_version_id = v_version) THEN RETURN; END IF;
    SELECT id INTO STRICT v_lesson FROM lessons WHERE code = lesson_code;
    SELECT b.id INTO v_block FROM lesson_blocks b
    WHERE b.lesson_id = v_lesson AND b.block_type = 'EXERCISE'
      AND EXISTS (SELECT 1 FROM lesson_block_questions bq JOIN question_versions qv ON qv.id = bq.question_version_id
                  WHERE bq.block_id = b.id AND qv.answer_spec ->> 'type' = 'ESSAY')
    ORDER BY b.sort_order LIMIT 1;
    IF v_block IS NULL THEN
        v_block := md5('ielts60-writing:block:short:' || lesson_code)::uuid;
        INSERT INTO lesson_blocks (id, lesson_id, sort_order, block_type)
        SELECT v_block, v_lesson, coalesce(max(sort_order), 0) + 1, 'EXERCISE' FROM lesson_blocks WHERE lesson_id = v_lesson;
    ELSE
        SELECT array_agg(question_version_id) INTO v_old FROM lesson_block_questions WHERE block_id = v_block;
        DELETE FROM lesson_block_questions WHERE block_id = v_block;
    END IF;
    INSERT INTO lesson_block_questions (block_id, question_version_id, sort_order) VALUES (v_block, v_version, 1);
    IF v_old IS NOT NULL THEN
        FOR i IN 1..array_length(v_old, 1) LOOP
            PERFORM pg_temp.wr6_retire(v_old[i]);
        END LOOP;
    END IF;
END $fn$;

-- T1_W and T2_W had no multiple-choice block; this adds one with the given questions (key, stem, options, correct, explanation, hint).
CREATE OR REPLACE FUNCTION pg_temp.wr6_choice(question_key TEXT, lesson_code TEXT, item_no INT, stem_text TEXT,
                                              option_a TEXT, option_b TEXT, option_c TEXT, correct TEXT,
                                              explanation_text TEXT, hint_text TEXT, point_code TEXT) RETURNS VOID
    LANGUAGE plpgsql AS $fn$
DECLARE
    v_version UUID;
    v_lesson UUID;
    v_block UUID := md5('ielts60-writing:block:choice:' || lesson_code)::uuid;
BEGIN
    v_version := pg_temp.wr6_question('choice:' || question_key, 'MULTIPLE_CHOICE', stem_text,
        jsonb_build_array(jsonb_build_object('optionKey', 'A', 'content', option_a, 'sortOrder', 1),
                          jsonb_build_object('optionKey', 'B', 'content', option_b, 'sortOrder', 2),
                          jsonb_build_object('optionKey', 'C', 'content', option_c, 'sortOrder', 3)),
        jsonb_build_object('type', 'CHOICE', 'correct', correct), explanation_text, hint_text, ARRAY[point_code]);
    IF EXISTS (SELECT 1 FROM lesson_block_questions WHERE question_version_id = v_version) THEN RETURN; END IF;
    SELECT id INTO STRICT v_lesson FROM lessons WHERE code = lesson_code;
    IF NOT EXISTS (SELECT 1 FROM lesson_blocks WHERE id = v_block) THEN
        INSERT INTO lesson_blocks (id, lesson_id, sort_order, block_type)
        SELECT v_block, v_lesson, coalesce(max(sort_order), 0) + 1, 'EXERCISE' FROM lesson_blocks WHERE lesson_id = v_lesson;
    END IF;
    INSERT INTO lesson_block_questions (block_id, question_version_id, sort_order) VALUES (v_block, v_version, item_no);
END $fn$;

DO $seed$
BEGIN
    -- W3: introduction (education)
    PERFORM pg_temp.wr6_short('W3', 'W3',
        'Task: Some people believe that university education should be free for all students, while others think students should pay for their own studies. Write an introduction of two or three sentences for an essay on this topic. Paraphrase the statement in your own words instead of copying it, then state your own position clearly.',
        '{"type":"ESSAY","task":"SHORT","format":"PARAGRAPH","minWords":30,"maxWords":80,"checklist":[
            {"code":"PARAPHRASE","knowledgePointCode":"DEMO_WRITING_TOPIC_SENTENCE","criterion":"Diễn đạt lại đề bằng từ ngữ và cấu trúc khác, không chép nguyên văn."},
            {"code":"POSITION","knowledgePointCode":"DEMO_WRITING_TOPIC_SENTENCE","criterion":"Nêu rõ quan điểm của người viết ngay trong phần mở bài."}]}'::jsonb,
        'Model answer: It is often argued that governments ought to cover the cost of higher education, whereas others claim that students should fund their own degrees. In my opinion, university study should be free because the whole of society benefits from a well-educated population.',
        'Đổi cả từ vựng (university education thành higher education, free thành paid for by the state) và cấu trúc câu. Câu thứ hai nên mở bằng In my opinion hoặc I believe để nêu rõ bạn đứng về phía nào.');

    -- T1_W: body paragraph with a topic sentence, a reason and an example (urban life)
    PERFORM pg_temp.wr6_short('T1_W', 'T1_W',
        'Task: Cities should plant more trees along busy roads. Write ONE body paragraph of three or four sentences that supports this opinion. Start with a topic sentence that gives your main reason, then add one specific example.',
        '{"type":"ESSAY","task":"SHORT","format":"PARAGRAPH","minWords":40,"maxWords":90,"checklist":[
            {"code":"TOPIC_SENTENCE","knowledgePointCode":"DEMO_WRITING_TOPIC_SENTENCE","criterion":"Câu đầu đoạn là câu chủ đề nêu ý chính của cả đoạn."},
            {"code":"REASON","knowledgePointCode":"TR_W_OPINION","criterion":"Có một lý do rõ ràng ủng hộ quan điểm cần trồng thêm cây."},
            {"code":"EXAMPLE","knowledgePointCode":"TR_W_OPINION","criterion":"Có một ví dụ cụ thể minh hoạ cho lý do, không nói chung chung."}]}'::jsonb,
        'Model answer: Firstly, street trees make busy cities cooler and healthier because their leaves shade the pavements and absorb traffic fumes. For example, a street shaded by mature trees can be several degrees cooler than an open road on a hot afternoon, so people can walk or cycle to work in comfort. As a result, residents spend more time outdoors and suffer less from the heat.',
        'Câu 1 (Firstly, ...) nêu lý do chính. Câu 2 (For example, ...) đưa một ví dụ cụ thể về nơi chốn hoặc tình huống. Câu 3 nêu kết quả của ví dụ đó.');

    -- W2: outline of an opinion essay (work)
    PERFORM pg_temp.wr6_short('W2', 'W2',
        'Task: Some people say that working from home is better for employees than working in an office. To what extent do you agree? Write a short outline of your essay, in note form or in sentences: (1) your position, (2) the topic sentence, reason and example of Body paragraph 1, (3) the topic sentence, reason and example of Body paragraph 2, (4) your conclusion in one sentence.',
        '{"type":"ESSAY","task":"SHORT","format":"OUTLINE","minWords":40,"maxWords":110,"checklist":[
            {"code":"POSITION","knowledgePointCode":"DEMO_READING_W2_OPINION","criterion":"Nêu rõ mức độ đồng ý (agree, partly agree hoặc disagree) ở phần mở bài."},
            {"code":"BODY_PLAN","knowledgePointCode":"DEMO_READING_W2_OPINION","criterion":"Mỗi đoạn thân bài có câu chủ đề, một lý do và một ví dụ riêng."},
            {"code":"CONCLUSION","knowledgePointCode":"TR_W_OPINION","criterion":"Kết bài nhắc lại đúng quan điểm đã nêu bằng từ ngữ khác, không đổi ý."}]}'::jsonb,
        'Model answer: Position: I partly agree; working from home suits most office tasks but not all of them. Body 1 - Topic sentence: Working from home saves employees time and money. Reason: there is no daily commute. Example: a worker with a two-hour round trip gains ten hours a week. Body 2 - Topic sentence: However, it can weaken teamwork. Reason: there is less face-to-face contact. Example: new staff learn more slowly when colleagues are not nearby. Conclusion: Overall, home working is best when it is combined with some days in the office.',
        'Viết đủ 4 phần theo thứ tự. Mỗi đoạn thân bài cần đủ ba ý: câu chủ đề, lý do, ví dụ. Quan điểm ở mở bài và kết bài phải trùng nhau.');

    -- W1: overview of a table (health)
    PERFORM pg_temp.wr6_short('W1', 'W1',
        'Task: The table shows the average number of minutes of daily exercise taken by three age groups in one country in 2000 and 2020. Age 18-30: 25 minutes in 2000 and 40 minutes in 2020. Age 31-50: 20 minutes and 35 minutes. Age 51 and over: 15 minutes and 18 minutes. Write an overview of two sentences that describes the main trend and the main contrast. Do not give detailed figures.',
        '{"type":"ESSAY","task":"SHORT","format":"PARAGRAPH","minWords":25,"maxWords":60,"chartFacts":"Average minutes of daily exercise, 2000 and 2020. Age 18-30: 25 to 40. Age 31-50: 20 to 35. Age 51 and over: 15 to 18. Key features: exercise time rose in every age group; the two younger groups each rose by 15 minutes while the oldest group rose by only 3 minutes; the oldest group had the lowest figure in both years.","checklist":[
            {"code":"MAIN_TREND","knowledgePointCode":"DEMO_READING_W1_CHART","criterion":"Overview nêu xu hướng chung: thời gian tập tăng ở cả ba nhóm tuổi."},
            {"code":"CONTRAST","knowledgePointCode":"DEMO_READING_W1_CHART","criterion":"Overview nêu điểm khác biệt nổi bật: nhóm từ 51 tuổi tăng ít nhất và thấp nhất."},
            {"code":"NO_DETAIL","knowledgePointCode":"DEMO_READING_W1_CHART","criterion":"Overview không đưa số liệu chi tiết."}]}'::jsonb,
        'Model answer: Overall, the amount of daily exercise increased for all three age groups between 2000 and 2020. However, the two younger groups improved far more than the oldest group, which remained the least active throughout.',
        'Overview chỉ 2 câu, không có số liệu: câu 1 nêu xu hướng chung (tăng ở mọi nhóm), câu 2 nêu điểm khác biệt nổi bật (nhóm lớn tuổi tăng ít và luôn thấp nhất). Mở đầu bằng Overall.');

    -- W5: two sentences of trend language (education and technology)
    PERFORM pg_temp.wr6_short('W5', 'W5',
        'Task: The line graph shows the number of students, in thousands, enrolled in online courses at one university between 2015 and 2021: 2015: 10; 2016: 14; 2017: 25; 2018: 25; 2019: 40; 2020: 90; 2021: 85. Write two sentences: one describing the trend from 2015 to 2019 and one describing the change from 2019 to 2021. Use a different trend verb or noun in each sentence and include figures.',
        '{"type":"ESSAY","task":"SHORT","format":"PARAGRAPH","minWords":30,"maxWords":70,"chartFacts":"Online course enrolments in thousands, 2015 to 2021: 10, 14, 25, 25, 40, 90, 85. Key features: a rise from 10 to 40 thousand between 2015 and 2019 with a pause at 25 thousand in 2018; a sharp jump to the peak of 90 thousand in 2020; a slight fall to 85 thousand in 2021.","checklist":[
            {"code":"VERBS","knowledgePointCode":"DEMO_WRITING_TREND_LANGUAGE","criterion":"Dùng động từ hoặc danh từ chỉ xu hướng đúng chiều (rose, climbed, jumped, fell) và không lặp một từ."},
            {"code":"DEGREE","knowledgePointCode":"DEMO_WRITING_TREND_LANGUAGE","criterion":"Dùng trạng từ hoặc tính từ chỉ mức độ phù hợp (steadily, sharply, slightly)."},
            {"code":"FIGURES","knowledgePointCode":"DEMO_WRITING_TREND_LANGUAGE","criterion":"Số liệu và mốc thời gian nêu đúng theo dữ liệu."}]}'::jsonb,
        'Model answer: Between 2015 and 2019, enrolments rose steadily from 10 thousand to 40 thousand, although they levelled off at 25 thousand in 2018. The figure then jumped sharply to a peak of 90 thousand in 2020 before falling slightly to 85 thousand in 2021.',
        'Câu 1 cho giai đoạn 2015-2019 (tăng đều, có lúc đi ngang), câu 2 cho 2019-2021 (tăng vọt rồi giảm nhẹ). Mỗi câu một động từ khác nhau, kèm trạng từ chỉ mức độ và số liệu.');

    -- W60-1: perfect tenses with trend language (urban life)
    PERFORM pg_temp.wr6_short('W60-1', 'W60-1',
        'Task: The chart shows the number of cycle journeys made in one city, in thousands per year: 2010: 120; 2015: 180; 2020: 260. Write two or three sentences about the change up to 2020. Use at least one perfect tense (for example has risen or had reached) and at least one trend verb or noun, and give the figures.',
        '{"type":"ESSAY","task":"SHORT","format":"PARAGRAPH","minWords":30,"maxWords":70,"chartFacts":"Cycle journeys in thousands per year: 2010: 120; 2015: 180; 2020: 260. Key features: the number rose steadily in both five-year periods and more than doubled over the decade, from 120 to 260 thousand; the rise was 60 thousand between 2010 and 2015 and 80 thousand between 2015 and 2020.","checklist":[
            {"code":"PERFECT","knowledgePointCode":"G60_PERFECT_TENSES","criterion":"Có ít nhất một thì hoàn thành dùng đúng với mốc thời gian (has hoặc have + V3, had + V3)."},
            {"code":"TREND","knowledgePointCode":"DEMO_WRITING_TREND_LANGUAGE","criterion":"Dùng từ chỉ xu hướng đúng chiều, kèm số liệu và mốc thời gian chính xác."}]}'::jsonb,
        'Model answer: The number of cycle journeys has risen steadily since 2010, when it stood at 120 thousand. By 2015 it had reached 180 thousand, and by 2020 it had climbed to 260 thousand, more than double the original figure.',
        'Present perfect (has risen) đi với since hoặc over the period; past perfect (had reached) đi với mốc quá khứ có By. Đừng dùng present perfect với năm cụ thể như in 2015.');

    -- W60-2: two key features of a table (environment)
    PERFORM pg_temp.wr6_short('W60-2', 'W60-2',
        'Task: The table shows the percentage of household waste recycled in four cities in 2005 and 2020. City A: 20 and 45. City B: 35 and 40. City C: 10 and 38. City D: 50 and 48. Write one paragraph of 40 to 80 words that reports TWO key features only. Compare figures; do not list every number.',
        '{"type":"ESSAY","task":"SHORT","format":"PARAGRAPH","minWords":40,"maxWords":90,"chartFacts":"Household waste recycled in percent, 2005 and 2020. City A: 20 to 45. City B: 35 to 40. City C: 10 to 38. City D: 50 to 48. Key features: recycling rose in A, B and C but fell very slightly in D; C had the biggest increase (up 28 points) followed by A (up 25 points); D had the highest rate in both years and C the lowest in 2005.","checklist":[
            {"code":"FEATURE_CHANGE","knowledgePointCode":"W60_T1_KEY_FEATURES","criterion":"Nêu đặc điểm nổi bật về mức thay đổi: C tăng nhiều nhất (hoặc A, B, C tăng còn D giảm nhẹ)."},
            {"code":"FEATURE_HIGHEST","knowledgePointCode":"W60_T1_KEY_FEATURES","criterion":"Nêu đặc điểm về mức cao nhất hoặc thấp nhất, chẳng hạn D cao nhất ở cả hai năm."},
            {"code":"SELECTIVE","knowledgePointCode":"W60_T1_KEY_FEATURES","criterion":"Chọn lọc và so sánh, không liệt kê đủ bốn thành phố ở cả hai năm."},
            {"code":"EVIDENCE","knowledgePointCode":"DEMO_READING_W1_CHART","criterion":"Mỗi đặc điểm có số liệu từ bảng làm bằng chứng, không thêm ý kiến hoặc lý do ngoài dữ liệu."}]}'::jsonb,
        'Model answer: The most striking change was in City C, where recycling almost quadrupled from 10% to 38%, while City A also rose sharply from 20% to 45%. By contrast, City D, which had the highest rate in 2005 at 50%, fell slightly to 48% yet still recycled the largest share of waste in both years.',
        'Chọn đúng 2 đặc điểm: (1) thành phố thay đổi nhiều nhất, (2) thành phố cao nhất hoặc đi ngược xu hướng. Mỗi đặc điểm một câu có so sánh và số liệu; bỏ bớt thành phố B.');

    -- W4: correcting linking words (consumer life)
    PERFORM pg_temp.wr6_short('W4', 'W4',
        'Task: The linking words in this paragraph are used incorrectly. Rewrite the whole paragraph and correct them; you may change the punctuation. Paragraph: Online shopping is convenient. It saves time; however, customers can compare prices easily. Prices are often lower online. Because, some people still prefer to visit shops. For example, they want to try clothes on before buying.',
        '{"type":"ESSAY","task":"SHORT","format":"CORRECT","minWords":35,"maxWords":80,"checklist":[
            {"code":"ADDITION","knowledgePointCode":"DEMO_WRITING_LINKING","criterion":"Thay however bằng từ nối bổ sung (moreover, in addition, also) vì hai ý cùng chiều."},
            {"code":"CONTRAST","knowledgePointCode":"DEMO_WRITING_LINKING","criterion":"Dùng từ nối đối lập (However, Nevertheless, Even so) cho ý có người vẫn thích cửa hàng, thay cho Because."},
            {"code":"PUNCTUATION","knowledgePointCode":"DEMO_WRITING_LINKING","criterion":"Dấu câu quanh từ nối đúng: dấu chấm phẩy hoặc chấm trước từ nối, dấu phẩy sau từ nối."}]}'::jsonb,
        'Model answer: Online shopping is convenient. It saves time; moreover, customers can compare prices easily, and prices are often lower online. However, some people still prefer to visit shops because they want to try clothes on before buying.',
        'Hỏi từng chỗ: hai ý cùng chiều (bổ sung) hay trái chiều (đối lập)? Because chỉ nối lý do trong cùng một câu, không đứng đầu câu với dấu phẩy.');

    -- W60-3: cohesion with reference words (education)
    PERFORM pg_temp.wr6_short('W60-3', 'W60-3',
        'Task: Rewrite these four sentences as one short, cohesive paragraph. Use reference words (this, these, they, it, such) and a variety of linking words so that you do not repeat the same noun phrase. You may combine sentences. Sentences: Many students want to study abroad. Many students hope to improve their job prospects. Studying abroad is expensive. Studying abroad can also be socially difficult.',
        '{"type":"ESSAY","task":"SHORT","format":"REWRITE","minWords":35,"maxWords":90,"checklist":[
            {"code":"REFERENCE","knowledgePointCode":"W60_PARAGRAPH_COHESION","criterion":"Dùng đại từ hoặc this, these, such để tránh lặp lại cụm many students và studying abroad."},
            {"code":"CLEAR_REFERENCE","knowledgePointCode":"W60_PARAGRAPH_COHESION","criterion":"Mỗi từ tham chiếu chỉ rõ vào một danh từ đã nêu, không mơ hồ."},
            {"code":"LINKER","knowledgePointCode":"DEMO_WRITING_LINKING","criterion":"Dùng từ nối đúng chức năng (because, however, in addition) và không lạm dụng."}]}'::jsonb,
        'Model answer: Many students want to study abroad because they hope to improve their job prospects. However, this option is expensive, and it can also be socially difficult for those who leave their families and friends behind.',
        'Gộp câu 1 và 2 bằng because và dùng they hoặc their thay cho lặp students. Dùng this option hoặc it cho studying abroad; chắc chắn người đọc biết this chỉ vào cái gì.');

    -- T2_W: opening of a discussion essay (technology and community)
    PERFORM pg_temp.wr6_short('T2_W', 'T2_W',
        'Task: Some people think public libraries are no longer needed because information is available online. Others believe libraries are still important. Write the first paragraph of a discussion essay in three or four sentences: present each view in its own sentence, then state your own opinion.',
        '{"type":"ESSAY","task":"SHORT","format":"PARAGRAPH","minWords":40,"maxWords":100,"checklist":[
            {"code":"VIEW_ONE","knowledgePointCode":"TR_W_OPINION","criterion":"Trình bày rõ quan điểm thứ nhất: thư viện không còn cần thiết."},
            {"code":"VIEW_TWO","knowledgePointCode":"TR_W_OPINION","criterion":"Trình bày quan điểm thứ hai: thư viện vẫn quan trọng, ở một câu riêng."},
            {"code":"OPINION","knowledgePointCode":"TR_W_OPINION","criterion":"Nêu ý kiến riêng rõ ràng, không chỉ liệt kê hai phía."},
            {"code":"CONTRAST","knowledgePointCode":"DEMO_WRITING_LINKING","criterion":"Có từ nối đối lập nối hai quan điểm (while, whereas, however, on the other hand)."}]}'::jsonb,
        'Model answer: Some people argue that public libraries have become unnecessary because books and articles can be found online free of charge. Others, however, maintain that libraries still provide quiet study space and help for people without internet access. In my opinion, libraries remain valuable, although they need to offer digital services alongside books.',
        'Một câu cho mỗi quan điểm, nối bằng however hoặc while. Câu cuối bắt đầu bằng In my opinion và nói rõ bạn nghiêng về phía nào hoặc cân bằng ra sao.');

    -- Recognition questions for the two lessons that only had an essay.
    PERFORM pg_temp.wr6_choice('T1_W:1', 'T1_W', 1, 'Which sentence states a clear opinion in an introduction about planting trees in cities?',
        'Trees are found in many cities.', 'I strongly agree that cities should plant more trees, mainly because they reduce heat.', 'This essay is about trees.', 'B',
        'B shows the degree of agreement and the main reason. A is only a fact and C announces the topic without an opinion.',
        'Mở bài cần mức độ đồng ý và lý do chính.', 'TR_W_OPINION');
    PERFORM pg_temp.wr6_choice('T1_W:2', 'T1_W', 2, 'Which sentence is the best topic sentence for a body paragraph that supports planting trees?',
        'For example, one street in Paris has two hundred trees.', 'Firstly, street trees lower summer temperatures, which makes cities healthier places to live.', 'Many people like trees.', 'B',
        'B gives the main idea and a reason that the paragraph can develop. A is an example, which should come after the topic sentence, and C is too vague.',
        'Câu chủ đề nêu ý chính kèm lý do; ví dụ đứng sau.', 'TR_W_OPINION');
    PERFORM pg_temp.wr6_choice('T1_W:3', 'T1_W', 3, 'How should the conclusion of an opinion essay treat your opinion?',
        'Introduce a completely new argument.', 'Restate the opinion in different words.', 'Change to the opposite opinion.', 'B',
        'A conclusion restates the position from the introduction in new words. New arguments belong in the body, and changing the opinion confuses the reader.',
        'Kết bài nhắc lại quan điểm, không thêm ý mới.', 'TR_W_OPINION');
    PERFORM pg_temp.wr6_choice('T2_W:1', 'T2_W', 1, 'In a discussion essay, how should the body paragraphs be organised?',
        'One paragraph for each view.', 'Only the view you prefer.', 'Both views mixed together in one paragraph.', 'A',
        'A discussion essay gives each view its own paragraph so that both are developed fairly. Ignoring one view or mixing them makes the argument hard to follow.',
        'Mỗi quan điểm một đoạn riêng.', 'TR_W_OPINION');
    PERFORM pg_temp.wr6_choice('T2_W:2', 'T2_W', 2, 'Which phrase best introduces the opposing view in a discussion essay?',
        'On the other hand, others argue that', 'Because of this,', 'To sum up,', 'A',
        'On the other hand signals a contrasting view. Because of this shows a result and to sum up belongs in the conclusion.',
        'Chọn cụm mở đầu cho phía đối lập.', 'TR_W_OPINION');
    PERFORM pg_temp.wr6_choice('T2_W:3', 'T2_W', 3, 'The task says: Discuss both views and give your opinion. Where should your own opinion appear?',
        'Nowhere; the essay should stay neutral.', 'In the introduction and again in the conclusion.', 'Only in the very first sentence.', 'B',
        'The task asks for an opinion, so state it in the introduction and restate it in the conclusion. A neutral essay does not answer the question.',
        'Đề yêu cầu give your opinion nên phải nêu và nhắc lại.', 'TR_W_OPINION');
END $seed$;

-- Each brick lesson keeps at most three questions in its multiple-choice block. An extra question is unlinked and, when
-- nothing else uses it, archived; it is not deleted.
CREATE TEMP TABLE wr6_trimmed ON COMMIT DROP AS
SELECT ranked.block_id, ranked.question_version_id
FROM (SELECT bq.block_id, bq.question_version_id,
              row_number() OVER (PARTITION BY bq.block_id ORDER BY bq.sort_order, bq.question_version_id) AS ordinal
       FROM lesson_block_questions bq
       JOIN lesson_blocks b ON b.id = bq.block_id
       JOIN lessons l ON l.id = b.lesson_id
       WHERE l.code IN ('W1', 'W2', 'W3', 'W4', 'W5', 'W60-1', 'W60-2', 'W60-3', 'T1_W', 'T2_W')
         AND b.block_type = 'EXERCISE'
         AND NOT EXISTS (SELECT 1 FROM lesson_block_questions other
                         JOIN question_versions qv ON qv.id = other.question_version_id
                         WHERE other.block_id = b.id AND qv.answer_spec ->> 'type' = 'ESSAY')) ranked
WHERE ranked.ordinal > 3;

DELETE FROM lesson_block_questions target USING wr6_trimmed trimmed
WHERE target.block_id = trimmed.block_id AND target.question_version_id = trimmed.question_version_id;

SELECT pg_temp.wr6_retire(question_version_id) FROM wr6_trimmed;
