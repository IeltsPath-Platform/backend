-- AI-authored draft practice material; an IELTS-qualified examiner must review it before learner release.
-- "Main idea or detail" (DR_IDEA_OR_DETAIL) had one error code, taking a detail for the main idea. Two other usual mistakes
-- on the same point had no code: choosing a main idea wider than the paragraph, and answering a detail question with
-- another detail of the same passage. Each gets an error code, its trap point beside the parent point, and four practice
-- sets of four multiple-choice questions on a four-paragraph passage. Three questions of a set hold a trap of the code and
-- one holds none. Package ids follow those of the older trap sets, so where sets are otherwise equal the older ones still
-- come first. An existing code, point or set is left as it is.

-- 1. The error codes.
INSERT INTO error_types (code, name, category, severity, knowledge_point_id, fix_hint, status, review_status, skills)
SELECT e.code, e.name, 'READING_STRATEGY', 2, parent.id, e.fix_hint, 'ACTIVE', 'APPROVED', ARRAY['READING']
FROM (VALUES
    ('MAIN_IDEA_TOO_BROAD', 'Chọn ý chính quá rộng',
     'Đáp án này nói rộng hơn những gì đoạn văn viết. Chỉ chọn ý mà các câu trong đoạn cùng làm rõ.'),
    ('WRONG_DETAIL_SELECTED', 'Lấy nhầm chi tiết khác',
     'Chi tiết này có trong bài nhưng trả lời cho một câu hỏi khác. Đọc lại từ khóa của câu hỏi rồi tìm đúng câu chứa nó.')
) AS e(code, name, fix_hint)
JOIN knowledge_points parent ON parent.code = 'DR_IDEA_OR_DETAIL' AND parent.status = 'ACTIVE'
WHERE NOT EXISTS (SELECT 1 FROM error_types existing WHERE existing.code = e.code);

-- 2. The trap point of each code, and the link from the code to it.
INSERT INTO knowledge_points (topic_id, code, name, kind, learning_type, skill, description, status)
SELECT parent.topic_id, 'TRAP_' || et.code, et.name, parent.kind, parent.learning_type, parent.skill, et.fix_hint, 'ACTIVE'
FROM error_types et
JOIN knowledge_points parent ON parent.id = et.knowledge_point_id
WHERE et.code IN ('MAIN_IDEA_TOO_BROAD', 'WRONG_DETAIL_SELECTED')
  AND et.trap_knowledge_point_id IS NULL
  AND NOT EXISTS (SELECT 1 FROM knowledge_points existing WHERE existing.code = 'TRAP_' || et.code);

UPDATE error_types et
SET trap_knowledge_point_id = trap.id, updated_at = CURRENT_TIMESTAMP
FROM knowledge_points trap
WHERE trap.code = 'TRAP_' || et.code
  AND et.code IN ('MAIN_IDEA_TOO_BROAD', 'WRONG_DETAIL_SELECTED')
  AND et.trap_knowledge_point_id IS NULL;

-- Refuse to finish if a code could not be shown to a learner.
DO $$
BEGIN
    IF (SELECT count(*) FROM error_types et
        JOIN knowledge_points parent ON parent.id = et.knowledge_point_id AND parent.status = 'ACTIVE'
        JOIN knowledge_points trap ON trap.id = et.trap_knowledge_point_id AND trap.status = 'ACTIVE'
                                  AND trap.topic_id = parent.topic_id
        WHERE et.code IN ('MAIN_IDEA_TOO_BROAD', 'WRONG_DETAIL_SELECTED')) <> 2 THEN
        RAISE EXCEPTION 'each new reading error code must have an active trap point beside its active parent point';
    END IF;
END $$;

-- 3. The sets and their questions.
CREATE TEMP TABLE rt_sets (
    seed_no INT PRIMARY KEY,
    error_code TEXT NOT NULL,
    set_no INT NOT NULL,
    package_title TEXT NOT NULL,
    passage TEXT NOT NULL
) ON COMMIT DROP;

