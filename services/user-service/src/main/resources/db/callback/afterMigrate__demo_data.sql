-- Test accounts, one per role and one per learner state, written after every Flyway migrate while DEMO_DATA_ENABLED is
-- true (the default; production sets it to false). The password of every account is 12345678: never turn this on for a
-- database real people use. Idempotent: an account whose id or email is already taken is skipped, and roles and
-- profiles are only written for an account that holds both the seeded id and the seeded email.
--   admin@ielts.demo       ...1001  ADMIN, root administrator
--   author@ielts.demo      ...1002  CONTENT_AUTHOR
--   examiner1@ielts.demo   ...1003  EXAMINER, band 8.5
--   examiner2@ielts.demo   ...1004  EXAMINER, band 7.5 (both hidden from the examiner list)
--   examiner3..8@ielts.demo ...1021 to ...1026  EXAMINER, the center's lecturers as published on
--                          https://thespace.edu.vn/giao-vien-ielts and the profile pages under it
--   manager@ielts.demo     ...1005  STAFF_MANAGER
--   sale1@ielts.demo       ...1006  SALES_STAFF
--   sale2@ielts.demo       ...1007  SALES_STAFF (so keys can be reassigned between two sales)
--   free@ielts.demo        ...1011  CUSTOMER, no points, no Premium
--   points@ielts.demo      ...1012  CUSTOMER, 1000 points (access callback)
--   premium@ielts.demo     ...1013  CUSTOMER, Premium for 90 days and 1000 points (access callback)
--   unverified@ielts.demo  ...1014  CUSTOMER, email not verified
--   locked@ielts.demo      ...1015  CUSTOMER, LOCKED
-- Password hash: BCrypt (cost 10) of "12345678", as user-service's BCryptPasswordEncoder produces.

DROP TABLE IF EXISTS pg_temp.demo_accounts;
CREATE TEMP TABLE demo_accounts (id uuid, email text, full_name text, role_name text, status text, verified boolean);

INSERT INTO demo_accounts VALUES
    ('00000000-0000-0000-0000-000000001001', 'admin@ielts.demo', 'Quản trị hệ thống', 'ADMIN', 'ACTIVE', TRUE),
    ('00000000-0000-0000-0000-000000001002', 'author@ielts.demo', 'Tác giả nội dung', 'CONTENT_AUTHOR', 'ACTIVE', TRUE),
    ('00000000-0000-0000-0000-000000001003', 'examiner1@ielts.demo', 'Giám khảo Lan Phương', 'EXAMINER', 'ACTIVE', TRUE),
    ('00000000-0000-0000-0000-000000001004', 'examiner2@ielts.demo', 'Giám khảo Minh Quân', 'EXAMINER', 'ACTIVE', TRUE),
    ('00000000-0000-0000-0000-000000001021', 'examiner3@ielts.demo', 'Mai Thu Trang', 'EXAMINER', 'ACTIVE', TRUE),
    ('00000000-0000-0000-0000-000000001022', 'examiner4@ielts.demo', 'Lê Yến Chi', 'EXAMINER', 'ACTIVE', TRUE),
    ('00000000-0000-0000-0000-000000001023', 'examiner5@ielts.demo', 'Hoàng Thị Minh Ngọc', 'EXAMINER', 'ACTIVE', TRUE),
    ('00000000-0000-0000-0000-000000001024', 'examiner6@ielts.demo', 'ThS Nguyễn Phương Linh', 'EXAMINER', 'ACTIVE', TRUE),
    ('00000000-0000-0000-0000-000000001025', 'examiner7@ielts.demo', 'Nguyễn Thị Yến Yến', 'EXAMINER', 'ACTIVE', TRUE),
    ('00000000-0000-0000-0000-000000001026', 'examiner8@ielts.demo', 'Tưởng Phương Linh', 'EXAMINER', 'ACTIVE', TRUE),
    ('00000000-0000-0000-0000-000000001005', 'manager@ielts.demo', 'Quản lý kinh doanh', 'STAFF_MANAGER', 'ACTIVE', TRUE),
    ('00000000-0000-0000-0000-000000001006', 'sale1@ielts.demo', 'Nhân viên kinh doanh 1', 'SALES_STAFF', 'ACTIVE', TRUE),
    ('00000000-0000-0000-0000-000000001007', 'sale2@ielts.demo', 'Nhân viên kinh doanh 2', 'SALES_STAFF', 'ACTIVE', TRUE),
    ('00000000-0000-0000-0000-000000001011', 'free@ielts.demo', 'Học viên miễn phí', 'CUSTOMER', 'ACTIVE', TRUE),
    ('00000000-0000-0000-0000-000000001012', 'points@ielts.demo', 'Học viên có điểm', 'CUSTOMER', 'ACTIVE', TRUE),
    ('00000000-0000-0000-0000-000000001013', 'premium@ielts.demo', 'Học viên Premium', 'CUSTOMER', 'ACTIVE', TRUE),
    ('00000000-0000-0000-0000-000000001014', 'unverified@ielts.demo', 'Học viên chưa xác minh', 'CUSTOMER', 'ACTIVE', FALSE),
    ('00000000-0000-0000-0000-000000001015', 'locked@ielts.demo', 'Học viên bị khóa', 'CUSTOMER', 'LOCKED', TRUE);

