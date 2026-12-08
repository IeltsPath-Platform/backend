-- Five published mock exams, assembled from the practice library: each takes the sections of one four-part Listening test,
-- one three-passage Reading test, one two-task Writing test and one three-part Speaking test. A question belongs to one
-- package only, so every question is copied; passages, audio and charts are shared. The fifth exam is Premium.

CREATE TEMPORARY TABLE mock_plan (
    exam INTEGER, skill_order INTEGER, source_code VARCHAR(100)
) ON COMMIT DROP;

INSERT INTO mock_plan (exam, skill_order, source_code) VALUES
    (1, 1, 'PT-LISTENING-04'), (1, 2, 'PT-READING-C10-02'), (1, 3, 'PT-WRITING-01'), (1, 4, 'PT-SPEAKING-01'),
    (2, 1, 'PT-LISTENING-05'), (2, 2, 'PT-READING-ISP-02'), (2, 3, 'PT-WRITING-02'), (2, 4, 'PT-SPEAKING-02'),
    (3, 1, 'PT-LISTENING-06'), (3, 2, 'PT-READING-C10-03'), (3, 3, 'PT-WRITING-04'), (3, 4, 'PT-SPEAKING-04'),
    (4, 1, 'PT-LISTENING-07'), (4, 2, 'PT-READING-ISP-04'), (4, 3, 'PT-WRITING-05'), (4, 4, 'PT-SPEAKING-05'),
    (5, 1, 'PT-LISTENING-08'), (5, 2, 'PT-READING-ISP-03'), (5, 3, 'PT-WRITING-06'), (5, 4, 'PT-SPEAKING-06');

INSERT INTO content_packages (id, code, title, package_type, status, required_feature_key)
SELECT md5('mock-package-' || exam)::uuid, 'MOCK-' || LPAD(exam::text, 2, '0'), 'IELTS Mock Test ' || exam,
       'MOCK_TEST', 'PUBLISHED', CASE WHEN exam = 5 THEN 'PREMIUM_CONTENT' END
FROM (SELECT DISTINCT exam FROM mock_plan) exams;

INSERT INTO content_package_versions (id, package_id, version_number, status, published_at)
SELECT md5('mock-version-' || exam)::uuid, md5('mock-package-' || exam)::uuid, 1, 'PUBLISHED', CURRENT_TIMESTAMP
FROM (SELECT DISTINCT exam FROM mock_plan) exams;

UPDATE content_packages p SET current_published_version_id = v.id
FROM content_package_versions v
WHERE v.package_id = p.id AND p.id IN (SELECT md5('mock-package-' || exam)::uuid FROM mock_plan);

-- The sections in exam order. A skill's clock sits on its first section; Listening 30, Reading and Writing 60,
-- Speaking 14 minutes.
CREATE TEMPORARY TABLE mock_sections ON COMMIT DROP AS
SELECT md5('mock-section-' || m.exam || '-' || s.id)::uuid AS id, s.id AS source_id,
       md5('mock-version-' || m.exam)::uuid AS version_id, m.exam, m.skill_order, s.sort_order AS source_order,
       ROW_NUMBER() OVER (PARTITION BY m.exam ORDER BY m.skill_order, s.sort_order) AS sort_order,
       ROW_NUMBER() OVER (PARTITION BY m.exam, m.skill_order ORDER BY s.sort_order) AS part
FROM mock_plan m
JOIN content_packages p ON p.code = m.source_code
JOIN content_sections s ON s.package_version_id = p.current_published_version_id;

INSERT INTO content_sections (id, package_version_id, title, skill, sort_order, time_limit_seconds, instructions, part_no,
                              cover_asset_id)
SELECT m.id, m.version_id, s.title, s.skill, m.sort_order,
       CASE WHEN m.part = 1 THEN CASE s.skill WHEN 'LISTENING' THEN 1800 WHEN 'SPEAKING' THEN 840 ELSE 3600 END END,
       s.instructions, s.part_no, s.cover_asset_id
FROM mock_sections m JOIN content_sections s ON s.id = m.source_id;

INSERT INTO content_asset_links (id, asset_id, section_id, sort_order)
SELECT md5('mock-link-' || m.id || '-' || l.asset_id)::uuid, l.asset_id, m.id, l.sort_order
FROM mock_sections m JOIN content_asset_links l ON l.section_id = m.source_id;

INSERT INTO section_question_groups (id, section_id, sort_order, format_code, instructions)
SELECT md5('mock-group-' || m.id || '-' || g.id)::uuid, m.id, g.sort_order, g.format_code, g.instructions
FROM mock_sections m JOIN section_question_groups g ON g.section_id = m.source_id;

CREATE TEMPORARY TABLE mock_questions ON COMMIT DROP AS
SELECT md5('mock-question-' || i.id || '-' || m.exam)::uuid AS question_id,
       md5('mock-question-version-' || i.id || '-' || m.exam)::uuid AS version_id,
       v.id AS source_version_id, v.question_id AS source_question_id, i.id AS source_item_id, m.id AS section_id,
       m.source_id AS source_section_id,
       -- Codes follow creation order, then id: one transaction creates them all, so they are numbered by id.
       ROW_NUMBER() OVER (ORDER BY md5('mock-question-' || i.id || '-' || m.exam)::uuid) AS number
FROM mock_sections m
JOIN section_questions i ON i.section_id = m.source_id
JOIN question_versions v ON v.id = i.question_version_id;

INSERT INTO questions (id, question_type, skill, status, purpose, required_feature_key, code)
SELECT m.question_id, q.question_type, q.skill, 'PUBLISHED', 'EXAM', q.required_feature_key,
       'Q-' || LPAD((c.next_number + m.number - 1)::text, 6, '0')
FROM mock_questions m
JOIN questions q ON q.id = m.source_question_id
CROSS JOIN code_counters c
WHERE c.code_kind = 'QUESTION' AND c.scope_key = '';

UPDATE code_counters SET next_number = next_number + (SELECT COUNT(*) FROM mock_questions)
WHERE code_kind = 'QUESTION' AND scope_key = '';

INSERT INTO question_versions (id, question_id, version_number, stem, options, answer_spec, schema_version, explanation,
                               difficulty, status)
SELECT m.version_id, m.question_id, 1, v.stem, v.options, v.answer_spec, v.schema_version, v.explanation, v.difficulty,
       'PUBLISHED'
FROM mock_questions m JOIN question_versions v ON v.id = m.source_version_id;

UPDATE questions q SET current_published_version_id = m.version_id
FROM mock_questions m WHERE q.id = m.question_id;

INSERT INTO content_asset_links (id, asset_id, question_version_id, sort_order)
SELECT md5('mock-link-' || m.version_id || '-' || l.asset_id)::uuid, l.asset_id, m.version_id, l.sort_order
FROM mock_questions m JOIN content_asset_links l ON l.question_version_id = m.source_version_id;

INSERT INTO question_knowledge_points
SELECT (jsonb_populate_record(k, jsonb_build_object('question_version_id', m.version_id))).*
FROM mock_questions m JOIN question_knowledge_points k ON k.question_version_id = m.source_version_id;

INSERT INTO section_questions (id, section_id, question_version_id, sort_order, max_score, group_id)
SELECT md5('mock-item-' || m.section_id || '-' || i.id)::uuid, m.section_id, m.version_id, i.sort_order, i.max_score,
       CASE WHEN i.group_id IS NOT NULL THEN md5('mock-group-' || m.section_id || '-' || i.group_id)::uuid END
FROM mock_questions m JOIN section_questions i ON i.id = m.source_item_id;
