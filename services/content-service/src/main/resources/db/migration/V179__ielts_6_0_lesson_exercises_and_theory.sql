-- IELTS 6.0: fuller lesson exercises and lesson theory.
-- This is AI-authored demo content: it needs review by an IELTS teacher before production use.
--
-- Part 1. Eight Reading lessons (L2, L3, L4, TF1, PM1, PM2, PS1, PS2) had one question in their exercise block while the
-- other lessons have three or four. Three published questions are appended to each of those blocks, after the existing
-- one, tagged with the same knowledge point. The existing question is left as it is. A learner whose progress already
-- records the block as passed keeps it passed (Learning keys a passed block by its id); a learner who has not passed it
-- answers all four questions next time.
--
-- Part 2. The theory a learner reads on the lesson's summary tab is the lesson's TEXT blocks followed by
-- lessons.summary_markdown (Markdown). For every lesson of the course whose summary_markdown was a short card (under 600
-- characters), summary_markdown is rewritten as a full theory page in the style of L1, W1, W4 and T1. A row an author has
-- since lengthened is left alone. Titles and TEXT blocks are unchanged.

-- ---------------------------------------------------------------------------------------------------------------------
-- Part 1: exercise questions
-- ---------------------------------------------------------------------------------------------------------------------

CREATE OR REPLACE FUNCTION pg_temp.c60_exercise(p_n INT, p_lesson TEXT, p_kp UUID, p_type TEXT, p_stem TEXT,
                                                p_options JSONB, p_spec JSONB, p_explanation TEXT, p_hint TEXT)
    RETURNS VOID LANGUAGE plpgsql AS $fn$
DECLARE
    v_question UUID := ('a1790000-0000-4000-8000-0001' || lpad(p_n::text, 8, '0'))::uuid;
    v_version UUID := ('a1790000-0000-4000-8000-0002' || lpad(p_n::text, 8, '0'))::uuid;
    v_block UUID;
    v_number BIGINT;
BEGIN
    IF EXISTS (SELECT 1 FROM questions WHERE id = v_question) THEN RETURN; END IF;
    SELECT b.id INTO STRICT v_block
    FROM lesson_blocks b JOIN lessons l ON l.id = b.lesson_id
    WHERE l.code = p_lesson AND b.block_type = 'EXERCISE';
    UPDATE code_counters SET next_number = next_number + 1
    WHERE code_kind = 'QUESTION' AND scope_key = '' RETURNING next_number - 1 INTO v_number;
    INSERT INTO questions (id, question_type, skill, purpose, status, code, created_at)
    VALUES (v_question, p_type, 'READING', 'LEARNING', 'PUBLISHED', 'Q-' || lpad(v_number::text, 6, '0'), clock_timestamp());
    INSERT INTO question_versions (id, question_id, version_number, stem, options, answer_spec, schema_version,
                                   explanation, hint, difficulty, status)
    VALUES (v_version, v_question, 1, p_stem, p_options, p_spec, 1, p_explanation, p_hint, 'EASY', 'PUBLISHED');
    UPDATE questions SET current_published_version_id = v_version WHERE id = v_question;
    INSERT INTO question_knowledge_points (question_version_id, knowledge_point_id, weight) VALUES (v_version, p_kp, 1.00);
    INSERT INTO lesson_block_questions (block_id, question_version_id, sort_order)
    SELECT v_block, v_version, COALESCE(MAX(sort_order), 0) + 1 FROM lesson_block_questions WHERE block_id = v_block;
END $fn$;

-- L2: the main idea of the whole green-roofs passage (the lesson's passage asset is shown above the exercise).
SELECT pg_temp.c60_exercise(1, 'L2', '10000000-0000-4000-8000-000000000002', 'MULTIPLE_CHOICE',
    'Which title best fits the whole passage?',
    '[{"content": "Why black roofs are dangerous", "optionKey": "A", "sortOrder": 1},
      {"content": "Green roofs: benefits and doubts", "optionKey": "B", "sortOrder": 2},
      {"content": "How Copenhagen manages rainwater", "optionKey": "C", "sortOrder": 3}]',
    '{"type": "CHOICE", "correct": "B", "distractors": {"A": "DETAIL_AS_MAIN_IDEA", "C": "DETAIL_AS_MAIN_IDEA"}}',
    'Bài nói lợi ích của mái xanh (đoạn B, C) và những nghi ngờ về nó (đoạn D), nên B bao được cả bài. A chỉ dựa vào một so sánh ở đoạn B; C chỉ là ví dụ ở đoạn C.',
    'Tiêu đề của cả bài phải đúng với cả bốn đoạn, kể cả đoạn D nói về ý kiến phản đối.');
SELECT pg_temp.c60_exercise(2, 'L2', '10000000-0000-4000-8000-000000000002', 'MULTIPLE_CHOICE',
    'What do paragraphs B and C have in common?',
    '[{"content": "They both describe advantages of green roofs.", "optionKey": "A", "sortOrder": 1},
      {"content": "They both describe the cost of green roofs.", "optionKey": "B", "sortOrder": 2},
      {"content": "They both give examples from Copenhagen.", "optionKey": "C", "sortOrder": 3}]',
    '{"type": "CHOICE", "correct": "A", "distractors": {"C": "DETAIL_AS_MAIN_IDEA"}}',
    'Đoạn B nói mái xanh giữ nhà mát, đoạn C nói mái xanh giữ nước mưa: cả hai là lợi ích. Chi phí nằm ở đoạn D; Copenhagen chỉ xuất hiện ở đoạn C.',
    'Đọc câu chủ đề của đoạn B và đoạn C rồi tìm điểm chung, đừng dừng ở một ví dụ.');
SELECT pg_temp.c60_exercise(3, 'L2', '10000000-0000-4000-8000-000000000002', 'MULTIPLE_CHOICE',
    'Which statement best sums up the passage as a whole?',
    '[{"content": "Every new building should be required to have a green roof.", "optionKey": "A", "sortOrder": 1},
      {"content": "Green roofs are useful for cities, although some people have doubts about them.", "optionKey": "B", "sortOrder": 2},
      {"content": "Green roofs are too expensive to be worth building.", "optionKey": "C", "sortOrder": 3}]',
    '{"type": "CHOICE", "correct": "B"}',
    'Ba đoạn đầu nêu mái xanh là gì và lợi ích của nó; đoạn D đưa ý kiến phản đối. B tóm được cả hai mặt. A nói quá lên (bài không đòi mọi tòa nhà); C chỉ là ý kiến của "critics" ở đoạn D.',
    'Tìm câu tóm được cả phần lợi ích lẫn phần phản đối, không chọn câu chỉ nói một phía.');

-- L3: main idea or supporting detail, on the same passage.
SELECT pg_temp.c60_exercise(4, 'L3', '20000000-0000-4000-8000-020000000002', 'MULTIPLE_CHOICE',
    'In paragraph C, "Green roofs also manage rainwater." is…',
    '[{"content": "a main idea", "optionKey": "MAIN_IDEA", "sortOrder": 1},
      {"content": "a supporting detail", "optionKey": "DETAIL", "sortOrder": 2}]',
    '{"type": "CHOICE", "correct": "MAIN_IDEA"}',
    'Đây là câu khái quát mở đoạn C; hai câu sau giải thích cách mái xanh giữ nước và đưa ví dụ Copenhagen để chứng minh cho nó.',
    NULL);
SELECT pg_temp.c60_exercise(5, 'L3', '20000000-0000-4000-8000-020000000002', 'MULTIPLE_CHOICE',
    'In paragraph C, "In Copenhagen, new flat roofs must now be planted for this reason." is…',
    '[{"content": "a main idea", "optionKey": "MAIN_IDEA", "sortOrder": 1},
      {"content": "a supporting detail", "optionKey": "DETAIL", "sortOrder": 2}]',
    '{"type": "CHOICE", "correct": "DETAIL", "distractors": {"MAIN_IDEA": "DETAIL_AS_MAIN_IDEA"}}',
    'Tên thành phố Copenhagen và cụm "for this reason" cho thấy đây là một ví dụ cụ thể minh họa cho ý chính "Green roofs also manage rainwater".',
    NULL);
SELECT pg_temp.c60_exercise(6, 'L3', '20000000-0000-4000-8000-020000000002', 'MULTIPLE_CHOICE',
    'Which sentence from paragraph D is a supporting detail?',
    '[{"content": "Not everyone is convinced.", "optionKey": "A", "sortOrder": 1},
      {"content": "…many older buildings are not strong enough to carry the extra weight.", "optionKey": "B", "sortOrder": 2}]',
    '{"type": "CHOICE", "correct": "B"}',
    '"Not everyone is convinced" là ý chính của đoạn D. Việc nhà cũ không chịu được sức nặng là một lý do cụ thể mà những người phản đối đưa ra, tức là chi tiết.',
    NULL);

-- L4: Matching Headings, on the same passage.
SELECT pg_temp.c60_exercise(7, 'L4', '20000000-0000-4000-8000-020000000004', 'MULTIPLE_CHOICE',
    'Choose the best heading for paragraph D.',
    '[{"content": "Doubts about green roofs", "optionKey": "i", "sortOrder": 1},
      {"content": "Too heavy for old buildings", "optionKey": "ii", "sortOrder": 2},
      {"content": "A cheaper type of roof", "optionKey": "iii", "sortOrder": 3}]',
    '{"type": "CHOICE", "correct": "i", "distractors": {"ii": "DETAIL_AS_MAIN_IDEA"}}',
    'Đoạn D mở bằng "Not everyone is convinced" rồi nêu nhiều lý do phản đối (đắt, cần chăm sóc, quá nặng). Heading i bao cả đoạn; ii chỉ là một trong các lý do; iii trái với ý "expensive".',
    'Heading phải tóm cả đoạn, không chỉ một lý do trong đoạn.');
SELECT pg_temp.c60_exercise(8, 'L4', '20000000-0000-4000-8000-020000000004', 'MULTIPLE_CHOICE',
    'Choose the best heading for paragraph A.',
    '[{"content": "What a green roof is and why cities want them", "optionKey": "i", "sortOrder": 1},
      {"content": "Summers in North America", "optionKey": "ii", "sortOrder": 2},
      {"content": "How to lay a waterproof membrane", "optionKey": "iii", "sortOrder": 3}]',
    '{"type": "CHOICE", "correct": "i", "distractors": {"ii": "KEYWORD_MATCH_ONLY", "iii": "KEYWORD_MATCH_ONLY"}}',
    'Đoạn A cho biết các thành phố dùng mái xanh để đối phó với mùa hè nóng hơn và định nghĩa mái xanh. ii và iii chỉ lặp lại một cụm từ trong đoạn ("summers", "waterproof membrane").',
    'Cẩn thận với heading chỉ trùng một từ trong đoạn văn.');
SELECT pg_temp.c60_exercise(9, 'L4', '20000000-0000-4000-8000-020000000004', 'MULTIPLE_CHOICE',
    'Choose the best heading for paragraph B.',
    '[{"content": "Keeping buildings cool", "optionKey": "i", "sortOrder": 1},
      {"content": "The temperature of black roofs", "optionKey": "ii", "sortOrder": 2},
      {"content": "Saving water in cities", "optionKey": "iii", "sortOrder": 3}]',
    '{"type": "CHOICE", "correct": "i", "distractors": {"ii": "DETAIL_AS_MAIN_IDEA"}}',
    'Câu chủ đề của đoạn B là "they keep buildings cool". Nhiệt độ 80°C của mái đen chỉ là số liệu chứng minh; tiết kiệm nước là ý của đoạn C.',
    'Tìm câu chủ đề của đoạn B, rồi chọn heading diễn đạt lại nó.');

-- TF1: TRUE / FALSE / NOT GIVEN, a short passage in the stem as in the lesson's first question.
SELECT pg_temp.c60_exercise(10, 'TF1', '20000000-0000-4000-8000-020000000005', 'TRUE_FALSE_NOT_GIVEN',
    'Passage: "Most visitors to the park arrive by bus, as there are only a few parking spaces." Statement: "There are plenty of parking spaces at the park."',
    '[{"content": "TRUE", "optionKey": "TRUE", "sortOrder": 1},
      {"content": "FALSE", "optionKey": "FALSE", "sortOrder": 2},
      {"content": "NOT GIVEN", "optionKey": "NOT_GIVEN", "sortOrder": 3}]',
    '{"type": "CHOICE", "correct": "FALSE", "distractors": {"NOT_GIVEN": "TFNG_FALSE_AS_NG"}}',
    'Đoạn văn nói "only a few parking spaces" (rất ít chỗ đỗ xe), trái ngược với "plenty of parking spaces": FALSE.',
    'Đoạn văn có nói điều ngược lại với câu khẳng định không? "only a few" và "plenty" có cùng nghĩa không?');
