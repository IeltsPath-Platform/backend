-- Match Java SearchText: NFD, remove combining marks, lowercase, Vietnamese đ -> d.
CREATE EXTENSION IF NOT EXISTS pg_trgm;
CREATE FUNCTION admin_search_fold(value text) RETURNS text
LANGUAGE sql IMMUTABLE PARALLEL SAFE AS $$
    SELECT replace(lower(regexp_replace(normalize(btrim(coalesce(value,'')), NFD), U&'[\0300-\036f]', '', 'g')), 'đ', 'd')
$$;
CREATE INDEX idx_admin_courses_search ON courses USING gin (admin_search_fold(code || ' ' || name) gin_trgm_ops);
CREATE INDEX idx_admin_topics_search ON topics USING gin (admin_search_fold(code || ' ' || name) gin_trgm_ops);
CREATE INDEX idx_admin_kp_search ON knowledge_points USING gin (admin_search_fold(code || ' ' || name) gin_trgm_ops);
CREATE INDEX idx_admin_packages_code ON content_packages (admin_search_fold(code), id);
CREATE INDEX idx_admin_questions_code ON questions (admin_search_fold(code), id);
CREATE INDEX idx_admin_errors_code ON error_types (admin_search_fold(code), id);
CREATE INDEX idx_admin_questions_import ON questions (import_ref, admin_search_fold(code), id);
CREATE INDEX idx_admin_drafts_requester_cursor ON ai_drafts (requested_by, created_at DESC, id DESC);
CREATE INDEX idx_admin_topics_branch ON topics (course_id, parent_topic_id, sort_order, id);
CREATE INDEX idx_admin_lessons_branch ON lessons (topic_id, sort_order, id);
