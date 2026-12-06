-- Pronunciation is one of the four Speaking criteria an examiner grades, but the Speaking error catalog had no code for it:
-- fluency, vocabulary and grammar could be marked in a recording, a pronunciation fault could not, so it explained a band and
-- was never evidence. This adds a PRONUNCIATION group and six Speaking codes for what an examiner can hear.
--
-- The codes hang beneath the Pronunciation criterion point (DEMO_SPEAKING_CRITERION_PR), which is active and already in the
-- Speaking topic; the other two pronunciation points are INACTIVE until they have lessons and are left as they are. Each code
-- gets its evidence-only trap point exactly as V160 did for the other Speaking codes.
--
-- An AI grader hears no audio, only a transcript, and its pronunciation band comes from the speech analysis, so these codes are
-- marked model_selectable = false: the examiner's picker lists them, the AI grader is never offered them.
-- The wording is written for practice feedback and still deserves a review by an IELTS-qualified examiner.

ALTER TABLE error_types DROP CONSTRAINT error_types_category_check;
ALTER TABLE error_types ADD CONSTRAINT error_types_category_check CHECK (category IN
    ('GRAMMAR', 'VOCABULARY', 'COHERENCE', 'TASK', 'READING_STRATEGY', 'LISTENING_STRATEGY', 'SPELLING_NUMBER', 'PRONUNCIATION'));

INSERT INTO error_types (id, code, name, category, severity, knowledge_point_id, fix_hint, status, review_status,
                         trap_knowledge_point_id, skills, model_selectable, created_at, updated_at)
SELECT gen_random_uuid(), t.code, t.name, 'PRONUNCIATION', t.severity, kp.id, t.fix_hint, 'ACTIVE', 'APPROVED',
       NULL, ARRAY['SPEAKING']::varchar[], false, now(), now()
  FROM (VALUES
    ('SPK_ENDING_SOUNDS',        'Bỏ hoặc nuốt âm cuối (-s, -ed, -t, -d)',            2,
     'Đọc rõ âm cuối của từ: "friends" có /z/, "walked" có /t/, "like" có /k/. Luyện nói chậm từng từ rồi tăng tốc, vì âm cuối là chỗ người nói tiếng Việt hay bỏ nhất.'),
    ('SPK_SOUND_SUBSTITUTION',   'Phát âm sai một âm riêng lẻ (th, r/l, sh, nguyên âm dài ngắn)', 2,
     'Tìm cặp âm hay nhầm rồi luyện từng cặp: "think" với "sink", "light" với "right", "ship" với "sheep". Nghe và nhại lại, thu âm để so với bản mẫu.'),
    ('SPK_WORD_STRESS',          'Nhấn sai trọng âm của từ',                           2,
     'Tra trọng âm khi học từ mới và đánh dấu: "PHOtograph", "phoTOgrapher", "photoGRAPHic". Từ hai âm tiết trở lên luôn có một âm nhấn mạnh hơn.'),
    ('SPK_SENTENCE_STRESS',      'Không nhấn từ khóa, nhấn đều mọi từ',                1,
     'Nhấn các từ mang nghĩa (danh từ, động từ chính, tính từ, từ phủ định) và đọc lướt từ chức năng (a, the, to, of). Nhấn đều làm câu nghe phẳng và khó theo dõi.'),
    ('SPK_FLAT_INTONATION',      'Ngữ điệu đều, thiếu lên xuống',                      1,
     'Lên giọng ở ý chính hoặc câu hỏi, xuống giọng ở cuối câu trần thuật, ngập ngừng ngắn giữa các ý. Nghe một đoạn người bản ngữ rồi nhại lại cả nhịp điệu.'),
    ('SPK_CONNECTED_SPEECH',     'Nói rời từng chữ, không nối âm tự nhiên',            1,
     'Nối phụ âm cuối với nguyên âm đầu của từ sau ("pick it up", "an apple") và nói theo cụm ý thay vì từng chữ một, để câu nghe liền mạch.')
  ) AS t(code, name, severity, fix_hint)
  JOIN knowledge_points kp ON kp.code = 'DEMO_SPEAKING_CRITERION_PR' AND kp.status = 'ACTIVE'
 WHERE NOT EXISTS (SELECT 1 FROM error_types e WHERE e.code = t.code);

-- The evidence-only trap point of each new code, as V160 gave the others: a child of the parent point, in the parent's topic.
INSERT INTO knowledge_points (topic_id, code, name, kind, learning_type, skill, description, status,
                              cefr_level, can_do, scope_in, scope_out)
SELECT parent.topic_id,
       'TRAP_' || et.code,
       et.name,
       parent.kind,
       parent.learning_type,
       parent.skill,
       et.fix_hint,
       'ACTIVE',
       parent.cefr_level,
       parent.can_do,
       parent.scope_in,
       parent.scope_out
FROM error_types et
JOIN knowledge_points parent ON parent.id = et.knowledge_point_id
WHERE et.code LIKE 'SPK\_%'
  AND et.status = 'ACTIVE'
  AND parent.status = 'ACTIVE'
  AND et.trap_knowledge_point_id IS NULL
  AND NOT EXISTS (SELECT 1 FROM knowledge_points existing WHERE existing.code = 'TRAP_' || et.code);

UPDATE error_types et
SET trap_knowledge_point_id = trap.id,
    updated_at = CURRENT_TIMESTAMP
FROM knowledge_points trap
WHERE trap.code = 'TRAP_' || et.code
  AND et.code LIKE 'SPK\_%'
  AND et.status = 'ACTIVE'
  AND et.trap_knowledge_point_id IS NULL
  AND et.knowledge_point_id IS NOT NULL;

-- Refuse to finish unless every active Speaking code is a Speaking code end to end: it has an active trap point of the Speaking
-- skill under the topic of its parent point, and the parent point is itself a Speaking point.
DO $$
BEGIN
    IF (SELECT count(*) FROM error_types WHERE status = 'ACTIVE' AND category = 'PRONUNCIATION' AND code LIKE 'SPK\_%') <> 6 THEN
        RAISE EXCEPTION 'the six Speaking pronunciation codes must all exist and be active';
    END IF;
    IF EXISTS (
        SELECT 1 FROM error_types et
        JOIN knowledge_points parent ON parent.id = et.knowledge_point_id
        LEFT JOIN knowledge_points trap ON trap.id = et.trap_knowledge_point_id
        WHERE et.code LIKE 'SPK\_%' AND et.status = 'ACTIVE'
          AND (trap.id IS NULL OR trap.status <> 'ACTIVE' OR trap.topic_id <> parent.topic_id
               OR trap.code <> 'TRAP_' || et.code OR trap.skill IS DISTINCT FROM 'SPEAKING'
               OR parent.skill IS DISTINCT FROM 'SPEAKING')
    ) THEN
        RAISE EXCEPTION 'every active Speaking error code must have an active Speaking trap point under the topic of its Speaking parent point';
    END IF;
END $$;