INSERT INTO rt_sets VALUES
(401, 'MAIN_IDEA_TOO_BROAD', 1, 'Keeping a main idea as narrow as the paragraph',
 'A. The town library now lends tools as well as books. Residents can borrow drills, ladders and sewing machines for a week at no cost. Staff say most of these items are used only once or twice a year, so sharing them saves households money and cupboard space.'
 || E'\n' || 'B. Since the bridge on Mill Lane closed for repairs, buses have had to take a longer route through the old town. Journeys that once lasted ten minutes now take almost half an hour, and several passengers have complained that they arrive late for work.'
 || E'\n' || 'C. At Greenhill School, pupils grow the vegetables that are served at lunch. Teachers have noticed that children who plant carrots and beans themselves are far more willing to eat them than those who simply find them on a plate.'
 || E'\n' || 'D. The swimming club meets at the leisure centre on Tuesday and Friday evenings. New members pay nothing for their first two sessions and can join a coaching group in September.'),
(402, 'MAIN_IDEA_TOO_BROAD', 2, 'Matching the main idea to what is written',
 'A. When the city museum began opening until nine o''clock on Thursdays, its visitor numbers rose by a third. Most of the extra visitors were people with full-time jobs who could not come during normal hours.'
 || E'\n' || 'B. Farmers in the valley have started planting strips of wild flowers beside their wheat. The flowers attract insects that eat crop pests, and as a result the farmers have cut the amount of pesticide they buy by almost half.'
 || E'\n' || 'C. The company lets its designers choose when they start work, provided that everyone is present between eleven and three. Managers report that the team now misses fewer deadlines, because people work at the time of day when they concentrate best.'
 || E'\n' || 'D. The old railway station was sold in 2018. It now contains a bakery, a small cinema and a bicycle repair shop, and the former ticket office is used for evening classes.'),
(403, 'MAIN_IDEA_TOO_BROAD', 3, 'Rejecting main ideas that say too much',
 'A. Many drivers on the island are switching to small electric cars. No journey there is longer than forty kilometres, so a single charge easily lasts the whole day, and petrol has to be brought in by ship at great expense.'
 || E'\n' || 'B. Doctors at one clinic send patients a text message the day before an appointment. Since the messages began, the number of people who fail to turn up has dropped by half, which gives the doctors time to see ten more patients each week.'
 || E'\n' || 'C. The village cinema was about to close when a group of residents bought it together. They now sell the tickets, choose the films and clean the seats themselves, and the cinema made a small profit last year for the first time in a decade.'
 || E'\n' || 'D. The new footpath follows the river for six kilometres. There are benches at every kilometre, and a cafe in the old boathouse serves hot food until four o''clock.'),
(404, 'MAIN_IDEA_TOO_BROAD', 4, 'Finding the right size for a main idea',
 'A. A supermarket has put a slow checkout in each of its stores. Cashiers there are told not to hurry, and they chat with customers while they work. The idea is aimed at older shoppers, some of whom say it is their only conversation of the day.'
 || E'\n' || 'B. Bees kept on city roofs often produce more honey than bees in the countryside. Parks and gardens offer many kinds of flower from spring to autumn, while a field of a single crop may bloom for only three weeks.'
 || E'\n' || 'C. The football club no longer prints tickets. Fans show a code on their phones at the gate, and the queues that used to form before every match have almost disappeared.'
 || E'\n' || 'D. Guests at the mountain hut sleep in rooms for four or eight people. Breakfast is included in the price, but towels must be brought from home or rented for two euros.'),
(405, 'WRONG_DETAIL_SELECTED', 1, 'Finding the detail the question asks for',
 'A. The harbour ferry was built in 1964 and carried cars until 1998, when a road bridge opened. It was repaired in 2011 and now takes tourists around the bay every summer.'
 || E'\n' || 'B. Entry to the science park costs eight euros for adults and five for students. A yearly card costs thirty euros, and children under six do not need a ticket.'
 || E'\n' || 'C. The race starts in Alder Square at nine in the morning. Runners pass the cathedral after five kilometres, and the finish line is at the sports ground, where medals are handed out at noon.'
 || E'\n' || 'D. Cooking with the sun is becoming popular in the region. A simple box lined with foil can boil water in an hour, costs very little to make and produces no smoke, so families spend less on fuel and breathe cleaner air at home.'),
