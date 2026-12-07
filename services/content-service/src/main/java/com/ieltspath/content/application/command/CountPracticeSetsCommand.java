package com.ieltspath.content.application.command;

import java.util.List;
import java.util.UUID;

/**
 * Null {@code excludePackageIds} or {@code minQuestions} take their defaults. {@code shortWritingOnly} counts only
 * free-standing sets of one short writing prompt; null means false.
 */
public record CountPracticeSetsCommand(
        List<UUID> knowledgePointIds,
        List<UUID> excludePackageIds,
        Integer minQuestions,
        Boolean shortWritingOnly
) {
    public CountPracticeSetsCommand(List<UUID> knowledgePointIds, List<UUID> excludePackageIds, Integer minQuestions) {
        this(knowledgePointIds, excludePackageIds, minQuestions, null);
    }
}