SELECT pg_temp.c60_exercise(11, 'TF1', '20000000-0000-4000-8000-020000000005', 'TRUE_FALSE_NOT_GIVEN',
    'Passage: "The bakery uses flour from a local farm and bakes fresh bread every morning." Statement: "The bakery''s bread is cheaper than bread in supermarkets."',
    '[{"content": "TRUE", "optionKey": "TRUE", "sortOrder": 1},
      {"content": "FALSE", "optionKey": "FALSE", "sortOrder": 2},
      {"content": "NOT GIVEN", "optionKey": "NOT_GIVEN", "sortOrder": 3}]',
    '{"type": "CHOICE", "correct": "NOT_GIVEN", "distractors": {"FALSE": "TFNG_NG_AS_FALSE"}}',
    'Đoạn văn nói về nguồn bột và giờ nướng bánh, không nói gì về giá: NOT GIVEN. Không được dùng hiểu biết riêng để đoán bánh đắt hay rẻ.',
    'Tìm trong đoạn văn thông tin về giá. Nếu không có, đừng tự suy luận.');
SELECT pg_temp.c60_exercise(12, 'TF1', '20000000-0000-4000-8000-020000000005', 'TRUE_FALSE_NOT_GIVEN',
    'Passage: "Since 2015, cars have been banned from the old town on Sundays." Statement: "Cars cannot enter the old town on Sundays."',
    '[{"content": "TRUE", "optionKey": "TRUE", "sortOrder": 1},
      {"content": "FALSE", "optionKey": "FALSE", "sortOrder": 2},
      {"content": "NOT GIVEN", "optionKey": "NOT_GIVEN", "sortOrder": 3}]',
    '{"type": "CHOICE", "correct": "TRUE"}',
    '"Banned from the old town on Sundays" được diễn đạt lại thành "cannot enter the old town on Sundays": cùng nghĩa, nên TRUE.',
    'So nghĩa chứ không so chữ: "banned" nghĩa là gì?');

-- PM1: which paragraph contains a detail.
SELECT pg_temp.c60_exercise(13, 'PM1', '24000000-0000-4000-8000-020000000001', 'MULTIPLE_CHOICE',
    'Passage: "A. The festival began in 1998 as a small music event. B. Today it attracts over 50,000 visitors, most of whom travel from other countries. C. Organisers plan to move it to a larger site next year." Which paragraph mentions where most visitors come from?',
    '[{"content": "Paragraph A", "optionKey": "A", "sortOrder": 1},
      {"content": "Paragraph B", "optionKey": "B", "sortOrder": 2},
      {"content": "Paragraph C", "optionKey": "C", "sortOrder": 3}]',
    '{"type": "CHOICE", "correct": "B"}',
    '"Travel from other countries" ở đoạn B cho biết khách đến từ đâu. Đoạn A nói lịch sử lễ hội, đoạn C nói kế hoạch chuyển địa điểm.',
    'Từ khóa của câu hỏi là "where... come from". Quét tìm từ chỉ nơi chốn hoặc quốc gia.');
SELECT pg_temp.c60_exercise(14, 'PM1', '24000000-0000-4000-8000-020000000001', 'MULTIPLE_CHOICE',
    'Passage: "A. The new bridge took four years to build. B. Engineers chose steel because it can bend slightly in strong winds. C. Local people voted to name it after a famous teacher." Which paragraph mentions how the bridge got its name?',
    '[{"content": "Paragraph A", "optionKey": "A", "sortOrder": 1},
      {"content": "Paragraph B", "optionKey": "B", "sortOrder": 2},
      {"content": "Paragraph C", "optionKey": "C", "sortOrder": 3}]',
    '{"type": "CHOICE", "correct": "C"}',
    '"Voted to name it after a famous teacher" ở đoạn C là cách cây cầu được đặt tên. Đoạn A nói thời gian xây, đoạn B nói lý do chọn vật liệu.',
    'Câu hỏi hỏi về tên cầu: quét tìm động từ "name" hoặc "call".');
SELECT pg_temp.c60_exercise(15, 'PM1', '24000000-0000-4000-8000-020000000001', 'MULTIPLE_CHOICE',
    'Passage: "A. Sleep helps the brain store new information. B. Teenagers need around nine hours a night, but few of them get this much. C. Phones in the bedroom are one reason for this." Which paragraph mentions a recommended amount of sleep?',
    '[{"content": "Paragraph A", "optionKey": "A", "sortOrder": 1},
      {"content": "Paragraph B", "optionKey": "B", "sortOrder": 2},
      {"content": "Paragraph C", "optionKey": "C", "sortOrder": 3}]',
    '{"type": "CHOICE", "correct": "B"}',
    '"Need around nine hours a night" ở đoạn B là lượng ngủ được khuyến nghị. Đoạn A nói tác dụng của giấc ngủ, đoạn C nói nguyên nhân thiếu ngủ.',
    '"Amount" gợi ý một con số. Quét tìm số và đơn vị thời gian.');

-- PM2: synonym traps.
SELECT pg_temp.c60_exercise(16, 'PM2', '24000000-0000-4000-8000-020000000001', 'MULTIPLE_CHOICE',
    'Passage: "A. The company employs around 200 people at its main factory. B. Last year it halved the number of staff at its smaller site." Which paragraph mentions a reduction in the workforce?',
    '[{"content": "Paragraph A", "optionKey": "A", "sortOrder": 1},
      {"content": "Paragraph B", "optionKey": "B", "sortOrder": 2}]',
    '{"type": "CHOICE", "correct": "B", "distractors": {"A": "KEYWORD_MATCH_ONLY"}}',
    '"Halved the number of staff" (giảm một nửa số nhân viên) là "a reduction in the workforce". Đoạn A có "employs... people" gần với "workforce" nhưng không nói giảm.',
    NULL);
SELECT pg_temp.c60_exercise(17, 'PM2', '24000000-0000-4000-8000-020000000001', 'MULTIPLE_CHOICE',
    'Passage: "A. The old market was rebuilt after a fire in 1902. B. Traders say the market is at its busiest just before public holidays." Which paragraph mentions when the market attracts the most shoppers?',
    '[{"content": "Paragraph A", "optionKey": "A", "sortOrder": 1},
      {"content": "Paragraph B", "optionKey": "B", "sortOrder": 2}]',
    '{"type": "CHOICE", "correct": "B", "distractors": {"A": "KEYWORD_MATCH_ONLY"}}',
    '"At its busiest just before public holidays" là thời điểm chợ đông khách nhất. Đoạn A có mốc năm 1902 (một "when" khác) nhưng nói về việc xây lại chợ.',
    NULL);
SELECT pg_temp.c60_exercise(18, 'PM2', '24000000-0000-4000-8000-020000000001', 'MULTIPLE_CHOICE',
    'Passage: "A. Ticket prices at the zoo rose sharply this year. B. Children under five can still get in without paying." Which paragraph mentions free entry for one group of visitors?',
    '[{"content": "Paragraph A", "optionKey": "A", "sortOrder": 1},
      {"content": "Paragraph B", "optionKey": "B", "sortOrder": 2}]',
    '{"type": "CHOICE", "correct": "B", "distractors": {"A": "KEYWORD_MATCH_ONLY"}}',
    '"Get in without paying" = "free entry", và "children under five" là một nhóm khách. Đoạn A có "ticket prices" liên quan đến tiền vé nhưng nói giá tăng.',
    NULL);

-- PS1: find the word to complete the sentence.
SELECT pg_temp.c60_exercise(19, 'PS1', '24000000-0000-4000-8000-020000000002', 'FILL_IN_BLANK',
    'Passage: "The town''s first public library opened in a former railway station." Complete the sentence with ONE WORD from the passage: The library opened in an old ______ station.',
    NULL,
    '{"type": "FILL", "accepted": ["railway"], "maxWords": 1}',
    '"A former railway station" được viết lại thành "an old ______ station". "Former" = "old", từ còn thiếu là railway.',
    'Từ cần điền đứng ngay trước "station" trong bài.');
SELECT pg_temp.c60_exercise(20, 'PS1', '24000000-0000-4000-8000-020000000002', 'FILL_IN_BLANK',
    'Passage: "Farmers in the region mainly grow rice, although some have switched to coffee." Complete the sentence with ONE WORD from the passage: Some farmers now grow ______ instead of rice.',
    NULL,
    '{"type": "FILL", "accepted": ["coffee"], "maxWords": 1}',
    '"Have switched to coffee" nghĩa là đã chuyển sang trồng cà phê, tức là trồng coffee thay cho rice.',
    'Câu cần một danh từ chỉ loại cây trồng khác với rice.');
SELECT pg_temp.c60_exercise(21, 'PS1', '24000000-0000-4000-8000-020000000002', 'FILL_IN_BLANK',
    'Passage: "The museum''s most popular exhibit is a dinosaur skeleton that a schoolboy found in 1923." Complete the sentence with ONE WORD from the passage: The skeleton was discovered by a ______.',
    NULL,
    '{"type": "FILL", "accepted": ["schoolboy"], "maxWords": 1}',
    '"Discovered by" hỏi ai tìm ra bộ xương. Bài viết "a schoolboy found": từ cần điền là schoolboy.',
    'Sau "a" cần một danh từ số ít chỉ người.');

-- PS2: word limits and word form.
SELECT pg_temp.c60_exercise(22, 'PS2', '24000000-0000-4000-8000-020000000002', 'FILL_IN_BLANK',
    'Passage: "The castle walls were built from local grey stone." Complete the sentence with ONE WORD ONLY from the passage: The walls are made of ______.',
    NULL,
    '{"type": "FILL", "accepted": ["stone"], "maxWords": 1}',
    'Chỉ được điền một từ: stone. "Grey stone" hay "local grey stone" đúng nghĩa nhưng vượt giới hạn số từ nên bị tính sai.',
    'Đếm số từ trước khi nộp: ONE WORD ONLY nghĩa là đúng một từ.');
SELECT pg_temp.c60_exercise(23, 'PS2', '24000000-0000-4000-8000-020000000002', 'FILL_IN_BLANK',
    'Passage: "Several new cycle lanes were opened in the city centre last year." Complete the sentence with NO MORE THAN TWO WORDS from the passage: Last year the city opened several new ______.',
    NULL,
    '{"type": "FILL", "accepted": ["cycle lanes"], "maxWords": 2}',
    'Sau "several" cần danh từ số nhiều: cycle lanes (hai từ, đúng giới hạn). Viết "cycle lane" thiếu "s" là sai.',
    '"Several" đi với danh từ số nhiều. Kiểm tra đuôi -s.');
SELECT pg_temp.c60_exercise(24, 'PS2', '24000000-0000-4000-8000-020000000002', 'FILL_IN_BLANK',
    'Passage: "Researchers measured the plants every week for six months." Complete the sentence with ONE WORD ONLY from the passage: The plants were measured once a ______.',
    NULL,
    '{"type": "FILL", "accepted": ["week"], "maxWords": 1}',
    '"Every week" = "once a week". Sau "a" phải là danh từ số ít: week, không phải weeks hay months.',
    'Sau mạo từ "a" là danh từ số ít. "Six months" là thời gian của cả nghiên cứu, không phải tần suất.');

-- ---------------------------------------------------------------------------------------------------------------------
-- Part 2: lesson theory (lessons.summary_markdown)
-- ---------------------------------------------------------------------------------------------------------------------

CREATE OR REPLACE FUNCTION pg_temp.c60_theory(p_code TEXT, p_markdown TEXT) RETURNS VOID LANGUAGE plpgsql AS $fn$
BEGIN
    UPDATE lessons SET summary_markdown = p_markdown, updated_at = CURRENT_TIMESTAMP
    WHERE code = p_code
      AND topic_id IN (SELECT id FROM topics WHERE course_id = '30000000-0000-4000-8000-000000000001')
      AND length(COALESCE(summary_markdown, '')) < 600;
