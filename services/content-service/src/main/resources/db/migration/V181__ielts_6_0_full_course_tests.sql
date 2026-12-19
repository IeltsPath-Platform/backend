-- IELTS 6.0 gets two full course tests (forms A and B) in place of the two six-question Reading checks. Each form has
-- Listening (two parts, 20 questions), Reading (two passages, 20 questions) and Writing (Task 1 and Task 2 essays shaped
-- like the 6.0 Writing topic tests). Speaking is left out: a course test runs as a COURSE_GATE attempt, which grades
-- objective questions and essays only and has no grader for recorded answers.
-- Learning gives a learner any published course test of the course in rotation, so the two Reading-only tests are
-- archived; an open assignment that still points at one of them moves to a full form the next time it is read.
-- Each Listening part has a new audio asset under listening/c60/ whose transcript is the TTS script; the mp3 files are
-- generated from text_content and uploaded separately. The Task 1 essays carry their data in the prompt, without a chart image.
-- This is AI-authored content: it requires review by an IELTS-qualified teacher before production use.

CREATE OR REPLACE FUNCTION pg_temp.ct_uuid(n INTEGER) RETURNS UUID LANGUAGE sql IMMUTABLE AS $fn$
    SELECT ('a1810000-0000-4000-8000-' || lpad(to_hex(n), 12, '0'))::uuid
$fn$;

CREATE OR REPLACE FUNCTION pg_temp.ct_abc(a TEXT, b TEXT, c TEXT) RETURNS JSONB LANGUAGE sql IMMUTABLE AS $fn$
    SELECT jsonb_build_array(jsonb_build_object('optionKey', 'A', 'content', a, 'sortOrder', 1),
                             jsonb_build_object('optionKey', 'B', 'content', b, 'sortOrder', 2),
                             jsonb_build_object('optionKey', 'C', 'content', c, 'sortOrder', 3))
$fn$;

CREATE OR REPLACE FUNCTION pg_temp.ct_tfng_options() RETURNS JSONB LANGUAGE sql IMMUTABLE AS $fn$
    SELECT '[{"optionKey": "TRUE", "content": "TRUE", "sortOrder": 1}, {"optionKey": "FALSE", "content": "FALSE", "sortOrder": 2}, {"optionKey": "NOT_GIVEN", "content": "NOT GIVEN", "sortOrder": 3}]'::jsonb
$fn$;

CREATE OR REPLACE FUNCTION pg_temp.ct_choice(correct TEXT) RETURNS JSONB LANGUAGE sql IMMUTABLE AS $fn$
    SELECT jsonb_build_object('type', 'CHOICE', 'correct', correct)
$fn$;

-- The usual TFNG error mapping, as Content adds it when an author saves a TFNG question.
CREATE OR REPLACE FUNCTION pg_temp.ct_tfng(correct TEXT) RETURNS JSONB LANGUAGE sql IMMUTABLE AS $fn$
    SELECT CASE correct
               WHEN 'FALSE' THEN '{"type": "CHOICE", "correct": "FALSE", "distractors": {"NOT_GIVEN": "TFNG_FALSE_AS_NG"}}'::jsonb
               WHEN 'NOT_GIVEN' THEN '{"type": "CHOICE", "correct": "NOT_GIVEN", "distractors": {"FALSE": "TFNG_NG_AS_FALSE"}}'::jsonb
               ELSE '{"type": "CHOICE", "correct": "TRUE"}'::jsonb END
$fn$;

CREATE OR REPLACE FUNCTION pg_temp.ct_fill(VARIADIC accepted TEXT[]) RETURNS JSONB LANGUAGE sql IMMUTABLE AS $fn$
    SELECT jsonb_build_object('type', 'FILL', 'accepted', to_jsonb(accepted))
$fn$;

CREATE OR REPLACE FUNCTION pg_temp.ct_fill1(VARIADIC accepted TEXT[]) RETURNS JSONB LANGUAGE sql IMMUTABLE AS $fn$
    SELECT jsonb_build_object('type', 'FILL', 'accepted', to_jsonb(accepted), 'maxWords', 1)
$fn$;

CREATE OR REPLACE FUNCTION pg_temp.ct_package(package_n INTEGER, version_n INTEGER, package_code TEXT, package_title TEXT)
    RETURNS UUID LANGUAGE plpgsql AS $fn$
BEGIN
    INSERT INTO content_packages (id, code, title, package_type, course_id, status)
    VALUES (pg_temp.ct_uuid(package_n), package_code, package_title, 'COURSE_TEST',
            '30000000-0000-4000-8000-000000000001', 'PUBLISHED');
    INSERT INTO content_package_versions (id, package_id, version_number, status, rules, schema_version, published_at)
    VALUES (pg_temp.ct_uuid(version_n), pg_temp.ct_uuid(package_n), 1, 'PUBLISHED', '{}', 1, CURRENT_TIMESTAMP);
    UPDATE content_packages SET current_published_version_id = pg_temp.ct_uuid(version_n) WHERE id = pg_temp.ct_uuid(package_n);
    RETURN pg_temp.ct_uuid(version_n);
END $fn$;

CREATE OR REPLACE FUNCTION pg_temp.ct_section(section_n INTEGER, version_id UUID, section_title TEXT, section_skill TEXT,
                                              section_sort INTEGER, section_part INTEGER, section_instructions TEXT)
    RETURNS UUID LANGUAGE plpgsql AS $fn$
BEGIN
    INSERT INTO content_sections (id, package_version_id, title, skill, sort_order, part_no, instructions)
    VALUES (pg_temp.ct_uuid(section_n), version_id, section_title, section_skill, section_sort, section_part, section_instructions);
    RETURN pg_temp.ct_uuid(section_n);
END $fn$;

-- An audio asset's duration is its spoken words (speaker labels left out) at about 2.6 words a second.
CREATE OR REPLACE FUNCTION pg_temp.ct_asset(asset_n INTEGER, link_n INTEGER, section_id UUID, kind TEXT, body TEXT,
                                            media TEXT) RETURNS VOID LANGUAGE plpgsql AS $fn$
DECLARE
    v_duration INTEGER;
BEGIN
    IF kind = 'AUDIO' THEN
        v_duration := round((array_length(regexp_split_to_array(trim(body), '\s+'), 1)
                             - array_length(regexp_split_to_array(trim(body), '\n'), 1)) / 2.6);
    END IF;
    INSERT INTO content_assets (id, asset_type, text_content, media_reference, duration_seconds, validation_status)
    VALUES (pg_temp.ct_uuid(asset_n), kind, body, media, v_duration, 'VALID');
    INSERT INTO content_asset_links (id, asset_id, section_id, sort_order)
    VALUES (pg_temp.ct_uuid(link_n), pg_temp.ct_uuid(asset_n), section_id, 0);
END $fn$;

-- One published question with its knowledge points, placed in a section. n numbers the question across this file.
CREATE OR REPLACE FUNCTION pg_temp.ct_item(section_id UUID, n INTEGER, item_sort INTEGER, qtype TEXT, qskill TEXT,
                                           stem_text TEXT, options_json JSONB, spec JSONB, explanation_text TEXT,
                                           hint_text TEXT, point_codes TEXT[]) RETURNS VOID LANGUAGE plpgsql AS $fn$
DECLARE
    v_question UUID := pg_temp.ct_uuid(65536 + n);
    v_version UUID := pg_temp.ct_uuid(131072 + n);
    v_number BIGINT;
    v_code TEXT;
    v_point UUID;
BEGIN
    UPDATE code_counters SET next_number = next_number + 1
    WHERE code_kind = 'QUESTION' AND scope_key = '' RETURNING next_number - 1 INTO v_number;
    INSERT INTO questions (id, question_type, skill, purpose, status, code, created_at)
    VALUES (v_question, qtype, qskill, 'LEARNING', 'PUBLISHED', 'Q-' || lpad(v_number::text, 6, '0'), clock_timestamp());
    INSERT INTO question_versions (id, question_id, version_number, stem, options, answer_spec, schema_version,
                                   explanation, hint, difficulty, status)
    VALUES (v_version, v_question, 1, stem_text, options_json, spec, 1, explanation_text, hint_text, 'MEDIUM', 'PUBLISHED');
    UPDATE questions SET current_published_version_id = v_version WHERE id = v_question;
    FOREACH v_code IN ARRAY point_codes LOOP
        SELECT id INTO STRICT v_point FROM knowledge_points WHERE code = v_code;
        INSERT INTO question_knowledge_points (question_version_id, knowledge_point_id, weight) VALUES (v_version, v_point, 1.0);
    END LOOP;
    INSERT INTO section_questions (id, section_id, question_version_id, sort_order, max_score)
    VALUES (pg_temp.ct_uuid(196608 + n), section_id, v_version, item_sort, 1.0);
END $fn$;

DO $seed$
DECLARE
    v_version UUID;
    s UUID;
    listening_intro CONSTANT TEXT := 'Nghe đoạn ghi âm và trả lời 10 câu hỏi theo thứ tự nội dung. Câu điền từ: viết đúng số từ mà câu hỏi yêu cầu; số có thể viết bằng chữ số.';
    reading_intro CONSTANT TEXT := 'Đọc đoạn văn và trả lời 10 câu hỏi. Nên dành khoảng 20 phút cho phần này. Câu điền từ: lấy đúng từ trong bài.';
    task1_intro CONSTANT TEXT := 'Dành khoảng 20 phút cho bài này. Viết ít nhất 150 từ.';
    task2_intro CONSTANT TEXT := 'Dành khoảng 40 phút cho bài này. Viết ít nhất 250 từ.';
