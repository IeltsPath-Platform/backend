package com.ieltspath.content.application.service;

import com.ieltspath.content.domain.aggregate.KnowledgePoint;
import com.ieltspath.content.domain.vo.KnowledgePointKind;
import com.ieltspath.content.domain.vo.Skill;

/**
 * Which knowledge points are practised on a text. A Reading or Listening strategy point is: its questions are written
 * from a passage or a transcript of the lesson. Grammar and vocabulary points are not, and neither are Writing and
 * Speaking points.
 */
public final class QuestionSourcePolicy {
    public static final String PASSAGE = "PASSAGE";
    public static final String TRANSCRIPT = "TRANSCRIPT";

    private QuestionSourcePolicy() {
    }

    /** PASSAGE or TRANSCRIPT when questions of the point are written from a source, otherwise null. */
    public static String sourceType(KnowledgePoint point) {
        if (point.getKind() == KnowledgePointKind.GRAMMAR || point.getKind() == KnowledgePointKind.VOCABULARY) return null;
        if (point.getSkill() == Skill.READING) return PASSAGE;
        if (point.getSkill() == Skill.LISTENING) return TRANSCRIPT;
        return null;
    }
}