END $fn$;

SELECT pg_temp.c60_theory('L2', $md$## Learning Outcomes

Sau bài học, bạn có thể:

1. Xác định ý chính (main idea) của cả một bài đọc IELTS.
2. Phân biệt ý chính của cả bài với ý chính của một đoạn.
3. Loại nhanh các phương án chỉ đúng với một chi tiết.

## Cách làm từng bước

1. **Đọc tiêu đề và đoạn mở:** đoạn đầu thường giới thiệu vấn đề mà cả bài bàn tới.
2. **Đọc câu chủ đề của từng đoạn:** ghi 2–3 từ khóa cho mỗi đoạn.
3. **Tìm điểm chung:** ý chính là điều mọi đoạn cùng góp vào, kể cả đoạn phản biện ở cuối.
4. **Kiểm tra phương án:** đáp án đúng phải khớp với tất cả các đoạn, không chỉ một đoạn.

## Ví dụ

*A. Cycling to work saves money on fuel. B. Riders are fitter and take fewer sick days. C. Fewer cars mean less traffic in the city centre.*

Ba đoạn nói về chi phí, sức khỏe và giao thông → ý chính: **the benefits of cycling to work**. Phương án "Cycling reduces traffic" chỉ đúng với đoạn C nên là bẫy.

## Lỗi thường gặp

- Chọn đáp án chỉ khớp đoạn đầu hoặc đoạn cuối.
- Chọn phương án có con số hay tên riêng: đó thường là chi tiết, không phải ý chính.
- Bỏ qua đoạn bắt đầu bằng "However" hay "Not everyone agrees": ý chính phải bao cả mặt hạn chế.

> **IELTS Note:** Với câu "What is the writer's main purpose?" hay "Choose the best title", hãy làm sau cùng, khi bạn đã nắm ý của từng đoạn.$md$);

SELECT pg_temp.c60_theory('L3', $md$## Learning Outcomes

Sau bài học, bạn có thể:

1. Phân biệt câu nêu ý chính (main idea) với chi tiết bổ trợ (supporting detail).
2. Nhận ra dấu hiệu của chi tiết: số liệu, ví dụ, tên riêng, kết quả nghiên cứu.
3. Dùng chi tiết để kiểm tra lại ý chính bạn đã chọn.

## Cách làm từng bước

1. Đọc cả đoạn và tìm câu khái quát nhất.
2. Hỏi: câu này trả lời **"điều gì"** (ý chính) hay **"bằng chứng nào"** (chi tiết)?
3. Tìm dấu hiệu của chi tiết: con số, %, tên thành phố, "for example", "a study found", "as a result".
4. Thử bỏ câu đó đi: nếu đoạn vẫn giữ được ý chung, câu đó là chi tiết.

## Dấu hiệu nhận biết

| Ý chính | Chi tiết |
| --- | --- |
| câu khái quát, thường ngắn | số liệu, ngày tháng, phần trăm |
| hay ở đầu đoạn | ví dụ: for instance, such as |
| các câu khác chứng minh cho nó | tên người, nơi chốn, nghiên cứu |

## Ví dụ

*Green roofs help cities manage rain. One roof in Toronto holds 60% of the rainfall that lands on it.*

Câu 1 là ý chính (nhận định chung). Câu 2 là chi tiết: có tên thành phố và con số để chứng minh câu 1.

## Lỗi thường gặp

- Lấy chi tiết gây ấn tượng (một con số lớn) làm ý chính.
- Nghĩ rằng câu đầu đoạn luôn là ý chính: đôi khi đó chỉ là câu dẫn.

> **IELTS Note:** Matching Headings cần ý chính, còn Matching Information cần chi tiết; phân biệt hai loại này giúp bạn làm đúng cả hai dạng.$md$);

SELECT pg_temp.c60_theory('L4', $md$## Learning Outcomes

Sau bài học, bạn có thể:

1. Hiểu yêu cầu của dạng Matching Headings.
2. Chọn tiêu đề khớp với ý chính của cả đoạn.
3. Tránh bẫy trùng từ và bẫy chi tiết.

## Cách làm từng bước

1. **Đọc danh sách heading** và gạch chân từ khóa chính của mỗi heading.
2. **Đọc câu đầu và câu cuối** của mỗi đoạn để nắm ý chung.
3. **Chọn heading diễn đạt lại ý đó** bằng từ khác (paraphrase).
4. **Làm đoạn dễ trước**, loại dần các heading đã dùng. Danh sách luôn có heading thừa.

## Ví dụ

*Building a green roof can cost twice as much as a normal roof, and owners must also pay for regular care.*

Headings: (i) Financial barriers (ii) A German example (iii) Plants that need little water.

→ Chọn **(i)**: "cost" và "pay" được khái quát thành "financial". (ii) và (iii) không nói về cả đoạn.

## Lỗi thường gặp

- Chọn heading vì có một từ trùng với đoạn văn.
- Chọn heading chỉ khớp một ví dụ hoặc một con số trong đoạn.
- Đọc từng câu thật kỹ ngay từ đầu nên hết thời gian.

## Collocations

- match a heading to a paragraph
- sum up a paragraph
- rule out an option

> **IELTS Note:** Số heading luôn nhiều hơn số đoạn. Heading đúng thường là paraphrase của câu chủ đề, hiếm khi lặp nguyên từ của bài.$md$);

SELECT pg_temp.c60_theory('T1_W', $md$## Learning Outcomes

Sau bài học, bạn có thể:

1. Viết mở bài Task 2 nêu rõ mức độ đồng ý.
2. Phát triển mỗi đoạn thân bài bằng một lý do và một ví dụ.
3. Kết bài nhắc lại quan điểm bằng từ khác.

## Cấu trúc bài nêu quan điểm

- **Mở bài:** diễn đạt lại đề + câu nêu quan điểm (I strongly agree / I partly agree).
- **Thân bài 1:** lý do thứ nhất → giải thích → ví dụ.
- **Thân bài 2:** lý do thứ hai → giải thích → ví dụ.
- **Kết bài:** nhắc lại quan điểm, không thêm ý mới.

## Ví dụ

Đề: *Cities should plant more trees along their streets. To what extent do you agree?*

*I strongly agree that city councils should plant more trees, mainly because they lower summer temperatures and make streets healthier.*

→ Câu có mức độ đồng ý (strongly agree) và báo trước hai lý do của thân bài.

## Useful Language

- **Quan điểm:** I firmly believe that…, In my view,…
- **Lý do:** This is mainly because…, The main reason is that…
- **Ví dụ:** For instance, in Singapore,…

## Vocabulary Core

| Từ | Nghĩa |
| --- | --- |
| provide shade | tạo bóng mát |
| urban heat | nhiệt độ cao ở đô thị |
| green space | không gian xanh |

## Lỗi thường gặp

- Mở bài không nêu quan điểm.
- Nêu nhiều lý do nhưng không giải thích lý do nào.

> **IELTS Note:** Task Response đòi hỏi quan điểm rõ ràng và nhất quán từ mở bài đến kết bài.$md$);

SELECT pg_temp.c60_theory('W60-4', $md$## Learning Outcomes

Sau bài học, bạn có thể:

1. Lập dàn ý cho một bài Task 2 nêu quan điểm trong 5 phút.
2. Ghép mở bài, hai đoạn thân bài và kết bài thành một bài trên 250 từ.
3. Tự kiểm tra bài theo bốn tiêu chí chấm.

## Quy trình 40 phút

1. **Phân tích đề (2 phút):** gạch chân chủ đề và câu hỏi (To what extent do you agree?).
2. **Lập dàn ý (5 phút):** quan điểm + hai lý do + một ví dụ cho mỗi lý do.
3. **Viết (30 phút):** mở bài 40–50 từ, mỗi thân bài 80–100 từ, kết bài 30–40 từ.
4. **Đọc lại (3 phút):** sửa chia động từ, số ít/số nhiều, mạo từ.

## Ví dụ mở bài

*Some people think that governments should spend more on public transport than on roads. I strongly agree with this view, as buses and trains reduce traffic and pollution.*

→ Câu 1 diễn đạt lại đề, câu 2 nêu quan điểm và hai lý do.

## Mẫu đoạn thân bài

- **Topic sentence:** The main reason is that…
- **Explanation:** This means that…
- **Example:** For example, in Seoul…

## Lỗi thường gặp

- Đổi quan điểm giữa bài (mở bài đồng ý, kết bài lại phản đối).
- Kết bài thêm ý mới.
- Viết dưới 250 từ.

> **IELTS Note:** Task 2 chiếm hai phần ba điểm Writing. Bốn tiêu chí là Task Response, Coherence and Cohesion, Lexical Resource và Grammatical Range and Accuracy.$md$);

SELECT pg_temp.c60_theory('T2', $md$## Learning Outcomes

Sau bài học, bạn có thể:

1. Tìm đáp án cho câu hỏi về thời điểm (when, which season, how long).
2. Hiểu thuật ngữ chuyên môn nhờ phần giải thích đi kèm trong bài.
3. Đọc đúng các từ chỉ thứ tự thời gian: before, after, until.

## Cách làm từng bước

1. Xác định câu hỏi cần gì: mùa, tháng, năm hay một giai đoạn.
2. Quét tìm từ chỉ thời gian: *in autumn, during, by the end of, once, until*.
3. Đọc kỹ cả câu chứa từ đó: *before/after/until* có thể đảo thứ tự sự việc.
4. Gặp thuật ngữ khó, tìm phần giải thích ngay sau dấu phẩy, sau "which is", "known as" hoặc trong ngoặc.

## Ví dụ

*Leaves change colour in autumn, when chlorophyll, the green pigment, breaks down.*

Câu hỏi: *When do leaves change colour?* → **in autumn**. Cụm "the green pigment" giải thích nghĩa của chlorophyll.

## Vocabulary Core

| Từ | Nghĩa |
| --- | --- |
| chlorophyll | chất diệp lục |
| pigment | sắc tố |
| deciduous | rụng lá theo mùa |
| evergreen | thường xanh |

## Lỗi thường gặp

- Nhầm tháng với mùa (October ≠ autumn nếu đề hỏi mùa).
- Bỏ qua "until": *The leaves stay green until the nights get cold* nghĩa là lá đổi màu **sau** khi đêm lạnh.

> **IELTS Note:** Đừng bỏ qua thuật ngữ lạ: IELTS Reading gần như luôn giải thích nó ngay trong bài.$md$);

SELECT pg_temp.c60_theory('LS1', $md$## Learning Outcomes

Sau bài học, bạn có thể:

1. Đoán trước loại thông tin cần điền vào form (tên, ngày, số, địa chỉ).
2. Nghe và ghi đúng tên được đánh vần, số điện thoại, số tiền.
3. Tránh mất điểm vì sai chính tả hoặc sai định dạng.

## Cách làm từng bước

1. **Trước khi nghe:** đọc tiêu đề form và từng dòng, ghi chú loại thông tin: *name → chữ cái, fee → số + £*.
2. **Trong khi nghe:** bài nói đi theo thứ tự form. Nghe từ khóa của dòng tiếp theo để không bị lạc.
3. **Tên riêng** thường được đánh vần: viết từng chữ cái ngay khi nghe.
4. **Sau khi nghe:** kiểm tra chính tả, chữ hoa và giới hạn số từ.

## Ví dụ

*"My surname's Carter, that's C, A, R, T, E, R. The course fee is fifteen pounds a week."*

→ Name: **Carter**. Fee: **£15**.

## Cách đọc số dễ nhầm

| Nghe | Viết |
| --- | --- |
| fifteen / fifty | 15 / 50 (nhấn âm cuối ở -teen) |
| double three | 33 |
| oh (trong số điện thoại) | 0 |

## Lỗi thường gặp

- Nhầm fifteen và fifty.
- Ghi thông tin người nói vừa sửa lại: *"It's Monday… no, sorry, Tuesday"* → Tuesday.
- Sai một chữ trong tên: cả câu bị tính sai.

> **IELTS Note:** Part 1 Listening thường là cuộc gọi đặt chỗ hoặc đăng ký. Đây là phần dễ lấy điểm nhất nếu bạn viết đúng chính tả.$md$);

