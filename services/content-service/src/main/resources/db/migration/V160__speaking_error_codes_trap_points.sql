-- The Speaking error codes (SPK_*) were added without an error-trap point, so a mistake the grader or an examiner marked in a
-- recording explained a result but was never evidence. Each code now gets the evidence-only child point beneath the point it
-- is already linked to, exactly as V79 did for the codes that existed then and as the trap sync does when an error type is saved:
-- the child sits in the parent's topic, takes the parent's kind, learning type, skill and scope, and is named TRAP_ + the code.
-- Only codes with no trap point yet are changed, so a point set by an earlier migration or by an admin is never overwritten.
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

-- Refuse to finish if a Speaking code that has an active parent point could not be given its trap point, or if a trap point
-- landed in a different topic from its parent (the learner report nests it under the parent).
DO $$
BEGIN
    IF EXISTS (
        SELECT 1 FROM error_types et
        JOIN knowledge_points parent ON parent.id = et.knowledge_point_id AND parent.status = 'ACTIVE'
        LEFT JOIN knowledge_points trap ON trap.id = et.trap_knowledge_point_id
        WHERE et.code LIKE 'SPK\_%' AND et.status = 'ACTIVE'
          AND (trap.id IS NULL OR trap.status <> 'ACTIVE' OR trap.topic_id <> parent.topic_id
               OR trap.code <> 'TRAP_' || et.code)
    ) THEN
        RAISE EXCEPTION 'every active Speaking error code must have an active trap point under the topic of its parent point';
    END IF;
END $$;
