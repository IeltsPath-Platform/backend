package com.ieltspath.content.application.command;

import java.util.List;
import java.util.UUID;

/**
 * Null {@code excludePackageIds}, {@code minQuestions} or {@code limit} take their defaults; a
 * {@code preferredLessonId} puts that lesson's practice sets first. {@code shortWritingOnly} keeps only free-standing
 * sets of one short writing prompt; null means false.
 */
public record SearchPracticeSetsCommand(
        UUID knowledgePointId,
        List<UUID> excludePackageIds,
        Integer minQuestions,
        Integer limit,
        UUID preferredLessonId,
        String trapErrorCode,
        Boolean shortWritingOnly
) {
    public SearchPracticeSetsCommand(UUID knowledgePointId, List<UUID> excludePackageIds, Integer minQuestions,
                                     Integer limit, UUID preferredLessonId, String trapErrorCode) {
        this(knowledgePointId, excludePackageIds, minQuestions, limit, preferredLessonId, trapErrorCode, null);
    }

    public SearchPracticeSetsCommand(UUID knowledgePointId, List<UUID> excludePackageIds, Integer minQuestions,
                                     Integer limit, UUID preferredLessonId) {
        this(knowledgePointId, excludePackageIds, minQuestions, limit, preferredLessonId, null, null);
    }
}
