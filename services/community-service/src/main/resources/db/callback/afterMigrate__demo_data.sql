-- A small community feed for the test learners user-service seeds, so the share-card feed can be seen and tried at
-- once. Written after every Flyway migrate while DEMO_DATA_ENABLED is true (the default; production sets it to
-- false). Idempotent: rows use fixed ids or natural keys with ON CONFLICT DO NOTHING. A card deleted in the app keeps
-- its row (status DELETED), so it stays deleted; a heart or cheer taken back is seeded again at the next restart.
--
-- The cards match badges learning-service seeds for the same accounts:
--   premium@ielts.demo ...1013  STREAK_30, LEVEL_10, COURSE_PASSED shared; STREAK_7, FIRST_TOPIC_TEST, KP_MAINTAIN_10 left
--   points@ielts.demo  ...1012  STREAK_7 shared; FIRST_TOPIC_TEST left
--   free@ielts.demo    ...1011  no badge; follows both, so its "Đang theo dõi" feed is not empty
INSERT INTO posts (id, author_id, category, title, body, status, created_at, updated_at, version,
                   kind, share_type, share_code, share_value, achieved_at)
SELECT seed.id, seed.author_id, 'GENERAL', NULL, '', 'ACTIVE', now() - seed.posted, now() - seed.posted, 0,
       'TEMPLATE', 'BADGE', seed.code, seed.value, now() - seed.achieved
FROM (VALUES ('00000000-0000-0000-0000-00000000c001'::uuid, '00000000-0000-0000-0000-000000001013'::uuid,
              'COURSE_PASSED', NULL::integer, INTERVAL '1 day', INTERVAL '22 hours'),
             ('00000000-0000-0000-0000-00000000c002'::uuid, '00000000-0000-0000-0000-000000001013'::uuid,
              'STREAK_30', 30, INTERVAL '2 days', INTERVAL '2 days'),
             ('00000000-0000-0000-0000-00000000c003'::uuid, '00000000-0000-0000-0000-000000001013'::uuid,
              'LEVEL_10', 10, INTERVAL '5 days', INTERVAL '4 days'),
             ('00000000-0000-0000-0000-00000000c004'::uuid, '00000000-0000-0000-0000-000000001012'::uuid,
              'STREAK_7', 7, INTERVAL '3 days', INTERVAL '5 hours'))
     AS seed(id, author_id, code, value, achieved, posted)
WHERE '${demoData}' = 'true'
ON CONFLICT DO NOTHING;

INSERT INTO user_follows (follower_id, followee_id, created_at)
SELECT seed.follower_id, seed.followee_id, now() - INTERVAL '7 days'
FROM (VALUES ('00000000-0000-0000-0000-000000001011'::uuid, '00000000-0000-0000-0000-000000001013'::uuid),
             ('00000000-0000-0000-0000-000000001011'::uuid, '00000000-0000-0000-0000-000000001012'::uuid),
             ('00000000-0000-0000-0000-000000001012'::uuid, '00000000-0000-0000-0000-000000001013'::uuid),
             ('00000000-0000-0000-0000-000000001013'::uuid, '00000000-0000-0000-0000-000000001012'::uuid))
     AS seed(follower_id, followee_id)
WHERE '${demoData}' = 'true'
ON CONFLICT DO NOTHING;

-- Hearts and cheers, newest last, so the "X và nhiều người khác đã thích" line has names. Only seeded on cards that
-- still exist, so a card deleted during a test does not break the foreign key.
INSERT INTO post_reactions (post_id, user_id, reaction_type, created_at)
SELECT seed.post_id, seed.user_id, seed.reaction_type, now() - seed.age
FROM (VALUES ('00000000-0000-0000-0000-00000000c001'::uuid, '00000000-0000-0000-0000-000000001012'::uuid, 'CONGRATS', INTERVAL '20 hours'),
             ('00000000-0000-0000-0000-00000000c001'::uuid, '00000000-0000-0000-0000-000000001011'::uuid, 'HEART', INTERVAL '18 hours'),
             ('00000000-0000-0000-0000-00000000c001'::uuid, '00000000-0000-0000-0000-000000001001'::uuid, 'FIRE', INTERVAL '10 hours'),
             ('00000000-0000-0000-0000-00000000c002'::uuid, '00000000-0000-0000-0000-000000001012'::uuid, 'HEART', INTERVAL '40 hours'),
             ('00000000-0000-0000-0000-00000000c002'::uuid, '00000000-0000-0000-0000-000000001011'::uuid, 'CHEER', INTERVAL '30 hours'),
             ('00000000-0000-0000-0000-00000000c004'::uuid, '00000000-0000-0000-0000-000000001013'::uuid, 'FIRE', INTERVAL '4 hours'),
             ('00000000-0000-0000-0000-00000000c004'::uuid, '00000000-0000-0000-0000-000000001011'::uuid, 'CHEER', INTERVAL '3 hours'))
     AS seed(post_id, user_id, reaction_type, age)
WHERE '${demoData}' = 'true'
  AND EXISTS (SELECT 1 FROM posts p WHERE p.id = seed.post_id)
ON CONFLICT DO NOTHING;
