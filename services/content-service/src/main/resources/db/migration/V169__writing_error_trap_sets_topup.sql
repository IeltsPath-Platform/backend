-- AI-authored draft practice material; an IELTS-qualified examiner must review it before learner release.
-- Four common Writing grammar codes had a grammar point but no error-trap point and no trap practice sets: a comma
-- between two sentences (RUN_ON_SENTENCE), a finished past time with a wrong verb form (PAST_SIMPLE_TENSE), a wrongly
-- built comparative or superlative (COMPARISON) and a wrongly built passive (PASSIVE_VOICE). Each gets its trap point
-- under the same topic as its grammar point (as V118 did) and two practice sets of four multiple-choice questions mapped
-- to the grammar point. The wrong options that show the error carry the error code, so the error-trap review finds at
-- least two matching traps in a set. Correct keys within a set are spread so no key covers more than half of a set.
-- Nothing is changed for a code that already has a trap point, and a set that already exists is skipped.

-- 1. The trap point of each code, and the link from the code to it.
INSERT INTO knowledge_points (topic_id, code, name, kind, learning_type, skill, description, status)
SELECT parent.topic_id,
       'TRAP_' || et.code,
       et.name,
       parent.kind,
       parent.learning_type,
       parent.skill,
       et.fix_hint,
       'ACTIVE'
FROM error_types et
JOIN knowledge_points parent ON parent.id = et.knowledge_point_id
WHERE et.code IN ('RUN_ON_SENTENCE', 'PAST_SIMPLE_TENSE', 'COMPARISON', 'PASSIVE_VOICE')
  AND et.status = 'ACTIVE'
  AND parent.status = 'ACTIVE'
  AND et.trap_knowledge_point_id IS NULL
  AND NOT EXISTS (SELECT 1 FROM knowledge_points existing WHERE existing.code = 'TRAP_' || et.code);

UPDATE error_types et
SET trap_knowledge_point_id = trap.id,
    updated_at = CURRENT_TIMESTAMP
FROM knowledge_points trap
WHERE trap.code = 'TRAP_' || et.code
  AND et.code IN ('RUN_ON_SENTENCE', 'PAST_SIMPLE_TENSE', 'COMPARISON', 'PASSIVE_VOICE')
  AND et.trap_knowledge_point_id IS NULL
  AND et.knowledge_point_id IS NOT NULL;

-- Refuse to finish if a trap point could not be shown to a learner: each code needs an active trap point under the
-- same topic as its active grammar point, and the topic and course must be active.
DO $$
BEGIN
    IF EXISTS (
        SELECT 1 FROM error_types et
        LEFT JOIN knowledge_points parent ON parent.id = et.knowledge_point_id
        LEFT JOIN knowledge_points trap ON trap.id = et.trap_knowledge_point_id
        LEFT JOIN topics t ON t.id = parent.topic_id
        LEFT JOIN courses c ON c.id = t.course_id
        WHERE et.code IN ('RUN_ON_SENTENCE', 'PAST_SIMPLE_TENSE', 'COMPARISON', 'PASSIVE_VOICE')
          AND (parent.id IS NULL OR trap.id IS NULL OR trap.status <> 'ACTIVE' OR parent.status <> 'ACTIVE'
               OR t.status <> 'ACTIVE' OR c.status <> 'ACTIVE' OR trap.topic_id <> parent.topic_id)
    ) THEN
        RAISE EXCEPTION 'each topped-up Writing error code must have an active trap point under its active grammar point';
    END IF;
END $$;

-- 2. The sets.
CREATE TEMP TABLE wt_sets (
    seed_no INT PRIMARY KEY,
    error_code TEXT NOT NULL,
    set_no INT NOT NULL,
    parent_code TEXT NOT NULL,
    package_title TEXT NOT NULL
) ON COMMIT DROP;

