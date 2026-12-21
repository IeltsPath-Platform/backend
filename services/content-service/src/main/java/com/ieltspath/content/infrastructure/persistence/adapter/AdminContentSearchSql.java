package com.ieltspath.content.infrastructure.persistence.adapter;

import com.ieltspath.content.application.port.AdminContentSearchReader.Query;
import com.ieltspath.content.application.port.AdminContentSearchReader.Resource;
import com.ieltspath.search.SearchText;
import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
import java.util.*;

/** Only hard-coded expressions reach SQL; every request value is a bound parameter. */
final class AdminContentSearchSql {
    record Sql(String from, String payload, String where, String key, String keyType, String id,
               boolean desc, MapSqlParameterSource params, Map<String, String> facets) {}
    /** What can be wrong with a knowledge point {@code k}, by issue name; the overview counts the same conditions. */
    private static final Map<String, String> ISSUES = Map.of(
            "ISOLATED", "NOT EXISTS (SELECT 1 FROM knowledge_point_prerequisites e JOIN knowledge_points n ON n.id=CASE WHEN e.knowledge_point_id=k.id THEN e.prerequisite_id ELSE e.knowledge_point_id END WHERE (e.knowledge_point_id=k.id OR e.prerequisite_id=k.id) AND n.status='ACTIVE')",
            "MISSING_METADATA", "(k.cefr_level IS NULL OR NULLIF(BTRIM(k.can_do),'') IS NULL)",
            "LEVEL_VIOLATION", "EXISTS (SELECT 1 FROM knowledge_point_prerequisites e JOIN knowledge_points n ON n.id=e.prerequisite_id WHERE e.knowledge_point_id=k.id AND n.status='ACTIVE' AND n.cefr_level>k.cefr_level)",
            "NO_QUESTION", "NOT EXISTS (SELECT 1 FROM question_knowledge_points qp JOIN question_versions v ON v.id=qp.question_version_id WHERE qp.knowledge_point_id=k.id AND v.status='PUBLISHED')");
    private final Query query;
    private final MapSqlParameterSource params = new MapSqlParameterSource();
    private final StringBuilder where = new StringBuilder("TRUE");
    private String from, payload, id, code, name, created, updated, order;
    private String keyType = "text";
    private final Map<String, String> facets = new HashMap<>();
    private AdminContentSearchSql(Query query) { this.query = query; }
    static Sql build(Query query) { return new AdminContentSearchSql(query).build(); }