SELECT pg_temp.c60_theory('LS2', $md$## Learning Outcomes

Sau bài học, bạn có thể:

1. Bắt ý chính và mục đích của người nói.
2. Nhận ra đáp án đã được diễn đạt lại (paraphrase).
3. Tránh bẫy lựa chọn lặp đúng từ trong bài nghe.

## Cách làm từng bước

1. **Đọc câu hỏi và các lựa chọn trước**, gạch chân từ khóa, nghĩ sẵn từ đồng nghĩa.
2. **Nghe cả ý**, không chỉ nghe một từ: người nói thường nhắc tới nhiều lựa chọn.
3. **Chú ý từ đổi hướng:** *but, actually, in fact, however*. Ý chính thường nằm sau các từ này.
4. **Loại dần:** lựa chọn bị người nói phủ định hoặc chỉ nhắc qua là sai.

## Ví dụ

*"We didn't open the garden to make money, but to bring neighbours together."*

Câu hỏi: *Why was the garden opened?* → **to bring neighbours together**. "Make money" có trong bài nhưng bị phủ định.

## Paraphrase hay gặp

| Bài nghe | Lựa chọn |
| --- | --- |
| bring neighbours together | build a sense of community |
| it didn't cost a penny | it was free |
| hardly anyone came | attendance was low |

## Lỗi thường gặp

- Chọn lựa chọn vì nghe thấy đúng từ đó.
- Chọn ngay khi nghe ý đầu tiên, không chờ người nói sửa lại.

> **IELTS Note:** Multiple choice trong Listening Part 2–3 kiểm tra khả năng hiểu paraphrase, không kiểm tra khả năng bắt từ.$md$);

SELECT pg_temp.c60_theory('W60-1', $md$## Learning Outcomes

Sau bài học, bạn có thể:

1. Chọn đúng thì hoàn thành khi mô tả số liệu qua nhiều mốc thời gian.
2. Dùng động từ và danh từ chỉ xu hướng chính xác.
3. Thêm trạng từ chỉ mức độ để mô tả thay đổi.

## Grammar Core

- **Hiện tại hoàn thành:** nối quá khứ với hiện tại. *"The population has doubled since 1990."*
- **Quá khứ hoàn thành:** trước một mốc quá khứ. *"By 2010, sales had reached 5 million."*
- **Tương lai hoàn thành:** trước một mốc tương lai (dự báo). *"By 2030, the figure will have fallen to 20%."*
- **Quá khứ đơn:** mốc đã qua và đã xác định. *"In 2005, sales rose to 3 million."*

## Từ mô tả xu hướng

| Xu hướng | Động từ | Danh từ |
| --- | --- | --- |
| tăng | rise, increase, climb | a rise, an increase |
| giảm | fall, drop, decline | a fall, a decline |
| ổn định | remain stable, level off | a plateau |
| đỉnh | peak at | a peak |

Mức độ: **sharply, dramatically** (mạnh), **steadily** (đều), **slightly** (nhẹ).

## Ví dụ

*Between 2000 and 2010, car sales rose steadily. By 2010, they had reached 5 million, and since then they have remained stable.*

## Lỗi thường gặp

- Dùng quá khứ đơn với "since": viết *has risen since 2010*, không viết ~~rose since 2010~~.
- Dùng "increase" sai dạng: *an increase **in** sales*, *sales increased **by** 10%*.

> **IELTS Note:** Đa dạng cấu trúc (động từ + trạng từ, danh từ + tính từ) giúp tăng điểm Grammatical Range and Accuracy.$md$);

SELECT pg_temp.c60_theory('W60-2', $md$## Learning Outcomes

Sau bài học, bạn có thể:

1. Chọn 2–3 đặc điểm chính (key features) của biểu đồ.
2. Viết đoạn overview không cần số liệu chi tiết.
3. Nhóm số liệu giống nhau để viết thân bài gọn.

## Cách tìm đặc điểm chính

1. **Xu hướng chung:** đa số các mục tăng, giảm hay ổn định?
2. **Cực trị:** mục cao nhất, thấp nhất, đỉnh của cả giai đoạn.
3. **Thay đổi lớn nhất:** mục tăng hoặc giảm mạnh nhất.
4. **Điểm giao nhau:** khi một mục vượt mục khác.

## Ví dụ

Biểu đồ: điện từ than giảm từ 60% xuống 30%, điện mặt trời tăng từ 2% lên 25% (2000–2020).

*Overall, coal fell sharply while solar power rose the fastest, and by the end of the period the two sources were almost equal.*

→ Ba đặc điểm (than giảm, mặt trời tăng nhanh nhất, hai nguồn gần bằng nhau), không có con số.

## Nhóm số liệu

- Nhóm theo xu hướng: các mục cùng tăng vào một đoạn, các mục cùng giảm vào đoạn kia.
- Hoặc nhóm theo thời gian: giai đoạn đầu và giai đoạn cuối.

## Lỗi thường gặp

- Mô tả lần lượt từng con số như một danh sách.
- Overview đưa số liệu chi tiết.
- Bỏ qua mục nổi bật nhất vì nó khó mô tả.

> **IELTS Note:** Thiếu overview rõ ràng thì Task Achievement khó vượt band 5; chọn đúng đặc điểm chính quan trọng hơn mô tả nhiều số.$md$);

SELECT pg_temp.c60_theory('W60-5', $md$## Learning Outcomes

Sau bài học, bạn có thể:

1. Ghép một bài Task 1 hoàn chỉnh trên 150 từ trong 20 phút.
2. Viết mở bài, overview và thân bài đúng chức năng.
3. Tự kiểm tra bài trước khi nộp.

## Cấu trúc bài Task 1

- **Mở bài (1 câu):** diễn đạt lại đề. *The chart shows… → The bar chart compares…*
- **Overview (2 câu):** xu hướng chung và đặc điểm nổi bật, không có số liệu chi tiết.
- **Thân bài 1 và 2:** nhóm số liệu, so sánh, dùng số làm bằng chứng.

## Quy trình 20 phút

1. **3 phút:** đọc đề, xác định đơn vị và mốc thời gian, chọn đặc điểm chính.
2. **15 phút:** viết theo cấu trúc trên.
3. **2 phút:** kiểm tra thì, đơn vị (%, million) và số từ.

## Ví dụ overview

*Overall, rail travel grew dramatically over the period, while the number of bus passengers fell. Cars remained the most popular means of transport throughout.*

## Useful Language

- **So sánh:** higher than, twice as many as, whereas
- **Xu hướng:** rose steadily, fell sharply, peaked at
- **Ước lượng:** approximately, just over, nearly

## Lỗi thường gặp

- Đưa ý kiến cá nhân hoặc giải thích nguyên nhân ("because people prefer trains").
- Chép nguyên đề vào mở bài.
- Không có kết bài cũng được, nhưng không được thiếu overview.

> **IELTS Note:** Task 1 chỉ chiếm một phần ba điểm Writing; đừng dành quá 20 phút cho phần này.$md$);

SELECT pg_temp.c60_theory('TF1', $md$## Learning Outcomes

Sau bài học, bạn có thể:

1. Hiểu đúng ba đáp án TRUE, FALSE và NOT GIVEN.
2. Phân biệt "bài nói ngược lại" (FALSE) với "bài không nói tới" (NOT GIVEN).
3. So sánh từng phần của câu khẳng định với bài đọc.

## Ba đáp án

- **TRUE:** bài đọc nói cùng ý, thường bằng từ khác.
- **FALSE:** bài đọc nói điều trái ngược với câu khẳng định.
- **NOT GIVEN:** bài đọc không có thông tin để khẳng định hay phủ định.

## Cách làm từng bước

1. Gạch chân từ khóa và các từ "giới hạn" trong câu khẳng định: *all, only, always, never, every, more than*.
2. Tìm phần bài đọc tương ứng (câu hỏi theo thứ tự bài).
3. So từng phần: chủ thể, hành động, thời gian, số lượng.
4. Tự hỏi: "Bài có nói điều ngược lại không?" Có → FALSE. Không có thông tin → NOT GIVEN.

## Ví dụ

Bài: *"The museum opens daily from 9 a.m."*

- *The museum is closed on Mondays.* → **FALSE** (mâu thuẫn với "daily").
- *The museum is free on Sundays.* → **NOT GIVEN** (bài không nói về giá).

## Lỗi thường gặp

- Chọn FALSE khi thông tin chỉ đơn giản là không có.
- Dùng hiểu biết riêng thay vì dựa vào bài.
- Bỏ qua từ giới hạn: *some* trong bài nhưng *all* trong câu khẳng định → FALSE.

> **IELTS Note:** Câu hỏi Yes/No/Not Given hỏi ý kiến của tác giả, còn True/False/Not Given hỏi thông tin; cách làm giống nhau.$md$);

SELECT pg_temp.c60_theory('T1_L', $md$## Learning Outcomes

Sau bài học, bạn có thể:

1. Đọc câu hỏi trước để đoán thông tin cần nghe (giờ, ngày, tên, địa điểm).
2. Ghi đúng thông tin sau cùng khi người nói tự sửa lại.
3. Theo dõi bài nghe về một chủ đề quen thuộc như cây xanh trong thành phố.

## Cách làm từng bước

1. **Trước khi nghe:** đọc từng câu hỏi, gạch chân từ khóa, đoán loại từ cần điền.
2. **Nghe từ khóa đồng nghĩa:** *trees in the park* có thể được nói là *the green area*.
3. **Chờ hết ý:** người nói hay đưa một thông tin rồi sửa lại.
4. **Sau khi nghe:** kiểm tra chính tả và định dạng giờ (9:30, 9.30 a.m.).

## Ví dụ

*"The tree-planting tour starts at nine… sorry, at half past nine, from the main gate."*

→ Giờ bắt đầu: **9:30**. Điểm xuất phát: **main gate**.

## Cụm báo hiệu sửa lại

- sorry, I mean…
- actually, it's…
- no, wait, that's changed to…

## Vocabulary Core

| Từ | Nghĩa |
| --- | --- |
| volunteer | tình nguyện viên |
| plant a tree | trồng cây |
| shade | bóng mát |

## Lỗi thường gặp

- Ghi thông tin đầu tiên nghe được.
- Mải ghi một câu mà bỏ lỡ câu tiếp theo.

> **IELTS Note:** Trong Listening, bạn chỉ nghe một lần. Đọc trước câu hỏi trong thời gian cho phép là cách tốt nhất để không bị lạc.$md$);

SELECT pg_temp.c60_theory('T2_L', $md$## Learning Outcomes

Sau bài học, bạn có thể:

1. Nghe và ghi đúng số, ngày tháng và số tiền.
2. Phân biệt các số dễ nhầm như -teen và -ty.
3. Ghi thông tin theo đúng dạng câu hỏi yêu cầu.

## Cách làm từng bước

1. **Đoán dạng thông tin:** ngày (15 October), giá (£50), số lượng (300).
2. **Nghe số thứ tự và đơn vị:** *the fifteenth*, *pounds*, *pence*, *per cent*.
3. **Phân biệt -teen và -ty:** *fifTEEN* nhấn âm cuối và có âm /n/; *FIFty* nhấn âm đầu.
4. **Viết đúng dạng:** nếu đề có sẵn "£", chỉ cần ghi số.

## Ví dụ

*"The autumn leaves festival is on the fifteenth of October, and tickets cost fifty pence for children."*

→ Ngày: **15 October**. Giá vé trẻ em: **50p**.

## Cách nói ngày và số

| Nghe | Viết |
| --- | --- |
| the third of May | 3 May |
| two thousand and five | 2005 |
| one point five | 1.5 |
| a hundred and twenty | 120 |

## Lỗi thường gặp

- Nhầm 15 và 50, 13 và 30.
- Ghi "fifteen" bằng chữ nhưng viết sai chính tả.
- Quên đơn vị khi câu hỏi không cho sẵn.

> **IELTS Note:** Số có thể viết bằng chữ số; viết chữ số an toàn hơn vì tránh được lỗi chính tả.$md$);

