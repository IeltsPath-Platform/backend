package com.ieltspath.content.infrastructure.persistence.adapter;

final class CurriculumSearchSql {
    private CurriculumSearchSql() {}
    static final String ROWS = """
        WITH RECURSIVE paths AS (
            SELECT t.id, t.parent_topic_id, t.course_id,
                ARRAY[t.id] visited, jsonb_build_array(jsonb_build_object('id',t.id,'code',t.code,'name',t.name,'kind','TOPIC')) breadcrumb
            FROM topics t WHERE t.parent_topic_id IS NULL
            UNION ALL
            SELECT t.id,t.parent_topic_id,t.course_id, paths.visited || t.id,
                paths.breadcrumb || jsonb_build_array(jsonb_build_object('id',t.id,'code',t.code,'name',t.name,'kind','TOPIC'))
            FROM topics t JOIN paths ON t.parent_topic_id=paths.id
            WHERE NOT t.id=ANY(paths.visited) AND cardinality(paths.visited)<50
        )
        SELECT c.id,c.code,c.name,'COURSE' kind,c.id course_id,NULL::uuid topic_id,c.status,c.created_at,c.updated_at,
            jsonb_build_array(jsonb_build_object('id',c.id,'code',c.code,'name',c.name,'kind','COURSE')) breadcrumb
        FROM courses c
        UNION ALL
        SELECT t.id,t.code,t.name,'TOPIC',t.course_id,t.id,t.status,t.created_at,t.updated_at,
            CASE WHEN c.id IS NULL THEN '[]'::jsonb ELSE jsonb_build_array(jsonb_build_object('id',c.id,'code',c.code,'name',c.name,'kind','COURSE')) END
            || COALESCE(paths.breadcrumb,jsonb_build_array(jsonb_build_object('id',t.id,'code',t.code,'name',t.name,'kind','TOPIC')))
        FROM topics t LEFT JOIN paths ON paths.id=t.id LEFT JOIN courses c ON c.id=t.course_id
        UNION ALL
        SELECT l.id,l.code,l.title,'LESSON',t.course_id,t.id,l.status,l.created_at,l.updated_at,
            CASE WHEN c.id IS NULL THEN '[]'::jsonb ELSE jsonb_build_array(jsonb_build_object('id',c.id,'code',c.code,'name',c.name,'kind','COURSE')) END
            || COALESCE(paths.breadcrumb,'[]'::jsonb)
            || jsonb_build_array(jsonb_build_object('id',l.id,'code',l.code,'name',l.title,'kind','LESSON'))
        FROM lessons l JOIN topics t ON t.id=l.topic_id LEFT JOIN paths ON paths.id=t.id LEFT JOIN courses c ON c.id=t.course_id
        """;
}
