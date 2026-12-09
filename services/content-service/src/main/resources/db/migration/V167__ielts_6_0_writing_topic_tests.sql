-- The final test of each IELTS 6.0 Writing chặng is one essay on a topic that the chặng's other prompts do not use:
-- technology and screen time (Task 2 opinion), working hours (Task 1 table) and public health (Task 2 discussion).
-- Each test lists at most four knowledge points, all taught in its chặng, and keeps the model answer in the explanation.
-- The earlier Writing final tests (multiple-choice sets and the Task 1 check) are archived, so a chặng has one
-- published final test. The Task 1 test shows an image asset like the full-essay lesson; its file is uploaded to
-- writing/charts/<asset id>.webp in an environment's media bucket.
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

CREATE OR REPLACE FUNCTION pg_temp.wr6_topic_test(package_code TEXT, topic_code TEXT, package_title TEXT, stem_text TEXT,
                                                  spec JSONB, explanation_text TEXT, hint_text TEXT, point_codes TEXT[],
                                                  chart_alt TEXT) RETURNS VOID LANGUAGE plpgsql AS $fn$
DECLARE
    v_package UUID := md5('ielts60-writing:package:' || package_code)::uuid;
    v_package_version UUID := md5('ielts60-writing:package-version:' || package_code)::uuid;
    v_section UUID := md5('ielts60-writing:section:' || package_code)::uuid;
    v_asset UUID := md5('ielts60-writing:chart:' || package_code)::uuid;
    v_topic UUID;
    v_version UUID;
BEGIN
    IF EXISTS (SELECT 1 FROM content_packages WHERE code = package_code) THEN RETURN; END IF;
    SELECT id INTO STRICT v_topic FROM topics WHERE code = topic_code;
    UPDATE content_packages SET status = 'ARCHIVED', updated_at = CURRENT_TIMESTAMP
    WHERE package_type = 'TOPIC_TEST' AND topic_id = v_topic AND status <> 'ARCHIVED';

    INSERT INTO content_packages (id, code, title, package_type, topic_id, status)
    VALUES (v_package, package_code, package_title, 'TOPIC_TEST', v_topic, 'PUBLISHED');
    INSERT INTO content_package_versions (id, package_id, version_number, status, rules, schema_version, published_at)
    VALUES (v_package_version, v_package, 1, 'PUBLISHED', '{}', 1, CURRENT_TIMESTAMP);
    UPDATE content_packages SET current_published_version_id = v_package_version WHERE id = v_package;
    INSERT INTO content_sections (id, package_version_id, title, skill, sort_order)
    VALUES (v_section, v_package_version, package_title, 'WRITING', 1);

    v_version := pg_temp.wr6_question('test:' || package_code, 'ESSAY', stem_text, NULL, spec, explanation_text, hint_text, point_codes);
    INSERT INTO section_questions (id, section_id, question_version_id, sort_order, max_score)
    VALUES (md5('ielts60-writing:section-question:' || package_code)::uuid, v_section, v_version, 1, 1.0);

    IF chart_alt IS NOT NULL THEN
        INSERT INTO content_assets (id, asset_type, text_content, media_reference, validation_status)
        VALUES (v_asset, 'IMAGE', chart_alt, 'writing/charts/' || v_asset::text || '.webp', 'VALID');
        INSERT INTO content_asset_links (id, asset_id, question_version_id, sort_order)
        VALUES (md5('ielts60-writing:chart-link:' || package_code)::uuid, v_asset, v_version, 0);
    END IF;
END $fn$;

