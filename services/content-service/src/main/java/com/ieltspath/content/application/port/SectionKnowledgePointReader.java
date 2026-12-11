package com.ieltspath.content.application.port;

import com.ieltspath.content.domain.vo.Skill;

import java.util.List;
import java.util.UUID;

/** The knowledge points a question of a test section may be linked to. */
public interface SectionKnowledgePointReader {

    record Point(UUID id, String code, String name, String description) {
    }

    /**
     * The active knowledge points of the skill, and those that serve every skill, that fit the test: the topic of a topic
     * test, the topics of the course of a course test, the knowledge points of the lesson a practice set belongs to, and for
     * any other test the whole skill. A knowledge point that only stands for an error trap is never one of them.
     * Ordered by code.
     */
    List<Point> eligible(UUID packageId, Skill skill);
}