INSERT INTO wt_sets VALUES
(401, 'RUN_ON_SENTENCE', 1, 'W50_COMPOUND_SENTENCES', 'Comma splices: joining two clauses'),
(402, 'RUN_ON_SENTENCE', 2, 'W50_COMPOUND_SENTENCES', 'Fixing a comma between two sentences'),
(403, 'PAST_SIMPLE_TENSE', 1, 'G40_PAST_SIMPLE', 'Past simple with a finished time'),
(404, 'PAST_SIMPLE_TENSE', 2, 'G40_PAST_SIMPLE', 'Past simple forms in Task 1 sentences'),
(405, 'COMPARISON', 1, 'G55_COMPARISON', 'Building comparatives and superlatives'),
(406, 'COMPARISON', 2, 'G55_COMPARISON', 'Than, the most and irregular comparatives'),
(407, 'PASSIVE_VOICE', 1, 'G55_PASSIVE_VOICE', 'Forming the passive in reports'),
(408, 'PASSIVE_VOICE', 2, 'G55_PASSIVE_VOICE', 'Passive or active in process descriptions');

CREATE TEMP TABLE wt_items (
    seed_no INT NOT NULL,
    question_no INT NOT NULL,
    stem TEXT NOT NULL,
    option_a TEXT NOT NULL,
    option_b TEXT NOT NULL,
    option_c TEXT NOT NULL,
    correct_key TEXT NOT NULL,
    trap_keys TEXT[],
    explanation TEXT NOT NULL,
    PRIMARY KEY (seed_no, question_no)
) ON COMMIT DROP;

-- RUN_ON_SENTENCE, set 1
INSERT INTO wt_items VALUES
(401, 1, 'Which sentence is correctly punctuated?',
 'The number of visitors rose and it reached 12 thousand in 2020.', 'The number of visitors rose, it reached 12 thousand in 2020.', 'The number of visitors rose it reached 12 thousand in 2020.',
 'A', ARRAY['B', 'C'],
 'Two complete clauses need a linking word or a full stop between them. B joins them with only a comma and C with nothing, but A uses "and".'),
(401, 2, 'Choose the correct way to join these sentences: Exports fell in 2019. They recovered in 2020.',
 'Exports fell in 2019, they recovered in 2020.', 'Exports fell in 2019, but they recovered in 2020.', 'Exports fell in 2019 but, they recovered in 2020.',
 'B', ARRAY['A'],
 'A comma alone cannot join two complete sentences. "But" shows the contrast, and the comma comes before it, not after it.'),
(401, 3, 'Which word completes the sentence correctly? Fuel prices have risen sharply, ___ many drivers now use public transport.',
 'but', 'or', 'so',
 'C', NULL,
 '"So" shows the result of the first clause. "But" would show a contrast and "or" an alternative, and neither fits the meaning.'),
(401, 4, 'Which sentence joins two complete clauses with a semicolon correctly?',
 'Rainfall was high in March; it fell sharply in April.', 'Rainfall was high in March; and it fell sharply in April.', 'Rainfall was high in March; because fell sharply in April.',
 'A', NULL,
 'A semicolon can replace a conjunction between two complete clauses, so no "and" follows it. In C the second part has no subject and cannot stand as a clause.');

-- RUN_ON_SENTENCE, set 2
INSERT INTO wt_items VALUES
(402, 1, 'Which sentence about the oil price is correct?',
 'The price of oil rose in 2010, it fell in 2012.', 'The price of oil rose in 2010, and it fell in 2012.', 'The price of oil rose in 2010 it fell in 2012.',
 'B', ARRAY['A', 'C'],
 'Each part is a complete clause, so a linking word is needed. A has only a comma and C has no punctuation, so both run two sentences together.'),
(402, 2, 'Which sentence gives a reason for studying abroad correctly?',
 'Many students study abroad, they want to improve their English.', 'Many students study abroad they want to improve their English.', 'Many students study abroad because they want to improve their English.',
 'C', ARRAY['A', 'B'],
 '"Because" links the reason to the main clause. Without it the two clauses are run together, with a comma in A and with nothing in B.'),
(402, 3, 'Which sentence compares two data sources correctly?',
 'The graph shows a rise, the table shows a fall.', 'The graph shows a rise the table shows a fall.', 'The graph shows a rise, whereas the table shows a fall.',
 'C', ARRAY['A', 'B'],
 '"Whereas" joins two complete clauses that contrast. A and B put two independent clauses side by side with no linking word.'),