DO $seed$
BEGIN
    -- Task 2 opinion: technology and screen time
    PERFORM pg_temp.wr6_topic_test('W6-TT-TASK2-ARGUMENT', 'TREES_WRITING', 'Kiểm tra chặng: Task 2 mở bài và lập luận',
        'Task 2: Many children now spend several hours a day looking at screens, such as phones, tablets and televisions. Some people believe that this is harmful to their development and that parents should strictly limit screen time. To what extent do you agree or disagree? Give reasons for your answer and include any relevant examples from your own knowledge or experience. Write at least 250 words.',
        '{"type":"ESSAY","task":"TASK_2","minWords":250,"passBand":6}'::jsonb,
        E'Model answer:\n\nScreens are now part of daily life for most children, and some people believe that parents should strictly limit the time their children spend on them. I partly agree with this view, because too much screen time can harm children, but sensible use can also be educational.\n\nThe main reason for limiting screen time is its effect on health and behaviour. Children who spend hours in front of a screen often exercise less, sleep later and find it harder to concentrate at school. For example, a child who watches videos until midnight is likely to be tired and unable to follow lessons the next day. Therefore, clear daily limits are a reasonable way for parents to protect their children.\n\nHowever, a complete ban would ignore the real benefits of technology. Educational programmes, language apps and online lessons can help children learn at their own pace, and video calls let them stay in touch with relatives who live far away. Moreover, children who never use devices may find it difficult to develop the digital skills they will need in the future. As a result, a ban could leave them at a disadvantage compared with their classmates.\n\nIn my opinion, the best approach is a balance: parents should set time limits, choose suitable content and encourage other activities such as sport and reading.\n\nIn conclusion, although unlimited screen use is harmful, strict limits are not the only answer, and guided, moderate use brings more advantages than a total restriction.',
        'Nêu rõ mức độ đồng ý ở mở bài, mỗi đoạn thân bài mở bằng câu chủ đề kèm lý do và ví dụ, kết bài nhắc lại đúng quan điểm. Viết ít nhất 250 từ.',
        ARRAY['DEMO_WRITING_TOPIC_SENTENCE', 'TR_W_OPINION', 'DEMO_READING_W2_OPINION'], NULL);

    -- Task 1 table: working hours
    PERFORM pg_temp.wr6_topic_test('W6-TT-TASK1-DATA', 'DEMO_WRITING', 'Kiểm tra chặng: Task 1 mô tả số liệu',
        'Task 1: The table shows the average number of hours worked each week by employees in four countries in 1990, 2005 and 2020. Japan: 44, 41 and 38. The USA: 42, 41 and 40. Germany: 40, 36 and 34. South Korea: 52, 46 and 41. Summarise the information by selecting and reporting the main features, and make comparisons where relevant. Write at least 150 words.',
        '{"type":"ESSAY","task":"TASK_1","minWords":150,"passBand":6,"chartFacts":"Average weekly working hours in 1990, 2005 and 2020. Japan: 44, 41, 38. USA: 42, 41, 40. Germany: 40, 36, 34. South Korea: 52, 46, 41. Key features: hours fell in all four countries over the thirty years; South Korea had the longest working week in every year and the biggest fall (11 hours, from 52 to 41); Germany had the shortest week throughout (from 40 to 34); the USA changed least (down 2 hours)."}'::jsonb,
        E'Model answer:\n\nThe table compares the average number of hours worked each week in four countries in 1990, 2005 and 2020.\n\nOverall, working hours fell in every country over the thirty years. South Korea had the longest working week throughout, while Germany had the shortest.\n\nIn 1990, Korean employees worked 52 hours a week, far more than their counterparts in Japan (44 hours), the USA (42) and Germany (40). South Korea also showed the biggest decline, with hours dropping by 11 to 41 by 2020. The figure for Japan fell steadily to 38 hours, a reduction of six hours.\n\nThe change was smallest in the USA, where the working week shortened by only two hours, from 42 to 40. Germany, which has had the shortest hours of all since 1990, reached 34 hours in 2020.',
        'Mở bài một câu, overview hai câu không số liệu (xu hướng chung và nước cao nhất, thấp nhất), rồi nhóm số liệu: Hàn Quốc và Nhật giảm nhiều, Mỹ và Đức giảm ít hoặc luôn thấp.',
        ARRAY['DEMO_READING_W1_CHART', 'DEMO_WRITING_TREND_LANGUAGE', 'G60_PERFECT_TENSES', 'W60_T1_KEY_FEATURES'],
        'Table: average weekly working hours in 1990, 2005 and 2020. Japan 44, 41, 38; USA 42, 41, 40; Germany 40, 36, 34; South Korea 52, 46, 41.');

    -- Task 2 discussion: public health
    PERFORM pg_temp.wr6_topic_test('W6-TT-TASK2-COHERENCE', 'IELTS_6_0_WRITING', 'Kiểm tra chặng: Task 2 mạch lạc và hai quan điểm',
        'Task 2: Some people think that governments should tax unhealthy food and drinks in order to improve public health. Others believe that people should be free to choose what they eat. Discuss both views and give your own opinion. Give reasons for your answer and include any relevant examples from your own knowledge or experience. Write at least 250 words.',
        '{"type":"ESSAY","task":"TASK_2","minWords":250,"passBand":6}'::jsonb,
        E'Model answer:\n\nGovernments around the world are looking for ways to improve public health, and one suggestion is to tax unhealthy food and drinks. While some people support this idea, others argue that individuals should decide for themselves what to eat. In my view, a tax is useful, provided that it is combined with education.\n\nSupporters of taxation argue that higher prices change behaviour. When sugary drinks become more expensive, many consumers buy less of them, and companies may also reduce the sugar in their products. In addition, the money raised can pay for hospitals and for healthy school meals. For example, several countries that introduced a sugar tax reported a fall in sales of sweet drinks.\n\nOn the other hand, critics believe that such taxes limit personal freedom and unfairly affect poorer families, who spend a larger share of their income on food. They also point out that people may simply switch to other unhealthy products. This is a fair concern, because a tax alone does not teach anyone how to eat well.\n\nNevertheless, I believe that the benefits outweigh the problems. If governments use the revenue to make fresh food cheaper and to teach children about nutrition, the policy can protect public health without removing choice.\n\nTo sum up, taxing unhealthy food is not a perfect solution, but together with education it is an effective way to improve how people eat.',
        'Mỗi quan điểm một đoạn, đoạn thứ hai mở bằng On the other hand. Nêu ý kiến ở mở bài và kết bài; dùng this, they, such để nối câu mà không lặp từ.',
        ARRAY['DEMO_WRITING_LINKING', 'W60_PARAGRAPH_COHESION', 'TR_W_OPINION'], NULL);
END $seed$;