(406, 'WRONG_DETAIL_SELECTED', 2, 'Checking which fact answers the question',
 'A. The survey was sent to 900 households. Of these, 540 replied, and 60 families agreed to be interviewed at home by the research team.'
 || E'\n' || 'B. Maria Lopez designed the garden, her brother Daniel planted the trees, and the local firm Stonecraft laid the paths. The garden won a national prize last spring.'
 || E'\n' || 'C. Workers cover the young plants with straw to keep the soil damp. Later, in October, they put up nets to protect the fruit from birds.'
 || E'\n' || 'D. Many small shops on Baker Street have begun to open on Sundays. Owners say that the street is busier at weekends than it used to be, and that Sunday is now their second-best day for sales.'),
(407, 'WRONG_DETAIL_SELECTED', 3, 'Reading the keyword before choosing a detail',
 'A. The tower is 95 metres tall and has 18 floors. Visitors can take a lift to the viewing deck on the 15th floor, where a small restaurant seats 40 people.'
 || E'\n' || 'B. Plastic bottles are collected on Mondays, paper on Wednesdays and garden waste on the first Friday of each month. Glass has to be taken to the recycling centre.'
 || E'\n' || 'C. Penguins on the island lose weight while they look after their eggs, because they cannot leave the nest to feed. The greatest danger to the chicks, however, is heavy rain, which makes their feathers wet before they are waterproof.'
 || E'\n' || 'D. A charity in the port gives old fishing nets a second life. Volunteers clean the nets and sell them to a factory that turns them into carpets, and the money pays for beach cleaning.'),
(408, 'WRONG_DETAIL_SELECTED', 4, 'Separating two facts in the same paragraph',
 'A. The hotel opened in May with 30 rooms. By September it employed 45 people, and the owners hope to add a further 12 rooms next year.'
 || E'\n' || 'B. In the first test, the new battery lasted nine hours. After the engineers changed the cover, it lasted eleven hours, although the company had promised customers twelve.'
 || E'\n' || 'C. Tickets for the concert can be bought online or at the theatre. People who pay online receive a free programme, while those who buy at the theatre avoid the two-euro booking fee.'
 || E'\n' || 'D. Trees planted beside the main road have made it quieter. Their leaves soften the noise of traffic, and people who live nearby say that they can now sleep with their windows open.');

CREATE TEMP TABLE rt_items (
    seed_no INT NOT NULL,
    question_no INT NOT NULL,
    stem TEXT NOT NULL,
    option_a TEXT NOT NULL,
    option_b TEXT NOT NULL,
    option_c TEXT NOT NULL,
    correct_key TEXT NOT NULL,
    trap_key TEXT,
    explanation TEXT NOT NULL,
    PRIMARY KEY (seed_no, question_no)
) ON COMMIT DROP;

INSERT INTO rt_items VALUES
(401, 1, 'What is the main idea of paragraph A about the town library?',
 'Libraries are important to modern society.', 'The library lends tools that households rarely need.', 'The library plans to stop lending books.',
 'B', 'A',
 'Every sentence is about lending tools. A is about all libraries and their place in society, which is much wider than the paragraph.'),
(401, 2, 'What is the main idea of paragraph B about the buses?',
 'A bridge closure has made some bus journeys much slower.', 'The bridge on Mill Lane is being replaced by a tunnel.', 'Public transport has many problems.',
 'A', 'C',
 'The paragraph deals with one closure and its effect on journey times. C covers all public transport and goes beyond the text.'),
(401, 3, 'What is the main idea of paragraph C about Greenhill School?',
 'Schools should teach children about healthy living.', 'Pupils at the school cook lunch for their teachers.', 'Children are more willing to eat vegetables that they have grown.',
 'C', 'A',
 'The paragraph makes one point about growing and eating vegetables. Healthy living in general is wider than what is written.'),
(401, 4, 'According to paragraph D, what can new members of the swimming club do for free?',
 'Attend their first two sessions', 'Join a coaching group all year', 'Use the leisure centre at weekends',
 'A', NULL,
 'Paragraph D says new members pay nothing for their first two sessions.'),