INSERT INTO users (id, email, full_name, password_hash, status, email_verified_at)
SELECT id, email, full_name, '$2a$10$JqWjch5RgHFgGBIA8G5RHuoG3fmhoe2LV568DIBWB90uPn5TMaHl2', status,
       CASE WHEN verified THEN now() END
FROM demo_accounts
WHERE '${demoData}' = 'true'
ON CONFLICT DO NOTHING;

-- Roles and profiles only go to an account that really holds the seeded id and email, never to an older account that
-- happens to have one of them.
INSERT INTO user_roles (user_id, role_id)
SELECT d.id, r.id
FROM demo_accounts d
JOIN users u ON u.id = d.id AND lower(u.email) = d.email
JOIN roles r ON r.name = d.role_name
WHERE '${demoData}' = 'true'
ON CONFLICT DO NOTHING;

-- The examiners' name, photo, introduction, band and certificates: what a learner sees when choosing an examiner.
INSERT INTO learner_profiles (user_id, display_name, avatar_reference, bio)
SELECT d.id, e.display_name, e.avatar_reference, e.bio
FROM demo_accounts d
JOIN users u ON u.id = d.id AND lower(u.email) = d.email
JOIN (VALUES ('examiner1@ielts.demo', 'Ms Lan Phương', NULL, 'Giám khảo demo: 10 năm luyện thi IELTS, chuyên Writing.'),
             ('examiner2@ielts.demo', 'Mr Minh Quân', NULL, 'Giám khảo demo: cựu giám khảo IELTS, mạnh về Speaking.'),
             ('examiner3@ielts.demo', 'Mai Thu Trang',
              'https://kndrsdqzbzsaiuuruqno.supabase.co/storage/v1/object/public/avatars/lecturers/mai-thu-trang.webp',
              'Hơn 3 năm kinh nghiệm giảng dạy IELTS cho học viên từ 0 đến 7.0+, phụ trách đủ 4 kỹ năng Listening, Reading, Writing, Speaking và Phát âm. Đạt 9.0 Listening và 9.0 Reading, tốt nghiệp loại Xuất sắc Đại học Kinh tế Quốc dân.'),
             ('examiner4@ielts.demo', 'Lê Yến Chi',
              'https://kndrsdqzbzsaiuuruqno.supabase.co/storage/v1/object/public/avatars/lecturers/le-yen-chi.webp',
              'Hơn 10 năm kinh nghiệm đào tạo IELTS và TOEIC, từng là cố vấn học thuật tại nhiều đơn vị đào tạo ngoại ngữ. 2 lần đạt IELTS 8.5, Top 10 Đại sứ kỳ thi IELTS trên máy tính 2023 của IDP Việt Nam.'),
             ('examiner5@ielts.demo', 'Hoàng Thị Minh Ngọc',
              'https://kndrsdqzbzsaiuuruqno.supabase.co/storage/v1/object/public/avatars/lecturers/hoang-thi-minh-ngoc.webp',
              'Hơn 10 năm kinh nghiệm giảng dạy tiếng Anh cho học sinh và người đi làm, trong đó có 3–5 năm đào tạo IELTS. Đạt Reading 8.5, Listening 8.0 và Speaking 8.0, chú trọng tính ứng dụng và sự chủ động của người học.'),
             ('examiner6@ielts.demo', 'ThS Nguyễn Phương Linh',
              'https://kndrsdqzbzsaiuuruqno.supabase.co/storage/v1/object/public/avatars/lecturers/ths-nguyen-phuong-linh.webp',
              '12 năm kinh nghiệm giảng dạy, hiện là giảng viên Học viện Tài chính. Tác giả nhiều đầu sách chuyên ngành, tham gia 12 đề tài nghiên cứu khoa học và đạt Giải Ba Giải thưởng Sách Quốc gia với một tác phẩm dịch.'),
             ('examiner7@ielts.demo', 'Nguyễn Thị Yến Yến',
              'https://kndrsdqzbzsaiuuruqno.supabase.co/storage/v1/object/public/avatars/lecturers/nguyen-thi-yen-yen.webp',
              'Hơn 5 năm kinh nghiệm giảng dạy, đào tạo và học thuật. Được đào tạo tại Học viện Ngoại giao và Trường Đại học Ngoại ngữ – ĐHQGHN, chú trọng tư duy ngôn ngữ, khả năng lập luận và diễn đạt mạch lạc bằng tiếng Anh.'),
             ('examiner8@ielts.demo', 'Tưởng Phương Linh',
              'https://kndrsdqzbzsaiuuruqno.supabase.co/storage/v1/object/public/avatars/lecturers/tuong-phuong-linh.webp',
              'Hơn 4 năm kinh nghiệm giảng dạy, đào tạo và học thuật, đạt 9.0 Listening. Được đào tạo tại Học viện Ngoại giao và Trường Đại học Ngoại ngữ – ĐHQGHN, giúp học viên hiểu bản chất kiến thức và nhận diện lỗi sai.'))
     AS e(email, display_name, avatar_reference, bio) ON e.email = d.email
