package com.ieltspath.content.domain.vo;

import java.util.UUID;

/** Another owner of a question, regardless of which question version it uses. */
public record QuestionUsageConflict(UUID questionId, OwnerType ownerType, String ownerCode, String questionCode) {
    public enum OwnerType { LESSON, PACKAGE }

    public QuestionUsageConflict(UUID questionId, OwnerType ownerType, String ownerCode) {
        this(questionId, ownerType, ownerCode, null);
    }
}