(402, 1, 'What is the main idea of paragraph A about the city museum?',
 'Late opening has brought in people who work during the day.', 'Culture matters to everyone who lives in a city.', 'The museum has raised its ticket prices.',
 'A', 'B',
 'The paragraph explains who came once the museum opened late. B is a general claim about culture that the text never makes.'),
(402, 2, 'What is the main idea of paragraph B about the farmers?',
 'Farmers in the valley no longer grow wheat.', 'Farming affects the environment in many ways.', 'Planting wild flowers has helped farmers use less pesticide.',
 'C', 'B',
 'The flowers, the insects and the lower pesticide use form one point. B could introduce a whole book on farming, so it is too broad.'),
(402, 3, 'What is the main idea of paragraph C about the designers?',
 'Flexible starting times have helped the team meet its deadlines.', 'Working life has changed a great deal in recent years.', 'The designers are required to start at eleven.',
 'A', 'B',
 'The paragraph is about one rule in one company. Changes in working life everywhere are outside the text.'),
(402, 4, 'According to paragraph D, what is the former ticket office used for?',
 'Repairing bicycles', 'Evening classes', 'Showing films',
 'B', NULL,
 'The last sentence says the former ticket office is used for evening classes.'),
(403, 1, 'What is the main idea of paragraph A about cars on the island?',
 'Technology is changing the way people travel.', 'Cars will soon be banned from the island.', 'Electric cars suit the island because trips are short and petrol is costly.',
 'C', 'A',
 'The reasons given apply to this island only. A covers all technology and all travel, which is far wider than the paragraph.'),
(403, 2, 'What is the main idea of paragraph B about the clinic?',
 'Good communication is the key to success.', 'Reminder messages have reduced missed appointments at the clinic.', 'Patients prefer to telephone the clinic.',
 'B', 'A',
 'The paragraph reports the effect of reminder messages. A is a general saying that could fit almost any text.'),
(403, 3, 'What is the main idea of paragraph C about the village cinema?',
 'Residents saved their cinema by buying and running it.', 'Communities are stronger when people work together.', 'The cinema now shows only local films.',
 'A', 'B',
 'Each sentence is about this cinema and the residents who run it. B draws a lesson about all communities, so it says more than the text does.'),
(403, 4, 'According to paragraph D, where is the cafe?',
 'At the start of the footpath', 'Beside the last bench', 'In the old boathouse',
 'C', NULL,
 'Paragraph D places the cafe in the old boathouse.'),
(404, 1, 'What is the main idea of paragraph A about the supermarket?',
 'A slow checkout gives older shoppers a chance to talk.', 'The supermarket has too few cashiers.', 'Loneliness is a serious problem in modern life.',
 'A', 'C',
 'The paragraph describes one service and its purpose. C is about a problem of the whole of modern life, which is only hinted at.'),
(404, 2, 'What is the main idea of paragraph B about bees?',
 'Bees are essential to life on Earth.', 'City bees can make more honey because flowers are available for longer.', 'Honey from the city tastes different.',
 'B', 'A',
 'The text compares honey in the city and in the countryside. The value of bees to all life is much wider than this comparison.'),
(404, 3, 'What is the main idea of paragraph C about the football club?',
 'Smartphones have changed every part of our lives.', 'Fewer fans are going to matches this year.', 'Phone tickets have cut the queues at matches.',
 'C', 'A',
 'The paragraph covers one change at one club. ''Every part of our lives'' goes far beyond it.'),
(404, 4, 'According to paragraph D, what is included in the price of a night at the hut?',
 'A towel', 'Breakfast', 'A private room',
 'B', NULL,
 'Paragraph D says breakfast is included. Towels have to be brought or rented.'),
(405, 1, 'According to paragraph A, when did the ferry stop carrying cars?',
 'In 1964', 'In 1998', 'In 1985',
 'B', 'A',
 'The ferry carried cars until 1998. The year 1964 is in the paragraph, but it is when the ferry was built.'),
(405, 2, 'According to paragraph B, how much does a student pay to enter the science park?',
 'Five euros', 'Ten euros', 'Eight euros',
 'A', 'C',
 'Students pay five euros. Eight euros is also given, but it is the price for adults.'),