WHERE '${demoData}' = 'true'
ON CONFLICT DO NOTHING;

INSERT INTO examiner_profiles (user_id, ielts_band, certificates)
SELECT d.id, e.band, e.certificates::jsonb
FROM demo_accounts d
JOIN users u ON u.id = d.id AND lower(u.email) = d.email
JOIN (VALUES ('examiner1@ielts.demo', 8.5,
              '[{"name":"CELTA","issuer":"Cambridge","year":2016,"score":"A"},{"name":"IELTS Academic","issuer":"British Council","year":2023,"score":"8.5"}]'),
             ('examiner2@ielts.demo', 7.5,
              '[{"name":"TESOL","issuer":"Arizona State University","year":2018,"score":null}]'),
             ('examiner3@ielts.demo', 8.5,
              '[{"name":"IELTS","issuer":null,"year":null,"score":"8.5"},{"name":"TESOL 150 giờ","issuer":null,"year":null,"score":null},{"name":"SAT","issuer":null,"year":null,"score":"1430"},{"name":"Chứng chỉ Nghiệp vụ Sư phạm Đại học","issuer":null,"year":null,"score":"Loại Giỏi"},{"name":"Chứng chỉ Biên phiên dịch Anh – Việt","issuer":null,"year":null,"score":"Loại Giỏi"},{"name":"Cử nhân Quản trị Kinh doanh bằng tiếng Anh","issuer":"Đại học Kinh tế Quốc dân","year":null,"score":"Loại Xuất sắc"}]'),
             ('examiner4@ielts.demo', 8.5,
              '[{"name":"IELTS (2 lần)","issuer":null,"year":null,"score":"8.5"},{"name":"TOEIC Listening & Reading","issuer":null,"year":null,"score":"990"},{"name":"TOEIC Speaking & Writing","issuer":null,"year":null,"score":"400"},{"name":"Aptis","issuer":null,"year":null,"score":"C2"},{"name":"Đại sứ IELTS trên máy tính","issuer":"IDP Việt Nam","year":2023,"score":null},{"name":"PMI-ACP","issuer":null,"year":null,"score":null},{"name":"PgMP","issuer":null,"year":null,"score":null}]'),
             ('examiner5@ielts.demo', 8.0,
              '[{"name":"IELTS","issuer":null,"year":2026,"score":"8.0"},{"name":"TESOL","issuer":null,"year":null,"score":null},{"name":"Cử nhân Kế toán Ứng dụng","issuer":"Đại học Oxford Brookes","year":null,"score":"Danh dự hạng Nhất"}]'),
             ('examiner6@ielts.demo', 7.5,
              '[{"name":"IELTS","issuer":null,"year":null,"score":"7.5"},{"name":"Thạc sĩ","issuer":"Đại học Kinh tế Quốc dân","year":null,"score":null},{"name":"Cử nhân (học bổng)","issuer":"Đại học Khoa học Ứng dụng Kymenlaakso, Phần Lan","year":null,"score":null},{"name":"Chứng chỉ Nghiệp vụ Sư phạm","issuer":"Đại học Sư phạm Hà Nội","year":2019,"score":null}]'),
             ('examiner7@ielts.demo', 7.5,
              '[{"name":"IELTS","issuer":null,"year":null,"score":"7.5"},{"name":"Chứng chỉ Nghiệp vụ Sư phạm","issuer":null,"year":null,"score":null}]'),
             ('examiner8@ielts.demo', 7.5,
              '[{"name":"IELTS","issuer":null,"year":null,"score":"7.5"},{"name":"Chứng chỉ Nghiệp vụ Sư phạm","issuer":null,"year":null,"score":null}]'))
     AS e(email, band, certificates) ON e.email = d.email
