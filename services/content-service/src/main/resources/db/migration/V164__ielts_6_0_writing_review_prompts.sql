-- Review prompts for IELTS 6.0 Writing: three short writing prompts for each of the nine points the three Writing chặng
-- teach. Each prompt is a published practice set of one question that belongs to no lesson, chặng or test, so a point a
-- learner is weak in always has a prompt to write again and a second one when the first is passed. The checklist of a
-- prompt names that one point only (two or three items), the model answer sits in the question explanation and the hint
-- is in Vietnamese. Content is Academic only; the topics differ from the lesson, full-essay and final-test prompts and
-- rotate between the three prompts of a point. Points that describe data carry chartFacts.
-- This is AI-authored content: it requires review by an IELTS-qualified examiner before it is shown to learners as
-- definitive teaching material.
-- A set that already exists is skipped, so running the script again changes nothing.

CREATE OR REPLACE FUNCTION pg_temp.wrr_set(set_code TEXT, set_title TEXT, stem_text TEXT, spec JSONB,
                                           explanation_text TEXT, hint_text TEXT) RETURNS VOID
    LANGUAGE plpgsql AS $fn$
DECLARE
    v_package UUID := md5('ielts60-writing-review:package:' || set_code)::uuid;
    v_package_version UUID := md5('ielts60-writing-review:package-version:' || set_code)::uuid;
    v_section UUID := md5('ielts60-writing-review:section:' || set_code)::uuid;
    v_question UUID := md5('ielts60-writing-review:question:' || set_code)::uuid;
    v_version UUID := md5('ielts60-writing-review:version:' || set_code)::uuid;
    v_codes TEXT[];
    v_items INT;
    v_number BIGINT;
    v_point UUID;
BEGIN
    IF EXISTS (SELECT 1 FROM content_packages WHERE code = set_code) THEN RETURN; END IF;
    SELECT array_agg(DISTINCT item ->> 'knowledgePointCode'), count(*) INTO v_codes, v_items
    FROM jsonb_array_elements(spec -> 'checklist') AS item;
    IF cardinality(v_codes) <> 1 OR v_items NOT BETWEEN 2 AND 3 THEN
        RAISE EXCEPTION 'a review prompt names one knowledge point in two or three checklist items: %', set_code;
    END IF;
    SELECT id INTO STRICT v_point FROM knowledge_points WHERE code = v_codes[1];

    UPDATE code_counters SET next_number = next_number + 1
    WHERE code_kind = 'QUESTION' AND scope_key = '' RETURNING next_number - 1 INTO v_number;
    INSERT INTO questions (id, question_type, skill, purpose, status, code, created_at)
    VALUES (v_question, 'ESSAY', 'WRITING', 'LEARNING', 'PUBLISHED', 'Q-' || lpad(v_number::text, 6, '0'), clock_timestamp());
    INSERT INTO question_versions (id, question_id, version_number, stem, options, answer_spec, schema_version,
                                   explanation, hint, difficulty, status)
    VALUES (v_version, v_question, 1, stem_text, NULL, spec, 1, explanation_text, hint_text, 'MEDIUM', 'PUBLISHED');
    UPDATE questions SET current_published_version_id = v_version WHERE id = v_question;
    INSERT INTO question_knowledge_points (question_version_id, knowledge_point_id, weight) VALUES (v_version, v_point, 1.0);

    INSERT INTO content_packages (id, code, title, package_type, status)
    VALUES (v_package, set_code, set_title, 'PRACTICE_SET', 'PUBLISHED');
    INSERT INTO content_package_versions (id, package_id, version_number, status, rules, schema_version, published_at)
    VALUES (v_package_version, v_package, 1, 'PUBLISHED', '{}', 1, CURRENT_TIMESTAMP);
    UPDATE content_packages SET current_published_version_id = v_package_version WHERE id = v_package;
    INSERT INTO content_sections (id, package_version_id, title, skill, sort_order)
    VALUES (v_section, v_package_version, set_title, 'WRITING', 1);
    INSERT INTO section_questions (id, section_id, question_version_id, sort_order, max_score)
    VALUES (md5('ielts60-writing-review:section-question:' || set_code)::uuid, v_section, v_version, 1, 1.0);
END $fn$;

