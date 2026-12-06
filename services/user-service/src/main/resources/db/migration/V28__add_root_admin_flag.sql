-- The root administrator: the one account allowed to change roles and to manage other administrators. Ordinary
-- administrators manage only non-administrator accounts, so two of them can no longer strip each other's access.
-- The flag is set only by SQL (the demo-data callback, or an operator on a database without demo data); the
-- application reads it and never writes it. At most one account holds it.
ALTER TABLE users ADD COLUMN root_admin BOOLEAN NOT NULL DEFAULT FALSE;

CREATE UNIQUE INDEX uq_users_single_root_admin ON users (root_admin) WHERE root_admin;