(402, 4, 'Which conjunction completes the sentence correctly? The bus service is cheap, ___ it is often late.',
 'yet', 'so', 'then',
 'A', NULL,
 '"Yet" shows a contrast between cheap and late. "So" would show a result that does not follow, and "then" is an adverb that cannot join two clauses after a comma.');

-- PAST_SIMPLE_TENSE, set 1
INSERT INTO wt_items VALUES
(403, 1, 'In 2005, the number of tourists ___ 2 million.',
 'reached', 'reaches', 'reach',
 'A', ARRAY['B', 'C'],
 '"In 2005" is a finished time, so the past simple "reached" is needed. The present form and the base form do not fit a past year.'),
(403, 2, 'Last year, the company ___ three new offices.',
 'open', 'opened', 'opens',
 'B', ARRAY['A', 'C'],
 'A finished time such as "last year" takes the past simple: opened.'),
(403, 3, 'Which sentence about population growth is correct?',
 'The population grow by 5% between 1990 and 2000.', 'The population grows by 5% between 1990 and 2000.', 'The population grew by 5% between 1990 and 2000.',
 'C', ARRAY['A', 'B'],
 'The period 1990 to 2000 is finished, so the past simple "grew" is correct. "Grow" and "grows" are not past forms.'),
(403, 4, 'Choose the correct past form of the verb: Sales ___ sharply in 2020.',
 'fell', 'falled', 'fallen',
 'A', NULL,
 '"Fall" is irregular: fall, fell, fallen. The past simple is "fell"; "falled" does not exist and "fallen" is the past participle.');

-- PAST_SIMPLE_TENSE, set 2
INSERT INTO wt_items VALUES
(404, 1, 'In 1990, the unemployment rate ___ 9%.',
 'is', 'was', 'has been',
 'B', ARRAY['A'],
 'The year 1990 is finished, so the past simple "was" is needed. "Is" describes the present.'),
(404, 2, 'Last month, the museum ___ more visitors than ever before.',
 'welcome', 'welcomes', 'welcomed',
 'C', ARRAY['A', 'B'],
 '"Last month" is a finished time, so the past simple "welcomed" is correct.'),
(404, 3, 'Which sentence is a correct negative in the past simple?',
 'Sales did not fall in 2012.', 'Sales did not fell in 2012.', 'Sales not fell in 2012.',
 'A', NULL,
 'The past simple negative uses "did not" plus the base form. After "did not" the verb stays "fall".'),
(404, 4, 'Which time phrase normally goes with the past simple?',
 'since 2010', 'in 2010', 'at the moment',
 'B', NULL,
 'A finished point in time such as "in 2010" takes the past simple. "Since 2010" usually takes the present perfect and "at the moment" the present continuous.');

-- COMPARISON, set 1
INSERT INTO wt_items VALUES
(405, 1, 'Which sentence compares the cost of two kinds of transport correctly?',
 'Train travel is more cheaper than air travel.', 'Train travel is cheaper than air travel.', 'Train travel is cheaper then air travel.',
 'B', ARRAY['A', 'C'],
 'A short adjective takes -er, not "more" as well. After a comparative the word is "than"; "then" is about time.'),
(405, 2, 'Of the four cities, City B has ___ population.',
 'the larger', 'the most large', 'the largest',
 'C', ARRAY['A', 'B'],
 'The superlative of a short adjective is formed with -est: the largest. "The larger" compares only two things and "the most large" is not used.'),
(405, 3, 'Which sentence about the results is correct?',
 'The results this year are better than they were last year.', 'The results this year are more good than they were last year.', 'The results this year are gooder than they were last year.',
 'A', ARRAY['B', 'C'],
 '"Good" has an irregular comparative: better. "More good" and "gooder" are not used.'),
(405, 4, 'Choose the correct sentence about equal fares.',
 'Bus fares are as higher as train fares.', 'Bus fares are as high as train fares.', 'Bus fares are high as train fares.',
 'B', ARRAY['A'],
 'To say two things are equal use as + adjective + as, with the basic form of the adjective.');