SELECT pg_temp.c60_theory('PM1', $md$## Learning Outcomes

Sau bài học, bạn có thể:

1. Hiểu yêu cầu của dạng Matching Information.
2. Quét (scan) nhanh từng đoạn để tìm một chi tiết cụ thể.
3. Nhận ra chi tiết đã được diễn đạt lại.

## Matching Information là gì?

Câu hỏi đưa một mô tả, ví dụ *"a mention of the cost of a journey"*, và hỏi **đoạn nào chứa chi tiết đó**. Đây không phải câu hỏi về ý chính.

## Cách làm từng bước

1. Gạch chân từ khóa trong mỗi câu hỏi và xác định loại thông tin: con số, lý do, ví dụ, so sánh.
2. Đoán trước cách diễn đạt khác: *cost → price, cheaper, expensive*.
3. Quét từng đoạn tìm cách diễn đạt đó, đọc kỹ câu chứa nó.
4. Câu hỏi **không** theo thứ tự bài; một đoạn có thể là đáp án của nhiều câu hoặc không câu nào.

## Ví dụ

*A. Rents in the city centre doubled. B. Many families moved to the suburbs, where houses were cheaper.*

Câu hỏi: *Which paragraph mentions the cost of homes outside the city?* → **B**: "suburbs" = outside the city, "cheaper" = cost.

## Loại chi tiết hay gặp

- a reason for… (lý do)
- an example of… (ví dụ)
- a comparison between… (so sánh)
- a reference to a number (con số)

## Lỗi thường gặp

- Đi tìm ý chính của đoạn thay vì một chi tiết.
- Đọc kỹ mọi đoạn ngay từ đầu nên hết thời gian.

> **IELTS Note:** Làm Matching Information sau các câu theo thứ tự trong cùng bài: lúc đó bạn đã biết mỗi đoạn nói gì.$md$);

SELECT pg_temp.c60_theory('PM2', $md$## Learning Outcomes

Sau bài học, bạn có thể:

1. Nhận ra từ đồng nghĩa và cách diễn đạt lại giữa câu hỏi và bài đọc.
2. Tránh bẫy trùng từ khóa.
3. So sánh nghĩa của cả câu thay vì so từng chữ.

## Vì sao có bẫy từ đồng nghĩa?

Người ra đề hầu như không dùng lại từ của bài. Đoạn văn chứa từ **giống hệt** câu hỏi thường là bẫy, còn đoạn đúng dùng từ khác cùng nghĩa.

## Cách làm từng bước

1. Gạch chân từ khóa trong câu hỏi.
2. Liệt kê nhanh 2–3 cách nói khác: *stopped paying → free, no charge, without paying*.
3. Khi thấy từ trùng trong một đoạn, đọc cả câu và hỏi: câu này có **cùng nghĩa** với câu hỏi không?
4. Chỉ chọn khi ý của cả câu khớp.

## Ví dụ

*A. The museum was founded by a wealthy merchant. B. Entry has been free since 2001.*

Câu hỏi: *Which paragraph mentions when visitors stopped paying?* → **B**. "Wealthy" ở đoạn A liên quan đến tiền nhưng không nói về vé vào cửa.

## Paraphrase hay gặp

| Câu hỏi | Bài đọc |
| --- | --- |
| a reduction | cut, fell, halved |
| free | without paying, no charge |
| most popular | busiest, attracts the most |

## Lỗi thường gặp

- Chọn theo từ trùng.
- Bỏ qua phủ định: *not, no longer, few*.

> **IELTS Note:** Paraphrase xuất hiện ở mọi dạng Reading. Học từ vựng theo nhóm đồng nghĩa giúp bạn tìm đáp án nhanh hơn.$md$);

SELECT pg_temp.c60_theory('PS1', $md$## Learning Outcomes

Sau bài học, bạn có thể:

1. Đọc câu cần hoàn thành và đoán loại từ còn thiếu.
2. Tìm đúng câu trong bài chứa thông tin cần điền.
3. Chép đúng từ trong bài mà không đổi dạng.

## Cách làm từng bước

1. **Đọc câu cần hoàn thành** và xác định từ loại: sau "a/the" là danh từ, sau "very" là tính từ, sau "to" có thể là động từ.
2. **Gạch chân từ khóa** để tìm phần bài tương ứng. Câu hỏi thường theo thứ tự bài.
3. **Đọc kỹ câu trong bài**, so sánh với câu cần hoàn thành; câu hỏi thường diễn đạt lại.
4. **Chép đúng từ trong bài**, rồi đọc lại cả câu để kiểm tra ngữ pháp.

## Ví dụ

Bài: *"The castle was rebuilt in stone after the fire of 1450."*

Câu: *After the fire, the castle was rebuilt in ______.* → **stone** (danh từ).

## Đoán từ loại

| Trước chỗ trống | Cần |
| --- | --- |
| a / an / the | danh từ |
| very / quite | tính từ |
| in + năm / by + số | số |

## Lỗi thường gặp

- Tự đổi dạng từ: bài viết *flooded* nhưng điền *flood*.
- Điền từ đúng nghĩa nhưng không có trong bài.
- Chép cả cụm dài khi chỉ cần một từ.

> **IELTS Note:** Sentence Completion chấm đúng chính tả. Chép cẩn thận từng chữ cái từ bài đọc.$md$);

SELECT pg_temp.c60_theory('PS2', $md$## Learning Outcomes

Sau bài học, bạn có thể:

1. Tuân thủ giới hạn số từ trong đề (ONE WORD ONLY, NO MORE THAN TWO WORDS).
2. Kiểm tra số ít, số nhiều và dạng từ sau khi điền.
3. Chọn phần cốt lõi của một cụm danh từ.

## Đọc đúng giới hạn

| Đề ghi | Được điền |
| --- | --- |
| ONE WORD ONLY | đúng 1 từ |
| NO MORE THAN TWO WORDS | 1 hoặc 2 từ |
| ONE WORD AND/OR A NUMBER | 1 từ, 1 số, hoặc cả hai |

Từ có gạch nối (*well-known*) tính là một từ; số viết bằng chữ số tính là một số.

## Cách làm từng bước

1. Đọc giới hạn trước khi đọc câu hỏi.
2. Tìm thông tin trong bài như dạng Sentence Completion.
3. Nếu cụm trong bài dài hơn giới hạn, giữ lại danh từ chính và bỏ tính từ không cần thiết.
4. Đọc lại câu: *several* cần danh từ số nhiều, *a* cần danh từ số ít.

## Ví dụ

Bài: *"The wall is made of red brick."* Đề: ONE WORD ONLY. *The wall is made of ______.* → **brick**. "Red brick" là hai từ nên sai.

## Lỗi thường gặp

- Điền đúng nghĩa nhưng vượt số từ.
- Thiếu hoặc thừa đuôi -s.
- Thêm mạo từ "the" làm vượt giới hạn.

> **IELTS Note:** Một đáp án vượt giới hạn số từ bị tính sai hoàn toàn, dù nội dung đúng.$md$);

SELECT pg_temp.c60_theory('R60-1', $md$## Learning Outcomes

Sau bài học, bạn có thể:

1. Skim một bài đọc IELTS để nắm cấu trúc trong 2–3 phút.
2. Dùng từ dẫn ý (signposting) làm bản đồ của bài.
3. Định vị nhanh đoạn chứa thông tin khi làm câu hỏi.

## Cấu trúc thường gặp

- **Đoạn mở:** giới thiệu vấn đề hoặc chủ đề.
- **Các đoạn giữa:** từng yếu tố, nguyên nhân hoặc lý do.
- **Đoạn cuối:** kết luận, giải pháp hoặc dự đoán.

## Cách skim từng bước

1. Đọc tiêu đề và câu đầu của bài.
2. Đọc câu đầu (và câu cuối nếu cần) của mỗi đoạn.
3. Ghi 2–3 từ khóa bên cạnh mỗi đoạn.
4. Chú ý từ dẫn ý: *The first factor, Another reason, In contrast, Finally*.

## Ví dụ

*A. Why do some children walk to school while others are driven? B. The first factor is distance… C. Another reason is safety… D. Finally, habits matter…*

→ Cấu trúc: câu hỏi mở đầu + ba yếu tố. Câu hỏi về "safety" → đến thẳng đoạn C.

## Từ dẫn ý theo chức năng

| Chức năng | Từ |
| --- | --- |
| liệt kê | first, another, finally |
| đối lập | however, in contrast |
| kết luận | overall, in conclusion |

## Lỗi thường gặp

- Đọc kỹ mọi câu ngay từ đầu.
- Dừng lại tra từ mới khi đang skim.

> **IELTS Note:** Với 60 phút cho 40 câu, dành khoảng 3 phút skim mỗi bài giúp tiết kiệm thời gian tìm thông tin về sau.$md$);

SELECT pg_temp.c60_theory('R60-2', $md$## Learning Outcomes

Sau bài học, bạn có thể:

1. Hoàn thành đoạn tóm tắt (summary completion) bằng từ trong bài hoặc từ danh sách.
2. Đoán từ loại cần điền từ ngữ pháp của câu.
3. Tìm phần bài đọc tương ứng nhờ từ đồng nghĩa.

## Cách làm từng bước

1. **Đọc cả đoạn tóm tắt trước** để nắm ý chung; tóm tắt thường đi theo thứ tự bài.
2. **Đoán từ loại** cho mỗi chỗ trống: sau "the" là danh từ, sau "very" là tính từ, sau "can" là động từ nguyên mẫu.
3. **Tìm phần bài tương ứng** bằng từ đồng nghĩa của các từ quanh chỗ trống.
4. **Chép đúng từ** (nếu lấy từ bài) hoặc **loại trước từ sai từ loại** (nếu chọn từ danh sách).
5. **Đọc lại cả câu** sau khi điền.

## Ví dụ

Bài: *"Mangrove forests protect coastlines from storms."*

Tóm tắt: *Mangroves shield the ______ from bad weather.* → **coastlines**. "Protect" = "shield", "storms" = "bad weather".

## Hai kiểu đề

| Kiểu | Lưu ý |
| --- | --- |
| lấy từ trong bài | đúng giới hạn số từ, chép đúng chính tả |
| chọn từ danh sách | danh sách có từ thừa và từ cùng nghĩa nhưng sai từ loại |

## Lỗi thường gặp

- Điền từ không có trong bài.
- Bỏ qua ngữ pháp: điền tính từ vào chỗ cần danh từ.

> **IELTS Note:** Tiêu đề của đoạn tóm tắt cho biết nó tóm tắt phần nào của bài; đọc nó trước để không tìm sai chỗ.$md$);

SELECT pg_temp.c60_theory('L60-1', $md$## Learning Outcomes

Sau bài học, bạn có thể:

1. Hoàn thành form, ghi chú và bảng (note completion) khi nghe.
2. Dùng tiêu đề ghi chú để theo dõi thứ tự bài nói.
3. Nhận ra thông tin bị loại hoặc bị thay thế.

## Cách làm từng bước

1. **Đọc tiêu đề và các dòng ghi chú:** chúng cho biết bài nói đi theo thứ tự nào.
2. **Đoán từ loại và loại thông tin** cho mỗi chỗ trống: danh từ, số, ngày, tên.
3. **Nghe từ khóa của tiêu đề** để biết bài nói đã chuyển sang phần nào.
4. **Chú ý thông tin bị loại:** *"The roof was repaired, but the biggest change is the climbing wall."*
5. **Viết đúng chính tả và giới hạn số từ** (thường ONE WORD AND/OR A NUMBER).

## Ví dụ

Ghi chú: *Biggest change at the sports centre: ______*

Bài nghe: *"We've repaired the roof, but the biggest change is the new climbing wall."* → **climbing wall** (nếu được hai từ).

## Dạng ghi chú hay gặp

| Dòng ghi chú | Cần nghe |
| --- | --- |
| Opening hours: ___ | giờ |
| Cost: £___ | số |
| Bring: ___ | danh từ |

## Lỗi thường gặp

- Ghi "roof" vì nghe trước.
- Viết sai chính tả từ quen thuộc.

> **IELTS Note:** Đáp án sai chính tả bị tính là sai; dành 30 giây cuối mỗi phần để kiểm tra lại.$md$);