(405, 3, 'According to paragraph C, where does the race finish?',
 'At the railway station', 'At the cathedral', 'At the sports ground',
 'C', 'B',
 'The finish line is at the sports ground. Runners only pass the cathedral after five kilometres.'),
(405, 4, 'What is the main idea of paragraph D about cooking with the sun?',
 'Sun cooking helps families save fuel and have cleaner air.', 'Sun cooking is forbidden in some regions.', 'Foil has become expensive in the region.',
 'A', NULL,
 'The details about cost, fuel and smoke all support the benefits of cooking with the sun.'),
(406, 1, 'According to paragraph A, how many households replied to the survey?',
 '900', '540', '300',
 'B', 'A',
 '540 households replied. The survey was sent to 900, which answers a different question.'),
(406, 2, 'According to paragraph B, who planted the trees in the garden?',
 'Maria Lopez', 'The head of the prize committee', 'Daniel Lopez',
 'C', 'A',
 'Daniel, Maria''s brother, planted the trees. Maria is named in the same sentence, but she designed the garden.'),
(406, 3, 'According to paragraph C, why do workers put straw on the young plants?',
 'To keep the soil damp', 'To stop birds eating the fruit', 'To keep the plants warm at night',
 'A', 'B',
 'Straw keeps the soil damp. Birds are mentioned too, but the nets are used against them.'),
(406, 4, 'What is the main idea of paragraph D about the shops on Baker Street?',
 'The street has become dangerous at weekends.', 'Sunday opening is working well for small shops.', 'Most shops on the street have closed.',
 'B', NULL,
 'The busier street and the good sales both support the point that Sunday opening works well.'),
(407, 1, 'According to paragraph A, on which floor is the viewing deck?',
 'The 18th floor', 'The 15th floor', 'The 5th floor',
 'B', 'A',
 'The viewing deck is on the 15th floor. Eighteen is the total number of floors in the tower.'),
(407, 2, 'According to paragraph B, on which day is paper collected?',
 'Monday', 'Saturday', 'Wednesday',
 'C', 'A',
 'Paper is collected on Wednesdays. Monday is in the same sentence, but it is the day for plastic bottles.'),
(407, 3, 'According to paragraph C, what is the greatest danger to penguin chicks?',
 'A lack of food for the parents', 'Attacks by seabirds', 'Heavy rain',
 'C', 'A',
 'The paragraph names heavy rain as the greatest danger. The lack of food affects the parents on the nest, not the chicks.'),
(407, 4, 'What is the main idea of paragraph D about the charity?',
 'It reuses old fishing nets to help the coast.', 'It trains people to become fishermen.', 'It buys new nets for local boats.',
 'A', NULL,
 'Cleaning the nets, selling them and paying for beach cleaning all support this point.'),
(408, 1, 'According to paragraph A, how many rooms did the hotel have when it opened?',
 '30', '45', '20',
 'A', 'B',
 'The hotel opened with 30 rooms. Forty-five is the number of people it employed by September.'),
(408, 2, 'According to paragraph B, how long did the battery last after the cover was changed?',
 'Six hours', 'Nine hours', 'Eleven hours',
 'C', 'B',
 'With the new cover it lasted eleven hours. Nine hours was the result of the first test.'),
(408, 3, 'According to paragraph C, what do people who pay online receive?',
 'A cheaper ticket', 'A free programme', 'Tickets with no booking fee',
 'B', 'C',
 'Online buyers get a free programme. Avoiding the booking fee is the advantage of buying at the theatre.'),
(408, 4, 'What is the main idea of paragraph D about the trees?',
 'Trees have reduced the noise of the main road.', 'The main road is going to be closed.', 'Local people want the trees to be cut down.',
 'A', NULL,
 'The leaves softening the noise and the open windows both support this point.');

DO $$
DECLARE
    v_set RECORD;
    v_item RECORD;
    v_code TEXT;
    v_package UUID;
    v_package_version UUID;
    v_section UUID;
    v_asset UUID;
    v_question UUID;
    v_version UUID;
    v_parent UUID;
    v_number BIGINT;