-- COMPARISON, set 2
INSERT INTO wt_items VALUES
(406, 1, 'Which sentence describes the best month for sales correctly?',
 'Sales in March were the most highest of the year.', 'Sales in March were the highest of the year.', 'Sales in March were the more high of the year.',
 'B', ARRAY['A', 'C'],
 'The superlative of "high" is "the highest". Do not add "most" to an adjective that already ends in -est, and "more" is for comparing two things.'),
(406, 2, 'Cycling is ___ driving in the city centre.',
 'more quick than', 'quicker then', 'quicker than',
 'C', ARRAY['A', 'B'],
 'The comparative of "quick" is "quicker", and it is followed by "than", not "then".'),
(406, 3, 'Which sentence compares two tests correctly?',
 'The second test was more difficult than the first.', 'The second test was difficulter than the first.', 'The second test was most difficult than the first.',
 'A', ARRAY['B', 'C'],
 'A long adjective such as "difficult" takes "more" before it. "Difficulter" is not a word and "most" is for superlatives.'),
(406, 4, 'Choose the correct form: The more we practise, ___ we become.',
 'the better', 'the best', 'the more good',
 'A', ARRAY['C'],
 'In "the more ..., the better ..." both parts use a comparative, and the comparative of "good" is "better".');

-- PASSIVE_VOICE, set 1
INSERT INTO wt_items VALUES
(407, 1, 'Which sentence reports who collected the questionnaires correctly?',
 'The questionnaires were collect by a team of researchers.', 'The questionnaires were collected by a team of researchers.', 'The questionnaires collected by a team of researchers.',
 'B', ARRAY['A'],
 'The passive is be + past participle: were collected. "Collect" is the base form, so A is wrongly built.'),
(407, 2, 'Complete the sentence: Rice ___ by farmers in many parts of Asia.',
 'is grow', 'grows', 'is grown',
 'C', ARRAY['A', 'B'],
 'The farmers do the growing and the rice receives the action, so the passive "is grown" is needed. "Is grow" uses the base form and "grows" is active.'),
(407, 3, 'Which sentence is passive?',
 'A new library was built by the council.', 'The council built a new library.', 'The council is building a new library.',
 'A', NULL,
 'In a passive sentence the receiver of the action is the subject and the verb is be + past participle: was built.'),
(407, 4, 'Complete the sentence: The results of the survey ___ yesterday.',
 'published', 'were published', 'were publish',
 'B', ARRAY['A', 'C'],
 'The results receive the action and the time is past, so the past passive "were published" is needed.');

-- PASSIVE_VOICE, set 2
INSERT INTO wt_items VALUES
(408, 1, 'Which sentence describes the position of a bridge correctly?',
 'The bridge was locate near the river.', 'The bridge is locate near the river.', 'The bridge is located near the river.',
 'C', ARRAY['A', 'B'],
 '"Be located" is a passive: be + past participle. The base form "locate" cannot follow "is" or "was".'),
(408, 2, 'Complete the sentence: Old buildings in the city centre ___ by the council every year.',
 'are repaired', 'are repair', 'repairs',
 'A', ARRAY['B', 'C'],
 'The buildings receive the action, so the present passive "are repaired" is needed. "Repairs" is an active singular verb and does not fit.'),
(408, 3, 'Which sentence correctly turns the active sentence "The company launched the product in 2018" into the passive?',
 'The product launched by the company in 2018.', 'The product was launched by the company in 2018.', 'The product was launch by the company in 2018.',
 'B', ARRAY['C'],
 'The passive needs was + past participle. A has no form of be and C uses the base form "launch".'),
(408, 4, 'Complete the sentence: The experiment ___ in two stages.',
 'carries out', 'is carry out', 'is carried out',
 'C', ARRAY['A', 'B'],
 'The experiment receives the action, so the present passive "is carried out" is needed. "Carries out" is active and "is carry out" uses the base form.');

-- 3. The packages, sections and questions. Ids come from the set and question codes, so a second run changes nothing.
CREATE OR REPLACE FUNCTION pg_temp.wt_seed_sets() RETURNS VOID LANGUAGE plpgsql AS $fn$
DECLARE
    v_set RECORD;
    v_item RECORD;
    v_code TEXT;
    v_package UUID;
    v_package_version UUID;
    v_section UUID;
    v_question UUID;
    v_version UUID;
    v_parent UUID;
    v_number BIGINT;
