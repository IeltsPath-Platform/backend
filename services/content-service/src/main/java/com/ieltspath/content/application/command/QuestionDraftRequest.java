package com.ieltspath.content.application.command;

import com.ieltspath.content.domain.vo.QuestionDifficulty;
import com.ieltspath.content.domain.vo.QuestionType;

import java.util.UUID;

/**
 * What an author asks the AI for: one knowledge point, a question type and a count. A request for a lesson may carry the
 * passage or transcript of that lesson the questions are written from. The client names the asset and the server keeps
 * its text, so the questions are checked against the text they were written from.
 */
public record QuestionDraftRequest(
        UUID knowledgePointId,
        QuestionType questionType,
        int count,
        QuestionDifficulty difficulty,
        String instructions,
        UUID lessonId,
        UUID blockId,
        UUID sourceAssetId,
        Source source
) {
    /** The text a draft was written from. {@code type} is PASSAGE or TRANSCRIPT; {@code sha256} tells a changed text. */
    public record Source(String type, String text, String sha256) {
    }

    public QuestionDraftRequest(UUID knowledgePointId, QuestionType questionType, int count,
                                QuestionDifficulty difficulty, String instructions, UUID lessonId, UUID blockId) {
        this(knowledgePointId, questionType, count, difficulty, instructions, lessonId, blockId, null, null);
    }

    public QuestionDraftRequest(UUID knowledgePointId, QuestionType questionType, int count,
                                QuestionDifficulty difficulty, String instructions) {
        this(knowledgePointId, questionType, count, difficulty, instructions, null, null, null, null);
    }
}
