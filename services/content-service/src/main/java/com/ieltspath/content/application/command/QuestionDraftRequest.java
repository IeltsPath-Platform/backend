package com.ieltspath.content.application.command;

import com.ieltspath.content.domain.vo.QuestionDifficulty;
import com.ieltspath.content.domain.vo.QuestionType;
import com.ieltspath.content.domain.vo.Skill;

import java.util.List;
import java.util.UUID;

/**
 * What the author asks for. Stored as the draft request, so approval does not depend on the client again. A request for
 * a lesson names its {@code lessonId}, the exercise block the questions should join ({@code blockId}, optional) and,
 * for a knowledge point practised on a text, the lesson source to write from ({@code sourceAssetId}); the server keeps
 * the text it wrote from in {@code source}. A short writing request also carries {@code shortWriting}, and a lesson
 * request records the skill of its topic in {@code lessonSkill}.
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
        Source source,
        ShortWriting shortWriting,
        Skill lessonSkill
) {
    /** The text the questions are written from, as it was when they were asked for. */
    public record Source(String type, String text, String sha256) {
    }

    /**
     * The settings of a short writing prompt. The author chooses the format and the word range; the server lists the
     * {@code points} of the lesson its checklist may prove.
     */
    public record ShortWriting(String format, Integer minWords, Integer maxWords, List<Point> points) {
        public record Point(UUID id, String code, String name) {
        }
    }

    public QuestionDraftRequest(UUID knowledgePointId, QuestionType questionType, int count,
                                QuestionDifficulty difficulty, String instructions, UUID lessonId, UUID blockId,
                                UUID sourceAssetId, Source source) {
        this(knowledgePointId, questionType, count, difficulty, instructions, lessonId, blockId, sourceAssetId, source,
                null, null);
    }

    public QuestionDraftRequest(UUID knowledgePointId, QuestionType questionType, int count,
                                QuestionDifficulty difficulty, String instructions, UUID lessonId, UUID blockId) {
        this(knowledgePointId, questionType, count, difficulty, instructions, lessonId, blockId, null, null);
    }

    public QuestionDraftRequest(UUID knowledgePointId, QuestionType questionType, int count,
                                QuestionDifficulty difficulty, String instructions) {
        this(knowledgePointId, questionType, count, difficulty, instructions, null, null);
    }
}