SELECT pg_temp.c60_theory('L60-2', $md$## Learning Outcomes

Sau bài học, bạn có thể:

1. Nhận ra từ dẫn ý (signposting) trong bài nói và bài giảng.
2. Dùng từ dẫn ý để biết mình đang ở câu hỏi nào.
3. Bắt thông tin quan trọng sau từ đối lập.

## Từ dẫn ý theo chức năng

| Chức năng | Ví dụ |
| --- | --- |
| thời gian, thứ tự | first, later, after that, in winter |
| thêm ý | also, in addition, another thing |
| đối lập | but, however, on the other hand |
| nhược điểm, ưu điểm | the main drawback is, the advantage is |
| kết luận | so, to sum up |

## Cách làm từng bước

1. Đọc câu hỏi, đoán từ dẫn ý có thể mở đầu mỗi ý: câu hỏi về "drawback" → chờ *the main problem / the downside*.
2. Khi nghe từ dẫn ý, chuyển sự chú ý sang câu hỏi tương ứng.
3. Sau *but, however*, thông tin quan trọng hay đáp án thường xuất hiện ngay.

## Ví dụ

*"The new library is bright and spacious. The main drawback, however, is the noise from the road."*

Câu hỏi: *What is the main disadvantage?* → **the noise**.

## Lỗi thường gặp

- Bỏ lỡ từ dẫn ý nên ghi nhầm câu hỏi.
- Ghi ưu điểm khi đề hỏi nhược điểm.

> **IELTS Note:** Part 4 Listening là bài giảng không có nghỉ giữa chừng; từ dẫn ý là cách duy nhất để biết bài chuyển sang ý mới.$md$);

SELECT pg_temp.c60_theory('W60-3', $md$## Learning Outcomes

Sau bài học, bạn có thể:

1. Viết đoạn văn có các câu nối với nhau rõ ràng.
2. Dùng từ thay thế và đại từ để tránh lặp.
3. Dùng từ nối vừa đủ, đúng chức năng.

## Công cụ liên kết

- **Từ thay thế:** *this, these, such*. *"Many students work part-time. **This** helps them gain experience."*
- **Đại từ:** *they, it, them* chỉ rõ một danh từ đứng trước.
- **Từ đồng nghĩa:** *students → young people → learners*.
- **Từ nối:** *however, as a result, for example*, chỉ dùng khi cần.

## Cách viết từng bước

1. Mở đoạn bằng câu chủ đề.
2. Mỗi câu sau bắt đầu bằng **thông tin đã biết** (nhắc lại ý câu trước) và kết thúc bằng **thông tin mới**.
3. Kiểm tra mỗi đại từ: người đọc có biết ngay nó chỉ cái gì không?

## Ví dụ

*Many students work part-time. This helps them gain experience. However, such jobs can also take time away from their studies.*

→ "This" = việc đi làm thêm; "them" = students; "such jobs" = part-time work.

## Lỗi thường gặp

- Đại từ không rõ chỉ cái gì: *"Parents and teachers disagree, and they…"*
- Nhồi *Moreover, Furthermore* vào mọi câu.
- Lặp nguyên một danh từ nhiều lần.

> **IELTS Note:** Coherence and Cohesion đánh giá liên kết tự nhiên. Dùng tham chiếu (this, these) đúng chỗ thường được đánh giá cao hơn dùng nhiều từ nối.$md$);

SELECT pg_temp.c60_theory('T2_W', $md$## Learning Outcomes

Sau bài học, bạn có thể:

1. Viết bài Task 2 dạng bàn hai quan điểm (discuss both views).
2. Tách mỗi quan điểm vào một đoạn riêng.
3. Nêu rõ ý kiến của bạn trong mở bài và kết bài.

## Cấu trúc

- **Mở bài:** diễn đạt lại đề + câu nêu ý kiến của bạn.
- **Thân bài 1:** quan điểm thứ nhất, lý do và ví dụ.
- **Thân bài 2:** quan điểm thứ hai, mở bằng *On the other hand*.
- **Kết bài:** tóm tắt hai phía và nhắc lại ý kiến.

## Ví dụ

Đề: *Some people think forests should be opened to tourists, while others believe they should be protected from visitors. Discuss both views and give your opinion.*

*On the one hand, forest tourism brings money to rural areas. On the other hand, large numbers of visitors can damage trees and disturb wildlife.*

→ Hai quan điểm được tách rõ bằng từ nối.

## Useful Language

- *Some people argue that…*, *Supporters of this view claim…*
- *Others believe…*, *Opponents point out that…*
- *In my opinion, the benefits outweigh the drawbacks.*

## Vocabulary Core

| Từ | Nghĩa |
| --- | --- |
| eco-tourism | du lịch sinh thái |
| wildlife | động vật hoang dã |
| conservation | bảo tồn |

## Lỗi thường gặp

- Chỉ bàn một phía.
- Quên nêu ý kiến riêng.

> **IELTS Note:** Đề "Discuss both views and give your opinion" có hai yêu cầu; thiếu một trong hai thì Task Response bị giới hạn.$md$);

SELECT pg_temp.c60_theory('W60-6', $md$## Learning Outcomes

Sau bài học, bạn có thể:

1. Ghép một bài Task 2 thảo luận hai quan điểm trên 250 từ.
2. Cân bằng độ dài hai đoạn thân bài.
3. Liên kết các đoạn bằng từ nối và tham chiếu.

## Dàn ý bốn đoạn

1. **Mở bài:** diễn đạt lại đề, nói rằng bài sẽ bàn cả hai phía, nêu ý kiến của bạn.
2. **Thân bài 1:** quan điểm thứ nhất → lý do → ví dụ.
3. **Thân bài 2:** quan điểm thứ hai, mở bằng từ nối đối lập → lý do → ví dụ. Thường đặt quan điểm bạn đồng ý ở đoạn này.
4. **Kết bài:** tóm tắt hai phía, nhắc lại ý kiến, không thêm ý mới.

## Ví dụ

Đề: *Some people think children should start learning a foreign language at primary school, while others think it is better to begin at secondary school.*

*Some argue that older children learn grammar more efficiently. On the other hand, many experts claim that young children learn languages more naturally. In my view, an early start is more beneficial.*

## Quy trình 40 phút

- 5 phút: dàn ý hai quan điểm và ý kiến riêng.
- 30 phút: viết, mỗi thân bài khoảng 90 từ.
- 5 phút: kiểm tra từ nối và lỗi ngữ pháp.

## Lỗi thường gặp

- Một đoạn thân bài rất dài, đoạn kia chỉ hai câu.
- Ý kiến ở mở bài khác ý kiến ở kết bài.

> **IELTS Note:** Bạn có thể đồng ý một phần với cả hai phía, miễn là ý kiến đó được nói rõ và nhất quán.$md$);

SELECT pg_temp.c60_theory('S6-1', $md$## Learning Outcomes

Sau bài học, bạn có thể:

1. Trả lời câu hỏi Speaking Part 1 bằng 2–3 câu thay vì một từ.
2. Mở rộng câu trả lời theo khung: trả lời thẳng → lý do → ví dụ.
3. Nói tự nhiên, không học thuộc.

## Part 1 là gì?

Giám khảo hỏi 10–12 câu ngắn về bản thân và chủ đề quen thuộc (việc học, sở thích, quê hương) trong 4–5 phút. Mỗi câu trả lời khoảng **15–25 giây** là vừa.

## Khung trả lời

1. **Trả lời thẳng:** Yes / No / It depends.
2. **Lý do:** because…, since…
3. **Ví dụ hoặc chi tiết:** For example…, Last weekend…

## Ví dụ

**Q:** *Do you like cooking?*

*Yes, I love cooking, because it relaxes me after a long day. For example, I usually make soup for my family at weekends.*

→ Thẳng, lý do, ví dụ.

## Cụm mở rộng hữu ích

- *To be honest, …*
- *The main reason is that…*
- *Especially when…*

## Lỗi thường gặp

- Trả lời chỉ một từ: *"Yes."*
- Nói quá dài như Part 2, giám khảo phải ngắt lời.
- Lặp lại nguyên câu hỏi trong câu trả lời.

> **IELTS Note:** Fluency and Coherence chấm khả năng nói liền mạch; câu trả lời có lý do và ví dụ cho thấy bạn mở rộng ý được.$md$);

SELECT pg_temp.c60_theory('S6-2', $md$## Learning Outcomes

Sau bài học, bạn có thể:

1. Dùng một phút chuẩn bị để ghi từ khóa cho cue card.
2. Nói liên tục khoảng hai phút theo các gạch đầu dòng.
3. Mở rộng bằng chi tiết, cảm xúc và ví dụ.

## Part 2 là gì?

Bạn nhận một cue card gồm chủ đề, 3–4 gạch đầu dòng và câu "and explain…". Bạn có **1 phút chuẩn bị** và nói **1–2 phút**.

## Cách làm từng bước

1. **Chuẩn bị (1 phút):** ghi 3–4 từ khóa cho mỗi gạch đầu dòng, không viết câu.
2. **Mở bài:** một câu nêu rõ chủ đề.
3. **Thân bài:** đi theo thứ tự các gạch đầu dòng, mỗi ý 20–30 giây.
4. **Phần "explain":** nói lý do và cảm xúc, đây là phần dài nhất.
5. **Kết:** một câu cảm nhận.

## Ví dụ

Cue card: *Describe a place you like to visit.*

*I'd like to talk about a small park near my house, which I visit every Sunday morning.*

## Cụm hữu ích

- *What I like most about it is…*
- *It reminds me of…*
- *The reason it means so much to me is…*

## Lỗi thường gặp

- Dừng sau 40 giây.
- Ghi chú cả câu nên hết thời gian chuẩn bị.

> **IELTS Note:** Giám khảo sẽ ngắt lời khi hết thời gian; nói đến khi được ngắt là dấu hiệu tốt cho Fluency.$md$);

SELECT pg_temp.c60_theory('S6-3', $md$## Learning Outcomes

Sau bài học, bạn có thể:

1. Trả lời câu hỏi Part 3 bằng ý kiến có lý do.
2. Mở rộng sang xã hội, không chỉ nói về bản thân.
3. So sánh quá khứ, hiện tại và đưa dự đoán.

## Part 3 là gì?

Giám khảo hỏi 4–6 câu trừu tượng liên quan đến chủ đề Part 2, trong 4–5 phút. Mỗi câu trả lời nên dài **30–45 giây**.

## Khung trả lời

1. **Ý kiến:** *I think…, In my opinion…*
2. **Lý do:** *mainly because…*
3. **Ví dụ từ xã hội:** *For instance, in many Vietnamese cities…*
4. **Kết quả hoặc so sánh:** *which means…, compared with the past…*

## Ví dụ

**Q:** *Do cities need more parks?*

*I think they do, mainly because people in big cities have little space to exercise. For instance, in Hanoi many people jog on busy pavements, which is not very safe.*

## Kiểu câu hỏi hay gặp

| Kiểu | Cụm gợi ý |
| --- | --- |
| ý kiến | From my point of view… |
| so sánh | Compared with the past… |
| tương lai | In the future, it is likely that… |

## Lỗi thường gặp

- Chỉ kể chuyện cá nhân.
- Trả lời quá ngắn, không có lý do.

> **IELTS Note:** Part 3 là nơi thể hiện band 6.0 trở lên: lập luận rõ ràng, từ vựng trừu tượng và câu phức.$md$);

SELECT pg_temp.c60_theory('S6-4', $md$## Learning Outcomes

Sau bài học, bạn có thể:

1. Trả lời các câu hỏi mở đầu về việc học, công việc và quê hương.
2. Thêm một chi tiết cụ thể vào mỗi câu trả lời.
3. Dùng các cụm giới thiệu tự nhiên.

## Câu hỏi hay gặp

- *Do you work or are you a student?*
- *Where is your hometown?*
- *What do you like most about your hometown?*

## Khung trả lời

1. **Trả lời thẳng.**
2. **Thêm chi tiết:** nơi chốn, ngành học, đặc điểm.
3. **Lý do hoặc cảm nhận:** dùng *because*, *which is why*.

## Ví dụ

**Q:** *Do you work or are you a student?*

*I'm a second-year student, majoring in marketing at a university in Hanoi. I chose it because I enjoy working with people.*

**Q:** *What do you like about your hometown?*

*What I like most about it is the food. There are lots of cheap street stalls, so you can eat well every day.*

## Cụm hữu ích

- *I'm currently…*, *I come from…*, *It's a small city in the north of Vietnam.*
- *What I like most about it is…*

## Lỗi thường gặp

- Trả lời một từ: *"Student."*
- Đọc thuộc lòng một đoạn giới thiệu dài.
- Dùng sai thì: *I am study* thay cho *I study / I'm studying*.

> **IELTS Note:** Vài câu đầu giúp bạn bớt căng thẳng; trả lời tự nhiên và đủ ý để tạo ấn tượng tốt ngay từ đầu.$md$);

