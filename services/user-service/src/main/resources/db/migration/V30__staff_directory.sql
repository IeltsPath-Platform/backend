-- Retain historical staff identity after role changes; no FK because tombstones must survive deletion.
CREATE TABLE staff_directory (
    user_id UUID PRIMARY KEY,
    display_name TEXT,
    deleted BOOLEAN NOT NULL,
    revision BIGINT NOT NULL CHECK (revision > 0),
    updated_at TIMESTAMPTZ NOT NULL DEFAULT now()
);

INSERT INTO staff_directory(user_id, display_name, deleted, revision)
SELECT u.id, CASE WHEN u.status = 'DELETED' THEN NULL
                 ELSE COALESCE(NULLIF(btrim(lp.display_name), ''), u.full_name) END,
       u.status = 'DELETED', 1
FROM users u LEFT JOIN learner_profiles lp ON lp.user_id = u.id
WHERE EXISTS (SELECT 1 FROM user_roles ur JOIN roles r ON r.id = ur.role_id
              WHERE ur.user_id = u.id AND r.name IN ('ADMIN','STAFF_MANAGER','SALES_STAFF','CONTENT_AUTHOR','EXAMINER'))
   OR EXISTS (SELECT 1 FROM examiner_profiles ep WHERE ep.user_id = u.id);

CREATE FUNCTION refresh_staff_directory(target_id UUID) RETURNS VOID LANGUAGE plpgsql AS $$
DECLARE source_name TEXT; source_deleted BOOLEAN; next_revision BIGINT; event_id UUID; event_time TIMESTAMPTZ;
BEGIN
    -- Serialize profile/name/role writes for one identity, including concurrent first insertions.
    PERFORM pg_advisory_xact_lock(hashtextextended('staff-directory:' || target_id::text, 0));
    IF NOT EXISTS (SELECT 1 FROM staff_directory WHERE user_id = target_id)
       AND NOT EXISTS (SELECT 1 FROM user_roles ur JOIN roles r ON r.id = ur.role_id
                       WHERE ur.user_id = target_id AND r.name IN ('ADMIN','STAFF_MANAGER','SALES_STAFF','CONTENT_AUTHOR','EXAMINER'))
       AND NOT EXISTS (SELECT 1 FROM examiner_profiles WHERE user_id = target_id) THEN RETURN; END IF;
    SELECT COALESCE(NULLIF(btrim(lp.display_name), ''), u.full_name), u.status = 'DELETED'
    INTO source_name, source_deleted FROM users u LEFT JOIN learner_profiles lp ON lp.user_id = u.id
    WHERE u.id = target_id;
    source_deleted := COALESCE(source_deleted, TRUE);
    IF source_deleted THEN source_name := NULL; END IF;
    INSERT INTO staff_directory(user_id, display_name, deleted, revision)
    VALUES (target_id, source_name, source_deleted, 1)
    ON CONFLICT (user_id) DO UPDATE SET display_name = EXCLUDED.display_name,
        deleted = EXCLUDED.deleted, revision = staff_directory.revision + 1, updated_at = now()
    WHERE staff_directory.display_name IS DISTINCT FROM EXCLUDED.display_name
       OR staff_directory.deleted IS DISTINCT FROM EXCLUDED.deleted
    RETURNING revision INTO next_revision;
    IF next_revision IS NULL THEN RETURN; END IF;
    event_id := gen_random_uuid(); event_time := clock_timestamp();
    INSERT INTO outbox_events(id, aggregate_type, aggregate_id, event_type, payload)
    VALUES (event_id, 'User', target_id, 'user.staff-directory-changed.v1',
        jsonb_build_object('eventId',event_id,'userId',target_id,'displayName',source_name,
            'deleted',source_deleted,'revision',next_revision,'occurredAt',event_time)::text);
END $$;

CREATE FUNCTION staff_directory_user_trigger() RETURNS TRIGGER LANGUAGE plpgsql AS $$
BEGIN
    PERFORM refresh_staff_directory(COALESCE(NEW.id, OLD.id));
    RETURN NULL;
END $$;
CREATE FUNCTION staff_directory_profile_trigger() RETURNS TRIGGER LANGUAGE plpgsql AS $$
BEGIN
    PERFORM refresh_staff_directory(COALESCE(NEW.user_id, OLD.user_id));
    RETURN NULL;
END $$;
CREATE TRIGGER users_staff_directory AFTER INSERT OR UPDATE OF full_name, status OR DELETE ON users
    FOR EACH ROW EXECUTE FUNCTION staff_directory_user_trigger();
CREATE TRIGGER profiles_staff_directory AFTER INSERT OR UPDATE OF display_name OR DELETE ON learner_profiles
    FOR EACH ROW EXECUTE FUNCTION staff_directory_profile_trigger();
CREATE TRIGGER roles_staff_directory AFTER INSERT OR UPDATE OR DELETE ON user_roles
    FOR EACH ROW EXECUTE FUNCTION staff_directory_profile_trigger();
CREATE TRIGGER examiners_staff_directory AFTER INSERT ON examiner_profiles
    FOR EACH ROW EXECUTE FUNCTION staff_directory_profile_trigger();