DO $seed$
BEGIN
    -- DEMO_WRITING_TOPIC_SENTENCE: introduction and topic sentence (tourism, housing, energy)
    PERFORM pg_temp.wrr_set('PS-WR-TOPIC_SENTENCE-1', 'Ôn viết ngắn: Mở bài và câu chủ đề (1)',
        'Task: Some people believe that international tourism brings more harm than benefit to the countries that receive tourists. Write an introduction of two or three sentences for an essay on this topic. Paraphrase the statement in your own words instead of copying it, then state your own position clearly.',
        '{"type":"ESSAY","task":"SHORT","format":"PARAGRAPH","minWords":30,"maxWords":80,"checklist":[
            {"code":"PARAPHRASE","knowledgePointCode":"DEMO_WRITING_TOPIC_SENTENCE","criterion":"Diễn đạt lại đề bằng từ ngữ và cấu trúc khác, không chép nguyên văn."},
            {"code":"POSITION","knowledgePointCode":"DEMO_WRITING_TOPIC_SENTENCE","criterion":"Nêu rõ quan điểm của người viết ngay trong phần mở bài."}]}'::jsonb,
        'Model answer: It is often claimed that visitors from abroad damage the countries they travel to more than they help them. In my opinion, tourism does cause some problems, but its economic benefits are greater than its costs.',
        'Đổi cả từ vựng (international tourism thành visitors from abroad, more harm than benefit thành damage more than they help) và cấu trúc câu. Câu cuối nêu rõ bạn nghiêng về phía nào bằng In my opinion hoặc I believe.');

    PERFORM pg_temp.wrr_set('PS-WR-TOPIC_SENTENCE-2', 'Ôn viết ngắn: Mở bài và câu chủ đề (2)',
        'Task: The paragraph below has no topic sentence, so the reader does not know its main idea. Add a topic sentence at the beginning and change the first sentence if necessary, then write the whole paragraph again. Paragraph: For example, a one-bedroom flat in many capital cities now costs about half of an average salary. Young adults therefore often share flats or stay with their parents until they are thirty. Some of them also move far from the centre to find cheaper rent.',
        '{"type":"ESSAY","task":"SHORT","format":"REWRITE","minWords":40,"maxWords":100,"checklist":[
            {"code":"TOPIC_SENTENCE","knowledgePointCode":"DEMO_WRITING_TOPIC_SENTENCE","criterion":"Có một câu chủ đề đứng đầu đoạn, nêu ý chính là giá nhà cao khiến người trẻ khó sống độc lập."},
            {"code":"MAIN_IDEA","knowledgePointCode":"DEMO_WRITING_TOPIC_SENTENCE","criterion":"Câu chủ đề bao quát cả đoạn, không chỉ lặp lại ví dụ đầu tiên."}]}'::jsonb,
        'Model answer: Rising housing costs make it very difficult for young adults to live independently. For example, a one-bedroom flat in many capital cities now costs about half of an average salary. As a result, young adults often share flats or stay with their parents until they are thirty, and some of them also move far from the centre to find cheaper rent.',
        'Câu chủ đề phải nói ý chung (nhà ở đắt khiến người trẻ khó sống riêng), sau đó mới đến ví dụ. Đặt câu chủ đề trước, rồi giữ For example cho câu có số liệu.');

    PERFORM pg_temp.wrr_set('PS-WR-TOPIC_SENTENCE-3', 'Ôn viết ngắn: Mở bài và câu chủ đề (3)',
        'Task: Governments should invest more in solar power. Write the first two sentences of a body paragraph that supports this view. The first sentence must be a topic sentence that states the main idea of the paragraph. The second sentence must develop that idea with a reason, not with a new idea.',
        '{"type":"ESSAY","task":"SHORT","format":"PARAGRAPH","minWords":25,"maxWords":70,"checklist":[
            {"code":"TOPIC_SENTENCE","knowledgePointCode":"DEMO_WRITING_TOPIC_SENTENCE","criterion":"Câu 1 là câu chủ đề nêu ý chính của đoạn: chính phủ nên đầu tư thêm vào điện mặt trời."},
            {"code":"DEVELOPMENT","knowledgePointCode":"DEMO_WRITING_TOPIC_SENTENCE","criterion":"Câu 2 giải thích ý chính bằng một lý do, không chuyển sang ý khác."}]}'::jsonb,
        'Model answer: Governments should invest more in solar power because it is becoming one of the cheapest sources of electricity. The cost of solar panels has fallen sharply over the past decade, so a country can now produce more clean energy for the same amount of public money.',
        'Câu 1 nói ý chính của cả đoạn (nên đầu tư thêm vì lý do gì). Câu 2 giải thích lý do đó bằng một thông tin cụ thể, không mở sang ý mới.');

    -- TR_W_OPINION: stating an opinion with a reason and an example (museums, school sport, exercise at work)
    PERFORM pg_temp.wrr_set('PS-WR-OPINION-1', 'Ôn viết ngắn: Nêu quan điểm và lý do (1)',
        'Task: Some people think that museums should be free to enter for everyone. In the introduction of an essay, the writer said: I strongly agree that museums should not charge an entrance fee. Write the conclusion of this essay in two sentences. Restate the same opinion in different words and do not add a new argument or example.',
        '{"type":"ESSAY","task":"SHORT","format":"PARAGRAPH","minWords":25,"maxWords":60,"checklist":[
            {"code":"RESTATE","knowledgePointCode":"TR_W_OPINION","criterion":"Nhắc lại đúng quan điểm đồng ý mạnh mẽ bằng từ ngữ khác với phần mở bài."},
            {"code":"NO_NEW_ARGUMENT","knowledgePointCode":"TR_W_OPINION","criterion":"Không đưa lập luận hoặc ví dụ mới vào kết bài."}]}'::jsonb,
        'Model answer: To sum up, I firmly believe that museums should not charge visitors to enter. For this reason, I strongly support free entry for everyone.',
        'Mở bằng To sum up hoặc In conclusion, rồi đổi từ ngữ (should not charge an entrance fee thành should be free hoặc free entry). Kết bài chỉ nhắc lại quan điểm, không thêm ý mới.');

    PERFORM pg_temp.wrr_set('PS-WR-OPINION-2', 'Ôn viết ngắn: Nêu quan điểm và lý do (2)',
        'Task: Some people believe that physical education should be compulsory in all secondary schools. Write ONE body paragraph of three or four sentences that supports this opinion. Give one clear reason and one specific example.',
        '{"type":"ESSAY","task":"SHORT","format":"PARAGRAPH","minWords":40,"maxWords":100,"checklist":[
            {"code":"REASON","knowledgePointCode":"TR_W_OPINION","criterion":"Có một lý do rõ ràng ủng hộ việc bắt buộc môn thể dục."},
            {"code":"EXAMPLE","knowledgePointCode":"TR_W_OPINION","criterion":"Có một ví dụ cụ thể minh hoạ cho lý do, không nói chung chung."}]}'::jsonb,
        'Model answer: A key reason why schools should make physical education compulsory is that regular exercise improves the health and concentration of teenagers. For example, students who take part in sport for an hour each day tend to sleep better and pay more attention in the lessons that follow. Therefore, daily activity at school supports both their physical health and their academic results.',
        'Câu 1 nêu lý do chính (sức khoẻ, sự tập trung). Câu 2 mở bằng For example và nêu một tình huống cụ thể. Câu 3 nối kết quả về lại quan điểm.');

    PERFORM pg_temp.wrr_set('PS-WR-OPINION-3', 'Ôn viết ngắn: Nêu quan điểm và lý do (3)',
        'Task: The introduction below does not state a clear opinion. Rewrite it so that the writer clearly says how far they agree and gives the main reason. Introduction: Many people now work in jobs that involve a lot of sitting. Some argue that employers should give workers time to exercise during the working day. There are many points of view about this.',
        '{"type":"ESSAY","task":"SHORT","format":"REWRITE","minWords":30,"maxWords":80,"checklist":[
            {"code":"POSITION","knowledgePointCode":"TR_W_OPINION","criterion":"Nêu rõ mức độ đồng ý với việc cho nhân viên thời gian tập thể dục."},
            {"code":"MAIN_REASON","knowledgePointCode":"TR_W_OPINION","criterion":"Nêu lý do chính của quan điểm ngay trong phần mở bài."}]}'::jsonb,
        'Model answer: Many employees spend most of the day sitting at a desk, and some people say that companies should let them exercise during working hours. I strongly agree with this idea, mainly because regular activity makes employees healthier and more productive.',
        'Bỏ câu There are many points of view vì không nói gì về quan điểm của bạn. Thay bằng một câu có mức độ đồng ý (I strongly agree) và lý do chính (mainly because).');

    -- DEMO_READING_W2_OPINION: developing an opinion essay (city cars, advertising to children, zoos)
    PERFORM pg_temp.wrr_set('PS-WR-DEVELOP_OPINION-1', 'Ôn viết ngắn: Triển khai quan điểm (1)',
        'Task: Some people think that private cars should be banned from city centres. To what extent do you agree or disagree? Write a short outline of your essay, in note form or in sentences: (1) your position, (2) the topic sentence, reason and example of Body paragraph 1, (3) the topic sentence, reason and example of Body paragraph 2, (4) your conclusion in one sentence.',
        '{"type":"ESSAY","task":"SHORT","format":"OUTLINE","minWords":40,"maxWords":120,"checklist":[
            {"code":"POSITION","knowledgePointCode":"DEMO_READING_W2_OPINION","criterion":"Nêu rõ mức độ đồng ý với việc cấm xe riêng trong trung tâm thành phố."},
            {"code":"BODY_PLAN","knowledgePointCode":"DEMO_READING_W2_OPINION","criterion":"Mỗi đoạn thân bài có câu chủ đề, một lý do và một ví dụ riêng."},
            {"code":"CONCLUSION","knowledgePointCode":"DEMO_READING_W2_OPINION","criterion":"Kết bài nhắc lại đúng quan điểm đã nêu ở phần đầu, không đổi ý."}]}'::jsonb,
        'Model answer: Position: I largely agree; a ban would make city centres cleaner and safer if public transport is improved at the same time. Body 1 - Topic sentence: A ban on private cars would improve air quality and public health. Reason: traffic is the main source of pollution in busy centres. Example: residents of a street closed to traffic breathe cleaner air and have fewer breathing problems. Body 2 - Topic sentence: However, a ban only works when there are good alternatives. Reason: people still need to reach work and shops. Example: a worker who lives ten kilometres away needs a frequent tram or bus to replace the car. Conclusion: Overall, banning private cars from city centres is justified provided that public transport is improved at the same time.',
        'Viết đủ 4 phần theo thứ tự. Mỗi đoạn thân bài cần đủ ba ý: câu chủ đề, lý do, ví dụ. Quan điểm ở phần đầu và kết bài phải trùng nhau.');

    PERFORM pg_temp.wrr_set('PS-WR-DEVELOP_OPINION-2', 'Ôn viết ngắn: Triển khai quan điểm (2)',
        'Task: Some people think that governments should ban advertising aimed at children. Here is the topic sentence of a body paragraph that agrees with this view: To begin with, advertising aimed at children encourages unhealthy eating habits. Write the rest of the paragraph in two or three sentences: give one reason that explains the topic sentence and one specific example.',
        '{"type":"ESSAY","task":"SHORT","format":"COMPLETE","minWords":30,"maxWords":80,"checklist":[
            {"code":"REASON","knowledgePointCode":"DEMO_READING_W2_OPINION","criterion":"Có một lý do giải thích vì sao quảng cáo khiến trẻ ăn uống không lành mạnh."},
            {"code":"EXAMPLE","knowledgePointCode":"DEMO_READING_W2_OPINION","criterion":"Có một ví dụ cụ thể, không nói chung chung."},
            {"code":"SAME_IDEA","knowledgePointCode":"DEMO_READING_W2_OPINION","criterion":"Các câu tiếp theo bám sát ý của câu chủ đề, không chuyển sang ý khác."}]}'::jsonb,
        'Model answer: Children are easily influenced by what they see on screen, so they often ask their parents to buy the sugary snacks and fast food that they have watched being advertised. For example, a child who sees a cartoon character eating a particular brand of cereal every morning may refuse to eat anything else at breakfast.',
        'Câu đầu giải thích vì sao ý của câu chủ đề đúng (trẻ dễ bị ảnh hưởng). Câu sau mở bằng For example và kể một tình huống cụ thể. Mọi câu phải nói về ăn uống, không sang chủ đề khác.');

    PERFORM pg_temp.wrr_set('PS-WR-DEVELOP_OPINION-3', 'Ôn viết ngắn: Triển khai quan điểm (3)',
        'Task: A student plans an essay on this statement: Zoos should be closed. The student takes the position I agree. Body 1 - Topic sentence: Animals in zoos suffer. Reason: their cages are too small. Example: a tiger that walks to and fro in a small cage is under stress. Body 2 - Topic sentence: Zoos help to protect endangered species. Reason: they breed rare animals. Example: a rare bird is bred in a zoo. The plan for Body 2 contradicts the position. Rewrite Body 2 so that it supports the position that zoos should be closed, with a topic sentence, a reason and an example.',
        '{"type":"ESSAY","task":"SHORT","format":"CORRECT","minWords":30,"maxWords":90,"checklist":[
            {"code":"SUPPORTS_POSITION","knowledgePointCode":"DEMO_READING_W2_OPINION","criterion":"Đoạn thân bài 2 ủng hộ quan điểm đóng cửa sở thú, không mâu thuẫn với phần mở bài."},
            {"code":"STRUCTURE","knowledgePointCode":"DEMO_READING_W2_OPINION","criterion":"Có đủ câu chủ đề, lý do và ví dụ cụ thể."}]}'::jsonb,
        'Model answer: Body 2 - Topic sentence: Zoos are also unnecessary because there are better ways to protect wildlife. Reason: protecting natural habitats saves species without keeping animals in captivity. Example: a nature reserve in which tigers live freely can protect far more animals than a zoo can house.',
        'Mọi đoạn thân bài phải ủng hộ quan điểm đã chọn. Đổi ý của Body 2 thành một lý do khác cho việc đóng cửa sở thú, rồi giữ đủ ba phần: câu chủ đề, lý do, ví dụ.');

    -- DEMO_READING_W1_CHART: the overview (internet access, electricity, rainfall)
    PERFORM pg_temp.wrr_set('PS-WR-OVERVIEW-1', 'Ôn viết ngắn: Overview biểu đồ (1)',
        'Task: The table shows the percentage of households with internet access in four regions in 2005 and 2020. North: 30 and 85. South: 18 and 70. East: 25 and 78. West: 40 and 90. Write an overview of two sentences that describes the main trend and one main contrast. Do not give detailed figures.',
        '{"type":"ESSAY","task":"SHORT","format":"PARAGRAPH","minWords":25,"maxWords":60,"chartFacts":"Percentage of households with internet access, 2005 and 2020. North: 30 to 85. South: 18 to 70. East: 25 to 78. West: 40 to 90. Key features: access rose in every region by between 50 and 55 percentage points; the West had the highest share in both years; the South had the lowest share in both years.","checklist":[
            {"code":"MAIN_TREND","knowledgePointCode":"DEMO_READING_W1_CHART","criterion":"Overview nêu xu hướng chung: tỉ lệ hộ có internet tăng ở cả bốn khu vực."},
            {"code":"CONTRAST","knowledgePointCode":"DEMO_READING_W1_CHART","criterion":"Overview nêu một điểm so sánh nổi bật: West cao nhất và South thấp nhất ở cả hai năm."},
            {"code":"NO_DETAIL","knowledgePointCode":"DEMO_READING_W1_CHART","criterion":"Overview không đưa số liệu chi tiết."}]}'::jsonb,
        'Model answer: Overall, internet access became far more common in all four regions between 2005 and 2020. The West had the highest proportion of connected households in both years, while the South had the lowest.',
        'Overview chỉ 2 câu, không có số liệu: câu 1 nêu xu hướng chung (tăng ở mọi khu vực), câu 2 nêu điểm khác biệt nổi bật (West cao nhất, South thấp nhất). Mở đầu bằng Overall.');

    PERFORM pg_temp.wrr_set('PS-WR-OVERVIEW-2', 'Ôn viết ngắn: Overview biểu đồ (2)',
        'Task: The chart shows the percentage of the electricity produced in one country that came from four sources in 1990 and 2020. Coal: 60 and 25. Gas: 25 and 35. Renewables: 5 and 30. Nuclear: 10 and 10. A student wrote this overview: In 1990, coal produced 60% of electricity and in 2020 it produced 25%. Renewables rose from 5% to 30%. I think this change is good for the environment. Rewrite it as a correct overview of two sentences, with no detailed figures and no personal opinion.',
        '{"type":"ESSAY","task":"SHORT","format":"CORRECT","minWords":25,"maxWords":60,"chartFacts":"Share of electricity by source in percent, 1990 and 2020. Coal: 60 to 25. Gas: 25 to 35. Renewables: 5 to 30. Nuclear: 10 to 10. Key features: coal fell from the main source to a smaller one; renewables rose six times and gas also rose; nuclear stayed the same.","checklist":[
            {"code":"NO_OPINION","knowledgePointCode":"DEMO_READING_W1_CHART","criterion":"Overview không có ý kiến cá nhân như I think hoặc good for the environment."},
            {"code":"NO_DETAIL","knowledgePointCode":"DEMO_READING_W1_CHART","criterion":"Overview không đưa số liệu chi tiết."},
            {"code":"MAIN_TRENDS","knowledgePointCode":"DEMO_READING_W1_CHART","criterion":"Nêu đúng xu hướng chính: than giảm mạnh, năng lượng tái tạo và khí đốt tăng, hạt nhân giữ nguyên."}]}'::jsonb,
        'Model answer: Overall, the share of electricity from coal fell sharply between 1990 and 2020, while renewable energy and gas became much more important. Nuclear power was the only source that stayed the same.',
        'Bỏ ý kiến cá nhân và các con số, chỉ giữ xu hướng: than giảm, tái tạo và khí đốt tăng, hạt nhân không đổi. Mở đầu bằng Overall.');

    PERFORM pg_temp.wrr_set('PS-WR-OVERVIEW-3', 'Ôn viết ngắn: Overview biểu đồ (3)',
        'Task: The graph shows the average rainfall, in millimetres, in two cities in January, April, July and October. City A: 80, 60, 20 and 70. City B: 30, 50, 90 and 40. Write an overview of two sentences that describes the main pattern of each city and the main contrast between them. Do not give detailed figures.',
        '{"type":"ESSAY","task":"SHORT","format":"PARAGRAPH","minWords":25,"maxWords":60,"chartFacts":"Average monthly rainfall in millimetres in January, April, July and October. City A: 80, 60, 20, 70. City B: 30, 50, 90, 40. Key features: the two cities have opposite patterns; City A is wettest in January (80) and driest in July (20); City B is wettest in July (90) and driest in January (30).","checklist":[
            {"code":"MAIN_PATTERN","knowledgePointCode":"DEMO_READING_W1_CHART","criterion":"Overview nêu mô hình chung của từng thành phố: A mưa nhiều nhất vào tháng 1 và ít nhất vào tháng 7, B ngược lại."},
            {"code":"COMPARISON","knowledgePointCode":"DEMO_READING_W1_CHART","criterion":"Overview nêu điểm đối lập chính giữa hai thành phố."},
            {"code":"NO_DETAIL","knowledgePointCode":"DEMO_READING_W1_CHART","criterion":"Overview không đưa số liệu chi tiết."}]}'::jsonb,
        'Model answer: Overall, the two cities have opposite rainfall patterns. City A is wettest in January and driest in July, whereas City B receives most of its rain in July and the least in January.',
        'Câu 1 nêu điểm chung nhất (hai thành phố có mô hình ngược nhau). Câu 2 nói tháng nhiều mưa nhất và ít mưa nhất của từng thành phố, không dùng số liệu.');

    -- DEMO_WRITING_TREND_LANGUAGE: trend verbs, by and to, degree (tourism, bikes, rent)
    PERFORM pg_temp.wrr_set('PS-WR-TREND-1', 'Ôn viết ngắn: Từ chỉ xu hướng (1)',
        'Task: The graph shows the number of tourists visiting an island, in thousands, between 2000 and 2020: 2000: 50; 2005: 80; 2010: 120; 2015: 120; 2020: 60. Write two sentences: one for the period 2000 to 2010 and one for 2010 to 2020. Use a different trend verb or noun in each sentence, use by and to correctly, and include the figures.',
        '{"type":"ESSAY","task":"SHORT","format":"PARAGRAPH","minWords":30,"maxWords":70,"chartFacts":"Visitors to an island in thousands: 2000: 50; 2005: 80; 2010: 120; 2015: 120; 2020: 60. Key features: a steady rise to 120 thousand by 2010; no change from 2010 to 2015; a fall to half that level, 60 thousand, by 2020.","checklist":[
            {"code":"VERBS","knowledgePointCode":"DEMO_WRITING_TREND_LANGUAGE","criterion":"Dùng động từ hoặc danh từ chỉ xu hướng đúng chiều (climbed, remained stable, fell) và không lặp một từ."},
            {"code":"PREPOSITIONS","knowledgePointCode":"DEMO_WRITING_TREND_LANGUAGE","criterion":"Dùng by cho mức thay đổi và to hoặc at cho mức đạt tới đúng chỗ."},
            {"code":"FIGURES","knowledgePointCode":"DEMO_WRITING_TREND_LANGUAGE","criterion":"Số liệu và mốc thời gian nêu đúng theo dữ liệu."}]}'::jsonb,
        'Model answer: Between 2000 and 2010, the number of tourists climbed steadily from 50 thousand to 120 thousand, an increase of 70 thousand. After remaining stable at 120 thousand until 2015, the figure fell by half to 60 thousand in 2020.',
        'Câu 1 cho 2000-2010 (tăng đều từ 50 lên 120). Câu 2 cho 2010-2020 (giữ nguyên rồi giảm một nửa). Nhớ: rise by là mức thay đổi, rise to là mức đạt tới, remain stable at là mức giữ nguyên.');

    PERFORM pg_temp.wrr_set('PS-WR-TREND-2', 'Ôn viết ngắn: Từ chỉ xu hướng (2)',
        'Task: The table shows sales of electric bikes, in thousands: 2016: 20; 2018: 35; 2020: 35; 2022: 70. Each sentence below has a mistake with a trend word or a preposition. Rewrite the three sentences correctly. 1) Sales of electric bikes rose with 15 thousand between 2016 and 2018. 2) Between 2018 and 2020, sales remained stable on 35 thousand. 3) Sales then doubled by 70 thousand in 2022.',
        '{"type":"ESSAY","task":"SHORT","format":"CORRECT","minWords":25,"maxWords":70,"chartFacts":"Sales of electric bikes in thousands: 2016: 20; 2018: 35; 2020: 35; 2022: 70. Key features: sales rose by 15 thousand between 2016 and 2018; they stayed stable at 35 thousand until 2020; they doubled to 70 thousand by 2022.","checklist":[
            {"code":"BY_AMOUNT","knowledgePointCode":"DEMO_WRITING_TREND_LANGUAGE","criterion":"Câu 1 dùng rose by 15 thousand để chỉ mức tăng."},
            {"code":"AT_LEVEL","knowledgePointCode":"DEMO_WRITING_TREND_LANGUAGE","criterion":"Câu 2 dùng remained stable at 35 thousand để chỉ mức giữ nguyên."},
            {"code":"TO_LEVEL","knowledgePointCode":"DEMO_WRITING_TREND_LANGUAGE","criterion":"Câu 3 dùng doubled to 70 thousand (hoặc reached 70 thousand) để chỉ mức đạt tới."}]}'::jsonb,
        'Model answer: 1) Sales of electric bikes rose by 15 thousand between 2016 and 2018. 2) Between 2018 and 2020, sales remained stable at 35 thousand. 3) Sales then doubled to 70 thousand in 2022.',
        'Hỏi từng chỗ: số đứng sau giới từ là mức thay đổi (by), mức giữ nguyên (at) hay mức đạt tới (to)?');

    PERFORM pg_temp.wrr_set('PS-WR-TREND-3', 'Ôn viết ngắn: Từ chỉ xu hướng (3)',
        'Task: The table shows the average monthly rent in one city, in dollars: 2012: 600; 2016: 750; 2020: 900; 2024: 1,200. The draft below repeats the same verb. Draft: Rent increased from 600 dollars in 2012 to 750 dollars in 2016. Rent increased from 750 dollars to 900 dollars in 2020. Rent increased from 900 dollars to 1,200 dollars in 2024. Rewrite it in two or three sentences with at least three different words for the increase, add adverbs or adjectives that show the degree of change, and keep the figures correct.',
        '{"type":"ESSAY","task":"SHORT","format":"REWRITE","minWords":35,"maxWords":80,"chartFacts":"Average monthly rent in dollars: 2012: 600; 2016: 750; 2020: 900; 2024: 1,200. Key features: rent rose in every period; the rises were 150, 150 and 300 dollars; the last rise was the largest and the 2024 figure was double the 2012 figure.","checklist":[
            {"code":"VARIETY","knowledgePointCode":"DEMO_WRITING_TREND_LANGUAGE","criterion":"Dùng ít nhất ba từ khác nhau cho sự tăng (climbed, rose, jumped, grew) thay vì lặp increased."},
            {"code":"DEGREE","knowledgePointCode":"DEMO_WRITING_TREND_LANGUAGE","criterion":"Dùng trạng từ hoặc tính từ chỉ mức độ phù hợp (gradually, steadily, dramatic)."},
            {"code":"FIGURES","knowledgePointCode":"DEMO_WRITING_TREND_LANGUAGE","criterion":"Số liệu và mốc thời gian vẫn đúng theo bảng."}]}'::jsonb,
        'Model answer: Average rent climbed gradually from 600 dollars in 2012 to 750 dollars in 2016, and then rose steadily to 900 dollars by 2020. The most dramatic growth came in the final period, when rent jumped by 300 dollars to 1,200 dollars in 2024.',
        'Hai mức tăng đầu bằng nhau (150), mức tăng cuối lớn nhất (300): dùng trạng từ nhẹ (gradually, steadily) cho hai giai đoạn đầu và từ mạnh (jumped, dramatic) cho giai đoạn cuối.');

    -- G60_PERFECT_TENSES: present perfect, past perfect and future perfect with data (phones, park, electric cars)
    PERFORM pg_temp.wrr_set('PS-WR-PERFECT-1', 'Ôn viết ngắn: Thì hoàn thành (1)',
        'Task: The graph shows the number of mobile phone subscriptions per 100 people in one country: 2000: 15; 2005: 50; 2010: 95; 2020: 120. Write two or three sentences about the change up to 2020. Use at least one present perfect with since or over and at least one past perfect with a past year (By 2005 ...), and give the figures.',
        '{"type":"ESSAY","task":"SHORT","format":"PARAGRAPH","minWords":30,"maxWords":70,"chartFacts":"Mobile phone subscriptions per 100 people: 2000: 15; 2005: 50; 2010: 95; 2020: 120. Key features: the figure rose in every period; it passed 100 subscriptions per 100 people by 2020; the fastest rise in a five-year period was between 2005 and 2010 (up 45).","checklist":[
            {"code":"PRESENT_PERFECT","knowledgePointCode":"G60_PERFECT_TENSES","criterion":"Có thì hiện tại hoàn thành đúng với since hoặc over (has risen since 2000)."},
            {"code":"PAST_PERFECT","knowledgePointCode":"G60_PERFECT_TENSES","criterion":"Có thì quá khứ hoàn thành đúng với mốc quá khứ có By (By 2005 it had reached ...)."},
            {"code":"FIGURES","knowledgePointCode":"G60_PERFECT_TENSES","criterion":"Số liệu và mốc thời gian nêu đúng theo dữ liệu."}]}'::jsonb,
        'Model answer: The number of mobile phone subscriptions per 100 people has risen dramatically since 2000, when it stood at only 15. By 2005 it had reached 50, and by 2010 it had climbed to 95. By 2020 the figure had exceeded 100, standing at 120.',
        'Câu 1 dùng has risen với since 2000. Các câu sau dùng had reached, had climbed với By cộng một năm trong quá khứ. Đừng dùng hiện tại hoàn thành với năm cụ thể như in 2005.');

    PERFORM pg_temp.wrr_set('PS-WR-PERFECT-2', 'Ôn viết ngắn: Thì hoàn thành (2)',
        'Task: The table shows the number of visitors to a national park, in thousands: 2010: 200; 2015: 260; 2020: 310. Each sentence below uses a wrong tense. Rewrite the three sentences correctly. 1) The number of visitors increased since 2010. 2) By 2015, it reached 260 thousand. 3) In 2020, visitors have reached 310 thousand.',
        '{"type":"ESSAY","task":"SHORT","format":"CORRECT","minWords":25,"maxWords":60,"chartFacts":"Visitors to a national park in thousands: 2010: 200; 2015: 260; 2020: 310. Key features: visitor numbers rose in both periods; the rise was 60 thousand between 2010 and 2015 and 50 thousand between 2015 and 2020.","checklist":[
            {"code":"SINCE","knowledgePointCode":"G60_PERFECT_TENSES","criterion":"Câu 1 dùng hiện tại hoàn thành với since: has increased since 2010."},
            {"code":"BY_PAST","knowledgePointCode":"G60_PERFECT_TENSES","criterion":"Câu 2 dùng quá khứ hoàn thành với By và một năm quá khứ: had reached."},
            {"code":"SPECIFIC_YEAR","knowledgePointCode":"G60_PERFECT_TENSES","criterion":"Câu 3 dùng quá khứ đơn với In 2020, không dùng hiện tại hoàn thành với một năm cụ thể."}]}'::jsonb,
        'Model answer: 1) The number of visitors has increased since 2010. 2) By 2015, it had reached 260 thousand. 3) In 2020, visitors reached 310 thousand.',
        'Since nối quá khứ với hiện tại nên cần hiện tại hoàn thành. By cộng năm quá khứ cần quá khứ hoàn thành. In cộng một năm cụ thể (đã kết thúc) cần quá khứ đơn.');

    PERFORM pg_temp.wrr_set('PS-WR-PERFECT-3', 'Ôn viết ngắn: Thì hoàn thành (3)',
        'Task: The table shows the number of electric cars on the roads of one country, in millions: 2022 (actual): 2; 2026 (forecast): 5; 2030 (forecast): 10. Complete each sentence by writing the full sentence with the verb in brackets in the correct perfect tense. 1) By 2026, the number of electric cars (reach) 5 million. 2) Since 2022, the number of electric cars (grow) steadily. 3) By 2030, the number of electric cars (double) to 10 million.',
        '{"type":"ESSAY","task":"SHORT","format":"COMPLETE","minWords":25,"maxWords":70,"chartFacts":"Electric cars on the roads of one country in millions: 2022 (actual): 2; 2026 (forecast): 5; 2030 (forecast): 10. Key features: the number is forecast to rise at each stage; 5 million by 2026; 10 million by 2030, which is double the 2026 forecast and five times the 2022 figure.","checklist":[
            {"code":"FUTURE_PERFECT","knowledgePointCode":"G60_PERFECT_TENSES","criterion":"Câu 1 và câu 3 dùng tương lai hoàn thành: will have reached, will have doubled."},
            {"code":"PRESENT_PERFECT","knowledgePointCode":"G60_PERFECT_TENSES","criterion":"Câu 2 dùng hiện tại hoàn thành với since: has grown."}]}'::jsonb,
        'Model answer: 1) By 2026, the number of electric cars will have reached 5 million. 2) Since 2022, the number of electric cars has grown steadily. 3) By 2030, the number of electric cars will have doubled to 10 million.',
        'By cộng một năm trong tương lai cần will have cộng quá khứ phân từ. Since cộng một năm đã qua và còn kéo dài đến nay cần has hoặc have cộng quá khứ phân từ.');

    -- W60_T1_KEY_FEATURES: choosing and grouping key features (commuting, sleep, travel to school)
    PERFORM pg_temp.wrr_set('PS-WR-KEY_FEATURES-1', 'Ôn viết ngắn: Chọn đặc điểm chính (1)',
        'Task: The table shows the average time, in minutes, that workers spent travelling to work each day in four cities in 2000 and 2020. City A: 40 and 52. City B: 55 and 48. City C: 30 and 45. City D: 62 and 66. Write one paragraph of 40 to 80 words that reports TWO key features only. Compare figures; do not list every number.',
        '{"type":"ESSAY","task":"SHORT","format":"PARAGRAPH","minWords":40,"maxWords":90,"chartFacts":"Average daily commuting time in minutes, 2000 and 2020. City A: 40 to 52. City B: 55 to 48. City C: 30 to 45. City D: 62 to 66. Key features: commuting time rose in A, C and D and fell only in B; City C had the biggest rise (15 minutes); City D had the longest commute in both years.","checklist":[
            {"code":"FEATURE_CHANGE","knowledgePointCode":"W60_T1_KEY_FEATURES","criterion":"Nêu đặc điểm nổi bật về mức thay đổi: thành phố C tăng nhiều nhất, thêm 15 phút."},
            {"code":"FEATURE_LONGEST","knowledgePointCode":"W60_T1_KEY_FEATURES","criterion":"Nêu đặc điểm về mức cao nhất: thành phố D có thời gian đi lại dài nhất ở cả hai năm."},
            {"code":"SELECTIVE","knowledgePointCode":"W60_T1_KEY_FEATURES","criterion":"Chỉ báo cáo hai đặc điểm chính, không liệt kê cả bốn thành phố ở cả hai năm."}]}'::jsonb,
        'Model answer: The most noticeable change was in City C, where the average journey grew by 15 minutes, from 30 to 45, the largest increase of the four cities. City D had the longest journeys in both years, at 62 minutes and then 66 minutes.',
        'Chọn đúng 2 đặc điểm: (1) thành phố thay đổi nhiều nhất, (2) thành phố cao nhất ở cả hai năm. Mỗi đặc điểm một câu có so sánh và số liệu; bỏ bớt thành phố A và B.');

    PERFORM pg_temp.wrr_set('PS-WR-KEY_FEATURES-2', 'Ôn viết ngắn: Chọn đặc điểm chính (2)',
        'Task: The table shows the average number of hours of sleep per night by age group: 6 to 12 years: 10; 13 to 17: 8; 18 to 25: 7.5; 26 to 40: 7; 41 to 64: 6.5; 65 and over: 7. Write a short plan for a Task 1 answer in note form or in sentences: (1) the key features you would put in the overview, (2) how you would group the data into two body paragraphs. Do not copy the whole table.',
        '{"type":"ESSAY","task":"SHORT","format":"OUTLINE","minWords":30,"maxWords":100,"chartFacts":"Average hours of sleep per night by age group: 6 to 12 years: 10; 13 to 17: 8; 18 to 25: 7.5; 26 to 40: 7; 41 to 64: 6.5; 65 and over: 7. Key features: sleep time falls with each older group until the 41 to 64 group; children aged 6 to 12 sleep longest (10 hours) and people aged 41 to 64 sleep least (6.5 hours); the over-65s sleep slightly more than the 41 to 64 group.","checklist":[
            {"code":"OVERVIEW_FEATURES","knowledgePointCode":"W60_T1_KEY_FEATURES","criterion":"Overview nêu đặc điểm chính: nhóm 6 đến 12 tuổi ngủ nhiều nhất, nhóm 41 đến 64 tuổi ngủ ít nhất, thời gian ngủ giảm dần theo tuổi."},
            {"code":"GROUPING","knowledgePointCode":"W60_T1_KEY_FEATURES","criterion":"Chia số liệu thành hai nhóm hợp lý, ví dụ nhóm trẻ và nhóm trưởng thành, mỗi nhóm một đoạn."},
            {"code":"SELECTIVE","knowledgePointCode":"W60_T1_KEY_FEATURES","criterion":"Không chép lại toàn bộ bảng số liệu."}]}'::jsonb,
        'Model answer: Overview: sleep time falls as age increases until middle age; children aged 6 to 12 sleep longest (10 hours) and people aged 41 to 64 sleep least (6.5 hours). Paragraph 1: the younger groups, aged 6 to 12 (10 hours), 13 to 17 (8 hours) and 18 to 25 (7.5 hours). Paragraph 2: the adult groups, aged 26 to 40 (7 hours), 41 to 64 (6.5 hours) and over 65 (7 hours, a slight rise).',
        'Overview chọn đặc điểm: cao nhất, thấp nhất và xu hướng chung. Số liệu nên chia thành hai nhóm gần nhau để so sánh, không kể lần lượt từng dòng của bảng.');

    PERFORM pg_temp.wrr_set('PS-WR-KEY_FEATURES-3', 'Ôn viết ngắn: Chọn đặc điểm chính (3)',
        'Task: The table shows the percentage of students travelling to school by four methods in 1995 and 2020. Walk: 45 and 30. Bus: 25 and 20. Car: 20 and 45. Cycle: 10 and 5. A student wrote this paragraph: In 1995, 45% walked, 25% took the bus, 20% went by car and 10% cycled. In 2020, 30% walked, 20% took the bus, 45% went by car and 5% cycled. Rewrite it so that it reports only the most important features and compares figures instead of listing them.',
        '{"type":"ESSAY","task":"SHORT","format":"REWRITE","minWords":35,"maxWords":90,"chartFacts":"Percentage of students travelling to school by each method, 1995 and 2020. Walk: 45 to 30. Bus: 25 to 20. Car: 20 to 45. Cycle: 10 to 5. Key features: car use more than doubled and became the most common method in 2020; walking was the most common method in 1995; all the other methods fell.","checklist":[
            {"code":"SELECTIVE","knowledgePointCode":"W60_T1_KEY_FEATURES","criterion":"Chỉ nêu các đặc điểm quan trọng nhất, không liệt kê lần lượt cả tám con số."},
            {"code":"FEATURE","knowledgePointCode":"W60_T1_KEY_FEATURES","criterion":"Nêu đặc điểm nổi bật: đi ô tô tăng hơn gấp đôi và trở thành phương tiện phổ biến nhất năm 2020."},
            {"code":"COMPARE","knowledgePointCode":"W60_T1_KEY_FEATURES","criterion":"So sánh số liệu giữa các phương tiện hoặc giữa hai năm, không chỉ kể ra."}]}'::jsonb,
        'Model answer: The most striking change was the rise in car use, which more than doubled from 20% to 45% and overtook walking as the most common way of getting to school. By contrast, all the other methods became less popular, with walking falling from 45% to 30% and cycling halving to just 5%.',
        'Tìm điều thay đổi lớn nhất (ô tô tăng hơn gấp đôi) rồi đối lập với phần còn lại (các phương tiện khác đều giảm). Dùng so sánh như more than doubled, overtook, by contrast thay vì kể từng con số.');

    -- DEMO_WRITING_LINKING: linking words by function (healthcare, farming, banking)
    PERFORM pg_temp.wrr_set('PS-WR-LINKING-1', 'Ôn viết ngắn: Từ nối (1)',
        'Task: Some linking words in this paragraph are wrong. Rewrite the whole paragraph and correct them; you may change the punctuation. Paragraph: Online doctor consultations save patients travel time. Therefore, they cannot replace face-to-face visits for serious conditions. Doctors can see more patients in a day; because, waiting lists become shorter. Even so, some elderly people find the technology difficult to use.',
        '{"type":"ESSAY","task":"SHORT","format":"CORRECT","minWords":35,"maxWords":90,"checklist":[
            {"code":"CONTRAST","knowledgePointCode":"DEMO_WRITING_LINKING","criterion":"Thay Therefore bằng từ nối đối lập (However, Nevertheless) vì hai ý trái chiều."},
            {"code":"RESULT","knowledgePointCode":"DEMO_WRITING_LINKING","criterion":"Thay because bằng từ nối kết quả (as a result, consequently) vì danh sách chờ ngắn hơn là kết quả."},
            {"code":"PUNCTUATION","knowledgePointCode":"DEMO_WRITING_LINKING","criterion":"Dấu câu quanh từ nối đúng: dấu chấm hoặc chấm phẩy trước từ nối, dấu phẩy sau từ nối."}]}'::jsonb,
        'Model answer: Online doctor consultations save patients travel time. However, they cannot replace face-to-face visits for serious conditions. Doctors can see more patients in a day; as a result, waiting lists become shorter. Even so, some elderly people find the technology difficult to use.',
        'Hỏi từng chỗ: hai ý trái chiều (đối lập) hay cái sau là kết quả của cái trước? Because chỉ nối lý do trong cùng một câu, không đứng sau chấm phẩy với dấu phẩy.');

    PERFORM pg_temp.wrr_set('PS-WR-LINKING-2', 'Ôn viết ngắn: Từ nối (2)',
        'Task: Complete each sentence with a suitable linking word or phrase and write the full sentences. 1) Farm machines are expensive to buy. ___, many small farmers cannot afford them. 2) Larger farms produce more food ___ they use modern equipment. 3) Machines save time. ___, they can reduce the number of jobs in rural areas.',
        '{"type":"ESSAY","task":"SHORT","format":"COMPLETE","minWords":25,"maxWords":70,"checklist":[
            {"code":"RESULT","knowledgePointCode":"DEMO_WRITING_LINKING","criterion":"Chỗ trống 1 dùng từ nối chỉ kết quả (As a result, Therefore, Consequently)."},
            {"code":"CAUSE","knowledgePointCode":"DEMO_WRITING_LINKING","criterion":"Chỗ trống 2 dùng từ nối chỉ nguyên nhân (because, since, as)."},
            {"code":"CONTRAST","knowledgePointCode":"DEMO_WRITING_LINKING","criterion":"Chỗ trống 3 dùng từ nối đối lập (However, On the other hand)."}]}'::jsonb,
        'Model answer: 1) Farm machines are expensive to buy. As a result, many small farmers cannot afford them. 2) Larger farms produce more food because they use modern equipment. 3) Machines save time. However, they can reduce the number of jobs in rural areas.',
        'Xác định quan hệ giữa hai ý: ý sau là kết quả (chỗ 1), nguyên nhân (chỗ 2) hay đối lập (chỗ 3). Từ nối đầu câu có dấu phẩy ngay sau nó.');

    PERFORM pg_temp.wrr_set('PS-WR-LINKING-3', 'Ôn viết ngắn: Từ nối (3)',
        'Task: Write a short paragraph of three or four sentences about the advantages of online banking. Use at least one linking word of contrast, one of reason or result and one of addition, each in the right place, and do not use more than five linking words in all.',
        '{"type":"ESSAY","task":"SHORT","format":"PARAGRAPH","minWords":40,"maxWords":100,"checklist":[
            {"code":"FUNCTIONS","knowledgePointCode":"DEMO_WRITING_LINKING","criterion":"Dùng đủ ba chức năng nối đúng chỗ: đối lập, nguyên nhân hoặc kết quả và bổ sung."},
            {"code":"PUNCTUATION","knowledgePointCode":"DEMO_WRITING_LINKING","criterion":"Dấu câu quanh từ nối đúng."},
            {"code":"NOT_OVERUSED","knowledgePointCode":"DEMO_WRITING_LINKING","criterion":"Không dùng quá năm từ nối, các câu vẫn đọc tự nhiên."}]}'::jsonb,
        'Model answer: Online banking is convenient because customers can check their accounts at any time of day. In addition, transfers are completed within seconds, so people no longer need to queue in a branch. However, some customers worry about online fraud. Consequently, banks encourage them to use strong passwords.',
        'Chọn mỗi chức năng một từ: In addition (bổ sung), because hoặc so (nguyên nhân, kết quả), However (đối lập). Đếm lại để không quá năm từ nối.');

    -- W60_PARAGRAPH_COHESION: reference words and synonyms (teenagers, plastic bags, charity work)
    PERFORM pg_temp.wrr_set('PS-WR-COHESION-1', 'Ôn viết ngắn: Liên kết trong đoạn (1)',
        'Task: Rewrite these four sentences as one short, cohesive paragraph. Use reference words (they, them, this, such) instead of repeating the same noun phrase, and you may combine sentences. Sentences: Teenagers need more sleep than adults. Teenagers often go to bed late. Late bedtimes make teenagers tired at school. Tiredness reduces the concentration of teenagers in lessons.',
        '{"type":"ESSAY","task":"SHORT","format":"REWRITE","minWords":25,"maxWords":80,"checklist":[
            {"code":"PRONOUN","knowledgePointCode":"W60_PARAGRAPH_COHESION","criterion":"Dùng they, them hoặc their để tránh lặp lại teenagers."},
            {"code":"THIS_SUCH","knowledgePointCode":"W60_PARAGRAPH_COHESION","criterion":"Dùng this, such hoặc these để tham chiếu về ý đã nêu (late bedtimes, tiredness)."},
            {"code":"CLEAR_REFERENCE","knowledgePointCode":"W60_PARAGRAPH_COHESION","criterion":"Mỗi từ tham chiếu chỉ rõ vào một ý hoặc danh từ đã nêu, không mơ hồ."}]}'::jsonb,
        'Model answer: Teenagers need more sleep than adults, but they often go to bed late. This habit makes them tired at school, and such tiredness reduces their concentration in lessons.',
        'Thay teenagers thứ hai bằng they, thay Late bedtimes bằng This habit, thay tiredness thứ hai bằng such tiredness. Chắc chắn người đọc biết this chỉ vào cái gì.');

    PERFORM pg_temp.wrr_set('PS-WR-COHESION-2', 'Ôn viết ngắn: Liên kết trong đoạn (2)',
        'Task: Some reference words in this paragraph are unclear. Rewrite the whole paragraph so that every reference is clear; you may repeat a noun or change a sentence. Paragraph: Governments have introduced charges for plastic bags, and shops now sell paper bags too. They have reduced the use of plastic by a large amount. This is good for wildlife. It can kill sea animals when it enters the sea. They are now looking at other kinds of packaging.',
        '{"type":"ESSAY","task":"SHORT","format":"CORRECT","minWords":35,"maxWords":90,"checklist":[
            {"code":"CLEAR_THEY","knowledgePointCode":"W60_PARAGRAPH_COHESION","criterion":"Hai chỗ They (câu 2 và câu 5) đều chỉ rõ đối tượng: charges hoặc governments."},
            {"code":"CLEAR_THIS","knowledgePointCode":"W60_PARAGRAPH_COHESION","criterion":"Thay This ở câu 3 bằng cụm rõ nghĩa, ví dụ This reduction."},
            {"code":"CLEAR_IT","knowledgePointCode":"W60_PARAGRAPH_COHESION","criterion":"Làm rõ It ở câu 4 là plastic."}]}'::jsonb,
        'Model answer: Governments have introduced charges for plastic bags, and shops now sell paper bags too. These charges have greatly reduced the use of plastic. This reduction is good for wildlife, because plastic can kill sea animals when it enters the sea. Governments are now looking at other kinds of packaging.',
        'Với mỗi từ they, this, it hỏi: nó thay cho danh từ nào? Nếu có hai danh từ có thể đúng thì nhắc lại danh từ hoặc dùng cụm như These charges, This reduction.');

    PERFORM pg_temp.wrr_set('PS-WR-COHESION-3', 'Ôn viết ngắn: Liên kết trong đoạn (3)',
        'Task: Write one paragraph of three or four sentences about why people give their time to charities without being paid. Do not use the word volunteer more than twice. Use reference words (they, this, these) and synonyms so that you do not repeat the same words, and make sure every reference word clearly points to something you have already mentioned.',
        '{"type":"ESSAY","task":"SHORT","format":"PARAGRAPH","minWords":40,"maxWords":100,"checklist":[
            {"code":"REFERENCE_WORDS","knowledgePointCode":"W60_PARAGRAPH_COHESION","criterion":"Dùng đại từ hoặc this, these, such để tham chiếu về ý đã nêu."},
            {"code":"NO_REPETITION","knowledgePointCode":"W60_PARAGRAPH_COHESION","criterion":"Không lặp lại cùng một từ khoá nhiều lần mà dùng từ đồng nghĩa."},
            {"code":"CLEAR_REFERENCE","knowledgePointCode":"W60_PARAGRAPH_COHESION","criterion":"Mỗi từ tham chiếu chỉ rõ vào một ý hoặc danh từ đã nêu."}]}'::jsonb,
        'Model answer: Many people give their time to charities because they want to help others. This desire is often strengthened by a personal experience, such as having received help from a charity in the past. In addition, working alongside other helpers gives them new skills and friendships. These benefits explain why unpaid work remains popular.',
        'Thay volunteer bằng các cách nói khác (give their time, helpers, unpaid work). Dùng This desire, These benefits để nối câu sau với ý của câu trước.');
