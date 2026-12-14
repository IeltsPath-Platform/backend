-- Questions an author approved from an AI draft for a topic test or a course test were created as exam questions, but
-- publishing those tests needs learning questions. The purpose cannot be edited afterwards, so the questions are fixed here.
-- A question that now sits in a mock test is left as it is: it was moved there on purpose and the mock test needs exam questions.
UPDATE questions q
SET purpose = 'LEARNING', updated_at = CURRENT_TIMESTAMP
FROM ai_drafts d
WHERE q.purpose = 'EXAM'
  AND q.import_ref LIKE 'ai-%'
  AND d.id::text = substring(q.import_ref FROM 4 FOR 36)
  AND d.kind = 'SECTION_QUESTIONS'
  AND d.request ->> 'purpose' IN ('TOPIC_TEST', 'COURSE_TEST')
  AND NOT EXISTS (
      SELECT 1
      FROM question_versions v
      JOIN section_questions sq ON sq.question_version_id = v.id
      JOIN content_sections s ON s.id = sq.section_id
      JOIN content_package_versions pv ON pv.id = s.package_version_id
      JOIN content_packages p ON p.id = pv.package_id
      WHERE v.question_id = q.id AND p.package_type IN ('MOCK_TEST', 'PRACTICE_TEST'));
