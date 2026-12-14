package com.ieltspath.content.infrastructure.persistence.adapter;

/** Published SHORT checklist evidence, retaining legacy checklist codes and zero-evidence active Writing KPs. */
final class WritingCoverageSql {
    private WritingCoverageSql() {}
    static final String CONTRIBUTIONS = """
        SELECT DISTINCT BTRIM(item->>'knowledgePointCode') kp_code, qv.id question_version_id,
               p.id package_id, p.code package_code
        FROM content_packages p
        JOIN content_package_versions pv ON pv.id=p.current_published_version_id
        JOIN content_sections s ON s.package_version_id=pv.id
        JOIN section_questions sq ON sq.section_id=s.id
        JOIN question_versions qv ON qv.id=sq.question_version_id
        CROSS JOIN LATERAL jsonb_array_elements(CASE WHEN jsonb_typeof(qv.answer_spec->'checklist')='array'
            THEN qv.answer_spec->'checklist' ELSE '[]'::jsonb END) item
        WHERE p.package_type='PRACTICE_SET' AND p.lesson_id IS NULL
          AND pv.status='PUBLISHED'
          AND (SELECT CASE WHEN COUNT(DISTINCT ws.skill)=1 THEN MIN(ws.skill) END
               FROM content_sections ws WHERE ws.package_version_id=pv.id)='WRITING'
          AND qv.answer_spec->>'type'='ESSAY' AND qv.answer_spec->>'task'='SHORT'
          AND jsonb_typeof(item->'knowledgePointCode')='string' AND BTRIM(item->>'knowledgePointCode')<>''
        """;
    static final String COVERAGE = "WITH contributions AS (" + CONTRIBUTIONS + """
        ), counts AS (
            SELECT kp_code, COUNT(DISTINCT question_version_id) prompt_count,
                   COUNT(DISTINCT package_id) package_count FROM contributions GROUP BY kp_code
        ), codes AS (
            SELECT code FROM knowledge_points WHERE skill='WRITING' AND status='ACTIVE'
            UNION SELECT kp_code FROM counts
        )
        SELECT codes.code, kp.name, kp.cefr_level, COALESCE(counts.prompt_count,0) prompt_count,
               COALESCE(counts.package_count,0) package_count, COALESCE(counts.prompt_count,0)<3 short
        FROM codes LEFT JOIN knowledge_points kp ON kp.code=codes.code AND kp.skill='WRITING' AND kp.status='ACTIVE'
        LEFT JOIN counts ON counts.kp_code=codes.code
        """;
}