SELECT pg_temp.c60_theory('S6-5', $md$## Learning Outcomes

Sau bài học, bạn có thể:

1. Nói về thói quen và sở thích với tần suất cụ thể.
2. Dùng trạng từ tần suất đúng vị trí.
3. Thay "I like" bằng các cụm đa dạng hơn.

## Grammar Core

- **Trạng từ tần suất** đứng trước động từ chính, sau "be": *I usually get up at six. I'm always busy on Mondays.*
- **Cụm tần suất** đứng cuối câu: *three times a week, every evening, once in a while.*

## Thay cho "I like"

| Cụm | Mức độ |
| --- | --- |
| I'm really into… | rất thích |
| I'm keen on… | thích |
| I'm a big fan of… | rất thích |
| I don't mind… | không phiền |
| I'm not a big fan of… | không thích lắm |

## Khung trả lời

1. Trả lời thẳng.
2. Nói tần suất.
3. Lý do hoặc ví dụ.

## Ví dụ

**Q:** *Do you do any sport?*

*Yes, I'm really into jogging. I usually go before breakfast, about three times a week, because it wakes me up and helps me focus in class.*

## Lỗi thường gặp

- Đặt trạng từ sai chỗ: ~~I go usually~~.
- Dùng "I like" trong mọi câu.
- Quên chia động từ ngôi thứ ba: ~~My brother play football~~ → *My brother plays football*.

> **IELTS Note:** Lexical Resource đánh giá sự đa dạng; dùng 2–3 cụm thay cho "I like" là cách dễ nhất để cải thiện.$md$);

SELECT pg_temp.c60_theory('S6-6', $md$## Learning Outcomes

Sau bài học, bạn có thể:

1. Chọn đúng thì theo câu hỏi của giám khảo.
2. Nói về trải nghiệm đã qua, hiện tại và kế hoạch.
3. Kết hợp nhiều thì trong một câu trả lời.

## Grammar Core

| Câu hỏi | Thì | Ví dụ |
| --- | --- | --- |
| What did you do last weekend? | quá khứ đơn | I visited my grandparents. |
| Have you ever…? | hiện tại hoàn thành | I've been to Da Nang twice. |
| What do you usually…? | hiện tại đơn | I usually stay at home. |
| What are your plans…? | be going to / be planning to | I'm going to… |

## Cách làm

1. Nghe kỹ thì của câu hỏi.
2. Trả lời bằng cùng thì đó.
3. Mở rộng bằng một thì khác khi tự nhiên.

## Ví dụ

**Q:** *Are you planning to take any exams?*

*Yes, I'm planning to take the IELTS test in June, so I'm going to practise speaking every day. I took a mock test last month and got 5.5.*

→ Kế hoạch (be planning to, be going to) + quá khứ đơn (took).

## Lỗi thường gặp

- Dùng hiện tại cho việc đã qua: ~~Last weekend I go~~.
- Dùng quá khứ đơn với "ever": ~~Did you ever~~ → *Have you ever*.
- Quên "to" sau "planning".

> **IELTS Note:** Grammatical Range and Accuracy cần cả sự chính xác lẫn đa dạng; kết hợp 2–3 thì một cách tự nhiên là dấu hiệu band 6.0.$md$);

SELECT pg_temp.c60_theory('S6-7', $md$## Learning Outcomes

Sau bài học, bạn có thể:

1. Xử lý câu hỏi lạ mà không im lặng.
2. Dùng cụm kéo dài thời gian tự nhiên.
3. Trả lời thật lòng khi ít trải nghiệm về chủ đề.

## Cụm kéo dài thời gian

| Cụm | Dùng khi |
| --- | --- |
| That's an interesting question. | câu hỏi bất ngờ |
| Let me think… | cần vài giây |
| I've never really thought about it, but… | chưa nghĩ tới |
| To be honest, I'm not sure, but I guess… | không chắc |

## Cách làm

1. Dùng **một** cụm ngắn (2–3 giây).
2. Trả lời thẳng, kể cả khi câu trả lời là "not really".
3. Thêm một chi tiết hoặc lý do.
4. Đổi cụm theo từng câu, không lặp một cụm.

## Ví dụ

**Q:** *Do you often look at the sky?*

*That's an interesting question. Let me think… Actually, I do like looking at clouds on my way home, especially when the sunset turns them orange.*

**Q:** *Do you like birds?*

*To be honest, I've never really thought about it, but I enjoy hearing them in the morning.*

## Lỗi thường gặp

- Im lặng lâu hoặc nói "um" liên tục.
- Dùng một cụm cho mọi câu hỏi.
- Nói "I don't know" rồi dừng.

> **IELTS Note:** Giám khảo không chấm ý kiến đúng hay sai, chỉ chấm cách bạn nói. Một câu trả lời đơn giản, trôi chảy tốt hơn một khoảng lặng.$md$);

SELECT pg_temp.c60_theory('S6-8', $md$## Learning Outcomes

Sau bài học, bạn có thể:

1. Đọc nhanh cue card và hiểu từng yêu cầu.
2. Chọn câu chuyện dễ nói lâu nhất.
3. Ghi từ khóa hiệu quả trong một phút.

## Cấu trúc cue card

- **Chủ đề:** *Describe a trip you enjoyed.*
- **3–4 gạch đầu dòng:** *where, who with, what you did.*
- **"and explain…":** *why you enjoyed it.* Đây là phần lý do và cảm xúc.

## Chọn câu chuyện

1. Chọn trải nghiệm bạn **nhớ rõ chi tiết**, không cần ấn tượng nhất.
2. Có thể chọn câu chuyện dùng được cho nhiều cue card (một chuyến đi, một người bạn).
3. Quyết định trong 10 giây đầu, đừng đổi ý.

## Ghi chú trong 1 phút

| Gạch đầu dòng | Từ khóa |
| --- | --- |
| where | Sapa, mountains |
| who | cousin Minh |
| what | trekking, rice fields |
| explain | proud, first long walk |

## Ví dụ

*Notes for a trip: where – Sapa; who – cousin; what – trekking; feeling – proud.*

Từ những từ khóa này, bạn có thể nói mỗi ý 20–30 giây.

## Lỗi thường gặp

- Viết câu hoàn chỉnh nên không kịp ghi hết ý.
- Bỏ qua phần "explain".
- Chọn câu chuyện chưa từng trải qua nên thiếu chi tiết.

> **IELTS Note:** Bạn được giữ cue card và giấy ghi chú khi nói; hãy liếc vào từ khóa để không bị lạc ý.$md$);

SELECT pg_temp.c60_theory('S6-9', $md$## Learning Outcomes

Sau bài học, bạn có thể:

1. Mở bài Part 2 bằng một câu nêu rõ chủ đề.
2. Triển khai lần lượt từng gạch đầu dòng.
3. Dùng từ dẫn để chuyển ý mạch lạc.

## Cách làm từng bước

1. **Câu mở:** *I'd like to talk about…* + một chi tiết nhận diện.
2. **Gạch đầu dòng 1–3:** mỗi ý 2–3 câu, có chi tiết cụ thể.
3. **Phần "explain":** lý do, cảm xúc, ý nghĩa với bạn.
4. **Câu kết** ngắn.

## Từ dẫn khi chuyển ý

| Chức năng | Cụm |
| --- | --- |
| bắt đầu | To begin with, …; First of all, … |
| chuyển ý | Moving on to…; As for… |
| nhấn mạnh | What made it special for me was… |
| kết | All in all, … |

## Ví dụ

Cue card: *Describe a teacher who influenced you.*

*I'd like to talk about my English teacher in secondary school, Mrs Lan, who changed how I see learning. To begin with, she was always patient… Moving on to how she taught, she used songs and games… What made her special for me was that she believed in me.*

## Lỗi thường gặp

- Mở bài dài dòng, nhắc lại cả cue card.
- Nhảy cóc giữa các ý, người nghe khó theo dõi.
- Lặp "and then" liên tục.

> **IELTS Note:** Coherence trong Speaking là người nghe theo kịp mạch chuyện; từ dẫn là "biển chỉ đường" cho giám khảo.$md$);

SELECT pg_temp.c60_theory('S6-10', $md$## Learning Outcomes

Sau bài học, bạn có thể:

1. Kể chuyện trong Part 2 bằng các thì quá khứ chính xác.
2. Phân biệt sự kiện chính và bối cảnh.
3. Nối các sự kiện bằng từ chỉ thời gian.

## Grammar Core

- **Quá khứ đơn** cho sự kiện chính: *We arrived at noon.*
- **Quá khứ tiếp diễn** cho bối cảnh: *It was raining and we were waiting for the bus…*
- **Quá khứ hoàn thành** cho việc xảy ra trước: *By the time we arrived, the film had started.*
- **Used to** cho thói quen cũ: *I used to visit her every summer.*

## Từ nối thời gian

| Thứ tự | Cụm |
| --- | --- |
| mở đầu | At first, In the beginning |
| tiếp theo | After that, Then, Later |
| cùng lúc | While, Meanwhile |
| kết | Eventually, In the end |

## Ví dụ

*It was raining and we were waiting for the bus when we saw an old friend from primary school. We hadn't met for ten years, so at first I didn't recognise him. After that, we went to a café and talked for hours.*

## Lỗi thường gặp

- Kể toàn bằng hiện tại: ~~Yesterday I go~~.
- Sai động từ bất quy tắc: ~~buyed~~ → *bought*, ~~meeted~~ → *met*.
- Lặp "and then" thay vì đổi từ nối.

> **IELTS Note:** Câu kết hợp quá khứ tiếp diễn và quá khứ đơn (*was doing… when…*) là cấu trúc phức đơn giản giúp tăng điểm ngữ pháp.$md$);

SELECT pg_temp.c60_theory('S6-11', $md$## Learning Outcomes

Sau bài học, bạn có thể:

1. Kết bài Part 2 bằng cảm nhận hoặc điều rút ra.
2. Trả lời ngắn gọn câu hỏi phụ sau bài nói.
3. Biết khi nào dừng.

## Kết bài

Đừng dừng đột ngột hay nói "That's all". Hãy kết bằng:

- **Cảm nhận:** *Looking back, it was one of the best days of my life.*
- **Điều rút ra:** *It taught me to be more independent.*
- **Mong muốn:** *I'd love to go there again one day.*

## Câu hỏi phụ (rounding-off questions)

Sau bài nói, giám khảo có thể hỏi 1–2 câu ngắn:

- *Would you recommend it to others?*
- *Do your friends feel the same?*

Trả lời **1–2 câu**, có lý do, không nói thêm hai phút.

## Ví dụ

*Looking back, it was the trip that taught me to be more independent, and I'd love to go again.*

**Q:** *Would you recommend Sapa to others?*

*Definitely, especially for people who enjoy walking, because the views are amazing.*

## Khi giám khảo ngắt lời

Khi nghe *"Thank you"*, hãy dừng ngay, kể cả khi chưa nói xong câu. Bị ngắt lời không làm mất điểm.

## Lỗi thường gặp

- Kết bằng "That's all" hoặc "Finish".
- Trả lời câu hỏi phụ quá dài.

> **IELTS Note:** Một câu kết rõ ràng giúp bài nói có cấu trúc trọn vẹn, tốt cho tiêu chí Fluency and Coherence.$md$);

