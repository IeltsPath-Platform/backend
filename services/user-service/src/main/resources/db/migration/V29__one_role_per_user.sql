-- V29: an account holds exactly one role. RoleAssignmentPolicy enforces it in the application; this makes the database
-- refuse a second role for the same user too, whatever writes to user_roles.
--
-- Nothing is deleted here. An account that still holds several roles makes the migration stop and name the accounts,
-- because choosing which role each of them keeps is an administrator's decision. Fix them (PUT /api/users/{id}/roles
-- with one role, or delete the extra user_roles rows) and migrate again.
DO $$
DECLARE
    offenders text;
BEGIN
    SELECT string_agg(u.email || ' (' || m.role_names || ')', '; ' ORDER BY u.email)
    INTO offenders
    FROM (
        SELECT ur.user_id, string_agg(r.name, ', ' ORDER BY r.name) AS role_names
        FROM user_roles ur
        JOIN roles r ON r.id = ur.role_id
        GROUP BY ur.user_id
        HAVING count(*) > 1
    ) m
    JOIN users u ON u.id = m.user_id;

    IF offenders IS NOT NULL THEN
        RAISE EXCEPTION 'V29 needs one role per account, but these accounts hold several: %. Keep one role per account, then migrate again.', offenders;
    END IF;
END $$;

ALTER TABLE user_roles ADD CONSTRAINT uq_user_roles_one_role_per_user UNIQUE (user_id);

-- The unique constraint's index covers lookups by user_id.
DROP INDEX IF EXISTS idx_user_roles_user_id;