WHERE '${demoData}' = 'true'
ON CONFLICT DO NOTHING;

-- examiner1 and examiner2 are test accounts, not real people: they can sign in and grade but learners never see them listed.
UPDATE examiner_profiles ep
SET accepting_submissions = FALSE
FROM demo_accounts d
JOIN users u ON u.id = d.id AND lower(u.email) = d.email
WHERE '${demoData}' = 'true'
  AND ep.user_id = d.id
  AND d.email IN ('examiner1@ielts.demo', 'examiner2@ielts.demo')
  AND ep.accepting_submissions;

-- Public community profiles for the three learners that have a share-card feed (community-service demo data). Without a
-- profile row other learners see the neutral label "Learner". A profile the learner edits afterwards is kept.
INSERT INTO learner_profiles (user_id, display_name, bio, profile_visibility)
SELECT d.id, p.display_name, p.bio, 'PUBLIC'
FROM demo_accounts d
JOIN users u ON u.id = d.id AND lower(u.email) = d.email
JOIN (VALUES ('free@ielts.demo', 'Minh Anh', 'Mới bắt đầu luyện IELTS, mục tiêu 6.0.'),
             ('points@ielts.demo', 'Hoàng Nam', 'Đang giữ chuỗi học mỗi ngày.'),
             ('premium@ielts.demo', 'Thu Hà', 'Học viên Premium, vừa hoàn thành khóa đầu tiên.'))
     AS p(email, display_name, bio) ON p.email = d.email
WHERE '${demoData}' = 'true'
ON CONFLICT DO NOTHING;

-- admin@ielts.demo is the root administrator (V28) unless another account already is.
UPDATE users u
SET root_admin = TRUE
FROM demo_accounts d
WHERE '${demoData}' = 'true'
  AND d.email = 'admin@ielts.demo'
  AND u.id = d.id AND lower(u.email) = d.email
  AND EXISTS (SELECT 1 FROM user_roles ur JOIN roles r ON r.id = ur.role_id WHERE ur.user_id = u.id AND r.name = 'ADMIN')
  AND NOT EXISTS (SELECT 1 FROM users other WHERE other.root_admin);

-- Publish contact details of seeded demo accounts (including examiners) through the outbox once so
-- notification-service can address digest and learning emails to them.
INSERT INTO outbox_events (id, aggregate_type, aggregate_id, event_type, payload, status, retry_count, created_at)
SELECT seeded.event_id,
       'User',
       seeded.id,
       'user.email-verification-state.v1',
       jsonb_build_object(
               'eventId', seeded.event_id,
               'eventType', 'user.email-verification-state.v1',
               'occurredAt', to_char(now() AT TIME ZONE 'UTC', 'YYYY-MM-DD"T"HH24:MI:SS.US"Z"'),
               'userId', seeded.id,
               'verified', seeded.email_verified_at IS NOT NULL,
               'email', seeded.email,
               'displayName', seeded.full_name
       )::text,
       'PENDING',
       0,
       now()
FROM (
    SELECT u.id, u.email, u.full_name, u.email_verified_at, gen_random_uuid() AS event_id
    FROM demo_accounts d
    JOIN users u ON u.id = d.id AND lower(u.email) = d.email
    WHERE '${demoData}' = 'true'
      AND u.deleted_at IS NULL
) seeded
WHERE NOT EXISTS (
    SELECT 1
    FROM outbox_events oe
    WHERE oe.aggregate_id = seeded.id
      AND oe.event_type = 'user.email-verification-state.v1'
);

DROP TABLE demo_accounts;