SELECT pg_temp.c60_theory('S6-12', $md$## Learning Outcomes

Sau bài học, bạn có thể:

1. Nêu ý kiến của mình trong Part 3 một cách rõ ràng.
2. Giải thích bằng lý do và ví dụ cụ thể.
3. Mở rộng câu trả lời bằng kết quả hoặc hệ quả.

## Khung trả lời

1. **Ý kiến:** *From my point of view, …*
2. **Lý do:** *mainly because…*
3. **Ví dụ:** *For instance, …*
4. **Kết quả:** *which means…, as a result…*

## Cụm nêu ý kiến

| Mức độ | Cụm |
| --- | --- |
| chắc chắn | I strongly believe that… |
| trung lập | I'd say that…, I tend to think… |
| thận trọng | It seems to me that… |

## Ví dụ

**Q:** *Should cities build more parks?*

*From my point of view, they should, mainly because people in big cities have very little space to exercise. For instance, many people in Ho Chi Minh City jog on the pavement next to heavy traffic, which means they breathe in a lot of polluted air.*

→ Ý kiến → lý do → ví dụ → kết quả.

## Lỗi thường gặp

- Nêu ý kiến rồi dừng, không giải thích.
- Ví dụ quá chung chung: *"many people think so"*.
- Dùng "I think" ở mọi câu.

> **IELTS Note:** Câu hỏi Part 3 không có đáp án đúng; giám khảo chấm khả năng lập luận và ngôn ngữ, không chấm ý kiến.$md$);

SELECT pg_temp.c60_theory('S6-13', $md$## Learning Outcomes

Sau bài học, bạn có thể:

1. So sánh cuộc sống xưa và nay trong Part 3.
2. Dùng "used to" và từ nối đối lập chính xác.
3. Nhấn mức độ khi so sánh.

## Grammar Core

- **Used to + động từ nguyên mẫu:** thói quen trong quá khứ. *People used to write letters.*
- **Hiện tại đơn / hiện tại hoàn thành** cho ngày nay: *Nowadays people send messages. Communication has become much faster.*
- **Whereas / while** nối hai vế đối lập: *…, whereas nowadays…*
- **Nhấn so sánh:** *far / much / a lot* (nhiều), *slightly / a bit* (một chút) + so sánh hơn.

## Khung trả lời

1. Nói về quá khứ.
2. Nói về hiện tại bằng từ đối lập.
3. Giải thích nguyên nhân thay đổi.
4. Nhận xét: tốt hơn hay tệ hơn?

## Ví dụ

**Q:** *How has communication changed?*

*In the past people used to write letters, whereas nowadays they mostly send messages. This is mainly because smartphones are much cheaper than before. Communication is far faster now, but perhaps slightly less personal.*

## Lỗi thường gặp

- ~~use to~~ thiếu "d", hoặc ~~used to went~~.
- ~~more faster~~ → *much faster*.
- Chỉ nói hiện tại, quên phần quá khứ.

> **IELTS Note:** Câu hỏi "How has… changed?" rất hay gặp trong Part 3; chuẩn bị sẵn khung so sánh giúp bạn trả lời trôi chảy.$md$);

SELECT pg_temp.c60_theory('S6-14', $md$## Learning Outcomes

Sau bài học, bạn có thể:

1. Dự đoán tương lai một cách thận trọng.
2. Đề xuất giải pháp cho vấn đề xã hội.
3. Dùng câu điều kiện loại 2 cho tình huống giả định.

## Dự đoán thận trọng

| Mức chắc chắn | Cụm |
| --- | --- |
| cao | will definitely, is bound to |
| trung bình | is likely to, will probably |
| thấp | might, could, may |

*In the future, more people are likely to work from home.*

## Đề xuất giải pháp

- *One way to tackle this would be to…*
- *The government could…*
- *It would be a good idea to…*

## Điều kiện loại 2

**If + quá khứ đơn, would + động từ nguyên mẫu** cho tình huống giả định:

*If cities banned cars in the centre, the air would be cleaner.*

## Ví dụ

**Q:** *How can traffic in big cities be reduced?*

*One way to tackle this would be to improve public transport. If the government built more metro lines, fewer people would need to drive. In the future, traffic will probably get worse unless we act now.*

## Lỗi thường gặp

- Dự đoán quá chắc chắn: *"Everyone will…"*.
- ~~If the government would build~~ → *If the government built*.
- Chỉ nêu vấn đề, không đưa giải pháp.

> **IELTS Note:** Câu điều kiện và động từ khuyết thiếu (might, could) là cấu trúc phức mà giám khảo tìm khi cho band 6.0 trở lên ở tiêu chí ngữ pháp.$md$);

SELECT pg_temp.c60_theory('S6-15', $md$## Learning Outcomes

Sau bài học, bạn có thể:

1. Đồng ý hoặc phản biện ý kiến một cách lịch sự.
2. Thừa nhận phần đúng trước khi đưa quan điểm khác.
3. Trình bày hai mặt của vấn đề rồi kết luận.

## Cụm lịch sự

| Chức năng | Cụm |
| --- | --- |
| đồng ý | I completely agree. That's a good point. |
| đồng ý một phần | That's true to some extent, but… I partly agree, but… |
| phản biện | I'm not sure I entirely agree. I see it slightly differently. |
| nhượng bộ | Although…, it's true that… |

## Khung trả lời hai mặt

1. **Mặt thứ nhất:** *On the one hand, …*
2. **Mặt thứ hai:** *On the other hand, …*
3. **Kết luận:** *Overall, …*

## Ví dụ

**Q:** *Should children have mobile phones?*

*On the one hand, phones help children contact their parents in an emergency. On the other hand, they can distract them from studying. Overall, I think clear rules about when to use them are the best solution.*

## Lỗi thường gặp

- Nói thẳng *"You are wrong"* hay *"No, that's not true."*
- Chỉ đồng ý mà không giải thích.
- Trình bày hai mặt nhưng không kết luận.

> **IELTS Note:** Câu nhượng bộ (*Although…*, *While it's true that…*) cho thấy khả năng lập luận phức tạp, phù hợp với band 6.0–6.5.$md$);

SELECT pg_temp.c60_theory('S6-16', $md$## Learning Outcomes

Sau bài học, bạn có thể:

1. Học và dùng từ vựng theo cụm (collocation).
2. Chọn đúng động từ đi kèm: make, do, take, have.
3. Dùng từ vựng theo chủ đề quen thuộc của Speaking.

## Collocation là gì?

Collocation là những từ thường đi cùng nhau. Người bản ngữ nói *heavy traffic*, không nói ~~big traffic~~; *make a decision*, không nói ~~do a decision~~.

## Động từ hay nhầm

| make | do | take | have |
| --- | --- | --- | --- |
| a decision | research | a break | a rest |
| progress | homework | a photo | a chat |
| friends | exercise | part in | fun |

## Theo chủ đề

- **Học tập:** *meet a deadline, pass an exam, attend a lecture*
- **Thành phố:** *heavy traffic, public transport, crowded streets*
- **Sức khỏe:** *keep fit, a balanced diet, get enough sleep*

## Ví dụ

*I always take a break after an hour of studying, because it helps me concentrate. I also try to do some exercise in the evening to keep fit.*

## Cách học

1. Ghi cả cụm vào sổ, không ghi từ lẻ.
2. Đặt một câu về bản thân với mỗi cụm.
3. Ưu tiên cụm bạn dùng chắc chắn, không dùng từ quá trang trọng học thuộc.

## Lỗi thường gặp

- ~~do a mistake~~ → *make a mistake*.
- Dùng từ hiếm nhưng sai ngữ cảnh.

> **IELTS Note:** Lexical Resource band 6.0 cần "một số collocation ít phổ biến"; dùng đúng vài cụm tự nhiên tốt hơn nhiều từ khó mà sai.$md$);

SELECT pg_temp.c60_theory('S6-17', $md$## Learning Outcomes

Sau bài học, bạn có thể:

1. Tiếp tục nói khi quên một từ.
2. Mô tả điều mình muốn nói bằng từ đơn giản hơn (paraphrase).
3. Giữ sự trôi chảy thay vì im lặng.

## Cụm diễn đạt lại

| Mô tả | Cụm |
| --- | --- |
| nơi chốn | the place where you… |
| đồ vật | something you use to… |
| loại | a kind of…, a type of… |
| người | the person who… |
| hành động | it's when you… |

## Cách làm từng bước

1. Nhận ra mình quên từ: đừng dừng lại tìm.
2. Chọn một đặc điểm: công dụng, nơi chốn, hình dáng, người dùng.
3. Mô tả bằng cụm ở trên.
4. Nói tiếp ý chính của câu.

## Ví dụ

Quên từ *pharmacy*: *"I went to… the shop where you buy medicine."*

Quên từ *umbrella*: *"I forgot my… you know, the thing you use to keep dry when it rains."*

Quên từ *receptionist*: *"the person who answers the phone at a hotel."*

## Lỗi thường gặp

- Im lặng lâu hoặc nói "um" liên tục.
- Chuyển sang tiếng Việt.
- Hỏi giám khảo "How do you say…?"

> **IELTS Note:** Khả năng paraphrase là một tiêu chí của Lexical Resource. Mô tả trôi chảy khi quên từ có thể được đánh giá tốt hơn dùng đúng từ đó nhưng ngắt quãng.$md$);

SELECT pg_temp.c60_theory('S6-18', $md$## Learning Outcomes

Sau bài học, bạn có thể:

1. Đặt trọng âm từ đúng ở các từ nhiều âm tiết.
2. Nhận ra từ đổi trọng âm theo từ loại.
3. Nhấn đúng từ mang nghĩa trong câu.

## Trọng âm từ (word stress)

Mỗi từ nhiều âm tiết có **một âm tiết nhấn**: đọc to hơn, dài hơn, cao hơn.

| Từ | Trọng âm |
| --- | --- |
| photography | pho**TO**graphy |
| important | im**POR**tant |
| decision | de**CI**sion |
| environment | en**VI**ronment |

## Từ đổi trọng âm theo từ loại

| Danh từ | Động từ |
| --- | --- |
| **RE**cord | re**CORD** |
| **PRE**sent | pre**SENT** |
| **IN**crease | in**CREASE** |

## Trọng âm câu (sentence stress)

- **Nhấn:** danh từ, động từ chính, tính từ, trạng từ (từ mang nghĩa).
- **Đọc nhẹ:** *the, a, to, of, and, is* (từ chức năng).

## Ví dụ

*I **WANT** to **TRA**vel to a **QUI**et **BEACH** next **SUM**mer.*

## Cách luyện

1. Tra trọng âm trong từ điển khi học từ mới.
2. Ghi âm câu trả lời và nghe lại.
3. Đọc theo người bản ngữ (shadowing).

## Lỗi thường gặp

- Nhấn mọi âm tiết đều nhau.
- Đọc to cả "the", "to".

> **IELTS Note:** Pronunciation chiếm một phần tư điểm Speaking; trọng âm sai khiến giám khảo khó hiểu dù phát âm từng âm đúng.$md$);

SELECT pg_temp.c60_theory('S6-19', $md$## Learning Outcomes

Sau bài học, bạn có thể:

1. Nối âm giữa các từ để nói tự nhiên hơn.
2. Ngắt nghỉ sau mỗi nhóm ý.
3. Lên xuống giọng đúng ở câu khẳng định, câu hỏi và khi liệt kê.

## Nối âm (linking)

Phụ âm cuối của từ trước nối với nguyên âm đầu của từ sau:

- *pick it up* → "pi-ki-tup"
- *an apple* → "a-napple"
- *turn it off* → "tur-ni-toff"

## Ngắt nghỉ (pausing)

Ngắt sau mỗi nhóm ý, không ngắt giữa cụm:

*When I was a child | I used to live | in a small village | near the sea.*

## Ngữ điệu (intonation)

| Kiểu câu | Ngữ điệu |
| --- | --- |
| câu khẳng định | xuống giọng ở cuối ↘ |
| câu hỏi Yes/No | lên giọng ở cuối ↗ |
| câu hỏi Wh- | xuống giọng ↘ |
| liệt kê | lên ở các mục đầu, xuống ở mục cuối |

## Ví dụ

*I like tea ↗, coffee ↗ and juice ↘.*

*Do you like it ↗? What do you like most ↘?*

## Cách luyện

1. Nghe một câu mẫu, đánh dấu chỗ nối âm và ngắt nghỉ.
2. Đọc theo (shadowing) nhiều lần.
3. Ghi âm và so sánh.

## Lỗi thường gặp

- Đọc từng từ rời rạc như đọc chính tả.
- Giọng đều đều từ đầu đến cuối.

> **IELTS Note:** Band 6.0 Pronunciation yêu cầu dùng được một số đặc điểm như nối âm và ngữ điệu, dù chưa đều đặn.$md$);
