-- The feed now carries only cards built from verified achievements. Free posts stay in the table, marked FREE and
-- left out of every feed, so nothing written before is lost.
ALTER TABLE posts ADD COLUMN kind VARCHAR(16) NOT NULL DEFAULT 'FREE';
ALTER TABLE posts ADD CONSTRAINT posts_kind_check CHECK (kind IN ('FREE', 'TEMPLATE'));
ALTER TABLE posts ADD COLUMN share_type VARCHAR(32);
ALTER TABLE posts ADD COLUMN share_code VARCHAR(64);
ALTER TABLE posts ADD COLUMN share_value INTEGER;
ALTER TABLE posts ADD COLUMN achieved_at TIMESTAMPTZ;
ALTER TABLE posts ADD CONSTRAINT posts_template_check CHECK (
    (kind = 'TEMPLATE' AND share_type IS NOT NULL AND share_code IS NOT NULL AND achieved_at IS NOT NULL)
    OR (kind = 'FREE' AND share_type IS NULL AND share_code IS NULL AND share_value IS NULL AND achieved_at IS NULL));

-- One card per achievement and learner; a deleted card frees the slot so it can be shared again.
CREATE UNIQUE INDEX uq_posts_author_share ON posts (author_id, share_type, share_code)
    WHERE kind = 'TEMPLATE' AND status <> 'DELETED';
CREATE INDEX idx_posts_template_feed ON posts (created_at DESC, id DESC)
    WHERE kind = 'TEMPLATE' AND status = 'ACTIVE';
CREATE INDEX idx_posts_template_author_feed ON posts (author_id, created_at DESC, id DESC)
    WHERE kind = 'TEMPLATE' AND status = 'ACTIVE';

-- Cheers replace the old reactions on cards. Old values stay valid for the reactions already stored on free posts.
ALTER TABLE post_reactions DROP CONSTRAINT post_reactions_reaction_type_check;
ALTER TABLE post_reactions ADD CONSTRAINT post_reactions_reaction_type_check CHECK (reaction_type IN
    ('LIKE', 'LOVE', 'HELPFUL', 'ACCURATE', 'HEART', 'CONGRATS', 'CHEER', 'FIRE'));
CREATE INDEX idx_post_reactions_recent ON post_reactions (post_id, created_at DESC);
