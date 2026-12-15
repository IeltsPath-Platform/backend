-- Access state of the test accounts user-service seeds (its afterMigrate__demo_data.sql lists them), written after every
-- Flyway migrate while DEMO_DATA_ENABLED is true (the default; production sets it to false). Idempotent: written once, so
-- points spent and grading credits used are not topped up again.

-- Email-verification state. user-service writes its test accounts by SQL, so it never sends the event that feeds this
-- table, and key activation needs a verified row. occurred_at is the epoch so any real event from user-service replaces
-- the seeded state; an account that already has a row keeps it.
INSERT INTO user_email_verification_state (user_id, verified, email, display_name, occurred_at)
SELECT seed.id, seed.verified, seed.email, seed.display_name, TIMESTAMPTZ '1970-01-01 00:00:00+00'
FROM (VALUES ('00000000-0000-0000-0000-000000001001'::uuid, TRUE, 'admin@ielts.demo', 'Quản trị hệ thống'),
             ('00000000-0000-0000-0000-000000001002'::uuid, TRUE, 'author@ielts.demo', 'Tác giả nội dung'),
             ('00000000-0000-0000-0000-000000001003'::uuid, TRUE, 'examiner1@ielts.demo', 'Giám khảo Lan Phương'),
             ('00000000-0000-0000-0000-000000001004'::uuid, TRUE, 'examiner2@ielts.demo', 'Giám khảo Minh Quân'),
             ('00000000-0000-0000-0000-000000001021'::uuid, TRUE, 'examiner3@ielts.demo', 'Mai Thu Trang'),
             ('00000000-0000-0000-0000-000000001022'::uuid, TRUE, 'examiner4@ielts.demo', 'Lê Yến Chi'),
             ('00000000-0000-0000-0000-000000001023'::uuid, TRUE, 'examiner5@ielts.demo', 'Hoàng Thị Minh Ngọc'),
             ('00000000-0000-0000-0000-000000001024'::uuid, TRUE, 'examiner6@ielts.demo', 'ThS Nguyễn Phương Linh'),
             ('00000000-0000-0000-0000-000000001025'::uuid, TRUE, 'examiner7@ielts.demo', 'Nguyễn Thị Yến Yến'),
             ('00000000-0000-0000-0000-000000001026'::uuid, TRUE, 'examiner8@ielts.demo', 'Tưởng Phương Linh'),
             ('00000000-0000-0000-0000-000000001005'::uuid, TRUE, 'manager@ielts.demo', 'Quản lý kinh doanh'),
             ('00000000-0000-0000-0000-000000001006'::uuid, TRUE, 'sale1@ielts.demo', 'Nhân viên kinh doanh 1'),
             ('00000000-0000-0000-0000-000000001007'::uuid, TRUE, 'sale2@ielts.demo', 'Nhân viên kinh doanh 2'),
             ('00000000-0000-0000-0000-000000001011'::uuid, TRUE, 'free@ielts.demo', 'Học viên miễn phí'),
             ('00000000-0000-0000-0000-000000001012'::uuid, TRUE, 'points@ielts.demo', 'Học viên có điểm'),
             ('00000000-0000-0000-0000-000000001013'::uuid, TRUE, 'premium@ielts.demo', 'Học viên Premium'),
             ('00000000-0000-0000-0000-000000001014'::uuid, FALSE, 'unverified@ielts.demo', 'Học viên chưa xác minh'),
             ('00000000-0000-0000-0000-000000001015'::uuid, TRUE, 'locked@ielts.demo', 'Học viên bị khóa'))
     AS seed(id, verified, email, display_name)
WHERE '${demoData}' = 'true'
ON CONFLICT DO NOTHING;

-- points@ielts.demo and premium@ielts.demo: a wallet of 1000 points each.
INSERT INTO point_wallets (user_id, balance, total_credited, total_debited)
SELECT seed.user_id, 1000, 1000, 0
FROM (VALUES ('00000000-0000-0000-0000-000000001012'::uuid), ('00000000-0000-0000-0000-000000001013'::uuid))
     AS seed(user_id)
WHERE '${demoData}' = 'true'
ON CONFLICT DO NOTHING;

INSERT INTO point_ledger_entries (id, user_id, delta, balance_after, transaction_type, reference_type, reference_id,
                                  idempotency_key, description)
SELECT seed.entry_id, seed.user_id, 1000, 1000, 'ADMIN_ADJUSTMENT', 'DEMO_SEED', seed.user_id,
       'demo-seed:' || seed.name || ':wallet', 'Điểm tài khoản test'
FROM (VALUES ('00000000-0000-0000-0000-000000002012'::uuid, '00000000-0000-0000-0000-000000001012'::uuid, 'points'),
             ('00000000-0000-0000-0000-000000003013'::uuid, '00000000-0000-0000-0000-000000001013'::uuid, 'premium'))
     AS seed(entry_id, user_id, name)
WHERE '${demoData}' = 'true'
ON CONFLICT DO NOTHING;

-- premium@ielts.demo: Premium for 90 days from the first run, with the 8 daily examiner gradings of the 90-day key.
INSERT INTO subscriptions (id, user_id, plan_id, status, starts_at, ends_at, source_type, human_grading_credits_total)
SELECT '00000000-0000-0000-0000-000000002013'::uuid, '00000000-0000-0000-0000-000000001013'::uuid, plan.id, 'ACTIVE',
       now(), now() + interval '90 days', 'ADMIN', 8
FROM plans plan
WHERE plan.code = 'PREMIUM' AND '${demoData}' = 'true'
ON CONFLICT DO NOTHING;