BEGIN
    SELECT id INTO STRICT v_parent FROM knowledge_points WHERE code = 'DR_IDEA_OR_DETAIL';
    FOR v_set IN SELECT * FROM rt_sets ORDER BY seed_no LOOP
        v_code := 'PS-TRAP-' || v_set.error_code || '-' || v_set.set_no;
        CONTINUE WHEN EXISTS (SELECT 1 FROM content_packages WHERE code = v_code);
        v_package := ('81000000-0000-4000-8000-' || lpad(v_set.seed_no::text, 12, '0'))::uuid;
        v_package_version := md5('reading-scope-trap:package-version:' || v_code)::uuid;
        v_section := md5('reading-scope-trap:section:' || v_code)::uuid;
        v_asset := md5('reading-scope-trap:passage:' || v_code)::uuid;

        INSERT INTO content_packages (id, code, title, package_type, status, required_feature_key)
        VALUES (v_package, v_code, v_set.package_title, 'PRACTICE_SET', 'PUBLISHED', NULL);
        INSERT INTO content_package_versions (id, package_id, version_number, status, rules, schema_version, published_at)
        VALUES (v_package_version, v_package, 1, 'PUBLISHED', '{}'::jsonb, 1, CURRENT_TIMESTAMP);
        UPDATE content_packages SET current_published_version_id = v_package_version WHERE id = v_package;
        INSERT INTO content_sections (id, package_version_id, title, skill, sort_order, instructions)
        VALUES (v_section, v_package_version, v_set.package_title, 'READING', 1,
                'Choose the answer supported by the passage. Review the explanation after each question.');
        INSERT INTO content_assets (id, asset_type, text_content, validation_status, access_tier)
        VALUES (v_asset, 'PASSAGE', v_set.passage, 'VALID', 'PUBLIC');
        INSERT INTO content_asset_links (asset_id, section_id, sort_order) VALUES (v_asset, v_section, 0);

        FOR v_item IN SELECT * FROM rt_items WHERE seed_no = v_set.seed_no ORDER BY question_no LOOP
            v_question := md5('reading-scope-trap:question:' || v_code || ':' || v_item.question_no)::uuid;
            v_version := md5('reading-scope-trap:version:' || v_code || ':' || v_item.question_no)::uuid;
            UPDATE code_counters SET next_number = next_number + 1
            WHERE code_kind = 'QUESTION' AND scope_key = '' RETURNING next_number - 1 INTO v_number;
            INSERT INTO questions (id, question_type, skill, purpose, status, code, created_at)
            VALUES (v_question, 'MULTIPLE_CHOICE', 'READING', 'LEARNING', 'PUBLISHED',
                    'Q-' || lpad(v_number::text, 6, '0'), clock_timestamp());
            INSERT INTO question_versions (id, question_id, version_number, stem, options, answer_spec, schema_version,
                                           explanation, difficulty, status)
            VALUES (v_version, v_question, 1, v_item.stem,
                    jsonb_build_array(
                        jsonb_build_object('optionKey', 'A', 'content', v_item.option_a, 'sortOrder', 1),
                        jsonb_build_object('optionKey', 'B', 'content', v_item.option_b, 'sortOrder', 2),
                        jsonb_build_object('optionKey', 'C', 'content', v_item.option_c, 'sortOrder', 3)),
                    jsonb_build_object('type', 'CHOICE', 'correct', v_item.correct_key) ||
                        CASE WHEN v_item.trap_key IS NULL THEN '{}'::jsonb
                             ELSE jsonb_build_object('distractors', jsonb_build_object(v_item.trap_key, v_set.error_code)) END,
                    1, v_item.explanation, 'MEDIUM', 'PUBLISHED');
            UPDATE questions SET current_published_version_id = v_version WHERE id = v_question;
            INSERT INTO question_knowledge_points (question_version_id, knowledge_point_id, weight)
            VALUES (v_version, v_parent, 1.00);
            INSERT INTO section_questions (id, section_id, question_version_id, sort_order, max_score)
            VALUES (md5('reading-scope-trap:section-question:' || v_code || ':' || v_item.question_no)::uuid,
                    v_section, v_version, v_item.question_no, 1.00);
        END LOOP;
    END LOOP;
END $$;