BEGIN
    FOR v_set IN SELECT * FROM wt_sets ORDER BY seed_no LOOP
        v_code := 'PS-TRAP-' || v_set.error_code || '-' || v_set.set_no;
        CONTINUE WHEN EXISTS (SELECT 1 FROM content_packages WHERE code = v_code);
        SELECT id INTO STRICT v_parent FROM knowledge_points WHERE code = v_set.parent_code;
        v_package := md5('writing-trap-topup:package:' || v_code)::uuid;
        v_package_version := md5('writing-trap-topup:package-version:' || v_code)::uuid;
        v_section := md5('writing-trap-topup:section:' || v_code)::uuid;

        INSERT INTO content_packages (id, code, title, package_type, status, required_feature_key)
        VALUES (v_package, v_code, v_set.package_title, 'PRACTICE_SET', 'PUBLISHED', NULL);
        INSERT INTO content_package_versions (id, package_id, version_number, status, rules, schema_version, published_at)
        VALUES (v_package_version, v_package, 1, 'PUBLISHED', '{}'::jsonb, 1, CURRENT_TIMESTAMP);
        UPDATE content_packages SET current_published_version_id = v_package_version WHERE id = v_package;
        INSERT INTO content_sections (id, package_version_id, title, skill, sort_order, instructions)
        VALUES (v_section, v_package_version, v_set.package_title, 'WRITING', 1,
                'Choose the answer that is correct in context. Review the explanation after each question.');

        FOR v_item IN SELECT * FROM wt_items WHERE seed_no = v_set.seed_no ORDER BY question_no LOOP
            v_question := md5('writing-trap-topup:question:' || v_code || ':' || v_item.question_no)::uuid;
            v_version := md5('writing-trap-topup:version:' || v_code || ':' || v_item.question_no)::uuid;
            UPDATE code_counters SET next_number = next_number + 1
            WHERE code_kind = 'QUESTION' AND scope_key = '' RETURNING next_number - 1 INTO v_number;
            INSERT INTO questions (id, question_type, skill, purpose, status, code, created_at)
            VALUES (v_question, 'MULTIPLE_CHOICE', 'WRITING', 'LEARNING', 'PUBLISHED',
                    'Q-' || lpad(v_number::text, 6, '0'), clock_timestamp());
            INSERT INTO question_versions (id, question_id, version_number, stem, options, answer_spec, schema_version,
                                           explanation, difficulty, status)
            VALUES (v_version, v_question, 1, v_item.stem,
                    jsonb_build_array(
                        jsonb_build_object('optionKey', 'A', 'content', v_item.option_a, 'sortOrder', 1),
                        jsonb_build_object('optionKey', 'B', 'content', v_item.option_b, 'sortOrder', 2),
                        jsonb_build_object('optionKey', 'C', 'content', v_item.option_c, 'sortOrder', 3)),
                    jsonb_build_object('type', 'CHOICE', 'correct', v_item.correct_key) ||
                        CASE WHEN v_item.trap_keys IS NULL THEN '{}'::jsonb
                             ELSE jsonb_build_object('distractors',
                                  (SELECT jsonb_object_agg(trap_key, v_set.error_code) FROM unnest(v_item.trap_keys) AS trap_key))
                        END,
                    1, v_item.explanation, 'MEDIUM', 'PUBLISHED');
            UPDATE questions SET current_published_version_id = v_version WHERE id = v_question;
            INSERT INTO question_knowledge_points (question_version_id, knowledge_point_id, weight)
            VALUES (v_version, v_parent, 1.00);
            INSERT INTO section_questions (id, section_id, question_version_id, sort_order, max_score)
            VALUES (md5('writing-trap-topup:section-question:' || v_code || ':' || v_item.question_no)::uuid,
                    v_section, v_version, v_item.question_no, 1.00);
        END LOOP;
    END LOOP;
END $fn$;

SELECT pg_temp.wt_seed_sets();
