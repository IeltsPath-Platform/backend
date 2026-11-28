-- Deleting an account revokes every open session with reason ACCOUNT_DELETED. V17 created the allowed reasons before
-- account deletion existed, so the revocation violated the check and every deletion by a signed-in user failed.
ALTER TABLE refresh_tokens DROP CONSTRAINT chk_refresh_tokens_revoked_reason;
ALTER TABLE refresh_tokens ADD CONSTRAINT chk_refresh_tokens_revoked_reason CHECK (revoked_reason IS NULL OR revoked_reason IN
    ('ROTATED','LOGOUT','PASSWORD_CHANGE','PASSWORD_RESET','GOOGLE_LINK','SESSION_REVOKED','REUSE_DETECTED','ADMIN',
     'ACCOUNT_DELETED'));