BEGIN
    IF EXISTS (SELECT 1 FROM content_packages WHERE code IN ('C60-COURSE-TEST-A', 'C60-COURSE-TEST-B')) THEN RETURN; END IF;

    -- Learning rotates over every published course test of the course; only the full forms should be given from now on.
    UPDATE content_packages SET status = 'ARCHIVED', updated_at = CURRENT_TIMESTAMP
    WHERE package_type = 'COURSE_TEST' AND course_id = '30000000-0000-4000-8000-000000000001'
      AND code IN ('COURSE-5_5-READING', 'COURSE-5_5-READING-B') AND status <> 'ARCHIVED';

    -- =============================================================================================================
    -- Form A
    -- =============================================================================================================
    v_version := pg_temp.ct_package(1, 17, 'C60-COURSE-TEST-A', 'IELTS 6.0 final test A');

    -- Listening Part 1: joining a sports centre (dialogue)
    s := pg_temp.ct_section(272, v_version, 'Listening Part 1: Joining a sports centre', 'LISTENING', 1, 1, listening_intro);
    PERFORM pg_temp.ct_asset(528, 784, s, 'AUDIO', $t$Receptionist: Good morning, Greenfield Sports Centre. How can I help you?
Caller: Hi. I'd like to join the centre, and I was hoping you could tell me about membership.
Receptionist: Of course. I can take your details now. Could I have your full name, please?
Caller: Yes, it's Daniel Hartley.
Receptionist: How do you spell your surname?
Caller: H, A, R, T, L, E, Y.
Receptionist: Thank you. And your address?
Caller: It's 42 Mill Road, in Westbury.
Receptionist: Forty-two Mill Road, Westbury. Lovely. Now, we have three types of membership. The off-peak membership is twenty-five pounds a month, but you can only come before four in the afternoon on weekdays.
Caller: That won't work for me. I'm at work until five.
Receptionist: Then there's the standard membership, which is thirty-eight pounds a month and lets you use the gym and the pool at any time.
Caller: And the third one?
Receptionist: The premium membership is fifty-two pounds. It includes everything in the standard one, plus unlimited fitness classes.
Caller: I'm not really into classes. I'll go for the standard one.
Receptionist: Fine. There's also a one-off joining fee of fifteen pounds, but it's free if you join before the end of this month.
Caller: Great, I'll do it today, then. Is there anything I need to bring on my first visit?
Receptionist: Just a photo for your membership card. Oh, and everyone has to do a short induction with a trainer before using the gym.
Caller: How long does that take?
Receptionist: About forty minutes. The trainer shows you how to use the machines safely.
Caller: When can I book it?
Receptionist: We run inductions on Tuesday and Thursday evenings. Actually, Tuesday is full this week, so the earliest would be Thursday at half past six.
Caller: Thursday is fine.
Receptionist: Perfect. We'll see you on Thursday, then.$t$, 'listening/c60/course-a-part1.mp3');
    PERFORM pg_temp.ct_item(s, 1, 1, 'FILL_IN_BLANK', 'LISTENING', $t$Surname: Daniel ______. Write ONE WORD.$t$, NULL,
        pg_temp.ct_fill1('hartley'),
        $t$Người gọi đánh vần họ của mình: "H, A, R, T, L, E, Y" → Hartley. Nghe đánh vần cần ghi từng chữ cái, không đoán theo cách phát âm.$t$,
        NULL, ARRAY['LS_SPELL']);
    PERFORM pg_temp.ct_item(s, 2, 2, 'FILL_IN_BLANK', 'LISTENING', $t$Address: ______ Mill Road. Write a NUMBER.$t$, NULL,
        pg_temp.ct_fill('42', 'forty-two', 'forty two'),
        $t$"It's 42 Mill Road, in Westbury." Lễ tân còn nhắc lại "Forty-two Mill Road" để xác nhận.$t$,
        NULL, ARRAY['LS_NUM']);
    PERFORM pg_temp.ct_item(s, 3, 3, 'FILL_IN_BLANK', 'LISTENING', $t$Town: ______. Write ONE WORD.$t$, NULL,
        pg_temp.ct_fill1('westbury'),
        $t$Địa chỉ nằm ở "Mill Road, in Westbury", nên tên thị trấn là Westbury.$t$,
        NULL, ARRAY['L60_FORM_NOTE_COMPLETION']);
    PERFORM pg_temp.ct_item(s, 4, 4, 'MULTIPLE_CHOICE', 'LISTENING', $t$Why does the caller not choose the off-peak membership?$t$,
        pg_temp.ct_abc('It costs more than the standard membership', 'He cannot use the centre before four on weekdays', 'It does not include the pool'),
        pg_temp.ct_choice('B'),
        $t$Gói off-peak chỉ cho đến trước 4 giờ chiều ngày thường, mà người gọi "at work until five", nên anh ấy không đến được vào giờ đó. Gói này rẻ hơn (25 bảng), và bài không nói nó thiếu hồ bơi.$t$,
        NULL, ARRAY['LS_PARA']);
    PERFORM pg_temp.ct_item(s, 5, 5, 'FILL_IN_BLANK', 'LISTENING', $t$Standard membership costs £______ a month. Write a NUMBER.$t$, NULL,
        pg_temp.ct_fill('38', 'thirty-eight', 'thirty eight'),
        $t$"The standard membership, which is thirty-eight pounds a month". Đừng nhầm với 25 bảng (off-peak) hay 52 bảng (premium).$t$,
        NULL, ARRAY['LS_NUM']);
    PERFORM pg_temp.ct_item(s, 6, 6, 'MULTIPLE_CHOICE', 'LISTENING', $t$What does the premium membership offer in addition to the standard one?$t$,
        pg_temp.ct_abc('Unlimited fitness classes', 'A free parking space', 'Sessions with a personal trainer'),
        pg_temp.ct_choice('A'),
        $t$"It includes everything in the standard one, plus unlimited fitness classes." Bãi đỗ xe và huấn luyện viên riêng không được nhắc như quyền lợi của gói premium.$t$,
        NULL, ARRAY['LS_PARA']);
    PERFORM pg_temp.ct_item(s, 7, 7, 'MULTIPLE_CHOICE', 'LISTENING', $t$How much will the caller pay as a joining fee?$t$,
        pg_temp.ct_abc('£15', 'Nothing, because he joins this month', '£38'),
        pg_temp.ct_choice('B'),
        $t$Phí gia nhập là 15 bảng "but it's free if you join before the end of this month", và người gọi nói "I'll do it today". Con số 15 là bẫy: thông tin sau "but" đổi kết quả.$t$,
        NULL, ARRAY['LS_TRAP']);
    PERFORM pg_temp.ct_item(s, 8, 8, 'FILL_IN_BLANK', 'LISTENING', $t$On the first visit, bring a ______ for the membership card. Write ONE WORD.$t$, NULL,
        pg_temp.ct_fill1('photo', 'photograph'),
        $t$"Just a photo for your membership card."$t$,
        NULL, ARRAY['L60_FORM_NOTE_COMPLETION']);
    PERFORM pg_temp.ct_item(s, 9, 9, 'FILL_IN_BLANK', 'LISTENING', $t$The gym induction takes about ______ minutes. Write a NUMBER.$t$, NULL,
        pg_temp.ct_fill('40', 'forty'),
        $t$"About forty minutes. The trainer shows you how to use the machines safely."$t$,
        NULL, ARRAY['LS_NUM']);
    PERFORM pg_temp.ct_item(s, 10, 10, 'MULTIPLE_CHOICE', 'LISTENING', $t$When will the caller have his induction?$t$,
        pg_temp.ct_abc('Tuesday at 6.30', 'Thursday at 6.30', 'Thursday at 4.00'),
        pg_temp.ct_choice('B'),
        $t$Lớp có vào tối thứ Ba và thứ Năm, nhưng "Tuesday is full this week", nên sớm nhất là "Thursday at half past six" (6.30). 4.00 là giờ của gói off-peak.$t$,
        NULL, ARRAY['LS_TRAP']);

    -- Listening Part 2: a nature reserve (monologue)
    s := pg_temp.ct_section(273, v_version, 'Listening Part 2: A visit to Hollow Lake Nature Reserve', 'LISTENING', 2, 2, listening_intro);
    PERFORM pg_temp.ct_asset(529, 785, s, 'AUDIO', $t$Ranger: Good morning, everyone, and welcome to Hollow Lake Nature Reserve. My name is Sarah, and I'm one of the rangers here. Before you set off, I'd like to give you some information about the reserve and today's programme.
Ranger: The reserve covers about three hundred hectares. Until 1985, this whole area was a sand and gravel quarry. When the quarry closed, the deep pits filled with rainwater and slowly became the lakes you can see today.
Ranger: The reserve is best known for its birds. More than one hundred and forty species have been recorded here, and in winter thousands of ducks and geese arrive from northern Europe. However, the animal that most visitors hope to see is the otter. Otters returned to the lakes about ten years ago, but they are shy, so your best chance is early in the morning.
Ranger: Now, a few words about the trails. The Lakeside Trail is the shortest. It's about two kilometres long and completely flat, so it's suitable for wheelchairs and pushchairs. The Woodland Trail is longer, around five kilometres, and it can be muddy after rain, so please wear boots. The third route, the Heron Trail, takes you to our largest bird hide. It's closed at the moment, though, because we're repairing the bridge, and it should reopen in March.
Ranger: Let me tell you about the facilities. The visitor centre, where we are now, has toilets and a small exhibition about the history of the quarry. The café is on the first floor, and it has the best view of the main lake. If you'd like to borrow binoculars, you can get them from the information desk. They're free, but we ask you to leave a form of identification, such as a driving licence.
Ranger: There are a few rules I need to mention. Dogs are welcome on the Lakeside Trail, but they must be kept on a lead. They aren't allowed on the other trails at all, because many birds nest on the ground. Please also take all your litter home with you, as there are no bins along the trails.
Ranger: Finally, today's events. At eleven o'clock there's a guided walk to look for dragonflies. It lasts an hour and a half, and it starts from the main entrance. And at two thirty in the afternoon, one of our volunteers will give a talk about the reserve's bats in the exhibition room. Both events are free, but places on the walk are limited to fifteen people, so please put your name on the list at the desk.
Ranger: Right, that's everything. Enjoy your visit.$t$, 'listening/c60/course-a-part2.mp3');
    PERFORM pg_temp.ct_item(s, 11, 1, 'FILL_IN_BLANK', 'LISTENING', $t$Until 1985, the area was a sand and gravel ______. Write ONE WORD.$t$, NULL,
        pg_temp.ct_fill1('quarry'),
        $t$"Until 1985, this whole area was a sand and gravel quarry."$t$,
        NULL, ARRAY['L60_FORM_NOTE_COMPLETION']);
    PERFORM pg_temp.ct_item(s, 12, 2, 'FILL_IN_BLANK', 'LISTENING', $t$More than ______ species of bird have been recorded at the reserve. Write a NUMBER.$t$, NULL,
        pg_temp.ct_fill('140', 'one hundred and forty', 'one hundred forty'),
        $t$"More than one hundred and forty species have been recorded here." Con số 300 là diện tích (hecta), không phải số loài chim.$t$,
        NULL, ARRAY['LS_NUM']);
    PERFORM pg_temp.ct_item(s, 13, 3, 'MULTIPLE_CHOICE', 'LISTENING', $t$According to the ranger, when are visitors most likely to see otters?$t$,
        pg_temp.ct_abc('Early in the morning', 'In winter', 'In the late afternoon'),
        pg_temp.ct_choice('A'),
        $t$"They are shy, so your best chance is early in the morning." Mùa đông là lúc vịt và ngỗng đến, không phải rái cá.$t$,
        NULL, ARRAY['TR_L_DETAIL']);
    PERFORM pg_temp.ct_item(s, 14, 4, 'MULTIPLE_CHOICE', 'LISTENING', $t$Which trail is suitable for wheelchairs?$t$,
        pg_temp.ct_abc('The Lakeside Trail', 'The Woodland Trail', 'The Heron Trail'),
        pg_temp.ct_choice('A'),
        $t$Sau câu dẫn "a few words about the trails", người nói tả Lakeside Trail: "completely flat, so it's suitable for wheelchairs and pushchairs".$t$,
        NULL, ARRAY['L60_SIGNPOSTING']);
    PERFORM pg_temp.ct_item(s, 15, 5, 'FILL_IN_BLANK', 'LISTENING', $t$Woodland Trail: it can be muddy, so visitors should wear ______. Write ONE WORD.$t$, NULL,
        pg_temp.ct_fill1('boots'),
        $t$"It can be muddy after rain, so please wear boots."$t$,
        NULL, ARRAY['L60_FORM_NOTE_COMPLETION']);
    PERFORM pg_temp.ct_item(s, 16, 6, 'MULTIPLE_CHOICE', 'LISTENING', $t$Why is the Heron Trail closed at the moment?$t$,
        pg_temp.ct_abc('Birds are nesting beside it', 'A bridge is being repaired', 'It has been flooded by rain'),
        pg_temp.ct_choice('B'),
        $t$"It's closed at the moment, though, because we're repairing the bridge." Chim làm tổ trên mặt đất là lý do cấm chó, không phải lý do đóng đường mòn.$t$,
        NULL, ARRAY['LS_PARA']);
    PERFORM pg_temp.ct_item(s, 17, 7, 'MULTIPLE_CHOICE', 'LISTENING', $t$What must visitors leave at the desk to borrow binoculars?$t$,
        pg_temp.ct_abc('A small fee', 'Proof of who they are', 'Their phone number'),
        pg_temp.ct_choice('B'),
        $t$"They're free, but we ask you to leave a form of identification" → giấy tờ chứng minh danh tính (proof of who they are). Ống nhòm miễn phí nên A sai.$t$,
        NULL, ARRAY['LS_PARA']);
    PERFORM pg_temp.ct_item(s, 18, 8, 'MULTIPLE_CHOICE', 'LISTENING', $t$Where are dogs allowed in the reserve?$t$,
        pg_temp.ct_abc('Nowhere in the reserve', 'Only on the Lakeside Trail, on a lead', 'On all the trails, on a lead'),
        pg_temp.ct_choice('B'),
        $t$Câu dẫn "There are a few rules I need to mention" báo phần quy định: chó được vào Lakeside Trail nhưng phải có dây xích, và "aren't allowed on the other trails at all".$t$,
        NULL, ARRAY['L60_SIGNPOSTING']);
    PERFORM pg_temp.ct_item(s, 19, 9, 'FILL_IN_BLANK', 'LISTENING', $t$The dragonfly walk starts from the main ______. Write ONE WORD.$t$, NULL,
        pg_temp.ct_fill1('entrance'),
        $t$"It lasts an hour and a half, and it starts from the main entrance."$t$,
        NULL, ARRAY['L60_FORM_NOTE_COMPLETION']);
    PERFORM pg_temp.ct_item(s, 20, 10, 'FILL_IN_BLANK', 'LISTENING', $t$The talk about bats starts at ______ p.m. Write a TIME.$t$, NULL,
        pg_temp.ct_fill('2.30', '2:30', 'two thirty', 'half past two'),
        $t$Sau từ dẫn "Finally, today's events": "at two thirty in the afternoon, one of our volunteers will give a talk about the reserve's bats". 11 giờ là giờ của buổi đi bộ.$t$,
        NULL, ARRAY['LS_NUM']);

    -- Reading Passage 1: night trains
    s := pg_temp.ct_section(274, v_version, 'Reading Passage 1: The return of the night train', 'READING', 3, 1, reading_intro);
    PERFORM pg_temp.ct_asset(530, 786, s, 'PASSAGE', $t$The return of the night train

A. For most of the twentieth century, overnight trains were a normal way to cross Europe. Travellers boarded in the evening, slept in a small cabin and woke up in another country. From the 1990s, however, cheap airlines and faster daytime trains made these services look slow and old-fashioned. One by one, rail companies cut their night routes, and by 2016 many people believed the sleeper train had no future.

B. The revival began in Austria. In 2016 the national rail company took over several routes that a German operator had abandoned, and it bought new carriages with private cabins, showers and better beds. Passenger numbers rose quickly, and within five years the company was running night trains to more than twenty cities. Other operators soon followed with new routes linking capitals such as Brussels, Berlin and Prague.

C. Concern about climate change is the most common explanation for this success. A journey by train produces far less carbon dioxide per passenger than the same trip by plane, and a growing number of travellers say they want to reduce their flights. However, surveys of passengers suggest that the environment is not the whole story. Many people simply prefer to arrive in a city centre early in the morning, rested, instead of spending hours on airport security and transfers.

D. Running a night train is nevertheless a difficult business. A sleeper carriage holds far fewer people than a normal one, because beds take up much more space than seats. The trains are used only once in every twenty-four hours, and they must pay a separate fee for every country whose tracks they use. As a result, tickets are often more expensive than flights.

E. Some governments have started to help. France has reopened two routes with public money, and the European Union has discussed rules that would make it easier for operators to run trains across several countries. Supporters argue that this money is well spent, because night trains can replace short flights without the cost of building new high-speed lines.

F. Whether the revival lasts will depend on price. Railway experts believe that night trains will remain a choice for a minority unless the cost of a cabin falls to the level of a cheap flight plus a hotel room. For now, though, many routes are fully booked during holidays, and operators are ordering more carriages.$t$, NULL);
    PERFORM pg_temp.ct_item(s, 21, 1, 'MULTIPLE_CHOICE', 'READING', $t$Which heading best fits paragraph B?$t$,
        pg_temp.ct_abc('One country leads the way back', 'Why passengers prefer planes', 'New rules from the European Union'),
        pg_temp.ct_choice('A'),
        $t$Đoạn B kể việc Áo khôi phục tàu đêm ("The revival began in Austria") và các nước khác làm theo. C thuộc đoạn E; B không phải ý của đoạn nào.$t$,
        NULL, ARRAY['DR_MATCHING_HEADINGS']);
    PERFORM pg_temp.ct_item(s, 22, 2, 'MULTIPLE_CHOICE', 'READING', $t$What is the main purpose of paragraph C?$t$,
        pg_temp.ct_abc('To show that concern for the environment is only part of the explanation', 'To compare the prices of trains and planes', 'To describe the new carriages'),
        pg_temp.ct_choice('A'),
        $t$Đoạn C nêu lý do khí hậu rồi chuyển ý bằng "However ... the environment is not the whole story", thêm lý do đến nơi thoải mái. Từ chuyển ý cho thấy cấu trúc và mục đích của đoạn.$t$,
        NULL, ARRAY['R60_SKIM_STRUCTURE']);
    PERFORM pg_temp.ct_item(s, 23, 3, 'MULTIPLE_CHOICE', 'READING', $t$Which paragraph explains why night trains are expensive to run?$t$,
        pg_temp.ct_abc('Paragraph C', 'Paragraph D', 'Paragraph F'),
        pg_temp.ct_choice('B'),
        $t$Đoạn D: toa giường chở ít khách hơn, tàu chỉ chạy một lượt mỗi 24 giờ và phải trả phí cho từng nước. Đoạn F nói về giá vé trong tương lai, không giải thích chi phí vận hành.$t$,
        NULL, ARRAY['PR_MATCHING_INFORMATION']);
    PERFORM pg_temp.ct_item(s, 24, 4, 'TRUE_FALSE_NOT_GIVEN', 'READING', $t$Statement: "Night train services in Europe were reduced from the 1990s onwards."$t$,
        pg_temp.ct_tfng_options(), pg_temp.ct_tfng('TRUE'),
        $t$TRUE. Đoạn A: "From the 1990s ... One by one, rail companies cut their night routes."$t$,
        NULL, ARRAY['TFNG_FALSE_VS_NOT_GIVEN']);
    PERFORM pg_temp.ct_item(s, 25, 5, 'TRUE_FALSE_NOT_GIVEN', 'READING', $t$Statement: "The new Austrian carriages cost less than the old ones."$t$,
        pg_temp.ct_tfng_options(), pg_temp.ct_tfng('NOT_GIVEN'),
        $t$NOT GIVEN. Đoạn B chỉ nói công ty mua toa mới có cabin riêng, vòi sen và giường tốt hơn; bài không so sánh giá toa mới với toa cũ.$t$,
        NULL, ARRAY['TFNG_FALSE_VS_NOT_GIVEN']);
    PERFORM pg_temp.ct_item(s, 26, 6, 'TRUE_FALSE_NOT_GIVEN', 'READING', $t$Statement: "Passengers choose night trains only because they want to protect the environment."$t$,
        pg_temp.ct_tfng_options(), pg_temp.ct_tfng('FALSE'),
        $t$FALSE. Đoạn C nói ngược lại: "the environment is not the whole story", nhiều người chọn tàu đêm vì muốn đến trung tâm thành phố sớm và được nghỉ ngơi.$t$,
        NULL, ARRAY['TFNG_FALSE_VS_NOT_GIVEN']);
    PERFORM pg_temp.ct_item(s, 27, 7, 'TRUE_FALSE_NOT_GIVEN', 'READING', $t$Statement: "France plans to open more night train routes next year."$t$,
        pg_temp.ct_tfng_options(), pg_temp.ct_tfng('NOT_GIVEN'),
        $t$NOT GIVEN. Đoạn E chỉ nói Pháp đã mở lại hai tuyến bằng tiền công; bài không nhắc kế hoạch cho năm sau.$t$,
        NULL, ARRAY['TFNG_FALSE_VS_NOT_GIVEN']);
    PERFORM pg_temp.ct_item(s, 28, 8, 'FILL_IN_BLANK', 'READING', $t$A sleeper carriage carries fewer people because ______ take up more space than seats. Write ONE WORD from the passage.$t$, NULL,
        pg_temp.ct_fill1('beds'),
        $t$Đoạn D: "because beds take up much more space than seats".$t$,
        NULL, ARRAY['R60_SUMMARY_COMPLETION']);
    PERFORM pg_temp.ct_item(s, 29, 9, 'FILL_IN_BLANK', 'READING', $t$Night trains must pay a separate ______ for every country whose tracks they use. Write ONE WORD from the passage.$t$, NULL,
        pg_temp.ct_fill1('fee'),
        $t$Đoạn D: "they must pay a separate fee for every country whose tracks they use".$t$,
        NULL, ARRAY['R60_SUMMARY_COMPLETION']);
    PERFORM pg_temp.ct_item(s, 30, 10, 'FILL_IN_BLANK', 'READING', $t$Experts say a cabin must cost no more than a cheap flight plus a ______ room. Write ONE WORD from the passage.$t$, NULL,
        pg_temp.ct_fill1('hotel'),
        $t$Đoạn F: "the cost of a cabin falls to the level of a cheap flight plus a hotel room".$t$,
        NULL, ARRAY['PR_SENTENCE_COMPLETION']);

    -- Reading Passage 2: tiny forests
    s := pg_temp.ct_section(275, v_version, 'Reading Passage 2: Small forests in big cities', 'READING', 4, 2, reading_intro);
    PERFORM pg_temp.ct_asset(531, 787, s, 'PASSAGE', $t$Small forests in big cities

A. In the last decade, hundreds of 'tiny forests' have been planted in towns and cities around the world. Each one is roughly the size of a tennis court, and they are often found in places where nobody expected to see trees, such as school playgrounds, the edges of car parks and land beside busy roads.

B. The method was developed in the 1970s by the Japanese botanist Akira Miyawaki. Instead of planting a few large trees far apart, volunteers plant three or four young native trees in every square metre, choosing as many as thirty different species. The soil is first improved with organic material such as straw and compost, so that the roots can grow quickly. Because the trees are so close together, they compete for light and grow upwards fast.

C. Supporters claim that a tiny forest grows ten times faster than a forest planted in the usual way and is able to look after itself after about three years, when watering and weeding can stop. Some scientists are more cautious. They point out that few studies have followed these forests for long, and that the dense planting means that many young trees die as the strongest ones take over.

D. Even so, the benefits for city residents appear to be real. Researchers in the Netherlands counted more than six hundred animal species in eleven tiny forests in their first years, including many insects that were rare in the surrounding streets. The trees also provide shade and can lower the temperature of nearby pavements on hot afternoons.

E. Perhaps the greatest value of the forests is social. Most are planted in a single day by local people, often schoolchildren, who then help to care for them. Teachers report that pupils who have planted a forest become more interested in nature, and several cities now use the projects to bring neighbours together.

F. Critics warn, however, that tiny forests should not distract from protecting existing woodland. A single old tree stores more carbon than hundreds of young ones, and cutting down mature forests while planting small ones elsewhere would be a poor exchange.$t$, NULL);
    PERFORM pg_temp.ct_item(s, 31, 1, 'MULTIPLE_CHOICE', 'READING', $t$According to paragraph A, where are tiny forests often planted?$t$,
        pg_temp.ct_abc('Deep inside national parks', 'In unexpected places such as school playgrounds', 'Only on land that used to be farms'),
        pg_temp.ct_choice('B'),
        $t$Đoạn A: "places where nobody expected to see trees, such as school playgrounds, the edges of car parks and land beside busy roads".$t$,
        NULL, ARRAY['TR_R_SCANNING']);
    PERFORM pg_temp.ct_item(s, 32, 2, 'FILL_IN_BLANK', 'READING', $t$Volunteers plant three or four young trees in every square ______. Write ONE WORD from the passage.$t$, NULL,
        pg_temp.ct_fill1('metre', 'meter'),
        $t$Đoạn B: "volunteers plant three or four young native trees in every square metre".$t$,
        NULL, ARRAY['PR_SENTENCE_COMPLETION']);
    PERFORM pg_temp.ct_item(s, 33, 3, 'FILL_IN_BLANK', 'READING', $t$Before planting, the soil is improved with ______ material such as straw and compost. Write ONE WORD from the passage.$t$, NULL,
        pg_temp.ct_fill1('organic'),
        $t$Đoạn B: "The soil is first improved with organic material such as straw and compost".$t$,
        NULL, ARRAY['R60_SUMMARY_COMPLETION']);
    PERFORM pg_temp.ct_item(s, 34, 4, 'MULTIPLE_CHOICE', 'READING', $t$Why do the trees in a tiny forest grow upwards quickly?$t$,
        pg_temp.ct_abc('They are planted close together and compete for light', 'They are given extra water every day', 'They are fast-growing species from abroad'),
        pg_temp.ct_choice('A'),
        $t$Đoạn B: "Because the trees are so close together, they compete for light and grow upwards fast." Cây trồng là cây bản địa (native), nên C sai.$t$,
        NULL, ARRAY['TR_R_SCANNING']);
    PERFORM pg_temp.ct_item(s, 35, 5, 'TRUE_FALSE_NOT_GIVEN', 'READING', $t$Statement: "All scientists agree that tiny forests grow ten times faster than ordinary forests."$t$,
        pg_temp.ct_tfng_options(), pg_temp.ct_tfng('FALSE'),
        $t$FALSE. Đoạn C: đây là điều "Supporters claim", còn "Some scientists are more cautious", nên không phải mọi nhà khoa học đều đồng ý.$t$,
        NULL, ARRAY['TFNG_FALSE_VS_NOT_GIVEN']);
    PERFORM pg_temp.ct_item(s, 36, 6, 'TRUE_FALSE_NOT_GIVEN', 'READING', $t$Statement: "After about three years, a tiny forest no longer needs to be watered."$t$,
        pg_temp.ct_tfng_options(), pg_temp.ct_tfng('TRUE'),
        $t$TRUE. Đoạn C: rừng tự sống được "after about three years, when watering and weeding can stop".$t$,
        NULL, ARRAY['TFNG_FALSE_VS_NOT_GIVEN']);
    PERFORM pg_temp.ct_item(s, 37, 7, 'TRUE_FALSE_NOT_GIVEN', 'READING', $t$Statement: "Tiny forests reduce the noise from nearby roads."$t$,
        pg_temp.ct_tfng_options(), pg_temp.ct_tfng('NOT_GIVEN'),
        $t$NOT GIVEN. Bài nói rừng nhỏ có ở cạnh đường đông xe và giúp tạo bóng mát, hạ nhiệt độ, nhưng không nói gì về tiếng ồn.$t$,
        NULL, ARRAY['TFNG_FALSE_VS_NOT_GIVEN']);
    PERFORM pg_temp.ct_item(s, 38, 8, 'MULTIPLE_CHOICE', 'READING', $t$In paragraph C, the word 'cautious' is closest in meaning to$t$,
        pg_temp.ct_abc('careful about accepting a claim', 'angry about a claim', 'certain that a claim is true'),
        pg_temp.ct_choice('A'),
        $t$Câu sau giải thích thái độ "cautious": các nhà khoa học chỉ ra rằng ít nghiên cứu theo dõi lâu và nhiều cây non chết, tức là họ thận trọng chưa chấp nhận ngay tuyên bố kia.$t$,
        NULL, ARRAY['TR_R_WORD_IN_CONTEXT']);
    PERFORM pg_temp.ct_item(s, 39, 9, 'MULTIPLE_CHOICE', 'READING', $t$Which paragraph describes how tiny forests affect local communities?$t$,
        pg_temp.ct_abc('Paragraph D', 'Paragraph E', 'Paragraph F'),
        pg_temp.ct_choice('B'),
        $t$Đoạn E: giá trị xã hội, người dân địa phương cùng trồng và chăm sóc, các thành phố dùng dự án "to bring neighbours together". Đoạn D nói về động vật và nhiệt độ.$t$,
        NULL, ARRAY['PR_MATCHING_INFORMATION']);
    PERFORM pg_temp.ct_item(s, 40, 10, 'MULTIPLE_CHOICE', 'READING', $t$What is the writer's main point in paragraph F?$t$,
        pg_temp.ct_abc('Planting tiny forests is no reason to stop protecting old woodland', 'Young trees store more carbon than old ones', 'Tiny forests should replace mature forests'),
        pg_temp.ct_choice('A'),
        $t$Câu chủ đề của đoạn F: rừng nhỏ "should not distract from protecting existing woodland". B ngược với bài (một cây già lưu nhiều carbon hơn hàng trăm cây non).$t$,
        NULL, ARRAY['DEMO_READING_MAIN_IDEA']);

    -- Writing Task 1: national park visits (table)
    s := pg_temp.ct_section(276, v_version, 'Writing Task 1: Visits to national parks', 'WRITING', 5, 1, task1_intro);
    PERFORM pg_temp.ct_item(s, 41, 1, 'ESSAY', 'WRITING',
        $t$Task 1: The table shows the number of visits, in millions, to national parks in four countries in 2000, 2010 and 2020. Canada: 13, 16 and 25. Australia: 21, 28 and 40. Japan: 18, 20 and 21. South Africa: 6, 9 and 8. Summarise the information by selecting and reporting the main features, and make comparisons where relevant. Write at least 150 words.$t$,
        NULL,
        '{"type":"ESSAY","task":"TASK_1","minWords":150,"passBand":6,"chartFacts":"Visits to national parks (millions) in 2000, 2010 and 2020. Canada: 13, 16, 25. Australia: 21, 28, 40. Japan: 18, 20, 21. South Africa: 6, 9, 8. Key features: Australia had the most visits in every year and almost doubled (21 to 40); Canada grew fastest after 2010 (16 to 25) and overtook Japan by 2020; Japan changed very little (18 to 21); South Africa was lowest throughout and was the only country to fall, from 9 in 2010 to 8 in 2020."}'::jsonb,
        $t$Model answer:

The table compares the number of visits to national parks in Canada, Australia, Japan and South Africa in 2000, 2010 and 2020.

Overall, visits increased in three of the four countries, and Australia's parks were the most popular throughout. South Africa recorded the lowest figures and was the only country where numbers fell in the final decade.

Australia started with 21 million visits in 2000 and grew steadily to 28 million in 2010, before reaching 40 million in 2020, almost double the original figure. Canada also grew, but slowly at first, from 13 to 16 million; after 2010, however, visits rose sharply to 25 million, so Canada overtook Japan.

By contrast, the figure for Japan remained relatively stable, rising by only three million over the whole period to 21 million. South Africa had 6 million visits in 2000 and 9 million in 2010, but this dropped slightly to 8 million by 2020.$t$,
        $t$Mở bài viết lại đề bằng từ của mình; overview hai câu không số liệu (ba nước tăng, Úc luôn cao nhất, Nam Phi thấp nhất và giảm ở giai đoạn cuối); thân bài nhóm số liệu: Úc và Canada tăng mạnh, Nhật và Nam Phi ít thay đổi. Viết ít nhất 150 từ.$t$,
        ARRAY['DEMO_READING_W1_CHART', 'DEMO_WRITING_TREND_LANGUAGE', 'W60_T1_KEY_FEATURES']);

    -- Writing Task 2: a gap year (discussion)
    s := pg_temp.ct_section(277, v_version, 'Writing Task 2: A year off before university', 'WRITING', 6, 2, task2_intro);
    PERFORM pg_temp.ct_item(s, 42, 1, 'ESSAY', 'WRITING',
        $t$Task 2: Some people believe that young people should take a year off between finishing school and starting university, in order to work or travel. Others think that this year is wasted and that students should begin their studies immediately. Discuss both views and give your own opinion. Give reasons for your answer and include any relevant examples from your own knowledge or experience. Write at least 250 words.$t$,
        NULL,
        '{"type":"ESSAY","task":"TASK_2","minWords":250,"passBand":6}'::jsonb,
        $t$Model answer:

Many school leavers now consider taking a gap year to work or travel before university, while others go straight into higher education. Both choices have clear reasons behind them, but I believe that a well-planned gap year is more valuable than an immediate start.

Those who oppose a year off argue that it interrupts the habit of studying. After twelve months away from books, some students find it difficult to concentrate in lectures and may forget important knowledge from school. Moreover, a gap year delays graduation, so these students start earning a salary a year later than their classmates. For families with limited money, this delay can be a serious disadvantage.

On the other hand, supporters believe that a year of work or travel helps young people to mature. A student who has worked in a shop or a hotel learns to manage money, deal with customers and organise their time, which are skills that university courses rarely teach. In addition, travelling abroad can improve a foreign language and show students what they really want to study. As a result, they are less likely to choose the wrong course and drop out.

In my opinion, the benefits outweigh the drawbacks, provided that the year is used for a clear purpose. A student who simply relaxes for twelve months will gain little, but one who works, saves money and plans their studies will arrive at university more motivated.

In conclusion, although starting university at once avoids delays, a structured gap year can give young people experience and direction that make their studies more successful.$t$,
        $t$Mỗi quan điểm một đoạn thân bài mở bằng câu chủ đề rõ; nêu ý kiến riêng ở mở bài, nhắc lại trong đoạn ý kiến và kết bài; dùng Moreover, On the other hand, As a result để nối ý. Viết ít nhất 250 từ.$t$,
        ARRAY['TR_W_OPINION', 'DEMO_WRITING_TOPIC_SENTENCE', 'W60_PARAGRAPH_COHESION']);

    -- =============================================================================================================
    -- Form B
    -- =============================================================================================================
    v_version := pg_temp.ct_package(2, 18, 'C60-COURSE-TEST-B', 'IELTS 6.0 final test B');

    -- Listening Part 1: enrolling on a course (dialogue)
    s := pg_temp.ct_section(288, v_version, 'Listening Part 1: Enrolling on a photography course', 'LISTENING', 1, 1, listening_intro);
    PERFORM pg_temp.ct_asset(544, 800, s, 'AUDIO', $t$Officer: Good afternoon, Northgate Adult Education Centre, enrolment office.
Maria: Hello. I'm calling about the evening photography course. Are there still places available?
Officer: Let me check. Yes, we have a few places left on the beginners' course. Would you like to enrol now?
Maria: Yes, please.
Officer: Right. Can I have your name?
Maria: Maria Delaney. That's D, E, L, A, N, E, Y.
Officer: Thank you. And what's your date of birth?
Maria: The fourteenth of June, 1992.
Officer: And your email address?
Maria: It's maria dot delaney at webmail dot com.
Officer: Got it. Now, the course runs for ten weeks, starting on the third of October.
Maria: And which evening is it on? The website said Monday.
Officer: It used to be on Mondays, but this year it's moved to Wednesdays, from seven until nine.
Maria: Wednesday is fine. Where are the classes held?
Officer: In Room 12, which is on the second floor of the Arts Building, next to the library.
Maria: OK. What about the fee?
Officer: The full fee is one hundred and twenty pounds. If you're a student or over sixty, there's a reduced fee of eighty-five pounds.
Maria: I'm not a student any more, so I'll pay the full fee.
Officer: No problem. You'll need your own camera, but it doesn't have to be expensive. A phone camera isn't enough, though, because you'll learn to change the settings by hand.
Maria: I've got an old digital camera. That should be fine.
Officer: Perfect. You'll also need a notebook and a memory card with plenty of space.
Maria: Is there any homework?
Officer: Yes. Each week you'll take a set of photos on a theme, and in the last week there's a small exhibition of everyone's work in the college hall.
Maria: That sounds great. How do I pay?
Officer: You can pay in person at the reception desk, or online with a card. Online is quicker.
Maria: I'll pay online, then.$t$, 'listening/c60/course-b-part1.mp3');
    PERFORM pg_temp.ct_item(s, 101, 1, 'FILL_IN_BLANK', 'LISTENING', $t$Surname: Maria ______. Write ONE WORD.$t$, NULL,
        pg_temp.ct_fill1('delaney'),
        $t$Học viên đánh vần: "D, E, L, A, N, E, Y" → Delaney.$t$,
        NULL, ARRAY['LS_SPELL']);
    PERFORM pg_temp.ct_item(s, 102, 2, 'FILL_IN_BLANK', 'LISTENING', $t$Date of birth: 14 ______ 1992. Write ONE WORD.$t$, NULL,
        pg_temp.ct_fill1('june'),
        $t$"The fourteenth of June, 1992." Ngày 3 tháng 10 là ngày bắt đầu khóa học, không phải ngày sinh.$t$,
        NULL, ARRAY['L60_FORM_NOTE_COMPLETION']);
    PERFORM pg_temp.ct_item(s, 103, 3, 'FILL_IN_BLANK', 'LISTENING', $t$Length of course: ______ weeks. Write a NUMBER.$t$, NULL,
        pg_temp.ct_fill('10', 'ten'),
        $t$"The course runs for ten weeks, starting on the third of October."$t$,
        NULL, ARRAY['LS_NUM']);
    PERFORM pg_temp.ct_item(s, 104, 4, 'MULTIPLE_CHOICE', 'LISTENING', $t$On which evening are the classes this year?$t$,
        pg_temp.ct_abc('Monday', 'Wednesday', 'Thursday'),
        pg_temp.ct_choice('B'),
        $t$Trang web ghi thứ Hai, nhưng nhân viên sửa lại: "It used to be on Mondays, but this year it's moved to Wednesdays". Thông tin sau "but" mới là đáp án.$t$,
        NULL, ARRAY['LS_TRAP']);
    PERFORM pg_temp.ct_item(s, 105, 5, 'FILL_IN_BLANK', 'LISTENING', $t$Classroom: Room ______, Arts Building. Write a NUMBER.$t$, NULL,
        pg_temp.ct_fill('12', 'twelve'),
        $t$"In Room 12, which is on the second floor of the Arts Building". Số 2 là tầng, không phải số phòng.$t$,
        NULL, ARRAY['LS_NUM']);
    PERFORM pg_temp.ct_item(s, 106, 6, 'FILL_IN_BLANK', 'LISTENING', $t$The room is next to the ______. Write ONE WORD.$t$, NULL,
        pg_temp.ct_fill1('library'),
        $t$"... on the second floor of the Arts Building, next to the library."$t$,
        NULL, ARRAY['L60_FORM_NOTE_COMPLETION']);
    PERFORM pg_temp.ct_item(s, 107, 7, 'FILL_IN_BLANK', 'LISTENING', $t$Maria will pay a fee of £______. Write a NUMBER.$t$, NULL,
        pg_temp.ct_fill('120', 'one hundred and twenty', 'one hundred twenty'),
        $t$Học phí đầy đủ là 120 bảng; mức giảm 85 bảng chỉ dành cho sinh viên hoặc người trên 60 tuổi, và Maria nói "I'll pay the full fee".$t$,
        NULL, ARRAY['LS_NUM']);
    PERFORM pg_temp.ct_item(s, 108, 8, 'MULTIPLE_CHOICE', 'LISTENING', $t$Why is a phone camera not suitable for the course?$t$,
        pg_temp.ct_abc('Phones are not allowed in the classroom', 'Students will learn to change the camera settings by hand', 'Photos from phones are too small to print'),
        pg_temp.ct_choice('B'),
        $t$"A phone camera isn't enough, though, because you'll learn to change the settings by hand." Hai lý do còn lại không được nhắc.$t$,
        NULL, ARRAY['LS_PARA']);
    PERFORM pg_temp.ct_item(s, 109, 9, 'MULTIPLE_CHOICE', 'LISTENING', $t$What happens in the last week of the course?$t$,
        pg_temp.ct_abc('There is an exhibition of the students'' photos', 'Students take a written test', 'The class visits a gallery'),
        pg_temp.ct_choice('A'),
        $t$"In the last week there's a small exhibition of everyone's work in the college hall."$t$,
        NULL, ARRAY['LS_PARA']);
    PERFORM pg_temp.ct_item(s, 110, 10, 'MULTIPLE_CHOICE', 'LISTENING', $t$How will Maria pay?$t$,
        pg_temp.ct_abc('In cash at reception', 'By card at reception', 'Online'),
        pg_temp.ct_choice('C'),
        $t$Nhân viên nêu hai cách, trả tại quầy hoặc trả online bằng thẻ, rồi nói online nhanh hơn; Maria chọn: "I'll pay online, then."$t$,
        NULL, ARRAY['TR_L_DETAIL']);

    -- Listening Part 2: volunteering at a museum (monologue)
    s := pg_temp.ct_section(289, v_version, 'Listening Part 2: Volunteering at the City History Museum', 'LISTENING', 2, 2, listening_intro);
    PERFORM pg_temp.ct_asset(545, 801, s, 'AUDIO', $t$Manager: Good evening, and thank you all for volunteering at the City History Museum. My name is Tom Barker, and I manage the volunteer team. I'll explain how things work here, and then you'll have a tour of the building.
Manager: First, a little about the museum. It opened in 1908 in what used to be the town's corn exchange, the place where farmers came to sell their grain. Today we have around ninety thousand visitors a year, and about a third of them are school groups.
Manager: Let me start with your roles. Most of you will work as gallery guides. Your main job is to welcome visitors and answer their questions, not to give long talks. Some of you said you'd prefer to work behind the scenes, and you'll help our collections team to clean and label objects in the stores.
Manager: Now, shifts. Each shift lasts four hours, and we ask every volunteer to do at least two shifts a month. You choose your shifts using the online calendar. If you can't come, please tell us at least forty-eight hours in advance, so that we can find someone else.
Manager: When you arrive, sign in at the staff entrance on Bridge Street, not at the main door, and collect your badge. Please wear it at all times. There are lockers in the basement for your bags and coats, because bags aren't allowed in the galleries.
Manager: A word about safety. If the fire alarm sounds, your job is to guide visitors to the nearest exit, and then to the meeting point in the park opposite the museum. Please don't stop to collect your belongings.
Manager: Volunteering does have some rewards. You'll get free entry to all our special exhibitions and a ten per cent discount in the shop. And after six months of regular volunteering, you can join a free one-day course in museum skills.
Manager: Finally, the most popular gallery with visitors, and the one where we need the most help, is the Victorian Street on the ground floor. It's a full-size copy of a street from the 1890s, with a chemist's shop and a school room, and children love it.
Manager: OK, if you'd like to follow me, we'll start the tour.$t$, 'listening/c60/course-b-part2.mp3');
    PERFORM pg_temp.ct_item(s, 111, 1, 'FILL_IN_BLANK', 'LISTENING', $t$The museum building used to be the town's ______ exchange. Write ONE WORD.$t$, NULL,
        pg_temp.ct_fill1('corn'),
        $t$"It opened in 1908 in what used to be the town's corn exchange."$t$,
        NULL, ARRAY['L60_FORM_NOTE_COMPLETION']);
    PERFORM pg_temp.ct_item(s, 112, 2, 'MULTIPLE_CHOICE', 'LISTENING', $t$What proportion of the museum's visitors come in school groups?$t$,
        pg_temp.ct_abc('About a quarter', 'About a third', 'About half'),
        pg_temp.ct_choice('B'),
        $t$"About a third of them are school groups." Con số 90.000 là tổng lượng khách mỗi năm.$t$,
        NULL, ARRAY['LS_NUM']);
    PERFORM pg_temp.ct_item(s, 113, 3, 'MULTIPLE_CHOICE', 'LISTENING', $t$What is the main job of a gallery guide?$t$,
        pg_temp.ct_abc('Giving long talks about the objects', 'Greeting visitors and answering their questions', 'Cleaning and labelling objects'),
        pg_temp.ct_choice('B'),
        $t$"Your main job is to welcome visitors and answer their questions, not to give long talks." Làm sạch và dán nhãn hiện vật là việc của nhóm làm phía sau.$t$,
        NULL, ARRAY['LS_PARA']);
    PERFORM pg_temp.ct_item(s, 114, 4, 'FILL_IN_BLANK', 'LISTENING', $t$Each shift lasts ______ hours. Write a NUMBER.$t$, NULL,
        pg_temp.ct_fill('4', 'four'),
        $t$"Each shift lasts four hours". Số 2 là số ca tối thiểu mỗi tháng.$t$,
        NULL, ARRAY['LS_NUM']);
    PERFORM pg_temp.ct_item(s, 115, 5, 'FILL_IN_BLANK', 'LISTENING', $t$Volunteers who cannot come must give at least ______ hours' notice. Write a NUMBER.$t$, NULL,
        pg_temp.ct_fill('48', 'forty-eight', 'forty eight'),
        $t$"Please tell us at least forty-eight hours in advance."$t$,
        NULL, ARRAY['LS_NUM']);
    PERFORM pg_temp.ct_item(s, 116, 6, 'FILL_IN_BLANK', 'LISTENING', $t$Volunteers sign in at the staff entrance on ______ Street. Write ONE WORD.$t$, NULL,
        pg_temp.ct_fill1('bridge'),
        $t$"Sign in at the staff entrance on Bridge Street, not at the main door."$t$,
        NULL, ARRAY['L60_FORM_NOTE_COMPLETION']);
    PERFORM pg_temp.ct_item(s, 117, 7, 'MULTIPLE_CHOICE', 'LISTENING', $t$Why must volunteers leave their bags in the lockers?$t$,
        pg_temp.ct_abc('Bags are not allowed in the galleries', 'The lockers are free to use', 'Bags are often stolen in the museum'),
        pg_temp.ct_choice('A'),
        $t$"There are lockers in the basement for your bags and coats, because bags aren't allowed in the galleries."$t$,
        NULL, ARRAY['TR_L_DETAIL']);
    PERFORM pg_temp.ct_item(s, 118, 8, 'MULTIPLE_CHOICE', 'LISTENING', $t$Where is the meeting point if the fire alarm sounds?$t$,
        pg_temp.ct_abc('Outside the main door', 'In the park opposite the museum', 'At the staff entrance'),
        pg_temp.ct_choice('B'),
        $t$Câu dẫn "A word about safety" báo phần an toàn: dẫn khách tới lối ra gần nhất "and then to the meeting point in the park opposite the museum".$t$,
        NULL, ARRAY['L60_SIGNPOSTING']);
    PERFORM pg_temp.ct_item(s, 119, 9, 'MULTIPLE_CHOICE', 'LISTENING', $t$Which reward can volunteers get only after six months?$t$,
        pg_temp.ct_abc('Free entry to special exhibitions', 'A discount in the shop', 'A free one-day course'),
        pg_temp.ct_choice('C'),
        $t$Vé vào triển lãm và giảm giá 10% có ngay; chỉ "after six months of regular volunteering, you can join a free one-day course".$t$,
        NULL, ARRAY['LS_TRAP']);
    PERFORM pg_temp.ct_item(s, 120, 10, 'FILL_IN_BLANK', 'LISTENING', $t$The most popular gallery is the Victorian ______. Write ONE WORD.$t$, NULL,
        pg_temp.ct_fill1('street'),
        $t$Sau từ dẫn "Finally": "the most popular gallery ... is the Victorian Street on the ground floor".$t$,
        NULL, ARRAY['L60_SIGNPOSTING']);

    -- Reading Passage 1: urban heat islands
    s := pg_temp.ct_section(290, v_version, 'Reading Passage 1: Cities and the heat island effect', 'READING', 3, 1, reading_intro);
    PERFORM pg_temp.ct_asset(546, 802, s, 'PASSAGE', $t$Cities and the heat island effect

A. On a summer afternoon, the centre of a large city can be several degrees warmer than the countryside around it. This difference, known as the urban heat island effect, was first described in London in the early nineteenth century by an amateur scientist, Luke Howard, who compared thermometer readings taken in the city with those from nearby villages.

B. The main cause is the materials that cities are made of. Dark roofs, roads and car parks absorb sunlight during the day and release the heat slowly at night, so cities cool down far less after sunset than rural areas. In addition, cities have fewer trees and less open soil, which normally cool the air as water evaporates from them. Heat from air conditioners, vehicles and factories adds to the problem.

C. Higher temperatures are more than uncomfortable. During heatwaves, hospitals in large cities admit more patients with breathing and heart problems, and elderly people who live alone are at particular risk. Hot nights are especially dangerous because the body has no chance to recover. Higher temperatures also increase the demand for electricity as more people switch on air conditioning, which in turn releases more heat into the streets.

D. Fortunately, there are practical solutions. One of the cheapest is to paint roofs white or another light colour, so that they reflect sunlight instead of absorbing it. In some American cities, laws now require new flat roofs to be light-coloured. Other cities are planting trees along streets and creating 'green roofs' covered with plants, which cool buildings and also hold rainwater.

E. Planners are also rethinking the shape of streets. Narrow streets with tall buildings stay shaded for much of the day, and if they are arranged to let the wind pass through, they can remain cooler than wide, open roads. Water features such as fountains and small canals can lower the temperature around them as well.

F. None of these measures can remove the heat island completely, and some have drawbacks: light-coloured surfaces, for example, can cause glare for drivers. However, researchers in Los Angeles estimate that cooler roofs and more trees could reduce the city's summer temperature by up to three degrees.$t$, NULL);
    PERFORM pg_temp.ct_item(s, 121, 1, 'MULTIPLE_CHOICE', 'READING', $t$Who first described the urban heat island effect?$t$,
        pg_temp.ct_abc('A doctor working in a city hospital', 'An amateur scientist in London', 'A group of village farmers'),
        pg_temp.ct_choice('B'),
        $t$Đoạn A: hiện tượng "was first described in London ... by an amateur scientist, Luke Howard". Các làng chỉ là nơi ông so sánh nhiệt độ.$t$,
        NULL, ARRAY['TR_R_SCANNING']);
    PERFORM pg_temp.ct_item(s, 122, 2, 'MULTIPLE_CHOICE', 'READING', $t$Which heading best fits paragraph B?$t$,
        pg_temp.ct_abc('Why cities hold on to heat', 'Health risks in hot weather', 'Changing the shape of streets'),
        pg_temp.ct_choice('A'),
        $t$Câu chủ đề của đoạn B: "The main cause is the materials that cities are made of", sau đó là các nguyên nhân khiến thành phố giữ nhiệt. B là ý đoạn C, C là ý đoạn E.$t$,
        NULL, ARRAY['DR_MATCHING_HEADINGS']);
    PERFORM pg_temp.ct_item(s, 123, 3, 'FILL_IN_BLANK', 'READING', $t$Dark roofs and roads ______ sunlight during the day and release the heat slowly at night. Write ONE WORD from the passage.$t$, NULL,
        pg_temp.ct_fill1('absorb'),
        $t$Đoạn B: "Dark roofs, roads and car parks absorb sunlight during the day and release the heat slowly at night".$t$,
        NULL, ARRAY['R60_SUMMARY_COMPLETION']);
    PERFORM pg_temp.ct_item(s, 124, 4, 'TRUE_FALSE_NOT_GIVEN', 'READING', $t$Statement: "After sunset, cities cool down more slowly than the countryside."$t$,
        pg_temp.ct_tfng_options(), pg_temp.ct_tfng('TRUE'),
        $t$TRUE. Đoạn B: "cities cool down far less after sunset than rural areas".$t$,
        NULL, ARRAY['TFNG_FALSE_VS_NOT_GIVEN']);
    PERFORM pg_temp.ct_item(s, 125, 5, 'TRUE_FALSE_NOT_GIVEN', 'READING', $t$Statement: "Heatwaves cause more road accidents in large cities."$t$,
        pg_temp.ct_tfng_options(), pg_temp.ct_tfng('NOT_GIVEN'),
        $t$NOT GIVEN. Đoạn C nói về bệnh nhân hô hấp, tim mạch và nhu cầu điện; bài không nhắc tai nạn giao thông.$t$,
        NULL, ARRAY['TFNG_FALSE_VS_NOT_GIVEN']);
    PERFORM pg_temp.ct_item(s, 126, 6, 'TRUE_FALSE_NOT_GIVEN', 'READING', $t$Statement: "Air conditioning helps to lower the temperature of city streets."$t$,
        pg_temp.ct_tfng_options(), pg_temp.ct_tfng('FALSE'),
        $t$FALSE. Đoạn C nói điều hòa "in turn releases more heat into the streets", tức làm đường phố nóng thêm.$t$,
        NULL, ARRAY['TFNG_FALSE_VS_NOT_GIVEN']);
    PERFORM pg_temp.ct_item(s, 127, 7, 'FILL_IN_BLANK', 'READING', $t$In some American cities, the law says new flat roofs must be ______-coloured. Write ONE WORD from the passage.$t$, NULL,
        pg_temp.ct_fill1('light'),
        $t$Đoạn D: "laws now require new flat roofs to be light-coloured".$t$,
        NULL, ARRAY['PR_SENTENCE_COMPLETION']);
    PERFORM pg_temp.ct_item(s, 128, 8, 'MULTIPLE_CHOICE', 'READING', $t$According to paragraph D, what is an extra benefit of green roofs?$t$,
        pg_temp.ct_abc('They hold rainwater', 'They are cheaper than painting roofs', 'They stop glare for drivers'),
        pg_temp.ct_choice('A'),
        $t$Đoạn D: mái xanh "cool buildings and also hold rainwater". Sơn mái mới là giải pháp rẻ nhất; chói mắt là nhược điểm của bề mặt sáng màu (đoạn F).$t$,
        NULL, ARRAY['TR_R_SCANNING']);
    PERFORM pg_temp.ct_item(s, 129, 9, 'MULTIPLE_CHOICE', 'READING', $t$Which paragraph mentions a disadvantage of one of the solutions?$t$,
        pg_temp.ct_abc('Paragraph D', 'Paragraph E', 'Paragraph F'),
        pg_temp.ct_choice('C'),
        $t$Đoạn F: "some have drawbacks: light-coloured surfaces, for example, can cause glare for drivers".$t$,
        NULL, ARRAY['PR_MATCHING_INFORMATION']);
    PERFORM pg_temp.ct_item(s, 130, 10, 'FILL_IN_BLANK', 'READING', $t$Researchers in Los Angeles think summer temperatures could fall by up to ______ degrees. Write a NUMBER.$t$, NULL,
        pg_temp.ct_fill('3', 'three'),
        $t$Đoạn F: "could reduce the city's summer temperature by up to three degrees".$t$,
        NULL, ARRAY['PR_SENTENCE_COMPLETION']);

    -- Reading Passage 2: adult language learning
    s := pg_temp.ct_section(291, v_version, 'Reading Passage 2: Learning a language as an adult', 'READING', 4, 2, reading_intro);
    PERFORM pg_temp.ct_asset(547, 803, s, 'PASSAGE', $t$Learning a language as an adult

A. It is widely believed that children learn foreign languages more easily than adults. Parents who move abroad often notice that their young children speak the new language fluently within a year, while they themselves still struggle to follow a conversation. But research suggests that the picture is more complicated than the popular saying 'younger is better' implies.

B. In controlled studies, adults often learn faster than children at the beginning. They can understand grammar rules when these are explained, they have a larger vocabulary in their first language to build on, and they are better at using learning strategies such as taking notes. In one experiment, adult beginners learned more Spanish in their first months of classes than children of eight or nine did.

C. Children's advantage appears in the long run, and mainly in pronunciation. People who begin a new language before about the age of ten are much more likely to end up with an accent that native speakers cannot tell apart from their own. A large online study of nearly seven hundred thousand English learners suggested that the ability to master grammar also declines, but only after the late teenage years.

D. Researchers also stress that age is not the only factor. Children who move to a new country usually spend many hours a day at school surrounded by the language, while their parents may work with speakers of their first language and use the new one only for short tasks. In other words, children often receive far more input, and they are also less worried about making mistakes in front of others.

E. For adult learners, this suggests some practical lessons. Regular contact with the language, through conversation, films or reading, matters more than occasional long study sessions. Adults should also make use of their strengths, for example by studying how grammar works and setting clear goals. Being willing to make mistakes, as children are, helps as well.

F. Finally, a native-like accent is not necessary for successful communication. Many people who started a language as adults use it confidently at work and in daily life, and listeners care far more about whether they can be understood than about whether they sound like a native speaker.$t$, NULL);
    PERFORM pg_temp.ct_item(s, 131, 1, 'MULTIPLE_CHOICE', 'READING', $t$What is the purpose of paragraph A?$t$,
        pg_temp.ct_abc('To introduce a common belief that the text goes on to question', 'To report the results of an experiment', 'To give advice to adult learners'),
        pg_temp.ct_choice('A'),
        $t$Đoạn A nêu niềm tin phổ biến "children learn ... more easily than adults" rồi chuyển bằng "But research suggests that the picture is more complicated": đây là đoạn mở vấn đề. Thí nghiệm ở đoạn B, lời khuyên ở đoạn E.$t$,
        NULL, ARRAY['R60_SKIM_STRUCTURE']);
    PERFORM pg_temp.ct_item(s, 132, 2, 'MULTIPLE_CHOICE', 'READING', $t$According to paragraph B, why do adults often learn faster at first?$t$,
        pg_temp.ct_abc('They can understand grammar rules when these are explained', 'They spend more hours surrounded by the language', 'They are less worried about making mistakes'),
        pg_temp.ct_choice('A'),
        $t$Đoạn B: người lớn "can understand grammar rules when these are explained". B và C là lợi thế của trẻ em ở đoạn D.$t$,
        NULL, ARRAY['TR_R_SCANNING']);
    PERFORM pg_temp.ct_item(s, 133, 3, 'TRUE_FALSE_NOT_GIVEN', 'READING', $t$Statement: "In one experiment, adult beginners learned more Spanish at first than children aged eight or nine."$t$,
        pg_temp.ct_tfng_options(), pg_temp.ct_tfng('TRUE'),
        $t$TRUE. Đoạn B: "adult beginners learned more Spanish in their first months of classes than children of eight or nine did".$t$,
        NULL, ARRAY['TFNG_FALSE_VS_NOT_GIVEN']);
    PERFORM pg_temp.ct_item(s, 134, 4, 'TRUE_FALSE_NOT_GIVEN', 'READING', $t$Statement: "People who start a language after the age of ten can never use it confidently."$t$,
        pg_temp.ct_tfng_options(), pg_temp.ct_tfng('FALSE'),
        $t$FALSE. Bắt đầu sau 10 tuổi chỉ khó có giọng như người bản xứ (đoạn C); đoạn F nói nhiều người học khi đã trưởng thành "use it confidently at work and in daily life".$t$,
        NULL, ARRAY['TFNG_FALSE_VS_NOT_GIVEN']);
    PERFORM pg_temp.ct_item(s, 135, 5, 'TRUE_FALSE_NOT_GIVEN', 'READING', $t$Statement: "The online study of English learners was carried out by a university in the United States."$t$,
        pg_temp.ct_tfng_options(), pg_temp.ct_tfng('NOT_GIVEN'),
        $t$NOT GIVEN. Đoạn C chỉ nói "A large online study of nearly seven hundred thousand English learners"; bài không nói ai thực hiện nghiên cứu.$t$,
        NULL, ARRAY['TFNG_FALSE_VS_NOT_GIVEN']);
    PERFORM pg_temp.ct_item(s, 136, 6, 'FILL_IN_BLANK', 'READING', $t$Children who move abroad usually receive far more ______ in the new language than their parents. Write ONE WORD from the passage.$t$, NULL,
        pg_temp.ct_fill1('input'),
        $t$Đoạn D: "In other words, children often receive far more input".$t$,
        NULL, ARRAY['R60_SUMMARY_COMPLETION']);
    PERFORM pg_temp.ct_item(s, 137, 7, 'MULTIPLE_CHOICE', 'READING', $t$In paragraph D, the word 'stress' is closest in meaning to$t$,
        pg_temp.ct_abc('emphasise', 'worry', 'test'),
        pg_temp.ct_choice('A'),
        $t$"Researchers also stress that age is not the only factor": các nhà nghiên cứu nhấn mạnh một ý. Ở đây "stress" là động từ đi với mệnh đề "that", không mang nghĩa lo lắng.$t$,
        NULL, ARRAY['TR_R_WORD_IN_CONTEXT']);
    PERFORM pg_temp.ct_item(s, 138, 8, 'FILL_IN_BLANK', 'READING', $t$Regular ______ with the language matters more than occasional long study sessions. Write ONE WORD from the passage.$t$, NULL,
        pg_temp.ct_fill1('contact'),
        $t$Đoạn E: "Regular contact with the language ... matters more than occasional long study sessions".$t$,
        NULL, ARRAY['PR_SENTENCE_COMPLETION']);
    PERFORM pg_temp.ct_item(s, 139, 9, 'MULTIPLE_CHOICE', 'READING', $t$Which paragraph gives practical advice to adult learners?$t$,
        pg_temp.ct_abc('Paragraph C', 'Paragraph D', 'Paragraph E'),
        pg_temp.ct_choice('C'),
        $t$Đoạn E mở bằng "For adult learners, this suggests some practical lessons" rồi nêu các lời khuyên.$t$,
        NULL, ARRAY['PR_MATCHING_INFORMATION']);
    PERFORM pg_temp.ct_item(s, 140, 10, 'MULTIPLE_CHOICE', 'READING', $t$What is the main idea of paragraph F?$t$,
        pg_temp.ct_abc('Being understood matters more than sounding like a native speaker', 'Adults can lose their accent with enough practice', 'Listeners prefer to talk to native speakers'),
        pg_temp.ct_choice('A'),
        $t$Câu chủ đề: "a native-like accent is not necessary for successful communication", và người nghe quan tâm hơn tới việc hiểu được người nói.$t$,
        NULL, ARRAY['DEMO_READING_MAIN_IDEA']);

    -- Writing Task 1: daily water use (table)
    s := pg_temp.ct_section(292, v_version, 'Writing Task 1: Daily water use', 'WRITING', 5, 1, task1_intro);
    PERFORM pg_temp.ct_item(s, 141, 1, 'ESSAY', 'WRITING',
        $t$Task 1: The table shows the average amount of water, in litres, used by one person each day in five countries in 2000 and 2020. The USA: 380 and 310. The UK: 150 and 140. Spain: 160 and 130. China: 90 and 120. India: 80 and 110. Summarise the information by selecting and reporting the main features, and make comparisons where relevant. Write at least 150 words.$t$,
        NULL,
        '{"type":"ESSAY","task":"TASK_1","minWords":150,"passBand":6,"chartFacts":"Average daily water use per person (litres) in 2000 and 2020. USA: 380, 310. UK: 150, 140. Spain: 160, 130. China: 90, 120. India: 80, 110. Key features: use fell in the USA, the UK and Spain but rose in China and India; the USA used by far the most in both years and had the largest fall (70 litres); India used the least in both years; China and India each rose by 30 litres; the UK changed least (down 10 litres)."}'::jsonb,
        $t$Model answer:

The table compares how much water an average person used each day in five countries in 2000 and 2020.

Overall, daily water use fell in the USA, the UK and Spain, while it rose in China and India. The USA consumed by far the most water in both years, whereas India consumed the least.

In 2000, an American used 380 litres a day, more than twice as much as a person in Spain (160 litres) or the UK (150 litres). Twenty years later, the figure for the USA had dropped by 70 litres to 310, the largest decrease of all. Spain also saw a fall, to 130 litres, while the UK changed only slightly, from 150 to 140 litres.

By contrast, consumption in the two Asian countries increased. In China it went up from 90 to 120 litres, and in India from 80 to 110 litres, a rise of 30 litres in each case. Even so, both remained well below the level of the USA.$t$,
        $t$Overview nêu hai nhóm xu hướng (ba nước giảm, hai nước tăng) cùng nước cao nhất và thấp nhất, không kèm số liệu; thân bài nhóm theo xu hướng thay vì tả từng nước một. Viết ít nhất 150 từ.$t$,
        ARRAY['DEMO_READING_W1_CHART', 'DEMO_WRITING_TREND_LANGUAGE', 'W60_T1_KEY_FEATURES']);

    -- Writing Task 2: working after retirement age (advantages and disadvantages)
    s := pg_temp.ct_section(293, v_version, 'Writing Task 2: Working after retirement age', 'WRITING', 6, 2, task2_intro);
    PERFORM pg_temp.ct_item(s, 142, 1, 'ESSAY', 'WRITING',
        $t$Task 2: In many countries, more and more people are continuing to work after the traditional retirement age. Do the advantages of this development outweigh the disadvantages? Give reasons for your answer and include any relevant examples from your own knowledge or experience. Write at least 250 words.$t$,
        NULL,
        '{"type":"ESSAY","task":"TASK_2","minWords":250,"passBand":6}'::jsonb,
        $t$Model answer:

In many parts of the world, a growing number of people are staying in work beyond the usual retirement age. Although this trend has some drawbacks, I believe that its advantages are more significant.

The main disadvantage is the effect on younger workers. When older employees remain in senior positions for longer, there are fewer opportunities for promotion, and graduates may find it harder to get their first job. Furthermore, some jobs are physically demanding, and older workers in these roles may face a higher risk of injury or health problems.

However, the benefits are considerable. Firstly, older employees have years of experience and knowledge that are difficult to replace. For example, an experienced engineer can train new staff and help a company to avoid costly mistakes. Secondly, working longer allows people to save more money for retirement and reduces the pressure on state pensions, which is a serious problem in countries with ageing populations. Finally, many people enjoy their work, and staying active can improve their mental health and give them a sense of purpose.

These advantages are greatest when working past retirement age is a choice rather than a requirement. If employers offer flexible or part-time contracts, older people can continue to contribute while leaving room for younger colleagues.

In conclusion, although later retirement can limit chances for young people and may be hard for those in physical jobs, the economic and personal benefits mean that this development is largely positive.$t$,
        $t$Nêu rõ lập trường ở mở bài (lợi lớn hơn hại); một đoạn cho bất lợi, một đoạn cho lợi ích nối bằng Firstly, Secondly, Finally; kết bài nhắc lại lập trường. Viết ít nhất 250 từ.$t$,
        ARRAY['TR_W_OPINION', 'DEMO_WRITING_LINKING', 'W60_PARAGRAPH_COHESION']);
END $seed$;
