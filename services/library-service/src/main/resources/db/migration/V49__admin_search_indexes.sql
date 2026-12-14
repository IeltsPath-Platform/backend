CREATE EXTENSION IF NOT EXISTS unaccent;
CREATE EXTENSION IF NOT EXISTS pg_trgm;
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
CREATE INDEX idx_vocabulary_admin_lemma_search ON vocabulary_items USING gin(search_fold(lemma) gin_trgm_ops);
CREATE INDEX idx_vocabulary_admin_lemma_cursor ON vocabulary_items((search_fold(lemma) COLLATE "C"),id);
CREATE INDEX idx_vocabulary_admin_created_cursor ON vocabulary_items(created_at,id);
CREATE INDEX idx_vocabulary_admin_meaning_search ON vocabulary_senses USING gin(search_fold(vietnamese_meaning) gin_trgm_ops);
CREATE INDEX idx_vocabulary_admin_definition_search ON vocabulary_senses USING gin(search_fold(english_definition) gin_trgm_ops);
CREATE INDEX idx_vocabulary_admin_topic_name ON vocabulary_topics USING gin(search_fold(name) gin_trgm_ops);
CREATE INDEX idx_vocabulary_admin_topic_name_vi ON vocabulary_topics USING gin(search_fold(name_vi) gin_trgm_ops);
CREATE INDEX idx_vocabulary_admin_topic_slug ON vocabulary_topics USING gin(search_fold(slug) gin_trgm_ops);
CREATE INDEX idx_vocabulary_admin_topic_cursor ON vocabulary_topics(sort_order,id);
CREATE INDEX idx_vocabulary_admin_set_title ON vocabulary_sets USING gin(search_fold(title) gin_trgm_ops);
CREATE INDEX idx_vocabulary_admin_set_cursor ON vocabulary_sets(sort_order,id);
CREATE INDEX idx_vocabulary_admin_sense_topic ON vocabulary_senses(topic_id,cefr_level,vocabulary_item_id);