    private Sql build() {
        switch (query.resource()) {
            case COURSES -> courses();
            case TOPICS -> topics();
            case LESSONS -> lessons();
            case KNOWLEDGE_POINTS, RELATIONS, HEALTH -> knowledge();
            case CONTEXT -> context();
            case ERROR_TYPES -> errors();
            case QUESTIONS -> questions();
            case PACKAGES, COVERAGE_PACKAGES -> packages();
            case AI_DRAFTS -> drafts();
            case RUBRICS, RUBRIC_VERSIONS -> rubrics();
            case CURRICULUM -> curriculum();
            case WRITING_COVERAGE -> coverage();
        }
        if (!query.request().q().isEmpty()) {
            params.addValue("q", SearchText.contains(query.request().q()));
            String match = "admin_search_fold(" + code + ") LIKE :q ESCAPE '\\' OR admin_search_fold(" + name + ") LIKE :q ESCAPE '\\'";
            if (query.resource() == Resource.WRITING_COVERAGE) match += " OR EXISTS (SELECT 1 FROM ("
                    + WritingCoverageSql.CONTRIBUTIONS + ") contribution WHERE contribution.kp_code = c.code"
                    + " AND admin_search_fold(contribution.package_code) LIKE :q ESCAPE '\\')";
            where.append(" AND (").append(match).append(")");
        }
        if (has("ids")) in("ids", id + "::text");
        String sort = query.request().sort();
        String key = switch (sort) {
            case "cefrDesc" -> "COALESCE(k.cefr_level, '')";
            case "name", "nameDesc" -> "admin_search_fold(" + name + ")";
            case "createdAt", "createdAtDesc" -> { keyType = "timestamptz"; yield "COALESCE(" + created + ", '-infinity'::timestamptz)"; }
            case "updatedAtDesc" -> { keyType = "timestamptz"; yield "COALESCE(" + updated + ", '-infinity'::timestamptz)"; }
            case "band", "order", "orderDesc", "coverage", "versionDesc" -> { keyType = "numeric"; yield "COALESCE(" + order + ", 0)"; }
            default -> "admin_search_fold(" + code + ")";
        };
        return new Sql(from, payload, where.toString(), key, keyType, id, sort.endsWith("Desc"), params, facets);
    }
    private void entity(String table, String alias, String title) {
        from = table + " " + alias;
        payload = fields(alias, switch (query.resource()) {
            case COURSES -> "id code name band_level status created_at updated_at cover_image_url banner_image_url description combo_unlock_points free";
            case TOPICS -> "id code name parent_topic_id course_id description sort_order status band_min band_max skill created_at updated_at";
            case LESSONS -> "id topic_id code title summary sort_order status estimated_minutes";
            case KNOWLEDGE_POINTS, RELATIONS, HEALTH -> pointFields();
            case ERROR_TYPES -> "id code name category severity knowledge_point_id fix_hint status review_status skills fallback";
            case QUESTIONS -> "id code question_type skill purpose status current_published_version_id created_at updated_at";
            case PACKAGES, COVERAGE_PACKAGES -> "id code title package_type status current_published_version_id lesson_id topic_id course_id source_code placement_pool created_at updated_at";
            case CURRICULUM -> "id code name kind course_id topic_id status breadcrumb";
            case WRITING_COVERAGE -> "code name cefr_level prompt_count package_count short";
            default -> "id";
        });
        id = alias + ".id"; code = alias + ".code"; name = alias + "." + title;
        created = alias + ".created_at"; updated = alias + ".updated_at";
    }
    private void courses() {
        entity("courses", "c", "name"); order = "c.band_level";
        payload += " || jsonb_build_object('skillUnlockPoints', COALESCE((SELECT jsonb_object_agg(skill, unlock_points)"
                + " FROM course_skill_prices WHERE course_id = c.id), '{}'::jsonb))";
        payload += " || jsonb_build_object('topicCount', (SELECT COUNT(*) FROM topics WHERE course_id=c.id))";
        in("status", "c.status");
        if (has("band")) { params.addValue("band", query.filters().get("band").stream().map(java.math.BigDecimal::new).toList()); where.append(" AND c.band_level IN (:band)"); }
    }
    private void topics() {
        entity("topics", "t", "name"); order = "t.sort_order";
        if ("unassigned".equals(first("courseId"))) where.append(" AND t.course_id IS NULL"); else in("courseId", "t.course_id::text");
        in("skill", "t.skill"); in("status", "t.status");
        nullableIn("parentId", "t.parent_topic_id::text", "root");
        if (has("excludeTreeId")) {
            params.addValue("excludeTreeId", query.filters().get("excludeTreeId"));
            where.append(" AND t.id NOT IN (WITH RECURSIVE descendants AS (SELECT id FROM topics WHERE id::text IN (:excludeTreeId) UNION SELECT child.id FROM topics child JOIN descendants d ON child.parent_topic_id=d.id) SELECT id FROM descendants)");
        }
        payload += " || jsonb_build_object('hasChildren', EXISTS (SELECT 1 FROM topics child WHERE child.parent_topic_id=t.id),"
                + " 'lessonCount', (SELECT COUNT(*) FROM lessons l WHERE l.topic_id=t.id))";
    }
    private void lessons() {
        entity("lessons", "l", "title"); from += " JOIN topics t ON t.id=l.topic_id"; order = "l.sort_order";
        in("topicId", "l.topic_id::text"); in("courseId", "t.course_id::text"); in("status", "l.status");
        payload += " || jsonb_build_object('knowledgePointIds', COALESCE((SELECT jsonb_agg(k.knowledge_point_id) FROM"
                + " (SELECT knowledge_point_id FROM lesson_knowledge_points WHERE lesson_id=l.id ORDER BY knowledge_point_id LIMIT 50) k), '[]'::jsonb), 'knowledgePointCount', (SELECT COUNT(*) FROM lesson_knowledge_points WHERE lesson_id=l.id),"
                + " 'knowledgePointIdsHasMore', (SELECT COUNT(*)>50 FROM lesson_knowledge_points WHERE lesson_id=l.id),"
                + " 'blockCount', (SELECT COUNT(*) FROM lesson_blocks WHERE lesson_id=l.id))";
    }
    private void knowledge() {
        entity("knowledge_points", "k", "name");
        from += " LEFT JOIN topics t ON t.id=k.topic_id LEFT JOIN courses c ON c.id=t.course_id";
        String visible = "k.status='ACTIVE'";
        boolean author = "true".equals(first("_author"));
        boolean inactive = author && ("true".equals(first("includeInactive")) || has("status"));
        if (!inactive || query.resource() == Resource.HEALTH) where.append(" AND ").append(visible);
        in("status", "k.status"); in("courseId", "t.course_id::text"); in("topicId", "k.topic_id::text");
        nullableIn("skill", "k.skill", "ALL"); in("kind", "k.kind"); nullableIn("cefrLevel", "k.cefr_level", "NONE"); in("codes", "k.code");
        if (has("excludeId")) { params.addValue("excludeId", query.filters().get("excludeId")); where.append(" AND k.id::text NOT IN (:excludeId)"); }
        String edgeVisibility = inactive ? "TRUE" : "neighbor.status='ACTIVE'";
        payload += " || jsonb_build_object('courseId', t.course_id, 'courseName', c.name, 'band', c.band_level, 'lessonIds',"
                + " COALESCE((SELECT jsonb_agg(lesson_id) FROM (SELECT lesson_id FROM lesson_knowledge_points WHERE knowledge_point_id=k.id ORDER BY lesson_id LIMIT 50) linked), '[]'::jsonb),"
                + " 'relationCount', (SELECT COUNT(*) FROM knowledge_point_prerequisites edge JOIN knowledge_points neighbor"
                + " ON neighbor.id=CASE WHEN edge.knowledge_point_id=k.id THEN edge.prerequisite_id ELSE edge.knowledge_point_id END"
                + " WHERE (edge.knowledge_point_id=k.id OR edge.prerequisite_id=k.id) AND " + edgeVisibility + "))";
        payload += " || jsonb_build_object('missingMetadata', (k.cefr_level IS NULL OR NULLIF(BTRIM(k.can_do),'') IS NULL),"
                + " 'lessonCount', (SELECT COUNT(*) FROM lesson_knowledge_points WHERE knowledge_point_id=k.id), 'lessonIdsHasMore',(SELECT COUNT(*)>50 FROM lesson_knowledge_points WHERE knowledge_point_id=k.id),"
                + " 'levelViolation', EXISTS (SELECT 1 FROM knowledge_point_prerequisites e JOIN knowledge_points n ON n.id=e.prerequisite_id WHERE e.knowledge_point_id=k.id AND n.status='ACTIVE' AND n.cefr_level>k.cefr_level))";
        if ("true".equals(first("flagged"))) where.append(" AND ").append(anyIssue(List.of("ISOLATED", "MISSING_METADATA", "LEVEL_VIOLATION")));
        if (query.resource() == Resource.KNOWLEDGE_POINTS && has("issue")) where.append(" AND ").append(anyIssue(query.filters().get("issue")));
        if (query.resource() == Resource.RELATIONS) {
            params.addValue("root", first("knowledgePointId"));
            String direction = first("direction");
            String pair = "PREREQUISITES".equals(direction) ? "edge.knowledge_point_id::text=:root AND edge.prerequisite_id=k.id"
                    : "DEPENDENTS".equals(direction) ? "edge.prerequisite_id::text=:root AND edge.knowledge_point_id=k.id"
                    : "(edge.knowledge_point_id::text=:root AND edge.prerequisite_id=k.id OR edge.prerequisite_id::text=:root AND edge.knowledge_point_id=k.id)";
            where.append(" AND EXISTS (SELECT 1 FROM knowledge_points root WHERE root.id::text=:root")
                    .append(inactive ? "" : " AND root.status='ACTIVE'").append(") AND EXISTS (SELECT 1 FROM knowledge_point_prerequisites edge WHERE ").append(pair).append(")");
            payload += " || jsonb_build_object('isPrerequisite', EXISTS (SELECT 1 FROM knowledge_point_prerequisites e WHERE e.knowledge_point_id::text=:root AND e.prerequisite_id=k.id),"
                    + " 'isDependent', EXISTS (SELECT 1 FROM knowledge_point_prerequisites e WHERE e.prerequisite_id::text=:root AND e.knowledge_point_id=k.id))";
        }
        if (query.resource() == Resource.HEALTH) {
            from += " CROSS JOIN LATERAL (SELECT issue FROM (VALUES ('ISOLATED', " + ISSUES.get("ISOLATED") + "), ('MISSING_METADATA', " + ISSUES.get("MISSING_METADATA") + "), ('LEVEL_VIOLATION', " + ISSUES.get("LEVEL_VIOLATION") + ")) flags(issue, applies) WHERE applies) problem";
            id = "(k.id::text || ':' || problem.issue)";
            payload += " || jsonb_build_object('issue', problem.issue, 'knowledgePointId', k.id, 'id', " + id + ")";
            in("issue", "problem.issue");
        }
    }
    /** True for a point with at least one of the issues; the names are checked by the use case and never reach SQL. */
    private static String anyIssue(List<String> issues) {
        return "(" + String.join(" OR ", issues.stream().map(ISSUES::get).toList()) + ")";
    }
    private void errors() {
        entity("error_types", "e", "name");
        from += " LEFT JOIN knowledge_points k ON k.id=e.knowledge_point_id";
        payload += " || jsonb_build_object('knowledgePointName', k.name, 'knowledgePointCode', k.code)";
        if (!"true".equals(first("_author"))) where.append(" AND e.status='ACTIVE'");
        in("codes", "e.code");
        if (has("skill")) {
            List<String> skills = query.filters().get("skill").stream().map(value -> switch (value) {
                case "WRITING" -> "(LEFT(e.code,4)<>'SPK_' AND e.category IN ('GRAMMAR','VOCABULARY','COHERENCE','TASK','SPELLING_NUMBER'))";
                case "SPEAKING" -> "LEFT(e.code,4)='SPK_'";
                case "READING" -> "'READING'=ANY(e.skills)";
                case "LISTENING" -> "'LISTENING'=ANY(e.skills)";
                default -> "FALSE";
            }).toList();
            where.append(" AND (").append(String.join(" OR ", skills)).append(")");
        }
        in("category", "e.category"); in("reviewStatus", "e.review_status"); in("status", "e.status"); in("knowledgePointId", "e.knowledge_point_id::text");
        if (has("active")) where.append(" AND e.status='").append("true".equals(first("active")) ? "ACTIVE" : "INACTIVE").append("'");
    }
    private void context() {
        from = "knowledge_point_prerequisites e JOIN knowledge_points a ON a.id=e.prerequisite_id JOIN knowledge_points b ON b.id=e.knowledge_point_id";
        id = "(e.prerequisite_id::text || ':' || e.knowledge_point_id::text)";
        code = "a.code || ':' || b.code"; name = "a.name || ' ' || b.name";
        created = "e.created_at"; updated = created;
        payload = "jsonb_build_object('id'," + id + ",'from',a.id,'to',b.id,'fromNode'," + fields("a", pointFields()) + ",'toNode'," + fields("b", pointFields()) + ")";
        if (!has("knowledgePointIds")) { where.append(" AND FALSE"); return; }
        params.addValue("knowledgePointIds", query.filters().get("knowledgePointIds"));
        where.append(" AND (a.id::text IN (:knowledgePointIds) OR b.id::text IN (:knowledgePointIds))");
        if (!("true".equals(first("_author")) && "true".equals(first("includeInactive"))))
            where.append(" AND a.status='ACTIVE' AND b.status='ACTIVE'");
    }
    private void questions() {
        entity("questions", "q", "code");
        in("skill", "q.skill"); in("purpose", "q.purpose"); in("status", "q.status"); in("importRef", "q.import_ref");
        String published = "q.current_published_version_id";
        String owned = "(EXISTS (SELECT 1 FROM section_questions sq WHERE sq.question_version_id=" + published + ") OR EXISTS"
                + " (SELECT 1 FROM lesson_block_questions lb WHERE lb.question_version_id=" + published
                + (has("exceptBlockId") ? " AND lb.block_id::text NOT IN (:exceptBlockId)" : "") + "))";
        if (has("exceptBlockId")) params.addValue("exceptBlockId", query.filters().get("exceptBlockId"));
        if ("true".equals(first("onlyFree"))) where.append(" AND ").append(published).append(" IS NOT NULL AND NOT ").append(owned);
        if (has("knowledgePointIds")) {
            params.addValue("knowledgePointIds", query.filters().get("knowledgePointIds"));
            where.append(" AND EXISTS (SELECT 1 FROM question_knowledge_points kp WHERE kp.question_version_id=")
                    .append(published).append(" AND kp.knowledge_point_id::text IN (:knowledgePointIds))");
        }
        payload += " || jsonb_build_object('accessLevel', CASE WHEN q.required_feature_key IS NULL THEN 'FREE' ELSE 'PREMIUM' END,"
                + " 'ownedElsewhere', " + owned + ", 'stemExcerpt', (SELECT LEFT(v.stem,200) FROM question_versions v WHERE v.question_id=q.id ORDER BY (v.id=q.current_published_version_id) DESC NULLS LAST, v.version_number DESC LIMIT 1),"
                + " 'knowledgePoints', COALESCE((SELECT jsonb_agg(jsonb_build_object('code', points.code, 'name', points.name)) FROM"
                + " (SELECT k.code,k.name FROM question_knowledge_points qp JOIN knowledge_points k ON k.id=qp.knowledge_point_id WHERE qp.question_version_id=q.current_published_version_id ORDER BY qp.weight DESC,k.code LIMIT 4) points), '[]'::jsonb),"
                + " 'knowledgePointTotal', (SELECT COUNT(*) FROM question_knowledge_points qp WHERE qp.question_version_id=q.current_published_version_id))";
    }
    private void packages() {
        entity("content_packages", "p", "title");
        from += " LEFT JOIN LATERAL (SELECT v.id FROM content_package_versions v WHERE v.package_id=p.id ORDER BY (v.id=p.current_published_version_id) DESC NULLS LAST,v.version_number DESC LIMIT 1) shown ON TRUE"
                + " LEFT JOIN LATERAL (SELECT COUNT(*)::int section_count, CASE WHEN COUNT(DISTINCT s.skill)=1 THEN MIN(s.skill) END skill,"
                + " array_remove(array_agg(DISTINCT s.part_no ORDER BY s.part_no),NULL) part_nos FROM content_sections s WHERE s.package_version_id=shown.id) shape ON TRUE";
        in("type", "p.package_type"); in("status", "p.status"); in("skill", "shape.skill"); in("placementPool", "p.placement_pool");
        for (String field : List.of("course", "topic", "lesson")) in(field + "Id", "p." + field + "_id::text");
        in("sourceCode", "p.source_code");
        if (has("excludeType")) { params.addValue("excludeType", query.filters().get("excludeType")); where.append(" AND p.package_type NOT IN (:excludeType)"); }
        String access = "CASE WHEN p.required_feature_key IS NULL THEN 'FREE' ELSE 'PREMIUM' END";
        in("accessLevel", access);
        if (has("standalone")) where.append(" AND ").append("false".equals(first("standalone")) ? "NOT " : "").append("(p.lesson_id IS NULL AND p.topic_id IS NULL AND p.course_id IS NULL)");
        if (has("knowledgePointId")) {
            params.addValue("knowledgePointId", query.filters().get("knowledgePointId"));
            where.append(" AND EXISTS (SELECT 1 FROM content_sections s JOIN section_questions sq ON sq.section_id=s.id JOIN question_knowledge_points qp ON qp.question_version_id=sq.question_version_id WHERE s.package_version_id=shown.id AND qp.knowledge_point_id::text IN (:knowledgePointId))");
        }
        if (has("scope")) {
            List<String> scopes = query.filters().get("scope").stream().map(value -> switch (value) {
                case "CHECKPOINT" -> "EXISTS (SELECT 1 FROM course_practice_test_milestones m WHERE m.package_id=p.id)";
                case "FULL" -> "(p.source_code IS NOT NULL AND NOT EXISTS (SELECT 1 FROM course_practice_test_milestones m WHERE m.package_id=p.id) AND shape.section_count>1)";
                case "PART" -> "(p.source_code IS NOT NULL AND NOT EXISTS (SELECT 1 FROM course_practice_test_milestones m WHERE m.package_id=p.id) AND shape.section_count=1)";
                default -> "(p.source_code IS NOT NULL AND NOT EXISTS (SELECT 1 FROM course_practice_test_milestones m WHERE m.package_id=p.id))";
            }).toList();
            where.append(" AND (").append(String.join(" OR ", scopes)).append(")");
        }
        if (has("partNo")) { params.addValue("partNo", query.filters().get("partNo").stream().map(Integer::valueOf).toList()); where.append(" AND EXISTS (SELECT 1 FROM unnest(shape.part_nos) part WHERE part IN (:partNo))"); }
        payload += " || jsonb_build_object('accessLevel', " + access
                + ", 'latestVersionNumber',(SELECT MAX(version_number) FROM content_package_versions WHERE package_id=p.id),"
                + " 'hasDraft', EXISTS(SELECT 1 FROM content_package_versions WHERE package_id=p.id AND status='DRAFT'),"
                + " 'skill',shape.skill,'partNos',COALESCE(to_jsonb(shape.part_nos),'[]'::jsonb),'sectionCount',shape.section_count,"
                + " 'questionCount',(SELECT COUNT(*) FROM content_sections s JOIN section_questions sq ON sq.section_id=s.id WHERE s.package_version_id=shown.id))";
        facets.put("skill", "shape.skill"); facets.put("accessLevel", access); facets.put("status", "p.status");
        facets.put("placementPool", "p.placement_pool");
        if (query.resource() == Resource.COVERAGE_PACKAGES) {
            params.addValue("kpCode", first("knowledgePointCode"));
            where.append(" AND EXISTS (SELECT 1 FROM (").append(WritingCoverageSql.CONTRIBUTIONS)
                    .append(") contribution WHERE contribution.package_id=p.id AND contribution.kp_code=:kpCode)");
        }
    }
    private void drafts() {
        entity("ai_drafts", "d", "kind"); code = "d.id::text"; updated = "d.created_at";
        from += " LEFT JOIN knowledge_points k ON k.id::text=d.request->>'knowledgePointId'"
                + " LEFT JOIN lessons l ON d.kind='QUESTIONS' AND l.id::text=d.request->>'lessonId'"
                + " LEFT JOIN content_sections s ON d.kind='SECTION_QUESTIONS' AND s.id::text=d.request->>'sectionId'"
                + " LEFT JOIN content_package_versions v ON v.id=s.package_version_id AND v.id::text=d.request->>'versionId'"
                + " LEFT JOIN content_packages p ON p.id=v.package_id AND p.id::text=d.request->>'packageId'";
        String exists = "(s.id IS NOT NULL AND v.id IS NOT NULL AND p.id IS NOT NULL)";
        String title = "CASE WHEN d.kind='SECTION_QUESTIONS' THEN CASE WHEN " + exists
                + " THEN 'Phần ' || s.title || ' · ' || p.title ELSE 'Phần của đề không còn tồn tại' END"
                + " WHEN l.id IS NOT NULL THEN 'Bài ' || l.title || CASE WHEN k.name IS NULL THEN '' ELSE ' · ' || k.name END"
                + " WHEN NULLIF(d.request->>'lessonId','') IS NOT NULL THEN 'Bài học không còn tồn tại' ELSE 'Ngân hàng câu hỏi' END";
        name = "concat_ws(' ',k.code,k.name,p.code," + title + ")";
        params.addValue("principal", first("_principal")); where.append(" AND d.requested_by::text=:principal"); in("kind", "d.kind"); in("status", "d.status");
        payload = "jsonb_build_object('id',d.id,'kind',d.kind,'status',d.status,'request',d.request #- '{source,text}', 'result',null,"
                + " 'errorCode',d.error_code,'model',d.model,'promptVersion',d.prompt_version,'created_at',d.created_at,'finished_at',d.finished_at,'reviewed_at',d.reviewed_at,'reviewNote',d.review_note,"
                + " 'itemCount',CASE WHEN jsonb_typeof(d.result->'items')='array' THEN jsonb_array_length(d.result->'items') ELSE 0 END,"
                + " 'origin', CASE WHEN d.kind NOT IN ('QUESTIONS','SECTION_QUESTIONS') THEN NULL ELSE jsonb_build_object("
                + "'type',CASE WHEN d.kind='SECTION_QUESTIONS' THEN 'SECTION' WHEN NULLIF(d.request->>'lessonId','') IS NOT NULL THEN 'LESSON' ELSE 'BANK' END,"
                + "'title'," + title + ",'knowledgePointName',k.name,'lessonId',NULLIF(d.request->>'lessonId',''),'topicId',l.topic_id,"
                + "'packageId',NULLIF(d.request->>'packageId',''),'sectionId',NULLIF(d.request->>'sectionId',''),'versionId',NULLIF(d.request->>'versionId',''),"
                + "'exists',CASE WHEN d.kind='SECTION_QUESTIONS' THEN " + exists
                + " WHEN NULLIF(d.request->>'lessonId','') IS NOT NULL THEN l.id IS NOT NULL ELSE TRUE END) END)";

    }
    private void rubrics() {
        entity("rubrics", "r", "code"); order = "r.rubric_version";
        in("task", "r.task"); in("status", "r.status"); in("code", "r.code");
        if (query.resource() == Resource.RUBRICS && !has("status")) where.append(" AND r.status='DRAFT'");
        payload = "jsonb_build_object('id',r.id,'code',r.code,'task',r.task,'version',r.rubric_version,'status',r.status,"
                + " 'criterionCount',(SELECT COUNT(*) FROM rubric_criteria WHERE rubric_id=r.id),'exampleCount',(SELECT COUNT(*) FROM rubric_examples WHERE rubric_id=r.id))";
    }
    private void curriculum() {
        entity("(" + CurriculumSearchSql.ROWS + ")", "n", "name");
        in("courseId", "n.course_id::text"); in("kind", "n.kind"); in("status", "n.status");
    }
    private void coverage() {
        entity("(" + WritingCoverageSql.COVERAGE + ")", "c", "name");
        id = "c.code"; created = "NULL::timestamptz"; updated = created; order = "c.prompt_count";
        nullableIn("cefrLevel", "c.cefr_level", "NONE");
        String covered = "CASE WHEN c.prompt_count>=3 THEN 'SUFFICIENT' ELSE 'SHORTAGE' END";
        if (!has("coverage") || !query.filters().get("coverage").contains("ALL")) in("coverage", covered);
        facets.put("coverage", covered);
    }
    private static String pointFields() {
        return "id topic_id code name kind skill learning_type description status cefr_level can_do scope_in scope_out created_at updated_at";
    }
    private static String fields(String alias, String names) {
        return "jsonb_build_object(" + Arrays.stream(names.split(" "))
                .map(field -> "'" + field + "'," + alias + "." + field).collect(java.util.stream.Collectors.joining(",")) + ")";
    }
    private void nullableIn(String key, String expression, String nullToken) {
        if (!has(key)) return;
        params.addValue(key, query.filters().get(key));
        where.append(" AND (").append(expression).append(" IN (:").append(key).append(")");
        if (query.filters().get(key).contains(nullToken)) where.append(" OR ").append(expression).append(" IS NULL");
        where.append(")");
    }
    private boolean has(String key) { return query.filters().containsKey(key); }
    private String first(String key) { return has(key) ? query.filters().get(key).getFirst() : null; }
    private void in(String key, String expression) {
        if (!has(key)) return;
        where.append(" AND ").append(expression).append(" IN (:").append(key).append(")");
        params.addValue(key, query.filters().get(key));
    }
}
