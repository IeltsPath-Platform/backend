CREATE EXTENSION IF NOT EXISTS unaccent;
CREATE EXTENSION IF NOT EXISTS pg_trgm;
-- Extensions may already live in another schema (including schema-isolated migration tests).
DO $migration$
DECLARE accent_schema TEXT; trigram_schema TEXT; target_schema TEXT := current_schema();
BEGIN
    SELECT n.nspname INTO accent_schema FROM pg_extension e JOIN pg_namespace n ON n.oid=e.extnamespace WHERE e.extname='unaccent';
    SELECT n.nspname INTO trigram_schema FROM pg_extension e JOIN pg_namespace n ON n.oid=e.extnamespace WHERE e.extname='pg_trgm';
    EXECUTE format($definition$
        CREATE FUNCTION search_fold(value TEXT) RETURNS TEXT LANGUAGE sql IMMUTABLE PARALLEL SAFE AS $body$
            SELECT lower(translate(%I.unaccent(%L::regdictionary, COALESCE(value,'')), 'Đđ', 'Dd'))
        $body$
    $definition$, accent_schema, format('%I.unaccent', accent_schema));
    PERFORM set_config('search_path', format('%I,%I,%I',target_schema,accent_schema,trigram_schema), true);
END $migration$;
CREATE INDEX idx_users_search_name ON users USING gin(search_fold(full_name) gin_trgm_ops);
CREATE INDEX idx_users_search_email ON users USING gin(search_fold(email) gin_trgm_ops);
CREATE INDEX idx_users_search_created ON users(created_at DESC,id DESC);
CREATE INDEX idx_users_search_name_cursor ON users((search_fold(full_name) COLLATE "C"),id);
CREATE INDEX idx_auth_search_cursor ON auth_audit_events(user_id,created_at DESC,id DESC);
CREATE INDEX idx_login_search_cursor ON login_history(user_id,created_at DESC,id DESC);
CREATE INDEX idx_auth_search_type ON auth_audit_events USING gin(search_fold(event_type) gin_trgm_ops);
CREATE INDEX idx_auth_search_correlation ON auth_audit_events USING gin(search_fold(correlation_id) gin_trgm_ops);
CREATE INDEX idx_login_search_agent ON login_history USING gin(search_fold(user_agent) gin_trgm_ops);
CREATE INDEX idx_login_search_ip ON login_history USING gin(search_fold(ip_address) gin_trgm_ops);