END $seed$;

-- The recap of a point shows its lesson summary and, when the lesson has none, the point description. Every one of the
-- nine points has a lesson summary; a description that is empty or written only in English gets a short Vietnamese
-- recap with one correct and one wrong example. A description that already has Vietnamese text is kept.
UPDATE knowledge_points kp
SET description = recap.text, updated_at = CURRENT_TIMESTAMP
FROM (VALUES
    ('DEMO_WRITING_TOPIC_SENTENCE', 'Mở bài gồm hai việc: diễn đạt lại đề bằng từ ngữ và cấu trúc khác, rồi nêu rõ quan điểm. Mỗi đoạn thân bài mở bằng một câu chủ đề nói ý chính của cả đoạn, các câu sau chỉ phát triển ý đó. Đúng: Some argue that formal education ought to begin sooner. Sai: chép nguyên văn câu hỏi của đề.'),
    ('TR_W_OPINION', 'Bài nêu quan điểm cần ba phần nhất quán: mở bài nói rõ mức độ đồng ý, mỗi đoạn thân bài có một lý do và một ví dụ, kết bài nhắc lại quan điểm bằng từ khác. Đúng: I strongly agree that cities should plant more trees, mainly because they reduce heat. Sai: mở bài chỉ giới thiệu chủ đề mà không nêu quan điểm.'),
    ('DEMO_READING_W2_OPINION', 'Khi triển khai bài luận quan điểm, mỗi đoạn thân bài mở bằng câu chủ đề, rồi đưa lý do và ví dụ chứng minh cho quan điểm đã nêu. Quan điểm ở mở bài và kết bài phải giống nhau. Đúng: I partly agree that university should be free, và các đoạn thân bài bám theo quan điểm này. Sai: đổi quan điểm ở kết bài.'),
    ('DEMO_READING_W1_CHART', 'Overview nêu đặc điểm nổi bật nhất của biểu đồ hoặc bảng, thường là xu hướng chung và một điểm so sánh chính, không đưa số liệu chi tiết và không đưa ý kiến cá nhân. Đúng: Overall, car use rose steadily while bus use fell. Sai: liệt kê mọi con số trong phần overview.'),
    ('DEMO_WRITING_TREND_LANGUAGE', 'Dùng từ chỉ xu hướng đúng chiều và đúng giới từ: rise, grow, climb cho tăng; fall, decline, drop cho giảm; peak at cho đỉnh; remain stable at cho giữ nguyên. Rise by là mức thay đổi, rise to là mức đạt tới. Đúng: Visitor numbers peaked at 5 million before levelling off. Sai: nhầm rise by và rise to.'),
    ('G60_PERFECT_TENSES', 'Thì hoàn thành nối quá khứ với hiện tại hoặc với một mốc khác. Hiện tại hoàn thành (has risen) đi với since hoặc over the period, quá khứ hoàn thành (had reached) đi với mốc quá khứ như By 2005, tương lai hoàn thành (will have doubled) đi với mốc tương lai. Đúng: The number has risen since 2000. Sai: The number rose since 2000, hoặc dùng hiện tại hoàn thành với một năm cụ thể như in 2015.'),
    ('W60_T1_KEY_FEATURES', 'Task 1 không mô tả từng con số mà chọn đặc điểm chính: xu hướng chung, mức cao nhất, mức thấp nhất hoặc thay đổi lớn nhất, rồi nhóm số liệu tương tự để so sánh. Đúng: Overall, coal fell while solar rose fastest. Sai: mô tả lần lượt từng con số của bảng.'),
    ('DEMO_WRITING_LINKING', 'Từ nối phải đúng chức năng: however, whereas cho đối lập; because, since, due to cho nguyên nhân; therefore, consequently cho kết quả. Đúng: Rents are high; therefore, many students live far from campus. Sai: dùng however cho hai ý cùng chiều hoặc dùng quá nhiều từ nối.'),
    ('W60_PARAGRAPH_COHESION', 'Để đoạn văn liền mạch, dùng this, these, they, it để tham chiếu về ý hoặc danh từ đã nêu thay vì lặp lại, và dùng từ đồng nghĩa vừa đủ. Đúng: Many students work part-time. This helps them gain experience. Sai: dùng it hoặc they khi người đọc không biết chỉ cái gì.')
) AS recap(code, text)
WHERE kp.code = recap.code
  AND (kp.description IS NULL OR btrim(kp.description) = '' OR kp.description !~ '[^\x01-\x7F]');
