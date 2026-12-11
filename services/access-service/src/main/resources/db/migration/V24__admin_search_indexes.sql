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
CREATE INDEX idx_key_batches_cursor ON key_batches(created_at DESC,code DESC);
CREATE INDEX idx_key_batches_product_cursor ON key_batches(product_id,created_at DESC,code DESC);
CREATE INDEX idx_key_batches_search_code ON key_batches USING gin(search_fold(code) gin_trgm_ops);
CREATE INDEX idx_key_batches_search_label ON key_batches USING gin(search_fold(label) gin_trgm_ops);
CREATE INDEX idx_key_products_search_name ON key_products USING gin(search_fold(name) gin_trgm_ops);
CREATE INDEX idx_key_products_search_code ON key_products USING gin(search_fold(code) gin_trgm_ops);
CREATE INDEX idx_key_products_name_cursor ON key_products((search_fold(name) COLLATE "C"),id);
CREATE INDEX idx_key_products_code_cursor ON key_products((search_fold(code) COLLATE "C"),id);
CREATE INDEX idx_keys_batch_cursor ON activation_keys(batch_code,COALESCE(seq,0),id);
CREATE INDEX idx_keys_sale_issued_cursor ON activation_keys(sale_id,issued_at DESC,id DESC) WHERE issued_at IS NOT NULL;
CREATE INDEX idx_keys_search_hint ON activation_keys USING gin(search_fold(code_hint) gin_trgm_ops);
